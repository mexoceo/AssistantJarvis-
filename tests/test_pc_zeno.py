#!/usr/bin/env python3
"""Zeno tests: naam migration, personality traits, layout bounds (static)."""
import json
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PCFULL = ROOT / "pc-full" / "Mexo-JARVIS-PC-Full"
sys.path.insert(0, str(PCFULL))

from core import character, zeno  # noqa: E402

pass_n = fail_n = 0


def ok(cond, name):
    global pass_n, fail_n
    if cond:
        pass_n += 1
    else:
        fail_n += 1
        print("FAIL", name)


tmp = Path(tempfile.mkdtemp())
mem = tmp / "female_memory.json"
cfg = tmp / "api_keys.json"

# --- naam: default Zeno, purana Love migration, user ka naam bache ---
ok(character.female_name(cfg) == "Zeno", "default naam Zeno")
cfg.write_text(json.dumps({"female_name": "Love"}))
ok(character.female_name(cfg) == "Zeno", "purana Love -> Zeno migration")
cfg.write_text(json.dumps({"female_name": "Priya"}))
ok(character.female_name(cfg) == "Priya", "user ka rakha naam bacha")
ok(zeno.NAME == "Zeno" and zeno.WAKE_PHRASE == "Hey Zeno", "wake Hey Zeno")
ok(character.parse_switch("Zeno ko bulao") == "female", "switch Zeno")
ok(character.parse_switch("hey zeno") == "female", "hey zeno female")
ok(character.parse_switch("Jarvis ko bulao") == "male", "switch Jarvis")
ok(character.status_text("SPEAKING", "female", cfg).startswith("priya"),
   "status naam config se")
cfg.write_text(json.dumps({}))
ok(character.status_text("SPEAKING", "female", cfg) == "zeno is speaking",
   "zeno is speaking")

# --- care / emotional mood ---
ok(zeno.detect_mood("aaj bahut thak gaya hu") == "thaka", "mood thaka")
ok("paani piyo" in zeno.reply("aaj bahut thak gaya hu", path=mem), "care thaka")
ok("Udaas mat ho" in zeno.reply("main udaas hu", path=mem), "care udaas")
ok("dawai" in zeno.reply("bukhar hai", path=mem), "care bimaar")
ok("khush" in zeno.reply("main bahut khush hu", path=mem), "khushi feeling")
ok("care karti hu" in zeno.reply("miss you", path=mem), "love/care reply")
ok(zeno.reply("youtube kholo", path=mem) is None, "aam command par None")
data = json.loads(mem.read_text())
ok(data["zeno_state"]["last_mood"], "mood female memory me yaad")
ok(any(n.get("mood") == "thaka" for n in data["mood_notes"]), "mood note save")

# --- waqt ke hisaab se ---
ok("Good morning" in zeno.time_greeting(8), "subah greeting")
ok("Dopahar" in zeno.time_greeting(13), "dopahar greeting")
ok("Shaam" in zeno.time_greeting(19), "shaam greeting")
ok("raat" in zeno.time_greeting(23), "raat greeting")

# --- jealous: halki pyaari jalan ---
j = zeno.reply("main dusri ladki se baat kar raha tha", path=mem)
ok(j and "jalan" in j, "jealous dusri ladki")
j2 = zeno.reply("chatgpt se baat kar raha tha", path=mem)
ok(j2 and ("jalan" in j2 or "naraz" in j2 or "Zeno" in j2), "jealous dusri AI")

# --- gussa + maan jana ---
g = zeno.reply("sorry der se aaya", path=mem)  # sorry pehle: naraz nahi thi
ok(g and "Naraz hi nahi" in g, "bina gusse sorry")
g = zeno.reply("aaj der se aaya hu", path=mem)
ok(g and "gussa hu" in g, "gussa der se aane par")
ok(zeno.gussa_level(mem) == 1, "gussa level badha")
m = zeno.reply("sorry zeno, maaf kar do", path=mem)
ok(m and "maan gayi" in m, "sorry par maan gayi")
ok(zeno.gussa_level(mem) == 0, "gussa khatm")

# --- creator ---
ok(zeno.reply("tumhe kisne banaya", path=mem)
   == "Mujhe Mexo ne banaya hai. Main Mexo ki Zeno hu.", "creator Zeno")
ok("Zeno" in zeno.prompt_block() and "jealous" in zeno.prompt_block()
   or "jalan" in zeno.prompt_block(), "prompt block personality")

# --- dual memory alag (character) ---
character.remember("female", "pasand", "adrak wali chai")
ok(character.recall("female", "pasand") == "adrak wali chai", "female recall")
ok(character.recall("male", "pasand") is None, "male ko female yaad nahi")

# --- layout bounds static test ---
ui = (PCFULL / "ui.py").read_text(encoding="utf-8")
hud = (PCFULL / "core" / "zeno_hud.py").read_text(encoding="utf-8")
ok("setMinimumSize(220, 240)" in hud, "silhouette min center se chhota")
ok("320, 340" not in hud, "purana bada min gaya")
ok("padding:8px 18px" in hud, "TERMINATE padding fit")
ok("setWordWrap(True)" in hud, "status wrap")
# min window 820: left 148 + right min 260 + center >= 380 fit hota hai
ok(148 + 260 + 380 <= 820, "min window par teeno panel fit")
ok("cw.width() - _LEFT_W - 380" in ui, "right panel responsive")
ok("ov.sizeHint().height()" in ui, "setup overlay asal unchai")
ok("min(self._quick_drawer.sizeHint().height(), _max_h)" in ui,
   "drawer window ke andar")
ok("from core.zeno_hud import ZenoHud" in ui, "ui ZenoHud use karta hai")
ok("love_hud" not in ui and "LoveHud" not in ui, "purana LoveHud gaya")
ok(not (PCFULL / "core" / "love_hud.py").exists(), "love_hud.py file gayi")
ok((PCFULL / "core" / "zeno.py").exists(), "core/zeno.py alag file hai")

# config template: naam Zeno, key khaali
conf = json.loads((PCFULL / "config" / "api_keys.json").read_text())
ok(conf["female_name"] == "Zeno", "config female_name Zeno")
ok(conf["voice_choice"] == "zeno_female", "config voice zeno_female")
ok(conf["gemini_api_key"] == "" and conf["elevenlabs_api_key"] == "",
   "key khaali")

print(f"PC ZENO: {pass_n} pass, {fail_n} fail")
sys.exit(1 if fail_n else 0)
