package com.mexo.jarvis;

/**
 * Asal honthon ki naap + jabda warp geometry (Zeno aur Jarvis dono).
 * Alag lip nahi chipkaya jata — neeche wale asal honth + jabde ke
 * pixels hi bolne par neeche hilte hain, beech me munh khulta hai.
 *
 * Zeno image 760x828 grid naap: kone x=38.8%/62.2%, seam y=75.8%,
 * thuddi y=88.5%. Jarvis image 760x828 grid naap: kone x=40%/60%,
 * seam y=57%, thuddi y=68.3%.
 *
 * v8.5 glitch fix: seam par achanak jump tha, isse kaali seedhi rekha
 * aur kone phat-te the. Ab falloff smoothstep se dheere badhta hai,
 * cavity chhoti/naram/naapi hui rekha par hai, aur movement
 * time-based easing se chalta hai (frame jump nahi).
 */
public final class MouthWarp {
    /** Ek character ke honth ki naap (image ke hisaab se 0..1). */
    public static final class Geometry {
        public final float mouthX, seamY, mouthW, chinY, maxDrop, cavityHalf;
        public Geometry(float mouthX, float seamY, float mouthW,
                        float chinY, float maxDrop, float cavityHalf) {
            this.mouthX = mouthX; this.seamY = seamY; this.mouthW = mouthW;
            this.chinY = chinY; this.maxDrop = maxDrop;
            this.cavityHalf = cavityHalf;
        }
        public float cornerL() { return mouthX - mouthW / 2f; }
        public float cornerR() { return mouthX + mouthW / 2f; }
    }

    public static final Geometry ZENO =
            new Geometry(0.505f, 0.758f, 0.234f, 0.885f, 0.019f, 0.30f);
    public static final Geometry JARVIS =
            new Geometry(0.500f, 0.570f, 0.200f, 0.683f, 0.021f, 0.30f);

    // Purane Zeno constants (tests/compat) — bilkul wahi values.
    public static final float MOUTH_X = ZENO.mouthX;
    public static final float SEAM_Y = ZENO.seamY;
    public static final float MOUTH_W = ZENO.mouthW;
    public static final float CHIN_Y = ZENO.chinY;
    public static final float MAX_DROP = ZENO.maxDrop;
    public static final float CAVITY_HALF = ZENO.cavityHalf;
    private MouthWarp() { }

    private static float smoothstep(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** Seam ke aas-paas naram chadhai, phir thuddi tak dheere khatm. */
    public static float falloff(Geometry g, float yFrac) {
        float rise = smoothstep((yFrac - (g.seamY - 0.005f)) / 0.016f);
        if (rise <= 0f) return 0f;
        float t = (yFrac - g.seamY) / (g.chinY + 0.014f - g.seamY);
        float decline = t <= 0f ? 1f
                : t >= 1f ? 0f
                : (float) Math.pow(Math.cos(t * Math.PI / 2), 0.9);
        return rise * decline;
    }
    public static float falloff(float yFrac) { return falloff(ZENO, yFrac); }

    /** Neeche hilna (image unchai ka hissa), honth ke beech sabse zyada. */
    public static float dyFrac(Geometry g, float xFrac, float yFrac, float open) {
        double gx = Math.exp(-Math.pow((xFrac - g.mouthX) / (g.mouthW * 0.46), 2));
        return (float) (open * g.maxDrop * gx * falloff(g, yFrac));
    }
    public static float dyFrac(float xFrac, float yFrac, float open) {
        return dyFrac(ZENO, xFrac, yFrac, open);
    }

    /** Chaura/gol munh: kone halke bahar/andar (image chaudai ka hissa). */
    public static float dxFrac(Geometry g, float xFrac, float yFrac, float wide) {
        double gx = Math.exp(-Math.pow((xFrac - g.mouthX) / (g.mouthW * 0.50), 2));
        return (float) ((xFrac - g.mouthX) * 0.045 * wide * gx * falloff(g, yFrac));
    }
    public static float dxFrac(float xFrac, float yFrac, float wide) {
        return dxFrac(ZENO, xFrac, yFrac, wide);
    }

    /** Time-based easing: frame rate badle to bhi jhatka nahi. */
    public static float smooth(float current, float target, float dtSec) {
        float dt = Math.max(0.001f, Math.min(0.1f, dtSec));
        float tau = target > current ? 0.060f : 0.085f;
        float next = current + (target - current)
                * (1f - (float) Math.exp(-dt / tau));
        float maxStep = 9f * dt;
        return current + Math.max(-maxStep, Math.min(maxStep, next - current));
    }

    /** Cavity ki upar wali rekha: asal seam jaisi halki rekha. */
    public static float cavityTopY(Geometry g, float t) {
        double s = Math.pow(Math.sin(Math.PI * t), 1.5);
        return (float) (g.seamY + 0.0012 - (1.0 - s) * 0.0045);
    }
    public static float cavityTopY(float t) { return cavityTopY(ZENO, t); }

    /** Cavity ki neeche wali rekha: kone par band, beech me khuli. */
    public static float cavityBottomY(Geometry g, float t, float open) {
        double s = Math.sin(Math.PI * t);
        return (float) (cavityTopY(g, t)
                + open * g.maxDrop * 0.80 * Math.pow(s, 1.6));
    }
    public static float cavityBottomY(float t, float open) {
        return cavityBottomY(ZENO, t, open);
    }
}
