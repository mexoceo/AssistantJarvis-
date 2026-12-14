package com.mexo.jarvis;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

/**
 * Zeno — cyan holographic ladki (apni banayi image asset res/drawable/zeno.jpg):
 * saaf chehra, lambe baal dono taraf, gardan-kandhe, scanline + glow animation,
 * bolte time glow pulse, sunte time ring.
 */
public class FemaleAvatarView extends View {
    private HudRingView.State state = HudRingView.State.IDLE;
    private float level = 0f;
    private String displayName = "Zeno";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap zenoBitmap;

    // ---- Lip-sync: Zeno bole to asal honth awaaz ke hisaab se hilein ----
    // Asal honth ki naap MouthWarp me hai (grid se naapi hui).
    private final java.util.ArrayDeque<LipSync> lipQueue = new java.util.ArrayDeque<>();
    private LipSync lipCurrent = null;
    private float mouthOpen = 0f, mouthWide = 0f;   // smooth ki hui asal haalat

    public FemaleAvatarView(Context ctx) {
        super(ctx);
        try {
            int id = ctx.getResources().getIdentifier("zeno", "drawable",
                    ctx.getPackageName());
            if (id != 0) zenoBitmap = BitmapFactory.decodeResource(ctx.getResources(), id);
        } catch (Exception ignored) { }
    }

    public void setState(HudRingView.State s) {
        state = s;
        if (s != HudRingView.State.SPEAKING) {
            // Bolna band / sunna / sochna: lips band, queue saaf
            lipQueue.clear();
            lipCurrent = null;
        }
        invalidate();
    }

    /** Zeno ye text bolne wali hai — lips isi ke hisaab se chalenge. */
    public void speakText(String text, boolean flush) {
        if (text == null || text.trim().isEmpty()) return;
        if (flush) { lipQueue.clear(); lipCurrent = null; }
        lipQueue.add(new LipSync(text));
        if (lipCurrent == null) {
            lipCurrent = lipQueue.poll();
            if (lipCurrent != null) lipCurrent.start(System.currentTimeMillis() + 140); // TTS awaaz ki halki der
        }
        invalidate();
    }

    /** Ek utterance khatm: agli line ke lips shuru karo. */
    public void utteranceDone() {
        lipCurrent = lipQueue.poll();
        if (lipCurrent != null) lipCurrent.start(System.currentTimeMillis() + 60);
        invalidate();
    }

    /** TTS onRangeStart: lips ko asal bole ja rahe akshar par le jao. */
    public void lipSeekChar(int charPos) {
        if (lipCurrent != null) lipCurrent.seekChar(charPos, System.currentTimeMillis());
    }

    /** Is pal ka target munh {open, wide} — test/preview ke liye bhi. */
    float[] mouthTarget(long now) {
        if (state != HudRingView.State.SPEAKING) return new float[]{0f, 0f};
        if (lipCurrent != null && lipCurrent.isRunning()) return lipCurrent.sample(now);
        return LipSync.fallback(now);   // live voice: text nahi, natural pattern
    }
    public void setLevel(float l) { level = Math.max(0f, Math.min(1f, l)); }
    public void setDisplayName(String n) {
        if (n != null && !n.trim().isEmpty()) displayName = n.trim();
        invalidate();
    }

