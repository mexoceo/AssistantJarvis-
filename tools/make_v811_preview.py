#!/usr/bin/env python3
"""v8.11 preview: Asal Kaan — mic level bar + 'jo suna' text.
DEMO preview hai, asal phone screenshot nahi."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
W, H = 720, 1280
BG = (6, 4, 5); CARD = (14, 10, 11); ACCENT = (255, 38, 56)
MUTED = (150, 155, 165); BORDER = (83, 25, 32); GREEN = (63, 224, 143)
CYAN = (80, 220, 255); TEXT = (230, 233, 238)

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
d.text((36, 66), "ZENO", font=font(52, True), fill=(242, 242, 244))
d.text((38, 126), "v8.11 · FEMALE CHARACTER · Created by Mexo",
       font=font(20), fill=MUTED)
d.text((W - 36, 66), "17:02", font=font(40, True),
       fill=(242, 242, 244), anchor="ra")

labels = [("SETUP", 140, ACCENT), ("API KEY", 150, ACCENT),
          ("CONTROLS", 170, ACCENT), ("● SUN RAHA", 176, GREEN)]
x = 24
for lab, w, c in labels:
    box(d, [x, 164, x + w, 220])
    centre(d, (x + w // 2, 192), lab, font(20, True), c)
    x += w + 12

# Live mic level bar — awaaz ja rahi hai, saaf dikhta hai
centre(d, (W // 2, 252), "🎤 SUN RAHA HU — bolo Sir", font(24, True), GREEN)
bar_x, bar_y, bar_w, bar_h = 90, 278, W - 180, 26
box(d, [bar_x, bar_y, bar_x + bar_w, bar_y + bar_h], fill=(10, 20, 16),
    outline=(30, 90, 60), r=13)
fill_w = int(bar_w * 0.72)
d.rounded_rectangle([bar_x, bar_y, bar_x + fill_w, bar_y + bar_h],
                    radius=13, fill=GREEN)
centre(d, (W // 2, bar_y + bar_h + 24), "mic level 72% — awaaz ja rahi hai",
       font(19), MUTED)

zeno = Image.open(ROOT / "phone/res/drawable-nodpi/zeno.jpg").convert("RGB")
panel = [40, 368, W - 40, 800]
box(d, panel, fill=(4, 16, 24), outline=(25, 90, 110), w=3, r=18)
pw, ph = panel[2] - panel[0] - 8, panel[3] - panel[1] - 8
scale = min(pw / zeno.width, ph / zeno.height)
zw, zh = int(zeno.width * scale), int(zeno.height * scale)
z = zeno.resize((zw, zh))
img.paste(z, (panel[0] + 4 + (pw - zw) // 2, panel[1] + 4 + (ph - zh) // 2))
d = ImageDraw.Draw(img)
centre(d, (W // 2, 772), "• zeno is listening", font(23, True), TEXT)

# Jo suna, text me saaf
box(d, [40, 824, W - 40, 924], fill=(8, 22, 18), outline=(30, 90, 60), r=12)
d.text((64, 842), "🎤 Suna:", font=font(21, True), fill=GREEN)
d.text((64, 876), "\"Zeno aaj bahut thak gaya hu\"", font=font(25, True),
       fill=TEXT)

box(d, [40, 944, W - 40, 1044], r=12)
d.text((64, 962), "Zeno:", font=font(21, True), fill=CYAN)
d.text((64, 996), "Bahut thak gaye ho na Mexo... pehle paani piyo.",
       font=font(22), fill=TEXT)

box(d, [40, 1072, W - 190, 1160], fill=(90, 8, 16), outline=ACCENT, r=14)
centre(d, ((40 + W - 190) // 2, 1116), "TERMINATE", font(30, True),
       (255, 150, 160))
d.ellipse([W - 160, 1072, W - 40, 1192], fill=(6, 40, 52),
          outline=CYAN, width=3)
centre(d, (W - 100, 1132), "🎤", font(44), TEXT)

box(d, [40, 1184, W - 40, 1252], fill=(160, 12, 24), outline=ACCENT, r=12)
centre(d, (W // 2, 1218), "● SUN RAHA HU — mute ke liye dabao",
       font(22, True), (255, 255, 255))

out = ROOT / "V811-Asal-Kaan-Preview.png"
img.save(out)
print(out, out.stat().st_size)
