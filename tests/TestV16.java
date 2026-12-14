import com.mexo.jarvis.MicSupport;
import com.mexo.jarvis.V89Engine;
import java.nio.file.*;

/** v8.10: voice reply loop fix — stale TTS, khaali loop, silence, labels. */
public class TestV16 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }
    public static void main(String[] args) throws Exception {
        // Silence timeout bolne se pehle band na kare
        ok(MicSupport.COMPLETE_SILENCE_MS >= 1400, "complete silence >=1400ms");
        ok(MicSupport.POSSIBLY_COMPLETE_SILENCE_MS >= 1100, "possibly silence >=1100ms");
        ok(MicSupport.MINIMUM_LENGTH_MS >= 500, "minimum length >=500ms");
        // Khaali result loop nahi
        ok(MicSupport.emptyResultAction(1) == 0, "pehli khaali = chup dobara suno");
        ok(MicSupport.emptyResultAction(2) == 0, "dusri khaali = chup dobara suno");
        ok(MicSupport.emptyResultAction(3) == 1, "teesri khaali = ek baar bolo, band");
        ok(MicSupport.emptyResultAction(9) == 1, "zyada khaali par bhi loop nahi");
        // Stale TTS callback nayi boli ko na kaate
        MicSupport.UtteranceTracker t = new MicSupport.UtteranceTracker();
        t.begin("jarvis-1", true);
        t.begin("jarvis-2", true); // QUEUE_FLUSH: pehli stale
        ok(!t.finish("jarvis-1"), "stale onDone ignore");
        ok(!t.isEmpty(), "nayi boli abhi chal rahi hai");
        ok(t.finish("jarvis-2"), "asal onDone finish");
        ok(t.isEmpty(), "sab khatam to khaali");
        ok(!t.finish("jarvis-warmup"), "warmup callback ignore");
        t.begin("a", true); t.begin("b", false); // queue add
        ok(t.size() == 2, "queue me do boli");
        ok(t.finish("a") && !t.isEmpty(), "pehli khatam, dusri bachi");
        t.clear();
        ok(t.isEmpty() && !t.finish("b"), "stop ke baad stale ignore");
        // Mic label chhota, button me kata/overlap nahi
        ok(V89Engine.micLabel(V89Engine.MicState.MUTED).length() <= 14, "mute label chhota");
        ok(V89Engine.micLabel(V89Engine.MicState.LISTENING).length() <= 16, "sun raha label chhota");
        ok(V89Engine.micLabel(V89Engine.MicState.SPEAKING).length() <= 16, "bol raha label chhota");
        // Source guard: service pause + awaaz test + tracker wiring
        String main = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/MainActivity.java"));
        String svc = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/SystemService.java"));
        ok(main.contains("SystemService.pauseWakeListening()"), "app saamne = wake mic band");
        ok(main.contains("protected void onResume()"), "onResume pause wiring");
        ok(main.contains("protected void onPause()"), "onPause resume wiring");
        ok(main.contains("utterances.finish(id)"), "stale TTS guard wiring");
        ok(main.contains("handleEmptyHeard()"), "khaali loop guard wiring");
        ok(main.contains("Awaaz test karo"), "settings awaaz test button");
        ok(main.contains("Mexo, awaaz aa rahi hai"), "awaaz test bolta hai");
        ok(main.contains("Mic test karo"), "settings mic test button");
        ok(!main.contains("EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750"),
                "purana 750ms silence gaya");
        ok(svc.contains("uiActive"), "service uiActive guard");
        ok(svc.contains("pauseWakeListening"), "service pause method");
        System.out.println("TestV16: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
