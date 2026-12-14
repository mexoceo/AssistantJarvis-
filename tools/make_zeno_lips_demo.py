"""Zeno lip-sync demo video: asal core/lipsync.py timeline par lips chalte hain.

DEMO hai, asal phone recording nahi — har frame par label hai.
Chalao: /tmp/ttsvenv/bin/python tools/make_zeno_lips_demo.py  (gTTS chahiye)
"""
import math
import os
import subprocess
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..",
                                "pc-full", "Mexo-JARVIS-PC-Full"))
from core.lipsync import LipSync
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), "..")
SRC = os.path.join(ROOT, "pc-full", "Mexo-JARVIS-PC-Full", "core", "zeno.jpg")
OUT = os.path.join(ROOT, "Zeno-Lips-Demo.mp4")
WORK = "/tmp/zeno_lips_demo"
os.makedirs(WORK, exist_ok=True)

TEXT = ("Mexo, main tumhari Zeno hu. Aaj tum bahut thak gaye ho na? "
        "Pehle paani piyo, main yahin hu, tumhare paas.")
MX, MY, MW = 0.500, 0.733, 0.128
FPS = 30


def font(size, bold=True):
    names = ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
             else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]
    for n in names:
        if os.path.exists(n):
            return ImageFont.truetype(n, size)
    return ImageFont.load_default()


def draw_mouth(img, o, wide):
    """Phone/PC jaisa hi mouth overlay (wahi naap, wahi rang)."""
    if o < 0.03:
        return img
    img = img.convert("RGBA")
    W, H = img.size
    mx, my = MX * W, MY * H
    mw = MW * W * (1 + 0.22 * wide)
    ch = mw * 0.40 * o
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse([mx - mw * 0.58, my - mw * 0.20, mx + mw * 0.58, my + mw * 0.34],
              fill=(150, 205, 230, int(150 * min(1.0, o * 1.7))))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(7)))
    d = ImageDraw.Draw(img, "RGBA")
    pts = [(mx - mw / 2 + mw * i / 20, my - math.sin(math.pi * i / 20) * ch * 0.22)
           for i in range(21)]
    pts += [(mx - mw / 2 + mw * i / 20, my + math.sin(math.pi * i / 20) * ch * 0.95)
            for i in range(20, -1, -1)]
    d.polygon(pts, fill=(3, 18, 32, 242))
    if o > 0.42:
        th = ch * 0.34
        d.ellipse([mx - mw * 0.30, my + ch * 0.95 - th,
                   mx + mw * 0.30, my + ch * 0.95 + th * 0.4],
                  fill=(165, 95, 125, 85))
    if o > 0.22:
        th = min(ch * 0.30, mw * 0.10)
        d.ellipse([mx - mw * 0.34, my - ch * 0.16, mx + mw * 0.34,
                   my - ch * 0.16 + th], fill=(225, 248, 255, 185))
    upper = [(mx - mw / 2 + mw * i / 20, my - math.sin(math.pi * i / 20) * ch * 0.22 - 1)
             for i in range(21)]
    lower = [(mx - mw / 2 + mw * i / 20, my + math.sin(math.pi * i / 20) * ch * 0.95 + 1)
             for i in range(21)]
    d.line(upper, fill=(255, 190, 205, 190), width=2)
    d.line(lower, fill=(255, 170, 195, 175), width=2)
    return img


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
        k = 0.55 if t_open > mouth_open else 0.42
        mouth_open += (t_open - mouth_open) * k
        mouth_wide += (t_wide - mouth_wide) * 0.45

        face = draw_mouth(base.copy(), min(0.88, mouth_open), mouth_wide)
        # panel me center-crop (phone jaisa)
        panel_h = 760
        sc = W / face.width
        fh = int(face.height * sc)
        face = face.resize((W, fh))
        top = max(0, int((fh - panel_h) * 0.85))
        canvas = Image.new("RGB", (W, H), (2, 6, 12))
        canvas.paste(face.crop((0, top, W, top + panel_h)), (0, 120))
        d = ImageDraw.Draw(canvas, "RGBA")
        # DEMO label
        d.rectangle([0, 0, W, 64], fill=(150, 20, 30))
        d.text((W / 2, 32), "DEMO — asal phone recording nahi",
               font=font(30), fill=(255, 255, 255), anchor="mm")
        d.text((W / 2, 92), "ZENO  ·  lip-sync", font=font(34),
               fill=(190, 240, 255), anchor="mm")
        status = "zeno is speaking" if speaking else "zeno is here for you"
        d.rectangle([0, 120 + panel_h - 58, W, 120 + panel_h], fill=(2, 10, 20, 170))
        d.text((W / 2, 120 + panel_h - 29), "● " + status, font=font(30),
               fill=(232, 251, 255), anchor="mm")
        # subtitle: bola gaya hissa chamke
        words = TEXT.split()
        upto = int(len(words) * max(0.0, min(1.0, (t - lead) / dur))) if speaking else 0
        lines = [" ".join(words[:7]), " ".join(words[7:14]), " ".join(words[14:])]
        for li, line in enumerate(lines):
            d.text((W / 2, 935 + li * 42), line, font=font(26, bold=False),
                   fill=(255, 220, 160) if upto > li * 7 else (140, 160, 175),
                   anchor="mm")
        canvas.save(os.path.join(WORK, f"f{f:04d}.png"))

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


if __name__ == "__main__":
    main()
