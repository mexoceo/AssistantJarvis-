package com.mexo.jarvis;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * v8.9: phone restart ke baad SYSTEM ON wapas uth jaye (agar pehle ON tha),
 * taaki "Hey Zeno / Hey Jarvis" screen off par bhi sune.
 * SACH: app force-stop ho to Android boot par bhi nahi uthata, aur phone
 * poora band ho to kuch nahi chal sakta.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(
                intent.getAction())) {
            return;
        }
        boolean on = context.getSharedPreferences("jarvis_prefs",
                Context.MODE_PRIVATE).getBoolean("system_on", false);
        if (!on) return;
        try {
            Intent service = new Intent(context, SystemService.class);
            service.setAction(SystemService.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (Exception ignored) {
            // Kuch phone boot par FGS rok dete hain; app kholte hi
            // SYSTEM ON button se dobara chalu ho jayega.
        }
    }
}
