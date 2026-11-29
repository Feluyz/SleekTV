package app.valerion.home;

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

/**
 * The weather screen (owner 2026-11-24: F1 "with as much as Apple Weather shows"; mockup
 * home-launcher/build/design-2026-11-24/forecast.html = panels/wx-full.png). Whole screen over the frosted picture like
 * Settings: left the weather now, the warning, the next 12 hours and ten days (a low-high bar each, a dot for now);
 * right ten flat detail tiles. Read only: Back, Left or OK closes. The content is drawn once into a picture (it does
 * not change while open), only the picture fades and rises. Numbers are the mockup's CSS px (1920 x 1080).
 */
final class NForecast extends View {
    private static final int INK = 0xFFF5F6F3, AMBER = 0xFFF2B45A, RAIN = 0xEBA0C8FF;
    static final float REST = 0.74f, SOFT = 0.60f;
    private static final float FAINT = 0.16f;

    private final NUi ui;
    private final Typeface t300, t400, t500, t600;
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), veil = new Paint();
    private final RectF screen;
    private Bitmap picture, content;
    private boolean open;
    private float rise;
    private android.animation.ValueAnimator openAnim;
    private Forecast shown;
    private String state;   // null (shown), "loading", "failed"
    private String shownWarn;

    NForecast(Context c, NUi ui, Typeface t300, Typeface t400, Typeface t500, Typeface t600) {
        super(c);
        this.ui = ui; this.t300 = t300; this.t400 = t400; this.t500 = t500; this.t600 = t600;
        setWillNotDraw(false);
        screen = new RectF(0, 0, ui.w, ui.h);
        // mockup .veil: 90deg .60 -> .40 at 55% -> .36
        veil.setShader(new LinearGradient(0, 0, ui.w, 0, new int[] { NUi.argb(0.60f, 0, 0, 0), NUi.argb(0.40f, 0, 0, 0), NUi.argb(0.36f, 0, 0, 0) },
            new float[] { 0f, 0.55f, 1f }, Shader.TileMode.CLAMP));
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
    boolean isOpen() { return open; }

    void setPicture(Bitmap glass) {
        if (glass == null || glass.isRecycled()) return;
        Bitmap b = Bitmap.createScaledBitmap(glass, Math.max(1, ui.w / 4), Math.max(1, ui.h / 4), true);
        b.setHasAlpha(false);
        picture = NUi.gpu(b);
        invalidate();
    }

    /** What to show: a forecast, or (f null) "loading" / "failed". Drawn again only when it changed. */
    void set(Forecast f, String noneState) {
        String st = f == null ? noneState : null;
        // the warning is set on the same reading later (and goes when it ends): it counts as a change too
        String warn = f == null ? null : f.warnWord + "|" + f.warnText;
        if (f == shown && java.util.Objects.equals(st, state) && java.util.Objects.equals(warn, shownWarn) && content != null) return;
        shown = f;
        state = st;
        shownWarn = warn;
        drawContent();
        invalidate();
    }

    void open() {
        if (open) return;
        open = true;
        setVisibility(VISIBLE);
        animate().cancel();
        animate().alpha(1).setDuration(NUi.ms(320)).setInterpolator(NUi.EASE);
        if (openAnim != null) openAnim.cancel();
        rise = px(24);
        openAnim = android.animation.ValueAnimator.ofFloat(rise, 0);
        openAnim.setDuration(NUi.ms(420));
        openAnim.setInterpolator(NUi.GLIDE);
        openAnim.addUpdateListener(a -> { rise = (float) a.getAnimatedValue(); invalidate(); });
        openAnim.start();
        removeCallbacks(settle);
        postDelayed(settle, 700);   // in place whether or not the animations ran to their end
    }

    private final Runnable settle = () -> { if (open) { animate().cancel(); setAlpha(1); rise = 0; invalidate(); cover(true); } };

    void close(boolean animate) {
        if (!open) return;
        open = false;
        cover(false);
        removeCallbacks(settle);
        if (openAnim != null) openAnim.cancel();
        animate().cancel();
        if (!animate) { away.run(); return; }
        animate().alpha(0).setDuration(NUi.ms(240)).setInterpolator(NUi.EASE);
        postDelayed(away, 320);
    }

    /**
     * Off the screen: its drawn content goes too (8 MB; 2026-11-25 bug hunt: it stayed in memory for good after the
     * first look); set() draws it again on the next open.
     */
    private final Runnable away = () -> {
        if (open) return;
        animate().cancel();
        setAlpha(0);
        setVisibility(INVISIBLE);
        if (content != null) { content.recycle(); content = null; }
    };

    @Override protected void onDraw(Canvas c) {
        if (picture != null) c.drawBitmap(picture, null, screen, pic); else c.drawColor(0xFF0C0F12);
        c.drawRect(screen, veil);
        if (content != null) c.drawBitmap(content, 0, rise, null);
    }

    // =====================================================================================================
    // The content, drawn once
    // =====================================================================================================

    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private void drawContent() {
        if (content == null || content.isRecycled()) content = Bitmap.createBitmap(ui.w, ui.h, Bitmap.Config.ARGB_8888);
        content.eraseColor(Color.TRANSPARENT);
        Canvas c = new Canvas(content);
        ui.textShadow(txt);
        float left = px(112);
        text(c, "Tallinn", left, px(96), px(64), t300, INK, -1f / 64f, px(64));
        Forecast f = shown;
        if (f == null) {
            text(c, "failed".equals(state) ? "The forecast can’t be reached right now. Try again in a while." : "Getting the forecast…",
                left, px(190), px(26), t400, a(REST), 0, px(40));
            return;
        }
        drawNow(c, f, left);
        drawHours(c, f, left);
        drawDays(c, f, left);
        drawTiles(c, f);
    }

    /** The weather now (mockup .now): 112 px degrees, an icon, the condition and high / low / feels like. */
    private void drawNow(Canvas c, Forecast f, float left) {
        float top = px(178);
        String d = Forecast.deg(f.temp);
        float w = text(c, d, left, top, px(112), t300, INK, -3f / 112f, px(112));
        float x = left + w + px(26), is = px(56);
        icon(c, iconFor(f.code, f.day), x, top + px(56) - is / 2f, is, INK, 1.4f);
        x += is + px(26);
        String[] words = NCommon.words(Math.max(0, f.code));
        text(c, f.code < 0 ? "" : words[0], x, top + px(20), px(30), t500, INK, 0, px(38));
        // only the parts known (2026-11-25 weather demo: a reply without them read "H —  L — · Feels like —")
        String hl = Double.isNaN(f.hiToday) || Double.isNaN(f.loToday) ? "" : "H " + Forecast.deg(f.hiToday) + "  L " + Forecast.deg(f.loToday);
        if (!Double.isNaN(f.feels)) hl += (hl.isEmpty() ? "" : " · ") + "Feels like " + Forecast.deg(f.feels);
        text(c, hl, x, top + px(62), px(22), t400, a(REST), 0, px(30));
        if (f.warnWord != null && !f.warnWord.isEmpty()) {
            float wy = px(308), ws = px(22);
            icon(c, NClock.WARN, left, wy + (px(28) - ws) / 2f, ws, AMBER, 1.8f);
            float wx = left + ws + px(10);
            wx += text(c, f.warnWord, wx, wy, px(21), t500, AMBER, 0, px(28));
            if (f.warnText != null && !f.warnText.isEmpty())
                text(c, "  · " + f.warnText, wx, wy, px(21), t400, NUi.argb(0.75f, 242, 180, 90), 0, px(28));
        }
    }

    /** The next 12 hours (mockup .hours): a sentence, a hairline, then time, icon, degrees and rain chance. */
    private void drawHours(Canvas c, Forecast f, float left) {
        text(c, f.summary, left, px(366), px(20), t400, a(REST), 0, px(28));
        if (f.hours.isEmpty()) return;   // no hours in the reply: no line over nothing
        hair(c, left, left + px(860), px(406));
        for (int i = 0; i < f.hours.size(); i++) {
            Forecast.Hour h = f.hours.get(i);
            float cx = left + px(35) + i * px(70);
            center(c, h.label, cx, px(422), px(18), i == 0 ? t600 : t400, i == 0 ? INK : a(SOFT), px(24));
            float is = px(28);
            icon(c, iconFor(h.code, h.day), cx - is / 2f, px(456), is, INK, 1.6f);
            center(c, Forecast.deg(h.temp), cx, px(492), px(22), t500, INK, px(30));
            if (h.pop >= 30) center(c, h.pop + "%", cx, px(530), px(15), t400, RAIN, px(22));
        }
    }

    /** Ten days (mockup .days): name, icon, rain chance, low, the bar over the week's span, high. */
    private void drawDays(Canvas c, Forecast f, float left) {
        if (f.days.isEmpty()) return;   // no days in the reply: no caption over nothing (2026-11-25 weather demo)
        float capY = px(582);
        icon(c, "<rect x=\"3.5\" y=\"5\" width=\"17\" height=\"15\" rx=\"2\"/><path d=\"M3.5 9.5h17M8 3v4M16 3v4\"/>", left, capY + px(2), px(18), a(SOFT), 1.8f);
        caps(c, "10-day forecast", left + px(26), capY, a(SOFT));
        double[] span = f.span();
        float top = px(613), rowH = px(39);
        for (int i = 0; i < f.days.size(); i++) {
            Forecast.Day d = f.days.get(i);
            float rt = top + i * rowH, cy = rt + rowH / 2f;
            hair(c, left, left + px(860), rt, 0.08f);
            text(c, d.label, left, rt, px(23), i == 0 ? t600 : t500, i == 0 ? INK : a(REST), 0, rowH);
            icon(c, iconFor(d.code, true), left + px(120), cy - px(12), px(24), a(REST), 1.6f);
            if (d.pop >= 30) text(c, d.pop + "%", left + px(162), rt, px(16), t400, RAIN, 0, rowH);
            right(c, Forecast.deg(d.lo), left + px(284), rt, px(23), t400, a(SOFT), rowH);
            float bx = left + px(302), bw = px(300);
            Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
            track.setColor(NUi.argb(FAINT, 245, 246, 243));
            c.drawRoundRect(bx, cy - px(2), bx + bw, cy + px(2), px(2), px(2), track);
            if (span != null && !Double.isNaN(d.lo) && !Double.isNaN(d.hi)) {
                float a0 = bx + bw * (float) ((d.lo - span[0]) / (span[1] - span[0])), a1 = bx + bw * (float) ((d.hi - span[0]) / (span[1] - span[0]));
                if (a1 - a0 < px(6)) { float m = (a0 + a1) / 2f; a0 = m - px(3); a1 = m + px(3); }
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setShader(new LinearGradient(a0, 0, a1, 0, NUi.argb(0.9f, 150, 195, 255), NUi.argb(0.95f, 255, 226, 180), Shader.TileMode.CLAMP));
                c.drawRoundRect(a0, cy - px(2), a1, cy + px(2), px(2), px(2), fill);
                if (i == 0 && !Double.isNaN(f.temp)) {   // where it is now, within today
                    float nx = bx + bw * (float) Math.max(0, Math.min(1, (f.temp - span[0]) / (span[1] - span[0])));
                    Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                    ring.setColor(NUi.argb(0.35f, 0, 0, 0));
                    c.drawCircle(nx, cy, px(7), ring);
                    ring.setColor(Color.WHITE);
                    c.drawCircle(nx, cy, px(5), ring);
                }
            }
            text(c, Forecast.deg(d.hi), left + px(620), rt, px(23), t500, INK, 0, rowH);
        }
    }

    /** Ten flat tiles in two columns (mockup .right): a hairline, the caption, the value, a note. */
    private void drawTiles(Canvas c, Forecast f) {
        float x0 = px(1060), colW = px(352), gap = px(44), y0 = px(104), tileH = px(176);
        String speed = Double.isNaN(f.wind) ? "—" : String.valueOf(Math.round(f.wind));
        String gust = Double.isNaN(f.gust) ? "" : "Gusts " + Math.round(f.gust) + " m/s" + (Double.isNaN(f.windFrom) ? "." : ", from the " + Forecast.compass(f.windFrom) + ".");
        String rain = Double.isNaN(f.rainToday) ? "—" : (f.rainToday < 0.05 ? "0" : String.format(java.util.Locale.ROOT, "%.1f", f.rainToday));
        String uvv = Double.isNaN(f.uv) ? "—" : String.valueOf(Math.round(f.uv));
        String uvNote = Double.isNaN(f.uvMaxToday) ? "" : Math.round(f.uvMaxToday) <= 2 ? "Low all day." : "Up to " + Math.round(f.uvMaxToday) + " today.";
        String vis = Double.isNaN(f.visibilityKm) ? "—" : f.visibilityKm < 1 ? String.format(java.util.Locale.ROOT, "%.1f", f.visibilityKm) : String.valueOf(Math.round(f.visibilityKm));
        Object[][] tiles = {
            { WIND, "Wind", speed, "m/s", gust, "wind" },
            { THERMO, "Feels like", Forecast.deg(f.feels), "", f.feelsNote(), null },
            { DROP, "Humidity", Double.isNaN(f.humidity) ? "—" : Math.round(f.humidity) + "%", "", Double.isNaN(f.dew) ? "" : "Dew point " + Forecast.deg(f.dew) + " right now.", null },
            { UMB, "Precipitation", rain, "mm", Double.isNaN(f.rainToday) ? "" : f.nextRain == null ? "Today." : "Today. " + f.nextRain, null },
            { NSvg.WX_SUN, "UV index", uvv, Forecast.uvWord(f.uv), uvNote, null },
            { RISE, f.sunTitle == null ? "Sunrise" : f.sunTitle, f.sunTime == null ? "—" : f.sunTime, "", f.sunNote == null ? "" : f.sunNote, null },
            { EYE, "Visibility", vis, "km", Forecast.visibilityNote(f.visibilityKm, f.code), null },
            { NSvg.GAUGE, "Pressure", Double.isNaN(f.pressure) ? "—" : String.valueOf(Math.round(f.pressure)), "hPa", f.pressureTrend == null ? "" : f.pressureTrend + ".", "pressure" },
            { LEAF, "Air quality", f.aqi < 0 ? "—" : String.valueOf(f.aqi), Forecast.aqiWord(f.aqi), f.aqi < 0 ? "Not available right now." : null, "aqi" },
            { NSvg.WX_MOON, "Moon", Forecast.moonName(f.moonAge), "", Forecast.moonNote(f.moonAge), "moon" },
        };
        for (int k = 0; k < tiles.length; k++) {
            Object[] t = tiles[k];
            float x = x0 + (k % 2) * (colW + gap), top = y0 + (k / 2) * tileH;
            hair(c, x, x + colW, top);
            icon(c, (String) t[0], x, top + px(18), px(18), a(SOFT), 1.8f);
            caps(c, (String) t[1], x + px(26), top + px(16), a(SOFT));
            float vx = x, vTop = top + px(48), vh = px(46);
            String kind = (String) t[5];
            if ("moon".equals(kind) && !Double.isNaN(f.moonAge)) { moon(c, x + px(17), vTop + vh / 2f, px(17), f.moonAge); vx += px(34 + 14); }
            vx += text(c, (String) t[2], vx, vTop, px(40), t400, INK, 0, vh);
            String unit = (String) t[3];
            boolean dash = "—".equals(t[2]);   // missing: the dash alone, no unit or arrow
            if (!dash && unit != null && !unit.isEmpty()) { vx += px(14); vx += text(c, unit, vx, vTop + px(6), px(24), t500, a(REST), 0, vh); }
            if (!dash && "wind".equals(kind) && !Double.isNaN(f.windFrom)) arrow(c, vx + px(14), vTop + vh / 2f, (float) f.windFrom + 180f);
            if ("pressure".equals(kind) && f.pressureTrend != null && !"Steady".equals(f.pressureTrend))
                arrow(c, vx + px(14), vTop + vh / 2f, "Rising".equals(f.pressureTrend) ? 0f : 180f);
            if ("aqi".equals(kind) && f.aqi >= 0) aqiBar(c, x, top + px(110), f.aqi);
            String note = (String) t[4];
            if (note != null && !note.isEmpty()) wrap(c, note, x, top + px(104), colW, px(19), a(REST), px(26));
        }
    }

    // ---------------- drawing helpers ----------------

    private static int a(float alpha) { return NUi.argb(alpha, 245, 246, 243); }

    /** Text in a line box (CSS-like centring); returns its width. */
    private float text(Canvas c, String s, float x, float top, float size, Typeface tf, int colour, float spacing, float lineH) {
        if (s == null || s.isEmpty()) return 0;
        txt.setTypeface(tf); txt.setTextSize(size); txt.setLetterSpacing(spacing); txt.setColor(colour);
        c.drawText(s, x, NList.baseline(txt, top, lineH), txt);
        float w = txt.measureText(s);
        txt.setLetterSpacing(0);
        return w;
    }

    private void center(Canvas c, String s, float cx, float top, float size, Typeface tf, int colour, float lineH) {
        txt.setTypeface(tf); txt.setTextSize(size); txt.setLetterSpacing(0);
        text(c, s, cx - txt.measureText(s) / 2f, top, size, tf, colour, 0, lineH);
    }

    private void right(Canvas c, String s, float rx, float top, float size, Typeface tf, int colour, float lineH) {
        txt.setTypeface(tf); txt.setTextSize(size); txt.setLetterSpacing(0);
        text(c, s, rx - txt.measureText(s), top, size, tf, colour, 0, lineH);
    }

    /** Small capitals with spacing (mockup .cap: 16 px 500, 2 px apart, upper case). */
    private void caps(Canvas c, String s, float x, float top, int colour) {
        text(c, s.toUpperCase(java.util.Locale.ROOT), x, top, px(16), t500, colour, 2f / 16f, px(22));
    }

    /** A note in up to two lines. */
    private void wrap(Canvas c, String s, float x, float top, float width, float size, int colour, float lineH) {
        txt.setTypeface(t400); txt.setTextSize(size); txt.setLetterSpacing(0);
        if (txt.measureText(s) <= width) { text(c, s, x, top, size, t400, colour, 0, lineH); return; }
        int n = txt.breakText(s, true, width, null);
        int cut = s.lastIndexOf(' ', n);
        if (cut <= 0) cut = n;
        text(c, s.substring(0, cut).trim(), x, top, size, t400, colour, 0, lineH);
        String rest = s.substring(cut).trim();
        if (txt.measureText(rest) > width) { int m = txt.breakText(rest, true, width - txt.measureText("…"), null); rest = rest.substring(0, m).trim() + "…"; }
        text(c, rest, x, top + lineH, size, t400, colour, 0, lineH);
    }

    private void hair(Canvas c, float x0, float x1, float y) { hair(c, x0, x1, y, FAINT); }
    private void hair(Canvas c, float x0, float x1, float y, float alpha) {
        Paint p = new Paint();
        p.setColor(NUi.argb(alpha, 245, 246, 243));
        c.drawRect(x0, y, x1, y + Math.max(1, ui.u), p);
    }

    private void icon(Canvas c, String svg, float x, float y, float size, int colour, float width) {
        Paint p = NUi.stroke(size, colour, width);
        ui.textShadow(p);
        c.drawPath(NSvg.icon(svg, 24, size, x, y), p);
    }

    /** An arrow pointing at `deg` (0 up, clockwise), 30 px. */
    private void arrow(Canvas c, float cx, float cy, float deg) {
        c.save();
        c.rotate(deg, cx + px(15), cy);
        icon(c, "<path d=\"M12 19V5M6.5 10.5 12 5l5.5 5.5\"/>", cx, cy - px(15), px(30), INK, 2f);
        c.restore();
    }

    /** The European AQI scale (green to purple) with a dot where the reading is (0..120 across). */
    private void aqiBar(Canvas c, float x, float y, int aqi) {
        float w = px(300);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(x, 0, x + w, 0, new int[] { 0xD95ED38A, 0xD9D7D35E, 0xD9F2A85A, 0xD9E5534B, 0xD99B59D0 },
            new float[] { 0f, 0.35f, 0.6f, 0.8f, 1f }, Shader.TileMode.CLAMP));
        c.drawRoundRect(x, y, x + w, y + px(4), px(2), px(2), p);
        float dx = x + w * Math.max(0, Math.min(1, aqi / 120f));
        Paint d = new Paint(Paint.ANTI_ALIAS_FLAG);
        d.setColor(NUi.argb(0.35f, 0, 0, 0));
        c.drawCircle(dx, y + px(2), px(7), d);
        d.setColor(Color.WHITE);
        c.drawCircle(dx, y + px(2), px(5), d);
    }

    /** The moon as it is: a pale disc, the unlit part shaded (waxing lit on the right, as seen from the north). */
    private void moon(Canvas c, float cx, float cy, float r, double age) {
        Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        lit.setShader(new android.graphics.RadialGradient(cx - r * 0.2f, cy - r * 0.24f, r * 1.2f, 0xFFFBF6E8, 0xFFD9D2BD, Shader.TileMode.CLAMP));
        lit.setShadowLayer(px(14), 0, 0, NUi.argb(0.35f, 255, 248, 225));
        c.drawCircle(cx, cy, r, lit);
        double k = (1 - Math.cos(2 * Math.PI * age / Forecast.SYNODIC)) / 2;   // lit fraction
        if (k > 0.97) return;
        boolean waxing = age < Forecast.SYNODIC / 2;
        Path dark = new Path();
        RectF box = new RectF(cx - r, cy - r, cx + r, cy + r);
        dark.arcTo(box, 90, waxing ? 180 : -180);   // the unlit half: the left while waxing
        float ew = (float) Math.abs(1 - 2 * k) * r;
        RectF ell = new RectF(cx - ew, cy - r, cx + ew, cy + r);
        dark.arcTo(ell, 270, (k < 0.5) == waxing ? 180 : -180);
        dark.close();
        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setColor(NUi.argb(0.78f, 20, 22, 28));
        c.drawPath(dark, sh);
    }

    private static String iconFor(int code, boolean day) {
        if (code < 0) return NSvg.WX_CLOUD;
        String k = NCommon.words(code)[1];
        switch (k) {
            case "sun": return day ? NSvg.WX_SUN : NSvg.WX_MOON;
            case "rain": return NSvg.WX_RAIN;
            case "snow": return NSvg.WX_SNOW;
            case "fog": return NSvg.WX_FOG;
            default: return NSvg.WX_CLOUD;
        }
    }

    static final String WIND = "<path d=\"M3 9h11a3 3 0 1 0-3-3M3 15h15a3 3 0 1 1-3 3\"/>";
    static final String THERMO = "<path d=\"M10 4a2 2 0 0 1 4 0v10a4 4 0 1 1-4 0z\"/>";
    static final String DROP = "<path d=\"M12 3.5c3 4 5 6.6 5 9.5a5 5 0 0 1-10 0c0-2.9 2-5.5 5-9.5z\"/>";
    static final String UMB = "<path d=\"M3 12a9 9 0 0 1 18 0z\"/><path d=\"M12 12v6a2 2 0 0 0 4 0\"/>";
    static final String RISE = "<path d=\"M4 18h16M7 14a5 5 0 0 1 10 0M12 4v5M9.5 6.5 12 4l2.5 2.5\"/>";
    static final String EYE = "<path d=\"M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z\"/><circle cx=\"12\" cy=\"12\" r=\"3\"/>";
    static final String LEAF = "<path d=\"M5 19c0-8 5-13 14-14-1 9-6 14-14 14z\"/><path d=\"M5 19l7-7\"/>";

    @Override public boolean hasOverlappingRendering() { return true; }
}
