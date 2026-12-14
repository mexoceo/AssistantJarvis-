package com.mexo.jarvis;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import java.io.DataInputStream;
import java.io.InputStream;

/**
 * Asal 3D character panel (NEW look) — Zeno aur Jarvis dono.
 *
 * Sir asal human face mesh hai (Head3D), chehre par wahi image texture
 * lagi hai jo 2D look me dikhti hai, isliye chehra pehchana jata hai.
 * Sir dheere idhar-udhar ghumta hai, ungli se ghumao (drag rotate),
 * bolte waqt jabda/honth hilte hain, aankh glow, scanline/particles.
 * Zeno ke lambe baal aur Jarvis ke armor kandhe bhi 3D geometry hain.
 * Halka mesh (810 verts) hai, Canvas.drawVertices se chalta hai —
 * phone par atakega nahi.
 */
public class Head3DView extends View {
    private final boolean female;
    private HudRingView.State state = HudRingView.State.IDLE;
    private float level = 0f;
    private String displayName;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Head3D head;
    private Bitmap faceBitmap;

    // Lip-sync (2D views jaisa hi API)
    private final java.util.ArrayDeque<LipSync> lipQueue = new java.util.ArrayDeque<>();
    private LipSync lipCurrent = null;
    private float mouthOpen = 0f, mouthWide = 0f;
    private long lastMouthMs = 0L;

    // Drag rotate
    private float dragYaw = 0f, dragPitch = 0f, lastTouchX, lastTouchY;
    private long lastDragMs = 0L;
    private boolean dragging = false;

    // Frame buffers (baar-baar allocate nahi)
    private float[] sx, sy, sz, shade, triVerts, triTex;
    private int[] triColors;

    public Head3DView(Context ctx, boolean female) {
        super(ctx);
        this.female = female;
        this.displayName = female ? "Zeno" : "Jarvis";
        try {
            int id = ctx.getResources().getIdentifier("head3d", "raw",
                    ctx.getPackageName());
            if (id != 0) {
                try (InputStream in = ctx.getResources().openRawResource(id);
                     DataInputStream d = new DataInputStream(in)) {
                    byte[] magic = new byte[4];
                    d.readFully(magic);
                    int nv = d.readInt(), nf = d.readInt(), nFace = d.readInt();
                    float[] verts = readFloats(d, nv * 3);
                    float[] normals = readFloats(d, nv * 3);
                    float[] jaw = readFloats(d, nv);
                    float[] fade = readFloats(d, nv);
                    int[] faces = new int[nf * 3];
                    for (int i = 0; i < faces.length; i++) faces[i] = d.readInt();
                    float[] eyeL = readFloats(d, 3);
                    float[] eyeR = readFloats(d, 3);
                    float[] lip = readFloats(d, 3);
                    head = new Head3D(verts, normals, jaw, fade, faces,
                            nFace, eyeL, eyeR, lip);
                    sx = new float[nv]; sy = new float[nv];
                    sz = new float[nv]; shade = new float[nv];
                    triVerts = new float[nf * 3 * 2];
                    triTex = new float[nf * 3 * 2];
                    triColors = new int[nf * 3];
                }
            }
            int bid = ctx.getResources().getIdentifier(
                    female ? "zeno" : "jarvis", "drawable", ctx.getPackageName());
            if (bid != 0) faceBitmap = BitmapFactory.decodeResource(
                    ctx.getResources(), bid);
        } catch (Exception ignored) { }
        setClickable(true);
    }

    private static float[] readFloats(DataInputStream d, int n) throws Exception {
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = d.readFloat();
        return out;
    }

    public void setState(HudRingView.State s) {
        state = s;
        if (s != HudRingView.State.SPEAKING) {
            lipQueue.clear();
            lipCurrent = null;
        }
        invalidate();
    }

    public void speakText(String text, boolean flush) {
        if (text == null || text.trim().isEmpty()) return;
        if (flush) { lipQueue.clear(); lipCurrent = null; }
        lipQueue.add(new LipSync(text));
        if (lipCurrent == null) {
            lipCurrent = lipQueue.poll();
            if (lipCurrent != null)
                lipCurrent.start(System.currentTimeMillis() + 140);
        }
        invalidate();
    }

    public void utteranceDone() {
        lipCurrent = lipQueue.poll();
        if (lipCurrent != null) lipCurrent.start(System.currentTimeMillis() + 60);
        invalidate();
    }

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

