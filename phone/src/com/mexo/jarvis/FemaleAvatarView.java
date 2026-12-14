package com.mexo.jarvis;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Zeno — cyan holographic female silhouette (reel jaisa look, apna Canvas):
 * lambe lehrate baal, dhundhla chamakta chehra, kandhe tak bust,
 * scanline + glow, saans leti movement, bolte time glow pulse.
 */
public class FemaleAvatarView extends View {
    private HudRingView.State state = HudRingView.State.IDLE;
    private float level = 0f;
    private String displayName = "Zeno";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FemaleAvatarView(Context ctx) {
        super(ctx);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // blur glow ke liye
    }

    public void setState(HudRingView.State s) { state = s; invalidate(); }
    public void setLevel(float l) { level = Math.max(0f, Math.min(1f, l)); }
    public void setDisplayName(String n) {
        if (n != null && !n.trim().isEmpty()) displayName = n.trim();
        invalidate();
    }

    private Path silhouette(float cx, float cy, float r, float sway) {
        Path path = new Path();
        // Sir + lambe baal (left side lehrate hue) + kandhe/bust
        path.moveTo(cx + r * 0.10f, cy - r * 1.18f);
        path.cubicTo(cx + r * 0.62f, cy - r * 1.22f,
                cx + r * 0.78f, cy - r * 0.72f, cx + r * 0.66f, cy - r * 0.30f);
        path.cubicTo(cx + r * 0.95f, cy + r * 0.05f,
                cx + r * 1.28f, cy + r * 0.42f, cx + r * 1.38f, cy + r * 0.95f);
        path.lineTo(cx - r * 1.30f, cy + r * 0.95f);
        path.cubicTo(cx - r * 1.05f + sway, cy + r * 0.55f,
                cx - r * 0.72f - sway, cy + r * 0.30f, cx - r * 0.88f + sway, cy - r * 0.05f);
        path.cubicTo(cx - r * 1.02f - sway, cy - r * 0.38f,
                cx - r * 0.70f, cy - r * 0.52f, cx - r * 0.78f + sway, cy - r * 0.82f);
        path.cubicTo(cx - r * 0.62f, cy - r * 1.16f,
                cx - r * 0.28f, cy - r * 1.24f, cx + r * 0.10f, cy - r * 1.18f);
        path.close();
        return path;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        long now = System.currentTimeMillis();
        float breathe = 1f + 0.018f * (float) Math.sin(now / 900.0);
        float sway = (float) Math.sin(now / 1300.0) * w * 0.012f;
        float glowPulse = state == HudRingView.State.SPEAKING
                ? 0.75f + 0.45f * (0.5f + 0.5f * (float) Math.sin(now / 160.0)) + level * 0.5f
                : state == HudRingView.State.LISTENING ? 1.05f : 0.85f;

        // Panel: dark navy, kate hue kone, cyan border (reel jaisa)
        float pad = w * 0.03f;
        RectF panel = new RectF(pad, pad, w - pad, h - pad);
        Path panelPath = new Path();
        float cut = w * 0.07f;
        panelPath.moveTo(panel.left + cut, panel.top);
        panelPath.lineTo(panel.right - cut, panel.top);
        panelPath.lineTo(panel.right, panel.top + cut);
        panelPath.lineTo(panel.right, panel.bottom - cut);
        panelPath.lineTo(panel.right - cut, panel.bottom);
        panelPath.lineTo(panel.left + cut, panel.bottom);
        panelPath.lineTo(panel.left, panel.bottom - cut);
        panelPath.lineTo(panel.left, panel.top + cut);
        panelPath.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 0, h,
                Color.parseColor("#04101F"), Color.parseColor("#02070F"),
                Shader.TileMode.CLAMP));
        c.drawPath(panelPath, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f);
        p.setColor(Color.argb(200, 64, 224, 255));
        c.drawPath(panelPath, p);
        p.setStyle(Paint.Style.FILL);

        float cx = w / 2f, cy = h * 0.46f;
        float r = Math.min(w, h) * 0.30f * breathe;

        c.save();
        c.clipPath(panelPath);
        // Bahari glow (blur wali badi silhouette)
        Path sil = silhouette(cx, cy, r, sway);
        p.setMaskFilter(new BlurMaskFilter(r * 0.22f, BlurMaskFilter.Blur.NORMAL));
        p.setColor(Color.argb((int) (120 * glowPulse), 0, 200, 255));
        c.drawPath(sil, p);
        p.setMaskFilter(new BlurMaskFilter(r * 0.08f, BlurMaskFilter.Blur.NORMAL));
        p.setColor(Color.argb((int) (170 * glowPulse), 64, 224, 255));
        c.drawPath(sil, p);
        p.setMaskFilter(null);
        // Andar ki chamak: gradient bhari silhouette
        p.setShader(new LinearGradient(cx - r, cy - r * 1.2f, cx + r, cy + r,
                new int[]{Color.argb(235, 190, 250, 255),
                        Color.argb(200, 64, 224, 255),
                        Color.argb(90, 0, 120, 200)},
                null, Shader.TileMode.CLAMP));
        c.drawPath(silhouette(cx, cy, r * 0.94f, sway), p);
        p.setShader(null);
        // Chehre ki naram roshni (dhundhla chamakta chehra)
        p.setMaskFilter(new BlurMaskFilter(r * 0.18f, BlurMaskFilter.Blur.NORMAL));
        p.setColor(Color.argb((int) (190 * glowPulse), 220, 252, 255));
        c.drawOval(new RectF(cx + r * 0.02f, cy - r * 1.02f,
                cx + r * 0.58f, cy - r * 0.28f), p);
        // Baalon ki lehren (cyan rekhaein)
        p.setMaskFilter(new BlurMaskFilter(r * 0.05f, BlurMaskFilter.Blur.NORMAL));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 5; i++) {
            p.setStrokeWidth(r * (0.05f - i * 0.006f));
            p.setColor(Color.argb((int) ((200 - i * 28) * glowPulse), 140, 240, 255));
            Path wave = new Path();
            float sx = cx - r * (0.18f + i * 0.13f);
            wave.moveTo(sx + r * 0.35f, cy - r * 1.12f);
            wave.cubicTo(sx - r * 0.25f + sway, cy - r * 0.65f,
                    sx + r * 0.18f - sway, cy - r * 0.15f,
                    sx - r * 0.30f + sway, cy + r * (0.45f + i * 0.08f));
            c.drawPath(wave, p);
        }
        // Kandhe ki chamak rekha
        p.setStrokeWidth(r * 0.045f);
        p.setColor(Color.argb((int) (210 * glowPulse), 190, 250, 255));
        Path shoulder = new Path();
        shoulder.moveTo(cx - r * 1.05f, cy + r * 0.78f);
        shoulder.cubicTo(cx - r * 0.4f, cy + r * 0.38f,
                cx + r * 0.55f, cy + r * 0.40f, cx + r * 1.22f, cy + r * 0.88f);
        c.drawPath(shoulder, p);
        p.setMaskFilter(null);
        p.setStyle(Paint.Style.FILL);
        // Scanlines
        p.setColor(Color.argb(26, 120, 230, 255));
        for (float y = panel.top + 4; y < panel.bottom; y += 7f) {
            c.drawRect(panel.left, y, panel.right, y + 1.4f, p);
        }
        // Chhote sitare / particles
        for (int i = 0; i < 22; i++) {
            float x = panel.left + ((i * 173) % 100) / 100f * panel.width();
            float y = panel.top + ((i * 271) % 100) / 100f * panel.height() * 0.85f;
            int alpha = 60 + (int) (90 * (0.5 + 0.5 * Math.sin(now / 700.0 + i)));
            p.setColor(Color.argb(alpha, 180, 245, 255));
            c.drawCircle(x, y, 1.6f + (i % 3) * 0.7f, p);
        }
        c.restore();

        // Status text reel jaisa: "● zeno is speaking"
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
        float tx = cx - tw / 2f;
        float ty = h * 0.90f;
        p.setColor(Color.argb(255, 140, 240, 255));
        c.drawCircle(tx - 16f, ty - p.getTextSize() * 0.32f, 5f, p);
        p.setColor(Color.parseColor("#E8FBFF"));
        c.drawText(status, cx, ty, p);

        postInvalidateDelayed(state == HudRingView.State.IDLE ? 160 : 50);
    }
}
