package com.mexo.jarvis;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Original command-center HUD: reactor core or robotic face, state line
 *  and live waveform. Listening green, thinking amber, speaking ember,
 *  idle crimson/accent. */
public class HudRingView extends View {
    public enum State { IDLE, LISTENING, THINKING, SPEAKING }

    private State state = State.IDLE;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float angle = 0f;
    private long lastFrame = 0L;
    private float audioLevel = 0f;
    private float smoothLevel = 0f;
    private boolean faceMode = true;
    private int accent = Color.parseColor("#FF2638");
    private final float[] bars = new float[36];

    private static final int BG = Color.parseColor("#060405");
    private static final int PANEL = Color.parseColor("#0E0A0B");
    private static final int BORDER = Color.parseColor("#531920");
    private static final int GREEN = Color.parseColor("#3FE08F");
    private static final int AMBER = Color.parseColor("#FFB347");
    private static final int EMBER = Color.parseColor("#FF6A3D");
    private static final int STEEL = Color.parseColor("#5D616B");
    private static final int WHITE = Color.parseColor("#F2F2F4");
    private static final int MUTED_TELEMETRY = Color.parseColor("#7B7F88");

    public HudRingView(Context ctx) {
        super(ctx);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setState(State s) {
        if (s != null && s != state) { state = s; invalidate(); }
    }
    public State getState() { return state; }
    public void setAudioLevel(float level) {
        audioLevel = Math.max(0f, Math.min(1f, level));
    }
    public void setFaceMode(boolean face) { faceMode = face; invalidate(); }
    public boolean isFaceMode() { return faceMode; }
    public void setAccentColor(int color) { accent = color; invalidate(); }

    private int stateColor() {
        switch (state) {
            case LISTENING: return GREEN;
            case THINKING: return AMBER;
            case SPEAKING: return EMBER;
            default: return accent;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float speed, pulseHz;
        switch (state) {
            case LISTENING: speed = 72f; pulseHz = 2.4f; break;
            case THINKING: speed = 230f; pulseHz = 0.9f; break;
            case SPEAKING: speed = 52f; pulseHz = 1.8f; break;
            default: speed = 18f; pulseHz = 0.45f; break;
        }
        angle = (angle + speed * dt) % 360f;
        float target = audioLevel;
        if (state == State.SPEAKING && target < 0.25f) {
            target = 0.35f + 0.25f * (float) Math.abs(Math.sin(now / 1000.0 * 7.0)
                    * Math.sin(now / 1000.0 * 2.7));
        } else if (state == State.THINKING && target < 0.12f) {
            target = 0.16f + 0.08f * (float) Math.sin(now / 1000.0 * 5.0);
        } else if (state == State.IDLE) {
            target = Math.max(target * 0.4f, 0.05f);
        }
        smoothLevel += (target - smoothLevel) * Math.min(1f, dt * 10f);
        audioLevel *= 0.92f;

        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h * 0.46f;
        float base = Math.min(w, h * 0.92f) / 2f;
        float pulse = 1f + (0.018f + smoothLevel * 0.05f)
                * (float) Math.sin(now / 1000.0 * pulseHz * 2 * Math.PI);
        int main = stateColor();
        drawBackdrop(canvas, w, h);
        drawTelemetry(canvas, w, h, main, now);
        if (faceMode) {
            drawReactor(canvas, cx, cy, base * 1.02f, pulse, main);
            drawFace(canvas, cx, cy, base * 0.72f * pulse, main, now);
        } else drawReactor(canvas, cx, cy, base, pulse, main);
        drawStateLine(canvas, w, h, main, now);
        drawWaveform(canvas, w, h, main, now);
        postInvalidateOnAnimation();
    }

    private void drawBackdrop(Canvas canvas, float w, float h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(BG);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(BORDER);
        paint.setAlpha(42);
        float step = Math.max(18f, w / 18f);
        for (float x = step; x < w; x += step) canvas.drawLine(x, 0, x, h, paint);
        for (float y = step; y < h; y += step) canvas.drawLine(0, y, w, y, paint);

        float inset = Math.max(5f, w * 0.018f);
        float cut = Math.max(14f, w * 0.055f);
        Path frame = new Path();
        frame.moveTo(inset + cut, inset);
        frame.lineTo(w - inset - cut, inset);
        frame.lineTo(w - inset, inset + cut);
        frame.lineTo(w - inset, h - inset - cut);
        frame.lineTo(w - inset - cut, h - inset);
        frame.lineTo(inset + cut, h - inset);
        frame.lineTo(inset, h - inset - cut);
        frame.lineTo(inset, inset + cut);
        frame.close();
        paint.setColor(BORDER);
        paint.setAlpha(210);
        paint.setStrokeWidth(Math.max(1.2f, w * 0.004f));
        canvas.drawPath(frame, paint);
        paint.setColor(stateColor());
        paint.setAlpha(235);
        paint.setStrokeWidth(Math.max(2f, w * 0.007f));
        float c = cut * 0.72f;
        canvas.drawLine(inset, inset + c, inset, inset, paint);
        canvas.drawLine(inset, inset, inset + c, inset, paint);
        canvas.drawLine(w - inset - c, inset, w - inset, inset, paint);
        canvas.drawLine(w - inset, inset, w - inset, inset + c, paint);
        canvas.drawLine(inset, h - inset - c, inset, h - inset, paint);
        canvas.drawLine(inset, h - inset, inset + c, h - inset, paint);
        canvas.drawLine(w - inset - c, h - inset, w - inset, h - inset, paint);
        canvas.drawLine(w - inset, h - inset, w - inset, h - inset - c, paint);
        paint.setAlpha(255);
    }

    private void drawReactor(Canvas canvas, float cx, float cy, float base,
                             float pulse, int main) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(main);
        paint.setAlpha(38);
        paint.setStrokeWidth(base * 0.13f);
        float glow = base * 0.82f * pulse;
        oval.set(cx - glow, cy - glow, cx + glow, cy + glow);
        canvas.drawArc(oval, 0, 360, false, paint);

        for (int i = 0; i < 3; i++) {
            float r = base * (0.78f - i * 0.07f) * pulse;
            float squash = 0.34f + 0.18f * (float) Math.abs(Math.sin(
                    Math.toRadians(angle * (0.7f + i * 0.23f) + i * 55)));
            paint.setColor(i == 1 ? WHITE : main);
            paint.setAlpha(i == 1 ? 95 : 150);
            paint.setStrokeWidth(Math.max(1.4f, base * 0.018f));
            canvas.save();
            canvas.rotate(angle * (i == 1 ? -0.55f : 0.75f) + i * 60, cx, cy);
            oval.set(cx - r, cy - r * squash, cx + r, cy + r * squash);
            canvas.drawArc(oval, 0, 360, false, paint);
            canvas.restore();
        }

        float rMain = base * 0.72f * pulse;
        paint.setColor(main);
        paint.setAlpha(255);
        paint.setStrokeWidth(base * 0.045f);
        oval.set(cx - rMain, cy - rMain, cx + rMain, cy + rMain);
        canvas.drawArc(oval, angle, 112, false, paint);
        canvas.drawArc(oval, angle + 142, 68, false, paint);
        canvas.drawArc(oval, angle + 242, 88, false, paint);

        float rTick = base * 0.60f * pulse;
        paint.setColor(WHITE);
        paint.setAlpha(state == State.IDLE ? 125 : 215);
        paint.setStrokeWidth(base * 0.022f);
        oval.set(cx - rTick, cy - rTick, cx + rTick, cy + rTick);
        for (int i = 0; i < 24; i++) {
            canvas.drawArc(oval, -angle * 1.35f + i * 15f,
                    i % 6 == 0 ? 7 : 3.5f, false, paint);
        }

        float rCore = base * 0.43f * pulse;
        paint.setColor(main);
        paint.setAlpha(105);
        paint.setStrokeWidth(Math.max(1.2f, base * 0.014f));
        for (int i = 0; i < 6; i++) {
            float phase = (float) Math.cos(Math.toRadians(angle * 1.7f + i * 30));
            float rx = Math.max(2f, rCore * Math.abs(phase));
            oval.set(cx - rx, cy - rCore, cx + rx, cy + rCore);
            canvas.drawArc(oval, 0, 360, false, paint);
        }
        for (int i = -2; i <= 2; i++) {
            float yy = cy + i * rCore * 0.34f;
            float half = (float) Math.sqrt(Math.max(0,
                    rCore * rCore - Math.pow(i * rCore * 0.34f, 2)));
            canvas.drawLine(cx - half, yy, cx + half, yy, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(main);
        paint.setAlpha(70);
        canvas.drawCircle(cx, cy, rCore * (0.52f + smoothLevel * 0.22f), paint);
        paint.setColor(WHITE);
        paint.setAlpha(235);
        canvas.drawCircle(cx, cy, rCore * (0.20f + smoothLevel * 0.10f), paint);
        paint.setColor(main);
        paint.setAlpha(255);
        canvas.drawCircle(cx, cy, rCore * 0.11f, paint);
    }

    private void drawFace(Canvas canvas, float cx, float cy, float r,
                          int main, long now) {
        Path head = new Path();
        head.moveTo(cx - r * 0.62f, cy - r * 0.72f);
        head.lineTo(cx + r * 0.62f, cy - r * 0.72f);
        head.lineTo(cx + r * 0.78f, cy - r * 0.18f);
        head.lineTo(cx + r * 0.52f, cy + r * 0.72f);
        head.lineTo(cx + r * 0.22f, cy + r * 0.92f);
        head.lineTo(cx - r * 0.22f, cy + r * 0.92f);
        head.lineTo(cx - r * 0.52f, cy + r * 0.72f);
        head.lineTo(cx - r * 0.78f, cy - r * 0.18f);
        head.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#23262C"));
        paint.setAlpha(255);
        canvas.drawPath(head, paint);
        // Silver cheek/forehead panels (apna original robotic face)
        paint.setColor(Color.parseColor("#8A8F99"));
        paint.setAlpha(120);
        Path brow = new Path();
        brow.moveTo(cx - r * 0.58f, cy - r * 0.68f);
        brow.lineTo(cx + r * 0.58f, cy - r * 0.68f);
        brow.lineTo(cx + r * 0.46f, cy - r * 0.40f);
        brow.lineTo(cx - r * 0.46f, cy - r * 0.40f);
        brow.close();
        canvas.drawPath(brow, paint);
        paint.setAlpha(80);
        Path cheekL = new Path();
        cheekL.moveTo(cx - r * 0.72f, cy - r * 0.10f);
        cheekL.lineTo(cx - r * 0.34f, cy + r * 0.06f);
        cheekL.lineTo(cx - r * 0.40f, cy + r * 0.52f);
        cheekL.lineTo(cx - r * 0.58f, cy + r * 0.44f);
        cheekL.close();
        canvas.drawPath(cheekL, paint);
        Path cheekR = new Path();
        cheekR.moveTo(cx + r * 0.72f, cy - r * 0.10f);
        cheekR.lineTo(cx + r * 0.34f, cy + r * 0.06f);
        cheekR.lineTo(cx + r * 0.40f, cy + r * 0.52f);
        cheekR.lineTo(cx + r * 0.58f, cy + r * 0.44f);
        cheekR.close();
        canvas.drawPath(cheekR, paint);
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(main);
        paint.setStrokeWidth(Math.max(2f, r * 0.035f));
        canvas.drawPath(head, paint);
        paint.setColor(STEEL);
        paint.setAlpha(170);
        paint.setStrokeWidth(Math.max(1.2f, r * 0.018f));
        canvas.drawLine(cx - r * 0.58f, cy - r * 0.42f, cx + r * 0.58f, cy - r * 0.42f, paint);
        canvas.drawLine(cx - r * 0.70f, cy + r * 0.05f, cx - r * 0.34f, cy + r * 0.42f, paint);
        canvas.drawLine(cx + r * 0.70f, cy + r * 0.05f, cx + r * 0.34f, cy + r * 0.42f, paint);
        canvas.drawLine(cx, cy - r * 0.72f, cx, cy - r * 0.42f, paint);

        boolean blink = (now % 4200) > 4050;
        float eyeH = blink ? r * 0.018f : r * (0.075f + smoothLevel * 0.035f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#FF2638"));
        paint.setAlpha(70);
        canvas.drawCircle(cx - r * 0.34f, cy - r * 0.12f, r * 0.20f, paint);
        canvas.drawCircle(cx + r * 0.34f, cy - r * 0.12f, r * 0.20f, paint);
        paint.setAlpha(255);
        drawEye(canvas, cx - r * 0.34f, cy - r * 0.12f, r * 0.24f, eyeH, -1);
        drawEye(canvas, cx + r * 0.34f, cy - r * 0.12f, r * 0.24f, eyeH, 1);

        float mouthOpen = r * (0.035f + smoothLevel * 0.16f);
        oval.set(cx - r * 0.30f, cy + r * 0.38f - mouthOpen,
                cx + r * 0.30f, cy + r * 0.38f + mouthOpen);
        canvas.drawRoundRect(oval, mouthOpen, mouthOpen, paint);
        paint.setColor(BG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r * 0.014f));
        for (int i = -2; i <= 2; i++) {
            float x = cx + i * r * 0.11f;
            canvas.drawLine(x, cy + r * 0.38f - mouthOpen,
                    x, cy + r * 0.38f + mouthOpen, paint);
        }
        paint.setColor(main);
        paint.setAlpha(190);
        paint.setStrokeWidth(Math.max(1.4f, r * 0.022f));
        canvas.drawCircle(cx, cy + r * 0.72f, r * 0.11f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy + r * 0.72f, r * 0.035f, paint);
        paint.setAlpha(255);
    }

    private void drawEye(Canvas canvas, float cx, float cy, float w, float h, int side) {
        Path eye = new Path();
        eye.moveTo(cx - w / 2, cy + h * 0.35f * side);
        eye.lineTo(cx - w * 0.18f, cy - h);
        eye.lineTo(cx + w / 2, cy - h * 0.35f * side);
        eye.lineTo(cx + w * 0.18f, cy + h);
        eye.close();
        canvas.drawPath(eye, paint);
    }

    private void drawTelemetry(Canvas canvas, float w, float h, int main, long now) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(Math.max(9f, w * 0.026f));
        String[] left = {"SYS", "MEM", "NET", "MIC"};
        String[] right = {"CORE", "VOICE", "MODE", "LINK"};
        for (int i = 0; i < 4; i++) {
            float y = h * (0.16f + i * 0.13f);
            float level = 0.35f + 0.45f * (float) Math.abs(
                    Math.sin(now / 1000.0 * (0.7 + i * 0.23) + i));
            if (state == State.LISTENING || state == State.SPEAKING) {
                level = Math.max(level, smoothLevel);
            }
            paint.setColor(MUTED_TELEMETRY);
            paint.setAlpha(200);
            canvas.drawText(left[i], w * 0.035f, y, paint);
            paint.setColor(main);
            paint.setAlpha(220);
            canvas.drawRect(w * 0.035f, y + 4, w * 0.035f + w * 0.11f * level,
                    y + 7, paint);
            paint.setColor(MUTED_TELEMETRY);
            paint.setAlpha(200);
            canvas.drawText(right[i], w * 0.875f, y, paint);
            paint.setColor(main);
            paint.setAlpha(220);
            canvas.drawRect(w * 0.875f, y + 4,
                    w * 0.875f + w * 0.09f * (1f - level * 0.6f), y + 7, paint);
        }
        paint.setAlpha(255);
    }

    private void drawStateLine(Canvas canvas, float w, float h, int main, long now) {
        String label;
        switch (state) {
            case LISTENING: label = "LISTENING"; break;
            case THINKING: label = "THINKING"; break;
            case SPEAKING: label = "SPEAKING"; break;
            default: label = "READY"; break;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(main);
        paint.setAlpha(state == State.IDLE && (now / 650) % 2 == 0 ? 150 : 255);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(Math.max(12f, w * 0.045f));
        paint.setLetterSpacing(0.32f);
        canvas.drawText(label, w / 2f, h * 0.865f, paint);
        paint.setLetterSpacing(0f);
        paint.setFakeBoldText(false);
        paint.setAlpha(255);
    }

    private void drawWaveform(Canvas canvas, float w, float h, int main, long now) {
        int n = bars.length;
        float left = w * 0.10f, right = w * 0.90f;
        float baseline = h * 0.935f, maxH = h * 0.052f;
        float slot = (right - left) / n;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, slot * 0.42f));
        for (int i = 0; i < n; i++) {
            float wave = (float) Math.abs(Math.sin(now / 1000.0 * 6.5 + i * 0.72)
                    * Math.sin(now / 1000.0 * 2.3 + i * 0.21));
            float target = 0.08f + smoothLevel * (0.25f + wave * 0.75f);
            bars[i] += (target - bars[i]) * 0.35f;
            float bh = Math.max(2f, bars[i] * maxH);
            float x = left + slot * (i + 0.5f);
            paint.setColor(main);
            paint.setAlpha(225);
            canvas.drawLine(x, baseline - bh, x, baseline + bh * 0.55f, paint);
        }
        paint.setAlpha(255);
    }
}
