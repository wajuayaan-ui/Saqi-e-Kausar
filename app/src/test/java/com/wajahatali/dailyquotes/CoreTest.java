package com.wajahatali.dailyquotes;

import static org.junit.Assert.*;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import org.json.JSONObject;
import org.junit.Test;

public class CoreTest {
    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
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
        assertEquals(at(RIYADH, 26, 7, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 6, 59), RIYADH, BOTH), RIYADH));
        assertEquals(at(RIYADH, 26, 21, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 7, 0), RIYADH, BOTH), RIYADH));
        assertEquals(at(RIYADH, 27, 7, 0), Core.slotTime(Core.nextSlot(at(RIYADH, 26, 21, 0), RIYADH, BOTH), RIYADH));
    }

    @Test public void switchedOffSlotsAreSkipped() {
        long now = at(RIYADH, 26, 8, 0);
        assertEquals(at(RIYADH, 27, 7, 0), Core.slotTime(Core.nextSlot(now, RIYADH, new boolean[] {true, false}), RIYADH));
        assertEquals(-1, Core.nextSlot(now, RIYADH, new boolean[] {false, false}));
        assertEquals(-1, Core.dueSlot(now, RIYADH, new boolean[] {false, true}));
    }

    @Test public void lateQuotesStopAfterThreeHours() {
        assertEquals(at(RIYADH, 26, 7, 0), Core.slotTime(Core.dueSlot(at(RIYADH, 26, 9, 59), RIYADH, BOTH), RIYADH));
        assertEquals(-1, Core.dueSlot(at(RIYADH, 26, 10, 1), RIYADH, BOTH));
        // 11:30 PM still belongs to 9 PM. 12:00 midnight too, on the next date.
        assertEquals(at(RIYADH, 26, 21, 0), Core.slotTime(Core.dueSlot(at(RIYADH, 27, 0, 0), RIYADH, BOTH), RIYADH));
    }

    @Test public void twoPerDayForAYearInManyTimeZones() {
        for (String id : new String[] {"Asia/Riyadh", "Asia/Karachi", "America/New_York", "Europe/London", "Australia/Lord_Howe", "Pacific/Apia"}) {
            ZoneId z = ZoneId.of(id);
            long now = at(z, 1, 0, 0);
            for (int i = 0; i < 730; i++) {
                long key = Core.nextSlot(now, z, BOTH);
                now = Core.slotTime(key, z);
                assertEquals(id, i % 2 == 0 ? 7 : 21, new Date(now).toInstant().atZone(z).getHour());
                assertEquals(key, Core.dueSlot(now, z, BOTH));
            }
        }
    }

    @Test public void everyQuoteIsShownBeforeAnyRepeats() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 70; i++) ids.add("q" + i);
        Set<String> seen = new HashSet<>();
        Set<String> shown = new HashSet<>();
        String last = "";
        for (int i = 0; i < 70; i++) {
            last = Core.pick(ids, seen, last);
            seen.add(last);
            assertTrue(shown.add(last));
        }
        assertNotEquals(last, Core.pick(ids, seen, last));
        ids.add("new");
        seen.addAll(ids.subList(0, 70));
        assertEquals("new", Core.pick(ids, seen, last));
    }

    @Test public void quotesFileIsGood() throws Exception {
        JSONObject o = Core.validate(text());
        Set<Integer> people = new HashSet<>();
        for (int i = 0; i < o.getJSONArray("quotes").length(); i++) people.add(o.getJSONArray("quotes").getJSONObject(i).getInt("m"));
        assertEquals("every Masoom has quotes", 14, people.size());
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
}
