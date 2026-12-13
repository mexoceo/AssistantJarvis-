"""PC v5.0 mock tests — API call count ke saath.
Chalao: python3 tests/test_pc_v5.py  (repo root se)"""
import importlib.util
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("jarvis_pc", ROOT / "pc" / "jarvis_pc.py")
pc = importlib.util.module_from_spec(spec)
sys.modules["jarvis_pc"] = pc
spec.loader.exec_module(pc)

pass_n = fail_n = 0
spoken = []
api_calls = {"n": 0}

# Mocks: speak capture, API functions count karo
pc.speak = lambda text: spoken.append(text)
for fn in ("ask_ai", "ask_search", "ask_gemini", "ask_provider"):
    if hasattr(pc, fn):
        setattr(pc, fn, lambda *a, _f=fn, **k: (api_calls.__setitem__(
            "n", api_calls["n"] + 1), "mock jawab")[1])


def check(name, cond):
    global pass_n, fail_n
    if cond:
        pass_n += 1
        print("PASS", name)
    else:
        fail_n += 1
        print("FAIL", name)


def run(cmd, confirm=lambda q: True):
    spoken.clear()
    before = api_calls["n"]
    pc.handle(cmd, confirm)
    return list(spoken), api_calls["n"] - before


# --- Pure logic ---
check("mode coding", pc.pc_mode_for("coding mode chalao")[0] == "coding")
check("mode padhai", pc.pc_mode_for("padhai mode lagao")[0] == "padhai")
check("mode null", pc.pc_mode_for("gaana chalao") is None)
mem = ["Mera college Bansal Institute Lucknow me hai",
       "Mummy ka birthday 5 May ko hai",
       "Mujhe Arijit Singh ke gaane pasand hain"]
_hits = pc.semantic_recall("college kahan hai", mem)
check("semantic recall college",
      bool(_hits) and "college" in _hits[0].lower()
      and any("Bansal" in h for h in _hits))
check("semantic recall birthday",
      "5 May" in pc.semantic_recall("mummy birthday kab", mem)[0])
check("timer 5 minute", pc.parse_timer_seconds("5 minute ka timer") == 300)
check("timer nahi", pc.parse_timer_seconds("time kya hai") == -1)
check("media next", pc.media_action("agla gaana chalao") == "next")
check("media pause", pc.media_action("gaana roko") == "pause")
check("iot crimson", pc.iot_preset("room crimson karo") == "crimson")
check("iot null", pc.iot_preset("gaana chalao") is None)

# --- Router: offline par API zero ---
for cmd in ("hii", "tumhe kisne banaya", "coding mode chalao",
            "5 minute ka timer lagao", "agla gaana chalao",
            "network check karo", "git status batao", "process list batao",
            "status briefing batao", "room crimson karo", "undo karo",
            "clipboard saaf karo", "test voice sunao"):
    check(f"route OFFLINE: {cmd}", pc.classify_route(cmd) == "[OFFLINE]")
for cmd in ("aaj ki latest news batao", "mausam kaisa hai",
            "photosynthesis kya hai samjhao"):
    check(f"route ONLINE: {cmd}", pc.classify_route(cmd) == "[ONLINE]")

# --- Handle: offline commands API nahi lagate ---
out, calls = run("hii")
check("hii jawab + API 0", bool(out) and calls == 0)
out, calls = run("tumhe kisne banaya")
check("creator jawab + API 0",
      any("Mexo ne banaya" in t for t in out) and calls == 0)
out, calls = run("padhai mode lagao")
check("padhai mode + API 0",
      any("Padhai mode" in t for t in out) and calls == 0)
out, calls = run("kaunsa mode chal raha hai")
check("mode status", any("padhai" in t for t in out) and calls == 0)
out, calls = run("1 second ka timer lagao")
check("timer laga + API 0", any("timer" in t for t in out) and calls == 0)
out, calls = run("git status batao")
check("git status jawab + API 0", bool(out) and calls == 0)
out, calls = run("process list batao")
check("process list jawab + API 0", bool(out) and calls == 0)
out, calls = run("network check karo")
check("network audit jawab + API 0", bool(out) and calls == 0)
out, calls = run("room crimson karo")
check("iot bina setup saaf mana + API 0",
      any("webhook" in t for t in out) and calls == 0)
out, calls = run("test voice sunao")
check("test voice + API 0", bool(out) and calls == 0)
out, calls = run("aage kya karu")
check("suggestion + API 0", bool(out) and calls == 0)

# --- File delete + undo (temp file, confirm mock) ---
with tempfile.TemporaryDirectory() as td:
    target = Path(td) / "mexo_test_delete_me.txt"
    target.write_text("test")
    orig_find = pc._find_file_pc
    pc._find_file_pc = lambda q: target if target.exists() else None
    try:
        out, calls = run("file delete karo mexo_test_delete_me",
                         confirm=lambda q: False)
        check("delete confirm mana = file bachi", target.exists())
        out, calls = run("file delete karo mexo_test_delete_me",
                         confirm=lambda q: True)
        check("delete confirm haan = file gayi", not target.exists())
        out, calls = run("undo karo")
        check("undo = file wapas", target.exists())
    finally:
        pc._find_file_pc = orig_find

# --- Memory recall handle (memory file mock) ---
orig_load = pc.load_memory
pc.load_memory = lambda: list(mem)
try:
    out, calls = run("recall karo college")
    check("recall handle + API 0",
          any("college" in t.lower() for t in out) and calls == 0)
finally:
    pc.load_memory = orig_load

print(f"\nPC TESTS: {pass_n} pass, {fail_n} fail")
sys.exit(1 if fail_n else 0)
