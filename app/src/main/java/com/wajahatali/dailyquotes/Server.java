package com.wajahatali.dailyquotes;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;

/** Our own server: feedback and suggested quotes written in the app, and an anonymous count of phones. It never sees a name, the settings or saved quotes. */
final class Server {
    private static final long COUNT_EVERY = 20L * 60 * 60 * 1000;

    private Server() {}

    /** At most once a day: a random number made on this phone and the app version. */
    static synchronized void count(Context c) {
        Store s = Store.get(c);
        // Someone who switched the count off in 1.7.0 stays uncounted.
        if (!s.on("count")) return;
        long age = System.currentTimeMillis() - s.prefs.getLong("counted", 0);
        if (age >= 0 && age < COUNT_EVERY) return;
        String id = s.prefs.getString("install", null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            s.prefs.edit().putString("install", id).commit();
        }
        try {
            if (post(c, "/api/install", new JSONObject().put("id", id).put("version", version(c))) == 200)
                s.prefs.edit().putLong("counted", System.currentTimeMillis()).apply();
        } catch (Exception ignored) { }
    }

    /** 200 when it was received, 0 without a connection. */
    static int feedback(Context c, String text, String name) {
        try {
            return post(c, "/api/feedback", new JSONObject().put("text", text).put("name", name).put("version", version(c))
                    .put("phone", Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE));
        } catch (Exception e) {
            return 0;
        }
    }

    /** The same answers as feedback(). */
    static int suggest(Context c, String text, int of, String source, String name) {
        try {
            return post(c, "/api/suggest", new JSONObject().put("text", text).put("of", of).put("source", source).put("name", name).put("version", version(c)));
        } catch (Exception e) {
            return 0;
        }
    }

    private static int post(Context c, String path, JSONObject o) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(c.getString(R.string.server_url) + path).openConnection();
        try {
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            h.getOutputStream().write(o.toString().getBytes("UTF-8"));
            return h.getResponseCode();
        } finally {
            h.disconnect();
        }
    }

    private static String version(Context c) throws PackageManager.NameNotFoundException {
        return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
    }
}
