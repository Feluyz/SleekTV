package app.valerion.home;

import java.util.List;

/**
 * What NativeHome asks of its screen (NList, the list Home, owner 2026-11-24). Kept as an interface so the picture
 * tests and NativeHome only see these calls.
 */
interface NScreen {
    void setSound(NSound s);
    android.view.View view();

    /** The time now ("HH:mm"), every minute. */
    void setTime(String hhmm);

    void showScene(NScene s, NScene.Art art, boolean fade);
    void boot(NScene.Art bare);
    void shown();
    void hidden();
    void resume();

    void setDate(String text);
    void setWeather(NCommon.Weather wx, boolean animate);
    /** A weather warning for home (MeteoAlarm) as one word, or null. */
    void setWarning(String word);
    /** The forecast screen's data, or null; failed: the last try could not read it. */
    void setForecast(Forecast f, boolean failed);
    /** What plays (NowPlaying), or null. */
    void setNowPlaying(NowPlaying.Info info);
    /** A console came on at an input (PS5): a notice; OK switches to it. */
    void inputCameOn(String inputId, String name);
    /** An input's state changed (a device on or off): an open Inputs screen reads them again. */
    void inputsChanged();

    void setDock(List<NData.App> apps);
    void appsChanged(List<NData.App> fresh);

    void arrow(int keyCode, boolean repeat);
    void ok();
    void hold();
    boolean back();
    void home();
    void launchDemo();

    void toast(String text);
    /** An app, input or Settings page did not open: Home back at once (not after its 4 s wait), and why. */
    void openFailed(String why);
    void banner(String icon, String title, String sub, boolean animate);
    void cleanBack(HomeClean.Result r);
}
