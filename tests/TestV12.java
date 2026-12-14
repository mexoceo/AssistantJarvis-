import com.mexo.jarvis.Head3D;

/** v8.7 3D character tests: rotation, projection, jaw, hair/armor, clamp. */
public class TestV12 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) { pass++; } else { fail++; System.out.println("FAIL: " + name); }
    }
    public static void main(String[] args) {
        float[] out = new float[3];
        // Yaw ghumao: naak (+z) dayein jaye
        Head3D.rotatePoint(0f, 0f, 0.5f, 0f, 0f, 0.8f, 0f, out);
        ok(out[0] > 0.3f, "yaw se naak dayein");
        ok(out[2] < 0.5f, "yaw se gehrai kam");
        // Pitch: naak upar/neeche
        Head3D.rotatePoint(0f, 0f, 0.5f, 0f, 0f, 0f, 0.4f, out);
        ok(out[1] < -0.15f, "pitch se naak neeche jhuke");
        // Bina ghumaye bindu wahi
        Head3D.rotatePoint(0.2f, 0.3f, 0.4f, 0f, 0f, 0f, 0f, out);
        ok(Math.abs(out[0] - 0.2f) < 1e-6 && Math.abs(out[1] - 0.3f) < 1e-6,
                "zero rotation wahi bindu");
        // Perspective: paas wala bada
        ok(Head3D.projectScale(0.5f) > Head3D.projectScale(-0.5f),
                "paas wala bada dikhe");
        ok(Math.abs(Head3D.projectScale(0f) - 1f) < 1e-6, "beech me scale 1");
        // Jabda: thuddi neeche jaye, maattha na hile
        Head3D.rotatePoint(0f, -1f, 0.3f, 1f, 1f, 0f, 0f, out);
        ok(out[1] < -1.02f, "jabda khulne par thuddi neeche");
        Head3D.rotatePoint(0f, 0.8f, 0.3f, 0f, 1f, 0f, 0f, out);
        ok(Math.abs(out[1] - 0.8f) < 1e-6, "maattha jabde se na hile");
        // Clamp
        ok(Head3D.clampYaw(9f) == 1.15f && Head3D.clampYaw(-9f) == -1.15f,
                "yaw seema");
        ok(Head3D.clampPitch(9f) == 0.55f && Head3D.clampPitch(-9f) == -0.55f,
                "pitch seema");
        // Baal geometry: lambe, chehre ke saamne nahi
        float[][] hair = Head3D.hairGeometry(0.0);
        ok(hair[0].length > 1000 && hair[1].length > 1000, "baal geometry bani");
        float minY = 99f, maxFrontZ = -99f;
        for (int i = 0; i < hair[0].length; i += 3) {
            minY = Math.min(minY, hair[0][i + 1]);
            if (Math.abs(hair[0][i]) < 0.35f)
                maxFrontZ = Math.max(maxFrontZ, hair[0][i + 2]);
        }
        ok(minY < -1.4f, "baal kandhon ke neeche tak lambe");
        ok(maxFrontZ < 0.35f, "baal chehre ke saamne nahi aate");
        // Armor geometry: kandhe dono taraf
        float[][] armor = Head3D.armorGeometry();
        float minX = 99f, maxX = -99f;
        for (int i = 0; i < armor[0].length; i += 3) {
            minX = Math.min(minX, armor[0][i]);
            maxX = Math.max(maxX, armor[0][i]);
        }
        ok(minX < -0.8f && maxX > 0.8f, "armor kandhe dono taraf");
        ok(armor[1].length >= 100, "armor plates bane");
        // Chhota mesh transform + sort
        float[] verts = {0, 1, 0, -0.5f, -1, 0.2f, 0.5f, -1, 0.2f, 0, 0, -0.5f};
        float[] norms = {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, -1};
        float[] jaw = {0, 1, 1, 0}, fade = {1, 1, 1, 1};
        int[] faces = {0, 1, 2, 0, 3, 1};
        Head3D h = new Head3D(verts, norms, jaw, fade, faces, 3,
                new float[]{-0.2f, 0.1f, 0.3f}, new float[]{0.2f, 0.1f, 0.3f},
                new float[]{0, -0.5f, 0.4f});
        float[] sx = new float[4], sy = new float[4], sz = new float[4], sh = new float[4];
        h.transform(0f, 0f, 0f, 100f, 100f, 50f, sx, sy, sz, sh);
        ok(Math.abs(sx[0] - 100f) < 1f && sy[0] < 60f, "taaj upar kendra me");
        ok(sh[0] > 0.5f, "saamne wala hissa roshan");
        int[] order = h.sortedFaces(sz);
        ok(order.length == 2 && order[0] == 1, "peeche wala triangle pehle");
        System.out.println("TestV12: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
