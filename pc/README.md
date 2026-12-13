# JARVIS for PC

Mexo ka personal JARVIS — Windows PC ke liye. Hinglish samajhta hai. Default Gemini/local features free-tier par hain; optional Higgs TTS paid hai (default band).

## Chalana kaise hai (simple steps)

1. **Python install karo** — python.org se Python 3 download karke install karo.
   Install karte time **"Add Python to PATH"** par tick zaroor karo.
2. Is folder ko extract karke kholo.
3. Folder ke andar khaali jagah par **Shift + Right Click** → **"Open PowerShell window here"**
   (ya address bar me `powershell` likh ke Enter).
4. Ye command chalao:

   ```
   python jarvis_pc.py
   ```

5. JARVIS ready. Command likho, jaise:
   - `chrome kholo`
   - `youtube pe arijit singh search karo`
   - `downloads kholo`
   - `time kya hai`
   - `yaad rakho mera naam Mexo hai` → phir `kya yaad hai`
   - `screen dekho` / `clipboard padho` / `system info`
   - `pc lock karo` (pehle poochhega, `haan` likhne par hi karega)
   - Band karne ke liye: `exit`

## HUD mode (dark window, animated ring)

```
python jarvis_pc.py --hud
```

v3 me poora 3-column graphite/crimson HUD khulega — SYSTEMS gauges, NETWORK
sparkline, STATUS, TASKS/ROUTINES, beech me reactor/face + BRIEFING, right me
COMMUNICATIONS + COMMAND (Attach/Mic/Interrupt/Send). Saare commands chalte
hain; shutdown/restart par confirmation popup aayega. Kuch install nahi karna —
tkinter Python ke saath aata hai. Live gauges ke liye `psutil` optional hai.
Agar window na khule to JARVIS khud text mode me aa jayega. Poori v3 guide
neeche wale section me hai.

## Sawaal-jawab (Gemini) ke liye key

Bina key ke upar wale saare commands chalte hain. Koi bhi sawaal poochhne ke liye
free Gemini key chahiye:

1. Browser me kholo: **aistudio.google.com/apikey** → Google account se login → **Create API key**.
2. Is folder me `config.example.json` file ko copy karke naam **`config.json`** rakho.
3. `config.json` kholo aur `YAHAN_APNI_FREE_GEMINI_KEY_DALO` ki jagah apni key dalo, save karo.
4. JARVIS dobara chalao aur poochho: `bharat ki rajdhani kya hai`

**Dhyaan do:** `config.json` apni key ke saath kisi ko mat bhejo, GitHub par mat dalo.

## Voice mode (bol kar command)

1. PowerShell me ek baar ye chalao:

   ```
   pip install -r requirements.txt
   ```

2. Phir chalao:

   ```
   python jarvis_pc.py --voice
   ```

3. Enter dabao, phir bolo. JARVIS awaaz me bhi jawab dega.

Agar PyAudio install me error aaye to ghabrao mat — text mode bina iske bhi
poora chalta hai, sirf bolna/sunna nahi hoga.

## Naye v2 features

### Memory (yaad rakhna)

- `yaad rakho <baat>` — jaise `yaad rakho mera exam Monday ko hai`
- `kya yaad hai` — saari yaad rakhi baatein list me
- `yaad bhool jao <baat>` — usse milti baat mita dega
- `saari yaad mita do` — pehle confirmation poochhega, phir sab mitayega

Yaadein isi folder ki **`memory.json`** file me sirf tumhare PC par rehti
hain. Gemini se sawaal poochhne par ye context me jati hain, taaki jawab
tumhare hisaab se mile. `memory.json` kisi ko mat bhejo.

### Screen vision (screen dekhna)

Ek baar install karo:

```
pip install pillow
```

Phir bolo `screen dekho` ya `screen par kya hai` — JARVIS screenshot leke
Gemini ko bhejega aur batayega screen par kya hai (error samajhne me kaam
aayega). Gemini key chahiye (upar wala section). **Dhyaan do:** screenshot
Gemini ko jata hai, isliye password/OTP/bank page screen par khula ho to ye
command mat chalao.

### Clipboard

`clipboard padho` — jo copy kiya hai woh padh ke sunayega (lamba ho to pehle
500 characters). Windows/macOS par seedha chalta hai; Linux par `xclip` ya
`wl-clipboard` chahiye.

### System info

`system info`, `cpu ram` ya `battery kitni hai` — PC ki jaankari. Puri live
jaankari (CPU %, RAM, battery %) ke liye ek baar:

