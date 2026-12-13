#!/usr/bin/env python3
"""
Mexo JARVIS for PC (Windows first, Linux/macOS par bhi basic commands chalte hain).

- Text mode hamesha chalta hai:  python jarvis_pc.py
- HUD mode (dark window):        python jarvis_pc.py --hud
  (tkinter Python ke saath aata hai; na mile to text mode khul jayega)
- Voice mode (optional):        python jarvis_pc.py --voice
  (pip install SpeechRecognition PyAudio pyttsx3 chahiye; na ho to text mode)

v2.1: Fast communication (halki request, keep-alive connection, streaming
  clause-by-clause bolna, latency print) + Ultron-style gehri voice preset
  (config.json me "voice_preset": "ultron"/"jarvis"/"normal",
  "fast_mode": true/false). Exact film awaaz nahi, usi feel ki gehri awaaz.
v2 features:
- Memory: "yaad rakho <baat>" / "kya yaad hai" / "yaad bhool jao <...>" /
  "saari yaad mita do" — isi folder ki memory.json me local save hoti hai,
  aur Gemini sawaal ke saath context me jati hai.
- Screen vision: "screen dekho" / "screen par kya hai" — screenshot Gemini ko
  jata hai (pip install pillow chahiye). Password/OTP screen par ho to mat bolo.
- Clipboard: "clipboard padho".  System info: "system info" / "battery"
  (puri jaankari ke liye pip install psutil, warna basic info).

Gemini API key code me kabhi mat likho. Do tareeke:
  1) Environment variable:  GEMINI_API_KEY
  2) Isi folder me config.json banao (config.example.json copy karke key dalo)

Sab free hai. Koi paid service nahi.
"""

import base64
import http.client
import io
import json
import math
import os
import platform
import queue
import re
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse
import urllib.request
import webbrowser
from datetime import datetime
from pathlib import Path

HERE = Path(__file__).resolve().parent
IS_WINDOWS = platform.system() == "Windows"

# Optional voice libraries — na mile to text mode, koi error nahi.
try:
    import speech_recognition as sr  # type: ignore
except Exception:
    sr = None

try:
    import pyttsx3  # type: ignore
except Exception:
    pyttsx3 = None

# Optional v2 libraries — na mile to woh feature saaf mana kar dega, baki chalega.
try:
    from PIL import Image, ImageGrab  # type: ignore  # screen vision
except Exception:
    Image = None
    ImageGrab = None

try:
    import psutil  # type: ignore  # puri system info
except Exception:
    psutil = None

_tts_engine = None
_output_hook = None  # HUD mode yahan apna chat-log function lagata hai


def set_output_hook(fn) -> None:
    """HUD jaisi UI ke liye: speak() ka text wahan bhi bhejo. None = band."""
    global _output_hook
    _output_hook = fn


def speak(text: str) -> None:
    """JARVIS ki awaaz (pyttsx3 ho tabhi). Text hamesha screen par bhi aata hai."""
    print(f"JARVIS: {text}")
    if _output_hook is not None:
        try:
            _output_hook(text)
        except Exception:
            pass
    global _tts_engine
    if pyttsx3 is None:
        return
    try:
        if _tts_engine is None:
            _tts_engine = pyttsx3.init()
            # Ultron-style preset: gehri feel ke liye rate thoda kam,
            # par fast communication ke liye bahut slow nahi.
            rate = {"ultron": 150, "jarvis": 165, "normal": 180}.get(
                voice_preset(), 150)
            _tts_engine.setProperty("rate", rate)
            for voice in _tts_engine.getProperty("voices"):
                name = (voice.name or "").lower()
                if "male" in name or "david" in name or "ravi" in name:
                    _tts_engine.setProperty("voice", voice.id)
                    break
        _tts_engine.say(text)
        _tts_engine.runAndWait()
    except Exception:
        pass


def load_api_key() -> str:
    key = os.environ.get("GEMINI_API_KEY", "").strip()
    if key:
        return key
    cfg = HERE / "config.json"
    if cfg.exists():
        try:
            data = json.loads(cfg.read_text(encoding="utf-8"))
            return str(data.get("gemini_api_key", "")).strip()
        except Exception:
            return ""
    return ""


def load_config() -> dict:
    cfg = HERE / "config.json"
    if cfg.exists():
        try:
            data = json.loads(cfg.read_text(encoding="utf-8"))
            return data if isinstance(data, dict) else {}
        except Exception:
            return {}
    return {}


def fast_mode() -> bool:
    return bool(load_config().get("fast_mode", True))


def voice_preset() -> str:
    preset = str(load_config().get("voice_preset", "ultron")).strip().lower()
    return preset if preset in ("ultron", "jarvis", "normal") else "ultron"


DEFAULT_MODEL = "gemini-3.8-flash"
MODEL_CACHE = HERE / ".jarvis_model.json"
API_BASE = "https://generativelanguage.googleapis.com/v1beta"


def _cached_model() -> str:
    try:
        return str(json.loads(MODEL_CACHE.read_text(encoding="utf-8"))
                   .get("model", "")).strip()
    except Exception:
        return ""


def _save_model(model: str) -> None:
    try:
        MODEL_CACHE.write_text(json.dumps({"model": model}), encoding="utf-8")
    except Exception:
        pass


