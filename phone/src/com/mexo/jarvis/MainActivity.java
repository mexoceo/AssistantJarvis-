package com.mexo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1001;
    private static final int REQ_CAMERA = 2001;
    private static final int REQ_GALLERY = 2002;

    private TextView logView;
    private TextView statusView;
    private ScrollView scroll;
    private EditText input;
    private Button micButton;
    private HudRingView hudRing;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private SecureStore store;
    private MemoryStore memory;
    private String pendingCommand = null;
    private Uri pendingCameraUri = null;
    private int pendingUtterances = 0;
    private volatile HudRingView.State hudState = HudRingView.State.IDLE;
    private int utteranceSeq = 0;
    // Dohraaye sawaal ka chhota cache (sawaal+memory context = key).
    private final Map<String, String> answerCache = new LinkedHashMap<>();

    private static final int BG = Color.parseColor("#050B14");
    private static final int CARD = Color.parseColor("#0B1B2E");
    private static final int ACCENT = Color.parseColor("#38BDF8");
    private static final int TEXT = Color.parseColor("#E2E8F0");
    private static final int MUTED = Color.parseColor("#94A3B8");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SecureStore(this);
        memory = new MemoryStore(this);
        ReminderReceiver.ensureChannel(this);
        buildUi();
        initTts();
        if (store.hasApiKey()) GeminiClient.warmUp(store.getApiKey());
        requestNeededPermissions();
        addLog("JARVIS", "Ready, Sir. Mic dabao ya neeche likho. "
                + (store.hasApiKey()
                ? "Gemini connected hai."
                : "Sawaal-jawab ke liye Settings me free Gemini API key dalo."));
        setHudState(HudRingView.State.IDLE);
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
        statusView.setText("Ready");
        statusView.setTextColor(ACCENT);
        statusView.setTextSize(14);
        statusView.setTypeface(Typeface.DEFAULT_BOLD);
        statusView.setGravity(Gravity.CENTER);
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

        // HUD ring with the mic button in its centre.
        FrameLayout hudFrame = new FrameLayout(this);
        LinearLayout.LayoutParams hudLp = new LinearLayout.LayoutParams(dp(232), dp(232));
        hudLp.gravity = Gravity.CENTER_HORIZONTAL;
        hudLp.topMargin = dp(10);
        hudLp.bottomMargin = dp(10);
        hudFrame.setLayoutParams(hudLp);

        hudRing = new HudRingView(this);
        hudFrame.addView(hudRing, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        micButton = new Button(this);
        micButton.setText("MIC");
        micButton.setTextColor(Color.WHITE);
        micButton.setTextSize(17);
        micButton.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable micBg = new GradientDrawable();
        micBg.setShape(GradientDrawable.OVAL);
        micBg.setColor(Color.parseColor("#0369A1"));
        micBg.setStroke(dp(2), ACCENT);
        micButton.setBackground(micBg);
        FrameLayout.LayoutParams micLp = new FrameLayout.LayoutParams(dp(88), dp(88));
        micLp.gravity = Gravity.CENTER;
        micButton.setLayoutParams(micLp);
        micButton.setOnClickListener(v -> toggleListening());
        hudFrame.addView(micButton);
        root.addView(hudFrame);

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
        hint.setText("Try: 'Torch chalu karo'  •  'Ye kya hai'  •  'Yaad rakho mera exam kal hai'");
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

    private void setHudState(HudRingView.State state) {
        hudState = state;
        runOnUiThread(() -> {
            if (hudRing != null) hudRing.setState(state);
            String label;
            switch (state) {
                case LISTENING: label = "Listening"; break;
                case THINKING: label = "Thinking"; break;
                case SPEAKING: label = "Speaking"; break;
                case IDLE:
                default: label = "Ready"; break;
            }
            statusView.setText(label);
        });
    }

    private void reply(String text) {
        addLog("JARVIS", text);
        speak(text);
        if (!ttsReady) setHudState(HudRingView.State.IDLE);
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

        CheckBox fastBox = new CheckBox(this);
        fastBox.setText("Fast mode (tez jawab, chhota reply)");
        fastBox.setChecked(GeminiClient.isFastMode(this));
        box.addView(fastBox);

        TextView voiceLabel = new TextView(this);
        voiceLabel.setText("Voice: " + voicePresetLabel() + "  (neeche se badlo)");
        voiceLabel.setTextSize(14);
        voiceLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(voiceLabel);
        LinearLayout voiceRow = new LinearLayout(this);
        voiceRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] preset : new String[][]{
                {"ultron", "Ultron"}, {"jarvis", "Jarvis"}, {"normal", "Normal"}}) {
            Button b = smallButton(preset[1]);
            b.setOnClickListener(v -> {
                setVoicePreset(preset[0]);
                voiceLabel.setText("Voice: " + voicePresetLabel() + "  (neeche se badlo)");
                speak("Theek hai, Sir. Ab meri awaaz aisi sunegi.");
            });
            voiceRow.addView(b);
        }
        box.addView(voiceRow);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    GeminiClient.setFastMode(this, fastBox.isChecked());
                    String key = keyInput.getText().toString().trim();
                    if (key.isEmpty()) {
                        Toast.makeText(this, store.hasApiKey()
                                ? "Settings save ho gayi"
                                : "Key khaali hai", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    store.saveApiKey(key);
                    GeminiClient.warmUp(key);
                    setHudState(HudRingView.State.IDLE);
                    reply("Key save ho gayi, Sir. Ab koi bhi sawaal poochho.");
                })
                .setNegativeButton("Cancel", null);
        if (store.hasApiKey()) {
            builder.setNeutralButton("Remove key", (d, w) -> {
                store.clearApiKey();
                setHudState(HudRingView.State.IDLE);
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
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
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

    // Voice presets. Default Ultron-style: gehri male Hindi awaaz
    // (reference dialogue ki pitch ~91 Hz measure hui thi — exact film
    // awaaz nahi, usi feel ki gehri awaaz; rate tez rakha hai taaki
    // fast communication slow na pade).
    private String voicePreset() {
        return getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .getString("voice_preset", "ultron");
    }

    private String voicePresetLabel() {
        switch (voicePreset()) {
            case "jarvis": return "Jarvis (gehri, tez)";
            case "normal": return "Normal";
            default: return "Ultron-style (sabse gehri)";
        }
    }

    private void setVoicePreset(String preset) {
        getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .edit().putString("voice_preset", preset).apply();
        applyVoicePreset();
    }

    private void applyVoicePreset() {
        if (tts == null) return;
        switch (voicePreset()) {
            case "jarvis":
                tts.setPitch(0.72f);
                tts.setSpeechRate(0.98f);
                break;
            case "normal":
                tts.setPitch(1.0f);
                tts.setSpeechRate(1.0f);
                break;
            default: // ultron
                tts.setPitch(0.60f);
                tts.setSpeechRate(0.92f);
                break;
        }
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                int r = tts.setLanguage(new Locale("hi", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("en", "IN"));
                }
                applyVoicePreset();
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
                // Engine garam karo: pehli awaaz me der na lage (silent).
                try {
                    Bundle silent = new Bundle();
                    silent.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0f);
                    tts.speak(" ", TextToSpeech.QUEUE_FLUSH, silent, "jarvis-warmup");
                } catch (Exception ignored) { }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {
                        if (!listening) setHudState(HudRingView.State.SPEAKING);
                    }
                    @Override public void onDone(String id) { utteranceFinished(); }
                    @Override public void onError(String id) { utteranceFinished(); }
                });
            }
        });
    }

    private void utteranceFinished() {
        runOnUiThread(() -> {
            if (pendingUtterances > 0) pendingUtterances--;
            if (pendingUtterances == 0 && !listening
                    && hudState == HudRingView.State.SPEAKING) {
                setHudState(HudRingView.State.IDLE);
            }
        });
    }

    /** Barge-in: stop any speech immediately (mic tap / new command). */
    private void stopSpeaking() {
        if (tts != null) tts.stop();
        pendingUtterances = 0;
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            String clean = text.replaceAll("[*_#`]", "");
            pendingUtterances = 1;
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null,
                    "jarvis-" + (++utteranceSeq));
        }
    }

    /** Queue one sentence after the current speech (streaming answers). */
    private void speakQueued(String text, boolean first) {
        if (ttsReady && tts != null) {
            String clean = text.replaceAll("[*_#`]", "").trim();
            if (clean.isEmpty()) return;
            if (first) pendingUtterances = 1;
            else pendingUtterances++;
            tts.speak(clean,
                    first ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                    null, "jarvis-" + (++utteranceSeq));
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
        stopSpeaking();
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) {
                listening = true;
                micButton.setText("STOP");
                setHudState(HudRingView.State.LISTENING);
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
            @Override public void onPartialResults(Bundle p) {
                ArrayList<String> list = p.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) {
                    String partial = list.get(0);
                    runOnUiThread(() -> statusView.setText(
                            partial.length() > 40
                                    ? partial.substring(0, 40) + "..." : partial));
                }
            }
            @Override public void onEvent(int t, Bundle p) { }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        // Bolna band hote hi turant process karo (lamba intezaar nahi).
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 0);
        recognizer.startListening(intent);
    }

    private void stopUiListening() {
        listening = false;
        micButton.setText("MIC");
        setHudState(HudRingView.State.IDLE);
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
        stopSpeaking();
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
                        + "torch, alarm, reminder (\"kal subah 7 baje yaad dilana dawai\"), "
                        + "yaadein (\"yaad rakho...\", \"kya yaad hai\"), "
                        + "photo dekhna (\"ye kya hai\", \"gallery se photo\"), "
                        + "time, date, battery, YouTube/Google search, "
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

            // Memory (yaadein) - before reminder, "yaad rakho" is not a reminder
            if (handleMemoryCommand(cmd, s)) return;

            // Vision: camera / gallery photo
            if (has(s, "gallery se photo", "photo chuno", "gallery se chuno",
                    "gallery kholo", "photo select")) {
                openGallery();
                return;
            }
            if (has(s, "photo lo", "photo le lo", "camera kholo", "ye kya hai",
                    "yeh kya hai", "photo kheecho", "photo khicho")) {
                openCamera();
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

            // Reminder (naya system: notification) vs Alarm (purana Clock app)
            if (has(s, "yaad dilana", "yaad dila", "reminder")) {
                setReminder(cmd, s);
                return;
            }
            if (has(s, "alarm")) {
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

    // ---------------- Memory (yaadein) ----------------

    /** @return true if the command was a memory command. */
    private boolean handleMemoryCommand(String cmd, String s) {
        String t = s.trim();

        if (has(s, "saari yaad mita", "saari yaadein mita", "yaadein mita", "sab yaad mita",
                "saari yaadein bhool", "sab bhool jao", "sab kuch bhool jao")) {
            int n = memory.clear();
            reply(n == 0 ? "Koi yaad thi hi nahi, Sir."
                    : "Theek hai Sir, saari " + n + " yaadein mita di.");
            return true;
        }
        if (has(s, "kya yaad hai", "kya kya yaad", "meri yaadein",
                "yaadein batao", "yaad hai kya")) {
            List<String> items = memory.list();
            if (items.isEmpty()) {
                reply("Abhi kuch yaad nahi hai, Sir. Bolo \"yaad rakho\" ke baad jo yaad rakhna hai.");
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("Sir, mujhe ye ").append(items.size()).append(" baatein yaad hain: ");
                for (int i = 0; i < items.size(); i++) {
                    sb.append(i + 1).append(". ").append(items.get(i)).append(". ");
                }
                reply(sb.toString().trim());
            }
            return true;
        }
        String forget = extractAfterPhrase(t, "yaad bhool jao", "bhool jao", "yaad mita do");
        if (forget != null) {
            if (forget.isEmpty()) {
                reply("Kya bhool jaun, Sir? Bolo jaise \"bhool jao exam wali baat\".");
                return true;
            }
            List<String> removed = memory.removeMatching(forget);
            if (removed.isEmpty()) {
                reply("\"" + forget + "\" se milti koi yaad nahi mili, Sir.");
            } else {
                reply("Theek hai Sir, bhool gaya: " + String.join("; ", removed));
            }
            return true;
        }
        String remember = extractAfterPhrase(t, "yaad rakho", "yaad rakhna", "yaad kar lo");
        if (remember != null) {
            if (remember.isEmpty()) {
                reply("Kya yaad rakhun, Sir? \"Yaad rakho\" ke baad baat bolo.");
                return true;
            }
            boolean added = memory.add(remember);
            reply(added ? "Yaad rakh liya, Sir: " + remember
                    : "Ye pehle se yaad hai, Sir: " + remember);
            return true;
        }
        return false;
    }

    /** Text after the first matching phrase, "" if phrase is at the end,
     *  null if no phrase matched. Works on the lowercased command. */
    private String extractAfterPhrase(String t, String... phrases) {
        for (String phrase : phrases) {
            int i = t.indexOf(phrase);
            if (i >= 0) {
                String after = t.substring(i + phrase.length())
                        .replaceAll("^[\\s,:-]+", "").trim();
                if (!after.isEmpty()) return after;
                // "Mera exam kal hai yaad rakho" - baat phrase se pehle hai.
                String before = t.substring(0, i)
                        .replaceAll("[\\s,:-]+$", "")
                        .replaceAll("\\b(ye|yeh|yaad)$", "").trim();
                return before;
            }
        }
        return null;
    }

    // ---------------- Vision (camera / gallery) ----------------

    private boolean geminiKeyMissing() {
        String key = store.getApiKey();
        return key == null || key.isEmpty();
    }

    private void openCamera() {
        if (geminiKeyMissing()) {
            reply("Photo samajhne ke liye Gemini chahiye, Sir. Upar Settings me free Gemini API key dalo.");
            return;
        }
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        pendingCameraUri = null;
        if (Build.VERSION.SDK_INT >= 29) {
            // Full-size photo into Pictures/JARVIS via MediaStore - no
            // storage permission and no FileProvider needed on API 29+.
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME,
                        "jarvis_" + System.currentTimeMillis() + ".jpg");
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/JARVIS");
                pendingCameraUri = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            } catch (Exception ignored) {
                pendingCameraUri = null;
            }
        }
        if (pendingCameraUri != null) {
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        // API 26-28 (or insert failed): camera returns a small thumbnail.
        try {
            startActivityForResult(intent, REQ_CAMERA);
            reply("Camera khol raha hoon, Sir. Photo kheecho, main dekh kar bataunga.");
        } catch (Exception e) {
            reply("Camera app nahi khula, Sir.");
        }
    }

    private void openGallery() {
        if (geminiKeyMissing()) {
            reply("Photo samajhne ke liye Gemini chahiye, Sir. Upar Settings me free Gemini API key dalo.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent, "Photo chuno"), REQ_GALLERY);
        } catch (Exception e) {
            reply("Gallery nahi khuli, Sir.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAMERA && requestCode != REQ_GALLERY) return;
        if (resultCode != RESULT_OK) {
            if (pendingCameraUri != null) {
                try { getContentResolver().delete(pendingCameraUri, null, null); }
                catch (Exception ignored) { }
                pendingCameraUri = null;
            }
            reply("Photo nahi mili, Sir. Jab chaho dobara bolo \"ye kya hai\".");
            return;
        }
        Bitmap bitmap = null;
        try {
            if (requestCode == REQ_CAMERA && pendingCameraUri != null) {
                bitmap = decodeSampled(pendingCameraUri);
            } else if (requestCode == REQ_GALLERY && data != null && data.getData() != null) {
                bitmap = decodeSampled(data.getData());
            } else if (data != null && data.getExtras() != null) {
                Object thumb = data.getExtras().get("data");
                if (thumb instanceof Bitmap) bitmap = (Bitmap) thumb;
            }
        } catch (Exception ignored) { }
        pendingCameraUri = null;
        if (bitmap == null) {
            reply("Photo padh nahi paya, Sir. Dobara try karo.");
            return;
        }
        askGeminiVision(bitmap);
    }

    /** Decode an image Uri downsampled so the long side is at most ~1024px. */
    private Bitmap decodeSampled(Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        int w = bounds.outWidth, h = bounds.outHeight;
        while (w / (sample * 2) >= 1024 || h / (sample * 2) >= 1024) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }

    private void askGeminiVision(Bitmap bitmap) {
        String key = store.getApiKey();
        if (key == null || key.isEmpty()) {
            reply("Photo samajhne ke liye Gemini chahiye, Sir. Settings me free Gemini API key dalo.");
            return;
        }
        setHudState(HudRingView.State.THINKING);
        addLog("JARVIS", "Photo dekh raha hoon, Sir...");
        new Thread(() -> {
            try {
                Bitmap scaled = scaleToMax(bitmap, 1024);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos);
                String base64 = android.util.Base64.encodeToString(
                        baos.toByteArray(), android.util.Base64.NO_WRAP);
                String prompt = "Is photo me kya hai? Hinglish me short aur saaf batao. "
                        + "Agar photo me text likha hai to wo bhi padh kar batao.";
                GeminiClient.askVision(this, key, base64, "image/jpeg", prompt,
                        new GeminiClient.Callback() {
                            @Override public void onResult(String text) {
                                runOnUiThread(() -> reply(text));
                            }
                            @Override public void onError(String message) {
                                runOnUiThread(() -> {
                                    setHudState(HudRingView.State.IDLE);
                                    reply("Photo samajh nahi aayi, Sir. " + message);
                                });
                            }
                        });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("Photo taiyaar nahi ho payi, Sir. Dobara try karo.");
                });
            }
        }).start();
    }

    private Bitmap scaleToMax(Bitmap bitmap, int maxSide) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int longest = Math.max(w, h);
        if (longest <= maxSide) return bitmap;
        float scale = (float) maxSide / longest;
        return Bitmap.createScaledBitmap(bitmap,
                Math.max(1, Math.round(w * scale)),
                Math.max(1, Math.round(h * scale)), true);
    }

    // ---------------- Reminder (notification wala) ----------------

    private void setReminder(String cmd, String s) {
        String t = s.trim();
        Calendar when = Calendar.getInstance();
        boolean relative = false;

        Matcher rel = Pattern.compile(
                "(\\d+)\\s*(minute|min|ghante|ghanta|ghanton|hour|hours|hr)\\s*baad")
                .matcher(t);
        if (rel.find()) {
            int amount = Integer.parseInt(rel.group(1));
            String unit = rel.group(2);
            if (unit.startsWith("ghant") || unit.startsWith("hour") || unit.equals("hr")) {
                when.add(Calendar.HOUR_OF_DAY, amount);
            } else {
                when.add(Calendar.MINUTE, amount);
            }
            relative = true;
        } else if (t.contains("aadha ghanta") || t.contains("aadhe ghante")) {
            when.add(Calendar.MINUTE, 30);
            relative = true;
        } else if (has(t, "ek ghante baad", "ek ghanta baad")) {
            when.add(Calendar.HOUR_OF_DAY, 1);
            relative = true;
        }

        boolean movedToTomorrow = false;
        if (!relative) {
            Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(baje|am|pm)?")
                    .matcher(t);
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
                reply("Kab yaad dilau, Sir? Bolo jaise \"kal subah 7 baje yaad dilana dawai leni hai\" "
                        + "ya \"30 minute baad yaad dilana\".");
                return;
            }
            if (has(t, "shaam", "sham", "dopahar", "pm") && hour < 12) hour += 12;
            if (t.contains("raat")) {
                if (hour == 12) hour = 0;
                else if (hour < 12) hour += 12;
            }
            if (has(t, "subah", "am") && hour == 12) hour = 0;
            when.set(Calendar.HOUR_OF_DAY, hour);
            when.set(Calendar.MINUTE, minute);
            when.set(Calendar.SECOND, 0);
            when.set(Calendar.MILLISECOND, 0);
            if (t.contains("kal")) {
                when.add(Calendar.DAY_OF_YEAR, 1);
            } else if (when.getTimeInMillis() <= System.currentTimeMillis()) {
                when.add(Calendar.DAY_OF_YEAR, 1);
                movedToTomorrow = true;
            }
        }

        String task = extractReminderTask(t);
        boolean exact = scheduleReminder(when.getTimeInMillis(), task);

        String whenText = new SimpleDateFormat("EEE d MMM, h:mm a", Locale.ENGLISH)
                .format(when.getTime());
        reply("Reminder set kar diya, Sir: \"" + task + "\" - " + whenText + " par."
                + (movedToTomorrow ? " Aaj ka time nikal gaya tha, isliye kal ka lagaya hai." : "")
                + (exact ? "" : " Exact alarm ki permission nahi hai, isliye reminder thoda late aa sakta hai.")
                + (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                        ? " Notification ki permission bhi do, Sir, warna reminder dikhega nahi." : ""));
    }

    /** Command se time/keyword hata kar bacha hua kaam. */
    private String extractReminderTask(String t) {
        String task = t;
        task = task.replaceAll("\\b(kal|aaj|subah|shaam|sham|raat|dopahar|please|jarvis)\\b", " ");
        task = task.replaceAll("\\d+\\s*(minute|min|ghante|ghanta|ghanton|hour|hours|hr)\\s*baad", " ");
        task = task.replaceAll("\\b(aadha ghanta baad|aadhe ghante baad|aadha ghanta|aadhe ghante|ek ghante baad|ek ghanta baad)\\b", " ");
        task = task.replaceAll("\\d{1,2}([:.]\\d{2})?\\s*(baje|am|pm)?", " ");
        task = task.replaceAll("\\b(yaad dilana|yaad dila do|yaad dila|reminder lagao|"
                + "reminder set karo|reminder set|reminder)\\b", " ");
        task = task.replaceAll("\\s+", " ").trim();
        if (task.isEmpty()) return "Reminder";
        return Character.toUpperCase(task.charAt(0)) + task.substring(1);
    }

    /** @return true if scheduled as an exact alarm. */
    private boolean scheduleReminder(long triggerAtMillis, String task) {
        ReminderReceiver.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERMS);
        }
        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra(ReminderReceiver.EXTRA_TEXT, task);
        int requestCode = (int) (triggerAtMillis & 0x7fffffff);
        PendingIntent pending = PendingIntent.getBroadcast(this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return false;
        boolean exactAllowed = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exactAllowed) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending);
                return true;
            } else {
                // Exact alarm permission nahi hai: inexact fallback,
                // reminder thoda late aa sakta hai.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending);
        }
        return false;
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
        final String memCtx = memory.contextForPrompt();
        final String cacheKey = question.trim().toLowerCase(Locale.ROOT)
                + "|" + memCtx.hashCode();
        String cached = answerCache.get(cacheKey);
        if (cached != null) {
            addLog("JARVIS", cached + "  [cache, turant]");
            speak(cached);
            return;
        }
        setHudState(HudRingView.State.THINKING);
        final long startMs = System.currentTimeMillis();
        final long[] firstMs = {0};
        final boolean[] firstSentence = {true};
        GeminiClient.askStreaming(this, key, question, memCtx,
                new GeminiClient.StreamCallback() {
                    @Override public void onSentence(String sentence) {
                        if (firstMs[0] == 0) {
                            firstMs[0] = System.currentTimeMillis() - startMs;
                        }
                        runOnUiThread(() -> {
                            if (firstSentence[0]) {
                                addLog("JARVIS", sentence);
                            } else {
                                appendToLastLog(sentence);
                            }
                            speakQueued(sentence, firstSentence[0]);
                            firstSentence[0] = false;
                            if (!ttsReady) setHudState(HudRingView.State.SPEAKING);
                        });
                    }
                    @Override public void onDone(String fullText) {
                        runOnUiThread(() -> {
                            if (fullText != null && !fullText.trim().isEmpty()) {
                                if (answerCache.size() >= 20) {
                                    answerCache.remove(
                                            answerCache.keySet().iterator().next());
                                }
                                answerCache.put(cacheKey, fullText.trim());
                            }
                            double secs = (firstMs[0] > 0 ? firstMs[0]
                                    : System.currentTimeMillis() - startMs) / 1000.0;
                            String latency = String.format(Locale.ROOT,
                                    "  [pehla jawab %.1fs]", secs);
                            if (firstSentence[0] && fullText != null
                                    && !fullText.trim().isEmpty()) {
                                addLog("JARVIS", fullText.trim() + latency);
                                speak(fullText.trim());
                            } else {
                                appendToLastLog(latency);
                                if (!ttsReady || pendingUtterances == 0) {
                                    setHudState(HudRingView.State.IDLE);
                                }
                            }
                            // Warna Speaking state utterance listener band karega.
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            setHudState(HudRingView.State.IDLE);
                            reply("Jawab nahi aaya, Sir. " + message);
                        });
                    }
                });
    }

    /** Streaming jawab ke agle sentence ko last JARVIS log entry me jodo. */
    private void appendToLastLog(String sentence) {
        String old = logView.getText().toString();
        logView.setText(old + " " + sentence);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }
}
