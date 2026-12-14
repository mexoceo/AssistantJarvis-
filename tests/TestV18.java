import com.mexo.jarvis.ApiBudget;
import com.mexo.jarvis.OfflineRouter;
import java.util.Map;

/**
 * v8.12 API Budget: limit bachana.
 * Saboot: offline command par API request ZERO (gin ke), ek online
 * sawaal = ek request, quota par retry nahi, counter sahi,
 * API se sunna default band.
 */
public class TestV18 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        String today = "2026-12-14";

        // ---- offline kaam: API request zero, gin ke ----
        String[] offline = {
            "time kya hai", "kitne baje hain", "battery kitni hai",
            "torch on karo", "alarm lagao subah 7 baje",
            "reminder lagao kal 9 baje", "chatgpt kholo",
            "whatsapp kholo", "mummy ko call karo",
            "browser me cricket score search karo",
            "ye kami hai mic dheere hai", "jarvis ko bulao",
            "zeno ko bulao", "aaj bahut thak gaya hu",
            "tumhe kisne banaya", "hello", "volume badhao",
            "youtube par arijit ka gaana chalao", "system on karo",
            "mic mute karo", "meri pasand kya hai",
        };
        String stored = "";
        int apiRequests = 0;
        for (String cmd : offline) {
            boolean online = OfflineRouter.classify(cmd)
                    == OfflineRouter.Route.ONLINE;
            ok(!online, "offline route: " + cmd);
            if (online) { // asal code yahi par request bhejta
                stored = ApiBudget.bump(stored, today, ApiBudget.JAWAB);
                apiRequests++;
            }
        }
        ok(apiRequests == 0, "offline commands par API request zero: "
                + apiRequests);
        ok(ApiBudget.total(ApiBudget.parseCounts(stored, today)) == 0,
                "counter bhi zero");

        // ---- ek online sawaal = ek request ----
        String[] online = {
            "dark web kya hai", "aaj ki latest khabar batao",
            "python me code banao", "mausam kaisa hai",
        };
        for (String q : online) {
            ok(OfflineRouter.classify(q) == OfflineRouter.Route.ONLINE,
                    "online route: " + q);
            stored = ApiBudget.bump(stored, today, ApiBudget.JAWAB);
        }
        ok(ApiBudget.total(ApiBudget.parseCounts(stored, today))
                == online.length, "ek sawaal ek request, kul "
                + online.length);

        // ---- counter sahi, category ke saath ----
        stored = ApiBudget.bump(stored, today, ApiBudget.SUNNA);
        stored = ApiBudget.bump(stored, today, ApiBudget.SEARCH);
        Map<String, Integer> counts = ApiBudget.parseCounts(stored, today);
        ok(counts.get(ApiBudget.JAWAB) == 4, "jawab counter 4");
        ok(counts.get(ApiBudget.SUNNA) == 1, "sunna counter 1");
        ok(counts.get(ApiBudget.SEARCH) == 1, "search counter 1");
        ok(ApiBudget.summary(stored, today).contains("6"),
                "summary me kul 6: " + ApiBudget.summary(stored, today));
        ok(ApiBudget.summary("", today).contains("0"),
                "khaali summary zero");
        // naya din = counter reset
        ok(ApiBudget.total(ApiBudget.parseCounts(stored, "2026-12-15")) == 0,
                "naye din counter zero");

        // ---- quota: retry nahi, band rahe ----
        ok(ApiBudget.isQuotaError(429), "429 quota hai");
        ok(!ApiBudget.mayRetryWithOtherModel(429),
                "quota par retry NAHI");
        ok(!ApiBudget.mayRetryWithOtherModel(400), "400 par retry nahi");
        ok(!ApiBudget.mayRetryWithOtherModel(403), "403 par retry nahi");
        ok(ApiBudget.mayRetryWithOtherModel(404),
                "sirf 404 par ek dusra model");
        long now = 1_000_000L;
        long until = ApiBudget.quotaUntil(now);
        ok(ApiBudget.quotaActive(until, now + 1000),
                "quota ke baad API band");
        ok(!ApiBudget.quotaActive(until,
                now + ApiBudget.QUOTA_COOLDOWN_MS + 1),
                "cooldown ke baad khula");
        ok(ApiBudget.QUOTA_MESSAGE.contains("free limit khatm"),
                "quota message saaf Hinglish");
        ok(ApiBudget.QUOTA_MESSAGE.contains("Offline kaam chalega"),
                "quota message offline batata hai");

        // ---- sunna: API default band, sirf fail + setting ON par ----
        ok(!ApiBudget.useApiEar(false, true, false, true),
                "setting OFF = API se sunna kabhi nahi");
        ok(!ApiBudget.useApiEar(true, true, false, false),
                "recognizer chala to API nahi");
        ok(ApiBudget.useApiEar(true, true, false, true),
                "setting ON + recognizer fail = API kaan");
        ok(!ApiBudget.useApiEar(true, false, false, true),
                "key nahi to API kaan nahi");
        ok(!ApiBudget.useApiEar(true, true, true, true),
                "quota band to API kaan nahi");
        ok(!ApiBudget.useApiEarForTest(false, true, false),
                "mic test bhi setting OFF par offline");

        System.out.println("TestV18: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