def _version_of(name: str):
    nums = []
    for part in re.split(r"[^0-9.]+", name):
        if part and part[0].isdigit():
            nums = [int(x) for x in part.strip(".").split(".") if x.isdigit()]
            break
    return tuple(nums) or (0,)


def pick_flash_models(models, fast: bool = True) -> list:
    """Models list se generateContent wale flash model, naya version pehle.
    Fast mode me lite pehle (sabse tez), warna plain flash pehle."""
    out = []
    for m in models or []:
        name = str(m.get("name", ""))
        if name.startswith("models/"):
            name = name[len("models/"):]
        lower = name.lower()
        if "flash" not in lower:
            continue
        if any(x in lower for x in ("image", "tts", "audio", "live", "embedding")):
            continue
        if "generateContent" not in (m.get("supportedGenerationMethods") or []):
            continue
        if name not in out:
            out.append(name)

    def rank(name: str):
        lower = name.lower()
        variant = ((-2 if fast else 2) if "lite" in lower else 0) + \
                  (1 if ("preview" in lower or "exp" in lower) else 0)
        version = _version_of(name)
        padded = version + (0,) * (4 - len(version))
        return (tuple(-v for v in padded), variant)

    return sorted(out, key=rank)


def discover_flash_models(key: str) -> list:
    """Live models list fetch karke available flash models lao."""
    url = f"{API_BASE}/models?key={urllib.parse.quote(key)}&pageSize=100"
    req = urllib.request.Request(url, headers={"x-goog-api-key": key})
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    return pick_flash_models(data.get("models", []), fast_mode())


# ---------------- Memory (local memory.json) ----------------

MEMORY_FILE = HERE / "memory.json"


def load_memory() -> list:
    """Yaad rakhi baatein list me. File na ho/kharab ho to khaali list."""
    try:
        data = json.loads(MEMORY_FILE.read_text(encoding="utf-8"))
    except Exception:
        return []
    items = data.get("memories", []) if isinstance(data, dict) else data
    if not isinstance(items, list):
        return []
    return [str(x).strip() for x in items if str(x).strip()]


def save_memory(items: list) -> bool:
    try:
        MEMORY_FILE.write_text(
            json.dumps({"memories": items}, ensure_ascii=False, indent=2),
            encoding="utf-8")
        return True
    except Exception:
        return False


def remember(text: str) -> str:
    text = " ".join(str(text).split()).strip(" .")
    if not text:
        return "Kya yaad rakhun, Sir? Bolo: yaad rakho <baat>."
    items = load_memory()
    if any(x.lower() == text.lower() for x in items):
        return f'Ye pehle se yaad hai, Sir: "{text}"'
    items.append(text)
    if not save_memory(items):
        return "Yaad save nahi ho payi, Sir. Folder me likhne ki permission check karo."
    return f'Yaad rakh liya, Sir: "{text}" (kul {len(items)} baatein yaad hain)'


def recall_memory() -> str:
    items = load_memory()
    if not items:
        return ("Abhi kuch yaad nahi hai, Sir. "
                "Bolo: yaad rakho <baat>, main yaad rakh lunga.")
    lines = [f"Mujhe ye {len(items)} baatein yaad hain, Sir:"]
    lines += [f"{i}. {x}" for i, x in enumerate(items, 1)]
    return "\n".join(lines)


def forget_memory(query: str) -> str:
    query = " ".join(str(query).split()).strip(" .")
    if not query:
        return "Kya bhoolun, Sir? Bolo: yaad bhool jao <baat>."
    items = load_memory()
    kept = [x for x in items if query.lower() not in x.lower()]
    removed = [x for x in items if query.lower() in x.lower()]
    if not removed:
        return f'"{query}" se milti koi yaad nahi mili, Sir. "kya yaad hai" bol ke list dekho.'
    if not save_memory(kept):
        return "Yaad mitayi nahi ja saki, Sir. Folder permission check karo."
    return (f"Bhool gaya, Sir: " + "; ".join(f'"{x}"' for x in removed)
            + f" (ab {len(kept)} baatein yaad hain)")


def clear_memory() -> str:
    count = len(load_memory())
    if not save_memory([]):
        return "Yaad mitayi nahi ja saki, Sir. Folder permission check karo."
    return f"Saari yaad mita di, Sir ({count} baatein gayi). Ab kuch yaad nahi hai."


def _memory_context() -> str:
    """Gemini ke liye yaadon ka chhota context (aakhri 50, ~4000 chars tak)."""
    items = load_memory()[-50:]
    if not items:
        return ""
    text = "\n".join(f"- {x}" for x in items)
    return ("\nUser ke baare me yaad rakhi baatein (sirf relevant ho tabhi use karo, "
            "bina poochhe mat dohrao):\n" + text[:4000])


def _gemini_body(question: str, system: str,
                 image_b64: str = "", image_mime: str = "image/jpeg",
                 fast: bool = True, with_thinking: bool = True) -> bytes:
    parts = [{"text": question}]
    if image_b64:
        parts.append({"inlineData": {"mimeType": image_mime, "data": image_b64}})
    gen = {"maxOutputTokens": 220 if fast else 700, "temperature": 0.6}
    if fast and with_thinking:
        gen["thinkingConfig"] = {"thinkingBudget": 0}  # seedha jawab, soch minimum
    return json.dumps({
        "systemInstruction": {"parts": [{"text": system}]},
        "contents": [{"role": "user", "parts": parts}],
        "generationConfig": gen,
    }).encode("utf-8")


