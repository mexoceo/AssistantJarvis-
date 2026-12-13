#!/usr/bin/env python3
"""
Mexo JARVIS / Ultron v7.0 — demo video maker.

Ye asal phone recording NAHI hai. Emulator/device recording available nahi
thi, isliye har frame PIL se draw kiya gaya hai aur har scene par saaf likha
hai: "Demo - asal phone par aisa chalega".

Usage:
    python3 tools/make_demo_video.py
Output:
    Ultron-Demo.mp4  (720x1280, h264/yuv420p, ~55-60 sec)
Narration: ffmpeg ke flite TTS (male voice, pitch deep karke) se banti hai.
Agar flite available na ho to video captions-only ban jata hai.
Phone/PC app code ko ye script bilkul nahi chhuta.
"""

import math
import os
import shutil
import subprocess
import sys
import tempfile
import textwrap

from PIL import Image, ImageDraw, ImageFilter, ImageFont

# --------------------------------------------------------------------------
# EDITABLE: test result lines (exact numbers yahan badlo, phir script chalao)
# --------------------------------------------------------------------------
TEST_LINES = [
    "377 tests pass, 0 fail",
    "Java 198 + PC 179",
    "Offline kaam bina API",
    "API sirf online search par",
]

DISCLAIMER = "Demo — asal phone par aisa chalega"
W, H = 720, 1280
FPS = 24

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "Phone-PC-Mirror-Demo.mp4")

# Colours — graphite + crimson command centre
BG_TOP = (10, 10, 14)
BG_BOT = (24, 8, 12)
CRIMSON = (220, 20, 45)
CRIMSON_DK = (140, 10, 30)
SILVER = (198, 204, 214)
SILVER_DK = (110, 118, 132)
INK = (240, 242, 246)
MUTED = (160, 166, 180)
GREEN = (46, 204, 113)
AMBER = (245, 176, 65)
PANEL = (22, 24, 32)
PANEL_EDGE = (64, 20, 30)

FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf",
]
FONT_REG_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
]
MONO_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
]


def _font(candidates, size):
    for path in candidates:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def F(size):        # bold
    return _font(FONT_CANDIDATES, size)


def FR(size):       # regular
    return _font(FONT_REG_CANDIDATES, size)


def FM(size):       # mono bold
    return _font(MONO_CANDIDATES, size)


