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

### Memory (yaad rakhna) — permanent, sab baatein

JARVIS sab baatein yaad rakhta hai, PC band/restart ke baad bhi:

- **Har baat-cheet** isi folder ki **`memory.json`** me save hoti hai
  (aakhri 400 baat-cheet). Seekhi baatein bhi wahin rehti hain.
- **Khud seekhta hai:** baat-cheet me `mera naam ... hai`,
  `mera college ... hai`, `mujhe ... pasand hai`,
  `main roz subah 7 baje uthta hoon` jaisi baat bolo to khud note kar
  lega aur "Note kar liya, Sir" bolega. Naam/college badlo to purana
  jawab badal jayega.
- **Password/OTP/API key kabhi save nahi hota** — aisi baat bolo to
  JARVIS saaf mana karega, aur woh baat online (Gemini) bhi nahi jayegi.
- Routine (`routines.json`), scheduled post (`scheduled_posts.json`),
  improvement (`improvements.json`) aur teachable shortcut
  (`custom_commands.json`) bhi permanent save rehte hain, aur recall/
  export me sab ek saath aate hain.

| Bolo / likho | Kya hoga |
|---|---|
| `yaad rakho <baat>` | Baat permanent yaad (jaise `yaad rakho mera exam Monday ko hai`) |
| `kya yaad hai` | Saari yaad rakhi baatein + baat-cheet/routine/shortcut count |
| `recall karo <cheez>` | Us cheez se milti yaad dhundh kar batayega (offline) |
| `meri pasand kya hai` / `mera college kaunsa hai` / `mera naam kya hai` | Yaad se seedha jawab (offline, bina API) |
| `kal kya baat hui thi` / `aaj kya baat hui thi` | Us din ki save baat-cheet |
| `yaad bhool jao <baat>` | Woh baat yaad + baat-cheet history dono se mit jayegi |
| `saari yaad mita do` | Pehle confirmation, phir saari yaad + history saaf (routine/shortcut alag hain, woh nahi mitege) |
| `memory off karo` / `memory on karo` | OFF me nayi baat save nahi hogi aur purani yaad Gemini ko nahi jayegi; purani yaad file me barkarar rahegi. Config me `"memory_enabled": true/false` bhi hai |
| `memory status batao` | Memory ON/OFF, kitni baatein, file kahan hai |
| `memory export karo` | Isi folder me `memory-export-<date-time>.json` file banegi (chaaho to path bhi bolo: `memory export karo D:\\meri-memory.json`) |
| `memory import karo <path>` | Dusre device ki export file merge hogi — duplicate nahi banega, secret wali entry skip hogi, purani yaad mitegi nahi |

Gemini se sawaal poochhne par yaadein context me jati hain (memory ON ho
tab), taaki jawab tumhare hisaab se mile. `memory.json` aur export file
me tumhari personal baatein hain — kisi aur ko mat bhejo.

#### Phone-PC memory sync (file se)

Cloud sync nahi hai; ek JSON file bhej kar dono device ki yaad ek jaisi
kar sakte ho:

**Phone se PC par:**

1. Phone JARVIS me memory export karo — wahan export file
   (`memory-export-....json`) banegi.
2. Woh file PC par bhejo (USB cable, WhatsApp/Telegram me khud ko
   document bhej kar, ya Bluetooth) aur JARVIS wale folder me rakho.
3. PC JARVIS me bolo: `memory import karo memory-export-....json`
   (file dusri jagah ho to poora path bolo, jaise
   `memory import karo C:\Users\Tum\Downloads\memory-export.json`).
4. JARVIS batayega kitni baatein/routine/shortcut merge hue, kitne
   duplicate skip hue. Phir `mera college kaunsa hai` bol ke check kar lo.

**PC se phone par (ulta):**

1. PC JARVIS me bolo: `memory export karo` — isi folder me
   `memory-export-<date-time>.json` banegi.
2. Woh file phone par bhejo (USB/WhatsApp/Telegram document/Bluetooth).
3. Phone JARVIS me memory import se woh file chuno — phone ki purani
   yaad ke saath merge ho jayegi, duplicate nahi banega.

Dhyaan do: import **merge** karta hai, overwrite nahi — dono device par
alag-alag seekhi baatein dono jagah aa jayengi. Export file me password/
OTP/API key kabhi nahi jata (woh save hi nahi hota), phir bhi file sirf
apne device par rakho, kisi aur ko mat bhejo.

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
| `yaad rakho <baat>` | Baat permanent memory.json me save |
| `kya yaad hai` / `recall karo <cheez>` / `meri pasand kya hai` / `kal kya baat hui thi` | Yaad/baat-cheet se offline jawab |
| `memory on/off karo` / `memory export karo` / `memory import karo <path>` | Memory band/chalu, phone-PC sync file |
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

## v6 PC — Ultron HUD + naye commands

