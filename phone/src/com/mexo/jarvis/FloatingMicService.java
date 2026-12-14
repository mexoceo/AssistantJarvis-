package com.mexo.jarvis;

import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.Toast;

/**
 * v8.9 floating mic: dusra app/browser saamne ho tab bhi screen ke
 * kone me chhota mic button dikhta hai, taaki Mexo wahi se command
 * de sake, app badle bina. Touch = sunna shuru / mute. Lamba dabao =
 * app kholo. Overlay permission ek baar deni hogi.
 */
public class FloatingMicService extends Service {

    public static final String ACTION_SHOW = "com.mexo.jarvis.FLOAT_SHOW";
    public static final String ACTION_HIDE = "com.mexo.jarvis.FLOAT_HIDE";
    public static volatile boolean showing = false;
    public static volatile boolean listeningNow = false;

    private WindowManager wm;
    private Button bubble;
    private WindowManager.LayoutParams params;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_SHOW : intent.getAction();
        if (ACTION_HIDE.equals(action)) {
            hideBubble();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this,
                    "Floating mic ke liye overlay permission do, Mexo.",
                    Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        showBubble();
        return START_STICKY;
    }

    private void showBubble() {
        if (bubble != null) return;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = new Button(this);
        refreshLabel();
        bubble.setTextSize(20);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#06222E"));
        bg.setStroke(3, Color.parseColor("#40E0FF"));
        bubble.setBackground(bg);
        int size = (int) (58 * getResources().getDisplayMetrics().density);
        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 18;
        params.y = 320;
        // Ghaseet kar jagah badlo, chhota touch = mute/unmute.
        final float[] down = new float[2];
        final int[] start = new int[2];
        final boolean[] moved = new boolean[1];
        bubble.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    start[0] = params.x;
                    start[1] = params.y;
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dx = (int) (e.getRawX() - down[0]);
                    int dy = (int) (e.getRawY() - down[1]);
                    if (Math.abs(dx) > 14 || Math.abs(dy) > 14) moved[0] = true;
                    params.x = Math.max(0, start[0] - dx);
                    params.y = Math.max(0, start[1] + dy);
                    try { wm.updateViewLayout(bubble, params); }
                    catch (Exception ignored) { }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) toggleListen();
                    return true;
                default:
                    return false;
            }
        });
        bubble.setOnLongClickListener(v -> {
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            try { startActivity(open); } catch (Exception ignored) { }
            return true;
        });
        try {
            wm.addView(bubble, params);
            showing = true;
        } catch (Exception e) {
            showing = false;
        }
    }

    private void refreshLabel() {
        if (bubble != null) bubble.setText(listeningNow ? "🎤" : "🔇");
    }

    /** Touch = sunna shuru / mute. Sunna SystemService karta hai. */
    private void toggleListen() {
        listeningNow = !listeningNow;
        refreshLabel();
        Intent i = new Intent(this, SystemService.class);
        i.setAction(listeningNow
                ? SystemService.ACTION_LIVE_LISTEN
                : SystemService.ACTION_LIVE_MUTE);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Exception ignored) { }
        Toast.makeText(this, listeningNow
                ? "Sun raha hu, Mexo. Bolo — browser/app me hi kaam hoga."
                : "Mic mute kar diya.", Toast.LENGTH_SHORT).show();
    }

    private void hideBubble() {
        showing = false;
        listeningNow = false;
        if (bubble != null && wm != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) { }
        }
        bubble = null;
    }

    @Override
    public void onDestroy() {
        hideBubble();
        super.onDestroy();
    }
}