# --- Keep-alive connection: har sawaal par naya TLS handshake nahi ---
_conn = None
_conn_lock = threading.Lock()
_answer_cache: dict = {}


def _connection():
    global _conn
    if _conn is None:
        _conn = http.client.HTTPSConnection(
            "generativelanguage.googleapis.com", timeout=45)
    return _conn


def _reset_connection():
    global _conn
    try:
        if _conn is not None:
            _conn.close()
    except Exception:
        pass
    _conn = None


def _post(path: str, body: bytes, key: str):
    """Persistent connection par POST. (status, response) — response ko
    caller pura padhega taaki connection reuse ho. Ek baar reconnect retry."""
    headers = {"Content-Type": "application/json", "x-goog-api-key": key,
               "Connection": "keep-alive"}
    with _conn_lock:
        for attempt in (1, 2):
            try:
                conn = _connection()
                conn.request("POST", path, body=body, headers=headers)
                return conn.getresponse()
            except Exception:
                _reset_connection()
                if attempt == 2:
                    raise


def warm_up() -> None:
    """Start par connection garam karo, pehla sawaal slow na ho."""
    key = load_api_key()
    if not key:
        return
    def _warm():
        try:
            with _conn_lock:
                conn = _connection()
                conn.request("GET", "/v1beta/models?pageSize=1",
                             headers={"x-goog-api-key": key,
                                      "Connection": "keep-alive"})
                resp = conn.getresponse()
                resp.read()
        except Exception:
            _reset_connection()
    threading.Thread(target=_warm, daemon=True).start()


def _clause_cut(buf: str) -> int:
    """Pehla complete sentence/clause kahan khatam hota hai (-1 = abhi nahi)."""
    for i in range(len(buf) - 1):
        c, nxt = buf[i], buf[i + 1]
        if nxt not in " \n\t":
            continue
        if c in ".!?\u0964":
            if c == "." and i > 0 and buf[i - 1].isdigit() and nxt.isdigit():
                continue
            return i + 1
        if c in ",;:" and i >= 20:
            return i + 1
    if len(buf) > 110:
        sp = buf.rfind(" ", 40, 110)
        if sp > 40:
            return sp
    return -1


def ask_gemini(question: str, image_b64: str = "",
               image_mime: str = "image/jpeg", on_clause=None) -> str:
    """on_clause mile to streaming: har clause aate hi callback (bolne ke
    liye), aur return me pura jawab. Warna normal ek-jawab mode."""
    key = load_api_key()
    if not key:
        return ("Is sawaal ke liye Gemini key chahiye, Sir. config.example.json ko "
                "config.json naam se copy karke usme apni free Gemini API key dalo, "
                "ya GEMINI_API_KEY environment variable set karo. "
                "Key free milti hai: aistudio.google.com/apikey")
    fast = fast_mode()
    mem_ctx = _memory_context()
    cache_key = None
    if not image_b64:
        cache_key = question.strip().lower() + "|" + str(hash(mem_ctx))
        if cache_key in _answer_cache:
            print("[cache, turant]")
            return _answer_cache[cache_key]
    system = ("You are JARVIS. Reply in 1-3 short lines, bolne layak. "
              "Hinglish sawaal par simple Hinglish, English par English. "
              "Detail sirf jab manga jaye. Galat andaza mat lagao." + mem_ctx)
    start = time.time()
    first_at = [0.0]

    def _extract(data) -> str:
        parts = (data.get("candidates", [{}])[0]
                 .get("content", {}).get("parts", []))
        return "".join(x.get("text", "") for x in parts)

    def call_once(model: str, with_thinking: bool):
        body = _gemini_body(question, system, image_b64, image_mime,
                            fast, with_thinking)
        if on_clause is not None and not image_b64:
            resp = _post(f"/v1beta/models/{model}:streamGenerateContent?alt=sse",
                         body, key)
            if resp.status != 200:
                resp.read()
                return "", resp.status
            full, pending = "", ""
            while True:
                line = resp.readline().decode("utf-8", "replace").strip()
                if not line:
                    if resp.isclosed():
                        break
                    continue
                if not line.startswith("data:"):
                    continue
                payload = line[5:].strip()
                if not payload or payload == "[DONE]":
                    continue
                try:
                    delta = _extract(json.loads(payload))
                except Exception:
                    continue
                if not delta:
                    continue
                full += delta
                pending += delta
                while True:
                    cut = _clause_cut(pending)
                    if cut < 0:
                        break
                    clause, pending = pending[:cut].strip(), pending[cut:]
                    if clause:
                        if not first_at[0]:
                            first_at[0] = time.time() - start
                        on_clause(clause)
            if pending.strip():
                if not first_at[0]:
                    first_at[0] = time.time() - start
                on_clause(pending.strip())
            return full.strip(), 200
        resp = _post(f"/v1beta/models/{model}:generateContent", body, key)
        raw = resp.read()
        if resp.status != 200:
            return "", resp.status
        return _extract(json.loads(raw.decode("utf-8"))).strip(), 200

    def call(model: str):
        """(text, http_code) — text mile to jawab, warna code se faisla."""
        try:
            text, code = call_once(model, True)
            if code == 400 and fast and not first_at[0]:
                # Kuch model thinkingBudget 0 nahi mante: bina uske retry.
                text, code = call_once(model, False)
            return text, code
        except Exception:
            return "", 0

    def finish(text: str) -> str:
        secs = first_at[0] or (time.time() - start)
        print(f"[pehla jawab {secs:.1f}s]")
        if cache_key and text:
            if len(_answer_cache) >= 20:
                _answer_cache.pop(next(iter(_answer_cache)))
            _answer_cache[cache_key] = text
        return text

    def friendly(code: int) -> str:
        if code in (400, 403):
            return "API key galat hai ya band hai, Sir. config.json me sahi key dalo."
        if code == 429:
            return "Free limit khatam ho gayi hai, Sir. Thodi der baad try karo."
        if code >= 500:
            return "Gemini server abhi busy hai, Sir. Thodi der baad try karo."
        if code == 0:
            return "Network dikkat hai, Sir. Internet check karke dobara try karo."
        return f"Gemini se jawab nahi aaya, Sir (error {code}). Dobara try karo."

    # Pehle cached/default model; 404 aaye (model band ho gaya) to live list
    # se sahi flash model khud dhundh ke retry — aage bhi app nahi rukega.
    first = _cached_model() or DEFAULT_MODEL
    text, code = call(first)
    if text:
        _save_model(first)
        return finish(text)
    if code != 404:
        if code == 200:
            return "Gemini se khaali jawab aaya, Sir. Dobara poochho."
        return friendly(code)
    try:
        candidates = discover_flash_models(key)
    except urllib.error.HTTPError as e:
        return friendly(e.code)
    except Exception:
        return friendly(0)
    for model in candidates:
        if model == first:
            continue
        text, code = call(model)
        if text:
            _save_model(model)
            return finish(text)
        if code != 404:
            if code == 200:
                return "Gemini se khaali jawab aaya, Sir. Dobara poochho."
            return friendly(code)
    return ("Gemini ka koi model abhi available nahi hai, Sir. "
            "Thodi der baad dobara try karo.")


