# Mexo JARVIS

Mexo ka personal JARVIS assistant — **phone ke liye bhi, PC ke liye bhi.**
Hinglish samajhta hai, gehri **male** awaaz me bolta hai, sab kuch free hai.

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
