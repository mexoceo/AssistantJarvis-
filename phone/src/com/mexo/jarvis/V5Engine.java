package com.mexo.jarvis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v5.0 pure logic (bina Android dependency, unit-testable).
 * Ideas reference assistant ke feature list se liye gaye hain;
 * code poora apna likha hai.
 */
public final class V5Engine {

    private V5Engine() { }

    public static String norm(String raw) {
        return OfflineRouter.normalize(raw == null ? "" : raw);
    }

    // ---------- Workspace modes ----------
    public static final class Mode {
        public final String id, label, reply;
        public final String[] apps;
        public final int volumePercent;   // -1 = mat badlo
        public final float brightness;    // -1 = mat badlo, 0..1 window brightness
        public final boolean dnd;
        Mode(String id, String label, String[] apps, int vol, float bright,
             boolean dnd, String reply) {
            this.id = id; this.label = label; this.apps = apps;
            this.volumePercent = vol; this.brightness = bright;
            this.dnd = dnd; this.reply = reply;
        }
    }

    public static Mode modeFor(String raw) {
        String s = norm(raw);
        if (!s.contains("mode") && !s.contains("workspace")) return null;
        if (has(s, "coding", "code", "programming", "developer"))
            return new Mode("coding", "CODING MODE",
                    new String[]{"github", "chrome"}, 40, 0.85f, true,
                    "Coding mode ON, Sir. GitHub khol raha hoon, volume kam, "
                    + "dhyaan bhatkane wali cheezein band karne ki koshish karunga.");
        if (has(s, "gaming", "game", "bgmi", "pubg", "free fire"))
            return new Mode("gaming", "GAMING MODE",
                    new String[]{}, 90, 1.0f, true,
                    "Gaming mode ON, Sir. Brightness full, volume tez, "
                    + "notification band karne ki koshish karunga. Jeet ke aana.");
        if (has(s, "padhai", "study", "padhna", "exam", "focus"))
            return new Mode("padhai", "PADHAI MODE",
                    new String[]{}, 20, 0.6f, true,
                    "Padhai mode ON, Sir. Volume kam, dhyaan sirf padhai par. "
                    + "Timer chahiye to bolo \"25 minute ka timer\".");
        if (has(s, "chill", "relax", "aaram", "music mode", "sone"))
            return new Mode("chill", "CHILL MODE",
                    new String[]{"youtube"}, 55, 0.35f, false,
                    "Chill mode ON, Sir. Roshni kam, YouTube khol raha hoon. Aaram karo.");
        if (has(s, "security", "suraksha", "sentry"))
            return new Mode("security", "SECURITY MODE",
                    new String[]{}, 100, -1f, false,
                    "Security mode ON, Sir. Volume full rakha hai taaki alarm sunai de. "
                    + "\"Sentry mode\" bolo to main chaukanna ho jaunga.");
        if (has(s, "normal", "band karo mode", "mode band", "default"))
            return new Mode("normal", "NORMAL MODE",
                    new String[]{}, 60, -1f, false,
                    "Normal mode par wapas aa gaya, Sir.");
        return null;
    }

