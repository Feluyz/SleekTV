package app.valerion.home;

import android.content.Context;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

import app.cash.paparazzi.Paparazzi;
import org.junit.Rule;
import org.junit.Test;

/**
 * The weather screen and Home's weather line in made-up weather (owner 2026-11-25: "try different situations as a
 * demo, so that all the data fits together; make test data"): a storm, a deep frost, a heat wave, snow at a low
 * chance, fog, and a reply with nothing in it. Built from the saved Tallinn reply with values changed, so the screen
 * reads them exactly as it reads Open-Meteo. Pictures: native-wxdemo-*.png. bash tools/test/paparazzi.sh WeatherDemoShots
 */
public class WeatherDemoShots {
    @Rule public Paparazzi paparazzi = Shots.paparazzi(1920, 1080);

    private static String res(String name) throws Exception {
        try (java.io.InputStream in = WeatherDemoShots.class.getClassLoader().getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** One made-up reply: the saved one (Wed 25 Nov 10:30) with these values. */
    static final class Scene {
        final JSONObject all, cur, hourly, daily;
        Scene() throws Exception {
            all = new JSONObject(res("forecast-tallinn-day.json"));
            cur = all.getJSONObject("current");
            hourly = all.getJSONObject("hourly");
            daily = all.getJSONObject("daily");
        }
        Scene now(String key, Object v) throws Exception { cur.put(key, v); return this; }
        /** Every hour (12) or day (10) the same value, or the values given one after another. */
        Scene hours(String key, Object... v) throws Exception { hourly.put(key, fill(12, v)); return this; }
        Scene days(String key, Object... v) throws Exception { daily.put(key, fill(10, v)); return this; }
        private static JSONArray fill(int n, Object[] v) {
            JSONArray a = new JSONArray();
            for (int i = 0; i < n; i++) a.put(v[Math.min(i, v.length - 1)]);
            return a;
        }
        String json() { return all.toString(); }
    }

    private static String air(int aqi) {
        return "{\"current\":{\"time\":\"2026-11-25T10:00\",\"european_aqi\":" + (aqi < 0 ? "null" : String.valueOf(aqi)) + "}}";
    }

    private static final long NOW = java.time.Instant.parse("2026-11-25T08:30:00Z").toEpochMilli();

    private void show(String name, Scene s, int aqi, String warnWord, String warnText) throws Exception {
        Forecast f = Forecast.parse(s.json(), aqi == Integer.MIN_VALUE ? null : air(aqi), NOW);
        org.junit.Assert.assertNotNull(name, f);
        f.warnWord = warnWord;
        f.warnText = warnText;
        NCommon.Weather w = NativeHome.parseWeather(s.json(), NOW);
        Context c = paparazzi.getContext();
        NList h = ListShots.screen(c, "darkpeak", 8, new WeatherShots.Recording());
        h.setWeather(w, false);
        h.setWarning(warnWord);
        h.setForecast(f, false);
        NativeShots.endAll(h);
        paparazzi.snapshot(h, "wxdemo-" + name + "-home");
        if (w == null) return;   // no line on Home: no way to the forecast either
        h.arrow(KeyEvent.KEYCODE_DPAD_UP, false);
        h.ok();
        NativeShots.endAll(h);
        paparazzi.snapshot(h, "wxdemo-" + name);
    }

    @Test public void storm() throws Exception {
        Scene s = new Scene()
            .now("temperature_2m", 1.4).now("apparent_temperature", -7.8).now("weather_code", 95).now("relative_humidity_2m", 97)
            .now("dew_point_2m", 1.0).now("wind_speed_10m", 21.6).now("wind_gusts_10m", 34.2).now("wind_direction_10m", 225)
            .now("pressure_msl", 981.4).now("visibility", 2400).now("precipitation", 4.1)
            .hours("precipitation_probability", 100, 100, 95, 90, 90, 85, 80, 70, 60, 40, 30, 20)
            .hours("weather_code", 95, 95, 65, 65, 63, 63, 61, 61, 3, 3, 3, 3)
            .hours("pressure_msl", 981.4, 980.2, 979.0, 977.5)
            .days("precipitation_sum", 28.4, 3.1, 0.0).days("precipitation_probability_max", 100, 70, 10)
            .days("weather_code", 95, 63, 3);
        show("storm", s, 12, "Wind", "Red warning for wind until Thu 14:00");
    }

    @Test public void deepFrost() throws Exception {
        Scene s = new Scene()
            .now("time", "2026-11-25T23:30").now("is_day", 0)
            .now("temperature_2m", -24.6).now("apparent_temperature", -33.2).now("weather_code", 0).now("relative_humidity_2m", 68)
            .now("dew_point_2m", -29.0).now("wind_speed_10m", 3.1).now("wind_gusts_10m", 5.2).now("wind_direction_10m", 10)
            .now("pressure_msl", 1048.6).now("visibility", 50000).now("uv_index", 0)
            .hours("time", "2026-11-25T23:00", "2026-11-26T00:00", "2026-11-26T01:00", "2026-11-26T02:00", "2026-11-26T03:00",
                "2026-11-26T04:00", "2026-11-26T05:00", "2026-11-26T06:00", "2026-11-26T07:00", "2026-11-26T08:00",
                "2026-11-26T09:00", "2026-11-26T10:00")
            .hours("temperature_2m", -24.6, -25.3, -26.1, -26.8, -27.4, -28.0, -28.5, -28.9, -29.2, -28.4, -26.9, -25.1)
            .hours("weather_code", 0).hours("precipitation_probability", 0).hours("pressure_msl", 1048.6, 1049.4, 1050.1, 1050.8)
            .days("temperature_2m_max", -18.2, -17.4, -19.9, -21.3, -16.0, -12.5, -9.8, -11.2, -14.6, -15.1)
            .days("temperature_2m_min", -29.4, -30.1, -31.8, -27.5, -24.2, -20.4, -18.9, -19.7, -22.3, -25.6)
            .days("precipitation_probability_max", 0).days("precipitation_sum", 0.0).days("weather_code", 0, 0, 1, 2, 3, 71, 73, 3, 2, 0);
        show("deepfrost", s, 85, "Cold", "Orange warning for low temperature until Sat 12:00");
    }

    @Test public void heatWave() throws Exception {
        Scene s = new Scene()
            .now("time", "2026-07-15T16:30").now("temperature_2m", 31.8).now("apparent_temperature", 35.4).now("weather_code", 1)
            .now("relative_humidity_2m", 44).now("dew_point_2m", 18.2).now("wind_speed_10m", 2.4).now("wind_gusts_10m", 6.0)
            .now("pressure_msl", 1012.0).now("uv_index", 9.2).now("visibility", 24000)
            .hours("time", "2026-07-15T16:00", "2026-07-15T17:00", "2026-07-15T18:00", "2026-07-15T19:00", "2026-07-15T20:00",
                "2026-07-15T21:00", "2026-07-15T22:00", "2026-07-15T23:00", "2026-07-16T00:00", "2026-07-16T01:00",
                "2026-07-16T02:00", "2026-07-16T03:00")
            .hours("temperature_2m", 31.8, 31.5, 30.4, 28.9, 26.7, 24.5, 22.8, 21.6, 20.9, 20.3, 19.8, 19.5)
            .hours("weather_code", 1, 1, 2, 2, 95, 95, 2, 1, 0, 0, 0, 0)
            .hours("precipitation_probability", 10, 15, 35, 55, 70, 60, 30, 10, 5, 0, 0, 0)
            .days("time", "2026-07-15", "2026-07-16", "2026-07-17", "2026-07-18", "2026-07-19", "2026-07-20", "2026-07-21",
                "2026-07-22", "2026-07-23", "2026-07-24")
            .days("temperature_2m_max", 33.1, 32.4, 30.2, 27.8, 26.5, 29.9, 31.2, 28.0, 24.6, 23.9)
            .days("temperature_2m_min", 19.4, 20.1, 18.8, 16.2, 15.0, 17.1, 18.9, 16.6, 13.9, 13.2)
            .days("weather_code", 95, 1, 2, 80, 61, 1, 0, 95, 3, 2).days("precipitation_probability_max", 75, 10, 20, 60, 80, 5, 0, 65, 30, 15)
            .days("precipitation_sum", 6.8, 0.0, 0.2, 3.4, 8.9, 0.0, 0.0, 12.5, 0.4, 0.0).days("uv_index_max", 9.4, 8.8, 7.1, 5.0)
            .days("sunrise", "2026-07-15T04:16", "2026-07-16T04:18").days("sunset", "2026-07-15T22:31", "2026-07-16T22:29")
            .days("daylight_duration", 65100.0, 64860.0);
        show("heatwave", s, 104, "Heat", "Yellow warning for high temperature until Fri 21:00");
    }

    @Test public void snowLowChance() throws Exception {
        Scene s = new Scene()
            .now("temperature_2m", -3.2).now("apparent_temperature", -8.4).now("weather_code", 73).now("visibility", 650)
            .now("precipitation", 0.6)
            .hours("weather_code", 73, 73, 71, 71, 3, 3, 3, 3, 3, 3, 3, 3).hours("precipitation_probability", 40, 35, 30, 25, 10, 5)
            .hours("temperature_2m", -3.2, -3.4, -3.7, -4.1)
            .days("weather_code", 73, 3, 71, 3).days("precipitation_sum", 6.2, 0.0, 1.1, 0.0)
            .days("precipitation_probability_max", 45, 10, 48, 5).days("temperature_2m_max", -1.2, -0.4, -2.0, 0.6)
            .days("temperature_2m_min", -6.8, -5.2, -7.9, -3.0);
        show("snow", s, 28, "Snow", "Yellow warning for snow until Wed 18:00");
    }

    @Test public void fog() throws Exception {
        Scene s = new Scene()
            .now("weather_code", 45).now("visibility", 180).now("relative_humidity_2m", 100).now("dew_point_2m", 1.6)
            .now("apparent_temperature", 0.9).hours("weather_code", 45, 45, 45, 48, 3);
        show("fog", s, 55, "Fog", "Yellow warning for fog until Wed 14:00");
    }

    @Test public void empty() throws Exception {
        Scene s = new Scene();
        for (String k : new String[] { "temperature_2m", "apparent_temperature", "relative_humidity_2m", "dew_point_2m", "weather_code",
            "wind_speed_10m", "wind_gusts_10m", "wind_direction_10m", "pressure_msl", "visibility", "uv_index", "precipitation" })
            s.now(k, JSONObject.NULL);
        s.all.remove("hourly");
        s.all.remove("daily");
        show("empty", s, -1, null, null);   // no temperature: no line on Home (it hides); the screen is not reachable
        // only the temperature: the line, and a screen of dashes
        s.now("temperature_2m", 2.0).now("weather_code", 3);
        show("sparse", s, Integer.MIN_VALUE, null, null);
    }
}
