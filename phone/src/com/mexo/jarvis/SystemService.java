package com.mexo.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;

import java.util.ArrayList;
import java.util.Locale;

/**
 * SYSTEM ON mode (v8.9).
 * Foreground service: screen off par bhi "Hey Zeno" / "Hey Jarvis"
 * sunta rehta hai, wahi character jawab deta hai aur command karta hai.
 * Call aaye to naam bolke batata hai. Voice se "system band karo" ya
 * notification ke OFF button se band.
 * SACH: Vivo battery Unrestricted + Auto-start ON chahiye, warna phone
 * app ko maar dega. Force-stop ke baad nahi chalega, aur phone poora
 * band (power off) ho to koi app nahi chal sakta. Battery thodi zyada
 * lagegi — galti par dheere retry karke battery bachata hai.
 */
public class SystemService extends Service {

    public static final String ACTION_START = "com.mexo.jarvis.SYSTEM_ON";
    public static final String ACTION_STOP = "com.mexo.jarvis.SYSTEM_OFF";
    public static final String ACTION_LIVE_LISTEN = "com.mexo.jarvis.LIVE_LISTEN";
    public static final String ACTION_LIVE_MUTE = "com.mexo.jarvis.LIVE_MUTE";
    private static final String CHANNEL = "ultron_system";
    private static final int NOTIF_ID = 6001;

    public static volatile boolean running = false;
    /** v8.10: app screen saamne ho to wake mic band — dono recognizer
     *  ek saath mic pakadte the, isliye awaaz pakdi nahi jaati thi. */
    public static volatile boolean uiActive = false;
    private static SystemService instance = null;

    /** App saamne aaya / mic dabaa: wake sunna turant band karo. */
    public static void pauseWakeListening() {
        SystemService svc = instance;
        if (svc != null) {
            svc.handler.post(() -> {
                svc.handler.removeCallbacks(svc.wakeRunnable);
                svc.stopRecognizer();
            });
        }
    }

