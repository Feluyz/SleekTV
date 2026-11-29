package app.valerion.home;

import android.content.Context;
import android.view.KeyEvent;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import app.cash.paparazzi.Paparazzi;
import org.junit.Rule;
import org.junit.Test;

/**
 * The new list Home (NList, owner 2026-11-24) drawn on this computer, to compare with the mockup
 * (home-launcher/build/design-2026-11-24/v-final.jpg): bash tools/test/paparazzi.sh ListShots
 */
public class ListShots {
    @Rule public Paparazzi paparazzi = Shots.paparazzi(1920, 1080);

    static NList screen(Context c, String scene, int apps) throws Exception { return screen(c, scene, apps, new NativeShots.TestHost()); }

    static NList screen(Context c, String scene, int apps, NCommon.Host host) throws Exception {
        NUi.gpuPictures = false;
        try { android.animation.ValueAnimator.class.getMethod("setDurationScale", float.class).invoke(null, 0f); } catch (Exception ignored) {}
        NUi ui = new NUi(c, 1920, 1080);
        String svg = new String(Files.readAllBytes(new File(NativeShots.WEB, "assets/playstation-logo.svg").toPath()), StandardCharsets.UTF_8);
        NData data = NativeShots.sampleData();
        NList h = new NList(c, ui, data, svg, host);
        List<NData.App> l = new ArrayList<>();
        for (NData.App a : data.all) if (a.inputId == null && l.size() < apps) l.add(a);
        h.setDock(l);
        NScene.Spec spec = NScene.spec(scene);
        for (NScene.Spec x : NScene.LIST) if (x.id.equals(scene)) spec = x;
        NScene s = NScene.load(p -> new FileInputStream(new File(NativeShots.WEB, p)), spec, 1920);
        h.showScene(s, s.render(ui), false);
        h.setTime("20:45");
        h.setDate("Tuesday 24 November");
        h.setWeather(new NCommon.Weather(7, 3, 1, 9, 3, 0), false);
        return h;
    }

    private void shot(NList h, String name) throws Exception {
        NativeShots.endAll(h);
        paparazzi.snapshot(h, "list-" + name);
    }

