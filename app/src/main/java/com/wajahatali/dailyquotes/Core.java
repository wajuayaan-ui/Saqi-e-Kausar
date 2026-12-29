package com.wajahatali.dailyquotes;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Pure logic with no Android dependencies, so it can be unit tested on a computer. */
final class Core {
    static final int MORNING = 0;
    static final int NIGHT = 1;
    /** 7:00 AM and 9:00 PM, in minutes after midnight. */
    static final int[] DEFAULT_TIMES = {7 * 60, 21 * 60};
    static final int SCHEMA = 1;
    /** A quote is still shown late (phone was off, for example) for this long. */
    static final long LATE_LIMIT_MS = 3L * 60 * 60 * 1000;

    private Core() {}

    /** One number per notification slot: two per calendar day. */
    static long slotKey(LocalDate day, int slot) {
        return day.toEpochDay() * 2 + slot;
    }

    static int slotOf(long key) {
        return (int) Math.floorMod(key, 2L);
    }

    /** The moment a slot happens, in the phone's own time zone. times = minutes after midnight. */
    static long slotTime(long key, ZoneId zone, int[] times) {
        LocalDate day = LocalDate.ofEpochDay(Math.floorDiv(key, 2L));
        int m = times[slotOf(key)];
        return day.atTime(m / 60, m % 60).atZone(zone).toInstant().toEpochMilli();
    }

