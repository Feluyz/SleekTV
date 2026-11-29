package app.valerion.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.Formatter;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Settings > Close apps and Clear cache (owner 2026-11-10: "close every open app, also YouTube, also apps I install
 * later"). On this board an ordinary app cannot do either itself: ActivityManagerService.killBackgroundProcesses
 * kills only the caller's own package (read from the projector's services.jar), clearing other apps' caches is a
 * system permission, and Device Assistant's cleaners skip the preinstalled apps (YouTube, Netflix...) while they
 * force-stop this Home. So, as Cleanify and TDUK App Killer do, the Home button watcher (an accessibility service)
 * opens each app's page in Android's Settings and presses its "Force stop" or "Clear cache" row and then the confirm
 * page's OK, all behind a picture of Home with a small progress card (owner: "a small progress bar, then a final
 * confirm").
 *
 * Safety: it presses only that one row, found by Settings' own words, on the page of the app it opened (the page
 * shows the package name), and only the OK of a confirm page titled with that row's words. Anything else and it goes
 * to the next app; two misses in a row and it stops. While it runs its window has the remote's keys, so no key can
 * land in Settings (Back stops it; Volume and Home work as always).
 */
final class HomeClean {
    static final int CLOSE = 0, CACHE = 1;
    private static final String TAG = "ValerionHome", SETTINGS = "com.android.tv.settings";
    private static final long POLL_MS = 100, PAGE_MS = 5000, CONFIRM_MS = 3000, BACK_MS = 3000, EMPTY_BYTES = 16384;

    /** One app to go through. */
    static final class Target {
        final String pkg, label;
        Target(String pkg, String label) { this.pkg = pkg; this.label = label; }
    }

    /** What happened, for Home's banner once it is back (the same words as the card's last ones). */
    static final class Result {
        final int kind, count;
        final long bytes;
        final boolean stopped;
        final String freed;   // the bytes as the projector writes sizes ("152 MB")
        Result(int kind, int count, long bytes, boolean stopped, String freed) {
            this.kind = kind; this.count = count; this.bytes = bytes; this.stopped = stopped; this.freed = freed;
        }
        // the last words with a check mark (owner: "a final confirm"); a stop or nothing to do keeps the tile's icon
        String icon() { return count > 0 && !stopped ? NSvg.CHECK : HomeClean.icon(kind); }

        /** A run with nothing to go through (no app open, no cache to clear): the same words a run ends with. */
        static Result nothing(int kind) { return new Result(kind, 0, 0, false, ""); }
        String title() {
            if (stopped) return "Stopped";
            if (kind == CACHE) return "Cache cleared";
            if (count == 0) return "No apps were open";
            return count == 1 ? "1 App closed" : count + " Apps closed";   // "Apps" with a capital, as "Cache" (owner 2026-11-25)
        }
        String sub() {
            if (stopped) {
                if (count == 0) return "Nothing was changed.";
                return (count == 1 ? "1 App " : count + " Apps ") + (kind == CLOSE ? "closed first." : "cleared first.");
            }
            // no filler line under a title that says it all (owner 2026-11-25: fewer grey words); the card shows the title alone
            if (kind == CLOSE) return "";
            if (bytes > 0) return freed + " freed";
            return count == 0 ? "" : (count == 1 ? "1 App cleared" : count + " Apps cleared");
        }
    }

    /** The tile's icon for a kind of run (Settings > Close apps / Clear cache). */
    static String icon(int kind) { return kind == CLOSE ? NSvg.CLOSE_APPS : NSvg.CLEAR_CACHE; }

    private static volatile Result result;
    /** The last run's result, once (NativeHome shows it when it is back). */
    static Result takeResult() { Result r = result; result = null; return r; }