# ---------------- PC actions ----------------

KNOWN_APPS = {
    "notepad": "notepad",
    "calculator": "calc",
    "calc": "calc",
    "paint": "mspaint",
    "chrome": "chrome",
    "google chrome": "chrome",
    "edge": "msedge",
    "microsoft edge": "msedge",
    "firefox": "firefox",
    "explorer": "explorer",
    "file explorer": "explorer",
    "cmd": "cmd",
    "command prompt": "cmd",
    "powershell": "powershell",
    "word": "winword",
    "excel": "excel",
    "powerpoint": "powerpnt",
    "vs code": "code",
    "vscode": "code",
    "spotify": "spotify",
    "vlc": "vlc",
    "telegram": "telegram",
    "whatsapp": "whatsapp",
}

KNOWN_SITES = {
    "youtube": "https://www.youtube.com",
    "google": "https://www.google.com",
    "gmail": "https://mail.google.com",
    "instagram": "https://www.instagram.com",
    "facebook": "https://www.facebook.com",
    "github": "https://github.com",
    "chatgpt": "https://chatgpt.com",
    "whatsapp web": "https://web.whatsapp.com",
}

FOLDERS = {
    "downloads": Path.home() / "Downloads",
    "download": Path.home() / "Downloads",
    "documents": Path.home() / "Documents",
    "document": Path.home() / "Documents",
    "desktop": Path.home() / "Desktop",
    "pictures": Path.home() / "Pictures",
    "photos": Path.home() / "Pictures",
    "music": Path.home() / "Music",
    "videos": Path.home() / "Videos",
    "home": Path.home(),
}


def open_path(path: Path) -> bool:
    try:
        if IS_WINDOWS:
            os.startfile(str(path))  # noqa: S606 - user ke apne PC par, uske kehne par
        elif platform.system() == "Darwin":
            subprocess.Popen(["open", str(path)])
        else:
            subprocess.Popen(["xdg-open", str(path)])
        return True
    except Exception:
        return False


def open_app(name: str) -> bool:
    name = name.strip().lower()
    if name in KNOWN_SITES:
        webbrowser.open(KNOWN_SITES[name])
        return True
    if name in FOLDERS and FOLDERS[name].exists():
        return open_path(FOLDERS[name])
    exe = KNOWN_APPS.get(name, name)
    try:
        if IS_WINDOWS:
            # start command app ko PATH / App Paths se dhundh leta hai
            subprocess.Popen(f'start "" "{exe}"', shell=True)
        else:
            found = shutil.which(exe)
            if not found:
                return False
            subprocess.Popen([found])
        return True
    except Exception:
        return False


