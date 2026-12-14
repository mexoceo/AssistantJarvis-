# JARVIS v8.12 — Test Report

Mexo ki shart: pehle proper test, phir APK. Ye report wahi hai.

## v8.12 API Budget — free limit bachana

Mexo bola: "free limit khatam ho gayi, mene request bhi nahi kiya.
Jo bina API ke ho sakta hai usme API na rahe."

### Limit kyun khatm hui (audit)
- Har boli hui baat par 2 request: pehle audio transcription,
  phir jawab. Offline kaam (time/battery) par bhi sunne ki 1 lagti thi.
- App khulte hi + key save hote hi warm-up models-list request khud
  chali jaati thi — bina kuch mange.
- Search sawaal par 2-3 request (dono field try + normal fallback),
  streaming fail par dusri request, model 404 par poori list try,
  thinkingBudget 400 par har sawaal 2 request, live voice har session
  par models-list discovery.
- PC: ladder ke saare model ek-ek try, 429 par bhi agla model,
  live reconnect loop har minute dobara connect.

### Ab kya band/kam kiya
- Sunna pehle phone ke recognizer se (API zero). API se sunna
  default OFF, setting me saaf likha "limit khayega"; ON ho to bhi
  sirf recognizer fail hone par.
- Warm-up request band. Ek sawaal = ek request; retry sirf 404 par
  ek dusra (sabse sasta lite) model. Search/streaming fallback ki
  dusri request band. thinkingBudget wali galti yaad rehti hai.
- Limit khatm (429) par 1 ghanta API bilkul band, saaf Hinglish
  message, offline kaam chalta hai. Nayi key dalne par band hat-ta hai.
- Settings me aaj ka API kharch counter (sunna/jawab/search/photo/
  live/model-list alag-alag).
- Router sach bolta hai: browser kholna, switch, Zeno care, mic,
  kami note sab [OFFLINE].
- PC: core/api_budget.py counter, 429 par ladder wahi rukti hai,
  quota band me request zero, lite model pehle, live reconnect
  quota par 1 ghanta chup.

### Test (saboot)
- TestV18 (49): 21 offline command par API request ZERO gin ke,
  ek online sawaal = ek request, quota par retry nahi, counter
  sahi, API sunna default band.
- test_pc_v812 (14): 429 par sirf ek request, band me zero.
- Kul 850 pass, 0 fail. APK v8.12/versionCode 25, apksigner PASS.

## v8.11 Asal Kaan — mic recording + Gemini transcription

Mexo bola: "voice sun nahi raha achhe se, meri baat sun hi nahi pa
raha, bol raha phir boliye. Check kar ke dena."

### Audit me mili asal wajah
- Manifest me `android.speech.RecognitionService` ki `<queries>`
  hi nahi thi — Android 11+ package visibility ki wajah se
  SpeechRecognizer phone ki speech service dekh hi nahi pata,
  chup fail hota hai (ERROR_CLIENT / NO_MATCH jaisa).
- Vivo par Google speech service / hi-IN on-device model na ho to
  recognizer waise bhi fail — app poori tarah usi par nirbhar tha.
- RECORD_AUDIO runtime permission manga jata tha (sahi tha),
  SYSTEM ON takraav v8.10 me band ho chuka tha.

### Naya tareeka (SpeechRecognizer par nirbhar nahi)
- Key ho to mic se ASAL audio record (AudioRecord 16kHz,
  VOICE_RECOGNITION source, NoiseSuppressor/AEC/AGC), screen par
  live level bar hilta hai — awaaz ja rahi hai ya nahi, saaf dikhta hai.
- VAD bolna shuru/rukna pakadta hai (shor ke hisaab se threshold),
  bolna ruke to WAV Gemini ko, Hinglish transcript wapas,
  screen par "🎤 Suna: ..." dikh kar command chalta hai.
- Kuch na sune to wajah saaf (permission band / level kam / key
  nahi / network) — "phir boliye" loop bilkul nahi.
- Key na ho to purana recognizer fallback (queries ab manifest me hai).
- Mic test: 3 sec record, level peak % + "jo suna" text dialog me.

