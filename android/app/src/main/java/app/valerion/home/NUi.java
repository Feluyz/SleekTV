package app.valerion.home;

import android.animation.TimeInterpolator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.animation.PathInterpolator;

/**
 * The native Home's shared look, taken from web/style.css: sizes (1 CSS px of the 1080p page = u screen px),
 * colours, fonts, the tvOS easings, and the helpers that draw CSS's text lines, box shadows and squircles the
 * way Chrome does, so the native screen matches the web one pixel for pixel.
 */
final class NUi {
    static final int TEXT = 0xFFF5F5F7;            // --text
    static final int EDGE = 0x29FFFFFF;            // --edge rgba(255,255,255,0.16)
    static final int TEXT_2 = 0x9EEBEBF5;          // --text-2 rgba(235,235,245,0.62)
    static final int RED = 0xFFFF453A;             // Apple's red for a destructive choice (dark mode)
    static final int GREEN = 0xFF30D158;           // Apple's green (a device that is on)


    // CSS easings (style.css :root)
    static final TimeInterpolator FOCUS = new PathInterpolator(0.22f, 0.9f, 0.3f, 1f);
    static final TimeInterpolator GLIDE = new PathInterpolator(0.32f, 0.72f, 0f, 1f);
    static final TimeInterpolator EASE = new PathInterpolator(0.25f, 0.1f, 0.25f, 1f);
    static final TimeInterpolator EASE_IN_OUT = new PathInterpolator(0.42f, 0f, 0.58f, 1f);
    static final TimeInterpolator SPRING = new PathInterpolator(0.3f, 1.25f, 0.5f, 1f);   // --spring: a little overshoot

    /**
     * CSS blur length to a Gaussian sigma. The spec says half the blur length; checked against Chrome's own
     * pictures (tools/test/native-compare.py).
     */
    static float BLUR_TO_SIGMA = 0.5f;

    // font metrics as Chrome uses them (hhea = typo, USE_TYPO_METRICS): ascent and descent per em, rounded per size
    static final float INTER_ASC = 1984f / 2048f, INTER_DESC = 494f / 2048f;

    /**
     * Android's animator duration scale (Settings > Developer options; Turbo mode set it to 0.5 on the projector).
     * The web Home's CSS times ignore it; the native one divides by it so every move takes the time the owner
     * tuned in the web Home (focus 260 ms, "medium and smooth"), not half of it.
     */
    static float animScale = 1f;

    /** A CSS duration in ms as an Android animation duration (see animScale). */
    static long ms(long cssMs) { return animScale > 0 ? Math.round(cssMs / animScale) : cssMs; }

    final float u;          // screen px per CSS px (1 on the projector: it draws its UI at 1920x1080)
    final int w, h;         // screen size in px
    final Typeface inter500, inter600;

    NUi(Context c, int w, int h) {
        this.w = w;
        this.h = h;
        this.u = w / 1920f;
        try { animScale = android.provider.Settings.Global.getFloat(c.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f); }
        catch (Exception e) { animScale = 1f; }
        inter500 = c.getResources().getFont(R.font.inter_500);
        inter600 = c.getResources().getFont(R.font.inter_600);
    }

    float px(float css) { return css * u; }
    float rem(float r) { return r * 16f * u; }

    static float sigma(float cssBlur) { return cssBlur * BLUR_TO_SIGMA; }

    /** Skia turns a blur radius into sigma as 0.57735 * r + 0.5 (BlurMaskFilter, setShadowLayer): the inverse. */
    static float skRadius(float sigma) { return sigma <= 0.5f ? 0.01f : (sigma - 0.5f) / 0.57735f; }

    /** The shadow under all of Home's words and line icons, in one place (blur and drop in CSS px, darkness). */
    static final float shadowBlur = 6, shadowDrop = 2, shadowDark = 0.45f;   // C (2026-11-25): half as wide, so edges stay crisp
    void textShadow(android.graphics.Paint p) {
        p.setShadowLayer(skRadius(sigma(px(shadowBlur))), 0, px(shadowDrop), argb(shadowDark, 0, 0, 0));
    }

    static int alpha(float a) { return Math.round(Math.max(0f, Math.min(1f, a)) * 255f); }

    static int argb(float a, int r, int g, int b) { return (alpha(a) << 24) | (r << 16) | (g << 8) | b; }

    // ---------------- one line of text, laid out as Chrome does ----------------

    /** A line of text: font, size (CSS px), letter-spacing (em) and colour, with an optional text-shadow. */
    static final class Line {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        final float size, spacing, asc, desc;   // spacing in px; asc/desc rounded like Chrome

        Line(Typeface tf, float sizePx, float spacingEm, int colour, float ascEm, float descEm) {
            size = sizePx;
            spacing = spacingEm * sizePx;
            paint.setTypeface(tf);
            paint.setTextSize(sizePx);
            paint.setColor(colour);
            paint.setLetterSpacing(spacingEm);
            asc = Math.round(ascEm * sizePx);
            desc = Math.round(descEm * sizePx);
        }

