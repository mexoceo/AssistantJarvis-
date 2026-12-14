package com.mexo.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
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
import android.app.ActivityManager;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.media.MediaPlayer;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaMetadataRetriever;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.graphics.PixelFormat;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.telecom.TelecomManager;
import android.util.DisplayMetrics;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import android.view.KeyEvent;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.app.NotificationManager;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.Settings;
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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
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

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1001;
    private static final int REQ_MIC = 1002;
    private static final int REQ_CAMERA = 2001;
    private static final int REQ_GALLERY = 2002;
    private static final int REQ_FILE = 2003;
    private static final int REQ_PROJECTION = 2004;

    private TextView logView;
    private TextView statusView;
    private ScrollView scroll;
    private EditText input;
    private Button micButton;
    private Button roundMicButton;
    // v8.10: mic toggle/mute + saaf chat screen + fast latency
    private boolean micMuted = true;
    private long listenStartedAt = 0;
    private final java.util.List<View> consoleViews = new ArrayList<>();
    private Button liveButton;
    private Button systemButton;
    private V6Store v6Store;
    private String pendingScreenAction = null; // look / screenshot
    private String pendingScreenFolder = null;
    private HudRingView hudRing;
    private FemaleAvatarView femaleAvatar;
    private MaleAvatarView maleAvatar;
    private Head3DView male3d;
    private Runnable pendingVoiceConfirm;
    private String pendingConfirmWhat;
    private boolean bypassConfirmOnce;
    private String lastAutomationPackage;
    private Button newLookButton, classicLookButton;
    private TextView titleView;
    private TextView subtitleView;
    private TextView taglineView;
    private Button characterButton;
    private LinearLayout terminateRow;
    private LinearLayout lookToggleRow;
    private MemoryStore maleMemory;
    private MemoryStore femaleMemory;
    private TextView clockView;
    private TextView dateView;
    private TextView stateChip;
    private TextView systemsView;
    private TextView statusPanelView;
    private TextView tasksView;
    private TextView memoryPanelView;
    private TextView briefingView;
    private TextView footerView;
    private boolean showRoutines = false;
    private CommandCenterStore center;
    private LiveVoiceClient liveVoice;
    private RemoteDashboard remoteDashboard;
    private MediaPlayer higgsPlayer;
    private String lastAnswer = "";
    private String lastUserText = "";
    private String pendingFileQuestion = null;
    private boolean continuousListening = false;
    // v4.3: conversation mode — MIC ek baar dabao, phir bolna-sunna
    // apne aap chalta rahega. Bolte time user bole to barge-in.
    private boolean conversationMode = false;
    private volatile boolean bargeInRunning = false;
    private AudioRecord bargeInRecorder = null;
    private boolean micOnDevice = false;
    private boolean micTriedOnDevice = false;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClockAndSystems();
            uiHandler.postDelayed(this, 1000);
        }
    };

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private SpeechRecognizer recognizer;
    // v8.11 Asal Kaan: mic recording + Gemini transcription.
    private final MicRecorder earRecorder = new MicRecorder();
    private boolean listening = false;
    // v4.3 in-app fast mic state
    private boolean pendingMicStart = false;
    private boolean pendingLiveStart = false;
    private boolean micTestMode = false;
    private boolean micRetryUsed = false;
    private boolean heardSpeech = false;
    private int micLangIndex = 0;
    private java.util.List<String> micLangChain = new ArrayList<>();
    private AudioFocusRequest micFocusRequest = null;
    private String lastPartial = "";
    private SecureStore store;
    private MemoryStore memory;
    private String pendingCommand = null;
    private Uri pendingCameraUri = null;
    private int pendingUtterances = 0;
    // v8.10: stale TTS callback guard + khaali-result loop rokna.
    private final MicSupport.UtteranceTracker utterances =
            new MicSupport.UtteranceTracker();
    private int emptyStreak = 0;
    private boolean uiForeground = false;
    private volatile HudRingView.State hudState = HudRingView.State.IDLE;
    private int utteranceSeq = 0;
    private boolean maleVoiceFound = false;
    private String maleVoiceName = "";
    private boolean executingCustomCommand = false;
    // v4.1 offline-first: current jawab ka tag, chat log me dikhta hai.
    private String routeTag = "[OFFLINE]";
    private boolean liveEverReady = false;
    private String lastLiveLocalCmd = "";
    private long lastLiveLocalAt = 0;
    // Dohraaye sawaal ka chhota cache (sawaal+memory context = key).
    private final Map<String, String> answerCache = new LinkedHashMap<>();

    private static final int BG = Color.parseColor("#060405");
    private static final int CARD = Color.parseColor("#0E0A0B");
    private static final int ACCENT = Color.parseColor("#FF2638");
    private static final int TEXT = Color.parseColor("#D6D9DE");
    private static final int MUTED = Color.parseColor("#7B7F88");
    private static final int BORDER = Color.parseColor("#531920");
    private static final int PANEL2 = Color.parseColor("#130D0F");

    @Override
    protected void onResume() {
        super.onResume();
        uiForeground = true;
        // v8.10 ASAL WAJAH: SYSTEM ON service aur app dono ek saath
        // SpeechRecognizer chala rahe the — mic takraata tha, awaaz
        // pakdi nahi jaati thi aur error bol-bol kar loop banta tha.
        // App saamne ho to wake service ka mic band rakho.
        SystemService.uiActive = true;
        SystemService.pauseWakeListening();
    }

    @Override
    protected void onPause() {
        uiForeground = false;
        SystemService.uiActive = false;
        // App peeche gaya: SYSTEM ON ho to wake sunna wapas shuru.
        SystemService.resumeWakeListening(this);
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SecureStore(this);
        maleMemory = new MemoryStore(this);
        femaleMemory = new MemoryStore(this, "jarvis_memory_female");
        memory = isFemaleCharacter() ? femaleMemory : maleMemory;
        center = new CommandCenterStore(this);
        v6Store = new V6Store(this);
        ReminderReceiver.ensureChannel(this);
        buildUi();
        initTts();
        if (store.hasApiKey()) GeminiClient.warmUp(store.getApiKey());
        requestNeededPermissions();
        addLog(characterDisplayName(), DualCharacter.greeting(character(), femaleName()) + " Mic dabao, bolo, jawab milega. Dobara dabao to mute. "
                + (store.hasApiKey()
                ? "Gemini connected hai."
                : "Sawaal-jawab ke liye Settings me free Gemini API key dalo."));
        setHudState(HudRingView.State.IDLE);
        if (!store.hasApiKey()) {
            uiHandler.postDelayed(this::showFirstRunSetup, 900);
        }
        uiHandler.post(clockTick);
        scheduleAllRoutines();
        restoreRemoteDashboard();
        if (prefs().getBoolean("briefing_on_open", false)) {
            uiHandler.postDelayed(() -> showBriefing(false), 1200);
        }
        handleRoutineIntent(getIntent());
        handleV6Intent(getIntent());
        scheduleAllPosts();
    }

    // ---------------- UI ----------------

    private SharedPreferences prefs() {
        return getSharedPreferences("jarvis_prefs", MODE_PRIVATE);
    }

    private int accentColor() {
        switch (prefs().getString("hud_accent", "crimson")) {
            case "blue": return Color.parseColor("#38BDF8");
            case "green": return Color.parseColor("#3FE08F");
            case "amber": return Color.parseColor("#FFB347");
            case "violet": return Color.parseColor("#A78BFA");
            default: return ACCENT;
        }
    }

    private GradientDrawable panelBg() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(4));
        bg.setStroke(dp(1), BORDER);
        return bg;
    }

    private TextView panelTitle(String left, String right) {
        TextView t = new TextView(this);
        t.setText(right == null || right.isEmpty() ? left : left + "    " + right);
        t.setTextColor(MUTED);
        t.setTextSize(11);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setLetterSpacing(0.18f);
        t.setPadding(dp(12), dp(10), dp(12), dp(2));
        return t;
    }

    private LinearLayout panel(String title, String right) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(panelBg());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        box.setLayoutParams(lp);
        box.addView(panelTitle(title, right));
        return box;
    }

    private TextView panelBody(int size) {
        TextView t = new TextView(this);
        t.setTextColor(TEXT);
        t.setTextSize(size);
        t.setTypeface(Typeface.MONOSPACE);
        t.setLineSpacing(0, 1.3f);
        t.setPadding(dp(12), dp(4), dp(12), dp(12));
        return t;
    }

    private Button hudButton(String label, boolean filled) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setLetterSpacing(0.08f);
        b.setTextColor(filled ? Color.WHITE : accentColor());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(filled ? accentColor() : PANEL2);
        bg.setCornerRadius(dp(4));
        bg.setStroke(dp(1), filled ? accentColor() : BORDER);
        b.setBackground(bg);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setMinHeight(dp(44));
        return b;
    }

    private void buildUi() {
        ScrollView outer = new ScrollView(this);
        outer.setBackgroundColor(BG);
        outer.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(12), dp(42), dp(12), dp(14)); // status bar se takraye nahi
        outer.addView(root);

        // Header: arc mark, name, version, setup/controls, state chip, clock.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView arc = new TextView(this);
        arc.setText("◉");
        arc.setTextColor(accentColor());
        arc.setTextSize(30);
        header.addView(arc);
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(8), 0, 0, 0);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(this);
        titleView = title;
        title.setText("JARVIS");
        title.setTextColor(Color.parseColor("#F2F2F4"));
        title.setTextSize(26);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setLetterSpacing(0.28f);
        titleBox.addView(title);
        TextView subtitle = new TextView(this);
        subtitleView = subtitle;
        subtitle.setText("v8.12 \u00b7 JARVIS + ZENO \u00b7 Created by Mexo");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(10);
        subtitle.setTypeface(Typeface.MONOSPACE);
        subtitle.setLetterSpacing(0.16f);
        titleBox.addView(subtitle);
        header.addView(titleBox);
        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.END);
        clockView = new TextView(this);
        clockView.setTextColor(Color.parseColor("#F2F2F4"));
        clockView.setTextSize(20);
        clockView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        clockBox.addView(clockView);
        dateView = new TextView(this);
        dateView.setTextColor(MUTED);
        dateView.setTextSize(10);
        dateView.setTypeface(Typeface.MONOSPACE);
        clockBox.addView(dateView);
        header.addView(clockBox);
        root.addView(header);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(0, dp(10), 0, 0);
        Button setup = hudButton("⚙ SETUP", false);
        setup.setOnClickListener(v -> showSettings());
        topRow.addView(setup);
        Button apiKeyBtn = hudButton("🔑 API KEY", false);
        apiKeyBtn.setOnClickListener(v -> showApiKeySettings());
        LinearLayout.LayoutParams apiLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        apiLp.leftMargin = dp(8);
        apiKeyBtn.setLayoutParams(apiLp);
        topRow.addView(apiKeyBtn);
        Button controls = hudButton("CONTROLS", false);
        controls.setOnClickListener(v -> showControls());
        LinearLayout.LayoutParams controlsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        controlsLp.leftMargin = dp(8);
        controls.setLayoutParams(controlsLp);
        topRow.addView(controls);
        stateChip = new TextView(this);
        stateChip.setText("● READY");
        stateChip.setTextColor(accentColor());
        stateChip.setTextSize(10);
        stateChip.setSingleLine(true);
        stateChip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        stateChip.setGravity(Gravity.CENTER);
        stateChip.setBackground(panelBg());
        stateChip.setPadding(dp(6), dp(10), dp(6), dp(10));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        chipLp.leftMargin = dp(8);
        stateChip.setLayoutParams(chipLp);
        topRow.addView(stateChip);
        root.addView(topRow);

        statusView = new TextView(this);
        statusView.setText("Ready");
        statusView.setTextColor(MUTED);
        statusView.setTextSize(12);
        statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, dp(6), 0, 0);
        root.addView(statusView);

        // Centre HUD: male reactor/face ya female avatar (v7 dual).
        android.widget.FrameLayout hudBox = new android.widget.FrameLayout(this);
        LinearLayout.LayoutParams hudBoxLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(340));
        hudBoxLp.topMargin = dp(8);
        hudBox.setLayoutParams(hudBoxLp);
        hudRing = new HudRingView(this);
        hudRing.setFaceMode(prefs().getBoolean("hud_face", true));
        hudRing.setAccentColor(accentColor());
        hudRing.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        femaleAvatar = new FemaleAvatarView(this);
        femaleAvatar.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        maleAvatar = new MaleAvatarView(this);
        maleAvatar.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        hudRing.setOnClickListener(v -> {
            boolean face = !hudRing.isFaceMode();
            hudRing.setFaceMode(face);
            prefs().edit().putBoolean("hud_face", face).apply();
            Toast.makeText(this, face ? "Avatar face" : "Reactor core",
                    Toast.LENGTH_SHORT).show();
        });
        male3d = new Head3DView(this, false);
        male3d.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        hudBox.addView(hudRing);
        hudBox.addView(femaleAvatar);
        hudBox.addView(maleAvatar);
        hudBox.addView(male3d);
        root.addView(hudBox);
        characterButton = hudButton("", true);
        LinearLayout.LayoutParams charLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        charLp.topMargin = dp(8);
        characterButton.setLayoutParams(charLp);
        characterButton.setOnClickListener(v -> switchCharacter(
                isFemaleCharacter() ? DualCharacter.MALE : DualCharacter.FEMALE, true));
        root.addView(characterButton);
        // Reel jaisa: upar new/classic toggle, neeche TERMINATE + gol mic
        lookToggleRow = new LinearLayout(this);
        lookToggleRow.setOrientation(LinearLayout.HORIZONTAL);
        lookToggleRow.setGravity(Gravity.CENTER);
        lookToggleRow.setPadding(0, dp(8), 0, 0);
        Button newLook = hudButton("\u25cf new", false);
        newLookButton = newLook;
        newLook.setOnClickListener(v -> {
            prefs().edit().putString("character_look", "new").apply();
            applyCharacterUi();
        });
        lookToggleRow.addView(newLook);
        Button classicLook = hudButton("\u25cb classic", false);
        classicLookButton = classicLook;
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        clLp.leftMargin = dp(8);
        classicLook.setLayoutParams(clLp);
        classicLook.setOnClickListener(v -> {
            prefs().edit().putString("character_look", "classic").apply();
            applyCharacterUi();
        });
        lookToggleRow.addView(classicLook);
        Button gear = hudButton("\u2699", false);
        LinearLayout.LayoutParams gearLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        gearLp.leftMargin = dp(8);
        gear.setLayoutParams(gearLp);
        gear.setOnClickListener(v -> showSettings());
        lookToggleRow.addView(gear);
        root.addView(lookToggleRow);
        terminateRow = new LinearLayout(this);
        terminateRow.setOrientation(LinearLayout.HORIZONTAL);
        terminateRow.setGravity(Gravity.CENTER_VERTICAL);
        terminateRow.setPadding(0, dp(10), 0, 0);
        Button terminate = new Button(this);
        terminate.setText("TERMINATE");
        terminate.setTextSize(17);
        terminate.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        terminate.setLetterSpacing(0.22f);
        terminate.setTextColor(Color.parseColor("#FF8FA3"));
        GradientDrawable termBg = new GradientDrawable();
        termBg.setColor(Color.parseColor("#1A0508"));
        termBg.setCornerRadius(dp(6));
        termBg.setStroke(dp(2), Color.parseColor("#FF2638"));
        terminate.setBackground(termBg);
        terminate.setMinHeight(dp(52));
        terminate.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        terminate.setOnClickListener(v -> {
            interruptAll();
            addLog(characterDisplayName(), isFemaleCharacter()
                    ? "Theek hai Mexo, baat-cheet band kar di. Jab bulaoge, main aa jaungi."
                    : "Theek hai Sir, baat-cheet band kar di. Jab bulaoge, main hazir hu.");
        });
        terminateRow.addView(terminate);
        Button roundMic = new Button(this);
        roundMicButton = roundMic;
        roundMic.setText("\uD83C\uDFA4");
        roundMic.setTextSize(20);
        GradientDrawable micBg = new GradientDrawable();
        micBg.setShape(GradientDrawable.OVAL);
        micBg.setColor(Color.parseColor("#06222E"));
        micBg.setStroke(dp(2), Color.parseColor("#40E0FF"));
        roundMic.setBackground(micBg);
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        micLp.leftMargin = dp(12);
        roundMic.setLayoutParams(micLp);
        roundMic.setOnClickListener(v -> toggleListening());
        terminateRow.addView(roundMic);
        root.addView(terminateRow);

        TextView tagline = new TextView(this);
        taglineView = tagline;
        tagline.setText("\u201CThere are no strings on me.\u201D");
        tagline.setTextColor(MUTED);
        tagline.setTextSize(12);
        tagline.setTypeface(Typeface.MONOSPACE, Typeface.ITALIC);
        tagline.setGravity(Gravity.CENTER);
        tagline.setPadding(0, dp(4), 0, 0);
        root.addView(tagline);

        applyCharacterUi();
        systemButton = hudButton(systemOn() ? "■ SYSTEM OFF KARO" : (isFemaleCharacter() ? "● SYSTEM ON — HEY ZENO" : "● SYSTEM ON — HEY ULTRON"), true);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sysLp.topMargin = dp(10);
        systemButton.setLayoutParams(sysLp);
        systemButton.setOnClickListener(v -> toggleSystem());
        root.addView(systemButton);

        LinearLayout voiceRow = new LinearLayout(this);
        voiceRow.setOrientation(LinearLayout.HORIZONTAL);
        voiceRow.setPadding(0, dp(10), 0, 0);
        micButton = hudButton(V89Engine.micLabel(V89Engine.MicState.MUTED), true);
        micButton.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        micButton.setSingleLine(true);
        micButton.setTextSize(13);
        micButton.setOnClickListener(v -> toggleListening());
        voiceRow.addView(micButton);
        liveButton = hudButton("LIVE VOICE", false);
        LinearLayout.LayoutParams liveLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        liveLp.leftMargin = dp(8);
        liveButton.setLayoutParams(liveLp);
        liveButton.setOnClickListener(v -> toggleLiveVoice());
        voiceRow.addView(liveButton);
        Button interrupt = hudButton("■ INTERRUPT", false);
        LinearLayout.LayoutParams intLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        intLp.leftMargin = dp(8);
        interrupt.setLayoutParams(intLp);
        interrupt.setOnClickListener(v -> interruptAll());
        voiceRow.addView(interrupt);
        root.addView(voiceRow);

        // Quick actions.
        HorizontalScrollView quickScroll = new HorizontalScrollView(this);
        quickScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(0, dp(10), 0, 0);
        String[][] actions = {
                {"Briefing", "briefing batao"},
                {"Research", "research karo "},
                {"Camera", "camera se dekho"},
                {"Gallery", "gallery se photo dekho"},
                {"File", "__file__"},
                {"Memory", "meri yaadein batao"},
                {"Routines", "routines batao"},
                {"YouTube", "YouTube pe Tum Hi Ho chalao"},
                {"Message", "__message__"},
                {"Email", "__email__"},
                {"Clipboard", "clipboard summarize karo"},
                {"Screenshot", "screenshot lo"},
                {"Screen Dekho", "screen dekho kya kami hai"},
                {"Improve", "improvement list batao"},
                {"Schedule", "schedule list batao"},
        };
        for (String[] action : actions) {
            Button b = hudButton(action[0], false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                if ("__file__".equals(action[1])) pickFile(null);
                else if ("__message__".equals(action[1])) {
                    input.setText("Rahul ko WhatsApp message bhejo ");
                    input.requestFocus();
                    input.setSelection(input.getText().length());
                } else if ("__email__".equals(action[1])) {
                    input.setText("Email bhejo ");
                    input.requestFocus();
                    input.setSelection(input.getText().length());
                } else if (action[1].endsWith(" ")) {
                    input.setText(action[1]);
                    input.requestFocus();
                    input.setSelection(input.getText().length());
                } else {
                    handleCommand(action[1]);
                }
            });
            quick.addView(b);
        }
        quickScroll.addView(quick);
        consoleViews.add(quickScroll);
        root.addView(quickScroll);

        // SYSTEMS gauges.
        LinearLayout systems = panel("SYSTEM TELEMETRY", "LIVE");
        systemsView = panelBody(13);
        systems.addView(systemsView);
        consoleViews.add(systems);
        root.addView(systems);

        // STATUS rows.
        LinearLayout status = panel("STATUS", "");
        statusPanelView = panelBody(13);
        status.addView(statusPanelView);
        consoleViews.add(status);
        root.addView(status);

        // MEMORY / SKILLS panel (PC left panel jaisa, phone par stack).
        LinearLayout memPanel = panel("MEMORY / SKILLS", "PC");
        memoryPanelView = panelBody(13);
        memPanel.addView(memoryPanelView);
        LinearLayout memBtns = new LinearLayout(this);
        memBtns.setOrientation(LinearLayout.HORIZONTAL);
        memBtns.setPadding(dp(12), 0, dp(12), dp(12));
        Button memBtn = hudButton("🧠 MEMORY", false);
        memBtn.setOnClickListener(v -> handleCommand("meri yaadein batao"));
        memBtns.addView(memBtn);
        Button skillsBtn = hudButton("SKILLS", false);
        LinearLayout.LayoutParams skLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        skLp.leftMargin = dp(8);
        skillsBtn.setLayoutParams(skLp);
        skillsBtn.setOnClickListener(v -> handleCommand("actions batao"));
        memBtns.addView(skillsBtn);
        Button apiBtn2 = hudButton("🔑 API KEY SETTINGS", false);
        LinearLayout.LayoutParams akLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        akLp.leftMargin = dp(8);
        apiBtn2.setLayoutParams(akLp);
        apiBtn2.setOnClickListener(v -> showApiKeySettings());
        memBtns.addView(apiBtn2);
        memPanel.addView(memBtns);
        consoleViews.add(memPanel);
        root.addView(memPanel);

        // TASKS / ROUTINES.
        LinearLayout tasks = panel("TASKS / ROUTINES", "");
        LinearLayout taskTabs = new LinearLayout(this);
        taskTabs.setOrientation(LinearLayout.HORIZONTAL);
        taskTabs.setPadding(dp(12), dp(4), dp(12), 0);
        Button tasksTab = hudButton("TASKS", false);
        tasksTab.setOnClickListener(v -> { showRoutines = false; refreshTasksPanel(); });
        taskTabs.addView(tasksTab);
        Button routinesTab = hudButton("ROUTINES", false);
        LinearLayout.LayoutParams rtLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rtLp.leftMargin = dp(8);
        routinesTab.setLayoutParams(rtLp);
        routinesTab.setOnClickListener(v -> { showRoutines = true; refreshTasksPanel(); });
        taskTabs.addView(routinesTab);
        tasks.addView(taskTabs);
        tasksView = panelBody(13);
        tasks.addView(tasksView);
        consoleViews.add(tasks);
        root.addView(tasks);

        // BRIEFING dynamic content.
        LinearLayout briefing = panel("BRIEFING", "CONTENT");
        briefingView = panelBody(14);
        String savedBriefing = center == null ? "" : center.briefing();
        briefingView.setText(savedBriefing.isEmpty()
                ? "Briefing, research, file aur search ke jawab yahan dikhenge. "
                + "Bolo: \"briefing batao\" ya \"research karo dark web\"."
                : savedBriefing);
        briefing.addView(briefingView);
        consoleViews.add(briefing);
        root.addView(briefing);

        // COMMUNICATIONS log.
        LinearLayout comms = panel("CHAT — VOICE SE BAAT KARO", "CHAT");
        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(240)));
        logView = new TextView(this);
        logView.setTextColor(TEXT);
        logView.setTextSize(15);
        logView.setPadding(dp(12), dp(6), dp(12), dp(12));
        logView.setLineSpacing(0, 1.3f);
        scroll.addView(logView);
        comms.addView(scroll);
        root.addView(comms);

        // COMMAND input deck.
        LinearLayout command = panel("LIKHO YA MIC DABAO", "INPUT");
        TextView dropHint = panelBody(12);
        dropHint.setTextColor(MUTED);
        dropHint.setText("FILE UPLOAD · Created by Mexo. File attach karke summarize/pooch sakte ho. "
                + "Text, code, CSV, JSON, photo chalegi.");
        command.addView(dropHint);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(12), dp(12));
        Button attach = hudButton("＋ FILE", false);
        attach.setOnClickListener(v -> pickFile(null));
        row.addView(attach);
        input = new EditText(this);
        input.setHint("› Type a command or question…");
        input.setHintTextColor(MUTED);
        input.setTextColor(TEXT);
        input.setSingleLine(true);
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(PANEL2);
        inBg.setCornerRadius(dp(4));
        inBg.setStroke(dp(1), BORDER);
        input.setBackground(inBg);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.leftMargin = dp(8);
        input.setLayoutParams(inputLp);
        row.addView(input);
        Button send = hudButton("SEND", true);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sendLp.leftMargin = dp(8);
        send.setLayoutParams(sendLp);
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                input.setText("");
                if (liveVoice != null && liveVoice.isRunning()) {
                    addLog("You", text);
                    liveVoice.sendText(text);
                } else {
                    handleCommand(text);
                }
            }
        });
        row.addView(send);
        command.addView(row);
        root.addView(command);

        footerView = new TextView(this);
        footerView.setTextColor(MUTED);
        footerView.setTextSize(11);
        footerView.setTypeface(Typeface.MONOSPACE);
        footerView.setGravity(Gravity.CENTER);
        footerView.setPadding(0, dp(12), 0, 0);
        root.addView(footerView);

        applyCleanScreen();
        refreshMicUi();
        setContentView(outer);
        updateClockAndSystems();
        refreshTasksPanel();
    }

    private Button smallButton(String label) {
        return hudButton(label, false);
    }

    private void showControls() {
        String[] items = {
                consoleVisible() ? "Console panels chhupao (saaf chat screen)"
                        : "Console panels dikhao",
                "Kami Note dekho (improvements.txt)",
                "Reactor / Avatar face badlo",
                "Briefing abhi batao",
                "Continuous listening (app khula ho tab)",
                "Push-to-talk: MIC dabao aur bolo",
                "Remote dashboard status",
                "Memory dekho",
                "Plugins / shortcuts dekho",
        };
        new AlertDialog.Builder(this)
                .setTitle("Controls")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            prefs().edit().putBoolean("clean_screen",
                                    consoleVisible()).apply();
                            applyCleanScreen();
                            break;
                        case 1: showKamiNote(); break;
                        case 2:
                            boolean face = !hudRing.isFaceMode();
                            hudRing.setFaceMode(face);
                            prefs().edit().putBoolean("hud_face", face).apply();
                            break;
                        case 3: showBriefing(true); break;
                        case 4: toggleContinuousListening(); break;
                        case 5: toggleListening(); break;
                        case 6: reply(remoteStatusText()); break;
                        case 7: handleCommand("meri yaadein batao"); break;
                        case 8: handleCommand("shortcuts batao"); break;
                        default: break;
                    }
                })
                .setNegativeButton("Band karo", null)
                .show();
    }

    // ---------- v8.10: saaf screen, mic toggle, noise, kami note ----------
    private boolean consoleVisible() {
        return !prefs().getBoolean("clean_screen",
                V89Engine.cleanScreenDefault());
    }

    private void applyCleanScreen() {
        int vis = consoleVisible() ? View.VISIBLE : View.GONE;
        for (View v : consoleViews) v.setVisibility(vis);
    }

    /** v8.12: API se sunna default OFF — limit bachti hai. ON ho to bhi
     *  pehle phone ka recognizer chalega, fail ho tabhi API lagegi. */
    private boolean apiEarOn() {
        return prefs().getBoolean("api_ear_on", false);
    }

    private boolean noiseReduceOn() {
        return prefs().getBoolean("noise_reduce",
                V89Engine.noiseReduceDefault());
    }

    private V89Engine.MicState micState() {
        if (listening) return V89Engine.MicState.LISTENING;
        if (pendingUtterances > 0
                || hudState == HudRingView.State.SPEAKING) {
            return V89Engine.MicState.SPEAKING;
        }
        return V89Engine.MicState.MUTED;
    }

    private void refreshMicUi() {
        V89Engine.MicState state = micMuted && !listening
                ? V89Engine.MicState.MUTED : micState();
        if (micButton != null) micButton.setText(V89Engine.micLabel(state));
        if (roundMicButton != null) {
            roundMicButton.setText(state == V89Engine.MicState.MUTED
                    ? "\uD83D\uDD07" : "\uD83C\uDFA4");
        }
    }

    /** Settings/CONTROLS se kami wali txt file dekho + share karo. */
    private void showKamiNote() {
        String text = v6Store.kamiTxtText();
        new AlertDialog.Builder(this)
                .setTitle("📝 Kami Note — improvements.txt")
                .setMessage(text + "\n\nVoice se bolo: \"ye kami hai ...\" "
                        + "ya \"note karo ...\" — yahi file me note hoga.")
                .setPositiveButton("Share / export karo",
                        (d, w) -> shareImprovements())
                .setNegativeButton("Band karo", null)
                .show();
    }

    private String bar(int percent) {
        int filled = Math.max(0, Math.min(10, percent / 10));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < filled ? "█" : "░");
        return sb.toString();
    }

    private int batteryPercent() {
        try {
            Intent intent = registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (intent == null) return -1;
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level < 0 || scale <= 0) return -1;
            return Math.round(level * 100f / scale);
        } catch (Exception e) {
            return -1;
        }
    }

    private void updateClockAndSystems() {
        if (clockView == null) return;
        Date now = new Date();
        clockView.setText(new SimpleDateFormat("HH:mm:ss", Locale.ENGLISH).format(now));
        dateView.setText(new SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH).format(now));

        int battery = batteryPercent();
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        int ramPct = -1;
        if (am != null) {
            am.getMemoryInfo(mem);
            if (mem.totalMem > 0) {
                ramPct = (int) ((mem.totalMem - mem.availMem) * 100 / mem.totalMem);
            }
        }
        int storagePct = -1;
        long freeGb = -1;
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            long total = stat.getTotalBytes();
            long free = stat.getAvailableBytes();
            if (total > 0) storagePct = (int) ((total - free) * 100 / total);
            freeGb = free / (1024L * 1024 * 1024);
        } catch (Exception ignored) { }
        String network = networkLabel();
        systemsView.setText(
                "BATTERY  " + bar(Math.max(0, battery)) + "  "
                        + (battery < 0 ? "—" : battery + "%") + "\n"
                        + "MEMORY   " + bar(Math.max(0, ramPct)) + "  "
                        + (ramPct < 0 ? "—" : ramPct + "%") + "\n"
                        + "STORAGE  " + bar(Math.max(0, storagePct)) + "  "
                        + (storagePct < 0 ? "—" : storagePct + "% · " + freeGb + " GB free") + "\n"
                        + "NETWORK  " + network);

        long uptimeMin = SystemClock.elapsedRealtime() / 60000;
        String engine = liveVoice != null && liveVoice.isRunning() ? "Gemini Live"
                : providerConfigured() ? "Provider: " + prefs().getString("provider_model", "")
                : store != null && store.hasApiKey() ? "Gemini" : "Local commands";
        String voice = store != null && store.hasSecret("higgs")
                && prefs().getBoolean("higgs_on", false)
                ? "Higgs TTS 3.1" : voicePresetLabel();
        statusPanelView.setText(
                "UPTIME    " + (uptimeMin / 60) + "h " + (uptimeMin % 60) + "m\n"
                        + "PLATFORM  Android " + Build.VERSION.RELEASE + " · " + Build.MODEL + "\n"
                        + "ENGINE    " + engine + "\n"
                        + "VOICE     " + voice + "\n"
                        + "MEMORY    " + (memory == null ? 0 : memory.factCount())
                        + " baatein · " + (memory == null ? 0 : memory.historyCount()) + " lines\n"
                        + "REMOTE    " + (remoteDashboard != null && remoteDashboard.isRunning()
                        ? "ON · " + remoteUrl() : "OFF"));
        if (memoryPanelView != null) {
            memoryPanelView.setText(
                    "CHARACTER  " + characterDisplayName()
                    + (isFemaleCharacter() ? " (female, pehle)" : " (male)") + "\n"
                    + "MEMORY     " + (memory == null ? 0 : memory.factCount())
                    + " baatein · " + (memory == null ? 0 : memory.historyCount()) + " lines\n"
                    + "SKILLS     " + PcMirror.actionCount() + " PC actions phone par\n"
                    + "API KEY    " + PcMirror.keyStatus(store == null ? "" : store.getApiKey()));
        }
        footerView.setText("ENGINE " + engine + "  ·  MIC "
                + (liveVoice != null && liveVoice.isRunning() ? "LIVE"
                : listening ? "ACTIVE" : "READY")
                + "  ·  JARVIS v8.12 · Created by Mexo");
    }

    private String networkLabel() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return "—";
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps == null) return "OFFLINE";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile data";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            return "Online";
        } catch (Exception e) {
            return "—";
        }
    }

    private void refreshTasksPanel() {
        if (tasksView == null || center == null) return;
        StringBuilder sb = new StringBuilder();
        if (showRoutines) {
            List<CommandCenterStore.Routine> routines = center.routines();
            if (routines.isEmpty()) {
                sb.append("Koi routine nahi. Bolo: \"roz subah 7 baje briefing routine lagao\".");
            } else {
                for (CommandCenterStore.Routine r : routines) {
                    sb.append("◷ ").append(r.describe()).append("\n");
                }
            }
        } else {
            List<CommandCenterStore.TaskItem> tasks = center.tasks();
            if (tasks.isEmpty()) {
                sb.append("Koi background task nahi. Bolo: \"research karo dark web\".");
            } else {
                for (CommandCenterStore.TaskItem t : tasks) {
                    sb.append("RUNNING".equals(t.status) ? "◐ " : "● ")
                            .append(t.describe()).append("\n");
                }
            }
        }
        tasksView.setText(sb.toString().trim());
    }

    private void setBriefing(String text) {
        if (briefingView != null) briefingView.setText(text);
        if (center != null) center.saveBriefing(text);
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
            if (femaleAvatar != null) femaleAvatar.setState(state);
            if (maleAvatar != null) maleAvatar.setState(state);
            if (male3d != null) male3d.setState(state);
            String label;
            switch (state) {
                case LISTENING: label = "Sun raha"; break;
                case THINKING: label = "Soch raha"; break;
                case SPEAKING: label = "Bol raha"; break;
                case IDLE:
                default: label = "Ready"; break;
            }
            statusView.setText(label);
            if (stateChip != null) {
                stateChip.setText("● " + label.toUpperCase(Locale.ROOT));
                int chipColor;
                switch (state) {
                    case LISTENING: chipColor = Color.parseColor("#3FE08F"); break;
                    case THINKING: chipColor = Color.parseColor("#FFB347"); break;
                    case SPEAKING: chipColor = Color.parseColor("#FF6A3D"); break;
                    default: chipColor = accentColor(); break;
                }
                stateChip.setTextColor(chipColor);
            }
        });
    }

    private void reply(String text) {
        lastAnswer = text;
        addLog(characterDisplayName(), text + "  " + routeTag);
        if (autoMemoryOn()) memory.addConversation(characterDisplayName(), text);
        speak(text);
        if (!ttsReady) setHudState(HudRingView.State.IDLE);
    }

    private boolean autoMemoryOn() {
        return getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .getBoolean("auto_memory", true);
    }

    private boolean googleSearchOn() {
        return getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .getBoolean("google_search_answer", true);
    }


    // ---------------- v7 Dual Character ----------------
    private String character() {
        return DualCharacter.normalize(prefs().getString("character", DualCharacter.FEMALE));
    }
    private boolean isFemaleCharacter() { return DualCharacter.isFemale(character()); }
    private String femaleName() {
        String n = prefs().getString("female_name", DualCharacter.DEFAULT_FEMALE_NAME);
        // Migration: purana default "Love" ab "Zeno" hai; user ka rakha naam bachega.
        if (n == null || n.trim().isEmpty() || "love".equalsIgnoreCase(n.trim())) {
            return DualCharacter.DEFAULT_FEMALE_NAME;
        }
        return n.trim();
    }
    private String characterDisplayName() {
        return DualCharacter.displayName(character(), femaleName());
    }
    private void switchCharacter(String target, boolean announce) {
        prefs().edit().putString("character", DualCharacter.normalize(target)).apply();
        memory = isFemaleCharacter() ? femaleMemory : maleMemory;
        applyCharacterUi();
        selectVoiceForCharacter();
        applyVoicePreset();
        if (announce) {
            routeTag = "[OFFLINE]";
            reply(DualCharacter.switchReply(character(), femaleName()));
        }
    }
    private void applyCharacterUi() {
        boolean female = isFemaleCharacter();
        runOnUiThread(() -> {
            String look = prefs().getString("character_look",
                    prefs().getString("female_look", "new"));
            boolean classic = "classic".equals(look);
            if (hudRing != null) hudRing.setVisibility(View.GONE);
            // Zeno hamesha pehle wala 2D jeevant chehra (NEW/CLASSIC dono);
            // Jarvis NEW me 3D, CLASSIC me 2D image look
            if (femaleAvatar != null) {
                femaleAvatar.setVisibility(
                        female ? View.VISIBLE : View.GONE);
                femaleAvatar.setDisplayName(femaleName());
            }
            if (maleAvatar != null) {
                maleAvatar.setVisibility(
                        (!female && classic) ? View.VISIBLE : View.GONE);
                maleAvatar.setDisplayName("Jarvis");
            }
            if (male3d != null) {
                male3d.setVisibility(
                        (!female && !classic) ? View.VISIBLE : View.GONE);
                male3d.setDisplayName("Jarvis");
            }
            if (newLookButton != null) newLookButton.setText(
                    classic ? "\u25cb new" : "\u25cf new");
            if (classicLookButton != null) classicLookButton.setText(
                    classic ? "\u25cf classic" : "\u25cb classic");
            if (terminateRow != null) terminateRow.setVisibility(View.VISIBLE);
            if (lookToggleRow != null) lookToggleRow.setVisibility(View.VISIBLE);
            if (titleView != null) titleView.setText(female
                    ? femaleName().toUpperCase(Locale.ROOT) : "JARVIS");
            if (subtitleView != null) subtitleView.setText(female
                    ? "v8.12 \u00b7 FEMALE CHARACTER \u00b7 Created by Mexo"
                    : "v8.12 \u00b7 JARVIS CHARACTER \u00b7 Created by Mexo");
            if (taglineView != null) taglineView.setText(female
                    ? "\u201CMain hamesha aapke saath hu, Mexo.\u201D"
                    : "\u201CThere are no strings on me.\u201D");
            if (characterButton != null) characterButton.setText(female
                    ? "\u2642 JARVIS / ULTRON KO BULAO" : "\u2640 " + femaleName().toUpperCase(Locale.ROOT) + " KO BULAO");
            if (systemButton != null && !systemOn()) systemButton.setText(female
                    ? "\u25cf SYSTEM ON \u2014 HEY ZENO" : "\u25cf SYSTEM ON \u2014 HEY ULTRON");
        });
    }
    private void selectVoiceForCharacter() {
        if (isFemaleCharacter()) selectFemaleVoice(); else selectMaleVoice();
    }
    private void selectFemaleVoice() {
        try {
            if (tts == null || tts.getVoices() == null) return;
            Voice best = null; int bestScore = -1;
            for (Voice v : tts.getVoices()) {
                String name = v.getName() == null ? "" : v.getName().toLowerCase(Locale.ROOT);
                String feats = v.getFeatures() == null ? ""
                        : String.join(" ", v.getFeatures()).toLowerCase(Locale.ROOT);
                String all = name + " " + feats;
                Locale loc = v.getLocale();
                String lang = loc == null ? "" : loc.getLanguage();
                String country = loc == null ? "" : loc.getCountry();
                int score = 0;
                if ("hi".equals(lang)) score += 60;
                else if ("en".equals(lang) && "IN".equals(country)) score += 45;
                else if ("en".equals(lang)) score += 25;
                else continue;
                if (all.contains("female")) score += 80;
                String[] femaleCodes = {"-x-hic","-x-hia","hi-in-hic","hi-in-hia",
                        "-x-enc","-x-ena","en-in-enc","en-in-ena","-x-gba","-x-gbc"};
                for (String code : femaleCodes) if (name.contains(code)) score += 70;
                if (all.contains("male") && !all.contains("female")) score -= 80;
                if (score > bestScore) { bestScore = score; best = v; }
            }
            if (best != null && bestScore >= 50
                    && tts.setVoice(best) == TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("hi", "IN"));
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("en", "IN"));
            }
        } catch (Exception ignored) { }
    }

    // ---------------- Settings ----------------

    // ---------------- v8.0 PC Mirror: setup + API key ----------------

    private EditText keyField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setSingleLine(true);
        return e;
    }

    private Button showHideButton(EditText field) {
        Button b = smallButton("Show");
        b.setOnClickListener(v -> {
            boolean shown = (field.getInputType()
                    & InputType.TYPE_TEXT_VARIATION_PASSWORD) == 0;
            field.setInputType(InputType.TYPE_CLASS_TEXT | (shown
                    ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
            b.setText(shown ? "Show" : "Hide");
            field.setSelection(field.getText().length());
        });
        return b;
    }

    /** PC jaisi pehli setup screen: key na ho to Zeno maangti hai. */
    private void showFirstRunSetup() {
        if (store.hasApiKey() || isFinishing()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        TextView msg = new TextView(this);
        msg.setText(PcMirror.setupMessage(femaleName())
                + "\n\nFree key yahan se milti hai: aistudio.google.com/apikey"
                + "\nKey sirf is phone me encrypted save hogi.");
        msg.setTextSize(15);
        box.addView(msg);
        EditText keyInput = keyField("Paste Gemini API key");
        box.addView(keyInput);
        box.addView(showHideButton(keyInput));
        EditText eleven = keyField("ElevenLabs key (optional, khaali chalega)");
        box.addView(eleven);
        TextView status = new TextView(this);
        status.setText(PcMirror.keyStatus(store.getApiKey()));
        status.setPadding(0, dp(8), 0, 0);
        box.addView(status);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("▸ INITIALISE SYSTEMS")
                .setView(box)
                .setPositiveButton("INITIALISE", null)
                .setNegativeButton("Baad me (offline chalega)", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            String err = PcMirror.validateKey(key);
            if (err != null) {
                status.setText(err);
                return;
            }
            store.saveApiKey(key);
            String el = eleven.getText().toString().trim();
            if (!el.isEmpty()) store.saveSecret("elevenlabs", el);
            GeminiClient.warmUp(key);
            updateClockAndSystems();
            dialog.dismiss();
            reply("Key lag gayi, Mexo. Ab main aap se baat kar sakti hu. "
                    + "Bolo, kya karna hai?");
        }));
        dialog.show();
        speak(PcMirror.setupMessage(femaleName()));
    }

    /** PC jaisa 🔑 API KEY SETTINGS panel. */
    private void showApiKeySettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        TextView status = new TextView(this);
        status.setText("Gemini: " + PcMirror.keyStatus(store.getApiKey())
                + "\nKey sirf is phone me encrypted hai, GitHub/code me kabhi nahi jati.");
        status.setTextSize(14);
        box.addView(status);
        EditText keyInput = keyField("Nayi Gemini API key paste karo");
        box.addView(keyInput);
        box.addView(showHideButton(keyInput));
        EditText eleven = keyField(store.hasSecret("elevenlabs")
                ? "ElevenLabs key lagi hai (badalne ke liye nayi dalo)"
                : "ElevenLabs key (optional)");
        box.addView(eleven);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("🔑 API KEY SETTINGS")
                .setView(box)
                .setPositiveButton("SAVE KEY", null)
                .setNegativeButton("Band karo", null);
        if (store.hasApiKey()) {
            builder.setNeutralButton("Key hatao", (d, w) -> {
                store.clearApiKey();
                updateClockAndSystems();
                Toast.makeText(this, "Key hata di gayi", Toast.LENGTH_SHORT).show();
            });
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(
                AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            String el = eleven.getText().toString().trim();
            if (key.isEmpty() && el.isEmpty()) {
                status.setText("Kuch dala hi nahi, Mexo. Key paste karo.");
                return;
            }
            if (!key.isEmpty()) {
                String err = PcMirror.validateKey(key);
                if (err != null) {
                    status.setText(err);
                    return;
                }
                store.saveApiKey(key);
                GeminiClient.warmUp(key);
            }
            if (!el.isEmpty()) store.saveSecret("elevenlabs", el);
            updateClockAndSystems();
            dialog.dismiss();
            reply("Key save ho gayi, Mexo. Bina restart kiye chalegi. "
                    + PcMirror.keyStatus(store.getApiKey()));
        }));
        dialog.show();
    }

    /** PC ke naye actions ke phone handler. True = sambhal liya. */
    private boolean handlePcMirrorAction(String action, String cmd) {
        routeTag = "[" + PcMirror.routeOf(action) + "]";
        switch (action) {
            case "api_key_settings":
                reply("API key settings khol rahi hu, Mexo.");
                showApiKeySettings();
                return true;
            case "action_list":
                setBriefing(PcMirror.actionListText());
                reply("PC wale " + PcMirror.actionCount()
                        + " actions phone par bhi hain, Mexo. List BRIEFING panel me hai.");
                return true;
            case "flight_finder":
                routeTag = "[ONLINE]";
                if (store.hasApiKey()) {
                    askGeminiWithSearch("Flight search madad: " + cmd
                            + " — sasti flight ke options, price aur booking site batao, short Hinglish me.");
                } else {
                    openUrl("https://www.google.com/travel/flights?q="
                            + Uri.encode(cmd), "Flight search khol diya, Mexo.");
                }
                return true;
            case "game_updater":
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("market://details?id=com.android.vending")));
                } catch (Exception e) {
                    openUrl("https://play.google.com/store/apps",
                            "Play Store khol diya, Mexo. My apps me updates dekho.");
                    return true;
                }
                reply("Play Store khol diya, Mexo. Profile > My apps me game/app updates dikhenge.");
                return true;
            case "notifications":
                reply("Mexo, dusri apps ki notifications padhne ke liye Notification Access "
                        + "permission chahiye, jo abhi ON nahi hai. Settings me jaakar "
                        + "Notification access me JARVIS ko allow karo, phir main padh kar sunaungi. "
                        + "Abhi ke liye upar se swipe karke notifications dekh lo.");
                try {
                    startActivity(new Intent(
                            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                } catch (Exception ignored) { }
                return true;
            case "account_helper":
                reply("Account madad, Mexo: password bhool gaye ho to usi app ke "
                        + "'Forgot password' se reset karo, OTP kisi ko mat batao. "
                        + "Batao kis account me dikkat hai, main step-by-step samjhaungi.");
                return true;
            case "dev_agent":
                routeTag = "[ONLINE]";
                if (store.hasApiKey()) {
                    askGemini("Dev madad: " + cmd
                            + " — Hinglish me step-by-step samjhao, code ho to chhota example do.");
                } else {
                    reply("Dev madad ke liye Gemini key chahiye, Mexo. "
                            + "🔑 API KEY button se dal do.");
                    showApiKeySettings();
                }
                return true;
            case "social_manager":
                reply("Social khol rahi hu, Mexo. Instagram, Telegram ya WhatsApp — "
                        + "kis par jana hai bolo, wahi khol dungi.");
                return true;
            case "desktop":
                Intent home = new Intent(Intent.ACTION_MAIN);
                home.addCategory(Intent.CATEGORY_HOME);
                home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(home); } catch (Exception ignored) { }
                reply("Home screen dikha diya, Mexo.");
                return true;
            case "system_monitor":
                updateClockAndSystems();
                reply("System ki haalat upar SYSTEM TELEMETRY panel me hai, Mexo. "
                        + "Battery " + batteryPercent() + " percent, network "
                        + networkLabel() + ".");
                return true;
            default:
                return false;
        }
    }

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

        CheckBox memoryBox = new CheckBox(this);
        memoryBox.setText("Sab baatein yaad rakho (sirf is phone me)");
        memoryBox.setChecked(autoMemoryOn());
        box.addView(memoryBox);

        CheckBox searchBox = new CheckBox(this);
        searchBox.setText("Latest sawaal par Google Search se jawab");
        searchBox.setChecked(googleSearchOn());
        box.addView(searchBox);

        // v8.12 API kharch: counter + API se sunna default OFF
        TextView apiBudgetView = new TextView(this);
        apiBudgetView.setText("\nAPI kharch\n" + GeminiClient.apiSummary(this)
                + (GeminiClient.quotaBlocked(this)
                        ? "\nLimit khatm hai — abhi API band hai, offline "
                                + "kaam chalega. Nayi key dalne par band hat jayega."
                        : "")
                + "\nSunna, offline kaam aur app khulna bina API hota hai. "
                + "API sirf asal online sawaal par lagti hai.");
        apiBudgetView.setTextSize(13);
        apiBudgetView.setPadding(0, dp(8), 0, dp(4));
        box.addView(apiBudgetView);
        CheckBox apiEarBox = new CheckBox(this);
        apiEarBox.setText("API se sunna (limit khayega) — sirf phone ka "
                + "recognizer fail ho tab. OFF rakho to limit bachegi");
        apiEarBox.setChecked(apiEarOn());
        box.addView(apiEarBox);

        // v8.10: bahar ka shor kam + saaf screen + kami note + wake sachchai
        CheckBox noiseBox = new CheckBox(this);
        noiseBox.setText("Noise kam karo (bahar ki awaaz kam sune)");
        noiseBox.setChecked(noiseReduceOn());
        box.addView(noiseBox);
        CheckBox cleanBox = new CheckBox(this);
        cleanBox.setText("Saaf chat screen (console panels chhupe rahein)");
        cleanBox.setChecked(!consoleVisible());
        box.addView(cleanBox);
        Button kamiBtn = smallButton("📝 Kami Note dekho (improvements.txt)");
        kamiBtn.setOnClickListener(v -> showKamiNote());
        box.addView(kamiBtn);
        Button floatBtn = smallButton(FloatingMicService.showing
                ? "🎤 Floating mic band karo"
                : "🎤 Floating mic ON karo (dusre app par bhi sunega)");
        floatBtn.setOnClickListener(v -> {
            if (FloatingMicService.showing) {
                startService(new Intent(this, FloatingMicService.class)
                        .setAction(FloatingMicService.ACTION_HIDE));
                floatBtn.setText("🎤 Floating mic ON karo (dusre app par bhi sunega)");
            } else if (Build.VERSION.SDK_INT >= 23
                    && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Overlay permission do, phir floating "
                        + "mic aayega. " + LiveScreen.limitText(),
                        Toast.LENGTH_LONG).show();
                try {
                    startActivity(new Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { }
            } else {
                showFloatingMic();
                floatBtn.setText("🎤 Floating mic band karo");
            }
        });
        box.addView(floatBtn);
        TextView wakeNote = new TextView(this);
        wakeNote.setText("\nHey Zeno / Hey Jarvis (app band/screen off par)\n"
                + V89Engine.wakeLimitText());
        wakeNote.setTextSize(13);
        wakeNote.setPadding(0, dp(8), 0, dp(4));
        box.addView(wakeNote);

        TextView memoryInfo = new TextView(this);
        memoryInfo.setText("Yaad: " + memory.factCount() + " baatein, "
                + memory.historyCount() + " purani baat-cheet lines. "
                + "Bol kar mita sakte ho: \"saari yaadein mita do\".");
        memoryInfo.setTextSize(13);
        memoryInfo.setPadding(0, dp(8), 0, 0);
        box.addView(memoryInfo);

        TextView voiceLabel = new TextView(this);
        voiceLabel.setText("Voice: " + voicePresetLabel() + "  (neeche se badlo)");
        voiceLabel.setTextSize(14);
        voiceLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(voiceLabel);
        LinearLayout voiceRow = new LinearLayout(this);
        voiceRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] preset : new String[][]{
                {"ultron", "Male Deep"}, {"jarvis", "Male Jarvis"}, {"normal", "Male Normal"}}) {
            Button b = smallButton(preset[1]);
            b.setOnClickListener(v -> {
                setVoicePreset(preset[0]);
                voiceLabel.setText("Voice: " + voicePresetLabel() + "  (neeche se badlo)");
                speak("Theek hai, Sir. Ab meri awaaz aisi sunegi.");
            });
            voiceRow.addView(b);
        }
        box.addView(voiceRow);

        TextView maleInfo = new TextView(this);
        maleInfo.setText(maleVoiceFound
                ? "Male voice mili: " + maleVoiceName
                : "Phone me male Hindi voice nahi mili. Neeche se voice data install karo, phir app dobara kholo.");
        maleInfo.setTextSize(13);
        maleInfo.setPadding(0, dp(8), 0, dp(4));
        box.addView(maleInfo);
        Button voiceData = smallButton("Male voice data install/check");
        voiceData.setOnClickListener(v -> {
            try {
                startActivity(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA));
            } catch (Exception e) {
                Toast.makeText(this, "Voice settings nahi khuli", Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(voiceData);


        TextView hudLabel = new TextView(this);
        hudLabel.setText("\nHUD style (centre par tap karke bhi badalta hai)");
        hudLabel.setTextSize(14);
        box.addView(hudLabel);
        LinearLayout hudRow = new LinearLayout(this);
        hudRow.setOrientation(LinearLayout.HORIZONTAL);
        Button reactorBtn = smallButton("Reactor");
        reactorBtn.setOnClickListener(v -> {
            hudRing.setFaceMode(false);
            prefs().edit().putBoolean("hud_face", false).apply();
        });
        hudRow.addView(reactorBtn);
        Button faceBtn = smallButton("Avatar face");
        faceBtn.setOnClickListener(v -> {
            hudRing.setFaceMode(true);
            prefs().edit().putBoolean("hud_face", true).apply();
        });
        hudRow.addView(faceBtn);
        box.addView(hudRow);
        LinearLayout accentRow = new LinearLayout(this);
        accentRow.setOrientation(LinearLayout.HORIZONTAL);
        for (String[] accent : new String[][]{
                {"crimson", "Crimson"}, {"blue", "Blue"},
                {"green", "Green"}, {"amber", "Amber"}, {"violet", "Violet"}}) {
            Button b = smallButton(accent[1]);
            b.setOnClickListener(v -> {
                prefs().edit().putString("hud_accent", accent[0]).apply();
                hudRing.setAccentColor(accentColor());
                Toast.makeText(this, "Accent: " + accent[1]
                        + " (poora rang app dobara kholne par)", Toast.LENGTH_SHORT).show();
            });
            accentRow.addView(b);
        }
        box.addView(accentRow);

        CheckBox briefingBox = new CheckBox(this);
        briefingBox.setText("App khulte hi briefing taiyaar karo");
        briefingBox.setChecked(prefs().getBoolean("briefing_on_open", false));
        box.addView(briefingBox);

        TextView providerLabel = new TextView(this);
        providerLabel.setText("\nEngine provider (optional)\nGemini default hai. "
                + "Groq/OpenRouter/Ollama jaisa OpenAI-compatible endpoint yahan lag sakta hai.");
        providerLabel.setTextSize(13);
        box.addView(providerLabel);
        CheckBox providerBox = new CheckBox(this);
        providerBox.setText("Provider use karo (Gemini ki jagah)");
        providerBox.setChecked(prefs().getBoolean("provider_on", false));
        box.addView(providerBox);
        EditText providerEndpoint = new EditText(this);
        providerEndpoint.setHint("Endpoint, e.g. https://api.groq.com/openai/v1");
        providerEndpoint.setText(prefs().getString("provider_endpoint", ""));
        providerEndpoint.setSingleLine(true);
        box.addView(providerEndpoint);
        EditText providerModel = new EditText(this);
        providerModel.setHint("Model name");
        providerModel.setText(prefs().getString("provider_model", ""));
        providerModel.setSingleLine(true);
        box.addView(providerModel);
        EditText providerKey = new EditText(this);
        providerKey.setHint(store.hasSecret("provider")
                ? "Provider key saved hai (badalne ke liye nayi dalo)"
                : "Provider API key (phone me encrypted)");
        providerKey.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        providerKey.setSingleLine(true);
        box.addView(providerKey);

        TextView higgsLabel = new TextView(this);
        higgsLabel.setText("\nHiggs TTS 3.1 voice (optional)\nBoson API key dalne par "
                + "expressive male voice chalegi. Naye account par trial credit milta hai, "
                + "uske baad paid hai. Key na ho to phone ki male voice chalegi.");
        higgsLabel.setTextSize(13);
        box.addView(higgsLabel);
        CheckBox higgsBox = new CheckBox(this);
        higgsBox.setText("Higgs voice use karo");
        higgsBox.setChecked(prefs().getBoolean("higgs_on", false));
        box.addView(higgsBox);
        EditText higgsKey = new EditText(this);
        higgsKey.setHint(store.hasSecret("higgs")
                ? "Boson key saved hai (badalne ke liye nayi dalo)"
                : "Boson API key (phone me encrypted)");
        higgsKey.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        higgsKey.setSingleLine(true);
        box.addView(higgsKey);
        EditText higgsVoice = new EditText(this);
        higgsVoice.setHint("Higgs male voice: murdock / adam / alex / erik");
        higgsVoice.setText(prefs().getString("higgs_voice", "murdock"));
        higgsVoice.setSingleLine(true);
        box.addView(higgsVoice);

        TextView remoteLabel = new TextView(this);
        remoteLabel.setText("\nRemote dashboard (same Wi-Fi)\nON karne par browser se "
                + "PIN dal kar safe commands de sakte ho. Sensitive kaam phone par hi honge.");
        remoteLabel.setTextSize(13);
        box.addView(remoteLabel);
        CheckBox remoteBox = new CheckBox(this);
        remoteBox.setText("Remote dashboard ON");
        remoteBox.setChecked(prefs().getBoolean("remote_on", false));
        box.addView(remoteBox);
        EditText remotePin = new EditText(this);
        remotePin.setHint(store.hasSecret("remote_pin")
                ? "PIN saved hai (badalne ke liye naya dalo)" : "Remote PIN (4+ digit)");
        remotePin.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        remotePin.setSingleLine(true);
        box.addView(remotePin);

        // v5.0: Voice warp + IoT webhook
        TextView warpLabel = new TextView(this);
        warpLabel.setText("\nVoice warp (awaaz ki gehraai)\nAbhi: "
                + (prefs().getInt("voice_warp", -1) < 0 ? "preset wali"
                        : prefs().getInt("voice_warp", -1) + "/100"));
        warpLabel.setTextSize(13);
        box.addView(warpLabel);
        LinearLayout warpRow = new LinearLayout(this);
        warpRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int w : new int[]{30, 55, 75, 95}) {
            Button wb = smallButton(String.valueOf(w));
            wb.setOnClickListener(v -> {
                prefs().edit().putInt("voice_warp", w).apply();
                applyVoicePreset();
                warpLabel.setText("\nVoice warp (awaaz ki gehraai)\nAbhi: " + w + "/100");
                speak("Theek hai, Sir. Awaaz ki gehraai " + w + " kar di.");
            });
            warpRow.addView(wb);
        }
        Button warpOff = smallButton("Preset");
        warpOff.setOnClickListener(v -> {
            prefs().edit().remove("voice_warp").apply();
            applyVoicePreset();
            speak("Preset wali awaaz par wapas aa gaya, Sir.");
        });
        warpRow.addView(warpOff);
        box.addView(warpRow);
        TextView iotLabel = new TextView(this);
        iotLabel.setText("\nIoT room presets (optional)\nHome Assistant webhook URL dalo, "
                + "phir bolo \"room crimson karo\". URL na ho to preset nahi chalega.");
        iotLabel.setTextSize(13);
        box.addView(iotLabel);
        EditText iotUrl = new EditText(this);
        iotUrl.setHint("https://.../api/webhook/jarvis-room");
        iotUrl.setText(prefs().getString("iot_webhook", ""));
        iotUrl.setSingleLine(true);
        box.addView(iotUrl);
        // iotUrl save hook: settings Save me prefs ke saath
        iotUrl.setTag("iot_webhook_input");

        // v4.2: Mic test + status, taaki dikkat turant pakdi jaye.
        TextView micLabel = new TextView(this);
        micLabel.setText("\nMic test\n" + micStatusLine());
        micLabel.setTextSize(13);
        micLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(micLabel);
        final AlertDialog[] settingsDialog = new AlertDialog[1];
        Button micTest = smallButton("🎤 Mic test karo (3 sec bolo, jo suna dikhega)");
        micTest.setOnClickListener(v -> {
            if (settingsDialog[0] != null) settingsDialog[0].dismiss();
            startListening(true);
        });
        box.addView(micTest);
        Button voiceTest = smallButton("🔊 Awaaz test karo (main bolunga)");
        voiceTest.setOnClickListener(v -> {
            if (settingsDialog[0] != null) settingsDialog[0].dismiss();
            micMuted = true;
            conversationMode = false;
            reply("Mexo, awaaz aa rahi hai. Main "
                    + characterDisplayName() + " hu, sab theek hai.");
        });
        box.addView(voiceTest);

        // v6.0: Accessibility auto-send + battery + Telegram bot post
        TextView v6Label = new TextView(this);
        v6Label.setText("\nULTRON v6 setup\n"
                + "Accessibility ON: " + (UltronAccessibilityService.isRunning() ? "HAAN" : "NAHI")
                + " — ON ho to WhatsApp/Telegram message khud type karke SEND bhi hoga.\n"
                + "System ON mode battery zyada lega. Vivo background kill kare to "
                + "battery Unrestricted + Auto-start ON karo.");
        v6Label.setTextSize(13);
        v6Label.setPadding(0, dp(10), 0, dp(4));
        box.addView(v6Label);
        Button accBtn = smallButton("Accessibility ON karo (auto-send)");
        accBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "Settings khud kholo: Accessibility > ULTRON",
                        Toast.LENGTH_LONG).show();
            }
        });
        box.addView(accBtn);
        Button confirmBtn = smallButton(finalSendConfirmOn()
                ? "Final send: pehle confirm poochho (ON) — badalne ko dabao"
                : "Final send: bina confirm seedha bhejo (OFF) — badalne ko dabao");
        confirmBtn.setOnClickListener(v -> {
            boolean now = !finalSendConfirmOn();
            prefs().edit().putBoolean("final_send_confirm", now).apply();
            confirmBtn.setText(now
                    ? "Final send: pehle confirm poochho (ON) — badalne ko dabao"
                    : "Final send: bina confirm seedha bhejo (OFF) — badalne ko dabao");
            Toast.makeText(this, now ? "Confirm ON" : "Confirm OFF, seedha bhejega",
                    Toast.LENGTH_SHORT).show();
        });
        box.addView(confirmBtn);
        Button battBtn = smallButton("Battery Unrestricted karo (System ON ke liye)");
        battBtn.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ignored) { }
            }
        });
        box.addView(battBtn);
        TextView tgLabel = new TextView(this);
        tgLabel.setText("\nTelegram channel auto-post (optional)\nBot token + channel "
                + "(@channel ya -100... id) dalo, schedule time par post khud jayega. "
                + "Token sirf is phone me encrypted rahega.");
        tgLabel.setTextSize(13);
        tgLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(tgLabel);
        EditText tgToken = new EditText(this);
        tgToken.setHint("Telegram bot token (khaali = purana rahega)");
        tgToken.setSingleLine(true);
        box.addView(tgToken);
        EditText tgChannel = new EditText(this);
        tgChannel.setHint("Channel @username ya chat id");
        tgChannel.setText(prefs().getString("tg_channel", ""));
        tgChannel.setSingleLine(true);
        box.addView(tgChannel);

        TextView charLabel = new TextView(this);
        charLabel.setText("\nCharacter (v8.12)\nApp khulte hi female character pehle aati hai. "
                + "Switch button ya voice se badlo: \"Jarvis ko bulao\" / \"Zeno ko bulao\". "
                + "Dono ki memory alag hai.");
        charLabel.setTextSize(13);
        charLabel.setPadding(0, dp(10), 0, dp(4));
        box.addView(charLabel);
        EditText femaleNameInput = new EditText(this);
        femaleNameInput.setHint("Female character ka naam");
        femaleNameInput.setText(femaleName());
        femaleNameInput.setSingleLine(true);
        box.addView(femaleNameInput);
        Button charSwitchBtn = smallButton("Character badlo (Male / Female)");
        charSwitchBtn.setOnClickListener(v -> switchCharacter(
                isFemaleCharacter() ? DualCharacter.MALE : DualCharacter.FEMALE, true));
        box.addView(charSwitchBtn);
        TextView aboutNote = new TextView(this);
        aboutNote.setText("\nAbout\nJarvis + Zeno v8.12 (JARVIS system) — Created by Mexo.\n"
                + "Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.");
        aboutNote.setTextSize(13);
        aboutNote.setPadding(0, dp(10), 0, dp(4));
        box.addView(aboutNote);

        TextView sophonNote = new TextView(this);
        sophonNote.setText("\nRealtime voice: LIVE VOICE button Gemini Live use karta hai "
                + "(sunte hue jawab + beech me rokna). Sophon-Realtime phone me nahi chal "
                + "sakta — usko bada GPU chahiye.");
        sophonNote.setTextSize(13);
        sophonNote.setPadding(0, 0, 0, dp(10));
        box.addView(sophonNote);

        ScrollView settingsScroll = new ScrollView(this);
        settingsScroll.addView(box);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setView(settingsScroll)
                .setPositiveButton("Save", (d, w) -> {
                    GeminiClient.setFastMode(this, fastBox.isChecked());
                    getSharedPreferences("jarvis_prefs", MODE_PRIVATE).edit()
                            .putBoolean("auto_memory", memoryBox.isChecked())
                            .putBoolean("google_search_answer", searchBox.isChecked())
                            .putBoolean("api_ear_on", apiEarBox.isChecked())
                            .putBoolean("noise_reduce", noiseBox.isChecked())
                            .putBoolean("clean_screen", cleanBox.isChecked())
                            .putBoolean("briefing_on_open", briefingBox.isChecked())
                            .putBoolean("provider_on", providerBox.isChecked())
                            .putString("provider_endpoint",
                                    providerEndpoint.getText().toString().trim())
                            .putString("provider_model",
                                    providerModel.getText().toString().trim())
                            .putBoolean("higgs_on", higgsBox.isChecked())
                            .putString("higgs_voice",
                                    higgsVoice.getText().toString().trim().isEmpty()
                                            ? "murdock"
                                            : higgsVoice.getText().toString().trim())
                            .apply();
                    String pKey = providerKey.getText().toString().trim();
                    if (!pKey.isEmpty()) store.saveSecret("provider", pKey);
                    String hKey = higgsKey.getText().toString().trim();
                    if (!hKey.isEmpty()) store.saveSecret("higgs", hKey);
                    String fn = femaleNameInput.getText().toString().trim();
                    if (!fn.isEmpty()) prefs().edit().putString("female_name", fn).apply();
                    applyCharacterUi();
                    applyCleanScreen();
                    prefs().edit().putString("iot_webhook",
                            iotUrl.getText().toString().trim())
                            .putString("tg_channel",
                                    tgChannel.getText().toString().trim()).apply();
                    String tgTok = tgToken.getText().toString().trim();
                    if (!tgTok.isEmpty()) store.saveSecret("tg_bot", tgTok);
                    applyRemoteSetting(remoteBox.isChecked(),
                            remotePin.getText().toString().trim());
                    updateClockAndSystems();
                    String key = keyInput.getText().toString().trim();
                    if (key.isEmpty()) {
                        Toast.makeText(this, store.hasApiKey()
                                ? "Settings save ho gayi"
                                : "Key khaali hai", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    store.saveApiKey(key);
                    GeminiClient.clearQuota(this);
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
        settingsDialog[0] = builder.show();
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
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.READ_PHONE_STATE);
        if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.ANSWER_PHONE_CALLS);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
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
        if (requestCode == REQ_MIC) {
            boolean granted = results.length > 0
                    && results[0] == PackageManager.PERMISSION_GRANTED;
            boolean test = micTestMode;
            boolean live = pendingLiveStart;
            pendingMicStart = false;
            pendingLiveStart = false;
            if (granted) {
                // Permission milte hi sunna shuru (pehle yahi miss tha).
                if (live) toggleLiveVoice();
                else startListening(test);
            } else {
                micTestMode = false;
                showMicPermissionDialog();
            }
            return;
        }
        if (pendingCommand != null) {
            String cmd = pendingCommand;
            pendingCommand = null;
            handleCommand(cmd);
        }
    }

    private void showMicPermissionDialog() {
        routeTag = "[OFFLINE]";
        addLog("JARVIS", "Mic ki permission nahi mili, Sir. "
                + "Settings me jaakar Microphone permission Allow karo, phir MIC dabao.");
        new AlertDialog.Builder(this)
                .setTitle("Mic permission chahiye")
                .setMessage("JARVIS ko tumhari awaaz sunne ke liye Microphone "
                        + "permission chahiye, Sir.\n\nSettings > Apps > JARVIS > "
                        + "Permissions > Microphone > Allow karo.")
                .setPositiveButton("Settings kholo", (d, w) -> {
                    try {
                        Intent i = new Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    } catch (Exception e) {
                        Toast.makeText(this, "Settings nahi khuli",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Baad me", null)
                .show();
    }

    private String micStatusLine() {
        boolean perm = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean rec = false;
        try { rec = SpeechRecognizer.isRecognitionAvailable(this); }
        catch (Exception ignored) { }
        String lang = prefs().getString("mic_lang", "hi-IN");
        boolean ear = store != null && store.hasApiKey();
        return "Permission: " + (perm ? "OK" : "NAHI mili")
                + " · Sunne ka tareeka: " + (ear
                        ? "Asal Kaan (mic record + Gemini, Hinglish)"
                        : "Phone recognizer (key dalo to Asal Kaan chalega)")
                + " · Recognizer: " + (rec ? "available" : "NAHI hai")
                + " · Language: " + lang;
    }

    // ---------------- Voice in / out ----------------

    // Voice presets: teeno MALE. Default sabse gehri male awaaz.
    // Phone me jo male Hindi/Indian-English voice milegi, wahi select hogi;
    // na mile to pitch gehri karke male feel rakha jayega aur Settings me
    // voice data install karne ka button milega.
    private String voicePreset() {
        return getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .getString("voice_preset", "ultron");
    }

    private String voicePresetLabel() {
        switch (voicePreset()) {
            case "jarvis": return "Male Jarvis (gehri, tez)";
            case "normal": return "Male Normal";
            default: return "Male Deep (sabse gehri)";
        }
    }

    private void setVoicePreset(String preset) {
        getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .edit().putString("voice_preset", preset).apply();
        applyVoicePreset();
    }

    private void applyVoicePreset() {
        if (tts == null) return;
        if (isFemaleCharacter()) {
            tts.setPitch(1.18f);
            tts.setSpeechRate(0.92f); // soft, emotional, dheere
            return;
        }
        int warp = prefs().getInt("voice_warp", -1);
        if (warp >= 0) {
            tts.setPitch(V5Engine.warpPitch(warp));
            tts.setSpeechRate(0.92f);
            return;
        }
        switch (voicePreset()) {
            case "jarvis":
                tts.setPitch(0.72f);
                tts.setSpeechRate(0.98f);
                break;
            case "normal":
                // Normal bhi male hi rahega, female pitch nahi.
                tts.setPitch(0.82f);
                tts.setSpeechRate(1.0f);
                break;
            default: // ultron
                tts.setPitch(0.60f);
                tts.setSpeechRate(0.92f);
                break;
        }
    }

    /**
     * Phone ki voices me se male Hindi voice chuno.
     * Google voice codes: Hindi male = hid/hie, female = hic/hia;
     * Indian English male = end/ene, female = enc/ena.
     * Naam me "male" likha ho to wo sabse pakka signal hai.
     */
    private void selectMaleVoice() {
        maleVoiceFound = false;
        maleVoiceName = "";
        try {
            if (tts == null || tts.getVoices() == null) return;
            Voice best = null;
            int bestScore = -1;
            for (Voice v : tts.getVoices()) {
                int score = maleVoiceScore(v);
                if (score > bestScore) {
                    bestScore = score;
                    best = v;
                }
            }
            if (best != null && bestScore >= 50) {
                if (tts.setVoice(best) == TextToSpeech.SUCCESS) {
                    maleVoiceFound = true;
                    maleVoiceName = best.getName();
                    return;
                }
            }
            // Male voice nahi mili: Hindi language rakho, pitch gehri rahegi.
            int r = tts.setLanguage(new Locale("hi", "IN"));
            if (r == TextToSpeech.LANG_MISSING_DATA
                    || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("en", "IN"));
            }
        } catch (Exception ignored) { }
    }

    private int maleVoiceScore(Voice v) {
        String name = v.getName() == null ? ""
                : v.getName().toLowerCase(Locale.ROOT);
        String features = v.getFeatures() == null ? ""
                : String.join(" ", v.getFeatures()).toLowerCase(Locale.ROOT);
        String all = name + " " + features;
        if (all.contains("female")) return -100;
        int score = 0;
        Locale loc = v.getLocale();
        String lang = loc == null ? "" : loc.getLanguage();
        String country = loc == null ? "" : loc.getCountry();
        if ("hi".equals(lang)) score += 60;
        else if ("en".equals(lang) && "IN".equals(country)) score += 45;
        else if ("en".equals(lang)) score += 25;
        else return -50; // doosri language ki male voice Hinglish bigaad degi
        if (all.contains("male")) score += 80;
        // Known Google male voice codes.
        String[] maleCodes = {"-x-hid", "-x-hie", "hi-in-hid", "hi-in-hie",
                "-x-end", "-x-ene", "en-in-end", "en-in-ene",
                "-x-gbb", "-x-gbd", "-x-tpa", "-x-tpb", "-x-tpd",
                "-x-iom", "-x-aub", "-x-aud"};
        for (String code : maleCodes) {
            if (name.contains(code)) score += 70;
        }
        // Known female codes ko pakka bahar rakho.
        String[] femaleCodes = {"-x-hic", "-x-hia", "hi-in-hic", "hi-in-hia",
                "-x-enc", "-x-ena", "en-in-enc", "en-in-ena",
                "-x-gba", "-x-gbc", "-x-tpc", "-x-tpe", "-x-tpf"};
        for (String code : femaleCodes) {
            if (name.contains(code)) return -100;
        }
        if (name.contains("local")) score += 5; // offline voice tez khulti hai
        if (v.isNetworkConnectionRequired()) score -= 3;
        return score;
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                int r = tts.setLanguage(new Locale("hi", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(new Locale("en", "IN"));
                }
                selectVoiceForCharacter();
                applyVoicePreset();
                // Engine garam karo: pehli awaaz me der na lage (silent).
                try {
                    Bundle silent = new Bundle();
                    silent.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0f);
                    tts.speak(" ", TextToSpeech.QUEUE_FLUSH, silent, "jarvis-warmup");
                } catch (Exception ignored) { }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {
                        if (!listening) setHudState(HudRingView.State.SPEAKING);
                        runOnUiThread(() -> refreshMicUi());
                    }
                    @Override public void onRangeStart(String id, int start, int end, int frame) {
                        // TTS bata raha hai kaunsa hissa bol raha hai:
                        // Zeno ke lips wahi le jao, awaaz se sync rahenge.
                        runOnUiThread(() -> {
                            if (femaleAvatar != null) femaleAvatar.lipSeekChar(start);
                            if (maleAvatar != null) maleAvatar.lipSeekChar(start);
                            if (male3d != null) male3d.lipSeekChar(start);
                        });
                    }
                    @Override public void onDone(String id) { utteranceFinished(id); }
                    @Override public void onError(String id) { utteranceFinished(id); }
                });
            }
        });
    }

    private void utteranceFinished(String id) {
        // Stale callback (flush/stop/warmup wali purani boli): ignore.
        // Yahi nayi boli ko beech me kaat kar loop banata tha.
        if (!utterances.finish(id)) return;
        runOnUiThread(() -> {
            pendingUtterances = utterances.size();
            if (!utterances.isEmpty()) { refreshMicUi(); return; }
            if (femaleAvatar != null) femaleAvatar.utteranceDone();
            if (maleAvatar != null) maleAvatar.utteranceDone();
            if (male3d != null) male3d.utteranceDone();
            if (pendingUtterances == 0) {
                stopBargeInMonitor();
                if (!listening && hudState == HudRingView.State.SPEAKING) {
                    setHudState(HudRingView.State.IDLE);
                }
                // Baat-cheet mode: jawab khatam, turant dobara suno.
                if (conversationMode && !micMuted && !listening && !micTestMode
                        && (liveVoice == null || !liveVoice.isRunning())) {
                    uiHandler.postDelayed(() -> {
                        if (conversationMode && !micMuted && !listening
                                && utterances.isEmpty()
                                && (tts == null || !tts.isSpeaking())) {
                            startListening(false);
                        }
                    }, 350);
                }
            }
        });
    }

    /**
     * Barge-in monitor: JARVIS bol raha ho aur user beech me bole,
     * to awaaz pakad kar turant ruk jao aur sunna shuru karo.
     * Echo canceller ke saath taaki apni awaaz par na ruke.
     */
    private void startBargeInMonitor() {
        if (!conversationMode || bargeInRunning) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        bargeInRunning = true;
        new Thread(() -> {
            AudioRecord rec = null;
            AcousticEchoCanceler aec = null;
            NoiseSuppressor ns = null;
            AutomaticGainControl agc = null;
            try {
                int minBuf = AudioRecord.getMinBufferSize(16000,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                        16000, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minBuf * 2, 16384));
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) return;
                bargeInRecorder = rec;
                try {
                    boolean noiseOn = noiseReduceOn();
                    if (AcousticEchoCanceler.isAvailable()) {
                        aec = AcousticEchoCanceler.create(rec.getAudioSessionId());
                        if (aec != null) aec.setEnabled(noiseOn);
                    }
                    if (NoiseSuppressor.isAvailable()) {
                        ns = NoiseSuppressor.create(rec.getAudioSessionId());
                        if (ns != null) ns.setEnabled(noiseOn);
                    }
                    if (AutomaticGainControl.isAvailable()) {
                        agc = AutomaticGainControl.create(rec.getAudioSessionId());
                        if (agc != null) agc.setEnabled(noiseOn);
                    }
                } catch (Exception ignored) { }
                rec.startRecording();
                byte[] buf = new byte[3200]; // 100 ms
                long startedAt = System.currentTimeMillis();
                int loudFrames = 0;
                while (bargeInRunning && conversationMode) {
                    int read = rec.read(buf, 0, buf.length);
                    if (read <= 0) continue;
                    // Pehle 800 ms apni awaaz ka echo ignore karo.
                    if (System.currentTimeMillis() - startedAt < 800) continue;
                    double level = pcmLevel(buf, read);
                    if (level > 0.42) {
                        loudFrames++;
                    } else {
                        loudFrames = 0;
                    }
                    // Lagatar ~300 ms tez awaaz = user beech me bola.
                    if (loudFrames >= 3) {
                        bargeInRunning = false;
                        runOnUiThread(() -> {
                            stopSpeaking();
                            statusView.setText("Ruk gaya Sir, sun raha hoon 🎤");
                            startListening(false);
                        });
                        break;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                bargeInRunning = false;
                try { if (rec != null) { rec.stop(); rec.release(); } }
                catch (Exception ignored) { }
                try { if (aec != null) aec.release(); } catch (Exception ignored) { }
                try { if (ns != null) ns.release(); } catch (Exception ignored) { }
                try { if (agc != null) agc.release(); } catch (Exception ignored) { }
                if (bargeInRecorder == rec) bargeInRecorder = null;
            }
        }, "jarvis-barge-in").start();
    }

    private void stopBargeInMonitor() {
        bargeInRunning = false;
        // Recorder turant chhodo, warna recognizer ko mic busy milta hai.
        AudioRecord rec = bargeInRecorder;
        bargeInRecorder = null;
        if (rec != null) {
            try { rec.stop(); } catch (Exception ignored) { }
            try { rec.release(); } catch (Exception ignored) { }
        }
    }

    private double pcmLevel(byte[] pcm, int length) {
        long sum = 0;
        int samples = length / 2;
        if (samples == 0) return 0;
        for (int i = 0; i + 1 < length; i += 2) {
            int sample = (pcm[i] & 0xff) | (pcm[i + 1] << 8);
            sum += (long) sample * sample;
        }
        double rms = Math.sqrt(sum / (double) samples) / 32768.0;
        return Math.min(1.0, rms * 3.0);
    }

    /** Barge-in: stop any speech immediately (mic tap / new command). */
    private void stopSpeaking() {
        stopBargeInMonitor();
        if (tts != null) tts.stop();
        if (higgsPlayer != null) {
            try { higgsPlayer.stop(); } catch (Exception ignored) { }
            higgsPlayer.release();
            higgsPlayer = null;
        }
        pendingUtterances = 0;
        utterances.clear();
    }

    private void interruptAll() {
        micMuted = true;
        conversationMode = false;
        stopSpeaking();
        continuousListening = false;
        if (recognizer != null && listening) {
            try { recognizer.stopListening(); } catch (Exception ignored) { }
            stopUiListening();
        }
        if (liveVoice != null && liveVoice.isRunning()) {
            liveVoice.stop();
            liveButton.setText("LIVE VOICE");
        }
        setHudState(HudRingView.State.IDLE);
        statusView.setText(V89Engine.micStatus(V89Engine.MicState.MUTED));
        refreshMicUi();
    }

    private void applyEmotionVoice(String emotion) {
        if (tts == null) return;
        applyVoicePreset();
        switch (emotion) {
            case "frustration":
            case "sadness":
            case "fear":
                // Shaant, dheemi awaaz.
                tts.setSpeechRate(0.88f);
                break;
            case "enthusiasm":
                tts.setSpeechRate(1.02f);
                break;
            case "urgency":
                tts.setSpeechRate(1.08f);
                break;
            default:
                break;
        }
    }

    private void speak(String text) {
        String clean = text.replaceAll("[*_#`]", "").trim();
        if (clean.isEmpty()) return;
        String emotion = ProviderClient.detectEmotion(lastUserText);
        if (prefs().getBoolean("higgs_on", false) && store.hasSecret("higgs")) {
            setHudState(HudRingView.State.SPEAKING);
            ProviderClient.synthesizeHiggs(this, store.getSecret("higgs"),
                    prefs().getString("higgs_voice", "murdock"),
                    clean, emotion, new ProviderClient.FileCallback() {
                        @Override public void onResult(File file) {
                            runOnUiThread(() -> playHiggsFile(file, clean));
                        }
                        @Override public void onError(String message) {
                            runOnUiThread(() -> {
                                addLog("JARVIS", message + " Phone ki male voice use kar raha hoon.");
                                speakLocal(clean, emotion);
                            });
                        }
                    });
            return;
        }
        speakLocal(clean, emotion);
    }

    private void speakLocal(String clean, String emotion) {
        if (ttsReady && tts != null) {
            applyEmotionVoice(emotion);
            String uid = "jarvis-" + (++utteranceSeq);
            utterances.begin(uid, true);
            pendingUtterances = utterances.size();
            if (femaleAvatar != null) femaleAvatar.speakText(clean, true);
            if (maleAvatar != null) maleAvatar.speakText(clean, true);
            if (male3d != null) male3d.speakText(clean, true);
            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
            params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,
                    AudioManager.STREAM_MUSIC);
            int r = tts.speak(clean, TextToSpeech.QUEUE_FLUSH, params, uid);
            if (r == TextToSpeech.ERROR) {
                utterances.finish(uid);
                pendingUtterances = utterances.size();
                addLog("JARVIS", "Awaaz nahi nikli (TTS error). "
                        + "Settings me Awaaz test dabao.");
            }
            startBargeInMonitor();
        }
    }

    private void playHiggsFile(File file, String fallbackText) {
        try {
            if (higgsPlayer != null) higgsPlayer.release();
            higgsPlayer = new MediaPlayer();
            higgsPlayer.setDataSource(file.getAbsolutePath());
            higgsPlayer.setOnCompletionListener(mp -> {
                if (femaleAvatar != null) femaleAvatar.utteranceDone();
            if (maleAvatar != null) maleAvatar.utteranceDone();
            if (male3d != null) male3d.utteranceDone();
                setHudState(HudRingView.State.IDLE);
                mp.release();
                if (higgsPlayer == mp) higgsPlayer = null;
            });
            higgsPlayer.setOnErrorListener((mp, what, extra) -> {
                speakLocal(fallbackText, "neutral");
                return true;
            });
            higgsPlayer.prepare();
            if (femaleAvatar != null) femaleAvatar.speakText(fallbackText, true);
            if (maleAvatar != null) maleAvatar.speakText(fallbackText, true);
            if (male3d != null) male3d.speakText(fallbackText, true);
            setHudState(HudRingView.State.SPEAKING);
            higgsPlayer.start();
        } catch (Exception e) {
            speakLocal(fallbackText, "neutral");
        }
    }

    /** Queue one sentence after the current speech (streaming answers). */
    private void speakQueued(String text, boolean first) {
        if (ttsReady && tts != null) {
            String clean = text.replaceAll("[*_#`]", "").trim();
            if (clean.isEmpty()) return;
            String uid = "jarvis-" + (++utteranceSeq);
            utterances.begin(uid, first);
            pendingUtterances = utterances.size();
            if (femaleAvatar != null) femaleAvatar.speakText(clean, first);
            if (maleAvatar != null) maleAvatar.speakText(clean, first);
            if (male3d != null) male3d.speakText(clean, first);
            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
            params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,
                    AudioManager.STREAM_MUSIC);
            tts.speak(clean,
                    first ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                    params, uid);
            startBargeInMonitor();
        }
    }

    private void toggleListening() {
        // v8.10 mic toggle: sunte/bolte waqt dabao = MUTE, mute par dabao
        // = sunna shuru + reply. Haalat button par saaf dikhti hai.
        V89Engine.MicState next = V89Engine.micTap(
                micMuted && !listening ? V89Engine.MicState.MUTED : micState());
        if (next == V89Engine.MicState.MUTED) {
            micMuted = true;
            conversationMode = false;
            continuousListening = false;
            stopSpeaking();
            earRecorder.cancel();
            if (recognizer != null && listening) {
                try { recognizer.stopListening(); } catch (Exception ignored) { }
            }
            stopUiListening();
            setHudState(HudRingView.State.IDLE);
            statusView.setText(V89Engine.micStatus(V89Engine.MicState.MUTED));
            refreshMicUi();
            return;
        }
        micMuted = false;
        conversationMode = true;
        emptyStreak = 0;
        SystemService.pauseWakeListening();
        stopSpeaking();
        refreshMicUi();
        startListening(false);
    }

    /**
     * v4.3 in-app fast mic. Purani dikkat: silence timeout 400-500ms bahut chhota tha
     * (bolne se pehle hi band), permission milne par sunna dobara shuru nahi
     * hota tha, aur hi-IN fail ho to koi fallback nahi tha.
     */
    private void startListening(boolean testMode) {
        if (micMuted && !testMode) {
            statusView.setText(V89Engine.micStatus(V89Engine.MicState.MUTED));
            refreshMicUi();
            return;
        }
        listenStartedAt = System.currentTimeMillis();
        micTestMode = testMode;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingMicStart = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            statusView.setText("Mic permission maang raha hoon...");
            return;
        }
        // v8.12 LIMIT BACHANA: pehle phone ka apna recognizer (API
        // zero). v8.11 me har baat pehle Gemini transcription par
        // jaati thi — ek baat = 2 request, free limit aise khatm hui.
        // API wala kaan sirf tab: setting ON ho AUR recognizer fail
        // ho chuka ho (neeche handleMicError se), ya mic test me
        // setting ON ho.
        boolean hasKey = store != null && store.hasApiKey();
        if (testMode && ApiBudget.useApiEarForTest(apiEarOn(), hasKey,
                GeminiClient.quotaBlocked(this))) {
            startEarListening(true);
            return;
        }
        boolean onDeviceAvailable = Build.VERSION.SDK_INT >= 31
                && SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
        if (!onDeviceAvailable && !SpeechRecognizer.isRecognitionAvailable(this)) {
            // Recognizer hai hi nahi: setting ON ho to API wala kaan,
            // warna saaf batao. Google popup kabhi nahi khulega.
            if (ApiBudget.useApiEar(apiEarOn(), hasKey,
                    GeminiClient.quotaBlocked(this), true)) {
                startEarListening(testMode);
                return;
            }
            conversationMode = false;
            routeTag = "[OFFLINE]";
            reply("Is phone me app ke andar sunne wala recognizer nahi mila, Sir. "
                    + "Settings me \"API se sunna\" ON karo to Gemini se "
                    + "sununga (limit lagegi), ya neeche type karke command "
                    + "do — offline kaam bina API chalega.");
            return;
        }
        micTriedOnDevice = false;
        SystemService.pauseWakeListening();
        stopSpeaking();
        requestMicAudioFocus();
        micRetryUsed = false;
        micLangChain = MicSupport.languageChain(
                prefs().getString("mic_lang", "hi-IN"),
                MicSupport.deviceLanguageTag());
        micLangIndex = 0;
        beginRecognize();
    }

    /**
     * v8.11 Asal Kaan: mic se asal audio record karo, level bar screen par
     * hilta dikhe, bolna ruke to Gemini Hinglish transcript de, phir wahi
     * command chale. Kuch na sune to wajah saaf — "phir boliye" loop nahi.
     * Mic test me 3 sec pakki recording, phir "jo suna" text me dikhta hai.
     */
    private void startEarListening(final boolean testMode) {
        micTestMode = testMode;
        SystemService.pauseWakeListening();
        stopSpeaking();
        requestMicAudioFocus();
        listening = true;
        refreshMicUi();
        setHudState(HudRingView.State.LISTENING);
        statusView.setText(testMode
                ? "🎤 Mic test: 3 sec bolo, level bar dekho"
                : "🎤 SUN RAHA HU — bolo Sir " + VoiceEar.levelBar(0f));
        earRecorder.start(this, testMode ? 3000 : 0, noiseReduceOn(),
                new MicRecorder.Listener() {
            @Override public void onLevel(float level) {
                runOnUiThread(() -> {
                    if (hudRing != null) hudRing.setAudioLevel(level);
                    if (maleAvatar != null) maleAvatar.setLevel(level);
                    if (male3d != null) male3d.setLevel(level);
                    if (femaleAvatar != null) femaleAvatar.setLevel(level);
                    if (listening) {
                        statusView.setText("🎤 SUN RAHA HU — bolo Sir "
                                + VoiceEar.levelBar(level));
                    }
                });
            }

            @Override public void onDone(byte[] wav, float peak,
                                         boolean heardSpeech, long durationMs) {
                runOnUiThread(() -> onEarRecorded(testMode, wav, peak,
                        heardSpeech, durationMs));
            }

            @Override public void onError(String reason) {
                runOnUiThread(() -> {
                    boolean test = micTestMode;
                    micTestMode = false;
                    stopUiListening();
                    conversationMode = false;
                    micMuted = true;
                    refreshMicUi();
                    routeTag = "[OFFLINE]";
                    addLog(characterDisplayName(), reason);
                    if (test) showEarTestResult("", 0f, reason);
                    else reply(reason);
                });
            }
        });
    }

    private void onEarRecorded(boolean testMode, byte[] wav, float peak,
                               boolean heardSpeech, long durationMs) {
        micTestMode = false;
        stopUiListening();
        boolean hasPerm = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasKey = store != null && store.hasApiKey();
        if (!heardSpeech || peak < 0.07f) {
            // Awaaz mic tak pahunchi hi nahi — wajah saaf, loop nahi.
            String why = VoiceEar.diagnosis(hasPerm, hasKey, heardSpeech,
                    peak, null);
            conversationMode = false;
            micMuted = true;
            refreshMicUi();
            routeTag = "[OFFLINE]";
            addLog(characterDisplayName(), why
                    + " (peak level " + Math.round(peak * 100) + "%)");
            if (testMode) showEarTestResult("", peak, why);
            else reply(why);
            return;
        }
        setHudState(HudRingView.State.THINKING);
        statusView.setText("Samajh raha hoon... 🎤");
        final long startedAt = System.currentTimeMillis();
        GeminiClient.transcribeAudio(this, store.getApiKey(), wav,
                new GeminiClient.Callback() {
            @Override public void onResult(String heard) {
                runOnUiThread(() -> {
                    String clean = heard == null ? "" : heard.trim();
                    if (clean.isEmpty()) {
                        String why = VoiceEar.diagnosis(hasPerm, hasKey,
                                true, peak, null);
                        conversationMode = false;
                        micMuted = true;
                        refreshMicUi();
                        routeTag = "[OFFLINE]";
                        addLog(characterDisplayName(), why);
                        if (testMode) showEarTestResult("", peak, why);
                        else reply(why);
                        return;
                    }
                    emptyStreak = 0;
                    long ms = System.currentTimeMillis() - startedAt;
                    statusView.setText("Suna " + V89Engine.latencyLabel(ms)
                            + " me — jawab de raha hu");
                    if (testMode) {
                        showEarTestResult(clean, peak, null);
                    } else {
                        // Jo suna, screen par saaf dikhe, phir command chale.
                        addLog("🎤 Suna", clean);
                        handleCommand(clean);
                    }
                });
            }

            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    String why = VoiceEar.diagnosis(hasPerm, hasKey,
                            true, peak, message);
                    conversationMode = false;
                    micMuted = true;
                    refreshMicUi();
                    routeTag = "[ONLINE]";
                    addLog(characterDisplayName(), why);
                    if (testMode) showEarTestResult("", peak, why);
                    else reply(why);
                });
            }
        });
    }

    /** Mic test ka result: level + jo suna, ek tap me pakka. */
    private void showEarTestResult(String heard, float peak, String why) {
        routeTag = "[ONLINE]";
        String level = "Mic level peak: " + Math.round(peak * 100) + "% "
                + VoiceEar.levelBar(peak);
        if (heard != null && !heard.isEmpty()) {
            addLog(characterDisplayName(), "Mic test OK. Maine suna: \""
                    + heard + "\"\n" + level);
            reply("Mic test ho gaya, Sir. Maine suna: " + heard);
            new AlertDialog.Builder(this)
                    .setTitle("🎤 Mic test OK")
                    .setMessage("Maine suna:\n\"" + heard + "\"\n\n" + level
                            + "\n\nAb MIC dabakar koi bhi command bolo, "
                            + "main sununga.")
                    .setPositiveButton("Theek hai", null)
                    .show();
        } else {
            addLog(characterDisplayName(), "Mic test me kuch suna nahi.\n"
                    + level + "\n" + (why == null ? "" : why));
            reply("Mic test me kuch suna nahi, Sir. Wajah screen par hai.");
            new AlertDialog.Builder(this)
                    .setTitle("🎤 Mic test")
                    .setMessage(level + "\n\n"
                            + (why == null ? "Kuch suna nahi, Sir." : why))
                    .setPositiveButton("Theek hai", null)
                    .show();
        }
    }

    private void requestMicAudioFocus() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            micFocusRequest = new AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChange -> { })
                    .build();
            am.requestAudioFocus(micFocusRequest);
        } catch (Exception ignored) { }
    }

    private void abandonMicAudioFocus() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null && micFocusRequest != null) {
                am.abandonAudioFocusRequest(micFocusRequest);
            }
        } catch (Exception ignored) { }
        micFocusRequest = null;
    }

    private String currentMicLang() {
        if (micLangChain == null || micLangChain.isEmpty()) return "hi-IN";
        int i = Math.min(micLangIndex, micLangChain.size() - 1);
        return micLangChain.get(i);
    }

    private void beginRecognize() {
        // Har session se pehle purana recognizer destroy, naya main thread par.
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
        heardSpeech = false;
        lastPartial = "";
        final String lang = currentMicLang();
        micOnDevice = false;
        try {
            // Pehle phone ke andar wala recognizer: tez, offline, koi popup nahi.
            if (!micTriedOnDevice && Build.VERSION.SDK_INT >= 31
                    && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
                micOnDevice = recognizer != null;
                micTriedOnDevice = true;
            }
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            }
        } catch (Exception e) {
            recognizer = null;
        }
        if (recognizer == null) {
            stopUiListening();
            conversationMode = false;
            routeTag = "[OFFLINE]";
            reply("App ke andar mic start nahi hua, Sir. MIC dobara dabao "
                    + "ya neeche type karo. Google wala popup nahi khulega.");
            return;
        }
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) {
                statusView.setText("Listening... bolo Sir 🎤");
            }
            @Override public void onBeginningOfSpeech() {
                heardSpeech = true;
                statusView.setText("Sun raha hoon... 🎤");
            }
            @Override public void onRmsChanged(float v) {
                float level = MicSupport.rmsLevel(v);
                if (hudRing != null) hudRing.setAudioLevel(level);
                if (maleAvatar != null) maleAvatar.setLevel(level);
                if (male3d != null) male3d.setLevel(level);
                if (femaleAvatar != null) femaleAvatar.setLevel(level);
                if (listening && lastPartial.isEmpty()) {
                    statusView.setText("Listening... bolo Sir "
                            + MicSupport.levelBar(level));
                }
            }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() {
                statusView.setText("Samajh raha hoon...");
            }
            @Override public void onError(int error) {
                handleMicError(error, lang);
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> list = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                String heard = (list != null && !list.isEmpty())
                        ? list.get(0).trim() : "";
                // Jo language chali, wahi agli baar pehle try hogi.
                prefs().edit().putString("mic_lang", lang).apply();
                boolean test = micTestMode;
                micTestMode = false;
                long heardMs = listenStartedAt > 0
                        ? System.currentTimeMillis() - listenStartedAt : -1;
                stopUiListening();
                if (heardMs >= 0) {
                    statusView.setText("Suna " + V89Engine.latencyLabel(heardMs)
                            + " me — jawab de raha hu");
                }
                if (heard.isEmpty() && !test) {
                    handleEmptyHeard();
                } else if (heard.isEmpty()) {
                    showMicTestResult(null, lang);
                } else if (test) {
                    emptyStreak = 0;
                    showMicTestResult(heard, lang);
                } else {
                    emptyStreak = 0;
                    handleCommand(heard);
                }
            }
            @Override public void onPartialResults(Bundle p) {
                ArrayList<String> list = p.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()
                        && !list.get(0).trim().isEmpty()) {
                    heardSpeech = true;
                    lastPartial = list.get(0).trim();
                    if (V89Engine.partialFastCommand(lastPartial)) {
                        micMuted = true;
                        conversationMode = false;
                        stopSpeaking();
                        if (recognizer != null) {
                            try { recognizer.stopListening(); }
                            catch (Exception ignored) { }
                        }
                        stopUiListening();
                        statusView.setText(
                                V89Engine.micStatus(V89Engine.MicState.MUTED));
                        refreshMicUi();
                        return;
                    }
                    String shown = lastPartial.length() > 42
                            ? lastPartial.substring(0, 42) + "..." : lastPartial;
                    runOnUiThread(() -> statusView.setText("🎤 " + shown));
                }
            }
            @Override public void onEvent(int t, Bundle p) { }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        if (micOnDevice) {
            // Phone ke andar hi sunega — internet/API bilkul nahi.
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        }
        // Tez reply: bolna rukte hi ~0.9s me jawab shuru.
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, MicSupport.COMPLETE_SILENCE_MS);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, MicSupport.POSSIBLY_COMPLETE_SILENCE_MS);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MicSupport.MINIMUM_LENGTH_MS);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo Sir, sun raha hoon");
        // UI turant Listening dikhaye, onReady ka intezaar nahi.
        listening = true;
        refreshMicUi();
        setHudState(HudRingView.State.LISTENING);
        statusView.setText("Listening... bolo Sir 🎤");
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            stopUiListening();
            if (micOnDevice) {
                // On-device fail: app ke andar wale dusre recognizer se retry.
                micOnDevice = false;
                uiHandler.postDelayed(() -> {
                    if (!isFinishing()) beginRecognize();
                }, 300);
                return;
            }
            conversationMode = false;
            routeTag = "[OFFLINE]";
            reply("Mic start nahi hua, Sir. MIC dobara dabao ya type karo.");
            return;
        }
        if (micTestMode) {
            // Test mode: zyada der atke to khud band karke result dikhao.
            uiHandler.postDelayed(() -> {
                if (micTestMode && listening && recognizer != null) {
                    try { recognizer.stopListening(); } catch (Exception ignored) { }
                }
            }, 8000);
        }
    }

    private void handleMicError(int error, String lang) {
        // On-device recognizer fail ho to app ke andar hi dusra recognizer.
        // Google wala popup kabhi nahi khulega.
        if (micOnDevice && !MicSupport.isPermissionError(error)) {
            micOnDevice = false;
            statusView.setText("App ke andar dobara sun raha hoon 🎤");
            uiHandler.postDelayed(() -> {
                if (!isFinishing()) beginRecognize();
            }, 300);
            return;
        }
        // Language fail: agli language se apne aap retry.
        if (MicSupport.isLanguageError(error)
                && micLangIndex + 1 < micLangChain.size()) {
            micLangIndex++;
            statusView.setText("Language badal kar sun raha hoon: "
                    + currentMicLang());
            uiHandler.postDelayed(() -> {
                if (!isFinishing()) beginRecognize();
            }, 350);
            return;
        }
        // v8.10: khaali/busy/server galti par error BOLNA band.
        // Pehle yahi "kuch suna nahi" bol-bol kar loop banta tha aur
        // user ki awaaz usi me dab jaati thi. Chup dobara suno;
        // 3 baar khaali rahe to ek baar bolkar mic band kar do.
        if (!micTestMode && (conversationMode || continuousListening)
                && (error == SpeechRecognizer.ERROR_NO_MATCH
                || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                || error == SpeechRecognizer.ERROR_SERVER
                || error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                || error == SpeechRecognizer.ERROR_AUDIO
                || error == SpeechRecognizer.ERROR_CLIENT)) {
            stopUiListening();
            handleEmptyHeard();
            return;
        }
        // Ek auto-retry: busy/audio/client/no-match par.
        if (MicSupport.isRetryable(error) && !micRetryUsed && !micTestMode) {
            micRetryUsed = true;
            statusView.setText(MicSupport.errorMessage(error));
            uiHandler.postDelayed(() -> {
                if (!isFinishing()) beginRecognize();
            }, 700);
            return;
        }
        // v8.12: recognizer asal me fail ho gaya. Setting ON ho to
        // EK baar API wale kaan se suno (limit lagegi, isliye default
        // OFF hai). Permission galti par API bhi nahi chalegi.
        if (!MicSupport.isPermissionError(error)
                && ApiBudget.useApiEar(apiEarOn(),
                        store != null && store.hasApiKey(),
                        GeminiClient.quotaBlocked(this), true)) {
            boolean test = micTestMode;
            statusView.setText("Phone ka recognizer fail — API se sun raha hoon 🎤");
            startEarListening(test);
            return;
        }
        boolean test = micTestMode;
        micTestMode = false;
        stopUiListening();
        routeTag = "[OFFLINE]";
        if (MicSupport.isPermissionError(error)) {
            showMicPermissionDialog();
            return;
        }
        if (test) {
            showMicTestResult(null, lang);
            addLog("JARVIS", MicSupport.errorMessage(error)
                    + " (code " + error + ")");
            return;
        }
        if (MicSupport.needsFallbackScreen(error)) {
            // Popup nahi: app ke andar hi ek aur try, phir saaf batao.
            if (!micRetryUsed) {
                micRetryUsed = true;
                statusView.setText("App ke andar dobara sun raha hoon 🎤");
                uiHandler.postDelayed(() -> {
                    if (!isFinishing()) beginRecognize();
                }, 500);
                return;
            }
            conversationMode = false;
            reply(MicSupport.errorMessage(error)
                    + " Neeche type karke bhi command de sakte ho, Sir.");
            return;
        }
        reply(MicSupport.errorMessage(error));
    }

    /** Khaali suna: 2 baar chup dobara suno, teesri baar ek hint + band. */
    private void handleEmptyHeard() {
        emptyStreak++;
        if (MicSupport.emptyResultAction(emptyStreak) == 0
                && (conversationMode || continuousListening)
                && !micMuted) {
            statusView.setText("Listening... bolo Sir 🎤");
            uiHandler.postDelayed(() -> {
                if ((conversationMode || continuousListening)
                        && !micMuted && !listening
                        && (tts == null || !tts.isSpeaking())) {
                    startListening(false);
                }
            }, 450);
            return;
        }
        // Teesri baar bhi khaali: ek hi baar bolo, phir mic saaf band.
        emptyStreak = 0;
        conversationMode = false;
        continuousListening = false;
        micMuted = true;
        refreshMicUi();
        reply("Kuch suna nahi, Sir. MIC dabakar phone ke paas bolo, "
                + "main sununga.");
    }

    private void showMicTestResult(String heard, String lang) {
        routeTag = "[OFFLINE]";
        String status = micStatusLine();
        if (heard != null && !heard.isEmpty()) {
            addLog("JARVIS", "Mic test OK, Sir. Maine suna: \"" + heard
                    + "\"\n" + status);
            reply("Mic test ho gaya, Sir. Maine suna: " + heard);
        } else {
            addLog("JARVIS", "Mic test me kuch suna nahi, Sir.\n" + status
                    + "\nHeadset/Bluetooth laga ho to hata kar phone ke mic "
                    + "ke paas bolo. Phir bhi na sune to is status ka "
                    + "screenshot bhej do.");
            reply("Mic test me kuch suna nahi, Sir. Status screen par dikh raha hai.");
        }
        new AlertDialog.Builder(this)
                .setTitle(heard != null && !heard.isEmpty()
                        ? "🎤 Mic test OK" : "🎤 Mic test")
                .setMessage((heard != null && !heard.isEmpty()
                        ? "Maine suna:\n\"" + heard + "\"\n\n"
                        : "Kuch suna nahi, Sir.\n\n") + status
                        + "\nLanguage try hui: " + lang)
                .setPositiveButton("Theek hai", null)
                .show();
    }

    private void stopUiListening() {
        listening = false;
        abandonMicAudioFocus();
        if (hudRing != null) hudRing.setAudioLevel(0f);
        refreshMicUi();
        setHudState(HudRingView.State.IDLE);
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(clockTick);
        conversationMode = false;
        stopBargeInMonitor();
        continuousListening = false;
        if (liveVoice != null) liveVoice.stop();
        if (remoteDashboard != null) remoteDashboard.stop();
        if (higgsPlayer != null) { higgsPlayer.release(); higgsPlayer = null; }
        earRecorder.cancel();
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    // ---------------- Command engine ----------------

    private void handleCommand(String raw) {
        String cmd = raw.trim();
        if (cmd.isEmpty()) return;
        lastUserText = cmd;
        if (liveVoice == null || !liveVoice.isRunning()) stopSpeaking();
        addLog("You", cmd);
        if (autoMemoryOn()) {
            memory.addConversation("You", cmd);
            String fact = CommandParser.autoLearnFact(cmd);
            if (fact != null) {
                memory.add(fact);
                if (DualCharacter.isCommonFact(fact)) {
                    (isFemaleCharacter() ? maleMemory : femaleMemory).add(fact);
                }
            }
        }
        String s = " " + cmd.toLowerCase(Locale.ROOT).replaceAll("[?.!,]", " ").trim() + " ";
        if (s.startsWith(" jarvis ") && s.trim().length() > 6) {
            s = " " + s.trim().substring(6).trim() + " ";
        }
        if (s.startsWith(" hey zeno ") && s.trim().length() > 9) {
            s = " " + s.trim().substring(9).trim() + " ";
        } else if (s.startsWith(" hey miss mexo ") && s.trim().length() > 13) {
            s = " " + s.trim().substring(13).trim() + " ";
        } else if (s.startsWith(" hey ultron ") && s.trim().length() > 10) {
            s = " " + s.trim().substring(10).trim() + " ";
        } else if (s.startsWith(" ultron ") && s.trim().length() > 6) {
            s = " " + s.trim().substring(6).trim() + " ";
        }
        // v4.1 offline-first router: pehle tay karo API lagegi ya nahi.
        routeTag = OfflineRouter.tag(OfflineRouter.classify(cmd));
        routeTag = "[OFFLINE]";
        // Final-send confirm ka jawab (haan/na)
        if (pendingVoiceConfirm != null) {
            Boolean yn = AppAutomation.parseYesNo(cmd);
            if (yn != null) {
                Runnable run = pendingVoiceConfirm;
                String what = pendingConfirmWhat;
                pendingVoiceConfirm = null;
                pendingConfirmWhat = null;
                if (yn) {
                    bypassConfirmOnce = true;
                    run.run();
                } else {
                    reply("Theek hai, Sir, " + what + " nahi bheja. Ruk gaya.");
                }
                return;
            }
            pendingVoiceConfirm = null;
            pendingConfirmWhat = null;
        }
        // Final-send confirm setting voice se
        Boolean confirmSetting = AppAutomation.parseConfirmSetting(cmd);
        if (confirmSetting != null) {
            prefs().edit().putBoolean("final_send_confirm", confirmSetting).apply();
            reply(confirmSetting
                    ? "Theek hai, Sir. Ab message bhejne se pehle main "
                            + "\"bhej du?\" poochhunga."
                    : "Theek hai, Sir. Ab bina confirm seedha final send "
                            + "kar dunga. Wapas chahiye to bolo "
                            + "\"confirm karke bhejo\".");
            return;
        }
        // AI app me prompt: "ChatGPT kholo aur dog ki image banao"
        AppAutomation.AiTask aiTask = AppAutomation.parseAiTask(cmd);
        if (aiTask != null) {
            runAiTask(aiTask);
            return;
        }
        // Image download + named folder: "image download kar lo Dogs folder me"
        String dlFolder = AppAutomation.parseDownloadFolder(cmd);
        if (dlFolder != null) {
            runDownloadImage(dlFolder);
            return;
        }
        // Greeting turant, bina API, bolke bhi.
        // Creator sawaal turant, bina API: "Mujhe Mexo ne banaya hai, Sir."
        String creator = OfflineRouter.creatorReply(cmd);
        if (creator != null) {
            reply(creator);
            return;
        }
        String greeting = OfflineRouter.greetingReply(cmd);
        if (greeting != null) {
            reply(isFemaleCharacter()
                    ? DualCharacter.greeting(character(), femaleName()) : greeting);
            return;
        }
        // v7 dual character switch (voice se)
        String switchTo = DualCharacter.parseSwitch(cmd, femaleName());
        if (switchTo != null) {
            String target = "toggle".equals(switchTo)
                    ? (isFemaleCharacter() ? DualCharacter.MALE : DualCharacter.FEMALE)
                    : switchTo;
            switchCharacter(target, true);
            return;
        }
        // Zeno personality (care/mood/jealous/gussa) — offline, Zeno.java se.
        // Gussa level female prefs me rehta hai, sorry par maan jati hai.
        if (isFemaleCharacter()) {
            int[] gussaOut = new int[]{prefs().getInt("zeno_gussa", 0)};
            String care = Zeno.reply(cmd, femaleName(), gussaOut[0], gussaOut);
            prefs().edit().putInt("zeno_gussa", gussaOut[0]).apply();
            if (care != null) {
                routeTag = "[OFFLINE]";
                femaleMemory.add("Mood/care note: " + cmd);
                reply(care);
                return;
            }
        }

        // v8.0 PC Mirror actions (flight, game update, notifications...)
        String pcAction = PcMirror.parseAction(cmd);
        if (pcAction != null && handlePcMirrorAction(pcAction, cmd)) return;

        try {
            // Shortcut sikhao: "jab main bolu study mode to YouTube pe lofi chalao"
            String[] custom = CommandParser.parseCustomCommand(cmd);
            if (custom != null) {
                memory.saveCustomCommand(custom[0], custom[1]);
                reply("Seekh liya, Sir. Ab jab tum \"" + custom[0]
                        + "\" bologe, main ye karunga: " + custom[1]);
                return;
            }
            if (!executingCustomCommand) {
                String action = memory.customCommandFor(s.trim());
                if (action != null) {
                    executingCustomCommand = true;
                    try {
                        handleCommand(action);
                    } finally {
                        executingCustomCommand = false;
                    }
                    return;
                }
            }

            // v8.10 LIVE screen kaam: browser search saamne dikhe, phir
            // usi browser me pehla kholo/scroll/back/tab — sunna jaari.
            if (handleLiveCommand(cmd)) return;

            // v6.0 Ultron features (screen, send, system, schedule...)
            if (handleV6Command(cmd, s)) return;

            // v5.0 naye features (modes, cerebro, timer, media, file...)
            if (handleV5Command(cmd, s)) return;

            // v4 command center: live, briefing, research, routines, file...
            if (handleV4Command(cmd, s)) return;

            // Help / greeting
            if (has(s, " madad ", " help ", " kya kar sakte", " kya kya kar")) {
                reply("Main ye kar sakta hoon, Sir: LIVE VOICE realtime baat-cheet, "
                        + "briefing, deep research, routines, file/clipboard samajhna, "
                        + "code helper, koi bhi app kholna, "
                        + "YouTube par gaana chalana (\"YouTube pe Tum Hi Ho chalao\"), "
                        + "call, WhatsApp/Telegram/SMS/Instagram message taiyaar karna, "
                        + "email likhna, torch, alarm, reminder, photo dekhna, "
                        + "sab baatein yaad rakhna (\"kya yaad hai\", \"pichhli baatein batao\"), "
                        + "shortcut seekhna (\"jab main bolu study mode to YouTube pe lofi chalao\"), "
                        + "Google Search se latest jawab, aur Gemini se koi bhi sawaal.");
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

            // Message channels (call/open se pehle, warna naam galat pakdega)
            if (s.contains("telegram") && has(s, "message", "msg", "bhejo", "bolo",
                    "kholo", "open", "@", "telegram pe", "telegram par", "telegram karo")) {
                handleTelegram(cmd, s);
                return;
            }
            if (has(s, " email", " mail", " gmail") && has(s, "message", "bhejo",
                    "karo", "kholo", "open", "@", "subject")) {
                handleEmail(cmd, s);
                return;
            }
            if (has(s, " sms", " text message") && has(s, "message", "bhejo",
                    "karo", "bolo")) {
                handleSms(cmd, s);
                return;
            }
            if (s.contains("instagram") && has(s, "message", "msg", "bhejo", "bolo",
                    "kholo", "open", "@", "instagram pe", "instagram par")) {
                handleInstagram(cmd, s);
                return;
            }
            if (s.contains("whatsapp") && has(s, "message", "msg", "bhejo", "bolo",
                    "kholo", "open", "whatsapp pe", "whatsapp par", "whatsapp karo")) {
                handleWhatsApp(cmd, s);
                return;
            }
            if (has(s, " message bhejo", " message bhej", " msg bhejo",
                    " message karo", " message kar do")) {
                handleGenericMessage(cmd, s);
                return;
            }

            // YouTube gaana: "Open YouTube play Arijit Singh Tum Hi Ho song"
            if (has(s, "wahi gaana", "wahi gana", "last song", "pichhla gaana")) {
                String last = memory.lastUse("song");
                if (last == null || last.isEmpty()) {
                    reply("Abhi koi gaana yaad nahi hai, Sir. Pehle ek gaana chalao.");
                } else {
                    playYouTube(last);
                }
                return;
            }
            if (CommandParser.isYouTubePlayCommand(s)) {
                String q = CommandParser.extractYouTubeQuery(cmd);
                if (q == null || q.isEmpty()) {
                    String last = memory.lastUse("song");
                    if (last != null && !last.isEmpty()) {
                        playYouTube(last);
                    } else if (!openAppByName("youtube")) {
                        reply("YouTube app nahi mila, Sir.");
                    }
                } else {
                    playYouTube(q);
                }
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

            // Google Search se latest jawab (sirf page kholna nahi)
            if (googleSearchOn() && CommandParser.isSearchAnswerRequest(s)
                    && !has(s, "google pe kholo", "google kholo")) {
                askGeminiWithSearch(CommandParser.extractSearchAnswerQuery(cmd));
                return;
            }

            // Google search page kholo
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
                reply("\"" + appName + "\" naam ka app phone me nahi mila, Sir. "
                        + "Play Store khol du wahan se lagane ke liye? "
                        + "Bolo haan ya na.");
                pendingConfirmWhat = "Play Store";
                pendingVoiceConfirm = () -> {
                    try {
                        Intent ps = new Intent(Intent.ACTION_VIEW,
                                Uri.parse("market://search?q=" + enc(appName)));
                        ps.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(ps);
                        reply("Play Store khol diya, Sir. " + appName
                                + " laga ke bolo, main khol dunga.");
                    } catch (Exception e) {
                        openUrl("https://play.google.com/store/search?q="
                                + enc(appName), "Play Store khol diya, Sir.");
                    }
                };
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
        memory.recordUse("app", label);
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
                "saari yaadein bhool", "sab bhool jao", "sab kuch bhool jao",
                "sab baatein mita", "saari baatein mita", "memory mita")) {
            new AlertDialog.Builder(this)
                    .setTitle("Saari yaad mita dun?")
                    .setMessage("Yaad rakhi baatein, pichhli baat-cheet, seekhi pasand "
                            + "aur shortcut — sab phone se mit jayega.")
                    .setPositiveButton("Haan, mita do", (d, w) -> {
                        memory.clearEverything();
                        answerCache.clear();
                        reply("Theek hai Sir, saari yaad mita di.");
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return true;
        }
        if (has(s, "pichhli baatein", "pichli baatein", "hamari baatein",
                "purani baatein", "baat-cheet batao", "baat cheet batao")) {
            List<String> recent = memory.recentConversation(12);
            if (recent.isEmpty()) {
                reply("Abhi pichhli baat-cheet yaad nahi hai, Sir.");
            } else {
                addLog("JARVIS", "Pichhli baatein:\n" + String.join("\n", recent));
                speak("Sir, pichhli " + recent.size()
                        + " baatein screen par dikha di hain. Main inhe yaad rakhta hoon.");
            }
            return true;
        }
        if (has(s, "kya seekha", "kya kya seekha", "seekhi hui", "tumne kya seekha")) {
            StringBuilder sb = new StringBuilder();
            sb.append("Sir, mujhe ").append(memory.factCount())
                    .append(" baatein aur ").append(memory.historyCount())
                    .append(" baat-cheet lines yaad hain.");
            appendLearned(sb, "song", "Pasandeeda gaane");
            appendLearned(sb, "app", "Zyada khulne wale apps");
            appendLearned(sb, "contact", "Zyada message/call wale contacts");
            appendLearned(sb, "channel", "Zyada use hone wale channels");
            List<String> customs = memory.customCommands();
            if (!customs.isEmpty()) {
                sb.append(" Shortcut: ").append(String.join("; ", customs)).append(".");
            }
            reply(sb.toString());
            return true;
        }
        if (has(s, "mere shortcut", "shortcut batao", "custom command batao")) {
            List<String> customs = memory.customCommands();
            reply(customs.isEmpty()
                    ? "Abhi koi shortcut nahi seekha, Sir. Bolo: jab main bolu study mode to YouTube pe lofi chalao."
                    : "Sir, ye shortcut yaad hain: " + String.join("; ", customs));
            return true;
        }
        String deleteShortcut = extractAfterPhrase(t,
                "shortcut mita do", "shortcut hata do", "shortcut bhool jao");
        if (deleteShortcut != null) {
            boolean removed = memory.removeCustomCommand(deleteShortcut);
            reply(removed ? "Shortcut mita diya, Sir: " + deleteShortcut
                    : "Ye shortcut mila nahi, Sir: " + deleteShortcut);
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
                int show = Math.min(items.size(), 30);
                for (int i = 0; i < show; i++) {
                    sb.append(i + 1).append(". ").append(items.get(i)).append(". ");
                }
                if (items.size() > show) {
                    sb.append("Aur ").append(items.size() - show).append(" baatein bhi yaad hain.");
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

    private void appendLearned(StringBuilder sb, String category, String label) {
        List<String> top = memory.topUse(category, 3);
        if (!top.isEmpty()) {
            sb.append(" ").append(label).append(": ")
                    .append(String.join(", ", top)).append(".");
        }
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
        if (requestCode == REQ_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                captureScreen(resultCode, data);
            } else {
                reply("Screen dekhne ki permission nahi mili, Sir. "
                        + "Bina permission main screen nahi dekh sakta. "
                        + "Dobara bolo to phir maangunga.");
            }
            return;
        }
        if (requestCode == REQ_FILE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                try {
                    getContentResolver().takePersistableUriPermission(data.getData(),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
                analyzeFile(data.getData(), pendingFileQuestion);
            }
            pendingFileQuestion = null;
            return;
        }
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
        routeTag = "[ONLINE]";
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
        String email;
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
            Contact c = contacts.get(i);
            String detail = c.number != null ? c.number
                    : (c.email != null ? c.email : "");
            labels[i] = c.name + "  (" + detail + ")";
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
                        memory.recordUse("contact", contact.name);
                        memory.recordUse("channel", "call");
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
        String name = CommandParser.extractRecipient(cmd, "whatsapp", "message", "msg");
        if (name == null) name = extractNameBefore(s, " ko whatsapp");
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
        String parsedMessage = CommandParser.extractMessage(cmd);
        if (parsedMessage == null) parsedMessage = extractWhatsAppMessage(cmd);
        final String message = parsedMessage;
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
        memory.recordUse("contact", contact.name);
        memory.recordUse("channel", "whatsapp");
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

    // ---------------- Telegram / Email / SMS / Instagram ----------------

    private void copyToClipboard(String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
        } catch (Exception ignored) { }
    }

    /** Message na mila ho to chhota input box kholo, warna seedha aage badho. */
    private void ensureMessage(String cmd, String title,
                               java.util.function.Consumer<String> action) {
        String message = CommandParser.extractMessage(cmd);
        if (message != null && !message.isEmpty()) {
            action.accept(message);
            return;
        }
        EditText inputBox = new EditText(this);
        inputBox.setHint("Message likho");
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(inputBox)
                .setPositiveButton("Aage badho", (d, w) -> {
                    String text = inputBox.getText().toString().trim();
                    if (text.isEmpty()) {
                        reply("Message khaali hai, Sir.");
                    } else {
                        action.accept(text);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmAction(String title, String body, String positive,
                               Runnable action) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton(positive, (d, w) -> action.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean openPackageUrl(String url, String pkg) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (pkg != null) i.setPackage(pkg);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            if (pkg == null) return false;
            try {
                Intent fallback = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallback);
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    /** Yaad rakhi baaton se kisi ka Telegram username dhundho. */
    private String learnedTelegramUsername(String name) {
        if (name == null) return null;
        String needle = name.toLowerCase(Locale.ROOT);
        for (String fact : memory.list()) {
            String lower = fact.toLowerCase(Locale.ROOT);
            if (lower.contains(needle) && lower.contains("telegram")) {
                String username = CommandParser.firstUsername(fact);
                if (username != null) return username;
            }
        }
        return null;
    }

    private void handleTelegram(String cmd, String s) {
        String username = CommandParser.firstUsername(cmd);
        String recipient = CommandParser.extractRecipient(cmd, "telegram", "message", "msg");
        if (username == null && recipient != null) {
            username = learnedTelegramUsername(recipient);
        }
        if (username == null && recipient == null) {
            if (has(s, "kholo", "open")) {
                if (!openAppByName("telegram")) reply("Telegram app nahi mila, Sir.");
                return;
            }
            reply("Kisko Telegram message bhejun, Sir? Bolo jaise "
                    + "\"Rahul ko Telegram pe message bhejo main kal aaunga\" "
                    + "ya username bolo, jaise \"@mexopro ko Telegram pe message bhejo hi\".");
            return;
        }
        if (username != null) {
            final String user = username;
            ensureMessage(cmd, "@" + user + " ko Telegram message", message ->
                    confirmAction("Telegram message check karo",
                            "@" + user + " ko ye message bhejna hai?\n\n\"" + message
                                    + "\"\n\nTelegram chat khulegi, message copy ho jayega. "
                                    + "Paste karke Send tumhe dabana hoga.",
                            "Telegram kholo", () -> {
                                copyToClipboard("JARVIS Telegram message", message);
                                memory.recordUse("contact", "@" + user);
                                memory.recordUse("channel", "telegram");
                                boolean opened = openPackageUrl(
                                        "https://t.me/" + user, "org.telegram.messenger");
                                reply(opened
                                        ? "@" + user + " ki Telegram chat khol di, Sir. "
                                                + "Message copy hai, paste karke Send dabao."
                                        : "Telegram nahi khula, Sir. Message copy kar diya hai.");
                            }));
            return;
        }
        if (!ensureContactsPermission(cmd)) return;
        List<Contact> contacts = findContacts(recipient);
        pickContact(contacts, "Kisko Telegram karun?", contact ->
                ensureMessage(cmd, contact.name + " ko Telegram message", message ->
                        confirmAction("Telegram message check karo",
                                contact.name + " ko ye message bhejna hai?\n\n\"" + message
                                        + "\"\n\nTelegram khulega, wahan contact chuno aur Send dabao.",
                                "Telegram kholo", () -> {
                                    copyToClipboard("JARVIS Telegram message", message);
                                    memory.recordUse("contact", contact.name);
                                    memory.recordUse("channel", "telegram");
                                    Intent i = new Intent(Intent.ACTION_SEND);
                                    i.setType("text/plain");
                                    i.putExtra(Intent.EXTRA_TEXT, message);
                                    i.setPackage("org.telegram.messenger");
                                    try {
                                        startActivity(i);
                                        reply("Telegram khol diya, Sir. " + contact.name
                                                + " ko chuno aur Send dabao.");
                                    } catch (Exception e) {
                                        boolean opened = openPackageUrl(
                                                "https://t.me/share/url?url=&text=" + enc(message),
                                                "org.telegram.messenger");
                                        reply(opened
                                                ? "Telegram share khol diya, Sir. Contact chuno aur Send dabao."
                                                : "Telegram nahi khula, Sir. Message copy kar diya hai.");
                                    }
                                })));
    }

    private void handleEmail(String cmd, String s) {
        String address = CommandParser.firstEmail(cmd);
        String recipient = CommandParser.extractRecipient(cmd, "email", "mail", "gmail", "message", "msg");
        String subject = CommandParser.extractSubject(cmd);
        String body = CommandParser.extractEmailBody(cmd);
        if (address == null && recipient == null) {
            if (has(s, "kholo", "open")) {
                if (!openAppByName("gmail") && !openAppByName("mail")) {
                    reply("Gmail app nahi mila, Sir.");
                }
                return;
            }
            reply("Kisko email bhejun, Sir? Bolo jaise "
                    + "\"Rahul ko email bhejo kal meeting hai\" ya pura email address bolo.");
            return;
        }
        if (address != null) {
            confirmEmail(address, address, subject, body, cmd);
            return;
        }
        if (!ensureContactsPermission(cmd)) return;
        List<Contact> contacts = findEmailContacts(recipient);
        if (contacts.isEmpty()) {
            reply(recipient + " ka email contacts me nahi mila, Sir. "
                    + "Pura email address bol do ya type kar do.");
            return;
        }
        pickContact(contacts, "Kisko email karun?", contact ->
                confirmEmail(contact.email, contact.name, subject, body, cmd));
    }

    private void confirmEmail(String address, String displayName,
                              String subject, String body, String originalCmd) {
        final String finalSubject = subject == null || subject.isEmpty()
                ? "Message from Mexo" : subject;
        if (body == null || body.isEmpty()) {
            EditText inputBox = new EditText(this);
            inputBox.setHint("Email me kya likhun?");
            new AlertDialog.Builder(this)
                    .setTitle(displayName + " ko email")
                    .setView(inputBox)
                    .setPositiveButton("Gmail kholo", (d, w) -> {
                        String text = inputBox.getText().toString().trim();
                        if (text.isEmpty()) reply("Email khaali hai, Sir.");
                        else openEmail(address, displayName, finalSubject, text);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        confirmAction("Email check karo",
                "To: " + displayName + " <" + address + ">\n"
                        + "Subject: " + finalSubject + "\n\n\"" + body
                        + "\"\n\nGmail khulega, Send button tumhe dabana hoga.",
                "Gmail kholo",
                () -> openEmail(address, displayName, finalSubject, body));
    }

    private void openEmail(String address, String displayName,
                           String subject, String body) {
        memory.recordUse("contact", displayName);
        memory.recordUse("channel", "email");
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + address));
        i.putExtra(Intent.EXTRA_EMAIL, new String[]{address});
        i.putExtra(Intent.EXTRA_SUBJECT, subject);
        i.putExtra(Intent.EXTRA_TEXT, body);
        i.setPackage("com.google.android.gm");
        try {
            startActivity(i);
            reply(displayName + " ke liye email taiyaar hai, Sir. Check karke Send dabao.");
            return;
        } catch (Exception ignored) { }
        try {
            Intent fallback = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + address));
            fallback.putExtra(Intent.EXTRA_EMAIL, new String[]{address});
            fallback.putExtra(Intent.EXTRA_SUBJECT, subject);
            fallback.putExtra(Intent.EXTRA_TEXT, body);
            startActivity(Intent.createChooser(fallback, "Email app chuno"));
            reply("Email taiyaar hai, Sir. App chuno aur Send dabao.");
        } catch (Exception e) {
            copyToClipboard("JARVIS email", "To: " + address + "\nSubject: "
                    + subject + "\n\n" + body);
            reply("Email app nahi khula, Sir. Poora email copy kar diya hai.");
        }
    }

    private void handleSms(String cmd, String s) {
        String recipient = CommandParser.extractRecipient(cmd, "sms", "message", "msg");
        if (recipient == null) {
            reply("Kisko SMS bhejun, Sir? Bolo jaise \"Rahul ko SMS bhejo main kal aaunga\".");
            return;
        }
        if (!ensureContactsPermission(cmd)) return;
        List<Contact> contacts = findContacts(recipient);
        pickContact(contacts, "Kisko SMS karun?", contact ->
                ensureMessage(cmd, contact.name + " ko SMS", message ->
                        confirmAction("SMS check karo",
                                contact.name + " ko ye SMS bhejna hai?\n\n\"" + message
                                        + "\"\n\nMessages app khulega, Send tumhe dabana hoga.",
                                "Messages kholo", () -> {
                                    memory.recordUse("contact", contact.name);
                                    memory.recordUse("channel", "sms");
                                    Intent i = new Intent(Intent.ACTION_SENDTO,
                                            Uri.parse("smsto:" + contact.number));
                                    i.putExtra("sms_body", message);
                                    try {
                                        startActivity(i);
                                        reply(contact.name + " ke liye SMS taiyaar hai, Sir. Send dabao.");
                                    } catch (Exception e) {
                                        copyToClipboard("JARVIS SMS", message);
                                        reply("Messages app nahi khula, Sir. SMS copy kar diya hai.");
                                    }
                                })));
    }

    private void handleInstagram(String cmd, String s) {
        String username = CommandParser.firstUsername(cmd);
        String recipient = CommandParser.extractRecipient(cmd, "instagram", "message", "msg");
        if (username == null && recipient != null) {
            username = recipient.replaceAll("\\s+", "");
        }
        if (username == null || username.isEmpty()) {
            if (has(s, "kholo", "open")) {
                if (!openAppByName("instagram")) reply("Instagram app nahi mila, Sir.");
                return;
            }
            reply("Kisko Instagram message bhejun, Sir? Username bolo, jaise "
                    + "\"@mexo.tech ko Instagram pe message bhejo hi\".");
            return;
        }
        final String user = username;
        ensureMessage(cmd, "@" + user + " ko Instagram message", message ->
                confirmAction("Instagram message check karo",
                        "@" + user + " ko ye message bhejna hai?\n\n\"" + message
                                + "\"\n\nProfile khulegi, message copy ho jayega. "
                                + "Message button se paste karke Send dabana hoga.",
                        "Instagram kholo", () -> {
                            copyToClipboard("JARVIS Instagram message", message);
                            memory.recordUse("contact", "@" + user);
                            memory.recordUse("channel", "instagram");
                            boolean opened = openPackageUrl(
                                    "https://www.instagram.com/" + user + "/",
                                    "com.instagram.android");
                            reply(opened
                                    ? "@" + user + " ki profile khol di, Sir. Message copy hai."
                                    : "Instagram nahi khula, Sir. Message copy kar diya hai.");
                        }));
    }

    private void handleGenericMessage(String cmd, String s) {
        String recipient = CommandParser.extractRecipient(cmd, "message", "msg");
        if (recipient == null) {
            reply("Kisko message bhejun, Sir? Naam bolo, jaise \"Rahul ko message bhejo hi\".");
            return;
        }
        String[] channels = {"WhatsApp", "Telegram", "SMS", "Email"};
        new AlertDialog.Builder(this)
                .setTitle(recipient + " ko kahan message karun?")
                .setItems(channels, (d, which) -> {
                    switch (which) {
                        case 0: handleWhatsApp(cmd, s); break;
                        case 1: handleTelegram(cmd, s); break;
                        case 2: handleSms(cmd, s); break;
                        default: handleEmail(cmd, s); break;
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private List<Contact> findEmailContacts(String name) {
        List<Contact> out = new ArrayList<>();
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Email.ADDRESS},
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + name + "%"},
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                while (cursor.moveToNext() && out.size() < 8) {
                    Contact c = new Contact();
                    c.name = cursor.getString(0);
                    c.email = cursor.getString(1);
                    if (c.email == null || c.email.trim().isEmpty()) continue;
                    boolean dup = false;
                    for (Contact o : out) {
                        if (o.email.equalsIgnoreCase(c.email)) dup = true;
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

    // ---------------- YouTube play ----------------

    /**
     * Gaana search karke pehla video seedha chalao.
     * Video ID na mile to search results khul jayenge (fallback).
     */
    private void playYouTube(final String query) {
        memory.recordUse("song", query);
        reply("YouTube par \"" + query + "\" chala raha hoon, Sir.");
        new Thread(() -> {
            String videoId = fetchFirstYouTubeVideoId(query);
            runOnUiThread(() -> {
                stopSpeaking();
                boolean opened;
                if (videoId != null) {
                    opened = openPackageUrl(
                            "https://www.youtube.com/watch?v=" + videoId + "&autoplay=1",
                            "com.google.android.youtube");
                } else {
                    opened = openPackageUrl(
                            "https://www.youtube.com/results?search_query=" + enc(query),
                            "com.google.android.youtube");
                }
                String note = opened
                        ? (videoId != null
                                ? "Gaana chala diya, Sir: " + query
                                : "YouTube search khol diya, Sir. Pehle video par tap karo.")
                        : "YouTube nahi khula, Sir.";
                addLog("JARVIS", note);
                if (autoMemoryOn()) memory.addConversation("JARVIS", note);
            });
        }).start();
    }

    private String fetchFirstYouTubeVideoId(String query) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://www.youtube.com/results?search_query="
                    + URLEncoder.encode(query, "UTF-8") + "&hl=en-IN&gl=IN");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
            conn.setRequestProperty("Accept-Language", "en-IN,en;q=0.9,hi;q=0.8");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            StringBuilder body = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    conn.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buf = new char[8192];
                int read;
                while ((read = br.read(buf)) > 0 && body.length() < 2_000_000) {
                    body.append(buf, 0, read);
                    Matcher early = Pattern.compile(
                            "\"videoId\":\"([A-Za-z0-9_-]{11})\"").matcher(body);
                    if (early.find()) return early.group(1);
                }
            }
            Matcher m = Pattern.compile(
                    "\"videoId\":\"([A-Za-z0-9_-]{11})\"").matcher(body);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // ---------------- v4 command center ----------------

    private boolean providerConfigured() {
        return prefs().getBoolean("provider_on", false)
                && !prefs().getString("provider_endpoint", "").trim().isEmpty()
                && !prefs().getString("provider_model", "").trim().isEmpty();
    }

    // ---------------- v5.0 features ----------------

    private boolean handleV5Command(String cmd, String s) {
        // Workspace modes
        V5Engine.Mode mode = V5Engine.modeFor(cmd);
        if (mode != null) { activateMode(mode); return true; }
        if (has(s, "kaunsa mode", "mode kya hai", "konsa mode")) {
            String cur = prefs().getString("workspace_mode", "normal");
            reply("Abhi " + cur + " mode chal raha hai, Sir. "
                    + "Coding, gaming, padhai, chill ya security mode bol sakte ho.");
            return true;
        }
        // Cerebro semantic recall
        String recallQ = V5Engine.recallQuery(cmd);
        if (recallQ != null) {
            List<String> hits = V5Engine.semanticRecall(recallQ, memory.list(), 3);
            if (hits.isEmpty()) {
                reply("Us baare me kuch yaad nahi mila, Sir. "
                        + "\"Yaad rakho ...\" bolke sikha sakte ho.");
            } else {
                StringBuilder sb = new StringBuilder("Yaad aaya, Sir:\n");
                for (String h : hits) sb.append("• ").append(h).append("\n");
                List<String> conn = V5Engine.connections(hits.get(0), memory.list());
                if (!conn.isEmpty())
                    sb.append("Isse judi cheezein: ").append(String.join(", ", conn));
                reply(sb.toString().trim());
            }
            return true;
        }
        // Chronos status briefing + suggestion
        if (V5Engine.isStatusBriefing(cmd)) { statusBriefing(); return true; }
        if (V5Engine.isSuggestionAsk(cmd)) {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            reply(V5Engine.suggestion(hour, batteryPercentV5(),
                    center.tasks().size(),
                    prefs().getString("workspace_mode", "normal")));
            return true;
        }
        // Voice warp / test voice
        Integer warp = V5Engine.parseWarp(cmd);
        if (warp != null) {
            prefs().edit().putInt("voice_warp", warp).apply();
            applyVoicePreset();
            reply("Voice warp " + warp + " kar diya, Sir. Awaaz ab itni gehri sunegi.");
            return true;
        }
        if (has(s, "test voice", "awaaz test", "voice test")) {
            reply("Main JARVIS hoon, Sir. Mujhe Mexo ne banaya hai. "
                    + "Awaaz saaf aa rahi hai to sab theek hai.");
            return true;
        }
        // Media controller
        String media = V5Engine.mediaAction(cmd);
        if (media != null) { mediaKey(media); return true; }
        // Quick timer (reminder se pehle)
        long timerSec = V5Engine.parseTimerSeconds(cmd);
        if (timerSec > 0) { startQuickTimer(timerSec); return true; }
        if (s.contains("timer") && has(s, "band", "cancel", "roko")) {
            cancelQuickTimer();
            reply("Timer band kar diya, Sir.");
            return true;
        }
        // Clipboard saaf/padho (summarize wala v4 me jayega)
        if (has(s, "clipboard saaf", "clipboard clear")) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("", ""));
            reply("Clipboard saaf kar diya, Sir.");
            return true;
        }
        if (has(s, "clipboard padho", "clipboard batao", "clipboard me kya")) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            CharSequence text = null;
            if (cm != null && cm.hasPrimaryClip()
                    && cm.getPrimaryClip().getItemCount() > 0) {
                text = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            }
            reply(text == null || text.toString().trim().isEmpty()
                    ? "Clipboard khaali hai, Sir."
                    : "Clipboard me ye hai, Sir: " + text.toString().trim());
            return true;
        }
        // File controller
        String[] fileCmd = V5Engine.parseFileCommand(cmd);
        if (fileCmd != null) { fileController(fileCmd[0], fileCmd[1]); return true; }
        // Network check
        if (V5Engine.isNetworkCheck(cmd)) { networkCheck(); return true; }
        // IoT presets
        String preset = V5Engine.iotPreset(cmd);
        if (preset != null) { iotPreset(preset); return true; }
        // Sentry lite
        if (V5Engine.isSentry(cmd)) { sentryLite(); return true; }
        // Self-evolution lite: naya command
        String[] newCmd = V5Engine.parseNewCommand(cmd);
        if (newCmd != null) {
            if (newCmd[0].isEmpty()) {
                reply("Format aise bolo, Sir: \"naya command banao, jab main bolu "
                        + "study time to padhai mode chalao\".");
            } else {
                memory.saveCustomCommand(newCmd[0], newCmd[1]);
                reply("Naya command seekh liya aur test ke liye taiyaar hai, Sir. "
                        + "Ab \"" + newCmd[0] + "\" bolo, main \"" + newCmd[1]
                        + "\" karunga.");
            }
            return true;
        }
        return false;
    }

    private void activateMode(V5Engine.Mode mode) {
        prefs().edit().putString("workspace_mode", mode.id).apply();
        StringBuilder extra = new StringBuilder();
        // Volume
        if (mode.volumePercent >= 0) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                am.setStreamVolume(AudioManager.STREAM_MUSIC,
                        Math.round(max * mode.volumePercent / 100f), 0);
            }
        }
        // Brightness (sirf is app ki window ki, system permission nahi chahiye)
        if (mode.brightness >= 0) {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = mode.brightness;
            getWindow().setAttributes(lp);
        }
        // DND: permission ho tabhi, warna saaf batao
        if (mode.dnd) {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                extra.append(" DND ON kar diya.");
            } else {
                extra.append(" DND ke liye phone Settings me JARVIS ko "
                        + "\"Do Not Disturb access\" dena hoga, wo abhi nahi mila.");
            }
        }
        if (stateChip != null) stateChip.setText(mode.label);
        reply(mode.reply + extra);
        for (String app : mode.apps) {
            if (openAppByName(app)) break;
        }
    }

    private int batteryPercentV5() {
        Intent i = registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return -1;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return level < 0 ? -1 : Math.round(level * 100f / scale);
    }

    private void statusBriefing() {
        String time = new SimpleDateFormat("EEEE, h:mm a", Locale.ENGLISH)
                .format(new Date());
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        long freeGb = fs.getAvailableBytes() / (1024L * 1024 * 1024);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String text = "Status briefing, Sir. " + time + ". Battery "
                + batteryPercentV5() + "%. Storage free " + freeGb + " GB. "
                + "Mode: " + prefs().getString("workspace_mode", "normal") + ". "
                + "Yaadein: " + memory.factCount() + ". Tasks pending: "
                + center.tasks().size() + ". "
                + V5Engine.suggestion(hour, batteryPercentV5(),
                        center.tasks().size(),
                        prefs().getString("workspace_mode", "normal"));
        reply(text);
    }

    private void mediaKey(String action) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) { reply("Media control nahi mila, Sir."); return; }
        int code;
        String label;
        switch (action) {
            case "next": code = KeyEvent.KEYCODE_MEDIA_NEXT; label = "Agla gaana"; break;
            case "previous": code = KeyEvent.KEYCODE_MEDIA_PREVIOUS; label = "Pichhla gaana"; break;
            case "pause": code = KeyEvent.KEYCODE_MEDIA_PAUSE; label = "Music rok diya"; break;
            default: code = KeyEvent.KEYCODE_MEDIA_PLAY; label = "Music chala diya"; break;
        }
        long now = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        reply(label + ", Sir. (Jo music app chal raha hai, usi par lagega.)");
    }

    private PendingIntent timerPending(boolean create) {
        Intent i = new Intent(this, ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_TEXT, "Timer khatm ho gaya, Sir!");
        int flags = PendingIntent.FLAG_IMMUTABLE
                | (create ? PendingIntent.FLAG_UPDATE_CURRENT
                          : PendingIntent.FLAG_NO_CREATE);
        return PendingIntent.getBroadcast(this, 777001, i, flags);
    }

    private void startQuickTimer(long seconds) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        long trigger = System.currentTimeMillis() + seconds * 1000;
        boolean exact = true;
        if (am != null) {
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                            trigger, timerPending(true));
                } else {
                    exact = false;
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                            trigger, timerPending(true));
                }
            } catch (SecurityException e) {
                exact = false;
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                        trigger, timerPending(true));
            }
        }
        reply(V5Engine.timerLabel(seconds) + " ka timer laga diya, Sir. "
                + "Khatm hote hi notification aayega."
                + (exact ? "" : " Exact alarm permission nahi hai, "
                        + "thoda late ho sakta hai."));
    }

    private void cancelQuickTimer() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PendingIntent pi = timerPending(false);
        if (am != null && pi != null) am.cancel(pi);
    }

    private List<File> searchFiles(String query) {
        List<File> hits = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT).trim();
        File[] roots = {
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOCUMENTS),
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DCIM),
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES),
                getExternalFilesDir(null),
        };
        for (File root : roots) {
            if (root != null) collectFiles(root, q, hits, 0);
            if (hits.size() >= 10) break;
        }
        return hits;
    }

    private void collectFiles(File dir, String q, List<File> hits, int depth) {
        if (depth > 3 || hits.size() >= 10) return;
        File[] kids;
        try { kids = dir.listFiles(); } catch (Exception e) { return; }
        if (kids == null) return;
        for (File f : kids) {
            if (f.getName().toLowerCase(Locale.ROOT).contains(q)) hits.add(f);
            if (hits.size() >= 10) return;
            if (f.isDirectory() && !f.getName().startsWith("."))
                collectFiles(f, q, hits, depth + 1);
        }
    }

    private void fileController(String action, String arg) {
        if (action.equals("undo")) {
            String from = prefs().getString("file_undo_from", "");
            String to = prefs().getString("file_undo_to", "");
            if (from.isEmpty() || !new File(from).exists()) {
                reply("Undo karne ke liye kuch nahi hai, Sir.");
                return;
            }
            boolean ok = new File(from).renameTo(new File(to));
            if (ok) prefs().edit().remove("file_undo_from")
                    .remove("file_undo_to").apply();
            reply(ok ? "File wapas le aaya, Sir: " + new File(to).getName()
                    : "Undo nahi ho paya, Sir.");
            return;
        }
        String query = arg;
        String newName = null;
        if (action.equals("rename")) {
            String[] parts = arg.split(" -> ");
            query = parts[0];
            newName = parts.length > 1 ? parts[1] : null;
        }
        List<File> hits = searchFiles(query);
        if (hits.isEmpty()) {
            reply("\"" + query + "\" naam ki file Downloads/Documents/DCIM me "
                    + "nahi mili, Sir. Android ki permission ki wajah se main "
                    + "har folder nahi dekh sakta.");
            return;
        }
        if (action.equals("find")) {
            StringBuilder sb = new StringBuilder(hits.size() + " file mili, Sir:\n");
            for (File f : hits) sb.append("• ").append(f.getName())
                    .append(" (").append(f.getParentFile() != null
                            ? f.getParentFile().getName() : "").append(")\n");
            reply(sb.toString().trim());
            return;
        }
        File target = hits.get(0);
        final String finalNewName = newName;
        new AlertDialog.Builder(this)
                .setTitle("Confirm karo, Sir")
                .setMessage(action + " karun?\n" + target.getAbsolutePath())
                .setPositiveButton("Haan", (d, w) -> {
                    try {
                        if (action.equals("delete")) {
                            File trashDir = new File(getExternalFilesDir(null),
                                    ".jarvis_trash");
                            //noinspection ResultOfMethodCallIgnored
                            trashDir.mkdirs();
                            File dest = new File(trashDir, target.getName());
                            if (target.renameTo(dest)) {
                                prefs().edit()
                                        .putString("file_undo_from",
                                                dest.getAbsolutePath())
                                        .putString("file_undo_to",
                                                target.getAbsolutePath()).apply();
                                reply("File delete kar di, Sir. Galti ho to "
                                        + "\"undo karo\" bolna, wapas le aaunga.");
                            } else reply("Delete nahi ho paya, Sir. Permission ki dikkat hai.");
                        } else if (action.equals("copy")) {
                            File dest = new File(target.getParentFile(),
                                    "copy_" + target.getName());
                            try (FileInputStream in = new FileInputStream(target);
                                 FileOutputStream out = new FileOutputStream(dest)) {
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                            }
                            reply("Copy bana di, Sir: " + dest.getName());
                        } else if (action.equals("rename") && finalNewName != null) {
                            String name = finalNewName.replaceAll("\\s+", "_");
                            int dot = target.getName().lastIndexOf('.');
                            if (dot > 0 && !name.contains("."))
                                name += target.getName().substring(dot);
                            File dest = new File(target.getParentFile(), name);
                            reply(target.renameTo(dest)
                                    ? "Naam badal diya, Sir: " + name
                                    : "Naam nahi badla, Sir. Permission ki dikkat hai.");
                        }
                    } catch (Exception e) {
                        reply("File ka kaam nahi hua, Sir: " + e.getMessage());
                    }
                })
                .setNegativeButton("Nahi", (d, w) -> reply("Theek hai, Sir. Kuch nahi kiya."))
                .show();
    }

    private void networkCheck() {
        StringBuilder sb = new StringBuilder();
        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean online = false;
        String type = "nahi hai";
        if (cm != null && cm.getActiveNetwork() != null) {
            NetworkCapabilities cap =
                    cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (cap != null) {
                online = cap.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET);
                if (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                    type = "Wi-Fi";
                else if (cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
                    type = "Mobile data";
            }
        }
        sb.append("Network: ").append(type).append(". Internet: ")
                .append(online ? "hai" : "nahi hai").append(".");
        try {
            WifiManager wm = (WifiManager) getApplicationContext()
                    .getSystemService(WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) {
                WifiInfo info = wm.getConnectionInfo();
                if (info != null && info.getSSID() != null
                        && !info.getSSID().contains("unknown")) {
                    int level = WifiManager.calculateSignalLevel(info.getRssi(), 5);
                    sb.append(" Wi-Fi naam: ").append(info.getSSID())
                            .append(", signal ").append(level + 1).append("/5.");
                }
            }
        } catch (Exception ignored) { }
        reply(sb.toString() + " Ping test kar raha hoon...");
        new Thread(() -> {
            long start = System.currentTimeMillis();
            String result;
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("8.8.8.8", 53), 3000);
                result = "Ping OK, Sir. " + (System.currentTimeMillis() - start)
                        + " millisecond lage.";
            } catch (Exception e) {
                result = "Ping fail ho gaya, Sir. Internet kamzor ya band lagta hai.";
            }
            String finalResult = result;
            runOnUiThread(() -> reply(finalResult));
        }).start();
    }

    private void iotPreset(String preset) {
        String url = prefs().getString("iot_webhook", "").trim();
        if (url.isEmpty()) {
            reply("Room preset ke liye pehle Settings me Home Assistant webhook "
                    + "URL dalna hoga, Sir. Bina setup ke main jhootha \"ho gaya\" "
                    + "nahi bolunga.");
            return;
        }
        reply(preset + " preset bhej raha hoon, Sir...");
        new Thread(() -> {
            String result;
            try {
                HttpURLConnection conn =
                        (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.getOutputStream().write(V5Engine.iotPayload(preset)
                        .getBytes(StandardCharsets.UTF_8));
                int code = conn.getResponseCode();
                result = code >= 200 && code < 300
                        ? preset + " preset lag gaya, Sir."
                        : "Preset nahi laga, Sir. Server ne " + code + " jawab diya.";
            } catch (Exception e) {
                result = "Preset nahi bheja gaya, Sir: " + e.getMessage();
            }
            String finalResult = result;
            runOnUiThread(() -> reply(finalResult));
        }).start();
    }

    private void sentryLite() {
        prefs().edit().putString("workspace_mode", "security").apply();
        setTorch(true);
        String note = "Sentry lite ON, Sir. Torch jala di hai, volume full hai. "
                + "Saaf baat: phone band screen par galat unlock ya motion pakadne "
                + "ki permission Android mujhe nahi deta, isliye uska vaada nahi "
                + "karunga. App khula rakho to main chaukanna rahunga. "
                + "Band karne ke liye \"normal mode\" bolo.";
        reply(note);
    }

    private boolean handleV4Command(String cmd, String s) {
        // Live realtime voice
        if (has(s, "live voice band", "live band karo", "live mode band")) {
            if (liveVoice != null && liveVoice.isRunning()) toggleLiveVoice();
            else reply("Live voice pehle se band hai, Sir.");
            return true;
        }
        if (has(s, "live voice", "live mode", "realtime voice", "real time voice",
                "sophon")) {
            if (s.contains("sophon") && !has(s, "live", "chalu", "start", "on")) {
                reply("Sophon-Realtime phone ke andar nahi chal sakta, Sir. Uske chhote "
                        + "model ko bhi lagbhag 24 GB GPU chahiye. Isiliye JARVIS me "
                        + "Gemini Live realtime voice lagayi hai — bolo \"live voice chalu karo\", "
                        + "main sunte hue jawab dunga aur beech me rok bhi sakoge.");
                return true;
            }
            toggleLiveVoice();
            return true;
        }
        if (has(s, "continuous listening", "lagatar suno", "hamesha suno",
                "wake word", "jarvis sunte raho")) {
            toggleContinuousListening();
            return true;
        }
        if (has(s, "interrupt", "chup karo", "ruk jao", "band karo awaaz")) {
            interruptAll();
            reply("Ruk gaya, Sir.");
            return true;
        }
        // Briefing / research / tasks
        if (has(s, "briefing", "subah ki report", "aaj ki report", "din ki shuruaat")) {
            // Offline-first: briefing local turant; khabar/mausam khaas
            // maanga ho tabhi API.
            showBriefing(true, has(s, "news", "khabar", "mausam", "weather", "latest"));
            return true;
        }
        if (has(s, "deep research", "research karo", "research kar do",
                "gehri khoj", "detail me khojo")) {
            String topic = cmd.replaceAll("(?i).*?(deep research|research karo|research kar do|gehri khoj|detail me khojo)\\s*", "").trim();
            if (topic.isEmpty()) {
                input.setText("research karo ");
                input.requestFocus();
                input.setSelection(input.getText().length());
                reply("Kis topic par research karun, Sir? Neeche topic likho.");
            } else {
                deepResearch(topic);
            }
            return true;
        }
        if (has(s, "tasks batao", "task list", "background task", "kaam ki list")) {
            showRoutines = false;
            refreshTasksPanel();
            List<CommandCenterStore.TaskItem> tasks = center.tasks();
            if (tasks.isEmpty()) reply("Koi background task nahi hai, Sir.");
            else {
                StringBuilder sb = new StringBuilder("Tasks, Sir:\n");
                for (CommandCenterStore.TaskItem t : tasks) {
                    sb.append("• ").append(t.describe()).append("\n");
                }
                reply(sb.toString().trim());
            }
            return true;
        }
        // Routines
        if (has(s, "routine", "roz subah", "roz raat", "har roz", "weekday", "weekend")) {
            return handleRoutineCommand(cmd, s);
        }
        // File intelligence
        if (has(s, "file analyze", "file dekho", "file summarize", "file padho",
                "document dekho", "pdf dekho")) {
            pickFile(cmd);
            return true;
        }
        // Clipboard intelligence
        if (s.contains("clipboard") || has(s, "copy kiya hua", "copy ki hui")) {
            handleClipboardCommand(cmd, s);
            return true;
        }
        if (has(s, "jawab copy", "answer copy", "last jawab copy")) {
            if (lastAnswer.isEmpty()) reply("Copy karne ke liye jawab nahi hai, Sir.");
            else {
                copyToClipboard("JARVIS answer", lastAnswer);
                reply("Last jawab copy kar diya, Sir.");
            }
            return true;
        }
        // Code helper
        if (has(s, "code banao", "code likho", "code helper", "program banao",
                "script banao", "function banao")) {
            codeHelper(cmd);
            return true;
        }
        // Plugins / shortcuts
        if (has(s, "shortcuts batao", "shortcut list", "plugins batao",
                "plugin list", "custom command")) {
            showShortcuts();
            return true;
        }
        if (has(s, "shortcut mitao", "shortcut delete", "plugin mitao")) {
            String name = cmd.replaceAll("(?i).*?(shortcut mitao|shortcut delete|plugin mitao)\\s*", "").trim();
            if (!name.isEmpty() && memory.removeCustomCommand(name)) {
                reply("Shortcut mita diya, Sir: " + name);
            } else {
                reply("Wo shortcut nahi mila, Sir. \"Shortcuts batao\" bolo.");
            }
            return true;
        }
        // Remote / provider / style status
        if (has(s, "remote dashboard", "remote status", "phone remote")) {
            reply(remoteStatusText());
            return true;
        }
        if (has(s, "provider status", "kaunsa model", "engine status")) {
            reply("Engine: " + (liveVoice != null && liveVoice.isRunning()
                    ? "Gemini Live realtime"
                    : providerConfigured()
                    ? "OpenAI-compatible provider (" + prefs().getString("provider_model", "") + ")"
                    : store.hasApiKey() ? "Gemini" : "sirf local commands")
                    + ". Voice: " + (prefs().getBoolean("higgs_on", false)
                    && store.hasSecret("higgs") ? "Higgs TTS 3.1" : voicePresetLabel())
                    + ". Settings me badal sakte ho, Sir.");
            return true;
        }
        if (has(s, "face mode", "avatar dikhao", "reactor dikhao", "hud style")) {
            boolean face = has(s, "face", "avatar");
            hudRing.setFaceMode(face);
            prefs().edit().putBoolean("hud_face", face).apply();
            reply(face ? "Avatar face laga diya, Sir." : "Reactor core laga diya, Sir.");
            return true;
        }
        return false;
    }

    private void toggleContinuousListening() {
        continuousListening = !continuousListening;
        if (continuousListening) {
            reply("Continuous listening ON, Sir. App khula rahega tab main har command "
                    + "ke baad dobara sununga. Screen band par Vivo app ko rok sakta hai, "
                    + "isliye screen-off wake word ki guarantee nahi hai. Band karne ke liye "
                    + "\"continuous listening\" dobara bolo ya INTERRUPT dabao.");
            if (!listening) uiHandler.postDelayed(this::toggleListening, 1600);
        } else {
            reply("Continuous listening band kar diya, Sir.");
        }
    }

    // ---- Gemini Live realtime voice ----

    private void toggleLiveVoice() {
        if (liveVoice != null && liveVoice.isRunning()) {
            liveVoice.stop();
            liveButton.setText("LIVE VOICE");
            setHudState(HudRingView.State.IDLE);
            reply("Live voice band kar di, Sir.");
            return;
        }
        if (!store.hasApiKey()) {
            reply("Live voice ke liye Settings me Gemini API key chahiye, Sir.");
            return;
        }
        if (GeminiClient.quotaBlocked(this)) {
            reply(ApiBudget.QUOTA_MESSAGE);
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingLiveStart = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            statusView.setText("Mic permission maang raha hoon...");
            return;
        }
        stopSpeaking();
        if (recognizer != null && listening) {
            try { recognizer.stopListening(); } catch (Exception ignored) { }
            stopUiListening();
        }
        String voice = "jarvis".equals(voicePreset()) ? "Charon"
                : "normal".equals(voicePreset()) ? "Orus" : "Fenrir";
        String system = "You are JARVIS, Mexo's personal assistant. "
                + "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
                + "\"Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.\" "
                + "Speak in short "
                + "Hinglish like a deep male assistant. Call him Sir sometimes. "
                + "You can hear tone and interruptions. For phone actions use the "
                + "provided tools. Never claim a message was sent; JARVIS only "
                + "prepares it and Mexo taps Send. Memory context: "
                + memory.contextForPrompt();
        liveVoice = new LiveVoiceClient(new LiveVoiceClient.Listener() {
            @Override public void onStatus(String status) {
                runOnUiThread(() -> {
                    if (status.contains("LIVE ready")) liveEverReady = true;
                    statusView.setText(status);
                    addLog("JARVIS", status);
                });
            }
            @Override public void onModelDiscovered(String model) {
                prefs().edit().putString("live_model", model).apply();
            }
            @Override public void onInputTranscript(String text) {
                runOnUiThread(() -> {
                    lastUserText = text;
                    addLog("You (Live)", text);
                    if (autoMemoryOn()) memory.addConversation("You", text);
                    // Offline-first: local command pehle phone par hi chalao,
                    // Live model ke tool call ka intezaar nahi. Ek hi command
                    // transcript ke tukdo me do baar na chale.
                    String norm = OfflineRouter.normalize(text);
                    long now = System.currentTimeMillis();
                    if (OfflineRouter.isOffline(text) && norm.length() >= 3
                            && !(norm.equals(lastLiveLocalCmd)
                            && now - lastLiveLocalAt < 8000)) {
                        lastLiveLocalCmd = norm;
                        lastLiveLocalAt = now;
                        handleCommand(text);
                    }
                });
            }
            @Override public void onOutputTranscript(String text) {
                runOnUiThread(() -> {
                    lastAnswer = text;
                    addLog("JARVIS (Live)", text);
                    if (autoMemoryOn()) memory.addConversation("JARVIS", text);
                });
            }
            @Override public void onSpeaking(boolean speaking) {
                setHudState(speaking ? HudRingView.State.SPEAKING
                        : HudRingView.State.LISTENING);
            }
            @Override public void onAudioLevel(float level) {
                runOnUiThread(() -> {
                    if (hudRing != null) hudRing.setAudioLevel(level);
                if (maleAvatar != null) maleAvatar.setLevel(level);
                if (male3d != null) male3d.setLevel(level);
                if (femaleAvatar != null) femaleAvatar.setLevel(level);
                });
            }
            @Override public void onToolCall(String id, String name, JSONObject args) {
                runOnUiThread(() -> handleLiveTool(id, name, args));
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    liveButton.setText("LIVE VOICE");
                    setHudState(HudRingView.State.IDLE);
                    if (!liveEverReady) {
                        // Loop me atke bina normal fast MIC mode par aa jao.
                        reply(message + " Normal MIC mode chalu kar raha hoon, bolo Sir.");
                        uiHandler.postDelayed(() -> {
                            if (!listening
                                    && (liveVoice == null || !liveVoice.isRunning())) {
                                toggleListening();
                            }
                        }, 2200);
                    } else {
                        reply(message);
                    }
                });
            }
            @Override public void onClosed() {
                runOnUiThread(() -> {
                    liveButton.setText("LIVE VOICE");
                    if (hudState != HudRingView.State.SPEAKING) {
                        setHudState(HudRingView.State.IDLE);
                    }
                });
            }
        });
        liveEverReady = false;
        liveButton.setText("■ LIVE ON");
        setHudState(HudRingView.State.LISTENING);
        liveVoice.setNoiseReduce(noiseReduceOn());
        // Live voice khud kabhi shuru nahi hota — sirf Mexo dabaye tab,
        // aur ek session = counter me ek.
        GeminiClient.countRequest(this, ApiBudget.LIVE);
        liveVoice.start(store.getApiKey(), voice, system, liveTools(),
                prefs().getString("live_model", null));
    }

    private JSONArray liveTools() {
        JSONArray declarations = new JSONArray();
        try {
            declarations.put(toolDecl("run_phone_command",
                    "Run a phone command in JARVIS, e.g. open app, play YouTube song, "
                            + "prepare WhatsApp/Telegram/email message, torch, volume, "
                            + "reminder, call contact. Sensitive final taps stay with Mexo.",
                    "command", "Full Hinglish command text"));
            declarations.put(toolDecl("remember_fact",
                    "Remember a fact about Mexo permanently on this phone.",
                    "fact", "Fact to remember"));
            declarations.put(toolDecl("deep_research",
                    "Start deep web research on a topic and show report in BRIEFING panel.",
                    "topic", "Research topic"));
            declarations.put(toolDecl("show_briefing",
                    "Show today's briefing panel.", "unused", "Any value"));
            JSONObject fnTool = new JSONObject();
            fnTool.put("functionDeclarations", declarations);
            JSONObject searchTool = new JSONObject();
            searchTool.put("googleSearch", new JSONObject());
            JSONArray tools = new JSONArray();
            tools.put(fnTool);
            tools.put(searchTool);
            return tools;
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private JSONObject toolDecl(String name, String description,
                                String param, String paramDesc) throws Exception {
        JSONObject prop = new JSONObject();
        prop.put("type", "STRING");
        prop.put("description", paramDesc);
        JSONObject properties = new JSONObject();
        properties.put(param, prop);
        JSONObject params = new JSONObject();
        params.put("type", "OBJECT");
        params.put("properties", properties);
        params.put("required", new JSONArray().put(param));
        JSONObject decl = new JSONObject();
        decl.put("name", name);
        decl.put("description", description);
        decl.put("parameters", params);
        return decl;
    }

    private void handleLiveTool(String id, String name, JSONObject args) {
        String result;
        try {
            switch (name) {
                case "run_phone_command": {
                    String command = args == null ? "" : args.optString("command", "");
                    if (command.isEmpty()) {
                        result = "Command khaali tha.";
                    } else if (OfflineRouter.normalize(command)
                            .equals(lastLiveLocalCmd)
                            && System.currentTimeMillis() - lastLiveLocalAt < 8000) {
                        result = "Ye local command pehle hi chala diya hai: " + command;
                    } else {
                        handleCommand(command);
                        result = "Command JARVIS me chala diya: " + command
                                + ". Agar message/call hai to final tap Mexo karega.";
                    }
                    break;
                }
                case "remember_fact": {
                    String fact = args == null ? "" : args.optString("fact", "");
                    if (!fact.isEmpty()) memory.add(fact);
                    result = "Yaad kar liya: " + fact;
                    break;
                }
                case "deep_research": {
                    String topic = args == null ? "" : args.optString("topic", "");
                    if (!topic.isEmpty()) deepResearch(topic);
                    result = "Research shuru kar di: " + topic;
                    break;
                }
                case "show_briefing":
                    showBriefing(false);
                    result = "Briefing panel me dikha di.";
                    break;
                default:
                    result = "Ye tool phone par available nahi hai.";
                    break;
            }
        } catch (Exception e) {
            result = "Tool me dikkat aayi.";
        }
        if (liveVoice != null) liveVoice.sendToolResponse(id, name, result);
    }

    // ---- Briefing & deep research ----

    private String localBriefing() {
        StringBuilder sb = new StringBuilder();
        sb.append(new SimpleDateFormat("EEEE, d MMMM · h:mm a", Locale.ENGLISH)
                .format(new Date())).append("\n");
        sb.append("Battery: ").append(batteryPercent()).append("% · Network: ")
                .append(networkLabel()).append("\n");
        List<CommandCenterStore.Routine> routines = center.routines();
        sb.append("Routines: ").append(routines.isEmpty() ? "koi nahi" : "");
        for (CommandCenterStore.Routine r : routines) {
            if (r.enabled) sb.append("\n◷ ").append(r.describe());
        }
        List<CommandCenterStore.TaskItem> tasks = center.tasks();
        int running = 0;
        for (CommandCenterStore.TaskItem t : tasks) {
            if ("RUNNING".equals(t.status)) running++;
        }
        sb.append("\nBackground tasks: ").append(running).append(" chal rahe hain");
        sb.append("\nMemory: ").append(memory.factCount()).append(" baatein yaad hain");
        List<String> facts = memory.list();
        if (!facts.isEmpty()) {
            sb.append("\nYaad wali baat: ").append(facts.get(facts.size() - 1));
        }
        return sb.toString();
    }

    private void showBriefing(boolean speakIt) {
        showBriefing(speakIt, false);
    }

    private void showBriefing(boolean speakIt, boolean withNews) {
        String local = localBriefing();
        if (!withNews) {
            // Offline briefing: time/battery/tasks/memory, API zero.
            routeTag = "[OFFLINE]";
            setBriefing(local);
            if (speakIt) reply("Briefing taiyaar hai, Sir. " + local.replace("\n", ". "));
            return;
        }
        routeTag = "[ONLINE]";
        setBriefing(local + "\n\nLatest khabar/mausam la raha hoon…");
        if (!store.hasApiKey()) {
            setBriefing(local);
            if (speakIt) reply("Briefing taiyaar hai, Sir. " + local.replace("\n", ". "));
            return;
        }
        CommandCenterStore.TaskItem task = center.addTask("Briefing: news + mausam");
        showRoutines = false;
        refreshTasksPanel();
        GeminiClient.askWithSearch(this, store.getApiKey(),
                "Aaj ki top 3 tech/India khabrein aur Lucknow ka mausam, "
                        + "bahut short Hinglish me, sources ke saath",
                memory.contextForPrompt(), new GeminiClient.Callback() {
                    @Override public void onResult(String text) {
                        runOnUiThread(() -> {
                            String full = local + "\n\n" + text.trim();
                            setBriefing(full);
                            center.finishTask(task.id, true, text.trim());
                            refreshTasksPanel();
                            String spoken = text;
                            int sourcesAt = spoken.indexOf("\n\nSources:");
                            if (sourcesAt >= 0) spoken = spoken.substring(0, sourcesAt);
                            if (speakIt) {
                                reply("Briefing taiyaar hai, Sir. "
                                        + spoken.trim());
                            } else {
                                addLog("JARVIS", "Briefing BRIEFING panel me taiyaar hai, Sir.");
                            }
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            setBriefing(local);
                            center.finishTask(task.id, false, message);
                            refreshTasksPanel();
                            if (speakIt) reply("Briefing taiyaar hai, Sir. Latest khabar nahi aayi: " + message);
                        });
                    }
                });
    }

    private void deepResearch(String topic) {
        routeTag = "[ONLINE]";
        if (!store.hasApiKey()) {
            reply("Deep research ke liye Gemini key chahiye, Sir. Settings me dalo.");
            return;
        }
        CommandCenterStore.TaskItem task = center.addTask("Research: " + topic);
        showRoutines = false;
        refreshTasksPanel();
        setHudState(HudRingView.State.THINKING);
        setBriefing("Research chal rahi hai: " + topic + "\nPlan → khoj → jaanch → report…");
        addLog("JARVIS", "Deep research shuru kar di, Sir: " + topic
                + ". Report BRIEFING panel me aayegi.");
        String prompt = "Deep research report banao topic par: " + topic
                + ". Hinglish me structured report do: 1) Short summary, "
                + "2) Main facts, 3) Dono taraf ke points agar debate hai, "
                + "4) Practical matlab Mexo ke liye, 5) Sources. "
                + "Latest jaankari Google Search se verify karo.";
        GeminiClient.askWithSearch(this, store.getApiKey(), prompt,
                memory.contextForPrompt(topic), new GeminiClient.Callback() {
                    @Override public void onResult(String text) {
                        runOnUiThread(() -> {
                            String report = text.trim();
                            setBriefing(report);
                            center.finishTask(task.id, true, report);
                            refreshTasksPanel();
                            if (autoMemoryOn()) {
                                memory.add("Research ki thi: " + topic);
                            }
                            setHudState(HudRingView.State.IDLE);
                            reply("Research complete, Sir. Poori report BRIEFING panel me hai. "
                                    + firstSentences(report, 2));
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            center.finishTask(task.id, false, message);
                            refreshTasksPanel();
                            setHudState(HudRingView.State.IDLE);
                            reply("Research nahi ho payi, Sir. " + message);
                        });
                    }
                });
    }

    private String firstSentences(String text, int count) {
        String clean = text.replaceAll("\\s+", " ").trim();
        int seen = 0;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c == '.' || c == '।' || c == '!') {
                seen++;
                if (seen >= count) return clean.substring(0, i + 1);
            }
        }
        return clean.length() > 220 ? clean.substring(0, 220) + "…" : clean;
    }

    // ---- Routines ----

    private boolean handleRoutineCommand(String cmd, String s) {
        if (has(s, "routines batao", "routine list", "routine dikhao",
                "meri routines")) {
            showRoutines = true;
            refreshTasksPanel();
            List<CommandCenterStore.Routine> routines = center.routines();
            if (routines.isEmpty()) {
                reply("Koi routine nahi hai, Sir. Bolo: \"roz subah 7 baje briefing routine lagao\".");
            } else {
                StringBuilder sb = new StringBuilder("Routines, Sir:\n");
                for (CommandCenterStore.Routine r : routines) {
                    sb.append("• ").append(r.describe()).append("\n");
                }
                reply(sb.toString().trim());
            }
            return true;
        }
        if (has(s, "routine mitao", "routine delete", "routine hatao")) {
            String name = cmd.replaceAll("(?i).*?(routine mitao|routine delete|routine hatao)\\s*", "").trim();
            List<CommandCenterStore.Routine> before = center.routines();
            boolean removed = !name.isEmpty() && center.removeRoutineMatching(name);
            if (removed) {
                for (CommandCenterStore.Routine r : before) {
                    if (center.routineById(r.id) == null) cancelRoutineAlarm(r.id);
                }
                refreshTasksPanel();
                reply("Routine mita di, Sir.");
            } else {
                reply("Wo routine nahi mili, Sir.");
            }
            return true;
        }
        if (has(s, "routine band", "routine off")) {
            String name = cmd.replaceAll("(?i).*?(routine band karo|routine band|routine off)\\s*", "").trim();
            for (CommandCenterStore.Routine r : center.routines()) {
                if (name.isEmpty() || r.title.toLowerCase(Locale.ROOT)
                        .contains(name.toLowerCase(Locale.ROOT))) {
                    center.setRoutineEnabled(r.id, false);
                    cancelRoutineAlarm(r.id);
                }
            }
            refreshTasksPanel();
            reply("Routine band kar di, Sir. \"Routines batao\" se check kar lo.");
            return true;
        }
        // Add: "roz subah 7 baje briefing routine lagao"
        int[] time = parseClockTime(s);
        if (time == null) {
            reply("Routine ka time bolo, Sir. Jaise \"roz subah 7 baje briefing routine lagao\" "
                    + "ya \"weekday raat 10 baje padhai yaad dilana routine\".");
            return true;
        }
        int daysMask = 0;
        if (has(s, "weekday", "somvaar se shukravaar", "monday to friday")) daysMask = 0x3e;
        else if (has(s, "weekend", "shanivaar ravivaar", "saturday sunday")) daysMask = 0x41;
        String action = cmd.replaceAll("(?i)\\b(roz|har roz|routine lagao|routine set karo|routine)\\b", " ")
                .replaceAll("\\d{1,2}([:.]\\d{2})?\\s*(baje|am|pm)?", " ")
                .replaceAll("(?i)\\b(subah|shaam|sham|raat|dopahar|weekday|weekend)\\b", " ")
                .replaceAll("\\s+", " ").trim();
        if (action.isEmpty()) action = "briefing batao";
        CommandCenterStore.Routine routine = center.addRoutine(
                action, action, time[0], time[1], daysMask);
        scheduleRoutine(routine);
        showRoutines = true;
        refreshTasksPanel();
        reply("Routine lag gayi, Sir: " + routine.describe()
                + ". Us time par notification aayega; tap karne par JARVIS ye kaam karega.");
        return true;
    }

    private int[] parseClockTime(String s) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(baje|am|pm)?")
                .matcher(s);
        while (m.find()) {
            int hour = Integer.parseInt(m.group(1));
            if (hour > 23) continue;
            int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            String suffix = m.group(3);
            if (suffix == null && m.group(2) == null) continue;
            if (has(s, "shaam", "sham", "dopahar", "pm") && hour < 12) hour += 12;
            if (s.contains("raat")) {
                if (hour == 12) hour = 0;
                else if (hour < 12) hour += 12;
            }
            if (has(s, "subah", "am") && hour == 12) hour = 0;
            return new int[]{hour, minute};
        }
        return null;
    }

    private void scheduleAllRoutines() {
        if (center == null) return;
        for (CommandCenterStore.Routine r : center.routines()) {
            if (r.enabled) scheduleRoutine(r);
        }
    }

    private void scheduleRoutine(CommandCenterStore.Routine routine) {
        ReminderReceiver.ensureChannel(this);
        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra(ReminderReceiver.EXTRA_TEXT, routine.title);
        intent.putExtra(ReminderReceiver.EXTRA_ROUTINE_ID, routine.id);
        intent.putExtra(ReminderReceiver.EXTRA_ROUTINE_ACTION, routine.action);
        PendingIntent pending = PendingIntent.getBroadcast(this,
                (int) (routine.id & 0x7fffffff), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;
        long trigger = routine.nextTrigger();
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending);
        }
    }

    private void cancelRoutineAlarm(long routineId) {
        Intent intent = new Intent(this, ReminderReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(this,
                (int) (routineId & 0x7fffffff), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am != null) am.cancel(pending);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        handleV6Intent(intent);
        super.onNewIntent(intent);
        setIntent(intent);
        handleRoutineIntent(intent);
    }

    private void handleRoutineIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra(ReminderReceiver.EXTRA_ROUTINE_ACTION);
        if (action != null && !action.trim().isEmpty()) {
            intent.removeExtra(ReminderReceiver.EXTRA_ROUTINE_ACTION);
            uiHandler.postDelayed(() -> handleCommand(action), 800);
        }
    }

    // ---- File & clipboard intelligence ----

    private void pickFile(String question) {
        pendingFileQuestion = question;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        // v6: video/zip/pdf/docx sab chalega
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"*/*"});
        try {
            startActivityForResult(intent, REQ_FILE);
        } catch (Exception e) {
            reply("File picker nahi khula, Sir.");
        }
    }

    private void analyzeFile(Uri uri, String question) {
        String name = displayName(uri);
        if ("__memory_import__".equals(question)) {
            new Thread(() -> {
                String content = readTextFromUri(uri, 500000);
                int added = content == null ? -1 : memory.importJson(content);
                runOnUiThread(() -> {
                    routeTag = "[OFFLINE]";
                    reply(added >= 0
                            ? "Memory import ho gayi, Sir. " + added
                            + " nayi baatein jud gayi. Ab kul "
                            + memory.factCount() + " yaadein hain."
                            : "Ye memory file samajh nahi aayi, Sir. "
                            + "Export wali JSON file chuno.");
                });
            }).start();
            return;
        }
        String type = getContentResolver().getType(uri);
        if (type != null && type.startsWith("image/")) {
            try {
                Bitmap bitmap = decodeSampled(uri);
                if (bitmap != null) askGeminiVision(bitmap);
                else reply("Photo khul nahi payi, Sir.");
            } catch (Exception e) {
                reply("Photo khul nahi payi, Sir.");
            }
            return;
        }
        V6Engine.FileKind kind = V6Engine.fileKind(name, type);
        if (kind == V6Engine.FileKind.ZIP || kind == V6Engine.FileKind.DOCX
                || kind == V6Engine.FileKind.VIDEO
                || kind == V6Engine.FileKind.AUDIO
                || kind == V6Engine.FileKind.PDF) {
            analyzeV6File(uri, name, kind, question);
            return;
        }
        if (!store.hasApiKey()) {
            reply("File samajhne ke liye Gemini key chahiye, Sir.");
            return;
        }
        CommandCenterStore.TaskItem task = center.addTask("File: " + name);
        refreshTasksPanel();
        setHudState(HudRingView.State.THINKING);
        setBriefing("File padh raha hoon: " + name + "…");
        new Thread(() -> {
            String content = readTextFromUri(uri, 60000);
            runOnUiThread(() -> {
                if (content == null || content.trim().isEmpty()) {
                    center.finishTask(task.id, false, "Text nahi mila");
                    refreshTasksPanel();
                    setHudState(HudRingView.State.IDLE);
                    reply("Is file se text nahi mila, Sir. Text/code/CSV/JSON/photo file try karo. "
                            + "PDF ke liye photo/screenshot bhejna zyada pakka rahega.");
                    return;
                }
                String prompt = (question == null || question.trim().isEmpty()
                        ? "Is file ko Hinglish me summarize karo: main points, important data, "
                        + "aur koi galti/dhyaan dene wali baat."
                        : question)
                        + "\n\nFile name: " + name + "\n\n--- FILE CONTENT ---\n" + content;
                GeminiClient.ask(this, store.getApiKey(), prompt,
                        memory.contextForPrompt(), new GeminiClient.Callback() {
                            @Override public void onResult(String text) {
                                runOnUiThread(() -> {
                                    setBriefing("File: " + name + "\n\n" + text.trim());
                                    center.finishTask(task.id, true, text.trim());
                                    refreshTasksPanel();
                                    setHudState(HudRingView.State.IDLE);
                                    reply("File samajh gaya, Sir. Detail BRIEFING panel me hai. "
                                            + firstSentences(text, 2));
                                });
                            }
                            @Override public void onError(String message) {
                                runOnUiThread(() -> {
                                    center.finishTask(task.id, false, message);
                                    refreshTasksPanel();
                                    setHudState(HudRingView.State.IDLE);
                                    reply("File analyze nahi hui, Sir. " + message);
                                });
                            }
                        });
            });
        }).start();
    }

    private String displayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return "file";
    }

    private String readTextFromUri(Uri uri, int maxChars) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < maxChars * 2) {
                out.write(buf, 0, n);
            }
            String text = out.toString("UTF-8");
            // Binary file guard: zyada control characters = text nahi hai.
            int control = 0;
            for (int i = 0; i < Math.min(text.length(), 4000); i++) {
                char c = text.charAt(i);
                if (c < 9 || (c > 13 && c < 32)) control++;
            }
            if (control > 40) return null;
            return text.length() > maxChars ? text.substring(0, maxChars) : text;
        } catch (Exception e) {
            return null;
        }
    }

    private void handleClipboardCommand(String cmd, String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        String clip = "";
        try {
            if (cm != null && cm.hasPrimaryClip()
                    && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence text = cm.getPrimaryClip().getItemAt(0)
                        .coerceToText(this);
                if (text != null) clip = text.toString();
            }
        } catch (Exception ignored) { }
        if (clip.trim().isEmpty()) {
            reply("Clipboard khaali hai, Sir. Pehle kuch copy karo.");
            return;
        }
        if (!store.hasApiKey()) {
            reply("Clipboard samajhne ke liye Gemini key chahiye, Sir.");
            return;
        }
        String job;
        if (has(s, "translate", "hindi me", "english me")) {
            job = "Is text ko Hinglish me translate karke samjhao";
        } else if (has(s, "correct", "sahi karo", "grammar")) {
            job = "Is text ki grammar/spelling sahi karo, phir batao kya badla";
        } else if (has(s, "explain", "samjhao")) {
            job = "Is text ko simple Hinglish me samjhao";
        } else {
            job = "Is text ko short Hinglish me summarize karo";
        }
        setHudState(HudRingView.State.THINKING);
        String clipped = clip.length() > 20000 ? clip.substring(0, 20000) : clip;
        GeminiClient.ask(this, store.getApiKey(),
                job + ":\n\n" + clipped, memory.contextForPrompt(),
                new GeminiClient.Callback() {
                    @Override public void onResult(String text) {
                        runOnUiThread(() -> {
                            setBriefing("Clipboard\n\n" + text.trim());
                            setHudState(HudRingView.State.IDLE);
                            reply(text.trim());
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            setHudState(HudRingView.State.IDLE);
                            reply("Clipboard ka kaam nahi hua, Sir. " + message);
                        });
                    }
                });
    }

    // ---- Code helper & shortcuts ----

    private void codeHelper(String request) {
        routeTag = "[ONLINE]";
        if (!store.hasApiKey() && !providerConfigured()) {
            reply("Code helper ke liye Gemini key ya provider chahiye, Sir.");
            return;
        }
        setHudState(HudRingView.State.THINKING);
        String prompt = "Code helper: " + request
                + "\nPoora chalne wala code do, upar 2 line Hinglish explanation. "
                + "File name bhi batao.";
        GeminiClient.Callback callback = new GeminiClient.Callback() {
            @Override public void onResult(String text) {
                runOnUiThread(() -> {
                    setBriefing(text.trim());
                    setHudState(HudRingView.State.IDLE);
                    addLog("JARVIS", "Code taiyaar hai, Sir. BRIEFING panel me dekho.");
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Code save karun?")
                            .setMessage("Code app ke Documents folder me save hoga. "
                                    + "Bina tumhare haan ke kuch save nahi hoga.")
                            .setPositiveButton("Save karo", (d, w) -> saveCodeFile(text))
                            .setNegativeButton("Nahi", null)
                            .show();
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("Code nahi bana, Sir. " + message);
                });
            }
        };
        if (providerConfigured()) {
            ProviderClient.askOpenAiCompatible(
                    prefs().getString("provider_endpoint", ""),
                    store.getSecret("provider"),
                    prefs().getString("provider_model", ""),
                    prompt, memory.contextForPrompt(),
                    new ProviderClient.Callback() {
                        @Override public void onResult(String text) { callback.onResult(text); }
                        @Override public void onError(String message) { callback.onError(message); }
                    });
        } else {
            GeminiClient.ask(this, store.getApiKey(), prompt,
                    memory.contextForPrompt(), callback);
        }
    }

    private void saveCodeFile(String text) {
        try {
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (dir == null) dir = getFilesDir();
            if (!dir.exists()) dir.mkdirs();
            String name = "jarvis-code-" + System.currentTimeMillis() + ".txt";
            File out = new File(dir, name);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                fos.write(text.getBytes(StandardCharsets.UTF_8));
            }
            reply("Code save ho gaya, Sir: " + out.getAbsolutePath());
        } catch (Exception e) {
            reply("Code save nahi hua, Sir.");
        }
    }

    private void showShortcuts() {
        List<String> shortcuts = memory.customCommands();
        if (shortcuts.isEmpty()) {
            reply("Koi shortcut/plugin nahi hai, Sir. Sikhao aise: "
                    + "\"jab main bolu study mode to YouTube pe lofi chalao\". "
                    + "Downloaded plugin code JARVIS nahi chalata, sirf tumhare "
                    + "sikhaye safe shortcuts chalte hain.");
            return;
        }
        StringBuilder sb = new StringBuilder("Shortcuts / plugins, Sir:\n");
        for (String item : shortcuts) sb.append("• ").append(item).append("\n");
        sb.append("Mitane ke liye: \"shortcut mitao <naam>\"");
        setBriefing(sb.toString());
        reply(sb.toString());
    }

    // ---- Remote dashboard ----

    private String remoteUrl() {
        String ip = RemoteDashboard.localAddress();
        return ip == null ? "Wi-Fi IP nahi mila"
                : "http://" + ip + ":" + RemoteDashboard.PORT;
    }

    private String remoteStatusText() {
        if (remoteDashboard != null && remoteDashboard.isRunning()) {
            return "Remote dashboard ON hai, Sir. Same Wi-Fi par browser me kholo: "
                    + remoteUrl() + " aur Settings wala PIN dalo. "
                    + "Call/message/payment jaise sensitive kaam remote se nahi honge.";
        }
        return "Remote dashboard band hai, Sir. Settings me PIN set karke ON karo, "
                + "phir same Wi-Fi ke browser se JARVIS ko command de sakoge.";
    }

    private void restoreRemoteDashboard() {
        if (!prefs().getBoolean("remote_on", false)) return;
        String pin = store.getSecret("remote_pin");
        if (pin.length() < 4) return;
        remoteDashboard = new RemoteDashboard(remoteHandler());
        remoteDashboard.start(pin);
    }

    private RemoteDashboard.Handler remoteHandler() {
        return new RemoteDashboard.Handler() {
            @Override public String statusText() {
                return "JARVIS v4.0\nBattery " + batteryPercent()
                        + "% · Network " + networkLabel()
                        + "\nMemory " + memory.factCount() + " baatein"
                        + "\n" + localBriefing();
            }
            @Override public String runCommand(String command) {
                String lower = " " + command.toLowerCase(Locale.ROOT) + " ";
                if (has(lower, "call", "whatsapp", "telegram", "email", "sms",
                        "message bhejo", "payment", "password", "key", "delete",
                        "mita do", "saari yaadein")) {
                    return "Sensitive command remote se blocked hai. Phone par confirm karo.";
                }
                runOnUiThread(() -> handleCommand(command));
                return "Command phone par bhej diya: " + command;
            }
        };
    }

    private void applyRemoteSetting(boolean on, String pin) {
        if (on) {
            if (pin != null && pin.trim().length() >= 4) {
                store.saveSecret("remote_pin", pin.trim());
            }
            String savedPin = store.getSecret("remote_pin");
            if (savedPin.length() < 4) {
                Toast.makeText(this, "Remote ke liye 4+ digit PIN dalo",
                        Toast.LENGTH_LONG).show();
                prefs().edit().putBoolean("remote_on", false).apply();
                return;
            }
            if (remoteDashboard == null) {
                remoteDashboard = new RemoteDashboard(remoteHandler());
            }
            boolean started = remoteDashboard.start(savedPin);
            prefs().edit().putBoolean("remote_on", started).apply();
            reply(started ? remoteStatusText()
                    : "Remote dashboard start nahi hua, Sir. Port busy ho sakta hai.");
        } else {
            if (remoteDashboard != null) remoteDashboard.stop();
            prefs().edit().putBoolean("remote_on", false).apply();
        }
    }

    // ---- Provider Q&A ----

    private void askProvider(String question) {
        routeTag = "[ONLINE]";
        setHudState(HudRingView.State.THINKING);
        ProviderClient.askOpenAiCompatible(
                prefs().getString("provider_endpoint", ""),
                store.getSecret("provider"),
                prefs().getString("provider_model", ""),
                question, memory.contextForPrompt(question),
                new ProviderClient.Callback() {
                    @Override public void onResult(String text) {
                        runOnUiThread(() -> {
                            if (autoMemoryOn()) {
                                memory.addConversation("JARVIS", text.trim());
                            }
                            reply(text.trim());
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            setHudState(HudRingView.State.IDLE);
                            reply(message + " Gemini par wapas jaane ke liye Settings me provider band karo.");
                        });
                    }
                });
    }


    // ---------------- Google Search jawab ----------------

    private void askGeminiWithSearch(String question) {
        routeTag = "[ONLINE]";
        String key = store.getApiKey();
        if (key == null || key.isEmpty()) {
            openUrl("https://www.google.com/search?q=" + enc(question),
                    "Gemini key nahi hai, Sir, isliye Google search khol diya: " + question);
            return;
        }
        setHudState(HudRingView.State.THINKING);
        addLog("JARVIS", "Google Search karke latest jawab la raha hoon, Sir...  [ONLINE]");
        final long startMs = System.currentTimeMillis();
        GeminiClient.askWithSearch(this, key, question,
                memory.contextForPrompt(question), new GeminiClient.Callback() {
                    @Override public void onResult(String text) {
                        runOnUiThread(() -> {
                            String answer = text == null ? "" : text.trim();
                            String spoken = answer;
                            int sourcesAt = answer.indexOf("\n\nSources:");
                            if (sourcesAt >= 0) spoken = answer.substring(0, sourcesAt).trim();
                            double secs = (System.currentTimeMillis() - startMs) / 1000.0;
                            addLog("JARVIS", answer + String.format(Locale.ROOT,
                                    "  [ONLINE] [Google Search, %.1fs]", secs));
                            if (autoMemoryOn()) memory.addConversation("JARVIS", spoken);
                            speak(spoken);
                            if (!ttsReady) setHudState(HudRingView.State.IDLE);
                        });
                    }

                    @Override public void onError(String message) {
                        runOnUiThread(() -> {
                            setHudState(HudRingView.State.IDLE);
                            reply("Search jawab nahi aaya, Sir. " + message);
                        });
                    }
                });
    }

    // ---------------- Gemini ----------------

    private void askGemini(String question) {
        routeTag = "[ONLINE]";
        if (providerConfigured()) {
            askProvider(question);
            return;
        }
        String key = store.getApiKey();
        if (key == null || key.isEmpty()) {
            reply("Is sawaal ke liye Gemini chahiye, Sir. Upar Settings me free Gemini API key dalo, "
                    + "phir main har sawaal ka jawab dunga. Tab tak app kholna, call, torch, "
                    + "alarm jaise kaam bina key ke chalenge.");
            return;
        }
        final String memCtx = memory.contextForPrompt(question);
        final String cacheKey = question.trim().toLowerCase(Locale.ROOT)
                + "|" + memory.list().hashCode();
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
                                if (autoMemoryOn()) {
                                    memory.addConversation("JARVIS", fullText.trim());
                                }
                                if (answerCache.size() >= 20) {
                                    answerCache.remove(
                                            answerCache.keySet().iterator().next());
                                }
                                answerCache.put(cacheKey, fullText.trim());
                            }
                            double secs = (firstMs[0] > 0 ? firstMs[0]
                                    : System.currentTimeMillis() - startMs) / 1000.0;
                            String latency = String.format(Locale.ROOT,
                                    "  [ONLINE] [pehla jawab %.1fs]", secs);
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

    // ================= v6.0 ULTRON =================

    private boolean systemOn() {
        return SystemService.running
                || prefs().getBoolean("system_on", false);
    }

    private void refreshSystemButton() {
        if (systemButton != null) {
            systemButton.setText(systemOn()
                    ? "■ SYSTEM OFF KARO"
                    : (isFemaleCharacter() ? "● SYSTEM ON — HEY ZENO"
                            : "● SYSTEM ON — HEY ULTRON"));
        }
    }

    private void toggleSystem() {
        if (systemOn()) {
            stopSystemMode();
            reply("System band kar diya, Sir. Ab main hamesha nahi sununga. "
                    + "MIC dabakar baat kar sakte ho.");
        } else {
            startSystemMode();
        }
        refreshSystemButton();
    }

    private void startSystemMode() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingCommand = "system on karo";
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    REQ_MIC);
            reply("System ON ke liye mic permission chahiye, Sir. Allow karo.");
            return;
        }
        Intent i = new Intent(this, SystemService.class);
        i.setAction(SystemService.ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            prefs().edit().putBoolean("system_on", true).apply();
            reply("System ON, Mexo. Screen off par bhi \"Hey Zeno\" ya "
                    + "\"Hey Jarvis\" bolo, wahi character jawab dega aur "
                    + "command karega. Band karne ke liye bolo "
                    + "\"system band karo\" ya button dabao. "
                    + V89Engine.wakeLimitText());
        } catch (Exception e) {
            reply("System ON nahi hua, Sir: " + e.getMessage());
        }
        refreshSystemButton();
    }

    private void stopSystemMode() {
        Intent i = new Intent(this, SystemService.class);
        i.setAction(SystemService.ACTION_STOP);
        try { startService(i); } catch (Exception ignored) { }
        prefs().edit().putBoolean("system_on", false).apply();
        refreshSystemButton();
    }

    private void handleV6Intent(Intent intent) {
        if (intent == null) return;
        String autoDone = intent.getStringExtra("automation_done");
        if (autoDone != null && !autoDone.isEmpty()) {
            intent.removeExtra("automation_done");
            routeTag = "[OFFLINE]";
            reply(autoDone);
        }
        String autoErr = intent.getStringExtra("automation_error");
        if (autoErr != null && !autoErr.isEmpty()) {
            intent.removeExtra("automation_error");
            routeTag = "[OFFLINE]";
            reply(autoErr);
        }
        String dlFolderExtra = intent.getStringExtra("automation_download_folder");
        if (dlFolderExtra != null && !dlFolderExtra.isEmpty()) {
            intent.removeExtra("automation_download_folder");
            long since = intent.getLongExtra("automation_download_since",
                    System.currentTimeMillis() - 60000);
            intent.removeExtra("automation_download_since");
            copyLatestImageToFolder(dlFolderExtra, since);
        }
        String sentTo = intent.getStringExtra("v6_sent_to");
        if (sentTo != null && !sentTo.isEmpty()) {
            intent.removeExtra("v6_sent_to");
            routeTag = "[OFFLINE]";
            reply(sentTo + " ko message bhej diya, Sir. Kaam ho gaya.");
        }
        long scheduleId = intent.getLongExtra("v6_schedule_id", -1);
        if (scheduleId >= 0) {
            intent.removeExtra("v6_schedule_id");
            runScheduledPost(scheduleId);
        }
        String wakeWho = intent.getStringExtra("v6_wake_character");
        if (wakeWho != null && !wakeWho.isEmpty()) {
            intent.removeExtra("v6_wake_character");
            if ("zeno".equals(wakeWho) && !isFemaleCharacter()) {
                switchCharacter(DualCharacter.FEMALE, false);
            } else if ("jarvis".equals(wakeWho) && isFemaleCharacter()) {
                switchCharacter(DualCharacter.MALE, false);
            }
            micMuted = false;
            conversationMode = true;
        }
        String voiceCmd = intent.getStringExtra("v6_voice_command");
        if (voiceCmd != null && !voiceCmd.isEmpty()) {
            intent.removeExtra("v6_voice_command");
            if (voiceCmd.startsWith("__wake__")) {
                // "Hey Zeno" / "Hey Jarvis": wahi character saamne aaye.
                String who = voiceCmd.contains(":")
                        ? voiceCmd.substring(voiceCmd.indexOf(':') + 1) : "";
                if ("zeno".equals(who) && !isFemaleCharacter()) {
                    switchCharacter(DualCharacter.FEMALE, false);
                } else if ("jarvis".equals(who) && isFemaleCharacter()) {
                    switchCharacter(DualCharacter.MALE, false);
                }
                micMuted = false;
                conversationMode = true;
                reply(isFemaleCharacter()
                        ? "Boliye Mexo, main sun rahi hu."
                        : "Boliye, Sir. Main sun raha hoon.");
                uiHandler.postDelayed(() -> startListening(false), 900);
            } else if (voiceCmd.startsWith("__ringing__:")) {
                micMuted = false;
                conversationMode = true;
                String name = voiceCmd.substring("__ringing__:".length());
                routeTag = "[OFFLINE]";
                reply("Mexo Sir, " + name + " ka call aa raha hai. "
                        + "Utha lu ya kaat du? Bolo \"haan uthao\" ya \"kaato\".");
                uiHandler.postDelayed(() -> startListening(false), 1600);
            } else {
                handleCommand(voiceCmd);
            }
        }
        refreshSystemButton();
    }

    private boolean handleV6Command(String cmd, String s) {
        // 8. System ON/OFF + wake
        if (V6Engine.isSystemOff(cmd)) {
            stopSystemMode();
            reply("System band kar diya, Sir.");
            return true;
        }
        if (V6Engine.isSystemOn(cmd)) {
            startSystemMode();
            return true;
        }
        if (V6Engine.isWakePhrase(cmd)
                && V6Engine.commandAfterWake(cmd).isEmpty()) {
            reply("Boliye, Sir. Main haazir hoon.");
            return true;
        }
        // 7. Call uthao / kaato
        if (SystemService.ringing && V6Engine.isRejectCall(cmd)) {
            rejectCall();
            return true;
        }
        if (SystemService.ringing && V6Engine.isAnswerCall(cmd)) {
            answerCall();
            return true;
        }
        if (has(s, "call uthao", "call kaato") && !SystemService.ringing) {
            reply("Abhi koi call nahi aa raha, Sir. Call aayega to main "
                    + "naam bolke bata dunga, phir \"haan uthao\" bolna.");
            return true;
        }
        // Memory pakki: export/import + recall sawaal (sab offline)
        if (has(s, "memory export", "yaad export", "memory backup",
                "yaad ka backup", "memory save karo file")) {
            exportMemory();
            return true;
        }
        if (has(s, "memory import", "yaad import", "memory lao",
                "backup se yaad")) {
            pendingFileQuestion = "__memory_import__";
            pickFile("__memory_import__");
            reply("Memory wali file chuno, Sir. Main merge kar dunga, "
                    + "purani yaad nahi mitegi.");
            return true;
        }
        if (has(s, "meri pasand kya", "mujhe kya pasand", "meri pasand batao")) {
            reply(preferenceReply());
            return true;
        }
        if (has(s, "kal kya baat", "kal kya bola", "pichhle din kya baat",
                "kal ki baat")) {
            reply(yesterdayReply());
            return true;
        }
        if (has(s, "mera college kaunsa", "mera college konsa",
                "mera college kya", "college kaunsa hai mera",
                "mera naam kya", "main kaun hu", "main kon hu")) {
            String answer = recallAnswer(cmd);
            if (answer != null) {
                reply(answer);
                return true;
            }
        }
        // 9. Improvement list
        String note = V6Engine.improvementNote(cmd);
        if (note != null) {
            boolean ok = v6Store.addImprovement(note);
            reply(ok ? "Kami note kar li, Mexo: \"" + note
                    + "\". improvements.txt me tareekh ke saath likh di hai. "
                    + "\"Kami list batao\" bolo to suna dunga, Settings me "
                    + "Kami Note se file dekh/share bhi sakte ho."
                    : "Note save nahi hua, Mexo. Dobara bolo.");
            return true;
        }
        if (V89Engine.isKamiShare(cmd) || has(s, "improvement share",
                "improvement list share", "improvement bhejo")) {
            shareImprovements();
            return true;
        }
        if (V6Engine.isImprovementList(cmd)) {
            String text = v6Store.improvementsText();
            setBriefing(text);
            reply(text);
            return true;
        }
        if (V6Engine.isFeatureRequest(cmd)) {
            v6Store.addImprovement("Feature maanga: " + cmd);
            reply("Sir, naya feature code se banta hai, main khud apna code "
                    + "badal ke naya version install nahi kar sakta. "
                    + "Ye baat improvement list me likh li hai — agle update "
                    + "me Mexo ke saath ye feature banega. Chhota shortcut "
                    + "chahiye to bolo: \"naya command banao jab main bolu "
                    + "X to Y karo\", wo main abhi seekh lunga.");
            return true;
        }
        // 12. Schedule post
        if (V6Engine.isPostHowTo(cmd)) {
            String platform = V6Engine.schedulePlatform(cmd);
            reply(V6Engine.postHowTo(platform == null ? "instagram" : platform,
                    telegramBotReady()));
            return true;
        }
        if (V6Engine.isScheduleList(cmd)) {
            reply(v6Store.schedulesText());
            return true;
        }
        if (V6Engine.isScheduleCancel(cmd)) {
            String platform = V6Engine.schedulePlatform(cmd);
            int removed = v6Store.cancelSchedules(platform);
            reply(removed > 0
                    ? removed + " scheduled post cancel kar diye, Sir."
                    : "Cancel karne ko koi scheduled post nahi hai, Sir.");
            return true;
        }
        if (V6Engine.isSchedulePost(cmd)) {
            schedulePost(cmd);
            return true;
        }
        // 10. Voice change voice se
        String vc = V6Engine.voiceChange(cmd);
        if (vc != null) {
            changeVoice(vc);
            return true;
        }
        // 1/6/11. Screen dekho / screenshot
        if (V6Engine.isScreenshot(cmd)) {
            requestScreenCapture("screenshot", V6Engine.screenshotFolder(cmd));
            return true;
        }
        if (V6Engine.isScreenLook(cmd)) {
            requestScreenCapture("look", null);
            return true;
        }
        // Accessibility setup command
        if (has(s, "accessibility on", "accessibility kholo",
                "auto send on", "auto-send on")) {
            reply(UltronAccessibilityService.isRunning()
                    ? "Accessibility pehle se ON hai, Sir. Auto-send chalega."
                    : "Settings khol raha hoon, Sir. Accessibility me ULTRON "
                    + "chunke ON kar do, phir message khud bhej dunga.");
            if (!UltronAccessibilityService.isRunning()) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Exception ignored) { }
            }
            return true;
        }
        // 3. App khol ke message SEND
        V6Engine.SendTask task = V6Engine.parseSendTask(cmd);
        if (task != null) {
            autoSend(task, cmd, s);
            return true;
        }
        return false;
    }

    private void changeVoice(String kind) {
        switch (kind) {
            case "deeper":
                prefs().edit().putInt("voice_warp", 90)
                        .putFloat("voice_pitch", 0.50f).apply();
                setVoicePreset("ultron");
                reply("Awaaz aur gehri kar di, Sir. Ab main Ultron ki tarah "
                        + "bhaari awaaz me bolunga.");
                break;
            case "lighter":
                prefs().edit().putInt("voice_warp", 35)
                        .putFloat("voice_pitch", 0.78f).apply();
                applyVoicePreset();
                reply("Awaaz halki kar di, Sir.");
                break;
            case "normal":
                prefs().edit().remove("voice_warp")
                        .putFloat("voice_pitch", 0.82f).apply();
                setVoicePreset("normal");
                reply("Normal awaaz laga di, Sir.");
                break;
            case "jarvis":
                prefs().edit().remove("voice_warp")
                        .putFloat("voice_pitch", 0.72f).apply();
                setVoicePreset("jarvis");
                reply("Jarvis wali awaaz laga di, Sir.");
                break;
            default: // cycle
                String cur = voicePreset();
                String next = "ultron".equals(cur) ? "jarvis"
                        : "jarvis".equals(cur) ? "normal" : "ultron";
                prefs().edit().remove("voice_warp").apply();
                setVoicePreset(next);
                reply("Awaaz badal di, Sir. Ab " + voicePresetLabel()
                        + " chal rahi hai. Aur gehri chahiye to bolo "
                        + "\"awaaz aur gehri karo\".");
                break;
        }
    }


    // ---------- App automation: AI prompt + image download ----------
    /** Naam se laga hua app dhundho. return {package, label} ya null. */
    private String[] findInstalledApp(String name) {
        String known = AppAutomation.knownPackage(name);
        PackageManager pm = getPackageManager();
        if (known != null && pm.getLaunchIntentForPackage(known) != null) {
            try {
                String label = pm.getApplicationLabel(
                        pm.getApplicationInfo(known, 0)).toString();
                return new String[]{known, label};
            } catch (Exception ignored) {
                return new String[]{known, name};
            }
        }
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        String[] best = null;
        int bestScore = 0;
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String label = ri.loadLabel(pm).toString();
            int score = AppAutomation.appMatchScore(label, name);
            if (score > bestScore) {
                bestScore = score;
                best = new String[]{ri.activityInfo.packageName, label};
                if (score == 2) break;
            }
        }
        return best;
    }

    private void askPlayStore(String appName) {
        reply("\"" + appName + "\" app phone me nahi mila, Sir. "
                + "Play Store khol du lagane ke liye? Bolo haan ya na.");
        pendingConfirmWhat = "Play Store";
        pendingVoiceConfirm = () -> {
            try {
                Intent ps = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("market://search?q=" + enc(appName)));
                ps.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(ps);
                reply("Play Store khol diya, Sir.");
            } catch (Exception e) {
                openUrl("https://play.google.com/store/search?q=" + enc(appName),
                        "Play Store khol diya, Sir.");
            }
        };
        micMuted = false;
        conversationMode = true;
        uiHandler.postDelayed(() -> startListening(false), 2200);
    }

    /** "ChatGPT kholo aur dog ki image banao" — app kholo, prompt likho, bhejo. */
    private void runAiTask(AppAutomation.AiTask task) {
        String[] app = findInstalledApp(task.app);
        if (app == null) {
            askPlayStore(task.app);
            return;
        }
        if (!UltronAccessibilityService.isRunning()) {
            reply(app[1] + " khol deta hoon, Sir, lekin prompt khud likh ke "
                    + "bhejne ke liye Accessibility ON karna hoga (ek baar). "
                    + "Settings me jaake ON kar do, phir yehi bolo — main "
                    + "likh ke bhej dunga. Prompt ye hoga: \""
                    + task.prompt + "\"");
            openAppByName(app[1]);
            return;
        }
        lastAutomationPackage = app[0];
        UltronAccessibilityService.queuePrompt(app[0], app[1],
                task.prompt, task.image);
        Intent launch = getPackageManager().getLaunchIntentForPackage(app[0]);
        if (launch == null) {
            askPlayStore(task.app);
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launch);
        reply(app[1] + " khol diya, Sir. Prompt likh ke bhej raha hoon: \""
                + task.prompt + "\""
                + (task.image
                        ? " Image banne me thoda time lagega, ban jaye to "
                                + "main bata dunga. Phir bolo \"image "
                                + "download kar lo\" aur folder ka naam."
                        : ""));
    }

    /** "ab image download kar lo, Dogs folder me save karo" */
    private void runDownloadImage(String folder) {
        if (!UltronAccessibilityService.isRunning()) {
            reply("Image khud download karke " + folder + " folder me "
                    + "rakhne ke liye Accessibility ON karna hoga, Sir "
                    + "(ek baar). ON karke phir bolo.");
            return;
        }
        String pkg = lastAutomationPackage;
        UltronAccessibilityService.queueDownload(pkg, folder);
        reply("Image download karke Pictures/" + folder + " me save kar "
                + "raha hoon, Sir. App wali screen par hi raho ek pal.");
        if (pkg != null) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            }
        }
    }

    /** Download ke baad nayi image dhundh ke boli folder me copy karo. */
    private void copyLatestImageToFolder(String folder, long sinceMs) {
        new Thread(() -> {
            long deadline = System.currentTimeMillis() + 45_000;
            while (System.currentTimeMillis() < deadline) {
                try {
                    String[] proj = {MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.RELATIVE_PATH,
                            MediaStore.Images.Media.DATE_ADDED};
                    String sel = MediaStore.Images.Media.DATE_ADDED + " >= ?";
                    String[] args = {String.valueOf(sinceMs / 1000 - 180)};
                    try (android.database.Cursor cur = getContentResolver().query(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj,
                            sel, args,
                            MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                        if (cur != null && cur.moveToFirst()) {
                            long id = cur.getLong(0);
                            String rel = cur.getString(2);
                            Uri src = android.content.ContentUris.withAppendedId(
                                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                            String targetRel = "Pictures/" + folder;
                            if (rel != null && rel.startsWith(targetRel)) {
                                runOnUiThread(() -> reply("Image pehle se "
                                        + targetRel + " me hai, Sir. "
                                        + "Gallery me dikhegi."));
                                return;
                            }
                            String name = "Jarvis-" + new SimpleDateFormat(
                                    "yyyyMMdd-HHmmss", Locale.ENGLISH)
                                    .format(new Date()) + ".jpg";
                            ContentValues values = new ContentValues();
                            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                            values.put(MediaStore.Images.Media.MIME_TYPE,
                                    "image/jpeg");
                            if (Build.VERSION.SDK_INT >= 29) {
                                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                                        targetRel);
                            }
                            Uri dst = getContentResolver().insert(
                                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                    values);
                            if (dst != null) {
                                try (java.io.InputStream in =
                                             getContentResolver()
                                                     .openInputStream(src);
                                     OutputStream out = getContentResolver()
                                             .openOutputStream(dst)) {
                                    if (in != null && out != null) {
                                        byte[] buf = new byte[8192];
                                        int n;
                                        while ((n = in.read(buf)) > 0) {
                                            out.write(buf, 0, n);
                                        }
                                    }
                                }
                                runOnUiThread(() -> reply("Ho gaya, Sir. Image "
                                        + targetRel + "/" + name
                                        + " me save kar di. Gallery me dikhegi."));
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) { }
                try { Thread.sleep(2500); } catch (Exception ignored) { }
            }
            runOnUiThread(() -> reply("Download hui image gallery me nahi "
                    + "mili, Sir. App me download button dabaa ke phir bolo, "
                    + "main " + folder + " folder me rakh dunga."));
        }).start();
    }

    // ---------- 3. Auto-send (Accessibility) ----------
    private boolean finalSendConfirmOn() {
        return prefs().getBoolean("final_send_confirm", true);
    }

    private void autoSend(V6Engine.SendTask task, String cmd, String s) {
        if (finalSendConfirmOn() && !bypassConfirmOnce) {
            pendingConfirmWhat = task.app + " message";
            pendingVoiceConfirm = () -> autoSend(task, cmd, s);
            reply(task.recipient + " ko " + task.app + " par \""
                    + task.message + "\" bhej du, Sir? Bolo haan ya na. "
                    + "(Bina poochhe bhejna ho to bolo \"bina confirm bhejo\")");
            micMuted = false;
        conversationMode = true;
        uiHandler.postDelayed(() -> startListening(false), 2200);
            return;
        }
        bypassConfirmOnce = false;
        if (!UltronAccessibilityService.isRunning()) {
            // Draft wala purana tareeka + saaf batao.
            new AlertDialog.Builder(this)
                    .setTitle("Auto-send ke liye ek setting")
                    .setMessage("Sir, message khud type karke SEND dabane ke liye "
                            + "Accessibility ON karna hoga (ek baar). Abhi main "
                            + "chat khol ke message taiyaar kar deta hoon, "
                            + "Send aapko dabana hoga.")
                    .setPositiveButton("Accessibility ON karo", (d, w) -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Draft kholo", (d, w) ->
                            draftSend(task, cmd, s))
                    .show();
            speak("Sir, auto-send ke liye Accessibility ON karna hoga. "
                    + "Screen par option diya hai.");
            return;
        }
        String pkg = V6Engine.packageForApp(task.app);
        if ("sms".equals(task.app)) {
            try {
                pkg = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
            } catch (Exception ignored) { }
        }
        if ("email".equals(task.app) || "gmail".equals(task.app)) {
            pkg = "com.google.android.gm";
        }
        lastAutomationPackage = pkg;
        final String sendPkg = pkg;
        if ("whatsapp".equals(task.app)) {
            if (!ensureContactsPermission(cmd)) return;
            List<Contact> contacts = findContacts(cleanName(task.recipient));
            if (contacts.isEmpty()) {
                reply("\"" + task.recipient + "\" naam ka contact nahi mila, Sir. "
                        + "Galat bande ko nahi bhejunga. Sahi naam bolo.");
                return;
            }
            pickContact(contacts, "Kisko bhejun? Pakka karo", contact -> {
                UltronAccessibilityService.queueSend(sendPkg, contact.name, task.message);
                openWhatsApp(contact, task.message);
                reply(contact.name + " ko \"" + task.message
                        + "\" bhej raha hoon, Sir. Chat khulte hi Send dab jayega.");
            });
            return;
        }
        // Telegram / Instagram / SMS / Email: app kholo, accessibility
        // type karke FINAL SEND khud dabayega.
        UltronAccessibilityService.queueSend(pkg, task.recipient, task.message);
        boolean opened = false;
        if ("sms".equals(task.app)) {
            try {
                Intent sms = new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("smsto:" + task.recipient));
                sms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(sms);
                opened = true;
            } catch (Exception ignored) { }
        }
        if ("email".equals(task.app) || "gmail".equals(task.app)) {
            try {
                Intent mail = new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("mailto:" + task.recipient));
                mail.setPackage(pkg);
                mail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(mail);
                opened = true;
            } catch (Exception ignored) { }
        }
        if ("telegram".equals(task.app)
                && CommandParser.firstUsername(task.recipient) != null) {
            String user = CommandParser.firstUsername(task.recipient);
            opened = openPackageUrl("https://t.me/" + user, pkg);
        }
        if (!opened) opened = openAppByName(task.app);
        if (opened) {
            reply(task.app + " khol diya, Sir. " + task.recipient + " ki chat "
                    + "kholo, message main type karke bhej dunga. "
                    + "Chat na khule to naam par tap kar do.");
        } else {
            reply(task.app + " app nahi mila, Sir.");
        }
    }

    private void draftSend(V6Engine.SendTask task, String cmd, String s) {
        switch (task.app) {
            case "whatsapp": handleWhatsApp(cmd, s); break;
            case "telegram": handleTelegram(cmd, s); break;
            case "instagram": handleInstagram(cmd, s); break;
            default: handleGenericMessage(cmd, s); break;
        }
    }

    // ---------- 7. Call answer/reject ----------
    private void answerCall() {
        try {
            TelecomManager tm = (TelecomManager) getSystemService(TELECOM_SERVICE);
            if (tm != null && Build.VERSION.SDK_INT >= 26) {
                tm.acceptRingingCall();
                reply("Call utha liya, Sir. Baat karo.");
                return;
            }
        } catch (SecurityException e) {
            reply("Call uthane ki permission nahi hai, Sir. Settings me "
                    + "Phone permission Allow karo, phir main utha dunga.");
            return;
        } catch (Exception ignored) { }
        reply("Call utha nahi paya, Sir. Screen se utha lo.");
    }

    private void rejectCall() {
        try {
            TelecomManager tm = (TelecomManager) getSystemService(TELECOM_SERVICE);
            if (tm != null && Build.VERSION.SDK_INT >= 28) {
                boolean ok = tm.endCall();
                if (ok) {
                    reply("Call kaat diya, Sir.");
                    return;
                }
            }
        } catch (Exception ignored) { }
        reply("Call kaat nahi paya, Sir. Android ye permission aam app ko "
                + "nahi deta — screen se kaat do. Uthana main kar dunga.");
    }

    // ---------- 1/6/11. Screen capture ----------
    private void requestScreenCapture(String action, String folder) {
        pendingScreenAction = action;
        pendingScreenFolder = folder;
        try {
            MediaProjectionManager mpm = (MediaProjectionManager)
                    getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(),
                    REQ_PROJECTION);
            addLog("JARVIS", "Screen ki permission maang raha hoon, Sir. "
                    + "\"Start now\" dabao.  " + routeTag);
        } catch (Exception e) {
            reply("Screen capture shuru nahi hua, Sir: " + e.getMessage());
        }
    }

    private void captureScreen(int resultCode, Intent data) {
        final String action = pendingScreenAction;
        final String folder = pendingScreenFolder;
        pendingScreenAction = null;
        pendingScreenFolder = null;
        new Thread(() -> {
            MediaProjection projection = null;
            VirtualDisplay display = null;
            ImageReader reader = null;
            try {
                MediaProjectionManager mpm = (MediaProjectionManager)
                        getSystemService(MEDIA_PROJECTION_SERVICE);
                projection = mpm.getMediaProjection(resultCode, data);
                DisplayMetrics metrics = getResources().getDisplayMetrics();
                int w = metrics.widthPixels;
                int h = metrics.heightPixels;
                int dpi = metrics.densityDpi;
                reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
                display = projection.createVirtualDisplay("ultron-screen",
                        w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        reader.getSurface(), null, null);
                Thread.sleep(700);
                Image image = reader.acquireLatestImage();
                if (image == null) {
                    Thread.sleep(500);
                    image = reader.acquireLatestImage();
                }
                if (image == null) {
                    runOnUiThread(() -> reply(
                            "Screenshot nahi ban paya, Sir. Dobara bolo."));
                    return;
                }
                Image.Plane plane = image.getPlanes()[0];
                ByteBuffer buffer = plane.getBuffer();
                int pixelStride = plane.getPixelStride();
                int rowStride = plane.getRowStride();
                int rowPadding = rowStride - pixelStride * w;
                Bitmap bitmap = Bitmap.createBitmap(
                        w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888);
                bitmap.copyPixelsFromBuffer(buffer);
                image.close();
                Bitmap cropped = Bitmap.createBitmap(bitmap, 0, 0, w, h);
                runOnUiThread(() -> {
                    if ("look".equals(action)) {
                        askGeminiVision(cropped,
                                "Ye Mexo ke phone ki screen hai. Hinglish me batao: "
                                + "screen par kya hai, koi kami/gadbad dikhe to wo, "
                                + "aur aage kya karna chahiye. Short aur saaf.");
                    } else {
                        String path = saveScreenshot(cropped, folder);
                        reply(path != null
                                ? "Screenshot le liya, Sir. Save ho gaya: " + path
                                : "Screenshot save nahi ho paya, Sir.");
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> reply(
                        "Screen capture me gadbad, Sir: " + e.getMessage()));
            } finally {
                try { if (display != null) display.release(); } catch (Exception ignored) { }
                try { if (reader != null) reader.close(); } catch (Exception ignored) { }
                try { if (projection != null) projection.stop(); } catch (Exception ignored) { }
            }
        }).start();
    }

    /** Screenshot gallery me named folder me save. Path wapas. */
    private String saveScreenshot(Bitmap bitmap, String folder) {
        String name = "Ultron-" + new SimpleDateFormat("yyyyMMdd-HHmmss",
                Locale.ENGLISH).format(new Date()) + ".png";
        String rel = folder == null || folder.isEmpty()
                ? "Pictures/Ultron" : folder;
        if (!rel.contains("/")) rel = "Pictures/" + rel;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, rel);
            }
            Uri uri = getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return null;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) return null;
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            return rel + "/" + name;
        } catch (Exception e) {
            return null;
        }
    }

    private void askGeminiVision(Bitmap bitmap, String prompt) {
        routeTag = "[ONLINE]";
        String key = store.getApiKey();
        if (key == null || key.isEmpty()) {
            reply("Screen samajhne ke liye Gemini key chahiye, Sir. "
                    + "Settings me free key dalo. Screenshot bina key ke bhi "
                    + "le sakta hoon — bolo \"screenshot lo\".");
            return;
        }
        setHudState(HudRingView.State.THINKING);
        addLog("JARVIS", "Screen dekh raha hoon, Sir...");
        new Thread(() -> {
            try {
                Bitmap scaled = scaleToMax(bitmap, 1024);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos);
                String base64 = android.util.Base64.encodeToString(
                        baos.toByteArray(), android.util.Base64.NO_WRAP);
                GeminiClient.askVision(this, key, base64, "image/jpeg", prompt,
                        new GeminiClient.Callback() {
                            @Override public void onResult(String text) {
                                runOnUiThread(() -> {
                                    setBriefing(text.trim());
                                    reply(text.trim());
                                });
                            }
                            @Override public void onError(String message) {
                                runOnUiThread(() -> {
                                    setHudState(HudRingView.State.IDLE);
                                    reply("Screen samajh nahi aayi, Sir. " + message);
                                });
                            }
                        });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("Screen taiyaar nahi ho payi, Sir.");
                });
            }
        }).start();
    }

    // ---------- Memory export/recall ----------
    private void exportMemory() {
        new Thread(() -> {
            String json = memory.exportJson();
            String path = null;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME,
                        "mexo-jarvis-memory.json");
                values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                if (Build.VERSION.SDK_INT >= 29) {
                    values.put(MediaStore.Downloads.RELATIVE_PATH,
                            "Download/Ultron");
                }
                Uri uri = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    try (OutputStream out =
                                 getContentResolver().openOutputStream(uri)) {
                        out.write(json.getBytes(StandardCharsets.UTF_8));
                    }
                    path = "Download/Ultron/mexo-jarvis-memory.json";
                }
            } catch (Exception ignored) { }
            final String savedPath = path;
            runOnUiThread(() -> {
                routeTag = "[OFFLINE]";
                reply(savedPath != null
                        ? "Memory backup ban gaya, Sir: " + savedPath
                        + ". Is file ko PC par le jaakar wahan "
                        + "\"memory import karo\" se wahi yaadein aa jayengi."
                        : "Memory backup save nahi hua, Sir.");
            });
        }).start();
    }

    private String preferenceReply() {
        List<String> hits = V5Engine.semanticRecall(
                "pasand favourite", memory.list(), 5);
        StringBuilder sb = new StringBuilder();
        for (String h : hits) {
            if (h.toLowerCase(Locale.ROOT).contains("pasand")
                    || h.toLowerCase(Locale.ROOT).contains("favourite")
                    || h.toLowerCase(Locale.ROOT).contains("favorite")) {
                sb.append("• ").append(h).append("\n");
            }
        }
        List<String> songs = memory.topUse("song", 3);
        if (!songs.isEmpty()) {
            sb.append("• Zyada sunne wale gaane: ")
                    .append(String.join(", ", songs)).append("\n");
        }
        if (sb.length() == 0) {
            return "Abhi aapki pasand note nahi hai, Sir. Bolo jaise: "
                    + "\"mujhe lofi gaane pasand hain\" — main yaad rakh lunga.";
        }
        return "Aapki pasand, Sir:\n" + sb.toString().trim();
    }

    private String yesterdayReply() {
        List<String> recent = memory.recentConversation(30);
        if (recent.isEmpty()) {
            return "Kal ki baat-cheet yaad nahi hai, Sir. "
                    + "Ab se sab baatein note hoti hain.";
        }
        StringBuilder sb = new StringBuilder(
                "Pichhli baat-cheet ye rahi, Sir:\n");
        int from = Math.max(0, recent.size() - 10);
        for (int i = from; i < recent.size(); i++) {
            sb.append(recent.get(i)).append("\n");
        }
        return sb.toString().trim();
    }

    /** "Mera college kaunsa hai" type sawaal ka yaad se jawab. */
    private String recallAnswer(String cmd) {
        List<String> hits = V5Engine.semanticRecall(cmd, memory.list(), 3);
        for (String h : hits) {
            String low = h.toLowerCase(Locale.ROOT);
            if (low.contains("college") || low.contains("naam")
                    || low.contains("mexo")) {
                return h + " — aapne bataya tha, Sir.";
            }
        }
        return null;
    }

    /** Live screen command: kaam aankhon ke saamne, sunna jaari. */
    private boolean handleLiveCommand(String cmd) {
        LiveScreen.Result live = LiveScreen.parse(cmd);
        if (live.action == LiveScreen.Action.NONE) return false;
        routeTag = "[OFFLINE]";
        if (live.action == LiveScreen.Action.BROWSER_SEARCH) {
            String q = live.arg.isEmpty() ? "cricket score" : live.arg;
            openUrl("https://www.google.com/search?q=" + enc(q),
                    "Browser me \"" + q + "\" search kar diya, Mexo. "
                    + "Dekho screen par. Aage bolo — \"pehla wala kholo\", "
                    + "\"neeche scroll karo\" — main sunta rahunga.");
            startLiveListening();
            return true;
        }
        if (live.action == LiveScreen.Action.SCREENSHOT
                && !UltronAccessibilityService.isRunning()) {
            return false; // purana screenshot rasta chalega
        }
        if (!UltronAccessibilityService.isRunning()) {
            reply("Live screen kaam ke liye Accessibility ON karni hogi, "
                    + "Mexo. " + LiveScreen.limitText());
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception ignored) { }
            return true;
        }
        reply(UltronAccessibilityService.instance.liveAction(
                live.action, live.arg));
        startLiveListening();
        return true;
    }

    /** Dusra app saamne ho tab bhi sunna jaari (floating mic + service). */
    private void startLiveListening() {
        micMuted = false;
        conversationMode = true;
        Intent i = new Intent(this, SystemService.class);
        i.setAction(SystemService.ACTION_LIVE_LISTEN);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Exception ignored) { }
        showFloatingMic();
    }

    private void showFloatingMic() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            return; // permission Settings se milegi, zabardasti nahi
        }
        try {
            startService(new Intent(this, FloatingMicService.class)
                    .setAction(FloatingMicService.ACTION_SHOW));
        } catch (Exception ignored) { }
    }

    // ---------- 9. Improvement share ----------
    private void shareImprovements() {
        String text = v6Store.kamiTxtText();
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, "improvements.txt — Mexo ki Kami Note");
        share.putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(share, "improvements.txt bhejo"));
            reply("Kami wali file (improvements.txt) share karne ke liye "
                    + "khol di, Mexo.");
        } catch (Exception e) {
            reply("Share nahi khula, Mexo. File yahi hai:\n" + text);
        }
    }

    // ---------- 12. Schedule post ----------
    private boolean telegramBotReady() {
        return store.hasSecret("tg_bot")
                && !prefs().getString("tg_channel", "").trim().isEmpty();
    }

    private void schedulePost(String cmd) {
        String platform = V6Engine.schedulePlatform(cmd);
        long when = V6Engine.parseWhenMillis(cmd, System.currentTimeMillis());
        String caption = V6Engine.scheduleCaption(cmd);
        if (when < 0) {
            reply("Post ka time samajh nahi aaya, Sir. Bolo jaise: \"kal 7 baje "
                    + platform + " post schedule karo, caption ...\"");
            return;
        }
        if (caption == null || caption.isEmpty()) {
            EditText capInput = new EditText(this);
            capInput.setHint("Post ka caption likho");
            new AlertDialog.Builder(this)
                    .setTitle(platform + " post caption")
                    .setView(capInput)
                    .setPositiveButton("Schedule karo", (d, w) -> {
                        String cap = capInput.getText().toString().trim();
                        if (!cap.isEmpty()) saveSchedule(platform, when, cap);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            speak("Caption kya rakhu, Sir? Screen par likh do.");
            return;
        }
        saveSchedule(platform, when, caption);
    }

    private void saveSchedule(String platform, long when, String caption) {
        V6Engine.ScheduledPost sp = v6Store.addSchedule(when, platform, caption);
        armScheduleAlarm(sp);
        String whenText = new SimpleDateFormat("EEE d MMM, h:mm a",
                Locale.ENGLISH).format(new Date(when));
        reply("Schedule kar diya, Sir. " + platform + " post " + whenText
                + " par hoga, caption: \"" + caption + "\". "
                + V6Engine.postHowTo(platform, telegramBotReady()));
    }

    private void armScheduleAlarm(V6Engine.ScheduledPost sp) {
        try {
            Intent i = new Intent(this, ReminderReceiver.class);
            i.putExtra(ReminderReceiver.EXTRA_TEXT,
                    sp.platform + " post ka time ho gaya, Sir: \"" + sp.caption + "\"");
            i.putExtra("v6_schedule_id", sp.id);
            PendingIntent pending = PendingIntent.getBroadcast(this,
                    (int) (sp.id & 0x7fffffff), i,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am == null) return;
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, sp.whenMillis, pending);
                } else {
                    am.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, sp.whenMillis, pending);
                }
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, sp.whenMillis, pending);
            }
        } catch (Exception ignored) { }
    }

    private void scheduleAllPosts() {
        if (v6Store == null) return;
        long now = System.currentTimeMillis();
        for (V6Engine.ScheduledPost sp : v6Store.schedules()) {
            if (!sp.done && sp.whenMillis > now) armScheduleAlarm(sp);
        }
    }

    private void runScheduledPost(long id) {
        V6Engine.ScheduledPost sp = v6Store.byId(id);
        if (sp == null || sp.done) return;
        routeTag = "[OFFLINE]";
        if ("telegram".equals(sp.platform) && telegramBotReady()) {
            sendTelegramBotPost(sp);
            return;
        }
        v6Store.markDone(id);
        copyToClipboard("post caption", sp.caption);
        boolean opened = openAppByName(sp.platform);
        reply("Sir, " + sp.platform + " post ka time ho gaya. Caption copy "
                + "kar diya hai: \"" + sp.caption + "\". "
                + (opened ? "App khol diya hai — photo/video chunke caption "
                        + "paste karke Post dabao."
                        : "App kholo, caption paste karke Post dabao."));
    }

    private void sendTelegramBotPost(V6Engine.ScheduledPost sp) {
        String token = store.getSecret("tg_bot");
        String channel = prefs().getString("tg_channel", "").trim();
        new Thread(() -> {
            String result;
            try {
                String url = "https://api.telegram.org/bot" + token
                        + "/sendMessage";
                JSONObject body = new JSONObject();
                body.put("chat_id", channel);
                body.put("text", sp.caption);
                HttpURLConnection conn = (HttpURLConnection)
                        new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                result = code == 200
                        ? "Telegram channel par post bhej diya, Sir: \""
                                + sp.caption + "\""
                        : "Telegram post nahi gaya, Sir. Bot/channel check karo "
                                + "(code " + code + "). Caption: \"" + sp.caption + "\"";
            } catch (Exception e) {
                result = "Telegram post me gadbad, Sir: " + e.getMessage();
            }
            v6Store.markDone(sp.id);
            final String msg = result;
            runOnUiThread(() -> {
                routeTag = "[ONLINE]";
                reply(msg);
            });
        }).start();
    }

    // ---------- 4. Zip/video/pdf/docx/audio read ----------
    private void analyzeV6File(Uri uri, String name, V6Engine.FileKind kind,
                               String question) {
        setHudState(HudRingView.State.THINKING);
        setBriefing("File padh raha hoon: " + name + "…");
        new Thread(() -> {
            try {
                if (kind == V6Engine.FileKind.VIDEO
                        || kind == V6Engine.FileKind.AUDIO) {
                    analyzeMediaFile(uri, name, kind, question);
                    return;
                }
                String content;
                String head;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new Exception("file nahi khuli");
                    if (kind == V6Engine.FileKind.ZIP) {
                        V6Engine.ZipRead zip = V6Engine.readZip(in, 50000);
                        head = "Zip ke andar " + zip.entries.size() + " cheezein:\n"
                                + String.join("\n", zip.entries);
                        content = head + "\n" + zip.text;
                    } else if (kind == V6Engine.FileKind.DOCX) {
                        content = V6Engine.readDocxText(in, 50000);
                        head = "Document: " + name;
                    } else { // PDF: pehla page render karke vision
                        runOnUiThread(() -> analyzePdf(uri, name, question));
                        return;
                    }
                }
                if (content == null || content.trim().isEmpty()) {
                    runOnUiThread(() -> {
                        setHudState(HudRingView.State.IDLE);
                        reply("Is file se padhne layak text nahi mila, Sir.\n" + head);
                    });
                    return;
                }
                if (!store.hasApiKey()) {
                    String excerpt = content.length() > 1500
                            ? content.substring(0, 1500) + "…" : content;
                    runOnUiThread(() -> {
                        setHudState(HudRingView.State.IDLE);
                        setBriefing(content);
                        routeTag = "[OFFLINE]";
                        reply("File padh li, Sir (bina API). " + head
                                + "\nDetail BRIEFING panel me hai.");
                    });
                    return;
                }
                String prompt = (question == null || question.trim().isEmpty()
                        ? "Is file ko Hinglish me summarize karo: main points, "
                        + "important data, koi galti/dhyaan dene wali baat."
                        : question)
                        + "\n\nFile: " + name + "\n\n--- CONTENT ---\n" + content;
                GeminiClient.ask(this, store.getApiKey(), prompt,
                        memory.contextForPrompt(), new GeminiClient.Callback() {
                            @Override public void onResult(String text) {
                                runOnUiThread(() -> {
                                    setBriefing(head + "\n\n" + text.trim());
                                    setHudState(HudRingView.State.IDLE);
                                    routeTag = "[ONLINE]";
                                    reply("File samajh gaya, Sir. " + head
                                            + "\n" + firstSentences(text, 2));
                                });
                            }
                            @Override public void onError(String message) {
                                runOnUiThread(() -> {
                                    setHudState(HudRingView.State.IDLE);
                                    setBriefing(content);
                                    routeTag = "[OFFLINE]";
                                    reply("AI summary nahi aayi, Sir, lekin file "
                                            + "padh li hai. " + head
                                            + "\nDetail BRIEFING panel me hai.");
                                });
                            }
                        });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("File padh nahi paya, Sir: " + e.getMessage());
                });
            }
        }).start();
    }

    private void analyzeMediaFile(Uri uri, String name,
                                  V6Engine.FileKind kind, String question) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String dur = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            long millis = dur == null ? -1 : Long.parseLong(dur);
            String info = (kind == V6Engine.FileKind.VIDEO ? "Video" : "Audio")
                    + ": " + name + ", lambai "
                    + V6Engine.formatDuration(millis) + ".";
            Bitmap frame = null;
            if (kind == V6Engine.FileKind.VIDEO) {
                frame = retriever.getFrameAtTime(
                        Math.max(0, millis * 500),
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            }
            final Bitmap finalFrame = frame;
            runOnUiThread(() -> {
                setHudState(HudRingView.State.IDLE);
                if (finalFrame != null && store.hasApiKey()) {
                    reply(info + " Ek frame dekh ke batata hoon kya hai.");
                    askGeminiVision(finalFrame,
                            "Ye video ka ek frame hai (" + info + "). Hinglish me "
                            + "batao video me kya dikh raha hai. "
                            + (question == null ? "" : question));
                } else {
                    routeTag = "[OFFLINE]";
                    reply(info + (kind == V6Engine.FileKind.AUDIO
                            ? " Audio sunke likhne ke liye abhi API transcription "
                            + "nahi joda, Sir — improvement list me daal sakte ho."
                            : " Frame nahi mila ya Gemini key nahi hai, Sir."));
                }
            });
        } catch (Exception e) {
            runOnUiThread(() -> {
                setHudState(HudRingView.State.IDLE);
                reply("Media file padh nahi paya, Sir: " + e.getMessage());
            });
        } finally {
            try { retriever.release(); } catch (Exception ignored) { }
        }
    }

    private void analyzePdf(Uri uri, String name, String question) {
        new Thread(() -> {
            ParcelFileDescriptor fd = null;
            PdfRenderer renderer = null;
            try {
                fd = getContentResolver().openFileDescriptor(uri, "r");
                if (fd == null) throw new Exception("PDF nahi khula");
                renderer = new PdfRenderer(fd);
                int pages = renderer.getPageCount();
                PdfRenderer.Page page = renderer.openPage(0);
                Bitmap bitmap = Bitmap.createBitmap(
                        Math.max(1, page.getWidth() * 2),
                        Math.max(1, page.getHeight() * 2),
                        Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                page.close();
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("PDF: " + name + ", kul " + pages + " page, Sir. "
                            + "Pehla page dekh ke batata hoon.");
                    askGeminiVision(bitmap,
                            "Ye PDF ka pehla page hai (kul " + pages + " page). "
                            + "Hinglish me summarize karo, important baatein batao. "
                            + (question == null ? "" : question));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setHudState(HudRingView.State.IDLE);
                    reply("PDF padh nahi paya, Sir: " + e.getMessage());
                });
            } finally {
                try { if (renderer != null) renderer.close(); } catch (Exception ignored) { }
                try { if (fd != null) fd.close(); } catch (Exception ignored) { }
            }
        }).start();
    }

}

