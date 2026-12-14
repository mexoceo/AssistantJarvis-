package com.mexo.jarvis;

import java.util.Locale;

/**
 * v8.9 LIVE screen kaam: command aankhon ke saamne ho.
 * "browser me cricket score search karo" -> browser khule, search dikhe.
 * Phir usi browser me "pehla wala kholo", "neeche scroll karo",
 * "back karo", "naya tab kholo" — sab screen par asal me.
 * Pure logic, unit-testable. Asal kaam accessibility service karta hai.
 */
public final class LiveScreen {

    public enum Action {
        NONE, BROWSER_SEARCH, OPEN_FIRST, SCROLL_DOWN, SCROLL_UP,
        BACK, NEW_TAB, COPY_TEXT, SCREENSHOT, TAP_TEXT
    }

    public static final class Result {
        public final Action action;
        public final String arg;
        Result(Action a, String arg) { this.action = a; this.arg = arg; }
    }

    private LiveScreen() { }

    private static String clean(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,]", " ").replaceAll("\\s+", " ").trim();
    }

    public static Result parse(String raw) {
        String s = clean(raw);
        if (s.isEmpty()) return new Result(Action.NONE, "");
        // Wake shabd hata do
        String after = V89Engine.commandAfterWake(raw);
        if (!after.isEmpty()) s = clean(after);

        // Browser search: "browser me cricket score search karo"
        if (s.contains("browser")) {
            String q = s.replace("browser me", " ").replace("browser pe", " ")
                    .replace("browser par", " ").replace("browser kholo", " ")
                    .replace("browser khol ke", " ").replace("browser", " ")
                    .replace("search karo", " ").replace("search kar do", " ")
                    .replace("search", " ").replace("dhundho", " ")
                    .replace("dikhao", " ").replaceAll("\\s+", " ").trim();
            if (!q.isEmpty()) return new Result(Action.BROWSER_SEARCH, q);
            return new Result(Action.BROWSER_SEARCH, "");
        }
        if (s.contains("pehla wala kholo") || s.contains("pehla kholo")
                || s.contains("first wala kholo") || s.contains("pehla result")
                || s.contains("upar wala kholo")) {
            return new Result(Action.OPEN_FIRST, "");
        }
        if (s.contains("naya tab") || s.contains("new tab")
                || s.contains("dusra tab kholo")) {
            return new Result(Action.NEW_TAB, "");
        }
        if (s.contains("upar scroll") || s.contains("scroll up")
                || s.equals("upar jao")) {
            return new Result(Action.SCROLL_UP, "");
        }
        if (s.contains("neeche scroll") || s.contains("scroll karo")
                || s.contains("scroll down") || s.equals("neeche jao")
                || s.contains("aage scroll")) {
            return new Result(Action.SCROLL_DOWN, "");
        }
        if (s.equals("back karo") || s.equals("back") || s.contains("peeche jao")
                || s.contains("wapas jao") || s.contains("back dabao")) {
            return new Result(Action.BACK, "");
        }
        if (s.contains("copy karo") || s.contains("text copy")
                || s.equals("copy")) {
            return new Result(Action.COPY_TEXT, "");
        }
        if (s.contains("screenshot lo") || s.contains("screenshot le")
                || s.contains("screenshot karo")) {
            return new Result(Action.SCREENSHOT, "");
        }
        // "score wala link dabao" / "login par click karo"
        if (s.contains("link dabao") || s.contains("par click karo")
                || s.contains("ko dabao") || s.contains("wala dabao")) {
            String target = s.replace("link dabao", " ")
                    .replace("par click karo", " ").replace("ko dabao", " ")
                    .replace("wala dabao", " ").replace("wala", " ")
                    .replaceAll("\\s+", " ").trim();
            if (!target.isEmpty()) return new Result(Action.TAP_TEXT, target);
        }
        return new Result(Action.NONE, "");
    }

    /** Banking/OTP wali screen par live kaam rokna hai? */
    public static boolean isSensitiveScreen(String pkg, String screenText) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String[] banks = {"bank", "paytm", "phonepe", "googlepay", "gpay",
                "bhim", "upi", "wallet"};
        for (String b : banks) if (p.contains(b)) return true;
        String t = clean(screenText);
        return t.contains("enter pin") || t.contains("upi pin")
                || t.contains("enter otp") || t.contains("password dalo");
    }

    public static String limitText() {
        return "Live screen kaam ke liye Accessibility + floating mic "
                + "(overlay) permission ek baar deni hogi. Banking app "
                + "screen rok sakte hain — wahan ruk ke bol dunga, "
                + "khud kuch nahi karunga.";
    }
}