# --------------------------------------------------------------------------
# Scenes: (kind, title, user_text, reply_text, tag, note, narration, min_secs)
# tag: "OFFLINE" / "ONLINE" / None
# --------------------------------------------------------------------------
SCENES = [
    ("female", "Setup - API key", "Pehli baar app khula",
     "Mexo, pehle apni Gemini API key Settings me dal do.",
     "OFFLINE", "INITIALISE  •  key dots me chhupi  •  aakhri 4 akshar",
     "Pehli baar app khula. Mexo, pehle apni Gemini A P I key dal do.", 4.6),
    ("female", "PC jaisa phone", "Actions batao",
     "PC wale 23 actions phone par bhi hain, Mexo.",
     "OFFLINE", "SYSTEM TELEMETRY  •  MEMORY/SKILLS  •  ACTIVITY LOG",
     "Actions batao. P C wale twenty three actions phone par bhi hain.", 4.4),
    ("female", "Love - female first", "Hey Love, aaj bahut thak gaya hu",
     "Mexo, aaram kar lo. Main yahin hu aapke paas.", "OFFLINE",
     "love is speaking  •  alag memory",
     "Hey Love. Aaj bahut thak gaya hu. Mexo, aaram kar lo, main yahin hu.", 4.6),
    ("cmd", "Character switch", "Jarvis ko bulao",
     "ULTRON online hai, Sir.", "OFFLINE",
     "Switch: Love -> ULTRON  •  memory alag",
     "Jarvis ko bulao. Ultron online hai, Sir.", 3.6),
    ("intro", "ULTRON", None, None, None, None,
     "Ultron. System online, Sir. There are no strings on me.", 4.0),
    ("cmd", "Wake up", "Hey Ultron", "System online, Sir.", "OFFLINE",
     None, "Hey Ultron. System online, Sir.", 3.3),
    ("cmd", "Memory - yaad rakho", "Yaad rakho mera college Bansal hai",
     "Yaad kar liya, Sir.", "OFFLINE",
     "Memory me save  •  permanent",
     "Yaad rakho, mera college Bansal hai. Yaad kar liya, Sir.", 3.4),
    ("cmd", "Workspace mode", "Padhai mode lagao",
     "Padhai mode ON, Sir. Focus time.", "OFFLINE",
     "Mode: PADHAI  •  notifications silent",
     "Padhai mode lagao. Padhai mode on, Sir.", 3.5),
    ("cmd", "Battery check", "Battery kitni hai",
     "Battery 78% hai, Sir. Charging nahi ho rahi.", "OFFLINE",
     "BATTERY 78%  ▓▓▓▓▓▓▓░░░",
     "Battery kitni hai? Battery seventy eight percent hai, Sir.", 3.8),
    ("cmd", "WhatsApp message", "WhatsApp kholo, Rahul ko hii bhejo",
     "Rahul ko hii bhej diya, Sir.", "OFFLINE",
     "Accessibility se app khula aur message gaya",
     "WhatsApp kholo, Rahul ko hii bhejo. Rahul ko hii bhej diya, Sir.", 4.2),
    ("cmd", "Screenshot", "Screenshot lo, Download/Ultron me save karo",
     "Screenshot save ho gaya, Sir.", "OFFLINE",
     "Download/Ultron/shot_2026-12-13.png",
     "Screenshot lo. Screenshot save ho gaya, Sir.", 3.7),
    ("cmd", "Screen vision", "Screen dekho, kya kami hai",
     "Sir, brightness zyada hai aur ek app update pending hai.", "ONLINE",
     "Vision jawab API se aaya",
     "Screen dekho, kya kami hai? Brightness zyada hai, Sir, ek update pending hai.", 4.4),
    ("call", "Incoming call", "Haan uthao",
     "Mexo Sir, Rahul ka call aa raha hai, utha lu?", "OFFLINE",
     "Call utha liya.  •  00:07",
     "Rahul ka call aa raha hai, utha lu? Haan uthao. Call utha liya.", 4.2),
    ("cmd", "Improvement note", "Improvement note karo, voice aur tez karo",
     "Note save ho gaya, Sir. List me jod diya.", "OFFLINE",
     "✓ voice aur tez karo",
     "Improvement note karo, voice aur tez karo. Note save ho gaya, Sir.", 4.0),
    ("cmd", "Schedule", "Kal 7 baje Instagram post schedule karo",
     "Schedule save, Sir. Time par yaad dila dunga.", "OFFLINE",
     "Kal 07:00  •  Instagram post",
     "Kal saat baje Instagram post schedule karo. Schedule save, Sir.", 4.2),
    ("cmd", "Voice change", "Awaaz aur gehri karo",
     "Awaaz gehri kar di, Sir.", "OFFLINE",
     "Voice pitch: deep  •  male preset",
     "Awaaz aur gehri karo. Awaaz gehri kar di, Sir.", 3.3),
    ("cmd", "Memory - yaad hai", "Mera college kaunsa hai?",
     "Bansal hai, Sir. Aapne bataya tha.", "OFFLINE",
     "Sab baatein yaad rehti hain",
     "Mera college kaunsa hai? Bansal hai, Sir. Aapne bataya tha.", 3.6),
    ("pc", "PC HUD", "screen dekho",
     "Sir, PC screen par sab theek hai. Ek window update mang rahi hai.",
     "ONLINE", "python jarvis_pc.py --hud",
     "P C par bhi wahi Ultron. Screen dekho. Sab theek hai, Sir.", 4.2),
    ("final", "Test results", None, None, None, None,
     "Sab tests pass. Offline kaam bina A P I, A P I sirf online search par.", 5.0),
]


