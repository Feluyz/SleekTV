package app.valerion.home;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The forecast screen's data (owner 2026-11-24: F1 "with as much as Apple Weather shows"; mockup
 * home-launcher/build/design-2026-11-24/forecast.html): read from the same Open-Meteo reply as Home's weather line (one
 * request every 30 minutes, so Home and the forecast never disagree) and Open-Meteo's air-quality reply. Every value
 * may be missing (Open-Meteo sends null now and then): it is NaN here and the screen shows a dash for it.
 */
final class Forecast {
    /** Home's weather request with everything the forecast needs (NativeHome adds latitude and longitude). */
    static final String QUERY = "&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,weather_code,"
        + "wind_speed_10m,wind_gusts_10m,wind_direction_10m,pressure_msl,visibility,uv_index,precipitation,is_day"
        + "&hourly=temperature_2m,weather_code,precipitation_probability,pressure_msl&forecast_hours=12"
        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,"
        + "uv_index_max,sunrise,sunset,daylight_duration&forecast_days=10&wind_speed_unit=ms&timezone=Europe%2FTallinn";
    static final String AIR = "https://air-quality-api.open-meteo.com/v1/air-quality?current=european_aqi&timezone=Europe%2FTallinn";

    static final class Hour {
        final String label, at; final int code; final double temp; final int pop;
        boolean day = true;   // its icon by day or by night (dayOrNight)
        Hour(String label, String at, int code, double temp, int pop) { this.label = label; this.at = at; this.code = code; this.temp = temp; this.pop = pop; }
    }

    static final class Day {
        final String label; final int code; final double hi, lo; final int pop;
        Day(String label, int code, double hi, double lo, int pop) { this.label = label; this.code = code; this.hi = hi; this.lo = lo; this.pop = pop; }
    }

    double temp, feels, humidity, dew, wind, gust, windFrom, pressure, visibilityKm, uv, uvMaxToday, hiToday, loToday, rainToday;
    int code = -1, aqi = -1;
    boolean day = true;
    String pressureTrend;                   // "Rising", "Falling", "Steady", or null
    final List<Hour> hours = new ArrayList<>();
    final List<Day> days = new ArrayList<>();
    String sunTitle, sunTime, sunNote;      // "Sunrise" 08:38 "Sunset 15:36 · 6 h 58 min of daylight."
    String summary = "";                    // "Rain likely until about 08:00. Wind gusts up to 13 m/s."
    String nextRain;                        // "Next rain likely Wed." / "No rain likely in the next 10 days."
    double moonAge = Double.NaN;            // days since the new moon
    String warnWord, warnText;              // set by NativeHome from the same alert as Home's warning
    long at;

