package com.mexo.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * App automation command samajhna (shudh logic, unit test hota hai):
 *  - "ChatGPT kholo aur dog ki image banao" -> AI app + English prompt
 *  - "Gemini me ek billi ki photo banao"
 *  - "ab image download kar lo, Dogs folder me save karo" -> folder
 *  - "bina confirm bhejo" / "confirm karke bhejo" -> final-send setting
 * Asal kaam UltronAccessibilityService + MainActivity karte hain.
 */
public final class AppAutomation {
    private AppAutomation() { }

    public static final class AiTask {
        public final String app;      // bola gaya app naam (chhota akshar)
        public final String prompt;   // app me likha jaane wala prompt
        public final boolean image;   // image banani hai?
        public AiTask(String app, String prompt, boolean image) {
            this.app = app; this.prompt = prompt; this.image = image;
        }
    }

    /** Jaane-pehchane AI apps ke package (naam -> package). */
    public static String knownPackage(String app) {
        if (app == null) return null;
        String a = app.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        switch (a) {
            case "chatgpt": case "chatgptapp": return "com.openai.chatgpt";
            case "gemini": case "googlegemini":
                return "com.google.android.apps.bard";
            case "claude": return "com.anthropic.claude";
            case "perplexity": return "ai.perplexity.app.android";
            case "copilot": case "microsoftcopilot":
                return "com.microsoft.copilot";
            case "metaai": return "com.facebook.stella";
            case "grok": return "ai.x.grok";
            case "deepseek": return "com.deepseek.chat";
            case "poe": return "com.poe.android";
            case "leonardo": return "ai.leonardo.leonardo";
            case "whatsapp": return "com.whatsapp";
            case "telegram": return "org.telegram.messenger";
            case "instagram": return "com.instagram.android";
            case "gmail": return "com.google.android.gm";
            default: return null;
        }
    }

