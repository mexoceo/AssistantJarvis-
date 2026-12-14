package com.mexo.jarvis;

/**
 * Zeno ke asal honthon ki naap + jabda warp geometry.
 * Image 760x828 ko grid par naapa: honth ke kone x=38.8% aur 62.2%,
 * beech ki rekha (seam) y=75.8%, thuddi y=88.5%.
 * Alag lip nahi chipkaya jata — neeche wale asal honth + jabde ke
 * pixels hi bolne par neeche hilte hain, beech me munh khulta hai.
 *
 * v8.5 glitch fix: seam par achanak 0->0.55 jump tha, isse kaali seedhi
 * rekha aur kone phat-te the. Ab falloff smoothstep se dheere badhta
 * hai, cavity chhoti/naram/naapi hui rekha par hai, aur movement
 * time-based easing se chalta hai (frame jump nahi).
 */
public final class MouthWarp {
    public static final float MOUTH_X = 0.505f;   // honth ka beech
    public static final float SEAM_Y = 0.758f;    // dono honthon ke beech ki rekha
    public static final float MOUTH_W = 0.234f;   // kone se kone tak chaudai
    public static final float CHIN_Y = 0.885f;    // thuddi
    public static final float MAX_DROP = 0.019f;  // image unchai ke hisaab se
    public static final float CAVITY_HALF = 0.30f; // munh ka andhera kone se andar
    private MouthWarp() { }

    private static float smoothstep(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** Seam ke aas-paas naram chadhai, phir thuddi tak dheere khatm.
     *  Koi achanak jump nahi — yahi seam-phatne wala glitch tha. */
    public static float falloff(float yFrac) {
        float rise = smoothstep((yFrac - (SEAM_Y - 0.005f)) / 0.016f);
        if (rise <= 0f) return 0f;
        float t = (yFrac - SEAM_Y) / (CHIN_Y + 0.014f - SEAM_Y);
        float decline = t <= 0f ? 1f
                : t >= 1f ? 0f
                : (float) Math.pow(Math.cos(t * Math.PI / 2), 0.9);
        return rise * decline;
    }

    /** Neeche hilna (image unchai ka hissa), honth ke beech sabse zyada. */
    public static float dyFrac(float xFrac, float yFrac, float open) {
        double gx = Math.exp(-Math.pow((xFrac - MOUTH_X) / (MOUTH_W * 0.46), 2));
        return (float) (open * MAX_DROP * gx * falloff(yFrac));
    }

    /** Chaura/gol munh: kone halke bahar/andar (image chaudai ka hissa). */
    public static float dxFrac(float xFrac, float yFrac, float wide) {
        double gx = Math.exp(-Math.pow((xFrac - MOUTH_X) / (MOUTH_W * 0.50), 2));
        return (float) ((xFrac - MOUTH_X) * 0.045 * wide * gx * falloff(yFrac));
    }

    /** Time-based easing: frame rate badle to bhi jhatka nahi. */
    public static float smooth(float current, float target, float dtSec) {
        float dt = Math.max(0.001f, Math.min(0.1f, dtSec));
        float tau = target > current ? 0.060f : 0.085f;
        float next = current + (target - current)
                * (1f - (float) Math.exp(-dt / tau));
        float maxStep = 9f * dt;  // ek frame me zyada se zyada itna badle
        return current + Math.max(-maxStep, Math.min(maxStep, next - current));
    }

    /** Cavity ki upar wali rekha: asal seam jaisi halki muskurahat wali. */
    public static float cavityTopY(float t) {
        double s = Math.pow(Math.sin(Math.PI * t), 1.5);
        return (float) (SEAM_Y + 0.0012 - (1.0 - s) * 0.0045);
    }

    /** Cavity ki neeche wali rekha: kone par band, beech me khuli. */
    public static float cavityBottomY(float t, float open) {
        double s = Math.sin(Math.PI * t);
        return (float) (cavityTopY(t)
                + open * MAX_DROP * 0.80 * Math.pow(s, 1.6));
    }
}
