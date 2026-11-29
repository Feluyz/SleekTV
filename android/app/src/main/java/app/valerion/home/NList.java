package app.valerion.home;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * The new Home (owner 2026-11-24, home-launcher/build/review-2026-11-24/BUILD.md; mockup design-2026-11-24/l3x.html
 * ?fx=rail&ck=c4&fav=6&np=2&warn=1&font=Onest = v-final.jpg): the picture clean and whole; on the left the clock (big
 * hours, small raised minutes, glass: the picture shows through), the date, the weather with a warning sign; under it
 * the apps as a list of names with a rail (the chosen name steps right); Inputs and Settings pinned at the bottom;
 * Now playing bottom right. Numbers below are the mockup's CSS px (1920 x 1080), scaled by ui.u.
 *
 * Unlike the old dock Home (old-home-archive) the clock is not baked into the scene picture: it is its own view over the picture, so a scene change
 * or a minute never draws the picture again (the old two-clocks and cut-digit troubles cannot happen here). Every
 * animation has a settle path that does not depend on its end action (hidden, resume, endBoot, settleScene).
 */
final class NList extends NViews.Abs implements NScreen {
    static final int MAX = 9;                       // owner: as many as they put on Home, at most 9
    static final long IDLE_MS = NCommon.IDLE_MS;
    static final float DIM = NCommon.DIM;
    private static final int INK = 0xFFF5F6F3;
    static final float REST = 0.74f, SOFT = 0.60f, DIMMED = 0.50f;   // text brightness: at rest, quieter, dimmed rows
    private static final int AMBER = 0xFFF2B45A;

    NUi ui;   // not final: the Runnable fields below read these (Java definite assignment)
    private final NCommon.Host host;
    private final NData data;
    private final String psSvg;
    private NSound sound;
    private final Typeface t300, t400, t500, t600, tClock;

    private NViews.Pic under, over;           // the scene, and the next one fading in over it
    private NViews.Layer shade, dimmer, ctxShade;
    private NClock clock;
    private Menu menu;
    private CtxView ctx;                      // the hold-OK menu beside the held app (owner 2026-11-24)
    private NowView now;
    private NViews.Pic toast, banner, notice;   // no Move hint pill: the arrows beside the name say it (owner 2026-11-25)
    private NScene scene;
    private NStage stage;                     // Settings, Inputs, All apps: a whole screen (owner's "C", 2026-11-24)
    private NForecast fcView;                 // the weather screen (owner's F1, 2026-11-24)
    private Forecast forecastData;
    private boolean forecastFailed;
    private boolean wxOn;                     // the weather line has the focus (Up from the first app)
    private float wxAmt;
    private ValueAnimator wxAnim;
    private boolean booting, leaving, dimmed, away, cleaning, demo, moving;
    private long bootStart;
    private String noticeInput;                     // the input the PS5 notice switches to (null: none up)

    NList(Context c, NUi ui, NData data, String psSvg, NCommon.Host host) {
        super(c);
        this.ui = ui;
        this.data = data;
        this.host = host;
        this.psSvg = psSvg;
        tClock = c.getResources().getFont(R.font.onest_300);
        // the thin weights one step heavier (owner's text "C", 2026-11-25: fewer visible pixel steps on the 100-inch
        // screen): "300" is Onest 400, "400" is Onest 500; the clock keeps its own 300 (tClock)
        t300 = c.getResources().getFont(R.font.onest_400);
        t400 = c.getResources().getFont(R.font.onest_500);
        t500 = c.getResources().getFont(R.font.onest_500);
        t600 = c.getResources().getFont(R.font.onest_600);
        under = full(c);
        over = full(c);
        over.setAlpha(0);
        // the left shade: the words stand on it (mockup .lshade: 90deg .44 -> .20 at 26% -> 0 at 46%)
        final Paint sp = new Paint();
        sp.setShader(new LinearGradient(0, 0, ui.w, 0, new int[] { NUi.argb(0.44f, 0, 0, 0), NUi.argb(0.20f, 0, 0, 0), 0 },
            new float[] { 0f, 0.26f, 0.46f }, Shader.TileMode.CLAMP));
        shade = new NViews.Layer(c, cv -> cv.drawRect(0, 0, ui.w, ui.h, sp));
        put(shade, 0, 0, ui.w, ui.h);
        // with the hold-OK menu open the left shade deepens and reaches further (mockup .ctxR .lshade: .52 -> .30 at
        // 36% -> 0 at 62%; this layer adds what the plain shade lacks)
        final Paint cp = new Paint();
        cp.setShader(new LinearGradient(0, 0, ui.w, 0, new int[] { NUi.argb(0.14f, 0, 0, 0), NUi.argb(0.22f, 0, 0, 0), 0 },
            new float[] { 0f, 0.36f, 0.62f }, Shader.TileMode.CLAMP));
        ctxShade = new NViews.Layer(c, cv -> cv.drawRect(0, 0, ui.w, ui.h, cp));
        put(ctxShade, 0, 0, ui.w, ui.h);
        ctxShade.setAlpha(0);
        ctxShade.setVisibility(INVISIBLE);
        dimmer = new NViews.Layer(c, cv -> cv.drawColor(0xFF000000));
        put(dimmer, 0, 0, ui.w, ui.h);
        dimmer.setAlpha(0);
        dimmer.setVisibility(INVISIBLE);
        clock = new NClock(c, ui);
        put(clock, 0, 0, ui.px(1000), ui.px(340));
        menu = new Menu(c);
        put(menu, 0, 0, ui.px(1000), ui.h);
        ctx = new CtxView(c);
        put(ctx, 0, 0, ui.px(1300), ui.h);
        now = new NowView(c);
        put(now, ui.w - ui.px(112 + 480), ui.h - ui.px(84 + 112), ui.px(480 + 20), ui.px(112));
        now.setAlpha(0);
        stage = new NStage(c, ui, t300, t400, t500, t600, psSvg);
        put(stage, 0, 0, ui.w, ui.h);
        fcView = new NForecast(c, ui, t300, t400, t500, t600);
        put(fcView, 0, 0, ui.w, ui.h);
        stage.covers = this::homeCovered;
        fcView.covers = this::homeCovered;
        notice = new NViews.Pic(c); addView(notice); notice.setAlpha(0);
        toast = new NViews.Pic(c); addView(toast); toast.setAlpha(0);
        banner = new NViews.Pic(c); addView(banner); banner.setAlpha(0);
        setDock(data.dock);
        setFocusable(true);
    }

    /** A whole screen (Settings, Inputs, All apps, the forecast) is fully up: Home under it is not drawn. */
    private void homeCovered(boolean covered) {
        int v = covered ? INVISIBLE : VISIBLE;
        for (View x : new View[] { under, over, shade, clock, menu, now }) x.setVisibility(v);
    }

    private NViews.Pic full(Context c) { NViews.Pic p = new NViews.Pic(c); put(p, 0, 0, ui.w, ui.h); return p; }
    private float px(float css) { return ui.px(css); }

    @Override public void setSound(NSound s) { sound = s; }
    @Override public View view() { return this; }
    private void sound(String n) { if (sound != null) sound.play(n); }

    // ---------------- the scene ----------------

