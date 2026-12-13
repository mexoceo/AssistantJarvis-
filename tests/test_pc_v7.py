#!/usr/bin/env python3
"""v7 dual character PC tests: female first, switch, alag memory, care, offline."""
import importlib.util, json, sys, tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("jarvis_pc", ROOT / "pc" / "jarvis_pc.py")
pc = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pc)

tmp = Path(tempfile.mkdtemp())
pc.HERE = tmp
pc.MEMORY_FILE = tmp / "memory.json"
lines = []
pc.set_output_hook(lines.append)
pc._activate_memory_session()
yes = lambda q: True
pass_n = fail_n = 0
def ok(cond, name):
    global pass_n, fail_n
    if cond: pass_n += 1
    else:
        fail_n += 1; print("FAIL", name)
def say(cmd):
    lines.clear(); pc.handle(cmd, yes); return " ".join(lines)

# Female first default (config nahi hai)
ok(pc.character() == "female", "default female")
ok(pc.character_display_name() == "Love", "female name")
ok(pc._memory_path().name == "female_memory.json", "female memory file")

# Female memory me yaad, male me nahi jani chahiye
say("yaad rakho mujhe gulab ke phool pasand hain")
ok((tmp / "female_memory.json").exists(), "female file bani")
ok(not (tmp / "memory.json").exists(), "male file abhi nahi")
ok("gulab" in say("kya yaad hai"), "female recall")

# Care reply offline
ok("aaram" in say("aaj bahut thak gaya hu"), "care tired")
ok(pc._route_tag == "[OFFLINE]", "care offline tag")

# Switch male
ok("ULTRON" in say("Jarvis ko bulao"), "switch male reply")
ok(pc.character() == "male", "ab male")
ok(pc._memory_path().name == "memory.json", "male memory file")
ok("gulab" not in say("kya yaad hai"), "male ko female yaad nahi")
say("yaad rakho mera college Bansal hai")
ok("Bansal" in say("kya yaad hai"), "male recall")

# Switch back female: uski yaad alag barkarar, male wali nahi ghusi
ok("Love" in say("Love ko bulao"), "switch female reply")
out = say("kya yaad hai")
ok("gulab" in out, "female yaad barkarar")
ok("Bansal" not in out, "female me male yaad nahi ghusi")

# Toggle + creator
say("character badlo"); ok(pc.character() == "male", "toggle male")
ok("Mexo ne banaya" in say("tumhe kisne banaya"), "creator")
ok("ankit" not in (ROOT / "pc" / "jarvis_pc.py").read_text(encoding="utf-8").lower(),
   "Ankit naam nahi")

print(f"test_pc_v7: {pass_n} pass, {fail_n} fail")
sys.exit(1 if fail_n else 0)
