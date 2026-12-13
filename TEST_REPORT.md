# JARVIS v7.0 — Test Report

Mexo ki shart: pehle proper test, phir APK. Ye report wahi hai.

## Numbers (sab pass, 0 fail)

| Suite | Pass | Fail |
|---|---|---|
| Java v5 (regression) | 75 | 0 |
| Java v6 (naye Ultron features) | 69 | 0 |
| PC v5 (regression) | 42 | 0 |
| PC v6 (naye features) | 61 | 0 |
| PC memory khaas | 57 | 0 |
| Java v7 (dual character) | 21 | 0 |
| PC v7 (dual character) | 19 | 0 |
| **Kul** | **344** | **0** |

Chalao: `bash tests/run_tests.sh`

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
