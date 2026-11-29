package app.valerion.home;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.List;

/**
 * What Home's parts share: what the screen asks of NativeHome (Host), an input and a weather reading, the time and
 * date words, the weather words, the screensaver's date line, the banner card (Home's messages and Close apps /
 * Clear cache's progress card) and a few timings. (Until 2026-11-25 these lived in NHome, the old dock screen.)
 */
final class NCommon {
    private NCommon() {}

    /** What the screen (NList) asks of the app around it (NativeHome). */
    interface Host {
        void open(NData.App app);
        /** An app is being opened from Home (the tests count these). */
        default void markOpened(String pkg) {}
        void appInfo(NData.App app);
        /** The list changed (moved, or an app put on or taken off): save; rebuild when one came or went. */
        void dockChanged(List<NData.App> apps, boolean rebuild);
        List<Input> inputs();
        void openInput(String id);
        /** Settings > Close apps or Clear cache (HomeClean.CLOSE / CACHE). */
        void clean(int kind);
        void googleTv();
        void allSettings();
        /** The power-on is over: the scene is opaque now (NativeHome lets go of what was under it). */
        void powerOnDone();
        /** The forecast screen opened: read the weather again if the last reading is old. */
        default void forecastWanted() {}
    }

    /** An input (HDMI port) for the Inputs screen. */
    static final class Input {
        final String id, label, sub; final boolean ps, on, known;   // known: a device answers on it over HDMI-CEC
        Input(String id, String label, String sub, boolean ps, boolean on) { this(id, label, sub, ps, on, false); }
        Input(String id, String label, String sub, boolean ps, boolean on, boolean known) {
            this.id = id; this.label = label; this.sub = sub; this.ps = ps; this.on = on; this.known = known;
        }
    }

    /** A weather reading (Open-Meteo): degrees, WMO code, day (1) or night (0), today's high and low, when read. */
    static final class Weather {
        final double temp, hi, lo; final int code, day; final long at;
        Weather(double temp, int code, int day, long at) { this(temp, code, day, Double.NaN, Double.NaN, at); }
        Weather(double temp, int code, int day, double hi, double lo, long at) {
            this.temp = temp; this.code = code; this.day = day; this.hi = hi; this.lo = lo; this.at = at;
        }
    }

    static final String[] DAYS = { "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday" };
    static final String[] MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December" };

