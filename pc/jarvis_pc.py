#!/usr/bin/env python3
"""
Mexo JARVIS for PC (Windows first, Linux/macOS par bhi basic commands chalte hain).

- Text mode hamesha chalta hai:  python jarvis_pc.py
- HUD mode (dark window):        python jarvis_pc.py --hud
  (tkinter Python ke saath aata hai; na mile to text mode khul jayega)
- Voice mode (optional):        python jarvis_pc.py --voice
  (pip install SpeechRecognition PyAudio pyttsx3 chahiye; na ho to text mode)

v6 PC: Ultron HUD (robotic face, laal rings, side telemetry, SYSTEM
  ON/OFF button, "There are no strings on me"), screen dekho + kami batao,
  screenshot bole hue folder me save, WhatsApp/Telegram Web message
  (confirm pakka, draft clipboard / pyautogui auto-type), zip/video/pdf/
  docx gehra read, improvement list (IMPROVEMENTS.md), Hey Ultron wake +
  system ON/OFF, awaaz badlo/gehri/normal/warp, schedule post
  (Telegram bot ho to channel par asal post). Call feature PC par nahi
  hota — phone/WhatsApp call auto nahi lag sakti (README dekho).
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
- Memory (permanent, local): "yaad rakho <baat>" / "kya yaad hai" /
  "recall karo <...>" / "meri pasand kya hai" / "mera college kaunsa hai" /
  "kal kya baat hui thi" / "yaad bhool jao <...>" / "saari yaad mita do"
  (confirm ke saath) / "memory on/off karo" / "memory export karo" /
  "memory import karo <path>" — har baat-cheet, seekhi baat (naam/college/
  pasand/time khud note), routine, schedule, improvement aur teachable
  command isi folder ki files me save rehte hain, restart ke baad bhi.
  Password/OTP/API key kabhi save nahi hota.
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
    print(f"{character_display_name()} {_route_tag}: {text}")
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
            want_female = is_female_character()
            for voice in _tts_engine.getProperty("voices"):
                name = (voice.name or "").lower()
                female_voice = any(x in name for x in
                                   ("female", "zira", "heera", "kalpana", "priya"))
                male_voice = any(x in name for x in ("male", "david", "ravi")) \
                    and not female_voice
                if (want_female and female_voice) or (not want_female and male_voice):
                    _tts_engine.setProperty("voice", voice.id)
                    break
        base_rate = 175 if is_female_character() else {
            "ultron": 150, "jarvis": 165, "normal": 180}.get(voice_preset(), 150)
        try:
            intensity = int(load_config().get("voice_intensity", 75))
        except Exception:
            intensity = 75
        # warp zyada = dheere/gehri feel (pyttsx3 me pitch nahi hota)
        base_rate = max(90, base_rate - int((intensity - 50) * 0.4))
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


# ---------------- v7 Dual Character (female first) ----------------
def character() -> str:
    c = str(load_config().get("character", "female")).strip().lower()
    return "male" if c in ("male", "jarvis", "ultron") else "female"


def is_female_character() -> bool:
    return character() == "female"


def female_name() -> str:
    name = str(load_config().get("female_name") or "").strip()
    return "Zeno" if not name or name.lower() == "love" else name  # purana default migration


def character_display_name() -> str:
    return female_name() if is_female_character() else "ULTRON"


def parse_character_switch(raw: str):
    s = " " + re.sub(r"[?.!,]", " ", str(raw).lower()).strip() + " "
    s = re.sub(r"\s+", " ", s)
    if any(x in s for x in (" character badlo ", " character badal ",
                            " switch character ", " dusra character ")):
        return "toggle"
    if not any(x in s for x in (" bulao ", " bula ", " badlo ", " badal ",
                                " switch ", " lao ", " aao ", " character ")):
        return None
    if any(x in s for x in (" " + female_name().lower() + " ", " miss mexo ", " zeno ",
                            " miss ", " female ", " ladki ")):
        return "female"
    if any(x in s for x in (" jarvis ", " ultron ", " male ", " ladka ")):
        return "male"
    return None


def care_reply(raw: str):
    s = str(raw).lower()
    if any(x in s for x in ("thak gaya", "thak gayi", "bahut thak", "tired")):
        return ("Mexo, aap bahut thak gaye ho. Thoda aaram kar lo, paani pi lo. "
                "Main yahin hu aapke paas, koi jaldi nahi hai.")
    if any(x in s for x in ("udaas", "sad hu", "man nahi lag", "akela lag", "lonely")):
        return ("Mexo, udaas mat ho. Main hu na aapke saath. "
                "Batao kya hua, main sun rahi hu.")
    if any(x in s for x in ("bimar", "bimaar", "bukhar", "fever", "sir dard", "tabiyat")):
        return ("Mexo, apna khayal rakho. Dawai li aapne? Paani piyo aur aaram karo, "
                "main yaad dila dungi.")
    if any(x in s for x in ("khana nahi khaya", "bhookh", "khana khaya")):
        return "Mexo, khana time par kha lena. Aapki sehat sabse pehle hai."
    if any(x in s for x in ("neend nahi", "so nahi pa", "jaag raha")):
        return "Mexo, phone side me rakho aur aankhein band karo. Good night, sweet dreams."
    if any(x in s for x in ("miss you", "yaad aa rahi", "kaisi ho")):
        return "Main bilkul theek hu, Mexo. Aapki bahut care karti hu. Aap batao, din kaisa raha?"
    if "good morning" in s:
        return "Good morning Mexo. Chai pi li? Aaj ka din aapka bahut achha jaye."
    if any(x in s for x in ("good night", "sone ja", "so raha")):
        return "Good night Mexo. Aaram se so jao, kal subah milte hain."
    if any(x in s for x in ("tension", "pareshan", "stress", "dar lag")):
        return "Mexo, tension mat lo. Mujhe aap par poora bharosa hai, main madad karungi."
    return None


def switch_character(target: str) -> str:
    if target == "toggle":
        target = "male" if is_female_character() else "female"
    save_config_update({"character": target})
    if target == "female":
        return (f"Main aa gayi, Mexo. Main {female_name()} hu, "
                "aapki care karne wali. Batao, kya karna hai?")
    return "ULTRON online hai, Sir. Mexo ka system taiyaar hai. Boliye, kya karna hai?"


def hud_accent() -> str:
    accent = str(load_config().get("hud_accent", "crimson")).strip().lower()
    return accent if accent in ("crimson", "cyan", "amber", "green") else "crimson"


def hud_style() -> str:
    style = str(load_config().get("hud_style", "face")).strip().lower()
    return style if style in ("reactor", "face") else "face"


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


# ---------------- Permanent memory (local memory.json) ----------------
# Format v2: {"version": 2, "memories": [text...],
#             "facts": [{text, kind, ts, source}...],
#             "history": [{ts, user, jarvis}...]}
# Purana format bhi chalta hai: sirf list ["..."] ya {"memories": [...]}.
# "memories" list v2 me bhi rakhi hai taaki purana reader / phone import
# use padh sake. Routine/schedule/improvement/teachable apni-apni file me
# permanent hain (routines.json, scheduled_posts.json, improvements.json,
# custom_commands.json) aur recall/export me sab ek saath aate hain.
# Password/OTP/API key kabhi save nahi hota — is_secret_text() guard
# remember, auto-seekhna, history, import aur export sab par laga hai.

MEMORY_FILE = HERE / "memory.json"
_ORIGINAL_HERE = HERE
_MEMORY_HISTORY_MAX = 400
_memory_lock = threading.Lock()
# Asal chat session (text/voice/wake/HUD/remote/--command) me ON hota hai:
# tab har baat-cheet history me save hoti hai aur baat-cheet se naam/
# college/pasand/time wali baat khud note hoti hai. Sirf module import ya
# test call par file nahi banti.
_memory_session_active = False


def _activate_memory_session() -> None:
    global _memory_session_active
    _memory_session_active = True


def _store_path(file_global, filename: str) -> Path:
    """Store file ka path. HERE badla ho (test/portable folder) aur file
    global purani jagah par ho to naye HERE ke andar wali file use karo."""
    path = Path(file_global)
    if HERE != _ORIGINAL_HERE and path.parent == _ORIGINAL_HERE:
        return HERE / filename
    return path


def _memory_path() -> Path:
    if is_female_character():
        return _store_path(HERE / "female_memory.json", "female_memory.json")
    return _store_path(MEMORY_FILE, "memory.json")


# ----- Secret guard: password/OTP/API key kabhi save nahi -----

_SECRET_KEYWORD = re.compile(
    r"\b(password|passwd|passcode|otp|one[- ]time\s+(?:password|code)|"
    r"api[- ]?key|secret[- ]?key|access[- ]?token|auth[- ]?token|"
    r"private[- ]?key|pin\s*code|atm\s*pin|upi\s*pin|cvv|aadhaar|aadhar)\b",
    re.I)
_SECRET_VALUE = re.compile(
    r"(AIza[0-9A-Za-z_\-]{20,}|sk-[A-Za-z0-9_\-]{16,}|"
    r"gh[pousr]_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9\-]{10,}|"
    r"AKIA[0-9A-Z]{16}|-----BEGIN [A-Z ]*PRIVATE KEY-----|"
    r"\beyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{5,}\b)")
_SECRET_STOP_WORDS = {
    "hai", "hain", "kya", "badalna", "badlo", "badal", "bhool", "gaya",
    "gayi", "yaad", "nahi", "mat", "batao", "bata", "chahiye", "karna",
    "karo", "kar", "rakho", "save", "note", "likho", "do", "de", "mera",
    "meri", "mere", "ka", "ki", "ke", "ko", "me", "mein", "par", "se",
    "aur", "bhi", "please", "sir", "jarvis", "kal", "aaj", "parso",
    "subah", "shaam", "sham", "raat", "abhi", "jaldi", "turant", "aaya",
    "aayi", "aata", "lagao", "lagana", "dalna", "dalo", "manager",
    "field", "button", "show", "hide", "install", "kaise", "kyun",
    "scam", "safe", "rakhna", "rakh", "ho", "hoga", "tha", "thi",
}


def is_secret_text(text) -> bool:
    """True = isme password/OTP/API key jaisi secret cheez hai, save mat karo.
    Sirf zikr ('password badalna hai') secret nahi hai; keyword ke saath
    asal value ho ('mera password abc123 hai', 'otp 482913') to secret hai.
    Bina keyword wali key-jaisi string (AIza..., sk-..., lambi random key,
    card number) bhi pakdi jati hai."""
    t = " ".join(str(text).split())
    if not t:
        return False
    if _SECRET_VALUE.search(t):
        return True
    m = _SECRET_KEYWORD.search(t)
    if m:
        rest = t[m.end():].strip(" :=-")
        words = [w.strip(".,!?\"'").lower() for w in rest.split() if w.strip()]
        if [w for w in words if w and w not in _SECRET_STOP_WORDS]:
            return True
        before = t[:m.start()]
        if re.search(r"\b(?=[A-Za-z0-9@#$_.\-]*\d)"
                     r"(?=[A-Za-z0-9@#$_.\-]*[A-Za-z])[A-Za-z0-9@#$_.\-]{6,}\b",
                     before):
            return True
    if re.search(r"\b(?:code|otp|pin)\b[^0-9]{0,12}\d{4,8}\b", t, re.I):
        return True
    if re.search(r"\b\d{13,19}\b", re.sub(r"[ \-]", "", t)):
        return True
    for tok in t.split():
        tok = tok.strip(".,:;!?\"'")
        if (len(tok) >= 32 and re.fullmatch(r"[A-Za-z0-9_\-+/=]+", tok)
                and any(c.isdigit() for c in tok)
                and any(c.isalpha() for c in tok)):
            return True
    return False


def _has_secret_value(text) -> bool:
    """Asal secret value hai (sirf zikr nahi)? Aisi baat API ko bhi nahi
    jati — offline hi rok di jati hai."""
    t = " ".join(str(text).split())
    if _SECRET_VALUE.search(t):
        return True
    if re.search(r"\b(?:code|otp|pin)\b[^0-9]{0,12}\d{4,8}\b", t, re.I):
        return True
    m = _SECRET_KEYWORD.search(t)
    if m:
        for tok in t[m.end():].strip(" :=-").split():
            tok = tok.strip(".,!?\"'")
            if tok.lower() in _SECRET_STOP_WORDS:
                continue
            if any(c.isdigit() for c in tok) or "@" in tok or len(tok) >= 10:
                return True
    return False


_SECRET_REFUSAL = ("Password/OTP/API key wali baat main memory me save nahi "
                   "karta, Sir — safety ke liye. Ye sirf apne paas rakho.")


# ----- Store load/save (atomic write, purana format bhi chalta hai) -----

def _empty_store() -> dict:
    return {"version": 2, "memories": [], "facts": [], "history": []}


def _fact_from(item, default_kind: str = "fact", default_source: str = "user"):
    if isinstance(item, dict):
        text = str(item.get("text") or item.get("fact") or item.get("note")
                   or item.get("content") or item.get("memory") or "").strip()
        if not text:
            return None
        return {"text": " ".join(text.split()),
                "kind": str(item.get("kind") or item.get("type")
                            or default_kind),
                "ts": str(item.get("ts") or item.get("time")
                          or item.get("date") or ""),
                "source": str(item.get("source") or default_source)}
    text = " ".join(str(item).split()).strip()
    if not text:
        return None
    return {"text": text, "kind": default_kind, "ts": "",
            "source": default_source}


def _history_from(item):
    if not isinstance(item, dict):
        return None
    user = str(item.get("user") or item.get("you")
               or item.get("question") or "").strip()
    jarvis = str(item.get("jarvis") or item.get("assistant")
                 or item.get("reply") or item.get("answer") or "").strip()
    if not user and not jarvis:
        return None
    if is_secret_text(user):
        return None
    if is_secret_text(jarvis):
        jarvis = "[jawab me secret jaisi cheez thi — save nahi ki]"
    return {"ts": str(item.get("ts") or item.get("time")
                      or item.get("date") or ""),
            "user": user, "jarvis": jarvis}


def _load_store() -> dict:
    path = _memory_path()
    try:
        raw = path.read_text(encoding="utf-8")
    except Exception:
        return _empty_store()
    try:
        data = json.loads(raw)
    except Exception:
        # Kharab file kho na jaye: ek backup rakh lo, phir khaali se shuru.
        try:
            bak = path.parent / (path.name + ".bak")
            if not bak.exists():
                bak.write_text(raw, encoding="utf-8")
        except Exception:
            pass
        return _empty_store()
    store = _empty_store()
    if isinstance(data, list):
        fact_items, hist_items = data, []
    elif isinstance(data, dict):
        fact_items = []
        for key in ("facts", "memories", "items", "notes"):
            if isinstance(data.get(key), list):
                fact_items += data[key]
        hist_items = []
        for key in ("history", "conversation", "chat"):
            if isinstance(data.get(key), list):
                hist_items = data[key]
                break
    else:
        return store
    seen = set()
    for item in fact_items:
        fact = _fact_from(item)
        if (fact and fact["text"].lower() not in seen
                and not is_secret_text(fact["text"])):
            seen.add(fact["text"].lower())
            store["facts"].append(fact)
    for item in hist_items:
        entry = _history_from(item)
        if entry:
            store["history"].append(entry)
    store["history"] = store["history"][-_MEMORY_HISTORY_MAX:]
    store["memories"] = [f["text"] for f in store["facts"]]
    return store


def _save_store(store: dict) -> bool:
    store = dict(store)
    store["version"] = 2
    store["facts"] = [f for f in store.get("facts", [])
                      if not is_secret_text(f.get("text", ""))]
    store["memories"] = [f["text"] for f in store["facts"]]
    store["history"] = [h for h in store.get("history", [])
                        if not is_secret_text(h.get("user", ""))]
    store["history"] = store["history"][-_MEMORY_HISTORY_MAX:]
    path = _memory_path()
    try:
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.parent / (path.name + ".tmp")
        with open(tmp, "w", encoding="utf-8") as fh:
            fh.write(json.dumps(store, ensure_ascii=False, indent=2))
            fh.flush()
            os.fsync(fh.fileno())
        os.replace(tmp, path)  # atomic: beech me band ho to purani file bachi
        return True
    except Exception:
        return False


def load_memory() -> list:
    """Yaad rakhi baatein list me (purana API, waisa hi)."""
    return [f["text"] for f in _load_store()["facts"]]


def load_facts() -> list:
    return _load_store()["facts"]


def load_history() -> list:
    return _load_store()["history"]


def save_memory(items: list, clear_history: bool = False) -> bool:
    with _memory_lock:
        store = _load_store()
        old = {f["text"].lower(): f for f in store["facts"]}
        facts, seen = [], set()
        for item in items or []:
            fact = _fact_from(item)
            if (fact and fact["text"].lower() not in seen
                    and not is_secret_text(fact["text"])):
                seen.add(fact["text"].lower())
                facts.append(old.get(fact["text"].lower(), fact))
        store["facts"] = facts
        if clear_history:
            store["history"] = []
        return _save_store(store)


# ----- Memory ON/OFF (config.json: "memory_enabled") -----

def memory_enabled() -> bool:
    val = load_config().get("memory_enabled", True)
    if isinstance(val, str):
        return val.strip().lower() not in ("false", "off", "no", "0", "band")
    return bool(val)


def set_memory_enabled(on: bool) -> bool:
    return save_config_update({"memory_enabled": bool(on)})


def memory_status_text() -> str:
    store = _load_store()
    state = "ON" if memory_enabled() else "OFF"
    return (f"Memory {state} hai, Sir. {len(store['facts'])} baatein yaad "
            f"hain, {len(store['history'])} baat-cheet save hai. "
            f"File: {_memory_path()}"
            + ("" if memory_enabled() else
               "\nOFF me nayi baat save nahi hoti aur purani yaad Gemini "
               "ko nahi jati; 'memory on karo' se wapas chalu hogi."))


# ----- Baat note karna / bhoolna -----

_SINGLE_KINDS = {"name", "nickname", "college", "city", "course", "school"}


def _classify_fact(text: str) -> str:
    low = str(text).lower()
    if "pasand" in low or "favourite" in low or "favorite" in low:
        return "preference"
    if "college" in low or "institute" in low or "university" in low:
        return "college"
    if "mera naam" in low or "my name" in low:
        return "name"
    if re.search(r"\b(baje|roz|har roz|exam|birthday|janmdin|class)\b", low):
        return "time"
    return "fact"


def add_fact(text: str, kind: str = "fact", source: str = "user"):
    """Ek baat permanent memory me. (added, reason) return karta hai.
    Naam/college jaisi ek-hi-value wali baat nayi aane par purani badal
    jati hai, taaki recall me purana jawab na aaye."""
    text = " ".join(str(text).split()).strip(" .")
    if not text:
        return False, "empty"
    if is_secret_text(text):
        return False, "secret"
    if not memory_enabled():
        return False, "off"
    with _memory_lock:
        store = _load_store()
        if any(f["text"].lower() == text.lower() for f in store["facts"]):
            return False, "duplicate"
        if kind in _SINGLE_KINDS:
            store["facts"] = [f for f in store["facts"]
                              if f.get("kind") != kind]
        store["facts"].append({
            "text": text, "kind": kind,
            "ts": datetime.now().isoformat(timespec="seconds"),
            "source": source})
        if not _save_store(store):
            return False, "save-failed"
    return True, "saved"


def remember(text: str) -> str:
    text = " ".join(str(text).split()).strip(" .")
    if not text:
        return "Kya yaad rakhun, Sir? Bolo: yaad rakho <baat>."
    if is_secret_text(text):
        return _SECRET_REFUSAL
    if not memory_enabled():
        return ("Memory OFF hai, Sir, isliye kuch save nahi kiya. "
                "'memory on karo' bolo, phir yaad rakhunga.")
    added, reason = add_fact(text, kind=_classify_fact(text), source="user")
    if reason == "duplicate":
        return f'Ye pehle se yaad hai, Sir: "{text}"'
    if not added:
        return "Yaad save nahi ho payi, Sir. Folder me likhne ki permission check karo."
    return (f'Yaad rakh liya, Sir: "{text}" '
            f'(kul {len(load_memory())} baatein yaad hain)')


def recall_memory() -> str:
    store = _load_store()
    items = [f["text"] for f in store["facts"]]
    if not items and not store["history"]:
        return ("Abhi kuch yaad nahi hai, Sir. "
                "Bolo: yaad rakho <baat>, main yaad rakh lunga. "
                "Baat-cheet me naam/college/pasand bataoge to khud note "
                "kar lunga.")
    lines = [f"Mujhe ye {len(items)} baatein yaad hain, Sir:"]
    lines += [f"{i}. {x}" for i, x in enumerate(items, 1)]
    extra = []
    if store["history"]:
        extra.append(f"{len(store['history'])} baat-cheet")
    try:
        if load_routines():
            extra.append(f"{len(load_routines())} routine")
        if load_custom_commands():
            extra.append(f"{len(load_custom_commands())} shortcut")
        if load_improvements():
            extra.append(f"{len(load_improvements())} improvement")
        if load_scheduled_posts():
            extra.append(f"{len(load_scheduled_posts())} scheduled post")
    except Exception:
        pass
    if extra:
        lines.append("Saath me save hai: " + ", ".join(extra) + ".")
    lines.append("Memory " + ("ON" if memory_enabled() else "OFF") + " hai.")
    return "\n".join(lines)


def forget_memory(query: str) -> str:
    query = " ".join(str(query).split()).strip(" .")
    if not query:
        return "Kya bhoolun, Sir? Bolo: yaad bhool jao <baat>."
    with _memory_lock:
        store = _load_store()
        kept = [f for f in store["facts"]
                if query.lower() not in f["text"].lower()]
        removed = [f for f in store["facts"]
                   if query.lower() in f["text"].lower()]
        # Baat-cheet history se bhi woh baat hatao, warna wahan bachi rahegi.
        hist_kept = [h for h in store["history"]
                      if query.lower() not in h.get("user", "").lower()
                      and query.lower() not in h.get("jarvis", "").lower()]
        hist_removed = len(store["history"]) - len(hist_kept)
        if not removed and not hist_removed:
            return (f'"{query}" se milti koi yaad nahi mili, Sir. '
                    '"kya yaad hai" bol ke list dekho.')
        store["facts"], store["history"] = kept, hist_kept
        if not _save_store(store):
            return "Yaad mitayi nahi ja saki, Sir. Folder permission check karo."
    return ("Bhool gaya, Sir: "
            + ("; ".join(f'"{f["text"]}"' for f in removed)
               or f'"{query}" wali baat-cheet')
            + f" (ab {len(kept)} baatein yaad hain)")


def clear_memory() -> str:
    store = _load_store()
    count, hist = len(store["facts"]), len(store["history"])
    if not save_memory([], clear_history=True):
        return "Yaad mitayi nahi ja saki, Sir. Folder permission check karo."
    return (f"Saari yaad mita di, Sir ({count} baatein aur {hist} "
            "baat-cheet gayi). Routine/shortcut/improvement alag hain, "
            "woh nahi mite.")


def _memory_context() -> str:
    """Gemini ke liye yaadon ka chhota context (aakhri 50, ~4000 chars tak).
    Memory OFF ho to kuch nahi jata."""
    if not memory_enabled():
        return ""
    items = load_memory()[-50:]
    if not items:
        return ""
    text = "\n".join(f"- {x}" for x in items)
    return ("\nUser ke baare me yaad rakhi baatein (sirf relevant ho tabhi use karo, "
            "bina poochhe mat dohrao):\n" + text[:4000])


# ----- Khud seekhna: baat-cheet se naam/college/pasand/time note -----

def extract_facts(text: str) -> list:
    """Baat-cheet se seekhne layak baatein [(kind, text)...]. Sawaal,
    command aur secret se kuch nahi seekhta."""
    raw = " ".join(str(text).split()).strip()
    low = raw.lower()
    if not raw or len(raw) > 300 or is_secret_text(raw):
        return []
    if any(q in low for q in ("yaad hai kya", "kya yaad hai",
                               "recall karo")):
        return []
    if low.startswith(("jab main", "custom command", "improvement",
                       "yaad bhool", "bhool jao", "saari yaad",
                       "yaad rakho", "yaad rakhna", "remember",
                       "memory ", "recall")):
        return []
    out = []

    def add(kind, txt):
        txt = " ".join(str(txt).split()).strip(" .,!?")
        if txt and len(txt) <= 180 and (kind, txt) not in out:
            out.append((kind, txt))

    def clean_value(v):
        v = " ".join(str(v).split()).strip(" .,!?")
        if not v or v.lower().split()[0] in (
                "kya", "kaun", "kaunsa", "kaunsi", "konsa", "konsi", "kab",
                "kahan", "kyun", "kaise", "search", "batao", "kholo",
                "chalao", "karo", "hai", "nahi"):
            return ""
        return v

    m = re.search(r"(?:mera naam|my name is)\s+([A-Za-z][A-Za-z .'-]{0,40}?)"
                  r"(?:\s+hai|\s+hoon|\s+hun|[.,!]|$)", raw, re.I)
    if m and clean_value(m.group(1)):
        add("name", f"Mera naam {clean_value(m.group(1))} hai")
    m = re.search(r"mujhe\s+([A-Za-z][\w .'-]{0,30}?)\s+"
                  r"(?:bulao|bulana|kaho)\b", raw, re.I)
    if m and clean_value(m.group(1)):
        add("nickname", f"Mujhe {clean_value(m.group(1))} bulana hai")
    m = re.search(r"mera college\s+(.+?)(?:\s+hai|[.,!]|$)", raw, re.I)
    if m and clean_value(m.group(1)):
        add("college", f"Mera college {clean_value(m.group(1))} hai")
    else:
        m = re.search(r"main\s+(.+?)\s+(college|institute|university)\s+"
                      r"me(?:in)?\s+(?:padhta|padhti|padh raha|padh rahi)",
                      raw, re.I)
        if m and clean_value(m.group(1)):
            add("college", f"Mera college {clean_value(m.group(1))} "
                           f"{m.group(2)} hai")
        else:
            m = re.search(r"i study at\s+(.+?)(?:[.,!]|$)", raw, re.I)
            if m and clean_value(m.group(1)):
                add("college", f"Mera college {clean_value(m.group(1))} hai")
    m = re.search(r"mera (?:sheher|shahar|city)\s+(.+?)(?:\s+hai|[.,!]|$)",
                  raw, re.I)
    if m and clean_value(m.group(1)):
        add("city", f"Mera sheher {clean_value(m.group(1))} hai")
    else:
        m = re.search(r"main\s+([A-Za-z][A-Za-z .'-]{1,30}?)\s+me(?:in)?\s+"
                      r"(?:rehta|rehti|rahta)\s+(?:hoon|hun|hu)\b", raw, re.I)
        if m and clean_value(m.group(1)):
            add("city", f"Main {clean_value(m.group(1))} me rehta hoon")
    if (re.search(r"\b(btech|b\.tech|mtech|bca|mca|bsc|b\.sc|msc)\b", low)
            and any(w in low for w in ("padh", "course", "student", "karta",
                                       "kar raha", "kar rahi"))):
        add("course", (raw.rstrip(".")[:1].upper() + raw.rstrip(".")[1:]))
    m = re.search(r"mujhe\s+(.+?)\s+pasand\s+(nahi\s+)?(hai|hain)\b",
                  raw, re.I)
    if m and clean_value(m.group(1)):
        add("preference", f"Mujhe {clean_value(m.group(1))} pasand "
                          f"{'nahi ' if m.group(2) else ''}{m.group(3)}")
    m = re.search(r"meri pasand\s+(.+?)(?:\s+hai|[.,!]|$)", raw, re.I)
    if m and clean_value(m.group(1)):
        add("preference", f"Meri pasand {clean_value(m.group(1))} hai")
    m = re.search(r"mera (?:favourite|favorite|pasandeeda)\s+(\w+)\s+"
                  r"(.+?)(?:\s+hai|[.,!]|$)", raw, re.I)
    if m and clean_value(m.group(2)):
        add("preference", f"Mera favourite {m.group(1)} "
                          f"{clean_value(m.group(2))} hai")
    m = re.search(r"\bi (?:like|love)\s+(.+?)(?:[.,!]|$)", raw, re.I)
    if m and clean_value(m.group(1)):
        add("preference", f"Mujhe {clean_value(m.group(1))} pasand hai")
    # Time/routine wali personal baat (command wali nahi)
    personal = any(w in low for w in ("mera", "meri", "main", "mujhe"))
    if personal and not any(w in low for w in (
            "yaad dilana", "reminder", "routine add", "schedule")):
        if (re.search(r"\b(roz|har roz|har din|daily)\b", low)
                and re.search(r"\b(baje|subah|shaam|sham|raat|uthta|uthti|"
                              r"sota|soti|padhta|padhti|exercise|gym|"
                              r"class|khaana|khana)\b", low)):
            add("time", (raw.rstrip(".")[:1].upper() + raw.rstrip(".")[1:]))
        elif (re.search(r"\b(exam|birthday|janmdin|interview|class)\b", low)
              and re.search(r"\b(kal|parso|aaj|monday|tuesday|wednesday|"
                            r"thursday|friday|saturday|sunday|somwar|"
                            r"mangalwar|budhwar|guruwar|shukrawar|"
                            r"shaniwar|raviwar|baje|\d{1,2})\b", low)):
            add("time", (raw.rstrip(".")[:1].upper() + raw.rstrip(".")[1:]))
    return out


def auto_learn(text: str) -> list:
    """Baat-cheet se seekhi nayi baatein save karo; nayi baaton ki list."""
    if not memory_enabled() or is_secret_text(text):
        return []
    learned = []
    for kind, fact_text in extract_facts(text):
        added, _reason = add_fact(fact_text, kind=kind, source="auto")
        if added:
            learned.append(fact_text)
    return learned


def log_conversation(user_text: str, jarvis_text: str = "") -> bool:
    """Har baat-cheet permanent history me (aakhri 400). Secret wali aur
    'bhool jao/saari yaad mita do' wali baat save nahi hoti."""
    if not memory_enabled():
        return False
    user = " ".join(str(user_text).split()).strip()
    if not user or is_secret_text(user):
        return False
    low = user.lower()
    if any(w in low for w in ("saari yaad mita", "saari memory mita",
                               "saari yaad saaf", "yaad bhool jao",
                               "bhool jao", "memory clear", "sab bhool jao")):
        return False
    reply = " ".join(str(jarvis_text).split()).strip()
    if is_secret_text(reply):
        reply = "[jawab me secret jaisi cheez thi — save nahi ki]"
    with _memory_lock:
        store = _load_store()
        entry = {"ts": datetime.now().isoformat(timespec="seconds"),
                 "user": user[:1000], "jarvis": reply[:2000]}
        if (store["history"]
                and store["history"][-1].get("user") == entry["user"]
                and store["history"][-1].get("jarvis") == entry["jarvis"]
                and store["history"][-1].get("ts") == entry["ts"]):
            return False
        store["history"].append(entry)
        return _save_store(store)


# ----- Recall: purani baat-cheet/memory se offline jawab -----

def _recall_corpus() -> list:
    """Facts + routine + shortcut + improvement + schedule — sab yaad."""
    items = list(load_memory())
    try:
        items += [f"Routine: {routine_label(r)}" for r in load_routines()]
    except Exception:
        pass
    try:
        items += [f"Shortcut: jab main bolu {k} to {v}"
                  for k, v in sorted(load_custom_commands().items())]
    except Exception:
        pass
    try:
        items += [f"Improvement: {i.get('text', '')}"
                  for i in load_improvements() if i.get("text")]
    except Exception:
        pass
    try:
        items += [f"Scheduled post: {p.get('platform', '')} "
                  f"{p.get('when', '')} {p.get('caption', '')}"
                  for p in load_scheduled_posts()]
    except Exception:
        pass
    return items


def recall_query(query: str) -> str:
    hits = semantic_recall(query, _recall_corpus(), max_hits=3)
    if hits:
        return "Yaad aaya, Sir:\n" + "\n".join("• " + h for h in hits)
    hist = [h["user"] for h in load_history() if h.get("user")]
    hits = semantic_recall(query, hist, max_hits=3)
    if hits:
        return ("Baat-cheet me ye hua tha, Sir:\n"
                + "\n".join("• " + h for h in hits))
    return "Us baare me kuch yaad nahi mila, Sir."


def history_reply(normalized: str) -> str:
    hist = load_history()
    if not hist:
        return ("Abhi koi baat-cheet save nahi hai, Sir. Memory ON rahe to "
                "har baat-cheet yahin permanent save hoti hai.")
    today = datetime.now().date()
    words = normalized.split()
    target, label = None, ""
    if "kal" in words or "yesterday" in words:
        target, label = today - timedelta(days=1), "Kal"
    elif "parso" in words:
        target, label = today - timedelta(days=2), "Parso"
    elif "aaj" in words or "today" in words:
        target, label = today, "Aaj"

    def day_of(entry):
        try:
            return datetime.fromisoformat(str(entry.get("ts", ""))).date()
        except Exception:
            return None

    def fmt(entry, with_date=False):
        ts = str(entry.get("ts", ""))
        when = (ts[:10] + " " if with_date else "") + ts[11:16]
        line = f"• {when} Tum: {entry.get('user', '')}"
        if entry.get("jarvis"):
            line += f"\n  JARVIS: {entry['jarvis'][:200]}"
        return line

    if target is not None:
        rows = [h for h in hist if day_of(h) == target]
        if not rows:
            last = hist[-1]
            return (f"{label} ki koi baat-cheet save nahi hai, Sir. "
                    f"Aakhri baat-cheet {str(last.get('ts', ''))[:10]} ko "
                    f"hui thi: \"{last.get('user', '')}\"")
        return (f"{label} ye baat-cheet hui thi, Sir "
                f"({len(rows)} baatein):\n"
                + "\n".join(fmt(h) for h in rows[-10:]))
    return ("Pichhli baat-cheet, Sir:\n"
            + "\n".join(fmt(h, with_date=True) for h in hist[-5:]))


def _is_memory_question(s: str) -> bool:
    """Normalized command memory se jawab mangta hai? (offline route)"""
    padded = " " + s + " "
    if any(w in padded for w in (
            " kya yaad hai ", " meri yaadein ", " recall ", " pasand kya ",
            " naam kya ", " college kaunsa ", " college konsa ",
            " college kya ", " kya baat hui ", " baat hui thi ",
            " pichhli baat ", " pichli baat ", " last conversation ",
            " memory status ", " memory export ", " memory import ",
            " memory on ", " memory off ", " memory band ",
            " memory chalu ", " yaad rakhna band ", " yaad rakhna chalu ",
            " memory batao ", " memory dikhao ")):
        return True
    if re.search(r"\b(mera|meri|mere|mujhe)\b.*\b(kya|kaunsa|kaunsi|"
                 r"kaun|kab|kahan)\b.*\b(hai|tha|thi|hain)\b", s):
        return not any(w in padded for w in (
            " pc ", " system ", " battery ", " screen ", " clipboard ",
            " time ", " date ", " mausam ", " news ", " phone kahan "))
    return False


def memory_answer(raw: str) -> str:
    """'meri pasand kya hai' / 'mera college kaunsa hai' / 'kal kya baat
    hui thi' — purani memory se offline jawab."""
    s = _normalize_cmd(raw)
    if any(w in s for w in ("kya baat hui", "baat hui thi", "pichhli baat",
                             "pichli baat", "last conversation")):
        return history_reply(s)
    kind = None
    if any(w in s for w in ("pasand", "favourite", "favorite")):
        kind = "preference"
    elif "naam" in s:
        kind = "name"
    elif "college" in s or "institute" in s:
        kind = "college"
    elif any(w in s for w in ("sheher", "shahar", "rehta", "rehti")):
        kind = "city"
    if kind:
        hits = [f["text"] for f in load_facts() if f.get("kind") == kind]
        if hits:
            return "Yaad hai, Sir:\n" + "\n".join("• " + h for h in hits[-5:])
    hits = semantic_recall(s, _recall_corpus(), max_hits=3)
    if hits:
        return "Yaad hai, Sir:\n" + "\n".join("• " + h for h in hits)
    hist = [h["user"] for h in load_history() if h.get("user")]
    hits = semantic_recall(s, hist, max_hits=3)
    if hits:
        return ("Baat-cheet me ye hua tha, Sir:\n"
                + "\n".join("• " + h for h in hits))
    return ("Is baare me mujhe kuch yaad nahi hai, Sir. Bata do to note "
            "kar lunga — jaise 'mera college ... hai', 'mujhe ... pasand "
            "hai' ya 'yaad rakho ...'.")


