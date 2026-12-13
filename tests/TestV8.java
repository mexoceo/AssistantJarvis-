import com.mexo.jarvis.DualCharacter;
import com.mexo.jarvis.OfflineRouter;
import com.mexo.jarvis.PcMirror;

/** v8.0 PC Mirror tests: setup key, panels, 23 actions, dual character. */
public class TestV8 {
    static int pass = 0, fail = 0;

    static void ok(boolean cond, String name) {
        if (cond) { pass++; }
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        // Setup screen (PC jaisi)
        ok(PcMirror.setupMessage("Love").contains("Mexo, pehle apni Gemini API key"),
                "setup message Love");
        ok(PcMirror.setupMessage("").contains("Love"), "setup default naam");
        ok(PcMirror.validateKey("") != null, "khaali key reject");
        ok(PcMirror.validateKey(null) != null, "null key reject");
        ok(PcMirror.validateKey("chhoti") != null, "chhoti key reject");
        ok(PcMirror.validateKey("AIzaSyD1234567890abcdefghij") == null, "sahi key pass");
        ok(PcMirror.validateKey("AIza SyD1234567890abcdefghij") != null, "space wali reject");
        // Masking: poori key kabhi nahi dikhti
        String st = PcMirror.keyStatus("AIzaSyD1234567890abcdWXYZ");
        ok(st.contains("WXYZ") && !st.contains("AIzaSyD"), "mask sirf aakhri 4");
        ok(PcMirror.keyStatus("").equals("Key nahi hai"), "key nahi status");
        ok(PcMirror.keyStatus(null).equals("Key nahi hai"), "null status");

        // Panels PC jaise
        ok(PcMirror.PANELS.length == 8, "8 panels");
        boolean hasTelemetry = false, hasActivity = false, hasFile = false, hasCmd = false;
        for (String p : PcMirror.PANELS) {
            if (p.equals("SYSTEM TELEMETRY")) hasTelemetry = true;
            if (p.equals("ACTIVITY LOG")) hasActivity = true;
            if (p.equals("FILE UPLOAD")) hasFile = true;
            if (p.equals("COMMAND INPUT")) hasCmd = true;
        }
        ok(hasTelemetry && hasActivity && hasFile && hasCmd, "PC panel headings");

        // 23 actions
        ok(PcMirror.actionCount() == 23, "23 actions");
        ok(PcMirror.actionListText().contains("23"), "action list count");
        // Har action ka phone barabar + route hai
        boolean allMapped = true;
        for (String[] a : PcMirror.ACTIONS) {
            if (a[1] == null || a[1].isEmpty()) allMapped = false;
            if (!a[2].equals("OFFLINE") && !a[2].equals("ONLINE")) allMapped = false;
        }
        ok(allMapped, "sab actions mapped");

        // Naye PC commands parse + route
        ok("flight_finder".equals(PcMirror.parseAction("Delhi se Mumbai flight dhundho")), "flight parse");
        ok("ONLINE".equals(PcMirror.routeOf("flight_finder")), "flight online");
        ok("game_updater".equals(PcMirror.parseAction("game update check karo")), "game update parse");
        ok("notifications".equals(PcMirror.parseAction("notifications padho")), "notification parse");
        ok("account_helper".equals(PcMirror.parseAction("password bhool gaya")), "account parse");
        ok("dev_agent".equals(PcMirror.parseAction("ye code samjhao")), "dev parse");
        ok("api_key_settings".equals(PcMirror.parseAction("api key settings kholo")), "api key parse");
        ok("action_list".equals(PcMirror.parseAction("actions batao")), "action list parse");
        ok(PcMirror.parseAction("battery kitni hai") == null, "purana command purane raaste");

        // Female pehle + switch + care (regression)
        ok(DualCharacter.isFemale(null), "female default");
        ok(DualCharacter.isFemale("female"), "female config");
        ok("Love".equals(DualCharacter.DEFAULT_FEMALE_NAME), "naam Love");
        ok(DualCharacter.MALE.equals(DualCharacter.parseSwitch("Jarvis ko bulao", "Love")), "switch male");
        ok(DualCharacter.FEMALE.equals(DualCharacter.parseSwitch("Love ko bulao", "Love")), "switch female");
        ok(DualCharacter.careReply("aaj bahut thak gaya hu", "Love") != null, "care reply");

        // Offline-first regression: offline par API nahi
        ok(OfflineRouter.classify("battery kitni hai") == OfflineRouter.Route.OFFLINE, "battery offline");
        ok(OfflineRouter.classify("aaj ki latest news batao") == OfflineRouter.Route.ONLINE, "news online");
        ok(OfflineRouter.creatorReply("tumhe kisne banaya") != null
                && OfflineRouter.creatorReply("tumhe kisne banaya").contains("Mexo"),
                "creator Mexo");

        System.out.println("TestV8: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
