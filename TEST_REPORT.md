# JARVIS v5.0 — Test Report (2026-12-13)

Mexo ka rule: sab test karke hi APK dena. Ye raha poora hisaab.

## Pass hue tests
- Java unit tests (`tests/TestV5.java`): **75 pass, 0 fail**
  - Workspace modes (coding/gaming/padhai/chill/security/normal) + route
  - Cerebro semantic recall (college/birthday hit, connections, khali query)
  - Chronos suggestion (battery/raat/tasks), status briefing pehchan
  - Voice warp (pitch mapping, parse number/zyada/null)
  - Media actions (next/pause/previous/play)
  - Quick timer parse (minute/ghanta/second/label)
  - File command parse (find/delete/rename/undo)
  - Network/IoT/Sentry pehchan, IoT payload
  - Naya command parse (self-evolution lite)
  - Regression: hii, creator, battery, torch, time, WhatsApp, memory,
    briefing, YouTube sab OFFLINE; news/mausam/price/score/knowledge ONLINE
- PC mock tests (`tests/test_pc_v5.py`): **42 pass, 0 fail**
  - Pure logic (modes, recall, timer, media, IoT)
  - Router: 13 offline + 3 online route sahi
  - Handle mock: offline commands par **API call count = 0** verify
  - File delete confirm mana = file bachi; haan = gayi; undo = wapas
  - Recall handle bina API
- Phone build: aapt2 + javac + d8 + zipalign + sign **PASS**,
  apksigner verify v2+v3 **PASS**, badging versionCode 10 / 5.0,
  package com.mexo.jarvis, manifest permissions check hue
  (naye: ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE, MODIFY_AUDIO_SETTINGS)
- DEX check: CODING MODE, recall, voice_warp, iot_webhook,
  "Created by Mexo" strings maujood
- PC `py_compile` PASS

## Test ke dauraan mile aur fix hue bug
1. Voice warp "awaaz aur gehri karo" parse nahi ho raha tha — fix.
2. PC file delete dusri drive/filesystem par rename fail — shutil.move fix.
3. Semantic recall me exact shabd ka bonus joda.

## Jo test NAHI ho paya (saaf baat)
- **Emulator available nahi tha** (SDK me emulator package hi nahi hai,
  koi device connected nahi) — isliye APK install + launch smoke test
  nahi hua.
- Phone par asal mic sunna, TTS awaaz, camera, media keys ka asal asar,
  DND permission, Wi-Fi naam (location permission bina "unknown" aa sakta
  hai), file access (Android scoped storage) — ye sab Mexo ke phone par
  hi confirm hoga.
- IoT preset asal Home Assistant par test nahi hua (webhook URL hi nahi
  hai abhi); bina URL ke app saaf mana karta hai, ye test ho gaya.
- PC media keys Windows par hi chalengi; yahan Linux par code path
  compile + logic test hua, asal key press nahi.

## Chalane ka tareeka
`bash tests/run_tests.sh` (repo root se) — Java 75 + PC 42 tests.
