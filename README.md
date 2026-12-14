# Mexo JARVIS

Mexo ka personal JARVIS assistant — **phone ke liye bhi, PC ke liye bhi.**
Hinglish samajhta hai, gehri **male** awaaz me bolta hai, sab kuch free hai.

## v8.12 — API Budget (free limit bachana)

- Sunna pehle phone ke recognizer se, API zero. "API se sunna"
  Settings me default OFF hai (limit khayega) — ON ho to bhi sirf
  recognizer fail hone par chalega.
- Ek sawaal = ek request. App khulne par khud koi request nahi.
- Limit khatm ho to saaf bolega aur offline kaam chalega; Settings
  me aaj ka API kharch dikhta hai.

## v8.11 — Asal Kaan (mic record + Gemini sunna)

Voice sunna asal me theek: ab phone ke SpeechRecognizer par
nirbhar nahi (Vivo par wo chup fail hota tha, manifest me
RecognitionService queries bhi nahi thi). API key ho to mic se
asal audio record hota hai, screen par live level bar hilta hai,
bolna rukte hi Gemini Hinglish transcript deta hai, screen par
"🎤 Suna: ..." dikh kar command chalta hai. Kuch na sune to wajah
saaf boli jati hai, "phir boliye" loop nahi. Mic test 3 sec
record karke level + jo suna dikhata hai. Key na ho to purana
recognizer fallback chalega.

## v8.10 — Voice reply loop fix

Mexo ke asal phone video par fix: SYSTEM ON service aur app ek
saath mic pakad rahe the isliye awaaz pakdi nahi jaati thi aur
"kuch suna nahi" ka loop banta tha. Ab app saamne ho to wake mic
band, peeche jao to wapas. TTS ki purani boli ka callback nayi
boli ko nahi kaatega, silence time 1500/1200ms, khaali suna to
chup dobara sunega (error bol-bol kar loop nahi). Mic button
label chhota saaf, Settings me Mic test + Awaaz test dono.

## v8.9 — Saaf chat screen, mic mute toggle, kami txt, Hey Zeno/Jarvis

Mexo ki nayi spec:
- **Noise kam**: NoiseSuppressor + AcousticEchoCanceler +
  AutomaticGainControl (barge-in + live voice), Settings me
  "Noise kam karo" on/off, default ON. Bahar ki awaaz kam pakdega.
- **Fast communication**: silence 750/550ms, partial par pakke chhote
  command (ruko/mute) turant, status me latency (⚡ ms), offline
  jawab pehle.
- **Saaf screen**: app khulte hi Zeno character + chat voice se.
  Console panels (telemetry/status/memory/tasks/briefing/quick)
  default chhupe, CONTROLS se dikhao. Settings/API KEY saaf upar.
- **Kami Note txt**: bolo "ye kami hai ..." ya "note karo ..." —
  improvements.txt me tareekh ke saath note. Settings/CONTROLS me
  "Kami Note (improvements.txt)" se file dekho, share/export karo.
  Purani improvement list isi txt me aa gayi. PC par
  data/improvements.txt.
- **Mic toggle**: mic ek touch = sunna shuru + reply, dobara touch
  = MUTE (bolte waqt bhi ruk jayega). Button par MIC OFF / MUTE
  saaf dikhta hai.
- **Hey Zeno / Hey Jarvis**: SYSTEM ON foreground service screen off
  par bhi sunta hai, wahi character jawab + command karta hai.
  Phone restart par bhi wapas uth jata hai. SACH: Vivo battery
  Unrestricted + Auto-start ON chahiye; force-stop ke baad nahi
  chalega; phone poora band (power off) ho to koi app nahi chal
  sakta. Battery thodi zyada lagegi.
- **Live screen kaam**: "browser me cricket score search karo" —
  browser khulega, search aankhon ke saamne dikhega. Phir usi
  browser me "pehla wala kholo", "neeche scroll karo", "upar jao",
  "back karo", "naya tab kholo", "ye text copy karo",
  "score wala link dabao", "screenshot lo" — accessibility se
  screen par asal me hoga. Dusra app saamne ho tab bhi sunta
  rahega: kone me **floating mic** button (touch = mute/unmute,
  lamba dabao = app kholo) + SYSTEM ON background sunna.
  Limit: Accessibility + overlay permission ek baar; banking/OTP
  screen par ruk ke bolega. PC par bhi browser saamne khulta hai,
  scroll/back/tab pyautogui se (na ho to saaf bolega).