# ----- Export / Import (phone-PC sync file se) -----

def _clean_export_items(items) -> list:
    return [x for x in items
            if not is_secret_text(json.dumps(x, ensure_ascii=False))]


def export_memory(path_text: str = "") -> str:
    store = _load_store()
    facts = [f for f in store["facts"] if not is_secret_text(f["text"])]
    data = {
        "app": "Mexo JARVIS", "kind": "memory-export", "version": 2,
        "exported_at": datetime.now().isoformat(timespec="seconds"),
        "device": "pc",
        "memories": [f["text"] for f in facts],
        "facts": facts,
        "history": [h for h in store["history"]
                    if not is_secret_text(h.get("user", ""))],
        "routines": _clean_export_items(load_routines()),
        "custom_commands": {k: v for k, v in load_custom_commands().items()
                            if not is_secret_text(k + " " + v)},
        "improvements": _clean_export_items(load_improvements()),
        "scheduled_posts": _clean_export_items(load_scheduled_posts()),
    }
    path_text = str(path_text or "").strip(" '\"")
    if path_text:
        path = Path(path_text).expanduser()
        if not path.is_absolute():
            path = HERE / path
        if path.suffix.lower() != ".json":
            path = path.with_suffix(".json")
    else:
        path = HERE / ("memory-export-"
                       + datetime.now().strftime("%Y%m%d-%H%M%S") + ".json")
    try:
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.parent / (path.name + ".tmp")
        tmp.write_text(json.dumps(data, ensure_ascii=False, indent=2),
                       encoding="utf-8")
        os.replace(tmp, path)
    except Exception as e:
        return f"Memory export nahi ho payi, Sir: {e}"
    return (f"Memory export ho gayi, Sir: {path}\n"
            f"({len(data['facts'])} baatein, {len(data['history'])} "
            f"baat-cheet, {len(data['routines'])} routine, "
            f"{len(data['custom_commands'])} shortcut, "
            f"{len(data['improvements'])} improvement, "
            f"{len(data['scheduled_posts'])} scheduled post)\n"
            "Ye file phone par bhej kar wahan import kar sakte ho. "
            "Isme tumhari personal baatein hain — kisi aur ko mat bhejo.")