```
pip install psutil
```

Bina psutil ke bhi basic jaankari (Windows version, disk space, cores) milegi.

## Commands ki list

| Bolo / likho | Kya hoga |
|---|---|
| `notepad kholo` / `chrome kholo` / `spotify kholo` | App khulega |
| `youtube kholo` / `gmail kholo` / `github kholo` | Website khulegi |
| `downloads kholo` / `desktop kholo` | Folder khulega |
| `youtube pe <gaana> search karo` | YouTube search |
| `google pe <cheez> search karo` | Google search |
| `time kya hai` / `aaj ka din kya hai` | Time / date |
| `yaad rakho <baat>` | Baat memory.json me save |
| `kya yaad hai` | Saari yaadein list me |
| `yaad bhool jao <baat>` | Woh yaad mita do |
| `saari yaad mita do` | Confirmation ke baad saari yaad saaf |
| `screen dekho` / `screen par kya hai` | Screenshot Gemini ko, jawab Hinglish me (Pillow + key chahiye) |
| `clipboard padho` | Copy kiya hua text padhega (500 chars tak) |
| `system info` / `cpu ram` / `battery kitni hai` | PC ki jaankari (puri ke liye psutil) |
| `pc lock karo` / `sleep karo` / `restart karo` / `pc band karo` | Pehle confirmation, phir action |
| Koi bhi sawaal | Gemini se jawab (key chahiye) |
| `exit` | JARVIS band |

## v2.1 — Fast mode + voice preset

`config.json` me ye options bhi dal sakte ho:

```json
{
  "gemini_api_key": "TUMHARI_KEY",
  "fast_mode": true,
  "voice_preset": "ultron"
}
```

- `fast_mode: true` (default) — halki request, chhota tez jawab, streaming
  clause-by-clause bolna, `[pehla jawab 0.8s]` latency print.
- `voice_preset` — `ultron` (gehri awaaz, rate 150), `jarvis` (165),
  `normal` (180). pyttsx3 me pitch control nahi hota, isliye PC par gehri
  feel rate se aati hai. Exact film awaaz nahi hai, usi feel ki tuning hai.
- Aur gehri Hindi male awaaz chahiye to optional: `pip install edge-tts`
  karke Microsoft ki `hi-IN-MadhurNeural` voice ko pitch down
  (`--pitch=-25Hz`) karke use kar sakte ho — internet lagega, isliye
  default band rakha hai.

## v3 PC — Ultron-style HUD + naye functions

HUD chalao:

```
python jarvis_pc.py --hud
```

Layout original code me banaya gaya hai, Ultron repo ka code/assets copy nahi
kiya gaya: near-black graphite + crimson theme, upar assistant name +
clock/date + state chip, left me **SYSTEMS** gauges (CPU/RAM/GPU/TEMP —
jo sensor na mile wahan imaandaari se `--`), **NETWORK** sparkline,
**STATUS** (uptime/processes/platform/engine/voice/battery),
**TASKS/ROUTINES** panel, beech me reactor ya face canvas + state line +
waveform + **BRIEFING** panel, right me **COMMUNICATIONS** log +
**COMMAND** input, Attach/Analyze/Mic/Interrupt/Send buttons, aur neeche
footer status strip. Accent (crimson/cyan/amber/green) aur style
(reactor/face) HUD buttons se badalte hain aur `config.json` me save rehte hain.

### Naye commands

| Bolo / likho | Kya hoga |
|---|---|
| `briefing` | Time/date, system halat, aaj ke routines, tasks, memory count + Gemini key ho to latest headlines/mausam sources ke saath |
| `deep research <topic>` | Background task me Google Search grounding wali structured report; `tasks`, `task 1 result` |
| `routine add daily 7:00 am exercise` | Roz ka reminder (`routines.json` me local save) |
| `har roz subah 7 baje dawai yaad dilana` | Hinglish routine bhi chalega |
| `routine add weekly monday 9 baje class` | Weekly routine |
| `routines` / `routine toggle 1` / `routine delete 1` | List / ON-OFF / delete |
| `file analyze C:\path\file.py` | Text/code/image file analyze; folder ho to listing + kuch text files |
| HUD **Attach** → **Analyze** | File/folder attach karke samjhao/summarize karo |
| `clipboard summarize karo` | Copy kiye text ka summary |
| `clipboard translate karo` / `clipboard correct karo` | Anuvaad / grammar theek |
| `aaj ka mausam kya hai` / `latest news` / `gold price kya hai` | Google Search grounding se latest jawab + sources |
| `code banao python me calculator save as calc.py` | Code banega; file save sirf tumhare confirmation ke baad, `generated/` folder me |
| `camera dekho` | Webcam photo Gemini ko (optional `opencv-python` chahiye) |
| `custom command add study mode = youtube pe lofi search karo` | Safe shortcut; phir sirf `study mode` bolo |
| `custom commands` | Shortcuts ki list (`custom_commands.json` / config se) |
| `accent cyan karo` / `hud style face karo` | HUD rang/style, config me save |
| `provider status` | Gemini ya OpenAI-compatible provider ki halat |
| `live mode status` | Gemini Live / Sophon / Higgs ki sachchai, fake nahi |
| `remote dashboard status` | LAN dashboard ki halat |

