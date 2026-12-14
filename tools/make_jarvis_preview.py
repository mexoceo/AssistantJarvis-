"""Jarvis-Preview.png: phone screen jaisa preview (demo, asal recording nahi)."""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from make_jarvis_demo import draw_mouth, font, SRC
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..")
OUT = os.path.join(ROOT, "Jarvis-Preview.png")
W, H = 720, 1280
canvas = Image.new("RGB", (W, H), (5, 3, 4))
d = ImageDraw.Draw(canvas, "RGBA")

# Header (status bar se neeche, naam takraye nahi)
d.text((36, 58), "◉", font=font(44), fill=(255, 38, 56), anchor="lm")
d.text((82, 52), "J A R V I S", font=font(42), fill=(242, 242, 244), anchor="lm")
d.text((84, 92), "v8.6 · JARVIS CHARACTER · Created by Mexo",
       font=font(19, bold=False), fill=(150, 150, 160), anchor="lm")
d.text((W - 36, 52), "13:47", font=font(34), fill=(242, 242, 244), anchor="rm")
d.text((W - 36, 92), "Mon 14 Dec 2026", font=font(18, bold=False),
       fill=(150, 150, 160), anchor="rm")


def button(x, y, w, h, text, fill=(24, 8, 10), outline=(122, 32, 48),
           color=(255, 90, 100), size=24):
    d.rounded_rectangle([x, y, x + w, y + h], radius=10,
                        fill=fill, outline=outline, width=2)
    d.text((x + w / 2, y + h / 2), text, font=font(size), fill=color, anchor="mm")


button(24, 122, 150, 58, "⚙ SETUP")
button(186, 122, 170, 58, "🔑 API KEY")
button(368, 122, 190, 58, "CONTROLS")
button(570, 122, 126, 58, "● READY", size=21)
d.text((W / 2, 208), "Speaking", font=font(22, bold=False),
       fill=(160, 160, 170), anchor="mm")

# Jarvis panel: bolte hue asal honth warp
panel = (24, 232, W - 24, 232 + 560)
face = draw_mouth(Image.open(SRC).convert("RGB"), 0.82, 0.15,
                  t_sec=4.5, speaking=True)
pw = panel[2] - panel[0]
sc = pw / face.width
fh = int(face.height * sc)
face = face.resize((pw, fh))
top = max(0, int((fh - 560) * 0.82))
canvas.paste(face.crop((0, top, pw, top + 560)).convert("RGB"),
             (panel[0], panel[1]))
d = ImageDraw.Draw(canvas, "RGBA")
d.rounded_rectangle(panel, radius=18, outline=(255, 38, 56), width=3)
d.rectangle([panel[0], panel[3] - 58, panel[2], panel[3]], fill=(16, 3, 6, 185))
d.text((W / 2, panel[3] - 29), "● jarvis is speaking", font=font(30),
       fill=(255, 241, 232), anchor="mm")

button(24, 812, W - 48, 64, "♀ ZENO KO BULAO", fill=(255, 38, 56),
       outline=(255, 38, 56), color=(255, 255, 255), size=27)
button(92, 892, 150, 54, "● new")
button(258, 892, 190, 54, "○ classic")
button(464, 892, 164, 54, "⚙")
button(24, 962, 540, 66, "T E R M I N A T E", fill=(26, 5, 8),
       outline=(255, 38, 56), color=(255, 143, 163), size=28)
d.ellipse([584, 958, 656, 1030], fill=(42, 13, 16), outline=(255, 38, 56), width=3)
d.text((620, 994), "🎤", font=font(34), fill=(255, 220, 205), anchor="mm")
d.text((W / 2, 1056), "“There are no strings on me.”", font=font(21, bold=False),
       fill=(150, 150, 160), anchor="mm")
button(24, 1080, W - 48, 60, "● SYSTEM ON — HEY ULTRON", fill=(255, 38, 56),
       outline=(255, 38, 56), color=(255, 255, 255), size=25)
button(24, 1156, 210, 58, "● MIC", fill=(255, 38, 56),
       outline=(255, 38, 56), color=(255, 255, 255))
button(248, 1156, 220, 58, "LIVE VOICE")
button(482, 1156, 214, 58, "■ INTERRUPT", size=22)

canvas.save(OUT)
print("saved", OUT, os.path.getsize(OUT))
