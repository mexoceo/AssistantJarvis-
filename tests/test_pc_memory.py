"""PC permanent memory tests — restart/reload, secret guard, purana format,
export-import roundtrip, college recall. Sab temp dir me, API count zero.
Chalao: python3 tests/test_pc_memory.py  (repo root se)"""
import contextlib
import importlib.util
import io
import json
import sys
import tempfile
from datetime import datetime, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
pass_n = fail_n = 0


def check(name, cond):
    global pass_n, fail_n
    if cond:
        pass_n += 1
        print("PASS", name)
    else:
        fail_n += 1
        print("FAIL", name)


def load_pc(name, here):
    """Fresh module = JARVIS restart simulate. here = uska folder."""
    spec = importlib.util.spec_from_file_location(
        name, ROOT / "pc" / "jarvis_pc.py")
    pc = importlib.util.module_from_spec(spec)
    sys.modules[name] = pc
    spec.loader.exec_module(pc)
    pc.HERE = Path(here)
    # v7: ye purane tests male memory.json par hain
    (Path(here) / "config.json").write_text('{"character": "male"}', encoding="utf-8")
    pc._activate_memory_session()
    pc.api_calls = {"n": 0}
    for fn in ("ask_ai", "ask_search", "ask_gemini"):
        setattr(pc, fn, lambda *a, _pc=pc, **k: (
            _pc.api_calls.__setitem__("n", _pc.api_calls["n"] + 1),
            "mock jawab")[1])
    pc.webbrowser.open = lambda url: None
    pc.write_clipboard = lambda text: True
    pc.spoken = []
    pc.set_output_hook(pc.spoken.append)
    return pc


def run(pc, cmd, confirm=lambda q: True):
    pc.spoken.clear()
    before = pc.api_calls["n"]
    with contextlib.redirect_stdout(io.StringIO()):
        keep = pc.handle(cmd, confirm)
    return list(pc.spoken), pc.api_calls["n"] - before, keep


