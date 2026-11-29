package app.valerion.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * The clock, the date and the weather line (mockup .ck.c3.c4: left 112, top 72), for Home (NList) and the screensaver
 * (HomeDream, since 2026-11-25: it drew the old dock clock until the owner saw it). It sits at the screen's top left.
 */
final class NClock extends View {
    private static final int INK = 0xFFF5F6F3, AMBER = 0xFFF2B45A;
    static final String WARN = "<path d=\"M12 3.5 2.5 20h19z\"/><path d=\"M12 10v4.5M12 17.3v.01\"/>";

    private final NUi ui;
    private final Typeface tClock, t400, t500, t600;
    private float focus;   // the weather line has the focus (0..1, animated by NList)
    private String time = "", date = "", warn;
    private NCommon.Weather wx;
    private Bitmap frost;
    private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG), drop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), lineShade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Rect digit = new android.graphics.Rect();

    NClock(Context c, NUi ui) {
        super(c);
        this.ui = ui;
        tClock = c.getResources().getFont(R.font.onest_300);   // the clock keeps its own thin weight (owner's 3b)
        t400 = c.getResources().getFont(R.font.onest_500);   // one step heavier, as NList's (owner's text "C")
        t500 = c.getResources().getFont(R.font.onest_500);
        t600 = c.getResources().getFont(R.font.onest_600);
        setWillNotDraw(false);
        // the frosted picture, lighter (mockup: v * 1.3 + 20, then * 1.35): the digits read on dark pictures too
        ColorMatrix m = new ColorMatrix(new float[] { 1.5f, 0, 0, 0, 16, 0, 1.5f, 0, 0, 16, 0, 0, 1.5f, 0, 16, 0, 0, 0, 1, 0 });
        glass.setColorFilter(new ColorMatrixColorFilter(m));
        hi.setColor(NUi.argb(0.30f, 255, 255, 255));
        drop.setColor(NUi.argb(0.35f, 0, 0, 0));
        drop.setMaskFilter(new BlurMaskFilter(NUi.skRadius(NUi.sigma(px(24))), BlurMaskFilter.Blur.NORMAL));
        line.setColor(NUi.argb(0.70f, 245, 246, 243));
        line.setShadowLayer(NUi.skRadius(NUi.sigma(px(12))), 0, 0, NUi.argb(0.25f, 255, 255, 255));
        lineShade.setColor(NUi.argb(0.30f, 0, 0, 0));
        lineShade.setMaskFilter(new BlurMaskFilter(NUi.skRadius(NUi.sigma(px(14))), BlurMaskFilter.Blur.NORMAL));
    }

    void setTime(String t) { if (!t.equals(time)) { time = t; invalidate(); } }
    void setDate(String d) { if (!d.equals(date)) { date = d; invalidate(); } }
    void setWeather(NCommon.Weather w) { wx = w; invalidate(); }
    void setWarning(String w) { warn = w; invalidate(); }
    boolean hasWeather() { return wx != null; }
    void setFocus(float f) { if (f != focus) { focus = f; invalidate(); } }
    private float px(float css) { return ui.px(css); }

    void setFrost(Bitmap b) {
        if (b == frost) return;
        frost = b;
        if (b == null) { glass.setShader(null); invalidate(); return; }
        BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float k = ui.w / (float) b.getWidth();
        m.setScale(k, k);   // this view sits at the screen's top left: screen and view coordinates are the same
        s.setLocalMatrix(m);
        glass.setShader(s);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (time.length() < 5) return;
        String hh = time.substring(0, 2), mm = time.substring(3, 5);
        float left = px(112), top = px(72);
        // clock 3b (owner 2026-11-24: "11 11" with small raised minutes looked odd): hours | minutes, both 140 px
        // weight 300, glass; the minutes quieter (.62); between them a thin line the digits' height (mockup
        // clocks.html?s=b2): 1.5 px, white .7, a soft glow. Row box 140 tall at the top.
        for (Paint p : new Paint[] { glass, hi, drop }) { p.setTypeface(tClock); p.setTextSize(px(140)); p.setLetterSpacing(-1f / 140f); }
        if (glass.getShader() == null) glass.setColor(INK);
        float rowH = px(140), base = NList.baseline(glass, top, rowH);
        float hw = glass.measureText(hh);
        c.drawText(hh, left, base + px(6), drop);
        c.drawText(hh, left, base + px(1), hi);
        c.drawText(hh, left, base, glass);
        // the line from a little above the digits' tops to a little below their feet (the digits' own height)
        glass.getTextBounds("0", 0, 1, digit);
        float lx = left + hw + px(28), ly0 = base + digit.top - px(8), ly1 = base + px(8);
        c.drawRect(lx - px(1), ly0 + px(3), lx + px(2.5f), ly1 + px(3), lineShade);
        c.drawRect(lx, ly0, lx + px(1.5f), ly1, line);
        float mx = lx + px(1.5f) + px(28);
        int ga = glass.getAlpha(), ha = hi.getAlpha(), da = drop.getAlpha();
        glass.setAlpha(Math.round(ga * 0.62f)); hi.setAlpha(Math.round(ha * 0.62f)); drop.setAlpha(Math.round(da * 0.62f));
        c.drawText(mm, mx, base + px(6), drop);
        c.drawText(mm, mx, base + px(1), hi);
        c.drawText(mm, mx, base, glass);
        glass.setAlpha(ga); hi.setAlpha(ha); drop.setAlpha(da);
        // the date (top 150) and the weather line (top 188), 25 px, .74, the text shadow
        txt.setTextSize(px(25));
        txt.setLetterSpacing(0);
        ui.textShadow(txt);
        txt.setTypeface(t400);
        txt.setColor(NUi.argb(NList.REST, 245, 246, 243));
        float dateTop = top + px(150), lineH = px(36);
        if (!date.isEmpty()) c.drawText(date, left + px(4), NList.baseline(txt, dateTop, lineH), txt);
        if (wx == null) return;
        // focused (Up from the first app, 2026-11-24): white, bolder, a step right, a chevron, the rail's lit piece
        float fa = focus, y = top + px(186), x = left + px(4) + px(30) * fa, is = px(28);
        int wcol = NUi.argb(NList.REST + (1 - NList.REST) * fa, 245, 246, 243);
        if (fa > 0.01f) {
            Paint litp = new Paint(Paint.ANTI_ALIAS_FLAG);
            litp.setColor(Color.WHITE);
            litp.setAlpha(NUi.alpha(fa));
            litp.setShadowLayer(NUi.skRadius(NUi.sigma(px(10))), 0, 0, NUi.argb(0.6f * fa, 255, 255, 255));
            float rx = px(112 - 26);
            c.drawRoundRect(rx - px(0.5f), y + px(6), rx + px(1.5f), y + lineH - px(6), px(1), px(1), litp);
        }
        txt.setTypeface(fa > 0.5f ? t600 : t400);
        txt.setColor(wcol);
        String[] w = NCommon.words(wx.code);
        Path icon = NSvg.icon(weatherIcon(w[1], wx.day == 0), 24, is, x, y + (lineH - is) / 2f);
        Paint ip = NUi.stroke(is, wcol, 1.5f);
        ui.textShadow(ip);
        c.drawPath(icon, ip);
        x += is + px(10);
        String t = Forecast.deg(wx.temp) + (w[0].isEmpty() ? "" : " " + w[0]);
        c.drawText(t, x, NList.baseline(txt, y, lineH), txt);
        x += txt.measureText(t);
        if (warn == null || warn.isEmpty()) { chevron(c, x, y, lineH, fa); return; }
        x += px(22);
        float ws = px(26);
        Paint wp = NUi.stroke(ws, AMBER, 1.8f);
        ui.textShadow(wp);
        c.drawPath(NSvg.icon(WARN, 24, ws, x, y + (lineH - ws) / 2f), wp);
        x += ws + px(8);
        txt.setTypeface(t500);
        txt.setColor(AMBER);
        c.drawText(warn, x, NList.baseline(txt, y, lineH), txt);
        chevron(c, x + txt.measureText(warn), y, lineH, fa);
    }

    /** "More here" after the focused weather line (fades with the focus). */
    private void chevron(Canvas c, float x, float y, float lineH, float fa) {
        if (fa <= 0.01f) return;
        float cs = px(20);
        Paint cp = NUi.stroke(cs, NUi.argb(fa, 245, 246, 243), 2.2f);
        c.drawPath(NSvg.icon(NSvg.MORE, 24, cs, x + px(12), y + (lineH - cs) / 2f), cp);
    }

    @Override public boolean hasOverlappingRendering() { return true; }

    private static String weatherIcon(String kind, boolean night) {
        switch (kind) {
            case "sun": return night ? NSvg.WX_MOON : NSvg.WX_SUN;
            case "rain": return NSvg.WX_RAIN;
            case "snow": return NSvg.WX_SNOW;
            case "fog": return NSvg.WX_FOG;
            default: return NSvg.WX_CLOUD;
        }
    }
}