def power_action(action: str, confirm) -> str:
    """Shutdown/restart/sleep/lock — sirf confirmation ke baad."""
    labels = {"shutdown": "PC band (shutdown)", "restart": "PC restart",
              "sleep": "PC sleep", "lock": "PC lock"}
    if not confirm(f"Kya main {labels[action]} kar dun, Sir? (haan/yes likho)"):
        return "Theek hai Sir, cancel kar diya. Kuch nahi hua."
    try:
        if IS_WINDOWS:
            cmds = {
                "shutdown": ["shutdown", "/s", "/t", "5"],
                "restart": ["shutdown", "/r", "/t", "5"],
                "sleep": ["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"],
                "lock": ["rundll32.exe", "user32.dll,LockWorkStation"],
            }
            subprocess.Popen(cmds[action])
        elif platform.system() == "Darwin":
            cmds = {
                "shutdown": ["osascript", "-e", 'tell app "System Events" to shut down'],
                "restart": ["osascript", "-e", 'tell app "System Events" to restart'],
                "sleep": ["pmset", "sleepnow"],
                "lock": ["pmset", "displaysleepnow"],
            }
            subprocess.Popen(cmds[action])
        else:
            cmds = {
                "shutdown": ["systemctl", "poweroff"],
                "restart": ["systemctl", "reboot"],
                "sleep": ["systemctl", "suspend"],
                "lock": ["loginctl", "lock-session"],
            }
            subprocess.Popen(cmds[action])
        return f"{labels[action]} kar raha hoon, Sir."
    except Exception as e:
        return f"Ye nahi ho paya, Sir: {e}"


# ---------------- Clipboard ----------------

def read_clipboard():
    """(text, error) — platform ke hisaab se clipboard padho."""
    system = platform.system()
    if IS_WINDOWS:
        cmd = ["powershell", "-NoProfile", "-Command", "Get-Clipboard"]
    elif system == "Darwin":
        cmd = ["pbpaste"]
    elif shutil.which("xclip"):
        cmd = ["xclip", "-selection", "clipboard", "-o"]
    elif shutil.which("wl-paste"):
        cmd = ["wl-paste"]
    elif shutil.which("xsel"):
        cmd = ["xsel", "--clipboard", "--output"]
    else:
        return "", ("Clipboard padhne ka tool nahi mila, Sir. Linux par "
                    "'sudo apt install xclip' (ya Wayland par wl-clipboard) "
                    "install karo, phir dobara bolo.")
    try:
        done = subprocess.run(cmd, capture_output=True, text=True,
                              encoding="utf-8", errors="replace", timeout=10)
    except FileNotFoundError:
        return "", f"Clipboard tool ({cmd[0]}) nahi mila, Sir."
    except Exception as e:
        return "", f"Clipboard nahi padh paya, Sir: {e}"
    if done.returncode != 0:
        return "", "Clipboard nahi padh paya, Sir. Kuch copy karke dobara bolo."
    return done.stdout or "", ""


def clipboard_reply() -> str:
    text, error = read_clipboard()
    if error:
        return error
    text = text.strip()
    if not text:
        return "Clipboard khaali hai, Sir. Pehle kuch copy karo, phir bolo."
    if len(text) > 500:
        return (f"Clipboard me ye hai, Sir (kul {len(text)} characters, "
                f"pehle 500 suna raha hoon):\n{text[:500]}...")
    return f"Clipboard me ye hai, Sir:\n{text}"


# ---------------- System info ----------------

def _gb(num_bytes) -> str:
    return f"{num_bytes / (1024 ** 3):.1f} GB"


def system_info() -> str:
    lines = [f"System: {platform.system()} {platform.release()} "
             f"({platform.machine()}), processor: "
             f"{platform.processor() or 'pata nahi'}"]
    try:
        disk = shutil.disk_usage(Path.home())
        lines.append(f"Disk: {_gb(disk.free)} khaali / {_gb(disk.total)} kul")
    except Exception:
        pass
    if psutil is None:
        cores = os.cpu_count()
        if cores:
            lines.append(f"CPU cores: {cores}")
        lines.append("Live CPU/RAM/battery ke liye ek baar "
                     "'pip install psutil' chalao, Sir. "
                     "Bina uske ye basic jaankari hai.")
        return "\n".join(lines)
    try:
        lines.append(f"CPU: {psutil.cpu_percent(interval=0.5):.0f}% busy "
                     f"({psutil.cpu_count()} cores)")
        mem = psutil.virtual_memory()
        lines.append(f"RAM: {_gb(mem.used)} / {_gb(mem.total)} "
                     f"({mem.percent:.0f}% use ho rahi hai)")
        battery = None
        try:
            battery = psutil.sensors_battery()
        except Exception:
            battery = None
        if battery is not None:
            plug = "charger laga hai" if battery.power_plugged else "charger nahi laga"
            lines.append(f"Battery: {battery.percent:.0f}% ({plug})")
        else:
            lines.append("Battery: jaankari nahi mili (desktop ho sakta hai)")
        uptime_h = (time.time() - psutil.boot_time()) / 3600
        lines.append(f"PC chale hue: {uptime_h:.1f} ghante")
    except Exception as e:
        lines.append(f"Kuch jaankari nahi mili, Sir: {e}")
    return "\n".join(lines)


# ---------------- Screen vision ----------------

def capture_screen_b64(max_width: int = 1280):
    """(base64_jpeg, error) — screenshot chhota karke bhejne layak banao."""
    if ImageGrab is None or Image is None:
        return "", ("Screen dekhne ke liye Pillow chahiye, Sir. Ek baar "
                    "'pip install pillow' chalao, phir 'screen dekho' bolo.")
    try:
        img = ImageGrab.grab()
        if img.width > max_width:
            height = max(1, int(img.height * max_width / img.width))
            resample = getattr(Image, "LANCZOS", None)
            img = img.resize((max_width, height), resample) \
                if resample is not None else img.resize((max_width, height))
        if getattr(img, "mode", "RGB") != "RGB":
            img = img.convert("RGB")
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=80)
        return base64.b64encode(buf.getvalue()).decode("ascii"), ""
    except Exception as e:
        return "", f"Screenshot nahi le paya, Sir: {e}"


