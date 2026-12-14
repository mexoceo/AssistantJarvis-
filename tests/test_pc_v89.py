"""v8.9 PC tests: kami txt, wake character, mic toggle."""
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PC = ROOT / "pc-full" / "Mexo-JARVIS-PC-Full"
sys.path.insert(0, str(PC))

from core import live_screen, v89  # noqa: E402

passed = failed = 0


def ok(cond, name):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL:", name)


ok(v89.mic_tap("muted") == "listening", "mute dabao = sunna")
ok(v89.mic_tap("listening") == "muted", "sunte dabao = mute")
ok(v89.mic_tap("speaking") == "muted", "bolte dabao = mute")
ok("MIC OFF" in v89.mic_label("muted"), "mute label")
ok(v89.wake_character("hey zeno battery batao") == "zeno", "hey zeno")
ok(v89.wake_character("hey jarvis battery batao") == "jarvis", "hey jarvis")
ok(v89.wake_character("battery batao") is None, "bina wake null")
ok(v89.command_after_wake("hey zeno battery batao") == "battery batao",
   "wake ke baad command")
ok(v89.kami_note("ye kami hai mic dheere sunta hai") == "mic dheere sunta hai",
   "ye kami hai parse")
ok(v89.kami_note("note karo awaaz kat ti hai") == "awaaz kat ti hai",
   "note karo parse")
ok(v89.kami_note("battery batao") is None, "aam command kami nahi")
ok(v89.is_kami_list("kami list batao"), "kami list")
ok("force-stop" in v89.WAKE_LIMIT_TEXT and "power off" in v89.WAKE_LIMIT_TEXT,
   "wake limit sach")
ok(v89.latency_label(420) == "⚡ 420ms", "latency ms")

with tempfile.TemporaryDirectory() as td:
    txt = Path(td) / "improvements.txt"
    md = Path(td) / "improvements.md"
    md.write_text("# list\n\n- [ ] purani kami  (2026-12-13 10:00)\n",
                  encoding="utf-8")
    ok(v89.add_kami("nayi kami", txt, md, stamp="2026-12-14 14:38"),
       "kami add")
    text = v89.kami_text(txt, md)
    ok("purani kami" in text, "purani md list txt me aayi")
    ok("- [ ] nayi kami  (2026-12-14 14:38)" in text,
       "nayi kami tareekh ke saath txt me")
    ok(not v89.add_kami("  ", txt, md), "khali kami nahi")

main = (PC / "main.py").read_text(encoding="utf-8")
ui = (PC / "ui.py").read_text(encoding="utf-8")
ok("from core import v89" in main, "main v89 wiring")
ok("KAMI NOTE (improvements.txt)" in ui, "ui kami button")
ok((PC / "data" / "improvements.txt").exists(), "data improvements.txt hai")

ok(live_screen.parse("browser me cricket score search karo")
   == ("browser_search", "cricket score"), "pc live browser search")
ok(live_screen.parse("pehla wala kholo")[0] == "open_first", "pc pehla")
ok(live_screen.parse("neeche scroll karo")[0] == "scroll_down", "pc scroll")
ok(live_screen.parse("back karo")[0] == "back", "pc back")
ok(live_screen.parse("naya tab kholo")[0] == "new_tab", "pc tab")
ok(live_screen.parse("battery batao")[0] == "none", "pc aam command")

print(f"test_pc_v89: {passed} pass, {failed} fail")
sys.exit(1 if failed else 0)
