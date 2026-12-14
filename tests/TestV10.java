import com.mexo.jarvis.LipSync;

/** v8.3 Zeno lip-sync tests: bolte khule, band akshar par band, pattern badle. */
public class TestV10 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL " + name); }
    }
    public static void main(String[] args) {
        // Vowel par bada khule
        LipSync aa = new LipSync("aa");
        aa.start(0);
        ok(aa.sample(60)[0] > 0.7f, "aa par munh bada khula");
        // m/b/p par honth band
        LipSync mbp = new LipSync("mama papa baba");
        mbp.start(0);
        ok(mbp.sample(30)[0] < 0.05f, "m par honth band");
        // i chaura, u gol
        LipSync i = new LipSync("i"); i.start(0);
        LipSync u = new LipSync("u"); u.start(0);
        ok(i.sample(40)[1] > 0.4f, "i chaura munh");
        ok(u.sample(40)[1] < -0.4f, "u gol munh");
        // Viram par band
        LipSync pause = new LipSync("hello. bye");
        pause.start(0);
        long t = 0; boolean sawClosed = false;
        for (long ms = 0; ms < pause.totalMs(); ms += 20) {
            if (ms > 300 && pause.sample(ms)[0] < 0.05f) sawClosed = true;
            t = ms;
        }
        ok(sawClosed, "viram par munh band");
        // Pattern badalta hai, ek jaisa nahi
        LipSync line = new LipSync("Mexo, main tumhari Zeno hu. Aaj bahut khush hu!");
        line.start(0);
        float min = 1f, max = 0f; int changes = 0; float prev = -1;
        for (long ms = 0; ms < line.totalMs(); ms += 30) {
            float o = line.sample(ms)[0];
            min = Math.min(min, o); max = Math.max(max, o);
            if (prev >= 0 && Math.abs(o - prev) > 0.12f) changes++;
            prev = o;
        }
        ok(max > 0.65f && min < 0.1f, "khulna-band dono hota hai");
        ok(changes >= 6, "pattern baar-baar badalta hai");
        ok(line.totalMs() > 1500 && line.totalMs() < 6000, "duration sahi andaz");
        // Start se pehle / stop ke baad band
        LipSync idle = new LipSync("hello");
        ok(idle.sample(100)[0] == 0f, "start se pehle band");
        idle.start(0); idle.stop();
        ok(idle.sample(100)[0] == 0f, "stop ke baad band");
        // Seek: TTS range par jump
        LipSync seek = new LipSync("pehle ye bolo phir aaram karo");
        seek.start(0);
        seek.seekChar(15, 1000);
        float[] atSeek = seek.sample(1050);
        ok(atSeek[0] >= 0f && atSeek[0] <= 1f, "seek ke baad sample sahi");
        // Fallback: badalta pattern, kabhi band
        float fmin = 1f, fmax = 0f;
        for (long ms = 0; ms < 4000; ms += 40) {
            float o = LipSync.fallback(ms)[0];
            fmin = Math.min(fmin, o); fmax = Math.max(fmax, o);
        }
        ok(fmax > 0.5f && fmin < 0.2f, "fallback khule-band dono");
        // Khaali text
        ok(new LipSync("").isEmpty(), "khaali text empty");
        ok(new LipSync(null).sample(0)[0] == 0f, "null text band");

        // Asal honth warp naap (grid se): kone 38.8/62.2, seam 75.8
        ok(Math.abs(com.mexo.jarvis.MouthWarp.MOUTH_X - 0.505f) < 0.002f, "honth beech x=50.5%");
        ok(Math.abs(com.mexo.jarvis.MouthWarp.SEAM_Y - 0.758f) < 0.002f, "seam y=75.8%");
        ok(Math.abs(com.mexo.jarvis.MouthWarp.MOUTH_W - 0.234f) < 0.004f, "honth chaudai 23.4%");
        ok(com.mexo.jarvis.MouthWarp.dyFrac(0.505f, 0.70f, 0.88f) == 0f, "seam se upar nahi hilta");
        ok(com.mexo.jarvis.MouthWarp.dyFrac(0.505f, 0.765f, 0.88f)
                > com.mexo.jarvis.MouthWarp.dyFrac(0.505f, 0.86f, 0.88f)
                && com.mexo.jarvis.MouthWarp.dyFrac(0.505f, 0.765f, 0f) == 0f,
           "neeche honth zyada hilta, band me zero");

        // v8.5 glitch fix: seam par jump nahi, easing me jhatka nahi
        float maxJump = 0f;
        for (float y = 0.72f; y < 0.92f; y += 0.001f) {
            maxJump = Math.max(maxJump, Math.abs(
                com.mexo.jarvis.MouthWarp.falloff(y + 0.001f)
                - com.mexo.jarvis.MouthWarp.falloff(y)));
        }
        ok(maxJump < 0.10f, "seam falloff smooth, jump nahi");
        ok(com.mexo.jarvis.MouthWarp.smooth(0f, 1f, 0.033f) <= 0.30f,
           "easing ek frame me jhatka nahi");
        ok(com.mexo.jarvis.MouthWarp.smooth(0.5f, 0.5f, 0.033f) == 0.5f,
           "easing target par ruka");
        ok(Math.abs(com.mexo.jarvis.MouthWarp.cavityBottomY(0f, 0.88f)
                - com.mexo.jarvis.MouthWarp.cavityTopY(0f)) < 0.0001f,
           "cavity kone par band milti hai");
        ok(com.mexo.jarvis.MouthWarp.CAVITY_HALF < 0.35f,
           "cavity kone se andar hai");

        // Jeevant chehra: blink, sir harkat halki, muskurahat
        float blinkMax = 0f; int blinkCount = 0; float prevBlink = 0f;
        for (double bt = 0; bt < 24; bt += 0.02) {
            float b = com.mexo.jarvis.FaceAnim.blinkAmount(bt);
            blinkMax = Math.max(blinkMax, b);
            if (b > 0.5f && prevBlink <= 0.5f) blinkCount++;
            prevBlink = b;
        }
        ok(blinkMax > 0.9f && blinkCount >= 4, "aankh jhapakti hai baar-baar");
        ok(com.mexo.jarvis.FaceAnim.dyFrac(0.385f, 0.52f, 1f, 0f, 0f) > 0
           && com.mexo.jarvis.FaceAnim.dyFrac(0.385f, 0.57f, 1f, 0f, 0f) < 0,
           "palak rekha ki taraf milti hai");
        float tiltMax = 0f;
        for (double tt = 0; tt < 60; tt += 0.1)
            tiltMax = Math.max(tiltMax, Math.abs(com.mexo.jarvis.FaceAnim.headTiltDeg(tt)));
        ok(tiltMax < 0.6f, "sir harkat halki hai");
        ok(com.mexo.jarvis.FaceAnim.smileAmount(4.5, true) > 0.8f
           && com.mexo.jarvis.FaceAnim.dyFrac(0.388f, 0.758f, 0f, 0f, 1f) < 0,
           "muskurahat me kone upar");
        ok(com.mexo.jarvis.FaceAnim.browAmount(0, false, true)
           > com.mexo.jarvis.FaceAnim.browAmount(0, false, false),
           "sunte waqt bhaunh dhyaan wali");

        System.out.println("TestV10: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
