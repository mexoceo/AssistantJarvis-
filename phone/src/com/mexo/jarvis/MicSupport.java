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

    /** Recognizer hi kaam nahi kar raha — Google voice screen fallback. */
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
                return "Google voice server jawab nahi de raha, Sir. Thodi der baad MIC dabao.";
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