    /** Ungli se sir ghumao; chhodo to dheere kendra par wapas. */
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                lastTouchX = e.getX(); lastTouchY = e.getY();
                lastDragMs = System.currentTimeMillis();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    dragYaw = Head3D.clampYaw(dragYaw
                            + (e.getX() - lastTouchX) * 0.008f);
                    dragPitch = Head3D.clampPitch(dragPitch
                            + (e.getY() - lastTouchY) * 0.006f);
                    lastTouchX = e.getX(); lastTouchY = e.getY();
                    lastDragMs = System.currentTimeMillis();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                lastDragMs = System.currentTimeMillis();
                performClick();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    // Image texture UV: mesh bindu -> image ke chehre par wahi jagah.
    // Aankh aur honth ki naap se seedhi rekha (FaceAnim/MouthWarp geometry).
    private float uvX(float meshX) {
        FaceAnim.Geometry g = female ? FaceAnim.ZENO : FaceAnim.JARVIS;
        float eyeMeshX = 0.283f;   // mesh aankh kendra |x|
        float slope = (g.eyeRX - g.eyeLX) / (2f * eyeMeshX);
        float mid = (g.eyeLX + g.eyeRX) / 2f;
        return Math.max(0.02f, Math.min(0.98f, mid + meshX * slope));
    }

    private float uvY(float meshY) {
        FaceAnim.Geometry g = female ? FaceAnim.ZENO : FaceAnim.JARVIS;
        float eyeMeshY = 0.079f, lipMeshY = -0.545f;
        float slope = (g.mouth.seamY - g.eyeY) / (lipMeshY - eyeMeshY);
        float v = g.eyeY + (meshY - eyeMeshY) * slope;
        return Math.max(0.02f, Math.min(0.98f, v));
    }

    private int accent(float a) {
        return female ? Color.argb((int) a, 64, 224, 255)
                      : Color.argb((int) a, 255, 90, 70);
    }

    /** Ek 3D geometry (baal/armor) ko rang ke saath bharo. */
    private void drawExtra(Canvas c, float[][] geo, float yaw, float pitch,
                           float cx, float cy, float r, int baseColor,
                           boolean backOnly) {
        float[] v = geo[0];
        float[] f = geo[1];
        int nv = v.length / 3, nf = f.length / 3;
        float[] ex = new float[nv], ey = new float[nv], ez = new float[nv];
        float[] tmp = new float[3];
        for (int i = 0; i < nv; i++) {
            Head3D.rotatePoint(v[i * 3], v[i * 3 + 1], v[i * 3 + 2],
                    0f, 0f, yaw, pitch, tmp);
            float s = Head3D.projectScale(tmp[2]);
            ex[i] = cx + tmp[0] * r * s;
            ey[i] = cy - tmp[1] * r * s;
            ez[i] = tmp[2];
        }
        Integer[] order = new Integer[nf];
        final float[] depth = new float[nf];
        for (int i = 0; i < nf; i++) {
            order[i] = i;
            depth[i] = (ez[(int) f[i * 3]] + ez[(int) f[i * 3 + 1]]
                    + ez[(int) f[i * 3 + 2]]) / 3f;
        }
        java.util.Arrays.sort(order, (a, b) -> Float.compare(depth[a], depth[b]));
        float[] tv = new float[nf * 6];
        int[] tc = new int[nf * 3];
        int k = 0, drawn = 0;
        for (int oi = 0; oi < nf; oi++) {
            int i = order[oi];
            if (backOnly && depth[i] > 0.12f) continue;   // saamne wala baad me
            if (!backOnly && depth[i] <= 0.12f) continue;
            float light = 0.45f + 0.55f * Math.max(0f, Math.min(1f,
                    (depth[i] + 0.9f) / 1.6f));
            int col = Color.argb(
                    (int) (Color.alpha(baseColor) * (0.55f + 0.45f * light)),
                    (int) (Color.red(baseColor) * light),
                    (int) (Color.green(baseColor) * light),
                    (int) (Color.blue(baseColor) * light));
            for (int j = 0; j < 3; j++) {
                int idx = (int) f[i * 3 + j];
                tv[k * 2] = ex[idx]; tv[k * 2 + 1] = ey[idx];
                tc[k] = col;
                k++;
            }
            drawn++;
        }
        if (drawn == 0) return;
        p.setShader(null);
        c.drawVertices(Canvas.VertexMode.TRIANGLES, drawn * 3, tv, 0,
                null, 0, tc, 0, null, 0, 0, p);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        long now = System.currentTimeMillis();
        double t = now / 1000.0;

        // Drag chhodne ke baad dheere kendra par wapas
        if (!dragging && now - lastDragMs > 1600) {
            dragYaw *= 0.94f;
            dragPitch *= 0.94f;
        }
        float swayYaw = 0.30f * (float) Math.sin(t * 0.42)
                + 0.08f * (float) Math.sin(t * 0.97 + 1.3);
        float swayPitch = 0.07f * (float) Math.sin(t * 0.31 + 0.7)
                + (state == HudRingView.State.SPEAKING
                        ? 0.03f * (float) Math.sin(t * 5.2) : 0f);
        float yaw = Head3D.clampYaw(swayYaw * (dragging ? 0.25f : 1f) + dragYaw);
        float pitch = Head3D.clampPitch(swayPitch + dragPitch);

        // Munh smooth
        float[] target = mouthTarget(now);
        float dt = lastMouthMs == 0L ? 0.033f : (now - lastMouthMs) / 1000f;
        lastMouthMs = now;
        mouthOpen = MouthWarp.smooth(mouthOpen, target[0], dt);
        mouthWide = MouthWarp.smooth(mouthWide, target[1], dt);
        float open = Math.max(0f, Math.min(1f, mouthOpen));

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
        p.setColor(Color.parseColor(female ? "#02070F" : "#0F0305"));
        c.drawRect(panel, p);

        // Peeche glow rings (3D gehrai ka ehsaas)
        float cx = w / 2f, cy = h * 0.44f;
        float r = Math.min(w, h) * 0.335f
                * FaceAnim.breathScale(t);
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            p.setStrokeWidth(1.4f);
            p.setColor(accent(46 + i * 30));
            float rr = r * (1.18f + i * 0.17f);
            c.drawOval(new RectF(cx - rr, cy - rr * 0.96f,
                    cx + rr, cy + rr * 0.96f), p);
        }
        p.setStyle(Paint.Style.FILL);

