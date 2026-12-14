import com.mexo.jarvis.DualCharacter;

public class TestV7 {
    static int pass = 0, fail = 0;
    static void eq(Object got, Object want, String name) {
        if (want == null ? got == null : want.equals(got)) pass++;
        else { fail++; System.out.println("FAIL " + name + " got=" + got + " want=" + want); }
    }
    static void ok(boolean cond, String name) {
        if (cond) pass++; else { fail++; System.out.println("FAIL " + name); }
    }
    public static void main(String[] a) {
        // Female first default
        eq(DualCharacter.normalize(null), "female", "default female");
        eq(DualCharacter.normalize(""), "female", "empty female");
        eq(DualCharacter.displayName("female", null), "Zeno", "female name");
        eq(DualCharacter.displayName("female", "Priya"), "Priya", "custom female name");
        eq(DualCharacter.displayName("male", null), "ULTRON", "male name");
        // Switch parse
        eq(DualCharacter.parseSwitch("Jarvis ko bulao", null), "male", "switch male");
        eq(DualCharacter.parseSwitch("Ultron ko bulao", null), "male", "switch ultron");
        eq(DualCharacter.parseSwitch("Zeno ko bulao", null), "female", "switch female");
        eq(DualCharacter.parseSwitch("character badlo", null), "toggle", "toggle");
        eq(DualCharacter.parseSwitch("Priya ko bulao", "Priya"), "female", "custom switch");
        eq(DualCharacter.parseSwitch("battery kitni hai", null), null, "no switch");
        eq(DualCharacter.parseSwitch("Jarvis battery batao", null), null, "jarvis wake not switch");
        // Care replies
        ok(DualCharacter.careReply("aaj bahut thak gaya hu", null).contains("paani piyo"), "care tired");
        ok(DualCharacter.careReply("udaas hu", null).contains("saath"), "care sad");
        ok(DualCharacter.careReply("bukhar hai", null).contains("dawai"), "care fever");
        ok(DualCharacter.careReply("good night", null).contains("Good night"), "care night");
        eq(DualCharacter.careReply("battery kitni hai", null), null, "care none");
        // Greeting / switch reply / common fact
        ok(DualCharacter.greeting("female", null).contains("Zeno"), "female greeting");
        ok(DualCharacter.switchReply("male", null).contains("ULTRON"), "male switch reply");
        ok(DualCharacter.isCommonFact("mera college Bansal hai"), "common college");
        ok(!DualCharacter.isCommonFact("mujhe gulab pasand hai"), "not common");
        System.out.println("TestV7: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