- Zeno 2D pehle jaisi, Jarvis 3D — barkarar. Preview:
  V89-Clean-Chat-Preview.png (demo label).

## v8.8 — Zeno pehle jaisi 2D, Jarvis 3D

Mexo ke bolne par Zeno ko pehle wala 2D jeevant chehra wapas kar diya
(asal ladki image, asal honth warp, blink, face animation) — NEW/CLASSIC
dono mode me Zeno 2D hi rahegi. Jarvis 3D jaisa tha waisa hi hai
(NEW = 3D ghumta sir, CLASSIC = 2D image). Phone + PC dono par yahi.
Baaki features (final send khud, AI app automation, image download
named folder) barkarar. Preview: Zeno2D-Jarvis3D-Preview.png.

## v8.7 — 3D character + final send + AI app automation

Zeno aur Jarvis dono ab **asal 3D** me hain (NEW look): sir asal human
face mesh hai (MediaPipe face model), phone par chehre par wahi image
texture lagi hai, Zeno ke lambe baal aur Jarvis ke armor kandhe bhi 3D
geometry hain. Sir dheere ghumta hai, **ungli/mouse drag karke ghumao**,
bolte waqt jabda hilta hai, aankh glow. CLASSIC look me purana 2D
image wala chehra bacha hai. Preview: 3D-Demo.mp4 (demo label).

Naye kaam (phone, Accessibility ON ho to):
- **Final send khud**: WhatsApp/Telegram/SMS/Instagram/email me message
  type karke Send khud dabata hai. Pehle "bhej du?" confirm poochhta
  hai — Settings ya voice ("bina confirm bhejo") se band kar sakte ho.
- **Koi bhi app kholo**: naam bolo, laga app dhundh ke kholega; na ho
  to Play Store kholne ko poochhega.
- **AI app me prompt**: "ChatGPT kholo aur dog ki image banao" — app
  khulega, English prompt likh ke Send/Generate khud dabayega, image
  ban jaye to batayega. Gemini/Claude/Perplexity sab par generic tareeka.
- **Image download + folder**: "image download kar lo, Dogs folder me
  save karo" — download button dabaa ke Pictures/Dogs me rakhega,
  gallery me dikhega. Button na mile to screenshot usi folder me
  save karke saaf batayega.
- Limit: Accessibility permission zaroori, app login pehle se ho,
  login/CAPTCHA/OTP aaye to ruk ke bolega, khud nahi bharega.
PC par: AI site prompt ke saath khulti hai (?q= wali jagah prompt bhara,
baaki clipboard par), Downloads ki nayi image boli folder me rakh deta hai.

## v8.6 — Jarvis character sahi

Jarvis ab reactor ring/cartoon polygon face nahi hai. Phone + PC dono
par apni banayi mardana holographic image hai: mazboot jabda, laal
glow aankhein, armor kandhe, crimson/narangi HUD. Bolne par asal
honth/jabda awaaz ke hisaab se hilta hai (alag lip nahi), aankh
jhapakti hai, halki sir harkat aur bhaunh bhaav hai. Male mode me
title JARVIS, switch "Zeno ko bulao", SYSTEM ON — HEY ULTRON,
new/classic dono character me. Preview: Jarvis-Preview.png,
Jarvis-Lips-Demo.mp4 (demo, asal recording nahi).

## v8.5 — Lips glitch fix + jeevant chehra

Lips ka glitch gaya: seam par naram smoothstep falloff (kaali seedhi
rekha/kone phatna band), cavity chhoti/naram halki teal, movement
time-based easing se bina jhatke. Saath me Zeno ka chehra jeevant:
aankh jhapakti hai, halki sir harkat, saans, baalon me chamak,
bhaunh ka bhaav, kabhi-kabhi halki muskurahat — phone + PC dono par.

## v8.4 — Asal honth warp (alag lip nahi)