        if (head != null) {
            float[][] extra = female ? Head3D.hairGeometry(t)
                                     : Head3D.armorGeometry();
            int extraColor = female ? Color.argb(115, 20, 150, 205)
                                    : Color.argb(225, 120, 32, 28);
            drawExtra(c, extra, yaw, pitch, cx, cy, r, extraColor, true);

            head.transform(yaw, pitch, open, cx, cy, r, sx, sy, sz, shade);
            int[] order = head.sortedFaces(sz);
            float bw = faceBitmap != null ? faceBitmap.getWidth() : 1f;
            float bh = faceBitmap != null ? faceBitmap.getHeight() : 1f;
            int k = 0;
            for (int oi = 0; oi < order.length; oi++) {
                int fIdx = order[oi];
                for (int j = 0; j < 3; j++) {
                    int idx = head.faces[fIdx * 3 + j];
                    triVerts[k * 2] = sx[idx];
                    triVerts[k * 2 + 1] = sy[idx];
                    triTex[k * 2] = uvX(head.verts[idx * 3]) * bw;
                    triTex[k * 2 + 1] = uvY(head.verts[idx * 3 + 1]) * bh;
                    // Roshni + neck fade ko rang me: texture par guna hota hai
                    float li = (0.45f + 0.55f * shade[idx])
                            * (0.35f + 0.65f * head.fade[idx]);
                    int g = (int) (255 * Math.max(0.06f, Math.min(1f, li)));
                    triColors[k] = female ? Color.rgb((int) (g * 0.72f), g, g)
                                          : Color.rgb(g, (int) (g * 0.78f),
                                                      (int) (g * 0.72f));
                    k++;
                }
            }
            if (faceBitmap != null) {
                p.setShader(new BitmapShader(faceBitmap,
                        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            }
            c.drawVertices(Canvas.VertexMode.TRIANGLES, order.length * 3,
                    triVerts, 0, triTex, 0, triColors, 0, null, 0, 0, p);
            p.setShader(null);

            // Holographic wireframe upar (har teesra kinara)
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.8f);
            Path wire = new Path();
            for (int oi = 0; oi < order.length; oi += 2) {
                int fIdx = order[oi];
                int a = head.faces[fIdx * 3], b = head.faces[fIdx * 3 + 1];
                if (sz[a] < -0.15f && sz[b] < -0.15f) continue; // peeche wala chhodo
                wire.moveTo(sx[a], sy[a]);
                wire.lineTo(sx[b], sy[b]);
            }
            p.setColor(accent(64));
            c.drawPath(wire, p);
            p.setStyle(Paint.Style.FILL);

            drawExtra(c, extra, yaw, pitch, cx, cy, r, extraColor, false);

            // Aankh glow (jhapak par band)
            float blink = FaceAnim.blinkAmount(t);
            float facing = Math.max(0f, (float) Math.cos(yaw));
            if (blink < 0.7f && facing > 0.25f) {
                float[] tmp = new float[3];
                for (float[] eye : new float[][]{head.eyeL, head.eyeR}) {
                    Head3D.rotatePoint(eye[0], eye[1], eye[2] + 0.02f,
                            0f, 0f, yaw, pitch, tmp);
                    float s = Head3D.projectScale(tmp[2]);
                    float ex = cx + tmp[0] * r * s;
                    float ey = cy - tmp[1] * r * s;
                    float er = r * 0.028f * s * (1f - blink)
                            * (state == HudRingView.State.SPEAKING ? 1.25f : 1f);
                    p.setColor(accent(70));
                    c.drawCircle(ex, ey, er * 1.9f, p);
                    p.setColor(accent(235));
                    c.drawCircle(ex, ey, er, p);
                }
            }
            // Jarvis chhaati reactor glow
            if (!female) {
                float[] tmp = new float[3];
                Head3D.rotatePoint(0f, -1.62f, 0.42f, 0f, 0f, yaw, pitch, tmp);
                float s = Head3D.projectScale(tmp[2]);
                float rx = cx + tmp[0] * r * s, ry = cy - tmp[1] * r * s;
                p.setColor(Color.argb(80, 255, 140, 60));
                c.drawCircle(rx, ry, r * 0.11f * s, p);
                p.setColor(Color.argb(240, 255, 190, 120));
                c.drawCircle(rx, ry, r * 0.05f * s, p);
            }
        }

        // Bolte time glow wave, sunte time ring
        if (state == HudRingView.State.SPEAKING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 3; i++) {
                float yy = panel.bottom - h * (0.16f + i * 0.035f);
                p.setStrokeWidth(2.5f);
                p.setColor(accent(150 - i * 40));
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
        if (state == HudRingView.State.LISTENING) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(accent(200));
            float rr = Math.min(w, h) * 0.40f;
            float start = (now / 6) % 360;
            c.drawArc(new RectF(cx - rr, cy - rr, cx + rr, cy + rr),
                    start, 100, false, p);
            c.drawArc(new RectF(cx - rr, cy - rr, cx + rr, cy + rr),
                    start + 180, 100, false, p);
            p.setStyle(Paint.Style.FILL);
        }

        // Scanlines + particles + "3D" nishan
        p.setColor(accent(20));
        for (float y = panel.top + 3; y < panel.bottom; y += 6f) {
            c.drawRect(panel.left, y, panel.right, y + 1.2f, p);
        }
        for (int i = 0; i < 20; i++) {
            float x = panel.left + ((i * 173) % 100) / 100f * panel.width();
            float y = panel.top + ((i * 271) % 100) / 100f * panel.height() * 0.8f;
            int alpha = 50 + (int) (80 * (0.5 + 0.5 * Math.sin(now / 700.0 + i)));
            p.setColor(accent(alpha));
            c.drawCircle(x, y, 1.5f + (i % 3) * 0.6f, p);
        }
        p.setTextAlign(Paint.Align.RIGHT);
        p.setTextSize(Math.max(13f, w * 0.038f));
        p.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD));
        p.setColor(accent(220));
        c.drawText("3D", panel.right - w * 0.035f, panel.top + h * 0.055f, p);

        p.setColor(Color.argb(150, 2, 10, 20));
        c.drawRect(panel.left, panel.bottom - h * 0.13f, panel.right, panel.bottom, p);
        c.restore();

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f);
        p.setColor(accent(200));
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
        p.setColor(accent(255));
        c.drawCircle(w / 2f - tw / 2f - 16f, ty - p.getTextSize() * 0.32f, 5f, p);
        p.setColor(Color.parseColor("#E8FBFF"));
        c.drawText(status, w / 2f, ty, p);

        postInvalidateDelayed(40);   // ~25fps, battery halki
    }
}
