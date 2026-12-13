# JARVIS v5.0 — Feature mapping (reference: AbuZar-Ansarii/Ultron)

Reference repo audit (2026-12-13): PC Python assistant, `actions/` me 51 files
(airspace_sentinel, android_bridge, audio_matrix, background_monitor,
biometric_sentinel, bounty_hunter, browser_control, cerebro_memory,
chronos_predictive, clipboard_control, cloud_watchtower, code_helper,
computer_control, computer_settings, desktop, dev_agent, drone_swarm,
file_controller, file_processor, flight_finder, game_updater,
gesture_control, ghost_pilot, git_sentinel, iot_overlord, macro_protocol,
media_controller, meeting_scribe, network_auditor, network_scanner,
omni_telepathy, open_app, optical_hud, proactive, process_manager,
purge_protocol, quick_timer, reminder, screen_processor, self_evolution,
send_message, sentry_protocol, system_command, system_monitor,
system_utility, video_player, voice_matrix, war_room, weather_report,
web_autopilot, web_search, workspace_matrix, workspace_recall,
youtube_video). README me MIT license likha hai. Unka code copy nahi kiya —
features/logic samajh ke apna original code likha, credit README me hai.

## Phone par add (v5.0)
| Reference idea | JARVIS phone version |
|---|---|
| workspace_matrix | Workspace modes: coding/gaming/padhai/chill/security — apps, volume, brightness (window), DND (permission ho to), HUD label, mode yaad |
| cerebro_memory | Local TF-IDF/cosine semantic recall — "recall karo ..." sabse milti yaad + connections |
| chronos_predictive + proactive | Status briefing + din summary + "aage kya karu" local suggestion |
| voice_matrix | Voice warp intensity (gehraai control) + test voice, male voice pakki |
| media_controller | Play/pause/next/previous/volume media keys se |
| quick_timer | "5 minute ka timer" countdown notification + bolke khatm |
| weather_report / web_search | Weather/news/price/score online [ONLINE] (verify kiya) |
| file_controller | File dhundho, rename/copy/delete confirm se, delete undo (trash) |
| clipboard_control | Clipboard padho / saaf karo |
| network_scanner/auditor | Wi-Fi naam/signal, internet check, ping — local |
| iot_overlord | Home Assistant webhook presets crimson/cyan/amber/stealth (URL Settings me; na ho to saaf setup message, fake success nahi) |
| sentry_protocol | Sentry lite: screen lock koshish, torch+alarm sound, location note — jo phone de na sake uska vaada nahi |
| self_evolution | "naya command banao" — shortcut seekh ke test karke save |
| reminder, open_app, send_message, youtube_video, code_helper, screen_processor (camera vision), browser_control (search page) | Pehle se the — regression test kiye |

## PC par add (v5.0)
Workspace modes, cerebro semantic recall, network auditor (connections/ports basic),
process list/kill confirm se, git status helper, file controller undo,
media keys, quick timer, voice intensity config, IoT webhook presets.
(Pehle se: screen vision, clipboard, system info, HUD, memory, power confirm.)

## Skip / phone equivalent nahi (saaf reason)
- gesture_control (webcam haath gesture), biometric_sentinel (face ID),
  ghost_pilot (khud mouse chalana), android_bridge (ADB mirror),
  drone_swarm, airspace_sentinel, bounty_hunter, game_updater,
  flight_finder (booking), meeting_scribe (lambi recording),
  omni_telepathy, war_room, cloud_watchtower, purge_protocol:
  PC-only/bhaari/unsafe ya phone par permission nahi — inka jhootha
  daava nahi kiya. Kuch ke halke equivalent upar diye hain
  (sentry lite, network check, status briefing).
