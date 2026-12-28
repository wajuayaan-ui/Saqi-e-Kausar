package com.wajahatali.dailyquotes;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Prayer times of the Jafari school, worked out on the phone without internet.
 * The angles are those of the Leva Institute, Qum: Fajr when the sun is 16 degrees below the horizon,
 * Zuhr when it passes its highest point, Maghrib at 4 degrees, when the redness of the east has gone.
 */
final class Prayer {
    static final double FAJR = 16, MAGHRIB = 4, HORIZON = 0.833;
    private static final long MINUTE = 60000L, DAY = 86400000L;

    private Prayer() {}

    /** Fajr, Zuhr and Maghrib of a day in milliseconds, rounded up to a full minute so that none is early. Null where the sun does not rise or set. */
    static long[] times(double lat, double lon, LocalDate day) {
        double jd = day.toEpochDay() + 2440587.5 - lon / 360; // midnight at this place
        double noon = noon(jd, 0.5);
        double rise = noon, set = noon, fajr = noon, maghrib = noon;
        double f = 5 / 24.0, r = 6 / 24.0, s = 18 / 24.0, m = 18 / 24.0;
        for (int i = 0; i < 3; i++) {
            rise = at(jd, r, lat, HORIZON, -1);
            set = at(jd, s, lat, HORIZON, 1);
            if (Double.isNaN(rise) || Double.isNaN(set)) return null;
            fajr = at(jd, f, lat, FAJR, -1);
            maghrib = at(jd, m, lat, MAGHRIB, 1);
            r = rise;
            s = set;
            f = Double.isNaN(fajr) ? rise : fajr;
            m = Double.isNaN(maghrib) ? set : maghrib;
        }
        // Far north or south the sky never gets dark enough in summer: a share of the night is used instead.
        double night = 1 - (set - rise);
        if (Double.isNaN(fajr) || rise - fajr > night * FAJR / 60) fajr = rise - night * FAJR / 60;
        if (Double.isNaN(maghrib) || maghrib - set > night * MAGHRIB / 60) maghrib = set + night * MAGHRIB / 60;
        double start = day.toEpochDay() - lon / 360;
        return new long[] {ms(start + fajr), ms(start + noon), ms(start + maghrib)};
    }

    private static long ms(double days) {
        return (long) Math.ceil(days * DAY / MINUTE) * MINUTE;
    }

    /** The sun on a moment: its declination in degrees and the equation of time in days. */
    private static double[] sun(double jd) {
        double d = jd - 2451545.0;
        double g = Math.toRadians(357.529 + 0.98560028 * d), q = 280.459 + 0.98564736 * d;
        double l = Math.toRadians(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)), e = Math.toRadians(23.439 - 0.00000036 * d);
        double ra = Math.toDegrees(Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l)));
        double eq = q - ra;
        eq -= 360 * Math.floor((eq + 180) / 360);
        return new double[] {Math.toDegrees(Math.asin(Math.sin(e) * Math.sin(l))), eq / 360};
    }

    private static double noon(double jd, double guess) {
        return 0.5 - sun(jd + guess)[1];
    }

    /** When the sun is this many degrees below the horizon, before (-1) or after (1) noon, as a part of the day. NaN if never. */
    private static double at(double jd, double guess, double lat, double angle, int side) {
        double dec = Math.toRadians(sun(jd + guess)[0]), p = Math.toRadians(lat);
        double c = (-Math.sin(Math.toRadians(angle)) - Math.sin(dec) * Math.sin(p)) / (Math.cos(dec) * Math.cos(p));
        return c > 1 || c < -1 ? Double.NaN : noon(jd, guess) + side * Math.toDegrees(Math.acos(c)) / 360;
    }

    /** Midnight at the start of a day, by the clock of that place. */
    static long midnight(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).toInstant().toEpochMilli();
    }
}