Mexo ne kaha overlay lip asal honthon se upar lag raha tha. Ab alag
lip bilkul nahi banta: image ko grid se naapa (honth kone x 38.8%/62.2%,
seam y 75.8%, chaudai 23.4%), aur neeche wale asal honth + jabde ke
pixels hi grid warp se neeche hilte hain (MouthWarp.java /
core/mouthwarp.py), beech me halka andhera munh khulta hai. Band
haalat me chehra bilkul asal image jaisa.

## v8.3 — Zeno lip-sync

Zeno bole to uske honth awaaz ke hisaab se hilte hain — vowel par
bada khulta hai, m/b/p par band, rukne par band. Phone par TTS ke
saath sync, PC par asal audio frames + text timeline. Preview:
Zeno-Lips-Demo.mp4 (demo, asal recording nahi).

## v8.2 — Zeno ki asal holographic image

Blob silhouette hata di. Zeno ab apni banayi cyan holographic ladki ki
image hai (saaf chehra, lambe baal dono taraf, gardan-kandhe) — phone
par `res/drawable-nodpi/zeno.jpg`, PC par `core/zeno.jpg`, dono jagah
ek jaisi, scanline/glow animation ke saath. Phone fixes: ZENO naam
status bar se nahi takrata, READY chip ek line me, version v8.2,
female mode me SYSTEM ON — HEY ZENO.

## v8.1 — Zeno: naam + personality + layout fix

Female ka naam ab **Zeno** hai (purana default naam khud Zeno me badal
jayega, user ka rakha naam bachega). Wake: `Hey Zeno`, switch:
`Zeno ko bulao`. Uska dimaag alag file me hai — PC par `core/zeno.py`,
phone par `Zeno.java`: love/care, emotional mood pehchanna, halki
pyaari jealous, chhota gussa aur sorry par maan jana, waqt ke hisaab
se baat — sab offline bina API ke, alag female memory ke saath.
PC layout fix: Jarvis ka asal interface waisa hi rakha, female panel
chhoti window par kat-ta tha (silhouette min center se bada, TERMINATE
padding, setup overlay unchai) — sab fit kiya, resize par panel sahi.

## v8.0 — PC Mirror: PC wala same phone par

PC Full package jaisa look, layout aur flow ab phone par bhi:
- Pehli baar khule aur key na ho to PC jaisi setup screen: Zeno bolegi
  "Mexo, pehle apni Gemini API key Settings me dal do", wahi key paste
  karke **INITIALISE** dabao (ElevenLabs optional). Key dots me chhupi,
  Show/Hide, status me sirf aakhri 4 akshar, save par bina restart chale.
- Upar **🔑 API KEY** button aur MEMORY/SKILLS panel me
  **🔑 API KEY SETTINGS** — PC jaisa hi.
- Panels PC wale naam se: SYSTEM TELEMETRY, STATUS, MEMORY / SKILLS,
  TASKS / ROUTINES, BRIEFING, ACTIVITY LOG, FILE UPLOAD, COMMAND INPUT.
- PC ke **23 actions** phone barabar ke saath (`actions batao` bolo):
  browser, phone settings, social, message, screen, file, reminder,
  mausam, YouTube, code helper, dev madad, flight search, game/app
  update check, home screen, notifications, account madad, open app,
  briefing, background System ON, system monitor, web search.
  Asal PC control phone par nahi hota — uski jagah phone control hai.
- Female Zeno pehle, switch, alag memory, care, offline-first
  [OFFLINE]/[ONLINE], fast voice, sab yaad — sab barkarar.

## v7.0 — Dual Character: Love (female, pehle) + ULTRON (male)

