package com.mexo.jarvis;

import java.util.Locale;

/** Dual character: Male JARVIS/ULTRON + Female Zeno (default first).
 * Zeno ki personality alag file Zeno.java me hai (PC core/zeno.py barabar). */
public final class DualCharacter {
    public static final String MALE = "male";
    public static final String FEMALE = "female";
    public static final String DEFAULT_FEMALE_NAME = "Zeno";
    public static final String MALE_NAME = "ULTRON";

    private DualCharacter() {}

    public static String normalize(String raw) {
        if (raw == null) return FEMALE;
        String s = raw.toLowerCase(Locale.ROOT);
        if (s.contains("female") || s.contains("miss") || s.contains("ladki")
                || s.contains("girl")) return FEMALE;
        if (s.contains("male") || s.contains("jarvis") || s.contains("ultron")
                || s.contains("ladka") || s.contains("boy")) return MALE;
        return FEMALE;
    }

    /** Switch command parse: return MALE/FEMALE, "toggle", or null. */
    public static String parseSwitch(String raw, String femaleName) {
        if (raw == null) return null;
        String s = " " + raw.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,]", " ").replaceAll("\\s+", " ").trim() + " ";
        String fn = (femaleName == null || femaleName.trim().isEmpty()
                ? DEFAULT_FEMALE_NAME : femaleName.trim())
                .toLowerCase(Locale.ROOT);
        boolean wantsSwitch = s.contains(" bulao ") || s.contains(" bula ")
                || s.contains(" badlo ") || s.contains(" badal ")
                || s.contains(" switch ") || s.contains(" lao ")
                || s.contains(" aao ") || s.contains(" character ");
        if (s.contains(" character badlo ") || s.contains(" character badal ")
                || s.contains(" switch character ") || s.contains(" dusra character ")) {
            return "toggle";
        }
        if (!wantsSwitch) return null;
        if (s.contains(" " + fn + " ") || s.contains(" miss mexo ") || s.contains(" zeno ")
                || s.contains(" miss ") || s.contains(" female ")
                || s.contains(" ladki ")) return FEMALE;
        if (s.contains(" jarvis ") || s.contains(" ultron ")
                || s.contains(" male ") || s.contains(" ladka ")) return MALE;
        return null;
    }

    public static boolean isFemale(String character) {
        return FEMALE.equals(normalize(character));
    }

    public static String displayName(String character, String femaleName) {
        if (isFemale(character)) {
            // Migration: purana default "Love" tha, ab "Zeno". User ka
            // khud rakha naam bachega.
            if (femaleName == null || femaleName.trim().isEmpty()
                    || "love".equalsIgnoreCase(femaleName.trim())) {
                return DEFAULT_FEMALE_NAME;
            }
            return femaleName.trim();
        }
        return MALE_NAME;
    }

    /** Zeno personality jawab — asal dimaag Zeno.java me hai. */
    public static String careReply(String raw, String femaleName) {
        return Zeno.reply(raw, femaleName, 0, null);
    }

    public static String switchReply(String character, String femaleName) {
        if (isFemale(character)) {
            return "Main aa gayi, Mexo. Main " + displayName(FEMALE, femaleName)
                    + " hu, aapki care karne wali. Batao, kya karna hai?";
        }
        return "ULTRON online hai, Sir. Mexo ka system taiyaar hai. Boliye, kya karna hai?";
    }

    public static String greeting(String character, String femaleName) {
        if (isFemale(character)) {
            return "Hello Mexo, main " + displayName(FEMALE, femaleName)
                    + " hu. Kaise ho aap? Main aapki har baat yaad rakhti hu.";
        }
        return "Ready, Sir. ULTRON system online hai. Boliye, kya karna hai?";
    }

    /** Common fact dono ko pata ho sakta hai (college/naam). */
    public static boolean isCommonFact(String fact) {
        if (fact == null) return false;
        String s = fact.toLowerCase(Locale.ROOT);
        return s.contains("college") || s.contains("mera naam")
                || s.contains("main mexo") || s.contains("mexo hai")
                || s.contains("btech") || s.contains("lucknow");
    }

    private static boolean contains(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }
}
