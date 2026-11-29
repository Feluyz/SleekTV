package app.valerion.home;

import android.graphics.Matrix;
import android.graphics.Path;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The small SVG icons of web/app.js (path, rect, circle, in a 24-unit box) and the PlayStation logo, as Android
 * paths. Supports every path command (arcs become cubic curves). No libraries.
 */
final class NSvg {
    private NSvg() {}

    // web/app.js ICO and WX_ICON, unchanged
    static final String APPS = "<rect x=\"4\" y=\"4\" width=\"6\" height=\"6\" rx=\"1.5\"/><rect x=\"14\" y=\"4\" width=\"6\" height=\"6\" rx=\"1.5\"/><rect x=\"4\" y=\"14\" width=\"6\" height=\"6\" rx=\"1.5\"/><rect x=\"14\" y=\"14\" width=\"6\" height=\"6\" rx=\"1.5\"/>";
    static final String INPUTS = "<rect x=\"3\" y=\"5\" width=\"18\" height=\"12\" rx=\"2\"/><path d=\"M8 21h8M12 17v4\"/>";
    static final String SETTINGS = "<circle cx=\"12\" cy=\"12\" r=\"3\"/><path d=\"M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z\"/>";
    static final String WX_SUN = "<circle cx=\"12\" cy=\"12\" r=\"4.2\"/><path d=\"M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6\"/>";
    static final String WX_CLOUD = "<path d=\"M7 18.5h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.2A3.4 3.4 0 0 0 7 18.5z\"/>";
    static final String WX_RAIN = "<path d=\"M7 15.5h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.2A3.4 3.4 0 0 0 7 15.5z\"/><path d=\"M9 18.5l-1 2.5M13 18.5l-1 2.5M17 18.5l-1 2.5\"/>";
    static final String WX_SNOW = "<path d=\"M7 15.5h10a4 4 0 0 0 .4-8 5.5 5.5 0 0 0-10.6 1.2A3.4 3.4 0 0 0 7 15.5z\"/><path d=\"M9 19.5h.01M13 20.5h.01M17 19.5h.01\"/>";
    static final String WX_FOG = "<path d=\"M4 9h16M6 13h12M4 17h16\"/>";
    static final String WX_MOON = "<path d=\"M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z\"/>";

    // the weather in colour (Apple's Weather style): the cloud and the drops or flakes as separate parts

    // the menus' symbols (24-unit box, 1.7 line, as the rest)
    static final String REMOVE = "<circle cx=\"12\" cy=\"12\" r=\"8.5\"/><path d=\"M8 12h8\"/>";
    static final String INFO = "<circle cx=\"12\" cy=\"12\" r=\"8.5\"/><path d=\"M12 11v5.5M12 7.8v.01\"/>";
    static final String CLOSE_APPS = "<circle cx=\"12\" cy=\"12\" r=\"8.5\"/><path d=\"M9 9l6 6M15 9l-6 6\"/>";
    // a broom (Settings > Clear cache, 2026-11-10): handle, its band, the bristles
    static final String CLEAR_CACHE = "<path d=\"M16.5 3l-3.3 7\"/><path d=\"M8.6 10.5h7.8l1.1 3.3H7.5z\"/><path d=\"M7.5 13.8 6 20.5h12l-1.5-6.7\"/><path d=\"M10 17v3.5M14 17v3.5\"/>";
    static final String GOOGLE_TV = "<rect x=\"3\" y=\"4.5\" width=\"18\" height=\"12.5\" rx=\"2.5\"/><path d=\"M10.5 8.3l4 2.45-4 2.45z\"/><path d=\"M8 20.5h8\"/>";
    static final String GAUGE = "<path d=\"M4.5 16.5a7.5 7.5 0 1 1 15 0\"/><path d=\"M12 16.5l3.6-4.6\"/><circle cx=\"12\" cy=\"16.5\" r=\".9\"/>";
    static final String HDMI = "<path d=\"M4 9h16v3.5l-2 2.5H6l-2-2.5z\"/><path d=\"M8 12h8\"/>";
    static final String USB = "<path d=\"M12 3v14\"/><path d=\"M9.5 5.5 12 3l2.5 2.5\"/><circle cx=\"12\" cy=\"19\" r=\"2\"/><path d=\"M12 13l-4-2.5V8M12 11l4-2.5V6.5\"/>";
    static final String CHECK = "<path d=\"M5 12.5l4.5 4.5L19 7.5\"/>";
    static final String MORE = "<path d=\"M9.5 5.5 16 12l-6.5 6.5\"/>";

