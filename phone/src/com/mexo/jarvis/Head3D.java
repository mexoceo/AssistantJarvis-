package com.mexo.jarvis;

/**
 * Asal 3D holographic sir — phone par.
 *
 * Geometry asal human face mesh hai (MediaPipe canonical face model,
 * Apache-2.0, PC ke core/face_model.obj se) + cranium/neck, jo
 * res/raw/head3d.bin me band hai (tools/make_head3d_asset.py).
 * Ye class shudh math hai (Android nahi) taaki unit test ho sake:
 * yaw/pitch rotation, perspective projection, jabda rig, roshni
 * (normal shading), Zeno ke lambe baal aur Jarvis ke armor kandhe
 * bhi asal 3D geometry ke roop me yahin bante hain.
 *
 * Coordinate: +x dayein, +y upar, +z chehre se bahar.
 * y=+1 taaj, y=-1 thuddi, aankhein y~0.08 par.
 */
public final class Head3D {
    public final float[] verts;    // nv*3
    public final float[] normals;  // nv*3
    public final float[] jaw;      // nv 0..1
    public final float[] fade;     // nv 0..1 (neck fade)
    public final int[] faces;      // nf*3
    public final int nFace;        // pehle itne verts asal chehra hain
    public final float[] eyeL, eyeR, lip;

    public static final float CAM_D = 4.6f;      // perspective camera doori
    public static final float JAW_MAX = 0.16f;   // radian, poora munh khulna
    public static final float[] JAW_PIVOT = {0f, 0.06f, -0.34f};

    public Head3D(float[] verts, float[] normals, float[] jaw, float[] fade,
                  int[] faces, int nFace, float[] eyeL, float[] eyeR,
                  float[] lip) {
        this.verts = verts; this.normals = normals; this.jaw = jaw;
        this.fade = fade; this.faces = faces; this.nFace = nFace;
        this.eyeL = eyeL; this.eyeR = eyeR; this.lip = lip;
    }

    public int nv() { return verts.length / 3; }
    public int nf() { return faces.length / 3; }

    /** Ek bindu ko jabda + yaw/pitch se ghumao. out[3] me likhta hai. */
    public static void rotatePoint(float x, float y, float z, float jawW,
                                   float mouthOpen, float yaw, float pitch,
                                   float[] out) {
        // Jabda: kaan ke paas ke pivot par neeche ghumao (asal mandible)
        if (jawW > 0f && mouthOpen > 0f) {
            float a = JAW_MAX * mouthOpen * jawW;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float dy = y - JAW_PIVOT[1], dz = z - JAW_PIVOT[2];
            y = JAW_PIVOT[1] + dy * ca - dz * sa;
            z = JAW_PIVOT[2] + dy * sa + dz * ca;
        }
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
        float x1 = x * cy + z * sy;
        float z1 = -x * sy + z * cy;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float y2 = y * cp - z1 * sp;
        float z2 = y * sp + z1 * cp;
        out[0] = x1; out[1] = y2; out[2] = z2;
    }

    /** Perspective: screen par kahan, kitna bada. return scale. */
    public static float projectScale(float z) {
        return CAM_D / (CAM_D - z);
    }