    /**
     * The apps to go through: every installed or updated app with an icon (so apps installed later are in it by
     * themselves) except this Home, the projector's own parts and Google TV's (HomeBridge.keep). Close apps leaves out apps that are stopped
     * already (Android marks a force-stopped app until it is opened again).
     */
    static List<Target> targets(Context c, int kind) {
        PackageManager pm = c.getPackageManager();
        Set<String> seen = new HashSet<>();
        List<Target> out = new ArrayList<>();
        for (String cat : new String[] { Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER }) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = ri.activityInfo.packageName;
                if (!seen.add(p) || HomeBridge.keep(p)) continue;
                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                // only apps installed or updated by the owner or the store (/data/app): the projector's own parts
                // live in /system_ext and have icons too (its sound system and network control were stopped once,
                // 2026-11-10, before this rule)
                if (ai.sourceDir == null || !ai.sourceDir.startsWith("/data/")) continue;
                if (kind == CLOSE && (ai.flags & ApplicationInfo.FLAG_STOPPED) != 0) continue;
                out.add(new Target(p, String.valueOf(ai.loadLabel(pm))));
            }
        }
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    // ---------------- one run ----------------

    private final HomeWatch svc;
    private final Handler main;
    private final int kind;
    private final List<Target> list;
    private final NUi ui;
    private final String rowText;
    private final Set<String> okTexts = new HashSet<>(), cancelTexts = new HashSet<>();
    private Screen screen;
    private Bitmap snap;

    private int at = -1, done, misses, scrolls;
    private long bytes, rowBytes, stepSince;
    private int step;   // 1 the app's page, 2 its confirm page, 3 back on the app's page
    boolean finished;

    HomeClean(HomeWatch svc, Handler main, int kind, List<Target> list, Bitmap snap) {
        this.svc = svc;
        this.main = main;
        this.kind = kind;
        this.list = list;
        this.snap = snap;
        Point size = new Point();
        ((WindowManager) svc.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
        ui = new NUi(svc, size.x, size.y);
        Resources r = null;
        try { r = svc.getPackageManager().getResourcesForApplication(SETTINGS); } catch (Exception ignored) {}
        rowText = settingsText(r, kind == CLOSE ? "device_apps_app_management_force_stop" : "device_apps_app_management_clear_cache",
            kind == CLOSE ? "Force stop" : "Clear cache");
        okTexts.add(Resources.getSystem().getString(android.R.string.ok));
        okTexts.add(settingsText(r, "okay", "OK"));
        okTexts.add(settingsText(r, "settings_ok", "OK"));
        cancelTexts.add(Resources.getSystem().getString(android.R.string.cancel));
        cancelTexts.add(settingsText(r, "cancel", "Cancel"));
        cancelTexts.add(settingsText(r, "settings_cancel", "Cancel"));
    }

    /** One of Settings' own words (so a changed language still matches), else the English one. */
    private static String settingsText(Resources r, String name, String english) {
        if (r == null) return english;
        try {
            int id = r.getIdentifier(name, "string", SETTINGS);
            if (id != 0) return r.getString(id).trim();
        } catch (Exception ignored) {}
        return english;
    }

    void start() {
        Log.e(TAG, "clean: " + (kind == CLOSE ? "close" : "cache") + " " + list.size() + " apps, row \"" + rowText + "\"");
        quiet(svc, true);
        screen = new Screen(svc);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                // on the GPU: a service's window is drawn by the CPU otherwise, the whole 8 MB picture every bar frame
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE);
        lp.windowAnimations = 0;
        try { ((WindowManager) svc.getSystemService(Context.WINDOW_SERVICE)).addView(screen, lp); }
        catch (Exception e) { Log.e(TAG, "clean: no window " + e); screen = null; finished = true; return; }
        screen.requestFocus();
        next();
    }

    private final Runnable poll = this::poll;

    private void next() {
        main.removeCallbacks(poll);
        if (finished) return;
        at++;
        if (at >= list.size()) { finish(false, true); return; }
        Target t = list.get(at);
        screen.card(kind == CLOSE ? "Closing apps" : "Clearing cache", t.label + "  ·  " + (at + 1) + " of " + list.size(), (float) at / list.size());
        step = 1;
        scrolls = 0;
        rowBytes = -1;
        stepSince = SystemClock.uptimeMillis();
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + t.pkg))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try { svc.startActivity(i); } catch (Exception e) { miss(t, "cannot open its page: " + e); return; }
        Log.e(TAG, "clean: " + (at + 1) + "/" + list.size() + " " + t.pkg);
        main.postDelayed(poll, 250);
    }

    private void poll() {
        if (finished) return;
        Target t = list.get(at);
        long waited = SystemClock.uptimeMillis() - stepSince;
        Page page = read(settingsRoot());
        if (step == 1) {
            if (page.has(t.pkg)) {   // the app's own page: its package name is on it
                AccessibilityNodeInfo row = page.get(rowText);
                if (row == null) {
                    if (waited > PAGE_MS) { miss(t, "no \"" + rowText + "\" on the page"); return; }
                    // further down the list (apps with more rows): scroll, at most a few times
                    if (scrolls < 4 && waited > 250 + scrolls * 300L) {
                        AccessibilityNodeInfo list = page.scroller();
                        if (list != null) list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        scrolls++;
                    }
                } else {
                    AccessibilityNodeInfo hit = clickable(row);
                    if (hit == null) { miss(t, "row not clickable"); return; }
                    if (kind == CACHE) {
                        rowBytes = sizeIn(hit);
                        // 16 kB is what an emptied cache still shows (its folders): nothing to clear
                        if (rowBytes >= 0 && rowBytes <= EMPTY_BYTES) { skip(t, "empty"); return; }
                    }
                    if (!hit.isEnabled()) { skip(t, "row off"); return; }   // stopped already / nothing to clear
                    // a row low on the page: asked into view, then pressed (a row partly off the screen takes the
                    // click too: seen 2026-11-10; waiting for it to come fully into view cost 4 s an app)
                    if (!onScreen(hit)) hit.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());
                    if (!hit.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        // a row wholly below the screen's edge (Netflix, Prime Video: more rows) takes no click until
                        // the list has brought it on: scroll on and try again, a miss only after PAGE_MS (2026-11-11)
                        if (waited > PAGE_MS) { miss(t, "click refused"); return; }
                        AccessibilityNodeInfo list = page.scroller();
                        if (list != null && scrolls < 8) { list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); scrolls++; }
                        main.postDelayed(poll, 200);
                        return;
                    }
                    Log.e(TAG, "clean: " + t.pkg + " pressed (" + rowBytes + " bytes)");
                    step = 2;
                    stepSince = SystemClock.uptimeMillis();
                }
            } else if (waited > PAGE_MS) { miss(t, "no page"); return; }
        } else if (step == 2) {
            // the confirm page: titled with the row's words, with OK and Cancel, and no longer the app's page
            AccessibilityNodeInfo ok = page.any(okTexts);
            if (ok != null && page.any(cancelTexts) != null && page.has(rowText) && !page.has(t.pkg)) {
                AccessibilityNodeInfo hit = clickable(ok);
                if (hit == null || !hit.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { miss(t, "OK refused"); return; }
                step = 3;
                stepSince = SystemClock.uptimeMillis();
            } else if (waited > CONFIRM_MS) { miss(t, "no confirm"); return; }
        } else {
            // back on the app's page (or the confirm page gone): done with this one
            if (page.empty() || page.any(okTexts) == null || page.has(t.pkg)) {
                done++;
                if (rowBytes > 0) bytes += rowBytes;
                Log.e(TAG, "clean: " + t.pkg + " done");
                misses = 0;
                screen.progress((float) (at + 1) / list.size());
                next();
                return;
            }
            // the OK press did nothing: not counted (the banner would claim it), the next app's page replaces it
            if (waited > BACK_MS) { miss(t, "confirm stayed up"); return; }
        }
        main.postDelayed(poll, POLL_MS);
    }

    /** Something unexpected on this app's pages: on to the next; two in a row and the run stops. */
    private void miss(Target t, String why) {
        Log.e(TAG, "clean: " + t.pkg + " " + why);
        misses++;
        if (misses >= 2) { Log.e(TAG, "clean: two misses, stopping"); finish(true, true); return; }
        next();
    }

    /** Nothing to do for this app (already stopped, cache empty): on to the next. */
    private void skip(Target t, String why) {
        Log.e(TAG, "clean: " + t.pkg + " " + why);
        misses = 0;
        next();
    }

    /** Ends the run: the card's last words, then Home (unless the Home button already brings it). */
    void finish(boolean stopped, boolean goHome) {
        if (finished) return;
        finished = true;
        main.removeCallbacks(poll);
        quiet(svc, false);
        Log.e(TAG, "clean: done " + done + "/" + list.size() + " bytes " + bytes + (stopped ? " (stopped)" : ""));
        if (!goHome) { result = null; main.postDelayed(dropper, 3000); return; }
        Result r = new Result(kind, done, bytes, stopped && done < list.size(), Formatter.formatShortFileSize(svc, bytes));
        result = r;
        if (screen != null) {
            screen.progress(1f);
            main.postDelayed(() -> { if (screen != null) screen.done(r.icon(), r.title(), r.sub()); }, 380);
        }
        main.postDelayed(svc::homeFromClean, 900);
        main.postDelayed(dropper, 4000);   // never left up, whatever happens
    }

    private final Runnable dropper = this::drop;

    /**
     * Settings' own click sound on every button we press (owner 2026-11-24: "one sound at the end, not every step"):
     * the system's click sounds are off while a run lasts, then back as they were (Home plays one sound at the end).
     * A flag in prefs remembers that they are off, so HomeWatch puts them back even if the run never ended.
     */
    static void quiet(Context c, boolean on) {
        android.content.SharedPreferences sp = c.getSharedPreferences("clean", Context.MODE_PRIVATE);
        try {
            if (on) {
                if (sp.getBoolean("soundsOff", false)) return;
                if (Settings.System.getInt(c.getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 1) == 0) return;
                sp.edit().putBoolean("soundsOff", true).commit();
                Settings.System.putInt(c.getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 0);
            } else if (sp.getBoolean("soundsOff", false)) {
                Settings.System.putInt(c.getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 1);
                sp.edit().putBoolean("soundsOff", false).commit();
            }
        } catch (Exception e) { Log.e(TAG, "clean: click sounds " + on + " " + e); }
    }

    /** Takes the window away (Home has drawn behind it). */
    void drop() {
        main.removeCallbacks(dropper);
        quiet(svc, false);
        if (screen == null) return;
        try { ((WindowManager) svc.getSystemService(Context.WINDOW_SERVICE)).removeView(screen); } catch (Exception ignored) {}
        screen.release();
        screen = null;
        if (snap != null) { snap.recycle(); snap = null; }
    }

    // ---------------- reading Settings' window ----------------

    private AccessibilityNodeInfo settingsRoot() {
        try {
            for (AccessibilityWindowInfo w : svc.getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && r.getPackageName() != null && SETTINGS.contentEquals(r.getPackageName())) return r;
            }
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Settings' window for one tick: each word looked up with Android's own search (in Settings' process; it also
     * finds rows below the screen's edge and the confirm page's buttons, which a walk over the nodes did not,
     * 2026-11-11), each word at most once a tick.
     */
    private static final class Page {
        final AccessibilityNodeInfo root;
        private final java.util.Map<String, AccessibilityNodeInfo> found = new java.util.HashMap<>();
        private boolean scrollerRead;
        private AccessibilityNodeInfo scroller;
        Page(AccessibilityNodeInfo root) { this.root = root; }
        boolean empty() { return root == null; }
        AccessibilityNodeInfo get(String text) {
            if (root == null || text == null) return null;
            if (!found.containsKey(text)) found.put(text, exact(root, text));
            return found.get(text);
        }
        boolean has(String text) { return get(text) != null; }
        AccessibilityNodeInfo any(Set<String> words) {
            for (String w : words) { AccessibilityNodeInfo n = get(w); if (n != null) return n; }
            return null;
        }
        /** The first list that scrolls (read only when a row is not found). */
        AccessibilityNodeInfo scroller() {
            if (!scrollerRead) { scrollerRead = true; scroller = scrollable(root); }
            return scroller;
        }
    }

    private static Page read(AccessibilityNodeInfo root) { return new Page(root); }

    private static AccessibilityNodeInfo scrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo s = scrollable(n.getChild(i));
            if (s != null) return s;
        }
        return null;
    }

    /** A node whose whole text is exactly this (Android's search, in Settings' process; it also finds parts of words). */
    private static AccessibilityNodeInfo exact(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> l;
        try { l = root.findAccessibilityNodeInfosByText(text); } catch (Exception e) { return null; }
        if (l == null) return null;
        for (AccessibilityNodeInfo n : l) {
            CharSequence s = n.getText();
            if (s != null && text.equalsIgnoreCase(s.toString().trim())) return n;
        }
        return null;
    }

    /** The row or button a text belongs to (the text itself, or a parent a few levels up). */
    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n) {
        for (int i = 0; n != null && i < 5; i++, n = n.getParent()) if (n.isClickable()) return n;
        return null;
    }

    /** Wholly on the screen (not cut by its list's edge). */
    private boolean onScreen(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return r.top >= 0 && r.bottom <= ui.h && r.height() > 0;
    }

    private static final Pattern SIZE = Pattern.compile("([0-9]+(?:[.,][0-9]+)?)\\s*(B|kB|KB|MB|GB)\\b");

    /** The size under the Clear cache row ("16.38 kB"), in bytes; -1 when there is none to read. */
    private long sizeIn(AccessibilityNodeInfo row) {
        List<CharSequence> texts = new ArrayList<>();
        collect(row, texts, 0);
        for (CharSequence s : texts) {
            Matcher m = SIZE.matcher(s);
            if (!m.find()) continue;
            double v = Double.parseDouble(m.group(1).replace(',', '.'));
            String u = m.group(2).toUpperCase(Locale.ROOT);
            double k = u.equals("GB") ? 1e9 : u.equals("MB") ? 1e6 : u.equals("KB") ? 1e3 : 1;
            return Math.round(v * k);
        }
        return -1;
    }

    private static void collect(AccessibilityNodeInfo n, List<CharSequence> out, int depth) {
        if (n == null || depth > 4) return;
        if (n.getText() != null) out.add(n.getText());
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), out, depth + 1);
    }

    // ---------------- the window: Home's picture and the card ----------------

    /** Home as it was when Settings was closed (a copy of its window), the progress card over it; takes the keys. */
    private final class Screen extends View {
        private final Paint picPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap face, frost;
        private RectF box, barTrack;   // the bar's place, worked out once per face
        private final RectF barFill = new RectF();
        private final Rect whole = new Rect();
        private float margin, shown;
        private boolean bar;
        private ValueAnimator anim;

        Screen(Context c) {
            super(c);
            setFocusable(true);
            setFocusableInTouchMode(true);
            track.setColor(NUi.argb(0.18f, 255, 255, 255));
            fill.setColor(NUi.argb(0.92f, 255, 255, 255));
        }

        void card(String title, String sub, float progress) {
            // the same width all the way, so the card does not jump as the names change
            setFace(icon(kind), title, sub, true, ui.rem(25));
            progress(progress);
        }

        void done(String icon, String title, String sub) { setFace(icon, title, sub, false, 0); }

        private void setFace(String icon, String title, String sub, boolean withBar, float minW) {
            RectF b = NCommon.bannerBox(ui, title, sub, minW, withBar);
            float m = NCommon.bannerMargin(ui);
            Bitmap f = Bitmap.createBitmap((int) Math.ceil(b.width() + 2 * m), (int) Math.ceil(b.height() + 2 * m), Bitmap.Config.ARGB_8888);
            if (frost == null) frost = frostBehind();
            NCommon.drawBanner(ui, new Canvas(f), new RectF(m, m, m + b.width(), m + b.height()), icon, title, sub, withBar, frost, b.left, b.top);
            Bitmap old = face;
            face = f;
            box = b;
            margin = m;
            bar = withBar;
            barTrack = withBar ? NCommon.bannerBar(ui, b) : null;
            invalidate();
            if (old != null) old.recycle();
        }

        void progress(float to) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(shown, to);
            anim.setDuration(NUi.ms(320));
            anim.setInterpolator(NUi.EASE);
            anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        void release() {
            if (anim != null) anim.cancel();
            if (face != null) { face.recycle(); face = null; }
            if (frost != null) { frost.recycle(); frost = null; }
        }

        /** The card's glass (owner 2026-11-25): a soft copy of the picture this window shows (Home's, or the start picture). */
        private Bitmap frostBehind() {
            if (snap != null && !snap.isRecycled()) return NCommon.frostOf(snap);
            if (HomeWatch.picture == null) return null;
            try {
                Bitmap b = Bitmap.createBitmap(Math.max(1, ui.w / 40), Math.max(1, ui.h / 40), Bitmap.Config.ARGB_8888);
                HomeWatch.picture.setBounds(0, 0, b.getWidth(), b.getHeight());   // onDraw sets the bounds again
                HomeWatch.picture.draw(new Canvas(b));
                Bitmap soft = Bitmap.createScaledBitmap(b, Math.max(1, ui.w / 8), Math.max(1, ui.h / 8), true);
                if (soft != b) b.recycle();
                return soft;
            } catch (Throwable t) { return null; }
        }

        @Override protected void onDraw(Canvas c) {
            Bitmap s = snap;
            whole.set(0, 0, getWidth(), getHeight());
            if (s != null && !s.isRecycled()) c.drawBitmap(s, null, whole, picPaint);
            else if (HomeWatch.picture != null) { HomeWatch.picture.setBounds(0, 0, getWidth(), getHeight()); HomeWatch.picture.draw(c); }
            else c.drawColor(0xFF000000);
            if (face == null) return;
            c.drawBitmap(face, box.left - margin, box.top - margin, null);
            if (!bar || barTrack == null) return;
            RectF t = barTrack;
            float r = t.height() / 2f;
            c.drawRoundRect(t, r, r, track);
            float w = Math.max(shown > 0 ? t.height() : 0, t.width() * Math.min(1f, shown));
            if (w > 0) { barFill.set(t.left, t.top, t.left + w, t.bottom); c.drawRoundRect(barFill, r, r, fill); }
        }

        // the remote's keys stay here while it runs: Back stops it; Volume, Home and the rest go on as always
        @Override public boolean onKeyDown(int k, KeyEvent e) { return navKey(k); }
        @Override public boolean onKeyUp(int k, KeyEvent e) {
            if (k == KeyEvent.KEYCODE_BACK && !finished) finish(true, true);
            return navKey(k);
        }
        private boolean navKey(int k) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_MENU:
                    return true;
                default: return false;
            }
        }
    }
}
