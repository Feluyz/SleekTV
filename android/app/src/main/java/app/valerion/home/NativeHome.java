package app.valerion.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Home (the activity): the Home button watcher and HomeEntry open it. It owns the timers, the weather, the apps, the
 * inputs and Now playing, and hands them to its screen, NList. (The older dock and web Homes are in old-home-archive
 * since 2026-11-25; see home-launcher/android/ARCHITECTURE.md.)
 *
 * Time: the clock and the date follow Android's own clock events (every minute, a time or time zone change, a new
 * day) and are checked again whenever Home comes on screen, so they are never left behind after standby, a late
 * network time at power-on or a night off screen (the web Home kept yesterday's date until it restarted).
 * Off screen nothing is drawn or fetched; coming back catches up at once.
 */
public class NativeHome extends Activity implements NCommon.Host {
    private static final String TAG = "ValerionHome";
    static final double LAT = 59.437, LON = 24.7536;          // Tallinn (web CFG.weather)
    static final long WEATHER_EVERY = 30 * 60_000L, WEATHER_RETRY = 5 * 60_000L, WEATHER_KEEP = 3 * 3600_000L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();   // pictures (each NScene's own drawing)
    private final ExecutorService net = Executors.newSingleThreadExecutor();    // the weather (never holds up the clock)
    private HomeBridge bridge;
    private NUi ui;
    private NScreen home;
    private NScene scene;
    private int sceneAt;
    private long sceneSince;                  // elapsedRealtime when the scene went up
    private long sceneMs = 600_000L;          // a new picture every 10 minutes on screen
    private static final long SCENE_RETRY_MS = 60_000L;   // no picture could be drawn: the next try
    private boolean started, sceneLoading;
    private NCommon.Weather wx;
    /** Home's last weather reading and warning word, for the screensaver (HomeDream: same process, no request of its own). */
    static volatile NCommon.Weather lastWeather;
    static volatile String lastWarning;
    private Forecast forecast;                // the forecast screen's data, from the same request as wx
    private Warnings.Alert alert;             // the warning in force or the next one (Alert.NONE: none), null until the feed was read
    private long weatherTried;                // System.currentTimeMillis of the last try
    private long weatherDue;                  // when the next reading is due: 30 min after a good one, 5 after a failure
    private boolean weatherBusy;              // a request is on its way: the forecast screen says "loading", not "failed"

    private final NSound sound = new NSound();   // made while the scene is being drawn
    private boolean debuggable;


    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final long t0 = SystemClock.uptimeMillis();
        // the Home button watcher back on if something dropped it (Device Assistant's app closer stops this app, and
        // Android then takes a stopped app's watcher off its list: the owner could not get back to Home, 2026-11-09)
        HomeWatch.ensureOn(this);
        bridge = new HomeBridge(this);
        bridge.failed = why -> { if (home != null && !isDestroyed()) home.openFailed(why); };
        // test switches (other apps can send these: the activity is exported, as a Home must be): debug builds only
        debuggable = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debuggable && getIntent() != null) {
            int tour = getIntent().getIntExtra("sceneSeconds", 0);   // picture tour for tests: am start ... --ei sceneSeconds 15
            if (tour >= 5) sceneMs = tour * 1000L;
        }
        // the power-on rises from black (owner's pick 2026-11-09): the window stays black until the picture and its
        // clock are drawn (~0.5 s), so no bare photo shows first. If drawing fails, the start photo after all.
        bridge.pickStart();   // prefs only: the photo itself is decoded on the worker, and only if drawing fails
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
        // the first picture saved at the last run: it rises from black at once (first on the worker: before the apps)
        final String sid = bridge.startSceneId();
        if (sid != null) work.execute(() -> {
            java.io.File f = bridge.startFile(sid);
            final Bitmap b = f.isFile() ? android.graphics.BitmapFactory.decodeFile(f.getPath()) : null;
            if (b != null) main.post(() -> riseSaved(b));
        });
        sceneAt = Math.max(0, NScene.indexOf(String.valueOf(bridge.startSceneId())));
        Point size = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(size);
        ui = new NUi(this, size.x, size.y);
        // everything slow off the main thread: the apps and the first scene
        work.execute(() -> {
            final NData data = NData.fromBridge(bridge);
            String svg = "";
            try (InputStream in = getAssets().open("web/assets/playstation-logo.svg")) { svg = read(in, 1 << 20); } catch (IOException ignored) {}
            final String ps = svg;
            final Shown first = drawScene(sceneAt);
            final Drawable start = first == null ? bridge.startPhoto() : null;
            main.post(() -> {
                if (isDestroyed()) return;
                home = new NList(this, ui, data, ps, this);
                home.setSound(sound);
                setContentView(home.view());
                home.setTime(NCommon.timeText(Calendar.getInstance()));
                home.setDate(NCommon.dateText(Calendar.getInstance()));
                if (wx != null) home.setWeather(wx, false);
                if (forecast != null) home.setForecast(forecast, false);
                if (first != null) { show(first, false); home.boot(first.art); }
                else if (start != null) getWindow().setBackgroundDrawable(start);
                home.shown();   // the idle wait (lights down) starts now, not only after the first key
                Log.e(TAG, "native: on screen after " + (SystemClock.uptimeMillis() - t0) + " ms");
                main.postDelayed(() -> work.execute(this::saveNextStart), 20_000);
                main.postDelayed(this::setupAfterUpdate, 8_000);
            });
        });
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
    }

    /**
     * An app was installed, removed or switched on/off while Home lives (owner 2026-11-24: Spotify, installed with
     * Home running, was missing from All apps until Home restarted). All apps is read again, a moment later so a
     * burst of changes (an update is removed + added) is read once.
     */
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction()) && i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            if (i.getData() != null && getPackageName().equals(i.getData().getSchemeSpecificPart())) return;
            main.removeCallbacks(refreshApps);
            main.postDelayed(refreshApps, 1500);
        }
    };

    private final Runnable refreshApps = () -> {
        if (home == null || isDestroyed()) return;
        work.execute(() -> {
            NData fresh = NData.fromBridge(bridge);
            main.post(() -> { if (home != null && !isDestroyed()) home.appsChanged(fresh.all); });
        });
    };

    // ---------------- scenes ----------------

    private final NScene.Source assets = p -> getAssets().open("web/" + p);

    /** A scene and its picture, drawn on the worker thread. */
    private static final class Shown {
        final int at; final NScene s; final NScene.Art art;
        Shown(int at, NScene s, NScene.Art art) { this.at = at; this.s = s; this.art = art; }
    }

    /** Decodes scene i (or the next ones, if a file is broken) and draws it (no clock: NList draws its own). Worker thread. */
    private Shown drawScene(int i) {
        for (int k = 0; k < NScene.SCENES.length; k++) {
            int at = (i + k) % NScene.SCENES.length;
            NScene.Spec spec = NScene.SCENES[at];
            try {
                long t = SystemClock.uptimeMillis();
                NScene s = NScene.load(assets, spec, ui.w);
                NScene.Art art = s.render(ui, true);
                // the scene is never drawn again: only its glass is used (not when the cover copy failed: the Home
                // button's cover then falls back to the photo, which must stay)
                if (art.cover != null) s.keepGlassOnly();
                Log.e(TAG, "native: scene " + spec.id + " drawn in " + (SystemClock.uptimeMillis() - t) + " ms");
                return new Shown(at, s, art);
            } catch (Exception | OutOfMemoryError e) { Log.e(TAG, "native: scene " + spec.id, e); }
        }
        return null;
    }

    private void show(Shown sh, boolean fade) {
        boolean first = scene == null;
        sceneAt = sh.at;
        scene = sh.s;
        sceneSince = SystemClock.elapsedRealtime();
        home.showScene(sh.s, sh.art, fade);
        bridge.sceneNow(sh.art.cover != null ? sh.art.cover : sh.s.photo);   // the Home button's cover picture
        // the scene covers the whole window: no photo under it any more, only plain black (a clear, not a full-screen
        // picture on every frame). Not null: a window without a background can turn see-through, and the compositor
        // would then blend Google TV's home under ours on every frame
        main.removeCallbacks(nextScene);
        if (started) main.postDelayed(nextScene, sceneMs);
        checkTime();              // drawing took a moment: the minute may have turned meanwhile
    }

    private final Runnable nextScene = this::nextScene;

    private boolean risen;   // the saved first picture is the window's background (riseSaved)

    /**
     * The power-on is over and the scene is opaque: the saved picture under it goes (plain black: a clear, not a
     * full-screen picture on every frame; not null, a window without a background can turn see-through).
     */
    @Override public void powerOnDone() {
        if (!risen) return;
        risen = false;
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
    }

    /**
     * The saved first picture rises from black as the window's background, as the power-on's picture does; the
     * power-on then plays over it when the real scene is drawn (the same picture: nothing seems to change but the
     * clock, date and dock coming in). Only while nothing else is on the screen yet.
     */
    private void riseSaved(Bitmap b) {
        if (isDestroyed() || scene != null) return;
        risen = true;
        // also the Home button's cover until the first scene takes over (a fresh process has none yet)
        if (HomeWatch.picture == null) HomeWatch.picture = new android.graphics.drawable.BitmapDrawable(getResources(), b);
        final android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(getResources(), b);
        d.setAlpha(0);
        getWindow().setBackgroundDrawable(d);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(0, 255);
        a.setDuration(NUi.ms(3000));
        a.setInterpolator(NUi.GLIDE);
        a.addUpdateListener(v -> d.setAlpha((int) v.getAnimatedValue()));
        a.start();
    }

    /** Picks the next start's scene (any but this one) and saves its first picture, no clock (worker thread). */
    private void saveNextStart() {
        int n = NScene.SCENES.length;
        if (n < 2 || isDestroyed()) return;
        int k = (int) (Math.random() * (n - 1));
        if (k >= sceneAt) k++;
        NScene.Spec spec = NScene.SCENES[k];
        NScene s = null;
        try {
            s = NScene.load(assets, spec, ui.w);
            Bitmap b = s.renderPlain(ui);   // plain memory, no GPU copy: only to be saved
            java.io.File f = bridge.startFile(spec.id), tmp = new java.io.File(f.getPath() + ".tmp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) { b.compress(Bitmap.CompressFormat.JPEG, 92, out); }
            if (!tmp.renameTo(f)) { tmp.delete(); return; }
            java.io.File[] old = f.getParentFile().listFiles((dir, name) -> name.startsWith("start-") && !name.equals(f.getName()));
            if (old != null) for (java.io.File o : old) o.delete();
            bridge.setNextStart(spec.id);
            Log.e(TAG, "native: next start " + spec.id + " saved (" + (f.length() / 1024) + " KB)");
        } catch (Exception | OutOfMemoryError e) { Log.e(TAG, "native: next start " + spec.id + " " + e); }
        finally { if (s != null) s.release(); }   // ~40 MB of pictures, not left for the garbage collector
    }

    private void nextScene() {
        if (sceneLoading || home == null) return;
        sceneLoading = true;
        final int next = (sceneAt + 1) % NScene.SCENES.length;
        work.execute(() -> {
            final Shown sh = drawScene(next);
            main.post(() -> {
                sceneLoading = false;
                if (isDestroyed()) return;
                if (sh != null) show(sh, true);
                // no picture could be drawn (out of memory): try again later; the pictures stopped changing for good
                // before (2026-11-25 bug hunt)
                else if (started) main.postDelayed(nextScene, SCENE_RETRY_MS);
            });
        });
    }

    // ---------------- the clock and the date ----------------

    /** Android's clock events: every minute, the time or the time zone set (network time at power-on), a new day. */
    private final BroadcastReceiver clock = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { checkTime(); }
    };

    /** Makes the screen show the time and date as they are now (one place for it), and drops what has gone old. */
    private void checkTime() {
        if (home == null) return;
        Calendar now = Calendar.getInstance();
        home.setDate(NCommon.dateText(now));
        if (wx != null && System.currentTimeMillis() - wx.at > WEATHER_KEEP) { wx = null; home.setWeather(null, true); }
        // its start or its end passed between readings: the word comes or goes on time, not at the next reading
        if (alert != null && alert.active(System.currentTimeMillis()) != alertOn) showAlert();
        home.setTime(NCommon.timeText(now));
    }

    // ---------------- the weather (Open-Meteo) ----------------

    private final Runnable weatherNow = this::fetchWeather;

    /**
     * Every 30 minutes while Home is on screen (5 after a failure); when Home comes back, at once if one is due. One
     * request at a time.
     */
    private void fetchWeather() {
        main.removeCallbacks(weatherNow);
        if (weatherBusy) return;   // the one on its way schedules the next
        weatherTried = System.currentTimeMillis();
        weatherBusy = true;
        final boolean refresh = wx != null;
        net.execute(() -> {
            NCommon.Weather got = null;
            String json = null;
            try {
                // one request for Home's line and the forecast screen (2026-11-24), so the two never disagree
                URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON + Forecast.QUERY);
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setUseCaches(false);
                try (InputStream in = c.getInputStream()) { json = read(in, 256 * 1024); got = parseWeather(json, System.currentTimeMillis()); }
                finally { c.disconnect(); }
            } catch (Exception e) { Log.e(TAG, "native: weather " + e); }
            final NCommon.Weather w = got;
            // a refresh updates Home's line at once: the warnings feed and the air-quality host below may take seconds
            // (2026-11-25 review); the first reading waits for them, so the warning word comes with the line, not after
            if (w != null && refresh) main.post(() -> { if (!isDestroyed()) { wx = lastWeather = w; if (home != null) home.setWeather(w, true); } });
            final Warnings.Alert warned = Warnings.fetch(LAT, LON);
            Forecast fc = null;
            if (json != null) {
                String air = null;
                try {   // a second host: short timeouts, and the screen goes without it when it fails
                    HttpURLConnection c = (HttpURLConnection) new URL(Forecast.AIR + "&latitude=" + LAT + "&longitude=" + LON).openConnection();
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(4000);
                    c.setUseCaches(false);
                    try (InputStream in = c.getInputStream()) { air = read(in, 16 * 1024); } finally { c.disconnect(); }
                } catch (Exception e) { Log.w(TAG, "native: air quality " + e); }
                fc = Forecast.parse(json, air, System.currentTimeMillis());
            }
            final Forecast f = fc;
            main.post(() -> {
                weatherBusy = false;
                if (isDestroyed()) return;
                if (w != null && !refresh) { wx = lastWeather = w; if (home != null) home.setWeather(w, true); }   // an old one is hidden by checkTime
                if (warned != null) alert = warned;   // the feed failed: the last one known stays, until its end (checkTime)
                if (f != null) forecast = f;
                showAlert();
                long now = System.currentTimeMillis();
                weatherDue = now + (w != null ? WEATHER_EVERY : WEATHER_RETRY);
                if (started) main.postDelayed(weatherNow, weatherDue - now);
            });
        });
    }

    /**
     * Home's warning word and the forecast's sentence from the one alert known: shown from its start (an alert read
     * before it begins waits for it), gone once its end has passed.
     */
    private void showAlert() {
        long now = System.currentTimeMillis();
        if (alert != null && alert.over(now)) alert = Warnings.Alert.NONE;
        Warnings.Alert a = alert == null ? Warnings.Alert.NONE : alert;
        alertOn = a.active(now);
        String word = alertOn ? a.word : null, text = alertOn ? a.text : null;
        if (forecast != null) { forecast.warnWord = word; forecast.warnText = text; }
        lastWarning = word;
        if (home != null) { home.setWarning(word); home.setForecast(forecast, forecast == null && !weatherBusy); }
    }
    private boolean alertOn;   // the warning word is up (showAlert): checkTime compares it with the alert's own times

    /** Open-Meteo's "current" block, or null if it is not a reading. */
    static NCommon.Weather parseWeather(String json, long at) {
        try {
            JSONObject all = new JSONObject(json), cur = all.getJSONObject("current");
            double t = cur.getDouble("temperature_2m");
            if (Double.isNaN(t) || t < -90 || t > 70) return null;
            double hi = Double.NaN, lo = Double.NaN;   // today's high and low, when they came
            JSONObject d = all.optJSONObject("daily");
            if (d != null) {
                org.json.JSONArray mx = d.optJSONArray("temperature_2m_max"), mn = d.optJSONArray("temperature_2m_min");
                if (mx != null && mn != null && mx.length() > 0 && mn.length() > 0) { hi = mx.optDouble(0); lo = mn.optDouble(0); }
            }
            return new NCommon.Weather(t, cur.getInt("weather_code"), cur.optInt("is_day", 1), hi, lo, at);
        } catch (Exception e) { return null; }
    }

    private static String read(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) {
            o.write(b, 0, n);
            if (o.size() > max) throw new IOException("too long");
        }
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---------------- what the screen asks ----------------

    @Override public void open(NData.App app) {
        if (app.device()) bridge.openInput(app.inputId); else bridge.launch(app.pkg);
    }

    @Override public void appInfo(NData.App app) { bridge.openAppInfo(app.pkg); }

    /** The list was rearranged, or an app put on or taken off (prefs "dock": the saved order). */
    @Override public void dockChanged(java.util.List<NData.App> apps, boolean rebuild) {
        org.json.JSONArray j = new org.json.JSONArray();
        for (NData.App a : apps) j.put(a.pkg);
        bridge.saveDock(j.toString());
        // the list follows at once, so a second change starts from the first (2026-11-25 review: two quick hold-OKs in
        // All apps lost the first)
        if (rebuild && home != null) home.setDock(apps);
    }

    /** HDMI and other inputs with a device on them, and whether that device answers (TvInputManager). */
    @Override public java.util.List<NCommon.Input> inputs() {
        java.util.List<NCommon.Input> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(bridge.getInputs());
            java.util.Set<String> parents = bridge.inputParents();   // one read for every port (it opens Inputs)
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String id = o.getString("id"), sub = o.optString("sub", "");
                boolean ps = sub.toLowerCase(java.util.Locale.ROOT).matches(".*(ps5|ps4|playstation).*");
                out.add(new NCommon.Input(id, o.optString("label", id), sub, ps, bridge.inputOn(id), bridge.inputKnown(id, parents)));
            }
        } catch (Exception e) { Log.e(TAG, "native: inputs " + e); }
        return out;
    }

    @Override public void openInput(String id) { bridge.openInput(id); }
    @Override public void googleTv() { if (!bridge.openGoogleTvHome() && home != null) home.toast("Google TV's home is not there."); }

    /**
     * Settings > Close apps / Clear cache: the apps to go through, then a copy of this screen (the run's backdrop, so
     * Home seems to stay while Settings works behind it), then the Home button watcher does the rest (HomeClean).
     */
    @Override public void clean(int kind) {
        if (home == null) return;
        String icon = HomeClean.icon(kind);
        HomeWatch.ensureOn(this);
        if (!HomeWatch.isLive()) { home.cleanBack(null); home.banner(icon, "Not available now", "The Home button helper is off.", true); return; }
        // the apps (every launcher app's details) off the main thread: the remote stays quick
        work.execute(() -> {
            final java.util.List<HomeClean.Target> list = HomeClean.targets(this, kind);
            main.post(() -> { if (home != null && !isDestroyed()) cleanWith(kind, icon, list); });
        });
    }

    private void cleanWith(int kind, String icon, java.util.List<HomeClean.Target> list) {
        if (list.isEmpty()) { home.cleanBack(HomeClean.Result.nothing(kind)); return; }
        View decor = getWindow().getDecorView();
        android.graphics.Bitmap b = null;
        try { b = android.graphics.Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), android.graphics.Bitmap.Config.ARGB_8888); }
        catch (Throwable t) { Log.e(TAG, "clean: no picture " + t); }
        if (b == null) { if (!HomeWatch.clean(kind, list, null)) { home.cleanBack(null); home.toast("Not available now."); } return; }
        final android.graphics.Bitmap pic = b;
        android.view.PixelCopy.request(getWindow(), pic, r -> {
            boolean ok = r == android.view.PixelCopy.SUCCESS;
            if (!HomeWatch.clean(kind, list, ok ? pic : null)) {
                pic.recycle();
                if (home != null) { home.cleanBack(null); home.toast("Not available now."); }
            } else if (!ok) pic.recycle();
        }, main);
    }
    private boolean cleanBack;   // HomeClean brought Home back: keep the screen as its picture showed it
    @Override public void allSettings() { bridge.openSettings(); }

    /** The forecast screen opened: a fresh reading when the last is old (or none), at most once a minute. */
    @Override public void forecastWanted() {
        long now = System.currentTimeMillis();
        boolean old = forecast == null || now - forecast.at > WEATHER_EVERY + 5 * 60_000L;
        if (old && !weatherBusy && now - weatherTried > 60_000L) fetchWeather();
        else if (home != null) home.setForecast(forecast, forecast == null && !weatherBusy);
    }

    // ---------------- after a system update: the setup put back (owner 2026-11-24: "no button needed then") ----------------

    /**
     * Once after every system update (the build's fingerprint changed) the projector's setup is checked and what Home
     * may set itself is put back (NSetup). Only then: at every start it would undo the owner's own later changes.
     */
    private void setupAfterUpdate() {
        if (isDestroyed()) return;
        final android.content.SharedPreferences sp = getSharedPreferences("home", MODE_PRIVATE);
        final String fp = android.os.Build.FINGERPRINT;
        if (fp.equals(sp.getString("setupFor", ""))) return;
        work.execute(() -> {
            NSetup.Result r = NSetup.run(this);
            sp.edit().putString("setupFor", fp).apply();
            if (r.fixed == 0 && r.back.isEmpty() && !r.cannot) return;
            main.post(() -> { if (home != null && !isDestroyed()) home.banner(r.icon(), r.title(), r.sub(), true); });
        });
    }

    // ---------------- a console coming on: "PS5 Powered On" (owner 2026-11-24) ----------------

    private android.media.tv.TvInputManager.TvInputCallback inputCb;
    private final java.util.Map<String, Integer> inputState = new java.util.HashMap<>();
    private long inputsSince;
    private String pendingInput;

    /**
     * Watches the inputs while Home is on screen. Only a change from off/standby to on counts (not the first reading,
     * not a flicker: the new state must last 2 s), and only for a named console (the PS5 on HDMI).
     */
    private void watchInputs(boolean on) {
        android.media.tv.TvInputManager tim = (android.media.tv.TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (tim == null) return;
        if (!on) { main.removeCallbacks(inputOn); main.removeCallbacks(inputsChanged); if (inputCb != null) { tim.unregisterCallback(inputCb); inputCb = null; } return; }
        if (inputCb != null) return;
        inputState.clear();
        for (android.media.tv.TvInputInfo i : tim.getTvInputList()) {
            try { inputState.put(i.getId(), tim.getInputState(i.getId())); } catch (Exception ignored) {}
        }
        inputsSince = SystemClock.elapsedRealtime();
        inputCb = new android.media.tv.TvInputManager.TvInputCallback() {
            @Override public void onInputStateChanged(String id, int state) {
                Integer was = inputState.put(id, state);
                main.removeCallbacks(inputsChanged);   // an open Inputs screen shows the new dot (a burst read once)
                main.postDelayed(inputsChanged, 500);
                if (state != android.media.tv.TvInputManager.INPUT_STATE_CONNECTED) { main.removeCallbacks(inputOn); return; }
                if (was == null || was == android.media.tv.TvInputManager.INPUT_STATE_CONNECTED) return;
                if (SystemClock.elapsedRealtime() - inputsSince < 3000) return;
                pendingInput = id;
                main.removeCallbacks(inputOn);
                main.postDelayed(inputOn, 2000);
            }
        };
        tim.registerCallback(inputCb, main);
    }

    private final Runnable inputsChanged = () -> { if (home != null && started) home.inputsChanged(); };

    private final Runnable inputOn = () -> {
        String real = pendingInput;
        if (real == null || home == null || !started) return;
        Integer st = inputState.get(real);
        if (st == null || st != android.media.tv.TvInputManager.INPUT_STATE_CONNECTED) return;
        String id = bridge.inputIdOf(real);
        if (id == null) return;
        for (NCommon.Input in : inputs()) {
            if (!in.id.equals(id) || in.sub == null || in.sub.isEmpty()) continue;
            String low = in.sub.toLowerCase(java.util.Locale.ROOT);
            home.inputCameOn(id, low.contains("ps4") ? "PS4" : in.ps ? "PS5" : in.sub);
        }
    };

    // ---------------- Now playing ----------------

    private NowPlaying.Watch playing;

    private void watchPlaying(boolean on) {
        if (!on) { if (playing != null) { playing.stop(); playing = null; } return; }
        if (playing != null) return;
        playing = NowPlaying.watch(this, info -> { if (home != null && !isDestroyed()) home.setNowPlaying(info); });
    }

    // ---------------- coming and going ----------------

    @Override protected void onStart() {
        super.onStart();
        started = true;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_DATE_CHANGED);
        registerReceiver(clock, f);
        checkTime();
        // the scene's 10 minutes and the weather's 30 count only while Home is seen; overdue ones happen now
        // no scene yet: the first one is still being drawn (show() then takes this away) or drawing it failed (a retry)
        main.removeCallbacks(nextScene);
        main.postDelayed(nextScene, scene != null ? Math.max(1500, sceneMs - (SystemClock.elapsedRealtime() - sceneSince)) : SCENE_RETRY_MS);
        watchInputs(true);
        watchPlaying(true);
        long wdue = weatherDue - System.currentTimeMillis();
        if (wdue <= 0 || wx == null) fetchWeather(); else main.postDelayed(weatherNow, wdue);
    }

    @Override protected void onPause() {
        super.onPause();
        HomeWatch.homeResumed = false;
    }

    @Override protected void onStop() {
        super.onStop();
        started = false;
        try { unregisterReceiver(clock); } catch (IllegalArgumentException ignored) {}
        main.removeCallbacks(nextScene);
        main.removeCallbacks(weatherNow);
        watchInputs(false);
        watchPlaying(false);
        if (home != null) home.hidden();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (home == null) return;
        // tests: am start -n app.valerion.home/.NativeHome --ez launchDemo true plays the opening animation of the
        // focused app WITHOUT opening it (scripted tests never open apps), then Home comes back
        if (intent != null && intent.getBooleanExtra("fromClean", false)) { cleanBack = true; return; }
        // tests: am start -n app.valerion.home/.NativeHome --ez nextScene true changes the scene now (to test a scene
        // change that something cuts short); debug builds only
        if (debuggable && intent != null && intent.getBooleanExtra("nextScene", false)) { nextScene(); return; }
        // tests: --es demoNotice ps5|banner|toast shows that notice as it looks on the projector (debug builds only);
        // the PS5 one names an input that is not there, so an OK on it opens nothing
        String demo = debuggable && intent != null ? intent.getStringExtra("demoNotice") : null;
        if (demo != null) {
            if ("ps5".equals(demo)) home.inputCameOn("demo", "PS5");
            else if ("banner".equals(demo)) { HomeClean.Result r = new HomeClean.Result(HomeClean.CACHE, 9, 152_000_000L, false, "152 MB"); home.banner(r.icon(), r.title(), r.sub(), true); }
            else home.toast("Netflix is off Home.");
            return;
        }
        if (debuggable && intent != null && intent.getBooleanExtra("launchDemo", false)) home.launchDemo(); else home.home();
    }

    @Override protected void onResume() {
        super.onResume();
        HomeWatch.homeResumed = true;
        // the Home button watcher's cover goes once our next frame is on the screen; a Home that did not change draws
        // no new frame, so one is asked for (found 2026-11-10: the cover stayed 2.5 s, its time limit)
        View decor = getWindow().getDecorView();
        decor.getViewTreeObserver().registerFrameCommitCallback(HomeWatch::homeShown);
        decor.invalidate();
        hideBars();
        HomeWatch.endPass();   // back on our Home: a Settings > Google TV pass is over, however the owner came back
        if (home != null) home.resume();
        if (cleanBack) { cleanBack = false; if (home != null) home.cleanBack(HomeClean.takeResult()); }
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(packages); } catch (IllegalArgumentException ignored) {}
        main.removeCallbacksAndMessages(null);
        sound.release();
        work.shutdownNow();
        net.shutdownNow();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    /** No status or navigation bar over Home. */
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    // ---------------- the remote ----------------
    // OK and Back act on release, and only for a press that began here (Android's own key tracking): the release of
    // the OK that opened Home, or of a Back that closed an app on top of it, does nothing.

    /** A game controller's A and the number pad's Enter are OK; controller B and Escape are Back. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int same;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_NUMPAD_ENTER: same = KeyEvent.KEYCODE_DPAD_CENTER; break;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_ESCAPE: same = KeyEvent.KEYCODE_BACK; break;
            default: return super.dispatchKeyEvent(e);
        }
        return super.dispatchKeyEvent(new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), same, e.getRepeatCount(),
            e.getMetaState(), e.getDeviceId(), e.getScanCode(), e.getFlags(), e.getSource()));
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (home != null) home.arrow(k, e.getRepeatCount() > 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BACK:
                e.startTracking();
                return true;
            default: return super.onKeyDown(k, e);
        }
    }

    /** Holding OK: the app's menu (Move, Remove from Home, App info); the release then opens nothing. */
    @Override public boolean onKeyLongPress(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { if (home != null) home.hold(); return true; }
        return super.onKeyLongPress(k, e);
    }

    @Override public boolean onKeyUp(int k, KeyEvent e) {
        boolean mine = e.isTracking() && !e.isCanceled();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (mine && home != null) home.ok();
                return true;
            case KeyEvent.KEYCODE_BACK:
                // Home has nowhere to go back to (web back()): Back at the first app does nothing, never closes Home
                if (mine && home != null) home.back();
                return true;
            default: return super.onKeyUp(k, e);
        }
    }
}
