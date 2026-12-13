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
   - `pc lock karo` (pehle poochhega, `haan` likhne par hi karega)
   - Band karne ke liye: `exit`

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

## Commands ki list

| Bolo / likho | Kya hoga |
|---|---|
| `notepad kholo` / `chrome kholo` / `spotify kholo` | App khulega |
| `youtube kholo` / `gmail kholo` / `github kholo` | Website khulegi |
| `downloads kholo` / `desktop kholo` | Folder khulega |
| `youtube pe <gaana> search karo` | YouTube search |
| `google pe <cheez> search karo` | Google search |
| `time kya hai` / `aaj ka din kya hai` | Time / date |
| `pc lock karo` / `sleep karo` / `restart karo` / `pc band karo` | Pehle confirmation, phir action |
| Koi bhi sawaal | Gemini se jawab (key chahiye) |
| `exit` | JARVIS band |
