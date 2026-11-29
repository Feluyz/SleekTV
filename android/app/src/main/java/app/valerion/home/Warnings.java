package app.valerion.home;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Weather warnings for home (owner 2026-11-24: "a warning sign as Apple Weather has"): Estonia's official warnings
 * as MeteoAlarm publishes them (EUMETNET; the Estonian Environment Agency's warnings), every 30 minutes with the
 * weather. Only warnings in force now, whose area holds home's point (so not the sea areas), as one word. Net thread.
 */
final class Warnings {
    private static final String TAG = "ValerionHome";
    static final String URL = "https://feeds.meteoalarm.org/api/v1/warnings/feeds-estonia";

    /** One warning: a word for Home ("Ice"), a sentence for the forecast screen, when it starts and ends (ms, 0 unknown). */
    static final class Alert {
        /** No warning (the feed was read). */
        static final Alert NONE = new Alert(null, null, 0, 0);
        final String word, text; final long from, until;
        Alert(String word, String text, long from, long until) { this.word = word; this.text = text; this.from = from; this.until = until; }
        /** Its end has passed (2026-11-25 review: a word whose alert had ended stayed while the feed could not be read). */
        boolean over(long now) { return until > 0 && now >= until; }
        /** It is in force now: begun (an alert read before its start waits for it) and not over. */
        boolean active(long now) { return word != null && (from <= 0 || now >= from) && !over(now); }
    }

    private Warnings() {}

    /** The warning for (lat, lon) in force now or the next one (pick), Alert.NONE for none, null when the feed failed. */
    static Alert fetch(double lat, double lon) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(URL).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "ValerionHome/1.0");
            String json;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n, total = 0;
                while ((n = in.read(b)) > 0 && total < 4 << 20) { out.write(b, 0, n); total += n; }
                json = out.toString("UTF-8");
            } finally { c.disconnect(); }
            return pick(json, lat, lon, System.currentTimeMillis());
        } catch (Exception e) {
            Log.e(TAG, "native: warnings " + e);
            return null;
        }
    }

    /**
     * The most severe warning for the point in force now, e.g. { "Ice", "Yellow warning for glazed ice until Thu
     * 14:00", its start and end }; when none is in force, the one that starts first (Home shows it from its start:
     * 2026-11-25 bug hunt, it came up to 30 minutes late, at the next reading). The sentence is made of the alert's own
     * level, event and end; its free-text description is left out (2026-11-24 it read "Rsik of slippery roads!").
     * The tests call this with a saved feed.
     */
    static Alert pick(String json, double lat, double lon, long now) throws Exception {
        JSONArray ws = new JSONObject(json).getJSONArray("warnings");
        Alert best = Alert.NONE, next = null;
        int bestSev = -1;
        for (int i = 0; i < ws.length(); i++) {
            JSONObject alert = ws.getJSONObject(i).optJSONObject("alert");
            if (alert == null) continue;
            JSONArray infos = alert.optJSONArray("info");
            if (infos == null || infos.length() == 0) continue;
            JSONObject info = english(infos);
            long from = time(info.optString("onset", info.optString("effective", ""))), to = time(info.optString("expires", ""));
            if (to > 0 && now >= to) continue;   // over
            if (!covers(info.optJSONArray("area"), lat, lon)) continue;
            String w = word(info);
            if (w == null) continue;
            if (from > now) {                    // not begun yet: the first to begin waits as the next one
                if (next == null || from < next.from) next = new Alert(w, sentence(info), from, to);
                continue;
            }
            int sev = severity(info.optString("severity"));
            if (sev <= bestSev) continue;
            best = new Alert(w, sentence(info), from, to);
            bestSev = sev;
        }
        return best != Alert.NONE || next == null ? best : next;
    }

    /** "Yellow warning for glazed ice until Thu 14:00": the level (awareness_level), the event without "Level 1", the end. */
    static String sentence(JSONObject info) {
        String level = "";
        JSONArray ps = info.optJSONArray("parameter");
        for (int i = 0; ps != null && i < ps.length(); i++) {
            JSONObject p = ps.optJSONObject(i);
            if (p == null || !"awareness_level".equals(p.optString("valueName"))) continue;
            String[] parts = p.optString("value", "").split(";");
            if (parts.length > 1) level = parts[1].trim();
        }
        if (level.isEmpty() || level.equalsIgnoreCase("green")) {
            int s = severity(info.optString("severity"));
            level = s >= 4 ? "red" : s == 3 ? "orange" : s == 2 ? "yellow" : "";
        }
        String ev = info.optString("event", "").replaceAll("(?i)\\s*level\\s*\\d+", "").trim().toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(level.isEmpty() ? "Warning"
            : level.substring(0, 1).toUpperCase(Locale.ROOT) + level.substring(1).toLowerCase(Locale.ROOT) + " warning");
        if (!ev.isEmpty()) b.append(" for ").append(ev);
        long to = time(info.optString("expires", ""));
        if (to > 0) {
            SimpleDateFormat f = new SimpleDateFormat("EEE HH:mm", Locale.ENGLISH);
            f.setTimeZone(java.util.TimeZone.getTimeZone("Europe/Tallinn"));
            b.append(" until ").append(f.format(new Date(to)));
        }
        return b.toString();
    }

    /** The English info block (the feed has one per language), else the first. */
    private static JSONObject english(JSONArray infos) throws Exception {
        for (int k = 0; k < infos.length(); k++) {
            JSONObject o = infos.getJSONObject(k);
            if (o.optString("language", "").toLowerCase(Locale.ROOT).startsWith("en")) return o;
        }
        return infos.getJSONObject(0);
    }

    private static long time(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT);
            Date d = f.parse(iso);
            return d == null ? 0 : d.getTime();
        } catch (Exception e) { return 0; }
    }

    private static int severity(String s) {
        switch (s == null ? "" : s.toLowerCase(Locale.ROOT)) {
            case "extreme": return 4;
            case "severe": return 3;
            case "moderate": return 2;
            case "minor": return 1;
            default: return 0;
        }
    }

    /** "Wind Level 1" -> "Wind": the first word that names the weather. */
    static String word(JSONObject info) {
        String e = (info.optString("event", "") + " " + info.optString("headline", "")).toLowerCase(Locale.ROOT);
        String[][] map = { { "thunder", "Thunder" }, { "wind", "Wind" }, { "snow", "Snow" }, { "ice", "Ice" }, { "frost", "Frost" },
            { "rain", "Rain" }, { "fog", "Fog" }, { "heat", "Heat" }, { "high-temperature", "Heat" }, { "low-temperature", "Cold" },
            { "cold", "Cold" }, { "flood", "Flood" }, { "fire", "Fire" }, { "coastal", "Coastal" }, { "avalanche", "Avalanche" } };
        for (String[] m : map) if (e.contains(m[0])) return m[1];
        String ev = info.optString("event", "").trim();
        if (ev.isEmpty()) return null;
        String first = ev.split("\\s+")[0];
        return first.substring(0, 1).toUpperCase(Locale.ROOT) + first.substring(1).toLowerCase(Locale.ROOT);
    }

    /** Whether any of the areas' polygons ("lat,lon lat,lon ...") holds the point. */
    static boolean covers(JSONArray areas, double lat, double lon) {
        if (areas == null) return false;
        for (int i = 0; i < areas.length(); i++) {
            JSONArray polys = areas.optJSONObject(i) == null ? null : areas.optJSONObject(i).optJSONArray("polygon");
            if (polys == null) continue;
            for (int k = 0; k < polys.length(); k++) if (inside(polys.optString(k), lat, lon)) return true;
        }
        return false;
    }

    /** Ray casting over the polygon's points. */
    static boolean inside(String poly, double lat, double lon) {
        String[] pts = poly.trim().split("\\s+");
        int n = pts.length;
        if (n < 3) return false;
        double[] y = new double[n], x = new double[n];
        for (int i = 0; i < n; i++) {
            String[] p = pts[i].split(",");
            if (p.length < 2) return false;
            y[i] = Double.parseDouble(p[0]);
            x[i] = Double.parseDouble(p[1]);
        }
        boolean in = false;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            if ((y[i] > lat) != (y[j] > lat) && lon < (x[j] - x[i]) * (lat - y[i]) / (y[j] - y[i]) + x[i]) in = !in;
        }
        return in;
    }
}