    private static final Pattern ELEMENT = Pattern.compile("<(path|rect|circle)\\b([^>]*)/?>");
    private static final Pattern ATTR = Pattern.compile("([a-zA-Z-]+)=\"([^\"]*)\"");

    /**
     * Each icon's markup read once (2026-11-25 measurement: reading it again for every row in every frame took the
     * main thread 17-20 ms a frame in Settings / Inputs / All apps, the frame's whole budget).
     */
    private static final java.util.Map<String, Path> PARSED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The icon markup as one path, scaled from a box of `box` units to `size` px, at (x, y). A new path each call. */
    static Path icon(String markup, float box, float size, float x, float y) {
        Path base = PARSED.get(markup);
        if (base == null) { base = parse(markup); PARSED.put(markup, base); }
        Path out = new Path(base);
        Matrix mx = new Matrix();
        mx.setScale(size / box, size / box);
        mx.postTranslate(x, y);
        out.transform(mx);
        return out;
    }

    private static Path parse(String markup) {
        Path out = new Path();
        Matcher m = ELEMENT.matcher(markup);
        while (m.find()) {
            String tag = m.group(1);
            java.util.Map<String, String> a = new java.util.HashMap<>();
            Matcher am = ATTR.matcher(m.group(2));
            while (am.find()) a.put(am.group(1), am.group(2));
            if (tag.equals("path")) out.addPath(path(a.get("d")));
            else if (tag.equals("rect")) {
                float rx = f(a.get("rx")), ry = a.containsKey("ry") ? f(a.get("ry")) : rx;
                float l = f(a.get("x")), t = f(a.get("y"));
                out.addRoundRect(new android.graphics.RectF(l, t, l + f(a.get("width")), t + f(a.get("height"))), rx, ry, Path.Direction.CW);
            } else {
                out.addCircle(f(a.get("cx")), f(a.get("cy")), f(a.get("r")), Path.Direction.CW);
            }
        }
        return out;
    }

    private static float f(String s) { return s == null || s.isEmpty() ? 0f : Float.parseFloat(s); }

    // ---------------- path data ----------------