def import_memory(path_text: str) -> str:
    """Dusre device ki export file merge karo. Duplicate nahi banta,
    secret wali entry skip hoti hai, purani yaad mit ti nahi."""
    if not memory_enabled():
        return ("Memory OFF hai, Sir. Pehle 'memory on karo' bolo, "
                "phir import karo.")
    raw_path = str(path_text or "").strip(" '\"")
    if not raw_path:
        return ("Kaunsi file import karun, Sir? Bolo: memory import karo "
                "<file ka path>")
    path = Path(raw_path).expanduser()
    if not path.is_absolute() and not path.exists():
        path = HERE / path
    if not path.exists():
        return (f"Ye file nahi mili, Sir: {path} — sahi path bolo, jaise "
                "'memory import karo memory-export.json' (file isi folder "
                "me rakho to sirf naam chalega).")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return ("File padh nahi paya, Sir. Memory export wali JSON file "
                "honi chahiye.")
    if isinstance(data, list):
        data = {"memories": data}
    if not isinstance(data, dict):
        return "File ka format samajh nahi aaya, Sir. Memory export JSON chahiye."
    added = {"facts": 0, "history": 0, "routines": 0, "shortcuts": 0,
             "improvements": 0, "scheduled": 0}
    skipped_dup = skipped_secret = 0

    fact_items = []
    for key in ("facts", "memories", "items", "notes"):
        if isinstance(data.get(key), list):
            fact_items += data[key]
    hist_items = []
    for key in ("history", "conversation", "chat"):
        if isinstance(data.get(key), list):
            hist_items = data[key]
            break
    with _memory_lock:
        store = _load_store()
        known = {f["text"].lower() for f in store["facts"]}
        for item in fact_items:
            fact = _fact_from(item, default_source="import")
            if not fact:
                continue
            if is_secret_text(fact["text"]):
                skipped_secret += 1
                continue
            if fact["text"].lower() in known:
                skipped_dup += 1
                continue
            known.add(fact["text"].lower())
            store["facts"].append(fact)
            added["facts"] += 1
        known_hist = {(h.get("ts", ""), h.get("user", ""),
                       h.get("jarvis", "")) for h in store["history"]}
        for item in hist_items:
            entry = _history_from(item)
            if not entry:
                if isinstance(item, dict) and is_secret_text(
                        str(item.get("user", ""))):
                    skipped_secret += 1
                continue
            key = (entry["ts"], entry["user"], entry["jarvis"])
            if key in known_hist:
                skipped_dup += 1
                continue
            known_hist.add(key)
            store["history"].append(entry)
            added["history"] += 1
        store["history"].sort(key=lambda h: h.get("ts", ""))
        if not _save_store(store):
            return "Import save nahi ho paya, Sir. Folder permission check karo."

    routines_in = data.get("routines") if isinstance(
        data.get("routines"), list) else []
    if routines_in:
        items = load_routines()
        known_r = {(str(r.get("title", "")).lower(), r.get("kind"),
                    r.get("weekday"), r.get("hour"), r.get("minute"))
                   for r in items}
        for r in routines_in:
            if not isinstance(r, dict) or not r.get("title"):
                continue
            if is_secret_text(json.dumps(r, ensure_ascii=False)):
                skipped_secret += 1
                continue
            key = (str(r["title"]).lower(), r.get("kind"), r.get("weekday"),
                   r.get("hour"), r.get("minute"))
            if key in known_r:
                skipped_dup += 1
                continue
            known_r.add(key)
            items.append(r)
            added["routines"] += 1
        save_routines(items)

    cmds_in = data.get("custom_commands")
    if isinstance(cmds_in, list):
        cmds_in = {str(c["trigger"]).lower(): str(c["command"])
                   for c in cmds_in if isinstance(c, dict)
                   and c.get("trigger") and c.get("command")}
    if isinstance(cmds_in, dict) and cmds_in:
        existing = load_custom_commands()
        file_cmds = {}
        cmd_path = _store_path(CUSTOM_COMMANDS_FILE, "custom_commands.json")
        try:
            raw_cmds = json.loads(cmd_path.read_text(encoding="utf-8"))
            if isinstance(raw_cmds, dict):
                file_cmds = {str(k): str(v) for k, v in raw_cmds.items()}
        except Exception:
            pass
        for trigger, command in cmds_in.items():
            trigger, command = str(trigger).lower(), str(command)
            if is_secret_text(trigger + " " + command):
                skipped_secret += 1
                continue
            if trigger in existing:
                skipped_dup += 1  # purana shortcut hi rahega, badlega nahi
                continue
            file_cmds[trigger] = command
            existing[trigger] = command
            added["shortcuts"] += 1
        if added["shortcuts"]:
            try:
                cmd_path.write_text(json.dumps(file_cmds, ensure_ascii=False,
                                               indent=2), encoding="utf-8")
            except Exception:
                pass

    improvements_in = data.get("improvements") if isinstance(
        data.get("improvements"), list) else []
    if improvements_in:
        items = load_improvements()
        known_i = {str(i.get("text", "")).lower() for i in items}
        for imp in improvements_in:
            text = str(imp.get("text", "")).strip() \
                if isinstance(imp, dict) else str(imp).strip()
            if not text:
                continue
            if is_secret_text(text):
                skipped_secret += 1
                continue
            if text.lower() in known_i:
                skipped_dup += 1
                continue
            known_i.add(text.lower())
            items.append({"text": text,
                          "date": str(imp.get("date", ""))
                          if isinstance(imp, dict) else ""})
            added["improvements"] += 1
        if added["improvements"]:
            _save_improvements(items)

    posts_in = data.get("scheduled_posts") or data.get("posts")
    if isinstance(posts_in, list) and posts_in:
        items = load_scheduled_posts()
        known_p = {(p.get("platform"), p.get("when"), p.get("caption"))
                   for p in items}
        for post in posts_in:
            if not isinstance(post, dict) or not post.get("caption"):
                continue
            if is_secret_text(json.dumps(post, ensure_ascii=False)):
                skipped_secret += 1
                continue
            key = (post.get("platform"), post.get("when"),
                   post.get("caption"))
            if key in known_p:
                skipped_dup += 1
                continue
            known_p.add(key)
            items.append(post)
            added["scheduled"] += 1
        if added["scheduled"]:
            save_scheduled_posts(items)

    parts = [f"{v} {k}" for k, v in added.items() if v]
    summary = ", ".join(parts) if parts else "kuch naya nahi"
    return (f"Memory import ho gayi, Sir: {summary} merge hue. "
            f"Duplicate skip: {skipped_dup}, secret skip: {skipped_secret}. "
            f"Ab kul {len(load_memory())} baatein yaad hain.")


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
    prompt = ("Ye mere PC ki screen ka screenshot hai. Simple Hinglish me "
              "teen hisso me batao: 1) Screen par kya khula hai aur main "
              "cheezein/text kya hain. 2) Kami/dikkat: koi error, warning, "
              "aadha-adhoora kaam, galat setting ya dhyaan dene wali baat "
              "ho to saaf batao; kuch na ho to bolo 'koi khaas kami nahi "
              "dikhi'. 3) Sudhaar: ek-do practical sujhaav jo abhi karne "
              "chahiye. Short rakho, andaza mat lagao — jo dikhe wahi bolo.")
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
        data = json.loads(_store_path(ROUTINES_FILE, "routines.json").read_text(encoding="utf-8"))
        items = data.get("routines", []) if isinstance(data, dict) else data
        return [x for x in items if isinstance(x, dict)] if isinstance(items, list) else []
    except Exception:
        return []


