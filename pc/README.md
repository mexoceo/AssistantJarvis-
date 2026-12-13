# JARVIS for PC

Mexo ka personal JARVIS — Windows PC ke liye. Hinglish samajhta hai, sab free hai.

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

Ek dark window khulegi — ghumta hua ring, chat log, neeche input box + **Send**
button (Enter bhi chalega). Saare wahi commands chalte hain; shutdown/restart
par confirmation ka popup aayega. Kuch install nahi karna — tkinter Python ke
saath aata hai. Agar window na khule to JARVIS khud text mode me aa jayega.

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
