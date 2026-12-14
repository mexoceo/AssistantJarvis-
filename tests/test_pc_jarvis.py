"""PC Jarvis character tests (v8.6): asal honth naap, jabda warp, wiring."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..",
                                "pc-full", "Mexo-JARVIS-PC-Full"))
from core import mouthwarp, faceanim

passed = failed = 0


def ok(cond, name):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL", name)


j = mouthwarp.JARVIS
ok(abs(j.mouth_x - 0.500) < 0.002, "Jarvis honth beech x=50%")
ok(abs(j.seam_y - 0.570) < 0.002, "Jarvis seam y=57%")
ok(abs(j.mouth_w - 0.200) < 0.004, "Jarvis honth chaudai 20%")
ok(abs(mouthwarp.corner_l(j) - 0.400) < 0.002
   and abs(mouthwarp.corner_r(j) - 0.600) < 0.002, "Jarvis kone 40/60")
ok(abs(j.chin_y - 0.683) < 0.003, "Jarvis thuddi 68.3%")
ok(mouthwarp.dy_frac(0.50, 0.52, 0.88, j) == 0.0, "Jarvis seam se upar shaant")
ok(mouthwarp.dy_frac(0.50, 0.578, 0.88, j)
   > mouthwarp.dy_frac(0.50, 0.66, 0.88, j) > 0,
   "Jarvis jabda neeche honth zyada, thuddi kam")
ok(mouthwarp.dy_frac(0.50, 0.578, 0.0, j) == 0.0, "Jarvis band warp zero")
_jumps = [abs(mouthwarp.falloff(y / 1000 + 0.001, j)
              - mouthwarp.falloff(y / 1000, j)) for y in range(520, 720)]
ok(max(_jumps) < 0.10, "Jarvis seam falloff smooth")
ok(abs(mouthwarp.cavity_bottom_y(0, 0.88, j)
       - mouthwarp.cavity_top_y(0, j)) < 0.0001, "Jarvis cavity kone band")
ok(mouthwarp.cavity_bottom_y(0.5, 0.88, j) > mouthwarp.cavity_top_y(0.5, j),
   "Jarvis cavity beech khuli")
# Zeno regression
ok(abs(mouthwarp.ZENO.seam_y - 0.758) < 0.002
   and mouthwarp.dy_frac(0.505, 0.765, 0.88) > 0, "Zeno geometry barkarar")
# Aankh naap + blink
ok(abs(faceanim.JARVIS.eye_l_x - 0.395) < 0.002
   and abs(faceanim.JARVIS.eye_r_x - 0.605) < 0.002
   and abs(faceanim.JARVIS.eye_y - 0.383) < 0.002, "Jarvis aankh naap")
ok(faceanim.dy_frac(0.395, 0.36, 1, 0, 0, faceanim.JARVIS) > 0
   and faceanim.dy_frac(0.395, 0.41, 1, 0, 0, faceanim.JARVIS) < 0,
   "Jarvis palak rekha ki taraf")
ok(faceanim.dy_frac(0.400, 0.570, 0, 0, 1, faceanim.JARVIS) < 0,
   "Jarvis muskurahat kone upar")

root = os.path.join(os.path.dirname(__file__), "..", "pc-full",
                    "Mexo-JARVIS-PC-Full")
hud = open(os.path.join(root, "core", "jarvis_hud.py"), encoding="utf-8").read()
ok("class JarvisHud" in hud and "jarvis.jpg" in hud, "jarvis_hud image wiring")
ok("mouthwarp.JARVIS" in hud and "faceanim.JARVIS" in hud, "jarvis_hud geometry")
ok("push_visemes" in hud and "speak_text" in hud, "jarvis_hud lip wiring")
ok("⇄ ZENO" in hud and "TERMINATE" in hud, "jarvis_hud switch/terminate")
ok("lambe lehrate" not in hud, "fallback ladki silhouette nahi")
ui = open(os.path.join(root, "ui.py"), encoding="utf-8").read()
ok("_jarvis_hud.push_visemes" in ui and "_jarvis_hud.speak_text" in ui
   and "_jarvis_hud.set_state" in ui, "ui Jarvis routing")
ok("_show_character_panel" in ui and "_set_look" in ui, "ui panel/look switch")
ok(os.path.exists(os.path.join(root, "core", "jarvis.jpg")), "jarvis.jpg asset hai")

print(f"test_pc_jarvis: {passed} pass, {failed} fail")
sys.exit(1 if failed else 0)