with tempfile.TemporaryDirectory() as td:
    td = Path(td)
    pc = load_pc("jarvis_pc_mem1", td)

    # --- Khud seekhna: naam/college/pasand/time, offline, API 0 ---
    for cmd in ("mera naam Mexo hai",
                "mera college Bansal Institute Lucknow hai",
                "mujhe Arijit Singh ke gaane pasand hain",
                "main roz subah 7 baje uthta hoon"):
        out, calls, _ = run(pc, cmd)
        check(f"auto-seekha + OFFLINE + API 0: {cmd}",
              any("Note kar liya" in t for t in out) and calls == 0
              and pc.classify_route(cmd) == "[OFFLINE]")
    check("memory.json bana + 4 baatein",
          (td / "memory.json").exists() and len(pc.load_memory()) == 4)
    check("history me baat-cheet save", len(pc.load_history()) == 4)

    # --- Recall sawaal offline ---
    out, calls, _ = run(pc, "mera college kaunsa hai")
    check("college recall + API 0",
          any("Bansal Institute" in t for t in out) and calls == 0
          and pc.classify_route("mera college kaunsa hai") == "[OFFLINE]")
    out, calls, _ = run(pc, "meri pasand kya hai")
    check("pasand recall + API 0",
          any("Arijit" in t for t in out) and calls == 0)
    out, calls, _ = run(pc, "mera naam kya hai")
    check("naam recall + API 0",
          any("Mexo" in t for t in out) and calls == 0)
    out, calls, _ = run(pc, "recall karo college")
    check("recall karo college + API 0",
          any("Bansal" in t for t in out) and calls == 0)
    out, calls, _ = run(pc, "kya yaad hai")
    check("kya yaad hai list + API 0",
          any("4 baatein yaad" in t for t in out) and calls == 0)

    # Kal ki baat-cheet: ek history entry kal ki date par rakho
    store = json.loads((td / "memory.json").read_text(encoding="utf-8"))
    yesterday = (datetime.now() - timedelta(days=1)).strftime(
        "%Y-%m-%dT10:00:00")
    store["history"].append({"ts": yesterday,
                              "user": "kal exam ki taiyaari ki thi",
                              "jarvis": "Badhiya, Sir."})
    (td / "memory.json").write_text(json.dumps(store), encoding="utf-8")
    out, calls, _ = run(pc, "kal kya baat hui thi")
    check("kal kya baat hui thi + API 0",
          any("exam ki taiyaari" in t for t in out) and calls == 0
          and pc.classify_route("kal kya baat hui thi") == "[OFFLINE]")

    # --- Secret guard: password/OTP/API key kabhi save nahi, API ko bhi nahi ---
    check("is_secret password value", pc.is_secret_text(
        "mera password Mexo@123 hai"))
    check("is_secret otp", pc.is_secret_text("mera otp 482913 hai"))
    check("is_secret api key", pc.is_secret_text(
        "meri api key AIzaSyD1234567890abcdefghijklmnopqrstuv hai"))
    check("sirf zikr secret nahi",
          not pc.is_secret_text("password badalna hai"))
    check("sawaal se seekhna nahi",
          pc.extract_facts("mera college kaunsa hai") == []
          and pc.extract_facts("meri pasand kya hai") == [])
    for cmd in ("yaad rakho mera password Mexo@123 hai",
                "mera otp 482913 hai",
                "yaad rakho meri api key AIzaSyD1234567890abcdefghij"
                "klmnopqrstuv hai"):
        out, calls, _ = run(pc, cmd)
        check(f"secret roka + API 0: {cmd[:28]}...",
              any("save nahi karta" in t for t in out) and calls == 0)
    raw_file = (td / "memory.json").read_text(encoding="utf-8")
    check("secret file/history me kahin nahi",
          "Mexo@123" not in raw_file and "482913" not in raw_file
          and "AIzaSyD" not in raw_file)

    # --- Routine/schedule/improvement/teachable permanent + recall ---
    out, calls, _ = run(pc, "routine add daily 7:00 am exercise")
    check("routine save + API 0",
          any("Routine add" in t for t in out) and calls == 0
          and (td / "routines.json").exists())
    out, calls, _ = run(
        pc, "jab main bolu study mode to youtube pe lofi search karo")
    check("teachable save + API 0",
          pc.load_custom_commands().get("study mode", "").startswith(
              "youtube") and calls == 0)
    out, calls, _ = run(pc, "improvement note karo awaaz aur gehri karni hai")
    check("improvement save + API 0",
          any("note kar liya" in t for t in out) and calls == 0
          and (td / "improvements.json").exists())
    out, calls, _ = run(
        pc, "youtube pe kal subah 7 baje post schedule karo: mera caption")
    check("schedule save + API 0",
          len(pc.load_scheduled_posts()) == 1 and calls == 0)
    for query, needle in (("recall karo exercise", "exercise"),
                          ("recall karo study mode", "study mode"),
                          ("recall karo awaaz gehri", "gehri"),
                          ("recall karo mera caption", "mera caption")):
        out, calls, _ = run(pc, query)
        check(f"recall corpus: {query}",
              any(needle in t for t in out) and calls == 0)

    # --- Restart simulate: fresh module, wahi folder, sab yaad bachi ---
    pc2 = load_pc("jarvis_pc_mem2", td)
    check("restart ke baad facts bache", len(pc2.load_memory()) == 4)
    check("restart ke baad history bachi", len(pc2.load_history()) >= 5)
    check("restart ke baad routine/shortcut/improvement/schedule bache",
          len(pc2.load_routines()) == 1
          and "study mode" in pc2.load_custom_commands()
          and len(pc2.load_improvements()) == 1
          and len(pc2.load_scheduled_posts()) == 1)
    out, calls, _ = run(pc2, "mera college kaunsa hai")
    check("restart ke baad college recall + API 0",
          any("Bansal Institute" in t for t in out) and calls == 0)

    # --- Export -> dusre device (naya folder) import, duplicate nahi ---
    out, calls, _ = run(pc2, "memory export karo")
    exports = sorted(td.glob("memory-export-*.json"))
    check("memory export file bani + API 0",
          len(exports) == 1 and calls == 0
          and any("export ho gayi" in t for t in out))
    export_data = json.loads(exports[0].read_text(encoding="utf-8"))
    check("export me sab kuch hai",
          export_data["kind"] == "memory-export"
          and len(export_data["facts"]) == 4
          and len(export_data["history"]) >= 5
          and len(export_data["routines"]) == 1
          and "study mode" in export_data["custom_commands"]
          and len(export_data["improvements"]) == 1
          and len(export_data["scheduled_posts"]) == 1
          and "Mexo@123" not in json.dumps(export_data))

    with tempfile.TemporaryDirectory() as td2:
        td2 = Path(td2)
        pc3 = load_pc("jarvis_pc_mem3", td2)
        # Import file me ek secret entry ghusa do — skip honi chahiye
        export_data["facts"].append(
            {"text": "mera password Chori@999 hai", "kind": "fact",
             "ts": "", "source": "import"})
        import_file = td2 / "phone-memory.json"
        import_file.write_text(json.dumps(export_data), encoding="utf-8")
        out, calls, _ = run(pc3, f"memory import karo {import_file}")
        check("import merge + secret skip + API 0",
              any("import ho gayi" in t and "secret skip: 1" in t
                  for t in out) and calls == 0
              and len(pc3.load_memory()) == 4
              and "Chori@999" not in (td2 / "memory.json").read_text(
                  encoding="utf-8"))
        check("import se routine/shortcut/improvement/schedule aaye",
              len(pc3.load_routines()) == 1
              and "study mode" in pc3.load_custom_commands()
              and len(pc3.load_improvements()) == 1
              and len(pc3.load_scheduled_posts()) == 1)
        out, calls, _ = run(pc3, "mera college kaunsa hai")
        check("import ke baad college recall",
              any("Bansal Institute" in t for t in out) and calls == 0)
        # Dobara wahi import: duplicate na bane
        out, calls, _ = run(pc3, f"memory import karo {import_file}")
        check("dobara import = duplicate nahi",
              len(pc3.load_memory()) == 4 and len(pc3.load_routines()) == 1
              and len(pc3.load_scheduled_posts()) == 1
              and any("Duplicate skip" in t for t in out))

    # --- Memory OFF/ON ---
    out, calls, _ = run(pc2, "memory off karo")
    check("memory OFF + config save",
          any("Memory OFF" in t for t in out)
          and json.loads((td / "config.json").read_text(
              encoding="utf-8"))["memory_enabled"] is False)
    hist_before = len(pc2.load_history())
    out, calls, _ = run(pc2, "mujhe cricket pasand hai")
    check("OFF me auto-seekhna/history band",
          not any("cricket" in t for t in pc2.load_memory())
          and len(pc2.load_history()) == hist_before)
    out, calls, _ = run(pc2, "yaad rakho mera dost Rahul hai")
    check("OFF me yaad rakho bhi save nahi",
          any("Memory OFF" in t for t in out)
          and not any("Rahul" in t for t in pc2.load_memory()))
    check("OFF me Gemini context khaali", pc2._memory_context() == "")
    out, calls, _ = run(pc2, "memory on karo")
    check("memory ON wapas", any("Memory ON" in t for t in out)
          and pc2.memory_enabled())
    out, calls, _ = run(pc2, "mujhe cricket pasand hai")
    check("ON ke baad seekhna chalu",
          any("cricket" in t for t in pc2.load_memory()))

    # --- College badla to purana jawab nahi; duplicate nahi ---
    out, calls, _ = run(pc2, "mera college Naya Institute hai")
    check("college update = purana badla",
          any("Naya Institute" in t for t in pc2.load_memory())
          and not any("Bansal" in t for t in pc2.load_memory()))
    out, calls, _ = run(pc2, "yaad rakho mera dost Rahul hai")
    out2, calls, _ = run(pc2, "yaad rakho mera dost Rahul hai")
    check("duplicate yaad nahi banti",
          any("pehle se yaad" in t for t in out2)
          and sum("Rahul" in t for t in pc2.load_memory()) == 1)

    # --- Bhool jao: fact + history dono se gaya ---
    out, calls, _ = run(pc2, "yaad bhool jao Rahul")
    check("bhool jao fact+history",
          not any("Rahul" in t for t in pc2.load_memory())
          and not any("Rahul" in h["user"] for h in pc2.load_history()))

    # --- Saari yaad mita do: confirm ke bina nahi ---
    out, calls, _ = run(pc2, "saari yaad mita do", confirm=lambda q: False)
    check("clear confirm mana = yaad bachi", len(pc2.load_memory()) > 0)
    out, calls, _ = run(pc2, "saari yaad mita do", confirm=lambda q: True)
    check("clear confirm haan = facts+history saaf, routine bacha",
          pc2.load_memory() == [] and pc2.load_history() == []
          and len(pc2.load_routines()) == 1)

