package com.wajahatali.dailyquotes;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Quotes and settings on the phone. Everything here works without internet. */
final class Store {
    static final String[] NAMES = {
        "حضرت محمد مصطفیٰ ﷺ", "حضرت فاطمہ زہرا سلام اللہ علیہا", "امام علی علیہ السلام",
        "امام حسن علیہ السلام", "امام حسین علیہ السلام", "امام زین العابدین علیہ السلام",
        "امام محمد باقر علیہ السلام", "امام جعفر صادق علیہ السلام", "امام موسیٰ کاظم علیہ السلام",
        "امام علی رضا علیہ السلام", "امام محمد تقی علیہ السلام", "امام علی نقی علیہ السلام",
        "امام حسن عسکری علیہ السلام", "امام مہدی عجل اللہ فرجہ"
    };
    static final String[] SLOT_PREF = {"morning", "night"};
    /** Shown every Friday. Salawat, in the theme of Jamkaran. */
    static final String FRIDAY = "friday";
    private static final String FRIDAY_CARD = "{\"id\":\"friday\",\"m\":14,\"name\":\"جمعہ مبارک\","
            + "\"ar\":\"اَللّٰهُمَّ صَلِّ عَلىٰ مُحَمَّدٍ وَآلِ مُحَمَّدٍ وَعَجِّل فَرَجَهُم\","
            + "\"ur\":\"اے اللہ! محمدؐ اور آلِ محمدؐ پر درود بھیج اور ان کی کشائش میں جلدی فرما۔\","
            + "\"src\":\"Salawat for Friday\"}";
    private static final int KEEP_SLOTS = 120;

