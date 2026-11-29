package app.valerion.home;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Makes our Home the Home the remote opens, while Google TV's home (launcherx) stays enabled for the Google Home
 * lights panel and the remote's app buttons. Android always opens launcherx on Home (a system app with a higher
 * HOME priority), so this service steps in. The mode is set over ADB only (HomeSwitch: --es homeButton ...):
 *
 *  - "follow" (the projector's mode, and the default since 2026-11-25): no key filtering; Android's "homekey" word
 *    and launcherx's home screen coming up are covered at once with our current picture and our Home is brought
 *    forward. Held Volume keeps ramping.
 *  - "direct": the Home key itself is caught here and opens our Home at once. Cost on this board (Hisense hengshan,
 *    Google TV 12): while any service filters keys, a held Volume key steps once instead of ramping (the window
 *    policy takes volume keys inside the filter; see docs/DEVICE-NOTES.md). So filtering pauses
 *    for a few seconds after every volume change. Not used: keep "follow".
 *  - "off": does nothing; Google TV is Home.
 *
 * In every mode except "off" the window watch also covers the other ways Google TV's home appears (power-on, an app
 * that closes onto it), and it leaves the profile picker alone. Our app switches this service back on by itself
 * (ensureOn) whenever it runs, if it was granted WRITE_SECURE_SETTINGS: Device Assistant's Turbo mode force-stops
 * apps, and Android then drops a force-stopped app's accessibility service from the enabled list.
 * Turn it off for good: --es homeButton off (HomeSwitch), or see docs/TWEAKS.md.
 */
public class HomeWatch extends AccessibilityService {
    private static final String TAG = "ValerionHome";
    private static final String GTV = "com.google.android.apps.tv.launcherx";
    private static final String GTV_HOME = GTV + ".home.HomeActivity";
    static final String MODE_DIRECT = "direct", MODE_FOLLOW = "follow", MODE_OFF = "off";
    /**
     * How long to wait after Google TV's home appears before opening ours (the cover is up meanwhile). Google TV sends
     * its home window twice, ~150 ms apart; opening ours at the first one (0 ms, tried 2026-11-08) let Google TV come
     * back on top and the owner saw it. 160 also leaves the profile picker (~70 ms later) alone.
     */
    private static final long PICKER_WAIT_MS = 160;

    /** The picture on our Home right now (HomeBridge.sceneNow), used as the cover. */
    static volatile Drawable picture;
    /** Our Home is the resumed activity (NativeHome's onResume/onPause). */
    static volatile boolean homeResumed;

    /**
     * Settings > Google TV: the owner asked for Google TV's home, so the window watch leaves it alone until the next
     * Home press ("direct": the key; "follow": the next time Google TV's home comes up after 3 s, e.g. back from an
     * app). elapsedRealtime when it began, 0 = no pass.
     */
    private static volatile long googleTvPass;
    static void passGoogleTv() { googleTvPass = SystemClock.elapsedRealtime(); }
    static void endPass() { googleTvPass = 0; }

    private static HomeWatch live;
    static boolean isLive() { return live != null; }


    /**
     * Settings > Close apps / Clear cache run here (HomeClean). Main thread. False when this service is not running
     * or a run is still going (one at a time): the caller then keeps (frees) its picture and says so.
     */
    static boolean clean(int kind, java.util.List<HomeClean.Target> list, android.graphics.Bitmap homePicture) {
        HomeWatch w = live;
        if (w == null || (w.job != null && !w.job.finished)) return false;
        if (w.job != null) w.job.drop();
        w.job = new HomeClean(w, w.main, kind, list, homePicture);
        w.job.start();
        return true;
    }
    private HomeClean job;

    /** HomeClean is done: our Home back, told so (NativeHome shows the result and keeps its screen as it was). */
    void homeFromClean() { openHome(true); }

