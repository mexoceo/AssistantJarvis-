package com.mexo.jarvis;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * v8.12 API Budget — Gemini free limit bachana.
 *
 * Mexo ki shikayat sahi thi: "mene request bhi nahi kiya jo limit
 * khatm ho gayi". Wajah code me thi — har boli hui baat par pehle
 * audio transcription ki API request, phir jawab ki dusri request;
 * app khulte hi warm-up request; search par 2-3 request; streaming
 * fail ho to dusri request. Limit aise hi khatm hoti thi.
 *
 * Ab niyam:
 *  - Sunna pehle phone ke apne recognizer se (API zero). API se sunna
 *    sirf tab, jab recognizer fail ho AUR setting me Mexo ne ON kiya ho.
 *    Default OFF.
 *  - Ek sawaal = ek request. Retry zyada se zyada ek, wo bhi sirf
 *    model badalne par (404) — quota (429) par kabhi retry nahi.
 *  - Limit khatm (429) aaye to kuch der API bilkul band, offline kaam
 *    chalta rahe, baar-baar request karke aur na khaye.
 *  - Har request gini jati hai, Settings me aaj ka kharch dikhta hai.
 *
 * Pure logic hai — bina Android ke unit test hoti hai.
 */
public final class ApiBudget {

    private ApiBudget() { }

    // Kaam ke naam (counter me yahi dikhenge)
    public static final String SUNNA = "sunna";       // audio transcription
    public static final String JAWAB = "jawab";       // chat jawab
    public static final String SEARCH = "search";     // Google Search jawab
    public static final String PHOTO = "photo";       // vision
    public static final String LIVE = "live";         // live voice session
    public static final String MODEL_LIST = "model-list";

    public static final String[] CATEGORIES =
            {SUNNA, JAWAB, SEARCH, PHOTO, LIVE, MODEL_LIST};

    /** Limit khatm hone par itni der API bilkul nahi jayegi. */
    public static final long QUOTA_COOLDOWN_MS = 60L * 60L * 1000L; // 1 ghanta

    public static final String QUOTA_MESSAGE =
            "Gemini free limit khatm hai, Sir. Offline kaam chalega — "
            + "time, battery, app kholna, call, torch, alarm, reminder, "
            + "Zeno se baat, sab bina API hoga. Limit aam taur par "
            + "agle din reset hoti hai.";

    // ---------- counter (aaj kitni request, kis kaam par) ----------

    /** "2026-12-14|sunna=3,jawab=5" jaisi string se counts. Purani
     *  tareekh ki string ho to khaali (naya din, naya counter). */
    public static Map<String, Integer> parseCounts(String stored, String today) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String c : CATEGORIES) out.put(c, 0);
        if (stored == null || today == null) return out;
        int bar = stored.indexOf('|');
        if (bar < 0 || !stored.substring(0, bar).equals(today)) return out;
        for (String part : stored.substring(bar + 1).split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String name = part.substring(0, eq).trim();
            try {
                int n = Integer.parseInt(part.substring(eq + 1).trim());
                if (out.containsKey(name) && n > 0) out.put(name, n);
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    public static String serializeCounts(Map<String, Integer> counts,
                                         String today) {
        StringBuilder sb = new StringBuilder(today).append('|');
        boolean first = true;
        for (String c : CATEGORIES) {
            int n = counts == null ? 0 : counts.getOrDefault(c, 0);
            if (n <= 0) continue;
            if (!first) sb.append(',');
            sb.append(c).append('=').append(n);
            first = false;
        }
        return sb.toString();
    }

    /** Ek request aur jodo, nayi stored string wapas. */
    public static String bump(String stored, String today, String category) {
        Map<String, Integer> counts = parseCounts(stored, today);
        if (!counts.containsKey(category)) category = JAWAB;
        counts.put(category, counts.get(category) + 1);
        return serializeCounts(counts, today);
    }

    public static int total(Map<String, Integer> counts) {
        int t = 0;
        if (counts != null) for (int n : counts.values()) t += n;
        return t;
    }

    /** Settings me dikhane wali line, Hinglish me. */
    public static String summary(String stored, String today) {
        Map<String, Integer> counts = parseCounts(stored, today);
        int t = total(counts);
        if (t == 0) {
            return "Aaj API request: 0. Sab kaam offline hua, limit bachi hai.";
        }
        StringBuilder sb = new StringBuilder("Aaj API request: ")
                .append(t).append(" (");
        boolean first = true;
        for (String c : CATEGORIES) {
            int n = counts.getOrDefault(c, 0);
            if (n <= 0) continue;
            if (!first) sb.append(", ");
            sb.append(label(c)).append(' ').append(n);
            first = false;
        }
        sb.append("). Offline kaam par API nahi lagti.");
        return sb.toString();
    }

    public static String label(String category) {
        switch (category == null ? "" : category) {
            case SUNNA: return "sunne me";
            case JAWAB: return "jawab me";
            case SEARCH: return "search me";
            case PHOTO: return "photo me";
            case LIVE: return "live voice me";
            case MODEL_LIST: return "model list me";
            default: return category;
        }
    }

    // ---------- quota cooldown ----------

    /** 429 aaya: kab tak API band rakhein. */
    public static long quotaUntil(long nowMs) {
        return nowMs + QUOTA_COOLDOWN_MS;
    }

    public static boolean quotaActive(long quotaUntilMs, long nowMs) {
        return quotaUntilMs > nowMs;
    }

    /** HTTP code se tay karo: is par dobara request ja sakti hai ya nahi.
     *  429 (limit) aur 400/403 (key) par kabhi retry nahi — wahi request
     *  phir jayegi aur limit aur khayegi. Sirf 404 (model gaya) par ek
     *  baar dusra model chal sakta hai. */
    public static boolean mayRetryWithOtherModel(int httpCode) {
        return httpCode == 404;
    }

    public static boolean isQuotaError(int httpCode) {
        return httpCode == 429;
    }

    // ---------- sunna: API kab lagegi ----------

    /**
     * API se sunna (transcription) kab chalega:
     * sirf jab Mexo ne setting ON ki ho, key ho, limit band na ho,
     * AUR phone ka apna recognizer pehle fail ho chuka ho.
     * Default setting OFF hai, isliye aam haal me sunna = API zero.
     */
    public static boolean useApiEar(boolean settingOn, boolean hasKey,
                                    boolean quotaBlocked,
                                    boolean recognizerFailed) {
        return settingOn && hasKey && !quotaBlocked && recognizerFailed;
    }

    /** Mic test me bhi wahi niyam, bas recognizer fail ki shart nahi:
     *  test ka matlab hi hai check karna ki API wala kaan chalta hai —
     *  lekin setting OFF ho to test bhi phone ke recognizer se hoga. */
    public static boolean useApiEarForTest(boolean settingOn, boolean hasKey,
                                           boolean quotaBlocked) {
        return settingOn && hasKey && !quotaBlocked;
    }
}
