import com.mexo.jarvis.AppAutomation;

/** v8.7 app automation: AI prompt, download folder, confirm, labels. */
public class TestV13 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) { pass++; } else { fail++; System.out.println("FAIL: " + name); }
    }
    public static void main(String[] args) {
        AppAutomation.AiTask t = AppAutomation.parseAiTask(
                "open ChatGPT and create image dog");
        ok(t != null && t.app.equals("chatgpt") && t.image, "chatgpt image task");
        ok(t != null && t.prompt.contains("image of dog"), "english prompt dog: "
                + (t == null ? "null" : t.prompt));

        t = AppAutomation.parseAiTask("ChatGPT kholo aur dog ki image banao");
        ok(t != null && t.image && t.prompt.contains("dog"), "hinglish dog image");

        t = AppAutomation.parseAiTask("Gemini me ek billi ki photo banao");
        ok(t != null && t.app.equals("gemini") && t.prompt.contains("billi"),
                "gemini billi photo");

        t = AppAutomation.parseAiTask("Claude me ye likh ke bhej do hello");
        ok(t != null && !t.image && t.prompt.contains("hello"), "claude prompt");

        ok(AppAutomation.parseAiTask("ChatGPT kholo") == null,
                "sirf kholna AI task nahi");
        ok(AppAutomation.parseAiTask("youtube kholo") == null, "youtube AI nahi");

        ok("Dogs".equals(AppAutomation.parseDownloadFolder(
                "ab image download kar lo Dogs folder me save karo")),
                "Dogs folder");
        ok("My Pics".equals(AppAutomation.parseDownloadFolder(
                "photo download karo My Pics folder me")),
                "My Pics folder");
        ok("JARVIS".equals(AppAutomation.parseDownloadFolder(
                "image download kar lo")), "folder na ho to JARVIS");
        ok(AppAutomation.parseDownloadFolder("gaana chalao") == null,
                "download nahi to null");

        ok(Boolean.FALSE.equals(AppAutomation.parseConfirmSetting(
                "bina confirm bhejo")), "bina confirm setting");
        ok(Boolean.TRUE.equals(AppAutomation.parseConfirmSetting(
                "confirm karke bhejo")), "confirm setting");
        ok(AppAutomation.parseConfirmSetting("whatsapp kholo") == null,
                "confirm setting nahi");

        ok(Boolean.TRUE.equals(AppAutomation.parseYesNo("haan bhej do")), "haan");
        ok(Boolean.FALSE.equals(AppAutomation.parseYesNo("nahi mat bhejo")), "na");
        ok(AppAutomation.parseYesNo("kal milte hain") == null, "yesno null");

        ok("com.openai.chatgpt".equals(AppAutomation.knownPackage("chatgpt")),
                "chatgpt package");
        ok("com.google.android.apps.bard".equals(
                AppAutomation.knownPackage("gemini")), "gemini package");
        ok(AppAutomation.knownPackage("koiapp") == null, "anjaan package null");

        ok(AppAutomation.appMatchScore("ChatGPT", "chatgpt") == 2, "app pakka milan");
        ok(AppAutomation.appMatchScore("Google Gemini", "gemini") == 1,
                "app aadha milan");
        ok(AppAutomation.appMatchScore("WhatsApp", "chatgpt") == 0, "app milan nahi");

        ok(AppAutomation.looksLikeLoginOrCaptcha("Please sign in to continue"),
                "login pehchana");
        ok(AppAutomation.looksLikeLoginOrCaptcha("Enter verification code"),
                "otp pehchana");
        ok(!AppAutomation.looksLikeLoginOrCaptcha("Ask anything"), "aam screen nahi");

        ok(AppAutomation.isDownloadLabel("Download image"), "download label");
        ok(AppAutomation.isDownloadLabel("Save"), "save label");
        ok(!AppAutomation.isDownloadLabel("Share"), "share download nahi");
        ok(AppAutomation.isSendLabel("Send message"), "send label");
        ok(AppAutomation.isSendLabel("Generate"), "generate label");
        ok(!AppAutomation.isSendLabel("Mic"), "mic send nahi");

        System.out.println("TestV13: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
