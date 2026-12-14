"""Jarvis lip-sync demo video + preview: asal core/lipsync.py timeline par lips chalte hain.

DEMO hai, asal phone recording nahi — har frame par label hai.
Chalao: /tmp/ttsvenv/bin/python tools/make_jarvis_demo.py  (gTTS chahiye)
"""
import math
import os
import subprocess
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..",
                                "pc-full", "Mexo-JARVIS-PC-Full"))
from core.lipsync import LipSync
from core import mouthwarp, faceanim
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), "..")
SRC = os.path.join(ROOT, "pc-full", "Mexo-JARVIS-PC-Full", "core", "jarvis.jpg")
OUT = os.path.join(ROOT, "Jarvis-Lips-Demo.mp4")
PREVIEW = os.path.join(ROOT, "Jarvis-Preview.png")
WORK = os.path.join(ROOT, ".jarvis_demo_frames")
os.makedirs(WORK, exist_ok=True)

TEXT = ("Sir, main Jarvis hu. System online hai. "
        "Bataiye Mexo, aaj kya kaam karna hai?")
FPS = 30


def font(size, bold=True):
    names = ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
             else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]
    for n in names:
        if os.path.exists(n):
            return ImageFont.truetype(n, size)
    return ImageFont.load_default()


_grid_cache = {}


def _warp_region(img, o, wide, blink=0.0, brow=0.0, smile=0.0):
    """Mouth hisse par smooth bilinear remap (mesh/cell kinare nahi)."""
    import numpy as np
    W, H = img.size
    x0, x1, y0, y1 = int(0.18 * W), int(0.84 * W), int(0.26 * H), int(0.74 * H)
    key = (W, H)
    if key not in _grid_cache:
        ys, xs = np.mgrid[y0:y1, x0:x1].astype(np.float64)
        _grid_cache[key] = (xs, ys, xs / W, ys / H)
    xs, ys, fx, fy = _grid_cache[key]
    rise = np.clip((fy - (mouthwarp.JARVIS.seam_y - 0.005)) / 0.016, 0, 1)
    rise = rise * rise * (3 - 2 * rise)
    t = (fy - mouthwarp.JARVIS.seam_y) / (mouthwarp.JARVIS.chin_y + 0.014 - mouthwarp.JARVIS.seam_y)
    decline = np.where(t <= 0, 1.0, np.where(t >= 1, 0.0,
                       np.cos(np.clip(t, 0, 1) * np.pi / 2) ** 0.9))
    fall = rise * decline
    gx = np.exp(-((fx - mouthwarp.JARVIS.mouth_x) / (mouthwarp.JARVIS.mouth_w * 0.46)) ** 2)
    dy = o * mouthwarp.JARVIS.max_drop * H * gx * fall
    gx2 = np.exp(-((fx - mouthwarp.JARVIS.mouth_x) / (mouthwarp.JARVIS.mouth_w * 0.50)) ** 2)
    dx = (fx - mouthwarp.JARVIS.mouth_x) * 0.045 * wide * W * gx2 * fall
    # Jeevant chehra: aankh jhapak + bhaunh + muskurahat (asal pixels warp)
    def _g(cx, cy, sx, sy):
        return np.exp(-((fx - cx) / sx) ** 2 - ((fy - cy) / sy) ** 2)
    for _ex in (faceanim.JARVIS.eye_l_x, faceanim.JARVIS.eye_r_x):
        dy = dy + (faceanim.JARVIS.eye_y - fy) * 0.82 * blink * H * _g(_ex, faceanim.JARVIS.eye_y, 0.048, 0.030)
        dy = dy - 0.0045 * brow * H * _g(_ex, faceanim.JARVIS.brow_y, 0.062, 0.022)
    for _cx, _sgn in ((0.400, -1), (0.600, 1)):
        _gg = _g(_cx, mouthwarp.JARVIS.seam_y, 0.032, 0.020)
        dy = dy - 0.006 * smile * H * _gg
        dx = dx + _sgn * 0.003 * smile * W * _gg
    sx = np.clip(xs - dx, 0, W - 1.001)
    sy = np.clip(ys - dy, 0, H - 1.001)
    arr = np.asarray(img).astype(np.float64)
    ix, iy = sx.astype(int), sy.astype(int)
    ax, ay = (sx - ix)[..., None], (sy - iy)[..., None]
    top = arr[iy, ix] * (1 - ax) + arr[iy, ix + 1] * ax
    bot = arr[iy + 1, ix] * (1 - ax) + arr[iy + 1, ix + 1] * ax
    region = top * (1 - ay) + bot * ay
    # kinare par asal image me naram milao
    edge = np.clip(np.minimum(np.minimum(xs - x0, x1 - 1 - xs) / 14,
                              np.minimum(ys - y0, y1 - 1 - ys) / 14), 0, 1)
    edge = (edge * edge * (3 - 2 * edge))[..., None]
    out = arr.copy()
    out[y0:y1, x0:x1] = region * edge + arr[y0:y1, x0:x1] * (1 - edge)
    return Image.fromarray(np.clip(out, 0, 255).astype("uint8"), "RGBA")


