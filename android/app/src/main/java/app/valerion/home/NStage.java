package app.valerion.home;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings, Inputs and All apps of the list Home as a whole screen (owner's pick "C", chat 9, 2026-11-24; mockup
 * home-launcher/build/design-2026-11-24/panels.html?v=C): the picture goes frosted and darker, Home steps back, a big
 * quiet title, then the rows as names with the same rail as Home (the chosen row steps right, a short bright piece
 * lights on the rail); no grey note beside it (owner 2026-11-25). Inputs show a dot: green = the device is on,
 * red = a device is there but off (owner: "green/red bubble like before"); nothing known on a port = no dot. All apps marks the ones on Home with a soft
 * tick. A long list scrolls so the chosen row stays on screen. Numbers are the mockup's CSS px (1920 x 1080).
 */
final class NStage extends View {
    static final int DOT_NONE = 0, DOT_ON = 1, DOT_OFF = 2;
    static final float DIM = 0.55f;   // rows not chosen
    private static final int GREEN = 0xFF3FD07A, RED = 0xFFE5534B;

    static final class Row {
        final String icon, name; final boolean ps, tick; final int dot; final Runnable run; final Object tag;
        Row(String icon, boolean ps, String name, int dot, boolean tick, Object tag, Runnable run) {
            this.icon = icon; this.ps = ps; this.name = name; this.dot = dot; this.tick = tick; this.tag = tag; this.run = run;
        }
    }