        Line shadow(float dy, float blur, int colour) {
            paint.setShadowLayer(skRadius(sigma(blur)), 0, dy, colour);
            return this;
        }

        /** CSS width: every character carries its letter-spacing, the last one too (Blink). */
        float width(String s) { return paint.measureText(s); }

        /** Baseline for a line box at top with this line-height (Blink: half-leading floored into the ascent). */
        float baseline(float top, float lineHeight) {
            float half = (float) Math.floor((lineHeight - (asc + desc)) / 2f);
            return top + asc + half;
        }

        float normalHeight() { return asc + desc; }

        /**
         * Draws s with its CSS box starting at x. Android puts half the letter-spacing before each glyph, Blink all of
         * it after, so the run starts half a spacing earlier here.
         */
        void draw(Canvas c, String s, float x, float baseline) {
            c.drawText(s, x - spacing / 2f, Math.round(baseline), paint);
        }
    }

    // ---------------- shapes ----------------

    /** A rounded rectangle with CSS corner-shape: squircle (each corner a quarter of x^4 + y^4 = 1). */
    static Path squircle(RectF r, float radius) {
        Path p = new Path();
        float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        if (rad <= 0) { p.addRect(r, Path.Direction.CW); return p; }
        final int n = 24;
        // top-left corner, then clockwise
        float[][] corners = { { r.left + rad, r.top + rad, -1, -1 }, { r.right - rad, r.top + rad, 1, -1 },
                              { r.right - rad, r.bottom - rad, 1, 1 }, { r.left + rad, r.bottom - rad, -1, 1 } };
        boolean first = true;
        for (int k = 0; k < 4; k++) {
            float cx = corners[k][0], cy = corners[k][1], sx = corners[k][2], sy = corners[k][3];
            boolean odd = (k & 1) == 1;
            for (int i = 0; i <= n; i++) {
                // walk the corner clockwise around the box: corners 0 and 2 start on their vertical edge, 1 and 3 on
                // their horizontal one
                double t = Math.PI / 2 * i / n;
                double a = odd ? Math.sin(t) : Math.cos(t), b = odd ? Math.cos(t) : Math.sin(t);
                float x = cx + sx * rad * (float) Math.sqrt(a);
                float y = cy + sy * rad * (float) Math.sqrt(b);
                if (first) { p.moveTo(x, y); first = false; } else p.lineTo(x, y);
            }
        }
        p.close();
        return p;
    }

    static Path round(RectF r, float radius) {
        Path p = new Path();
        p.addRoundRect(r, radius, radius, Path.Direction.CW);
        return p;
    }

    interface Shape { Path at(RectF r, float radius); }

    /** Room a shadow needs around its box: 3 sigma of its blur plus how far it is moved, and 2 px to spare. */
    static float margin(float blurPx, float offsetPx) { return 3f * sigma(blurPx) + offsetPx + 2f; }

    /** The round-capped line of the SVG icons: `width` in the icon's 24-unit box, drawn `size` px big. */
    /** Line icons' thickness, all at once (1 = as designed). */
    static final float strokeScale = 1.25f;   // owner chose C, 2026-11-25: stronger lines show fewer pixel steps

    static Paint stroke(float size, int colour, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width * strokeScale * size / 24f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(colour);
        return p;
    }

    /** False in the picture tests: their renderer cannot draw GPU pictures. */
    static boolean gpuPictures = true;

    /**
     * A finished picture moved to the GPU now, on this thread (a HARDWARE bitmap): drawing it later uploads nothing,
     * and Android keeps it while Home is off screen, so coming back draws at once. Where that is not possible (the
     * picture tests) the picture stays as it is.
     */
    static Bitmap gpu(Bitmap b) {
        if (!gpuPictures) return b;
        try {
            Bitmap h = b.copy(Bitmap.Config.HARDWARE, false);
            if (h != null) return h;
        } catch (Throwable ignored) {}
        return b;
    }

    /** As gpu(), but always a new picture: b itself is drawn into again later. */
    static Bitmap gpuCopy(Bitmap b) {
        Bitmap h = gpu(b);
        return h != b ? h : b.copy(Bitmap.Config.ARGB_8888, false);
    }

    /**
     * CSS inset box-shadow with no blur (the glass edges): the part of the box not covered by the box moved by
     * (ox, oy) and shrunk by spread.
     */
    static void insetLine(Canvas c, Shape shape, RectF box, float r, float ox, float oy, float spread, int colour) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(colour);
        c.drawPath(insetRing(shape, box, r, ox, oy, spread), p);
    }

    /** The shape of such an inset line, to keep and draw again. */
    static Path insetRing(Shape shape, RectF box, float r, float ox, float oy, float spread) {
        Path outer = shape.at(box, r);
        RectF in = new RectF(box.left + spread + ox, box.top + spread + oy, box.right - spread + ox, box.bottom - spread + oy);
        Path hole = shape.at(in, Math.max(0, r - spread));
        Path ring = new Path();
        ring.op(outer, hole, Path.Op.DIFFERENCE);
        return ring;
    }
}