App khulte hi **Love** aati hai — cyan holographic female silhouette
(lambe lehrate baal, chamakta dhundhla chehra, scanline glow, saans leti
movement), neeche "love is speaking/thinking/listening", laal outline
**TERMINATE** button + gol mic, upar **new / classic** toggle + gear.
Naam Settings se badal sakte ho, wake: `Hey Love`.
Switch: screen button ya voice — `Jarvis ko bulao` / `Love ko bulao` /
`character badlo`. Awaaz, look, naam sab badal jata hai.
Female awaaz soft, emotional, dheere (exact reel awaaz copy nahi,
usi feel ki female Hindi voice auto-select hoti hai).
**Dono ki memory alag hai** (female_memory / male memory): Love ki
yaad me care/mood/pasand, ULTRON ki me kaam wali baatein; college/naam
jaisi common baat dono ko pata hai. Secret kabhi save nahi.
Care: `aaj bahut thak gaya hu`, `udaas hu`, `bukhar hai` par Love care
se jawab deti hai [OFFLINE]. Purane saare feature dono character me
chalte hain. Zip (Mark-LIV) ke features audit karke logic apne code me
liya gaya, purana naam har jagah Mexo se badla, code copy nahi hua.

## v6.0 — ULTRON look, screen dekho, auto-send, system ON, schedule (phone + PC)

Ultron-jaisa look: beech me robotic face (apna Canvas-drawn), laal/crimson
rings, side telemetry, "There are no strings on me."
Feature ideas AbuZar-Ansarii/Ultron ke feature list se inspired hain;
code aur face image poori apni original hai, copy nahi. Credit unko.

Phone naye commands:
- `screen dekho kya kami hai` — permission ke baad screen dekh ke batayega [ONLINE]
- `screenshot lo` / `screenshot leke Download/Ultron folder me save karo` [OFFLINE]
- `WhatsApp kholo Rahul ko hii bhejo` — Accessibility ON ho to type karke
  SEND bhi karega; OFF ho to draft + saaf setting batayega. Galat bande ko
  nahi bhejega, naam confirm hoga.
- File attach: zip ke andar list+text, video frame+info, PDF pehla page,
  docx text, photo vision — sab padhta hai.
- `naya command banao jab main bolu X to Y karo` seekhta hai; bada feature
  maango to improvement list me likhta hai, jhootha vaada nahi.
- Call aaye to: "Mexo Sir, <naam> ka call aa raha hai, utha lu?" —
  `haan uthao` par uthayega, `kaato` par koshish karega (Android limit
  ho to saaf bolega).
- **SYSTEM ON button** / `system on karo`: hamesha sunega, `Hey Ultron`
  par jaagega, `system band karo` voice se off. Battery zyada lagegi.
  Vivo background kill kare to battery Unrestricted + Auto-start ON karo
  (Settings me button hai).
- `improvement note karo ...`, `improvement list batao`, share bhi hota hai.
- `awaaz aur gehri karo`, `normal awaaz`, `awaaz badlo` voice se.
- Schedule post: `kal 7 baje Instagram post schedule karo caption ...`,
  `schedule list batao`, `schedule cancel karo`, `post kaise hoga`.
  Time par caption copy + app khulega, Post tap tumhara. Telegram bot token
  + channel Settings me ho to channel post khud jayega.
- Memory pakki: sab baatein permanent local, khud seekhta hai (naam,
  college, pasand), password/OTP/API key kabhi save nahi.
  `kya yaad hai`, `mera college kaunsa hai`, `meri pasand kya hai`,
  `kal kya baat hui thi`, `memory export karo` (Download/Ultron me JSON),
  `memory import karo` (file chuno, merge hoga). Settings me memory
  ON/OFF aur saari yaad mitane ka confirm wala tareeka.

PC naye commands: `--hud` Ultron window (robotic face, laal rings, side
panels, SYSTEM ON/OFF button), screen dekho, screenshot named folder me,
WhatsApp/Telegram Web draft/confirm-send, zip/video/pdf/docx read,
improvement list file, Hey Ultron wake, voice change, schedule post +
Telegram bot channel post, memory export/import.
**Call wala feature PC par nahi hota** — call sirf phone par aata hai.

Phone-PC memory sync (file wala tareeka):
1. Phone par bolo `memory export karo` -> Download/Ultron/mexo-jarvis-memory.json
2. File PC par le jao (USB/WhatsApp/Drive), PC par `memory import karo <path>`
3. Ulta bhi waisa hi: PC export file phone par `memory import karo` se chuno.
Merge hota hai, duplicate nahi banta, purani yaad nahi mitti.