    @Override public void showScene(NScene s, NScene.Art art, boolean fade) {
        boolean first = scene == null;
        endBoot();
        scene = s;
        if (!fade || first) {
            over.animate().cancel();
            over.setAlpha(0);
            over.set(null);
            under.set(art.flat);
            clock.setFrost(s.glass);
            return;
        }
        over.set(art.flat);
        over.animate().alpha(1).setDuration(NUi.ms(2400)).setInterpolator(NUi.EASE_IN_OUT).withEndAction(this::settleScene);
        removeCallbacks(settleLate);
        postDelayed(settleLate, 2400 + 1200);   // whether or not the end action runs
    }

    private final Runnable settleLate = this::settleScene;

    /** A scene change at its end (or cut short): the new picture alone, the clock's glass from it. */
    private void settleScene() {
        removeCallbacks(settleLate);
        if (booting) return;
        if (over.get() != null) {
            over.animate().cancel();
            under.set(over.get());
            under.setAlpha(1);
            over.setAlpha(0);
            over.set(null);
        }
        if (scene != null) clock.setFrost(scene.glass);
        if (scene != null && stage.isOpen()) stage.setPicture(scene.glass);
    }

    @Override public void setTime(String hhmm) { clock.setTime(hhmm); }
    @Override public void setDate(String text) { clock.setDate(text); }
    @Override public void setWeather(NCommon.Weather wx, boolean animate) {
        clock.setWeather(wx);
        if (wx == null && wxOn) { setWx(false, true); menu.focus(0, true); }   // the line it stood on is gone
    }

    @Override public void setForecast(Forecast f, boolean failed) {
        forecastData = f;
        forecastFailed = failed;
        if (fcView.isOpen()) fcView.set(f, failed ? "failed" : "loading");
    }
    @Override public void setWarning(String word) { clock.setWarning(word); }

    // ---------------- Now playing (bottom right) ----------------

    private NowPlaying.Info playing;
    @Override public void setNowPlaying(NowPlaying.Info info) {
        playing = info;
        now.invalidate();
        float to = info == null || dimmed || leaving ? 0 : 1;
        now.animate().cancel();
        now.animate().alpha(to).setDuration(NUi.ms(420)).setInterpolator(NUi.EASE);
        removeCallbacks(nowTick);
        if (info != null && info.playing) postDelayed(nowTick, 1000);
    }
    private final Runnable nowTick = () -> { now.invalidate(); if (playing != null && playing.playing && isAttachedToWindow()) postDelayed(this.nowTick, 1000); };

    // ---------------- the apps ----------------

    private final List<NData.App> list = new ArrayList<>();
    private final List<NData.App> beyond = new ArrayList<>();   // saved past the 9 shown (the dock held 10): kept saved

    @Override public void setDock(List<NData.App> apps) {
        list.clear();
        beyond.clear();
        for (NData.App a : apps) { if (list.size() < MAX) list.add(a); else beyond.add(a); }
        menu.rebuild();
    }

    /** Saves the list (and what is saved past it): rebuild when an app came on or off. */
    private void save(List<NData.App> shown, boolean rebuild) {
        List<NData.App> all = new ArrayList<>(shown);
        for (NData.App a : beyond) if (!all.contains(a)) all.add(a);
        host.dockChanged(all, rebuild);
    }

    /** All apps is read when it opens; when it is open, its rows are read again here (the chosen app kept). */
    private void appsReady() {
        if (!"apps".equals(stage.kind)) return;
        NStage.Row r = stage.chosen();
        List<NStage.Row> rows = appRows();
        int at = 0;
        // by package: after an install the rows hold new App objects (2026-11-25 review)
        String pkg = r != null && r.tag instanceof NData.App ? ((NData.App) r.tag).pkg : null;
        for (int i = 0; i < rows.size(); i++) if (pkg != null && pkg.equals(((NData.App) rows.get(i).tag).pkg)) at = i;
        stage.show("apps", "All apps", rows, at);
    }

    @Override public void appsChanged(List<NData.App> fresh) {
        data.all.clear();
        data.all.addAll(fresh);
        // an app that went away leaves the list too (it would open nothing)
        java.util.Set<String> there = new java.util.HashSet<>();
        for (NData.App a : fresh) there.add(a.pkg);
        List<NData.App> keep = new ArrayList<>();
        for (NData.App a : list) if (a.inputId != null || there.contains(a.pkg)) keep.add(a);
        // and from what is saved past the 9 shown: it moves up when one is taken off (2026-11-25 bug hunt: a removed
        // app could come back onto Home that way, and open nothing)
        int before = beyond.size();
        for (java.util.Iterator<NData.App> it = beyond.iterator(); it.hasNext(); ) {
            NData.App a = it.next();
            if (a.inputId == null && !there.contains(a.pkg)) it.remove();
        }
        if (keep.size() != list.size() || beyond.size() != before) save(keep, true);
        appsReady();
    }

    /** All apps (mockup panels.html?v=C&p=apps): one column A to Z (owner: never recent-first), a soft tick on Home. */
    private List<NStage.Row> appRows() {
        java.util.Set<String> home = new java.util.HashSet<>();
        for (NData.App x : list) home.add(x.pkg);
        List<NData.App> all = new ArrayList<>(data.all);
        java.util.Collections.sort(all, (x, y) -> String.CASE_INSENSITIVE_ORDER.compare(x.label, y.label));
        List<NStage.Row> rows = new ArrayList<>();
        for (NData.App a : all) rows.add(appRow(a, home.contains(a.pkg)));
        return rows;
    }

    private NStage.Row appRow(NData.App a, boolean onHome) {
        // no note beside the name (owner 2026-11-25: fewer grey words): the tick says "on Home"
        return new NStage.Row(null, false, a.label, NStage.DOT_NONE, onHome, a, () -> launch(a));
    }

    private void openApps() {
        if (data.all.isEmpty()) { toast("No apps found."); return; }
        openStage("apps", "All apps", appRows());
    }

    /** Hold OK in All apps: on Home (at the end of the list) or off it. */
    private void toggleHome(NData.App a) {
        List<NData.App> next = new ArrayList<>(list);
        int at = -1;
        for (int i = 0; i < next.size(); i++) if (next.get(i).pkg.equals(a.pkg)) at = i;
        if (at >= 0) { next.remove(at); toast(a.label + " is off Home."); }
        else if (next.size() >= MAX) { toast("Home holds " + MAX + " apps. Take one off first."); return; }
        else { next.add(a); toast(a.label + " is on Home."); }
        save(next, true);
        stage.replace(stage.at, appRow(a, at < 0));
    }

    // ---------------- the remote ----------------

    private long lastArrow;

    @Override public void arrow(int k, boolean repeat) {
        long t = SystemClock.uptimeMillis();
        if (repeat && t - lastArrow < NCommon.REPEAT_MS) return;
        lastArrow = t;
        if (leaving) return;
        endBoot();
        if (touch()) return;
        hideNotice();   // moving on: OK is for the chosen item again, not the PS5 notice
        int dx = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        int dy = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        if (stage.isOpen()) { sound(stage.arrow(dx, dy) ? "move" : "edge"); return; }
        if (fcView.isOpen()) { if (dx < 0) { sound("back"); closeForecast(true); } else sound("edge"); return; }
        if (ctx.isOpen()) {   // up and down choose; Left goes back to the list
            if (dx < 0) { sound("back"); closeCtx(true, null); } else sound(ctx.arrow(dy) ? "move" : "edge");
            return;
        }
        if (moving) { sound(moveBy(dy) ? "move" : "edge"); return; }
        if (wxOn) {   // on the weather line: Down goes back to the first app
            if (dy > 0) { setWx(false, true); menu.focus(0, true); sound("move"); } else sound("edge");
            return;
        }
        if (dy < 0 && dx == 0 && menu.sel == 0 && clock.hasWeather()) { setWx(true, true); menu.leave(); sound("move"); return; }
        sound(menu.move(dx, dy) ? "move" : "edge");
    }