def save_routines(items: list) -> bool:
    try:
        _store_path(ROUTINES_FILE, "routines.json").write_text(
            json.dumps({"routines": items},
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
    if is_secret_text(text):
        return _SECRET_REFUSAL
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
    start_post_scheduler()  # v6: scheduled posts bhi yahin se chalte hain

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


# ----- v6 point 4: zip/video/pdf/docx gehra read (local, bina API) -----

_VIDEO_EXTS = {".mp4", ".mkv", ".mov", ".avi", ".webm", ".m4v", ".3gp"}
_ARCHIVE_EXTS = {".zip", ".tar", ".gz", ".tgz", ".bz2", ".xz"}


def _fmt_size(num) -> str:
    num = float(num or 0)
    for unit in ("bytes", "KB", "MB", "GB"):
        if num < 1024 or unit == "GB":
            return f"{num:.0f} {unit}" if unit == "bytes" else f"{num:.1f} {unit}"
        num /= 1024
    return f"{num:.1f} GB"


def read_zip_text(path: Path) -> str:
    """Zip ke andar ki list + kuch text files ka content (extract nahi)."""
    import zipfile
    try:
        zf = zipfile.ZipFile(path)
    except Exception as e:
        return f"Zip nahi khula, Sir: {e}"
    infos = zf.infolist()
    total = sum(i.file_size for i in infos)
    lines = [f"Zip file: {path.name} ({_fmt_size(path.stat().st_size)}), "
             f"andar {len(infos)} cheezein, khulne par kul {_fmt_size(total)}."]
    for info in infos[:80]:
        lines.append(f"- {info.filename}"
                     + ("" if info.is_dir()
                        else f" ({_fmt_size(info.file_size)})"))
    if len(infos) > 80:
        lines.append(f"... aur {len(infos) - 80} cheezein.")
    snippets = []
    for info in infos:
        if len(snippets) >= 5 or info.is_dir():
            continue
        if Path(info.filename).suffix.lower() in _TEXT_EXTS \
                and 0 < info.file_size <= 256_000:
            try:
                data = zf.read(info)[:8000]
                snippets.append(f"\n--- {info.filename} ---\n"
                                + data.decode("utf-8", "replace"))
            except Exception:
                pass
    zf.close()
    if snippets:
        lines.append("\nAndar ki text files:" + "".join(snippets))
    return "\n".join(lines)


def read_tar_text(path: Path) -> str:
    import tarfile
    try:
        tf = tarfile.open(path)
    except Exception as e:
        return f"Archive nahi khula, Sir: {e}"
    members = tf.getmembers()
    lines = [f"Archive: {path.name} ({_fmt_size(path.stat().st_size)}), "
             f"andar {len(members)} cheezein."]
    for member in members[:80]:
        lines.append(f"- {member.name}"
                     + ("" if member.isdir()
                        else f" ({_fmt_size(member.size)})"))
    snippets = []
    for member in members:
        if len(snippets) >= 5 or not member.isfile():
            continue
        if Path(member.name).suffix.lower() in _TEXT_EXTS \
                and 0 < member.size <= 256_000:
            try:
                handle = tf.extractfile(member)
                if handle is not None:
                    snippets.append(f"\n--- {member.name} ---\n"
                                    + handle.read(8000).decode("utf-8",
                                                               "replace"))
            except Exception:
                pass
    tf.close()
    if snippets:
        lines.append("\nAndar ki text files:" + "".join(snippets))
    return "\n".join(lines)


def _office_xml_text(path: Path, parts) -> str:
    """docx/xlsx/pptx = zip ke andar XML; tags hata ke text nikalo."""
    import zipfile
    import xml.etree.ElementTree as ET
    texts = []
    try:
        zf = zipfile.ZipFile(path)
    except Exception as e:
        return f"File nahi khuli, Sir: {e}"
    names = [n for n in zf.namelist()
             if any(n.startswith(p) and n.endswith(".xml") for p in parts)]
    for name in sorted(names)[:20]:
        try:
            root = ET.fromstring(zf.read(name))
        except Exception:
            continue
        chunk = []
        for elem in root.iter():
            if elem.tag.endswith("}t") and elem.text:
                chunk.append(elem.text)
            elif elem.tag.endswith("}p"):
                chunk.append("\n")
        joined = " ".join(" ".join(chunk).split())
        if joined:
            texts.append(joined)
    zf.close()
    return "\n".join(texts)[:60000]


def extract_pdf_text(path: Path):
    """(text, error) — pypdf/PyPDF2/fitz jo mile; na mile to saaf message."""
    for module_name in ("pypdf", "PyPDF2"):
        try:
            module = __import__(module_name)
            reader = module.PdfReader(str(path))
            pages = [(page.extract_text() or "") for page in reader.pages[:30]]
            text = "\n".join(pages).strip()
            if text:
                return text[:60000], ""
            return "", ("PDF me text nahi mila, Sir (scan/photo wali PDF ho "
                        "sakti hai).")
        except ImportError:
            continue
        except Exception as e:
            return "", f"PDF nahi padh paya, Sir: {e}"
    try:
        import fitz  # type: ignore
        doc = fitz.open(str(path))
        text = "\n".join(page.get_text() for page in list(doc)[:30]).strip()
        if text:
            return text[:60000], ""
        return "", "PDF me text nahi mila, Sir (scan/photo wali PDF ho sakti hai)."
    except ImportError:
        return "", ("PDF padhne ke liye ek library chahiye, Sir. Ek baar "
                    "'pip install pypdf' chalao, phir dobara bolo.")
    except Exception as e:
        return "", f"PDF nahi padh paya, Sir: {e}"


def video_info_text(path: Path) -> str:
    """Video ki jaankari: size + ffprobe ho to duration/resolution/codec."""
    lines = [f"Video file: {path.name} ({_fmt_size(path.stat().st_size)})"]
    ffprobe = shutil.which("ffprobe")
    if not ffprobe:
        lines.append("Duration/resolution ke liye ffmpeg/ffprobe chahiye, "
                     "Sir (ffmpeg.org se install karo). Bina uske sirf "
                     "size bata sakta hoon — video ke andar kya hai, ye "
                     "nahi dekh sakta.")
        return "\n".join(lines)
    try:
        done = subprocess.run(
            [ffprobe, "-v", "quiet", "-print_format", "json",
             "-show_format", "-show_streams", str(path)],
            capture_output=True, text=True, timeout=30)
        data = json.loads(done.stdout or "{}")
    except Exception as e:
        lines.append(f"ffprobe se jaankari nahi mili, Sir: {e}")
        return "\n".join(lines)
    fmt = data.get("format", {})
    duration = fmt.get("duration")
    if duration:
        secs = int(float(duration))
        lines.append(f"Duration: {secs // 60} minute {secs % 60} second")
    for stream in data.get("streams", []):
        if stream.get("codec_type") == "video":
            lines.append(f"Video: {stream.get('width', '?')}x"
                         f"{stream.get('height', '?')}, "
                         f"codec {stream.get('codec_name', '?')}")
        elif stream.get("codec_type") == "audio":
            lines.append(f"Audio: codec {stream.get('codec_name', '?')}")
    if len(lines) == 1:
        lines.append("Ye video file kharab ya khaali lagti hai, Sir — "
                     "ffprobe ko stream nahi mila.")
    return "\n".join(lines)


def _video_frame_b64(path: Path):
    """ffmpeg ho to beech ka ek frame JPEG base64 me, warna khaali."""
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        return ""
    tmp = HERE / ".jarvis_frame.jpg"
    try:
        done = subprocess.run(
            [ffmpeg, "-y", "-ss", "1", "-i", str(path), "-frames:v", "1",
             "-q:v", "4", str(tmp)],
            capture_output=True, timeout=60)
        if done.returncode != 0 or not tmp.exists():
            return ""
        data = tmp.read_bytes()
        return base64.b64encode(data).decode("ascii") if data else ""
    except Exception:
        return ""
    finally:
        try:
            tmp.unlink()
        except Exception:
            pass


def _local_read_then_maybe_ai(local_text: str, ask: str, name: str) -> str:
    """Padhna offline; summary sirf tab jab user ne manga ho aur key ho."""
    low = ask.lower()
    if any(w in low for w in ("list padho", "sirf padho", "andar kya",
                              "list batao", "raw")):
        return local_text
    if load_api_key() or provider_name() == "openai_compatible":
        answer = ask_ai(
            f"File: {name}\n---\n{local_text[:50000]}\n---\nKaam: {ask}\n"
            "Simple Hinglish me jawab do, main points aur koi dikkat batao.",
            max_tokens=1400)
        return answer
    return (local_text + "\n\n(Note, Sir: upar ki jaankari bina API ke "
            "padhi hai. Summary/samjhane ke liye Gemini key chahiye.)")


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
    if ext == ".zip":
        return _local_read_then_maybe_ai(read_zip_text(path), ask, path.name)
    if ext in (".tar", ".gz", ".tgz", ".bz2", ".xz"):
        return _local_read_then_maybe_ai(read_tar_text(path), ask, path.name)
    if ext in _VIDEO_EXTS:
        info = video_info_text(path)
        if any(w in ask.lower() for w in ("list padho", "sirf padho")):
            return info
        frame = _video_frame_b64(path)
        if frame and load_api_key():
            return (info + "\n\nFrame dekh kar: " + ask_gemini(
                f"Ye video '{path.name}' ka ek frame hai. {ask} "
                "Simple Hinglish me batao frame me kya dikh raha hai.",
                image_b64=frame, image_mime="image/jpeg", max_tokens=700))
        if not frame:
            info += ("\nVideo ke andar kya hai ye dekhne ke liye ffmpeg "
                     "chahiye, Sir (frame nikal kar Gemini ko bhejunga).")
        elif not load_api_key():
            info += ("\nFrame nikal liya hai, Sir, par use dekhne ke liye "
                     "Gemini key chahiye.")
        return info
    if ext == ".pdf":
        text, error = extract_pdf_text(path)
        if error:
            return error
        return _local_read_then_maybe_ai(
            f"PDF: {path.name} ({_fmt_size(path.stat().st_size)})\n" + text,
            ask, path.name)
    if ext in (".docx", ".xlsx", ".pptx"):
        parts = {".docx": ("word/document",),
                 ".xlsx": ("xl/sharedStrings", "xl/worksheets/"),
                 ".pptx": ("ppt/slides/",)}[ext]
        text = _office_xml_text(path, parts)
        if not text:
            return f"{path.name} me padhne layak text nahi mila, Sir."
        return _local_read_then_maybe_ai(
            f"File: {path.name} ({_fmt_size(path.stat().st_size)})\n" + text,
            ask, path.name)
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
            "Text, code, image, zip, video, PDF ya docx file do.")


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
                    "saari yaad mita", "memory clear", "memory import",
                    "routine delete", "code banao", "remote band",
                    "exit", "quit")