Demo video: `Ultron-Demo.mp4` (demo hai, asal phone recording nahi —
video me saaf likha hai). Test report: `TEST_REPORT.md`.

## v5.0 — Workspace modes, Cerebro memory, timer/media/file/network (phone + PC)

Feature ideas AbuZar-Ansarii/Ultron (MIT, README ke hisaab se) ke feature
list se inspired hain; code poora apna original likha hai, unka code copy
nahi kiya. Mapping: `V5_FEATURE_MAPPING.md`, test report: `TEST_REPORT.md`.

Phone naye commands (sab offline-first, [OFFLINE]/[ONLINE] tag ke saath):
- Modes: `coding mode`, `gaming mode`, `padhai mode`, `chill mode`,
  `security mode`, `normal mode`, `kaunsa mode chal raha hai`
- Cerebro recall: `recall karo college` — matlab se milti yaad dhundhta hai
- `status briefing batao`, `aage kya karu`
- Voice warp: `voice warp 80 karo`, `awaaz aur gehri karo`, `test voice sunao`
  (Settings me bhi warp button)
- Media: `agla gaana`, `pichhla gaana`, `gaana roko`, `music chalao`
- Timer: `5 minute ka timer lagao`, `timer band karo`
- File: `file dhundho report`, `file delete karo <naam>` (confirm + undo),
  `file ka naam badlo report se final`, `undo karo`
- `clipboard padho`, `clipboard saaf karo`
- `network check karo` — Wi-Fi naam/signal + ping
- IoT: Settings me Home Assistant webhook URL dalo, phir `room crimson karo`
  (cyan/amber/stealth bhi). Bina setup ke fake success nahi bolega.
- `sentry mode` — torch + chaukanna, limit saaf batata hai
- `naya command banao jab main bolu study time to padhai mode chalao`

PC naye commands: wahi modes/recall/timer/media/IoT, plus
`network audit`, `process list batao`, `process band karo <naam>` (confirm),
`git status batao`, `file delete karo <naam>` + `undo karo`,
`voice intensity 80` (config.json me `voice_intensity`, `iot_webhook`).

Tests: `bash tests/run_tests.sh` — Java 75 + PC 42 tests.

## Phone (Android app)

- Bada mic button dabao aur bolo, ya neeche type karo.
- Commands: koi bhi app naam se kholo, YouTube par gaana chalao
  (`Open YouTube play Arijit Singh Tum Hi Ho song`), call lagao,
  WhatsApp/Telegram/SMS/Instagram message aur email taiyaar karo
  (final Send tumhe dabana hoga), torch, alarm/reminder, time, date,
  battery, Google Search se latest jawab, volume.
- Koi bhi sawaal: **Settings** me apni free Gemini API key dalo
  (key phone me encrypted save hoti hai, kahin bheji nahi jati).
  Free key: aistudio.google.com/apikey
- Code: `phone/` folder. Build: `bash phone/build.sh`
  (JDK 17 + Android SDK platform 36 chahiye). APK `Mexo-JARVIS.apk` banta hai.

## PC (Windows)

- `pc/` folder me `jarvis_pc.py` hai. Chalao: `python jarvis_pc.py`
- Voice mode: `pip install -r pc/requirements.txt` phir `python pc/jarvis_pc.py --voice`
- HUD window: `python pc/jarvis_pc.py --hud`
- Poori guide: `pc/README.md`

## v4.2 — Mic/Listening fix + Created by Mexo (phone + PC)

- **Mic sun nahi raha tha, fix:** silence timeout 400–500ms se badha kar
  1000–1400ms (bolne se pehle band nahi hoga), permission milte hi sunna
  apne aap shuru, hi-IN fail ho to en-IN/default language se auto-retry,
  recognizer na mile to Google voice screen fallback, error ki saaf
  Hinglish wajah, Listening status + awaaz ka level + live partial shabd.
- **Settings me Mic test button:** dabao, bolo — jo suna wo screen par
  dikhega, saath me Permission/Recognizer/Language status line.
- **Creator identity:** koi poochhe "tumhe kisne banaya?" to JARVIS
  bina API turant bolega: "Mujhe Mexo ne banaya hai, Sir. Main Mexo ka
  personal JARVIS hu." UI/footer/Settings me "Created by Mexo" credit,
  PC banner/HUD me bhi.

