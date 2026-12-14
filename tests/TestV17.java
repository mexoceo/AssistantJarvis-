import com.mexo.jarvis.LiveScreen;
import com.mexo.jarvis.OfflineRouter;
import com.mexo.jarvis.VoiceEar;
import com.mexo.jarvis.Zeno;
import java.nio.file.*;

/**
 * v8.11 Asal Kaan: mic recording + VAD + Gemini transcript pipeline.
 * Asal Hindi TTS audio (/tmp/ear-test/*.wav, gTTS se bani) ko VAD se
 * guzara jata hai — level, bolna pakadna, rukna pakadna asal naap hai.
 * Gemini ka jawab mock hai (key yahan nahi hai); transcript saaf karna
 * aur command route asal code se test hota hai.
 */
public class TestV17 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }

    /** WAV file ke PCM samples padho (44 byte header ke baad). */
    static short[] readWavPcm(Path p) throws Exception {
        byte[] all = Files.readAllBytes(p);
        int dataAt = 44;
        // "data" chunk dhundho (ffmpeg kabhi extra chunk dalta hai)
        for (int i = 0; i + 8 < all.length; i++) {
            if (all[i] == 'd' && all[i + 1] == 'a'
                    && all[i + 2] == 't' && all[i + 3] == 'a') {
                dataAt = i + 8;
                break;
            }
        }
        int n = (all.length - dataAt) / 2;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            out[i] = (short) ((all[dataAt + i * 2] & 0xFF)
                    | (all[dataAt + i * 2 + 1] << 8));
        }
        return out;
    }

    /** Asal audio ko VAD se guzaro; aakhir me 1.5 sec khamoshi jodo. */
    static VoiceEar.Vad runVad(short[] samples) {
        VoiceEar.Vad vad = new VoiceEar.Vad();
        int frame = 1024; // 64ms @16kHz, MicRecorder jaisa hi
        short[] buf = new short[frame];
        for (int at = 0; at < samples.length; at += frame) {
            int n = Math.min(frame, samples.length - at);
            System.arraycopy(samples, at, buf, 0, n);
            float level = VoiceEar.levelOf(buf, n);
            vad.feed(level, (long) n * 1000L / VoiceEar.SAMPLE_RATE);
            if (vad.isDone()) return vad;
        }
        // Bolna rukne ke baad ki khamoshi
        for (int i = 0; i < 24 && !vad.isDone(); i++) {
            vad.feed(0f, 64);
        }
        return vad;
    }

    public static void main(String[] args) throws Exception {
        // ---- Asal Hindi test audio par VAD ----
        String[][] lines = {
            {"time", "Jarvis time kya hai"},
            {"thak", "Zeno aaj bahut thak gaya hu"},
            {"cricket", "browser me cricket score search karo"},
        };
        for (String[] line : lines) {
            Path wav = Path.of("/tmp/ear-test/" + line[0] + ".wav");
            ok(Files.exists(wav), line[0] + " test audio maujood");
            short[] samples = readWavPcm(wav);
            ok(samples.length > 16000, line[0] + " audio 1 sec se zyada");
            VoiceEar.Vad vad = runVad(samples);
            System.out.println("  [" + line[0] + "] peak="
                    + Math.round(vad.peak() * 100) + "% speechMs="
                    + vad.speechMs() + " state=" + vad.state());
            ok(vad.heardSpeech(), line[0] + ": VAD ne bolna pakda");
            ok(vad.peak() > 0.25f, line[0] + ": level saaf uncha");
            ok(vad.state() == VoiceEar.VadState.DONE_SPEECH,
                    line[0] + ": bolna rukna pakda (DONE_SPEECH)");
            ok(vad.speechMs() >= 500, line[0] + ": speech kam se kam 0.5 sec");
        }

        // ---- Khaamoshi par jhootha bolna nahi ----
        VoiceEar.Vad silent = new VoiceEar.Vad();
        for (int i = 0; i < 130 && !silent.isDone(); i++) silent.feed(0.01f, 64);
        ok(!silent.heardSpeech(), "khamoshi me bolna nahi pakda");
        ok(silent.state() == VoiceEar.VadState.DONE_SILENCE,
                "khamoshi 7 sec me band (loop nahi)");

        // ---- Halka shor bolna nahi banta ----
        VoiceEar.Vad noise = new VoiceEar.Vad();
        for (int i = 0; i < 130 && !noise.isDone(); i++) {
            noise.feed(i % 2 == 0 ? 0.03f : 0.05f, 64);
        }
        ok(!noise.heardSpeech(), "halka background shor command nahi banta");

        // ---- Level naap ----
        ok(VoiceEar.levelOf(new short[1024], 1024) == 0f, "zero samples = level 0");
        short[] loud = new short[1024];
        for (int i = 0; i < loud.length; i++) loud[i] = (short) (i % 2 == 0 ? 20000 : -20000);
        ok(VoiceEar.levelOf(loud, 1024) > 0.7f, "zor ki awaaz = uncha level");
        short[] soft = new short[1024];
        for (int i = 0; i < soft.length; i++) soft[i] = (short) (i % 2 == 0 ? 300 : -300);
        ok(VoiceEar.levelOf(soft, 1024) < 0.35f, "dheeri awaaz = kam level");
        short[] whisper = new short[1024];
        for (int i = 0; i < whisper.length; i++) whisper[i] = (short) (i % 2 == 0 ? 60 : -60);
        ok(VoiceEar.levelOf(whisper, 1024) < 0.07f, "bahut dheeri = diagnosis wala kam level");

        // ---- WAV header sahi ----
        byte[] pcm = new byte[3200];
        byte[] wav = VoiceEar.wavBytes(pcm, 16000);
        ok(wav.length == 44 + 3200, "WAV lambai sahi");
        ok(wav[0] == 'R' && wav[1] == 'I' && wav[2] == 'F' && wav[3] == 'F',
                "WAV RIFF header");
        ok(wav[36] == 'd' && wav[37] == 'a' && wav[38] == 't' && wav[39] == 'a',
                "WAV data chunk");
        int rate = (wav[24] & 0xFF) | ((wav[25] & 0xFF) << 8)
                | ((wav[26] & 0xFF) << 16) | ((wav[27] & 0xFF) << 24);
        ok(rate == 16000, "WAV sample rate 16000");

        // ---- Mock Gemini transcript saaf + route ----
        ok(VoiceEar.cleanTranscript("Jarvis time kya hai")
                .equals("Jarvis time kya hai"), "saaf transcript waisa hi");
        ok(VoiceEar.cleanTranscript("\"Zeno aaj bahut thak gaya hu\"")
                .equals("Zeno aaj bahut thak gaya hu"), "quotes hate");
        ok(VoiceEar.cleanTranscript("Transcript: browser me cricket score search karo")
                .equals("browser me cricket score search karo"), "Transcript: prefix hata");
        ok(VoiceEar.cleanTranscript("NO_SPEECH").isEmpty(), "NO_SPEECH = khaali");
        ok(VoiceEar.cleanTranscript("[inaudible]").isEmpty(), "inaudible = khaali");
        ok(VoiceEar.cleanTranscript("").isEmpty(), "khaali = khaali");
        ok(VoiceEar.cleanTranscript(null).isEmpty(), "null = khaali");

        String heardTime = VoiceEar.cleanTranscript("Jarvis time kya hai");
        ok(OfflineRouter.isOffline(heardTime), "time command offline route");
        String heardThak = VoiceEar.cleanTranscript("Zeno aaj bahut thak gaya hu");
        ok("thaka".equals(Zeno.detectMood(heardThak)), "thak gaya = Zeno mood thaka");
        String heardCricket = VoiceEar.cleanTranscript(
                "browser me cricket score search karo");
        LiveScreen.Result live = LiveScreen.parse(heardCricket);
        ok(live != null && live.action != LiveScreen.Action.NONE,
                "cricket search = live browser action");

        // ---- Saaf wajah, loop nahi ----
        ok(VoiceEar.diagnosis(false, true, false, 0f, null)
                .contains("permission band"), "permission na ho to saaf wajah");
        ok(VoiceEar.diagnosis(true, true, false, 0.02f, null)
                .contains("awaaz pahunchi hi nahi"), "level kam to saaf wajah");
        ok(VoiceEar.diagnosis(true, false, true, 0.5f, null)
                .contains("API key"), "key na ho to saaf wajah");
        ok(VoiceEar.diagnosis(true, true, true, 0.5f, "Internet nahi mil raha")
                .contains("Internet"), "network galti waisi hi dikhe");
        ok(!VoiceEar.diagnosis(true, true, false, 0f, null)
                .toLowerCase().contains("phir boliye"), "phir boliye loop wala shabd nahi");
        ok(VoiceEar.useGeminiEar(true), "key ho to Asal Kaan pehle");
        ok(!VoiceEar.useGeminiEar(false), "key na ho to recognizer fallback");

        // ---- Source guard: wiring asal me lagi hai ----
        String main = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/MainActivity.java"));
        ok(main.contains("startEarListening"), "MainActivity me Asal Kaan wiring");
        ok(main.contains("transcribeAudio"), "Gemini transcription wiring");
        ok(main.contains("🎤 Suna"), "jo suna screen par dikhta hai");
        ok(main.contains("earRecorder.cancel()"), "mute par recording band");
        String manifest = Files.readString(Path.of("phone/AndroidManifest.xml"));
        ok(manifest.contains("android.speech.RecognitionService"),
                "manifest me RecognitionService queries");
        String gemini = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/GeminiClient.java"));
        ok(gemini.contains("audio/wav"), "Gemini ko audio/wav jata hai");

        System.out.println("TestV17: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