# --------------------------------------------------------------------------
# Drawing helpers
# --------------------------------------------------------------------------
def background():
    img = Image.new("RGB", (W, H), BG_TOP)
    px = img.load()
    for y in range(H):
        t = y / H
        r = int(BG_TOP[0] + (BG_BOT[0] - BG_TOP[0]) * t)
        g = int(BG_TOP[1] + (BG_BOT[1] - BG_TOP[1]) * t)
        b = int(BG_TOP[2] + (BG_BOT[2] - BG_TOP[2]) * t)
        for x in range(0, W, 4):
            for dx in range(4):
                px[x + dx, y] = (r, g, b)
    d = ImageDraw.Draw(img, "RGBA")
    for gx in range(40, W, 56):          # faint HUD grid dots
        for gy in range(40, H, 56):
            d.ellipse([gx - 2, gy - 2, gx + 2, gy + 2], fill=(255, 60, 80, 26))
    # soft crimson glow behind centre
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([W // 2 - 300, 90, W // 2 + 300, 690], fill=(220, 20, 45, 52))
    glow = glow.filter(ImageFilter.GaussianBlur(90))
    img.paste(Image.alpha_composite(img.convert("RGBA"), glow).convert("RGB"), (0, 0))
    return img


BASE_BG = None


def base():
    global BASE_BG
    if BASE_BG is None:
        BASE_BG = background()
    return BASE_BG.copy()


def center_text(d, cx, y, text, font, fill=INK, spacing=0):
    if spacing:
        widths = [d.textlength(ch, font=font) + spacing for ch in text]
        total = sum(widths) - spacing
        x = cx - total / 2
        for ch, wch in zip(text, widths):
            d.text((x, y), ch, font=font, fill=fill)
            x += wch
        return
    tw = d.textlength(text, font=font)
    d.text((cx - tw / 2, y), text, font=font, fill=fill)


def wrap(d, text, font, max_w):
    lines, cur = [], ""
    for word in text.split():
        trial = (cur + " " + word).strip()
        if d.textlength(trial, font=font) <= max_w or not cur:
            cur = trial
        else:
            lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def rounded(d, box, radius, fill, outline=None, width=1):
    d.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def draw_rings(d, cx, cy, r, angle, alpha=255):
    """Rotating crimson HUD rings + tick marks around the face."""
    for i, (rr, width, arc_len, speed, col) in enumerate([
        (r, 5, 250, 1.0, CRIMSON),
        (r - 26, 3, 150, -1.7, (255, 90, 110)),
        (r - 48, 2, 320, 0.6, CRIMSON_DK),
    ]):
        start = (angle * speed + i * 70) % 360
        d.arc([cx - rr, cy - rr, cx + rr, cy + rr], start=start,
              end=start + arc_len, fill=col + (alpha,), width=width)
    for k in range(36):  # tick ring
        a = math.radians(angle * 0.5 + k * 10)
        r1, r2 = r + 12, r + (26 if k % 3 == 0 else 19)
        d.line([cx + r1 * math.cos(a), cy + r1 * math.sin(a),
                cx + r2 * math.cos(a), cy + r2 * math.sin(a)],
               fill=(255, 80, 100, 150), width=2)


def draw_face(img, cx, cy, s, glow_pulse=0.0):
    """Original PIL-drawn robotic face: silver angular head, red eyes.
    Kisi film/image ki copy nahi — simple geometric shapes se banaya hai.
    s = half-width of head."""
    d = ImageDraw.Draw(img, "RGBA")
    # neck / shoulders hint
    d.polygon([(cx - 0.42 * s, cy + 1.28 * s), (cx + 0.42 * s, cy + 1.28 * s),
               (cx + 0.95 * s, cy + 1.72 * s), (cx - 0.95 * s, cy + 1.72 * s)],
              fill=(52, 56, 68, 255))
    d.rectangle([cx - 0.30 * s, cy + 0.92 * s, cx + 0.30 * s, cy + 1.34 * s],
                fill=(70, 76, 90, 255))
    for i in range(3):  # neck ridges
        yy = cy + (1.02 + i * 0.11) * s
        d.line([cx - 0.30 * s, yy, cx + 0.30 * s, yy], fill=(30, 32, 40, 255), width=max(2, int(s * 0.03)))
    # head — angular silver shell
    head = [(cx - 0.72 * s, cy - 0.95 * s), (cx + 0.72 * s, cy - 0.95 * s),
            (cx + 0.88 * s, cy - 0.25 * s), (cx + 0.62 * s, cy + 0.72 * s),
            (cx + 0.30 * s, cy + 1.02 * s), (cx - 0.30 * s, cy + 1.02 * s),
            (cx - 0.62 * s, cy + 0.72 * s), (cx - 0.88 * s, cy - 0.25 * s)]
    d.polygon(head, fill=(168, 176, 190, 255), outline=(225, 232, 242, 255), width=max(2, int(s * 0.025)))
    # darker face plate
    plate = [(cx - 0.60 * s, cy - 0.78 * s), (cx + 0.60 * s, cy - 0.78 * s),
             (cx + 0.72 * s, cy - 0.18 * s), (cx + 0.48 * s, cy + 0.62 * s),
             (cx + 0.22 * s, cy + 0.88 * s), (cx - 0.22 * s, cy + 0.88 * s),
             (cx - 0.48 * s, cy + 0.62 * s), (cx - 0.72 * s, cy - 0.18 * s)]
    d.polygon(plate, fill=(96, 104, 120, 255))
    # forehead crest + centre seam
    d.polygon([(cx - 0.16 * s, cy - 0.95 * s), (cx + 0.16 * s, cy - 0.95 * s),
               (cx + 0.07 * s, cy - 0.55 * s), (cx - 0.07 * s, cy - 0.55 * s)],
              fill=(128, 136, 152, 255))
    d.line([cx, cy - 0.55 * s, cx, cy + 0.10 * s], fill=(40, 44, 54, 255), width=max(2, int(s * 0.02)))
    # cheek vents
    for side in (-1, 1):
        for i in range(3):
            yy = cy + (0.18 + i * 0.13) * s
            d.line([cx + side * 0.40 * s, yy, cx + side * 0.62 * s, yy - 0.05 * s],
                   fill=(44, 48, 58, 255), width=max(2, int(s * 0.035)))
    # brow ridge (angry angle)
    d.polygon([(cx - 0.58 * s, cy - 0.42 * s), (cx - 0.08 * s, cy - 0.28 * s),
               (cx - 0.08 * s, cy - 0.16 * s), (cx - 0.58 * s, cy - 0.26 * s)],
              fill=(60, 66, 80, 255))
    d.polygon([(cx + 0.58 * s, cy - 0.42 * s), (cx + 0.08 * s, cy - 0.28 * s),
               (cx + 0.08 * s, cy - 0.16 * s), (cx + 0.58 * s, cy - 0.26 * s)],
              fill=(60, 66, 80, 255))
    # glowing red eyes (with halo)
    eye_y = cy - 0.10 * s
    for side in (-1, 1):
        ex = cx + side * 0.33 * s
        for rr, a in [(0.20 * s, 60), (0.14 * s, 110)]:
            d.ellipse([ex - rr, eye_y - rr * 0.62, ex + rr, eye_y + rr * 0.62],
                      fill=(255, 30, 50, int(a * (0.75 + 0.25 * glow_pulse))))
        d.polygon([(ex - 0.17 * s, eye_y), (ex - 0.05 * s, eye_y - 0.075 * s),
                   (ex + 0.17 * s, eye_y - 0.02 * s), (ex + 0.05 * s, eye_y + 0.07 * s)],
                  fill=(255, 45, 60, 255))
        d.ellipse([ex - 0.035 * s, eye_y - 0.035 * s, ex + 0.035 * s, eye_y + 0.035 * s],
                  fill=(255, 220, 225, 255))
    # nose slit + mouth grille with red core light
    d.line([cx, cy + 0.08 * s, cx, cy + 0.30 * s], fill=(40, 44, 54, 255), width=max(2, int(s * 0.03)))
    mx0, mx1, my0, my1 = cx - 0.34 * s, cx + 0.34 * s, cy + 0.42 * s, cy + 0.74 * s
    rounded(d, [mx0, my0, mx1, my1], int(s * 0.06), (34, 37, 46, 255),
            outline=(150, 158, 172, 255), width=max(2, int(s * 0.02)))
    for i in range(6):
        xx = mx0 + (i + 0.5) * (mx1 - mx0) / 6
        d.line([xx, my0 + 0.04 * s, xx, my1 - 0.04 * s],
               fill=(255, 60, 75, int(150 + 80 * glow_pulse)), width=max(2, int(s * 0.045)))
    d.line([mx0 + 0.03 * s, (my0 + my1) / 2, mx1 - 0.03 * s, (my0 + my1) / 2],
           fill=(120, 128, 142, 255), width=max(2, int(s * 0.025)))
    # ear discs
    for side in (-1, 1):
        ex = cx + side * 0.86 * s
        d.ellipse([ex - 0.11 * s, cy - 0.16 * s, ex + 0.11 * s, cy + 0.16 * s],
                  fill=(80, 88, 102, 255), outline=(200, 208, 220, 255), width=max(2, int(s * 0.02)))
        d.ellipse([ex - 0.04 * s, cy - 0.04 * s, ex + 0.04 * s, cy + 0.04 * s],
                  fill=(255, 45, 60, 255))
    return img


def telemetry(d, x, y, w, label, pct, value, t):
    d.text((x, y), label, font=FM(19), fill=MUTED)
    vw = d.textlength(value, font=FM(19))
    d.text((x + w - vw, y), value, font=FM(19), fill=INK)
    by = y + 28
    rounded(d, [x, by, x + w, by + 13], 6, (38, 40, 52, 255))
    live = max(4, min(100, pct + 6 * math.sin(t * 1.7 + pct)))
    col = GREEN if label == "BATTERY" else CRIMSON
    rounded(d, [x, by, x + w * live / 100, by + 13], 6, col + (255,))


def header(d, title, sub=None):
    center_text(d, W // 2, 44, "ULTRON", F(58), fill=INK, spacing=14)
    d.line([W // 2 - 150, 122, W // 2 + 150, 122], fill=CRIMSON + (255,), width=3)
    if title:
        center_text(d, W // 2, 138, title.upper(), FM(24), fill=(255, 120, 135))
    if sub:
        center_text(d, W // 2, 172, sub, FR(22), fill=MUTED)


def disclaimer(d):
    """Har scene me neeche saaf demo note — jhoothi recording nahi."""
    rounded(d, [86, H - 74, W - 86, H - 22], 26, (0, 0, 0, 190),
            outline=(255, 90, 110, 200), width=2)
    center_text(d, W // 2, H - 62, DISCLAIMER, F(25), fill=(255, 205, 212))


def tag_pill(d, cx, y, tag):
    col = GREEN if tag == "OFFLINE" else AMBER
    label = f"● {tag}" + ("  •  bina API" if tag == "OFFLINE" else "  •  API search")
    font = F(24)
    tw = d.textlength(label, font=font)
    rounded(d, [cx - tw / 2 - 22, y, cx + tw / 2 + 22, y + 44], 22,
            (16, 20, 18, 235), outline=col + (255,), width=2)
    center_text(d, cx, y + 8, label, font, fill=col)


def bubble(d, y, text, who, alpha=255):
    """who='user' right crimson, who='ultron' left dark silver."""
    font = F(31)
    max_w = 470
    lines = wrap(d, text, font, max_w)
    lh = 40
    bh = len(lines) * lh + 34
    bw = max(d.textlength(l, font=font) for l in lines) + 44
    if who == "user":
        x1, x0 = W - 44, W - 44 - bw
        fill, edge, tcol = (150, 14, 34, alpha), (255, 90, 110, alpha), INK
        label = "MEXO"
    else:
        x0, x1 = 44, 44 + bw
        fill, edge, tcol = (26, 29, 38, alpha), (120, 128, 144, alpha), INK
        label = "ULTRON"
    d.text((x0 + 6, y), label, font=FM(19),
           fill=(255, 140, 155, alpha) if who == "user" else (170, 178, 194, alpha))
    rounded(d, [x0, y + 28, x1, y + 28 + bh], 24, fill, outline=edge, width=2)
    for i, line in enumerate(lines):
        d.text((x0 + 22, y + 45 + i * lh), line, font=font, fill=tcol + (alpha,))
    return y + 28 + bh


def waveform(d, cx, y, t, active=True):
    for i in range(17):
        hgt = 10 + (26 * abs(math.sin(t * 6 + i * 0.85)) if active else 4)
        x = cx + (i - 8) * 22
        d.rounded_rectangle([x - 5, y - hgt, x + 5, y + hgt], radius=5,
                            fill=(255, 70, 92, 255) if active else (90, 96, 110, 255))


def progress(d, idx, total):
    for i in range(total):
        x = W // 2 + (i - (total - 1) / 2) * 26
        col = CRIMSON if i == idx else (70, 74, 88)
        d.ellipse([x - 6, H - 108, x + 6, H - 96], fill=col + (255,))


# --------------------------------------------------------------------------
# Scene renderers.  t = seconds inside scene, dur = scene length.
# --------------------------------------------------------------------------
def fade(img, t, dur):
    a = 1.0
    if t < 0.35:
        a = t / 0.35
    elif t > dur - 0.35:
        a = max(0.0, (dur - t) / 0.35)
    if a < 1.0:
        black = Image.new("RGB", (W, H), (0, 0, 0))
        img = Image.blend(black, img, a)
    return img


def appear(t, start, span=0.4):
    return max(0.0, min(1.0, (t - start) / span))


def render_intro(t, dur, idx, total):
    img = base()
    d = ImageDraw.Draw(img, "RGBA")
    header(d, "Mexo JARVIS  •  v6.0")
    draw_rings(d, W // 2, 430, 215, t * 55)
    draw_face(img, W // 2, 430, 148, glow_pulse=0.5 + 0.5 * math.sin(t * 3))
    d = ImageDraw.Draw(img, "RGBA")
    # side telemetry panels
    rounded(d, [36, 690, 336, 852], 18, PANEL + (235,), outline=PANEL_EDGE + (255,), width=2)
    telemetry(d, 60, 712, 252, "CPU", 34, "34%", t)
    telemetry(d, 60, 786, 252, "RAM", 52, "52%", t + 2)
    rounded(d, [384, 690, 684, 852], 18, PANEL + (235,), outline=PANEL_EDGE + (255,), width=2)
    telemetry(d, 408, 712, 252, "BATTERY", 78, "78%", t + 4)
    d.text((408, 786), "NETWORK", font=FM(19), fill=MUTED)
    d.text((408, 814), "● ONLINE", font=FM(19), fill=GREEN)
    center_text(d, W // 2, 884, "“There are no strings on me.”", FR(34), fill=SILVER)
    center_text(d, W // 2, 936, "Created by Mexo", F(27), fill=(255, 140, 155))
    # SYSTEM ON button
    pulse = 0.5 + 0.5 * math.sin(t * 4)
    rounded(d, [W // 2 - 170, 996, W // 2 + 170, 1072], 38,
            (18, 70, 42, 255), outline=GREEN + (255,), width=3)
    d.ellipse([W // 2 - 138, 1022, W // 2 - 118, 1042],
              fill=(120, 255, 175, int(160 + 95 * pulse)))
    center_text(d, W // 2 + 16, 1016, "SYSTEM ON", F(34), fill=(190, 255, 215))
    waveform(d, W // 2, 1128, t)
    progress(d, idx, total)
    disclaimer(d)
    return fade(img, t, dur)


def render_female(scene, t, dur, idx, total):
    kind, title, user, reply, tag, note, _narr, _min = scene
    img = Image.new("RGB", (W, H), (2, 8, 16))
    d = ImageDraw.Draw(img, "RGBA")
    header(d, "Mexo JARVIS  \u2022  v7.0 Dual Character")
    # new/classic toggle + gear
    rounded(d, [W//2-170, 120, W//2+90, 168], 12, (8, 34, 48, 255), outline=(64,224,255,255), width=2)
    center_text(d, W//2-95, 130, "\u25cf new", F(24), fill=(190,250,255))
    center_text(d, W//2+25, 130, "\u25cb classic", F(24), fill=MUTED)
    rounded(d, [W//2+110, 120, W//2+170, 168], 12, (8, 34, 48, 255), outline=(64,224,255,255), width=2)
    center_text(d, W//2+140, 128, "\u2699", F(28), fill=(190,250,255))
    # panel kate kone
    panel = [(70,210),(650,210),(680,250),(680,760),(640,800),(80,800),(40,760),(40,250)]
    d.polygon(panel, fill=(4,16,31,255), outline=(64,224,255,255), width=3)
    # holographic silhouette (blur glow layers)
    for blur, alpha, shrink in [(26,110,0),(14,170,18),(5,235,34)]:
        layer = Image.new("RGBA", (W,H), (0,0,0,0))
        ld = ImageDraw.Draw(layer)
        cx, cy = W//2, 470
        sway = int(8*math.sin(t*1.4))
        pts = [(cx+30,300),(cx+130,330),(cx+150,470),(cx+230,560),(cx+260,720),
               (cx-250,720),(cx-190+sway,580),(cx-150-sway,470),(cx-170+sway,380),
               (cx-90,300)]
        ld.polygon(pts, fill=(64,224,255,alpha))
        ld.ellipse([cx-10,330,cx+120,500], fill=(220,252,255,alpha))
        for i in range(5):
            x = cx-40-i*28
            ld.line([(x+70,320),(x-30+sway,470),(x+20,610),(x-50+sway,700)],
                    fill=(170,245,255,alpha), width=13-i*2)
        img.paste(Image.alpha_composite(img.convert("RGBA"), layer.filter(ImageFilter.GaussianBlur(blur))).convert("RGB"), (0,0))
        d = ImageDraw.Draw(img, "RGBA")
    for y in range(220, 795, 9):
        d.line([(48,y),(672,y)], fill=(120,230,255,28), width=2)
    center_text(d, W//2, 726, "\u25cf love is speaking", F(30), fill=(232,251,255))
    # TERMINATE + gol mic
    rounded(d, [150, 830, 520, 902], 14, (26,5,8,255), outline=(255,38,56,255), width=3)
    center_text(d, 335, 848, "TERMINATE", F(34), fill=(255,143,163))
    d.ellipse([545,828,625,908], fill=(6,34,46,255), outline=(64,224,255,255), width=3)
    center_text(d, 585, 846, "\U0001F3A4", F(32), fill=(190,250,255))
    y = 940
    a1 = appear(t, 0.25)
    if a1 > 0: y = bubble(d, y, user, "user", int(255*a1)) + 22
    a2 = appear(t, dur*0.38)
    if a2 > 0: y = bubble(d, y, reply, "ultron", int(255*a2)) + 24
    if tag: tag_pill(d, W//2, 1160, tag)
    progress(d, idx, total); disclaimer(d)
    return fade(img, t, dur)


def render_cmd(scene, t, dur, idx, total):
    kind, title, user, reply, tag, note, _narr, _min = scene
    img = base()
    d = ImageDraw.Draw(img, "RGBA")
    header(d, title)
    draw_rings(d, W // 2, 330, 128, t * 65)
    draw_face(img, W // 2, 330, 88, glow_pulse=0.5 + 0.5 * math.sin(t * 3.4))
    d = ImageDraw.Draw(img, "RGBA")
    waveform(d, W // 2, 512, t, active=t < dur - 0.6)
    y = 556
    if kind == "call":
        # Ultron pehle bolta hai, phir user, phir result note
        a1 = appear(t, 0.25)
        if a1 > 0:
            y = bubble(d, y, reply, "ultron", int(255 * a1)) + 26
        a2 = appear(t, 1.7)
        if a2 > 0:
            y = bubble(d, y, user, "user", int(255 * a2)) + 30
    else:
        a1 = appear(t, 0.25)
        if a1 > 0:
            y = bubble(d, y, user, "user", int(255 * a1)) + 26
        a2 = appear(t, dur * 0.38)
        if a2 > 0:
            y = bubble(d, y, reply, "ultron", int(255 * a2)) + 30
    a3 = appear(t, dur * 0.62)
    if note and a3 > 0:
        font = FM(23)
        if d.textlength(note, font=font) + 44 > W - 88:
            font = FM(20)
        tw = min(W - 88, d.textlength(note, font=font) + 44)
        rounded(d, [W // 2 - tw / 2, y, W // 2 + tw / 2, y + 52], 14,
                (14, 16, 22, int(235 * a3)), outline=(90, 98, 114, int(255 * a3)), width=2)
        center_text(d, W // 2, y + 13, note, font, fill=(190, 255, 215, int(255 * a3)))
        y += 72
    if tag and a3 > 0:
        tag_pill(d, W // 2, max(y + 6, 1032), tag)
    progress(d, idx, total)
    disclaimer(d)
    return fade(img, t, dur)


def render_pc(scene, t, dur, idx, total):
    kind, title, user, reply, tag, note, _narr, _min = scene
    img = base()
    d = ImageDraw.Draw(img, "RGBA")
    header(d, title)
    center_text(d, W // 2, 176, "PC par bhi wahi Ultron", F(34), fill=INK)
    # wide PC window
    wx0, wy0, wx1, wy1 = 30, 232, W - 30, 764
    rounded(d, [wx0, wy0, wx1, wy1], 20, (13, 14, 20, 255),
            outline=(120, 128, 144, 255), width=3)
    rounded(d, [wx0, wy0, wx1, wy0 + 52], 20, (30, 32, 42, 255))
    d.rectangle([wx0, wy0 + 32, wx1, wy0 + 52], fill=(30, 32, 42, 255))
    for i, col in enumerate([(255, 95, 86), (255, 189, 46), (39, 201, 63)]):
        d.ellipse([wx0 + 22 + i * 34, wy0 + 16, wx0 + 42 + i * 34, wy0 + 36], fill=col + (255,))
    d.text((wx0 + 140, wy0 + 13), "ULTRON — PC HUD", font=FM(21), fill=SILVER)
    # side telemetry panels inside window
    for (px, rows) in [(wx0 + 24, [("CPU", 41, "41%"), ("RAM", 58, "58%")]),
                       (wx1 - 176, [("DISK", 63, "63%"), ("NET", 72, "72%")])]:
        rounded(d, [px, wy0 + 210, px + 152, wy0 + 420], 14, PANEL + (240,),
                outline=PANEL_EDGE + (255,), width=2)
        yy = wy0 + 232
        for label, pct, val in rows:
            telemetry(d, px + 16, yy, 120, label, pct, val, t + pct)
            yy += 92
    draw_rings(d, W // 2, 498, 152, t * 60)
    draw_face(img, W // 2, 498, 102, glow_pulse=0.5 + 0.5 * math.sin(t * 3.2))
    d = ImageDraw.Draw(img, "RGBA")
    center_text(d, W // 2, wy1 - 46, "SYSTEM ON  •  Created by Mexo", FM(20),
                fill=(140, 255, 185))
    y = 788
    a1 = appear(t, 0.3)
    if a1 > 0:
        y = bubble(d, y, user, "user", int(255 * a1)) + 22
    a2 = appear(t, dur * 0.4)
    if a2 > 0:
        y = bubble(d, y, reply, "ultron", int(255 * a2)) + 24
    a3 = appear(t, dur * 0.66)
    if a3 > 0:
        font = FM(22)
        tw = d.textlength(note, font=font) + 40
        rounded(d, [W // 2 - tw / 2, y, W // 2 + tw / 2, y + 48], 12,
                (14, 16, 22, int(235 * a3)), outline=(90, 98, 114, int(255 * a3)), width=2)
        center_text(d, W // 2, y + 12, note, font, fill=(190, 255, 215, int(255 * a3)))
    progress(d, idx, total)
    disclaimer(d)
    return fade(img, t, dur)


def render_final(t, dur, idx, total):
    img = base()
    d = ImageDraw.Draw(img, "RGBA")
    header(d, "Test results")
    draw_rings(d, W // 2, 372, 142, t * 60)
    draw_face(img, W // 2, 372, 98, glow_pulse=0.5 + 0.5 * math.sin(t * 3))
    d = ImageDraw.Draw(img, "RGBA")
    y = 592
    for i, line in enumerate(TEST_LINES):
        a = appear(t, 0.4 + i * 0.75)
        if a <= 0:
            continue
        rounded(d, [64, y, W - 64, y + 92], 18, PANEL + (int(240 * a),),
                outline=(46, 204, 113, int(255 * a)), width=2)
        d.ellipse([92, y + 24, 136, y + 68], fill=GREEN + (int(255 * a),))
        d.line([103, y + 46, 112, y + 56], fill=(8, 30, 18, int(255 * a)), width=6)
        d.line([112, y + 56, 126, y + 34], fill=(8, 30, 18, int(255 * a)), width=6)
        font = F(29)
        lines = wrap(d, line, font, W - 64 - 190)
        ly = y + 46 - len(lines) * 19
        for ln in lines:
            d.text((156, ly), ln, font=font, fill=INK + (int(255 * a),))
            ly += 38
        y += 116
    a = appear(t, 0.4 + len(TEST_LINES) * 0.75)
    if a > 0:
        center_text(d, W // 2, y + 22, "Created by Mexo", F(32),
                    fill=(255, 140, 155, int(255 * a)))
        center_text(d, W // 2, y + 72, "“There are no strings on me.”", FR(28),
                    fill=SILVER + (int(255 * a),))
    progress(d, idx, total)
    disclaimer(d)
    return fade(img, t, dur)


def render(scene, t, dur, idx, total):
    kind = scene[0]
    if kind == "intro":
        return render_intro(t, dur, idx, total)
    if kind == "female":
        return render_female(scene, t, dur, idx, total)
    if kind == "pc":
        return render_pc(scene, t, dur, idx, total)
    if kind == "final":
        return render_final(t, dur, idx, total)
    return render_cmd(scene, t, dur, idx, total)


# --------------------------------------------------------------------------
# Narration via ffmpeg flite (male voice, pitch deep). Optional.
# --------------------------------------------------------------------------
def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True)


def probe_duration(path):
    r = run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
             "-of", "csv=p=0", path])
    try:
        return float(r.stdout.strip())
    except ValueError:
        return 0.0


def make_narration(text, wav_path):
    """Returns duration seconds, or 0 if flite unavailable."""
    txt = wav_path + ".txt"
    with open(txt, "w", encoding="utf-8") as f:
        f.write(text)
    # flite male voice 'rms', pitch deep: asetrate slow + atempo restore,
    # halka bass boost taaki awaaz gehri lage, phir bhi saaf rahe.
    r = run(["ffmpeg", "-hide_banner", "-y", "-f", "lavfi",
             "-i", f"flite=textfile='{txt}':voice=rms",
             "-af", "asetrate=16000*0.84,aresample=44100,atempo=1.70,"
                    "bass=g=6:f=110,volume=1.15",
             "-ar", "44100", "-ac", "1", wav_path])
    if r.returncode != 0 or not os.path.exists(wav_path):
        return 0.0
    return probe_duration(wav_path)


def main():
    if not shutil.which("ffmpeg"):
        sys.exit("ffmpeg nahi mila — pehle ffmpeg install karo.")
    tmp = tempfile.mkdtemp(prefix="ultron_demo_")
    print(f"temp dir: {tmp}")

    # 1) narration per scene; scene length = max(min, narration + 0.9s)
    durations, narr_files = [], []
    for i, scene in enumerate(SCENES):
        wav = os.path.join(tmp, f"narr_{i:02d}.wav")
        nd = make_narration(scene[6], wav)
        dur = max(scene[7], nd + 0.55) if nd else scene[7]
        durations.append(round(dur, 2))
        narr_files.append(wav if nd else None)
        print(f"scene {i:02d} {scene[1]:<18} narration={nd:.2f}s  scene={dur:.2f}s")
    have_voice = any(narr_files)
    print(f"narration: {'flite TTS (male, deep pitch)' if have_voice else 'NONE - captions only'}")
    print(f"total duration target: {sum(durations):.1f}s")

    # 2) frames
    frames_dir = os.path.join(tmp, "frames")
    os.makedirs(frames_dir)
    frame_no = 0
    for idx, (scene, dur) in enumerate(zip(SCENES, durations)):
        n = int(round(dur * FPS))
        for k in range(n):
            t = k / FPS
            img = render(scene, t, dur, idx, len(SCENES))
            img.save(os.path.join(frames_dir, f"f{frame_no:05d}.jpg"), quality=88)
            frame_no += 1
        print(f"frames done: scene {idx:02d} {scene[1]} ({n} frames)")

    # 3) audio track: har scene ki narration ko scene length tak pad karke jodo
    audio_path = None
    if have_voice:
        parts = []
        for i, (wav, dur) in enumerate(zip(narr_files, durations)):
            part = os.path.join(tmp, f"part_{i:02d}.wav")
            if wav:
                # 0.35s delay se shuru, baaki silence pad
                r = run(["ffmpeg", "-hide_banner", "-y", "-i", wav,
                         "-af", f"adelay=350:all=1,apad,atrim=0:{dur}",
                         "-ar", "44100", "-ac", "1", part])
            else:
                r = run(["ffmpeg", "-hide_banner", "-y", "-f", "lavfi",
                         "-i", "anullsrc=r=44100:cl=mono", "-t", str(dur), part])
            if r.returncode != 0:
                print(r.stderr[-800:])
                sys.exit("audio part banane me error")
            parts.append(part)
        list_file = os.path.join(tmp, "audio_list.txt")
        with open(list_file, "w") as f:
            for p in parts:
                f.write(f"file '{p}'\n")
        audio_path = os.path.join(tmp, "audio.wav")
        r = run(["ffmpeg", "-hide_banner", "-y", "-f", "concat", "-safe", "0",
                 "-i", list_file, "-c", "copy", audio_path])
        if r.returncode != 0:
            print(r.stderr[-800:])
            sys.exit("audio concat error")

    # 4) encode mp4 (h264, yuv420p)
    cmd = ["ffmpeg", "-hide_banner", "-y", "-framerate", str(FPS),
           "-i", os.path.join(frames_dir, "f%05d.jpg")]
    if audio_path:
        cmd += ["-i", audio_path]
    cmd += ["-c:v", "libx264", "-pix_fmt", "yuv420p", "-r", str(FPS),
            "-crf", "20", "-preset", "medium", "-movflags", "+faststart"]
    if audio_path:
        cmd += ["-c:a", "aac", "-b:a", "128k", "-shortest"]
    cmd += [OUT]
    r = run(cmd)
    if r.returncode != 0:
        print(r.stderr[-2000:])
        sys.exit("ffmpeg encode error")

    # 5) verify
    dur = probe_duration(OUT)
    size = os.path.getsize(OUT)
    r = run(["ffprobe", "-v", "error", "-select_streams", "v:0",
             "-show_entries", "stream=width,height,codec_name",
             "-of", "csv=p=0", OUT])
    print(f"\nDONE: {OUT}")
    print(f"size={size/1024:.0f} KB  duration={dur:.1f}s  video={r.stdout.strip()}")
    print(f"narration={'yes (flite male TTS, deep pitch)' if have_voice else 'captions only'}")
    shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    main()
