package com.mexo.jarvis;

import java.util.Locale;

/**
 * v8.9 pure logic (bina Android dependency, unit-testable):
 * mic toggle/mute state, wake character (Hey Zeno / Hey Jarvis),
 * kami note parse, noise setting, fast latency label, saaf screen.
 */
public final class V89Engine {

    private V89Engine() { }

    // ---------- Mic toggle: ek touch suno, dobara touch mute ----------
    public enum MicState { MUTED, LISTENING, SPEAKING }

    /** Mic button dabane par agli haalat. Bolte/sunte waqt dabao = mute. */
    public static MicState micTap(MicState now) {
        if (now == null) return MicState.LISTENING;
        switch (now) {
            case LISTENING:
            case SPEAKING:
                return MicState.MUTED;
            case MUTED:
            default:
                return MicState.LISTENING;
        }
    }

    public static String micLabel(MicState state) {
        if (state == null) return "● MIC";
        switch (state) {
            case LISTENING: return "🎤 SUN RAHA HU — mute ke liye dabao";
            case SPEAKING: return "🔊 BOL RAHA HU — mute ke liye dabao";
            case MUTED:
            default: return "🔇 MIC OFF / MUTE — sunne ke liye dabao";
        }
    }

    public static String micStatus(MicState state) {
        if (state == null) return "Ready";
        switch (state) {
            case LISTENING: return "Listening... bolo Mexo 🎤";
            case SPEAKING: return "Bol raha hu... mic dabao to mute";
            case MUTED:
            default: return "Mic mute hai. Sunne ke liye mic dabao 🔇";
        }
    }

    // ---------- Wake: Hey Zeno / Hey Jarvis / Hey Ultron ----------
    private static String clean(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Wake se kaunsa character bulaaya? "zeno" / "jarvis" / null. */
    public static String wakeCharacter(String raw) {
        String s = clean(raw);
        if (s.contains("hey zeno") || s.contains("hi zeno")
                || s.contains("hello zeno") || s.contains("zeno suno")
                || s.equals("zeno")) {
            return "zeno";
        }
        if (s.contains("hey jarvis") || s.contains("hi jarvis")
                || s.contains("hello jarvis") || s.contains("jarvis suno")
                || s.contains("hey ultron") || s.contains("hi ultron")
                || s.contains("hello ultron") || s.contains("ultron suno")) {
            return "jarvis";
        }
        return null;
    }

    public static boolean isWake(String raw) {
        return wakeCharacter(raw) != null;
    }

    /** Wake ke baad wala command. "hey zeno battery batao" -> "battery batao". */
    public static String commandAfterWake(String raw) {
        if (raw == null) return "";
        String low = raw.toLowerCase(Locale.ROOT);
        String[] wakes = {"hey zeno", "hi zeno", "hello zeno", "zeno suno",
                "hey jarvis", "hi jarvis", "hello jarvis", "jarvis suno",
                "hey ultron", "hi ultron", "hello ultron", "ultron suno"};
        int best = -1;
        int bestLen = 0;
        for (String w : wakes) {
            int i = low.indexOf(w);
            if (i >= 0 && (best < 0 || i < best)) {
                best = i;
                bestLen = w.length();
            }
        }
        if (best < 0) return "";
        return raw.substring(best + bestLen)
                .replaceAll("^[\\s,.:-]+", "").trim();
    }

    // ---------- Kami note: improvements.txt ----------
    /**
     * "ye kami hai mic dheere sunta hai" / "note karo ... " /
     * "kami note karo ..." se note ka text. Warna null.
     */
    public static String kamiNote(String raw) {
        if (raw == null) return null;
        String s = clean(raw);
        // Wake shabd hata do taaki "hey zeno ye kami hai" bhi chale.
        String after = commandAfterWake(raw);
        if (!after.isEmpty()) s = clean(after);
        String[] marks = {
                "ye kami hai", "yeh kami hai", "ek kami hai", "kami hai",
                "kami note karo", "kami likho", "kami add karo",
                "ye note karo", "yeh note karo", "note karo",
                "improvement note karo", "improvement likho",
                "sudhaar note karo", "ye sudhaar hai", "kami bata raha hu",
                "kami bata raha hoon"};
        for (String mark : marks) {
            int i = s.indexOf(mark);
            if (i >= 0) {
                String rest = s.substring(i + mark.length())
                        .replaceAll("^[\\s,.:-]+", "").trim();
                // "note karo" akele aam baat me bhi aa sakta hai; uske
                // baad kuch hona chahiye tabhi kami note maano.
                if (!rest.isEmpty()) return rest;
                return null;
            }
        }
        return null;
    }

    public static boolean isKamiList(String raw) {
        String s = clean(raw);
        return s.contains("kami list") || s.contains("kami batao")
                || s.contains("kya kami hai list") || s.contains("kami wali file")
                || s.contains("improvement list") || s.contains("improvements batao")
                || s.contains("sudhaar list") || s.contains("kya sudharna hai");
    }

    public static boolean isKamiShare(String raw) {
        String s = clean(raw);
        return s.contains("kami share") || s.contains("kami bhejo")
                || s.contains("improvement share") || s.contains("improvement bhejo")
                || s.contains("kami wali file bhejo");
    }

    /** improvements.txt ki ek line, tareekh ke saath. */
    public static String kamiLine(String note, String stamp) {
        String cleanNote = note == null ? "" : note.trim().replace("\n", " ");
        return "- [ ] " + cleanNote + "  (" + stamp + ")\n";
    }

    public static final String KAMI_HEADER =
            "Mexo ki Kami Note — JARVIS + Zeno\n"
            + "Voice se bolo: \"ye kami hai ...\" ya \"note karo ...\" — "
            + "sari kami yahan tareekh ke saath note hogi.\n\n";

    // ---------- Noise / fast / saaf screen ----------
    /** Noise kam karna default ON; setting se band ho sakta hai. */
    public static boolean noiseReduceDefault() { return true; }

    /** Saaf chat screen default: console panels chhupe, CONTROLS se khulein. */
    public static boolean cleanScreenDefault() { return true; }

    /** Chhota latency label, status me dikhane ke liye. */
    public static String latencyLabel(long millis) {
        if (millis < 0) return "";
        if (millis < 1000) return "⚡ " + millis + "ms";
        return "⚡ " + String.format(Locale.ROOT, "%.1fs", millis / 1000.0);
    }

    /**
     * Partial result par turant kaam shuru karne layak command?
     * Sirf pakke chhote command (ruko/mute/wake) — baaki final result par,
     * taaki aadhi baat par galat kaam na ho.
     */
    public static boolean partialFastCommand(String partial) {
        String s = clean(partial);
        if (s.isEmpty()) return false;
        return s.equals("ruko") || s.equals("ruk jao") || s.equals("chup karo")
                || s.equals("mute") || s.equals("mic band karo")
                || s.equals("system band karo");
    }

    /** System ON ki sachchai, app me saaf dikhane ke liye. */
    public static String wakeLimitText() {
        return "Sach ye hai: SYSTEM ON rahe to screen off par bhi "
                + "\"Hey Zeno\" / \"Hey Jarvis\" sunega. Vivo par battery "
                + "Unrestricted + Auto-start ON rakho, warna phone app ko "
                + "maar dega. App ko force-stop kar diya to nahi chalega, "
                + "aur phone poora band (power off) ho to koi app nahi chal "
                + "sakta. Battery thodi zyada lagegi.";
    }
}
