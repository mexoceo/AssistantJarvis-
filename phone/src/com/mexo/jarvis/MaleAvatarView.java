package com.mexo.jarvis;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Jarvis — mardana holographic chehra (apni banayi image asset
 * res/drawable/jarvis.jpg): mazboot jabda, laal glow aankhein,
 * armor kandhe, crimson/narangi HUD rang, scanline + reactor ring.
 * Bolne par asal honth/jabda hilta hai (alag lip nahi), aankh
 * jhapakti hai, halki sir harkat — Zeno jaisa hi jeevant.
 */
public class MaleAvatarView extends View {
    private HudRingView.State state = HudRingView.State.IDLE;
    private float level = 0f;
    private String displayName = "Jarvis";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap jarvisBitmap;

    private final java.util.ArrayDeque<LipSync> lipQueue = new java.util.ArrayDeque<>();
    private LipSync lipCurrent = null;
    private float mouthOpen = 0f, mouthWide = 0f;
    private long lastMouthMs = 0L;

    public MaleAvatarView(Context ctx) {
        super(ctx);
        try {
            int id = ctx.getResources().getIdentifier("jarvis", "drawable",
                    ctx.getPackageName());
            if (id != 0) jarvisBitmap = BitmapFactory.decodeResource(ctx.getResources(), id);
        } catch (Exception ignored) { }
    }

    public void setState(HudRingView.State s) {
        state = s;
        if (s != HudRingView.State.SPEAKING) {
            lipQueue.clear();
            lipCurrent = null;
        }
        invalidate();
    }

    /** Jarvis ye text bolne wala hai — jabda isi ke hisaab se chalega. */
    public void speakText(String text, boolean flush) {
        if (text == null || text.trim().isEmpty()) return;
        if (flush) { lipQueue.clear(); lipCurrent = null; }
        lipQueue.add(new LipSync(text));
        if (lipCurrent == null) {
            lipCurrent = lipQueue.poll();
            if (lipCurrent != null) lipCurrent.start(System.currentTimeMillis() + 140);
        }
        invalidate();
    }

    public void utteranceDone() {
        lipCurrent = lipQueue.poll();
        if (lipCurrent != null) lipCurrent.start(System.currentTimeMillis() + 60);
        invalidate();
    }

    /** TTS onRangeStart: jabde ko asal bole ja rahe akshar par le jao. */
    public void lipSeekChar(int charPos) {
        if (lipCurrent != null) lipCurrent.seekChar(charPos, System.currentTimeMillis());
    }

    float[] mouthTarget(long now) {
        if (state != HudRingView.State.SPEAKING) return new float[]{0f, 0f};
        if (lipCurrent != null && lipCurrent.isRunning()) return lipCurrent.sample(now);
        return LipSync.fallback(now);
    }
    public void setLevel(float l) { level = Math.max(0f, Math.min(1f, l)); }
    public void setDisplayName(String n) {
        if (n != null && !n.trim().isEmpty()) displayName = n.trim();
        invalidate();
    }

