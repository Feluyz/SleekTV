package app.valerion.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.util.Log;
import android.view.WindowManager;

import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screensaver (Settings > Screen saver): Home as it looks with the lights down, without the list. Home's pictures,
 * its left shade and the dark veil, and the same clock, date and weather line (NClock) at the same place (owner
 * 2026-11-25: it still drew the old dock Home's clock). The picture is drawn once; a minute only redraws the clock.
 * The picture changes every 10 minutes with the same 2.4 s cross-fade. Any key wakes the projector as usual.
 */
public class HomeDream extends DreamService {
    private static final String TAG = "ValerionHome";
    private static final long SCENE_MS = 600_000L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private NUi ui;
    private NViews.Abs root;
    private NViews.Pic under, over;
    private NClock clockView;
    private NScene scene;
    private int sceneAt;
    private boolean live;

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { checkTime(); }
    };
    private final Runnable nextScene = this::nextScene;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        HomeWatch.ensureOn(this); // the screensaver starts this app too: a chance to put the Home button watcher back
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        live = true;
        Point size = new Point();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
        ui = new NUi(this, size.x, size.y);
        root = new NViews.Abs(this);
        root.setBackgroundColor(0xFF000000);
        under = pic(); over = pic();
        over.setAlpha(0);
        // Home's left shade (NList: the words stand on it) and its lights-down veil
        final Paint sp = new Paint();
        sp.setShader(new LinearGradient(0, 0, ui.w, 0, new int[] { NUi.argb(0.44f, 0, 0, 0), NUi.argb(0.20f, 0, 0, 0), 0 },
            new float[] { 0f, 0.26f, 0.46f }, Shader.TileMode.CLAMP));
        root.put(new NViews.Layer(this, c -> c.drawRect(0, 0, ui.w, ui.h, sp)), 0, 0, ui.w, ui.h);
        NViews.Layer dim = new NViews.Layer(this, c -> c.drawColor(0xFF000000));
        root.put(dim, 0, 0, ui.w, ui.h);
        dim.setAlpha(NCommon.DIM);
        clockView = new NClock(this, ui);
        root.put(clockView, 0, 0, ui.px(1000), ui.px(340));
        setContentView(root);
        sceneAt = (int) (Math.random() * NScene.SCENES.length);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_DATE_CHANGED);
        registerReceiver(tick, f);
        checkTime();
        load(sceneAt, false);
    }

    private NViews.Pic pic() { NViews.Pic p = new NViews.Pic(this); root.put(p, 0, 0, ui.w, ui.h); return p; }

    /** Draws scene i (or the next one that works) on the worker, then shows it (fading over the last one). */
    private void load(int i, boolean fade) {
        work.execute(() -> {
            for (int k = 0; k < NScene.SCENES.length; k++) {
                int at = (i + k) % NScene.SCENES.length;
                try {
                    NScene s = NScene.load(p -> getAssets().open("web/" + p), NScene.SCENES[at], ui.w);
                    NScene.Art art = s.render(ui);
                    s.keepGlassOnly();   // never drawn again: only its glass (the clock's frost) is used
                    main.post(() -> show(at, s, art, fade));
                    return;
                } catch (Exception | OutOfMemoryError e) { Log.e(TAG, "dream: scene " + NScene.SCENES[at].id, e); }
            }
        });
    }

    /** A scene change's fade at its end (or later, if it was cut short): the new picture alone. */
    private final Runnable settle = () -> {
        main.removeCallbacks(this.settle);
        if (scene != null) clockView.setFrost(scene.glass);
        if (over.get() == null) return;
        over.animate().cancel();
        under.set(over.get());
        over.setAlpha(0);
        over.set(null);
    };

    private void show(int at, NScene s, NScene.Art art, boolean fade) {
        if (!live) return;
        sceneAt = at;
        scene = s;
        if (fade) {
            over.set(art.flat);
            over.animate().alpha(1).setDuration(NUi.ms(2400)).setInterpolator(NUi.EASE_IN_OUT).withEndAction(settle);
            // and a little after it should have ended in any case: a fade cut short never runs its end action
            main.removeCallbacks(settle);
            main.postDelayed(settle, 2400 + 1200);
        } else { under.set(art.flat); clockView.setFrost(s.glass); }
        main.removeCallbacks(nextScene);
        main.postDelayed(nextScene, SCENE_MS);
    }

    private void nextScene() { if (live) load((sceneAt + 1) % NScene.SCENES.length, true); }

    /** The time, the date and Home's last weather reading (hidden when it is over 3 hours old, as on Home). */
    private void checkTime() {
        if (!live) return;
        Calendar now = Calendar.getInstance();
        clockView.setTime(NCommon.timeText(now));
        clockView.setDate(NCommon.dateText(now));
        NCommon.Weather w = NativeHome.lastWeather;
        boolean fresh = w != null && System.currentTimeMillis() - w.at <= NativeHome.WEATHER_KEEP;
        clockView.setWeather(fresh ? w : null);
        clockView.setWarning(fresh ? NativeHome.lastWarning : null);
    }

    @Override public void onDetachedFromWindow() {
        live = false;
        main.removeCallbacksAndMessages(null);
        try { unregisterReceiver(tick); } catch (IllegalArgumentException ignored) {}
        work.shutdownNow();
        super.onDetachedFromWindow();
    }
}