### Khud test kiya (saboot)
- Asal Hindi TTS audio banayi (gTTS): "Jarvis time kya hai",
  "Zeno aaj bahut thak gaya hu", "browser me cricket score search karo"
  — teeno ko VAD pipeline se guzara: peak level 90% / 99% / 99%,
  speech 1536ms / 2048ms / 2368ms, teeno DONE_SPEECH
  (bolna pakda + rukna pakda). TestV17 me ye asal naap hai.
- Khamoshi aur halka shor bolna nahi banta (7 sec me band, loop nahi).
- Mock Gemini transcript saaf karna + route: time = offline,
  thak gaya = Zeno mood thaka, cricket = live browser action.
- Permission/key/level/network ki saaf wajah ke test.
- Naye test: Java TestV17 52. Kul 787 pass, 0 fail
  (Java 455 + PC 332).
- Build v8.11 versionCode 24, wahi keystore, apksigner v2/v3 PASS.

### Kya phone par hi hoga (sach)
- Gemini transcription ka asal jawab Mexo ki key + uske phone ke
  mic se hi pakka hoga — yahan key/device nahi hai, isliye
  transcript mock se test hua, audio/VAD asal naap se.
- Mexo ke 3 test steps: (1) Settings > Mic test, 3 sec bolo,
  level + "jo suna" dekho. (2) MIC dabao, "Jarvis time kya hai"
  bolo, screen par "🎤 Suna" + jawab awaaz me. (3) "Zeno aaj bahut
  thak gaya hu" bolo, Zeno ka care jawab aana chahiye.

## v8.10 Voice reply loop fix (Mexo ke asal video par)

- Video (10s, JARVIS CLASSIC): status Listening/Speaking ghum raha
  tha, audio me TTS error linein ("voice recognizer jawab nahi",
  "kuch suna nahi Sir") — user ki baat recognize nahi ho rahi thi.
- ASAL WAJAH 1: SYSTEM ON service aur app dono ek saath
  SpeechRecognizer chala rahe the, mic takraata tha. Fix: app
  saamne (onResume) = wake mic band, app peeche (onPause) = wake
  wapas. Mic dabane par bhi service pause.
- WAJAH 2: TTS QUEUE_FLUSH/stop ka stale onDone nayi boli ko khatam
  samajh kar mic khol deta tha, startListening reply kaat deta tha.
  Fix: MicSupport.UtteranceTracker — sirf active id finish maano,
  warmup/stale ignore, TTS bol raha ho to mic nahi khulega.
- WAJAH 3: silence 750/550ms bahut chhota + khaali result par error
  bol-bol kar loop. Fix: 1500/1200/600ms, khaali par 2 baar chup
  dobara suno, teesri baar ek hint bolkar mic band.
- Barge-in recorder turant stop+release (mic busy na mile).
- Mic label chhota (SUN RAHA HU / BOL RAHA HU / MIC OFF), chip
  SUN RAHA/SOCH RAHA/BOL RAHA — kata/overlap gaya.
