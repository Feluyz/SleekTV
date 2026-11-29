package app.valerion.home;

import android.content.Context;
import android.view.KeyEvent;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import app.cash.paparazzi.Paparazzi;
import org.junit.Rule;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * The weather screen (owner's F1 with Apple Weather's details, 2026-11-24) drawn from the real replies saved that
 * evening (src/test/resources), to compare with home-launcher/build/design-2026-11-24/panels/wx-full.png and wx-H.png.
 * Run: bash tools/test/paparazzi.sh WeatherShots
 */
public class WeatherShots {
    @Rule public Paparazzi paparazzi = Shots.paparazzi(1920, 1080);

    static String res(String name) throws Exception {
        try (InputStream in = WeatherShots.class.getResourceAsStream("/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static final long NOW = java.time.Instant.parse("2026-11-24T18:22:00Z").toEpochMilli();

    static Forecast tonight() throws Exception {
        Forecast f = Forecast.parse(res("forecast-tallinn-night.json"), res("air-tallinn.json"), NOW);
        assertNotNull(f);
        f.warnWord = "Ice";
        f.warnText = "Yellow warning for glazed ice until Thu 14:00";
        return f;
    }

    /** Counts what the remote made Home do: OK on the weather line must never open an app. */
    static final class Recording extends NativeShots.TestHost {
        int opened, wanted;
        // launch() marks the app at once and opens it 380 ms later (a timer the test does not run): count the mark
        @Override public void markOpened(String pkg) { opened++; }
        @Override public void open(NData.App app) {}
        @Override public void forecastWanted() { wanted++; }
    }

    private NList home(Context c, Recording host, Forecast f) throws Exception {
        NList h = ListShots.screen(c, "greenforest", 8, host);
        h.setWarning("Ice");
        h.setForecast(f, f == null);
        return h;
    }

    private void shot(NList h, String name) throws Exception {
        NativeShots.endAll(h);
        paparazzi.snapshot(h, "wx-" + name);
    }

    @Test public void warningSentence() throws Exception {
        Warnings.Alert got = Warnings.pick(res("meteoalarm-estonia.json"), NativeHome.LAT, NativeHome.LON, NOW);
        assertEquals("Ice", got.word);
        assertEquals("Yellow warning for glazed ice until Thu 14:00", got.text);
        // its end (Thu 14:00 Tallinn): in force before it, over from it (2026-11-25 review: an ended word stayed)
        long end = java.time.ZonedDateTime.of(2026, 11, 26, 14, 0, 0, 0, java.time.ZoneId.of("Europe/Tallinn")).toInstant().toEpochMilli();
        assertEquals(end, got.until);
        assertEquals(false, got.over(end - 1));
        assertEquals(true, got.over(end));
        // after its end the feed gives nothing for home
        assertEquals(Warnings.Alert.NONE, Warnings.pick(res("meteoalarm-estonia.json"), NativeHome.LAT, NativeHome.LON, end));
    }

    /**
     * 2026-11-25 bug hunt: an alert read before it begins waits and comes up at its own start (it came up to 30 min
     * late, at the next reading). The ice alert for home begins Tue 24 Nov 18:00 Tallinn (16:00 UTC).
     */
    @Test public void upcomingAlert() throws Exception {
        long start = java.time.Instant.parse("2026-11-24T16:00:00Z").toEpochMilli(), before = start - 3600_000L;
        Warnings.Alert a = Warnings.pick(res("meteoalarm-estonia.json"), NativeHome.LAT, NativeHome.LON, before);
        assertEquals("Ice", a.word);
        assertEquals(start, a.from);
        assertEquals(false, a.active(before));
        assertEquals(true, a.active(start));
        assertEquals(false, a.active(a.until));
        assertEquals(false, Warnings.Alert.NONE.active(before));
    }

    /** 2026-11-25 10:30: no day at 50 %, light snow from Monday: a chance, not "no rain" (owner). */
    @Test public void rainNote() throws Exception {
        Forecast f = Forecast.parse(res("forecast-tallinn-day.json"), null, NOW + 16 * 3600_000L);
        assertNotNull(f);
        assertEquals("Chance of snow from Mon.", f.nextRain);
        assertEquals("Next rain likely Wed.", tonight().nextRain);
    }

    /**
     * Today's rain chance counts only the hours still to come (2026-11-25: the daily maximum, 100 %, counted the hours
     * gone and stood beside "0 mm" and "No rain expected"). 10:30: the hours 10-21 of today, at most 43 %.
     */
    @Test public void todayRainChance() throws Exception {
        Forecast f = Forecast.parse(res("forecast-tallinn-day.json"), null, NOW + 16 * 3600_000L);
        assertEquals(43, f.days.get(0).pop);
        assertEquals(88, tonight().days.get(0).pop);       // 20:15: the hours 20-23 of today
        assertEquals(f.days.get(1).pop >= 0, true);         // the other days keep the daily maximum
    }

    @Test public void keys() throws Exception {
        Context c = paparazzi.getContext();
        Recording host = new Recording();
        NList h = home(c, host, tonight());
        h.arrow(KeyEvent.KEYCODE_DPAD_UP, false);   // to the weather line
        h.hold();                                    // no app menu from there
        h.ok();                                      // the forecast, not YouTube
        assertEquals(0, host.opened);
        assertEquals(1, host.wanted);
        h.back();                                    // the forecast closes
        h.back();                                    // the weather line gives the focus back to the first app
        NativeShots.endAll(h);
        h.ok();                                      // now OK opens the first app
        assertEquals(1, host.opened);
    }

    @Test public void looks() throws Exception {
        Context c = paparazzi.getContext();
        NList h = home(c, new Recording(), tonight());
        h.arrow(KeyEvent.KEYCODE_DPAD_UP, false);
        shot(h, "line-focus");
        h.dim();                                     // lights down: the line goes grey like the date (owner 2026-11-25)
        shot(h, "line-lightsdown");
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);  // the first key only brings the lights and the lit line back
        shot(h, "line-lightsup");
        h.ok();
        shot(h, "forecast");

        // by day: the sun tile shows the sunset; a missing value shows a dash; no air quality
        String day = res("forecast-tallinn-night.json").replaceFirst("\"current\":\\{\"time\":\"2026-11-24T20:15\"", "\"current\":{\"time\":\"2026-11-24T12:00\"")
            .replace("\"is_day\":0", "\"is_day\":1").replace("\"wind_speed_10m\":7.70", "\"wind_speed_10m\":null");
        Forecast f = Forecast.parse(day, null, NOW);
        h = home(c, new Recording(), f);
        h.setWarning(null);
        h.arrow(KeyEvent.KEYCODE_DPAD_UP, false);
        h.ok();
        shot(h, "forecast-day-gaps");

        h = home(c, new Recording(), null);
        h.arrow(KeyEvent.KEYCODE_DPAD_UP, false);
        h.ok();
        shot(h, "forecast-failed");
    }
}
