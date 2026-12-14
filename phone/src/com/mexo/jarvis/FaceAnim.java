package com.mexo.jarvis;

/**
 * Jeevant chehra (Zeno aur Jarvis dono): aankh jhapakna, halki sir
 * harkat, saans, chamak, bhaunh ka bhaav, kabhi-kabhi halki
 * muskurahat. Sab bahut halka/natural — asal image ke pixels hi warp
 * hote hain, alag aankh/chehra chipkaya nahi jata.
 *
 * Aankh naap (760x828 grid): Zeno bayein x=38.5%, dayein 63%,
 * rekha y=54.5%, bhaunh y=47.5%. Jarvis bayein x=39.5%, dayein
 * 60.5%, rekha y=38.3%, bhaunh y=34.8%.
 */
public final class FaceAnim {
    /** Ek character ke chehre ki naap (image ke hisaab se 0..1). */
    public static final class Geometry {
        public final float eyeLX, eyeRX, eyeY, browY;
        public final MouthWarp.Geometry mouth;
        public Geometry(float eyeLX, float eyeRX, float eyeY, float browY,
                        MouthWarp.Geometry mouth) {
            this.eyeLX = eyeLX; this.eyeRX = eyeRX;
            this.eyeY = eyeY; this.browY = browY; this.mouth = mouth;
        }
    }

    public static final Geometry ZENO = new Geometry(
            0.385f, 0.630f, 0.545f, 0.475f, MouthWarp.ZENO);
    public static final Geometry JARVIS = new Geometry(
            0.395f, 0.605f, 0.383f, 0.348f, MouthWarp.JARVIS);

    // Purane Zeno constants (tests/compat) — bilkul wahi values.
    public static final float EYE_L_X = ZENO.eyeLX, EYE_R_X = ZENO.eyeRX;
    public static final float EYE_Y = ZENO.eyeY, BROW_Y = ZENO.browY;
    private FaceAnim() { }

    private static final double[] BLINK_GAPS = {3.7, 4.6, 2.9, 5.2, 3.4, 4.1};

    /** 0 = aankh khuli, 1 = poori band. Har kuch second me natural jhapak. */
    public static float blinkAmount(double tSec) {
        double total = 0;
        for (double g : BLINK_GAPS) total += g;
        double t = tSec % total;
        double start = 0;
        for (int i = 0; i < BLINK_GAPS.length; i++) {
            double gap = BLINK_GAPS[i];
            if (t < start + gap) {
                double local = t - start;
                float b = blinkPulse(local);
                if (i == 2) b = Math.max(b, blinkPulse(local - 0.34));
                return b;
            }
            start += gap;
        }
        return 0f;
    }

    private static float blinkPulse(double local) {
        if (local < 0 || local > 0.24) return 0f;
        double s = Math.sin(Math.PI * local / 0.24);
        return (float) (s * s);
    }

    /** Sir ka halka jhukav (degree), bahut dheere. */
    public static float headTiltDeg(double tSec) {
        return (float) (0.35 * Math.sin(tSec * 0.45) + 0.15 * Math.sin(tSec * 0.23 + 1.7));
    }

    /** Sir ki halki idhar-udhar harkat (image chaudai ka hissa). */
    public static float headSwayX(double tSec) {
        return (float) (0.0022 * Math.sin(tSec * 0.38 + 0.6));
    }

    /** Saans: halka bada-chhota hona. */
    public static float breathScale(double tSec) {
        return (float) (1.0 + 0.010 * Math.sin(tSec * 1.15));
    }

    /** Chamak ki patti kahan hai (0..1, dheere behti hai). */
    public static float shimmerPhase(double tSec) {
        double p = (tSec * 0.07) % 1.4;
        return (float) (p - 0.2);
    }

    /** Bhaunh ka bhaav: 0 shaant, 1 uthi hui (dhyaan/hairani). */
    public static float browAmount(double tSec, boolean speaking, boolean listening) {
        if (listening) return 0.55f;
        if (speaking) return (float) (0.35 + 0.25 * Math.sin(tSec * 2.6));
        return (float) (0.12 + 0.08 * Math.sin(tSec * 0.5));
    }

    /** Halki muskurahat: kabhi-kabhi aati hai, bolte waqt thodi zyada. */
    public static float smileAmount(double tSec, boolean speaking) {
        double phase = tSec % 9.0;
        double pulse = Math.exp(-Math.pow(phase - 4.5, 2) / 1.8);
        return (float) Math.min(1.0, pulse * 0.8 + (speaking ? 0.25 : 0.0));
    }

    private static double gauss(double x, double y, double cx, double cy,
                                double sx, double sy) {
        return Math.exp(-Math.pow((x - cx) / sx, 2) - Math.pow((y - cy) / sy, 2));
    }

    /** Aankh/bhaunh/muskurahat warp: neeche hilna (unchai ka hissa). */
    public static float dyFrac(Geometry g, float x, float y,
                               float blink, float brow, float smile) {
        double dy = 0;
        for (float ex : new float[]{g.eyeLX, g.eyeRX}) {
            dy += (g.eyeY - y) * 0.82 * blink * gauss(x, y, ex, g.eyeY, 0.048, 0.030);
            dy -= 0.0045 * brow * gauss(x, y, ex, g.browY, 0.062, 0.022);
        }
        dy -= 0.006 * smile * gauss(x, y, g.mouth.cornerL(), g.mouth.seamY, 0.032, 0.020);
        dy -= 0.006 * smile * gauss(x, y, g.mouth.cornerR(), g.mouth.seamY, 0.032, 0.020);
        return (float) dy;
    }
    public static float dyFrac(float x, float y, float blink, float brow, float smile) {
        return dyFrac(ZENO, x, y, blink, brow, smile);
    }

    /** Muskurahat me kone halke bahar (chaudai ka hissa). */
    public static float dxFrac(Geometry g, float x, float y, float smile) {
        double dx = -0.003 * smile * gauss(x, y, g.mouth.cornerL(), g.mouth.seamY, 0.032, 0.020)
                    + 0.003 * smile * gauss(x, y, g.mouth.cornerR(), g.mouth.seamY, 0.032, 0.020);
        return (float) dx;
    }
    public static float dxFrac(float x, float y, float smile) {
        return dxFrac(ZENO, x, y, smile);
    }
}