## v4.1 — Offline-first + LIVE fix (phone + PC)

- **API tabhi lagegi jab online jaankari chahiye** (latest news/score/
  price/weather, search, research, photo/file samajhna, general sawaal).
  Greeting (hii/hello/kaise ho), time/date, battery, torch, volume, app
  kholna, call, WhatsApp/Telegram/SMS/email taiyaar karna, YouTube gaana,
  alarm/reminder, memory, briefing (local) — sab bina API, turant.
  Chat me har jawab ke saath `[OFFLINE]` ya `[ONLINE]` tag dikhta hai.
- **LIVE VOICE fix:** model naam guess nahi hota — models list API se asal
  Live (bidiGenerateContent) model dhundha aur cache hota hai, 8 second
  timeout hai, fail ho to loop me atke bina saaf error ke saath apne aap
  normal fast MIC mode par aa jata hai.
- Voice aur tez: bolna band hote hi (~500ms) process, local jawab turant.

## v4.3 — Sirf app ke andar sunna, fast baat-cheet

- Google wala voice popup hamesha ke liye hata diya. MIC dabane par
  JARVIS app ke andar hi sunega — pehle phone ke andar wala offline
  recognizer, fail ho to app ke andar hi dusra recognizer. Popup kabhi nahi.
- MIC ek baar dabao: baat-cheet mode ON. Bolo, turant reply, phir apne
  aap dobara sunega. Band karne ke liye STOP ya INTERRUPT dabao.
- Barge-in: JARVIS bol raha ho aur tum beech me bolo, to ruk kar sunega,
  phir reply karega. MIC dabakar bhi turant roka ja sakta hai.
- API sirf online kaam par (latest news/score/price/mausam, online search,
  photo/file samajhna, research). Offline kaam bina API, [OFFLINE] tag ke saath.
- LIVE VOICE bhi app ke andar hi sunta hai (Gemini Live, online).

## v4.0 me naya — ULTRON-style command center (phone + PC)

Design ProjectJarvisTech/ULTRON-main ke layout/style se inspired hai
(graphite + crimson command center); code poora apna likha hai, unka
code/assets copy nahi kiya. ULTRON CC BY-NC 4.0 hai — personal,
non-commercial use ke liye rakho.

Phone:
- **Command center screen:** header me clock/date + state chip, centre me
  animated reactor core (tap = robotic avatar face), waveform, SYSTEMS
  gauges (battery/memory/storage/network), STATUS, TASKS/ROUTINES,
  BRIEFING panel, COMMUNICATIONS log, COMMAND deck (file attach + input),
  MIC / LIVE VOICE / INTERRUPT buttons, quick actions, footer status.
- **Gemini Live realtime voice:** LIVE VOICE dabao — sunte hue jawab,
  beech me bol kar rok sakte ho (barge-in), male voice (Fenrir/Charon/Orus),
  Google Search + phone tools (app/gaana/message taiyaar/reminder/research).
  Sophon-Realtime phone me nahi chal sakta (bada GPU chahiye), isliye
  realtime ke liye Gemini Live lagaya hai.
- **Briefing:** `briefing batao` — time, battery, routines, tasks, memory
  + Google Search se latest khabar/mausam, BRIEFING panel me.
- **Deep research:** `research karo dark web` — background task, structured
  report sources ke saath BRIEFING panel me.
- **Routines:** `roz subah 7 baje briefing routine lagao`,
  `weekday raat 10 baje padhai routine`, `routines batao`,
  `routine band karo`, `routine mitao <naam>`. Time par notification;
  tap karne par JARVIS wo kaam karega.
- **File intelligence:** FILE button se text/code/CSV/JSON/photo chuno —
  summarize/analyze BRIEFING panel me.
- **Clipboard:** `clipboard summarize karo` / translate / correct / explain.
  `jawab copy karo` se last jawab copy.
- **Code helper:** `code banao python me calculator` — code BRIEFING me,
  save sirf tumhare haan par.
- **Shortcuts/plugins:** sikhaye shortcuts hi safe plugins hain;
  `shortcuts batao`, `shortcut mitao <naam>`. Downloaded code nahi chalta.