    /**
     * Asal honth/jabda hi hilta hai: poori image bareek mesh se warp
     * hoti hai (Jarvis ki apni naap MouthWarp.JARVIS), beech me naram
     * andhera munh khulta hai. Band haalat me image bilkul asal jaisi.
     */
    private boolean drawFace(Canvas c, float dx, float dy, float dw, float dh, long now) {
        float[] target = mouthTarget(now);
        float dt = lastMouthMs == 0L ? 0.033f : (now - lastMouthMs) / 1000f;
        lastMouthMs = now;
        mouthOpen = MouthWarp.smooth(mouthOpen, target[0], dt);
        mouthWide = MouthWarp.smooth(mouthWide, target[1], dt);
        float o = Math.max(0f, Math.min(0.88f, mouthOpen));
        if (jarvisBitmap == null) return false;
        double tSec = now / 1000.0;
        float blink = FaceAnim.blinkAmount(tSec);
        float brow = FaceAnim.browAmount(tSec,
                state == HudRingView.State.SPEAKING,
                state == HudRingView.State.LISTENING);
        float smile = FaceAnim.smileAmount(tSec,
                state == HudRingView.State.SPEAKING) * 0.55f; // mardana halki muskurahat

        int gx = 36, gy = 44;
        float[] verts = new float[(gx + 1) * (gy + 1) * 2];
        int vi = 0;
        for (int j = 0; j <= gy; j++) {
            for (int i = 0; i <= gx; i++) {
                float fx = i / (float) gx, fy = j / (float) gy;
                verts[vi++] = dx + fx * dw
                        + (MouthWarp.dxFrac(MouthWarp.JARVIS, fx, fy, mouthWide)
                           + FaceAnim.dxFrac(FaceAnim.JARVIS, fx, fy, smile)) * dw;
                verts[vi++] = dy + fy * dh
                        + (MouthWarp.dyFrac(MouthWarp.JARVIS, fx, fy, o)
                           + FaceAnim.dyFrac(FaceAnim.JARVIS, fx, fy, blink, brow, smile)) * dh;
            }
        }
        c.drawBitmapMesh(jarvisBitmap, gx, gy, verts, 0, null, 0, p);

        // Aankhon ka laal glow pulse (bolte/sunte zyada, shaant me halka)
        float eyePulse = state == HudRingView.State.SPEAKING
                ? 0.55f + 0.45f * (0.5f + 0.5f * (float) Math.sin(now / 160.0)) + level * 0.5f
                : state == HudRingView.State.LISTENING ? 0.85f : 0.45f;
        if (blink < 0.7f) {
            for (float ex : new float[]{FaceAnim.JARVIS.eyeLX, FaceAnim.JARVIS.eyeRX}) {
                float exx = dx + ex * dw, eyy = dy + FaceAnim.JARVIS.eyeY * dh;
                float r = dw * 0.045f;
                p.setShader(new android.graphics.RadialGradient(exx, eyy, r,
                        Color.argb((int) (110 * Math.min(1.3f, eyePulse)), 255, 70, 30),
                        0, Shader.TileMode.CLAMP));
                c.drawCircle(exx, eyy, r, p);
            }
            p.setShader(null);
        }
        if (o < 0.03f) return true;

        float mx = dx + MouthWarp.JARVIS.mouthX * dw;
        float mw = MouthWarp.JARVIS.mouthW * dw;
        float half = mw * MouthWarp.JARVIS.cavityHalf * (1f + 0.08f * mouthWide);
        for (int layer = 0; layer < 3; layer++) {
            float grow = 1f + layer * 0.06f;
            Path cavity = new Path();
            for (int i = 0; i <= 32; i++) {
                float t = i / 32f;
                float x = mx - half * grow + 2f * half * grow * t;
                float y = dy + MouthWarp.cavityTopY(MouthWarp.JARVIS, t) * dh - layer * 0.8f;
                if (i == 0) cavity.moveTo(x, y); else cavity.lineTo(x, y);
            }
            for (int i = 32; i >= 0; i--) {
                float t = i / 32f;
                float x = mx - half * grow + 2f * half * grow * t;
                float y = dy + MouthWarp.cavityBottomY(MouthWarp.JARVIS, t, o) * dh + layer * 0.8f;
                cavity.lineTo(x, y);
            }
            cavity.close();
            p.setStyle(Paint.Style.FILL);
            int alpha = (int) ((layer == 0 ? 150 : 45) * Math.min(1f, o / 0.7f));
            p.setColor(Color.argb(alpha, 52, 18, 16));
            c.drawPath(cavity, p);
        }
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        long now = System.currentTimeMillis();
        float breathe = FaceAnim.breathScale(now / 1000.0);
        float glowPulse = state == HudRingView.State.SPEAKING
                ? 0.85f + 0.30f * (0.5f + 0.5f * (float) Math.sin(now / 170.0)) + level * 0.4f
                : state == HudRingView.State.LISTENING ? 1.02f : 0.92f;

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
        p.setColor(Color.parseColor("#0A0305"));
        c.drawRect(panel, p);

        // Peeche ghumta reactor ring (Jarvis HUD pehchan)
        float rcx = panel.centerX(), rcy = panel.top + panel.height() * 0.42f;
        float rr = Math.min(w, h) * 0.40f;
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float r = rr * (1f - i * 0.13f);
            p.setStrokeWidth(i == 0 ? 3f : 1.6f);
            p.setColor(Color.argb(i == 0 ? 120 : 70, 255, 38, 56));
            float start = (now / (i % 2 == 0 ? 18 : -24)) % 360;
            c.drawArc(new RectF(rcx - r, rcy - r, rcx + r, rcy + r), start, 105, false, p);
            c.drawArc(new RectF(rcx - r, rcy - r, rcx + r, rcy + r), start + 180, 105, false, p);
        }
        p.setStyle(Paint.Style.FILL);