    // ---------- Cerebro semantic memory (TF-IDF cosine, local) ----------
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "mera", "meri", "mere", "hai", "hain", "tha", "thi", "kya", "kuch",
            "aur", "bhi", "ko", "ka", "ki", "ke", "me", "mein", "par", "se",
            "yaad", "rakho", "rakha", "recall", "karo", "batao", "the", "a",
            "an", "is", "of", "to", "my", "i", "sir", "jarvis"));

    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        for (String w : norm(text).split(" ")) {
            if (w.length() >= 3 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    /** Sabse milti yaadein, score ke saath. Khali list = kuch nahi mila. */
    public static List<String> semanticRecall(String query, List<String> memories,
                                              int max) {
        List<String> q = tokens(query);
        if (q.isEmpty() || memories == null || memories.isEmpty())
            return Collections.emptyList();
        int n = memories.size();
        Map<String, Integer> df = new HashMap<>();
        List<List<String>> docs = new ArrayList<>();
        for (String m : memories) {
            List<String> t = tokens(m);
            docs.add(t);
            for (String w : new HashSet<>(t)) df.merge(w, 1, Integer::sum);
        }
        Map<String, Double> qv = tfidf(q, df, n);
        List<double[]> scored = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double score = cosine(qv, tfidf(docs.get(i), df, n));
            // Prefix/fuzzy bonus: "college" ~ "colleges", Hindi spelling farq.
            for (String qw : q) {
                for (String dw : docs.get(i)) {
                    if (dw.equals(qw)) score += 0.25;
                    else if (dw.startsWith(qw) || qw.startsWith(dw)) score += 0.15;
                }
            }
            if (score > 0.05) scored.add(new double[]{score, i});
        }
        scored.sort((a, b) -> Double.compare(b[0], a[0]));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, scored.size()); i++) {
            out.add(memories.get((int) scored.get(i)[1]));
        }
        return out;
    }

    private static Map<String, Double> tfidf(List<String> toks,
                                             Map<String, Integer> df, int n) {
        Map<String, Double> v = new HashMap<>();
        if (toks.isEmpty()) return v;
        Map<String, Integer> tf = new HashMap<>();
        for (String t : toks) tf.merge(t, 1, Integer::sum);
        for (Map.Entry<String, Integer> e : tf.entrySet()) {
            double idf = Math.log(1.0 + (double) n / (1 + df.getOrDefault(e.getKey(), 0)));
            v.put(e.getKey(), (e.getValue() / (double) toks.size()) * idf);
        }
        return v;
    }

    private static double cosine(Map<String, Double> a, Map<String, Double> b) {
        double dot = 0, na = 0, nb = 0;
        for (double x : a.values()) na += x * x;
        for (double x : b.values()) nb += x * x;
        if (na == 0 || nb == 0) return 0;
        for (Map.Entry<String, Double> e : a.entrySet()) {
            Double y = b.get(e.getKey());
            if (y != null) dot += e.getValue() * y;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** Yaad se jude shabd (connections) — dusri yaadon me aane wale common shabd. */
    public static List<String> connections(String memory, List<String> all) {
        Set<String> mine = new HashSet<>(tokens(memory));
        Map<String, Integer> counts = new HashMap<>();
        for (String m : all) {
            if (m.equals(memory)) continue;
            for (String w : new HashSet<>(tokens(m))) {
                if (mine.contains(w)) counts.merge(w, 1, Integer::sum);
            }
        }
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(4, list.size()); i++) out.add(list.get(i).getKey());
        return out;
    }

    // ---------- Chronos suggestion (local data se) ----------
    public static String suggestion(int hour, int battery, int taskCount,
                                    String mode) {
        if (battery >= 0 && battery <= 20)
            return "Battery sirf " + battery + "% hai, Sir. Pehle charger lagao.";
        if (hour >= 23 || hour < 5)
            return "Raat bahut ho gayi hai, Sir. So jao, kal subah briefing dunga.";
        if (taskCount > 0)
            return taskCount + " task pending hain, Sir. \"Tasks batao\" bolo, "
                    + "ek-ek karke khatm karte hain.";
        if (hour >= 5 && hour < 10)
            return "Subah ka time hai, Sir. \"Briefing batao\" bolo, din ka plan banate hain.";
        if ("padhai".equals(mode))
            return "Padhai mode chal raha hai, Sir. 25 minute ka timer lagau?";
        if ("coding".equals(mode))
            return "Coding mode me ho, Sir. Kuch code likhna hai to bolo, madad karunga.";
        return "Sab shaant hai, Sir. Gaana chalau, padhai mode lagau, ya kuch search karu?";
    }

    // ---------- Voice warp ----------
    /** intensity 0..100 -> pitch. Zyada intensity = zyada gehri awaaz. */
    public static float warpPitch(int intensity) {
        int i = Math.max(0, Math.min(100, intensity));
        return 0.95f - (i / 100f) * 0.50f; // 0 -> 0.95, 100 -> 0.45
    }

    public static Integer parseWarp(String raw) {
        String s = norm(raw);
        if (!has(s, "voice warp", "awaaz gehri", "awaz gehri", "voice intensity",
                "gehraai", "gehri", "warp")) return null;
        Matcher m = Pattern.compile("(\\d{1,3})").matcher(s);
        if (m.find()) return Math.max(0, Math.min(100, Integer.parseInt(m.group(1))));
        if (has(s, "zyada", "aur gehri", "badhao", "full", "max")) return 90;
        if (has(s, "kam", "halki", "ghatao", "normal")) return 30;
        return 70;
    }

    // ---------- Media controller ----------
    /** @return play/pause/next/previous/volume_up/volume_down ya null */
    public static String mediaAction(String raw) {
        String s = norm(raw);
        if (has(s, "next song", "agla gaana", "agla gana", "next track",
                "gaana badlo", "gana badlo")) return "next";
        if (has(s, "previous song", "pichhla gaana", "pichla gaana",
                "previous track", "peeche wala gaana")) return "previous";
        if (has(s, "pause", "gaana roko", "gana roko", "music roko",
                "song roko", "rok do gaana")) return "pause";
        if (has(s, "play karo", "resume", "gaana chalao phir", "music chalao",
                "song play", "play music")) return "play";
        return null;
    }

    // ---------- Quick timer ----------
    /** "5 minute ka timer" -> seconds, warna -1. */
    public static long parseTimerSeconds(String raw) {
        String s = norm(raw);
        if (!s.contains("timer")) return -1;
        long total = 0;
        Matcher h = Pattern.compile("(\\d+)\\s*(ghanta|ghante|hour|hours|hr)").matcher(s);
        if (h.find()) total += Long.parseLong(h.group(1)) * 3600;
        Matcher m = Pattern.compile("(\\d+)\\s*(minute|minutes|min)").matcher(s);
        if (m.find()) total += Long.parseLong(m.group(1)) * 60;
        Matcher sec = Pattern.compile("(\\d+)\\s*(second|seconds|sec)").matcher(s);
        if (sec.find()) total += Long.parseLong(sec.group(1));
        if (total == 0) {
            // "timer 10" jaisa sirf number = minute samjho
            Matcher bare = Pattern.compile("timer\\s*(\\d+)").matcher(s);
            if (bare.find()) total = Long.parseLong(bare.group(1)) * 60;
        }
        return total > 0 ? total : -1;
    }

    public static String timerLabel(long seconds) {
        if (seconds >= 3600) {
            long h = seconds / 3600, m = (seconds % 3600) / 60;
            return h + " ghanta" + (m > 0 ? " " + m + " minute" : "");
        }
        if (seconds >= 60) {
            long m = seconds / 60, sec = seconds % 60;
            return m + " minute" + (sec > 0 ? " " + sec + " second" : "");
        }
        return seconds + " second";
    }

    // ---------- File controller parsing ----------
    /** @return [action, arg] action=find/rename/copy/delete/undo, warna null.
     *  rename me arg "purana -> naya" format me hota hai. */
    public static String[] parseFileCommand(String raw) {
        String s = norm(raw);
        if (has(s, "undo karo", "wapas lao file", "file wapas", "undo delete"))
            return new String[]{"undo", ""};
        Matcher find = Pattern.compile(
                "(?:file dhundho|file dhoondho|file khojo|find file|search file)\\s+(.+)")
                .matcher(s);
        if (find.find()) return new String[]{"find", find.group(1).trim()};
        Matcher del = Pattern.compile(
                "(?:file delete karo|file mitao|delete file)\\s+(.+)").matcher(s);
        if (del.find()) return new String[]{"delete", del.group(1).trim()};
        Matcher copy = Pattern.compile(
                "(?:file copy karo|copy file)\\s+(.+)").matcher(s);
        if (copy.find()) return new String[]{"copy", copy.group(1).trim()};
        Matcher ren = Pattern.compile(
                "(?:file ka naam badlo|rename file|file rename karo)\\s+(.+?)\\s+(?:se|to|ko)\\s+(.+)")
                .matcher(s);
        if (ren.find())
            return new String[]{"rename", ren.group(1).trim() + " -> " + ren.group(2).trim()};
        return null;
    }

    // ---------- Network / IoT / Sentry / self-evolution ----------
    public static boolean isNetworkCheck(String raw) {
        String s = norm(raw);
        return has(s, "network check", "wifi check", "wi fi check",
                "internet hai", "internet check", "ping karo", "ping test",
                "wifi signal", "network kaisa");
    }

    /** @return crimson/cyan/amber/stealth ya null */
    public static String iotPreset(String raw) {
        String s = norm(raw);
        if (!has(s, "room", "light", "iot", "preset", "lamp")) return null;
        if (s.contains("crimson") || s.contains("laal")) return "crimson";
        if (s.contains("cyan") || s.contains("neela")) return "cyan";
        if (s.contains("amber") || s.contains("peela")) return "amber";
        if (s.contains("stealth") || s.contains("andhera")) return "stealth";
        return null;
    }

    public static String iotPayload(String preset) {
        return "{\"preset\":\"" + preset + "\",\"source\":\"mexo-jarvis\"}";
    }

    public static boolean isSentry(String raw) {
        String s = norm(raw);
        return has(s, "sentry mode", "sentry on", "chaukanna ho jao",
                "guard mode");
    }

    /** "naya command banao: study time -> padhai mode" -> [trigger, action] */
    public static String[] parseNewCommand(String raw) {
        String s = norm(raw);
        if (!has(s, "naya command", "new command", "command banao",
                "command sikhao")) return null;
        // norm() punctuation hata deta hai, isliye "bolu X to Y" aur
        // "X matlab Y" dono pattern dekho.
        Matcher m = Pattern.compile("(?:bolu|bolo)\\s+(.+?)\\s+to\\s+(.+)").matcher(s);
        if (m.find()) return new String[]{m.group(1).trim(), m.group(2).trim()};
        Matcher m2 = Pattern.compile("(?:command banao|new command)\\s+(.+?)\\s+(?:matlab|means)\\s+(.+)")
                .matcher(s);
        if (m2.find()) return new String[]{m2.group(1).trim(), m2.group(2).trim()};
        return new String[]{"", ""}; // command maanga, format nahi mila
    }

    public static boolean isStatusBriefing(String raw) {
        String s = norm(raw);
        return has(s, "status briefing", "din ka summary", "din summary",
                "aaj ka summary", "chronos", "poora status");
    }

    public static boolean isSuggestionAsk(String raw) {
        String s = norm(raw);
        return has(s, "aage kya karu", "aage kya karun", "kya karu ab",
                "kya karun ab", "suggestion do", "kya karna chahiye ab");
    }

    public static String recallQuery(String raw) {
        String s = norm(raw);
        Matcher m = Pattern.compile(
                "(?:recall karo|recall kar|yaad karo|yaad dilao ki)\\s+(.+)").matcher(s);
        if (m.find()) return m.group(1).trim();
        if (s.startsWith("recall ")) return s.substring(7).trim();
        return null;
    }

    private static boolean has(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }
}
