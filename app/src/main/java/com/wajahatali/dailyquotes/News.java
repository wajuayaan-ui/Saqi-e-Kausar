package com.wajahatali.dailyquotes;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Announcements written by the developer on the dashboard: a dua request, condolences or news. */
final class News {
    private static final int JOB = 2;
    private static final int SOON = 3;
    private static final int NOTE = 100;
    private static final int MAX_BYTES = 256 * 1024;

    private News() {}

    /** Looks for announcements again and again while the phone is online. The server says how often. */
    static void schedule(Context c) {
        long every = Core.newsMinutes(Store.get(c).prefs.getInt("newsEvery", Core.NEWS_MINUTES)) * 60000L;
        JobScheduler js = c.getSystemService(JobScheduler.class);
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB && j.getIntervalMillis() == every) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, NewsJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(every).setPersisted(true).build());
    }

    /** One extra look as soon as there is internet, used when an alarm has woken the phone anyway. */
    static void soon(Context c) {
        c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(SOON, new ComponentName(c, NewsJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(10 * 60000L).build());
    }

    /** Returns true if the list or the city of the prayer times changed. Without internet the last list stays. */
    static synchronized boolean check(Context c) {
        Store s = Store.get(c);
        HttpURLConnection h = null;
        InputStream in = null;
        try {
            h = (HttpURLConnection) new URL(c.getString(R.string.server_url) + "/api/news").openConnection();
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            if (h.getResponseCode() != 200) return false;
            in = h.getInputStream();
            JSONObject o = new JSONObject(Store.read(in, MAX_BYTES));
            JSONArray fresh = Core.news(o.getJSONArray("news"), System.currentTimeMillis());
            JSONArray old = stored(s);
            boolean first = !s.prefs.contains("newsSeen");
            long seen = s.prefs.getLong("newsSeen", 0), top = seen;
            for (int i = 0; i < fresh.length(); i++) top = Math.max(top, fresh.getJSONObject(i).getLong("id"));
            s.prefs.edit().putString("newsList", fresh.toString()).putLong("newsSeen", top).putLong("newsAt", System.currentTimeMillis())
                    .putInt("newsEvery", Core.newsMinutes(o.optInt("every", Core.NEWS_MINUTES))).commit();
            s.prefs.edit().putString("link", o.optString("link")).apply();
            boolean moved = Place.fromNet(c, o.optJSONObject("here"));
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            for (int i = 0; i < old.length(); i++) {
                long id = old.getJSONObject(i).getLong("id");
                boolean there = false;
                for (int k = 0; k < fresh.length(); k++) there |= fresh.getJSONObject(k).getLong("id") == id;
                if (!there) nm.cancel(note(id)); // Taken back by the developer, or over.
            }
            // Someone who has just installed the app sees them inside the app, without a row of notifications.
            if (!first && s.on("news")) for (int i = fresh.length() - 1; i >= 0; i--) {
                if (fresh.getJSONObject(i).getLong("id") > seen) show(c, fresh.getJSONObject(i));
            }
            return moved || !fresh.toString().equals(old.toString());
        } catch (Exception e) {
            return false;
        } finally {
            Store.close(in);
            if (h != null) h.disconnect();
        }
    }

    private static JSONArray stored(Store s) {
        try {
            return new JSONArray(s.prefs.getString("newsList", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** What the first screen shows now: not over, and not closed by the user. */
    static JSONArray current(Context c) {
        Store s = Store.get(c);
        JSONArray out = new JSONArray(), all = Core.news(stored(s), System.currentTimeMillis());
        java.util.Set<String> closed = s.prefs.getStringSet("newsClosed", new java.util.HashSet<String>());
        for (int i = 0; i < all.length(); i++) if (!closed.contains(String.valueOf(all.optJSONObject(i).optLong("id")))) out.put(all.optJSONObject(i));
        return out;
    }

    static void close(Context c, long id) {
        Store s = Store.get(c);
        java.util.Set<String> closed = new java.util.HashSet<String>(s.prefs.getStringSet("newsClosed", new java.util.HashSet<String>()));
        closed.add(String.valueOf(id));
        s.prefs.edit().putStringSet("newsClosed", closed).commit();
        c.getSystemService(NotificationManager.class).cancel(note(id));
    }

    private static int note(long id) {
        return NOTE + (int) (id % 100000);
    }

    private static void show(Context c, JSONObject n) {
        if (!Reminders.canNotify(c)) return;
        Reminders.createChannel(c);
        String text = n.optString("text");
        PendingIntent open = PendingIntent.getActivity(c, note(n.optLong("id")), Reminders.openApp(c), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Reminders.post(c, note(n.optLong("id")), Reminders.basic(c, Reminders.NEWS_CHANNEL, n.optString("title"), text, text, open));
    }
}
