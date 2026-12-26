package com.wajahatali.dailyquotes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.TimeZone;

import org.json.JSONObject;

/** Schedules and shows the 7 AM and 9 PM notifications. */
final class Reminders {
    static final String CHANNEL = "daily_quotes";
    static final String ACTION_FIRE = "com.wajahatali.dailyquotes.FIRE";
    static final String FRIDAY_CHANNEL = "friday";
    static final String ACTION_FRIDAY = "com.wajahatali.dailyquotes.FRIDAY";
    static final String EVENT_CHANNEL = "events";
    static final String NEWS_CHANNEL = "news";
    static final String ACTION_EVENT = "com.wajahatali.dailyquotes.EVENT";
    static final String EXTRA_EVENT = "event";
    /** Stands for the Friday card where a slot number is expected. */
    static final long FRIDAY_SLOT = Long.MAX_VALUE;
    static final String ACTION_TEST = "com.wajahatali.dailyquotes.TEST";
    static final long TEST_DELAY_MS = 60 * 1000;
    static final String EXTRA_SLOT = "slot";

    private Reminders() {}

    /** The phone's current time zone, so 7 AM is always 7 AM where the user is. */
    static ZoneId zone() {
        try {
            return ZoneId.systemDefault();
        } catch (RuntimeException e) {
            return ZoneOffset.ofTotalSeconds(TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000);
        }
    }