def is_sensitive_command(text: str) -> bool:
    low = str(text).lower()
    return any(w in low for w in _SENSITIVE_WORDS) or " lock" in (" " + low)


def load_custom_commands() -> dict:
    commands = {}
    cfg_cmds = load_config().get("custom_commands", {})
    if isinstance(cfg_cmds, dict):
        commands.update({str(k).lower(): str(v) for k, v in cfg_cmds.items()})
    try:
        data = json.loads(_store_path(CUSTOM_COMMANDS_FILE, "custom_commands.json").read_text(encoding="utf-8"))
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
    if is_secret_text(trigger + " " + command):
        return _SECRET_REFUSAL
    commands = {}
    try:
        data = json.loads(_store_path(CUSTOM_COMMANDS_FILE, "custom_commands.json").read_text(encoding="utf-8"))
        if isinstance(data, dict):
            commands = {str(k): str(v) for k, v in data.items()}
    except Exception:
        pass
    commands[trigger] = command
    try:
        _store_path(CUSTOM_COMMANDS_FILE, "custom_commands.json").write_text(
            json.dumps(commands, ensure_ascii=False, indent=2),
            encoding="utf-8")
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
    _activate_memory_session()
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
    for prefix in ("hey ultron ", "hey jarvis ", "ultron ", "jarvis "):
        if s.startswith(prefix) and len(s) > len(prefix):
            s = s[len(prefix):].strip()
            break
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
         "batao", "the", "a", "an", "is", "of", "to", "my", "sir",
         "kaunsa", "kaunsi", "konsa", "konsi", "kaun", "kab", "kahan",
         "tha", "thi", "hua", "hui"}
_SYNONYMS = {"college": ("institute", "university", "padhai"),
             "institute": ("college", "university"),
             "pasand": ("favourite", "favorite", "like"),
             "naam": ("name",), "name": ("naam",),
             "birthday": ("janmdin",), "janmdin": ("birthday",),
             "sheher": ("shahar", "city", "rehta"),
             "dost": ("friend",), "gaana": ("gana", "song"),
             "gana": ("gaana", "song")}


def _tokens(text):
    return [w for w in _normalize_cmd(text).split()
            if len(w) >= 3 and w not in _STOP]


def semantic_recall(query, memories, max_hits=3):
    q = _tokens(query)
    for w in list(q):  # college=institute jaisi milti-julti baat bhi mile
        q += [syn for syn in _SYNONYMS.get(w, ()) if syn not in q]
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
    m = re.match(r"(?:recall karo|recall kar|yaad karo)\s+(.+)$", s)
    if m or s.startswith("recall "):
        q = m.group(1) if m else s[7:]
        speak(recall_query(q))
        return True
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




# ---------------- v6.0 features (original code) ----------------
# Screen-kami prompt, WhatsApp/Telegram Web message (confirm pakka),
# improvement list, screenshot named folder, voice change, schedule post,
# system ON/OFF + Hey Ultron wake, teachable Hinglish command.
# Offline-first: ye sab bina API [OFFLINE]; API sirf vision/search/knowledge.

IMPROVEMENTS_MD = HERE / "IMPROVEMENTS.md"
IMPROVEMENTS_JSON = HERE / "improvements.json"
SCHEDULED_POSTS_FILE = HERE / "scheduled_posts.json"
_system_on = True
_post_scheduler_started = False

_WEB_MESSAGE_SITES = {
    "whatsapp": "https://web.whatsapp.com",
    "telegram": "https://web.telegram.org/a/",
    "instagram": "https://www.instagram.com/direct/inbox/",
}
_POST_SITES = {
    "youtube": "https://studio.youtube.com",
    "instagram": "https://www.instagram.com",
    "telegram": "https://web.telegram.org/a/",
}


def write_clipboard(text: str) -> bool:
    """Clipboard me text dalo (draft paste ke liye). True = ho gaya."""
    try:
        import pyperclip  # type: ignore
        pyperclip.copy(text)
        return True
    except Exception:
        pass
    system = platform.system()
    if IS_WINDOWS:
        cmd = ["powershell", "-NoProfile", "-Command",
               "Set-Clipboard -Value ([Console]::In.ReadToEnd())"]
    elif system == "Darwin":
        cmd = ["pbcopy"]
    elif shutil.which("xclip"):
        cmd = ["xclip", "-selection", "clipboard"]
    elif shutil.which("wl-copy"):
        cmd = ["wl-copy"]
    elif shutil.which("xsel"):
        cmd = ["xsel", "--clipboard", "--input"]
    else:
        return False
    try:
        done = subprocess.run(cmd, input=text, text=True, timeout=10)
        return done.returncode == 0
    except Exception:
        return False


def _load_pyautogui():
    try:
        import pyautogui  # type: ignore
        return pyautogui
    except Exception:
        return None


# ----- Point 3: app khol ke message (confirm pakka, galat bande ko na jaye) -----

def parse_message_command(raw: str):
    """'whatsapp pe Rahul ko message bhejo: kal aa raha' ->
    {app, target, message} ya None."""
    text = " ".join(str(raw).split()).strip()
    patterns = (
        r"(whatsapp|telegram|instagram)(?:\s+web)?\s+"
        r"(?:kholo\s+aur|khol\s+ke|kholkar|open\s+karke|pe|par|me)\s+"
        r"(.+?)\s+ko\s+(?:message\s+)?(?:bhejo|bhej\s+do|bolo|likho|send\s+karo)"
        r"\s*[:\-]?\s*(.+)$",
        r"(.+?)\s+ko\s+(whatsapp|telegram|instagram)(?:\s+web)?"
        r"(?:\s+pe|\s+par)?\s+(?:message\s+)?"
        r"(?:bhejo|bhej\s+do|bolo|likho|send\s+karo)\s*[:\-]?\s*(.+)$",
    )
    m = re.search(patterns[0], text, re.I)
    if m:
        app, target, message = m.group(1), m.group(2), m.group(3)
    else:
        m = re.search(patterns[1], text, re.I)
        if not m:
            return None
        target, app, message = m.group(1), m.group(2), m.group(3)
    target = target.strip(" '\"")
    message = message.strip(" '\"")
    if not target or not message:
        return None
    return {"app": app.lower(), "target": target, "message": message}


def send_web_message(app: str, target: str, message: str, confirm) -> str:
    """Web kholo; pyautogui ho to dusre confirm ke baad paste+Enter,
    na ho to draft clipboard me. Bina confirm kuch nahi khulta/bhejta."""
    app_name = {"whatsapp": "WhatsApp Web", "telegram": "Telegram Web",
                "instagram": "Instagram"}.get(app, app)
    if not confirm(
            f"{app_name} par '{target}' ko ye message bhejun, Sir?\n"
            f"\"{message}\"\n"
            "Chat khulne par naam khud check kar lena — galat bande ko "
            "na jaye. (haan/yes likho)"):
        return "Theek hai Sir, message cancel kar diya. Kuch nahi bheja."
    webbrowser.open(_WEB_MESSAGE_SITES[app])
    gui = _load_pyautogui()
    if gui is None:
        if write_clipboard(message):
            return (f"{app_name} khol diya, Sir, aur message draft clipboard "
                    f"me copy kar diya hai. '{target}' ki chat kholo, naam "
                    "check karo, Ctrl+V paste karke Send dabao. Auto-type "
                    "ke liye ek baar 'pip install pyautogui' kar sakte ho.")
        return (f"{app_name} khol diya, Sir. Clipboard me copy nahi ho paya, "
                f"isliye '{target}' ki chat me ye khud type karke bhejo: "
                f"\"{message}\"")
    if not confirm(
            f"{app_name} khul gaya hoga, Sir. '{target}' ki sahi chat khol "
            "ke message box me click kar do, phir haan bolo — main paste "
            "karke Enter daba dunga. (haan/yes likho)"):
        write_clipboard(message)
        return ("Theek hai Sir, auto-send cancel. Message draft clipboard "
                "me hai — sahi chat me paste karke khud Send dabao.")
    if not write_clipboard(message):
        return ("Clipboard me copy nahi ho paya, Sir, isliye auto-type "
                f"nahi kiya. Ye khud type karo: \"{message}\"")
    try:
        gui.hotkey("ctrl", "v")
        time.sleep(0.4)
        gui.press("enter")
    except Exception as e:
        return (f"Auto-type nahi ho paya, Sir: {e}. Message clipboard me "
                "hai, paste karke khud Send dabao.")
    return f"Message bhej diya, Sir — {app_name} par '{target}' ko."


