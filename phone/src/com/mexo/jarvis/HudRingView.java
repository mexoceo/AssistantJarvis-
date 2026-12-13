package com.mexo.jarvis;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Lightweight arc-reactor style HUD ring drawn with Canvas (no libraries).
 *  States change rotation speed and pulse: IDLE slow, LISTENING fast pulse,
 *  THINKING fast spin, SPEAKING medium pulse. */
public class HudRingView extends View {

    public enum State { IDLE, LISTENING, THINKING, SPEAKING }

    private State state = State.IDLE;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float angle = 0f;
    private long lastFrame = 0L;

    private static final int ACCENT = Color.parseColor("#38BDF8");
    private static final int DEEP = Color.parseColor("#0369A1");
    private static final int CORE = Color.parseColor("#BAE6FD");

    public HudRingView(Context ctx) {
        super(ctx);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setState(State s) {
        if (s != null && s != state) {
            state = s;
            invalidate();
        }
    }

    public State getState() {
        return state;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;

        float speed;
        float pulseHz;
        float pulseAmp;
        switch (state) {
            case LISTENING: speed = 70f;  pulseHz = 2.2f; pulseAmp = 0.05f; break;
            case THINKING:  speed = 220f; pulseHz = 0.8f; pulseAmp = 0.02f; break;
            case SPEAKING:  speed = 45f;  pulseHz = 1.6f; pulseAmp = 0.045f; break;
            case IDLE:
            default:        speed = 18f;  pulseHz = 0.5f; pulseAmp = 0.015f; break;
        }
        angle = (angle + speed * dt) % 360f;
        float pulse = 1f + pulseAmp * (float) Math.sin(now / 1000.0 * pulseHz * 2 * Math.PI);

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float base = Math.min(getWidth(), getHeight()) / 2f;

        // Soft outer glow ring.
        float rGlow = base * 0.94f * pulse;
        paint.setColor(DEEP);
        paint.setAlpha(70);
        paint.setStrokeWidth(base * 0.10f);
        oval.set(cx - rGlow, cy - rGlow, cx + rGlow, cy + rGlow);
        canvas.drawArc(oval, 0, 360, false, paint);

        // Main rotating arc segments (long arcs with gaps).
        float rMain = base * 0.86f * pulse;
        paint.setColor(ACCENT);
        paint.setAlpha(255);
        paint.setStrokeWidth(base * 0.055f);
        oval.set(cx - rMain, cy - rMain, cx + rMain, cy + rMain);
        canvas.drawArc(oval, angle, 110, false, paint);
        canvas.drawArc(oval, angle + 140, 70, false, paint);
        canvas.drawArc(oval, angle + 240, 90, false, paint);

        // Inner counter-rotating dashed-looking segments.
        float rInner = base * 0.72f * pulse;
        paint.setColor(CORE);
        paint.setAlpha(state == State.IDLE ? 140 : 220);
        paint.setStrokeWidth(base * 0.03f);
        oval.set(cx - rInner, cy - rInner, cx + rInner, cy + rInner);
        for (int i = 0; i < 12; i++) {
            canvas.drawArc(oval, -angle * 1.4f + i * 30f, 14, false, paint);
        }

        // Thin static guide circle.
        float rGuide = base * 0.60f;
        paint.setColor(DEEP);
        paint.setAlpha(160);
        paint.setStrokeWidth(Math.max(1.5f, base * 0.012f));
        oval.set(cx - rGuide, cy - rGuide, cx + rGuide, cy + rGuide);
        canvas.drawArc(oval, 0, 360, false, paint);

        paint.setAlpha(255);
        postInvalidateOnAnimation();
    }
}
