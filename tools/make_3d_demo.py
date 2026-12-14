#!/usr/bin/env python3
"""3D demo video: Zeno + Jarvis asal mesh ghumte hue (DEMO label).

Phone/PC wala hi mesh (core/avatar_mesh) + wahi image texture rang,
baal/armor geometry core/head3d se. Sir idhar-udhar ghumta hai,
bolte waqt jabda hilta hai — flat image nahi ghum rahi, asal 3D hai.
"""
import math
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "pc-full" / "Mexo-JARVIS-PC-Full"))
from core.avatar_mesh import get_head_mesh
from core import head3d

W, H, FPS, SEC = 1280, 720, 20, 9
mesh = get_head_mesh()
V, N, F = mesh["verts"].astype(float), mesh["normals"].astype(float), mesh["faces"]
JAW, FADE = mesh["jaw"].astype(float), mesh["fade"].astype(float)

# Image texture UV naap (phone Head3DView jaisi)
UV = {True: (0.385, 0.630, 0.545, 0.758), False: (0.395, 0.605, 0.383, 0.570)}


def uv(female, x, y):
    el, er, ey, seam = UV[female]
    slope_x = (er - el) / (2 * 0.283)
    slope_y = (seam - ey) / (-0.545 - 0.079)
    u = min(0.98, max(0.02, (el + er) / 2 + x * slope_x))
    v = min(0.98, max(0.02, ey + (y - 0.079) * slope_y))
    return u, v


imgs = {}
for female, name in ((True, "zeno"), (False, "jarvis")):
    im = Image.open(ROOT / "phone" / "res" / "drawable-nodpi" / f"{name}.jpg")
    imgs[female] = np.asarray(im.convert("RGB")).astype(float)

# Har vertex ka texture rang pehle se
tex_col = {}
for female in (True, False):
    im = imgs[female]
    cols = np.zeros((len(V), 3))
    for i, (x, y, z) in enumerate(V):
        u, v = uv(female, x, y)
        cols[i] = im[int(v * (im.shape[0] - 1)), int(u * (im.shape[1] - 1))]
    tex_col[female] = cols


def rotate(pts, yaw, pitch):
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)
    x = pts[:, 0] * cy + pts[:, 2] * sy
    z = -pts[:, 0] * sy + pts[:, 2] * cy
    y = pts[:, 1] * cp - z * sp
    z2 = pts[:, 1] * sp + z * cp
    return np.stack([x, y, z2], axis=1)


def draw_extra(draw, female, yaw, pitch, cx, cy, r, t, back):
    verts, faces = (head3d.hair_geometry(t) if female
                    else head3d.armor_geometry())
    pts = rotate(np.array(verts, float), yaw, pitch)
    s = head3d.CAM_D / np.maximum(0.35, head3d.CAM_D - pts[:, 2])
    sx, sy = cx + pts[:, 0] * r * s, cy - pts[:, 1] * r * s
    base = (20, 150, 205) if female else (120, 32, 28)
    order = sorted(range(len(faces)),
                   key=lambda i: np.mean(pts[list(faces[i]), 2]))
    for i in order:
        depth = np.mean(pts[list(faces[i]), 2])
        if back and depth > 0.12:
            continue
        if not back and depth <= 0.12:
            continue
        light = 0.45 + 0.55 * max(0.0, min(1.0, (depth + 0.9) / 1.6))
        col = tuple(int(c * light) for c in base)
        draw.polygon([(sx[j], sy[j]) for j in faces[i]], fill=col)


