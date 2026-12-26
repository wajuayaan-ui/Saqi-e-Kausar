package com.wajahatali.dailyquotes;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

import org.json.JSONObject;

/**
 * Finds, checks and installs new versions from this project's GitHub releases.
 * Android itself refuses any file that is not signed with the same key as the installed app.
 */
final class AppUpdate {
    static final boolean SUPPORTED = true;
    private static final String RELEASES = "https://github.com/wajuayaan-ui/Saqi-e-Kausar/releases/";
    private static final String CHANNEL = "app_updates";
    private static final int NOTE = 20;
    private static final int MAX_BYTES = 60 * 1024 * 1024;

    private AppUpdate() {}

    private static int installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "update.apk");
    }

    /** The downloaded version that is waiting to be installed, or null. */
    static JSONObject ready(Context c) {
        try {
            JSONObject o = new JSONObject(Store.get(c).prefs.getString("update", "{}"));
            if (o.optInt("code") > installed(c) && file(c).length() == o.getLong("size")) return o;
        } catch (Exception ignored) { }
        return null;
    }

    /** Downloads a newer version if there is one. Returns true if one is ready to install. */
    static synchronized boolean check(Context c) {
        File tmp = new File(c.getFilesDir(), "update.tmp");
        try {
            JSONObject info;
            InputStream in = open(RELEASES + "latest/download/version.json");
            try {
                info = new JSONObject(Store.read(in, 64 * 1024));
            } finally {
                in.close();
            }
            int code = info.getInt("code");
            if (code <= installed(c)) {
                file(c).delete();
                return false;
            }
            JSONObject have = ready(c);
            if (have != null && have.optInt("code") == code) return true;

            String name = info.getString("name");
            if (!name.matches("[0-9.]{1,20}")) throw new IOException("bad version name");
            String hash = download(RELEASES + "download/v" + name + "/Saqi-e-Kausar.apk", tmp);
            if (!hash.equalsIgnoreCase(info.getString("sha256"))) throw new IOException("damaged download");
            PackageInfo p = c.getPackageManager().getPackageArchiveInfo(tmp.getPath(), 0);
            if (p == null || !p.packageName.equals(c.getPackageName()) || p.versionCode != code) throw new IOException("wrong app");
            file(c).delete();
            if (!tmp.renameTo(file(c))) throw new IOException("cannot save");
            JSONObject o = new JSONObject().put("code", code).put("name", name).put("size", file(c).length()).put("notes", info.optString("notes"));
            Store.get(c).prefs.edit().putString("update", o.toString()).commit();
            return true;
        } catch (Exception e) {
            return ready(c) != null;
        } finally {
            tmp.delete();
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setUseCaches(false);
        if (h.getResponseCode() != HttpURLConnection.HTTP_OK) {
            h.disconnect();
            throw new IOException("http");
        }
        return h.getInputStream();
    }

    private static String download(String url, File to) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        InputStream in = open(url);
        try {
            FileOutputStream out = new FileOutputStream(to);
            try {
                byte[] buf = new byte[32768];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    if ((total += n) > MAX_BYTES) throw new IOException("too large");
                    out.write(buf, 0, n);
                    sha.update(buf, 0, n);
                }
                out.getFD().sync();
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sha.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", b));
        return hex.toString();
    }

    static boolean canInstall(Context c) {
        return c.getPackageManager().canRequestPackageInstalls();
    }

    /** Called by the daily check. Installs quietly when Android allows it, otherwise tells the user once. */
    static void background(Context c) {
        JSONObject o = ready(c);
        if (o == null || MainActivity.visible) return;
        int code = o.optInt("code");
        boolean tried = Store.get(c).prefs.getInt("tried", 0) == code;
        if (Build.VERSION.SDK_INT >= 31 && canInstall(c) && !tried) {
            Store.get(c).prefs.edit().putInt("tried", code).commit();
            install(c);
        } else {
            tell(c);
        }
    }

    static synchronized void install(Context c) {
        JSONObject o = ready(c);
        if (o == null) return;
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = -1;
        try {
            PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(c.getPackageName());
            if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(2 /* USER_ACTION_NOT_REQUIRED */);
            id = pi.createSession(sp);
            PackageInstaller.Session s = pi.openSession(id);
            try {
                InputStream in = new FileInputStream(file(c));
                try {
                    OutputStream out = s.openWrite("app", 0, file(c).length());
                    try {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        s.fsync(out);
                    } finally {
                        out.close();
                    }
                } finally {
                    in.close();
                }
                // Android fills in the result, so this one intent must be changeable. It can only reach our own receiver.
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
                s.commit(PendingIntent.getBroadcast(c, 4, new Intent(c, InstallReceiver.class), flags).getIntentSender());
            } finally {
                s.close();
            }
        } catch (Exception e) {
            if (id >= 0) try { pi.abandonSession(id); } catch (RuntimeException ignored) { }
            tell(c);
        }
    }

    /** One notification for each new version. */
    static void tell(Context c) {
        JSONObject o = ready(c);
        if (o == null || Store.get(c).prefs.getInt("told", 0) == o.optInt("code")) return;
        Store.get(c).prefs.edit().putInt("told", o.optInt("code")).commit();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", 3 /* IMPORTANCE_DEFAULT */));
        PendingIntent pi = PendingIntent.getActivity(c, NOTE,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            nm.notify(NOTE, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(0xFF0D4F4A)
                    .setContentTitle("Saqi-e-Kausar " + o.optString("name") + " is ready")
                    .setContentText("Open the app and tap Install.").setAutoCancel(true).setContentIntent(pi).build());
        } catch (SecurityException ignored) { }
    }
}