- **Providers (Settings):** Gemini default; OpenAI-compatible endpoint
  (Groq/OpenRouter/Ollama) optional. Higgs TTS 3.1 expressive male voice
  optional (Boson key; trial credit ke baad paid). Keys phone me encrypted.
- **Remote dashboard (Settings, default OFF):** PIN set karke ON karo,
  same Wi-Fi browser se safe commands. Call/message/payment remote se blocked.
- **Continuous listening:** app khula ho tab har command ke baad dobara
  sunta hai. Screen-off wake word Vivo par guarantee nahi hai.
- v3 ke sab functions waise hi: male voice, WhatsApp/Telegram/SMS/
  Instagram/email taiyaar (final Send tumhara), YouTube gaana, permanent
  memory, Google Search jawab, camera/gallery vision.

PC:
- Wahi graphite/crimson three-panel HUD: SYSTEMS gauges + network
  sparkline, STATUS, TASKS/ROUTINES, centre reactor/face + waveform,
  BRIEFING, COMMUNICATIONS, COMMAND deck, footer.
- Briefing, deep research (background task), routines/reminders,
  file/folder analyze, clipboard summarize/translate/correct, weather/
  news/price search, code helper (save confirmation par), OpenAI-compatible
  provider, safe custom commands, PIN remote dashboard (sensitive blocked),
  push-to-talk, `--wake`, webcam vision (OpenCV optional), emotion-aware
  replies, Higgs TTS optional, accent + reactor/face style.
- **Gemini Live PC par bhi:** `pip install websockets sounddevice` ke baad
  `live voice chalu karo` — realtime male voice, barge-in, PC tools.
- GPU/TEMP sirf sensor mile tab; warna honest `--`.

Sachchai wali limits:
- Desktop wale kaam (mouse/keyboard control, GPU telemetry) phone APK me
  nahi ho sakte; phone par unke barabar ke kaam diye hain.
- Message/email ka final Send tap hamesha tumhara rahega (apps silent
  auto-send rok ti hain).
- Higgs trial credit khatam hone par paid hai; bina key phone/PC ki
  male voice chalegi.

## v3.0 me naya — Male voice, message/email, gaana, permanent yaad, Google Search

Phone:
- **Male voice pakki:** teeno preset male hain (Male Deep default,
  Male Jarvis, Male Normal). App phone ki male Hindi / Indian-English
  voice khud chunta hai; male voice data na ho to Settings me
  "Male voice data install/check" button hai.
- **Message sab jagah:** `Rahul ko WhatsApp message bhejo main kal aaunga`,
  `Rahul ko Telegram pe message bhejo hi`,
  `@mexopro ko Telegram pe message bhejo hi`,
  `Rahul ko SMS bhejo hi`, `@mexo.tech ko Instagram pe message bhejo hi`,
  aur sirf `Rahul ko message bhejo hi` bolo to channel chunne ko puchega.
- **Email:** `Rahul ko email bhejo kal meeting hai` (contacts se email
  dhundhega) ya `rahul@gmail.com ko mail karo subject Homework message
  kal submit karna`. Gmail me pura email taiyaar khulega.
- **YouTube gaana seedha chalega:** `Open YouTube play Arijit Singh
  Tum Hi Ho song` — pehla video khul kar play hoga. `Wahi gaana dobara
  chalao` bhi chalega.
- **Baatein yaad, bhoolta nahi:** saari baat-cheet aur seekhi baatein
  (pasand, naam, college, Telegram username waghera) phone me hi save
  hoti hain. `Kya yaad hai`, `pichhli baatein batao`, `tumne kya seekha`
  bolo. Settings me band bhi kar sakte ho; `saari yaadein mita do` se
  sab mit jayega. API key/password/OTP memory me save nahi hote.
- **Khud seekhta hai (self-upgrade):** kaunsi app, gaana, contact aur
  channel zyada use hota hai, ye seekh kar jawab aur sujhaav behtar
  karta hai. Apna shortcut bhi sikha sakte ho:
  `jab main bolu study mode to YouTube pe lofi chalao`, phir sirf
  `study mode` bolo. `Mere shortcut batao` se list milegi.
  Sach ye hai: app apna code khud badal kar naya version install nahi
  kar sakta — naye feature wala update alag se aayega, lekin seekhna
  aur yaad rakhna app ke andar khud hota rahega.