    static LocalDate dayOf(long now, ZoneId zone) {
        return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).toLocalDate();
    }

    /** First enabled slot strictly after now, or -1 if both are off. */
    static long nextSlot(long now, ZoneId zone, int[] times, boolean[] enabled) {
        long first = slotKey(dayOf(now, zone), MORNING);
        long best = -1;
        long bestTime = Long.MAX_VALUE;
        for (long key = first; key < first + 6; key++) {
            long t = slotTime(key, zone, times);
            if (enabled[slotOf(key)] && t > now && t < bestTime) {
                best = key;
                bestTime = t;
            }
        }
        return best;
    }

    /** Most recent enabled slot at or before now that is not too old, or -1. */
    static long dueSlot(long now, ZoneId zone, int[] times, boolean[] enabled) {
        long last = slotKey(dayOf(now, zone), NIGHT);
        long best = -1;
        long bestTime = now - LATE_LIMIT_MS - 1;
        for (long key = last; key > last - 6; key--) {
            long t = slotTime(key, zone, times);
            if (enabled[slotOf(key)] && t <= now && t > bestTime) {
                best = key;
                bestTime = t;
            }
        }
        return best;
    }

    /** The slot that started most recently, whether or not its notification is on. Never -1. */
    static long currentSlot(long now, ZoneId zone, int[] times) {
        long last = slotKey(dayOf(now, zone), NIGHT);
        long best = last - 3;
        long bestTime = Long.MIN_VALUE;
        for (long key = last; key > last - 6; key--) {
            long t = slotTime(key, zone, times);
            if (t <= now && t > bestTime) {
                best = key;
                bestTime = t;
            }
        }
        return best;
    }

    /** 4:00 PM, in minutes after midnight. */
    static final int FRIDAY_TIME = 16 * 60;

    /** The reminder of the first Friday strictly after now. */
    static long nextFriday(long now, ZoneId zone, int minutes) {
        LocalDate day = dayOf(now, zone);
        for (int i = 0; ; i++) {
            LocalDate d = day.plusDays(i);
            if (d.getDayOfWeek() != DayOfWeek.FRIDAY) continue;
            long t = d.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli();
            if (t > now) return t;
        }
    }

    /** Today's date as a number if today is Friday and its reminder is due but not too old, or -1. */
    static long dueFriday(long now, ZoneId zone, int minutes) {
        LocalDate d = dayOf(now, zone);
        if (d.getDayOfWeek() != DayOfWeek.FRIDAY) return -1;
        long t = d.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli();
        return t <= now && now - t <= LATE_LIMIT_MS ? d.toEpochDay() : -1;
    }

    /* ---- the Islamic calendar and the events ---- */

    /** A date of the list with this day means the last day of its month, 29 or 30. */
    static final int LAST_DAY = 30;
    /** 8:00 AM, in minutes after midnight. */
    static final int EVENT_TIME = 8 * 60;

    /** Umm al-Qura months around today, each {year, month, first day}. Days are counted from 1970. */
    static long[][] moons(LocalDate today) {
        HijrahDate h = HijrahDate.from(today).with(ChronoField.DAY_OF_MONTH, 1).minus(2, ChronoUnit.MONTHS);
        long[][] a = new long[18][];
        for (int i = 0; i < a.length; i++) {
            a[i] = new long[] {h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.toEpochDay()};
            h = h.plus(1, ChronoUnit.MONTHS);
        }
        return a;
    }

    /** The events of one day. adjust = days added to the Islamic date, chosen in Settings. */
    static List<JSONObject> eventsOn(JSONArray events, long[][] moons, int adjust, long day) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        long d = day + adjust;
        for (int i = 0; i + 1 < moons.length; i++) {
            if (d < moons[i][2] || d >= moons[i + 1][2]) continue;
            int of = (int) (d - moons[i][2]) + 1, length = (int) (moons[i + 1][2] - moons[i][2]);
            for (int k = 0; k < events.length(); k++) {
                JSONObject e = events.optJSONObject(k);
                if (e.optInt("m") == moons[i][1] && Math.min(e.optInt("d"), length) == of) out.add(e);
            }
        }
        return out;
    }

    /** The first reminder of an event strictly after now, or -1. */
    static long nextEvent(long now, ZoneId zone, int minutes, JSONArray events, long[][] moons, int adjust) {
        LocalDate day = dayOf(now, zone);
        for (int i = 0; i < 200; i++) {
            LocalDate d = day.plusDays(i);
            if (eventsOn(events, moons, adjust, d.toEpochDay()).isEmpty()) continue;
            long t = d.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli();
            if (t > now) return t;
        }
        return -1;
    }

    /** Today as a number if the reminder time of today has come and is not long ago, or -1. */
    static long dueDay(long now, ZoneId zone, int minutes) {
        LocalDate d = dayOf(now, zone);
        long t = d.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli();
        return t <= now && now - t <= LATE_LIMIT_MS ? d.toEpochDay() : -1;
    }

    /* ---- announcements ---- */

    static final int NEWS_MINUTES = 30;

    static final String STORE_LINK = "https://play.google.com/store/apps/details?id=com.wajahatali.saqiekausar";

    /** The link that goes with shared pictures. Only our own page in the Play Store can replace the first one. */
    static String link(String fromServer, String first) {
        return STORE_LINK.equals(fromServer) ? STORE_LINK : first;
    }

    static int newsMinutes(int n) {
        return Math.max(15, Math.min(24 * 60, n));
    }

    /** Only complete announcements that are not over, newest first as the server sends them. */
    static JSONArray news(JSONArray all, long now) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < all.length() && out.length() < 10; i++) {
            JSONObject n = all.optJSONObject(i);
            if (n == null || n.optLong("id") < 1 || n.optString("title").trim().isEmpty() || n.optLong("end") <= now) continue;
            if (n.optString("title").length() > 200 || n.optString("text").length() > 3000) continue;
            out.put(n);
        }
        return out;
    }

    /** The marks "t" in quotes.json: for a fresh start, and for sad or quiet hours. */
    static final String FRESH = "d", COMFORT = "n";

    /** Between 4 AM and 5 PM a quote for a fresh start; later one that comforts. */
    static String mood(int minutes) {
        return minutes >= 4 * 60 && minutes < 17 * 60 ? FRESH : COMFORT;
    }

    /**
     * The next daily quote: one that fits the hour, was not shown yet, and is of another Masoom than the last days.
     * First a Masoom by chance, then one of his quotes, so each of the 14 comes about equally often.
     *
     * @param seen   quotes that were shown. When all that fit of one Masoom were shown, his start again.
     * @param near   Masoomeen of the last days: not one of them, if there is a choice
     * @param beside Masoomeen of the quote before and after: never one of them
     * @param of     the Masoom of today's birth or martyrdom, or 0
     * @param lately quotes of the last weeks: they do not come again yet
     */
    static String pick(JSONArray quotes, Set<String> seen, Set<Integer> near, Set<Integer> beside, int of, String mood, Set<String> lately, Random random) {
        Map<Integer, List<String>> fit = new TreeMap<Integer, List<String>>(), all = new TreeMap<Integer, List<String>>();
        for (int i = 0; i < quotes.length(); i++) {
            JSONObject q = quotes.optJSONObject(i);
            add(all, q);
            if (mood.equals(q.optString("t"))) add(fit, q);
        }
        if (of > 0 && !beside.contains(of) && all.containsKey(of)) return one(fit.containsKey(of) ? fit : all, of, seen, lately, random);
        Map<Integer, List<String>> from = fit;
        List<Integer> who = without(fit, near);
        if (who.isEmpty()) who = without(fit, beside);
        if (who.isEmpty()) who = without(from = all, beside);
        if (who.isEmpty()) who = new ArrayList<Integer>(all.keySet());
        return one(from, who.get(random.nextInt(who.size())), seen, lately, random);
    }

    private static void add(Map<Integer, List<String>> by, JSONObject q) {
        int m = q.optInt("m");
        if (!by.containsKey(m)) by.put(m, new ArrayList<String>());
        by.get(m).add(q.optString("id"));
    }

    private static List<Integer> without(Map<Integer, List<String>> by, Set<Integer> not) {
        List<Integer> out = new ArrayList<Integer>(by.keySet());
        out.removeAll(not);
        return out;
    }

    private static String one(Map<Integer, List<String>> by, int m, Set<String> seen, Set<String> lately, Random random) {
        List<String> left = new ArrayList<String>(by.get(m));
        left.removeAll(seen);
        if (left.isEmpty()) {
            left.addAll(by.get(m));
            left.removeAll(lately);
            seen.removeAll(left);
            if (left.isEmpty()) left.addAll(by.get(m));
        }
        return left.get(random.nextInt(left.size()));
    }

    /** Refuses anything damaged or incomplete, so a bad download can never replace good quotes. */
    static JSONObject validate(String text) throws JSONException {
        JSONObject o = new JSONObject(text);
        if (o.getInt("schema") != SCHEMA) throw new JSONException("schema");
        if (o.getInt("version") < 1) throw new JSONException("version");
        JSONArray a = o.getJSONArray("quotes");
        if (a.length() < 14) throw new JSONException("too few quotes");
        Set<String> ids = new HashSet<String>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject q = a.getJSONObject(i);
            String id = q.getString("id");
            int m = q.getInt("m");
            String ur = q.getString("ur").trim();
            String src = q.getString("src").trim();
            if (id.isEmpty() || !ids.add(id)) throw new JSONException("id " + id);
            if (m < 1 || m > 14) throw new JSONException("m " + id);
            if (ur.isEmpty() || ur.length() > 1500) throw new JSONException("ur " + id);
            if (src.isEmpty() || src.length() > 200) throw new JSONException("src " + id);
            if (q.optString("ar").length() > 1500) throw new JSONException("ar " + id);
        }
        return o;
    }

    /** Quote "5-3" gets the third photo of its Masoom, starting again after the last one. */
    static String photo(JSONArray photos, String id) {
        int n;
        try {
            n = Math.max(1, Integer.parseInt(id.substring(id.lastIndexOf('-') + 1)));
        } catch (NumberFormatException e) {
            n = 1;
        }
        return photos.optString((n - 1) % photos.length());
    }
}