    /**
     * Asal honth hi hilte hain: neeche wale honth + jabde ke asal pixels
     * grid cells me warp hokar neeche jate hain, beech me halka andhera
     * munh khulta hai. Alag lip/overlay nahi banta; band haalat me image
     * bilkul asal jaisi rehti hai.
     */
    private void drawMouth(Canvas c, float dx, float dy, float dw, float dh, long now) {
        float[] target = mouthTarget(now);
        float kOpen = target[0] > mouthOpen ? 0.55f : 0.42f;
        mouthOpen += (target[0] - mouthOpen) * kOpen;
        mouthWide += (target[1] - mouthWide) * 0.45f;
        float o = Math.max(0f, Math.min(0.88f, mouthOpen));
        if (o < 0.03f || zenoBitmap == null) return;
        float mx = dx + MouthWarp.MOUTH_X * dw;
        float seam = dy + MouthWarp.SEAM_Y * dh;
        float mw = MouthWarp.MOUTH_W * dw;
        float drop = o * MouthWarp.MAX_DROP * dh;

        // Munh ke andar ka andhera — sirf asal honthon ke beech
        float half = mw * 0.405f * (1f + 0.08f * mouthWide);
        Path cavity = new Path();
        for (int i = 0; i <= 24; i++) {
            float t = i / 24f;
            float x = mx - half + 2f * half * t;
            float y = seam - (1f - (float) Math.sin(Math.PI * t)) * 0.007f * dh;
            if (i == 0) cavity.moveTo(x, y); else cavity.lineTo(x, y);
        }
        for (int i = 24; i >= 0; i--) {
            float t = i / 24f;
            float x = mx - half + 2f * half * t;
            float y = seam + drop * 0.92f
                    * (float) Math.pow(Math.sin(Math.PI * t), 0.75);
            cavity.lineTo(x, y);
        }
        cavity.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(200, 8, 30, 44));
        c.drawPath(cavity, p);