- **Google Search jawab:** `Google search karke batao aaj ka score`
  ya latest/news/price/weather wala sawaal — Gemini Google Search
  karke latest jawab bolega, sources screen par dikhenge.
  `Google pe ... search karo` bolne par search page khulega.

## v2.1 me naya — Fast communication + Ultron-style voice

- **Tez jawab (phone + PC):** halki Gemini request (chhota prompt,
  maxOutputTokens 220, thinking minimum), app khulte hi connection garam
  (keep-alive), jawab ka pehla clause aate hi bolna shuru, mic par partial
  results + chhota silence timeout, dohraaye sawaal ka cache, aur chat me
  `[pehla jawab 0.8s]` jaisa latency indicator.
- **Fast mode** Settings me toggle hai (default ON). Band karne par lamba,
  detail wala jawab milega, thoda slow.
- **Voice presets (Settings):** Ultron-style (default, sabse gehri male
  Hindi awaaz, pitch 0.60 / rate 0.92), Jarvis (pitch 0.72 / rate 0.98),
  Normal. Ye exact film wali awaaz nahi hai — reference dialogue ki pitch
  (~91 Hz) measure karke usi feel ki gehri awaaz tune ki gayi hai.
- PC par bhi wahi: keep-alive connection, streaming bolna, latency print,
  `config.json` me `"fast_mode"` aur `"voice_preset"` options.

## v2 me naya

Phone:
- **HUD look** — beech me ghumti arc-reactor ring, sunte/sochte/bolte time
  alag animation, status English me (Ready/Listening/Thinking/Speaking).
- **Memory** — `yaad rakho mera college Bansal hai`, `kya yaad hai`,
  `bhool jao ...`, `saari yaad mita do`. Yaadein phone me hi rehti hain,
  Gemini sawaal ke saath context jaati hain.
- **Aankhein** — `photo lo` ya `gallery se photo` bolo, JARVIS photo dekh ke
  batayega ye kya hai (Gemini vision, wahi free key).
- **Tez baat** — jawab sentence-sentence turant bolna shuru, mic dabate hi
  bolna band (barge-in).
- **Reminder** — `kal subah 7 baje yaad dilana dawai leni hai`,
  `30 minute baad yaad dilana` — time par notification aayega.

PC:
- Memory (wahi commands, `memory.json` me save), `screen dekho`
  (screenshot Gemini vision ko jata hai — password/OTP wali screen par mat
  chalao; `pip install pillow` chahiye), `clipboard padho`,
  `system info` (CPU/RAM/battery, `pip install psutil` se pura),
  aur `--hud` animated ring window.

## Sach wali limits (v1)

- Screen off par "Jarvis" bolne se abhi nahi jaagta — mic button dabana hoga.
  Ye jaan-bujh kar v1 me nahi dala, kyunki aadha-adhura wake word battery
  khata hai aur galat time par jaagta hai. Pakka wala agle version me aayega.
- WhatsApp/Telegram/SMS/Instagram/email: JARVIS sahi chat/app me message
  taiyaar karke khol deta hai, final Send tum dabate ho. Ye apps doosri
  app ko chup-chaap auto-send nahi karne dete; zabardasti auto-send se
  account ban/lock ka risk hota hai, isliye aisa rakha hai.
- Sawaal-jawab ke liye internet + free Gemini key chahiye.
  Bina key ke saare local commands (app, call, torch, alarm...) chalte hain.
- v1.1: Gemini model band ho jaye to app khud live models list se naya
  flash model dhundh ke use kar leta hai (phone + PC dono) — 404 wala
  error dobara nahi aayega.
- PC band/restart/sleep/lock hamesha pehle poochh kar hota hai.

## Safety

- Koi API key code me nahi hai. Phone me key encrypted storage me,
  PC par `config.json` / environment variable me rehti hai.
- `config.json` aur signing keystore kabhi GitHub par mat dalo.
