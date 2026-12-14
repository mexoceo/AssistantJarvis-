package com.mexo.jarvis;

import java.io.ByteArrayOutputStream;

/**
 * v8.11 "Asal Kaan" — pure logic, Android par nirbhar nahi (JVM test hoti hai).
 *
 * Wajah: phone ka SpeechRecognizer Vivo jaise phone par chup fail hota hai
 * (Google speech service / hi-IN model na ho, aur manifest me RecognitionService
 * ki <queries> bhi nahi thi — Android 11+ par service dikhti hi nahi).
 * Isliye ab mic se asal audio record hota hai, VAD bolna rukna pakadta hai,
 * aur audio Gemini ko jaakar Hinglish text ban kar aata hai.
 */
public final class VoiceEar {

    public static final int SAMPLE_RATE = 16000;

    private VoiceEar() { }

    // ---------- level naapna ----------

    /** PCM16 samples ka level 0..1 (dBFS -50..-10 ko 0..1 par). */
    public static float levelOf(short[] buf, int n) {
        if (buf == null || n <= 0) return 0f;
        double sum = 0;
        int count = Math.min(n, buf.length);
        for (int i = 0; i < count; i++) {
            double s = buf[i] / 32768.0;
            sum += s * s;
        }
        double rms = Math.sqrt(sum / count);
        if (rms <= 0.00001) return 0f;
        double db = 20.0 * Math.log10(rms);
        float level = (float) ((db + 50.0) / 40.0);
        if (level < 0f) return 0f;
        if (level > 1f) return 1f;
        return level;
    }

    public static String levelBar(float level) {
        return MicSupport.levelBar(level);
    }

    // ---------- VAD: bolna kab shuru, kab khatam ----------

    public enum VadState { WAITING, SPEAKING, DONE_SPEECH, DONE_SILENCE, DONE_TOO_LONG }

    /**
     * Voice activity detector. Har frame par level do, ye batayega
     * bolna shuru hua ya ruk gaya. Background shor ke hisaab se
     * threshold khud adjust hota hai (noise floor).
     */
    public static final class Vad {
        private final long silenceAfterSpeechMs;
        private final long noSpeechTimeoutMs;
        private final long maxMs;
        private final long minSpeechMs;

        private long elapsedMs = 0;
        private long speechMs = 0;
        private long silenceMs = 0;
        private float noiseFloor = 0.02f;
        private float peak = 0f;
        private boolean heardSpeech = false;
        private VadState state = VadState.WAITING;

        public Vad() {
            this(1100, 7000, 20000, 250);
        }

        public Vad(long silenceAfterSpeechMs, long noSpeechTimeoutMs,
                   long maxMs, long minSpeechMs) {
            this.silenceAfterSpeechMs = silenceAfterSpeechMs;
            this.noSpeechTimeoutMs = noSpeechTimeoutMs;
            this.maxMs = maxMs;
            this.minSpeechMs = minSpeechMs;
        }

        /** Ek frame (level 0..1, frame ki lambai ms). Nayi state return. */
        public VadState feed(float level, long frameMs) {
            if (state == VadState.DONE_SPEECH
                    || state == VadState.DONE_SILENCE
                    || state == VadState.DONE_TOO_LONG) {
                return state;
            }
            elapsedMs += frameMs;
            if (level > peak) peak = level;
            // Shor ka floor dheere-dheere seekho (sirf bolne se pehle).
            if (!heardSpeech && level < 0.25f) {
                noiseFloor = noiseFloor * 0.92f + level * 0.08f;
            }
            float threshold = Math.max(0.07f, noiseFloor * 2.2f + 0.03f);
            boolean loud = level >= threshold;
            if (loud) {
                speechMs += frameMs;
                silenceMs = 0;
                if (speechMs >= minSpeechMs) {
                    heardSpeech = true;
                    state = VadState.SPEAKING;
                }
            } else if (heardSpeech) {
                silenceMs += frameMs;
                if (silenceMs >= silenceAfterSpeechMs) {
                    state = VadState.DONE_SPEECH;
                    return state;
                }
            }
            if (elapsedMs >= maxMs) {
                state = heardSpeech ? VadState.DONE_SPEECH : VadState.DONE_TOO_LONG;
                return state;
            }
            if (!heardSpeech && elapsedMs >= noSpeechTimeoutMs) {
                state = VadState.DONE_SILENCE;
                return state;
            }
            return state;
        }

