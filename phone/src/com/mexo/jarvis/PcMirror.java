package com.mexo.jarvis;

import java.util.Locale;

/**
 * v8.0 PC Mirror: PC Full package (Mark-LIV base) ka look, layout, naam
 * aur flow phone par. Ye pure logic hai taaki unit test ho sake —
 * API key setup validation/masking, panel headings, aur PC ke 23 actions
 * ka phone barabar mapping.
 */
public final class PcMirror {

    private PcMirror() {}

    // ---------------- API key setup (PC jaisa) ----------------

    /** PC setup screen par Zeno ka message. */
    public static String setupMessage(String femaleName) {
        String name = (femaleName == null || femaleName.trim().isEmpty()
                || "love".equalsIgnoreCase(femaleName.trim()))
                ? "Zeno" : femaleName.trim();
        return "Mexo, pehle apni Gemini API key Settings me dal do. "
                + "Main " + name + " hu, key dalte hi main aap se baat karungi.";
    }

    /** Key theek lagti hai ya nahi. Asal check Gemini jawab se hoga. */
    public static String validateKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            return "Key khaali hai, Mexo. Gemini API key paste karo.";
        }
        String k = key.trim();
        if (k.length() < 20) {
            return "Ye key bahut chhoti lag rahi hai, Mexo. Poori key paste karo.";
        }
        if (k.contains(" ") || k.contains("\n")) {
            return "Key me beech me khaali jagah hai, Mexo. Sirf key paste karo.";
        }
        return null; // theek hai
    }

    /** Status line: key kabhi poori nahi dikhti, sirf aakhri 4 akshar. */
    public static String keyStatus(String key) {
        if (key == null || key.trim().isEmpty()) return "Key nahi hai";
        String k = key.trim();
        String tail = k.length() <= 4 ? k : k.substring(k.length() - 4);
        return "Key lagi hai ••••••••" + tail;
    }

    // ---------------- Panel headings (PC jaise) ----------------

    public static final String[] PANELS = {
            "SYSTEM TELEMETRY", "STATUS", "MEMORY / SKILLS",
            "TASKS / ROUTINES", "BRIEFING", "ACTIVITY LOG",
            "FILE UPLOAD", "COMMAND INPUT"
    };

    // ---------------- PC ke 23 actions, phone barabar ----------------

    /** Har action: PC naam | phone barabar | route (OFFLINE/ONLINE). */
    public static final String[][] ACTIONS = {
            {"browser_control", "Browser kholo/search", "OFFLINE"},
            {"computer_control", "Phone control (app/tap accessibility)", "OFFLINE"},
            {"computer_settings", "Volume/brightness/DND settings", "OFFLINE"},
            {"social_manager", "Instagram/Telegram/WhatsApp", "OFFLINE"},
            {"send_message", "Message bhejo", "OFFLINE"},
            {"screen_processor", "Screen dekho (vision)", "ONLINE"},
            {"file_controller", "File dhundho/delete/undo", "OFFLINE"},
            {"file_processor", "File/zip/video padho", "ONLINE"},
            {"reminder", "Reminder/alarm", "OFFLINE"},
            {"weather_report", "Mausam batao", "ONLINE"},
            {"youtube_video", "YouTube gaana/video", "OFFLINE"},
            {"code_helper", "Code helper", "ONLINE"},
            {"dev_agent", "Dev madad/code samjhao", "ONLINE"},
            {"flight_finder", "Flight search", "ONLINE"},
            {"game_updater", "Game/app update check", "OFFLINE"},
            {"desktop", "Home screen/app drawer", "OFFLINE"},
            {"notifications", "Notifications padho", "OFFLINE"},
            {"account_helper", "Account madad", "OFFLINE"},
            {"open_app", "Koi bhi app kholo", "OFFLINE"},
            {"proactive", "Briefing/suggestion", "OFFLINE"},
            {"background_monitor", "System ON background sunna", "OFFLINE"},
            {"system_monitor", "Battery/RAM/storage/network", "OFFLINE"},
            {"web_search", "Online search/news", "ONLINE"},
    };

    public static int actionCount() { return ACTIONS.length; }

    /**
     * Command se PC action pehchano. Return action naam ya null.
     * Sirf naye/PC-naam wale command yahan pakde jate hain; purane
     * command purane raaste se hi chalte hain.
     */
    public static String parseAction(String raw) {
        if (raw == null) return null;
        String s = " " + raw.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,]", " ").replaceAll("\\s+", " ").trim() + " ";
        if (has(s, "flight", "udaan", "plane ticket", "hawai jahaz")) return "flight_finder";
        if (has(s, "game update", "app update", "update check", "updates check",
                "game updater")) return "game_updater";
        if (has(s, "notification padho", "notifications padho", "notification batao",
                "notifications batao", "notification sunao")) return "notifications";
        if (has(s, "account madad", "account help", "account helper",
                "password bhool", "login nahi ho")) return "account_helper";
        if (has(s, "dev agent", "dev madad", "project samjhao", "code samjhao",
                "bug fix karo", "error fix")) return "dev_agent";
        if (has(s, "social manager", "social media kholo", "social kholo")) return "social_manager";
        if (has(s, "desktop dikhao", "home screen", "home kholo")) return "desktop";
        if (has(s, "system monitor", "system status", "phone status",
                "system ki haalat")) return "system_monitor";
        if (has(s, "api key settings", "api key dalo", "key settings",
                "gemini key")) return "api_key_settings";
        if (has(s, "actions batao", "features batao", "pc wale feature",
                "kya kya kar sakte")) return "action_list";
        return null;
    }

    public static String routeOf(String action) {
        if (action == null) return "OFFLINE";
        for (String[] a : ACTIONS) if (a[0].equals(action)) return a[2];
        return "OFFLINE";
    }

    /** Saare actions ki list bolne/likhne ke liye. */
    public static String actionListText() {
        StringBuilder sb = new StringBuilder();
        sb.append("PC wale ").append(ACTIONS.length)
                .append(" actions phone par bhi hain, Mexo:\n");
        for (String[] a : ACTIONS) {
            sb.append("• ").append(a[1]).append(" [").append(a[2]).append("]\n");
        }
        sb.append("Offline kaam bina API, online sirf search/news/mausam par.");
        return sb.toString();
    }

    private static boolean has(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }
}