def draw_mouth(img, o, wide, t_sec=0.0, speaking=False, listening=False):
    """Phone/PC jaisa hi asal-honth warp, v8.5 smooth: bilinear remap
    (cell kinare nahi), cavity naram/chhoti, seam nahi phat-ti."""
    blink = faceanim.blink_amount(t_sec)
    brow = faceanim.brow_amount(t_sec, speaking, listening)
    smile = faceanim.smile_amount(t_sec, speaking) * 0.55
    img = _warp_region(img.convert("RGBA"), o, wide, blink, brow, smile)
    if o < 0.03:
        return img
    W, H = img.size
    # Munh ka andhera: kone se andar, naram kinara, gehra laal-bhoora
    mx, mw = mouthwarp.JARVIS.mouth_x * W, mouthwarp.JARVIS.mouth_w * W
    half = mw * mouthwarp.JARVIS.cavity_half * (1 + 0.08 * wide)
    pts = [(mx - half + 2 * half * i / 32, mouthwarp.cavity_top_y(i / 32, mouthwarp.JARVIS) * H)
           for i in range(33)]
    pts += [(mx - half + 2 * half * i / 32,
             mouthwarp.cavity_bottom_y(i / 32, o, mouthwarp.JARVIS) * H) for i in range(32, -1, -1)]
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).polygon(pts, fill=int(175 * min(1.0, o / 0.7)))
    mask = mask.filter(ImageFilter.GaussianBlur(2.2))
    # kone par andhera dheere khatm ho (kaale kone wala glitch nahi)
    import numpy as _np
    _m = _np.asarray(mask).astype(_np.float64)
    _xs = _np.arange(W)
    _taper = _np.sin(_np.pi * _np.clip((_xs - (mx - half)) / (2 * half), 0, 1)) ** 0.7
    mask = Image.fromarray((_m * _taper[None, :]).astype("uint8"))
    dark = Image.new("RGBA", (W, H), (52, 18, 16, 255))
    return Image.composite(dark, img, mask)


