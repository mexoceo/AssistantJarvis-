import com.mexo.jarvis.FaceAnim;
import com.mexo.jarvis.LipSync;
import com.mexo.jarvis.MouthWarp;

/** v8.6 Jarvis character tests: asal honth naap, jabda warp, jeevant chehra. */
public class TestV11 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL " + name); }
    }
    public static void main(String[] args) {
        MouthWarp.Geometry j = MouthWarp.JARVIS;
        // Grid naap: kone 40/60, seam 57, thuddi 68.3
        ok(Math.abs(j.mouthX - 0.500f) < 0.002f, "Jarvis honth beech x=50%");
        ok(Math.abs(j.seamY - 0.570f) < 0.002f, "Jarvis seam y=57%");
        ok(Math.abs(j.mouthW - 0.200f) < 0.004f, "Jarvis honth chaudai 20%");
        ok(Math.abs(j.cornerL() - 0.400f) < 0.002f
                && Math.abs(j.cornerR() - 0.600f) < 0.002f, "Jarvis kone 40/60");
        ok(Math.abs(j.chinY - 0.683f) < 0.003f, "Jarvis thuddi 68.3%");
        // Seam se upar nahi hilta, neeche honth zyada, band me zero
        ok(MouthWarp.dyFrac(j, 0.50f, 0.52f, 0.88f) == 0f, "Jarvis seam se upar shaant");
        ok(MouthWarp.dyFrac(j, 0.50f, 0.578f, 0.88f)
                > MouthWarp.dyFrac(j, 0.50f, 0.66f, 0.88f)
                && MouthWarp.dyFrac(j, 0.50f, 0.578f, 0f) == 0f,
           "Jarvis jabda: neeche honth zyada, band zero");
        ok(MouthWarp.dyFrac(j, 0.50f, 0.578f, 0.88f)
                > MouthWarp.dyFrac(j, 0.36f, 0.578f, 0.88f),
           "Jarvis beech zyada, kinara kam");
        // Seam smooth, cavity kone band
        float maxJump = 0f;
        for (float y = 0.52f; y < 0.72f; y += 0.001f) {
            maxJump = Math.max(maxJump, Math.abs(
                MouthWarp.falloff(j, y + 0.001f) - MouthWarp.falloff(j, y)));
        }
        ok(maxJump < 0.10f, "Jarvis seam falloff smooth");
        ok(Math.abs(MouthWarp.cavityBottomY(j, 0f, 0.88f)
                - MouthWarp.cavityTopY(j, 0f)) < 0.0001f,
           "Jarvis cavity kone band");
        ok(MouthWarp.cavityBottomY(j, 0.5f, 0.88f)
                > MouthWarp.cavityTopY(j, 0.5f), "Jarvis cavity beech khuli");
        // Zeno geometry barkarar (regression)
        ok(Math.abs(MouthWarp.ZENO.seamY - 0.758f) < 0.002f
                && MouthWarp.dyFrac(0.505f, 0.765f, 0.88f) > 0f,
           "Zeno geometry barkarar");
        // Aankh naap + blink warp Jarvis par
        ok(Math.abs(FaceAnim.JARVIS.eyeLX - 0.395f) < 0.002f
                && Math.abs(FaceAnim.JARVIS.eyeRX - 0.605f) < 0.002f
                && Math.abs(FaceAnim.JARVIS.eyeY - 0.383f) < 0.002f,
           "Jarvis aankh naap 39.5/60.5, y=38.3");
        ok(FaceAnim.dyFrac(FaceAnim.JARVIS, 0.395f, 0.36f, 1f, 0f, 0f) > 0
           && FaceAnim.dyFrac(FaceAnim.JARVIS, 0.395f, 0.41f, 1f, 0f, 0f) < 0,
           "Jarvis palak rekha ki taraf milti hai");
        ok(FaceAnim.dyFrac(FaceAnim.JARVIS, 0.400f, 0.570f, 0f, 0f, 1f) < 0,
           "Jarvis muskurahat kone upar");
        // Bolne ka pattern male line par bhi khule-band
        LipSync line = new LipSync("Sir, main Jarvis hu. System online hai, bataiye kya kaam hai?");
        line.start(0);
        float min = 1f, max = 0f;
        for (long ms = 0; ms < line.totalMs(); ms += 30) {
            float o = line.sample(ms)[0];
            min = Math.min(min, o); max = Math.max(max, o);
        }
        ok(max > 0.65f && min < 0.1f, "Jarvis line khule-band dono");
        System.out.println("TestV11: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
