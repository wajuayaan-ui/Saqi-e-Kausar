package com.wajahatali.dailyquotes;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    /** Next quote not shown in this cycle. Clears the cycle once everything was shown. */
    static String pick(List<String> ids, Set<String> seen, String avoid) {
        for (String id : ids) if (!seen.contains(id)) return id;
        seen.clear();
        for (String id : ids) if (!id.equals(avoid)) return id;
        return ids.get(0);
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
