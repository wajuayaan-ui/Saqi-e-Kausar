package com.wajahatali.dailyquotes;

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
    static final int[] HOURS = {7, 21};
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

    static long slotTime(long key, ZoneId zone) {
        LocalDate day = LocalDate.ofEpochDay(Math.floorDiv(key, 2L));
        return day.atTime(HOURS[slotOf(key)], 0).atZone(zone).toInstant().toEpochMilli();
    }

    static LocalDate dayOf(long now, ZoneId zone) {
        return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).toLocalDate();
    }

    /** First enabled slot strictly after now, or -1 if both are off. */
    static long nextSlot(long now, ZoneId zone, boolean[] enabled) {
        long first = slotKey(dayOf(now, zone), MORNING);
        for (long key = first; key < first + 6; key++) {
            if (enabled[slotOf(key)] && slotTime(key, zone) > now) return key;
        }
        return -1;
    }

    /** Most recent enabled slot at or before now that is not too old, or -1. */
    static long dueSlot(long now, ZoneId zone, boolean[] enabled) {
        long last = slotKey(dayOf(now, zone), NIGHT);
        for (long key = last; key > last - 4; key--) {
            long t = slotTime(key, zone);
            if (enabled[slotOf(key)] && t <= now) return now - t <= LATE_LIMIT_MS ? key : -1;
        }
        return -1;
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
}
