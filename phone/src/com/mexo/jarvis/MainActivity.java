package com.mexo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1001;

    private TextView logView;
    private TextView statusView;
    private ScrollView scroll;
    private EditText input;
    private Button micButton;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private SecureStore store;
    private String pendingCommand = null;

    private static final int BG = Color.parseColor("#050B14");
    private static final int CARD = Color.parseColor("#0B1B2E");
    private static final int ACCENT = Color.parseColor("#38BDF8");
    private static final int TEXT = Color.parseColor("#E2E8F0");
    private static final int MUTED = Color.parseColor("#94A3B8");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SecureStore(this);
        buildUi();
        initTts();
        requestNeededPermissions();
        addLog("JARVIS", "Ready, Sir. Mic dabao ya neeche likho. "
                + (store.hasApiKey()
                ? "Gemini connected hai."
                : "Sawaal-jawab ke liye Settings me free Gemini API key dalo."));
        setStatus(store.hasApiKey() ? "Online - Gemini connected" : "Local commands ready - add Gemini key in Settings");
    }

    // ---------------- UI ----------------

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("J A R V I S");
        title.setTextColor(ACCENT);
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        Button settings = smallButton("Settings");
        settings.setOnClickListener(v -> showSettings());
        header.addView(settings);
        root.addView(header);

        statusView = new TextView(this);
        statusView.setTextColor(MUTED);
        statusView.setTextSize(13);
        statusView.setPadding(0, dp(4), 0, dp(10));
        root.addView(statusView);

        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(CARD);
        cardBg.setCornerRadius(dp(16));
        cardBg.setStroke(dp(1), Color.parseColor("#164E63"));
        scroll.setBackground(cardBg);
        logView = new TextView(this);
        logView.setTextColor(TEXT);
        logView.setTextSize(16);
        logView.setPadding(dp(14), dp(14), dp(14), dp(14));
        logView.setLineSpacing(0, 1.25f);
        scroll.addView(logView);
        root.addView(scroll);

        micButton = new Button(this);
        micButton.setText("MIC\nTap and speak");
        micButton.setTextColor(Color.WHITE);
        micButton.setTextSize(18);
        micButton.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable micBg = new GradientDrawable();
        micBg.setShape(GradientDrawable.OVAL);
        micBg.setColor(Color.parseColor("#0369A1"));
        micBg.setStroke(dp(3), ACCENT);
        micButton.setBackground(micBg);
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(dp(150), dp(150));
        micLp.gravity = Gravity.CENTER_HORIZONTAL;
        micLp.topMargin = dp(14);
        micLp.bottomMargin = dp(14);
        micButton.setLayoutParams(micLp);
        micButton.setOnClickListener(v -> toggleListening());
        root.addView(micButton);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        input = new EditText(this);
        input.setHint("Type a command... e.g. YouTube kholo");
        input.setHintTextColor(MUTED);
        input.setTextColor(TEXT);
        input.setSingleLine(true);
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(CARD);
        inBg.setCornerRadius(dp(24));
        inBg.setStroke(dp(1), Color.parseColor("#164E63"));
        input.setBackground(inBg);
        input.setPadding(dp(16), dp(10), dp(16), dp(10));
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(input);

        Button send = smallButton("Send");
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sendLp.leftMargin = dp(8);
        send.setLayoutParams(sendLp);
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                input.setText("");
                handleCommand(text);
            }
        });
        row.addView(send);
        root.addView(row);

        TextView hint = new TextView(this);
        hint.setText("Try: \"Torch chalu karo\"  •  \"Mummy ko call karo\"  •  \"Battery kitni hai\"");
        hint.setTextColor(MUTED);
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, 0);
        root.addView(hint);

        setContentView(root);
    }

    private Button smallButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(ACCENT);
        b.setTextSize(14);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), ACCENT);
        b.setBackground(bg);
        b.setPadding(dp(16), dp(6), dp(16), dp(6));
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void addLog(String who, String text) {
        runOnUiThread(() -> {
            String old = logView.getText().toString();
            logView.setText(old.isEmpty() ? who + ": " + text : old + "\n\n" + who + ": " + text);
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void setStatus(String s) {
        runOnUiThread(() -> statusView.setText(s));
    }

    private void reply(String text) {
        addLog("JARVIS", text);
        speak(text);
    }

    // ---------------- Settings ----------------

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);

        TextView info = new TextView(this);
        info.setText(store.hasApiKey()
                ? "Gemini API key saved hai (phone me encrypted). Nayi key dalne se purani badal jayegi."
                : "Free Gemini API key dalo. Key sirf is phone me encrypted save hogi, kahin bheji nahi jayegi.\n\nKey yahan se free milti hai: aistudio.google.com/apikey");
        info.setTextSize(14);
        box.addView(info);

        EditText keyInput = new EditText(this);
        keyInput.setHint("Paste Gemini API key");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setSingleLine(true);
        box.addView(keyInput);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setView(box)
                .setPositiveButton("Save key", (d, w) -> {
                    String key = keyInput.getText().toString().trim();
                    if (key.isEmpty()) {
                        Toast.makeText(this, "Key khaali hai", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    store.saveApiKey(key);
                    setStatus("Online - Gemini connected");
                    reply("Key save ho gayi, Sir. Ab koi bhi sawaal poochho.");
                })
                .setNegativeButton("Cancel", null);
        if (store.hasApiKey()) {
            builder.setNeutralButton("Remove key", (d, w) -> {
                store.clearApiKey();
                setStatus("Local commands ready - add Gemini key in Settings");
                Toast.makeText(this, "Key hata di gayi", Toast.LENGTH_SHORT).show();
            });
        }
        builder.show();
    }

    // ---------------- Permissions ----------------

    private void requestNeededPermissions() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.READ_CONTACTS);
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.CALL_PHONE);
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (pendingCommand != null) {
            String cmd = pendingCommand;
            pendingCommand = null;
            handleCommand(cmd);
        }
    }

    // ---------------- Voice in / out ----------------

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                int r = tts.setLanguage(new Locale("hi", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("en", "IN"));
                }
                // Deep JARVIS-style voice.
                tts.setPitch(0.65f);
                tts.setSpeechRate(0.92f);
                try {
                    if (tts.getVoices() != null) {
                        for (Voice v : tts.getVoices()) {
                            String n = v.getName().toLowerCase(Locale.ROOT);
                            if (n.contains("male") && !n.contains("female")) {
                                tts.setVoice(v);
                                break;
                            }
                        }
                    }
                } catch (Exception ignored) { }
            }
        });
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            String clean = text.replaceAll("[*_#`]", "");
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
        }
    }

    private void toggleListening() {
        if (listening) {
            if (recognizer != null) recognizer.stopListening();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERMS);
            reply("Pehle mic ki permission do, Sir, phir main sununga.");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("Is phone me voice recognition available nahi hai. Neeche type karke command do.");
            return;
        }
        if (tts != null) tts.stop();
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) {
                listening = true;
                micButton.setText("Listening...\nBoliye, Sir");
                setStatus("Listening...");
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { stopUiListening(); }
            @Override public void onError(int error) {
                stopUiListening();
                if (error == SpeechRecognizer.ERROR_NO_MATCH
                        || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    reply("Samajh nahi aaya, Sir. Dobara bolo ya type karo.");
                } else if (error == SpeechRecognizer.ERROR_NETWORK
                        || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    reply("Voice ke liye internet chahiye, Sir. Net check karo ya type karo.");
                } else {
                    reply("Mic me dikkat aayi (code " + error + "). Dobara try karo.");
                }
            }
            @Override public void onResults(Bundle results) {
                stopUiListening();
                ArrayList<String> list = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) {
                    handleCommand(list.get(0));
                } else {
                    reply("Kuch suna nahi, Sir.");
                }
            }
            @Override public void onPartialResults(Bundle p) { }
            @Override public void onEvent(int t, Bundle p) { }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        recognizer.startListening(intent);
    }

    private void stopUiListening() {
        listening = false;
        micButton.setText("MIC\nTap and speak");
        setStatus(store.hasApiKey() ? "Online - Gemini connected" : "Local commands ready");
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    // ---------------- Command engine ----------------

    private void handleCommand(String raw) {
        String cmd = raw.trim();
        if (cmd.isEmpty()) return;
        addLog("You", cmd);
        String s = " " + cmd.toLowerCase(Locale.ROOT).replaceAll("[?.!,]", " ").trim() + " ";
        if (s.startsWith(" jarvis ") && s.trim().length() > 6) {
            s = " " + s.trim().substring(6).trim() + " ";
        }

        try {
            // Help / greeting
            if (has(s, " madad ", " help ", " kya kar sakte", " kya kya kar")) {
                reply("Main ye kar sakta hoon, Sir: koi bhi app kholna (\"YouTube kholo\"), "
                        + "call lagana (\"Mummy ko call karo\"), WhatsApp message taiyaar karna, "
                        + "torch, alarm, time, date, battery, YouTube/Google search, "
                        + "aur Gemini key ho to koi bhi sawaal ka jawab.");
                return;
            }
            String trimmed = s.trim();
            if (trimmed.equals("jarvis") || trimmed.equals("hello") || trimmed.equals("hi")
                    || trimmed.equals("hi jarvis") || trimmed.equals("hey jarvis")
                    || trimmed.equals("namaste") || trimmed.equals("hello jarvis")) {
                reply("Hello Sir. Boliye, kya karna hai?");
                return;
            }

            // WhatsApp (check before call/open)
            if (s.contains("whatsapp")) {
                handleWhatsApp(cmd, s);
                return;
            }

            // Call
            if (has(s, " call ", " phone karo", " phone lagao", " call karo", " call lagao")) {
                String name = extractNameBefore(s, " ko call", " ko phone");
                if (name == null) name = extractAfter(s, "call ");
                if (name == null || name.isEmpty()) {
                    reply("Kisko call karun, Sir? Naam bolo, jaise \"Mummy ko call karo\".");
                    return;
                }
                callContact(cmd, cleanName(name));
                return;
            }

            // Torch
            if (has(s, "torch", "flashlight", "flash light")) {
                boolean on = has(s, " on", "chalu", "jalao", "jala do", "kholo");
                boolean off = has(s, " off", "band", "bujhao", "buja do");
                setTorch(on && !off);
                return;
            }

            // Alarm / reminder
            if (has(s, "alarm", "reminder", "yaad dila")) {
                setAlarm(cmd, s);
                return;
            }

            // Battery
            if (has(s, "battery", "charge kitna", "charging")) {
                reply(batteryText());
                return;
            }

            // Time
            if (has(s, "time", "samay", "baje hain", "baj rahe", "kitne baje")) {
                String t = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
                reply("Sir, abhi " + t + " baje hain.");
                return;
            }

            // Date
            if (has(s, "date", "tareekh", "tarikh", "aaj ka din", "aaj kya hai", "din kya")) {
                String d = new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(new Date());
                reply("Aaj " + d + " hai, Sir.");
                return;
            }

            // Volume
            if (has(s, "volume")) {
                adjustVolume(s);
                return;
            }

            // YouTube search
            if (s.contains("youtube") && has(s, "search", "dhundho", "dhundo", "chalao", "lagao", "pe ", "par ")) {
                String q = extractSearchQuery(cmd, "youtube");
                if (q != null && !q.isEmpty() && !q.equalsIgnoreCase("kholo")) {
                    openUrl("https://www.youtube.com/results?search_query=" + enc(q),
                            "YouTube par \"" + q + "\" search kar diya, Sir.");
                    return;
                }
            }

            // Google search
            if (has(s, "google pe", "google par", "google me", "search karo", "search kar do", "dhundho")) {
                String q = extractSearchQuery(cmd, "google");
                if (q == null || q.isEmpty()) q = cmd;
                openUrl("https://www.google.com/search?q=" + enc(q),
                        "Google par \"" + q + "\" search kar diya, Sir.");
                return;
            }

            // Open app by name
            String appName = extractOpenAppName(s);
            if (appName != null) {
                if (openAppByName(appName)) return;
                reply("\"" + appName + "\" naam ka app phone me nahi mila, Sir.");
                return;
            }

            // General question -> Gemini
            askGemini(cmd);
        } catch (Exception e) {
            reply("Kuch gadbad ho gayi, Sir: " + e.getMessage());
        }
    }

    private boolean has(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }

    private String enc(String q) {
        try { return URLEncoder.encode(q, "UTF-8"); } catch (Exception e) { return q; }
    }

    private String extractNameBefore(String s, String... markers) {
        for (String m : markers) {
            int i = s.indexOf(m);
            if (i > 0) return s.substring(0, i).trim();
        }
        return null;
    }

    private String extractAfter(String s, String marker) {
        int i = s.indexOf(marker);
        if (i >= 0) {
            String rest = s.substring(i + marker.length()).trim();
            rest = rest.replaceAll("\\b(karo|lagao|please|jarvis)\\b", "").trim();
            return rest.isEmpty() ? null : rest;
        }
        return null;
    }

    private String cleanName(String name) {
        return name.replaceAll("\\b(jarvis|please|bhai|ko)\\b", "").trim();
    }

    private String extractSearchQuery(String cmd, String site) {
        String lower = cmd.toLowerCase(Locale.ROOT);
        String q = lower;
        q = q.replace(site, " ");
        q = q.replaceAll("\\b(pe|par|me|search|karo|kar|do|dhundho|dhundo|chalao|lagao|jarvis|please)\\b", " ");
        q = q.replaceAll("\\s+", " ").trim();
        return q;
    }

    private String extractOpenAppName(String s) {
        String t = s.trim();
        String[] suffixes = {" kholo", " khol do", " open karo", " open kar do",
                " chalao", " chala do", " start karo", " on karo"};
        for (String suf : suffixes) {
            if (t.endsWith(suf)) {
                String name = t.substring(0, t.length() - suf.length()).trim();
                name = name.replaceAll("\\b(jarvis|please|app)\\b", "").trim();
                if (!name.isEmpty()) return name;
            }
        }
        if (t.startsWith("open ")) {
            String name = t.substring(5).trim();
            if (!name.isEmpty()) return name;
        }
        return null;
    }

    // ---------------- Actions ----------------

    private boolean openAppByName(String name) {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        String needle = name.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        ResolveInfo exact = null, partial = null;
        for (ResolveInfo ri : apps) {
            String label = ri.loadLabel(pm).toString();
            String flat = label.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
            if (flat.equals(needle)) { exact = ri; break; }
            if (partial == null && (flat.contains(needle) || needle.contains(flat))) partial = ri;
        }
        ResolveInfo chosen = exact != null ? exact : partial;
        if (chosen == null) return false;
        String label = chosen.loadLabel(pm).toString();
        Intent launch = pm.getLaunchIntentForPackage(chosen.activityInfo.packageName);
        if (launch == null) return false;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launch);
        reply(label + " khol diya, Sir.");
        return true;
    }

    private void openUrl(String url, String message) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            reply(message);
        } catch (Exception e) {
            reply("Browser nahi khula, Sir.");
        }
    }

    private void setTorch(boolean on) {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            String id = null;
            for (String camId : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(camId)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { id = camId; break; }
            }
            if (id == null) {
                reply("Is phone me torch nahi mili, Sir.");
                return;
            }
            cm.setTorchMode(id, on);
            reply(on ? "Torch chalu kar di, Sir." : "Torch band kar di, Sir.");
        } catch (Exception e) {
            reply("Torch nahi chali, Sir. Camera kisi aur app me khula ho to band karo.");
        }
    }

    private String batteryText() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent battery = registerReceiver(null, filter);
        if (battery == null) return "Battery ki jaankari nahi mili, Sir.";
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int pct = (level >= 0 && scale > 0) ? Math.round(level * 100f / scale) : -1;
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        if (pct < 0) return "Battery ki jaankari nahi mili, Sir.";
        return "Battery " + pct + " percent hai, Sir"
                + (charging ? ", aur charging ho rahi hai." : ".");
    }

    private void adjustVolume(String s) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (has(s, "badhao", "up", "tez", "zyada")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI);
            reply("Volume badha diya, Sir.");
        } else if (has(s, "kam", "down", "ghatao", "dhire")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI);
            reply("Volume kam kar diya, Sir.");
        } else if (has(s, "mute", "band", "chup")) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI);
            reply("Volume mute kar diya, Sir.");
        } else {
            reply("Volume badhau ya kam karun, Sir? Bolo \"volume badhao\".");
        }
    }

    private void setAlarm(String cmd, String s) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(baje|am|pm)?").matcher(s);
        int hour = -1, minute = 0;
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h >= 0 && h <= 23) {
                hour = h;
                minute = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                break;
            }
        }
        if (hour < 0) {
            Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            try { startActivity(i); } catch (Exception ignored) { }
            reply("Kitne baje ka alarm lagau, Sir? Bolo jaise \"subah 7 baje alarm lagao\".");
            return;
        }
        if (has(s, "shaam", "sham", "raat", "pm", "dopahar") && hour < 12) hour += 12;
        if (has(s, "subah", "am") && hour == 12) hour = 0;
        boolean reminder = has(s, "reminder", "yaad");
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR, hour);
        i.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        i.putExtra(AlarmClock.EXTRA_MESSAGE, reminder ? "JARVIS Reminder" : "JARVIS Alarm");
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        try {
            startActivity(i);
            reply(String.format(Locale.ENGLISH,
                    "%s %d:%02d ka set kar diya, Sir. Clock app me confirm kar do.",
                    reminder ? "Reminder" : "Alarm", hour, minute));
        } catch (Exception e) {
            reply("Clock app nahi khula, Sir.");
        }
    }

    // ---------------- Contacts: call + WhatsApp ----------------

    private static class Contact {
        String name;
        String number;
    }

    private List<Contact> findContacts(String name) {
        List<Contact> out = new ArrayList<>();
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + name + "%"},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                while (cursor.moveToNext() && out.size() < 8) {
                    Contact c = new Contact();
                    c.name = cursor.getString(0);
                    c.number = cursor.getString(1);
                    boolean dup = false;
                    for (Contact o : out) {
                        if (o.name.equalsIgnoreCase(c.name)
                                && o.number.replaceAll("\\D", "")
                                .equals(c.number.replaceAll("\\D", ""))) dup = true;
                    }
                    if (!dup) out.add(c);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return out;
    }

    private boolean ensureContactsPermission(String originalCmd) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingCommand = originalCmd;
            requestPermissions(new String[]{
                    Manifest.permission.READ_CONTACTS,
                    Manifest.permission.CALL_PHONE}, REQ_PERMS);
            reply("Contacts ki permission do, Sir, phir main naam dhundhunga.");
            return false;
        }
        return true;
    }

    private void pickContact(List<Contact> contacts, String title,
                             java.util.function.Consumer<Contact> action) {
        if (contacts.isEmpty()) {
            reply("Ye naam contacts me nahi mila, Sir. Naam check karke dobara bolo.");
            return;
        }
        if (contacts.size() == 1) {
            action.accept(contacts.get(0));
            return;
        }
        String[] labels = new String[contacts.size()];
        for (int i = 0; i < contacts.size(); i++) {
            labels[i] = contacts.get(i).name + "  (" + contacts.get(i).number + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (d, which) -> action.accept(contacts.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void callContact(String originalCmd, String name) {
        if (!ensureContactsPermission(originalCmd)) return;
        List<Contact> contacts = findContacts(name);
        pickContact(contacts, "Kisko call karun?", contact -> {
            new AlertDialog.Builder(this)
                    .setTitle("Call confirm karo")
                    .setMessage(contact.name + " ko call lagau?\n" + contact.number)
                    .setPositiveButton("Call karo", (d, w) -> {
                        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
                                == PackageManager.PERMISSION_GRANTED) {
                            Intent i = new Intent(Intent.ACTION_CALL,
                                    Uri.parse("tel:" + contact.number));
                            try {
                                startActivity(i);
                                reply(contact.name + " ko call laga di, Sir.");
                            } catch (Exception e) {
                                reply("Call nahi lagi, Sir.");
                            }
                        } else {
                            Intent i = new Intent(Intent.ACTION_DIAL,
                                    Uri.parse("tel:" + contact.number));
                            startActivity(i);
                            reply("Dialer khol diya, Sir. Call button dabao.");
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void handleWhatsApp(String cmd, String s) {
        String name = extractNameBefore(s, " ko whatsapp");
        if (name == null) name = extractAfter(s, "whatsapp pe ");
        if (name == null) name = extractAfter(s, "whatsapp par ");
        if (name == null || cleanName(name).isEmpty()) {
            // Maybe just "WhatsApp kholo"
            if (has(s, "kholo", "open")) {
                if (!openAppByName("whatsapp")) reply("WhatsApp app nahi mila, Sir.");
                return;
            }
            reply("Kisko WhatsApp message bhejun, Sir? Bolo jaise "
                    + "\"Rahul ko WhatsApp message bhejo, main kal aaunga\".");
            return;
        }
        final String contactName = cleanName(name);
        String message = extractWhatsAppMessage(cmd);
        if (!ensureContactsPermission(cmd)) return;
        List<Contact> contacts = findContacts(contactName);
        pickContact(contacts, "Kisko WhatsApp karun?", contact -> {
            if (message == null || message.isEmpty()) {
                EditText msgInput = new EditText(this);
                msgInput.setHint("Message likho");
                new AlertDialog.Builder(this)
                        .setTitle(contact.name + " ko message")
                        .setView(msgInput)
                        .setPositiveButton("WhatsApp kholo", (d, w) ->
                                openWhatsApp(contact, msgInput.getText().toString().trim()))
                        .setNegativeButton("Cancel", null)
                        .show();
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Message check karo")
                        .setMessage(contact.name + " ko ye message taiyaar karun?\n\n\"" + message
                                + "\"\n\nWhatsApp khulega, Send button tumhe dabana hoga.")
                        .setPositiveButton("WhatsApp kholo", (d, w) -> openWhatsApp(contact, message))
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
    }

    private String extractWhatsAppMessage(String cmd) {
        String lower = cmd.toLowerCase(Locale.ROOT);
        String[] markers = {"bhejo", "bhej do", "likho", "bolo", "kaho", ":"};
        for (String marker : markers) {
            int i = lower.lastIndexOf(marker);
            if (i >= 0) {
                String msg = cmd.substring(i + marker.length())
                        .replaceAll("^[\\s,:-]+", "").trim();
                if (!msg.isEmpty()) return msg;
            }
        }
        return null;
    }

    private void openWhatsApp(Contact contact, String message) {
        String digits = contact.number.replaceAll("\\D", "");
        if (digits.length() == 10) digits = "91" + digits;
        String url = "https://wa.me/" + digits;
        if (message != null && !message.isEmpty()) url += "?text=" + enc(message);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.setPackage("com.whatsapp");
        try {
            startActivity(i);
            reply(contact.name + " ki WhatsApp chat khol di, Sir. Message check karke Send dabao.");
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                reply(contact.name + " ki chat khol di, Sir. Send dabana tumhara kaam hai.");
            } catch (Exception e2) {
                reply("WhatsApp nahi khula, Sir.");
            }
        }
    }

    // ---------------- Gemini ----------------

    private void askGemini(String question) {
        String key = store.getApiKey();
        if (key == null || key.isEmpty()) {
            reply("Is sawaal ke liye Gemini chahiye, Sir. Upar Settings me free Gemini API key dalo, "
                    + "phir main har sawaal ka jawab dunga. Tab tak app kholna, call, torch, "
                    + "alarm jaise kaam bina key ke chalenge.");
            return;
        }
        setStatus("Soch raha hoon...");
        GeminiClient.ask(this, key, question, new GeminiClient.Callback() {
            @Override public void onResult(String text) {
                runOnUiThread(() -> {
                    setStatus("Online - Gemini connected");
                    reply(text);
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    setStatus("Online - Gemini connected");
                    reply("Jawab nahi aaya, Sir. " + message);
                });
            }
        });
    }
}
