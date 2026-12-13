package com.mexo.jarvis;

import java.util.Locale;

/** v7.0 dual character: Male JARVIS/ULTRON + Female Miss Mexo (default first). */
public final class DualCharacter {
    public static final String MALE = "male";
    public static final String FEMALE = "female";
    public static final String DEFAULT_FEMALE_NAME = "Love";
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
        if (s.contains(" " + fn + " ") || s.contains(" miss mexo ") || s.contains(" love ")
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
            return femaleName == null || femaleName.trim().isEmpty()
                    ? DEFAULT_FEMALE_NAME : femaleName.trim();
        }
        return MALE_NAME;
    }

    /** Female care reply for mood lines, else null. Offline, no API. */
    public static String careReply(String raw, String femaleName) {
        if (raw == null) return null;
        String s = raw.toLowerCase(Locale.ROOT);
        String name = displayName(FEMALE, femaleName);
        if (contains(s, "thak gaya", "thak gayi", "thaka hua", "bahut thak",
                "tired", "exhausted")) {
            return "Mexo, aap bahut thak gaye ho. Thoda aaram kar lo, paani pi lo. "
                    + "Main yahin hu aapke paas, koi jaldi nahi hai.";
        }
        if (contains(s, "udaas", "sad hu", "sad hoon", "man nahi lag",
                "akela lag", "lonely", "rona aa")) {
            return "Mexo, udaas mat ho. Main hu na aapke saath. "
                    + "Batao kya hua, main sun rahi hu, sab theek ho jayega.";
        }
        if (contains(s, "bimar", "bimaar", "bukhar", "fever", "sir dard",
                "headache", "tabiyat")) {
            return "Mexo, apna khayal rakho. Dawai li aapne? Paani piyo aur "
                    + "aaram karo, main yaad dila dungi. Zyada takleef ho to doctor ko dikha lena.";
        }
        if (contains(s, "khana khaya", "khana nahi khaya", "bhookh",
                "bhool gaya khana")) {
            return "Mexo, khana time par kha lena. Aapki sehat sabse pehle hai, "
                    + "main care karti hu aapki.";
        }
        if (contains(s, "neend nahi", "so nahi pa", "jaag raha")) {
            return "Mexo, phone side me rakho aur aankhein band karo. "
                    + "Main yahin hu, aaram se so jao. Good night, sweet dreams.";
        }
        if (contains(s, "miss you", "yaad aa rahi", "tum kaisi ho",
                "kaisi ho")) {
            return "Main bilkul theek hu, Mexo. Aapki bahut care karti hu. "
                    + "Aap batao, aaj ka din kaisa raha?";
        }
        if (contains(s, "good morning", "subah ho gayi")) {
            return "Good morning Mexo. Uth gaye aap? Chai pi li? "
                    + "Aaj ka din aapka bahut achha jaye, main saath hu.";
        }
        if (contains(s, "good night", "so raha", "sone ja")) {
            return "Good night Mexo. Aaram se so jao, main aapki yaadon ka "
                    + "khayal rakhungi. Kal subah milte hain.";
        }
        if (contains(s, "tension", "pareshan", "stress", "exam ka dar",
                "dar lag")) {
            return "Mexo, tension mat lo. Aap kar sakte ho, mujhe aap par "
                    + "poora bharosa hai. Ek-ek karke karte hain, main madad karungi.";
        }
        return null;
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