def draw_head(draw, female, yaw, pitch, cx, cy, r, mouth, t):
    verts = V.copy()
    # jabda rig
    a = 0.16 * mouth * JAW
    dy, dz = verts[:, 1] - 0.06, verts[:, 2] + 0.34
    verts[:, 1] = 0.06 + dy * np.cos(a) - dz * np.sin(a)
    verts[:, 2] = -0.34 + dy * np.sin(a) + dz * np.cos(a)
    pts = rotate(verts, yaw, pitch)
    norms = rotate(N, yaw, pitch)
    s = head3d.CAM_D / np.maximum(0.35, head3d.CAM_D - pts[:, 2])
    sx, sy = cx + pts[:, 0] * r * s, cy - pts[:, 1] * r * s
    light_dir = np.array([0.45, 0.55, 0.70])
    light_dir /= np.linalg.norm(light_dir)
    shade = np.clip(0.18 + 0.82 * np.maximum(0, norms @ light_dir), 0, 1)
    li = (0.45 + 0.55 * shade) * (0.35 + 0.65 * FADE)
    tint = np.array([0.72, 1.0, 1.0]) if female else np.array([1.0, 0.78, 0.72])
    cols = np.clip(tex_col[female] * li[:, None] * tint[None, :], 0, 255)
    depth = pts[F, 2].mean(axis=1)
    order = np.argsort(depth)
    accent = (64, 224, 255) if female else (255, 90, 70)
    for fi in order:
        idx = F[fi]
        col = tuple(cols[idx].mean(axis=0).astype(int))
        draw.polygon([(sx[j], sy[j]) for j in idx], fill=col)
    # wireframe halka
    for fi in order[::2]:
        a, b = F[fi][0], F[fi][1]
        if pts[a, 2] < -0.15 and pts[b, 2] < -0.15:
            continue
        draw.line([(sx[a], sy[a]), (sx[b], sy[b])],
                  fill=tuple(int(c * 0.35) for c in accent), width=1)
    # aankh glow
    for eye in (mesh["landmarks"]["eye_l"], mesh["landmarks"]["eye_r"]):
        e = rotate(V[eye].mean(axis=0, keepdims=True), yaw, pitch)[0]
        es = head3d.CAM_D / max(0.35, head3d.CAM_D - e[2])
        ex, ey = cx + e[0] * r * es, cy - e[1] * r * es
        er = r * 0.028 * es
        draw.ellipse([ex - er * 1.9, ey - er * 1.9, ex + er * 1.9, ey + er * 1.9],
                     fill=tuple(int(c * 0.22) for c in accent))
        draw.ellipse([ex - er, ey - er, ex + er, ey + er], fill=accent)


def font(sz):
    for path in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                 "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"):
        if Path(path).exists():
            return ImageFont.truetype(path, sz)
    return ImageFont.load_default()


frames_dir = Path("/tmp/3d-demo-frames")
frames_dir.mkdir(exist_ok=True)
for old in frames_dir.glob("*.png"):
    old.unlink()

for fi in range(FPS * SEC):
    t = fi / FPS
    img = Image.new("RGB", (W, H), (3, 6, 14))
    draw = ImageDraw.Draw(img)
    # beech rekha
    draw.line([(W // 2, 60), (W // 2, H - 40)], fill=(30, 60, 80), width=2)
    for female, cx in ((True, W * 0.25), (False, W * 0.75)):
        yaw = 0.85 * math.sin(t * 0.75 + (0 if female else 1.2))
        pitch = 0.16 * math.sin(t * 0.55 + (0.7 if female else 2.0))
        mouth = max(0.0, 0.55 + 0.45 * math.sin(t * 7.0)) if 2 < t < 7 else 0.0
        cy, r = H * 0.46, 215
        accent = (64, 224, 255) if female else (255, 90, 70)
        for i in range(3):
            rr = r * (1.18 + i * 0.17)
            draw.ellipse([cx - rr, cy - rr * 0.96, cx + rr, cy + rr * 0.96],
                         outline=tuple(int(c * (0.18 + i * 0.12)) for c in accent),
                         width=2)
        draw_extra(draw, female, yaw, pitch, cx, cy, r, t, back=True)
        draw_head(draw, female, yaw, pitch, cx, cy, r, mouth, t)
        draw_extra(draw, female, yaw, pitch, cx, cy, r, t, back=False)
        name = "ZENO 3D" if female else "JARVIS 3D"
        draw.text((cx, H - 58), name, font=font(34), fill=accent, anchor="mm")
        draw.text((cx, 92), "drag karke ghumao", font=font(20),
                  fill=(170, 200, 215), anchor="mm")
    draw.rectangle([0, 0, W, 46], fill=(120, 10, 16))
    draw.text((W // 2, 23), "DEMO — asal 3D mesh, phone/PC par aisa dikhega",
              font=font(24), fill=(255, 235, 235), anchor="mm")
    img.save(frames_dir / f"f{fi:04d}.png")

out = ROOT / "3D-Demo.mp4"
subprocess.run(["ffmpeg", "-y", "-framerate", str(FPS),
                "-i", str(frames_dir / "f%04d.png"),
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                str(out)], check=True, capture_output=True)
print(out, out.stat().st_size, "bytes")