    // thread-safe (the worker draws the screensaver's clock too), unlike SimpleDateFormat
    static String timeText(Calendar c) { return String.format(java.util.Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)); }
    static String dateText(Calendar c) { return DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]; }

    static final long IDLE_MS = 45_000;             // then the lights go down
    static final float DIM = 0.38f;                 // black this strong over the picture when they are down (and the screensaver)
    static final long REPEAT_MS = 360;              // a held arrow: one step this often (owner 2026-11-24)

    /** web/app.js wxWords: Open-Meteo's WMO codes in words, and the icon. */
    static String[] words(int c) {
        if (c == 0) return new String[] { "Clear", "sun" };
        if (c <= 2) return new String[] { "Partly cloudy", "cloud" };
        if (c == 3) return new String[] { "Cloudy", "cloud" };
        if (c == 45 || c == 48) return new String[] { "Fog", "fog" };
        if (c >= 51 && c <= 67) return new String[] { "Rain", "rain" };
        if (c >= 71 && c <= 77) return new String[] { "Snow", "snow" };
        if (c >= 80 && c <= 82) return new String[] { "Showers", "rain" };
        if (c >= 85 && c <= 86) return new String[] { "Snow showers", "snow" };
        if (c >= 95) return new String[] { "Thunderstorm", "rain" };
        return new String[] { "", "cloud" };
    }

    // The banner's card, shared with HomeClean's progress card (the same place and look; the card adds a thin bar).
    // Its sizes in rem, in one place: padding, the round icon, the gap after it, the gap above the bar, the bar.
    private static final float B_PAD = 1, B_ICON = 3, B_GAP = 0.875f, B_BAR_GAP = 0.75f, B_BAR = 0.3125f;
    private static NUi.Line bannerTitle(NUi ui) { return new NUi.Line(ui.inter600, ui.rem(1.375f), -0.01f, NUi.TEXT, NUi.INTER_ASC, NUi.INTER_DESC); }
    private static NUi.Line bannerSub(NUi ui) { return new NUi.Line(ui.inter500, ui.rem(1.125f), 0, NUi.TEXT_2, NUi.INTER_ASC, NUi.INTER_DESC); }
    static float bannerMargin(NUi ui) { return NUi.margin(ui.rem(2.5f), ui.rem(1)); }

    /** Where the card goes on the screen: its right edge a button's gap left of the Inputs button, its middle level with the buttons. */
    static RectF bannerBox(NUi ui, String title, String sub, float minW, boolean bar) {
        NUi.Line t = bannerTitle(ui), l = bannerSub(ui);
        float pad = ui.rem(B_PAD), is = ui.rem(B_ICON), gap = ui.rem(B_GAP);
        float text = t.normalHeight() + (sub == null || sub.isEmpty() ? 0 : l.normalHeight()) + (bar ? ui.rem(B_BAR_GAP) + ui.rem(B_BAR) : 0);
        float w = Math.max(minW, pad * 2 + is + gap + Math.max(t.width(title), l.width(sub))), h = Math.max(is, text) + pad * 2;
        float bs = ui.rem(4.5f), right = ui.w - ui.rem(4.5f) - 2 * bs - ui.rem(1.125f) - ui.rem(1.5f);
        float top = ui.rem(3.5f) + (bs - h) / 2f;
        return new RectF(right - w, top, right, top + h);
    }

    /** The progress bar's track inside a card drawn with bar = true. */
    static RectF bannerBar(NUi ui, RectF box) {
        float pad = ui.rem(B_PAD), is = ui.rem(B_ICON), gap = ui.rem(B_GAP), bh = ui.rem(B_BAR);
        float lines = bannerTitle(ui).normalHeight() + bannerSub(ui).normalHeight();
        float y = box.centerY() - (lines + ui.rem(B_BAR_GAP) + bh) / 2f + lines + ui.rem(B_BAR_GAP);
        return new RectF(box.left + pad + is + gap, y, box.right - pad - ui.rem(0.25f), y + bh);
    }

    /**
     * `frost` = the blurred picture behind (scene glass, or a small copy of Home's picture); (sx, sy) = where the box's
     * top left is on the screen. No frost: the old solid card.
     */
    static void drawBanner(NUi ui, Canvas c, RectF box, String icon, String title, String sub, boolean bar, Bitmap frost, float sx, float sy) {
        NUi.Line t = bannerTitle(ui), l = bannerSub(ui);
        float pad = ui.rem(B_PAD), is = ui.rem(B_ICON), gap = ui.rem(B_GAP);
        float th = t.normalHeight(), lh = sub == null || sub.isEmpty() ? 0 : l.normalHeight();   // no sub: the title alone, centred
        glass(ui, c, box, frost, sx, sy, ui.rem(2.5f), ui.rem(1));
        // the symbol alone, no disc behind it (owner 2026-11-25: "remove the grey box behind the checkmark")
        float cx = box.left + pad + is / 2f, cy = box.centerY(), gs = is * 0.72f;
        c.drawPath(NSvg.icon(icon, 24, gs, cx - gs / 2f, cy - gs / 2f), NUi.stroke(gs, NUi.TEXT, 1.7f));
        float x = box.left + pad + is + gap, block = th + lh + (bar ? ui.rem(B_BAR_GAP) + ui.rem(B_BAR) : 0);
        float ty = box.centerY() - block / 2f;
        t.draw(c, title, x, t.baseline(ty, th));
        l.draw(c, sub, x, l.baseline(ty + th, lh));
    }

    // Glass for Home's notices (owner 2026-11-25: "glass effect, not a solid colour; it does not fit"): the blurred
    // picture behind the box shows through, a little darker so white words read on any picture, with a light edge.
    // Shape: the owner's pick "1" of seven (design-2026-11-25/glass-styles*.jpg; "squarer, with some design"): small
    // corners and the rail's lit piece at the left edge, as beside the chosen app on Home.
    static final float GLASS_SAT = 1.25f, GLASS_SHADE = 0.30f, GLASS_SHEEN = 0.10f, GLASS_EDGE = 0.20f;

    /** The soft shadow, then the box filled with `frost` (or a solid colour without one), its sheen, edges and lit piece. */
    static void glass(NUi ui, Canvas c, RectF box, Bitmap frost, float sx, float sy, float shadowBlur, float shadowY) {
        float r = ui.px(6);
        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setColor(NUi.argb(0.4f, 0, 0, 0));
        sh.setMaskFilter(new BlurMaskFilter(NUi.skRadius(NUi.sigma(shadowBlur)), BlurMaskFilter.Blur.NORMAL));
        RectF s = new RectF(box);
        s.offset(0, shadowY);
        c.drawRoundRect(s, r, r, sh);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (frost == null || frost.isRecycled()) {
            p.setColor(NUi.argb(0.86f, 18, 18, 24));
            c.drawRoundRect(box, r, r, p);
            NUi.insetLine(c, NUi::round, box, r, 0, 0, ui.u, NUi.EDGE);
        } else {
            c.save();
            c.clipPath(NUi.round(box, r));
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(GLASS_SAT);
            fp.setColorFilter(new ColorMatrixColorFilter(cm));
            Matrix m = new Matrix();
            float k = ui.w / (float) frost.getWidth();
            m.setScale(k, k);
            m.postTranslate(box.left - sx, box.top - sy);   // the part of the picture that is behind the box on the screen
            c.drawBitmap(frost, m, fp);
            p.setColor(NUi.argb(GLASS_SHADE, 10, 12, 16));
            c.drawRect(box, p);
            p.setShader(new LinearGradient(0, box.top, 0, box.bottom, NUi.argb(GLASS_SHEEN, 255, 255, 255), 0, Shader.TileMode.CLAMP));
            c.drawRect(box, p);
            p.setShader(null);
            c.restore();
            NUi.insetLine(c, NUi::round, box, r, 0, 0, ui.u, NUi.argb(GLASS_EDGE * 0.6f, 255, 255, 255));   // all round
            NUi.insetLine(c, NUi::round, box, r, 0, ui.u, 0, NUi.argb(GLASS_EDGE, 255, 255, 255));          // lit top
        }
        float inset = box.height() * 0.24f;   // the lit piece, as on Home's rail
        p.setColor(NUi.argb(0.92f, 255, 255, 255));
        p.setShadowLayer(NUi.skRadius(NUi.sigma(ui.px(10))), 0, 0, NUi.argb(0.45f, 255, 255, 255));
        c.drawRoundRect(box.left - ui.px(1), box.top + inset, box.left + ui.px(2), box.bottom - inset, ui.px(1), ui.px(1), p);
        p.clearShadowLayer();
    }

    /** A small soft copy of a sharp picture, for glass (HomeClean's card over Home's picture). */
    static Bitmap frostOf(Bitmap src) {
        if (src == null || src.isRecycled()) return null;
        try {
            Bitmap tiny = Bitmap.createScaledBitmap(src, Math.max(1, src.getWidth() / 40), Math.max(1, src.getHeight() / 40), true);
            Bitmap soft = Bitmap.createScaledBitmap(tiny, Math.max(1, src.getWidth() / 8), Math.max(1, src.getHeight() / 8), true);
            if (tiny != soft) tiny.recycle();
            return soft;
        } catch (Throwable t) { return null; }
    }
}