HUD chalao: `python jarvis_pc.py --hud` — crimson/laal theme, beech me
original robotic face drawing (angular head plates, laal slanted eyes,
mouth grille, ghumte laal rings — koi film asset copy nahi), side me
SYSTEMS gauges + NETWORK + STATUS/TELEMETRY (CPU/RAM/time) panels,
"There are no strings on me" tagline, aur header me **SYSTEM ON/OFF
button**. OFF karne par commands ruk jate hain; ON button ya
`system on karo` likhne se wapas chalu. Reactor style bhi hai
(`hud style reactor karo` / Reactor/Face button).

| Bolo / likho | Kya hoga |
|---|---|
| `screen dekho` / `screen me kya kami hai` | Screenshot Gemini ko; kya khula hai + kami/dikkat + sudhaar (Pillow + key chahiye) |
| `screenshot leke MexoShots folder me save karo` | Folder bana ke PNG save, poora path batayega (Pillow chahiye; folder Pictures ke andar banta hai, `downloads me save karo` bhi chalega) |
| `whatsapp pe Rahul ko message bhejo: kal aa raha hoon` | Pehle confirm (naam + message dikha ke), phir WhatsApp Web khulega. `pip install pyautogui` ho to dusre confirm ke baad paste+Enter; na ho to draft clipboard me — sahi chat me paste karke Send tum dabao. Telegram/Instagram bhi aise hi |
| `zip padho C:\path\file.zip` / `file analyze <path>` | Zip ke andar ki list + text files padhega (bina API); summary ke liye key ho to Gemini. Video: size + ffprobe ho to duration/resolution, ffmpeg+key ho to frame dekh kar batayega. PDF ke liye `pip install pypdf`; docx/xlsx/pptx bina library padhta hai |
| `improvement note karo awaaz aur gehri karni hai` | Isi folder ki **IMPROVEMENTS.md** (+ improvements.json) me save |
| `improvement list batao` / `improvement delete 1` | List + file ka path / ek item hatao |
| `jab main bolu study mode to youtube pe lofi search karo` | Naya teachable command ban jayega; phir sirf `study mode` bolo |
| `awaaz badlo` / `awaaz gehri karo` / `awaaz normal karo` / `warp 80` | Voice preset + warp config me save aur turant apply (jawab nayi awaaz me) |
| `system band karo` / `system on karo` | JARVIS OFF/ON. `--wake` mode me OFF ke baad sirf **"Hey Ultron"** sunne par ON hoga |
| `youtube pe kal subah 7 baje post schedule karo: caption` | Schedule save (`scheduled_posts.json`). Time par notification + page khulega + caption clipboard me; final upload/post tap tumhara (bina account API/OAuth auto-upload nahi hota) |
| `telegram pe kal 7 baje post schedule karo: caption` | config me Telegram bot ho to time par channel par **asal me post**; na ho to Telegram Web + clipboard draft |
| `schedule list` / `schedule cancel 1` / `post kaise hoga` | List / cancel / step-by-step samjhaya hua tareeka |

### Schedule post — Telegram bot setup (asal auto-post ke liye)

1. Telegram me **@BotFather** se bot banao, token lo.
2. Bot ko apne channel ka **admin** banao (post permission ke saath).
3. `config.json` me dalo: `"telegram_bot": {"bot_token": "TUMHARA_TOKEN", "channel_id": "@tumhara_channel"}` — ya token `TELEGRAM_BOT_TOKEN` environment variable me rakho. **Token kisi ko mat bhejo, GitHub par mat dalo.**
4. Time par post tabhi hoga jab PC aur JARVIS (text/HUD/voice/wake koi bhi mode) chalu ho.

### Call feature — saaf limit

**Call feature PC par nahi hota.** JARVIS PC se phone call nahi laga
sakta, aur WhatsApp/Telegram call bhi auto nahi lagti — zyada se zyada
WhatsApp Web/Telegram Web khul sakta hai, call ka button tumhe khud
dabana hoga. Message bhejna upar wale confirm wale tareeke se hota hai,
call nahi.

### Wake-word ki limit

`python jarvis_pc.py --wake` me "Hey Ultron" sunne par system ON hota
hai. Ye offline/low-power wake-word nahi hai — SpeechRecognition +
PyAudio chahiye (`pip install SpeechRecognition PyAudio pyttsx3`) aur
internet lag sakta hai; mic sunta rehta hai, isliye sirf apni marzi se
chalao. Ye libraries na hon to JARVIS saaf bata kar text mode me aa
jayega, jahan `system on karo` / `system band karo` likh kar chalta hai.


## v7 PC — Dual Character (Love pehle)
PC par bhi app khulte hi female character **Love** default hai
(config.json me `"character": "female"`, `"female_name": "Love"`).
`Jarvis ko bulao` / `Love ko bulao` / `character badlo` se switch.
Memory alag file: `female_memory.json` aur male `memory.json`.
Care commands (`thak gaya hu`, `udaas hu`) par Love care se jawab
deti hai [OFFLINE]. HUD me female ke liye cyan holographic look,
side panels: left memory/skills/settings, right chat log.