### Provider settings (OpenAI-compatible)

Default provider Gemini hai. Koi aur OpenAI-compatible endpoint use karna ho
to `config.json` me:

```json
{
  "provider": "openai_compatible",
  "openai_compatible": {
    "base_url": "https://api.example.com/v1",
    "model": "model-name"
  }
}
```

Key chat/code me mat dalo — `OPENAI_COMPATIBLE_API_KEY` environment variable
me rakho (ya sirf apne PC ki `config.json` me, jo kisi ko bhejni nahi hai).
Note: live Google Search grounding Gemini se hoti hai; doosre provider ka
latest-news jawab purana ho sakta hai, JARVIS ye saaf batayega.

### Remote dashboard (phone se, sirf ghar ka Wi-Fi)

Default **band** hai. Chalane ke liye `config.json` me `remote.enabled: true`
aur `remote.pin` set karo (ya `JARVIS_REMOTE_PIN` environment variable), phir
bolo `remote dashboard chalao`. Phone ke browser me PC ka LAN address kholo
(JARVIS bata dega), PIN dalo, command bhejo. **Shutdown/restart/lock/delete
jaisi sensitive commands remote se blocked hain** — woh PC par confirmation
ke saath hi hongi. Dashboard ko internet par port-forward mat karo.

### Voice: push-to-talk, wake-word, emotion, Higgs

- HUD ka **Mic** button push-to-talk hai. `python jarvis_pc.py --wake`
  "Jarvis" sunne par command sunta hai — ye offline/low-power wake-word
  nahi hai, SpeechRecognition + internet lag sakta hai, aur mic sunta rehta
  hai, isliye sirf apni marzi se chalao.
- **Interrupt** button chalti awaaz rokta hai.
- Text ke mood cues (dukhi/gussa/khush/urgent/confused) se jawab ka tone aur
  bolne ki speed halki si badalti hai. Ye voice-tone analysis nahi hai.
- **Higgs TTS 3.1 (optional, paid):** Boson API se expressive male voice
  (`murdock` deep/theatrical, `adam` bhi hai). `config.json` me
  `higgs_tts.enabled: true` karo aur key `BOSON_API_KEY` environment
  variable me rakho. Naye account par $10 trial credit milta hai, uske baad
  paid hai — hamesha free nahi. Key na ho ya API fail ho to JARVIS khud
  purani local awaaz (pyttsx3) par aa jayega.

### Sophon aur Gemini Live — sach wali limit

- **Sophon-Realtime** full-duplex voice model hai jo tone/emotion sunta hai
  aur voice cloning karta hai, lekin khud chalane ke liye bada GPU chahiye
  (chhota 4B build lagbhag 24 GB GPU / 16 GB Mac, bade builds 80 GB GPU).
  Hosted API ke liye unke console se API key lagegi. Is build me
  `config.json` me Sophon settings ka placeholder hai, lekin realtime audio
  client joda nahi gaya hai — JARVIS isse fake nahi karega.
- **Gemini Live** realtime voice bhi is build me fake nahi hai; uske liye
  alag mic-streaming/speaker-streaming/barge-in pipeline chahiye. Abhi
  push-to-talk/wake-word + streaming clause-by-clause bolna chal raha hai.
  `live mode status` bolne par JARVIS yahi halat batayega.

### Safety notes

- Saari keys sirf environment variable ya apne PC ki `config.json` me rakho.
  `config.json`, `memory.json`, `routines.json` kisi ko mat bhejo.
- Custom commands me power/delete wali command nahi rakh sakte; koi
  download kiya hua plugin code execute nahi hota.
- Screen/camera vision me photo Gemini ko jati hai — password/OTP/bank
  screen par ye commands mat chalao.
