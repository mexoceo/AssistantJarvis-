#!/usr/bin/env python3
"""
Mexo JARVIS for PC (Windows first, Linux/macOS par bhi basic commands chalte hain).

- Text mode hamesha chalta hai:  python jarvis_pc.py
- HUD mode (dark window):        python jarvis_pc.py --hud
  (tkinter Python ke saath aata hai; na mile to text mode khul jayega)
- Voice mode (optional):        python jarvis_pc.py --voice
  (pip install SpeechRecognition PyAudio pyttsx3 chahiye; na ho to text mode)

v3 PC: Ultron-inspired original graphite/crimson HUD (SYSTEMS gauges,
  NETWORK sparkline, STATUS, TASKS/ROUTINES, reactor/face, BRIEFING,
  COMMUNICATIONS), briefing, deep research with Google Search grounding,
  background tasks, routines/reminders, file/folder attach analysis,
  clipboard summarize/translate/correct, weather/news/price, code helper
  (save only after confirmation), OpenAI-compatible provider, safe custom
  commands, optional PIN-protected LAN dashboard, push-to-talk/wake-word,
  optional webcam vision, accent/style toggles, emotion-aware replies,
  optional Higgs TTS 3.1 provider. Sophon/Gemini Live are honest
  settings/status entries only in this build (see README) — not faked.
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

Default Gemini/local features free-tier par chalte hain. Optional Higgs
TTS paid hai ($10 trial credit ke baad charges); default band hai.
"""

import base64
import hashlib
import hmac
import http.client
import io
import json
import math
import os
import platform
import mimetypes
import queue
import re
import shutil
import secrets
import socket
import subprocess
import sys
import threading
import time
import urllib.parse
import urllib.request
import webbrowser
from datetime import datetime, timedelta
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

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
_tts_process = None
_output_hook = None  # HUD mode yahan apna chat-log function lagata hai
_briefing_hook = None
_capture_local = threading.local()
START_TIME = time.time()
_last_emotion = "neutral"
_route_tag = "[OFFLINE]"  # v4.1: jawab ke saath dikhta hai, API lagi ya nahi
_interrupt_event = threading.Event()
_attached_path = ""
_custom_depth = 0


def set_output_hook(fn) -> None:
    """HUD jaisi UI ke liye: speak() ka text wahan bhi bhejo. None = band."""
    global _output_hook
    _output_hook = fn


def detect_emotion(text: str) -> str:
    """Text cues se halki emotion pehchan (voice tone analysis nahi hai)."""
    t = " " + str(text).lower() + " "
    groups = {
        "sad": ("sad", "dukhi", "udaas", "udas", "rona", "depressed", "bura lag",
                "tension", "pareshan", "thak gaya", "thak gayi"),
        "angry": ("gussa", "angry", "frustrated", "bakwaas", "bakwas", "irritat"),
        "happy": ("khush", "happy", "great", "badhiya", "awesome", "mazaa", "maza",
                  "congratulations", "party"),
        "urgent": ("urgent", "jaldi", "turant", "emergency", "abhi karo", "fast karo"),
        "confused": ("samajh nahi", "confused", "confuse", "kya matlab", "doubt"),
    }
    for name, words in groups.items():
        if any(w in t for w in words):
            return name
    if str(text).count("!") >= 2:
        return "excited"
    return "neutral"


def emotion_rate_factor() -> float:
    return {"sad": 0.88, "angry": 0.92, "happy": 1.05, "excited": 1.08,
            "urgent": 1.10, "confused": 0.94}.get(_last_emotion, 1.0)


def stop_tts() -> None:
    """Interrupt button: chalti hui awaaz roko (best effort)."""
    global _tts_process
    _interrupt_event.set()
    try:
        if _tts_engine is not None:
            _tts_engine.stop()
    except Exception:
        pass
    try:
        if _tts_process is not None and _tts_process.poll() is None:
            _tts_process.terminate()
    except Exception:
        pass


def _higgs_settings() -> dict:
    cfg = load_config().get("higgs_tts", {})
    return cfg if isinstance(cfg, dict) else {}


def _play_audio_file(path: Path) -> bool:
    global _tts_process
    try:
        if IS_WINDOWS and path.suffix.lower() == ".wav":
            import winsound  # type: ignore
            winsound.PlaySound(str(path), winsound.SND_FILENAME)
            return True
        player = None
        for cand in ("ffplay", "mpv", "afplay", "paplay", "aplay", "cvlc"):
            if shutil.which(cand):
                player = cand
                break
        if not player:
            return False
        args = [player]
        if player == "ffplay":
            args += ["-nodisp", "-autoexit", "-loglevel", "quiet"]
        elif player == "mpv":
            args += ["--no-video", "--really-quiet"]
        elif player == "cvlc":
            args += ["--play-and-exit", "--quiet"]
        args.append(str(path))
        _tts_process = subprocess.Popen(args, stdout=subprocess.DEVNULL,
                                        stderr=subprocess.DEVNULL)
        _tts_process.wait(timeout=180)
        return True
    except Exception:
        return False


def _speak_higgs(text: str) -> bool:
    """Optional Boson Higgs TTS 3.1. Key na ho/fail ho to False -> local TTS."""
    cfg = _higgs_settings()
    if not cfg.get("enabled"):
        return False
    key = (os.environ.get("BOSON_API_KEY", "").strip()
           or str(cfg.get("api_key", "")).strip())
    if not key or key.startswith("YAHAN"):
        return False
    try:
        body = json.dumps({
            "model": str(cfg.get("model") or "higgs-tts-3.1"),
            "voice": str(cfg.get("voice") or "murdock"),
            "input": text[:4000],
            "response_format": "wav",
        }).encode("utf-8")
        req = urllib.request.Request(
            "https://api.boson.ai/v1/audio/speech", data=body,
            headers={"Authorization": f"Bearer {key}",
                     "Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=60) as resp:
            audio = resp.read()
        if len(audio) < 1000:
            return False
        tmp = HERE / ".jarvis_higgs_tts.wav"
        tmp.write_bytes(audio)
        return _play_audio_file(tmp)
    except Exception:
        return False


def speak(text: str) -> None:
    """JARVIS ki awaaz. Text hamesha screen par bhi aata hai."""
    print(f"JARVIS {_route_tag}: {text}")
    captured = getattr(_capture_local, "lines", None)
    if captured is not None:
        captured.append(str(text))
    if _output_hook is not None:
        try:
            _output_hook(text)
        except Exception:
            pass
    _interrupt_event.clear()
    if _speak_higgs(str(text)):
        return
    global _tts_engine
    if pyttsx3 is None:
        return
    try:
        if _tts_engine is None:
            _tts_engine = pyttsx3.init()
            for voice in _tts_engine.getProperty("voices"):
                name = (voice.name or "").lower()
                if "male" in name or "david" in name or "ravi" in name:
                    _tts_engine.setProperty("voice", voice.id)
                    break
        base_rate = {"ultron": 150, "jarvis": 165, "normal": 180}.get(
            voice_preset(), 150)
        _tts_engine.setProperty("rate", int(base_rate * emotion_rate_factor()))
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


def save_config_update(updates: dict) -> bool:
    """config.json me sirf diye gaye keys badlo; baki (keys samet) barkarar."""
    cfg = load_config()
    cfg.update(updates)
    try:
        (HERE / "config.json").write_text(
            json.dumps(cfg, ensure_ascii=False, indent=2), encoding="utf-8")
        return True
    except Exception:
        return False


def assistant_name() -> str:
    return str(load_config().get("assistant_name") or "JARVIS").strip() or "JARVIS"


def hud_accent() -> str:
    accent = str(load_config().get("hud_accent", "crimson")).strip().lower()
    return accent if accent in ("crimson", "cyan", "amber", "green") else "crimson"


def hud_style() -> str:
    style = str(load_config().get("hud_style", "reactor")).strip().lower()
    return style if style in ("reactor", "face") else "reactor"


def provider_name() -> str:
    provider = str(load_config().get("provider", "gemini")).strip().lower()
    return provider if provider in ("gemini", "openai_compatible") else "gemini"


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
                 fast: bool = True, with_thinking: bool = True,
                 search: bool = False, search_style: str = "google_search",
                 max_tokens: int = 0) -> bytes:
    parts = [{"text": question}]
    if image_b64:
        parts.append({"inlineData": {"mimeType": image_mime, "data": image_b64}})
    gen = {"maxOutputTokens": max_tokens or (220 if fast else 700),
           "temperature": 1.0 if search else 0.6}
    if fast and with_thinking and not search:
        gen["thinkingConfig"] = {"thinkingBudget": 0}
    payload = {
        "systemInstruction": {"parts": [{"text": system}]},
        "contents": [{"role": "user", "parts": parts}],
        "generationConfig": gen,
    }
    if search:
        payload["tools"] = [{search_style: {}}]
    return json.dumps(payload).encode("utf-8")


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
               image_mime: str = "image/jpeg", on_clause=None,
               search: bool = False, max_tokens: int = 0,
               system_extra: str = "") -> str:
    """on_clause mile to streaming: har clause aate hi callback (bolne ke
    liye), aur return me pura jawab. Warna normal ek-jawab mode."""
    key = load_api_key()
    if not key:
        return ("Is sawaal ke liye Gemini key chahiye, Sir. config.example.json ko "
                "config.json naam se copy karke usme apni free Gemini API key dalo, "
                "ya GEMINI_API_KEY environment variable set karo. "
                "Key free milti hai: aistudio.google.com/apikey")
    fast = fast_mode() and not search and not max_tokens
    mem_ctx = _memory_context()
    cache_key = None
    if not image_b64 and not search and not max_tokens:
        cache_key = question.strip().lower() + "|" + str(hash(mem_ctx))
        if cache_key in _answer_cache:
            print("[cache, turant]")
            return _answer_cache[cache_key]
    emotion_note = ""
    if _last_emotion != "neutral":
        emotion_note = (f" User ka mood text se {_last_emotion} lag raha hai; "
                        "tone usi hisaab se rakho, overacting mat karo.")
    today = datetime.now().strftime("%A, %d %B %Y")
    system = (f"You are JARVIS, Mexo's personal assistant. "
              "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
              "'Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.' "
              f"Aaj ki date {today} hai. "
              + ("Google Search grounding use karke latest jaankari do, "
                 "facts ke saath source ka naam/URL bhi do. "
                 if search else
                 "Reply in 1-3 short lines, bolne layak, jab tak detail na manga jaye. ")
              + "Hinglish sawaal par simple Hinglish, English par English. "
              "Galat andaza mat lagao." + emotion_note + system_extra + mem_ctx)
    start = time.time()
    first_at = [0.0]

    def _extract(data) -> str:
        cand = (data.get("candidates") or [{}])[0]
        parts = cand.get("content", {}).get("parts", [])
        text = "".join(x.get("text", "") for x in parts)
        if search:
            chunks = (cand.get("groundingMetadata", {})
                      .get("groundingChunks", []))
            sources = []
            for chunk in chunks:
                web = chunk.get("web", {}) if isinstance(chunk, dict) else {}
                title = str(web.get("title", "")).strip()
                uri = str(web.get("uri", "")).strip()
                label = f"{title} — {uri}" if title and uri else (uri or title)
                if label and label not in sources:
                    sources.append(label)
                if len(sources) >= 6:
                    break
            if sources and "Sources:" not in text:
                text = text.rstrip() + "\n\nSources:\n" + "\n".join(
                    f"- {x}" for x in sources)
        return text

    def call_once(model: str, with_thinking: bool,
                  search_style: str = "google_search"):
        body = _gemini_body(question, system, image_b64, image_mime,
                            fast, with_thinking, search, search_style,
                            max_tokens)
        if on_clause is not None and not image_b64 and not search:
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
            if code == 400 and search:
                text, code = call_once(model, False, "googleSearch")
            elif code == 400 and fast and not first_at[0]:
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


def _openai_compatible_settings() -> dict:
    cfg = load_config().get("openai_compatible", {})
    return cfg if isinstance(cfg, dict) else {}


