package com.wajahatali.dailyquotes;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cities inside the app, from GeoNames. Largest first. */
final class Cities {
    /** Farther than this from every city, a place has no name. */
    private static final double FAR = 80;

    static final class City {
        final int index;
        final String name, country, zone;
        final double lat, lon;

        City(int index, String line, String[] zones) {
            String[] p = line.split("\\|");
            this.index = index;
            name = p[0];
            country = p[1];
            lat = Double.parseDouble(p[2]);
            lon = Double.parseDouble(p[3]);
            zone = zones[Integer.parseInt(p[5])];
        }
    }

    private final String[] lines, zones;

    Cities(String text) {
        lines = text.split("\n");
        zones = lines[0].split("\\|");
    }

    City get(int index) {
        return index > 0 && index < lines.length ? new City(index, lines[index], zones) : null;
    }

    static String plain(String t) {
        return Normalizer.normalize(t, Normalizer.Form.NFKD).replaceAll("\\p{Mn}", "").replace('-', ' ').replaceAll("[^\\p{L}\\p{N} ]", "")
                .replaceAll(" +", " ").trim().toLowerCase(Locale.ROOT);
    }

    /** Names that start with the words first, then names that contain them. */
    List<City> find(String words, int most) {
        List<City> first = new ArrayList<City>(), exact = new ArrayList<City>(), then = new ArrayList<City>();
        String w = plain(words);
        if (w.isEmpty()) return first;
        for (int i = 1; i < lines.length; i++) {
            String keys = "," + lines[i].substring(lines[i].lastIndexOf('|') + 1) + ",";
            int at = keys.indexOf(w);
            if (at < 0) continue;
            if (keys.contains("," + w + ",")) exact.add(get(i));
            else if (first.size() < most && keys.contains("," + w)) first.add(get(i));
            else if (then.size() < most && keys.contains(" " + w)) then.add(get(i));
        }
        exact.addAll(first);
        exact.addAll(then);
        return exact.size() > most ? new ArrayList<City>(exact.subList(0, most)) : exact;
    }

    static double km(double a, double b, double c, double d) {
        double x = Math.toRadians(d - b), p = Math.toRadians(a), q = Math.toRadians(c);
        double h = Math.pow(Math.sin((q - p) / 2), 2) + Math.cos(p) * Math.cos(q) * Math.pow(Math.sin(x / 2), 2);
        return 12742 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** The city a place belongs to: a big city counts for more than its own suburbs. Null if there is none around. */
    City near(double lat, double lon) {
        int best = 0;
        double most = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] p = lines[i].split("\\|", 6);
            double a = Double.parseDouble(p[2]);
            if (Math.abs(a - lat) > 0.8) continue;
            double km = km(lat, lon, a, Double.parseDouble(p[3]));
            if (km > FAR) continue;
            double pull = Double.parseDouble(p[4]) / Math.pow(km + 3, 2);
            if (pull > most) { most = pull; best = i; }
        }
        return get(best);
    }
}
