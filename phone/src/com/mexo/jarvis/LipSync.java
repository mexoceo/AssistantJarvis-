package com.mexo.jarvis;

import java.util.ArrayList;
import java.util.List;

/**
 * Zeno lip-sync engine (shudh logic, Android nahi — test ho sakta hai).
 *
 * Bole jaane wale text ko viseme timeline me badalta hai: vowel par munh
 * bada khulta hai, m/b/p par honth poori tarah band, shabd ke beech halka
 * rukna, viram par band. Har akshar ki apni duration hai, isliye pattern
 * har shabd ke hisaab se badalta hai — ek jaisa upar-neeche hilna nahi.
 * TTS ka onRangeStart mile to seekChar() se timeline asal awaaz par
 * jump kar jati hai; na mile to estimated duration par chalti hai.
 */
public class LipSync {

    /** Ek viseme: kitna khule (0..1), kitna chaura (-1 gol .. +1 chaura). */
    public static class Seg {
        public final float open, wide;
        public final long durMs;
        public final int charPos;
        Seg(float o, float w, long d, int c) { open = o; wide = w; durMs = d; charPos = c; }
    }

    private final List<Seg> segs = new ArrayList<>();
    private long totalMs = 0;
    private long startMs = -1;
    private long seekOffsetMs = 0;   // seekChar ke baad ka offset
    private long seekAtMs = -1;

    public LipSync() { }

    public LipSync(String text) { setText(text); }

