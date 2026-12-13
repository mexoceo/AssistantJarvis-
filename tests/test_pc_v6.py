"""PC v6.0 mock tests — offline API count zero, asal temp zip/dir par.
Chalao: python3 tests/test_pc_v6.py  (repo root se)"""
import importlib.util
import json
import sys
import tempfile
import zipfile
from datetime import datetime, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("jarvis_pc", ROOT / "pc" / "jarvis_pc.py")
pc = importlib.util.module_from_spec(spec)
sys.modules["jarvis_pc"] = pc
spec.loader.exec_module(pc)

pass_n = fail_n = 0
spoken = []
api_calls = {"n": 0}
opened = []
clipboard = {"text": None}

pc.speak = lambda text: spoken.append(str(text))
for fn in ("ask_ai", "ask_search", "ask_gemini"):
    setattr(pc, fn, lambda *a, _f=fn, **k: (api_calls.__setitem__(
        "n", api_calls["n"] + 1), "mock jawab")[1])
pc.webbrowser.open = lambda url: opened.append(url)
pc.write_clipboard = lambda text: clipboard.__setitem__("text", text) or True
pc._load_pyautogui = lambda: None  # draft-clipboard path test karo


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
    keep = pc.handle(cmd, confirm)
    return list(spoken), api_calls["n"] - before, keep