    @Test public void looks() throws Exception {
        Context c = paparazzi.getContext();
        NList h = screen(c, "darkpeak", 6);
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // Netflix, as in the mockup
        h.setWarning("Wind");
        h.setNowPlaying(new NowPlaying.Info("Quiet Hours", "Lowland", "Spotify", null, true, 60_000, 160_000,
            android.os.SystemClock.elapsedRealtime()));
        shot(h, "6-netflix-np-warn");

        h = screen(c, "greenforest", 9);
        for (int i = 0; i < 7; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        shot(h, "9-spotify");

        h = screen(c, "snowpeak", 1);
        shot(h, "1-app");

        h = screen(c, "snowpeak", 4);
        for (int i = 0; i < 6; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // to Settings
        h.arrow(KeyEvent.KEYCODE_DPAD_RIGHT, false);
        shot(h, "4-settings-focus");
        h.ok();
        shot(h, "4-settings-open");

        h = screen(c, "darkpeak", 6);
        h.inputCameOn("hdmi2", "PS5");
        shot(h, "ps5");

        h = screen(c, "greenforest", 6);
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        h.hold();
        shot(h, "ctx");
        h.ok();   // Move
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        shot(h, "move");

        h = screen(c, "greenforest", 6);
        h.setWeather(null, false);
        h.setTime("00:00");
        h.setDate("Wednesday 25 November");
        shot(h, "midnight-no-weather");
    }

    /** The projector's inputs as it lists them (2026-11-24): HDMI 3, HDMI 2, then HDMI 1 named PS5 (CEC device there). */
    static final class RealInputs extends NativeShots.TestHost {
        boolean psOn;
        RealInputs(boolean psOn) { this.psOn = psOn; }
        @Override public java.util.List<NCommon.Input> inputs() {
            return java.util.Arrays.asList(new NCommon.Input("hdmi4", "HDMI 3", "", false, false, false),
                new NCommon.Input("hdmi3", "HDMI 2", "", false, false, false),
                new NCommon.Input("hdmi2", "HDMI 1", "PS5", true, psOn, true));
        }
    }

    /** Settings, Inputs and All apps as a whole screen (owner's "C", chat 9; mockup panels.html?v=C). */
    @Test public void panels() throws Exception {
        Context c = paparazzi.getContext();
        NList h = screen(c, "greenforest", 8, new RealInputs(false));
        for (int i = 0; i < 10; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // Settings (Inputs, then Right)
        h.arrow(KeyEvent.KEYCODE_DPAD_RIGHT, false);
        h.ok();
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // Clear cache, as in the mockup
        shot(h, "panel-settings");

        h = screen(c, "greenforest", 8, new RealInputs(false));
        for (int i = 0; i < 10; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        h.ok();
        shot(h, "panel-inputs-ps5-off");
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        shot(h, "panel-inputs-hdmi2");

        h = screen(c, "greenforest", 8, new RealInputs(true));
        for (int i = 0; i < 10; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        h.ok();
        shot(h, "panel-inputs-ps5-on");

        h = screen(c, "greenforest", 8);
        for (int i = 0; i < 8; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // All apps
        h.ok();
        for (int i = 0; i < 4; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        shot(h, "panel-apps");
        for (int i = 0; i < 20; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // the last one (scrolls if long)
        shot(h, "panel-apps-end");
        h.back();
        shot(h, "panel-closed");

        // the hold-OK menu beside the name (mockup panels.html?p=ctx&v=R, no note)
        h = screen(c, "greenforest", 8);
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        h.hold();
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        shot(h, "panel-ctx");
        h.arrow(KeyEvent.KEYCODE_DPAD_LEFT, false);   // Left: back to the list
        shot(h, "panel-ctx-closed");
        for (int i = 0; i < 6; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // the last app: the menu stays on screen
        h.hold();
        shot(h, "panel-ctx-last");
    }

    /**
     * 2026-11-25 review: what used to stay old. The PS5 coming on while Inputs is open turns its dot green; an app that
     * does not open gives Home back at once (it stayed dark 4 s, and OK did nothing meanwhile).
     */
    @Test public void liveUpdates() throws Exception {
        Context c = paparazzi.getContext();
        RealInputs ins = new RealInputs(false);
        NList h = screen(c, "greenforest", 8, ins);
        for (int i = 0; i < 10; i++) h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
        h.ok();
        h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);   // HDMI 2 chosen; the PS5 (HDMI 1) is the first row
        ins.psOn = true;
        h.inputsChanged();
        java.lang.reflect.Field f = NList.class.getDeclaredField("stage");
        f.setAccessible(true);
        NStage st = (NStage) f.get(h);
        org.junit.Assert.assertEquals("inputs", st.kind);
        org.junit.Assert.assertEquals(1, st.at);                       // the chosen row stays
        org.junit.Assert.assertEquals(NStage.DOT_ON, st.rows.get(0).dot);   // the PS5's dot is green now
        shot(h, "panel-inputs-live");

        WeatherShots.Recording host = new WeatherShots.Recording();
        h = screen(c, "greenforest", 8, host);
        h.ok();                                        // YouTube: Home starts leaving
        h.openFailed("That app can't be opened.");     // the bridge's answer
        shot(h, "open-failed");                       // Home back with the reason
        h.ok();                                        // Home answers again at once
        org.junit.Assert.assertEquals(2, host.opened);
    }

    /**
     * 2026-11-25 bug hunt: an app removed from the projector leaves the saved list too, also from past the 9 shown
     * (it moved up onto Home when one was taken off, and opened nothing).
     */
    @Test public void removedAppLeavesSavedList() throws Exception {
        final List<List<NData.App>> saved = new ArrayList<>();
        NativeShots.TestHost host = new NativeShots.TestHost() {
            @Override public void dockChanged(List<NData.App> apps, boolean rebuild) { saved.add(new ArrayList<>(apps)); }
        };
        NList h = screen(paparazzi.getContext(), "greenforest", 9, host);
        NData data = NativeShots.sampleData();
        List<NData.App> ten = new ArrayList<>();
        for (NData.App a : data.all) if (a.inputId == null && ten.size() < 9) ten.add(a);
        NData.App gone = new NData.App("gone.app", "Gone", null, false);
        ten.add(gone);                                  // the 10th: saved, not shown
        h.setDock(ten);
        h.appsChanged(new ArrayList<>(data.all));       // "gone.app" is not installed any more
        org.junit.Assert.assertEquals(1, saved.size());
        org.junit.Assert.assertFalse(saved.get(0).contains(gone));
        org.junit.Assert.assertEquals(9, saved.get(0).size());
    }

    /** The list Home's own calm pictures (owner's picks 2026-11-24). */
    @Test public void pictures() throws Exception {
        Context c = paparazzi.getContext();
        for (NScene.Spec x : NScene.LIST) {
            NList h = screen(c, x.id, 6);
            h.arrow(KeyEvent.KEYCODE_DPAD_DOWN, false);
            shot(h, "pic-" + x.id);
        }
    }

    /** The hours from 00 to 23: the minutes must not move as the hour changes (tabular figures). */
    @Test public void hours() throws Exception {
        Context c = paparazzi.getContext();
        for (String t : new String[] { "00:00", "11:11", "19:58", "23:59" }) {
            NList h = screen(c, "alpenglow", 6);
            h.setTime(t);
            shot(h, "time-" + t.replace(":", ""));
        }
    }
}