    private static String clean(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT)
                .replaceAll("[\"']", " ").replaceAll("\\s+", " ").trim();
    }

    private static boolean isImageAsk(String s) {
        return s.contains("image") || s.contains("photo") || s.contains("tasveer")
                || s.contains("picture") || s.contains("drawing")
                || s.contains("poster") || s.contains("wallpaper");
    }

    /** Image ka vishay nikalo: "dog ki image banao" -> "dog". */
    static String imageSubject(String s) {
        String t = " " + s + " ";
        t = t.replaceAll("\\b(create|make|generate|banao|bana|do|karo|kar|"
                + "image|photo|tasveer|picture|drawing|poster|wallpaper|"
                + "ki|ka|ke|ek|a|an|the|of|please|jarvis|zeno|mujhe|mere|"
                + "liye|chahiye|wala|wali)\\b", " ");
        t = t.replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? "a beautiful scene" : t;
    }

    public static String buildPrompt(String ask, boolean image) {
        String s = clean(ask);
        if (image) {
            return "Create an image of " + imageSubject(s)
                    + ", high quality, detailed";
        }
        String t = s.replaceAll("^(prompt likho|likh ke bhej do|likho|"
                + "poochho|pucho|ask)\\s+", "").trim();
        return t.isEmpty() ? s : t;
    }

    /**
     * AI app me prompt bhejne wala command pehchano, nahi to null.
     * "open chatgpt and create image dog"
     * "chatgpt kholo aur dog ki image banao"
     * "gemini me billi ki photo banao"
     * "claude me ye likh ke bhej do ..."
     */
    public static AiTask parseAiTask(String cmd) {
        String s = clean(cmd);
        if (s.isEmpty()) return null;
        String[] apps = {"chatgpt", "gemini", "claude", "perplexity",
                "copilot", "meta ai", "grok", "deepseek", "poe", "leonardo"};
        String app = null;
        int appAt = -1;
        for (String a : apps) {
            int i = s.indexOf(a);
            if (i >= 0 && (appAt < 0 || i < appAt)) { app = a; appAt = i; }
        }
        if (app == null) return null;
        String rest = s.substring(appAt + app.length()).trim();
        rest = rest.replaceAll("^(kholo|khol do|open karo|open|chalao|"
                + "me|mein|par|pe|aur|and|,)+\\s*", "").trim();
        // Sirf app kholna hai, kaam nahi bola -> ye task nahi
        if (rest.isEmpty() || rest.equals("kholo") || rest.equals("open")) {
            return null;
        }
        boolean image = isImageAsk(rest);
        boolean ask = image || rest.contains("likh") || rest.contains("bhej")
                || rest.contains("pooch") || rest.contains("puch")
                || rest.contains("ask") || rest.contains("prompt")
                || rest.contains("banao") || rest.contains("bana do");
        if (!ask) return null;
        return new AiTask(app, buildPrompt(rest, image), image);
    }

    /**
     * "ab image download kar lo Dogs folder me save karo" -> "Dogs".
     * Folder na bola ho to "JARVIS". Download command na ho to null.
     */
    public static String parseDownloadFolder(String cmd) {
        String s = clean(cmd);
        boolean dl = (s.contains("download") || s.contains("save kar")
                || s.contains("save karo") || s.contains("gallery me"))
                && (s.contains("image") || s.contains("photo")
                    || s.contains("tasveer") || s.contains("picture")
                    || s.contains("download"));
        if (!dl) return null;
        Matcher m = Pattern.compile(
                "([a-z0-9][a-z0-9 _-]{0,28}?)\\s+(folder|foldar)\\b").matcher(s);
        if (m.find()) {
            String f = m.group(1).trim();
            for (int i = 0; i < 6; i++) {
                String g = f.replaceAll("^(?:ab|image|photo|download|kar|lo|"
                        + "karo|save|me|mein|is|us|mere|meri|aur)\\s+", "");
                if (g.equals(f)) break;
                f = g;
            }
            f = f
                    .replaceAll("^(?:ab|image|photo|download|kar|lo|karo|save|"
                            + "me|mein|is|us|mere|meri|aur)\\s+", "")
                    .replaceAll("\\s+(me|mein)$", "").trim();
            // Aakhri shabd hi folder ka naam rakho agar lamba ho
            String[] parts = f.split("\\s+");
            if (parts.length > 2) f = parts[parts.length - 2] + " "
                    + parts[parts.length - 1];
            if (!f.isEmpty() && !f.equals("image") && !f.equals("photo")) {
                return capitalize(f);
            }
        }
        return "JARVIS";
    }

    private static String capitalize(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split("\\s+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) b.append(w.substring(1));
        }
        return b.toString();
    }

    /**
     * Final-send confirm setting voice se:
     * true = confirm karke bhejo, false = bina confirm, null = ye command nahi.
     */
    public static Boolean parseConfirmSetting(String cmd) {
        String s = clean(cmd);
        if (s.contains("bina confirm") || s.contains("bina poochhe")
                || s.contains("bina puche") || s.contains("seedha bhej")
                || s.contains("direct bhej")) {
            return Boolean.FALSE;
        }
        if ((s.contains("confirm") || s.contains("poochh ke")
                || s.contains("puch ke")) && s.contains("bhej")) {
            return Boolean.TRUE;
        }
        return null;
    }

    /** Haan/na jawab pehchano (confirm ke liye). null = samajh nahi aaya. */
    public static Boolean parseYesNo(String cmd) {
        String s = " " + clean(cmd) + " ";
        if (s.contains(" nahi ") || s.contains(" mat ") || s.contains(" ruk")
                || s.contains(" cancel") || s.contains(" no ")) {
            return Boolean.FALSE;
        }
        if (s.contains(" haan") || s.contains(" ha ") || s.contains(" yes")
                || s.contains(" bhej do") || s.contains(" kar do")
                || s.contains(" theek hai") || s.contains(" ok")) {
            return Boolean.TRUE;
        }
        return null;
    }

    /** App naam milan score: 2 pakka, 1 aadha, 0 nahi. */
    public static int appMatchScore(String label, String needle) {
        if (label == null || needle == null) return 0;
        String l = label.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        String n = needle.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (l.equals(n)) return 2;
        if (l.contains(n) || n.contains(l)) return 1;
        return 0;
    }

    /** Screen par login/CAPTCHA dikhe to rukna hai — shabd pehchano. */
    public static boolean looksLikeLoginOrCaptcha(String screenText) {
        if (screenText == null) return false;
        String s = screenText.toLowerCase(Locale.ROOT);
        return s.contains("captcha") || s.contains("verify you are human")
                || s.contains("sign in") || s.contains("log in")
                || s.contains("login") || s.contains("otp")
                || s.contains("verification code");
    }

    /** Download/save button ka label pehchano. */
    public static boolean isDownloadLabel(String label) {
        if (label == null) return false;
        String s = label.toLowerCase(Locale.ROOT).trim();
        return s.equals("download") || s.contains("download image")
                || s.contains("save image") || s.equals("save")
                || s.contains("save to") || s.contains("download karo");
    }

    /** Bhejne/generate button ka label pehchano (AI apps). */
    public static boolean isSendLabel(String label) {
        if (label == null) return false;
        String s = label.toLowerCase(Locale.ROOT).trim();
        return s.equals("send") || s.contains("send message")
                || s.equals("generate") || s.contains("generate image")
                || s.equals("submit") || s.equals("bhejo")
                || s.contains("send prompt");
    }
}
