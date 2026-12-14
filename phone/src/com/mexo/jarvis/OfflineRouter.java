package com.mexo.jarvis;

import java.util.Locale;

/**
 * Offline-first router (v4.1).
 * Mexo ka rule: API tabhi lage jab online jaankari/search ya AI samajh
 * chahiye. Baaki har kaam phone ke andar, bina API, turant.
 * Pure logic hai — bina Android ke unit test ho sakta hai.
 */
public final class OfflineRouter {

    public enum Route { OFFLINE, ONLINE }

    private OfflineRouter() { }

    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,;:]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (s.startsWith("jarvis ")) s = s.substring(7).trim();
        if (s.endsWith(" jarvis")) s = s.substring(0, s.length() - 7).trim();
        return s;
    }

    /** Greeting ka turant local jawab, warna null. API kabhi nahi. */
    public static String greetingReply(String raw) {
        String s = normalize(raw);
        switch (s) {
            case "hi": case "hii": case "hiii": case "hello": case "hey":
            case "namaste": case "namaskar": case "salaam": case "jarvis":
            case "hi sir": case "hello sir":
                return "Hello Sir. Boliye, kya karna hai?";
            case "kaise ho": case "kese ho": case "kya haal hai":
            case "kya hal hai": case "kaise hain aap": case "how are you":
                return "Main bilkul badhiya hoon, Sir. Aap batao, kya karna hai?";
            case "good morning": case "suprabhat":
                return "Good morning, Sir. Din ki shuruaat karte hain, boliye.";
            case "good evening":
                return "Good evening, Sir. Boliye, kya karna hai?";
            case "good night": case "shubh ratri":
                return "Good night, Sir. Aaram karo, main yahin hoon.";
            case "thank you": case "thanks": case "shukriya": case "dhanyavaad":
                return "Hamesha haazir hoon, Sir.";
            case "bye": case "alvida":
                return "Bye Sir. Jab zaroorat ho, bula lena.";
            default:
                return null;
        }
    }

    /** Creator ka pakka jawab, hamesha offline. API kabhi nahi. */
    public static final String CREATOR_REPLY =
            "Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.";

    /**
     * "Tumhe kisne banaya?" type sawaal ka turant local jawab, warna null.
     */
    public static String creatorReply(String raw) {
        String s = normalize(raw);
        if (s.isEmpty()) return null;
        boolean asksCreator =
                s.contains("kisne banaya") || s.contains("kisne banai")
                || s.contains("kon banaya") || s.contains("kaun banaya")
                || s.contains("kone banaya") || s.contains("creator")
                || s.contains("who made you") || s.contains("who created you")
                || s.contains("who built you") || s.contains("tumhe banaya")
                || s.contains("aapko banaya") || s.contains("tumhara malik")
                || s.contains("tumhara owner") || s.contains("owner kon")
                || s.contains("owner kaun") || s.contains("malik kon")
                || s.contains("malik kaun") || s.equals("mexo kon hai")
                || s.equals("mexo kaun hai") || s.equals("mexo who")
                || s.contains("mexo ne banaya");
        return asksCreator ? CREATOR_REPLY : null;
    }

    private static boolean has(String s, String... needles) {
        String padded = " " + s + " ";
        for (String n : needles) {
            if (padded.contains(n)) return true;
        }
        return false;
    }

    /**
     * Command kahan jayega.
     * OFFLINE = phone ke andar turant, API call zero.
     * ONLINE  = search/latest/AI samajh chahiye, tabhi API.
     */
    public static Route classify(String raw) {
        String s = normalize(raw);
        if (s.isEmpty()) return Route.OFFLINE;
        if (greetingReply(s) != null) return Route.OFFLINE;
        if (creatorReply(s) != null) return Route.OFFLINE;

        // --- v8.12: ye kaam asal me phone par hi hote the, lekin
        // router inhe ONLINE kehta tha. Ab sach: API zero. ---
        // Character switch, Zeno care/mood, mic, kami note
        if (DualCharacter.parseSwitch(raw, DualCharacter.DEFAULT_FEMALE_NAME) != null
                || Zeno.detectMood(s) != null
                || Zeno.jealousReply(s) != null
                || Zeno.isSorry(s) || Zeno.isGussaTrigger(s)
                || has(s, "mic mute", "mute karo", "mic band", "mic on",
                        "mic kholo", "sunna band", "ye kami hai", "kami note karo", "note karo",
                        "improvements")) {
            return Route.OFFLINE;
        }
        // Live screen: browser saamne kholna/scroll/back — page kholna
        // offline action hai, Gemini search-jawab alag cheez hai.
        if (LiveScreen.parse(s).action != LiveScreen.Action.NONE)
            return Route.OFFLINE;

        // --- v6.0 Ultron kaam ---
        // Screen dekh ke samajhna online (vision), screenshot lena offline.
        if (V6Engine.isScreenLook(s)) return Route.ONLINE;
        if (V6Engine.isScreenshot(s) || V6Engine.isSystemOn(s)
                || V6Engine.isSystemOff(s) || V6Engine.isWakePhrase(s)
                || V6Engine.improvementNote(s) != null
                || V6Engine.isImprovementList(s)
                || V6Engine.isFeatureRequest(s)
                || V6Engine.voiceChange(s) != null
                || V6Engine.isSchedulePost(s)
                || V6Engine.isScheduleList(s)
                || V6Engine.isScheduleCancel(s)
                || V6Engine.isPostHowTo(s)
                || V6Engine.parseSendTask(s) != null
                || has(s, "memory export", "memory import", "memory backup",
                        "meri pasand", "kal kya baat", "mera college",
                        "mera naam kya",
                        "call uthao", "haan uthao", "call kaato",
                        "accessibility", "system on", "system band")) {
            return Route.OFFLINE;
        }
        // --- v5.0 naye offline kaam (API bilkul nahi) ---
        if (V5Engine.modeFor(s) != null || V5Engine.recallQuery(s) != null
                || V5Engine.parseTimerSeconds(s) > 0
                || V5Engine.mediaAction(s) != null
                || V5Engine.parseFileCommand(s) != null
                || V5Engine.isNetworkCheck(s)
                || V5Engine.iotPreset(s) != null
                || V5Engine.isSentry(s)
                || V5Engine.parseWarp(s) != null
                || V5Engine.parseNewCommand(s) != null
                || V5Engine.isStatusBriefing(s)
                || V5Engine.isSuggestionAsk(s)
                || has(s, "clipboard saaf", "clipboard clear",
                        "test voice", "awaaz test", "voice test",
                        "kaunsa mode", "mode kya hai")) {
            return Route.OFFLINE;
        }
        // --- Pehle pakke OFFLINE kaam (API bilkul nahi) ---
        // Memory / shortcuts / routines / briefing ka local hissa
        if (has(s, "yaad rakho", "yaad rakhna", "kya yaad hai", "meri yaadein",
                "bhool jao", "saari yaad", "pichhli baatein", "shortcut",
                "jab main bolu", "routine", "tasks batao", "task list",
                "provider status", "kaunsa model", "engine status",
                "remote status", "face mode", "avatar dikhao", "reactor dikhao",
                "hud style", "voice preset", "awaaz badlo", "live voice",
                "live mode", "continuous listening", "lagatar suno",
                "wake word", "interrupt", "chup karo", "ruk jao")) {
            return Route.OFFLINE;
        }
        // Briefing: sirf local, jab tak khabar/mausam khaas taur par na maanga ho
        if (has(s, "briefing", "subah ki report", "aaj ki report",
                "din ki shuruaat")) {
            return has(s, "news", "khabar", "mausam", "weather", "latest")
                    ? Route.ONLINE : Route.OFFLINE;
        }
        // Phone ke haath wale kaam
        if (has(s, "torch", "flashlight", "flash light", "battery",
                "charge kitna", "charging", "volume", "alarm", "reminder",
                "yaad dilana", "yaad dila", "call karo", "call lagao",
                "phone karo", "phone lagao", "whatsapp", "telegram",
                "instagram", " sms", "email", " mail", "gmail",
                "message bhejo", "message karo", "msg bhejo",
                "photo lo", "camera kholo", "gallery", "photo chuno",
                "file kholo", "folder kholo", "madad", "help",
                "kya kar sakte", "kya kya kar", "system status",
                "phone status", "network status")) {
            // Photo/file ko SAMAJHNA online hai, sirf kholna offline.
            if (has(s, "ye kya hai", "yeh kya hai", "photo samjhao",
                    "file samjhao", "file analyze", "document samjhao")) {
                return Route.ONLINE;
            }
            return Route.OFFLINE;
        }
        // Time / date / din
        if (has(s, "time", "samay", "kitne baje", "baj rahe", "baje hain",
                "date", "tareekh", "tarikh", "aaj ka din", "din kya",
                "aaj kya hai")) {
            return Route.OFFLINE;
        }
        // YouTube gaana/search page kholna local action hai (API nahi)
        if (s.contains("youtube") || has(s, "gaana chalao", "gana chalao",
                "song chalao", "wahi gaana", "last song")) {
            return Route.OFFLINE;
        }
        // App kholna: "... kholo/open/chalao" wale imperative
        if (has(s, "kholo", "khol do", "open karo", "open kar do",
                "chalao", "chala do", "start karo", "band karo")
                && !has(s, "samjhao", "explain", "research", "summarize")) {
            return Route.OFFLINE;
        }
        // Clipboard sirf padhna offline; summarize/translate online
        if (s.contains("clipboard") || has(s, "copy kiya hua")) {
            return has(s, "summarize", "summary", "translate", "anuvad",
                    "correct", "theek karo", "grammar", "samjhao", "explain")
                    ? Route.ONLINE : Route.OFFLINE;
        }

        // --- ONLINE: latest/search/AI samajh ---
        if (has(s, "latest", "news", "khabar", "headlines", "mausam",
                "weather", "score", "price", "daam", "bhav", "rate kya",
                "research", "khoj karo", "summarize", "summary banao",
                "translate", "anuvad", "samjhao", "explain", "code banao",
                "code likho", "program banao", "script banao", "likh do",
                "essay", "kahani sunao", "joke sunao", "google search",
                "search karke", "online dekho", "internet par")) {
            return Route.ONLINE;
        }
        // General knowledge sawaal
        if (has(s, "kya hai", "kya hota", "kaun hai", "kaun tha", "kab hua",
                "kahan hai", "kyun", "kyu ", "kaise kaam", "kaise banta",
                "matlab kya", "meaning", "definition", "batao ki",
                "batao kya", "who is", "what is", "when did", "where is",
                "why ", "how does", "how to")) {
            return Route.ONLINE;
        }
        // Baaki sab general baat/sawaal -> AI (online)
        return Route.ONLINE;
    }

    public static boolean isOffline(String raw) {
        return classify(raw) == Route.OFFLINE;
    }

    public static String tag(Route route) {
        return route == Route.ONLINE ? "[ONLINE]" : "[OFFLINE]";
    }
}