- Settings me Mic test ke saath Awaaz test button ("Mexo, awaaz
  aa rahi hai"), TTS volume/stream pakka, error log me dikhega.
- PC me ye galti nahi thi (wahan dual recognizer nahi hai), PC
  code nahi chhua.
- Naye test: Java TestV16 29. Kul 735 pass, 0 fail
  (Java 403 + PC 332).
- Build v8.10 versionCode 23, wahi keystore, apksigner v2/v3 PASS.
  Asal device par Mexo ka test: mic dabao, "Jarvis time kya hai"
  bolo, jawab awaaz me aana chahiye.

## v8.9 Saaf chat, mic mute, kami txt, Hey Zeno/Jarvis

- Noise: barge-in + live voice me NoiseSuppressor +
  AcousticEchoCanceler + AutomaticGainControl, Settings toggle
  default ON. SpeechRecognizer ka apna audio session alag hota hai,
  isliye recognizer par effect seedha nahi lagta — ye limit hai,
  phone ka recognizer khud noise handling karta hai.
- Fast: silence 750/550ms (400-500 wali purani galti se upar),
  partial fast command (ruko/mute), latency label status me.
- Saaf screen: console panels default GONE, CONTROLS/Settings se
  toggle; chat + character + mic saamne.
- Kami txt: V89Engine.kamiNote parse, V6Store improvements.txt
  (purani IMPROVEMENTS.md migrate), Settings/CONTROLS se dekho/share.
  PC core/v89.py + data/improvements.txt + drawer button.
- Mic toggle: V89Engine.MicState, bolte/sunte dabao = mute,
  mute dabao = sunna+reply, label saaf.
- Wake: Hey Zeno/Hey Jarvis dono, character switch + awaaz,
  BootReceiver restart par, error backoff battery ke liye.
  Limit app/README me saaf: Vivo Unrestricted + Auto-start,
  force-stop/power-off par nahi chalega.
- Live screen: LiveScreen parse (browser search/pehla/scroll/
  back/tab/copy/link), accessibility liveAction (scroll gesture,
  pehla result, tap label, copy clipboard, screenshot), banking
  screen par rukna, floating mic overlay (touch mute/unmute),
  SystemService liveMode dusre app par sunna jaari. PC
  core/live_screen.py browser+scroll/back/tab (pyautogui limit saaf).
- Naye test: Java TestV15 53 + PC test_pc_v89 27.
  Kul 706 pass, 0 fail (Java 374 + PC 332).
- Preview V89-Clean-Chat-Preview.png dekh ke verify: Zeno poora
  chehra, MIC OFF/MUTE saaf, chat, demo label.
- Build v8.9 versionCode 22, wahi keystore, apksigner v2/v3 PASS.
  Asal device par noise/wake/mic Mexo ke phone par confirm hoga.

## v8.8 Zeno 2D wapas, Jarvis 3D barkarar

- Zeno: phone female3d view aur PC _zeno_3d panel hata diye. Zeno ab
  NEW/CLASSIC dono me pehle wala 2D jeevant chehra hai (asal ladki
  image, asal honth warp, blink, face animation — v8.5 wala look).
- Jarvis: kuch nahi badla — NEW me asal 3D (drag rotate, jabda),
  CLASSIC me 2D image, phone + PC dono.
- Baaki features barkarar: final send khud, AI app automation,
  image download named folder.
- Naye test: Java TestV14 8 + PC test_pc_v88 5.
  Kul 626 pass, 0 fail (Java 321 + PC 305).
- Preview Zeno2D-Jarvis3D-Preview.png dekh ke verify: Zeno pehle
  jaisi 2D ladki, Jarvis 3D mesh.
- Build v8.8 versionCode 21, wahi keystore, apksigner v2/v3 PASS.

## v8.7 3D character + final send + AI app automation

- 3D: sir asal MediaPipe human face mesh (468 verts/898 tris) +
  cranium/neck = 810 verts/1554 tris. Phone: res/raw/head3d.bin
  (44,620 bytes, tools/make_head3d_asset.py), Head3D.java math +
  Head3DView Canvas.drawVertices, chehre par zeno/jarvis image
  texture UV (aankh/honth naap se), Zeno lambe baal 3D ribbon,
  Jarvis armor plates + reactor glow, drag rotate (yaw/pitch seema),
  chhodne par kendra wapas, bolte jabda (lip queue/TTS sync), aankh
  glow/blink, scanline/particles, ~25fps halka mesh. NEW=3D,
  CLASSIC=purana 2D image look.
- PC: core/hud3d.py panel (HoloAvatar shaded mesh + head3d.py
  baal/armor), mouse drag rotate (avatar drag_yaw/pitch), viseme/
  text jabda (mouth_override), NEW=3D, CLASSIC=2D image panel.
  PC par image texture nahi, shaded holographic mesh hai — limit saaf.
- Preview 3D-Demo.mp4 (9s, DEMO label): dono sir ghumte hue, frames
  dekh ke fix kiya — baal pehle chehre ke saamne aa rahe the (kona
  galat), aankh glow bada tha, armor chauda tha; ab chehra saaf
  pehchana jata hai, flat image nahi ghumti.
- Final send: WhatsApp/Telegram/SMS/Instagram/email accessibility
  type+Send khud. Confirm setting default ON ("bhej du?" voice
  haan/na), Settings toggle + voice "bina confirm bhejo" /
  "confirm karke bhejo".
- Koi bhi app: naam se laga app dhundh ke kholo, na mile to Play
  Store kholne ko poochho (haan/na).
- AI prompt: AppAutomation parse ("open ChatGPT and create image
  dog" -> "Create an image of dog, high quality, detailed"),
  known packages (ChatGPT/Gemini/Claude/Perplexity/Copilot/Grok/
  DeepSeek/Poe/Leonardo), accessibility generic input+Send/Generate
  pehchan, image ho to download button dikhne tak wait (3 min) aur
  batana. Login/CAPTCHA/OTP dikhe to ruk ke bolna.
- Image download: download/save button, na mile long-press image,
  phir bhi na ho accessibility screenshot boli folder me + saaf
  batana. Download hui nayi image MediaStore se Pictures/<folder>
  me copy, gallery me dikhti hai.
- PC barabar: core/app_automation.py — AI site prompt ke saath
  (?q= ChatGPT/Claude/Perplexity, baaki clipboard copy), Downloads
  ki nayi image Pictures/<folder> me. Browser ke andar final send
  PC par nahi hota — limit saaf.
- Naye test: Java TestV12 18 (3D math) + TestV13 32 (automation
  parse) + PC test_pc_3d 11 + test_pc_automation 9.
  Kul 613 pass, 0 fail (Java 313 + PC 300).
- Build v8.7 versionCode 20, wahi keystore, apksigner v2/v3 PASS.
  Asal phone/PC par 3D look, drag, final send, AI app prompt aur
  download Mexo ke device par confirm hoga (yahan device nahi).

## v8.6 Jarvis character sahi

- Pehle galat: phone male = reactor ring + cartoon polygon face
  (grill jaisa munh), title ULTRON, new/classic + TERMINATE sirf
  female mode me; PC male = mesh/reactor HUD, Zeno jaisa character
  panel/status/switch nahi tha.
- Ab: apni banayi mardana holographic image (mazboot jabda, laal
  glow aankhein, armor kandhe, crimson/narangi HUD) phone
  `res/drawable-nodpi/jarvis.jpg` + PC `core/jarvis.jpg`, dono ek
  jaisi. Grid naap: honth kone x=40%/60%, seam y=57%, thuddi
  y=68.3%; aankh x=39.5%/60.5%, y=38.3%, bhaunh y=34.8%.
- Bolne par asal honth/jabda warp (alag lip nahi), TTS range sync
  phone par, PC par asal audio viseme + text timeline; aankh
  jhapak/glow pulse, halki sir harkat, bhaunh bhaav, scanline,
  reactor ring. MouthWarp/FaceAnim geometry Zeno+Jarvis dono ke
  liye, Zeno values bilkul barkarar.
- Layout: title JARVIS, v8.6 subtitle, male mode switch
  "Zeno ko bulao", SYSTEM ON — HEY ULTRON, new/classic +
  TERMINATE dono character me; PC par ⇄ ZENO switch, classic se
  purana mesh/reactor HUD, new se character panel.
- Preview Jarvis-Preview.png + Jarvis-Lips-Demo.mp4 (8.5s, DEMO
  label, bina awaaz — gTTS nahi mila; lips asal timeline par).
  Frames + honth zoom khud dekh ke verify: chehra saaf, blob nahi,
  alag lip nahi, blink dikhta hai.
- Naye test: Java TestV11 16 + PC test_pc_jarvis 23.
  Kul 543 pass, 0 fail. PC py_compile 67/67.
- Build v8.6 versionCode 19, APK 496,440 bytes, apksigner v2/v3
  PASS, wahi keystore. PC zip 7,677,323 bytes, 99 files,
  jarvis.jpg andar, config key khaali, Ankit zero.

## v8.5 Lips glitch fix + jeevant chehra

- Shikayat: lips par thoda glitch. Frames zoom karke mila: seam par
  falloff achanak 0->0.55 jump tha, cavity chaudi/kaali/seedhi rekha
  jaisi thi, kone phat-te the, movement frame-rate par nirbhar jhatke
  wala tha.
- Fix (phone+PC+demo ek hi geometry): seam falloff smoothstep naram
  chadhai, cavity kone se andar (0.30) halki teal parat-dar-parat naram
  kinara asal seam rekha par, warp ke baad banti hai; phone bareek
  mesh warp, PC bareek cells, demo bilinear remap; movement time-based
  easing + rate limit. Band haalat bilkul saaf.
- Jeevant chehra (FaceAnim.java / core/faceanim.py): aankh jhapakna
  har kuch second (kabhi dohari), halki sir harkat/jhukav, saans,
  baalon me behtee chamak, bolte bhaunh bhaav, sunte dhyaan wala bhaav,
  kabhi-kabhi halki muskurahat. Asal pixels warp, alag aankh nahi.
- Preview Zeno-Lips-Demo.mp4 dobara: honth zoom frames + jhapak/
  muskurahat stills khud dekh ke verify — kaali rekha/kone glitch gaya.
- Naye test: Java 10 + PC 10. Kul 504 pass, 0 fail.
- Build v8.5 versionCode 18, apksigner v2/v3 PASS.

## v8.4 Asal honth warp

- Shikayat: overlay lip asal honthon se upar, dohra lip dikhta tha.
  Wajah mili: purani naap y=73.3% chaudai 12.8% thi; grid se asal naap
  kone x=38.8%/62.2% (beech 50.5%), seam y=75.8%, chaudai 23.4%,
  thuddi 88.5% (760x828 image).
- Fix: alag lip/teeth/tongue overlay hata diya. Neeche-honth + jabde
  ke asal pixels grid cells me warp (MouthWarp.java / core/mouthwarp.py,
  phone+PC+demo ek hi geometry), seam par sabse zyada hilna, thuddi tak
  falloff, beech me sirf halka andhera cavity asal honthon ke beech.
  Band haalat me koi overlay nishan nahi, asal image.
- Preview Zeno-Lips-Demo.mp4 dobara (10.7s, DEMO label, bina awaaz):
  band + khule frames khud dekh ke verify — alag lip nahi, asal honth
  hi khul-band ho rahe hain, jagah sahi.
- Naye test: Java warp 5 + PC warp 7. Kul 484 pass, 0 fail.
- Build v8.4 versionCode 17, APK 316,138 bytes, apksigner v2/v3 PASS.

## v8.3 Zeno lip-sync

- Zeno bole to honth awaaz ke hisaab se hilein, phone + PC dono par.
  Text se viseme timeline (LipSync.java / core/lipsync.py): vowel par
  bada khule, m/b/p par band, shabd/viram par rukna, i chaura, u gol.
- Phone: TTS onRangeStart se lips asal bole ja rahe akshar par jump;
  streaming line queue; Higgs file par bhi; live voice me natural
  badalta pattern. Bolna band/sunna/sochna = lips band, shaant chehra.
- PC: Gemini Live ke asal audio viseme frames Zeno tak bhi (ui.push_visemes
  routing), TTS route par text timeline (ui.speak_text).
- Preview Zeno-Lips-Demo.mp4 (10.8s, DEMO label, bina awaaz — TTS 429):
  frames dekh ke verify, lips sahi jagah, khule-band badalta, chehra saaf.
- Build v8.3 versionCode 16, APK 316,138 bytes, apksigner PASS.
- Kul test 472 pass, 0 fail.

## v8.2 Zeno image

- Blob silhouette hata ke asal holographic ladki image (apni banayi,
  reel copy nahi) phone + PC dono par, preview Zeno-Preview.png khud
  dekh ke verify: poora chehra, baal dono taraf, blob nahi.
- Phone: status bar padding, READY ek line, v8.2 subtitle, female
  mode SYSTEM ON — HEY ZENO (refreshSystemButton fix).
- Build v8.2 versionCode 15, APK 312,042 bytes, apksigner v2/v3 PASS.
- Kul test 445 pass, 0 fail (neeche wali table).

## Numbers (sab pass, 0 fail)

| Suite | Pass | Fail |
|---|---|---|
| Java v5 (regression) | 75 | 0 |
| Java v6 (naye Ultron features) | 69 | 0 |
| PC v5 (regression) | 42 | 0 |
| PC v6 (naye features) | 61 | 0 |
| PC memory khaas | 57 | 0 |
| Java v7 (dual character) | 21 | 0 |
| Java v8 (PC mirror) | 33 | 0 |
| PC v7 (dual character) | 19 | 0 |
| Java v9 (Zeno personality) | 20 | 0 |
| PC Zeno (personality+layout) | 48 | 0 |
| Java v10 (lip-sync+warp) | 29 | 0 |
| PC lip-sync+warp | 30 | 0 |
| Java v11 (Jarvis character) | 16 | 0 |
| PC Jarvis character | 23 | 0 |
| **Kul** | **543** | **0** |

Chalao: `bash tests/run_tests.sh`

## v8.1 Zeno test
- Naam: default Zeno, purana Love -> Zeno migration, user ka naam bacha,
  Hey Zeno wake, Zeno ko bulao switch, zeno is speaking.
- Personality (core/zeno.py + Zeno.java): care (thaka/udaas/bimaar),
  mood pehchanna + female memory me note, khushi feeling, love/care,
  waqt greeting (subah/dopahar/shaam/raat), jealous (dusri ladki/dusri
  AI), gussa level badhna, sorry par maan jana + gussa khatm, creator.
- Layout static: silhouette min 220x240 center me fit, TERMINATE
  padding fit, status wrap, min window 820 par left+right+center fit,
  right panel responsive, setup overlay sizeHint unchai, drawer clamp.
- PC py_compile 63/63, Ankit zero, config key khaali, female_name Zeno.
- Phone build v8.1 versionCode 14, apksigner v2/v3 PASS, wahi keystore.
- Asal GUI/mic yahan nahi — PC window resize aur phone look device par
  confirm hoga.

## v8.0 PC Mirror test
- Setup screen logic: Love ka message, key validation (khaali/chhoti/
  space wali reject, sahi pass), masking sirf aakhri 4 akshar.
- 8 PC panel headings, 23 actions sab mapped phone barabar + route.
- Naye command parse: flight [ONLINE], game update, notifications,
  account madad, dev madad, api key settings, actions list.
- Female-first, switch, care, creator Mexo, offline/online regression.
- Build v8.0 versionCode 13, apksigner v2/v3 verify PASS.
- Demo video: Phone-PC-Mirror-Demo.mp4 (demo label saaf, asal recording nahi).
- Phone par hi test hoga: setup screen ka asal look, key dalke jawab,
  notification access, flight search asal result.

## Kya test hua

- Har naya command parse/route: system on/off, Hey Ultron wake + uske
  baad wala command, screen dekho [ONLINE], screenshot + folder naam
  (Download/Ultron) + path sanitize, WhatsApp/Telegram send parse
  (naam + message), call haan uthao/kaato, improvement note/list,
  voice change, schedule post (kal 7 baje, shaam 6 = 18:00, 2 ghante
  baad), caption, list/cancel/how-to, schedule serialize roundtrip.
- File read asal bytes par: zip list + text file content, docx text,
  file kind (zip/video/pdf/docx), duration format.
- Offline-first: offline commands par API call count **zero** (PC mock
  counter), online sirf news/weather/screen-vision/search par.
- Memory khaas check:
  - Store reload simulate karke yaad bachi (PC), purana memory format
    (sirf list / purana dict) load + naye format me upgrade, purani
    baat bachi.
  - Secret save nahi hota: password/OTP/API key/bot token guard.
  - Export-import roundtrip, duplicate nahi banta, college recall
    ("mera college kaunsa hai" -> Bansal), pasand recall, kal ki baat.
  - Memory OFF me seekhna/history band, ON par wapas; saari yaad
    mitana confirm ke bina nahi hota.
  - Phone: memory SharedPreferences me commit() se permanent, update
    ke baad wahi format chalta hai (purani yaad bachegi), export JSON
    Download/Ultron me, import merge.
- Build: aapt2 + javac + d8 + zipalign + apksigner v2/v3 verify PASS,
  badging versionCode 11 / 6.0, manifest permissions check
  (mic, phone state, answer calls, foreground service, accessibility).
- PC: py_compile PASS, `--command "hey ultron"` live [OFFLINE] jawab.
- Test me mile bug fix hue: screenshot folder parse, sawaal ko fact
  samajhna, voice warp parse, PC delete cross-filesystem, recall bonus.
- Secret scan clean: koi API key/token code ya repo me nahi.

## Demo video

`Ultron-Demo.mp4` — 720x1280, ~60 sec, narration + captions.
**Ye demo hai, asal phone recording nahi** (emulator/device available
nahi tha) — video me saaf likha hai "Demo — asal phone par aisa
chalega". Scenes: Ultron HUD, Hey Ultron, padhai mode, battery,
WhatsApp Rahul ko hii, screenshot folder save, screen dekho, call
announce, memory (college yaad rakho -> baad me recall), improvement
note, schedule post, voice change, PC HUD, test results (304 pass).

## Jo test nahi ho paya (saaf)

Emulator/device available nahi tha, isliye ye Mexo ke asal phone/PC
par confirm hoga:
- Asal mic sunna, Hey Ultron wake screen-off par, Vivo background kill
- Accessibility auto-send asal WhatsApp/Telegram chat me
- MediaProjection screenshot/screen vision asal screen par
- Call announce + haan uthao asal call par (reject Android limit par
  depend karega)
- PC HUD window ka asal look, wake-word voice lib ke saath
- Telegram bot channel post asal token ke saath
- Instagram/YouTube auto-post official API bina nahi hota — schedule
  par caption copy + app khulta hai, Post tap Mexo ka (jhootha vaada nahi)


## v7 dual character test
- Female first default, naam Love, switch parse (Jarvis/Love/toggle),
  care replies (thak gaya/udaas/bukhar/good night) [OFFLINE].
- Alag memory asal file par: female yaad male me nahi, male yaad
  female me nahi, switch ke baad dono ki yaad barkarar.
- Ankit naam grep: phone/PC code me kahin nahi.
- Zip audit: Mark-LIV-main, 59 Python files, syntax error 0,
  config me Gemini key khaali/placeholder thi (use nahi hui),
  Ankit naam 21 files me tha — apne code me sab Mexo hai.
- Demo video v7: pehla scene Love holographic look + switch scene,
  68 sec. Demo hai, asal recording nahi (emulator/device nahi tha).
- Asal mic/female voice/asli look Mexo ke phone par confirm hoga.

## PC Full (zip wala code + Love female) — 2026-12-14

- Package: `Mexo-JARVIS-PC-Full.zip` (7.1 MB, 91 files) — Mark-LIV base code,
  Ankit naam har jagah Mexo (grep ankit = 0), .git hata diya, config keys
  khaali template (Mexo khud key dalega). GitHub par push NAHI kiya
  (dusre ka code public repo me nahi dalna; LICENSE CC BY-NC attribution
  package ke andar rakha hai).
- Female "Love" pehle open: config character=female default, LoveHud
  (cyan holographic silhouette, "love is speaking/thinking/listening",
  TERMINATE, new/classic toggle, ⇄ JARVIS switch), soft female voice
  (hi-IN-SwaraNeural rate -8% + Gemini Live Kore), alag
  memory/female_memory.json + male_memory.json, care replies offline.
- Bug fix: (1) setup par config overwrite se character/voice gayab ho jati
  thi — ab purani config preserve; (2) main identity female-first naam
  nahi leta tha — ab Love; (3) get_voice default male Charon tha — female
  par Kore; (4) TTS me female voice guard har female awaaz ko male bana
  deta tha — Love ke liye allow_female raasta; (5) purani memory me dusre
  bande ki identity thi — Mexo se reset.
- Test: py_compile 61/61 pass; character harness 26/26 pass (female-first,
  switch voice, dual memory alag, secret save nahi, care, template keys
  khaali, actions 23 present, UI Love default wiring).
- Test nahi ho paya: asal GUI/mic/voice Mexo ke PC par hi confirm hoga
  (yahan PyQt display/mic nahi); zip ka code run nahi kiya, sirf padha +
  compile + apna harness chalaya.