    private static Store instance;
    private final Context app;
    final SharedPreferences prefs;
    private JSONObject data;
    /** True when the quotes come from a download and not from inside the app. */
    private boolean downloaded;
    private JSONObject themes;
    private JSONArray events;
    private JSONObject fridayPage;
    private long[][] moons;
    private long moonsOf;

    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context app) {
        this.app = app;
        prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE);
        // Version 1.9.0 kept the announcements under the name of their on/off switch.
        if (prefs.getAll().get("news") instanceof String) prefs.edit().remove("news").commit();
    }

    /** The quotes are read when they are first needed, so the screen does not wait for them. */
    private synchronized JSONObject data() {
        if (data == null) data = load();
        return data;
    }

    private AtomicFile file() {
        return new AtomicFile(new File(app.getFilesDir(), "quotes.json"));
    }

    private JSONObject load() {
        JSONObject bundled;
        InputStream in = null;
        try {
            in = app.getAssets().open("quotes.json");
            bundled = Core.validate(read(in, Integer.MAX_VALUE));
        } catch (Exception e) {
            throw new IllegalStateException("bundled quotes are damaged", e);
        } finally {
            close(in);
        }
        try {
            JSONObject saved = Core.validate(new String(file().readFully(), StandardCharsets.UTF_8));
            if (saved.getInt("version") > bundled.getInt("version")) {
                downloaded = true;
                return saved;
            }
        } catch (Exception ignored) {
            // Nothing downloaded yet, or the file is damaged: use the quotes inside the app.
        }
        return bundled;
    }

    static String read(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (out.size() + n > max) throw new IOException("too large");
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static void close(InputStream in) {
        if (in != null) try { in.close(); } catch (IOException ignored) { }
    }

    synchronized int version() {
        return data().optInt("version");
    }

    /** Saves a download only if it is valid and newer. Returns true if quotes changed. */
    synchronized boolean accept(String text) throws JSONException, IOException {
        JSONObject fresh = Core.validate(text);
        if (fresh.getInt("version") <= version()) return false;
        AtomicFile f = file();
        FileOutputStream out = f.startWrite();
        try {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out);
        } catch (IOException e) {
            f.failWrite(out);
            throw e;
        }
        data = fresh;
        downloaded = true;
        return true;
    }

    synchronized JSONArray quotes() {
        return data().optJSONArray("quotes");
    }

    /** The same quotes as text, for the page. */
    synchronized String quotesText() {
        data();
        if (downloaded) try {
            return new String(file().readFully(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return data.toString();
        }
        return asset("quotes.json");
    }

    static JSONObject friday() {
        try {
            return new JSONObject(FRIDAY_CARD);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    synchronized JSONObject byId(String id) {
        if (FRIDAY.equals(id)) return friday();
        if (id != null && id.startsWith("j")) {
            JSONArray f = fridayPage().optJSONArray("quotes");
            for (int i = 0; i < f.length(); i++) if (id.equals(f.optJSONObject(i).optString("id"))) return f.optJSONObject(i);
            return null;
        }
        if (id != null && id.startsWith("e")) {
            for (int i = 0; i < events().length(); i++) if (id.equals(events().optJSONObject(i).optString("id"))) return events().optJSONObject(i);
            return null;
        }
        JSONArray a = quotes();
        for (int i = 0; i < a.length(); i++) {
            JSONObject q = a.optJSONObject(i);
            if (q.optString("id").equals(id)) return q;
        }
        return null;
    }

    boolean on(String key) {
        try {
            return prefs.getBoolean(key, true);
        } catch (ClassCastException e) {
            return true;
        }
    }

    int[] times() {
        return new int[] {prefs.getInt("time0", Core.DEFAULT_TIMES[0]), prefs.getInt("time1", Core.DEFAULT_TIMES[1])};
    }

    int fridayTime() {
        return prefs.getInt("time2", Core.FRIDAY_TIME);
    }

    /** 0 = follow the phone, 1 = light, 2 = dark. */
    int theme() {
        return prefs.getInt("theme", 0);
    }

    /** Which of the six designs, see .d0 to .d5 in index.html. */
    int design() {
        return Math.max(0, Math.min(5, prefs.getInt("design", 0)));
    }

    /** 0 = small, 1 = normal, 2 = large. "big" is the setting from version 1.0. */
    int textSize() {
        return prefs.getInt("size", prefs.getBoolean("big", false) ? 2 : 1);
    }

    boolean[] enabled() {
        return new boolean[] {on(SLOT_PREF[0]), on(SLOT_PREF[1])};
    }

    /** The quote of a slot. Chosen once and remembered, so the app and the notification always match. */
    synchronized JSONObject forSlot(long key) {
        JSONObject map;
        try {
            map = new JSONObject(prefs.getString("slots", "{}"));
        } catch (JSONException e) {
            map = new JSONObject();
        }
        String name = String.valueOf(key);
        JSONObject q = byId(map.optString(name)), before = byId(map.optString(String.valueOf(key - 1)));
        // Up to version 1.15 the morning and the night could have the same Masoom: such a quote is chosen again.
        if (q != null && (before == null || before.optInt("m") != q.optInt("m"))) return q;

        JSONObject kept = new JSONObject();
        Set<Integer> near = new HashSet<Integer>(), beside = new HashSet<Integer>();
        Set<String> lately = new HashSet<String>();
        java.util.Iterator<String> it = map.keys();
        while (it.hasNext()) {
            String k = it.next();
            try {
                long far = Math.abs(Long.parseLong(k) - key);
                if (far == 0 || far >= KEEP_SLOTS) continue;
                kept.put(k, map.get(k));
                lately.add(map.optString(k));
                JSONObject other = far <= 7 ? byId(map.optString(k)) : null;
                if (other == null) continue;
                near.add(other.optInt("m"));
                if (far == 1) beside.add(other.optInt("m"));
            } catch (JSONException | NumberFormatException ignored) { }
        }
        // On the day of a birth or martyrdom the first quote is of that Masoom.
        int of = 0;
        String mood = Core.mood(times()[Core.slotOf(key)]);
        for (JSONObject e : Core.eventsOn(events(), moons(), adjust(), Math.floorDiv(key, 2L))) {
            if (Core.slotOf(key) == Core.MORNING) of = Math.max(of, e.optInt("p"));
            if ("s".equals(e.optString("k"))) mood = Core.COMFORT;
        }
        Set<String> seen = new HashSet<String>(prefs.getStringSet("seen", new HashSet<String>()));
        String id = Core.pick(quotes(), seen, near, beside, of, mood, lately, new java.util.Random());
        seen.add(id);
        try {
            kept.put(name, id);
        } catch (JSONException ignored) { }
        prefs.edit().putString("slots", kept.toString()).putStringSet("seen", seen).commit();
        return byId(id);
    }

    synchronized Set<String> saved() {
        return new HashSet<String>(prefs.getStringSet("saved", new HashSet<String>()));
    }

    synchronized void toggleSaved(String id) {
        Set<String> s = saved();
        if (!s.remove(id)) s.add(id);
        prefs.edit().putStringSet("saved", s).apply();
    }

    /** The holy places: which photos belong to which Masoom, and where the text goes on each one. */
    synchronized JSONObject themes() {
        if (themes == null) {
            InputStream in = null;
            try {
                in = app.getAssets().open("themes/themes.json");
                themes = new JSONObject(read(in, Integer.MAX_VALUE));
            } catch (Exception e) {
                throw new IllegalStateException("themes are damaged", e);
            } finally {
                close(in);
            }
        }
        return themes;
    }

    /** The photo of a quote. The page chooses the same one, see photo() in index.html. */
    String photo(JSONObject q) {
        if (FRIDAY.equals(q.optString("id"))) return FRIDAY;
        return Core.photo(themes().optJSONArray("by").optJSONArray(q.optInt("m", 1) - 1), q.optString("id"));
    }

    /** Births, martyrdoms and eids, by Islamic date. */
    synchronized JSONArray events() {
        if (events == null) {
            InputStream in = null;
            try {
                in = app.getAssets().open("events.json");
                events = new JSONObject(read(in, Integer.MAX_VALUE)).getJSONArray("events");
            } catch (Exception e) {
                throw new IllegalStateException("events are damaged", e);
            } finally {
                close(in);
            }
        }
        return events;
    }

    /** What the Friday page shows: sayings about Friday, short duas and good deeds. */
    synchronized JSONObject fridayPage() {
        if (fridayPage == null) {
            InputStream in = null;
            try {
                in = app.getAssets().open("friday.json");
                fridayPage = new JSONObject(read(in, Integer.MAX_VALUE));
            } catch (Exception e) {
                throw new IllegalStateException("the friday page is damaged", e);
            } finally {
                close(in);
            }
        }
        return fridayPage;
    }

    /** A text file that is only shown, not used by this class. */
    String asset(String name) {
        InputStream in = null;
        try {
            in = app.getAssets().open(name);
            return read(in, Integer.MAX_VALUE);
        } catch (IOException e) {
            throw new IllegalStateException(name + " is damaged", e);
        } finally {
            close(in);
        }
    }

    /** The user's own name for WhatsApp pictures. It never leaves the phone. */
    String fullName() {
        return prefs.getString("fullName", "");
    }

    /** Where a friend can get the app: our page now, and the Play Store as soon as the server says so. */
    String link() {
        return Core.link(AppUpdate.SUPPORTED ? prefs.getString("link", "") : Core.STORE_LINK, app.getString(R.string.site_url));
    }

    /** Days added to the Islamic date in Settings, -2 to +2. */
    int adjust() {
        return prefs.getInt("hijri", 2) - 2;
    }

    int eventTime() {
        return prefs.getInt("time3", Core.EVENT_TIME);
    }

    /** The Islamic months around today. Android's own calendar is the second choice, if the first is missing on a phone. */
    synchronized long[][] moons() {
        java.time.LocalDate today = java.time.LocalDate.now(Reminders.zone());
        if (moons != null && moonsOf == today.toEpochDay()) return moons;
        try {
            moons = Core.moons(today);
        } catch (RuntimeException e) {
            moons = icuMoons(today);
        }
        moonsOf = today.toEpochDay();
        return moons;
    }

    private static long[][] icuMoons(java.time.LocalDate today) {
        android.icu.util.IslamicCalendar c = new android.icu.util.IslamicCalendar(android.icu.util.TimeZone.GMT_ZONE);
        c.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        c.setTimeInMillis(today.toEpochDay() * 86400000L);
        c.set(android.icu.util.Calendar.DAY_OF_MONTH, 1);
        c.add(android.icu.util.Calendar.MONTH, -2);
        long[][] a = new long[18][];
        for (int i = 0; i < a.length; i++) {
            a[i] = new long[] {c.get(android.icu.util.Calendar.YEAR), c.get(android.icu.util.Calendar.MONTH) + 1, Math.floorDiv(c.getTimeInMillis(), 86400000L)};
            c.add(android.icu.util.Calendar.MONTH, 1);
        }
        return a;
    }

    static String name(JSONObject q) {
        return q.has("name") ? q.optString("name") : NAMES[q.optInt("m", 1) - 1];
    }
}