def main():
    # 1) Awaaz (Hindi female TTS)
    raw = os.path.join(WORK, "voice.mp3")
    lip = LipSync(TEXT)
    try:
        from gtts import gTTS
        gTTS(TEXT, lang="hi").save(raw)
        dur = float(subprocess.check_output(
            ["ffprobe", "-v", "error", "-show_entries", "format=duration",
             "-of", "csv=p=0", raw]).strip())
        print(f"voice {dur:.1f}s")
    except Exception as e:  # TTS band ho to bina awaaz preview (lips wahi)
        print("TTS nahi mila, bina awaaz preview:", e)
        raw = None
        dur = lip.total
    lip.start(0)
    scale = lip.total / dur          # timeline ko asal awaaz ki lambai par bithao
    lead, tail = 0.7, 1.2            # bolne se pehle/baad shaant chehra
    total = lead + dur + tail
    base = Image.open(SRC).convert("RGB")

    W, H = 720, 1080
    mouth_open = mouth_wide = 0.0
    frames = int(total * FPS)
    for f in range(frames):
        t = f / FPS
        speaking = lead <= t < lead + dur
        if speaking:
            t_open, t_wide = lip.sample((t - lead) * scale)
        else:
            t_open, t_wide = 0.0, 0.0
        mouth_open = mouthwarp.smooth(mouth_open, t_open, 1 / FPS)
        mouth_wide = mouthwarp.smooth(mouth_wide, t_wide, 1 / FPS)

        face = draw_mouth(base.copy(), min(0.88, mouth_open), mouth_wide,
                          t_sec=t, speaking=speaking)
        # Halki sir harkat + saans
        face = face.rotate(faceanim.head_tilt_deg(t), resample=Image.BICUBIC,
                           center=(face.width / 2, face.height * 0.45))
        # panel me center-crop (phone jaisa)
        panel_h = 760
        sc = W / face.width
        fh = int(face.height * sc)
        face = face.resize((W, fh))
        top = max(0, int((fh - panel_h) * 0.85))
        canvas = Image.new("RGB", (W, H), (10, 3, 5))
        sway = int(faceanim.head_sway_x(t) * W)
        canvas.paste(face.crop((0, top, W, top + panel_h)), (sway, 120))
        # Baalon me behtee chamak ki halki patti
        _sh = Image.new("RGBA", (W, panel_h), (0, 0, 0, 0))
        _sd = ImageDraw.Draw(_sh)
        _cx = faceanim.shimmer_phase(t) * W
        for _i in range(46):
            _a = int(26 * (1 - abs(_i - 23) / 23))
            _sd.line([(_cx + _i * 3 - 70, panel_h), (_cx + _i * 3 + 130, 0)],
                     fill=(255, 140, 70, _a), width=3)
        canvas.paste(Image.alpha_composite(
            canvas.crop((0, 120, W, 120 + panel_h)).convert("RGBA"), _sh).convert("RGB"),
            (0, 120))
        d = ImageDraw.Draw(canvas, "RGBA")
        # DEMO label
        d.rectangle([0, 0, W, 64], fill=(150, 20, 30))
        d.text((W / 2, 32), "DEMO — asal phone recording nahi",
               font=font(30), fill=(255, 255, 255), anchor="mm")
        d.text((W / 2, 92), "JARVIS  \u00b7  v8.6", font=font(34),
               fill=(255, 220, 205), anchor="mm")
        status = "jarvis is speaking" if speaking else "jarvis is online, Sir"
        d.rectangle([0, 120 + panel_h - 58, W, 120 + panel_h], fill=(16, 3, 6, 175))
        d.text((W / 2, 120 + panel_h - 29), "● " + status, font=font(30),
               fill=(255, 241, 232), anchor="mm")
        # subtitle: bola gaya hissa chamke
        words = TEXT.split()
        upto = int(len(words) * max(0.0, min(1.0, (t - lead) / dur))) if speaking else 0
        lines = [" ".join(words[:7]), " ".join(words[7:14]), " ".join(words[14:])]
        for li, line in enumerate(lines):
            d.text((W / 2, 935 + li * 42), line, font=font(26, bold=False),
                   fill=(255, 220, 160) if upto > li * 7 else (140, 160, 175),
                   anchor="mm")
        canvas.save(os.path.join(WORK, f"f{f:04d}.png"))
        if speaking and abs(t - (lead + dur * 0.45)) < 1 / FPS:
            canvas.save(PREVIEW)

    # 2) Video + awaaz jodo (awaaz lead ke baad shuru)
    cmd = ["ffmpeg", "-y", "-framerate", str(FPS),
           "-i", os.path.join(WORK, "f%04d.png")]
    if raw:
        cmd += ["-itsoffset", str(lead), "-i", raw,
                "-c:a", "aac", "-shortest"]
    cmd += ["-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20", OUT]
    subprocess.run(cmd, check=True,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print("saved", OUT, os.path.getsize(OUT), "bytes,", f"{total:.1f}s")
    print("preview", PREVIEW, os.path.getsize(PREVIEW) if os.path.exists(PREVIEW) else 0)


if __name__ == "__main__":
    main()