        // Asal neeche-honth/jabde ke pixels warp karo (chhote grid cells)
        int bw = zenoBitmap.getWidth(), bh = zenoBitmap.getHeight();
        float stepX = 0.011f, stepY = 0.005f;
        for (float fy = MouthWarp.SEAM_Y; fy < 0.905f; fy += stepY) {
            for (float fx = 0.30f; fx < 0.71f; fx += stepX) {
                float cxF = fx + stepX / 2f, cyF = fy + stepY / 2f;
                float ddy = MouthWarp.dyFrac(cxF, cyF, o) * dh;
                float ddx = MouthWarp.dxFrac(cxF, cyF, mouthWide) * dw;
                if (Math.abs(ddy) < 0.15f && Math.abs(ddx) < 0.15f) continue;
                float stretch = (MouthWarp.dyFrac(cxF, fy + stepY, o)
                        - MouthWarp.dyFrac(cxF, fy, o)) * dh;
                Rect src = new Rect((int) (fx * bw), (int) (fy * bh),
                        (int) ((fx + stepX) * bw) + 1, (int) ((fy + stepY) * bh) + 1);
                RectF dst = new RectF(dx + fx * dw + ddx, dy + fy * dh + ddy,
                        dx + (fx + stepX) * dw + ddx + 1f,
                        dy + (fy + stepY) * dh + ddy + stretch + 1f);
                c.drawBitmap(zenoBitmap, src, dst, p);
            }
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        long now = System.currentTimeMillis();
        float breathe = 1f + 0.012f * (float) Math.sin(now / 1100.0);
        float glowPulse = state == HudRingView.State.SPEAKING
                ? 0.8f + 0.35f * (0.5f + 0.5f * (float) Math.sin(now / 170.0)) + level * 0.4f
                : state == HudRingView.State.LISTENING ? 1.05f : 0.9f;

        float pad = w * 0.02f;
        RectF panel = new RectF(pad, pad, w - pad, h - pad);
        Path panelPath = new Path();
        float cut = w * 0.06f;
        panelPath.moveTo(panel.left + cut, panel.top);
        panelPath.lineTo(panel.right - cut, panel.top);
        panelPath.lineTo(panel.right, panel.top + cut);
        panelPath.lineTo(panel.right, panel.bottom - cut);
        panelPath.lineTo(panel.right - cut, panel.bottom);
        panelPath.lineTo(panel.left + cut, panel.bottom);
        panelPath.lineTo(panel.left, panel.bottom - cut);
        panelPath.lineTo(panel.left, panel.top + cut);
        panelPath.close();

        c.save();
        c.clipPath(panelPath);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#02070F"));
        c.drawRect(panel, p);

        if (zenoBitmap != null) {
            // Center-crop: chehra upar-center me rahe, panel pura bhare
            float bw = zenoBitmap.getWidth(), bh = zenoBitmap.getHeight();
            float scale = panel.width() / bw * breathe;
            if (bh * scale < panel.height()) scale = panel.height() / bh;
            float dw = bw * scale, dh = bh * scale;
            float dx = panel.centerX() - dw / 2f;
            float dy = panel.top - (dh - panel.height()) * 0.85f;
            p.setAlpha(Math.min(255, (int) (235 * glowPulse)));
            c.drawBitmap(zenoBitmap, null,
                    new RectF(dx, dy, dx + dw, dy + dh), p);
            p.setAlpha(255);
            drawMouth(c, dx, dy, dw, dh, now);
        }

        // Bolte time neeche glow wave (honth/glow pulse ka ehsaas)
        if (state == HudRingView.State.SPEAKING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 3; i++) {
                float yy = panel.bottom - h * (0.16f + i * 0.035f);
                p.setStrokeWidth(2.5f);
                p.setColor(Color.argb((int) (150 - i * 40), 120, 240, 255));
                Path wave = new Path();
                wave.moveTo(panel.left + w * 0.18f, yy);
                for (float x = 0; x <= w * 0.64f; x += 14f) {
                    float amp = (float) Math.sin(now / 130.0 + x / 38.0 + i)
                            * (4f + level * 14f);
                    wave.lineTo(panel.left + w * 0.18f + x, yy + amp);
                }
                c.drawPath(wave, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        // Sunte time ghumti ring
        if (state == HudRingView.State.LISTENING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(Color.argb(200, 64, 224, 255));
            float r = Math.min(w, h) * 0.36f;
            float start = (now / 6) % 360;
            c.drawArc(new RectF(w / 2 - r, h * 0.44f - r, w / 2 + r, h * 0.44f + r),
                    start, 100, false, p);
            c.drawArc(new RectF(w / 2 - r, h * 0.44f - r, w / 2 + r, h * 0.44f + r),
                    start + 180, 100, false, p);
            p.setStyle(Paint.Style.FILL);
        }

        // Scanlines + particles
        p.setColor(Color.argb(22, 120, 230, 255));
        for (float y = panel.top + 3; y < panel.bottom; y += 6f) {
            c.drawRect(panel.left, y, panel.right, y + 1.2f, p);
        }
        for (int i = 0; i < 20; i++) {
            float x = panel.left + ((i * 173) % 100) / 100f * panel.width();
            float y = panel.top + ((i * 271) % 100) / 100f * panel.height() * 0.8f;
            int alpha = 50 + (int) (80 * (0.5 + 0.5 * Math.sin(now / 700.0 + i)));
            p.setColor(Color.argb(alpha, 180, 245, 255));
            c.drawCircle(x, y, 1.5f + (i % 3) * 0.6f, p);
        }

        // Status text ke peeche halki patti
        p.setColor(Color.argb(150, 2, 10, 20));
        c.drawRect(panel.left, panel.bottom - h * 0.13f, panel.right, panel.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f);
        p.setColor(Color.argb(200, 64, 224, 255));
        c.drawPath(panelPath, p);
        p.setStyle(Paint.Style.FILL);

        String verb;
        switch (state) {
            case SPEAKING: verb = "is speaking"; break;
            case THINKING: verb = "is thinking"; break;
            case LISTENING: verb = "is listening"; break;
            default: verb = "is here for you"; break;
        }
        String status = displayName.toLowerCase(java.util.Locale.ROOT) + " " + verb;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(15f, w * 0.045f));
        p.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD));
        float tw = p.measureText(status);
        float ty = panel.bottom - h * 0.045f;
        p.setColor(Color.argb(255, 140, 240, 255));
        c.drawCircle(w / 2f - tw / 2f - 16f, ty - p.getTextSize() * 0.32f, 5f, p);
        p.setColor(Color.parseColor("#E8FBFF"));
        c.drawText(status, w / 2f, ty, p);

        postInvalidateDelayed(state == HudRingView.State.IDLE ? 160 : 33);
    }
}
