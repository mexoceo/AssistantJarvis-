import com.mexo.jarvis.DualCharacter;
import com.mexo.jarvis.PcMirror;
import com.mexo.jarvis.Zeno;

/** v8.1 Zeno tests: naam, migration, personality traits. */
public class TestV9 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL " + name); }
    }
    public static void main(String[] args) {
        ok("Zeno".equals(DualCharacter.DEFAULT_FEMALE_NAME), "default naam Zeno");
        ok("Zeno".equals(DualCharacter.displayName("female", "Love")), "Love -> Zeno migration");
        ok("Priya".equals(DualCharacter.displayName("female", "Priya")), "user ka naam bacha");
        ok("female".equals(DualCharacter.parseSwitch("Zeno ko bulao", null)), "switch Zeno");
        ok("male".equals(DualCharacter.parseSwitch("Jarvis ko bulao", null)), "switch Jarvis");
        ok(PcMirror.setupMessage("Love").contains("Main Zeno hu"), "setup message Zeno");
        ok(PcMirror.setupMessage("").contains("Zeno"), "setup default Zeno");
        ok(DualCharacter.greeting("female", null).contains("Zeno"), "greeting Zeno");

        ok("thaka".equals(Zeno.detectMood("aaj bahut thak gaya hu")), "mood thaka");
        ok(Zeno.reply("aaj bahut thak gaya hu", null, 0, null).contains("paani piyo"), "care thaka");
        ok(Zeno.reply("main udaas hu", null, 0, null).contains("Udaas mat ho"), "care udaas");
        ok(Zeno.reply("miss you", null, 0, null).contains("care karti hu"), "love/care");
        ok(Zeno.reply("youtube kholo", null, 0, null) == null, "aam command null");
        ok(Zeno.timeGreeting(8).contains("Good morning"), "subah");
        ok(Zeno.timeGreeting(23).contains("raat"), "raat");

        String j = Zeno.reply("dusri ladki se baat kar raha tha", null, 0, null);
        ok(j != null && j.contains("jalan"), "jealous");

        int[] out = new int[]{0};
        String g = Zeno.reply("aaj der se aaya hu", null, 0, out);
        ok(g != null && g.contains("gussa hu") && out[0] == 1, "gussa level badha");
        String m = Zeno.reply("sorry zeno maaf kar do", null, out[0], out);
        ok(m != null && m.contains("maan gayi") && out[0] == 0, "sorry par maan gayi");

        ok("Mujhe Mexo ne banaya hai. Main Mexo ki Zeno hu."
                .equals(Zeno.reply("tumhe kisne banaya", null, 0, null)), "creator Zeno");
        ok(DualCharacter.careReply("bukhar hai", null).contains("dawai"), "careReply Zeno se");

        System.out.println("TestV9: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
