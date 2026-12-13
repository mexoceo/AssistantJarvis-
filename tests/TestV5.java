import com.mexo.jarvis.OfflineRouter;
import com.mexo.jarvis.V5Engine;
import java.util.Arrays;
import java.util.List;

/** v5.0 unit tests — pure logic, bina Android. Chalao: bash tests/run_tests.sh */
public class TestV5 {
    static int pass = 0, fail = 0;

    static void check(String name, boolean cond) {
        if (cond) { pass++; System.out.println("PASS " + name); }
        else { fail++; System.out.println("FAIL " + name); }
    }

    static void offline(String cmd) {
        check("OFFLINE route: " + cmd, OfflineRouter.isOffline(cmd));
    }

    static void online(String cmd) {
        check("ONLINE route: " + cmd, !OfflineRouter.isOffline(cmd));
    }

    public static void main(String[] args) {
        // --- Workspace modes ---
        check("coding mode", "coding".equals(V5Engine.modeFor("coding mode chalao").id));
        check("gaming mode", "gaming".equals(V5Engine.modeFor("gaming mode on karo").id));
        check("padhai mode", "padhai".equals(V5Engine.modeFor("padhai mode lagao").id));
        check("chill mode", "chill".equals(V5Engine.modeFor("chill mode").id));
        check("security mode", "security".equals(V5Engine.modeFor("security mode chalao").id));
        check("normal mode", "normal".equals(V5Engine.modeFor("normal mode par aao").id));
        check("mode nahi to null", V5Engine.modeFor("gaana chalao") == null);
        offline("coding mode chalao");
        offline("padhai mode lagao");
        offline("kaunsa mode chal raha hai");

        // --- Cerebro semantic recall ---
        List<String> mem = Arrays.asList(
                "Mera college Bansal Institute Lucknow me hai",
                "Mummy ka birthday 5 May ko hai",
                "Mujhe Arijit Singh ke gaane pasand hain",
                "College me AI ML branch hai meri");
        List<String> hits = V5Engine.semanticRecall("college kahan hai", mem, 3);
        check("recall college hit", !hits.isEmpty()
                && hits.get(0).toLowerCase().contains("college")
                && hits.toString().contains("Bansal"));
        check("recall birthday hit",
                V5Engine.semanticRecall("mummy birthday kab", mem, 1)
                        .get(0).contains("5 May"));
        check("recall khali query", V5Engine.semanticRecall("", mem, 3).isEmpty());
        check("recallQuery parse",
                "college".equals(V5Engine.recallQuery("recall karo college")));
        check("connections mile",
                V5Engine.connections(mem.get(0), mem).contains("college"));
        offline("recall karo college");

        // --- Chronos ---
        check("suggestion battery",
                V5Engine.suggestion(14, 10, 0, "normal").contains("charger"));
        check("suggestion raat",
                V5Engine.suggestion(23, 80, 0, "normal").contains("So jao"));
        check("suggestion tasks",
                V5Engine.suggestion(14, 80, 2, "normal").contains("task"));
        check("status briefing pehchan", V5Engine.isStatusBriefing("status briefing batao"));
        check("suggestion ask pehchan", V5Engine.isSuggestionAsk("aage kya karu"));
        offline("status briefing batao");
        offline("aage kya karu");

        // --- Voice warp ---
        check("warp pitch gehri", V5Engine.warpPitch(100) < V5Engine.warpPitch(0));
        check("warp parse number", V5Engine.parseWarp("voice warp 80 karo") == 80);
        check("warp parse zyada", V5Engine.parseWarp("awaaz aur gehri karo") == 90);
        check("warp nahi to null", V5Engine.parseWarp("gaana chalao") == null);
        offline("voice warp 80 karo");
        offline("test voice sunao");

        // --- Media ---
        check("media next", "next".equals(V5Engine.mediaAction("agla gaana chalao")));
        check("media pause", "pause".equals(V5Engine.mediaAction("gaana roko")));
        check("media previous", "previous".equals(V5Engine.mediaAction("pichhla gaana")));
        check("media play", "play".equals(V5Engine.mediaAction("music chalao")));
        offline("agla gaana chalao");
        offline("gaana roko");

        // --- Quick timer ---
        check("timer 5 minute", V5Engine.parseTimerSeconds("5 minute ka timer lagao") == 300);
        check("timer 1 ghanta 30 minute",
                V5Engine.parseTimerSeconds("1 ghanta 30 minute ka timer") == 5400);
        check("timer 45 second", V5Engine.parseTimerSeconds("45 second ka timer") == 45);
        check("timer nahi to -1", V5Engine.parseTimerSeconds("time kya hai") == -1);
        check("timer label", V5Engine.timerLabel(300).equals("5 minute"));
        offline("5 minute ka timer lagao");

        // --- File controller ---
        check("file find parse", "find".equals(
                V5Engine.parseFileCommand("file dhundho report pdf")[0]));
        check("file delete parse", "delete".equals(
                V5Engine.parseFileCommand("file delete karo purani photo")[0]));
        String[] ren = V5Engine.parseFileCommand("file ka naam badlo report se final report");
        check("file rename parse", ren != null && ren[0].equals("rename")
                && ren[1].contains("->"));
        check("file undo parse", "undo".equals(
                V5Engine.parseFileCommand("undo karo")[0]));
        offline("file dhundho report");
        offline("undo karo");

        // --- Network / IoT / Sentry ---
        check("network check pehchan", V5Engine.isNetworkCheck("network check karo"));
        check("ping pehchan", V5Engine.isNetworkCheck("ping karo"));
        check("iot crimson", "crimson".equals(V5Engine.iotPreset("room crimson karo")));
        check("iot stealth", "stealth".equals(V5Engine.iotPreset("light stealth karo")));
        check("iot payload", V5Engine.iotPayload("cyan").contains("cyan"));
        check("sentry pehchan", V5Engine.isSentry("sentry mode on karo"));
        offline("network check karo");
        offline("room crimson karo");
        offline("sentry mode on karo");
        offline("clipboard saaf karo");
        offline("clipboard padho");

        // --- Self-evolution lite ---
        String[] nc = V5Engine.parseNewCommand(
                "naya command banao jab main bolu study time to padhai mode chalao");
        check("naya command parse", nc != null && nc[0].equals("study time")
                && nc[1].contains("padhai"));
        offline("naya command banao jab main bolu study time to padhai mode chalao");

        // --- Regression: purane commands ---
        offline("hii");
        offline("tumhe kisne banaya");
        offline("battery kitni hai");
        offline("torch chalu karo");
        offline("time kya hai");
        offline("whatsapp kholo");
        offline("yaad rakho mera college Bansal hai");
        offline("briefing batao");
        offline("youtube pe tum hi ho chalao");
        online("aaj ki latest news batao");
        online("mausam kaisa hai");
        online("sone ka price kya hai");
        online("aaj ka score batao");
        online("photosynthesis kya hai samjhao");
        check("creator reply pakka",
                OfflineRouter.CREATOR_REPLY.contains("Mexo ne banaya"));

        System.out.println("\nJAVA TESTS: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
