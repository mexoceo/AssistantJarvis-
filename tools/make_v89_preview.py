#!/usr/bin/env python3
"""v8.9 preview: saaf chat screen (Zeno pehle) + mic mute state.
DEMO preview hai, asal phone screenshot nahi — upar saaf likha hai.
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
W, H = 720, 1280
BG = (6, 4, 5)
CARD = (14, 10, 11)
ACCENT = (255, 38, 56)
TEXT = (214, 217, 222)
MUTED = (123, 127, 136)
BORDER = (83, 25, 32)
CYAN = (64, 224, 255)


def font(size, bold=False):
    names = [
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
        else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf" if bold
        else "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
    ]
    for n in names:
        if Path(n).exists():
            return ImageFont.truetype(n, size)
    return ImageFont.load_default()


def box(d, xy, fill=CARD, outline=BORDER, width=2, radius=10):
    d.rounded_rectangle(xy, radius=radius, fill=fill, outline=outline,
                        width=width)


def centre(d, xy, text, f, fill):
    d.text(xy, text, font=f, fill=fill, anchor="mm")


img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# DEMO banner
d.rectangle([0, 0, W, 44], fill=(120, 10, 20))
centre(d, (W // 2, 22), "DEMO PREVIEW — asal phone screenshot nahi",
       font(22, True), (255, 255, 255))

# Header
d.text((36, 66), "ZENO", font=font(52, True), fill=(242, 242, 244))
d.text((38, 126), "v8.9 · FEMALE CHARACTER · Created by Mexo",
       font=font(20), fill=MUTED)
d.text((W - 36, 66), "14:38", font=font(40, True),
       fill=(242, 242, 244), anchor="ra")

# Top row: SETUP / API KEY / CONTROLS / READY
labels = ["⚙ SETUP", "API KEY", "CONTROLS", "● READY"]
x = 24
for lab in labels:
    w = 158 if "API" in lab else 150
    box(d, [x, 164, x + w, 220])
    centre(d, (x + w // 2, 192), lab, font(21, True), ACCENT)
    x += w + 14

centre(d, (W // 2, 248), "Mic mute hai. Sunne ke liye mic dabao",
       font(22), MUTED)

# Zeno image panel (asal asset)
zeno = Image.open(ROOT / "phone/res/drawable-nodpi/zeno.jpg").convert("RGB")
panel = [40, 278, W - 40, 700]
box(d, panel, fill=(4, 18, 28), outline=(20, 90, 110), width=3, radius=18)
pw, ph = panel[2] - panel[0] - 8, panel[3] - panel[1] - 8
scale = min(pw / zeno.width, ph / zeno.height)
zw, zh = int(zeno.width * scale), int(zeno.height * scale)
zeno_r = zeno.resize((zw, zh))
img.paste(zeno_r, (panel[0] + 4 + (pw - zw) // 2, panel[1] + 4))
d = ImageDraw.Draw(img)
centre(d, (W // 2, 668), "• zeno is here for you", font(26, True),
       (255, 255, 255))

# Switch button
box(d, [40, 720, W - 40, 786], fill=ACCENT, outline=ACCENT)
centre(d, (W // 2, 753), "♂  JARVIS / ULTRON KO BULAO", font(26, True), (255, 255, 255))

# TERMINATE + round mic (mute)
box(d, [40, 806, W - 150, 876], fill=(26, 5, 8), outline=ACCENT, width=3)
centre(d, ((40 + W - 150) // 2, 841), "TERMINATE", font(32, True),
       (255, 143, 163))
d.ellipse([W - 126, 800, W - 44, 882], fill=(6, 34, 46), outline=CYAN,
          width=3)
centre(d, (W - 85, 841), "MUTE", font(20, True), (255, 255, 255))

# SYSTEM ON
box(d, [40, 896, W - 40, 958], fill=ACCENT, outline=ACCENT)
centre(d, (W // 2, 927), "● SYSTEM ON — HEY ZENO / HEY JARVIS",
       font(24, True), (255, 255, 255))

# Mic toggle row: mute state saaf
box(d, [40, 976, 430, 1044], fill=(60, 60, 66), outline=MUTED, width=2)
centre(d, (235, 1010), "MIC OFF / MUTE", font(24, True),
       (255, 255, 255))
box(d, [446, 976, W - 40, 1044])
centre(d, ((446 + W - 40) // 2, 1010), "LIVE VOICE", font(24, True), ACCENT)

# Chat (console panels chhupe hain, sirf chat)
box(d, [40, 1062, W - 40, 1206])
d.text((60, 1078), "CHAT — VOICE SE BAAT KARO", font=font(20, True),
       fill=MUTED)
d.text((60, 1112), "You: hey zeno, ye kami hai mic dheere hai",
       font=font(21), fill=TEXT)
d.text((60, 1146), "Zeno: Kami note kar li, Mexo.",
       font=font(21), fill=TEXT)
d.text((60, 1178), "improvements.txt me likh di hai.  [OFFLINE]",
       font=font(20), fill=MUTED)

centre(d, (W // 2, 1242),
       "Console panels CONTROLS ke peeche · Noise kam ON · ⚡ fast",
       font(20), MUTED)

out = ROOT / "V89-Clean-Chat-Preview.png"
img.save(out)
print(out, out.stat().st_size)