def describe_screen(user_words: str = "") -> str:
    image_b64, error = capture_screen_b64()
    if error:
        return error
    prompt = ("Ye mere PC ki screen ka screenshot hai. Simple Hinglish me batao: "
              "screen par kya khula hai, main cheezein/text kya hain, aur koi "
              "error ya dhyaan dene wali baat ho to woh bhi. Short rakho.")
    words = " ".join(str(user_words).split()).strip()
    if words:
        prompt += f'\nMaine kaha tha: "{words}" — is hisaab se jawab do.'
    return ask_gemini(prompt, image_b64=image_b64, image_mime="image/jpeg")


# ---------------- Command engine ----------------

def clean_query(cmd: str, site: str) -> str:
    q = cmd.lower().replace(site, " ")
    q = re.sub(r"\b(pe|par|me|search|karo|kar|do|dhundho|dhundo|chalao|lagao|jarvis|please)\b",
               " ", q)
    return re.sub(r"\s+", " ", q).strip()


def handle(cmd: str, confirm) -> bool:
    """Command chalao. False return = band karo (exit)."""
    raw = cmd.strip()
    if not raw:
        return True
    s = " " + re.sub(r"[?.!,]", " ", raw.lower()).strip() + " "
    if s.startswith(" jarvis ") and len(s.strip()) > 6:
        s = " " + s.strip()[6:].strip() + " "

    # v2 commands pehle — taaki "yaad rakho pc band karna hai" jaisi baat
    # galti se power/exit command na ban jaye.
    low = s.strip()
    raw_cmd = re.sub(r"^jarvis[\s,]+", "", raw.strip(), flags=re.I)
    if any(w in low for w in ("saari yaad mita", "saari memory mita",
                               "saari yaad saaf", "memory clear",
                               "yaad mita do", "sab bhool jao")):
        if confirm("Saari yaad mita dun, Sir? Ye wapas nahi aayegi. (haan/yes likho)"):
            speak(clear_memory())
        else:
            speak("Theek hai Sir, yaad barkarar hai. Kuch nahi mitaya.")
        return True
    m = re.match(r"(?:yaad bhool jao|bhool jao|forget)\s+(.+)$", raw_cmd, re.I)
    if m or low in ("yaad bhool jao", "bhool jao"):
        speak(forget_memory(m.group(1) if m else ""))
        return True
    m = re.match(r"(?:yaad rakho|yaad rakhna|remember)\b\s*[:,-]?\s*(.*)$",
                 raw_cmd, re.I)
    if m:
        speak(remember(m.group(1)))
        return True
    if any(w in low for w in ("kya yaad hai", "yaad hai kya", "meri yaadein",
                               "memory dikhao", "memory batao", "kya kya yaad")):
        speak(recall_memory())
        return True
    if any(w in low for w in ("screen dekho", "screen par kya", "screen pe kya",
                               "screen batao", "meri screen", "screenshot dekho",
                               "screenshot lo", "screen check")):
        speak("Screen dekh raha hoon, Sir...")
        speak(describe_screen(raw))
        return True
    if any(w in low for w in ("clipboard", "copy kiya hua")):
        speak(clipboard_reply())
        return True
    if low == "battery" or any(w in low for w in ("system info", "system information", "system status",
                               "cpu ram", "cpu usage", "ram kitni", "battery kitni",
                               "battery status", "battery check", "battery batao",
                               "pc ki halat", "pc status")):
        speak(system_info())
        return True

    if any(w in s for w in (" exit ", " band ho jao", " bye ", " quit ", " ruk jao")):
        speak("Theek hai Sir, main band ho raha hoon. Phir milenge.")
        return False

    if any(w in s for w in (" madad ", " help ", " kya kar sakte")):
        speak("Main ye kar sakta hoon, Sir: app ya website kholna (\"Chrome kholo\"), "
              "Google/YouTube search, file ya folder kholna (\"Downloads kholo\"), "
              "time/date batana, baatein yaad rakhna (\"yaad rakho ...\", "
              "\"kya yaad hai\"), screen dekhna (\"screen dekho\"), "
              "clipboard padhna (\"clipboard padho\"), system info / battery, "
              "PC lock/sleep/restart/shutdown (pehle poochh kar), "
              "aur Gemini key ho to koi bhi sawaal ka jawab.")
        return True

    if s.strip() in ("jarvis", "hello", "hi", "hi jarvis", "hey jarvis", "namaste"):
        speak("Hello Sir. Boliye, kya karna hai?")
        return True

    # Power (confirmation ke bina kabhi nahi)
    if any(w in s for w in ("shutdown", "pc band", "computer band", "laptop band")):
        speak(power_action("shutdown", confirm))
        return True
    if "restart" in s:
        speak(power_action("restart", confirm))
        return True
    if any(w in s for w in ("sleep", "so jao pc", "pc sula")):
        speak(power_action("sleep", confirm))
        return True
    if "lock" in s:
        speak(power_action("lock", confirm))
        return True

    # Time / date
    if any(w in s for w in (" time ", "samay", "kitne baje", "baj rahe")):
        speak("Sir, abhi " + datetime.now().strftime("%I:%M %p") + " baje hain.")
        return True
    if any(w in s for w in (" date ", "tareekh", "tarikh", "aaj ka din", "din kya")):
        speak("Aaj " + datetime.now().strftime("%A, %d %B %Y") + " hai, Sir.")
        return True

    # YouTube / Google search
    if "youtube" in s and any(w in s for w in ("search", "dhundho", "chalao", "lagao", "pe ", "par ")):
        q = clean_query(raw, "youtube")
        if q and q != "kholo":
            webbrowser.open("https://www.youtube.com/results?search_query="
                            + urllib.parse.quote(q))
            speak(f'YouTube par "{q}" search kar diya, Sir.')
            return True
    if any(w in s for w in ("google pe", "google par", "google me",
                             "search karo", "search kar do", "dhundho")):
        q = clean_query(raw, "google") or raw
        webbrowser.open("https://www.google.com/search?q=" + urllib.parse.quote(q))
        speak(f'Google par "{q}" search kar diya, Sir.')
        return True

    # File / folder path kholo: "C:\Users\... kholo" ya folder naam
    path_match = re.search(r"([a-zA-Z]:\\[^\"]+|/[^\"]+)", raw)
    if path_match and any(w in s for w in ("kholo", "open")):
        p = Path(path_match.group(1).strip().rstrip(" kholoopen"))
        if p.exists():
            speak(f"{p.name} khol diya, Sir." if open_path(p) else "Ye nahi khula, Sir.")
        else:
            speak(f"Ye path nahi mila, Sir: {p}")
        return True

    # App / website / folder kholo
    m = re.match(r"\s*(.+?)\s+(kholo|khol do|open karo|open kar do|chalao|chala do|start karo)\s*$",
                 s.strip())
    if not m and s.strip().startswith("open "):
        name = s.strip()[5:].strip()
        if open_app(name):
            speak(f"{name.title()} khol diya, Sir.")
        else:
            speak(f'"{name}" naam ka app ya site nahi mili, Sir.')
        return True
    if m:
        name = re.sub(r"\b(jarvis|please|app)\b", "", m.group(1)).strip()
        if name and open_app(name):
            speak(f"{name.title()} khol diya, Sir.")
            return True
        if name:
            speak(f'"{name}" naam ka app ya site nahi mili, Sir. '
                  "Naam check karke dobara bolo.")
            return True

    # General sawaal -> Gemini (streaming: clause aate hi bolo)
    spoken = []
    def _clause(text):
        spoken.append(text)
        speak(text)
    answer = ask_gemini(raw, on_clause=_clause)
    if not spoken:
        speak(answer)
    return True


