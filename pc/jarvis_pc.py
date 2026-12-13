#!/usr/bin/env python3
"""
Mexo JARVIS for PC (Windows first, Linux/macOS par bhi basic commands chalte hain).

- Text mode hamesha chalta hai:  python jarvis_pc.py
- Voice mode (optional):        python jarvis_pc.py --voice
  (pip install SpeechRecognition PyAudio pyttsx3 chahiye; na ho to text mode)

Gemini API key code me kabhi mat likho. Do tareeke:
  1) Environment variable:  GEMINI_API_KEY
  2) Isi folder me config.json banao (config.example.json copy karke key dalo)

Sab free hai. Koi paid service nahi.
"""

import json
import os
import platform
import re
import shutil
import subprocess
import sys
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

_tts_engine = None


def speak(text: str) -> None:
    """JARVIS ki awaaz (pyttsx3 ho tabhi). Text hamesha screen par bhi aata hai."""
    print(f"JARVIS: {text}")
    global _tts_engine
    if pyttsx3 is None:
        return
    try:
        if _tts_engine is None:
            _tts_engine = pyttsx3.init()
            _tts_engine.setProperty("rate", 165)  # thoda slow, gehri feel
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


def pick_flash_models(models) -> list:
    """Models list se generateContent wale flash model, naya version pehle."""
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
        variant = (2 if "lite" in lower else 0) + \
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
    return pick_flash_models(data.get("models", []))


def ask_gemini(question: str) -> str:
    key = load_api_key()
    if not key:
        return ("Is sawaal ke liye Gemini key chahiye, Sir. config.example.json ko "
                "config.json naam se copy karke usme apni free Gemini API key dalo, "
                "ya GEMINI_API_KEY environment variable set karo. "
                "Key free milti hai: aistudio.google.com/apikey")
    system = ("You are JARVIS, a smart personal assistant. Reply short and clear "
              "(2-4 lines unless asked for detail). If the user writes Hinglish, "
              "reply in simple Hinglish. If English, reply in English. "
              "Never invent facts; if unsure, say so plainly.")
    body = json.dumps({
        "systemInstruction": {"parts": [{"text": system}]},
        "contents": [{"role": "user", "parts": [{"text": question}]}],
    }).encode("utf-8")
    def call(model: str):
        """(text, http_code) — text mile to jawab, warna code se faisla."""
        url = f"{API_BASE}/models/{model}:generateContent"
        req = urllib.request.Request(url, data=body, method="POST", headers={
            "Content-Type": "application/json",
            "x-goog-api-key": key,
        })
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            parts = (data.get("candidates", [{}])[0]
                     .get("content", {}).get("parts", []))
            return "".join(x.get("text", "") for x in parts).strip(), 200
        except urllib.error.HTTPError as e:
            return "", e.code
        except Exception:
            return "", 0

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
        return text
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
            return text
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

    if any(w in s for w in (" exit ", " band ho jao", " bye ", " quit ", " ruk jao")):
        speak("Theek hai Sir, main band ho raha hoon. Phir milenge.")
        return False

    if any(w in s for w in (" madad ", " help ", " kya kar sakte")):
        speak("Main ye kar sakta hoon, Sir: app ya website kholna (\"Chrome kholo\"), "
              "Google/YouTube search, file ya folder kholna (\"Downloads kholo\"), "
              "time/date batana, PC lock/sleep/restart/shutdown (pehle poochh kar), "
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

    # General sawaal -> Gemini
    speak(ask_gemini(raw))
    return True


def text_confirm(question: str) -> bool:
    try:
        ans = input(f"JARVIS: {question} ").strip().lower()
    except EOFError:
        return False
    return ans in ("haan", "han", "ha", "yes", "y", "ok", "kar do", "karo")


def run_text_mode() -> None:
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


if __name__ == "__main__":
    if "--voice" in sys.argv:
        run_voice_mode()
    else:
        run_text_mode()