    static void createChannel(Context c) {
        NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(c.getString(R.string.channel_info));
        NotificationChannel friday = new NotificationChannel(FRIDAY_CHANNEL, c.getString(R.string.friday_name),
                NotificationManager.IMPORTANCE_HIGH);
        friday.setDescription(c.getString(R.string.friday_info));
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(ch);
        nm.createNotificationChannel(friday);
        NotificationChannel events = new NotificationChannel(EVENT_CHANNEL, c.getString(R.string.events_name), NotificationManager.IMPORTANCE_HIGH);
        events.setDescription(c.getString(R.string.events_info));
        nm.createNotificationChannel(events);
        NotificationChannel news = new NotificationChannel(NEWS_CHANNEL, c.getString(R.string.news_name), NotificationManager.IMPORTANCE_HIGH);
        news.setDescription(c.getString(R.string.news_info));
        nm.createNotificationChannel(news);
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

    /** Notifications of the app are on, whatever was chosen for the daily quotes. */
    static boolean canNotify(Context c) {
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    /** Safe to call any number of times: there is only ever one pending alarm. */
    static void schedule(Context c) {
        long at = nextTime(c);
        if (at < 0) c.getSystemService(AlarmManager.class).cancel(alarm(c, 1, ACTION_FIRE));
        else set(c, at, alarm(c, 1, ACTION_FIRE));

        Store s = Store.get(c);
        if (s.on("friday")) set(c, Core.nextFriday(System.currentTimeMillis(), zone(), s.fridayTime()), alarm(c, 5, ACTION_FRIDAY));
        else c.getSystemService(AlarmManager.class).cancel(alarm(c, 5, ACTION_FRIDAY));

        long event = s.on("events") ? Core.nextEvent(System.currentTimeMillis(), zone(), s.eventTime(), s.events(), s.moons(), s.adjust()) : -1;
        if (event > 0) set(c, event, alarm(c, 6, ACTION_EVENT));
        else c.getSystemService(AlarmManager.class).cancel(alarm(c, 6, ACTION_EVENT));
    }

    static long currentSlot(Context c) {
        return Core.currentSlot(System.currentTimeMillis(), zone(), Store.get(c).times());
    }

    /** When the next quote comes, or -1 if both are off. */
    static long nextTime(Context c) {
        Store s = Store.get(c);
        ZoneId zone = zone();
        long key = Core.nextSlot(System.currentTimeMillis(), zone, s.times(), s.enabled());
        return key < 0 ? -1 : Core.slotTime(key, zone, s.times());
    }

    /** A real alarm one minute from now, using the same path as the daily quotes. */
    static long testSoon(Context c) {
        long at = System.currentTimeMillis() + TEST_DELAY_MS;
        set(c, at, alarm(c, 2, ACTION_TEST));
        return at;
    }

    static void showTest(Context c) {
        show(c, Core.slotKey(LocalDate.now(zone()), Core.MORNING), true);
    }

    /** After a change of time or an on/off switch: never send a quote for a moment that already passed. */
    static void settingsChanged(Context c) {
        Store s = Store.get(c);
        long due = Core.dueSlot(System.currentTimeMillis(), zone(), s.times(), s.enabled());
        s.prefs.edit().putLong("delivered", due)
                .putLong("deliveredFriday", Core.dueFriday(System.currentTimeMillis(), zone(), s.fridayTime()))
                .putLong("deliveredEvents", Core.dueDay(System.currentTimeMillis(), zone(), s.eventTime())).commit();
        schedule(c);
    }

    private static PendingIntent alarm(Context c, int code, String action) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, AlarmReceiver.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void set(Context c, long at, PendingIntent pi) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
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
        ZoneId zone = zone();
        long key = Core.dueSlot(now, zone, s.times(), s.enabled());
        if (key < 0 || s.prefs.getLong("delivered", -1) == key) return;
        // Do not send an old quote right after the first install.
        if (Core.slotTime(key, zone, s.times()) < s.prefs.getLong("installed", now)) return;
        if (!allowed(c)) return;
        s.prefs.edit().putLong("delivered", key).commit();
        show(c, key, false);
    }

    /** Shows the Friday reminder if it is time and it was not shown yet. */
    static void deliverFriday(Context c) {
        Store s = Store.get(c);
        long now = System.currentTimeMillis();
        long day = Core.dueFriday(now, zone(), s.fridayTime());
        if (day < 0 || !s.on("friday") || s.prefs.getLong("deliveredFriday", -1) == day) return;
        if (now - s.prefs.getLong("installed", now) < 60 * 1000 || !allowed(c)) return;
        s.prefs.edit().putLong("deliveredFriday", day).commit();
        show(c, FRIDAY_SLOT, false);
    }

    static void show(Context c, long key, boolean test) {
        createChannel(c);
        boolean friday = key == FRIDAY_SLOT;
        JSONObject q = friday ? Store.friday() : Store.get(c).forSlot(key);
        String src = q.optString("src");
        Intent open = openApp(c).putExtra(EXTRA_SLOT, key);
        int code = test ? 3 : friday ? 12 : 10 + Core.slotOf(key);
        PendingIntent pi = PendingIntent.getActivity(c, code, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        post(c, code, basic(c, friday ? FRIDAY_CHANNEL : CHANNEL, Store.name(q), q.optString("ur"),
                friday ? q.optString("ar") + "\n" + q.optString("ur") : q.optString("ur") + "\n" + src, pi));
    }

    static Intent openApp(Context c) {
        return new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    static Notification basic(Context c, String channel, String title, String text, String big, PendingIntent open) {
        return new Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF9A6E1F)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(big))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setContentIntent(open)
                .build();
    }

    static void post(Context c, int id, Notification n) {
        try {
            c.getSystemService(NotificationManager.class).notify(id, n);
        } catch (SecurityException ignored) { }
    }

    /** One notification for each event of today, once. */
    static void deliverEvents(Context c) {
        Store s = Store.get(c);
        long now = System.currentTimeMillis();
        long day = Core.dueDay(now, zone(), s.eventTime());
        if (day < 0 || !s.on("events") || s.prefs.getLong("deliveredEvents", -1) == day) return;
        if (now - s.prefs.getLong("installed", now) < 60 * 1000 || !canNotify(c)) return;
        s.prefs.edit().putLong("deliveredEvents", day).commit();
        createChannel(c);
        int code = 20;
        for (JSONObject e : Core.eventsOn(s.events(), s.moons(), s.adjust(), day)) {
            PendingIntent pi = PendingIntent.getActivity(c, code, openApp(c).putExtra(EXTRA_EVENT, e.optString("id")),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            post(c, code++, basic(c, EVENT_CHANNEL, e.optString("name"), e.optString("w"), e.optString("w") + "\n\n" + e.optString("ur"), pi));
        }
    }
}
