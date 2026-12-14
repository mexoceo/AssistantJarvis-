package com.mexo.jarvis;

/**
 * Zeno ke asal honthon ki naap + jabda warp geometry.
 * Image 760x828 ko grid par naapa: honth ke kone x=38.8% aur 62.2%,
 * beech ki rekha (seam) y=75.8%, thuddi y=88.5%.
 * Alag lip nahi chipkaya jata — neeche wale asal honth + jabde ke
 * pixels hi bolne par neeche hilte hain, beech me munh khulta hai.
 */
public final class MouthWarp {
    public static final float MOUTH_X = 0.505f;   // honth ka beech
    public static final float SEAM_Y = 0.758f;    // dono honthon ke beech ki rekha
    public static final float MOUTH_W = 0.234f;   // kone se kone tak chaudai
    public static final float CHIN_Y = 0.885f;    // thuddi
    public static final float MAX_DROP = 0.0185f; // image unchai ke hisaab se
    private MouthWarp() { }

    /** Seam par poora hilna, thuddi tak dheere-dheere khatm. */
    public static float falloff(float yFrac) {
        if (yFrac < SEAM_Y) return 0f;
        if (yFrac < SEAM_Y + 0.003f) return 0.55f + 0.45f * (yFrac - SEAM_Y) / 0.003f;
        float t = (yFrac - SEAM_Y) / (CHIN_Y + 0.012f - SEAM_Y);
        if (t >= 1f) return 0f;
        return (float) Math.pow(Math.cos(t * Math.PI / 2), 0.7);
    }

    /** Neeche hilna (image unchai ka hissa), honth ke beech sabse zyada. */
    public static float dyFrac(float xFrac, float yFrac, float open) {
        double gx = Math.exp(-Math.pow((xFrac - MOUTH_X) / (MOUTH_W * 0.52), 2));
        return (float) (open * MAX_DROP * gx * falloff(yFrac));
    }

    /** Chaura/gol munh: kone halke bahar/andar (image chaudai ka hissa). */
    public static float dxFrac(float xFrac, float yFrac, float wide) {
        double gx = Math.exp(-Math.pow((xFrac - MOUTH_X) / (MOUTH_W * 0.55), 2));
        return (float) ((xFrac - MOUTH_X) * 0.07 * wide * gx * falloff(yFrac));
    }
}
