"""PC Zeno lip-sync tests (core/lipsync.py)."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..",
                                "pc-full", "Mexo-JARVIS-PC-Full"))
from core.lipsync import LipSync, fallback
from core import mouthwarp, faceanim

passed = failed = 0


def ok(cond, name):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL", name)


aa = LipSync("aa"); aa.start(0)
ok(aa.sample(0.06)[0] > 0.7, "aa bada khula")
mbp = LipSync("mama papa"); mbp.start(0)
ok(mbp.sample(0.03)[0] < 0.05, "m par band")
i = LipSync("i"); i.start(0)
u = LipSync("u"); u.start(0)
ok(i.sample(0.04)[1] > 0.4, "i chaura")
ok(u.sample(0.04)[1] < -0.4, "u gol")

line = LipSync("Mexo, main tumhari Zeno hu. Aaj bahut khush hu!")
line.start(0)
vals = [line.sample(ms / 1000)[0] for ms in range(0, int(line.total * 1000), 30)]
ok(max(vals) > 0.65 and min(vals) < 0.1, "khule-band dono")
changes = sum(1 for a, b in zip(vals, vals[1:]) if abs(b - a) > 0.12)
ok(changes >= 6, "pattern badalta hai")
ok(1.5 < line.total < 6.0, "duration andaz")

idle = LipSync("hello")
ok(idle.sample(0.1)[0] == 0.0, "start se pehle band")
idle.start(0); idle.stop()
ok(idle.sample(0.1)[0] == 0.0, "stop ke baad band")

fvals = [fallback(ms / 1000)[0] for ms in range(0, 4000, 40)]
ok(max(fvals) > 0.5 and min(fvals) < 0.2, "fallback khule-band")

# zeno_hud wiring: mouth overlay + viseme/text entry points maujood
hud = open(os.path.join(os.path.dirname(__file__), "..", "pc-full",
                        "Mexo-JARVIS-PC-Full", "core", "zeno_hud.py"),
           encoding="utf-8").read()
ok("_draw_mouth" in hud and "push_visemes" in hud and "speak_text" in hud,
   "zeno_hud lip wiring")
ok("mouthwarp" in hud and "0.733" not in hud, "alag lip overlay gaya, warp aaya")
# Asal honth naap (grid se): kone 38.8/62.2, seam 75.8
ok(abs(mouthwarp.MOUTH_X - 0.505) < 0.002, "honth beech x=50.5%")
ok(abs(mouthwarp.SEAM_Y - 0.758) < 0.002, "seam y=75.8%")
ok(abs(mouthwarp.MOUTH_W - 0.234) < 0.004, "honth chaudai 23.4%")
ok(mouthwarp.dy_frac(0.505, 0.70, 0.88) == 0.0, "seam se upar nahi hilta")
ok(mouthwarp.dy_frac(0.505, 0.765, 0.88) > mouthwarp.dy_frac(0.505, 0.86, 0.88) > 0,
   "neeche honth zyada, thuddi kam hilti")
ok(mouthwarp.dy_frac(0.505, 0.765, 0.88) > mouthwarp.dy_frac(0.35, 0.765, 0.88),
   "beech zyada, kinara kam hilta")
ok(mouthwarp.dy_frac(0.505, 0.765, 0.0) == 0.0, "band haalat me warp zero")
ui = open(os.path.join(os.path.dirname(__file__), "..", "pc-full",
                       "Mexo-JARVIS-PC-Full", "ui.py"), encoding="utf-8").read()
ok("_zeno_hud.push_visemes" in ui and "def speak_text" in ui, "ui lip routing")

# v8.5 glitch fix: seam par jump nahi, easing me jhatka nahi
_jumps = [abs(mouthwarp.falloff(y / 1000 + 0.001) - mouthwarp.falloff(y / 1000))
          for y in range(720, 920)]
ok(max(_jumps) < 0.10, "seam falloff smooth, jump nahi")
ok(mouthwarp.smooth(0.0, 1.0, 0.033) <= 0.30, "easing ek frame me jhatka nahi")
ok(mouthwarp.smooth(0.5, 0.5, 0.033) == 0.5, "easing target par ruka")
ok(abs(mouthwarp.cavity_bottom_y(0, 0.88) - mouthwarp.cavity_top_y(0)) < 0.0001,
   "cavity kone par band milti hai")
ok(mouthwarp.CAVITY_HALF < 0.35, "cavity kone se andar hai")

# Jeevant chehra: blink, sir harkat halki, muskurahat
_blinks = [faceanim.blink_amount(t / 50) for t in range(1200)]
ok(max(_blinks) > 0.9 and sum(1 for a, b in zip(_blinks, _blinks[1:])
   if a <= 0.5 < b) >= 4, "aankh jhapakti hai baar-baar")
ok(faceanim.dy_frac(0.385, 0.52, 1, 0, 0) > 0
   and faceanim.dy_frac(0.385, 0.57, 1, 0, 0) < 0, "palak rekha ki taraf milti hai")
ok(max(abs(faceanim.head_tilt_deg(t / 10)) for t in range(600)) < 0.6,
   "sir harkat halki hai")
ok(faceanim.smile_amount(4.5, True) > 0.8
   and faceanim.dy_frac(0.388, 0.758, 0, 0, 1) < 0, "muskurahat me kone upar")
ok(faceanim.brow_amount(0, False, True) > faceanim.brow_amount(0, False, False),
   "sunte waqt bhaunh dhyaan wali")

print(f"test_pc_lipsync: {passed} pass, {failed} fail")
sys.exit(1 if failed else 0)