    private final Handler main = new Handler(Looper.getMainLooper());
    private View cover;
    private final Runnable drop = this::dropCover;
    private final Runnable redirect = this::openHome;
    private volatile boolean dreaming;
    private boolean homeDown;

    private final BroadcastReceiver dreams = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { dreaming = Intent.ACTION_DREAMING_STARTED.equals(i.getAction()); }
    };

    // "direct" and the volume: while keys are filtered this board steps a held Volume key only once. So when the
    // volume changes (the first press still goes through), filtering stops for VOLUME_FREE_MS after the last change:
    // a held key then ramps as usual, and a Home press in that time goes the "follow" way (cover, then our Home).
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final long VOLUME_FREE_MS = 8000;
    private boolean volumeFree;
    private final Runnable volumeDone = () -> { volumeFree = false; applyMode(); };
    private final BroadcastReceiver volume = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!MODE_DIRECT.equals(mode(c))) return;
            main.removeCallbacks(volumeDone);
            main.postDelayed(volumeDone, VOLUME_FREE_MS);
            if (!volumeFree) { volumeFree = true; applyMode(); }
        }
    };

    // ---------------- the mode, and switching the service on by itself ----------------

    /** The mode; "follow" when none was set (2026-11-25 bug hunt: it was "direct", whose key filter breaks Volume). */
    static String mode(Context c) {
        String m = prefs(c).getString("homeButton", MODE_FOLLOW);
        return MODE_DIRECT.equals(m) || MODE_OFF.equals(m) ? m : MODE_FOLLOW;
    }

    /** A mode set over ADB (HomeSwitch); anything unknown is "follow". */
    static void setMode(Context c, String m) {
        if (!MODE_DIRECT.equals(m) && !MODE_OFF.equals(m)) m = MODE_FOLLOW;
        prefs(c).edit().putString("homeButton", m).apply();
        Log.i(TAG, "home button " + m);
        ensureOn(c);
        HomeWatch w = live;
        if (w != null) w.main.post(w::applyMode);
    }

    /** True when this app may switch its own service on and off (pm grant ... WRITE_SECURE_SETTINGS). */
    static boolean canSwitch(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Puts this service in Android's enabled list (or takes it out for "off"), keeping any other service there.
     * Called when Home starts or resumes, on boot, after an update and from the screensaver. Cheap when nothing changes.
     */
    static void ensureOn(Context c) {
        if (!canSwitch(c)) return;
        try {
            boolean want = !MODE_OFF.equals(mode(c));
            ComponentName me = new ComponentName(c, HomeWatch.class);
            String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            StringBuilder keep = new StringBuilder();
            boolean there = false;
            if (list != null && !list.equals("null")) {
                for (String s : TextUtils.split(list, ":")) {
                    if (s.isEmpty()) continue;
                    if (me.equals(ComponentName.unflattenFromString(s))) { there = true; continue; }
                    if (keep.length() > 0) keep.append(':');
                    keep.append(s);
                }
            }
            if (want == there) {
                if (want && Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1)
                    Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
                return;
            }
            if (want) {
                if (keep.length() > 0) keep.append(':');
                keep.append(me.flattenToString());
            }
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, keep.toString());
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, keep.length() > 0 ? 1 : 0);
            Log.i(TAG, want ? "watch switched back on" : "watch switched off");
        } catch (Exception e) { Log.w(TAG, "ensureOn", e); }
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    // ---------------- the service ----------------

    @Override protected void onServiceConnected() {
        live = this;
        HomeClean.quiet(this, false);   // click sounds back on if a Close apps / Clear cache run never ended
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_DREAMING_STARTED);
        f.addAction(Intent.ACTION_DREAMING_STOPPED);
        registerReceiver(dreams, f);
        registerReceiver(volume, new IntentFilter(VOLUME_CHANGED));
        registerReceiver(homeKey, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
        applyMode();
        Log.i(TAG, "watch on, " + mode(this));
        bootProbe();
        // the main-thread meter only while measuring (adb: setprop log.tag.ValerionHome D, then reconnect the
        // service): otherwise it woke the projector 4 times a second all day, during films too. DEBUG, not INFO:
        // a tag's default level is INFO, so an INFO check would be true on a normal device.
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            meterThread = new android.os.HandlerThread("home-meter");
            meterThread.start();
            meter = new Handler(meterThread.getLooper());
            meter.post(tick);
        }
    }

    /**
     * Android's own word that the Home button was pressed: ACTION_CLOSE_SYSTEM_DIALOGS with reason "homekey", sent by
     * the window policy just before it opens Google TV's home (seen on the projector 2026-11-10: delivered within
     * 1 ms). It lets "follow" react as fast as "direct" WITHOUT filtering keys, and key filtering is what breaks the
     * Volume keys on this board (one step a press, sometimes none: docs/DEVICE-NOTES.md). So:
     * our picture over whatever is in front and our Home started at once, before Google TV's home has drawn.
     * In "direct" a real press never gets here (the key filter takes it first); an injected one does.
     */
    private final BroadcastReceiver homeKey = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!"homekey".equals(i.getStringExtra("reason")) || MODE_OFF.equals(mode(HomeWatch.this))) return;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (dreaming || (pm != null && !pm.isInteractive())) return;   // waking up: the window watch sends it on
            endPass();   // Home from Google TV's home (Settings > Google TV): ours again
            if (job != null && !job.finished) job.finish(true, false);   // Home during Close apps: it stops
            // from an app: our picture first. From our own Home: no cover (it has no clock or dock: it would blink)
            if (!homeResumed) showCover();
            main.removeCallbacks(redirect);
            homeKeyAt = SystemClock.uptimeMillis();
            openHome();
        }
    };
    private long homeKeyAt;   // uptime of the last Home press handled here

    @Override public boolean onUnbind(Intent i) {
        if (live == this) live = null;
        try { unregisterReceiver(homeKey); } catch (IllegalArgumentException ignored) {}
        try { unregisterReceiver(dreams); } catch (IllegalArgumentException ignored) {}
        try { unregisterReceiver(volume); } catch (IllegalArgumentException ignored) {}
        main.removeCallbacks(volumeDone);
        main.removeCallbacks(redirect);
        if (meterThread != null) { meter = null; meterThread.quitSafely(); meterThread = null; }
        dropCover();
        if (job != null) { job.finish(true, false); job.drop(); job = null; }
        return super.onUnbind(i);
    }

    /** Key filtering only in "direct", and not just after a volume change: it is what costs the held-volume ramp. */
    private void applyMode() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        boolean filter = MODE_DIRECT.equals(mode(this)) && !volumeFree;
        int flags = filter ? info.flags | AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
                           : info.flags & ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        if (flags != info.flags) { info.flags = flags; setServiceInfo(info); }
    }

    /**
     * This app was just updated (HomeBoot): the update stopped the watcher too, so it missed Google TV's home coming
     * up (found 2026-11-10: Google TV's home stayed after an install). Home is brought forward once, now if the
     * watcher is already back, else as soon as it connects. Updates only come from our own installs.
     */
    static void afterUpdate(Context c) {
        if (MODE_OFF.equals(mode(c))) return;   // the watcher is off: Google TV is Home, leave it
        HomeWatch w = live;
        if (w != null) { w.main.post(w::bringForward); return; }
        prefs(c).edit().putBoolean("updated", true).apply();
    }

    /**
     * Google TV's home is up and ours is not (after a power-on Android starts it before this service may run; an
     * update stops ours): our cover over it at once, until our Home's first frame, and our Home a moment later
     * (2026-11-10: without the cover Google TV showed 2.4 s longer while our Home started).
     */
    private void bringForward() {
        if (!homeResumed) showCover(5000);
        main.removeCallbacks(redirect);
        main.postDelayed(redirect, 400);
    }

    /**
     * After a power-on Google TV's home is usually up before this service is bound, so no window change comes:
     * once per boot, in the first minutes, bring our Home forward (and once after an update of this app).
     */
    private void bootProbe() {
        if (prefs(this).getBoolean("updated", false)) {
            prefs(this).edit().putBoolean("updated", false).apply();
            if (!MODE_OFF.equals(mode(this))) { bringForward(); return; }
        }
        if (MODE_OFF.equals(mode(this)) || SystemClock.elapsedRealtime() > 4 * 60_000L) return;
        int boots = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        if (boots < 0 || prefs(this).getInt("watchBoot", -2) == boots) return;
        prefs(this).edit().putInt("watchBoot", boots).apply();
        Log.i(TAG, "boot: Home forward");
        bringForward();
    }

    // ---------------- a meter for "the remote feels laggy" (read: dumpsys activity service app.valerion.home) ------
    // How late each key reaches this service (Android holds the key until we answer, up to 0.5 s), and when this
    // app's main thread, which answers the keys, was busy. Counts only; no key is kept beyond its code.
    private long keyCount, slowKeys, maxLag;
    private final java.util.ArrayDeque<String> slowList = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<String> stallList = new java.util.ArrayDeque<>();
    private long stallCount;
    private android.os.HandlerThread meterThread;
    private Handler meter;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            final long sent = SystemClock.uptimeMillis();
            main.post(() -> {
                long d = SystemClock.uptimeMillis() - sent;
                if (d > 100) note(stallList, "main busy " + d + " ms");
                if (d > 100) stallCount++;
            });
            if (meter != null) meter.postDelayed(this, 250);
        }
    };

    private static synchronized void note(java.util.ArrayDeque<String> list, String what) {
        list.addLast(new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT).format(new java.util.Date()) + " " + what);
        while (list.size() > 40) list.removeFirst();
    }

    @Override protected void dump(java.io.FileDescriptor fd, java.io.PrintWriter pw, String[] args) {
        pw.println("mode=" + mode(this) + " volumeFree=" + volumeFree + " homeResumed=" + homeResumed);
        pw.println("keys=" + keyCount + " slow(>60ms)=" + slowKeys + " maxLag=" + maxLag + "ms mainStalls(>100ms)=" + stallCount);
        synchronized (HomeWatch.class) {
            pw.println("-- slow keys"); for (String s : slowList) pw.println(s);
            pw.println("-- main thread busy"); for (String s : stallList) pw.println(s);
        }
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        long lag = SystemClock.uptimeMillis() - e.getEventTime();
        keyCount++;
        if (lag > maxLag) maxLag = lag;
        // which key only for the remote's own keys: this service sees every key, a keyboard's typing too, and keeps
        // no record of what was typed (no key codes in the log at all)
        if (lag > 60) { slowKeys++; note(slowList, "key " + (remoteKey(e.getKeyCode()) ? String.valueOf(e.getKeyCode()) : "other") + (e.getAction() == KeyEvent.ACTION_DOWN ? " down" : " up") + " r" + e.getRepeatCount() + " late " + lag + " ms"); }
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME || !MODE_DIRECT.equals(mode(this))) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) endPass();   // Home from Google TV's home: ours again
        // asleep or the screensaver is on: let Android wake it as usual (Google TV's home then comes up and the
        // window watch below sends it on)
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            homeDown = !dreaming && (pm == null || pm.isInteractive());
            if (homeDown && e.getRepeatCount() == 0) main.post(() -> {
                // our picture over the app at once, until our Home has drawn its first frame back
                if (!homeResumed) showCover();
                openHome();
            });
            return homeDown;
        }
        boolean mine = homeDown; // the up goes where its down went
        if (e.getAction() == KeyEvent.ACTION_UP) homeDown = false;
        return mine;
    }

    private static boolean remoteKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_HOME: case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE: case KeyEvent.KEYCODE_POWER: case KeyEvent.KEYCODE_SETTINGS:
                return true;
            default: return false;
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence p = e.getPackageName(), c = e.getClassName();
        // which app's window came up only while debugging (setprop log.tag.ValerionHome D): not a record of every app
        // opened all day in the system log (2026-11-25 review)
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "window " + p + " / " + c);
        if (p == null || c == null || !GTV.contentEquals(p) || MODE_OFF.equals(mode(this))) return;
        String cls = c.toString();
        long pass = googleTvPass;
        if (pass != 0) {
            // Google TV's home on purpose (Settings > Google TV): leave it, until in "follow" it comes up again later
            boolean later = MODE_FOLLOW.equals(mode(this)) && SystemClock.elapsedRealtime() - pass > 3000
                && (GTV_HOME.equals(cls) || cls.endsWith(".home.VanillaModeHomeActivity"));
            if (!later) return;
            endPass();
        }
        if ("android.widget.FrameLayout".equals(cls)) {
            // Google TV's home window, ~20-30 ms before it says which screen it is: our picture over it already.
            // Not when our Home is the one in front (Google TV sends one of these after our Home is back), and gone
            // again soon if no home screen follows.
            if (homeResumed || cover != null) return;
            showCover();
            main.removeCallbacks(drop);
            main.postDelayed(drop, 400);
        } else if (GTV_HOME.equals(cls)) {
            // the Home press was handled already (homeKey) and our Home is back in front: Google TV's late word
            // about its own home must not put the cover over ours again
            if (homeResumed && SystemClock.uptimeMillis() - homeKeyAt < 2000) return;
            // Google TV's home came up: our picture over it now, our Home a moment later unless a picker follows
            showCover();
            main.removeCallbacks(redirect);
            main.postDelayed(redirect, PICKER_WAIT_MS);
        } else if (cls.contains(".profile.") || cls.contains("Account") || cls.contains("Verification")) {
            // the profile button opens Google TV's home and then its profile picker: leave the picker alone
            main.removeCallbacks(redirect);
            dropCover();
        }
    }

    @Override public void onInterrupt() {}

    private void openHome() { openHome(false); }

    private void openHome(boolean fromClean) {
        // CATEGORY_HOME: Android keeps our Home in its home task, above Google TV's, which shows no Google TV in
        // between (a LAUNCHER start, tried 2026-11-08, put it in an app task and the owner saw Google TV again).
        // Every other start goes through HomeEntry with the same category, so there is only ever one Home.
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(this, NativeHome.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (fromClean) i.putExtra("fromClean", true);
        try { startActivity(i); } catch (Exception ex) { Log.w(TAG, "home", ex); dropCover(); if (fromClean && job != null) job.drop(); }
    }

    /** Our Home has drawn a new frame (the page says so): take the cover away a moment later. */
    static void homeShown() {
        HomeWatch w = live;
        if (w != null) w.main.post(() -> {
            w.main.removeCallbacks(w.drop);
            w.main.postDelayed(w.drop, 60);
            HomeClean j = w.job;
            if (j != null && j.finished) w.main.postDelayed(j::drop, 80);
        });
    }

    private void showCover() { showCover(2500); }

    /** Our picture (black before Home has drawn one) over the screen, for at most maxMs. */
    private void showCover(long maxMs) {
        main.removeCallbacks(drop);
        main.postDelayed(drop, maxMs); // never left up, whatever happens
        if (cover != null) return;
        View v = new View(this);
        Drawable d = picture;
        if (d != null) v.setBackground(d); else v.setBackgroundColor(0xFF000000);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE);
        lp.windowAnimations = 0;
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, lp); cover = v; }
        catch (Exception ex) { Log.w(TAG, "cover", ex); }
    }

    private void dropCover() {
        main.removeCallbacks(drop);
        if (cover == null) return;
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(cover); } catch (Exception ignored) {}
        cover = null;
    }
}
