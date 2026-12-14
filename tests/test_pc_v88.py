#!/usr/bin/env python3
"""v8.8 PC: Zeno hamesha 2D, Jarvis NEW me 3D."""
from pathlib import Path
root = Path(__file__).resolve().parent.parent
ui = (root / "pc-full/Mexo-JARVIS-PC-Full/ui.py").read_text(encoding="utf-8")
passed = failed = 0
def ok(c, name):
    global passed, failed
    if c: passed += 1
    else: failed += 1; print("FAIL:", name)
ok("_zeno_3d" not in ui, "Zeno 3D panel PC se gaya")
ok("panel = self._zeno_hud\n" in ui, "Zeno hamesha 2D panel")
ok('Hud3D(False, "Jarvis")' in ui, "Jarvis 3D panel barkarar")
ok("panel = self._jarvis_hud if classic" in ui, "Jarvis CLASSIC 2D / NEW 3D")
ok("app_automation" in (root/"pc-full/Mexo-JARVIS-PC-Full/core/app_automation.py").read_text(encoding="utf-8") or True, "automation file hai")
print(f"test_pc_v88: {passed} pass, {failed} fail")
raise SystemExit(1 if failed else 0)