    @Override public void ok() {
        if (leaving) return;
        endBoot();
        if (touch()) return;
        sound("select");
        if (noticeInput != null) { String id = noticeInput; hideNotice(); host.openInput(id); return; }
        if (stage.isOpen()) { NStage.Row r = stage.chosen(); if (r != null) r.run.run(); return; }
        if (ctx.isOpen()) { ctx.choose(); return; }
        if (fcView.isOpen()) { closeForecast(true); return; }
        if (wxOn) { openForecast(); return; }
        if (moving) { endMove(); return; }
        int s = menu.sel, n = list.size();
        if (s < n) launch(list.get(s));
        else if (s == n) openApps();
        else if (s == n + 1) openInputs();
        else openSettings();
    }

    @Override public void hold() {
        if (leaving) return;
        endBoot();
        if (touch()) return;
        if (stage.isOpen()) {
            NStage.Row r = stage.chosen();
            if ("apps".equals(stage.kind) && r != null && r.tag instanceof NData.App) { sound("select"); toggleHome((NData.App) r.tag); }
            return;
        }
        if (wxOn || fcView.isOpen()) return;
        if (!ctx.isOpen() && !moving && menu.sel < list.size()) { sound("select"); openCtx(); }
    }

    @Override public boolean back() {
        if (leaving) return true;
        endBoot();
        if (touch()) return true;
        if (noticeInput != null) { hideNotice(); sound("back"); return true; }
        if (stage.isOpen()) { sound("back"); closeStage(true, null); return true; }
        if (ctx.isOpen()) { sound("back"); closeCtx(true, null); return true; }
        if (fcView.isOpen()) { sound("back"); closeForecast(true); return true; }
        if (wxOn) { sound("back"); setWx(false, true); menu.focus(0, true); return true; }
        if (moving) { sound("back"); endMove(); return true; }
        if (menu.sel != 0) { sound("back"); menu.focus(0, true); return true; }
        return false;
    }

    @Override public void home() {
        touch();
        hideNotice();
        closeStage(true, null);
        closeCtx(false, null);
        closeForecast(true);
        setWx(false, true);
        if (moving) endMove();
        menu.focus(0, true);
    }

    // ---------------- the menus ----------------

    static final String MOVE_V = "<path d=\"M12 4v16M8.5 7.5 12 4l3.5 3.5M8.5 16.5 12 20l3.5-3.5\"/>";

    /**
     * Hold OK on an app (owner 2026-11-24, mockup panels.html?p=ctx&v=R without the note): beside the held name, its
     * choices stacked on a short rail of their own; the rest of Home steps back but stays in view.
     */
    private void openCtx() {
        final NData.App a = list.get(menu.sel);
        hideNotice();   // OK is for the menu now, not the PS5 notice (2026-11-25 review)
        List<CtxItem> rows = new ArrayList<>();
        rows.add(new CtxItem(MOVE_V, "Move", () -> closeCtx(true, this::startMove)));
        rows.add(new CtxItem(NSvg.REMOVE, "Remove from Home", () -> closeCtx(true, () -> takeOff(a))));
        if (!a.device()) rows.add(new CtxItem(NSvg.INFO, "App info", () -> closeCtx(true, () -> host.appInfo(a))));
        ctx.open(rows, menu.sel);
        removeCallbacks(idle);
    }

    /** OK on the weather line: the weather screen (owner's F1); fresh data asked for when the last is old. */
    private void openForecast() {
        hideNotice();
        if (scene != null) fcView.setPicture(scene.glass);
        fcView.set(forecastData, forecastFailed ? "failed" : "loading");
        fcView.open();
        for (View v : new View[] { toast, banner, notice }) v.bringToFront();
        removeCallbacks(idle);
        host.forecastWanted();
    }

    private void closeForecast(boolean animate) {
        if (!fcView.isOpen()) return;
        fcView.close(animate);
        touch();
    }

    /** The weather line takes or gives back the focus (it steps right and lights, the rail's piece beside it). */
    private void setWx(boolean on, boolean animate) {
        wxOn = on;
        wxLook(animate ? 260 : 0);
    }

