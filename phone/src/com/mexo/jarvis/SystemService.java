package com.mexo.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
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
 * v6.0 SYSTEM ON mode.
 * Foreground service: "Hey Ultron" wake word sunta rehta hai, call aaye
 * to naam bolke batata hai. Voice se "system band karo" ya notification
 * ke OFF button se band. Battery zyada lagegi — UI me saaf bataya gaya hai.
 * Vivo jaise phone background app maar sakte hain; battery Unrestricted
 * + Auto-start ON rakhna hoga (Settings me button diya hai).
 */
public class SystemService extends Service {

    public static final String ACTION_START = "com.mexo.jarvis.SYSTEM_ON";
    public static final String ACTION_STOP = "com.mexo.jarvis.SYSTEM_OFF";
    private static final String CHANNEL = "ultron_system";
    private static final int NOTIF_ID = 6001;

    public static volatile boolean running = false;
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

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSystem();
            return START_NOT_STICKY;
        }
        running = true;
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
        handler.postDelayed(this::startWakeListening, 600);
        return START_STICKY;
    }

    private void stopSystem() {
        running = false;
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
                    "ULTRON System", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("System ON: Hey Ultron wake word sun raha hai");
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
                .setContentTitle("ULTRON System ON")
                .setContentText("\"Hey Ultron\" bolo, main sun raha hoon, Sir.")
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
        if (tts != null && ttsReady) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron-sys");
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
        if (!running || listening) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            handler.postDelayed(this::startWakeListening, 8000);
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
                    if (running) handler.postDelayed(
                            SystemService.this::startWakeListening, 700);
                }
                @Override public void onResults(Bundle results) {
                    listening = false;
                    ArrayList<String> list = results.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    String heard = (list != null && !list.isEmpty())
                            ? list.get(0) : "";
                    handleHeard(heard);
                    if (running) handler.postDelayed(
                            SystemService.this::startWakeListening, 500);
                }
                @Override public void onPartialResults(Bundle p) {
                    ArrayList<String> list = p.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        String heard = list.get(0);
                        if (V6Engine.isWakePhrase(heard)
                                && V6Engine.commandAfterWake(heard).isEmpty()) {
                            // Sirf wake mila, command ka intezaar final result me.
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
                    1200);
            listening = true;
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            if (running) handler.postDelayed(this::startWakeListening, 3000);
        }
    }

    private void handleHeard(String heard) {
        if (heard == null || heard.trim().isEmpty()) return;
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
        if (!V6Engine.isWakePhrase(heard)) return;
        long now = System.currentTimeMillis();
        if (now - lastWakeAt < 2500) return;
        lastWakeAt = now;
        String command = V6Engine.commandAfterWake(heard);
        speak(command.isEmpty() ? "Boliye, Sir." : "Ji Sir.");
        openMain(command.isEmpty() ? "__wake__" : command);
    }

    private void openMain(String command) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("v6_voice_command", command);
        try { startActivity(open); } catch (Exception ignored) { }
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