    /**
     * Poora mesh ghumao. outX/outY screen (cx,cy kendra, r aadhi unchai),
     * outZ gehrai (bada = camera ke paas), outShade 0..1 roshni.
     */
    public void transform(float yaw, float pitch, float mouthOpen,
                          float cx, float cy, float r,
                          float[] outX, float[] outY, float[] outZ,
                          float[] outShade) {
        float[] tmp = new float[3];
        float[] ntmp = new float[3];
        // Roshni upar-dayein-saamne se
        float lx = 0.45f, ly = 0.55f, lz = 0.70f;
        float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll; ly /= ll; lz /= ll;
        for (int i = 0; i < nv(); i++) {
            rotatePoint(verts[i * 3], verts[i * 3 + 1], verts[i * 3 + 2],
                    jaw[i], mouthOpen, yaw, pitch, tmp);
            float s = projectScale(tmp[2]);
            outX[i] = cx + tmp[0] * r * s;
            outY[i] = cy - tmp[1] * r * s;
            outZ[i] = tmp[2];
            rotatePoint(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2],
                    0f, 0f, yaw, pitch, ntmp);
            float d = ntmp[0] * lx + ntmp[1] * ly + ntmp[2] * lz;
            outShade[i] = Math.max(0f, Math.min(1f, 0.18f + 0.82f * Math.max(0f, d)));
        }
    }

    /** Triangle gehrai ke hisaab se peeche-se-aage kram (painter). */
    public int[] sortedFaces(float[] outZ) {
        int nf = nf();
        Integer[] order = new Integer[nf];
        final float[] depth = new float[nf];
        for (int f = 0; f < nf; f++) {
            order[f] = f;
            depth[f] = (outZ[faces[f * 3]] + outZ[faces[f * 3 + 1]]
                    + outZ[faces[f * 3 + 2]]) / 3f;
        }
        java.util.Arrays.sort(order, (a, b) -> Float.compare(depth[a], depth[b]));
        int[] out = new int[nf];
        for (int i = 0; i < nf; i++) out[i] = order[i];
        return out;
    }

    // ---------- Zeno ke lambe baal (asal 3D ribbon geometry) ----------
    /**
     * Sir ke peeche/dono taraf lambe baal ki pattiyan. Har patti sir ke
     * upar se kandhon ke neeche tak behti hai, halki lehar ke saath.
     * @return {verts[], faces[]} — verts nv*3, faces nf*3
     */
    public static float[][] hairGeometry(double tSec) {
        int strands = 26, segs = 14;
        float[] v = new float[strands * (segs + 1) * 2 * 3];
        int vi = 0;
        for (int sIdx = 0; sIdx < strands; sIdx++) {
            // Kona: saamne ka chehra khula, baaki chaaron taraf baal
            double ang = Math.PI * (0.42 + 1.16 * sIdx / (strands - 1.0)); // kinare+peeche, chehra khula
            double dirX = Math.sin(ang), dirZ = Math.cos(ang);
            float width = 0.058f;
            float px = (float) Math.cos(ang), pz = (float) -Math.sin(ang);
            for (int j = 0; j <= segs; j++) {
                float t = j / (float) segs;
                float y = 0.92f - t * 2.45f;                    // taaj -> kandhe ke neeche
                float rad = 0.78f + 0.30f * (float) Math.sin(t * Math.PI * 0.85)
                        + 0.10f * t;
                float wave = 0.045f * (float) Math.sin(t * 9.0 + sIdx * 1.7
                        + tSec * 1.6);
                float cxp = (float) (dirX * rad) + wave * px;
                float czp = (float) (dirZ * rad * 0.92 - 0.10) + wave * pz;
                float wHalf = width * (0.55f + 0.45f * t);
                v[vi++] = cxp - px * wHalf; v[vi++] = y; v[vi++] = czp - pz * wHalf;
                v[vi++] = cxp + px * wHalf; v[vi++] = y; v[vi++] = czp + pz * wHalf;
            }
        }
        int[] f = new int[strands * segs * 6];
        int fi = 0;
        for (int sIdx = 0; sIdx < strands; sIdx++) {
            int base = sIdx * (segs + 1) * 2;
            for (int j = 0; j < segs; j++) {
                int a = base + j * 2;
                f[fi++] = a; f[fi++] = a + 1; f[fi++] = a + 3;
                f[fi++] = a; f[fi++] = a + 3; f[fi++] = a + 2;
            }
        }
        float[] ff = new float[f.length];
        for (int i = 0; i < f.length; i++) ff[i] = f[i];
        return new float[][]{v, ff};
    }

    // ---------- Jarvis ke armor kandhe/chhaati (asal 3D plates) ----------
    /** @return {verts[], faces[]} kandhe ki plates + chhaati. */
    public static float[][] armorGeometry() {
        java.util.ArrayList<Float> v = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> f = new java.util.ArrayList<>();
        // Har kandha: 3 jhuki hui plates, aur beech me chhaati ki plate
        for (int side = -1; side <= 1; side += 2) {
            for (int plate = 0; plate < 3; plate++) {
                float x0 = side * (0.34f + plate * 0.21f);
                float x1 = side * (0.56f + plate * 0.21f);
                float yTop = -1.28f - plate * 0.10f;
                float yBot = -1.62f - plate * 0.10f;
                int base = v.size() / 3;
                float[][] quad = {
                    {x0, yTop, 0.34f}, {x1, yTop - 0.10f, 0.10f},
                    {x1, yBot - 0.10f, -0.05f}, {x0, yBot, 0.30f},
                    {x0, yTop, -0.30f}, {x1, yTop - 0.10f, -0.42f},
                    {x1, yBot - 0.10f, -0.45f}, {x0, yBot, -0.32f}};
                for (float[] q : quad) { v.add(q[0]); v.add(q[1]); v.add(q[2]); }
                int[][] tris = {{0,1,2},{0,2,3},{4,6,5},{4,7,6},
                                {0,4,5},{0,5,1},{3,2,6},{3,6,7}};
                for (int[] t : tris) for (int idx : t) f.add(base + idx);
            }
        }
        int base = v.size() / 3;
        float[][] chest = {
            {-0.42f, -1.30f, 0.38f}, {0.42f, -1.30f, 0.38f},
            {0.30f, -1.95f, 0.30f}, {-0.30f, -1.95f, 0.30f},
            {-0.42f, -1.30f, -0.30f}, {0.42f, -1.30f, -0.30f},
            {0.30f, -1.95f, -0.30f}, {-0.30f, -1.95f, -0.30f}};
        for (float[] q : chest) { v.add(q[0]); v.add(q[1]); v.add(q[2]); }
        int[][] tris = {{0,1,2},{0,2,3},{4,6,5},{4,7,6},
                        {0,4,5},{0,5,1},{3,2,6},{3,6,7}};
        for (int[] t : tris) for (int idx : t) f.add(base + idx);
        float[] vv = new float[v.size()];
        for (int i = 0; i < vv.length; i++) vv[i] = v.get(i);
        float[] ff = new float[f.size()];
        for (int i = 0; i < ff.length; i++) ff[i] = f.get(i);
        return new float[][]{vv, ff};
    }

    /** Drag se yaw/pitch: seema ke andar rakho taaki sir ulta na ghume. */
    public static float clampYaw(float yaw) {
        return Math.max(-1.15f, Math.min(1.15f, yaw));
    }
    public static float clampPitch(float pitch) {
        return Math.max(-0.55f, Math.min(0.55f, pitch));
    }
}
