package com.mexo.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.AlarmManager;
import android.os.Build;

/** Fires at reminder time (AlarmManager) and shows a notification.
 *  Tapping the notification opens JARVIS. */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String EXTRA_TEXT = "reminder_text";
    public static final String EXTRA_ROUTINE_ID = "routine_id";
    public static final String EXTRA_ROUTINE_ACTION = "routine_action";
    public static final String CHANNEL_ID = "jarvis_reminders";

    public static void ensureChannel(Context ctx) {
        NotificationManager nm =
                (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "JARVIS Reminders", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Reminders set by voice command");
            channel.enableVibration(true);
            nm.createNotificationChannel(channel);
        }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String text = intent != null ? intent.getStringExtra(EXTRA_TEXT) : null;
        if (text == null || text.trim().isEmpty()) text = "Reminder";
        ensureChannel(ctx);

        long routineId = intent != null
                ? intent.getLongExtra(EXTRA_ROUTINE_ID, -1) : -1;
        String routineAction = intent != null
                ? intent.getStringExtra(EXTRA_ROUTINE_ACTION) : null;
        if (routineId >= 0) rescheduleRoutine(ctx, routineId);

        Intent open = new Intent(ctx, MainActivity.class);
        if (routineAction != null) {
            open.putExtra(EXTRA_ROUTINE_ACTION, routineAction);
        }
        long scheduleId = intent != null
                ? intent.getLongExtra("v6_schedule_id", -1) : -1;
        if (scheduleId >= 0) open.putExtra("v6_schedule_id", scheduleId);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(routineId >= 0 ? "ULTRON Routine" : "ULTRON Reminder")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE)
                .build();

        NotificationManager nm =
                (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), notification);
        }
    }

    private void rescheduleRoutine(Context ctx, long routineId) {
        try {
            CommandCenterStore store = new CommandCenterStore(ctx);
            CommandCenterStore.Routine routine = store.routineById(routineId);
            if (routine == null || !routine.enabled) return;
            Intent next = new Intent(ctx, ReminderReceiver.class);
            next.putExtra(EXTRA_TEXT, routine.title);
            next.putExtra(EXTRA_ROUTINE_ID, routine.id);
            next.putExtra(EXTRA_ROUTINE_ACTION, routine.action);
            PendingIntent pending = PendingIntent.getBroadcast(ctx,
                    (int) (routine.id & 0x7fffffff), next,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long trigger = routine.nextTrigger();
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, trigger, pending);
                } else {
                    am.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, trigger, pending);
                }
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, trigger, pending);
            }
        } catch (Exception ignored) { }
    }
}