    public void setText(String text) {
        segs.clear();
        totalMs = 0;
        startMs = -1;
        seekAtMs = -1;
        seekOffsetMs = 0;
        if (text == null) return;
        String s = text.toLowerCase(java.util.Locale.ROOT);
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            String two = i + 1 < n ? s.substring(i, i + 2) : "";
            // Lambe vowel / jode akshar pehle
            if (two.equals("aa")) { add(0.92f, -0.05f, 150, i); i += 2; continue; }
            if (two.equals("ee") || two.equals("ii")) { add(0.30f, 0.65f, 140, i); i += 2; continue; }
            if (two.equals("oo") || two.equals("uu")) { add(0.34f, -0.75f, 150, i); i += 2; continue; }
            if (two.equals("ai")) { add(0.70f, 0.30f, 150, i); i += 2; continue; }
            if (two.equals("au") || two.equals("ou")) { add(0.72f, -0.45f, 150, i); i += 2; continue; }
            if (two.equals("sh") || two.equals("ch") || two.equals("jh")) {
                add(0.18f, 0.40f, 85, i); i += 2; continue;
            }
            if (two.equals("th") || two.equals("dh")) { add(0.30f, 0.15f, 80, i); i += 2; continue; }
            if (two.equals("ph") || two.equals("bh")) { add(0.02f, 0.05f, 85, i); i += 2; continue; }
            if (two.equals("kh") || two.equals("gh")) { add(0.34f, -0.05f, 80, i); i += 2; continue; }
            if (c == ' ' || c == '\t' || c == '\n') {
                add(0.05f, 0.05f, 55, i); i++; continue;   // shabd ke beech halka rukna
            }
            if (c == '.' || c == '!' || c == '?') { add(0f, 0f, 260, i); i++; continue; }
            if (c == ',' || c == ';' || c == ':') { add(0f, 0f, 170, i); i++; continue; }
            switch (c) {
                case 'a': add(0.85f, -0.02f, 105, i); break;
                case 'e': add(0.52f, 0.42f, 100, i); break;
                case 'i': case 'y': add(0.24f, 0.62f, 90, i); break;
                case 'o': add(0.60f, -0.52f, 110, i); break;
                case 'u': case 'w': add(0.30f, -0.72f, 100, i); break;
                case 'm': case 'b': case 'p': add(0f, 0f, 80, i); break; // honth band
                case 'f': case 'v': add(0.12f, 0.22f, 75, i); break;
                case 's': case 'z': case 'c': case 'j': case 'x':
                    add(0.17f, 0.42f, 75, i); break;
                case 'l': add(0.38f, 0.18f, 65, i); break;
                case 't': case 'd': case 'n': add(0.30f, 0.12f, 60, i); break;
                case 'k': case 'g': case 'h': case 'q': add(0.34f, -0.04f, 65, i); break;
                case 'r': add(0.30f, -0.16f, 60, i); break;
                default: break; // ank/nishan chhodo
            }
            i++;
        }
        // Aakhir me munh band
        add(0f, 0f, 120, n);
    }

    private void add(float o, float w, long d, int pos) {
        // Ek hi shape lagatar do baar ho to duration jod do (chewing na lage)
        if (!segs.isEmpty()) {
            Seg last = segs.get(segs.size() - 1);
            if (Math.abs(last.open - o) < 0.03f && Math.abs(last.wide - w) < 0.03f
                    && o > 0.05f) {
                segs.set(segs.size() - 1, new Seg(o, w, last.durMs + d / 2, last.charPos));
                totalMs += d / 2;
                return;
            }
        }
        segs.add(new Seg(o, w, d, pos));
        totalMs += d;
    }

    public long totalMs() { return totalMs; }
    public boolean isEmpty() { return segs.size() <= 1; }
    public int segmentCount() { return segs.size(); }

    /** Bolna shuru: ghadi yahan se chalegi. */
    public void start(long nowMs) {
        startMs = nowMs;
        seekAtMs = -1;
        seekOffsetMs = 0;
    }

    public void stop() { startMs = -1; seekAtMs = -1; }

    public boolean isRunning() { return startMs >= 0; }

    /**
     * TTS onRangeStart se asal jagah: timeline ko us akshar par le jao,
     * taaki lips awaaz se peeche-aage na hon.
     */
    public void seekChar(int charPos, long nowMs) {
        if (startMs < 0) start(nowMs);
        long acc = 0;
        for (Seg s : segs) {
            if (s.charPos >= charPos) break;
            acc += s.durMs;
        }
        seekOffsetMs = acc;
        seekAtMs = nowMs;
    }

    private long elapsed(long nowMs) {
        if (startMs < 0) return -1;
        if (seekAtMs >= 0) return seekOffsetMs + (nowMs - seekAtMs);
        return nowMs - startMs;
    }

    /**
     * Is pal munh kitna khula/chaura ho: {open, wide}.
     * Timeline khatm ho jaye par awaaz baki ho to halka natural pattern,
     * taaki lips achanak jam na jayein; bolna band hone par view band karega.
     */
    public float[] sample(long nowMs) {
        long t = elapsed(nowMs);
        if (t < 0 || segs.isEmpty()) return new float[]{0f, 0f};
        if (t >= totalMs) return fallback(nowMs);
        long acc = 0;
        for (int k = 0; k < segs.size(); k++) {
            Seg s = segs.get(k);
            if (t < acc + s.durMs) {
                float frac = (t - acc) / (float) s.durMs;
                // Agle shape ki taraf halka jhukav (coarticulation)
                if (frac > 0.62f && k + 1 < segs.size()) {
                    Seg nx = segs.get(k + 1);
                    float b = (frac - 0.62f) / 0.38f * 0.55f;
                    return new float[]{s.open + (nx.open - s.open) * b,
                                       s.wide + (nx.wide - s.wide) * b};
                }
                // Shape ke andar bhi halki harkat, pathar jaisa na lage
                float wob = 1f + 0.07f * (float) Math.sin(frac * Math.PI);
                return new float[]{Math.min(1f, s.open * wob), s.wide};
            }
            acc += s.durMs;
        }
        return fallback(nowMs);
    }

    /**
     * Bina text ke (live voice / timeline khatm): har ~110ms par naya
     * andaz, beech me kabhi band — asal bolne jaisa badalta pattern.
     */
    public static float[] fallback(long nowMs) {
        long step = nowMs / 115;
        float frac = (nowMs % 115) / 115f;
        float a = pseudo(step), b = pseudo(step + 1);
        float open = a + (b - a) * frac;
        float wide = (pseudo(step * 7 + 3) - 0.5f) * 1.1f;
        return new float[]{open, wide};
    }

    private static float pseudo(long seed) {
        long x = seed * 2654435761L;
        x ^= x >> 13;
        x *= 1274126177L;
        x ^= x >> 16;
        float v = (x & 0xFFFF) / 65535f;      // 0..1
        if (v < 0.16f) return 0.02f;          // kabhi honth band
        return 0.14f + v * 0.62f;             // 0.14..0.76
    }
}