def ask_openai_compatible(question: str, system_extra: str = "",
                          max_tokens: int = 900) -> str:
    """Optional OpenAI-compatible chat endpoint. Key sirf env/local config me."""
    cfg = _openai_compatible_settings()
    base = str(cfg.get("base_url", "")).strip().rstrip("/")
    model = str(cfg.get("model", "")).strip()
    key = (os.environ.get("OPENAI_COMPATIBLE_API_KEY", "").strip()
           or str(cfg.get("api_key", "")).strip())
    if not base or not model or not key or key.startswith("YAHAN"):
        return ("OpenAI-compatible provider set nahi hai, Sir. config.json me "
                "openai_compatible.base_url/model dalo aur key "
                "OPENAI_COMPATIBLE_API_KEY environment variable me rakho.")
    url = base if base.endswith("/chat/completions") else base + "/chat/completions"
    system = ("You are JARVIS, Mexo's personal assistant. "
              "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
              "'Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.' "
              "Hinglish sawaal par simple Hinglish, English par "
              "English. Galat andaza mat lagao." + system_extra + _memory_context())
    body = json.dumps({
        "model": model,
        "messages": [{"role": "system", "content": system},
                     {"role": "user", "content": question}],
        "max_tokens": max_tokens,
        "temperature": 0.6,
    }).encode("utf-8")
    req = urllib.request.Request(
        url, data=body,
        headers={"Authorization": f"Bearer {key}",
                 "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=90) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        return str(data["choices"][0]["message"]["content"]).strip()
    except Exception as e:
        return f"Provider se jawab nahi aaya, Sir: {e}"


def ask_ai(question: str, on_clause=None, max_tokens: int = 0,
           system_extra: str = "") -> str:
    if provider_name() == "openai_compatible":
        answer = ask_openai_compatible(
            question, system_extra, max_tokens or (300 if fast_mode() else 900))
        if on_clause and answer:
            for clause in re.split(r"(?<=[.!?])\s+", answer):
                if clause.strip():
                    on_clause(clause.strip())
        return answer
    return ask_gemini(question, on_clause=on_clause, max_tokens=max_tokens,
                      system_extra=system_extra)


def ask_search(question: str, max_tokens: int = 1200) -> str:
    """Latest jaankari: Gemini Google Search grounding pehle."""
    if load_api_key():
        answer = ask_gemini(question, search=True, max_tokens=max_tokens)
        if answer and "error 400" not in answer:
            return answer
        # Search tool reject ho to structured report fallback (sources maango).
        return ask_gemini(
            question + "\nLatest jaankari ke hisaab se structured jawab do aur "
            "har bade fact ke saath source ka naam/URL do. Agar live jaankari "
            "pakki na ho to saaf bolo.",
            max_tokens=max_tokens)
    if provider_name() == "openai_compatible":
        return ("Note: live Google Search grounding ke liye Gemini key chahiye; "
                "provider jawab purana ho sakta hai.\n\n"
                + ask_openai_compatible(question, max_tokens=max_tokens))
    return ask_gemini(question, search=True, max_tokens=max_tokens)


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


# ---------------- Tasks, routines, briefing, research ----------------

TASKS: list = []
_TASKS_LOCK = threading.Lock()
_TASK_SEQ = [0]
ROUTINES_FILE = HERE / "routines.json"
CUSTOM_COMMANDS_FILE = HERE / "custom_commands.json"
_scheduler_started = False
_remote_server = None


def _now_text() -> str:
    return datetime.now().strftime("%d %b %Y, %I:%M %p")


def start_background_task(title: str, fn) -> int:
    with _TASKS_LOCK:
        _TASK_SEQ[0] += 1
        task_id = _TASK_SEQ[0]
        task = {"id": task_id, "title": title, "status": "running",
                "started": _now_text(), "result": ""}
        TASKS.append(task)

    def _run():
        try:
            result = str(fn())
            status = "done"
        except Exception as e:
            result = f"Task fail ho gaya, Sir: {e}"
            status = "failed"
        with _TASKS_LOCK:
            task["status"] = status
            task["result"] = result
            task["finished"] = _now_text()
        if _briefing_hook is not None:
            try:
                _briefing_hook(f"TASK #{task_id} — {title}\n\n{result}")
            except Exception:
                pass
        speak(f"Task #{task_id} {status} ho gaya, Sir: {title}. "
              f"Result ke liye 'task {task_id} result' bolo.")

    threading.Thread(target=_run, daemon=True).start()
    return task_id


def tasks_text() -> str:
    with _TASKS_LOCK:
        items = list(TASKS)
    if not items:
        return "Abhi koi background task nahi hai, Sir."
    lines = ["Background tasks, Sir:"]
    for t in items[-20:]:
        lines.append(f"#{t['id']} [{t['status']}] {t['title']} "
                     f"(shuru: {t['started']})")
    return "\n".join(lines)


def task_result_text(task_id: int) -> str:
    with _TASKS_LOCK:
        task = next((t for t in TASKS if t["id"] == task_id), None)
        task = dict(task) if task else None
    if not task:
        return f"Task #{task_id} nahi mila, Sir. 'tasks' bol ke list dekho."
    if task["status"] == "running":
        return f"Task #{task_id} abhi chal raha hai, Sir: {task['title']}"
    return (f"Task #{task_id} [{task['status']}] {task['title']}\n\n"
            f"{task.get('result') or '(khaali result)'}")


def load_routines() -> list:
    try:
        data = json.loads(ROUTINES_FILE.read_text(encoding="utf-8"))
        items = data.get("routines", []) if isinstance(data, dict) else data
        return [x for x in items if isinstance(x, dict)] if isinstance(items, list) else []
    except Exception:
        return []


def save_routines(items: list) -> bool:
    try:
        ROUTINES_FILE.write_text(json.dumps({"routines": items},
                                            ensure_ascii=False, indent=2),
                                 encoding="utf-8")
        return True
    except Exception:
        return False


_WEEKDAYS = {"monday": 0, "somwar": 0, "tuesday": 1, "mangalwar": 1,
             "wednesday": 2, "budhwar": 2, "thursday": 3, "guruwar": 3,
             "friday": 4, "shukrawar": 4, "saturday": 5, "shaniwar": 5,
             "sunday": 6, "raviwar": 6, "itwar": 6}
_WEEKDAY_NAMES = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday",
                  "Saturday", "Sunday"]


def parse_routine(text: str):
    """'daily 7:00 am dawai' / 'har roz subah 7 baje exercise' /
    'weekly monday 9 baje class' -> dict ya None."""
    raw = " ".join(str(text).split()).strip()
    low = raw.lower()
    if not raw:
        return None
    kind = "daily"
    weekday = None
    for name, idx in _WEEKDAYS.items():
        if re.search(rf"\b{name}\b", low):
            kind, weekday = "weekly", idx
            break
    if "weekly" in low and weekday is None:
        weekday = datetime.now().weekday()
        kind = "weekly"
    hour = minute = None
    m = re.search(r"\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b", low)
    if m:
        hour, minute = int(m.group(1)), int(m.group(2) or 0)
        if m.group(3) == "pm" and hour < 12:
            hour += 12
        if m.group(3) == "am" and hour == 12:
            hour = 0
    else:
        m = re.search(r"\b(\d{1,2})(?::(\d{2}))?\s*(?:baje|bajkar)\b", low)
        if m:
            hour, minute = int(m.group(1)), int(m.group(2) or 0)
            if any(w in low for w in ("shaam", "sham", "raat", "evening", "night")) \
                    and hour < 12:
                hour += 12
            if "dopahar" in low and hour < 12:
                hour += 12
        else:
            m = re.search(r"\b([01]?\d|2[0-3]):([0-5]\d)\b", low)
            if m:
                hour, minute = int(m.group(1)), int(m.group(2))
    if hour is None or not (0 <= hour <= 23 and 0 <= minute <= 59):
        return None
    title = raw
    for pat in (r"\b(routine|reminder|remind|yaad dilana|yaad dila|add|banao|"
                r"set karo|daily|weekly|har roz|roz|every day)\b",
                r"\b(" + "|".join(_WEEKDAYS) + r")\b",
                r"\b\d{1,2}(?::\d{2})?\s*(?:am|pm|baje|bajkar)?\b",
                r"\b(subah|shaam|sham|raat|dopahar|morning|evening|night)\b"):
        title = re.sub(pat, " ", title, flags=re.I)
    title = re.sub(r"\s+", " ", title).strip(" :-")
    if not title:
        title = "Reminder"
    return {"title": title, "kind": kind, "weekday": weekday,
            "hour": hour, "minute": minute, "enabled": True, "last_fired": ""}


def routine_label(r: dict) -> str:
    when = (f"{_WEEKDAY_NAMES[r['weekday']]} " if r.get("kind") == "weekly"
            and isinstance(r.get("weekday"), int) else "Daily ")
    when += f"{int(r.get('hour', 0)):02d}:{int(r.get('minute', 0)):02d}"
    state = "ON" if r.get("enabled", True) else "OFF"
    return f"[{state}] {r.get('title', 'Reminder')} — {when}"


def routines_text() -> str:
    items = load_routines()
    if not items:
        return ("Koi routine nahi hai, Sir. Bolo: 'routine add daily 7:00 am "
                "exercise' ya 'har roz subah 7 baje dawai yaad dilana'.")
    return "Routines, Sir:\n" + "\n".join(
        f"{i}. {routine_label(r)}" for i, r in enumerate(items, 1))


def add_routine(text: str) -> str:
    parsed = parse_routine(text)
    if not parsed:
        return ("Routine samajh nahi aaya, Sir. Aise bolo: 'routine add daily "
                "7:00 am exercise' ya 'routine add weekly monday 9 baje class'.")
    items = load_routines()
    items.append(parsed)
    if not save_routines(items):
        return "Routine save nahi ho paya, Sir. Folder permission check karo."
    return f"Routine add ho gaya, Sir: {routine_label(parsed)}"


def _routine_index(query: str, items: list):
    q = str(query).strip().lower()
    if q.isdigit() and 1 <= int(q) <= len(items):
        return int(q) - 1
    for i, r in enumerate(items):
        if q and q in str(r.get("title", "")).lower():
            return i
    return None


def delete_routine(query: str) -> str:
    items = load_routines()
    idx = _routine_index(query, items)
    if idx is None:
        return "Woh routine nahi mila, Sir. 'routines' bol ke list dekho."
    removed = items.pop(idx)
    save_routines(items)
    return f"Routine delete ho gaya, Sir: {routine_label(removed)}"


def toggle_routine(query: str) -> str:
    items = load_routines()
    idx = _routine_index(query, items)
    if idx is None:
        return "Woh routine nahi mila, Sir. 'routines' bol ke list dekho."
    items[idx]["enabled"] = not items[idx].get("enabled", True)
    save_routines(items)
    return f"Routine ab aisa hai, Sir: {routine_label(items[idx])}"


def _routine_due(r: dict, now: datetime) -> bool:
    if not r.get("enabled", True):
        return False
    if now.hour != int(r.get("hour", -1)) or now.minute != int(r.get("minute", -1)):
        return False
    if r.get("kind") == "weekly" and now.weekday() != r.get("weekday"):
        return False
    stamp = now.strftime("%Y-%m-%d %H:%M")
    return r.get("last_fired") != stamp


def start_routine_scheduler() -> None:
    global _scheduler_started
    if _scheduler_started:
        return
    _scheduler_started = True

    def _loop():
        while True:
            try:
                now = datetime.now()
                items = load_routines()
                changed = False
                for r in items:
                    if _routine_due(r, now):
                        r["last_fired"] = now.strftime("%Y-%m-%d %H:%M")
                        changed = True
                        speak(f"Reminder, Sir: {r.get('title', 'Reminder')} "
                              f"({now.strftime('%I:%M %p')})")
                if changed:
                    save_routines(items)
            except Exception:
                pass
            time.sleep(20)

    threading.Thread(target=_loop, daemon=True).start()


def local_briefing() -> str:
    now = datetime.now()
    lines = [f"Briefing, Sir — {now.strftime('%A, %d %B %Y, %I:%M %p')}"]
    hour = now.hour
    lines.append("Good morning, Sir." if hour < 12 else
                 "Good afternoon, Sir." if hour < 17 else "Good evening, Sir.")
    try:
        disk = shutil.disk_usage(Path.home())
        lines.append(f"Disk: {_gb(disk.free)} khaali / {_gb(disk.total)} kul.")
    except Exception:
        pass
    if psutil is not None:
        try:
            mem = psutil.virtual_memory()
            lines.append(f"CPU {psutil.cpu_percent(interval=0.2):.0f}% · "
                         f"RAM {mem.percent:.0f}% use ho rahi hai.")
            battery = psutil.sensors_battery()
            if battery is not None:
                lines.append(f"Battery {battery.percent:.0f}%"
                             f"{' (charger laga hai)' if battery.power_plugged else ''}.")
        except Exception:
            pass
    today = [r for r in load_routines() if r.get("enabled", True) and
             (r.get("kind") == "daily" or r.get("weekday") == now.weekday())]
    if today:
        lines.append("Aaj ke routines: " + "; ".join(
            f"{r['title']} {int(r['hour']):02d}:{int(r['minute']):02d}"
            for r in today))
    else:
        lines.append("Aaj koi routine set nahi hai.")
    with _TASKS_LOCK:
        running = [t for t in TASKS if t["status"] == "running"]
    lines.append(f"Background tasks chal rahe hain: {len(running)}.")
    lines.append(f"Yaad rakhi baatein: {len(load_memory())}.")
    return "\n".join(lines)


def opening_briefing(with_news: bool = True) -> str:
    text = local_briefing()
    if with_news and load_api_key():
        city = str(load_config().get("city") or "Lucknow")
        news = ask_search(
            f"Aaj ki top 3 India/world headlines aur {city} ka aaj ka mausam, "
            "har point ek line me, sources ke saath.", max_tokens=700)
        text += "\n\nLatest:\n" + news
    elif with_news:
        text += ("\n\nLatest news/mausam ke liye Gemini key chahiye, Sir; "
                 "upar wali jaankari local hai.")
    return text


def deep_research(topic: str) -> str:
    return ask_search(
        f"Deep research report banao is topic par: {topic}\n"
        "Structure: 1) Short summary 2) Key facts 3) Dono taraf ke points/"
        "trade-offs 4) Practical conclusion 5) Sources (naam + URL). "
        "Latest jaankari Google Search se lo, andaza mat lagao.",
        max_tokens=2200)


# ---------------- File / clipboard / code helpers ----------------

_TEXT_EXTS = {".txt", ".md", ".py", ".js", ".ts", ".java", ".kt", ".c", ".cpp",
              ".h", ".cs", ".php", ".html", ".css", ".json", ".xml", ".csv",
              ".log", ".ini", ".cfg", ".yaml", ".yml", ".toml", ".sh", ".bat",
              ".ps1", ".sql", ".rs", ".go", ".rb"}
_IMAGE_EXTS = {".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp"}


def analyze_path(path_text: str, instruction: str = "") -> str:
    path = Path(str(path_text).strip().strip('"\'')).expanduser()
    if not path.exists():
        return f"Ye file/folder nahi mila, Sir: {path}"
    ask = instruction.strip() or "Isse samjhao, main points aur koi dikkat batao."
    if path.is_dir():
        entries = sorted(path.iterdir(), key=lambda x: x.name.lower())[:80]
        listing = "\n".join(
            f"- {e.name}{'/' if e.is_dir() else f' ({e.stat().st_size} bytes)'}"
            for e in entries)
        snippets = []
        for e in entries:
            if e.is_file() and e.suffix.lower() in _TEXT_EXTS and len(snippets) < 5:
                try:
                    snippets.append(f"\n--- {e.name} ---\n" +
                                    e.read_text(encoding="utf-8",
                                                errors="replace")[:4000])
                except Exception:
                    pass
        prompt = (f"Folder: {path}\nFiles:\n{listing}\n"
                  + "".join(snippets) + f"\n\nKaam: {ask}")
        return ask_ai(prompt, max_tokens=1400)
    ext = path.suffix.lower()
    if ext in _IMAGE_EXTS:
        try:
            data = path.read_bytes()
        except Exception as e:
            return f"Image nahi padh paya, Sir: {e}"
        if len(data) > 8 * 1024 * 1024:
            return "Image bahut badi hai, Sir (8 MB se upar). Chhoti image do."
        mime = mimetypes.guess_type(path.name)[0] or "image/jpeg"
        return ask_gemini(f"Ye image hai ({path.name}). {ask} Simple Hinglish me jawab do.",
                          image_b64=base64.b64encode(data).decode("ascii"),
                          image_mime=mime, max_tokens=900)
    if ext in _TEXT_EXTS or path.stat().st_size < 512_000:
        try:
            content = path.read_text(encoding="utf-8", errors="replace")
        except Exception as e:
            return f"File nahi padh paya, Sir: {e}"
        if "\x00" in content[:2000]:
            return ("Ye binary file lagti hai, Sir. Text/code/image file do, "
                    "main analyze kar dunga.")
        prompt = (f"File: {path.name}\n---\n{content[:60000]}\n---\nKaam: {ask}\n"
                  "Simple Hinglish me jawab do, code ho to bugs/improvements bhi batao.")
        return ask_ai(prompt, max_tokens=1600)
    return (f"{ext or 'Is type ki'} file seedha nahi padh sakta, Sir. "
            "Text, code ya image file do.")


def clipboard_action(action: str) -> str:
    text, error = read_clipboard()
    if error:
        return error
    text = text.strip()
    if not text:
        return "Clipboard khaali hai, Sir. Pehle kuch copy karo."
    prompts = {
        "summarize": "Is text ka short summary banao, main points bullet me:",
        "translate": "Is text ko simple Hindi (Roman/Hinglish) me translate karo; "
                     "agar pehle se Hindi hai to English me karo:",
        "correct": "Is text ki grammar/spelling theek karo, matlab mat badlo. "
                   "Sirf corrected text do:",
        "explain": "Is text ko simple Hinglish me samjhao:",
    }
    return ask_ai(prompts.get(action, prompts["explain"]) + "\n\n" + text[:60000],
                  max_tokens=1400)


def code_helper(request: str, confirm) -> str:
    filename = ""
    m = re.search(r"(?:save as|file name|filename)\s+([\w.\-]+)", request, re.I)
    if m:
        filename = m.group(1)
    answer = ask_ai(
        "Code helper: neeche wale kaam ke liye saaf, chalta hua code do. "
        "Pehle 2-3 line me samjhao, phir ek hi code block me poora code do.\n\n"
        + request, max_tokens=2200)
    blocks = re.findall(r"```(?:\w+)?\n(.*?)```", answer, re.S)
    if not blocks:
        return answer + "\n\n(Code block nahi mila, isliye kuch save nahi kiya.)"
    code = blocks[0].rstrip() + "\n"
    if not filename:
        filename = "generated_code.py" if ("def " in code or "import " in code) \
            else "generated_code.txt"
    folder = HERE / "generated"
    target = folder / Path(filename).name
    speak(answer)
    question = f"Ye code {target} me save kar dun, Sir?"
    if target.exists():
        question = f"{target} pehle se hai. Overwrite karke save kar dun, Sir?"
    if not confirm(question + " (haan/yes likho)"):
        return "Theek hai Sir, code save nahi kiya. Upar wala code copy kar sakte ho."
    try:
        folder.mkdir(exist_ok=True)
        target.write_text(code, encoding="utf-8")
    except Exception as e:
        return f"Code save nahi ho paya, Sir: {e}"
    return f"Code save ho gaya, Sir: {target}"


# ---------------- Safe custom commands ----------------

_SENSITIVE_WORDS = ("shutdown", "restart", "pc band", "computer band",
                    "saari yaad mita", "memory clear", "routine delete",
                    "code banao", "remote band", "exit", "quit")


def is_sensitive_command(text: str) -> bool:
    low = str(text).lower()
    return any(w in low for w in _SENSITIVE_WORDS) or " lock" in (" " + low)


def load_custom_commands() -> dict:
    commands = {}
    cfg_cmds = load_config().get("custom_commands", {})
    if isinstance(cfg_cmds, dict):
        commands.update({str(k).lower(): str(v) for k, v in cfg_cmds.items()})
    try:
        data = json.loads(CUSTOM_COMMANDS_FILE.read_text(encoding="utf-8"))
        if isinstance(data, dict):
            commands.update({str(k).lower(): str(v) for k, v in data.items()})
        elif isinstance(data, list):
            for item in data:
                if isinstance(item, dict) and item.get("trigger") and item.get("command"):
                    commands[str(item["trigger"]).lower()] = str(item["command"])
    except Exception:
        pass
    return commands


def save_custom_command(trigger: str, command: str) -> str:
    trigger = " ".join(str(trigger).split()).strip().lower()
    command = " ".join(str(command).split()).strip()
    if not trigger or not command:
        return ("Aise bolo, Sir: custom command add study mode = "
                "youtube pe lofi search karo")
    if is_sensitive_command(command):
        return ("Safety ke liye custom command me power/delete jaisi command "
                "nahi rakh sakta, Sir.")
    commands = {}
    try:
        data = json.loads(CUSTOM_COMMANDS_FILE.read_text(encoding="utf-8"))
        if isinstance(data, dict):
            commands = {str(k): str(v) for k, v in data.items()}
    except Exception:
        pass
    commands[trigger] = command
    try:
        CUSTOM_COMMANDS_FILE.write_text(json.dumps(commands, ensure_ascii=False,
                                                   indent=2), encoding="utf-8")
    except Exception as e:
        return f"Custom command save nahi hua, Sir: {e}"
    return f"Custom command ban gaya, Sir: '{trigger}' bolne par '{command}' chalega."


def custom_commands_text() -> str:
    commands = load_custom_commands()
    if not commands:
        return ("Koi custom command nahi hai, Sir. Bolo: 'custom command add "
                "study mode = youtube pe lofi search karo'. Ya isi folder me "
                "custom_commands.json banao.")
    return "Custom commands, Sir:\n" + "\n".join(
        f"- {k}  ->  {v}" for k, v in sorted(commands.items()))


# ---------------- Camera, Live/Sophon status ----------------

def describe_camera(user_words: str = "") -> str:
    try:
        import cv2  # type: ignore
    except Exception:
        return ("Camera dekhne ke liye OpenCV chahiye, Sir. Ek baar "
                "'pip install opencv-python' chalao, phir 'camera dekho' bolo.")
    cap = None
    try:
        cap = cv2.VideoCapture(0)
        ok, frame = cap.read()
        if not ok or frame is None:
            return "Camera se photo nahi mili, Sir. Camera permission/app check karo."
        ok, buf = cv2.imencode(".jpg", frame)
        if not ok:
            return "Camera photo taiyaar nahi ho payi, Sir."
        image_b64 = base64.b64encode(buf.tobytes()).decode("ascii")
    except Exception as e:
        return f"Camera nahi khula, Sir: {e}"
    finally:
        try:
            if cap is not None:
                cap.release()
        except Exception:
            pass
    prompt = ("Ye webcam ki photo hai. Simple Hinglish me batao kya dikh raha hai. "
              + (f'User ne kaha: "{user_words}"' if user_words else ""))
    return ask_gemini(prompt, image_b64=image_b64, image_mime="image/jpeg",
                      max_tokens=700)


def live_status_text() -> str:
    cfg = load_config()
    sophon = cfg.get("sophon", {}) if isinstance(cfg.get("sophon"), dict) else {}
    higgs = _higgs_settings()
    return (
        "LIVE mode ki sachchai, Sir:\n"
        "- Gemini Live realtime voice laga hai: 'live voice chalu karo' bolo "
        "(ek baar pip install websockets sounddevice chahiye). Mic stream "
        "hota hai, jawab sunte hue aata hai, beech me rok sakte ho.\n"
        "- Sophon-Realtime full-duplex/emotion/voice-cloning model hai. "
        "Khud chalane ke liye bada GPU chahiye (4B build ke liye lagbhag "
        "24 GB GPU / 16 GB Mac, bade builds ke liye 80 GB GPU). Hosted API "
        "ke liye unke console se API key lagegi"
        + (" — config me Sophon key set hai, lekin is build me uska realtime "
           "audio client abhi joda nahi gaya hai." if sophon.get("api_key")
           or os.environ.get("SOPHON_API_KEY") else
           " — abhi koi Sophon key set nahi hai.")
        + "\n- Higgs TTS 3.1 optional hai: "
        + ("ON hai, voice " + str(higgs.get("voice") or "murdock") + "."
           if higgs.get("enabled") else
           "band hai. config me higgs_tts.enabled true + BOSON_API_KEY dalne "
           "par chalega; $10 trial credit ke baad paid hai, hamesha free nahi.")
    )


# ---------------- Gemini Live realtime voice (optional) ----------------

_live_stop = threading.Event()
_live_thread = None


def _live_voice_name() -> str:
    preset = str(load_config().get("voice_preset", "ultron")).lower()
    return {"jarvis": "Charon", "normal": "Orus"}.get(preset, "Fenrir")


def pick_live_models(models) -> list:
    """Sirf asal Live model: supportedGenerationMethods me
    bidiGenerateContent ho. Naam guess kabhi nahi (v4.1)."""
    out = []
    for m in models or []:
        if not isinstance(m, dict):
            continue
        name = str(m.get("name", ""))
        if name.startswith("models/"):
            name = name[7:]
        methods = m.get("supportedGenerationMethods") or []
        if "bidiGenerateContent" in methods and name and name not in out:
            out.append(name)

    def rank(name: str):
        lower = name.lower()
        r = 0
        if "native-audio" in lower:
            r -= 2
        if "preview" in lower or "exp" in lower:
            r += 1
        if "lite" in lower:
            r += 1
        return (_version_of(name), -r)

    out.sort(key=rank, reverse=True)
    return out


def discover_live_models(key: str) -> list:
    """Models list API se Live models, 8 sec timeout. Fail = khaali list."""
    url = ("https://generativelanguage.googleapis.com/v1beta/models?key="
           + urllib.parse.quote(key) + "&pageSize=100")
    req = urllib.request.Request(url, headers={"x-goog-api-key": key})
    with urllib.request.urlopen(req, timeout=8) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    return pick_live_models(data.get("models"))



def start_live_voice() -> str:
    """Gemini Live: mic 16 kHz stream up, model 24 kHz stream down,
    barge-in ke saath. Optional deps: websockets + sounddevice."""
    global _live_thread
    if _live_thread is not None and _live_thread.is_alive():
        return "Live voice pehle se chal rahi hai, Sir. Band karne ke liye 'live band karo' bolo."
    if not load_api_key():
        return "Live voice ke liye Gemini API key chahiye, Sir. config.json me dalo."
    try:
        import sounddevice  # noqa: F401
        import websockets  # noqa: F401
    except Exception:
        return ("Live voice ke liye ek baar ye install karo, Sir: "
                "pip install websockets sounddevice — phir 'live voice chalu karo' bolo. "
                "Tab tak push-to-talk chal raha hai.")
    try:
        models = discover_live_models(load_api_key())
    except Exception:
        models = []
    cached = str(load_config().get("live_model", ""))
    if cached in models:
        models.remove(cached)
        models.insert(0, cached)
    if not models:
        return ("Live voice ka model is key par available nahi hai, Sir. "
                "Normal mic/text mode chal raha hai, wahi use karo.")
    _live_stop.clear()
    _live_thread = threading.Thread(target=_live_voice_thread,
                                    args=(models[:2],), daemon=True)
    _live_thread.start()
    return ("Live voice chalu kar raha hoon, Sir. Bolo, main sunte hue jawab dunga; "
            "beech me rok bhi sakte ho. Band karne ke liye 'live band karo'.")


def stop_live_voice() -> str:
    _live_stop.set()
    return "Live voice band kar di, Sir."


def _live_voice_thread(models) -> None:
    import asyncio
    try:
        asyncio.run(_live_voice_async(models))
    except Exception as e:
        print(f"[Live] band ho gaya: {e}")
        speak("Live voice connect nahi hua, Sir. Normal mic/text mode "
              "chal raha hai, wahi use karo.")


async def _live_voice_async(models) -> None:
    import asyncio
    import sounddevice as sd
    import websockets

    api_key = load_api_key()
    url = ("wss://generativelanguage.googleapis.com/ws/"
           "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent")
    setup = {
        "setup": {
            "model": "models/" + models[0],
            "generationConfig": {
                "responseModalities": ["AUDIO"],
                "speechConfig": {
                    "voiceConfig": {"prebuiltVoiceConfig": {
                        "voiceName": _live_voice_name()}},
                    "languageCode": "hi-IN",
                },
            },
            "inputAudioTranscription": {},
            "outputAudioTranscription": {},
            "systemInstruction": {"parts": [{"text":
                "You are JARVIS, Mexo's personal assistant. "
                "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
                "'Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.' "
                "Speak short Hinglish "
                "in a deep male voice, call him Sir sometimes. Use tools for PC "
                "actions; power actions need his confirmation in JARVIS."}]},
            "tools": [
                {"functionDeclarations": [{
                    "name": "run_pc_command",
                    "description": "Run a JARVIS PC command: open app/site, "
                                   "briefing, research, routines, system info.",
                    "parameters": {"type": "OBJECT",
                                   "properties": {"command": {
                                       "type": "STRING",
                                       "description": "Full Hinglish command"}},
                                   "required": ["command"]},
                }]},
                {"googleSearch": {}},
            ],
        }
    }
    headers = {"x-goog-api-key": api_key}
    ws = None
    last_error = None
    for model in models:
        setup["setup"]["model"] = "models/" + model
        try:
            try:
                ws = await websockets.connect(
                    url, additional_headers=headers, max_size=None,
                    open_timeout=8)
            except TypeError:
                ws = await websockets.connect(
                    url, extra_headers=headers, max_size=None,
                    open_timeout=8)
            await ws.send(json.dumps(setup))
            first = await asyncio.wait_for(ws.recv(), timeout=8)
            first_msg = json.loads(first)
            if "setupComplete" not in first_msg:
                raise RuntimeError("Live setup complete nahi hua")
            save_config_update({"live_model": model})
            print("[Live] ready — bolo, Sir.")
            break
        except Exception as e:
            last_error = e
            if ws is not None:
                try:
                    await ws.close()
                except Exception:
                    pass
                ws = None
    if ws is None:
        raise RuntimeError(f"Live connect fail: {last_error}")
    async with ws:
        play_queue: asyncio.Queue = asyncio.Queue()
        loop = asyncio.get_running_loop()

        def mic_callback(indata, frames, time_info, status):
            if not _live_stop.is_set():
                loop.call_soon_threadsafe(play_queue.put_nowait,
                                          ("mic", bytes(indata)))

        async def sender():
            with sd.RawInputStream(samplerate=16000, channels=1, dtype="int16",
                                   blocksize=1600, callback=mic_callback):
                while not _live_stop.is_set():
                    try:
                        kind, data = await asyncio.wait_for(
                            play_queue.get(), timeout=0.5)
                    except asyncio.TimeoutError:
                        continue
                    if kind != "mic":
                        continue
                    await ws.send(json.dumps({"realtimeInput": {"audio": {
                        "mimeType": "audio/pcm;rate=16000",
                        "data": base64.b64encode(data).decode("ascii")}}}))

        async def receiver():
            with sd.RawOutputStream(samplerate=24000, channels=1,
                                    dtype="int16") as speaker:
                async for raw in ws:
                    if _live_stop.is_set():
                        break
                    try:
                        msg = json.loads(raw)
                    except Exception:
                        continue
                    if "setupComplete" in msg:
                        print("[Live] ready — bolo, Sir.")
                        continue
                    tool_call = msg.get("toolCall") or {}
                    for call in tool_call.get("functionCalls", []):
                        args = call.get("args") or {}
                        command = str(args.get("command", ""))
                        result = "Command khaali tha."
                        if command:
                            threading.Thread(
                                target=handle, args=(command, text_confirm),
                                daemon=True).start()
                            result = f"Command chala diya: {command}"
                        await ws.send(json.dumps({"toolResponse": {
                            "functionResponses": [{
                                "id": call.get("id", ""),
                                "name": call.get("name", "run_pc_command"),
                                "response": {"result": result}}]}}))
                    content = msg.get("serverContent") or {}
                    for key, who in (("inputTranscription", "You"),
                                     ("outputTranscription", "JARVIS")):
                        text = ((content.get(key) or {}).get("text") or "").strip()
                        if text:
                            print(f"{who} (Live): {text}")
                    if content.get("interrupted"):
                        try:
                            speaker.abort()
                            speaker.start()
                        except Exception:
                            pass
                    turn = content.get("modelTurn") or {}
                    for part in turn.get("parts", []):
                        inline = part.get("inlineData") or {}
                        if inline.get("data"):
                            speaker.write(base64.b64decode(inline["data"]))

        tasks = [asyncio.create_task(sender()), asyncio.create_task(receiver())]
        while not _live_stop.is_set() and not any(t.done() for t in tasks):
            await asyncio.sleep(0.3)
        for task in tasks:
            task.cancel()


# ---------------- Metrics for HUD ----------------

def _gpu_metrics():
    """(util%, tempC) nvidia-smi se; na mile to (None, None)."""
    exe = shutil.which("nvidia-smi")
    if not exe:
        return None, None
    try:
        done = subprocess.run(
            [exe, "--query-gpu=utilization.gpu,temperature.gpu",
             "--format=csv,noheader,nounits"],
            capture_output=True, text=True, timeout=4)
        parts = [x.strip() for x in done.stdout.strip().splitlines()[0].split(",")]
        return float(parts[0]), float(parts[1])
    except Exception:
        return None, None


def collect_metrics(prev_net=None) -> dict:
    metrics = {"cpu": None, "ram": None, "gpu": None, "temp": None,
               "net_down": 0.0, "net_up": 0.0, "net_total": None,
               "processes": None, "battery": None, "uptime": None}
    gpu, gpu_temp = _gpu_metrics()
    metrics["gpu"], metrics["temp"] = gpu, gpu_temp
    if psutil is not None:
        try:
            metrics["cpu"] = psutil.cpu_percent(interval=None)
            metrics["ram"] = psutil.virtual_memory().percent
            metrics["processes"] = len(psutil.pids())
            metrics["uptime"] = time.time() - psutil.boot_time()
            battery = psutil.sensors_battery()
            if battery is not None:
                metrics["battery"] = battery.percent
            counters = psutil.net_io_counters()
            if counters is not None:
                metrics["net_total"] = (counters.bytes_recv, counters.bytes_sent,
                                        time.time())
                if prev_net:
                    dt = max(0.1, metrics["net_total"][2] - prev_net[2])
                    metrics["net_down"] = max(
                        0.0, (counters.bytes_recv - prev_net[0]) / dt)
                    metrics["net_up"] = max(
                        0.0, (counters.bytes_sent - prev_net[1]) / dt)
            if metrics["temp"] is None:
                try:
                    temps = psutil.sensors_temperatures()
                    for entries in (temps or {}).values():
                        if entries:
                            metrics["temp"] = float(entries[0].current)
                            break
                except Exception:
                    pass
        except Exception:
            pass
    return metrics


def _fmt_rate(bytes_per_sec: float) -> str:
    if bytes_per_sec >= 1024 * 1024:
        return f"{bytes_per_sec / (1024 * 1024):.1f} MB/s"
    if bytes_per_sec >= 1024:
        return f"{bytes_per_sec / 1024:.0f} KB/s"
    return f"{bytes_per_sec:.0f} B/s"


def _fmt_uptime(seconds) -> str:
    if seconds is None:
        seconds = time.time() - START_TIME
        prefix = "app "
    else:
        prefix = ""
    seconds = int(seconds)
    days, rem = divmod(seconds, 86400)
    hours, rem = divmod(rem, 3600)
    minutes = rem // 60
    return prefix + (f"{days}d " if days else "") + f"{hours}h {minutes}m"


# ---------------- Remote LAN dashboard (PIN, default OFF) ----------------

def _remote_pin() -> str:
    cfg = load_config().get("remote", {})
    cfg = cfg if isinstance(cfg, dict) else {}
    return (os.environ.get("JARVIS_REMOTE_PIN", "").strip()
            or str(cfg.get("pin", "")).strip())


def _lan_ip() -> str:
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.connect(("8.8.8.8", 80))
        ip = sock.getsockname()[0]
        sock.close()
        return ip
    except Exception:
        return "127.0.0.1"


def remote_status_text() -> str:
    cfg = load_config().get("remote", {})
    cfg = cfg if isinstance(cfg, dict) else {}
    if _remote_server is not None:
        return (f"Remote dashboard chal raha hai, Sir: "
                f"http://{_lan_ip()}:{int(cfg.get('port') or 8765)} "
                "(PIN lagega; sirf ghar ke Wi-Fi/LAN par kholo).")
    return ("Remote dashboard band hai, Sir (default OFF). Chalane ke liye "
            "config.json me remote.enabled true + remote.pin set karo, phir "
            "'remote dashboard chalao' bolo. Power commands remote se blocked hain.")


def start_remote_dashboard() -> str:
    global _remote_server
    if _remote_server is not None:
        return remote_status_text()
    cfg = load_config().get("remote", {})
    cfg = cfg if isinstance(cfg, dict) else {}
    pin = _remote_pin()
    if not pin or pin.startswith("YAHAN") or len(pin) < 4:
        return ("Remote dashboard ke liye pehle PIN set karo, Sir: config.json "
                "me remote.pin (kam se kam 4 characters) ya JARVIS_REMOTE_PIN "
                "environment variable. Bina PIN ke dashboard nahi khulega.")
    port = int(cfg.get("port") or 8765)

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def _authorized(self, supplied: str) -> bool:
            return bool(supplied) and hmac.compare_digest(supplied, pin)

        def _send(self, code: int, body: str, ctype="text/html; charset=utf-8"):
            data = body.encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            parsed = urllib.parse.urlparse(self.path)
            query = urllib.parse.parse_qs(parsed.query)
            supplied = (self.headers.get("X-Jarvis-Pin", "")
                        or query.get("pin", [""])[0])
            if parsed.path == "/api/status":
                if not self._authorized(supplied):
                    return self._send(401, '{"error":"PIN galat hai"}',
                                      "application/json")
                metrics = collect_metrics()
                payload = {"assistant": assistant_name(),
                           "time": _now_text(), "cpu": metrics["cpu"],
                           "ram": metrics["ram"], "battery": metrics["battery"],
                           "tasks": tasks_text(), "routines": routines_text()}
                return self._send(200, json.dumps(payload, ensure_ascii=False),
                                  "application/json; charset=utf-8")
            page = """<!doctype html><html><head><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1">
<title>Mexo JARVIS Remote</title><style>
body{background:#0b0b0d;color:#e5e7eb;font-family:system-ui;margin:24px}
.card{background:#151518;border:1px solid #7f1d1d;border-radius:14px;padding:18px;max-width:720px;margin:auto}
input,button{font-size:16px;padding:10px;border-radius:8px}input{width:100%;box-sizing:border-box;margin:6px 0;background:#0b0b0d;color:#fff;border:1px solid #444}
button{background:#dc2626;color:white;border:0;width:100%}pre{white-space:pre-wrap}</style></head>
<body><div class=card><h1>JARVIS Remote</h1><p>PIN + command dalo. Power/delete commands remote se blocked hain.</p>
<input id=pin type=password placeholder=PIN><input id=cmd placeholder="Command, jaise: system info">
<button onclick=run()>Send</button><pre id=out></pre></div><script>
async function run(){let r=await fetch('/api/command',{method:'POST',headers:{'Content-Type':'application/json','X-Jarvis-Pin':pin.value},body:JSON.stringify({command:cmd.value})});out.textContent=await r.text();}
</script></body></html>"""
            self._send(200, page)

        def do_POST(self):
            if urllib.parse.urlparse(self.path).path != "/api/command":
                return self._send(404, "Not found", "text/plain")
            supplied = self.headers.get("X-Jarvis-Pin", "")
            if not self._authorized(supplied):
                return self._send(401, "PIN galat hai.", "text/plain; charset=utf-8")
            try:
                length = min(int(self.headers.get("Content-Length") or 0), 20000)
                data = json.loads(self.rfile.read(length).decode("utf-8"))
                command = str(data.get("command", "")).strip()
            except Exception:
                return self._send(400, "Command samajh nahi aaya.",
                                  "text/plain; charset=utf-8")
            if not command:
                return self._send(400, "Command khaali hai.",
                                  "text/plain; charset=utf-8")
            if is_sensitive_command(command):
                return self._send(403, "Ye command remote se blocked hai, Sir. "
                                       "PC par khud confirm karke chalao.",
                                  "text/plain; charset=utf-8")
            lines = []
            _capture_local.lines = lines
            try:
                handle(command, lambda _q: False)
            except Exception as e:
                lines.append(f"Error: {e}")
            finally:
                _capture_local.lines = None
            self._send(200, "\n".join(lines) or "Ho gaya, Sir.",
                       "text/plain; charset=utf-8")

    try:
        _remote_server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    except Exception as e:
        _remote_server = None
        return f"Remote dashboard nahi khula, Sir: {e}"
    threading.Thread(target=_remote_server.serve_forever, daemon=True).start()
    return remote_status_text()


def stop_remote_dashboard() -> str:
    global _remote_server
    if _remote_server is None:
        return "Remote dashboard pehle se band hai, Sir."
    try:
        _remote_server.shutdown()
        _remote_server.server_close()
    except Exception:
        pass
    _remote_server = None
    return "Remote dashboard band kar diya, Sir."


def maybe_start_remote_from_config() -> None:
    cfg = load_config().get("remote", {})
    if isinstance(cfg, dict) and cfg.get("enabled"):
        print(start_remote_dashboard())



# ---------------- Command engine ----------------

def clean_query(cmd: str, site: str) -> str:
    q = cmd.lower().replace(site, " ")
    q = re.sub(r"\b(pe|par|me|search|karo|kar|do|dhundho|dhundo|chalao|lagao|jarvis|please)\b",
               " ", q)
    return re.sub(r"\s+", " ", q).strip()


# ---------------- v4.1 offline-first router ----------------
# Mexo ka rule: API tabhi jab online jaankari/search ya AI samajh chahiye.
# Baaki sab PC ke andar, bina API, turant.

_GREETINGS = {
    "hi": "Hello Sir. Boliye, kya karna hai?",
    "hii": "Hello Sir. Boliye, kya karna hai?",
    "hiii": "Hello Sir. Boliye, kya karna hai?",
    "hello": "Hello Sir. Boliye, kya karna hai?",
    "hey": "Hello Sir. Boliye, kya karna hai?",
    "namaste": "Namaste Sir. Boliye, kya karna hai?",
    "namaskar": "Namaste Sir. Boliye, kya karna hai?",
    "jarvis": "Hello Sir. Boliye, kya karna hai?",
    "kaise ho": "Main bilkul badhiya hoon, Sir. Aap batao, kya karna hai?",
    "kese ho": "Main bilkul badhiya hoon, Sir. Aap batao, kya karna hai?",
    "kya haal hai": "Main bilkul badhiya hoon, Sir. Aap batao, kya karna hai?",
    "how are you": "Main bilkul badhiya hoon, Sir. Aap batao, kya karna hai?",
    "good morning": "Good morning, Sir. Din ki shuruaat karte hain, boliye.",
    "good evening": "Good evening, Sir. Boliye, kya karna hai?",
    "good night": "Good night, Sir. Aaram karo, main yahin hoon.",
    "thank you": "Hamesha haazir hoon, Sir.",
    "thanks": "Hamesha haazir hoon, Sir.",
    "shukriya": "Hamesha haazir hoon, Sir.",
}


def _normalize_cmd(raw: str) -> str:
    s = re.sub(r"[?.!,;:]", " ", str(raw).lower())
    s = re.sub(r"\s+", " ", s).strip()
    if s.startswith("jarvis "):
        s = s[7:].strip()
    if s.endswith(" jarvis"):
        s = s[:-7].strip()
    return s


def greeting_reply(raw: str):
    return _GREETINGS.get(_normalize_cmd(raw))


CREATOR_REPLY = "Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu."


def creator_reply(raw: str):
    """'Tumhe kisne banaya?' ka turant offline jawab, warna None."""
    s = _normalize_cmd(raw)
    if not s:
        return None
    asks = any(x in s for x in (
        "kisne banaya", "kisne banai", "kon banaya", "kaun banaya",
        "kone banaya", "creator", "who made you", "who created you",
        "who built you", "tumhe banaya", "aapko banaya", "tumhara malik",
        "tumhara owner", "owner kon", "owner kaun", "malik kon",
        "malik kaun", "mexo ne banaya")) or s in (
        "mexo kon hai", "mexo kaun hai", "mexo who")
    return CREATOR_REPLY if asks else None


# ---------------- v5.0 features (original code, ideas reference se) ----------------
import math as _math
import socket as _socket
import subprocess as _sp
import threading as _threading

_PC_MODES = {
    "coding": ("CODING MODE", ["code", "chrome"], "Coding mode ON, Sir. Editor aur browser khol raha hoon."),
    "gaming": ("GAMING MODE", [], "Gaming mode ON, Sir. Faltu cheezein band rakho, jeet ke aana."),
    "padhai": ("PADHAI MODE", [], "Padhai mode ON, Sir. Dhyaan sirf padhai par."),
    "study": ("PADHAI MODE", [], "Padhai mode ON, Sir. Dhyaan sirf padhai par."),
    "chill": ("CHILL MODE", ["youtube"], "Chill mode ON, Sir. Aaram karo."),
    "security": ("SECURITY MODE", [], "Security mode ON, Sir. Network aur process par nazar rakhunga, bolo to audit karun."),
    "normal": ("NORMAL MODE", [], "Normal mode par wapas aa gaya, Sir."),
}
_pc_mode = "normal"
_timer_thread = None
_file_undo = None  # (trash_path, original_path)


def pc_mode_for(raw):
    s = _normalize_cmd(raw)
    if "mode" not in s and "workspace" not in s:
        return None
    for key, val in _PC_MODES.items():
        if key in s:
            return (key,) + val
    return None


_STOP = {"mera", "meri", "mere", "hai", "hain", "kya", "aur", "bhi", "ko",
         "ka", "ki", "ke", "me", "par", "se", "yaad", "recall", "karo",
         "batao", "the", "a", "an", "is", "of", "to", "my", "sir"}


def _tokens(text):
    return [w for w in _normalize_cmd(text).split()
            if len(w) >= 3 and w not in _STOP]


def semantic_recall(query, memories, max_hits=3):
    q = _tokens(query)
    if not q or not memories:
        return []
    n = len(memories)
    docs = [_tokens(m) for m in memories]
    df = {}
    for d in docs:
        for w in set(d):
            df[w] = df.get(w, 0) + 1

    def vec(toks):
        if not toks:
            return {}
        tf = {}
        for t in toks:
            tf[t] = tf.get(t, 0) + 1
        return {w: (c / len(toks)) * _math.log(1 + n / (1 + df.get(w, 0)))
                for w, c in tf.items()}

    qv = vec(q)
    scored = []
    for i, d in enumerate(docs):
        dv = vec(d)
        dot = sum(v * dv.get(w, 0) for w, v in qv.items())
        na = _math.sqrt(sum(v * v for v in qv.values()))
        nb = _math.sqrt(sum(v * v for v in dv.values()))
        score = dot / (na * nb) if na and nb else 0
        for qw in q:
            for dw in d:
                if dw == qw:
                    score += 0.25
                elif dw.startswith(qw) or qw.startswith(dw):
                    score += 0.15
        if score > 0.05:
            scored.append((score, memories[i]))
    scored.sort(reverse=True)
    return [m for _, m in scored[:max_hits]]


def parse_timer_seconds(raw):
    s = _normalize_cmd(raw)
    if "timer" not in s:
        return -1
    total = 0
    m = re.search(r"(\d+)\s*(ghanta|ghante|hour|hours|hr)", s)
    if m:
        total += int(m.group(1)) * 3600
    m = re.search(r"(\d+)\s*(minute|minutes|min)", s)
    if m:
        total += int(m.group(1)) * 60
    m = re.search(r"(\d+)\s*(second|seconds|sec)", s)
    if m:
        total += int(m.group(1))
    if total == 0:
        m = re.search(r"timer\s*(\d+)", s)
        if m:
            total = int(m.group(1)) * 60
    return total if total > 0 else -1


def media_action(raw):
    s = _normalize_cmd(raw)
    if any(w in s for w in ("next song", "agla gaana", "agla gana", "next track")):
        return "next"
    if any(w in s for w in ("previous song", "pichhla gaana", "pichla gaana")):
        return "previous"
    if any(w in s for w in ("pause", "gaana roko", "music roko")):
        return "pause"
    if any(w in s for w in ("play karo", "resume", "music chalao", "play music")):
        return "play"
    return None


def iot_preset(raw):
    s = _normalize_cmd(raw)
    if not any(w in s for w in ("room", "light", "iot", "preset", "lamp")):
        return None
    for name, words in (("crimson", ("crimson", "laal")), ("cyan", ("cyan", "neela")),
                        ("amber", ("amber", "peela")), ("stealth", ("stealth", "andhera"))):
        if any(w in s for w in words):
            return name
    return None


def network_audit():
    lines = []
    try:
        host = _socket.gethostname()
        lines.append(f"PC naam: {host}.")
        try:
            lines.append("Local IP: " + _socket.gethostbyname(host) + ".")
        except Exception:
            pass
    except Exception:
        pass
    try:
        import psutil
        conns = [c for c in psutil.net_connections(kind="inet")
                 if c.status == "ESTABLISHED"]
        lines.append(f"Abhi {len(conns)} network connection chalu hain.")
        ports = sorted({c.laddr.port for c in psutil.net_connections(kind="inet")
                        if c.status == "LISTEN" and c.laddr})
        if ports:
            lines.append("Khule listening ports: "
                         + ", ".join(str(p) for p in ports[:15]) + ".")
    except Exception:
        lines.append("Poori connection list ke liye pip install psutil karo.")
    try:
        start = time.time()
        with _socket.create_connection(("8.8.8.8", 53), timeout=3):
            lines.append(f"Ping OK, {int((time.time()-start)*1000)} millisecond.")
    except Exception:
        lines.append("Ping fail, internet kamzor ya band lagta hai.")
    return " ".join(lines)


def process_list_text():
    try:
        import psutil
        procs = []
        for p in psutil.process_iter(["pid", "name", "memory_percent"]):
            try:
                procs.append((p.info["memory_percent"] or 0,
                              p.info["pid"], p.info["name"]))
            except Exception:
                pass
        procs.sort(reverse=True)
        top = procs[:8]
        return "Sabse zyada RAM lene wale process, Sir: " + "; ".join(
            f"{name} (PID {pid}, {mem:.1f}% RAM)" for mem, pid, name in top)
    except Exception:
        return "Process list ke liye pip install psutil karo, Sir."


def kill_process(name, confirm):
    try:
        import psutil
    except Exception:
        return "Process band karne ke liye pip install psutil karo, Sir."
    matches = []
    for p in psutil.process_iter(["pid", "name"]):
        try:
            if name.lower() in (p.info["name"] or "").lower():
                matches.append(p)
        except Exception:
            pass
    if not matches:
        return f"'{name}' naam ka process nahi mila, Sir."
    desc = ", ".join(f"{p.info['name']} (PID {p.info['pid']})" for p in matches[:5])
    if not confirm(f"Ye process band karun, Sir? {desc} (haan/yes likho)"):
        return "Theek hai Sir, kuch band nahi kiya."
    done = 0
    for p in matches:
        try:
            p.terminate()
            done += 1
        except Exception:
            pass
    return f"{done} process band kar diye, Sir."


def git_status_text():
    try:
        out = _sp.run(["git", "status", "--short", "--branch"],
                      capture_output=True, text=True, timeout=10)
        if out.returncode != 0:
            return ("Ye folder git repo nahi lagta, Sir. "
                    + (out.stderr.strip().splitlines() or [""])[0])
        lines = [ln for ln in out.stdout.splitlines() if ln.strip()]
        if len(lines) <= 1:
            return "Git saaf hai, Sir. " + (lines[0] if lines else "")
        return (f"Git status, Sir: {lines[0]}. "
                f"{len(lines)-1} file me badlaav hai: "
                + ", ".join(ln.strip() for ln in lines[1:6]))
    except FileNotFoundError:
        return "Git PC par install nahi hai, Sir."
    except Exception as e:
        return f"Git status nahi mila, Sir: {e}"


def handle_v5(raw, confirm):
    """v5 commands. True = handle ho gaya."""
    global _pc_mode, _timer_thread, _file_undo
    s = _normalize_cmd(raw)
    mode = pc_mode_for(raw)
    if mode:
        _pc_mode = mode[0]
        speak(mode[3])
        for app in mode[2]:
            try:
                open_app(app)
            except Exception:
                pass
        return True
    if any(w in s for w in ("kaunsa mode", "mode kya hai", "konsa mode")):
        speak(f"Abhi {_pc_mode} mode chal raha hai, Sir.")
        return True
    m = re.match(r"(?:recall karo|recall kar|yaad karo)\s+(.+)$", s)
    if m or s.startswith("recall "):
        q = m.group(1) if m else s[7:]
        hits = semantic_recall(q, load_memory())
        speak("Yaad aaya, Sir:\n" + "\n".join("• " + h for h in hits)
              if hits else "Us baare me kuch yaad nahi mila, Sir.")
        return True
    if any(w in s for w in ("status briefing", "din ka summary", "poora status",
                             "chronos")):
        speak(opening_briefing(with_news=False))
        return True
    if any(w in s for w in ("aage kya karu", "aage kya karun", "suggestion do")):
        hour = datetime.now().hour
        if hour >= 23 or hour < 5:
            speak("Raat bahut ho gayi hai, Sir. So jao, kal briefing dunga.")
        elif _pc_mode == "padhai":
            speak("Padhai mode chal raha hai, Sir. 25 minute ka timer lagau?")
        else:
            speak("Sab shaant hai, Sir. Gaana chalau, padhai mode lagau, "
                  "ya kuch search karu?")
        return True
    sec = parse_timer_seconds(raw)
    if sec > 0:
        def _done():
            time.sleep(sec)
            speak("Timer khatm ho gaya, Sir!")
        _timer_thread = _threading.Thread(target=_done, daemon=True)
        _timer_thread.start()
        speak(f"{sec // 60} minute {sec % 60} second ka timer laga diya, Sir."
              if sec >= 60 else f"{sec} second ka timer laga diya, Sir.")
        return True
    act = media_action(raw)
    if act:
        speak(media_key_pc(act))
        return True
    if any(w in s for w in ("network audit", "network check", "ports batao",
                             "connection batao", "internet hai")):
        speak(network_audit())
        return True
    if any(w in s for w in ("process list", "process batao", "kaunsi app chal",
                             "running process")):
        speak(process_list_text())
        return True
    m = re.match(r"(?:process band karo|process kill karo|kill process)\s+(.+)$", s)
    if m:
        speak(kill_process(m.group(1).strip(), confirm))
        return True
    if any(w in s for w in ("git status", "repo status", "git batao")):
        speak(git_status_text())
        return True
    if any(w in s for w in ("clipboard saaf", "clipboard clear")):
        speak(clipboard_clear_pc())
        return True
    m = re.match(r"(?:file delete karo|file mitao|delete file)\s+(.+)$", s)
    if m:
        speak(file_delete_pc(m.group(1).strip(), confirm))
        return True
    if any(w in s for w in ("undo karo", "file wapas", "undo delete")):
        speak(file_undo_pc())
        return True
    preset = iot_preset(raw)
    if preset:
        speak(iot_preset_pc(preset))
        return True
    m = re.search(r"(?:voice intensity|voice warp|awaaz gehri)\s*(\d{1,3})?", s)
    if m and any(w in s for w in ("voice", "awaaz", "warp")):
        val = int(m.group(1)) if m.group(1) else 75
        val = max(0, min(100, val))
        save_config_update({"voice_intensity": val})
        speak(f"Voice intensity {val} kar di, Sir. Awaaz utni gehri sunegi "
              "(pyttsx3 me pitch control nahi hota, rate dheere kar diya hai).")
        return True
    if any(w in s for w in ("test voice", "awaaz test", "voice test")):
        speak("Main JARVIS hoon, Sir. Mujhe Mexo ne banaya hai.")
        return True
    return False


def media_key_pc(action):
    try:
        if sys.platform.startswith("win"):
            import ctypes
            codes = {"next": 0xB0, "previous": 0xB1, "pause": 0xB3, "play": 0xB3}
            ctypes.windll.user32.keybd_event(codes[action], 0, 0, 0)
            ctypes.windll.user32.keybd_event(codes[action], 0, 2, 0)
            return {"next": "Agla gaana", "previous": "Pichhla gaana",
                    "pause": "Music rok/chala diya",
                    "play": "Music chala/rok diya"}[action] + ", Sir."
        return "Media key sirf Windows par chalegi, Sir."
    except Exception as e:
        return f"Media key nahi chali, Sir: {e}"


def clipboard_clear_pc():
    try:
        import pyperclip
        pyperclip.copy("")
        return "Clipboard saaf kar diya, Sir."
    except Exception:
        return "Clipboard saaf karne ke liye pip install pyperclip karo, Sir."


def _find_file_pc(query):
    roots = [Path.home() / "Downloads", Path.home() / "Documents",
             Path.home() / "Desktop", HERE]
    for root in roots:
        if not root.exists():
            continue
        for p in root.rglob("*"):
            if query.lower() in p.name.lower() and p.is_file():
                return p
    return None


def file_delete_pc(query, confirm):
    global _file_undo
    target = _find_file_pc(query)
    if target is None:
        return f"'{query}' naam ki file Downloads/Documents/Desktop me nahi mili, Sir."
    if not confirm(f"File delete karun, Sir? {target} (haan/yes likho)"):
        return "Theek hai Sir, kuch delete nahi kiya."
    trash = HERE / ".jarvis_trash"
    trash.mkdir(exist_ok=True)
    dest = trash / target.name
    try:
        shutil.move(str(target), str(dest))
        _file_undo = (dest, target)
        return "File delete kar di, Sir. 'Undo karo' bolne par wapas le aaunga."
    except Exception as e:
        return f"Delete nahi ho paya, Sir: {e}"


def file_undo_pc():
    global _file_undo
    if not _file_undo or not _file_undo[0].exists():
        return "Undo karne ke liye kuch nahi hai, Sir."
    try:
        shutil.move(str(_file_undo[0]), str(_file_undo[1]))
        name = _file_undo[1].name
        _file_undo = None
        return f"File wapas le aaya, Sir: {name}"
    except Exception as e:
        return f"Undo nahi ho paya, Sir: {e}"


def iot_preset_pc(preset):
    url = str(load_config().get("iot_webhook", "")).strip()
    if not url:
        return ("Room preset ke liye config.json me iot_webhook URL dalna hoga, "
                "Sir. Bina setup ke jhootha 'ho gaya' nahi bolunga.")
    try:
        req = urllib.request.Request(
            url, data=json.dumps({"preset": preset,
                                  "source": "mexo-jarvis"}).encode(),
            headers={"Content-Type": "application/json"}, method="POST")
        with urllib.request.urlopen(req, timeout=5) as resp:
            if 200 <= resp.status < 300:
                return f"{preset} preset lag gaya, Sir."
            return f"Preset nahi laga, Sir. Server ne {resp.status} diya."
    except Exception as e:
        return f"Preset nahi bheja gaya, Sir: {e}"



def classify_route(raw: str) -> str:
    """'[OFFLINE]' ya '[ONLINE]' — API lagegi ya nahi."""
    s = _normalize_cmd(raw)
    if not s or greeting_reply(s) or creator_reply(s):
        return "[OFFLINE]"
    padded = " " + s + " "

    def has(*words):
        return any(w in padded for w in words)

    if (pc_mode_for(s) or parse_timer_seconds(s) > 0 or media_action(s)
            or iot_preset(s) or s.startswith("recall ")
            or has("recall karo", "status briefing", "din ka summary",
                   "aage kya karu", "network audit", "network check",
                   "process list", "process band", "git status",
                   "clipboard saaf", "file delete", "undo karo",
                   "voice intensity", "voice warp", "test voice",
                   "kaunsa mode", "mode kya hai")):
        return "[OFFLINE]"
    if has("yaad rakho", "yaad rakhna", "kya yaad hai", "meri yaadein",
           "bhool jao", "saari yaad", "shortcut", "routine", "tasks",
           "task list", "provider status", "kaunsa provider",
           "remote dashboard", "dashboard chalao", "hud style",
           "hud color", "hud colour", "accent", "live voice", "live mode",
           "live band", "wake word", "push to talk", "mic mode",
           "madad", "help", "kya kar sakte", "system info",
           "system status", "cpu ram", "battery", "pc status",
           "exit", "quit", "band ho jao", "shutdown", "pc band",
           "computer band", "laptop band", "restart", "sleep", "lock",
           "time", "samay", "kitne baje", "baj rahe", "date", "tareekh",
           "tarikh", "aaj ka din", "din kya"):
        return "[OFFLINE]"
    if has("briefing", "subah ki report", "morning report",
           "din ki shuruaat"):
        return "[ONLINE]" if has("news", "khabar", "mausam", "weather",
                                  "latest") else "[OFFLINE]"
    if "clipboard" in s or "copy kiya" in s:
        return "[ONLINE]" if has("summarize", "summary", "translate",
                                  "anuvad", "correct", "theek karo",
                                  "grammar", "samjhao", "explain") \
            else "[OFFLINE]"
    if "youtube" in s or has("gaana chalao", "gana chalao", "song chalao"):
        return "[OFFLINE]"
    if has("kholo", "khol do", "open karo", "open kar do", "chalao",
           "chala do", "start karo", "band karo") and not has(
               "samjhao", "explain", "research", "summarize", "analyze"):
        return "[OFFLINE]"
    if has("latest", "news", "khabar", "headlines", "mausam", "weather",
           "score", "price", "daam", "bhav", "research", "khoj karo",
           "summarize", "summary", "translate", "anuvad", "samjhao",
           "explain", "code banao", "code likho", "program banao",
           "script banao", "screen dekho", "screen par kya",
           "screen pe kya", "screenshot", "camera dekho", "webcam",
           "file analyze", "analyze", "ye file samjhao",
           "attached file", "google search", "search karke",
           "online dekho", "likh do", "essay", "kahani sunao",
           "joke sunao"):
        return "[ONLINE]"
    if has("kya hai", "kya hota", "kaun hai", "kaun tha", "kab hua",
           "kahan hai", "kyun", "kaise kaam", "kaise banta", "matlab kya",
           "meaning", "definition", "who is", "what is", "when did",
           "where is", "why", "how does", "how to"):
        return "[ONLINE]"
    return "[ONLINE]"



def handle(cmd: str, confirm) -> bool:
    """Command chalao. False return = band karo (exit)."""
    raw = cmd.strip()
    if not raw:
        return True
    global _last_emotion, _custom_depth, _route_tag
    _last_emotion = detect_emotion(raw)
    _route_tag = classify_route(raw)
    _creator = creator_reply(raw)
    if _creator:
        speak(_creator)
        return True
    _greeting = greeting_reply(raw)
    if _greeting:
        speak(_greeting)
        return True
    if handle_v5(raw, confirm):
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
    if any(w in low for w in ("clipboard", "copy kiya hua")) and not any(
            w in low for w in ("summarize", "summary", "translate", "anuvad",
                               "correct", "theek karo", "grammar", "samjhao",
                               "explain")):
        speak(clipboard_reply())
        return True
    if low == "battery" or any(w in low for w in ("system info", "system information", "system status",
                               "cpu ram", "cpu usage", "ram kitni", "battery kitni",
                               "battery status", "battery check", "battery batao",
                               "pc ki halat", "pc status")):
        speak(system_info())
        return True

    # ---- v3 commands ----
    if any(w in low for w in ("custom command add", "shortcut banao",
                               "custom shortcut add")):
        rest = re.sub(r"^.*?(?:custom command add|shortcut banao|"
                      r"custom shortcut add)\s*", "", raw_cmd, flags=re.I)
        if "=" in rest:
            trigger, command = rest.split("=", 1)
            speak(save_custom_command(trigger, command))
        elif " to " in rest.lower():
            trigger, command = re.split(r"\s+to\s+", rest, maxsplit=1, flags=re.I)
            speak(save_custom_command(trigger, command))
        else:
            speak("Aise bolo, Sir: custom command add study mode = "
                  "youtube pe lofi search karo")
        return True
    if any(w in low for w in ("custom commands", "mere shortcut", "shortcut list",
                               "plugin list", "plugins")):
        speak(custom_commands_text())
        return True
    if any(w in low for w in ("briefing", "subah ki report", "morning report",
                               "din ki shuruaat")):
        text = opening_briefing(with_news=any(w in low for w in ("news", "khabar", "mausam", "weather", "latest")))
        if _briefing_hook is not None:
            try:
                _briefing_hook(text)
            except Exception:
                pass
        speak(text)
        return True
    m = re.match(r"(?:deep research|research karo|research|khoj karo)\b\s*[:,-]?\s*(.*)$",
                 raw_cmd, re.I)
    if m and m.group(1).strip():
        topic = m.group(1).strip()
        task_id = start_background_task(
            f"Deep research: {topic}", lambda: deep_research(topic))
        speak(f"Deep research background me shuru kar diya, Sir (task #{task_id}). "
              f"Ho jane par bata dunga; 'task {task_id} result' se report milegi.")
        return True
    if low in ("tasks", "task list", "background tasks", "mere tasks"):
        speak(tasks_text())
        return True
    m = re.match(r"task\s+(\d+)(?:\s+result|\s+status)?$", low)
    if m:
        speak(task_result_text(int(m.group(1))))
        return True
    if any(w in low for w in ("routine add", "routine banao", "reminder set",
                               "yaad dilana", "har roz", "daily routine")):
        speak(add_routine(raw_cmd))
        return True
    if low in ("routines", "routine list", "mere routines", "reminders"):
        speak(routines_text())
        return True
    m = re.match(r"(?:routine delete|routine hatao|reminder delete)\s+(.+)$",
                 raw_cmd, re.I)
    if m:
        speak(delete_routine(m.group(1)))
        return True
    m = re.match(r"(?:routine toggle|routine on|routine off|routine band|"
                 r"routine chalu)\s+(.+)$", raw_cmd, re.I)
    if m:
        speak(toggle_routine(m.group(1)))
        return True
    if "clipboard" in low or "copy kiya" in low:
        if any(w in low for w in ("summarize", "summary", "sankshep")):
            speak(clipboard_action("summarize"))
            return True
        if any(w in low for w in ("translate", "anuvad")):
            speak(clipboard_action("translate"))
            return True
        if any(w in low for w in ("correct", "theek karo", "grammar")):
            speak(clipboard_action("correct"))
            return True
        if any(w in low for w in ("samjhao", "explain")):
            speak(clipboard_action("explain"))
            return True
    m = re.search(r"(?:file|folder|image|photo)\s+(?:analyze|analyse|samjhao|"
                  r"check karo|padho)\s+(.+)$", raw_cmd, re.I)
    if not m:
        m = re.search(r"(?:analyze|analyse)\s+(?:file|folder|image|photo)?\s*(.+)$",
                      raw_cmd, re.I)
    if m and any(w in low for w in ("file", "folder", "image", "photo", "analyze")):
        target = m.group(1).strip().strip('"\'')
        instruction = ""
        if " : " in target:
            target, instruction = [x.strip() for x in target.split(" : ", 1)]
        speak("File dekh raha hoon, Sir...")
        speak(analyze_path(target, instruction))
        return True
    if any(w in low for w in ("attached file", "attach ki hui", "ye file samjhao",
                               "is file ko samjhao", "attachment analyze")):
        if not _attached_path:
            speak("Abhi koi file attach nahi hai, Sir. HUD me Attach button dabao "
                  "ya bolo: file analyze <path>")
        else:
            speak(analyze_path(_attached_path, raw_cmd))
        return True
    if any(w in low for w in ("camera dekho", "webcam dekho", "camera par kya",
                               "meri photo lo", "camera check")):
        speak("Camera dekh raha hoon, Sir...")
        speak(describe_camera(raw_cmd))
        return True
    if any(w in low for w in ("code banao", "code likho", "code helper",
                               "program banao", "script banao")):
        request = re.sub(r"^(code banao|code likho|code helper|program banao|"
                         r"script banao)\b\s*[:,-]?\s*", "", raw_cmd, flags=re.I)
        speak(code_helper(request or raw_cmd, confirm))
        return True
    if any(w in low for w in ("mausam", "weather", "aaj ki news", "latest news",
                               "khabar batao", "headlines", "price kya",
                               "daam kya", "bhav kya", "aaj ka score",
                               "latest price", "share price", "gold price",
                               "sone ka bhav")):
        speak("Latest jaankari search kar raha hoon, Sir...")
        speak(ask_search(raw_cmd + "\nShort jawab do, date/time aur sources ke saath.",
                         max_tokens=900))
        return True
    if any(w in low for w in ("remote dashboard", "remote chalao",
                               "dashboard chalao", "phone se control")):
        if any(w in low for w in ("band", "stop", "off")):
            speak(stop_remote_dashboard())
        elif any(w in low for w in ("status", "kya hai")):
            speak(remote_status_text())
        else:
            speak(start_remote_dashboard())
        return True
    m = re.search(r"(?:accent|hud color|hud colour|rang)\s+"
                  r"(crimson|cyan|amber|green|laal|neela|peela|hara)", low)
    if m:
        accent = {"laal": "crimson", "neela": "cyan", "peela": "amber",
                  "hara": "green"}.get(m.group(1), m.group(1))
        save_config_update({"hud_accent": accent})
        speak(f"HUD accent {accent} kar diya, Sir. HUD dobara kholne par poora "
              "rang badal jayega; chal rahe HUD me button se turant badlega.")
        return True
    m = re.search(r"(?:hud style|style)\s+(reactor|face|chehra)", low)
    if m:
        style = "face" if m.group(1) in ("face", "chehra") else "reactor"
        save_config_update({"hud_style": style})
        speak(f"HUD style {style} kar diya, Sir.")
        return True
    if any(w in low for w in ("provider status", "kaunsa provider",
                               "provider batao")):
        speak(f"Abhi provider {provider_name()} hai, Sir. Gemini key "
              f"{'set hai' if load_api_key() else 'set nahi hai'}. "
              "OpenAI-compatible ke liye config.json me base_url/model aur "
              "OPENAI_COMPATIBLE_API_KEY environment variable rakho.")
        return True
    if "provider" in low and any(w in low for w in ("openai", "compatible")):
        save_config_update({"provider": "openai_compatible"})
        speak("Provider OpenAI-compatible kar diya, Sir. Base URL/model/key "
              "config me set hona chahiye, warna jawab nahi aayega.")
        return True
    if "provider" in low and "gemini" in low:
        save_config_update({"provider": "gemini"})
        speak("Provider Gemini kar diya, Sir.")
        return True
    if any(w in low for w in ("live band", "live voice band", "live mode band")):
        speak(stop_live_voice())
        return True
    if any(w in low for w in ("live voice chalu", "live voice start",
                               "live mode chalu", "realtime voice",
                               "gemini live chalu")):
        speak(start_live_voice())
        return True
    if any(w in low for w in ("live mode", "gemini live", "sophon", "higgs",
                               "voice status", "awaaz status")):
        speak(live_status_text())
        return True
    if any(w in low for w in ("wake word", "push to talk", "mic mode")):
        speak("Push-to-talk HUD ke Mic button aur --voice mode me hai, Sir. "
              "Wake-word ke liye 'python jarvis_pc.py --wake' chalao; ye "
              "SpeechRecognition se 'Jarvis' sunta hai, offline/low-power "
              "wake-word nahi hai aur internet lag sakta hai.")
        return True

    if any(w in s for w in (" exit ", " band ho jao", " bye ", " quit ", " ruk jao")):
        speak("Theek hai Sir, main band ho raha hoon. Phir milenge.")
        return False

    if any(w in s for w in (" madad ", " help ", " kya kar sakte")):
        speak("Main ye kar sakta hoon, Sir: app ya website kholna (\"Chrome kholo\"), "
              "Google/YouTube search, file ya folder kholna (\"Downloads kholo\"), "
              "time/date batana, baatein yaad rakhna (\"yaad rakho ...\", "
              "\"kya yaad hai\"), screen dekhna (\"screen dekho\"), "
              "clipboard padhna/summarize/translate/correct, system info, "
              "briefing, deep research <topic> (background task), routines/"
              "reminders, file analyze <path>, camera dekho, code banao "
              "(save confirmation ke baad), weather/news/price latest search, "
              "custom commands, remote dashboard (PIN, default band), "
              "PC lock/sleep/restart/shutdown (pehle poochh kar), "
              "aur Gemini/provider key ho to koi bhi sawaal ka jawab.")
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

    custom = load_custom_commands().get(low)
    if custom and _custom_depth < 3:
        if is_sensitive_command(custom):
            speak("Ye custom command safety ke karan blocked hai, Sir.")
            return True
        _custom_depth += 1
        try:
            return handle(custom, confirm)
        finally:
            _custom_depth -= 1

    # General sawaal -> Gemini/provider (streaming: clause aate hi bolo)
    spoken = []
    def _clause(text):
        spoken.append(text)
        speak(text)
    answer = ask_ai(raw, on_clause=_clause)
    if not spoken:
        speak(answer)
    return True


def text_confirm(question: str) -> bool:
    try:
        ans = input(f"JARVIS: {question} ").strip().lower()
    except EOFError:
        return False
    return ans in ("haan", "han", "ha", "yes", "y", "ok", "kar do", "karo")


def listen_once(timeout: int = 8) -> str:
    """Push-to-talk ek baar suno. Na mile to khaali string."""
    if sr is None:
        return ""
    recognizer = sr.Recognizer()
    try:
        with sr.Microphone() as source:
            recognizer.adjust_for_ambient_noise(source, duration=0.4)
            audio = recognizer.listen(source, timeout=timeout, phrase_time_limit=15)
        return recognizer.recognize_google(audio, language="hi-IN").strip()
    except Exception:
        return ""


def run_text_mode() -> None:
    warm_up()
    start_routine_scheduler()
    maybe_start_remote_from_config()
    speak("JARVIS ready hai, Sir. Created by Mexo. Command likho, band karne ke liye 'exit' likho.")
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
    start_routine_scheduler()
    maybe_start_remote_from_config()
    speak("JARVIS voice mode ready hai, Sir. Created by Mexo. Enter dabao, phir bolo.")
    while True:
        try:
            input("Enter dabao aur bolo (band karne ke liye Ctrl+C)... ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        print("Sun raha hoon...")
        cmd = listen_once()
        if not cmd:
            speak("Samajh nahi aaya, Sir. Dobara bolo.")
            continue
        print(f"You: {cmd}")
        if not handle(cmd, text_confirm):
            break


def run_wake_mode() -> None:
    """Optional wake-word: 'Jarvis' sunne par agla command sunta hai.
    Ye offline/low-power wake-word nahi hai; SpeechRecognition + internet
    lag sakta hai. Mic hamesha sunta hai, isliye sirf apni marzi se chalao."""
    if sr is None:
        speak("Wake-word ke liye SpeechRecognition install nahi hai, Sir. "
              "pip install SpeechRecognition PyAudio pyttsx3 chalao. "
              "Tab tak text mode chala raha hoon.")
        run_text_mode()
        return
    start_routine_scheduler()
    maybe_start_remote_from_config()
    speak("Wake-word mode ready hai, Sir. 'Jarvis' bolo, phir command bolo. "
          "Band karne ke liye Ctrl+C.")
    while True:
        heard = listen_once(timeout=10)
        if not heard:
            continue
        low = heard.lower()
        if "jarvis" not in low:
            continue
        command = re.sub(r"^.*?jarvis[\s,]*", "", heard, flags=re.I).strip()
        if not command:
            speak("Boliye, Sir.")
            command = listen_once(timeout=10)
        if command:
            print(f"You: {command}")
            if not handle(command, text_confirm):
                break


def run_hud_mode() -> None:
    """Ultron-inspired original HUD: graphite/crimson, 3-column layout.

    Left SYSTEMS gauges + NETWORK sparkline + STATUS + TASKS/ROUTINES,
    center reactor/face + waveform + BRIEFING, right COMMUNICATIONS log +
    COMMAND input/attach/mic/interrupt, header + footer status strip.
    Wahi handle() engine; tkinter/display na mile to text mode fallback.
    """
    try:
        import tkinter as tk
        from tkinter import filedialog, messagebox
        root = tk.Tk()
    except Exception:
        speak("HUD window nahi khuli, Sir (tkinter/display nahi mila). "
              "Text mode chala raha hoon.")
        run_text_mode()
        return

    ACCENTS = {"crimson": "#dc2626", "cyan": "#22d3ee",
               "amber": "#f59e0b", "green": "#22c55e"}
    BG, PANEL, PANEL2 = "#0b0b0d", "#151518", "#1c1c20"
    TEXT, MUTED, BORDER = "#e5e7eb", "#9ca3af", "#2b2b31"
    state = {"angle": 0.0, "busy": False, "listening": False,
             "accent": hud_accent(), "style": hud_style(),
             "net_history": [], "prev_net": None, "metrics": {}}
    accent_widgets = []  # (widget, option) — accent badalne par update

    def accent() -> str:
        return ACCENTS[state["accent"]]

    root.title(f"Mexo {assistant_name()} — HUD")
    root.geometry("1380x840")
    root.minsize(1080, 680)
    root.configure(bg=BG)
    root.grid_rowconfigure(1, weight=1)
    root.grid_columnconfigure(0, weight=1)

    def label(parent, text, size=10, bold=False, fg=TEXT, bg=PANEL, **kw):
        w = tk.Label(parent, text=text, bg=bg, fg=fg,
                     font=("Segoe UI", size, "bold" if bold else "normal"), **kw)
        return w

    def panel(parent, title):
        frame = tk.Frame(parent, bg=PANEL, highlightbackground=BORDER,
                         highlightthickness=1)
        head = label(frame, title, 10, True, accent(), PANEL, anchor="w")
        head.pack(fill="x", padx=10, pady=(7, 2))
        accent_widgets.append((head, "fg"))
        return frame

    def button(parent, text, command, primary=False):
        b = tk.Button(parent, text=text, command=command, relief="flat",
                      bg=accent() if primary else PANEL2,
                      fg="white" if primary else TEXT,
                      activebackground=accent(), activeforeground="white",
                      font=("Segoe UI", 10, "bold" if primary else "normal"),
                      padx=10, pady=5, cursor="hand2")
        if primary:
            accent_widgets.append((b, "bg"))
        return b

    # ---------- Header ----------
    header = tk.Frame(root, bg=BG)
    header.grid(row=0, column=0, sticky="ew", padx=14, pady=(10, 6))
    title_lbl = label(header, " ".join(assistant_name().upper()), 20, True,
                      accent(), BG)
    title_lbl.pack(side="left")
    accent_widgets.append((title_lbl, "fg"))
    label(header, "  MEXO SYSTEMS · Created by Mexo", 10, False, MUTED, BG).pack(side="left", pady=(8, 0))
    clock_lbl = label(header, "", 11, False, MUTED, BG)
    clock_lbl.pack(side="right", padx=(10, 0))
    state_chip = label(header, " ● READY ", 10, True, "white", accent())
    state_chip.pack(side="right")
    accent_widgets.append((state_chip, "bg"))

    # ---------- Main 3 columns ----------
    main = tk.Frame(root, bg=BG)
    main.grid(row=1, column=0, sticky="nsew", padx=14)
    main.grid_rowconfigure(0, weight=1)
    main.grid_columnconfigure(0, weight=0, minsize=300)
    main.grid_columnconfigure(1, weight=1, minsize=420)
    main.grid_columnconfigure(2, weight=0, minsize=390)

    left = tk.Frame(main, bg=BG)
    left.grid(row=0, column=0, sticky="nsew", padx=(0, 10))
    center = tk.Frame(main, bg=BG)
    center.grid(row=0, column=1, sticky="nsew")
    right = tk.Frame(main, bg=BG)
    right.grid(row=0, column=2, sticky="nsew", padx=(10, 0))
    for col in (left, center, right):
        col.grid_columnconfigure(0, weight=1)

    # Left: SYSTEMS gauges
    systems = panel(left, "SYSTEMS")
    systems.grid(row=0, column=0, sticky="ew")
    gauge_canvas = tk.Canvas(systems, height=168, bg=PANEL, highlightthickness=0)
    gauge_canvas.pack(fill="x", padx=8, pady=(0, 8))

    network = panel(left, "NETWORK")
    network.grid(row=1, column=0, sticky="ew", pady=(10, 0))
    net_canvas = tk.Canvas(network, height=64, bg=PANEL, highlightthickness=0)
    net_canvas.pack(fill="x", padx=8)
    net_lbl = label(network, "↓ --   ↑ --", 9, False, MUTED, PANEL)
    net_lbl.pack(anchor="w", padx=10, pady=(0, 7))

    status_panel = panel(left, "STATUS")
    status_panel.grid(row=2, column=0, sticky="ew", pady=(10, 0))
    status_rows = {}
    for key in ("Uptime", "Processes", "Platform", "Engine", "Voice", "Battery"):
        row = tk.Frame(status_panel, bg=PANEL)
        row.pack(fill="x", padx=10, pady=1)
        label(row, key.upper(), 8, True, MUTED, PANEL).pack(side="left")
        val = label(row, "--", 9, False, TEXT, PANEL)
        val.pack(side="right")
        status_rows[key] = val
    tk.Frame(status_panel, bg=PANEL, height=6).pack()

    tasks_panel = panel(left, "TASKS / ROUTINES")
    tasks_panel.grid(row=3, column=0, sticky="nsew", pady=(10, 0))
    left.grid_rowconfigure(3, weight=1)
    task_list = tk.Listbox(tasks_panel, bg=PANEL2, fg=TEXT, relief="flat",
                           font=("Segoe UI", 9), height=8,
                           selectbackground=accent(), highlightthickness=0)
    task_list.pack(fill="both", expand=True, padx=8, pady=(2, 6))
    accent_widgets.append((task_list, "selectbackground"))
    task_btns = tk.Frame(tasks_panel, bg=PANEL)
    task_btns.pack(fill="x", padx=8, pady=(0, 8))

    # Center: reactor/face + state + waveform + briefing
    core_panel = panel(center, "CORE")
    core_panel.grid(row=0, column=0, sticky="nsew")
    center.grid_rowconfigure(0, weight=1)
    core_canvas = tk.Canvas(core_panel, bg=PANEL, highlightthickness=0)
    core_canvas.pack(fill="both", expand=True, padx=8, pady=4)
    core_state = label(core_panel, "Ready, Sir", 12, True, accent(), PANEL)
    core_state.pack()
    accent_widgets.append((core_state, "fg"))
    wave_canvas = tk.Canvas(core_panel, height=54, bg=PANEL, highlightthickness=0)
    wave_canvas.pack(fill="x", padx=8, pady=(2, 8))

    briefing_panel = panel(center, "BRIEFING")
    briefing_panel.grid(row=1, column=0, sticky="ew", pady=(10, 0))
    briefing_text = tk.Text(briefing_panel, bg=PANEL, fg=TEXT, wrap="word",
                            height=7, font=("Segoe UI", 10), relief="flat",
                            padx=10, pady=6, state="disabled")
    briefing_text.pack(fill="x", padx=4, pady=(0, 4))
    briefing_btns = tk.Frame(briefing_panel, bg=PANEL)
    briefing_btns.pack(fill="x", padx=8, pady=(0, 8))

    # Right: COMMUNICATIONS + COMMAND
    comm_panel = panel(right, "COMMUNICATIONS")
    comm_panel.grid(row=0, column=0, sticky="nsew")
    right.grid_rowconfigure(0, weight=1)
    log = tk.Text(comm_panel, bg=PANEL, fg=TEXT, wrap="word",
                  font=("Segoe UI", 10), relief="flat", padx=10, pady=8,
                  state="disabled")
    log.tag_configure("you", foreground=accent())
    log.tag_configure("jarvis", foreground=TEXT)
    log.pack(fill="both", expand=True, padx=4, pady=(0, 6))

    cmd_panel = panel(right, "COMMAND")
    cmd_panel.grid(row=1, column=0, sticky="ew", pady=(10, 0))
    entry = tk.Entry(cmd_panel, bg=PANEL2, fg=TEXT, insertbackground=accent(),
                     font=("Segoe UI", 12), relief="flat")
    entry.pack(fill="x", padx=10, pady=(4, 8), ipady=8)
    accent_widgets.append((entry, "insertbackground"))
    attach_lbl = label(cmd_panel, "Koi file attach nahi hai", 8, False, MUTED, PANEL)
    attach_lbl.pack(anchor="w", padx=10)
    cmd_btns = tk.Frame(cmd_panel, bg=PANEL)
    cmd_btns.pack(fill="x", padx=8, pady=(4, 4))
    style_btns = tk.Frame(cmd_panel, bg=PANEL)
    style_btns.pack(fill="x", padx=8, pady=(0, 8))

    # ---------- Footer ----------
    footer = tk.Frame(root, bg=PANEL, highlightbackground=BORDER,
                      highlightthickness=1)
    footer.grid(row=2, column=0, sticky="ew", padx=14, pady=(10, 12))
    foot_left = label(footer, "● LOCAL ENGINE READY", 8, True, accent(), PANEL)
    foot_left.pack(side="left", padx=10, pady=5)
    accent_widgets.append((foot_left, "fg"))
    foot_mid = label(footer, "", 8, False, MUTED, PANEL)
    foot_mid.pack(side="left", padx=10)
    foot_right = label(footer, "", 8, False, MUTED, PANEL)
    foot_right.pack(side="right", padx=10)

    out_q: "queue.Queue" = queue.Queue()
    briefing_q: "queue.Queue" = queue.Queue()
    confirm_q: "queue.Queue" = queue.Queue()
    done_q: "queue.Queue" = queue.Queue()
    metrics_q: "queue.Queue" = queue.Queue()

    def set_state(text: str, chip: str) -> None:
        core_state.configure(text=text)
        state_chip.configure(text=f" ● {chip} ")

    def append_log(who: str, text: str) -> None:
        log.configure(state="normal")
        log.insert("end", f"{who}: {text}\n", "you" if who == "You" else "jarvis")
        log.see("end")
        log.configure(state="disabled")

    def set_briefing(text: str) -> None:
        briefing_text.configure(state="normal")
        briefing_text.delete("1.0", "end")
        briefing_text.insert("end", text)
        briefing_text.configure(state="disabled")

    def refresh_tasks() -> None:
        task_list.delete(0, "end")
        with _TASKS_LOCK:
            tasks = list(TASKS)
        for t in tasks[-8:]:
            task_list.insert("end", f"Task #{t['id']} [{t['status']}] {t['title']}")
        routines = load_routines()
        if routines:
            task_list.insert("end", "— Routines —")
            for i, r in enumerate(routines, 1):
                task_list.insert("end", f"R{i}. {routine_label(r)}")
        if not tasks and not routines:
            task_list.insert("end", "Koi task/routine nahi hai")
            task_list.insert("end", "Bolo: briefing / deep research <topic>")

    def hud_confirm(question: str) -> bool:
        event = threading.Event()
        answer = [False]
        confirm_q.put((question, event, answer))
        event.wait(timeout=180)
        return bool(answer[0])

    def worker(cmd: str) -> None:
        try:
            keep = handle(cmd, hud_confirm)
        except Exception as e:
            speak(f"Kuch gadbad ho gayi, Sir: {e}")
            keep = True
        done_q.put(keep)

    def submit_cmd(cmd: str) -> None:
        cmd = cmd.strip()
        if not cmd:
            return
        if state["busy"]:
            set_state("Pehle wala kaam chal raha hai, Sir...", "BUSY")
            return
        append_log("You", cmd)
        state["busy"] = True
        set_state("Soch raha hoon, Sir...", "THINKING")
        threading.Thread(target=worker, args=(cmd,), daemon=True).start()

    def submit(_event=None) -> None:
        cmd = entry.get().strip()
        entry.delete(0, "end")
        submit_cmd(cmd)

    def attach_file() -> None:
        global _attached_path
        path = filedialog.askopenfilename(title="JARVIS ke liye file chuno")
        if not path:
            folder = filedialog.askdirectory(title="Ya folder chuno")
            path = folder or ""
        if path:
            _attached_path = path
            attach_lbl.configure(text=f"Attach: {Path(path).name}")
            append_log("JARVIS", f"File attach ho gayi, Sir: {path}. "
                                 "Analyze dabao ya sawaal likho.")

    def analyze_attached() -> None:
        if not _attached_path:
            attach_file()
        if _attached_path:
            question = entry.get().strip()
            entry.delete(0, "end")
            submit_cmd(f"file analyze {_attached_path}"
                       + (f" : {question}" if question else ""))

    def mic_once() -> None:
        if state["listening"] or state["busy"]:
            return
        if sr is None:
            append_log("JARVIS", "Mic ke liye SpeechRecognition/PyAudio chahiye, "
                                 "Sir: pip install SpeechRecognition PyAudio")
            return
        state["listening"] = True
        set_state("Sun raha hoon, Sir...", "LISTENING")

        def _listen():
            heard = listen_once()
            root.after(0, lambda: _mic_done(heard))

        threading.Thread(target=_listen, daemon=True).start()

    def _mic_done(heard: str) -> None:
        state["listening"] = False
        if heard:
            submit_cmd(heard)
        else:
            set_state("Samajh nahi aaya, Sir. Dobara bolo.", "READY")

    def interrupt() -> None:
        stop_tts()
        set_state("Rok diya, Sir.", "READY")
        append_log("JARVIS", "Awaaz rok di, Sir.")

    def cycle_accent() -> None:
        order = ["crimson", "cyan", "amber", "green"]
        state["accent"] = order[(order.index(state["accent"]) + 1) % len(order)]
        save_config_update({"hud_accent": state["accent"]})
        for widget, option in accent_widgets:
            try:
                widget.configure(**{option: accent()})
            except Exception:
                pass
        log.tag_configure("you", foreground=accent())
        append_log("JARVIS", f"HUD accent {state['accent']} ho gaya, Sir.")

    def cycle_style() -> None:
        state["style"] = "face" if state["style"] == "reactor" else "reactor"
        save_config_update({"hud_style": state["style"]})
        append_log("JARVIS", f"HUD style {state['style']} ho gaya, Sir.")

    def selected_routine_index():
        selection = task_list.curselection()
        if not selection:
            return None
        text = task_list.get(selection[0])
        m = re.match(r"R(\d+)\.", text)
        return int(m.group(1)) if m else None

    button(task_btns, "Refresh", refresh_tasks).pack(side="left", padx=(0, 6))
    button(task_btns, "Routine +", lambda: (
        entry.delete(0, "end"),
        entry.insert(0, "routine add daily 7:00 am "),
        entry.focus_set())).pack(side="left", padx=(0, 6))
    button(task_btns, "Toggle", lambda: (
        submit_cmd(f"routine toggle {selected_routine_index()}")
        if selected_routine_index() else None)).pack(side="left", padx=(0, 6))
    button(task_btns, "Delete", lambda: (
        submit_cmd(f"routine delete {selected_routine_index()}")
        if selected_routine_index() else None)).pack(side="left")

    button(briefing_btns, "Briefing", lambda: submit_cmd("briefing"),
           primary=True).pack(side="left", padx=(0, 6))
    button(briefing_btns, "Research", lambda: (
        entry.delete(0, "end"), entry.insert(0, "deep research "),
        entry.focus_set())).pack(side="left", padx=(0, 6))
    button(briefing_btns, "Tasks", lambda: submit_cmd("tasks")).pack(side="left")

    button(cmd_btns, "Attach", attach_file).pack(side="left", padx=(0, 6))
    button(cmd_btns, "Analyze", analyze_attached).pack(side="left", padx=(0, 6))
    button(cmd_btns, "🎤 Mic", mic_once).pack(side="left", padx=(0, 6))
    button(cmd_btns, "Interrupt", interrupt).pack(side="left", padx=(0, 6))
    button(cmd_btns, "Send", submit, primary=True).pack(side="right")
    button(style_btns, "Accent", cycle_accent).pack(side="left", padx=(0, 6))
    button(style_btns, "Reactor/Face", cycle_style).pack(side="left", padx=(0, 6))
    button(style_btns, "LIVE", lambda: submit_cmd("live voice chalu karo")).pack(
        side="left", padx=(0, 6))
    button(style_btns, "Remote", lambda: submit_cmd("remote dashboard status")).pack(
        side="left")
    entry.bind("<Return>", submit)
    entry.focus_set()

    def draw_gauges() -> None:
        canvas = gauge_canvas
        canvas.delete("all")
        width = max(240, canvas.winfo_width())
        metrics = state["metrics"]
        rows = [("CPU", metrics.get("cpu"), "%"),
                ("RAM", metrics.get("ram"), "%"),
                ("GPU", metrics.get("gpu"), "%"),
                ("TEMP", metrics.get("temp"), "°C")]
        y = 14
        for name, value, unit in rows:
            canvas.create_text(8, y + 8, text=name, anchor="w", fill=MUTED,
                               font=("Segoe UI", 9, "bold"))
            shown = "--" if value is None else f"{value:.0f}{unit}"
            canvas.create_text(width - 8, y + 8, text=shown, anchor="e",
                               fill=TEXT, font=("Segoe UI", 10, "bold"))
            x0, x1 = 58, width - 58
            canvas.create_rectangle(x0, y, x1, y + 16, fill=PANEL2, outline=BORDER)
            if value is not None:
                frac = max(0.0, min(1.0, float(value) / 100.0))
                canvas.create_rectangle(x0, y, x0 + (x1 - x0) * frac, y + 16,
                                        fill=accent(), outline="")
            y += 40

    def draw_network() -> None:
        canvas = net_canvas
        canvas.delete("all")
        width = max(240, canvas.winfo_width())
        height = 64
        history = state["net_history"][-40:]
        canvas.create_line(0, height - 8, width, height - 8, fill=BORDER)
        if len(history) >= 2:
            peak = max(max(history), 1024.0)
            points = []
            for i, value in enumerate(history):
                x = 6 + i * (width - 12) / max(1, len(history) - 1)
                y = height - 10 - (value / peak) * (height - 22)
                points += [x, y]
            canvas.create_line(*points, fill=accent(), width=2, smooth=True)

    def draw_core() -> None:
        canvas = core_canvas
        canvas.delete("all")
        width = max(320, canvas.winfo_width())
        height = max(260, canvas.winfo_height())
        cx, cy = width / 2, height / 2
        radius = min(width, height) * 0.36
        a = state["angle"]
        pulse = 5 * math.sin(time.time() * 2.4)
        if state["style"] == "face":
            canvas.create_oval(cx - radius, cy - radius * 1.08,
                               cx + radius, cy + radius * 1.08,
                               fill=PANEL2, outline=accent(), width=3)
            eye_y = cy - radius * 0.28
            blink = 2 if int(time.time() * 2) % 9 == 0 else 9
            for dx in (-radius * 0.36, radius * 0.36):
                canvas.create_oval(cx + dx - 13, eye_y - blink,
                                   cx + dx + 13, eye_y + blink,
                                   fill=accent(), outline="")
            mouth = radius * (0.42 if state["busy"] or state["listening"] else 0.30)
            canvas.create_arc(cx - mouth, cy + radius * 0.12,
                              cx + mouth, cy + radius * 0.72,
                              start=205, extent=130, style="arc",
                              outline=accent(), width=4)
            canvas.create_text(cx, cy + radius * 1.28, text=assistant_name().upper(),
                               fill=MUTED, font=("Segoe UI", 10, "bold"))
        else:
            for frac, start, extent, width_px, colour in (
                    (1.0, a, 105, 6, accent()),
                    (1.0, a + 180, 105, 6, "#7f1d1d" if state["accent"] == "crimson" else BORDER),
                    (0.80, -a, 150, 4, BORDER),
                    (0.80, -a + 180, 150, 4, accent()),
                    (0.58, a * 1.7, 80, 4, accent()),
                    (0.58, a * 1.7 + 180, 80, 4, BORDER)):
                r = radius * frac + pulse
                canvas.create_arc(cx - r, cy - r, cx + r, cy + r,
                                  start=start, extent=extent, style="arc",
                                  width=width_px, outline=colour)
            core = radius * 0.30 + pulse / 2
            canvas.create_oval(cx - core, cy - core, cx + core, cy + core,
                               fill=PANEL2, outline=accent(), width=2)
            canvas.create_text(cx, cy, text=assistant_name()[:1].upper(),
                               fill=accent(), font=("Segoe UI", 30, "bold"))
        # tick marks
        for i in range(36):
            ang = math.radians(i * 10 + a * 0.25)
            r0, r1 = radius * 1.12, radius * (1.20 if i % 3 == 0 else 1.16)
            canvas.create_line(cx + r0 * math.cos(ang), cy + r0 * math.sin(ang),
                               cx + r1 * math.cos(ang), cy + r1 * math.sin(ang),
                               fill=BORDER, width=1)

    def draw_wave() -> None:
        canvas = wave_canvas
        canvas.delete("all")
        width = max(320, canvas.winfo_width())
        height = 54
        active = state["busy"] or state["listening"]
        bars = 56
        for i in range(bars):
            x = 8 + i * (width - 16) / bars
            amp = (0.75 if active else 0.28) * abs(
                math.sin(time.time() * 5 + i * 0.65)) + 0.08
            half = amp * (height / 2 - 4)
            canvas.create_line(x, height / 2 - half, x, height / 2 + half,
                               fill=accent() if active else BORDER, width=3)

    def animate() -> None:
        state["angle"] = (state["angle"] + (6 if state["busy"] else 2)) % 360
        draw_core()
        draw_wave()
        root.after(50, animate)

    def metrics_worker() -> None:
        while True:
            try:
                metrics_q.put(collect_metrics(state["prev_net"]))
            except Exception:
                pass
            time.sleep(2)

    def poll() -> None:
        try:
            while True:
                append_log("JARVIS", out_q.get_nowait())
        except queue.Empty:
            pass
        try:
            while True:
                set_briefing(briefing_q.get_nowait())
        except queue.Empty:
            pass
        try:
            while True:
                question, event, answer = confirm_q.get_nowait()
                answer[0] = messagebox.askyesno(
                    f"{assistant_name()} — confirmation", question, parent=root)
                event.set()
        except queue.Empty:
            pass
        try:
            while True:
                metrics = metrics_q.get_nowait()
                state["metrics"] = metrics
                state["prev_net"] = metrics.get("net_total")
                state["net_history"].append(
                    metrics.get("net_down", 0) + metrics.get("net_up", 0))
                state["net_history"] = state["net_history"][-40:]
                draw_gauges()
                draw_network()
                net_lbl.configure(
                    text=f"↓ {_fmt_rate(metrics.get('net_down', 0))}   "
                         f"↑ {_fmt_rate(metrics.get('net_up', 0))}"
                         + ("" if psutil is not None else "  (psutil nahi hai)"))
                status_rows["Uptime"].configure(text=_fmt_uptime(metrics.get("uptime")))
                status_rows["Processes"].configure(
                    text=str(metrics.get("processes") or "--"))
                status_rows["Platform"].configure(
                    text=f"{platform.system()} {platform.release()}")
                status_rows["Engine"].configure(
                    text=f"{provider_name()} / {_cached_model() or DEFAULT_MODEL}")
                voice = ("Higgs " + str(_higgs_settings().get("voice") or "murdock")
                         if _higgs_settings().get("enabled")
                         else voice_preset())
                status_rows["Voice"].configure(text=voice)
                battery = metrics.get("battery")
                status_rows["Battery"].configure(
                    text="--" if battery is None else f"{battery:.0f}%")
                foot_mid.configure(
                    text=f"Provider: {provider_name()} · Voice: {voice} · "
                         f"Accent: {state['accent']} · Style: {state['style']}")
        except queue.Empty:
            pass
        try:
            keep = done_q.get_nowait()
            state["busy"] = False
            refresh_tasks()
            if keep:
                set_state("Ready, Sir", "READY")
            else:
                set_state("Band ho raha hoon, Sir...", "OFFLINE")
                root.after(900, root.destroy)
                return
        except queue.Empty:
            pass
        now = datetime.now()
        clock_lbl.configure(text=now.strftime("%A, %d %B %Y · %I:%M:%S %p"))
        foot_right.configure(
            text=f"{now.strftime('%I:%M %p')} · Remote: "
                 f"{'ON' if _remote_server is not None else 'OFF'}")
        root.after(250, poll)

    def task_refresh_loop() -> None:
        refresh_tasks()
        root.after(4000, task_refresh_loop)

    global _briefing_hook
    set_output_hook(out_q.put)
    _briefing_hook = briefing_q.put
    warm_up()
    start_routine_scheduler()
    maybe_start_remote_from_config()
    set_briefing(local_briefing())
    refresh_tasks()
    append_log("JARVIS", "HUD ready hai, Sir. Command likho ya Mic dabao. "
                         "Try: briefing, deep research AI, routine add daily "
                         "7:00 am exercise, file analyze, live mode status.")
    threading.Thread(target=metrics_worker, daemon=True).start()
    animate()
    poll()
    task_refresh_loop()
    try:
        root.mainloop()
    finally:
        set_output_hook(None)
        _briefing_hook = None



if __name__ == "__main__":
    args = sys.argv[1:]
    if any(a in args for a in ("--help", "-h", "help")) and len(args) == 1:
        print(__doc__)
        print("Usage: python jarvis_pc.py [--hud|--voice|--wake] "
              "[--command \"system info\"]")
    elif "--command" in args:
        idx = args.index("--command")
        command = " ".join(args[idx + 1:]).strip()
        start_routine_scheduler()
        handle(command or "help", text_confirm)
    elif "--hud" in args:
        run_hud_mode()
    elif "--wake" in args:
        run_wake_mode()
    elif "--voice" in args:
        run_voice_mode()
    else:
        run_text_mode()