# ----- Point 5/9: improvement list -----

def _improvement_paths(base=None):
    root = Path(base) if base else HERE
    return root / "IMPROVEMENTS.md", root / "improvements.json"


def load_improvements(base=None) -> list:
    _md, js = _improvement_paths(base)
    try:
        data = json.loads(js.read_text(encoding="utf-8"))
        items = data.get("improvements", []) if isinstance(data, dict) else data
        return [x for x in items if isinstance(x, dict)] \
            if isinstance(items, list) else []
    except Exception:
        return []


def _save_improvements(items: list, base=None) -> bool:
    md, js = _improvement_paths(base)
    try:
        js.write_text(json.dumps({"improvements": items},
                                 ensure_ascii=False, indent=2),
                      encoding="utf-8")
        lines = ["# JARVIS Improvement List", "",
                 "Mexo ke note kiye hue sudhaar. JARVIS me bolo: "
                 "'improvement list batao'.", ""]
        for i, item in enumerate(items, 1):
            lines.append(f"{i}. [{item.get('date', '')}] {item.get('text', '')}")
        if not items:
            lines.append("(abhi khaali hai)")
        md.write_text("\n".join(lines) + "\n", encoding="utf-8")
        return True
    except Exception:
        return False


def add_improvement(text: str, base=None) -> str:
    text = " ".join(str(text).split()).strip(" :.-")
    if not text:
        return ("Kya note karun, Sir? Aise bolo: 'improvement note karo "
                "awaaz aur gehri karni hai'.")
    if is_secret_text(text):
        return _SECRET_REFUSAL
    items = load_improvements(base)
    items.append({"text": text,
                  "date": datetime.now().strftime("%Y-%m-%d %H:%M")})
    if not _save_improvements(items, base):
        return "Improvement save nahi ho paya, Sir. Folder permission check karo."
    md, _js = _improvement_paths(base)
    return (f"Improvement note kar liya, Sir ({len(items)}va): {text}\n"
            f"List yahan save hai: {md}")


def improvements_text(base=None) -> str:
    items = load_improvements(base)
    md, _js = _improvement_paths(base)
    if not items:
        return ("Improvement list khaali hai, Sir. Bolo: 'improvement note "
                f"karo ...'. File yahan banegi: {md}")
    return ("Improvement list, Sir:\n" + "\n".join(
        f"{i}. {item.get('text', '')} ({item.get('date', '')})"
        for i, item in enumerate(items, 1)) + f"\nFile: {md}")


def delete_improvement(query: str, base=None) -> str:
    items = load_improvements(base)
    q = str(query).strip()
    idx = int(q) - 1 if q.isdigit() and 1 <= int(q) <= len(items) else None
    if idx is None:
        for i, item in enumerate(items):
            if q.lower() and q.lower() in str(item.get("text", "")).lower():
                idx = i
                break
    if idx is None:
        return "Woh improvement nahi mila, Sir. 'improvement list batao' bolo."
    removed = items.pop(idx)
    _save_improvements(items, base)
    return f"Improvement hata diya, Sir: {removed.get('text', '')}"


# ----- Point 6/11: screenshot named folder me save -----

def parse_screenshot_folder(raw: str):
    """'screenshot leke MexoShots folder me save karo' -> 'MexoShots'.
    Folder na bola ho to None; screenshot-save command hi na ho to False."""
    text = " ".join(str(raw).split()).strip()
    low = text.lower()
    if "screenshot" not in low and "screen shot" not in low:
        return False
    if not any(w in low for w in ("save", "rakho", "folder")):
        return False
    m = re.search(r"(?:leke|lekar|lo|lena)?\s*['\"]([^'\"]+)['\"]\s*"
                  r"(?:folder\s+)?(?:me|mein|par)\s+(?:save|rakho)", text, re.I)
    if m:
        return m.group(1).strip()
    m = re.search(r"(?:leke|lekar)\s+(.+?)\s+(?:folder\s+)?(?:me|mein)\s+"
                  r"(?:save|rakho)", text, re.I)
    if m:
        return m.group(1).strip(" '\"")
    m = re.search(r"(?:save|rakho)\s+(?:karo\s+)?(.+?)\s+(?:folder\s+)?"
                  r"(?:me|mein)\b", text, re.I)
    if m:
        name = re.sub(r"^(karo|kar do)\s+", "", m.group(1).strip(), flags=re.I)
        return name.strip(" '\"") or None
    return None


def resolve_screenshot_folder(name) -> Path:
    if not name:
        return HERE / "screenshots"
    known = {"downloads": "Downloads", "download": "Downloads",
             "desktop": "Desktop", "documents": "Documents",
             "document": "Documents", "pictures": "Pictures",
             "photos": "Pictures"}
    key = str(name).strip().lower()
    if key in known:
        return Path.home() / known[key]
    path = Path(str(name).strip()).expanduser()
    if path.is_absolute():
        return path
    pictures = Path.home() / "Pictures"
    return (pictures if pictures.exists() else HERE) / str(name).strip()


def save_screenshot_to(folder, image=None) -> str:
    """Folder bana ke PNG save karo, path batao. image test ke liye inject."""
    if image is None:
        if ImageGrab is None:
            return ("Screenshot save karne ke liye Pillow chahiye, Sir. "
                    "Ek baar 'pip install pillow' chalao, phir dobara bolo.")
        try:
            image = ImageGrab.grab()
        except Exception as e:
            return f"Screenshot nahi le paya, Sir: {e}"
    folder = Path(folder)
    try:
        folder.mkdir(parents=True, exist_ok=True)
        name = "screenshot_" + datetime.now().strftime("%Y%m%d_%H%M%S") + ".png"
        dest = folder / name
        n = 1
        while dest.exists():
            dest = folder / f"screenshot_{datetime.now():%Y%m%d_%H%M%S}_{n}.png"
            n += 1
        image.save(str(dest), format="PNG")
    except Exception as e:
        return f"Screenshot save nahi ho paya, Sir: {e}"
    return f"Screenshot save kar diya, Sir: {dest}"


# ----- Point 10: voice change voice se -----

def parse_voice_change(raw: str):
    """'awaaz gehri karo' / 'warp 80' / 'awaaz normal karo' ->
    {preset, intensity} ya {cycle: True} ya None."""
    s = _normalize_cmd(raw)
    if not any(w in s for w in ("awaaz", "voice", "warp")):
        return None
    if any(w in s for w in ("test", "status", "live")):
        return None
    m = re.search(r"(?:warp|intensity)\s*(\d{1,3})", s)
    if m:
        val = max(0, min(100, int(m.group(1))))
        return {"preset": "ultron" if val >= 60 else
                "jarvis" if val >= 30 else "normal", "intensity": val}
    if any(w in s for w in ("gehri", "deep", "bhaari", "ultron")):
        return {"preset": "ultron", "intensity": 85}
    if any(w in s for w in ("normal", "aam", "seedhi")):
        return {"preset": "normal", "intensity": 20}
    if any(w in s for w in ("halki", "jarvis")):
        return {"preset": "jarvis", "intensity": 45}
    if any(w in s for w in ("badlo", "badal", "change", "dusri")):
        return {"cycle": True}
    return None


def apply_voice_change(change: dict) -> str:
    if change.get("cycle"):
        order = ["ultron", "jarvis", "normal"]
        nxt = order[(order.index(voice_preset()) + 1) % len(order)]
        change = {"preset": nxt,
                  "intensity": {"ultron": 85, "jarvis": 45,
                                "normal": 20}[nxt]}
    save_config_update({"voice_preset": change["preset"],
                        "voice_intensity": change["intensity"]})
    return (f"Awaaz badal di, Sir — ab {change['preset']} preset, "
            f"warp {change['intensity']}. Ye jawab nayi awaaz me hi hai.")


# ----- Point 12: schedule post -----

def _parse_post_time(low: str, now: datetime):
    """kal/aaj/parso + baje/am-pm -> datetime ya None."""
    day_offset = None
    if any(w in low for w in ("parso", "day after tomorrow")):
        day_offset = 2
    elif any(w in low for w in ("kal", "tomorrow")):
        day_offset = 1
    elif any(w in low for w in ("aaj", "today")):
        day_offset = 0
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
            if any(w in low for w in ("shaam", "sham", "raat", "evening",
                                      "night", "dopahar")) and hour < 12:
                hour += 12
        else:
            m = re.search(r"\b([01]?\d|2[0-3]):([0-5]\d)\b", low)
            if m:
                hour, minute = int(m.group(1)), int(m.group(2))
    if hour is None or not (0 <= hour <= 23 and 0 <= minute <= 59):
        return None
    when = (now + timedelta(days=day_offset or 0)).replace(
        hour=hour, minute=minute, second=0, microsecond=0)
    if day_offset is None and when <= now:
        when += timedelta(days=1)
    return when


def parse_schedule_post(raw: str, now=None):
    """'youtube pe kal subah 7 baje post schedule karo: caption' ->
    dict ya None."""
    now = now or datetime.now()
    text = " ".join(str(raw).split()).strip()
    low = text.lower()
    platform_name = None
    for name in ("youtube", "instagram", "telegram"):
        if name in low:
            platform_name = name
            break
    if not platform_name:
        return None
    if not any(w in low for w in ("schedule", "post karo", "post karna",
                                  "post lagao", "upload karo")):
        return None
    when = _parse_post_time(low, now)
    if when is None:
        return None
    caption = ""
    m = re.search(r"(?:caption|title|text)\s*[:\-]\s*(.+)$", text, re.I)
    if m:
        caption = m.group(1).strip()
    else:
        # bare colon caption, lekin "7:00" ke time-colon ko caption mat samjho
        m = re.search(r"(?<!\d)\s*:\s*(.+)$", text)
        if m:
            caption = m.group(1).strip()
    return {"platform": platform_name, "when": when.strftime("%Y-%m-%d %H:%M"),
            "caption": caption, "status": "pending",
            "created": now.strftime("%Y-%m-%d %H:%M")}


def load_scheduled_posts(base=None) -> list:
    path = (Path(base) / "scheduled_posts.json") if base \
        else _store_path(SCHEDULED_POSTS_FILE, "scheduled_posts.json")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        items = data.get("posts", []) if isinstance(data, dict) else data
        return [x for x in items if isinstance(x, dict)] \
            if isinstance(items, list) else []
    except Exception:
        return []


def save_scheduled_posts(items: list, base=None) -> bool:
    path = (Path(base) / "scheduled_posts.json") if base \
        else _store_path(SCHEDULED_POSTS_FILE, "scheduled_posts.json")
    try:
        path.write_text(json.dumps({"posts": items}, ensure_ascii=False,
                                   indent=2), encoding="utf-8")
        return True
    except Exception:
        return False


def add_scheduled_post(post: dict, base=None) -> str:
    if is_secret_text(str(post.get("caption", ""))):
        return _SECRET_REFUSAL
    if not post.get("caption"):
        return ("Caption kya rakhoon, Sir? Aise bolo: 'youtube pe kal subah "
                "7 baje post schedule karo: mera caption'.")
    try:
        when = datetime.strptime(post["when"], "%Y-%m-%d %H:%M")
    except Exception:
        return "Post ka time samajh nahi aaya, Sir."
    if when <= datetime.now():
        return (f"Ye time beet chuka hai, Sir ({post['when']}). "
                "Aane wala time bolo, jaise 'kal subah 7 baje'.")
    items = load_scheduled_posts(base)
    items.append(post)
    if not save_scheduled_posts(items, base):
        return "Schedule save nahi ho paya, Sir. Folder permission check karo."
    return (f"Post schedule kar diya, Sir: {post['platform'].title()} par "
            f"{when.strftime('%d %b %Y, %I:%M %p')} — \"{post['caption']}\"\n"
            + _post_how_short(post["platform"]))


def _post_how_short(platform_name: str) -> str:
    if platform_name == "telegram":
        cfg = _telegram_bot_settings()
        if cfg["token"] and cfg["channel"]:
            return ("Time par Telegram bot se channel par asal me post "
                    "ho jayega, Sir (PC aur JARVIS chalu rehna chahiye).")
        return ("Telegram bot set nahi hai, Sir — time par Telegram Web "
                "khulega aur caption clipboard me hoga, post tumhe dabana "
                "hoga. Asal auto-post ke liye config.json me telegram_bot "
                "token + channel_id dalo.")
    return (f"Time par {platform_name.title()} ka page khulega aur caption "
            "clipboard me hoga, Sir — final upload/post tap tumhara hoga "
            "(bina account API/OAuth ke auto-upload nahi hota, ye saaf "
            "limit hai). PC aur JARVIS chalu rehna chahiye.")


def scheduled_posts_text(base=None) -> str:
    items = load_scheduled_posts(base)
    if not items:
        return ("Koi post schedule nahi hai, Sir. Bolo: 'youtube pe kal "
                "subah 7 baje post schedule karo: caption'.")
    lines = []
    for i, p in enumerate(items, 1):
        lines.append(f"{i}. [{p.get('status', 'pending')}] "
                     f"{str(p.get('platform', '')).title()} — "
                     f"{p.get('when', '')} — \"{p.get('caption', '')}\"")
    return "Scheduled posts, Sir:\n" + "\n".join(lines)