with tempfile.TemporaryDirectory() as td:
    td = Path(td)
    # Saari file-writing temp dir me — repo pc/ ganda na ho
    pc.HERE = td
    pc.SCHEDULED_POSTS_FILE = td / "scheduled_posts.json"
    pc.CUSTOM_COMMANDS_FILE = td / "custom_commands.json"
    pc.load_api_key = lambda: ""

    # --- Route: v6 offline, vision online ---
    for cmd in ("improvement note karo awaaz gehri karo",
                "improvement list batao",
                "screenshot leke MexoShots folder me save karo",
                "awaaz gehri karo", "awaaz normal karo", "warp 80",
                "system band karo", "system on karo", "hey ultron",
                "jab main bolu study mode to youtube kholo",
                "whatsapp pe Rahul ko message bhejo: kal aa raha",
                "youtube pe kal subah 7 baje post schedule karo: caption",
                "schedule list", "schedule cancel 1", "post kaise hoga",
                "zip padho C:\\test.zip"):
        check(f"route OFFLINE: {cmd}", pc.classify_route(cmd) == "[OFFLINE]")
    check("route ONLINE: screen me kya kami hai",
          pc.classify_route("screen me kya kami hai") == "[ONLINE]")

    # --- Improvement list save/load (temp dir) ---
    out, calls, _ = run("improvement note karo awaaz aur gehri karni hai")
    check("improvement note + API 0",
          any("note kar liya" in t for t in out) and calls == 0)
    check("IMPROVEMENTS.md bana",
          (td / "IMPROVEMENTS.md").exists()
          and "gehri" in (td / "IMPROVEMENTS.md").read_text(encoding="utf-8"))
    check("improvements.json bana", (td / "improvements.json").exists())
    out, calls, _ = run("improvement list batao")
    check("improvement list + path + API 0",
          any("gehri" in t and "IMPROVEMENTS.md" in t for t in out)
          and calls == 0)
    out, _, _ = run("improvement delete 1")
    check("improvement delete", pc.load_improvements(td) == [])

    # --- Teachable command ---
    out, calls, _ = run("jab main bolu study mode to youtube pe lofi search karo")
    check("teachable bana + API 0",
          any("study mode" in t for t in out) and calls == 0)
    check("teachable save hua",
          pc.load_custom_commands().get("study mode", "").startswith("youtube"))

    # --- Screenshot folder parse + save ---
    check("screenshot folder parse",
          pc.parse_screenshot_folder(
              "screenshot leke MexoShots folder me save karo") == "MexoShots")
    check("screenshot downloads parse",
          pc.parse_screenshot_folder(
              "screenshot leke downloads me save karo") == "downloads")
    check("screenshot bina folder = None",
          pc.parse_screenshot_folder("screenshot save karo") is None)
    check("screen dekho screenshot-save nahi",
          pc.parse_screenshot_folder("screen dekho") is False)
    from PIL import Image
    shot_dir = td / "shots"
    msg = pc.save_screenshot_to(shot_dir, image=Image.new("RGB", (8, 8)))
    pngs = list(shot_dir.glob("*.png"))
    check("screenshot PNG save + path", len(pngs) == 1 and str(pngs[0]) in msg)
    orig_grab = pc.ImageGrab
    pc.ImageGrab = None
    try:
        check("Pillow na ho to install message",
              "pip install pillow" in pc.save_screenshot_to(td / "x"))
    finally:
        pc.ImageGrab = orig_grab

    # --- Voice change parse + apply ---
    check("voice gehri parse",
          pc.parse_voice_change("awaaz gehri karo")["preset"] == "ultron")
    check("voice normal parse",
          pc.parse_voice_change("awaaz normal karo")["preset"] == "normal")
    check("warp 80 parse",
          pc.parse_voice_change("warp 80") == {"preset": "ultron",
                                               "intensity": 80})
    check("awaaz badlo cycle",
          pc.parse_voice_change("awaaz badlo") == {"cycle": True})
    check("awaaz test voice-change nahi",
          pc.parse_voice_change("awaaz test karo") is None)
    saved_cfg = {}
    orig_save = pc.save_config_update
    pc.save_config_update = lambda u: saved_cfg.update(u) or True
    try:
        out, calls, _ = run("awaaz gehri karo")
        check("voice change apply + API 0",
              saved_cfg.get("voice_preset") == "ultron"
              and saved_cfg.get("voice_intensity") == 85 and calls == 0)
    finally:
        pc.save_config_update = orig_save

    # --- System ON/OFF + Hey Ultron ---
    out, calls, _ = run("system band karo")
    check("system OFF + API 0", pc._system_on is False and calls == 0)
    out, calls, _ = run("time kya hai")
    check("OFF me command blocked",
          any("System OFF" in t for t in out) and calls == 0)
    out, calls, _ = run("hey ultron")
    check("Hey Ultron = system ON + tagline",
          pc._system_on is True
          and any("no strings" in t for t in out) and calls == 0)

    # --- Message: confirm pakka, draft clipboard ---
    parsed = pc.parse_message_command(
        "whatsapp pe Rahul ko message bhejo: kal aa raha hoon")
    check("message parse",
          parsed == {"app": "whatsapp", "target": "Rahul",
                     "message": "kal aa raha hoon"})
    opened.clear()
    out, calls, _ = run("whatsapp pe Rahul ko message bhejo: kal aa raha",
                        confirm=lambda q: False)
    check("confirm mana = kuch nahi khula/bheja",
          opened == [] and any("cancel" in t for t in out) and calls == 0)
    out, calls, _ = run("telegram pe @mexopro ko message bhejo: hello sir")
    check("confirm haan = web khula + draft clipboard + API 0",
          opened and "telegram" in opened[-1]
          and clipboard["text"] == "hello sir" and calls == 0)

    # --- Zip/video/pdf/docx read (asal temp files) ---
    zpath = td / "test.zip"
    with zipfile.ZipFile(zpath, "w") as zf:
        zf.writestr("notes.txt", "Mexo ka secret note: kal exam hai")
        zf.writestr("code/main.py", "print('hello')")
    out, calls, _ = run(f"zip padho {zpath}")
    joined = "\n".join(out)
    check("zip list + text padha + API 0",
          "notes.txt" in joined and "kal exam" in joined and calls == 0)
    pc.load_api_key = lambda: "mock-key"
    before = api_calls["n"]
    answer = pc.analyze_path(str(zpath), "summary batao")
    check("zip summary key ho to API 1", api_calls["n"] - before == 1)
    pc.load_api_key = lambda: ""
    vpath = td / "clip.mp4"
    vpath.write_bytes(b"\x00" * 2048)
    info = pc.video_info_text(vpath)
    check("video info size + saaf limit", "clip.mp4" in info and "KB" in info)
    dpath = td / "doc.docx"
    with zipfile.ZipFile(dpath, "w") as zf:
        zf.writestr("word/document.xml",
                    '<?xml version="1.0"?><w:document '
                    'xmlns:w="http://schemas.openxmlformats.org/'
                    'wordprocessingml/2006/main"><w:body><w:p><w:r>'
                    "<w:t>Mexo docx text</w:t></w:r></w:p></w:body>"
                    "</w:document>")
    out, calls, _ = run(f"file padho {dpath}")
    check("docx text padha + API 0",
          any("Mexo docx text" in t for t in out) and calls == 0)
    ppath = td / "doc.pdf"
    ppath.write_bytes(b"%PDF-1.4 fake")
    text, error = pc.extract_pdf_text(ppath)
    check("pdf library na ho/kharab ho to saaf message", bool(error))

    # --- Schedule post parse/save/load/cancel ---
    now = datetime(2026, 12, 13, 20, 0)
    post = pc.parse_schedule_post(
        "youtube pe kal subah 7 baje post schedule karo: mera caption", now=now)
    check("schedule parse kal 7 baje",
          post["platform"] == "youtube" and post["when"] == "2026-12-14 07:00"
          and post["caption"] == "mera caption")
    post2 = pc.parse_schedule_post(
        "telegram pe aaj shaam 6 baje post schedule karo: hello", now=now)
    check("schedule parse shaam 6 = 18:00",
          post2["when"] == "2026-12-13 18:00")
    future = (datetime.now() + timedelta(days=1)).strftime("%Y-%m-%d %H:%M")
    msg = pc.add_scheduled_post(
        {"platform": "youtube", "when": future, "caption": "test caption",
         "status": "pending", "created": future}, base=td)
    check("schedule save + limit saaf",
          "schedule kar diya" in msg
          and len(pc.load_scheduled_posts(td)) == 1)
    out, calls, _ = run("schedule list")
    check("schedule list handle + API 0",
          any("test caption" in t for t in out) and calls == 0)
    out, calls, _ = run("schedule cancel 1")
    check("schedule cancel + API 0",
          pc.load_scheduled_posts(td) == [] and calls == 0)
    out, calls, _ = run("post kaise hoga")
    check("post kaise step-by-step + API 0",
          any("BotFather" in t for t in out) and calls == 0)
    # Telegram bot post mock opener se
    pc.load_config = lambda: {"telegram_bot": {"bot_token": "TESTTOKEN",
                                               "channel_id": "@chan"}}
    captured = {}

    class FakeResp:
        def read(self):
            return json.dumps({"ok": True}).encode()
        def __enter__(self):
            return self
        def __exit__(self, *a):
            return False

    def fake_open(req, timeout=0):
        captured["url"] = req.full_url
        captured["body"] = json.loads(req.data.decode())
        return FakeResp()

    result = pc.telegram_bot_post("channel caption", opener=fake_open)
    check("telegram bot post asal API shape",
          "post ho gaya" in result
          and captured["body"] == {"chat_id": "@chan",
                                   "text": "channel caption"}
          and "TESTTOKEN" not in result)
    pc.load_config = lambda: {}
    check("bot set na ho to saaf message",
          "set nahi hai" in pc.telegram_bot_post("x"))
    # Fire: youtube page + clipboard
    opened.clear()
    fired = pc.fire_scheduled_post(
        {"platform": "youtube", "caption": "fire caption"})
    check("fire post page khula + caption clipboard",
          opened and "youtube" in opened[-1]
          and clipboard["text"] == "fire caption")

    # --- Screen kami prompt (vision mock) ---
    prompts = []
    pc.ask_gemini = lambda prompt, **k: prompts.append(prompt) or "screen jawab"
    pc.capture_screen_b64 = lambda max_width=1280: ("ZmFrZQ==", "")
    answer = pc.describe_screen("screen me kya kami hai")
    check("describe_screen kami+sudhaar prompt",
          "Kami" in prompts[0] and "Sudhaar" in prompts[0])

    # --- HUD source checks (tkinter headless nahi chal sakta) ---
    hud_src = (ROOT / "pc" / "jarvis_pc.py").read_text(encoding="utf-8")
    check("HUD tagline hai", "There are no strings on me" in hud_src)
    check("HUD SYSTEM ON/OFF button hai",
          "SYSTEM ON" in hud_src and "toggle_system" in hud_src)
    check("HUD robotic face + telemetry hai",
          "mouth grille" in hud_src and "STATUS / TELEMETRY" in hud_src)
    readme = (ROOT / "pc" / "README.md").read_text(encoding="utf-8")
    check("README call limit saaf hai",
          "Call feature PC par nahi hota" in readme)

print(f"\nPC V6 TESTS: {pass_n} pass, {fail_n} fail")
sys.exit(1 if fail_n else 0)
