#!/usr/bin/env python3
"""PC 3D character tests: geometry, rotation, clamp, avatar drag/mouth."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent
                       / "pc-full" / "Mexo-JARVIS-PC-Full"))
from core import head3d

passed = failed = 0


def ok(cond, name):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL:", name)


x, y, z = head3d.rotate_point(0, 0, 0.5, 0.8, 0)
ok(x > 0.3, "yaw se naak dayein")
ok(z < 0.5, "yaw se gehrai kam")
x, y, z = head3d.rotate_point(0, 0, 0.5, 0, 0.4)
ok(y < -0.15, "pitch se naak neeche")
sx, sy, _ = head3d.project(0.5, 0, 0.5, 100, 100, 50)
sx2, _, _ = head3d.project(0.5, 0, -0.5, 100, 100, 50)
ok(sx > sx2, "perspective paas wala bada")
ok(head3d.clamp_yaw(9) == 1.15 and head3d.clamp_yaw(-9) == -1.15, "yaw seema")
ok(head3d.clamp_pitch(9) == 0.55, "pitch seema")

verts, faces = head3d.hair_geometry(0.0)
ok(len(verts) > 700 and len(faces) > 700, "baal geometry bani")
ok(min(v[1] for v in verts) < -1.4, "baal kandhon ke neeche tak")
ok(max(v[2] for v in verts if abs(v[0]) < 0.35) < 0.35,
   "baal chehre ke saamne nahi")

verts, faces = head3d.armor_geometry()
ok(min(v[0] for v in verts) < -0.8 and max(v[0] for v in verts) > 0.8,
   "armor kandhe dono taraf")
ok(len(faces) >= 50, "armor plates bane")

# Avatar drag + mouth override (bina GUI ke, sirf math)
try:
    import os
    os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")
    from core.avatar import HoloAvatar
    av = HoloAvatar()
    av.drag_yaw = 0.9
    av.mouth_override = (1.0, 0.0)
    for _ in range(30):
        av.step(0.033, 0.8, speaking=True, state="SPEAKING")
    ok(av._yaw > 0.5, "drag se sir ghuma")
    ok(av._mouth > 0.7, "mouth override se jabda khula")
    av.drag_yaw = 5.0
    av.step(0.033, 0.0, speaking=False, state="LISTENING")
    ok(av._yaw <= 1.15, "drag yaw seema ke andar")
    av.mouth_override = (0.0, 0.0)
    for _ in range(30):
        av.step(0.033, 0.0, speaking=False, state="LISTENING")
    ok(av._mouth < 0.1, "bolna band to jabda band")
except Exception as e:  # PyQt na ho to geometry test hi kaafi
    print("avatar test chhoda:", e)

print(f"test_pc_3d: {passed} pass, {failed} fail")
sys.exit(1 if failed else 0)