def cancel_scheduled_post(query: str, base=None) -> str:
    items = load_scheduled_posts(base)
    q = str(query).strip()
    idx = int(q) - 1 if q.isdigit() and 1 <= int(q) <= len(items) else None
    if idx is None:
        return "Woh scheduled post nahi mila, Sir. 'schedule list' bolo."
    removed = items.pop(idx)
    save_scheduled_posts(items, base)
    return (f"Scheduled post cancel kar diya, Sir: "
            f"{removed.get('platform', '')} {removed.get('when', '')} "
            f"\"{removed.get('caption', '')}\"")


def _telegram_bot_settings() -> dict:
    cfg = load_config().get("telegram_bot", {})
    cfg = cfg if isinstance(cfg, dict) else {}
    token = (os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
             or str(cfg.get("bot_token", "")).strip())
    if token.startswith("YAHAN"):
        token = ""
    channel = str(cfg.get("channel_id", "")).strip()
    if channel.startswith("YAHAN"):
        channel = ""
    return {"token": token, "channel": channel}


def telegram_bot_post(caption: str, opener=None) -> str:
    """Bot API se channel post. Token kabhi print nahi hota."""
    cfg = _telegram_bot_settings()
    if not cfg["token"] or not cfg["channel"]:
        return ("Telegram bot set nahi hai, Sir. config.json me "
                "telegram_bot.bot_token aur channel_id dalo "
                "(token kisi ko mat bhejo).")
    body = json.dumps({"chat_id": cfg["channel"], "text": caption}).encode()
    req = urllib.request.Request(
        f"https://api.telegram.org/bot{cfg['token']}/sendMessage",
        data=body, headers={"Content-Type": "application/json"},
        method="POST")
    try:
        open_fn = opener or urllib.request.urlopen
        with open_fn(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8", "replace"))
        if data.get("ok"):
            return "Telegram channel par post ho gaya, Sir."
        return f"Telegram post nahi hua, Sir: {data.get('description', 'error')}"
    except Exception as e:
        return f"Telegram post nahi hua, Sir: {e}"


def fire_scheduled_post(post: dict) -> str:
    """Time aane par: Telegram bot ho to asal post, warna page kholo +
    caption clipboard + notification."""
    platform_name = str(post.get("platform", "")).lower()
    caption = str(post.get("caption", ""))
    if platform_name == "telegram":
        cfg = _telegram_bot_settings()
        if cfg["token"] and cfg["channel"]:
            return telegram_bot_post(caption)
    webbrowser.open(_POST_SITES.get(platform_name, "https://www.google.com"))
    copied = write_clipboard(caption)
    return (f"Scheduled post ka time ho gaya, Sir: "
            f"{platform_name.title()} khol diya hai. Caption "
            + ("clipboard me hai — paste karke post kar do."
               if copied else f"ye hai: \"{caption}\" — copy karke post kar do."))


def start_post_scheduler() -> None:
    global _post_scheduler_started
    if _post_scheduler_started:
        return
    _post_scheduler_started = True

    def _loop():
        while True:
            try:
                now = datetime.now()
                items = load_scheduled_posts()
                changed = False
                for post in items:
                    if post.get("status") != "pending":
                        continue
                    try:
                        when = datetime.strptime(post["when"],
                                                 "%Y-%m-%d %H:%M")
                    except Exception:
                        continue
                    if when <= now:
                        post["status"] = "done"
                        changed = True
                        speak(fire_scheduled_post(post))
                if changed:
                    save_scheduled_posts(items)
            except Exception:
                pass
            time.sleep(20)

    threading.Thread(target=_loop, daemon=True).start()


def post_how_text() -> str:
    return (
        "Post schedule aise hoga, Sir:\n"
        "1. Bolo: 'youtube pe kal subah 7 baje post schedule karo: caption' "
        "(instagram/telegram bhi chalega). Schedule isi PC par "
        "scheduled_posts.json me save hota hai.\n"
        "2. Time par JARVIS notification dega, platform ka page kholega aur "
        "caption clipboard me rakh dega. PC aur JARVIS chalu rehna chahiye.\n"
        "3. YouTube/Instagram par final upload/post tap tumhara hoga — bina "
        "account API/OAuth setup ke auto-upload nahi hota, ye saaf limit hai.\n"
        "4. Telegram par asal auto-post ho sakta hai: BotFather se bot banao, "
        "bot ko channel ka admin banao, phir config.json me telegram_bot "
        "bot_token + channel_id dalo. Time par bot API se post ho jayega.\n"
        "5. 'schedule list' se list, 'schedule cancel 1' se cancel.")


# ----- v6 router + handler -----

def _v6_route(s: str):
    """v6 offline commands ka tag, warna None (purana router decide kare)."""
    if any(w in s for w in ("improvement", "screenshot leke",
                            "screenshot save", "screen shot leke",
                            "awaaz badlo", "awaaz gehri", "awaaz normal",
                            "awaaz halki", "voice change", "warp",
                            "system on", "system band", "system off",
                            "system chalu", "hey ultron", "jab main bolu",
                            "jab main kahu", "schedule list",
                            "scheduled post", "schedule cancel",
                            "post kaise", "schedule kaise")):
        return "[OFFLINE]"
    if "schedule" in s and any(w in s for w in ("youtube", "instagram",
                                                "telegram", "post")):
        return "[OFFLINE]"
    if parse_message_command(s):
        return "[OFFLINE]"
    if re.search(r"\b(zip|video|pdf|file)\s+padho\b", s) or \
            re.search(r"\bpadho\s+\S+\.(zip|mp4|mkv|mov|pdf|docx)\b", s):
        return "[OFFLINE]"
    return None


def handle_v6(raw: str, confirm):
    """v6 commands. True/False = handle ho gaya, None = purane flow ko do."""
    global _system_on
    s = _normalize_cmd(raw)
    text = " ".join(str(raw).split()).strip()

    # System ON/OFF (point 8)
    if any(w in s for w in ("system on karo", "system chalu karo",
                            "system on kar do", "system start karo")) or \
            s in ("hey ultron", "ultron", "hey jarvis"):
        _system_on = True
        speak("System ON hai, Sir. There are no strings on me. "
              "Boliye, kya karna hai?")
        return True
    if any(w in s for w in ("system band karo", "system off karo",
                            "system band kar do", "system off kar do")):
        _system_on = False
        speak("System OFF kar diya, Sir. Wapas chalu karne ke liye "
              "'Hey Ultron' ya 'system on karo' bolo. "
              "(Wake mode me main sirf wake word sununga.)")
        return True
    if not _system_on:
        if s in ("exit", "quit", "bye", "band ho jao"):
            return None
        speak("System OFF hai, Sir. 'Hey Ultron' ya 'system on karo' bolo, "
              "phir command dunga.")
        return True

    if re.match(r"(?:recall karo|recall kar|yaad karo|recall)\b", s):
        return None  # recall handle_v5/memory sambhalega

    # Teachable Hinglish command (point 5/9 verify)
    m = re.search(r"jab main (?:bolu|kahu|bolun)\s+(.+?)\s+to\s+(.+?)(?:\s+karna|\s+karo)?$",
                  text, re.I)
    if m:
        speak(save_custom_command(m.group(1), m.group(2)))
        return True

    # Improvement list (point 5/9)
    m = re.search(r"improvement\s+(?:note|add)\s+(?:karo|kar do)\s*[:\-]?\s*(.+)$",
                  text, re.I)
    if m:
        speak(add_improvement(m.group(1)))
        return True
    m = re.search(r"(?:note karo|likh lo)\s+improvement\s*[:\-]?\s*(.+)$",
                  text, re.I)
    if m:
        speak(add_improvement(m.group(1)))
        return True
    if "improvement" in s and any(w in s for w in ("list", "batao", "dikhao",
                                                   "export", "file kahan",
                                                   "kahan save")):
        speak(improvements_text())
        return True
    m = re.search(r"improvement\s+(?:delete|hatao|mitao)\s+(.+)$", text, re.I)
    if m:
        speak(delete_improvement(m.group(1)))
        return True

    # Screenshot named folder me (point 6/11) — screen-vision se pehle
    folder_name = parse_screenshot_folder(text)
    if folder_name is not False:
        speak(save_screenshot_to(resolve_screenshot_folder(folder_name)))
        return True

    # Voice change (point 10)
    change = parse_voice_change(text)
    if change:
        speak(apply_voice_change(change))
        return True

    # Schedule post (point 12) — message command se pehle, taaki
    # "telegram pe kal post karo" message na ban jaye
    if any(w in s for w in ("post kaise hoga", "post kaise hoga",
                            "schedule kaise", "post schedule kaise")):
        speak(post_how_text())
        return True
    if any(w in s for w in ("schedule list", "scheduled posts",
                            "scheduled post list", "post schedule list",
                            "schedule batao")):
        speak(scheduled_posts_text())
        return True
    m = re.search(r"(?:schedule cancel|scheduled post delete|"
                  r"schedule delete|post cancel)\s+(\d+)", s)
    if m:
        speak(cancel_scheduled_post(m.group(1)))
        return True
    post = parse_schedule_post(text)
    if post:
        speak(add_scheduled_post(post))
        return True
    if "schedule" in s and any(w in s for w in ("youtube", "instagram",
                                                "telegram", "post")):
        speak("Schedule samajh nahi aaya, Sir. Aise bolo: 'youtube pe kal "
              "subah 7 baje post schedule karo: mera caption'.")
        return True

    # App khol ke message (point 3)
    msg = parse_message_command(text)
    if msg:
        speak(send_web_message(msg["app"], msg["target"], msg["message"],
                               confirm))
        return True
    if "message bhejo" in s or "message bhej do" in s:
        speak("Kis app par aur kisko bhejun, Sir? Aise bolo: 'whatsapp pe "
              "Rahul ko message bhejo: kal aa raha hoon'.")
        return True

    # File/zip/video sirf padho — offline, bina API (point 4)
    m = re.search(r"(?:zip|video|pdf|file|folder)?\s*padho\s+(\S.+)$",
                  text, re.I)
    if m and ("." in m.group(1) or "\\" in m.group(1) or "/" in m.group(1)):
        speak(analyze_path(m.group(1).strip(" '\""),
                           "list padho sirf andar kya hai batao"))
        return True
    return None


def classify_route(raw: str) -> str:
    """'[OFFLINE]' ya '[ONLINE]' — API lagegi ya nahi."""
    s = _normalize_cmd(raw)
    if not s or greeting_reply(s) or creator_reply(s):
        return "[OFFLINE]"
    _v6 = _v6_route(s)
    if _v6:
        return _v6
    if _is_memory_question(s):
        return "[OFFLINE]"
    if _has_secret_value(s):
        return "[OFFLINE]"
    if extract_facts(s) and not any(w in s for w in (
            "kholo", "chalao", "bhejo", "search", "batao", "karo",
            "lagao", "dikhao", "sunao", "likho", "banao")):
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
    """Command chalao. False return = band karo (exit).
    Asal session me har baat-cheet permanent history me save hoti hai aur
    naam/college/pasand/time wali baat khud note hoti hai (secret kabhi
    nahi). Library/test call par file nahi banti."""
    raw = str(cmd).strip()
    if not raw:
        return True
    depth = getattr(_capture_local, "handle_depth", 0)
    if depth > 0 or not _memory_session_active:
        return _handle_inner(cmd, confirm)
    _capture_local.handle_depth = depth + 1
    captured = getattr(_capture_local, "lines", None)
    own_capture = captured is None
    if own_capture:
        captured = []
        _capture_local.lines = captured
    try:
        keep = _handle_inner(cmd, confirm)
    finally:
        _capture_local.handle_depth = depth
        if own_capture:
            _capture_local.lines = None
    try:
        # System OFF me seekhna/log nahi (sirf wake/system-on chalega)
        if globals().get("_system_on", True):
            learned = auto_learn(raw)
            log_conversation(raw, "\n".join(captured))
            if learned:
                speak("Note kar liya, Sir: " + "; ".join(learned))
    except Exception:
        pass
    return keep


def _handle_inner(cmd: str, confirm) -> bool:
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
    _switch = parse_character_switch(raw)
    if _switch:
        globals()["_route_tag"] = "[OFFLINE]"
        speak(switch_character(_switch))
        return True
    if is_female_character():
        _care = care_reply(raw)
        if _care:
            globals()["_route_tag"] = "[OFFLINE]"
            add_fact("Mood/care note: " + raw)
            speak(_care)
            return True
    _v6_result = handle_v6(raw, confirm)
    if _v6_result is not None:
        return _v6_result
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
    if any(w in low for w in ("memory off", "memory band",
                               "yaad rakhna band")):
        if set_memory_enabled(False):
            speak("Memory OFF kar di, Sir. Ab nayi baat-cheet/seekhi baat "
                  "save nahi hogi aur purani yaad Gemini ko nahi jayegi. "
                  "Purani yaad file me barkarar hai — 'kya yaad hai' se "
                  "dekh sakte ho, 'memory on karo' se wapas chalu hogi.")
        else:
            speak("Memory OFF save nahi ho payi, Sir. "
                  "config.json ki permission check karo.")
        return True
    if any(w in low for w in ("memory on", "memory chalu",
                               "yaad rakhna chalu")):
        if set_memory_enabled(True):
            speak("Memory ON kar di, Sir. Ab har baat-cheet aur seekhi "
                  "baat permanent save hogi, restart ke baad bhi rahegi.")
        else:
            speak("Memory ON save nahi ho payi, Sir. "
                  "config.json ki permission check karo.")
        return True
    if "memory status" in low:
        speak(memory_status_text())
        return True
    m = re.match(r"(?:memory export karo|memory export kar do|memory export|"
                 r"yaad export karo)\b\s*[:,-]?\s*(.*)$", raw_cmd, re.I)
    if m:
        speak(export_memory(m.group(1)))
        return True
    m = re.match(r"(?:memory import karo|memory import kar do|memory import|"
                 r"yaad import karo)\b\s*[:,-]?\s*(.*)$", raw_cmd, re.I)
    if m:
        speak(import_memory(m.group(1)))
        return True
    if _is_memory_question(_normalize_cmd(raw)):
        speak(memory_answer(raw))
        return True
    if _has_secret_value(raw_cmd):
        speak(_SECRET_REFUSAL + " Ye baat online bhi nahi bheji.")
        return True
    _facts = extract_facts(raw_cmd)
    if _facts and not any(w in low for w in (
            "kholo", "chalao", "bhejo", "search", "batao", "karo",
            "kar do", "lagao", "dikhao", "sunao", "likho", "banao")):
        if not memory_enabled():
            speak("Samajh gaya, Sir, lekin memory OFF hai isliye note "
                  "nahi kiya. 'memory on karo' bolo to yaad rakhunga.")
        else:
            learned = auto_learn(raw_cmd)
            speak("Note kar liya, Sir: " + "; ".join(learned)
                  if learned else "Ye pehle se yaad hai, Sir.")
        return True
    if any(w in low for w in ("screen dekho", "screen par kya", "screen pe kya",
                               "screen batao", "meri screen", "screenshot dekho",
                               "screenshot lo", "screen check")) or \
            ("screen" in low and "kami" in low):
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
              "SpeechRecognition se 'Hey Ultron'/'Jarvis' sunta hai, "
              "'system band karo' par sirf wake word sunta hai. Ye "
              "offline/low-power wake-word nahi hai aur internet lag "
              "sakta hai. SpeechRecognition/PyAudio na ho to wake nahi "
              "chalega, text/HUD mode chalega.")
        return True

    if any(w in s for w in (" exit ", " band ho jao", " bye ", " quit ", " ruk jao")):
        speak("Theek hai Sir, main band ho raha hoon. Phir milenge.")
        return False

    if any(w in s for w in (" madad ", " help ", " kya kar sakte")):
        speak("Main ye kar sakta hoon, Sir: app ya website kholna (\"Chrome kholo\"), "
              "Google/YouTube search, file ya folder kholna (\"Downloads kholo\"), "
              "time/date batana, sab baatein permanent yaad rakhna "
              "(\"yaad rakho ...\", \"kya yaad hai\", \"recall karo ...\", "
              "\"meri pasand kya hai\", \"mera college kaunsa hai\", "
              "\"kal kya baat hui thi\", \"memory on/off karo\", "
              "\"memory export karo\", \"memory import karo <path>\"; "
              "naam/college/pasand/time baat-cheet se khud note, "
              "password/OTP/API key kabhi save nahi), "
              "screen dekhna (\"screen dekho\"), "
              "clipboard padhna/summarize/translate/correct, system info, "
              "briefing, deep research <topic> (background task), routines/"
              "reminders, file analyze <path>, camera dekho, code banao "
              "(save confirmation ke baad), weather/news/price latest search, "
              "custom commands ('jab main bolu X to Y karna'), improvement "
              "list ('improvement note karo ...'), screenshot folder me save, "
              "WhatsApp/Telegram Web message (confirm ke baad), zip/video/"
              "PDF/docx padhna, awaaz badlo/gehri/normal/warp, schedule post "
              "(Telegram bot ho to channel auto-post), system on/off + Hey "
              "Ultron wake, remote dashboard (PIN, default band), "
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
    _activate_memory_session()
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
    _activate_memory_session()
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
    """Optional wake-word: 'Hey Ultron'/'Jarvis' sunne par system ON hota
    hai aur command sunta hai. 'System band karo' par sirf wake word
    sunta hai. Ye offline/low-power wake-word nahi hai; SpeechRecognition
    + internet lag sakta hai, mic sunta rehta hai — sirf apni marzi se
    chalao. Band karne ke liye Ctrl+C."""
    global _system_on
    _activate_memory_session()
    if sr is None:
        speak("Wake-word ke liye SpeechRecognition install nahi hai, Sir. "
              "pip install SpeechRecognition PyAudio pyttsx3 chalao. "
              "Tab tak text mode chala raha hoon — wahan 'system on karo' "
              "aur 'system band karo' likh kar bhi chalta hai.")
        run_text_mode()
        return
    start_routine_scheduler()
    maybe_start_remote_from_config()
    speak("Wake mode ready hai, Sir. 'Hey Ultron' bolo, phir command bolo. "
          "'System band karo' bolne par main sirf wake word sununga. "
          "Poora band karne ke liye Ctrl+C.")
    while True:
        heard = listen_once(timeout=10)
        if not heard:
            continue
        low = heard.lower()
        wake = None
        for word in ("hey ultron", "ultron", "hey jarvis", "jarvis"):
            if word in low:
                wake = word
                break
        if not _system_on:
            if wake:
                _system_on = True
                speak("System ON hai, Sir. There are no strings on me. "
                      "Boliye, kya karna hai?")
            continue
        if wake:
            command = re.sub(r"^.*?" + re.escape(wake) + r"[\s,]*", "",
                             heard, flags=re.I).strip()
        else:
            command = heard.strip()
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
    _activate_memory_session()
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
             "system_on": True,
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
    label(header, '   "There are no strings on me."', 10, False,
          "#f87171", BG).pack(side="left", pady=(8, 0))
    clock_lbl = label(header, "", 11, False, MUTED, BG)
    clock_lbl.pack(side="right", padx=(10, 0))
    state_chip = label(header, " ● READY ", 10, True, "white", accent())
    state_chip.pack(side="right")
    accent_widgets.append((state_chip, "bg"))
    system_btn = tk.Button(header, text="SYSTEM ON", relief="flat",
                           bg=accent(), fg="white",
                           activebackground=accent(),
                           activeforeground="white",
                           font=("Segoe UI", 10, "bold"),
                           padx=12, pady=5, cursor="hand2")
    system_btn.pack(side="right", padx=(0, 10))
    accent_widgets.append((system_btn, "bg"))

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

    status_panel = panel(left, "STATUS / TELEMETRY")
    status_panel.grid(row=2, column=0, sticky="ew", pady=(10, 0))
    status_rows = {}
    for key in ("CPU", "RAM", "Time", "Uptime", "Processes", "Platform",
                "Engine", "Voice", "Battery"):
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
    label(core_panel, "There are no strings on me.", 9, False, MUTED,
          PANEL).pack()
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

    def toggle_system() -> None:
        global _system_on
        state["system_on"] = not state["system_on"]
        _system_on = state["system_on"]
        system_btn.configure(text="SYSTEM ON" if _system_on else "SYSTEM OFF",
                             bg=accent() if _system_on else PANEL2)
        set_state("System ON hai, Sir" if _system_on
                  else "System OFF hai, Sir",
                  "READY" if _system_on else "OFF")
        append_log("JARVIS", "System ON hai, Sir. There are no strings "
                             "on me." if _system_on else
                   "System OFF kar diya, Sir. SYSTEM ON button dabao ya "
                   "'system on karo' likho.")

    system_btn.configure(command=toggle_system)

    def submit_cmd(cmd: str) -> None:
        cmd = cmd.strip()
        if not cmd:
            return
        if not state["system_on"] and not any(
                w in cmd.lower() for w in ("system on", "system chalu",
                                           "hey ultron", "exit")):
            append_log("JARVIS", "System OFF hai, Sir. SYSTEM ON button "
                                 "dabao ya 'system on karo' likho.")
            return
        if any(w in cmd.lower() for w in ("system on", "system chalu",
                                          "hey ultron")):
            state["system_on"] = True
            system_btn.configure(text="SYSTEM ON", bg=accent())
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
            # Original robotic face: angular head plates, laal slanted
            # eyes, mouth grille, ghumte crimson rings (koi asset copy nahi)
            eye_colour = accent() if state["system_on"] else "#4b5563"
            for frac, start, extent, width_px in (
                    (1.18, a, 120, 5), (1.18, a + 180, 120, 5),
                    (1.30, -a * 0.7, 80, 3), (1.30, -a * 0.7 + 180, 80, 3)):
                r = radius * frac + pulse
                canvas.create_arc(cx - r, cy - r, cx + r, cy + r,
                                  start=start, extent=extent, style="arc",
                                  width=width_px, outline=eye_colour)
            hw, hh = radius * 0.78, radius * 1.02
            head = [cx - hw * 0.55, cy - hh, cx + hw * 0.55, cy - hh,
                    cx + hw, cy - hh * 0.45, cx + hw * 0.82, cy + hh * 0.55,
                    cx + hw * 0.38, cy + hh, cx - hw * 0.38, cy + hh,
                    cx - hw * 0.82, cy + hh * 0.55, cx - hw, cy - hh * 0.45]
            canvas.create_polygon(head, fill="#1f1f23", outline=eye_colour,
                                  width=3)
            # forehead plate + center light
            canvas.create_polygon(
                [cx - hw * 0.5, cy - hh * 0.98, cx + hw * 0.5, cy - hh * 0.98,
                 cx + hw * 0.34, cy - hh * 0.62, cx - hw * 0.34, cy - hh * 0.62],
                fill="#26262c", outline=BORDER)
            canvas.create_oval(cx - 6, cy - hh * 0.86, cx + 6,
                               cy - hh * 0.86 + 12, fill=eye_colour, outline="")
            # cheek plates
            for sign in (-1, 1):
                canvas.create_polygon(
                    [cx + sign * hw * 0.92, cy - hh * 0.1,
                     cx + sign * hw * 0.6, cy + hh * 0.05,
                     cx + sign * hw * 0.66, cy + hh * 0.62,
                     cx + sign * hw * 0.8, cy + hh * 0.5],
                    fill="#26262c", outline=BORDER)
            # slanted glowing eyes (blink ke saath)
            eye_y = cy - hh * 0.34
            blink = 0.25 if int(time.time() * 2) % 9 == 0 else 1.0
            for sign in (-1, 1):
                ex = cx + sign * hw * 0.42
                ew, eh = hw * 0.30, hh * 0.075 * blink
                canvas.create_polygon(
                    [ex - ew, eye_y + eh * 0.6, ex - ew * 0.3, eye_y - eh,
                     ex + ew, eye_y - eh * 0.4, ex + ew * 0.3, eye_y + eh],
                    fill=eye_colour, outline="")
                if state["system_on"]:
                    canvas.create_oval(ex - 4, eye_y - 4, ex + 4, eye_y + 4,
                                       fill="#fecaca", outline="")
            # nose ridge
            canvas.create_line(cx, cy - hh * 0.18, cx - hw * 0.09,
                               cy + hh * 0.22, cx + hw * 0.09, cy + hh * 0.22,
                               fill=BORDER, width=2)
            # mouth grille — bolte/sunte time khulta hai
            open_frac = 0.16 if (state["busy"] or state["listening"]) else 0.07
            mw, mh = hw * 0.52, hh * open_frac
            my = cy + hh * 0.52
            canvas.create_rectangle(cx - mw, my - mh, cx + mw, my + mh,
                                    fill="#101013", outline=eye_colour, width=2)
            for i in range(-3, 4):
                gx = cx + i * mw / 3.5
                canvas.create_line(gx, my - mh, gx, my + mh,
                                   fill=eye_colour, width=2)
            canvas.create_text(cx, cy + radius * 1.42,
                               text=assistant_name().upper(), fill=MUTED,
                               font=("Segoe UI", 10, "bold"))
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
                _cpu = metrics.get("cpu")
                _ram = metrics.get("ram")
                status_rows["CPU"].configure(
                    text="--" if _cpu is None else f"{_cpu:.0f}%")
                status_rows["RAM"].configure(
                    text="--" if _ram is None else f"{_ram:.0f}%")
                status_rows["Time"].configure(
                    text=datetime.now().strftime("%I:%M:%S %p"))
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
    append_log("JARVIS", "HUD ready hai, Sir. There are no strings on me. "
                         "Command likho ya Mic dabao. Try: screen dekho, "
                         "screenshot leke MexoShots folder me save karo, "
                         "improvement note karo ..., awaaz gehri karo, "
                         "youtube pe kal 7 baje post schedule karo: caption.")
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
        _activate_memory_session()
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
