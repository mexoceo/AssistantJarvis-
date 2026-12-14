package com.mexo.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mic / SpeechRecognizer ki pure logic (v4.2).
 * Android par nirbhar nahi — JVM par unit test ho sakti hai.
 * Error codes android.speech.SpeechRecognizer ke hain.
 */
public final class MicSupport {

    // SpeechRecognizer error codes (int literals, taaki test JVM par chale).
    public static final int ERR_NETWORK_TIMEOUT = 1;
    public static final int ERR_NETWORK = 2;
    public static final int ERR_AUDIO = 3;
    public static final int ERR_SERVER = 4;
    public static final int ERR_CLIENT = 5;
    public static final int ERR_SPEECH_TIMEOUT = 6;
    public static final int ERR_NO_MATCH = 7;
    public static final int ERR_RECOGNIZER_BUSY = 8;
    public static final int ERR_INSUFFICIENT_PERMISSIONS = 9;
    public static final int ERR_TOO_MANY_REQUESTS = 10;
    public static final int ERR_SERVER_DISCONNECTED = 11;
    public static final int ERR_LANGUAGE_NOT_SUPPORTED = 12;
    public static final int ERR_LANGUAGE_UNAVAILABLE = 13;

    private MicSupport() { }

    // v8.10: bolna shuru karne se pehle recognizer band na ho.
    // 750/550ms bahut chhota tha (video me awaaz pakdi hi nahi gayi).
    public static final int COMPLETE_SILENCE_MS = 1500;
    public static final int POSSIBLY_COMPLETE_SILENCE_MS = 1200;
    public static final int MINIMUM_LENGTH_MS = 600;

    /**
     * Khaali result / no-match par kya karein.
     * Pehli 2 baar chup-chaap dobara suno, teesri baar ek baar bolkar
     * ruk jao — "kuch suna nahi" ka loop kabhi nahi chalega.
     * Return: 0 = chup dobara suno, 1 = ek baar bolo aur mic band.
     */
    public static int emptyResultAction(int emptyStreak) {
        return emptyStreak >= 3 ? 1 : 0;
    }

    /**
     * TTS utterance tracker (v8.10): QUEUE_FLUSH/stop par purani
     * utterance ka onDone/onError der se aata hai. Wo stale callback
     * nayi boli ko khatam samajh kar mic khol deta tha aur startListening
     * reply ko beech me kaat deta tha — video wala loop yahi tha.
     * Sirf wahi id finish maano jo abhi active set me hai.
     */
    public static final class UtteranceTracker {
        private final java.util.HashSet<String> active =
                new java.util.HashSet<>();

        /** Nayi boli shuru; flush=true ho to purani sab stale ho gayi. */
        public synchronized void begin(String id, boolean flush) {
            if (flush) active.clear();
            if (id != null) active.add(id);
        }

        /** True sirf tab jab ye id abhi active thi (stale par false). */
        public synchronized boolean finish(String id) {
            return id != null && active.remove(id);
        }

        public synchronized boolean isEmpty() { return active.isEmpty(); }
        public synchronized int size() { return active.size(); }
        public synchronized void clear() { active.clear(); }
    }

    /** Language galat/available nahi — agli language try karni hai. */
    public static boolean isLanguageError(int error) {
        return error == ERR_LANGUAGE_NOT_SUPPORTED
                || error == ERR_LANGUAGE_UNAVAILABLE;
    }

    /** Ek baar auto-retry se theek ho sakta hai. */
    public static boolean isRetryable(int error) {
        return error == ERR_RECOGNIZER_BUSY
                || error == ERR_AUDIO
                || error == ERR_NO_MATCH
                || error == ERR_SPEECH_TIMEOUT
                || error == ERR_CLIENT;
    }

    /** Permission wali dikkat — Settings kholna padega. */
    public static boolean isPermissionError(int error) {
        return error == ERR_INSUFFICIENT_PERMISSIONS;
    }

    /** Recognizer atak gaya — app ke andar hi retry, popup kabhi nahi. */
    public static boolean needsFallbackScreen(int error) {
        return error == ERR_CLIENT || error == ERR_SERVER_DISCONNECTED;
    }

    /** Error ki saaf Hinglish wajah, code chhupaye bina. */
    public static String errorMessage(int error) {
        switch (error) {
            case ERR_NETWORK_TIMEOUT:
            case ERR_NETWORK:
                return "Voice sunne ke liye internet chahiye, Sir. Net check karo, phir MIC dabao.";
            case ERR_AUDIO:
                return "Mic se awaaz nahi aayi, Sir. Headset/Bluetooth laga ho to hata kar phone ke mic se bolo.";
            case ERR_SERVER:
            case ERR_SERVER_DISCONNECTED:
                return "Voice recognizer jawab nahi de raha, Sir. Thodi der baad MIC dabao.";
            case ERR_CLIENT:
                return "Voice recognizer atak gaya, Sir. Dobara try kar raha hoon.";
            case ERR_SPEECH_TIMEOUT:
            case ERR_NO_MATCH:
                return "Awaaz nahi aayi, Sir. MIC dabakar phone ke paas bolna.";
            case ERR_RECOGNIZER_BUSY:
                return "Mic abhi busy hai, Sir. Ek pal ruko, dobara sun raha hoon.";
            case ERR_INSUFFICIENT_PERMISSIONS:
                return "Mic ki permission nahi mili, Sir. Permission doge tabhi sun paunga.";
            case ERR_TOO_MANY_REQUESTS:
                return "Voice service par zyada load hai, Sir. Thodi der baad try karo.";
            case ERR_LANGUAGE_NOT_SUPPORTED:
            case ERR_LANGUAGE_UNAVAILABLE:
                return "Ye language phone me available nahi hai, Sir. Doosri language se sun raha hoon.";
            default:
                return "Mic me dikkat aayi, Sir (code " + error + "). MIC dobara dabao.";
        }
    }

    /**
     * Language fallback chain: pehle jo pehle chali thi (saved),
     * phir hi-IN, en-IN, aur aakhir me phone ki default language.
     * Duplicate nahi aayenge.
     */
    public static List<String> languageChain(String saved, String deviceDefault) {
        List<String> chain = new ArrayList<>();
        addLang(chain, saved);
        addLang(chain, "hi-IN");
        addLang(chain, "en-IN");
        addLang(chain, deviceDefault);
        if (chain.isEmpty()) chain.add("en-IN");
        return chain;
    }

    private static void addLang(List<String> chain, String lang) {
        if (lang == null) return;
        String clean = lang.trim();
        if (clean.isEmpty()) return;
        for (String existing : chain) {
            if (existing.equalsIgnoreCase(clean)) return;
        }
        chain.add(clean);
    }

    /** Awaaz ka level 0..1 (onRmsChanged ke liye). */
    public static float rmsLevel(float rmsDb) {
        float level = (rmsDb + 2f) / 12f;
        if (level < 0f) return 0f;
        if (level > 1f) return 1f;
        return level;
    }

    /** Level ko chhoti bar me dikhao, taaki pata chale mic sun raha hai. */
    public static String levelBar(float level) {
        int filled = Math.round(Math.max(0f, Math.min(1f, level)) * 10f);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < filled ? "█" : "░");
        return sb.toString();
    }

    public static String deviceLanguageTag() {
        Locale locale = Locale.getDefault();
        String tag = locale.toLanguageTag();
        return tag == null || tag.isEmpty() ? "en-IN" : tag;
    }
}
