#!/usr/bin/env python3
"""v8.10 preview: saaf mic button + chip, voice reply fix.
DEMO preview hai, asal phone screenshot nahi."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
W, H = 720, 1280
BG = (6, 4, 5); CARD = (14, 10, 11); ACCENT = (255, 38, 56)
MUTED = (150, 155, 165); BORDER = (83, 25, 32); GREEN = (63, 224, 143)

def font(size, bold=False):
    n = ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
         else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
    return ImageFont.truetype(n, size)

def box(d, xy, fill=CARD, outline=BORDER, w=2, r=10):
    d.rounded_rectangle(xy, radius=r, fill=fill, outline=outline, width=w)

def centre(d, xy, t, f, fill):
    d.text(xy, t, font=f, fill=fill, anchor="mm")

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)
d.rectangle([0, 0, W, 44], fill=(120, 10, 20))
centre(d, (W // 2, 22), "DEMO PREVIEW — asal phone screenshot nahi",
       font(22, True), (255, 255, 255))
d.text((36, 66), "JARVIS", font=font(52, True), fill=(242, 242, 244))
d.text((38, 126), "v8.10 · JARVIS CHARACTER · Created by Mexo",
       font=font(20), fill=MUTED)
d.text((W - 36, 66), "16:39", font=font(40, True),
       fill=(242, 242, 244), anchor="ra")

labels = [("SETUP", 140, ACCENT), ("API KEY", 150, ACCENT),
          ("CONTROLS", 170, ACCENT), ("● SUN RAHA", 176, GREEN)]
x = 24
for lab, w, c in labels:
    box(d, [x, 164, x + w, 220])
    centre(d, (x + w // 2, 192), lab, font(20, True), c)
    x += w + 12
centre(d, (W // 2, 248), "Listening... bolo Sir", font(22), MUTED)

jarvis = Image.open(ROOT / "phone/res/drawable-nodpi/jarvis.jpg").convert("RGB")
panel = [40, 278, W - 40, 760]
box(d, panel, fill=(20, 6, 8), outline=(110, 25, 35), w=3, r=18)
pw, ph = panel[2] - panel[0] - 8, panel[3] - panel[1] - 8
scale = max(pw / jarvis.width, ph / jarvis.height)
jw, jh = int(jarvis.width * scale), int(jarvis.height * scale)
j = jarvis.resize((jw, jh)).crop(((jw - pw) // 2, 0, (jw - pw) // 2 + pw, ph))
img.paste(j, (panel[0] + 4, panel[1] + 4))
d = ImageDraw.Draw(img)
centre(d, (W // 2, 726), "• jarvis is listening", font(26, True),
       (255, 255, 255))

box(d, [24, 786, W - 24, 852], fill=ACCENT, outline=ACCENT)
centre(d, (W // 2, 819), "ZENO KO BULAO", font(26, True), (255, 255, 255))
box(d, [24, 876, W - 24, 942])
centre(d, (W // 2, 909), "TERMINATE", font(28, True), (255, 150, 160))
box(d, [24, 966, W - 24, 1032], fill=ACCENT, outline=ACCENT)
centre(d, (W // 2, 999), "SYSTEM ON — HEY ULTRON", font(24, True),
       (255, 255, 255))

row = [("SUN RAHA HU", ACCENT, (255, 255, 255)),
       ("LIVE VOICE", CARD, ACCENT),
       ("INTERRUPT", CARD, ACCENT)]
x = 24
for lab, fill, c in row:
    w = 216
    box(d, [x, 1056, x + w, 1122], fill=fill,
        outline=ACCENT if fill == ACCENT else BORDER)
    centre(d, (x + w // 2, 1089), lab, font(21, True), c)
    x += w + 12
centre(d, (W // 2, 1160),
       "Mic dabao = sunega · dobara dabao = mute", font(21), MUTED)
centre(d, (W // 2, 1200),
       "Settings me Mic test + Awaaz test dono hain", font(21), MUTED)
img.save(ROOT / "V810-Voice-Fix-Preview.png")
print("saved", ROOT / "V810-Voice-Fix-Preview.png")
