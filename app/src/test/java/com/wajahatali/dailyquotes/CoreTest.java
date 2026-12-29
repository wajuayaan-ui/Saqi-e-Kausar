package com.wajahatali.dailyquotes;

import static org.junit.Assert.*;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.LocalDate;
import java.util.*;

import org.json.JSONObject;
import org.junit.Test;

public class CoreTest {
    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
    private static final int[] T = Core.DEFAULT_TIMES;
    private static final boolean[] BOTH = {true, true};

    private static long at(ZoneId z, int d, int h, int m) {
        return LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli();
    }

    private static String text() throws Exception {
        for (String p : new String[] {"../content/quotes.json", "content/quotes.json"})
            if (Files.exists(Paths.get(p))) return new String(Files.readAllBytes(Paths.get(p)), "UTF-8");
        throw new AssertionError("quotes.json not found");
    }

    @Test public void nextIsSevenThenNine() {
        assertEquals(at(RIYADH, 26, 7, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 6, 59), RIYADH, T, BOTH), RIYADH, T));
        assertEquals(at(RIYADH, 26, 21, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 7, 0), RIYADH, T, BOTH), RIYADH, T));
        assertEquals(at(RIYADH, 27, 7, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 21, 0), RIYADH, T, BOTH), RIYADH, T));
    }

    @Test public void switchedOffSlotsAreSkipped() {
        long now = at(RIYADH, 26, 8, 0);
        assertEquals(at(RIYADH, 27, 7, 0), Core.slotTime(Core.nextSlot(now, RIYADH, T, new boolean[] {true, false}), RIYADH, T));
        assertEquals(-1, Core.nextSlot(now, RIYADH, T, new boolean[] {false, false}));
        assertEquals(-1, Core.dueSlot(now, RIYADH, T, new boolean[] {false, true}));
    }

    @Test public void lateQuotesStopAfterThreeHours() {
        assertEquals(at(RIYADH, 26, 7, 0), Core.slotTime(Core.dueSlot(at(RIYADH, 26, 9, 59), RIYADH, T, BOTH), RIYADH, T));
        assertEquals(-1, Core.dueSlot(at(RIYADH, 26, 10, 1), RIYADH, T, BOTH));
        // 11:30 PM still belongs to 9 PM. 12:00 midnight too, on the next date.
        assertEquals(at(RIYADH, 26, 21, 0), Core.slotTime(Core.dueSlot(at(RIYADH, 27, 0, 0), RIYADH, T, BOTH), RIYADH, T));
    }

    /** Every time zone Java knows, for 14 months, so all clock changes are covered. */
    @Test public void sevenAndNineInEveryCountry() {
        int zones = 0;
        for (String id : ZoneId.getAvailableZoneIds()) {
            ZoneId z = ZoneId.of(id);
            long now = at(z, 1, 0, 0);
            for (int i = 0; i < 850; i++) {
                long key = Core.nextSlot(now, z, T, BOTH);
                long t = Core.slotTime(key, z, T);
                assertTrue(id, t > now);
                now = t;
                java.time.LocalTime l = new Date(now).toInstant().atZone(z).toLocalTime();
                assertEquals(id, i % 2 == 0 ? "07:00" : "21:00", l.toString());
                assertEquals(id, key, Core.dueSlot(now, z, T, BOTH));
            }
            zones++;
        }
        assertTrue(zones > 400);
    }

    @Test public void travellingGivesTheNewLocalTime() {
        long now = at(RIYADH, 26, 12, 0);
        ZoneId london = ZoneId.of("Europe/London");
        assertEquals(at(london, 26, 21, 0), Core.slotTime(Core.nextSlot(now, london, T, BOTH), london, T));
    }

    @Test public void anyChosenTimesWork() {
        Random r = new Random(14);
        for (int n = 0; n < 3000; n++) {
            int[] times = {r.nextInt(1440), r.nextInt(1440)};
            if (times[0] == times[1]) continue;
            long now = at(RIYADH, 1 + r.nextInt(28), r.nextInt(24), r.nextInt(60));
            Set<Long> keys = new HashSet<>();
            long start = now;
            for (int i = 0; i < 10; i++) {
                long key = Core.nextSlot(now, RIYADH, times, BOTH);
                long t = Core.slotTime(key, RIYADH, times);
                assertTrue(t > now);
                assertTrue(keys.add(key));
                assertEquals(key, Core.dueSlot(t, RIYADH, times, BOTH));
                now = t;
            }
            assertTrue("ten quotes take under five days", now - start <= 5L * 24 * 3600 * 1000);
        }
    }

    @Test public void fridayComesOnceAWeekInEveryCountry() {
        for (String id : ZoneId.getAvailableZoneIds()) {
            ZoneId z = ZoneId.of(id);
            long now = at(z, 1, 0, 0);
            for (int i = 0; i < 60; i++) {
                long t = Core.nextFriday(now, z, Core.FRIDAY_TIME);
                assertTrue(t > now);
                java.time.ZonedDateTime d = new Date(t).toInstant().atZone(z);
                assertEquals(java.time.DayOfWeek.FRIDAY, d.getDayOfWeek());
                assertEquals("16:00", d.toLocalTime().toString());
                assertEquals(d.toLocalDate().toEpochDay(), Core.dueFriday(t, z, Core.FRIDAY_TIME));
                assertEquals(-1, Core.dueFriday(t - 1, z, Core.FRIDAY_TIME));
                if (i > 0) assertEquals(7, java.time.temporal.ChronoUnit.DAYS.between(new Date(now).toInstant().atZone(z).toLocalDate(), d.toLocalDate()));
                now = t;
            }
        }
    }

    @Test public void widgetAlwaysHasACurrentQuote() {
        long day = java.time.LocalDate.of(2026, 12, 26).toEpochDay() * 2;
        assertEquals(day - 1, Core.currentSlot(at(RIYADH, 26, 3, 0), RIYADH, T));
        assertEquals(day, Core.currentSlot(at(RIYADH, 26, 7, 0), RIYADH, T));
        assertEquals(day, Core.currentSlot(at(RIYADH, 26, 20, 59), RIYADH, T));
        assertEquals(day + 1, Core.currentSlot(at(RIYADH, 26, 21, 0), RIYADH, T));
    }

    /** Three years of daily quotes with the real file, as Store.forSlot asks for them. */
    @Test public void dailyQuotesChangeTheMasoomAndFitTheHour() throws Exception {
        org.json.JSONArray quotes = new JSONObject(text()).getJSONArray("quotes");
        java.util.Map<String, JSONObject> by = new java.util.HashMap<>();
        for (int i = 0; i < quotes.length(); i++) by.put(quotes.getJSONObject(i).getString("id"), quotes.getJSONObject(i));
        java.util.Random random = new java.util.Random(7);
        Set<String> seen = new HashSet<>();
        List<String> shown = new ArrayList<>();
        int[] times = new int[15];
        for (int key = 0; key < 3 * 365 * 2; key++) {
            Set<Integer> near = new HashSet<>(), beside = new HashSet<>();
            for (int k = Math.max(0, key - 7); k < key; k++) near.add(by.get(shown.get(k)).getInt("m"));
            if (key > 0) beside.add(by.get(shown.get(key - 1)).getInt("m"));
            boolean event = key % 26 == 0;
            int of = event ? 1 + random.nextInt(14) : 0;
            String mood = key % 2 == 0 ? "d" : "n", id = Core.pick(quotes, seen, near, beside, of, mood, new HashSet<>(shown.subList(Math.max(0, key - 119), key)), random);
            JSONObject q = by.get(id);
            seen.add(id);
            shown.add(id);
            times[q.getInt("m")]++;
            assertFalse("never the same Masoom twice in a row", beside.contains(q.getInt("m")));
            if (event && !beside.contains(of)) assertEquals(of, q.getInt("m"));
            else {
                assertFalse("not a Masoom of the last days", near.contains(q.getInt("m")));
                assertEquals("fits the hour", mood, q.optString("t"));
            }
        }
        for (int from = 0; from + 120 <= shown.size(); from++) assertEquals("nothing twice in 60 days", 120, new HashSet<>(shown.subList(from, from + 120)).size());
        assertEquals("nothing twice in the first 100 days", 200, new HashSet<>(shown.subList(0, 200)).size());
        for (int m = 1; m <= 14; m++) assertTrue("Masoom " + m + " comes often enough: " + times[m], times[m] > 100);
        assertEquals("d", Core.mood(7 * 60));
        assertEquals("d", Core.mood(16 * 60 + 59));
        assertEquals("n", Core.mood(21 * 60));
        assertEquals("n", Core.mood(3 * 60));
    }

    @Test public void pickingAlwaysFindsAQuote() throws Exception {
        org.json.JSONArray one = new org.json.JSONArray("[{\"id\":\"1-1\",\"m\":1},{\"id\":\"3-1\",\"m\":3}]");
        Set<String> seen = new HashSet<>(java.util.Arrays.asList("1-1", "3-1"));
        Set<Integer> all = new HashSet<>(java.util.Arrays.asList(1, 3));
        java.util.Random r = new java.util.Random(1);
        assertEquals("1-1", Core.pick(one, seen, all, new HashSet<>(java.util.Arrays.asList(3)), 0, "d", seen, r));
        assertEquals("1-1", Core.pick(one, seen, all, all, 0, "n", seen, r));
    }

    @Test public void linesForEventsAreMarked() throws Exception {
        org.json.JSONArray lines = new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/events.json")), "UTF-8")).getJSONArray("lines"), events = events();
        Set<String> ids = new HashSet<>(), used = new HashSet<>();
        for (int i = 0; i < lines.length(); i++) {
            JSONObject q = lines.getJSONObject(i);
            assertTrue(ids.add(q.getString("id")) && q.getString("id").matches("d-\\d+"));
            assertTrue(q.getInt("m") >= 1 && q.getInt("m") <= 14 && q.getString("name").startsWith("بارگاہِ") && q.getString("src").endsWith("(not a hadith)"));
            assertTrue(q.getString("en").matches("[\\x20-\\x7e]+") && !q.getString("ur").isEmpty());
        }
        for (int i = 0; i < events.length(); i++) {
            int n = 0;
            for (int k = 0; k < events.getJSONObject(i).getJSONArray("more").length(); k++) {
                String id = events.getJSONObject(i).getJSONArray("more").getJSONArray(k).getString(0);
                if (id.startsWith("d-") && used.add(id) | true) n++;
            }
            assertTrue(events.getJSONObject(i).getString("id"), n >= 3);
        }
        assertEquals(108, ids.size());
        assertEquals("every line is used", ids, used);
    }

    @Test public void quotesFileIsGood() throws Exception {
        JSONObject o = Core.validate(text());
        Set<Integer> people = new HashSet<>();
        for (int i = 0; i < o.getJSONArray("quotes").length(); i++) people.add(o.getJSONArray("quotes").getJSONObject(i).getInt("m"));
        assertEquals("every Masoom has quotes", 14, people.size());
        int[] n = new int[15];
        for (int i = 0; i < o.getJSONArray("quotes").length(); i++) n[o.getJSONArray("quotes").getJSONObject(i).getInt("m")]++;
        for (int m = 1; m <= 14; m++) assertTrue("enough quotes of Masoom " + m, n[m] >= (m == 1 || m == 3 ? 60 : 40));
    }

    @Test public void damagedDownloadsAreRefused() throws Exception {
        String good = text();
        String[] bad = {"", "<html>404</html>", good.substring(0, good.length() / 2), good.replaceFirst("\"schema\": *1", "\"schema\":2"),
                good.replaceFirst("\"m\": *\\d+", "\"m\":15"), good.replaceFirst("\"ur\": *\"[^\"]+\"", "\"ur\":\" \""),
                good.replaceFirst("\"src\": *\"[^\"]+\"", "\"src\":\"\"")};
        for (String b : bad) {
            assertNotEquals(good, b);
            try { Core.validate(b); } catch (org.json.JSONException e) { continue; }
            fail("accepted: " + b.substring(0, Math.min(60, b.length())));
        }
    }

    @Test public void everyQuoteHasAPhoto() throws Exception {
        java.io.File dir = new java.io.File("src/main/assets/themes");
        JSONObject t = new JSONObject(new String(java.nio.file.Files.readAllBytes(new java.io.File(dir, "themes.json").toPath()), "UTF-8"));
        org.json.JSONArray by = t.getJSONArray("by"), quotes = new JSONObject(text()).getJSONArray("quotes");
        assertEquals(14, by.length());
        Set<String> used = new HashSet<>();
        used.add("friday");
        org.json.JSONArray events = events();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < quotes.length(); i++) ids.add(quotes.getJSONObject(i).getString("id"));
        org.json.JSONArray groups = more();
        for (int g = 0; g < groups.length(); g++)
            for (int i = 0; i < groups.getJSONObject(g).getJSONArray("quotes").length(); i++) {
                JSONObject v = groups.getJSONObject(g).getJSONArray("quotes").getJSONObject(i);
                ids.add(v.getString("id"));
                used.add(v.getString("pic"));
            }
        for (int n = 1; n <= 112; n++) ids.add("d-" + n);
        for (int i = 0; i < events.length(); i++) {
            JSONObject e = events.getJSONObject(i);
            Set<String> own = new HashSet<>();
            own.add(e.getString("pic"));
            for (int k = 0; k < e.getJSONArray("more").length(); k++) {
                assertTrue(e.getString("id"), ids.contains(e.getJSONArray("more").getJSONArray(k).getString(0)));
                own.add(e.getJSONArray("more").getJSONArray(k).getString(1));
            }
            assertTrue("twelve different pictures for " + e.getString("id") + ": " + own.size(), own.size() >= 12);
            used.addAll(own);
        }
        org.json.JSONArray friday = new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/friday.json")), "UTF-8")).getJSONArray("quotes");
        for (int i = 0; i < friday.length(); i++) {
            JSONObject q = friday.getJSONObject(i);
            assertTrue(q.getString("id").startsWith("j"));
            assertTrue(q.getInt("m") >= 1 && q.getInt("m") <= 14 && !q.getString("ur").isEmpty() && !q.getString("ar").isEmpty() && !q.getString("src").isEmpty());
            used.add(q.getString("pic"));
        }
        for (int i = 0; i < quotes.length(); i++) used.add(Core.photo(by.getJSONArray(quotes.getJSONObject(i).getInt("m") - 1), quotes.getJSONObject(i).getString("id")));
        assertEquals("no photo is wasted", t.getJSONObject("pics").length(), used.size());
        for (String n : used) {
            assertTrue(n, t.getJSONObject("pics").has(n));
            for (String end : new String[] {"", "-s", "-t"}) assertTrue(n + end, new java.io.File(dir, n + end + ".webp").isFile());
        }
        assertEquals(by.getJSONArray(0).getString(0), Core.photo(by.getJSONArray(0), "odd id"));
    }

    private static org.json.JSONArray more() throws Exception {
        return new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/more.json")), "UTF-8")).getJSONArray("groups");
    }

    private static org.json.JSONArray events() throws Exception {
        return new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/events.json")), "UTF-8")).getJSONArray("events");
    }

    private static String on(LocalDate d, int adjust) throws Exception {
        StringBuilder b = new StringBuilder();
        for (JSONObject e : Core.eventsOn(events(), Core.moons(d), adjust, d.toEpochDay())) b.append(e.getString("id")).append(' ');
        return b.toString().trim();
    }

    /** Each name in the settings may hold one kind of value only. Switches are read through on(). */
    @Test public void settingNamesAreNotUsedTwice() throws Exception {
        java.util.Map<String, String> kinds = new java.util.HashMap<>();
        StringBuilder all = new StringBuilder();
        for (String root : new String[] {"src/main/java", "src/github/java"})
            for (java.io.File f : new java.io.File(root + "/com/wajahatali/dailyquotes").listFiles())
                all.append(new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:SWITCHES|ALARMS) = java.util.Arrays.asList\\(([^)]*)\\)").matcher(all);
        while (m.find()) for (String k : m.group(1).split(",")) kinds.put(k.trim().replace("\"", ""), "Boolean");
        assertEquals(12, kinds.size());
        m = java.util.regex.Pattern.compile("(?:prefs\\.get|\\.put)(Boolean|String|StringSet|Int|Long)\\(\"(\\w+)\"").matcher(all);
        int n = 0;
        while (m.find()) {
            n++;
            String old = kinds.put(m.group(2), m.group(1));
            assertTrue(m.group(2) + " is " + old + " and " + m.group(1), old == null || old.equals(m.group(1)));
        }
        assertTrue(n > 30);
    }

    @Test public void islamicDates() throws Exception {
        LocalDate d = LocalDate.of(2026, 12, 26);
        long[][] a = Core.moons(d);
        int i = 0;
        while (a[i + 1][2] <= d.toEpochDay()) i++;
        assertEquals("17 Rajab 1448", "17 7 1448", (d.toEpochDay() - a[i][2] + 1) + " " + a[i][1] + " " + a[i][0]);
        for (i = 0; i + 1 < a.length; i++) {
            assertTrue(a[i + 1][2] - a[i][2] == 29 || a[i + 1][2] - a[i][2] == 30);
            assertEquals(a[i][1] % 12 + 1, a[i + 1][1]);
        }
        assertTrue("a whole year ahead", a[a.length - 1][2] - d.toEpochDay() > 400);
    }

    @Test public void eventsComeOnTheirDay() throws Exception {
        assertEquals("e7-13-1 e7-13-2", on(LocalDate.of(2026, 12, 22), 0));
        assertEquals("a moon seen one day later", "e7-13-1 e7-13-2", on(LocalDate.of(2026, 12, 23), -1));
        assertEquals("", on(LocalDate.of(2026, 12, 26), 0));
        // Every event comes exactly once in each Islamic year, also those on the last day of a month.
        for (int year = 1448; year < 1460; year++) {
            java.time.chrono.HijrahDate first = java.time.chrono.HijrahDate.of(year, 1, 1), next = java.time.chrono.HijrahDate.of(year + 1, 1, 1);
            List<String> all = new ArrayList<>();
            for (long t = first.toEpochDay(); t < next.toEpochDay(); t++)
                for (JSONObject e : Core.eventsOn(events(), Core.moons(LocalDate.ofEpochDay(t)), 0, t)) all.add(e.getString("id"));
            assertEquals(events().length(), all.size());
            assertEquals(events().length(), new HashSet<>(all).size());
        }
    }

    @Test public void biographiesAndVersesAreComplete() throws Exception {
        org.json.JSONArray all = new org.json.JSONArray(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/sitary.json")), "UTF-8"));
        assertEquals(14, all.length());
        for (int i = 0; i < 14; i++) {
            JSONObject en = all.getJSONObject(i).getJSONObject("en"), ur = all.getJSONObject(i).getJSONObject("ur");
            for (String k : new String[] {"facts", "sections", "refs"}) {
                assertTrue(en.getJSONArray(k).length() > 2);
                assertEquals(en.getJSONArray(k).length(), ur.getJSONArray(k).length());
            }
            assertTrue("Urdu page " + i, ur.getString("note").matches(".*[\\u0600-\\u06ff].*") && !en.toString().matches(".*[\\u0600-\\u06ff].*"));
        }
        org.json.JSONArray groups = more(), quotes = new JSONObject(text()).getJSONArray("quotes");
        Set<String> ids = new HashSet<>(), list = new HashSet<>();
        for (int i = 0; i < quotes.length(); i++) list.add(quotes.getJSONObject(i).getString("id"));
        Set<String> verse = new HashSet<>();
        for (int g = 0; g < groups.length(); g++) for (int i = 0; i < groups.getJSONObject(g).getJSONArray("quotes").length(); i++) verse.add(groups.getJSONObject(g).getJSONArray("quotes").getJSONObject(i).getString("id"));
        int verses = 0;
        for (int g = 0; g < groups.length(); g++) {
            JSONObject group = groups.getJSONObject(g);
            org.json.JSONArray q = group.getJSONArray("quotes"), more = group.optJSONArray("ids");
            assertFalse(group.getString("title").isEmpty());
            for (int i = 0; more != null && i < more.length(); i++) assertTrue(more.getString(i), list.contains(more.getString(i)) || verse.contains(more.getString(i)));
            for (int i = 0; i < q.length(); i++) {
                JSONObject v = q.getJSONObject(i);
                String id = v.getString("id"), arabic = "(?s).*[\\u0600-\\u06ff].*";
                assertTrue(id, ids.add(id) && id.matches("[a-z]\\d+(-\\d+[a-z]?)?|[a-z]-\\d+"));
                assertTrue(id, v.getString("name").matches(arabic) && v.getString("ur").matches(arabic) && !v.getString("ur").contains("(ع)"));
                assertTrue(id, v.getString("src").matches("[\\x20-\\x7e]+"));
                if (id.startsWith("v") || v.getString("src").startsWith("Quran")) {
                    verses++;
                    assertTrue(id, v.getString("ar").length() > 10 && v.getString("src").matches("Quran, Surah .+ \\d+:\\d+(-\\d+)?( \\(part\\))?"));
                }
                if (v.has("en")) assertFalse(id, v.has("ar") || v.getString("en").matches(arabic));
            }
        }
        assertEquals(167, verses);
        assertEquals(475, ids.size());
    }

    @Test public void eventReminderTimes() throws Exception {
        LocalDate d = LocalDate.of(2026, 12, 26);
        // 20 Rajab, birth of Bibi Sakina, is 29 December 2026.
        long t = Core.nextEvent(at(RIYADH, 26, 9, 0), RIYADH, 480, events(), Core.moons(d), 0);
        assertEquals(LocalDate.of(2026, 12, 29).atTime(8, 0).atZone(RIYADH).toInstant().toEpochMilli(), t);
        assertEquals(LocalDate.of(2026, 12, 22).toEpochDay(), Core.dueDay(at(RIYADH, 22, 8, 0), RIYADH, 480));
        assertEquals(-1, Core.dueDay(at(RIYADH, 22, 7, 59), RIYADH, 480));
        assertEquals(-1, Core.dueDay(at(RIYADH, 22, 12, 0), RIYADH, 480));
    }

    @Test public void onlyGoodAnnouncementsAreShown() throws Exception {
        org.json.JSONArray a = new org.json.JSONArray("[{\"id\":3,\"title\":\"Dua\",\"text\":\"x\",\"end\":2000},{\"id\":2,\"title\":\" \",\"end\":2000},{\"id\":1,\"title\":\"Old\",\"end\":900},{\"title\":\"No id\",\"end\":2000},5]");
        assertEquals(1, Core.news(a, 1000).length());
        assertEquals(0, Core.news(a, 2000).length());
        assertEquals(15, Core.newsMinutes(1));
        assertEquals(1440, Core.newsMinutes(99999));
    }

    private static final String[][] PLACES = {{"24.7136", "46.6753", "Asia/Riyadh", "2026-12-28", "05:24 11:55 17:29"}, {"35.2979", "75.6337", "Asia/Karachi", "2026-12-28", "05:44 11:59 17:10"},
            {"24.8608", "67.0104", "Asia/Karachi", "2026-06-21", "04:25 12:34 19:40"}, {"51.5085", "-0.1257", "Europe/London", "2026-06-21", "02:45 13:02 21:50"}};

    /** Compared with api.aladhan.com, method 0 (Leva Institute, Qum). Ours are rounded up, so they may be one minute later, never earlier than the minute shown there. */
    @Test
    public void prayerTimes() {
        for (String[] p : PLACES) {
            java.time.ZoneId z = java.time.ZoneId.of(p[2]);
            long[] t = Prayer.times(Double.parseDouble(p[0]), Double.parseDouble(p[1]), java.time.LocalDate.parse(p[3]));
            String[] want = p[4].split(" ");
            for (int i = 0; i < 3; i++) {
                java.time.LocalTime is = java.time.Instant.ofEpochMilli(t[i]).atZone(z).toLocalTime(), w = java.time.LocalTime.parse(want[i]);
                long late = java.time.Duration.between(w, is).toMinutes();
                assertTrue(p[2] + " " + i + ": " + is + " instead of " + w, late == 0 || late == 1);
            }
        }
        assertNull(Prayer.times(78.2, 15.6, java.time.LocalDate.parse("2026-12-28")));
        for (double lat = -65; lat <= 65; lat += 5) for (double lon = -180; lon <= 180; lon += 30) for (int d = 0; d < 366; d += 7) {
            long[] t = Prayer.times(lat, lon, java.time.LocalDate.of(2027, 1, 1).plusDays(d));
            assertTrue(lat + " " + lon + " " + d, t == null || t[0] < t[1] && t[1] < t[2] && t[2] - t[0] < 86400000L);
        }
    }

    @Test
    public void onlyOurOwnStorePageCanReplaceTheLink() {
        String ours = "https://play.google.com/store/apps/details?id=com.wajahatali.saqiekausar";
        assertEquals(ours, Core.link(ours, "page"));
        for (String bad : new String[] {"", null, "https://evil.test", ours + ".x", "http://play.google.com/store/apps/details?id=com.wajahatali.saqiekausar"}) assertEquals("page", Core.link(bad, "page"));
    }

    @Test
    public void cities() throws Exception {
        Cities c = new Cities(new String(Files.readAllBytes(Paths.get("src/main/assets/cities.txt")), "UTF-8"));
        for (int i = 1; c.get(i) != null; i++) java.time.ZoneId.of(c.get(i).zone);
        String[][] near = {{"35.30", "75.62", "Skardu"}, {"35.424", "75.739", "Shigar"}, {"24.93", "67.12", "Karachi"}, {"31.47", "74.41", "Lahore"}, {"24.80", "46.60", "Riyadh"}, {"24.57", "46.80", "Riyadh"},
                {"33.60", "73.05", "Rawalpindi"}, {"33.70", "73.05", "Islamabad"}, {"33.38", "44.34", "Baghdad"}, {"51.55", "-0.20", "London"}, {"35.92", "74.31", "Gilgit"}, {"26.42", "50.08", "Dammam"}};
        for (String[] n : near) assertEquals(n[2], c.near(Double.parseDouble(n[0]), Double.parseDouble(n[1])).name);
        assertNull(c.near(0, -30));
        String[][] find = {{"skar", "Skardu"}, {"SKARDU ", "Skardu"}, {"lahore", "Lahore"}, {"karachi", "Karachi"}, {"riyadh", "Riyadh"}, {"mecca", "Makkah"}, {"madina", "Madinah"}, {"سکردو", "Skardu"}, {"لاہور", "Lahore"},
                {"اسلام آباد", "Islamabad"}, {"qatif", "Al Qatif"}, {"Al-Qatif", "Al Qatif"}, {"hunza", "Karimabad"}, {"new york", "New York City"}, {"qum", "Qom"}, {"najaf", "Najaf"}, {"mashhad", "Mashhad"}};
        for (String[] f : find) assertEquals(f[0], f[1], c.find(f[0], 20).get(0).name);
        assertEquals("IQ", c.find("najaf", 20).get(0).country);
        assertTrue(c.find("a", 20).size() <= 20);
        assertTrue(c.find(" ,|", 20).isEmpty());
    }
}
