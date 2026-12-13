# Mexo JARVIS

Mexo ka personal JARVIS assistant — **phone ke liye bhi, PC ke liye bhi.**
Hinglish samajhta hai, gehri awaaz me bolta hai, sab kuch free hai.

## Phone (Android app)

- Bada mic button dabao aur bolo, ya neeche type karo.
- Commands: koi bhi app naam se kholo (`YouTube kholo`), call lagao
  (`Mummy ko call karo` — pehle confirm karega), WhatsApp message taiyaar karo
  (Send tumhe dabana hoga), torch, alarm/reminder, time, date, battery,
  YouTube/Google search, volume.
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
- WhatsApp message JARVIS taiyaar karke chat khol deta hai, Send tum dabate ho.
  Auto-send se number ban hone ka risk hota hai, isliye aisa rakha hai.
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
