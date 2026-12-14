#!/usr/bin/env python3
"""PC app automation tests: AI prompt parse, download folder, image move."""
import sys
import tempfile
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent
                       / "pc-full" / "Mexo-JARVIS-PC-Full"))
from core import app_automation as aa

passed = failed = 0


def ok(cond, name):
    global passed, failed
    if cond:
        passed += 1
    else:
        failed += 1
        print("FAIL:", name)


t = aa.parse_ai_task("open ChatGPT and create image dog")
ok(t and t[0] == "chatgpt" and t[2] and "image of dog" in t[1], "chatgpt dog")
t = aa.parse_ai_task("Gemini me ek billi ki photo banao")
ok(t and t[0] == "gemini" and "billi" in t[1], "gemini billi")
ok(aa.parse_ai_task("ChatGPT kholo") is None, "sirf kholna task nahi")
ok(aa.parse_download_folder(
    "ab image download kar lo Dogs folder me save karo") == "Dogs", "Dogs folder")
ok(aa.parse_download_folder("image download kar lo") == "JARVIS", "default folder")
ok(aa.parse_download_folder("gaana chalao") is None, "download nahi")

with tempfile.TemporaryDirectory() as td:
    dl = Path(td) / "Downloads"; dl.mkdir()
    pics = Path(td) / "Pictures"
    img = dl / "dog.png"
    img.write_bytes(b"\x89PNG fake")
    msg = aa.move_latest_image("Dogs", downloads=dl, pictures=pics)
    ok((pics / "Dogs" / "dog.png").exists(), "image Dogs folder me gayi")
    ok("save kar di" in msg, "save sandesh")
    msg = aa.move_latest_image("Dogs", downloads=Path(td) / "khaali",
                               pictures=pics)
    ok("nahi mili" in msg, "image na mile to saaf sandesh")

print(f"test_pc_automation: {passed} pass, {failed} fail")
sys.exit(1 if failed else 0)