    /** App peeche gaya: SYSTEM ON ho to wake sunna wapas shuru. */
    public static void resumeWakeListening(android.content.Context ctx) {
        SystemService svc = instance;
        if (svc != null && running && !uiActive) {
            svc.handler.postDelayed(svc.wakeRunnable, 700);
        }
    }
    /** Ringing call ka number/naam, MainActivity answer command ke liye. */
    public static volatile String ringingName = null;
    public static volatile boolean ringing = false;

    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TelephonyManager telephony;
    private Object telephonyCallback;
    private PhoneStateListener legacyListener;
    private boolean listening = false;
    private long lastWakeAt = 0;
    private int errorStreak = 0;
    /** Live mode: dusra app saamne ho tab bhi bina wake command suno. */
    public static volatile boolean liveMode = false;
    private boolean partialWakeStopped = false;
    private final Runnable wakeRunnable = this::startWakeListening;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            liveMode = false;
            stopSystem();
            return START_NOT_STICKY;
        }
        if (ACTION_LIVE_MUTE.equals(action)) {
            // Floating mic mute: live sunna band, wake wala SYSTEM ON
            // pehle jaisa rahe to wapas wake mode.
            liveMode = false;
            FloatingMicService.listeningNow = false;
            if (!getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                    .getBoolean("system_on", false)) {
                stopSystem();
                return START_NOT_STICKY;
            }
            return START_STICKY;
        }
        if (ACTION_LIVE_LISTEN.equals(action)) liveMode = true;
        running = true;
        instance = this;
        getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .edit().putBoolean("system_on", true).apply();
        ensureChannel();
        Notification notification = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, notification);
            }
        } catch (Exception e) {
            try { startForeground(NOTIF_ID, notification); }
            catch (Exception ignored) { }
        }
        initTts();
        registerCallListener();
        if (!uiActive) handler.postDelayed(wakeRunnable, 600);
        return START_STICKY;
    }

    private void stopSystem() {
        running = false;
        if (instance == this) instance = null;
        ringing = false;
        getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .edit().putBoolean("system_on", false).apply();
        handler.removeCallbacksAndMessages(null);
        stopRecognizer();
        unregisterCallListener();
        if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Exception ignored) { } }
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (instance == this) instance = null;
        handler.removeCallbacksAndMessages(null);
        stopRecognizer();
        unregisterCallListener();
        if (tts != null) { try { tts.shutdown(); } catch (Exception ignored) { } }
        super.onDestroy();
    }

    // ---------------- Notification ----------------
    private void ensureChannel() {
        NotificationManager nm =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    "JARVIS + Zeno System", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("System ON: Hey Zeno / Hey Jarvis sun raha hai");
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, SystemService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("JARVIS + Zeno System ON")
                .setContentText("\"Hey Zeno\" ya \"Hey Jarvis\" bolo — "
                        + "screen off par bhi sun raha hu.")
                .setContentIntent(content)
                .addAction(new Notification.Action.Builder(null, "SYSTEM OFF",
                        stopPending).build())
                .setOngoing(true)
                .build();
    }

    // ---------------- TTS ----------------
    private void initTts() {
        if (tts != null) return;
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) {
                try { tts.setLanguage(new Locale("hi", "IN")); }
                catch (Exception ignored) { }
                float pitch = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                        .getFloat("voice_pitch", 0.60f);
                tts.setPitch(Math.max(0.3f, Math.min(1.6f, pitch)));
                tts.setSpeechRate(0.92f);
            }
        });
    }

    private void speak(String text) {
        speakAs(text, null);
    }

    /** Wake wale character ki awaaz me bolo (Zeno naram, Jarvis gehra). */
    private void speakAs(String text, String who) {
        if (tts != null && ttsReady) {
            try {
                if ("zeno".equals(who)) {
                    tts.setPitch(1.15f);
                    tts.setSpeechRate(0.95f);
                } else if ("jarvis".equals(who)) {
                    tts.setPitch(0.60f);
                    tts.setSpeechRate(0.92f);
                }
            } catch (Exception ignored) { }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-sys");
        }
    }

    // ---------------- Wake word listening loop ----------------
    private void stopRecognizer() {
        listening = false;
        if (recognizer != null) {
            try { recognizer.stopListening(); } catch (Exception ignored) { }
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
    }

    private void startWakeListening() {
        if (!running || listening || uiActive) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            handler.postDelayed(wakeRunnable, 8000);
            return;
        }
        try {
            stopRecognizer();
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle p) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onError(int error) {
                    listening = false;
                    // Battery bachao: baar-baar galti ho to dheere retry.
                    errorStreak = Math.min(errorStreak + 1, 6);
                    long delay = 700L + errorStreak * 700L;
                    if (running) handler.postDelayed(wakeRunnable, delay);
                }
                @Override public void onResults(Bundle results) {
                    listening = false;
                    ArrayList<String> list = results.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    String heard = (list != null && !list.isEmpty())
                            ? list.get(0) : "";
                    errorStreak = 0;
                    handleHeard(heard);
                    if (running) handler.postDelayed(wakeRunnable, 500);
                }
                @Override public void onPartialResults(Bundle p) {
                    ArrayList<String> list = p.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty() && !partialWakeStopped) {
                        String heard = list.get(0);
                        // Wake + command partial me saaf dikhe to final ka
                        // intezaar kiye bina ruk kar turant jawab do (fast).
                        if (V89Engine.isWake(heard)
                                && !V89Engine.commandAfterWake(heard).isEmpty()
                                && heard.trim().split("\\s+").length >= 4) {
                            partialWakeStopped = true;
                            try { recognizer.stopListening(); }
                            catch (Exception ignored) { }
                        }
                    }
                }
                @Override public void onEvent(int t, Bundle p) { }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            String lang = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                    .getString("mic_lang", "hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            intent.putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    900);
            listening = true;
            partialWakeStopped = false;
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            if (running) handler.postDelayed(wakeRunnable, 3000);
        }
    }

    private void handleHeard(String heard) {
        if (heard == null || heard.trim().isEmpty()) return;
        if (liveMode && handleLiveHeard(heard)) return;
        if (V6Engine.isSystemOff(heard)) {
            speak("System band kar raha hoon, Sir.");
            handler.postDelayed(this::stopSystem, 1200);
            return;
        }
        // Ringing call par haan/kaato seedha MainActivity ko bhejo.
        if (ringing && (V6Engine.isAnswerCall(heard)
                || V6Engine.isRejectCall(heard))) {
            openMain(heard);
            return;
        }
        String who = V89Engine.wakeCharacter(heard);
        if (who == null) return;
        long now = System.currentTimeMillis();
        if (now - lastWakeAt < 2500) return;
        lastWakeAt = now;
        String command = V89Engine.commandAfterWake(heard);
        // Character yaad rakho taaki app khulte hi wahi saamne aaye.
        getSharedPreferences("jarvis_prefs", MODE_PRIVATE).edit()
                .putString("character", "zeno".equals(who) ? "female" : "male")
                .apply();
        speakAs(command.isEmpty()
                ? ("zeno".equals(who) ? "Boliye Mexo, main sun rahi hu."
                        : "Boliye, Sir.")
                : ("zeno".equals(who) ? "Ji Mexo." : "Ji Sir."), who);
        openMain(command.isEmpty() ? "__wake__:" + who : command, who);
    }

    /**
     * Live mode command: browser/app saamne rahe, kaam wahi ho,
     * app badle bina sunna jaari rahe. True = yahi sambhal liya.
     */
    private boolean handleLiveHeard(String heard) {
        String low = heard.toLowerCase(java.util.Locale.ROOT);
        if (low.contains("mic band") || low.contains("mute karo")
                || low.trim().equals("mute")) {
            liveMode = false;
            FloatingMicService.listeningNow = false;
            speak("Mic mute kar diya, Mexo.");
            return true;
        }
        String note = V89Engine.kamiNote(heard);
        if (note != null) {
            boolean ok = new V6Store(this).addImprovement(note);
            speak(ok ? "Kami note kar li, Mexo. improvements.txt me likh di."
                    : "Kami note save nahi hui, Mexo.");
            return true;
        }
        LiveScreen.Result live = LiveScreen.parse(heard);
        if (live.action == LiveScreen.Action.BROWSER_SEARCH) {
            String q = live.arg.isEmpty() ? "cricket score" : live.arg;
            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.google.com/search?q=" + Uri.encode(q)));
            browser.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(browser);
                speak("Browser me " + q + " search kar diya, Mexo. "
                        + "Dekho screen par. Aage bolo, main sun raha hu.");
            } catch (Exception e) {
                speak("Browser nahi khula, Mexo.");
            }
            return true;
        }
        if (live.action != LiveScreen.Action.NONE) {
            UltronAccessibilityService acc = UltronAccessibilityService.instance;
            if (acc == null) {
                speak("Live screen kaam ke liye Accessibility ON karni "
                        + "hogi, Mexo. Settings me jaakar ON karo.");
                return true;
            }
            speak(acc.liveAction(live.action, live.arg));
            return true;
        }
        if (V89Engine.isWake(heard)) return false; // wake wala rasta
        // Baaki command app me jayega, phir bhi sunna jaari rahega.
        openMain(heard);
        return true;
    }

    private void openMain(String command) {
        openMain(command, null);
    }

    private void openMain(String command, String who) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("v6_voice_command", command);
        if (who != null) open.putExtra("v6_wake_character", who);
        try { startActivity(open); } catch (Exception ignored) { }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Recents se hataya jaye to SYSTEM ON dobara uthne ki koshish kare.
        // Force-stop par Android ye bhi nahi chalne deta — ye limit hai.
        boolean on = getSharedPreferences("jarvis_prefs", MODE_PRIVATE)
                .getBoolean("system_on", false);
        if (on) {
            try {
                Intent restart = new Intent(this, SystemService.class);
                restart.setAction(ACTION_START);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(restart);
                else startService(restart);
            } catch (Exception ignored) { }
        }
        super.onTaskRemoved(rootIntent);
    }

    // ---------------- Call announce ----------------
    private void registerCallListener() {
        try {
            telephony = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            if (telephony == null) return;
            if (Build.VERSION.SDK_INT >= 31) {
                TelephonyCallback cb = new CallCallback();
                telephonyCallback = cb;
                telephony.registerTelephonyCallback(
                        getMainExecutor(), cb);
            } else {
                legacyListener = new PhoneStateListener() {
                    @Override
                    public void onCallStateChanged(int state, String number) {
                        onCallState(state, number);
                    }
                };
                telephony.listen(legacyListener,
                        PhoneStateListener.LISTEN_CALL_STATE);
            }
        } catch (SecurityException ignored) {
            // READ_PHONE_STATE permission nahi — call announce nahi hoga,
            // MainActivity Settings me saaf batata hai.
        } catch (Exception ignored) { }
    }

    private class CallCallback extends TelephonyCallback
            implements TelephonyCallback.CallStateListener {
        @Override
        public void onCallStateChanged(int state) {
            onCallState(state, null);
        }
    }

    private void unregisterCallListener() {
        try {
            if (telephony != null && Build.VERSION.SDK_INT >= 31
                    && telephonyCallback instanceof TelephonyCallback) {
                telephony.unregisterTelephonyCallback(
                        (TelephonyCallback) telephonyCallback);
            }
            if (telephony != null && legacyListener != null) {
                telephony.listen(legacyListener, PhoneStateListener.LISTEN_NONE);
            }
        } catch (Exception ignored) { }
    }

    private void onCallState(int state, String number) {
        if (state == TelephonyManager.CALL_STATE_RINGING) {
            ringing = true;
            String name = number == null ? null : contactName(number);
            ringingName = name != null ? name
                    : (number != null && !number.isEmpty() ? number : "Unknown number");
            speak("Mexo Sir, " + ringingName
                    + " ka call aa raha hai. Utha lu, ya kaat du?");
            openMain("__ringing__:" + ringingName);
        } else if (state == TelephonyManager.CALL_STATE_IDLE) {
            ringing = false;
            ringingName = null;
        } else if (state == TelephonyManager.CALL_STATE_OFFHOOK) {
            ringing = false;
        }
    }

    private String contactName(String number) {
        Cursor cursor = null;
        try {
            Uri uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(number));
            cursor = getContentResolver().query(uri,
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }
}