    /** The Open-Meteo forecast reply and (or null) the air-quality reply. Null when the reply has no current block. */
    static Forecast parse(String json, String airJson, long now) {
        try {
            JSONObject all = new JSONObject(json), cur = all.optJSONObject("current");
            if (cur == null) return null;
            Forecast f = new Forecast();
            f.at = now;
            f.temp = num(cur, "temperature_2m");
            f.feels = num(cur, "apparent_temperature");
            f.humidity = num(cur, "relative_humidity_2m");
            f.dew = num(cur, "dew_point_2m");
            f.code = cur.isNull("weather_code") ? -1 : cur.optInt("weather_code", -1);
            f.wind = num(cur, "wind_speed_10m");
            f.gust = num(cur, "wind_gusts_10m");
            f.windFrom = num(cur, "wind_direction_10m");
            f.pressure = num(cur, "pressure_msl");
            double vis = num(cur, "visibility");
            f.visibilityKm = Double.isNaN(vis) ? Double.NaN : vis / 1000.0;
            f.uv = num(cur, "uv_index");
            f.day = cur.optInt("is_day", 1) == 1;
            int offset = all.optInt("utc_offset_seconds", 7200);
            LocalDateTime nowLocal = time(cur.optString("time", ""));
            if (nowLocal == null) nowLocal = LocalDateTime.ofEpochSecond(now / 1000, 0, ZoneOffset.ofTotalSeconds(offset));

            // today's rain chance from the hours still to come (2026-11-25: Open-Meteo's daily maximum counts the
            // hours gone too: "Today 96 %" beside "0 mm" and "No rain expected in the next 12 hours")
            int restPop = -1;
            String today = cur.optString("time", "");
            today = today.length() >= 10 ? today.substring(0, 10) : "";
            JSONObject h = all.optJSONObject("hourly");
            if (h != null) {
                JSONArray t = h.optJSONArray("time"), tt = h.optJSONArray("temperature_2m"), wc = h.optJSONArray("weather_code"),
                    pp = h.optJSONArray("precipitation_probability"), pr = h.optJSONArray("pressure_msl");
                int n = t == null ? 0 : Math.min(12, t.length());
                for (int i = 0; i < n; i++) {
                    String s = t.optString(i, "");
                    String label = i == 0 ? "Now" : s.length() >= 13 ? s.substring(11, 13) : "";
                    int pop = intAt(pp, i, -1);
                    f.hours.add(new Hour(label, s, intAt(wc, i, -1), at(tt, i), pop));
                    if (!today.isEmpty() && s.startsWith(today)) restPop = Math.max(restPop, pop);
                }
                double p0 = at(pr, 0), p3 = at(pr, 3);
                if (!Double.isNaN(p0) && !Double.isNaN(p3)) f.pressureTrend = p3 - p0 > 0.8 ? "Rising" : p0 - p3 > 0.8 ? "Falling" : "Steady";
            }

            JSONObject d = all.optJSONObject("daily");
            JSONArray rise = null, set = null, light = null, dates = null;
            if (d != null) {
                JSONArray t = d.optJSONArray("time"), wc = d.optJSONArray("weather_code"), hi = d.optJSONArray("temperature_2m_max"),
                    lo = d.optJSONArray("temperature_2m_min"), pp = d.optJSONArray("precipitation_probability_max");
                int n = t == null ? 0 : Math.min(10, t.length());
                for (int i = 0; i < n; i++) {
                    String label = "Today";
                    if (i > 0) {
                        try { label = LocalDate.parse(t.optString(i)).getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH); }
                        catch (Exception e) { label = ""; }
                    }
                    int pop = i == 0 && restPop >= 0 ? restPop : intAt(pp, i, -1);
                    f.days.add(new Day(label, intAt(wc, i, -1), at(hi, i), at(lo, i), pop));
                }
                f.hiToday = at(hi, 0);
                f.loToday = at(lo, 0);
                f.rainToday = at(d.optJSONArray("precipitation_sum"), 0);
                f.uvMaxToday = at(d.optJSONArray("uv_index_max"), 0);
                dates = t;
                rise = d.optJSONArray("sunrise");
                set = d.optJSONArray("sunset");
                light = d.optJSONArray("daylight_duration");
            } else {
                f.hiToday = f.loToday = f.rainToday = f.uvMaxToday = Double.NaN;
            }
            f.sun(nowLocal, rise, set, light);
            f.dayOrNight(dates, rise, set);
            f.sayHours();
            f.nextRain = nextRain(f.days);
            long epoch = nowLocal.toEpochSecond(ZoneOffset.ofTotalSeconds(offset)) * 1000L;
            f.moonAge = moonAge(epoch);
            if (airJson != null) {
                try {
                    JSONObject a = new JSONObject(airJson).optJSONObject("current");
                    if (a != null && !a.isNull("european_aqi")) f.aqi = (int) Math.round(a.optDouble("european_aqi", -1));
                } catch (Exception ignored) {}
            }
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    /** The sun tile: before sunrise today's sunrise; by day the sunset; after sunset tomorrow's sunrise. */
    private void sun(LocalDateTime now, JSONArray rise, JSONArray set, JSONArray light) {
        LocalDateTime r0 = time(str(rise, 0)), s0 = time(str(set, 0)), r1 = time(str(rise, 1)), s1 = time(str(set, 1));
        if (r0 == null || s0 == null) { sunTitle = "Sunrise"; sunTime = null; sunNote = ""; return; }
        if (now.isBefore(r0)) {
            sunTitle = "Sunrise"; sunTime = hm(r0); sunNote = "Sunset " + hm(s0) + daylight(at(light, 0));
        } else if (now.isBefore(s0) || r1 == null) {
            sunTitle = "Sunset"; sunTime = hm(s0); sunNote = r1 == null ? "" : "Sunrise tomorrow " + hm(r1) + ".";
        } else {
            sunTitle = "Sunrise"; sunTime = hm(r1); sunNote = s1 == null ? "" : "Sunset " + hm(s1) + daylight(at(light, 1));
        }
    }

    /**
     * Each hour's icon by day or by night, from that day's own sunrise and sunset (2026-11-25 weather demo: the hours
     * of a clear night showed a sun). An hour is day when its middle is between them; "Now" follows the big icon.
     */
    private void dayOrNight(JSONArray dates, JSONArray rise, JSONArray set) {
        for (int i = 0; i < hours.size(); i++) {
            Hour x = hours.get(i);
            if (i == 0) { x.day = day; continue; }
            LocalDateTime t = time(x.at);
            if (t == null || dates == null || x.at.length() < 10) continue;
            String date = x.at.substring(0, 10);
            for (int k = 0; k < dates.length(); k++) {
                if (!date.equals(dates.optString(k))) continue;
                LocalDateTime r = time(str(rise, k)), s = time(str(set, k)), mid = t.plusMinutes(30);
                if (r != null && s != null) x.day = !mid.isBefore(r) && mid.isBefore(s);
                break;
            }
        }
    }

    private static String daylight(double s) {
        if (Double.isNaN(s)) return ".";
        long m = Math.round(s / 60.0);
        return " · " + (m / 60) + " h " + (m % 60) + " min of daylight.";
    }

    /**
     * One sentence about the next hours, as Apple Weather's line over its hours: "likely" from a 50 % chance; below
     * that, when the hours' own icons show rain or snow, "possible" (2026-11-25 weather demo: "No rain expected" stood
     * over snow icons at 40 %).
     */
    private void sayHours() {
        StringBuilder b = new StringBuilder();
        if (!hours.isEmpty()) {
            boolean wetNow = hours.get(0).pop >= 50;
            int k = -1;
            for (int i = 0; i < hours.size(); i++) if ((hours.get(i).pop >= 50) != wetNow) { k = i; break; }
            if (wetNow) {
                String what = wetWord(hours.get(0).code);
                b.append(k < 0 ? what + " likely for the next 12 hours." : what + " likely until about " + hours.get(k).label + ":00.");
            } else if (k >= 0) {
                b.append(wetWord(hours.get(k).code)).append(" likely from about ").append(hours.get(k).label).append(":00.");
            } else {
                int a = -1, e = -1;   // the first hour whose icon is wet, and the first dry one after it
                for (int i = 0; i < hours.size(); i++) {
                    boolean wet = wet(hours.get(i).code);
                    if (a < 0 && wet) a = i; else if (a >= 0 && !wet) { e = i; break; }
                }
                if (a < 0) b.append("No rain expected in the next 12 hours.");
                else {
                    String what = wetWord(hours.get(a).code);
                    if (a > 0) b.append(what).append(" possible from about ").append(hours.get(a).label).append(":00.");
                    else b.append(e < 0 ? what + " possible for the next 12 hours." : what + " possible until about " + hours.get(e).label + ":00.");
                }
            }
        }
        if (!Double.isNaN(gust) && gust >= 10) b.append(b.length() > 0 ? " " : "").append("Wind gusts up to ").append(Math.round(gust)).append(" m/s.");
        summary = b.toString();
    }

    /**
     * The precipitation tile's note after "Today.": a day with a 50 % chance or more is "likely"; otherwise the first day
     * with a rain or snow icon is a "chance" (owner 2026-11-25: "no rain" beside drizzle icons read wrong).
     */
    static String nextRain(List<Day> days) {
        if (days.size() < 2) return null;   // no days ahead to speak of
        for (int i = 1; i < days.size(); i++) {
            Day x = days.get(i);
            if (x.pop >= 50) return "Next " + (snow(x.code) ? "snow" : "rain") + " likely " + x.label + ".";
        }
        for (int i = 1; i < days.size(); i++) {
            Day x = days.get(i);
            String k = x.code < 0 ? "" : NCommon.words(x.code)[1];
            if (k.equals("rain") || k.equals("snow")) return "Chance of " + (k.equals("snow") ? "snow" : "rain") + " from " + x.label + ".";
        }
        return "No rain likely in the next " + days.size() + " days.";
    }

    static boolean snow(int code) { return (code >= 71 && code <= 77) || code == 85 || code == 86; }

    /** Rain, snow, showers or thunder (WMO 51 and up; fog is 45-48). */
    static boolean wet(int code) { return code >= 51; }

    /** The word for wet weather of this kind, as the sentence's first word. */
    static String wetWord(int code) { return code >= 95 ? "Thunderstorms" : snow(code) ? "Snow" : "Rain"; }

    // ---------------- words for the tiles ----------------

    /** "3°", "–4°" (Onest has no U+2212 minus: the en dash stands in), "—" when missing. */
    static String deg(double t) {
        if (Double.isNaN(t)) return "—";
        long r = Math.round(t);
        return (r < 0 ? "–" + (-r) : String.valueOf(r)) + "°";
    }

    static String compass(double from) {
        if (Double.isNaN(from)) return "";
        String[] n = { "north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest" };
        return n[(int) Math.round(((from % 360) + 360) % 360 / 45.0) % 8];
    }

    static String uvWord(double uv) {
        if (Double.isNaN(uv)) return "";
        long u = Math.round(uv);
        return u <= 2 ? "Low" : u <= 5 ? "Moderate" : u <= 7 ? "High" : u <= 10 ? "Very high" : "Extreme";
    }

    /** The European AQI's own bands. */
    static String aqiWord(int a) {
        return a < 0 ? "" : a <= 20 ? "Good" : a <= 40 ? "Fair" : a <= 60 ? "Moderate" : a <= 80 ? "Poor" : a <= 100 ? "Very poor" : "Extremely poor";
    }

    /** On the rounded number the tile shows (7.9 km reads "8 km": a clear view); "Fog." only in fog (code 45, 48). */
    static String visibilityNote(double km, int code) {
        if (Double.isNaN(km)) return "";
        if (km >= 7.5) return "Clear view.";
        if (km >= 3.5) return "Good view.";
        boolean fog = code == 45 || code == 48;
        // 2026-11-25 weather demo: snow at 0.7 km read "Fog."
        return km >= 1 ? (fog ? "Mist." : "Hazy.") : fog ? "Fog." : "Poor view.";
    }

    String feelsNote() {
        if (Double.isNaN(feels) || Double.isNaN(temp)) return "";
        return feels < temp - 2 ? "Wind makes it feel colder." : feels > temp + 2 ? "Humidity makes it feel warmer." : "Similar to the actual temperature.";
    }

    static final double SYNODIC = 29.530588853;

    /** Days since the new moon (reference new moon 2000-01-06 18:14 UTC). */
    static double moonAge(long epochMs) {
        double days = (epochMs - 947182440000L) / 86400000.0;
        return ((days % SYNODIC) + SYNODIC) % SYNODIC;
    }

    static String moonName(double age) {
        if (Double.isNaN(age)) return "";
        String[] n = { "New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent" };
        return n[(int) Math.floor((age / SYNODIC * 8) + 0.5) % 8];
    }

    static String moonNote(double age) {
        if (Double.isNaN(age)) return "";
        double toFull = (SYNODIC / 2 - age + SYNODIC) % SYNODIC, toNew = SYNODIC - age;
        if (toFull < toNew && toFull >= 0.5) return "Full moon in " + Math.round(toFull) + (Math.round(toFull) == 1 ? " day." : " days.");
        return "New moon in " + Math.round(toNew) + (Math.round(toNew) == 1 ? " day." : " days.");
    }

    /** The week's coldest and warmest, for the bars (never the same two numbers). */
    double[] span() {
        double lo = Double.NaN, hi = Double.NaN;
        for (Day x : days) {
            if (!Double.isNaN(x.lo)) lo = Double.isNaN(lo) ? x.lo : Math.min(lo, x.lo);
            if (!Double.isNaN(x.hi)) hi = Double.isNaN(hi) ? x.hi : Math.max(hi, x.hi);
        }
        if (Double.isNaN(lo) || Double.isNaN(hi)) return null;
        if (hi - lo < 1) { hi += 0.5; lo -= 0.5; }
        return new double[] { lo, hi };
    }

    // ---------------- JSON helpers: null and missing are NaN ----------------

    private static double num(JSONObject o, String k) { return o.isNull(k) ? Double.NaN : o.optDouble(k, Double.NaN); }
    private static double at(JSONArray a, int i) { return a == null || i >= a.length() || a.isNull(i) ? Double.NaN : a.optDouble(i, Double.NaN); }
    private static int intAt(JSONArray a, int i, int none) { return a == null || i >= a.length() || a.isNull(i) ? none : (int) Math.round(a.optDouble(i, none)); }
    private static String str(JSONArray a, int i) { return a == null || i >= a.length() || a.isNull(i) ? "" : a.optString(i, ""); }
    private static LocalDateTime time(String s) { try { return s == null || s.isEmpty() ? null : LocalDateTime.parse(s); } catch (Exception e) { return null; } }
    private static String hm(LocalDateTime t) { return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute()); }
}
