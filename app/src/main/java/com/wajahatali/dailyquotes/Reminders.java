package com.wajahatali.dailyquotes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.ZoneId;

import org.json.JSONObject;

/** Schedules and shows the 7 AM and 9 PM notifications. */
final class Reminders {
    static final String CHANNEL = "daily_quotes";
    static final String ACTION_FIRE = "com.wajahatali.dailyquotes.FIRE";
    static final String EXTRA_SLOT = "slot";

    private Reminders() {}

    static void createChannel(Context c) {
        NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(c.getString(R.string.channel_info));
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    static boolean canBeExact(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static boolean allowed(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) return false;
        NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
        return ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    /** Safe to call any number of times: there is only ever one pending alarm. */
    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1,
                new Intent(c, AlarmReceiver.class).setAction(ACTION_FIRE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        ZoneId zone = ZoneId.systemDefault();
        long key = Core.nextSlot(System.currentTimeMillis(), zone, Store.get(c).enabled());
        if (key < 0) {
            am.cancel(pi);
            return;
        }
        long at = Core.slotTime(key, zone);
        if (canBeExact(c)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                return;
            } catch (SecurityException ignored) {
                // Permission was removed a moment ago: use the normal alarm below.
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    /** Shows the current slot's quote if it was not shown yet. */
    static void deliverDue(Context c) {
        Store s = Store.get(c);
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        long key = Core.dueSlot(now, zone, s.enabled());
        if (key < 0 || s.prefs.getLong("delivered", -1) == key) return;
        // Do not send an old quote right after the first install.
        if (Core.slotTime(key, zone) < s.prefs.getLong("installed", now)) return;
        if (!allowed(c)) return;
        s.prefs.edit().putLong("delivered", key).commit();
        show(c, key, false);
    }

    static void show(Context c, long key, boolean test) {
        createChannel(c);
        JSONObject q = Store.get(c).forSlot(key);
        String src = q.optString("src");
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_SLOT, key);
        int code = test ? 3 : 10 + Core.slotOf(key);
        PendingIntent pi = PendingIntent.getActivity(c, code, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF0D4F4A)
                .setContentTitle(Store.name(q))
                .setContentText(q.optString("ur"))
                .setStyle(new Notification.BigTextStyle().bigText(q.optString("ur") + "\n" + src))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(code, n);
        } catch (SecurityException ignored) { }
    }
}