def text_confirm(question: str) -> bool:
    try:
        ans = input(f"JARVIS: {question} ").strip().lower()
    except EOFError:
        return False
    return ans in ("haan", "han", "ha", "yes", "y", "ok", "kar do", "karo")


def run_text_mode() -> None:
    warm_up()
    speak("JARVIS ready hai, Sir. Command likho, band karne ke liye 'exit' likho.")
    while True:
        try:
            cmd = input("You: ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        if not handle(cmd, text_confirm):
            break


def run_voice_mode() -> None:
    if sr is None:
        speak("Voice ke liye SpeechRecognition install nahi hai, Sir. "
              "pip install SpeechRecognition PyAudio pyttsx3 chalao. "
              "Tab tak text mode chala raha hoon.")
        run_text_mode()
        return
    recognizer = sr.Recognizer()
    mic = sr.Microphone()
    speak("JARVIS voice mode ready hai, Sir. Enter dabao, phir bolo.")
    while True:
        try:
            input("Enter dabao aur bolo (band karne ke liye Ctrl+C)... ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        try:
            with mic as source:
                recognizer.adjust_for_ambient_noise(source, duration=0.5)
                print("Sun raha hoon...")
                audio = recognizer.listen(source, timeout=8, phrase_time_limit=15)
            cmd = recognizer.recognize_google(audio, language="hi-IN")
            print(f"You: {cmd}")
        except Exception:
            speak("Samajh nahi aaya, Sir. Dobara bolo.")
            continue
        if not handle(cmd, text_confirm):
            break


def run_hud_mode() -> None:
    """Dark HUD window: animated ring + chat log + input. Wahi handle() engine.

    Command alag thread me chalta hai taaki ring ghumta rahe; output aur
    confirmation dialog queue se main (tkinter) thread par aate hain.
    tkinter/display na mile to text mode fallback.
    """
    try:
        import tkinter as tk
        from tkinter import messagebox
        root = tk.Tk()
    except Exception:
        speak("HUD window nahi khuli, Sir (tkinter/display nahi mila). "
              "Text mode chala raha hoon.")
        run_text_mode()
        return

    BG, PANEL, CYAN, BLUE, TEXT, MUTED = \
        "#050a12", "#0a1626", "#22d3ee", "#2563eb", "#e2e8f0", "#94a3b8"
    root.title("Mexo JARVIS")
    root.geometry("720x660")
    root.minsize(520, 520)
    root.configure(bg=BG)

    tk.Label(root, text="J A R V I S", bg=BG, fg=CYAN,
             font=("Segoe UI", 20, "bold")).pack(pady=(14, 0))
    status = tk.Label(root, text="Ready, Sir", bg=BG, fg=MUTED,
                      font=("Segoe UI", 11))
    status.pack()

    canvas = tk.Canvas(root, width=240, height=240, bg=BG,
                       highlightthickness=0)
    canvas.pack(pady=6)

    log = tk.Text(root, bg=PANEL, fg=TEXT, wrap="word", height=10,
                  font=("Segoe UI", 11), relief="flat", padx=10, pady=8,
                  state="disabled")
    log.tag_configure("you", foreground=CYAN)
    log.tag_configure("jarvis", foreground=TEXT)
    log.pack(fill="both", expand=True, padx=16, pady=(4, 8))

    row = tk.Frame(root, bg=BG)
    row.pack(fill="x", padx=16, pady=(0, 6))
    entry = tk.Entry(row, bg=PANEL, fg=TEXT, insertbackground=CYAN,
                     font=("Segoe UI", 12), relief="flat")
    entry.pack(side="left", fill="x", expand=True, ipady=8, padx=(0, 8))
    send_btn = tk.Button(row, text="Send", bg=BLUE, fg="white",
                         activebackground=CYAN, relief="flat",
                         font=("Segoe UI", 12, "bold"), padx=18)
    send_btn.pack(side="right", ipady=6)
    tk.Label(root, bg=BG, fg=MUTED, font=("Segoe UI", 9),
             text='Try: "yaad rakho mera naam Mexo hai"  •  "screen dekho"  •  '
                  '"system info"  •  "chrome kholo"  •  "exit"'
             ).pack(pady=(0, 12))

    state = {"angle": 0.0, "busy": False}
    out_q: "queue.Queue" = queue.Queue()      # speak() ka text
    confirm_q: "queue.Queue" = queue.Queue()  # (sawaal, event, jawab-list)
    done_q: "queue.Queue" = queue.Queue()     # handle() ka True/False

    def append_log(who: str, text: str) -> None:
        log.configure(state="normal")
        log.insert("end", f"{who}: {text}\n", "you" if who == "You" else "jarvis")
        log.see("end")
        log.configure(state="disabled")

    def hud_confirm(question: str) -> bool:
        event = threading.Event()
        answer = [False]
        confirm_q.put((question, event, answer))
        event.wait(timeout=180)
        return bool(answer[0])

    def worker(cmd: str) -> None:
        try:
            keep = handle(cmd, hud_confirm)
        except Exception as e:  # HUD kabhi crash na ho
            speak(f"Kuch gadbad ho gayi, Sir: {e}")
            keep = True
        done_q.put(keep)

    def submit(_event=None) -> None:
        cmd = entry.get().strip()
        if not cmd:
            return
        if state["busy"]:
            status.configure(text="Pehle wala kaam chal raha hai, Sir...")
            return
        entry.delete(0, "end")
        append_log("You", cmd)
        state["busy"] = True
        status.configure(text="Soch raha hoon, Sir...", fg=CYAN)
        threading.Thread(target=worker, args=(cmd,), daemon=True).start()

    send_btn.configure(command=submit)
    entry.bind("<Return>", submit)
    entry.focus_set()

    def animate() -> None:
        state["angle"] = (state["angle"] + (6 if state["busy"] else 2)) % 360
        a = state["angle"]
        pulse = 6 * math.sin(time.time() * 2.2)
        c = 120  # canvas centre
        canvas.delete("ring")
        for radius, start, extent, width, colour in (
                (104 + pulse, a, 100, 5, CYAN),
                (104 + pulse, a + 180, 100, 5, BLUE),
                (84 - pulse, -a, 140, 3, BLUE),
                (84 - pulse, -a + 180, 140, 3, CYAN),
                (62, a * 1.6, 70, 3, CYAN),
                (62, a * 1.6 + 180, 70, 3, BLUE)):
            canvas.create_arc(c - radius, c - radius, c + radius, c + radius,
                              start=start, extent=extent, style="arc",
                              width=width, outline=colour, tags="ring")
        core = 26 + pulse / 2
        canvas.create_oval(c - core, c - core, c + core, c + core,
                           fill=PANEL, outline=CYAN, width=2, tags="ring")
        canvas.create_text(c, c, text="J", fill=CYAN, tags="ring",
                           font=("Segoe UI", 22, "bold"))
        root.after(50, animate)

    def poll() -> None:
        try:
            while True:
                append_log("JARVIS", out_q.get_nowait())
        except queue.Empty:
            pass
        try:
            while True:
                question, event, answer = confirm_q.get_nowait()
                answer[0] = messagebox.askyesno("JARVIS — confirmation",
                                                question, parent=root)
                event.set()
        except queue.Empty:
            pass
        try:
            keep = done_q.get_nowait()
            state["busy"] = False
            if keep:
                status.configure(text="Ready, Sir", fg=MUTED)
            else:
                status.configure(text="Band ho raha hoon, Sir...", fg=MUTED)
                root.after(900, root.destroy)
                return
        except queue.Empty:
            pass
        root.after(100, poll)

    set_output_hook(out_q.put)
    append_log("JARVIS", "HUD ready hai, Sir. Neeche command likho, "
                         "band karne ke liye 'exit' likho.")
    animate()
    poll()
    try:
        root.mainloop()
    finally:
        set_output_hook(None)


if __name__ == "__main__":
    if "--hud" in sys.argv:
        run_hud_mode()
    elif "--voice" in sys.argv:
        run_voice_mode()
    else:
        run_text_mode()