    /** SVG path data to an Android path (all commands, absolute and relative). */
    static Path path(String d) {
        Path p = new Path();
        if (d == null) return p;
        Tok t = new Tok(d);
        float cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0; // current, subpath start, last control point
        char cmd = 0, prev = 0;
        while (true) {
            t.skip();
            if (t.end()) break;
            char c = t.peek();
            if (Character.isLetter(c) && c != 'e' && c != 'E') { cmd = c; t.i++; }
            else if (cmd == 0) break;
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? cx : 0, oy = rel ? cy : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M': {
                    cx = ox + t.num(); cy = oy + t.num();
                    p.moveTo(cx, cy); sx = cx; sy = cy;
                    cmd = rel ? 'l' : 'L'; // more pairs after a move are lines
                    lcx = cx; lcy = cy;
                    prev = 'M';
                    continue;
                }
                case 'L': cx = ox + t.num(); cy = oy + t.num(); p.lineTo(cx, cy); break;
                case 'H': cx = ox + t.num(); p.lineTo(cx, cy); break;
                case 'V': cy = oy + t.num(); p.lineTo(cx, cy); break;
                case 'C': {
                    float x1 = ox + t.num(), y1 = oy + t.num(), x2 = ox + t.num(), y2 = oy + t.num();
                    cx = ox + t.num(); cy = oy + t.num();
                    p.cubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2;
                    prev = 'C'; continue;
                }
                case 'S': {
                    float x1 = (prev == 'C') ? 2 * cx - lcx : cx, y1 = (prev == 'C') ? 2 * cy - lcy : cy;
                    float x2 = ox + t.num(), y2 = oy + t.num();
                    cx = ox + t.num(); cy = oy + t.num();
                    p.cubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2;
                    prev = 'C'; continue;
                }
                case 'Q': {
                    float x1 = ox + t.num(), y1 = oy + t.num();
                    cx = ox + t.num(); cy = oy + t.num();
                    p.quadTo(x1, y1, cx, cy); lcx = x1; lcy = y1;
                    prev = 'Q'; continue;
                }
                case 'T': {
                    float x1 = (prev == 'Q') ? 2 * cx - lcx : cx, y1 = (prev == 'Q') ? 2 * cy - lcy : cy;
                    cx = ox + t.num(); cy = oy + t.num();
                    p.quadTo(x1, y1, cx, cy); lcx = x1; lcy = y1;
                    prev = 'Q'; continue;
                }
                case 'A': {
                    float rx = t.num(), ry = t.num(), rot = t.num();
                    boolean large = t.flag(), sweep = t.flag();
                    float x = ox + t.num(), y = oy + t.num();
                    arc(p, cx, cy, x, y, rx, ry, rot, large, sweep);
                    cx = x; cy = y;
                    break;
                }
                case 'Z': p.close(); cx = sx; cy = sy; break;
                default: t.i++; break;
            }
            prev = Character.toUpperCase(cmd);
        }
        return p;
    }

    /** SVG elliptical arc as cubic curves (SVG 1.1 implementation notes F.6). */
    private static void arc(Path p, float x1, float y1, float x2, float y2, float rx, float ry, float rotDeg,
                            boolean large, boolean sweep) {
        if (x1 == x2 && y1 == y2) return;
        if (rx == 0 || ry == 0) { p.lineTo(x2, y2); return; }
        double phi = Math.toRadians(rotDeg), cos = Math.cos(phi), sin = Math.sin(phi);
        double dx = (x1 - x2) / 2.0, dy = (y1 - y2) / 2.0;
        double x1p = cos * dx + sin * dy, y1p = -sin * dx + cos * dy;
        double arx = Math.abs(rx), ary = Math.abs(ry);
        double lambda = (x1p * x1p) / (arx * arx) + (y1p * y1p) / (ary * ary);
        if (lambda > 1) { double s = Math.sqrt(lambda); arx *= s; ary *= s; }
        double num = arx * arx * ary * ary - arx * arx * y1p * y1p - ary * ary * x1p * x1p;
        double den = arx * arx * y1p * y1p + ary * ary * x1p * x1p;
        double co = Math.sqrt(Math.max(0, num / den)) * (large == sweep ? -1 : 1);
        double cxp = co * arx * y1p / ary, cyp = -co * ary * x1p / arx;
        double cx = cos * cxp - sin * cyp + (x1 + x2) / 2.0, cy = sin * cxp + cos * cyp + (y1 + y2) / 2.0;
        double t1 = angle(1, 0, (x1p - cxp) / arx, (y1p - cyp) / ary);
        double dt = angle((x1p - cxp) / arx, (y1p - cyp) / ary, (-x1p - cxp) / arx, (-y1p - cyp) / ary);
        if (!sweep && dt > 0) dt -= 2 * Math.PI;
        else if (sweep && dt < 0) dt += 2 * Math.PI;
        int segs = (int) Math.ceil(Math.abs(dt) / (Math.PI / 2) - 1e-9);
        double step = dt / segs, k = 4.0 / 3.0 * Math.tan(step / 4);
        double t = t1;
        for (int i = 0; i < segs; i++) {
            double c1 = Math.cos(t), s1 = Math.sin(t), c2 = Math.cos(t + step), s2 = Math.sin(t + step);
            double[] q1 = pt(cx, cy, arx, ary, cos, sin, c1 - k * s1, s1 + k * c1);
            double[] q2 = pt(cx, cy, arx, ary, cos, sin, c2 + k * s2, s2 - k * c2);
            double[] e = pt(cx, cy, arx, ary, cos, sin, c2, s2);
            p.cubicTo((float) q1[0], (float) q1[1], (float) q2[0], (float) q2[1], (float) e[0], (float) e[1]);
            t += step;
        }
    }

    private static double[] pt(double cx, double cy, double rx, double ry, double cos, double sin, double ux, double uy) {
        double x = rx * ux, y = ry * uy;
        return new double[] { cos * x - sin * y + cx, sin * x + cos * y + cy };
    }

    private static double angle(double ux, double uy, double vx, double vy) {
        double a = Math.atan2(uy, ux), b = Math.atan2(vy, vx), d = b - a;
        while (d > Math.PI) d -= 2 * Math.PI;
        while (d < -Math.PI) d += 2 * Math.PI;
        return d;
    }

    private static final class Tok {
        final String s; int i;
        Tok(String s) { this.s = s; }
        boolean end() { return i >= s.length(); }
        char peek() { return s.charAt(i); }
        void skip() { while (i < s.length() && (Character.isWhitespace(s.charAt(i)) || s.charAt(i) == ',')) i++; }
        boolean flag() { skip(); char c = s.charAt(i++); return c == '1'; }
        float num() {
            skip();
            int st = i;
            if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
            boolean dot = false, exp = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isDigit(c)) { i++; continue; }
                if (c == '.' && !dot && !exp) { dot = true; i++; continue; }
                if ((c == 'e' || c == 'E') && !exp) {
                    exp = true; i++;
                    if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
                    continue;
                }
                break;
            }
            return Float.parseFloat(s.substring(st, i));
        }
    }
}