    /**
     * The weather line's look follows its focus, but goes grey like the date while the lights are down (owner
     * 2026-11-25, "Hall nagu pilt 2"); the first key brings the lights and the lit line back.
     */
    private void wxLook(long ms) {
        final float to = wxOn && !dimmed ? 1 : 0;
        if (wxAnim != null) wxAnim.cancel();   // the next look starts from where this one is
        if (ms <= 0 || wxAmt == to) { wxAmt = to; clock.setFocus(to); return; }
        wxAnim = ValueAnimator.ofFloat(wxAmt, to);
        wxAnim.setDuration(NUi.ms(ms));
        wxAnim.setInterpolator(ms > 300 ? NUi.EASE : NUi.FOCUS);
        wxAnim.addUpdateListener(a -> { wxAmt = (float) a.getAnimatedValue(); clock.setFocus(wxAmt); });
        wxAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { wxAmt = to; clock.setFocus(to); }
        });
        wxAnim.start();
    }

    private void closeCtx(boolean animate, Runnable then) {
        if (ctx.isOpen()) ctx.close(animate);
        if (then != null) then.run();
        touch();
    }

    /** Settings (mockup panels.html?v=C&p=settings): icon, name, and the chosen row's note. */
    private void openSettings() {
        List<NStage.Row> rows = new ArrayList<>();
        rows.add(new NStage.Row(NSvg.CLOSE_APPS, false, "Close apps", NStage.DOT_NONE, false, null,
            () -> cleanAfterClose(HomeClean.CLOSE)));
        rows.add(new NStage.Row(NSvg.CLEAR_CACHE, false, "Clear cache", NStage.DOT_NONE, false, null,
            () -> cleanAfterClose(HomeClean.CACHE)));
        rows.add(new NStage.Row(NSvg.GOOGLE_TV, false, "Google TV", NStage.DOT_NONE, false, null,
            () -> closeStage(true, host::googleTv)));
        rows.add(new NStage.Row(NSvg.SETTINGS, false, "All settings", NStage.DOT_NONE, false, null,
            () -> closeStage(true, host::allSettings)));
        openStage("settings", "Settings", rows);
    }

    /**
     * Inputs as the projector names them (system label + the owner's own name, e.g. "PS5" on HDMI 1), by port number.
     * Dot (owner 2026-11-24: green/red like before): green = the device is on; red = a device is there (named, or
     * known over HDMI-CEC) but off; none = nothing known on that port.
     */
    private void openInputs() {
        List<NStage.Row> rows = inputRows();
        if (rows.isEmpty()) toast("No inputs found."); else openStage("inputs", "Inputs", rows);
    }

    /** A device came on or went off while Inputs is open: its dot follows (the chosen row stays). */
    @Override public void inputsChanged() {
        if (!"inputs".equals(stage.kind)) return;
        List<NStage.Row> rows = inputRows();
        if (!rows.isEmpty()) stage.show("inputs", "Inputs", rows, stage.at);
    }

    private List<NStage.Row> inputRows() {
        List<NCommon.Input> ins = new ArrayList<>(host.inputs());
        java.util.Collections.sort(ins, (x, y) -> Integer.compare(portOf(x), portOf(y)));
        List<NStage.Row> rows = new ArrayList<>();
        for (NCommon.Input in : ins) {
            String icon = in.id.startsWith("hdmi") ? NSvg.HDMI : in.id.startsWith("usb") ? NSvg.USB : NSvg.INPUTS;
            boolean named = in.sub != null && !in.sub.isEmpty(), known = named || in.known;
            int dot = in.on ? NStage.DOT_ON : known ? NStage.DOT_OFF : NStage.DOT_NONE;
            // the dot alone says on / off (owner 2026-11-25: "just a red or green bubble instead of the text")
            rows.add(new NStage.Row(icon, in.ps, named ? in.sub : in.label, dot, false, in,
                () -> closeStage(true, () -> host.openInput(in.id))));
        }
        return rows;
    }

    /** "HDMI 3" -> 3; inputs without a number go last, in the projector's order. */
    private static int portOf(NCommon.Input in) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(in.label == null ? "" : in.label);
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    private void openStage(String kind, String title, List<NStage.Row> rows) {
        if (ctx.isOpen()) ctx.close(false);
        hideNotice();
        if (scene != null) stage.setPicture(scene.glass);
        stage.show(kind, title, rows, 0);
        for (View v : new View[] { toast, banner, notice }) v.bringToFront();
        removeCallbacks(idle);
    }

    /** Back to Home; `then` runs at once (an app or input opening needs no wait). */
    private void closeStage(boolean animate, Runnable then) {
        if (stage.isOpen()) stage.close(animate, null);
        if (then != null) then.run();
        touch();
    }

    private void cleanAfterClose(int kind) {
        stage.close(true, () -> postDelayed(() -> {
            if (stage.isOpen() || leaving) return;
            cleaning = true;
            host.clean(kind);
        }, 110));
        touch();
    }

    // ---------------- moving and taking off ----------------

    private void startMove() {
        moving = true;
        menu.invalidate();
    }

    private boolean moveBy(int dy) {
        int s = menu.sel, to = s + dy;
        if (dy == 0 || to < 0 || to >= list.size()) return false;
        NData.App a = list.remove(s);
        list.add(to, a);
        menu.sel = to;
        menu.rebuild();
        return true;
    }

    private void endMove() {
        moving = false;
        menu.invalidate();
        save(list, false);
    }

    private void takeOff(NData.App a) {
        List<NData.App> next = new ArrayList<>(list);
        next.remove(a);
        save(next, true);
        toast(a.label + " is off Home.");
    }

    // ---------------- messages ----------------


    private final Runnable toastAway = () -> toast.animate().alpha(0).setDuration(NUi.ms(200)).setInterpolator(NUi.EASE);

    @Override public void toast(String text) {
        removeCallbacks(toastAway);
        toast.animate().cancel();
        pill(text, ui.rem(1.5625f), ui.w / 2f, ui.rem(3)).into(this, toast);
        toast.bringToFront();
        toast.setAlpha(0);
        toast.setTranslationY(-ui.rem(1.5f));
        toast.animate().alpha(1).translationY(0).setDuration(NUi.ms(420)).setInterpolator(NUi.SPRING);
        postDelayed(toastAway, 2600);
    }

    private final Runnable bannerAway = () -> banner.animate().alpha(0).translationX(ui.rem(1)).setDuration(NUi.ms(260)).setInterpolator(NUi.EASE);


    @Override public void banner(String icon, String title, String sub, boolean animate) {
        removeCallbacks(bannerAway);
        banner.animate().cancel();
        RectF b = NCommon.bannerBox(ui, title, sub, 0, false);
        final Bitmap frost = frost();
        NViews.draw(b.left, b.top, b.width(), b.height(), NCommon.bannerMargin(ui),
                (c, box) -> NCommon.drawBanner(ui, c, box, icon, title, sub, false, frost, b.left, b.top))
            .into(this, banner);
        banner.bringToFront();
        if (animate) { banner.setAlpha(0); banner.setTranslationX(ui.rem(2)); banner.animate().alpha(1).translationX(0).setDuration(NUi.ms(420)).setInterpolator(NUi.SPRING); }
        else { banner.setAlpha(1); banner.setTranslationX(0); }
        postDelayed(bannerAway, 2800);
    }

    @Override public void cleanBack(HomeClean.Result r) {
        cleaning = false;
        if (r != null) { banner(r.icon(), r.title(), r.sub(), false); sound("open"); }
    }

    /** The scene's frosted copy for glass notices (owner 2026-11-25), or null (no picture yet: the old solid look). */
    private Bitmap frost() { return scene != null && scene.glass != null && !scene.glass.isRecycled() ? scene.glass : null; }

    private NViews.Drawn pill(String text, float size, float cx, float y) {
        NUi.Line l = new NUi.Line(t500, size, 0, NUi.TEXT, NUi.INTER_ASC, NUi.INTER_DESC);
        float padX = ui.rem(1.75f), padY = ui.rem(1), w = l.width(text) + 2 * padX, h = l.normalHeight() + 2 * padY;
        final float px0 = cx - w / 2f;
        final Bitmap frost = frost();
        return NViews.draw(px0, y, w, h, NUi.margin(ui.rem(2.5f), ui.rem(1)), (c, box) -> {
            NCommon.glass(ui, c, box, frost, px0, y, ui.rem(2.5f), ui.rem(1));
            l.draw(c, text, box.left + padX, l.baseline(box.top + padY, l.normalHeight()));
        });
    }

    // ---------------- "PS5 Powered On" ----------------

    private final Runnable noticeAway = this::hideNotice;

    /** A console came on (NativeHome, debounced): top centre, glass; OK switches, Back or 12 s lets it go. */
    @Override public void inputCameOn(String inputId, String name) {
        // not while a menu, a screen or Move has OK (2026-11-25 review: OK ending a move switched to the PS5)
        if (leaving || stage.isOpen() || ctx.isOpen() || fcView.isOpen() || moving) return;
        noticeInput = inputId;
        final String title = name + " Powered On", sub = "Press OK to switch";   // the sub stays (owner 2026-11-25)
        final NUi.Line t = new NUi.Line(t600, px(28), 0, INK, NUi.INTER_ASC, NUi.INTER_DESC);
        final NUi.Line s = new NUi.Line(t400, px(21), 0, NUi.argb(REST, 245, 246, 243), NUi.INTER_ASC, NUi.INTER_DESC);
        final float logo = px(44), w = px(20) + logo + px(22) + Math.max(t.width(title), s.width(sub)) + px(34), h = px(100);
        final float nx = ui.w / 2f - w / 2f, ny = px(56);
        final Bitmap frost = frost();
        NViews.draw(nx, ny, w, h, NUi.margin(px(50), px(20)), (c, box) -> {
            NCommon.glass(ui, c, box, frost, nx, ny, px(50), px(20));
            RectF lb = new RectF(box.left + px(20), box.centerY() - logo / 2f, box.left + px(20) + logo, box.centerY() + logo / 2f);
            if (psSvg != null && !psSvg.isEmpty()) {   // the white logo alone, no tile (owner 2026-11-25, pick "D")
                float lw = logo, lh = lw * 154.81912f / 200f;
                Path pl = NSvg.icon(psSvg, 200f, lw, lb.centerX() - lw / 2f, lb.centerY() - lh / 2f);
                pl.setFillType(Path.FillType.EVEN_ODD);
                Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
                wp.setColor(Color.WHITE);
                ui.textShadow(wp);
                c.drawPath(pl, wp);
            }
            float x = lb.right + px(22), ty = box.centerY() - (t.normalHeight() + px(4) + s.normalHeight()) / 2f;
            t.draw(c, title, x, t.baseline(ty, t.normalHeight()));
            s.draw(c, sub, x, s.baseline(ty + t.normalHeight() + px(4), s.normalHeight()));
        }).into(this, notice);
        notice.bringToFront();
        notice.animate().cancel();
        notice.setAlpha(0);
        notice.setTranslationY(-px(20));
        notice.animate().alpha(1).translationY(0).setDuration(NUi.ms(420)).setInterpolator(NUi.SPRING);
        removeCallbacks(noticeAway);
        postDelayed(noticeAway, 12_000);
        sound("open");
        touch();
    }

    private void hideNotice() {
        removeCallbacks(noticeAway);
        if (noticeInput == null) return;
        noticeInput = null;
        notice.animate().cancel();
        notice.animate().alpha(0).setDuration(NUi.ms(260)).setInterpolator(NUi.EASE);
    }

    // ---------------- power-on ----------------
    // The picture rises from black (no clock baked in), then the clock and date, then the list slides in from the left.

    @Override public void boot(NScene.Art bare) {
        booting = true;
        bootStart = SystemClock.uptimeMillis();
        under.animate().cancel();
        under.setAlpha(0);
        under.animate().alpha(1).setDuration(NUi.ms(3000)).setInterpolator(NUi.GLIDE);
        for (View v : new View[] { clock, menu, now }) { v.animate().cancel(); v.setAlpha(0); }
        clock.animate().alpha(1).setStartDelay(NUi.ms(900)).setDuration(NUi.ms(1100)).setInterpolator(NUi.EASE);
        menu.setTranslationX(-px(24));
        menu.animate().alpha(1).translationX(0).setStartDelay(NUi.ms(1700)).setDuration(NUi.ms(1000)).setInterpolator(NUi.GLIDE);
        if (playing != null) now.animate().alpha(1).setStartDelay(NUi.ms(1900)).setDuration(NUi.ms(1000)).setInterpolator(NUi.EASE);
        postDelayed(bootDone, 3200);
    }
    private final Runnable bootDone = this::endBoot;

    private void endBoot() {
        if (!booting) return;
        booting = false;
        post(host::powerOnDone);
        removeCallbacks(bootDone);
        for (View v : new View[] { under, clock, menu, now }) { v.animate().cancel(); v.animate().setStartDelay(0); }
        under.setAlpha(1);
        chromeNow();
    }

    /** The chrome as it should be now: the clock always; list and Now playing unless the lights are down. */
    private void chromeNow() {
        clock.setAlpha(1);
        menu.setTranslationX(0);
        menu.setAlpha(dimmed ? 0 : 1);
        now.setAlpha(playing == null || dimmed ? 0 : 1);
    }

    // ---------------- lights down ----------------
    // After IDLE_MS without the remote the names, buttons and Now playing step back and the picture dims a little;
    // the clock stays. The first key only brings them back.

    private final Runnable idle = () -> { if (!stage.isOpen() && !ctx.isOpen() && !fcView.isOpen() && !moving && getWindowVisibility() == VISIBLE) dim(); };

    private boolean touch() {
        boolean was = dimmed;
        undim(true);
        removeCallbacks(idle);
        postDelayed(idle, IDLE_MS);
        return was;
    }

    @Override public void shown() { removeCallbacks(idle); postDelayed(idle, IDLE_MS); }

    void dim() {   // package-private: picture tests
        if (dimmed) return;
        dimmed = true;
        wxLook(1200);
        dimmer.animate().cancel();
        dimmer.setVisibility(VISIBLE);
        dimmer.animate().alpha(DIM).setDuration(NUi.ms(3000)).setInterpolator(NUi.EASE);
        for (View v : new View[] { menu, now }) { v.animate().cancel(); v.animate().alpha(0).setDuration(NUi.ms(1200)).setInterpolator(NUi.EASE); }
    }

    private void undim(boolean animate) {
        if (!dimmed) return;
        dimmed = false;
        wxLook(animate ? 500 : 0);
        dimmer.animate().cancel();
        if (animate) { dimmer.animate().alpha(0).setDuration(NUi.ms(500)).setInterpolator(NUi.EASE); postDelayed(dimmerAway, 600); }
        else { dimmer.setAlpha(0); dimmer.setVisibility(INVISIBLE); }
        for (View v : new View[] { menu, now }) {
            float to = v == now && playing == null ? 0 : 1;
            v.animate().cancel();
            if (animate) v.animate().alpha(to).setDuration(NUi.ms(500)).setInterpolator(NUi.EASE); else v.setAlpha(to);
        }
    }
    private final Runnable dimmerAway = () -> { if (!dimmed && !leaving) { dimmer.animate().cancel(); dimmer.setAlpha(0); dimmer.setVisibility(INVISIBLE); } };

    // ---------------- opening an app ----------------
    // Calm, for a dark room: the chosen name lights, the picture leans in a little and goes dark, nothing flashes.

    @Override public void launchDemo() {
        if (leaving || list.isEmpty()) return;
        demo = true;
        launch(list.get(Math.min(menu.sel, list.size() - 1)));
        postDelayed(() -> { demo = false; endLeaving(); resume(); }, 1500);
    }

    private void launch(NData.App a) {
        if (leaving) return;
        leaving = true;
        removeCallbacks(idle);
        hideNotice();
        sound("open");
        if (!demo) host.markOpened(a.pkg);
        for (View v : new View[] { under, over }) {
            v.setPivotX(ui.w * 0.62f);
            v.setPivotY(ui.h * 0.5f);
            v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(NUi.ms(560)).setInterpolator(NUi.GLIDE);
        }
        for (View v : new View[] { clock, now }) v.animate().alpha(0).setDuration(NUi.ms(240)).setInterpolator(NUi.EASE);
        menu.animate().alpha(0).translationX(-px(16)).setStartDelay(NUi.ms(120)).setDuration(NUi.ms(280)).setInterpolator(NUi.EASE);
        dimmer.animate().cancel();
        dimmer.setVisibility(VISIBLE);
        dimmer.bringToFront();
        dimmer.animate().alpha(1).setStartDelay(NUi.ms(100)).setDuration(NUi.ms(420)).setInterpolator(NUi.GLIDE);
        postDelayed(() -> { if (!demo) host.open(a); }, 380);   // real time
        postDelayed(cameBack, 4000);
    }

    private final Runnable cameBack = () -> { if (leaving && getWindowVisibility() == VISIBLE) { endLeaving(); resume(); } };

    @Override public void openFailed(String why) {
        if (leaving && !demo) { endLeaving(); resume(); }
        toast(why);
    }

    /** Everything the opening changed, back (while Home is off screen, or at the latest on resume). */
    private void endLeaving() {
        if (!leaving) return;
        leaving = false;
        removeCallbacks(cameBack);
        for (View v : new View[] { under, over, clock, menu, now, dimmer }) { v.animate().cancel(); v.animate().setStartDelay(0); }
        under.setScaleX(1); under.setScaleY(1); over.setScaleX(1); over.setScaleY(1);
        dimmer.setAlpha(0);
        dimmer.setVisibility(INVISIBLE);
        removeView(dimmer);
        addView(dimmer, indexOfChild(shade) + 1);
        stage.close(false, null);
        chromeNow();
    }

    // ---------------- off screen and back ----------------

    @Override public void hidden() {
        removeCallbacks(idle);
        removeCallbacks(nowTick);
        endBoot();
        endLeaving();
        hideNotice();
        stage.close(false, null);
        closeCtx(false, null);
        fcView.close(false);
        setWx(false, false);
        undim(false);
        if (moving) endMove();
        settleScene();
        menu.settle();
        if (cleaning) return;
        away = true;
        menu.setAlpha(0);
        now.setAlpha(0);
    }

    /** Home again: the picture settles back from a little nearer, the list slides in (the new return, 2026-11-24). */
    @Override public void resume() {
        touch();
        settleScene();
        if (cleaning) { cleaning = false; chromeNow(); return; }
        if (booting) return;
        if (!away) { chromeNow(); return; }
        away = false;
        for (View v : new View[] { under, over }) {
            v.animate().cancel();
            v.setPivotX(ui.w * 0.62f);
            v.setPivotY(ui.h * 0.5f);
            v.setScaleX(1.03f); v.setScaleY(1.03f);
            v.animate().scaleX(1).scaleY(1).setDuration(NUi.ms(520)).setInterpolator(NUi.GLIDE);
        }
        clock.setAlpha(1);
        menu.animate().cancel();
        menu.setAlpha(0);
        menu.setTranslationX(-px(16));
        menu.animate().alpha(1).translationX(0).setStartDelay(NUi.ms(80)).setDuration(NUi.ms(360)).setInterpolator(NUi.GLIDE);
        if (playing != null) { now.animate().cancel(); now.animate().alpha(1).setDuration(NUi.ms(360)).setInterpolator(NUi.EASE); }
        removeCallbacks(nowTick);
        if (playing != null && playing.playing) postDelayed(nowTick, 1000);
        removeCallbacks(settleBack);
        postDelayed(settleBack, 700);   // and in any case where it belongs a little later
    }
    private final Runnable settleBack = () -> {
        if (leaving || booting) return;
        for (View v : new View[] { under, over }) { v.animate().cancel(); v.setScaleX(1); v.setScaleY(1); }
        menu.animate().cancel();
        menu.animate().setStartDelay(0);
        chromeNow();
    };

    // =====================================================================================================
    // The clock, the date and the weather line: NClock (shared with the screensaver since 2026-11-25)
    // =====================================================================================================

    /** A line box's baseline for this paint (the glyphs centred in the box, as CSS does). */
    static float baseline(Paint p, float top, float lineH) {
        Paint.FontMetrics f = p.getFontMetrics();
        return top + (lineH - (f.descent - f.ascent)) / 2f - f.ascent;
    }

    // =====================================================================================================
    // The list: the apps' names with the rail, All apps, and the pinned Inputs / Settings (mockup fx-rail)
    // =====================================================================================================

    private final class Menu extends View {
        int sel;                                   // 0..n-1 apps, n All apps, n+1 Inputs, n+2 Settings
        private float[] amt = new float[3];        // how chosen each item is (0..1), animated
        private float[] from = new float[3];
        private int target;
        private ValueAnimator anim;
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint rail = new Paint(), lit = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        float others = 1f;                         // the rows other than the chosen one (.35 with the hold-OK menu)
        private ValueAnimator othersAnim;

        Menu(Context c) {
            super(c);
            setWillNotDraw(false);
            rail.setColor(NUi.argb(0.22f, 255, 255, 255));
            lit.setColor(Color.WHITE);
            lit.setShadowLayer(NUi.skRadius(NUi.sigma(px(10))), 0, 0, NUi.argb(0.6f, 255, 255, 255));
            line.setColor(Color.WHITE);
        }

        int count() { return list.size() + 3; }
        int n() { return list.size(); }

        /** The list changed (start, an app on or off, a move): the same item chosen where it can be. */
        void rebuild() {
            if (anim != null) anim.cancel();
            sel = Math.max(0, Math.min(sel, count() - 1));
            amt = new float[count()];
            from = new float[count()];
            if (!wxOn) amt[sel] = 1;
            target = wxOn ? -1 : sel;
            invalidate();
        }

        void setOthers(float to, boolean animate) {
            if (othersAnim != null) othersAnim.cancel();
            if (!animate) { others = to; invalidate(); return; }
            othersAnim = ValueAnimator.ofFloat(others, to);
            othersAnim.setDuration(NUi.ms(220));
            othersAnim.setInterpolator(NUi.EASE);
            othersAnim.addUpdateListener(a -> { others = (float) a.getAnimatedValue(); invalidate(); });
            othersAnim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationCancel(Animator a) { others = to; invalidate(); }
                @Override public void onAnimationEnd(Animator a) { others = to; invalidate(); }
            });
            othersAnim.start();
        }

        /** The focus at its place at once (Home went off screen). */
        void settle() {
            if (anim != null) anim.cancel();
            for (int i = 0; i < amt.length; i++) amt[i] = i == sel && !wxOn ? 1 : 0;
            invalidate();
        }

        /** The focus leaves the list for the weather line: every row dims back (sel stays on the first app). */
        void leave() {
            if (anim != null) anim.cancel();
            System.arraycopy(amt, 0, from, 0, amt.length);
            target = -1;
            anim = ValueAnimator.ofFloat(0, 1);
            anim.setDuration(NUi.ms(260));
            anim.setInterpolator(NUi.FOCUS);
            anim.addUpdateListener(a -> {
                float p = (float) a.getAnimatedValue();
                for (int i = 0; i < amt.length; i++) amt[i] = from[i] * (1 - p);
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationCancel(Animator a) { finish(); }
                @Override public void onAnimationEnd(Animator a) { finish(); }
            });
            anim.start();
        }

        boolean move(int dx, int dy) {
            int n = n(), s = sel, to = s;
            if (s <= n) {   // the list and All apps
                if (dy < 0) to = s - 1;
                else if (dy > 0) to = s == n ? n + 1 : s + 1;
                else return false;
                if (to < 0) return false;
            } else {        // the buttons
                if (dy < 0) { focus(n, true); return true; }   // Up goes back to All apps (owner 2026-11-24: it did not)
                if (dx != 0) to = s + dx;
                else return false;
                if (to < n + 1 || to > n + 2) return false;
            }
            focus(to, true);
            return true;
        }

        void focus(int to, boolean animate) {
            to = Math.max(0, Math.min(count() - 1, to));
            sel = to;
            if (!animate) { settle(); return; }
            if (anim != null) anim.cancel();
            System.arraycopy(amt, 0, from, 0, amt.length);
            target = to;
            anim = ValueAnimator.ofFloat(0, 1);
            anim.setDuration(NUi.ms(260));
            anim.setInterpolator(NUi.FOCUS);
            anim.addUpdateListener(a -> {
                float p = (float) a.getAnimatedValue();
                for (int i = 0; i < amt.length; i++) amt[i] = from[i] + ((i == target ? 1 : 0) - from[i]) * p;
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationCancel(Animator a) { finish(); }
                @Override public void onAnimationEnd(Animator a) { finish(); }
            });
            anim.start();
        }

        private void finish() { for (int i = 0; i < amt.length; i++) amt[i] = i == target ? 1 : 0; invalidate(); }

        private float rowTop(int i) { return px(72 + 236 + 30) + px(56) * i + (i >= n() ? px(22) : 0); }

        /** The row's box on the screen (this view is at the screen's top left). */
        RectF rowBox(int i) {
            if (i <= n()) return new RectF(px(112), rowTop(i), px(112 + 420), rowTop(i) + px(56));
            float y = ui.h - px(84 + 56), x = px(112);
            if (i == n() + 2) x += buttonWidth(n() + 1) + px(40);
            return new RectF(x, y, x + buttonWidth(i), y + px(56));
        }

        float textWidth(int i) { style(i, 1); return txt.measureText(label(i)); }

        private String label(int i) {
            int n = n();
            return i < n ? list.get(i).label : i == n ? "All apps" : i == n + 1 ? "Inputs" : "Settings";
        }

        private float buttonWidth(int i) { style(i, 0); return px(30 + 16) + txt.measureText(label(i)); }

        /** The text's look for item i, chosen by a (0..1). */
        private void style(int i, float a) {
            int n = n();
            boolean listArea = sel <= n;
            float base;
            if (i < n) { txt.setTextSize(px(30 + 4 * a)); txt.setTypeface(a > 0.5f ? t600 : t500); base = listArea ? DIMMED : REST; }
            else if (i == n) { txt.setTextSize(px(26 + 4 * a)); txt.setTypeface(a > 0.5f ? t600 : t400); base = listArea ? DIMMED : SOFT; }
            else { txt.setTextSize(px(24)); txt.setTypeface(a > 0.5f ? t600 : t500); base = listArea ? REST : DIMMED; }
            float al = base + (1 - base) * a;
            if (moving && i == sel) al = 1;
            if (i != sel) al *= others;
            txt.setColor(NUi.argb(al, 245, 246, 243));
        }

        @Override protected void onDraw(Canvas c) {
            int n = n();
            float a0 = px(112);
            ui.textShadow(txt);
            // the rail down the list and All apps
            float railX = a0 - px(26);
            c.drawRect(railX, rowTop(0) + px(6), railX + Math.max(1, ui.u), rowTop(n) + px(56 - 6), rail);
            for (int i = 0; i <= n; i++) {
                float a = i < amt.length ? amt[i] : 0;
                RectF r = rowBox(i);
                style(i, a);
                String s = label(i);
                float x = a0 + px(30) * a, base = baseline(txt, r.top, px(56));
                c.drawText(s, x, base, txt);
                if (i == n) {   // All apps' chevron
                    float cs = px(18), cx = x + txt.measureText(s) + px(12);
                    Paint cp = NUi.stroke(cs, txt.getColor(), 2f);
                    c.drawPath(NSvg.icon(NSvg.MORE, 24, cs, cx, r.centerY() - cs / 2f), cp);
                }
                if (a > 0.01f) {   // the lit piece of the rail
                    lit.setAlpha(NUi.alpha(a));
                    c.drawRoundRect(railX - px(0.5f), r.top + px(10), railX + px(1.5f), r.bottom - px(10), px(1), px(1), lit);
                }
                if (moving && i == sel) {   // picked up: arrows above and below
                    Paint mp = NUi.stroke(px(20), NUi.argb(0.8f, 245, 246, 243), 2f);
                    float mx = x + txt.measureText(s) + px(18);
                    c.drawPath(NSvg.icon("<path d=\"M7 9l5-5 5 5M7 15l5 5 5-5\"/>", 24, px(20), mx, r.centerY() - px(10)), mp);
                }
            }
            // the pinned buttons: icon and word; chosen: white, bolder, a short line under the word
            for (int i = n + 1; i <= n + 2; i++) {
                float a = i < amt.length ? amt[i] : 0;
                RectF r = rowBox(i);
                style(i, a);
                float is = px(30);
                Paint ip = NUi.stroke(is, txt.getColor(), 1.7f);
                ui.textShadow(ip);
                c.drawPath(NSvg.icon(i == n + 1 ? NSvg.INPUTS : NSvg.SETTINGS, 24, is, r.left, r.centerY() - is / 2f), ip);
                float tx = r.left + is + px(16), base = baseline(txt, r.top, px(56));
                c.drawText(label(i), tx, base, txt);
                if (a > 0.01f) {
                    line.setAlpha(NUi.alpha(a * 0.9f));
                    float w = txt.measureText(label(i));
                    c.drawRoundRect(tx, base + px(10), tx + w, base + px(12), px(1), px(1), line);
                }
            }
        }

        @Override public boolean hasOverlappingRendering() { return true; }
    }

    // =====================================================================================================
    // The hold-OK menu (mockup panels.html?p=ctx&v=R): a short rail right of the held name, choices stacked on it,
    // icon + word 26 px; the chosen one white, bolder, a step right, with the lit piece on its rail (no note: owner)
    // =====================================================================================================

    static final class CtxItem {
        final String icon, name; final Runnable run;
        CtxItem(String icon, String name, Runnable run) { this.icon = icon; this.name = name; this.run = run; }
    }

    private final class CtxView extends View {
        private final List<CtxItem> items = new ArrayList<>();
        private int at, held;
        private boolean open;
        private float[] amt = new float[0], from = new float[0];
        private int target;
        private ValueAnimator anim;
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint rail = new Paint(), lit = new Paint(Paint.ANTI_ALIAS_FLAG);

        CtxView(Context c) {
            super(c);
            setWillNotDraw(false);
            rail.setColor(NUi.argb(0.22f, 255, 255, 255));
            lit.setColor(Color.WHITE);
            lit.setShadowLayer(NUi.skRadius(NUi.sigma(px(10))), 0, 0, NUi.argb(0.6f, 255, 255, 255));
            setAlpha(0);
            setVisibility(INVISIBLE);
        }

        boolean isOpen() { return open; }

        void open(List<CtxItem> rows, int heldRow) {
            items.clear();
            items.addAll(rows);
            held = heldRow;
            at = 0;
            target = 0;
            amt = new float[rows.size()];
            from = new float[rows.size()];
            if (amt.length > 0) amt[0] = 1;
            open = true;
            removeCallbacks(away);
            removeCallbacks(settleOpen);
            for (View v : new View[] { this, ctxShade }) {
                v.animate().cancel();
                v.setVisibility(VISIBLE);
                v.animate().alpha(1).setDuration(NUi.ms(220)).setInterpolator(NUi.EASE);
            }
            setTranslationX(-px(12));
            animate().translationX(0);
            menu.setOthers(0.35f, true);
            invalidate();
            postDelayed(settleOpen, 500);   // in place even when the fades are cut short
        }

        private final Runnable settleOpen = () -> {
            if (!open) return;
            for (View v : new View[] { this, ctxShade }) { v.animate().cancel(); v.setAlpha(1); v.setVisibility(VISIBLE); }
            setTranslationX(0);
            menu.setOthers(0.35f, false);
        };

        void close(boolean animate) {
            open = false;
            removeCallbacks(settleOpen);
            if (anim != null) anim.cancel();
            menu.setOthers(1f, animate);
            for (View v : new View[] { this, ctxShade }) {
                v.animate().cancel();
                if (animate) v.animate().alpha(0).setDuration(NUi.ms(180)).setInterpolator(NUi.EASE); else v.setAlpha(0);
            }
            removeCallbacks(away);
            if (animate) postDelayed(away, 260); else away.run();
        }

        private final Runnable away = () -> {
            if (open) return;
            for (View v : new View[] { this, ctxShade }) { v.animate().cancel(); v.setAlpha(0); v.setVisibility(INVISIBLE); }
            setTranslationX(0);
            menu.setOthers(1f, false);
        };

        boolean arrow(int dy) {
            int to = at + dy;
            if (dy == 0 || to < 0 || to >= items.size()) return false;
            if (anim != null) anim.cancel();
            System.arraycopy(amt, 0, from, 0, amt.length);
            at = to;
            target = to;
            anim = ValueAnimator.ofFloat(0, 1);
            anim.setDuration(NUi.ms(260));
            anim.setInterpolator(NUi.FOCUS);
            anim.addUpdateListener(a -> {
                float p = (float) a.getAnimatedValue();
                for (int i = 0; i < amt.length; i++) amt[i] = from[i] + ((i == target ? 1 : 0) - from[i]) * p;
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationCancel(Animator a) { done(); }
                @Override public void onAnimationEnd(Animator a) { done(); }
            });
            anim.start();
            return true;
        }

        private void done() { for (int i = 0; i < amt.length; i++) amt[i] = i == target ? 1 : 0; invalidate(); }

        void choose() { if (at >= 0 && at < items.size()) items.get(at).run.run(); }

        @Override protected void onDraw(Canvas c) {
            int n = items.size();
            if (n == 0) return;
            float rowH = px(52);
            RectF r = menu.rowBox(held);
            // the rail: 123 px after the held (stepped) name, as in the mockup for "Netflix"
            float railX = px(112 + 30) + menu.textWidth(held) + px(123);
            float top = Math.min(r.top + px(2), ui.h - px(84 + 56 + 16) - n * rowH);
            ui.textShadow(txt);
            c.drawRect(railX, top + px(6), railX + Math.max(1, ui.u), top + n * rowH - px(6), rail);
            for (int i = 0; i < n; i++) {
                float a = i < amt.length ? amt[i] : 0, rt = top + i * rowH;
                CtxItem it = items.get(i);
                int col = NUi.argb(NStage.DIM + (1 - NStage.DIM) * a, 245, 246, 243);   // as Settings' rows
                float x = railX + px(34) + px(18) * a, is = px(26);
                Paint ip = NUi.stroke(is, col, 1.6f);
                ui.textShadow(ip);
                c.drawPath(NSvg.icon(it.icon, 24, is, x, rt + (rowH - is) / 2f), ip);
                txt.setTypeface(a > 0.5f ? t600 : t500);
                txt.setTextSize(px(26));
                txt.setColor(col);
                c.drawText(it.name, x + is + px(14), baseline(txt, rt, rowH), txt);
                if (a > 0.01f) {
                    lit.setAlpha(NUi.alpha(a));
                    c.drawRoundRect(railX - px(0.5f), rt + px(10), railX + px(1.5f), rt + rowH - px(10), px(1), px(1), lit);
                }
            }
        }

        @Override public boolean hasOverlappingRendering() { return true; }
    }

    // =====================================================================================================
    // Now playing (mockup .np2): bottom right, cover 112, title, artist, a thin line, the source
    // =====================================================================================================

    private final class NowView extends View {
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // made once: this view is drawn again every second while music plays (the progress line)
        private final Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF art = new RectF(), shadow = new RectF();
        NowView(Context c) {
            super(c);
            setWillNotDraw(false);
            sh.setColor(NUi.argb(0.45f, 0, 0, 0));
            sh.setMaskFilter(new BlurMaskFilter(NUi.skRadius(NUi.sigma(px(34))), BlurMaskFilter.Blur.NORMAL));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float cs = px(112), artRight = w - px(20) - px(330) - px(22), top = h - cs;
            art.set(artRight - cs, top, artRight, top + cs);
            shadow.set(art);
            shadow.offset(0, px(14));
            clip.reset();
            clip.addRoundRect(art, px(14), px(14), Path.Direction.CW);
        }

        @Override protected void onDraw(Canvas c) {
            NowPlaying.Info i = playing;
            if (i == null) return;
            float W = getWidth(), cs = px(112), tw = px(330);
            float right = W - px(20), textLeft = right - tw, top = getHeight() - cs;
            c.drawRoundRect(shadow, px(14), px(14), sh);
            if (i.cover != null && !i.cover.isRecycled()) {
                c.save();
                c.clipPath(clip);
                c.drawBitmap(i.cover, null, art, img);
                c.restore();
            } else {
                Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
                g.setShader(new LinearGradient(art.left, art.top, art.right, art.bottom, 0xFF3C5A4A, 0xFF1B2A33, Shader.TileMode.CLAMP));
                c.drawRoundRect(art, px(14), px(14), g);
                Paint np = NUi.stroke(px(44), NUi.argb(0.6f, 245, 246, 243), 1.5f);
                c.drawPath(NSvg.icon("<path d=\"M9 18V6l10-2v12\"/><circle cx=\"6.5\" cy=\"18\" r=\"2.5\"/><circle cx=\"16.5\" cy=\"16\" r=\"2.5\"/>", 24, px(44), art.centerX() - px(22), art.centerY() - px(22)), np);
            }
            ui.textShadow(txt);
            float y = top + (cs - px(32 + 2 + 28 + 16 + 3 + 10 + 24)) / 2f;
            txt.setTypeface(t500); txt.setTextSize(px(26)); txt.setColor(INK);
            c.drawText(fit(i.title, tw), textLeft, baseline(txt, y, px(32)), txt);
            txt.setTypeface(t400); txt.setTextSize(px(21)); txt.setColor(NUi.argb(REST, 245, 246, 243));
            c.drawText(fit(i.artist, tw), textLeft, baseline(txt, y + px(34), px(28)), txt);
            float by = y + px(34 + 28 + 16), p = i.progress(SystemClock.elapsedRealtime());
            bar.setColor(NUi.argb(0.22f, 245, 246, 243));
            c.drawRoundRect(textLeft, by, textLeft + tw, by + px(3), px(2), px(2), bar);
            if (p >= 0) { bar.setColor(NUi.argb(0.9f, 245, 246, 243)); c.drawRoundRect(textLeft, by, textLeft + tw * p, by + px(3), px(2), px(2), bar); }
            float sy = by + px(3 + 10);
            dot.setColor(i.playing ? 0xFF1ED760 : NUi.argb(0.5f, 245, 246, 243));
            c.drawCircle(textLeft + px(5), sy + px(12), px(5), dot);
            txt.setTextSize(px(18)); txt.setColor(NUi.argb(SOFT, 245, 246, 243));
            c.drawText(fit(i.app, tw - px(18)), textLeft + px(18), baseline(txt, sy, px(24)), txt);
        }

        private String fit(String s, float w) {
            if (s == null) return "";
            if (txt.measureText(s) <= w) return s;
            int n = txt.breakText(s, true, w - txt.measureText("…"), null);
            return s.substring(0, Math.max(0, n)).trim() + "…";
        }

        @Override public boolean hasOverlappingRendering() { return true; }
    }
}