        public boolean heardSpeech() { return heardSpeech; }
        public float peak() { return peak; }
        public long elapsedMs() { return elapsedMs; }
        public long speechMs() { return speechMs; }
        public VadState state() { return state; }
        public boolean isDone() {
            return state == VadState.DONE_SPEECH
                    || state == VadState.DONE_SILENCE
                    || state == VadState.DONE_TOO_LONG;
        }
    }

    // ---------- WAV banana (Gemini ko bhejne ke liye) ----------

    /** Raw PCM16 mono bytes ko WAV file bytes me badlo. */
    public static byte[] wavBytes(byte[] pcm, int sampleRate) {
        if (pcm == null) pcm = new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + pcm.length);
        writeAscii(out, "RIFF");
        writeIntLE(out, 36 + pcm.length);
        writeAscii(out, "WAVE");
        writeAscii(out, "fmt ");
        writeIntLE(out, 16);            // fmt chunk size
        writeShortLE(out, 1);           // PCM
        writeShortLE(out, 1);           // mono
        writeIntLE(out, sampleRate);
        writeIntLE(out, sampleRate * 2); // byte rate (16-bit mono)
        writeShortLE(out, 2);           // block align
        writeShortLE(out, 16);          // bits per sample
        writeAscii(out, "data");
        writeIntLE(out, pcm.length);
        out.write(pcm, 0, pcm.length);
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) {
        for (int i = 0; i < s.length(); i++) out.write((byte) s.charAt(i));
    }

    private static void writeIntLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
        out.write((v >> 16) & 0xFF);
        out.write((v >> 24) & 0xFF);
    }

    private static void writeShortLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }

    // ---------- Gemini transcription ka jawab saaf karo ----------

    public static final String TRANSCRIBE_PROMPT =
            "Transcribe this audio exactly as spoken. The speaker talks in "
            + "Hinglish (Hindi in Roman script) mixed with English. Write the "
            + "transcript in Roman script Hinglish, only the spoken words, "
            + "nothing else. No translation, no explanation, no quotes. "
            + "If there is no clear speech, reply with exactly: NO_SPEECH";

    /** Model ke jawab se asal transcript nikalo; khaali ho to "". */
    public static String cleanTranscript(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        // Code fence / quotes hatao.
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl >= 0) t = t.substring(nl + 1).trim();
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3).trim();
        }
        String lower = t.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("transcript:")) t = t.substring(11).trim();
        if (t.length() >= 2
                && ((t.startsWith("\"") && t.endsWith("\""))
                || (t.startsWith("'") && t.endsWith("'")))) {
            t = t.substring(1, t.length() - 1).trim();
        }
        String check = t.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[\\[\\].! ]", "");
        if (check.isEmpty() || check.equals("no_speech")
                || check.equals("nospeech") || check.equals("silence")
                || check.equals("inaudible")) {
            return "";
        }
        // Ek se zyada line ho to pehli asal line hi command hai.
        int nl = t.indexOf('\n');
        if (nl > 0) {
            String first = t.substring(0, nl).trim();
            if (!first.isEmpty()) t = first;
        }
        return t.trim();
    }

    // ---------- saaf wajah, "phir boliye" loop kabhi nahi ----------

    /**
     * Kuch na suna jaye to asal wajah ek line me.
     * peakLevel = recording me sabse unchi awaaz (0..1).
     */
    public static String diagnosis(boolean hasPermission, boolean hasKey,
                                   boolean heardSpeech, float peakLevel,
                                   String networkError) {
        if (!hasPermission) {
            return "Mic ki permission band hai, Sir. Permission doge tabhi "
                    + "sun paunga. Settings me jaakar Mic permission ON karo.";
        }
        if (networkError != null && !networkError.trim().isEmpty()) {
            return networkError.trim();
        }
        if (!heardSpeech || peakLevel < 0.07f) {
            return "Mic tak awaaz pahunchi hi nahi, Sir (level bahut kam tha). "
                    + "Headset/Bluetooth laga ho to hatao, phone munh ke paas "
                    + "rakh kar MIC dabao aur bolo. Screen par level bar "
                    + "hilna chahiye.";
        }
        if (!hasKey) {
            return "Awaaz to aayi, Sir, lekin samajhne ke liye Gemini API key "
                    + "nahi hai. Settings me key dalo, phir main Hinglish "
                    + "sahi sununga.";
        }
        return "Awaaz aayi lekin shabd saaf nahi bane, Sir. Thoda zor se, "
                + "phone ke paas bolkar MIC dobara dabao.";
    }

    /** Gemini kaan kab use karein: key ho to hamesha wahi pehla tareeka. */
    public static boolean useGeminiEar(boolean hasKey) {
        return hasKey;
    }
}