# --- Purana format: sirf list wali memory.json chalta hai ---
with tempfile.TemporaryDirectory() as td3:
    td3 = Path(td3)
    (td3 / "memory.json").write_text(json.dumps(
        ["Mera college Bansal Institute Lucknow hai",
         "Mummy ka birthday 5 May ko hai"]), encoding="utf-8")
    pc4 = load_pc("jarvis_pc_mem4", td3)
    check("purana list format load", len(pc4.load_memory()) == 2)
    out, calls, _ = run(pc4, "mera college kaunsa hai")
    check("purane format se college recall",
          any("Bansal Institute" in t for t in out) and calls == 0)
    out, calls, _ = run(pc4, "yaad rakho mera exam Monday ko hai")
    upgraded = json.loads((td3 / "memory.json").read_text(encoding="utf-8"))
    check("purana format v2 me upgrade, purani baat bachi",
          upgraded["version"] == 2 and len(upgraded["memories"]) == 3
          and any("Bansal" in t for t in upgraded["memories"]))
    # Purana dict format bhi
    (td3 / "memory.json").write_text(json.dumps(
        {"memories": ["Mera naam Mexo hai"]}), encoding="utf-8")
    check("purana dict format load",
          pc4.load_memory() == ["Mera naam Mexo hai"])
    # Kharab file: backup banta hai, crash nahi
    (td3 / "memory.json").write_text("{kharab json", encoding="utf-8")
    check("kharab memory file = khaali + backup",
          pc4.load_memory() == []
          and (td3 / "memory.json.bak").exists())
    out, calls, _ = run(pc4, "yaad rakho test baat hai")
    check("kharab file ke baad nayi yaad save",
          pc4.load_memory() == ["test baat hai"])

# --- History cap 400 ---
with tempfile.TemporaryDirectory() as td4:
    td4 = Path(td4)
    pc5 = load_pc("jarvis_pc_mem5", td4)
    store = pc5._empty_store()
    store["history"] = [{"ts": "2026-12-01T10:00:00",
                         "user": f"purani baat {i}", "jarvis": ""}
                        for i in range(400)]
    pc5._save_store(store)
    pc5.log_conversation("nayi baat", "jawab")
    hist = pc5.load_history()
    check("history aakhri 400 tak cap",
          len(hist) == 400 and hist[-1]["user"] == "nayi baat")

print(f"\nPC MEMORY TESTS: {pass_n} pass, {fail_n} fail")
sys.exit(1 if fail_n else 0)
