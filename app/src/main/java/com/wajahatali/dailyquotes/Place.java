package com.wajahatali.dailyquotes;

import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/**
 * The place of the prayer times: chosen by the user, or the phone's own location, or the city that the internet connection
 * seems to be in. It is kept only on this phone, and the times are worked out here.
 */
final class Place {
    static final String PERMISSION = "android.permission.ACCESS_COARSE_LOCATION";
    static final String PICK = "pick", PHONE = "phone", NET = "net";
    private static final long FRESH = 30L * 60 * 1000, WAIT = 20000;
    private static final int DAYS = 9;

    interface Done { void done(boolean ok); }

    private static java.lang.ref.SoftReference<Cities> cities = new java.lang.ref.SoftReference<Cities>(null);

    private Place() {}

    static synchronized Cities cities(Context c) {
        Cities a = cities.get();
        if (a == null) cities = new java.lang.ref.SoftReference<Cities>(a = new Cities(Store.get(c).asset("cities.txt")));
        return a;
    }

    /** What the user wants: "pick" for a city from the list, "phone" for the phone's location, "net" for neither. */
    static String mode(Context c) {
        return Store.get(c).prefs.getString("placeMode", NET);
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    private static void keep(Context c, String mode, String name, String country, double lat, double lon, String zone) {
        try {
            JSONObject o = new JSONObject().put("name", name).put("country", country).put("lat", lat).put("lon", lon).put("zone", zone).put("from", mode);
            Store.get(c).prefs.edit().putString("placeMode", mode).putString("place", o.toString()).putLong("placeAt", System.currentTimeMillis()).commit();
        } catch (JSONException ignored) { }
    }

    static boolean pick(Context c, int index) {
        Cities.City a = cities(c).get(index);
        if (a == null) return false;
        keep(c, PICK, a.name, a.country, a.lat, a.lon, a.zone);
        return true;
    }

    /** The answer of our server: roughly where this connection is. Returns true if the shown place changed. */
    static boolean fromNet(Context c, JSONObject o) {
        if (o == null || !NET.equals(mode(c))) return false;
        double lat = o.optDouble("lat", 99), lon = o.optDouble("lon", 999);
        if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) return false;
        Cities.City a = cities(c).near(lat, lon);
        // With a VPN the connection seems to be in another country: its clock differs from the clock of this phone.
        long now = System.currentTimeMillis();
        if (a == null || zone(a.zone).getRules().getOffset(java.time.Instant.ofEpochMilli(now)).getTotalSeconds() * 1000 != java.util.TimeZone.getDefault().getOffset(now)) return false;
        String old = Store.get(c).prefs.getString("place", "");
        keep(c, NET, a.name, a.country, a.lat, a.lon, a.zone);
        return !old.equals(Store.get(c).prefs.getString("place", ""));
    }

    private static ZoneId zone(String id) {
        try {
            return ZoneId.of(id);
        } catch (RuntimeException e) {
            return Reminders.zone(); // A zone that is newer than this phone.
        }
    }

    /** True when the phone's own location is used and it is time to look again. */
    static boolean old(Context c) {
        long age = System.currentTimeMillis() - Store.get(c).prefs.getLong("placeAt", 0);
        return PHONE.equals(mode(c)) && allowed(c) && (age > FRESH || age < 0);
    }

    private static String provider(LocationManager m) {
        if (Build.VERSION.SDK_INT >= 31 && m.getAllProviders().contains("fused") && m.isProviderEnabled("fused")) return "fused";
        return m.getAllProviders().contains(LocationManager.NETWORK_PROVIDER) && m.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
    }

    /** False if location is switched off on this phone. */
    static boolean on(Context c) {
        LocationManager m = c.getSystemService(LocationManager.class);
        return m != null && provider(m) != null;
    }

    /** Asks the phone once for its approximate location. Call it on the main thread. */
    static void locate(final Context app, final Done then) {
        final LocationManager m = app.getSystemService(LocationManager.class);
        final Handler main = new Handler(Looper.getMainLooper());
        final boolean[] over = {false};
        try {
            final String p = m == null || !allowed(app) ? null : provider(m);
            if (p == null) {
                then.done(false);
                return;
            }
            Location last = m.getLastKnownLocation(p);
            if (last != null && Math.abs(System.currentTimeMillis() - last.getTime()) < FRESH) {
                found(app, last, then, main);
                return;
            }
            final LocationListener l = new LocationListener() {
                @Override public void onLocationChanged(Location at) {
                    if (over[0]) return;
                    over[0] = true;
                    found(app, at, then, main);
                }
                @Override public void onStatusChanged(String s, int i, Bundle b) { }
                @Override public void onProviderEnabled(String s) { }
                @Override public void onProviderDisabled(String s) { }
            };
            m.requestSingleUpdate(p, l, Looper.getMainLooper());
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (over[0]) return;
                    over[0] = true;
                    m.removeUpdates(l);
                    then.done(false);
                }
            }, WAIT);
        } catch (SecurityException | IllegalArgumentException e) {
            over[0] = true;
            then.done(false);
        }
    }

    /** The name comes from the list, so the location never leaves the phone. */
    private static void found(final Context app, final Location at, final Done then, final Handler main) {
        new Thread(new Runnable() {
            @Override public void run() {
                Cities.City a = cities(app).near(at.getLatitude(), at.getLongitude());
                keep(app, PHONE, a == null ? "My location" : a.name, a == null ? "" : a.country, at.getLatitude(), at.getLongitude(), Reminders.zone().getId());
                main.post(new Runnable() {
                    @Override public void run() { then.done(true); }
                });
            }
        }, "place").start();
    }

    static String country(String code) {
        return code.isEmpty() ? "" : new Locale("", code).getDisplayCountry(Locale.ENGLISH);
    }

    /** For the page: the place, and the times from yesterday to a week ahead. Null while there is no place. */
    static JSONObject state(Context c) throws JSONException {
        String t = Store.get(c).prefs.getString("place", null);
        if (t == null) return null;
        JSONObject p;
        try {
            p = new JSONObject(t);
            p.getDouble("lat");
            p.getDouble("lon");
        } catch (JSONException e) {
            return null;
        }
        ZoneId zone = zone(p.optString("zone"));
        LocalDate day = LocalDate.now(zone).minusDays(1);
        JSONArray days = new JSONArray();
        for (int i = 0; i < DAYS; i++, day = day.plusDays(1)) {
            long[] at = Prayer.times(p.getDouble("lat"), p.getDouble("lon"), day);
            if (at == null) continue;
            JSONArray ms = new JSONArray(), clock = new JSONArray();
            for (long x : at) {
                java.time.LocalTime l = java.time.Instant.ofEpochMilli(x).atZone(zone).toLocalTime();
                ms.put(x);
                clock.put(l.getHour() * 60 + l.getMinute());
            }
            days.put(new JSONObject().put("start", Prayer.midnight(day, zone)).put("ms", ms).put("at", clock));
        }
        long now = System.currentTimeMillis();
        boolean same = zone.getRules().getOffset(java.time.Instant.ofEpochMilli(now)).getTotalSeconds() * 1000 == java.util.TimeZone.getDefault().getOffset(now);
        // The page never needs the coordinates.
        return new JSONObject().put("name", p.optString("name")).put("country", country(p.optString("country"))).put("from", p.optString("from")).put("same", same).put("days", days);
    }
}
