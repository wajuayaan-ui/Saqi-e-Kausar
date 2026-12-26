package com.wajahatali.dailyquotes;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Downloads new quotes when there is internet. A failure never touches the quotes already on the phone. */
final class Updater {
    private static final int JOB = 1;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final long DAY = 24L * 60 * 60 * 1000;
    static final int FAILED = -1;
    static final int SAME = 0;
    static final int NEW = 1;

    private Updater() {}

    /** One check a day, only when the phone is online. Survives restarts. */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, UpdateJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(DAY)
                .setPersisted(true)
                .build());
    }

    static synchronized int run(Context c) {
        Store s = Store.get(c);
        HttpURLConnection h = null;
        InputStream in = null;
        try {
            h = (HttpURLConnection) new URL(c.getString(R.string.content_url)).openConnection();
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            String tag = s.prefs.getString("etag", null);
            // Only trust the tag if it belongs to the quotes in use now.
            if (tag != null && s.prefs.getInt("etagVersion", -1) == s.version()) h.setRequestProperty("If-None-Match", tag);
            int code = h.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                s.prefs.edit().putLong("checked", System.currentTimeMillis()).apply();
                return SAME;
            }
            if (code != HttpURLConnection.HTTP_OK) return FAILED;
            in = h.getInputStream();
            boolean changed = s.accept(Store.read(in, MAX_BYTES));
            s.prefs.edit().putLong("checked", System.currentTimeMillis())
                    .putString("etag", h.getHeaderField("ETag")).putInt("etagVersion", s.version()).apply();
            return changed ? NEW : SAME;
        } catch (Exception e) {
            return FAILED;
        } finally {
            Store.close(in);
            if (h != null) h.disconnect();
        }
    }
}