    private final NUi ui;
    private final Typeface t300, t400, t500, t600;
    private final String psSvg;
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), veil = new Paint();
    private final Paint rail = new Paint(), lit = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF screen;
    private Bitmap picture;

    String kind;                              // "settings", "inputs", "apps"; null when closed
    private String title = "";
    final List<Row> rows = new ArrayList<>();
    int at;
    private boolean compact;                  // All apps: smaller rows so eleven fit (mockup .pC.apps)
    private float[] amt = new float[0], from = new float[0];
    private int target;
    private float scroll, scrollFrom, scrollTo, rise;
    private ValueAnimator focusAnim, openAnim;

    NStage(Context c, NUi ui, Typeface t300, Typeface t400, Typeface t500, Typeface t600, String psSvg) {
        super(c);
        this.ui = ui; this.t300 = t300; this.t400 = t400; this.t500 = t500; this.t600 = t600; this.psSvg = psSvg;
        setWillNotDraw(false);
        screen = new RectF(0, 0, ui.w, ui.h);
        // mockup .vC .veil: 90deg .55 -> .30 at 60% -> .22, a little darker here: the glass copy is lighter than frost.jpg
        veil.setShader(new LinearGradient(0, 0, ui.w, 0, new int[] { NUi.argb(0.60f, 0, 0, 0), NUi.argb(0.36f, 0, 0, 0), NUi.argb(0.28f, 0, 0, 0) },
            new float[] { 0f, 0.6f, 1f }, Shader.TileMode.CLAMP));
        rail.setColor(NUi.argb(0.22f, 255, 255, 255));
        lit.setColor(Color.WHITE);
        lit.setShadowLayer(NUi.skRadius(NUi.sigma(px(10))), 0, 0, NUi.argb(0.6f, 255, 255, 255));
        setAlpha(0);
        setVisibility(INVISIBLE);
    }

    /**
     * Told when this whole screen is fully up (true) and when it starts to go (false): Home under it is then not
     * drawn at all (2026-11-25 measurement: drawing it unseen made these screens 6-8 % janky, GPU near its limit).
     */
    java.util.function.Consumer<Boolean> covers;
    private void cover(boolean on) { if (covers != null) covers.accept(on); }

    private float px(float css) { return ui.px(css); }
    boolean isOpen() { return kind != null; }

    /** The frosted picture behind (a copy of the scene's glass: the scene's own bitmaps go when the scene changes). */
    void setPicture(Bitmap glass) {
        if (glass == null || glass.isRecycled()) return;
        Bitmap b = Bitmap.createScaledBitmap(glass, Math.max(1, ui.w / 4), Math.max(1, ui.h / 4), true);
        b.setHasAlpha(false);
        picture = NUi.gpu(b);
        invalidate();
    }

    /** Opens (or, when already open, swaps the rows in place keeping the chosen row where it can). */
    void show(String kind, String title, List<Row> rows, int focus) {
        boolean was = isOpen();
        this.kind = kind;
        this.title = title;
        this.rows.clear();
        this.rows.addAll(rows);
        compact = "apps".equals(kind);
        at = Math.max(0, Math.min(rows.size() - 1, focus));
        amt = new float[rows.size()];
        from = new float[rows.size()];
        if (at >= 0 && at < amt.length) amt[at] = 1;
        target = at;
        scroll = scrollTo = scrollFor(at);
        invalidate();
        if (was) return;
        if (openAnim != null) openAnim.cancel();
        setVisibility(VISIBLE);
        animate().cancel();
        animate().alpha(1).setDuration(NUi.ms(320)).setInterpolator(NUi.EASE);
        rise = px(24);
        openAnim = ValueAnimator.ofFloat(rise, 0);
        openAnim.setDuration(NUi.ms(420));
        openAnim.setInterpolator(NUi.GLIDE);
        openAnim.addUpdateListener(a -> { rise = (float) a.getAnimatedValue(); invalidate(); });
        openAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(Animator a) { rise = 0; invalidate(); }
            @Override public void onAnimationEnd(Animator a) { rise = 0; invalidate(); }
        });
        openAnim.start();
        removeCallbacks(settleOpen);
        postDelayed(settleOpen, 700);   // where it belongs, whether or not the animations ran to their end
    }

    private final Runnable settleOpen = () -> { if (isOpen()) { animate().cancel(); setAlpha(1); rise = 0; invalidate(); cover(true); } };

    /** Closes; `gone` runs once it is off the screen (also when the fade is cut short). */
    void close(boolean animate, Runnable gone) {
        if (!isOpen()) { if (gone != null) gone.run(); return; }
        kind = null;
        cover(false);
        removeCallbacks(settleOpen);
        if (openAnim != null) openAnim.cancel();
        if (focusAnim != null) focusAnim.cancel();
        animate().cancel();
        if (!animate) { setAlpha(0); setVisibility(INVISIBLE); if (gone != null) gone.run(); return; }
        final boolean[] done = { false };
        final Runnable away = () -> {
            if (done[0]) return;
            done[0] = true;
            if (!isOpen()) { animate().cancel(); setAlpha(0); setVisibility(INVISIBLE); }
            if (gone != null) gone.run();
        };
        animate().alpha(0).setDuration(NUi.ms(240)).setInterpolator(NUi.EASE).withEndAction(away);
        postDelayed(away, 400);
    }

    /** The chosen row's place changes. Up and down only; false at the ends (the edge sound). */
    boolean arrow(int dx, int dy) {
        if (dy == 0 || rows.isEmpty()) return false;
        int to = at + dy;
        if (to < 0 || to >= rows.size()) return false;
        focus(to);
        return true;
    }

    Row chosen() { return at >= 0 && at < rows.size() ? rows.get(at) : null; }

    /** One row redrawn with new content (All apps after hold OK: the tick changes). */
    void replace(int i, Row r) { if (i >= 0 && i < rows.size()) { rows.set(i, r); invalidate(); } }

    private void focus(int to) {
        if (focusAnim != null) focusAnim.cancel();
        System.arraycopy(amt, 0, from, 0, amt.length);
        at = to;
        target = to;
        scrollFrom = scroll;
        scrollTo = scrollFor(to);
        focusAnim = ValueAnimator.ofFloat(0, 1);
        focusAnim.setDuration(NUi.ms(260));
        focusAnim.setInterpolator(NUi.FOCUS);
        focusAnim.addUpdateListener(a -> {
            float p = (float) a.getAnimatedValue();
            for (int i = 0; i < amt.length; i++) amt[i] = from[i] + ((i == target ? 1 : 0) - from[i]) * p;
            scroll = scrollFrom + (scrollTo - scrollFrom) * p;
            invalidate();
        });
        focusAnim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(Animator a) { finish(); }
            @Override public void onAnimationEnd(Animator a) { finish(); }
        });
        focusAnim.start();
    }

    private void finish() { for (int i = 0; i < amt.length; i++) amt[i] = i == target ? 1 : 0; scroll = scrollTo; invalidate(); }

    /** Everything at its place at once (Home went off screen, a test picture). */
    void settle() {
        if (focusAnim != null) focusAnim.cancel();
        if (openAnim != null) openAnim.cancel();
        removeCallbacks(settleOpen);
        if (isOpen()) { animate().cancel(); setAlpha(1); setVisibility(VISIBLE); cover(true); }
        rise = 0;
        finish();
    }

    // ---------------- layout (mockup .pC: left 112, title top 150 72/300; apps: top 110) ----------------

    private float titleTop() { return px(compact ? 110 : 150); }
    private float rowH() { return px(compact ? 62 : 70); }
    private float rowsTop() { return titleTop() + px(86) + px(compact ? 30 : 44); }
    private float rowsBottom() { return ui.h - px(84); }

    /** How far the rows are scrolled so row i shows whole, with one row of the list seen past it where there is one. */
    private float scrollFor(int i) {
        float h = rowH(), room = rowsBottom() - rowsTop(), total = rows.size() * h;
        if (total <= room) return 0;
        float want = scroll;
        float top = i * h - (i > 0 ? h : 0), bottom = (i + 1) * h + (i < rows.size() - 1 ? h : 0);
        if (top < want) want = top;
        if (bottom > want + room) want = bottom - room;
        return Math.max(0, Math.min(total - room, want));
    }

    @Override protected void onDraw(Canvas c) {
        if (picture != null) c.drawBitmap(picture, null, screen, pic); else c.drawColor(0xFF0C0F12);
        c.drawRect(screen, veil);
        if (rows.isEmpty() && title.isEmpty()) return;
        float left = px(112), y0 = rise;
        ui.textShadow(txt);
        // the title: big and light (mockup .pC .big 72/300, -1 px)
        txt.setTypeface(t300);
        txt.setTextSize(px(72));
        txt.setLetterSpacing(-1f / 72f);
        txt.setColor(0xFFF5F6F3);
        c.drawText(title, left, NList.baseline(txt, titleTop() + y0, px(86)), txt);
        txt.setLetterSpacing(0);
        // the rows, clipped to their area when they scroll
        float top = rowsTop() + y0, h = rowH(), bottom = rowsBottom() + y0;
        float railX = left - px(26);
        c.save();
        c.clipRect(0, top - px(4), ui.w, bottom);
        float listTop = top - scroll, listBottom = listTop + rows.size() * h;
        c.drawRect(railX, Math.max(top, listTop + px(6)), railX + Math.max(1, ui.u), Math.min(bottom, listBottom - px(6)), rail);
        for (int i = 0; i < rows.size(); i++) {
            float rt = listTop + i * h;
            if (rt + h < top || rt > bottom) continue;
            drawRow(c, rows.get(i), i < amt.length ? amt[i] : 0, left, rt, h, railX);
        }
        c.restore();
        // a long list: a soft fade where more rows wait above or below
        if (scroll > 1) fade(c, top - px(4), top + px(70), true);
        if (listBottom > bottom + 1) fade(c, bottom - px(90), bottom, false);
    }

    private final Paint fadeTop = new Paint(), fadeBottom = new Paint();
    private float fadeTopY = Float.NaN, fadeBottomY = Float.NaN;

    private void fade(Canvas c, float y0, float y1, boolean atTop) {
        // the frosted picture again over the cut rows, fading out: the rows seem to go under the glass
        // (the paint is made again only when its place moves: the open rise; not on every scrolling frame)
        Paint p = atTop ? fadeTop : fadeBottom;
        if (y0 != (atTop ? fadeTopY : fadeBottomY)) {
            // DST_OUT takes the cover away where this is solid: the cover stays whole at the edge, gone further in
            int solid = 0xFF000000;
            p.setShader(new LinearGradient(0, y0, 0, y1, atTop ? 0 : solid, atTop ? solid : 0, Shader.TileMode.CLAMP));
            if (p.getXfermode() == null) p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
            if (atTop) fadeTopY = y0; else fadeBottomY = y0;
        }
        int layer = c.saveLayer(0, y0, px(1100), y1, null);
        if (picture != null) c.drawBitmap(picture, null, screen, pic);
        c.drawRect(0, y0, ui.w, y1, veil);
        c.drawRect(0, y0, px(1100), y1, p);
        c.restoreToCount(layer);
    }

    private void drawRow(Canvas c, Row r, float a, float left, float top, float h, float railX) {
        float size = px((compact ? 32 : 34) + 4 * a);
        txt.setTypeface(a > 0.5f ? t600 : t500);
        txt.setTextSize(size);
        int col = NUi.argb(DIM + (1 - DIM) * a, 245, 246, 243);
        txt.setColor(col);
        float x = left + px(30) * a, cy = top + h / 2f;
        // the icon (Settings, Inputs): 34 px line icon, or the PlayStation mark, 22 px before the name
        if (r.ps && psSvg != null && !psSvg.isEmpty()) {
            float lw = px(34), lh = lw * 154.81912f / 200f;
            Path pl = NSvg.icon(psSvg, 200f, lw, x, cy - lh / 2f);
            pl.setFillType(Path.FillType.EVEN_ODD);
            Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
            wp.setColor(col);
            ui.textShadow(wp);
            c.drawPath(pl, wp);
            x += px(34 + 22);
        } else if (r.icon != null) {
            float is = px(34);
            Paint ip = NUi.stroke(is, col, 1.6f);
            ui.textShadow(ip);
            c.drawPath(NSvg.icon(r.icon, 24, is, x, cy - is / 2f), ip);
            x += px(34 + 22);
        }
        float base = NList.baseline(txt, top, h);
        c.drawText(r.name, x, base, txt);
        x += txt.measureText(r.name);
        if (r.dot != DOT_NONE) {   // 12 px, its own glow, 16 px after the name (mockup .dot)
            int dc = r.dot == DOT_ON ? GREEN : RED;
            dot.setColor(dc);
            dot.setShadowLayer(NUi.skRadius(NUi.sigma(px(10))), 0, 0, (dc & 0x00FFFFFF) | 0xA0000000);
            c.drawCircle(x + px(16 + 6), cy, px(6), dot);
            x += px(16 + 12);
        }
        if (r.tick) {              // on Home: a soft 22 px tick, 14 px after the name (mockup .tick, .55 of the row)
            float ts = px(22);
            Paint tp = NUi.stroke(ts, NUi.argb((DIM + (1 - DIM) * a) * 0.55f, 245, 246, 243), 2f);
            c.drawPath(NSvg.icon(NSvg.CHECK, 24, ts, x + px(14), cy - ts / 2f), tp);
        }
        if (a > 0.01f) {           // the lit piece of the rail
            lit.setAlpha(NUi.alpha(a));
            c.drawRoundRect(railX - px(0.5f), top + px(10), railX + px(1.5f), top + h - px(10), px(1), px(1), lit);
        }
    }

    @Override public boolean hasOverlappingRendering() { return true; }
}