        if (jarvisBitmap != null) {
            float bw = jarvisBitmap.getWidth(), bh = jarvisBitmap.getHeight();
            float scale = panel.width() / bw * breathe;
            if (bh * scale < panel.height()) scale = panel.height() / bh;
            float dw = bw * scale, dh = bh * scale;
            float dx = panel.centerX() - dw / 2f
                    + FaceAnim.headSwayX(now / 1000.0) * dw;
            float dy = panel.top - (dh - panel.height()) * 0.82f;
            c.save();
            c.rotate(FaceAnim.headTiltDeg(now / 1000.0) * 0.8f,
                    panel.centerX(), panel.top + panel.height() * 0.42f);
            p.setAlpha(Math.min(255, (int) (238 * glowPulse)));
            if (!drawFace(c, dx, dy, dw, dh, now)) {
                c.drawBitmap(jarvisBitmap, null,
                        new RectF(dx, dy, dx + dw, dy + dh), p);
            }
            c.restore();
            p.setAlpha(255);
            // Armor par behtee narangi chamak
            float shX = panel.left + FaceAnim.shimmerPhase(now / 1000.0) * panel.width();
            p.setShader(new LinearGradient(shX - w * 0.16f, panel.bottom,
                    shX + w * 0.16f, panel.top,
                    new int[]{0, Color.argb(24, 255, 140, 70), 0},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(panel, p);
            p.setShader(null);
        }

        // Bolte time neeche awaaz wave
        if (state == HudRingView.State.SPEAKING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 3; i++) {
                float yy = panel.bottom - h * (0.16f + i * 0.035f);
                p.setStrokeWidth(2.5f);
                p.setColor(Color.argb((int) (150 - i * 40), 255, 106, 61));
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

        // Sunte time ring tez ghume
        if (state == HudRingView.State.LISTENING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(Color.argb(200, 63, 224, 143));
            float r = Math.min(w, h) * 0.38f;
            float start = (now / 6) % 360;
            c.drawArc(new RectF(w / 2 - r, h * 0.42f - r, w / 2 + r, h * 0.42f + r),
                    start, 100, false, p);
            c.drawArc(new RectF(w / 2 - r, h * 0.42f - r, w / 2 + r, h * 0.42f + r),
                    start + 180, 100, false, p);
            p.setStyle(Paint.Style.FILL);
        }

        // Scanlines + particles
        p.setColor(Color.argb(20, 255, 120, 90));
        for (float y = panel.top + 3; y < panel.bottom; y += 6f) {
            c.drawRect(panel.left, y, panel.right, y + 1.2f, p);
        }
        for (int i = 0; i < 20; i++) {
            float x = panel.left + ((i * 173) % 100) / 100f * panel.width();
            float y = panel.top + ((i * 271) % 100) / 100f * panel.height() * 0.8f;
            int alpha = 45 + (int) (75 * (0.5 + 0.5 * Math.sin(now / 700.0 + i)));
            p.setColor(Color.argb(alpha, 255, 190, 150));
            c.drawCircle(x, y, 1.5f + (i % 3) * 0.6f, p);
        }

        p.setColor(Color.argb(155, 16, 3, 6));
        c.drawRect(panel.left, panel.bottom - h * 0.13f, panel.right, panel.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f);
        p.setColor(Color.argb(210, 255, 38, 56));
        c.drawPath(panelPath, p);
        p.setStyle(Paint.Style.FILL);

        String verb;
        switch (state) {
            case SPEAKING: verb = "is speaking"; break;
            case THINKING: verb = "is thinking"; break;
            case LISTENING: verb = "is listening"; break;
            default: verb = "is online, Sir"; break;
        }
        String status = displayName.toLowerCase(java.util.Locale.ROOT) + " " + verb;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(15f, w * 0.045f));
        p.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD));
        float tw = p.measureText(status);
        float ty = panel.bottom - h * 0.045f;
        p.setColor(Color.argb(255, 255, 106, 61));
        c.drawCircle(w / 2f - tw / 2f - 16f, ty - p.getTextSize() * 0.32f, 5f, p);
        p.setColor(Color.parseColor("#FFF1E8"));
        c.drawText(status, w / 2f, ty, p);

        postInvalidateDelayed(50);
    }
}
