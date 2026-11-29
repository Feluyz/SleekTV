package app.valerion.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

/** Small building blocks of the native Home: a group that places children at exact spots, and drawn layers. */
final class NViews {
    private NViews() {}

    /**
     * Children sit where their LayoutParams say (px, may be outside the group). Groups do not clip their children
     * (lifted tiles and shadows reach outside), so every Layer clips its own drawing to its own box.
     */
    static class Abs extends ViewGroup {
        Abs(Context c) { super(c); setClipChildren(false); setClipToPadding(false); }

        static final class LP extends ViewGroup.LayoutParams {
            int x, y;
            LP(int x, int y, int w, int h) { super(w, h); this.x = x; this.y = y; }
        }

        /** Places v (adding it if needed). Nothing happens when it is already there: no layout pass for nothing. */
        void put(View v, float x, float y, float w, float h) {
            int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iw = (int) Math.ceil(w), ih = (int) Math.ceil(h);
            if (v.getParent() == this) {
                LP old = (LP) v.getLayoutParams();
                if (old.x == ix && old.y == iy && old.width == iw && old.height == ih) return;
                v.setLayoutParams(new LP(ix, iy, iw, ih));
            } else addView(v, new LP(ix, iy, iw, ih));
        }

        @Override protected void onMeasure(int ws, int hs) {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                v.measure(MeasureSpec.makeMeasureSpec(Math.max(0, lp.width), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(0, lp.height), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(MeasureSpec.getSize(ws), MeasureSpec.getSize(hs));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                LP lp = (LP) v.getLayoutParams();
                v.layout(lp.x, lp.y, lp.x + v.getMeasuredWidth(), lp.y + v.getMeasuredHeight());
            }
        }

        @Override public boolean shouldDelayChildPressedState() { return false; }

        @Override protected ViewGroup.LayoutParams generateDefaultLayoutParams() { return new LP(0, 0, 0, 0); }
        @Override protected boolean checkLayoutParams(ViewGroup.LayoutParams p) { return p instanceof LP; }
        @Override protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
            return new LP(0, 0, Math.max(0, p.width), Math.max(0, p.height));
        }
    }

    /** A view that draws whatever its Draw says, clipped to its own box (a drawn layer, no state of its own). */
    static final class Layer extends View {
        interface Draw { void draw(Canvas c); }
        private final Draw draw;
        Layer(Context c, Draw d) { super(c); draw = d; setWillNotDraw(false); }
        @Override protected void onDraw(Canvas c) { c.clipRect(0, 0, getWidth(), getHeight()); draw.draw(c); }
        @Override public boolean hasOverlappingRendering() { return false; }
    }

    /**
     * A ready picture (the scene, text with its shadow, a glass button): drawn as it is, so moving or fading it costs
     * the GPU nothing but the texture.
     */
    static final class Pic extends View {
        private Bitmap bm;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        Pic(Context c) { super(c); setWillNotDraw(false); }
        void set(Bitmap b) { if (b != bm) { bm = b; invalidate(); } }
        Bitmap get() { return bm; }
        @Override protected void onDraw(Canvas c) { if (bm != null) c.drawBitmap(bm, 0, 0, paint); }
        @Override public boolean hasOverlappingRendering() { return false; }
    }

    /** A drawn picture and the screen spot of its top-left (the box sits inside it, shadows around it). */
    static final class Drawn {
        final Bitmap bm; final int left, top;
        Drawn(Bitmap bm, int left, int top) { this.bm = bm; this.left = left; this.top = top; }
        void into(Abs parent, Pic v) { v.set(bm); parent.put(v, left, top, bm.getWidth(), bm.getHeight()); }
        /** A new Pic showing this picture at its spot. */
        Pic pic(Abs parent) { Pic p = new Pic(parent.getContext()); into(parent, p); return p; }
    }

    /** Draws something with a margin around its box (for shadows) into a new picture. */
    interface Painter { void paint(Canvas c, RectF box); }

    /**
     * Draws a box whose CSS spot is (x, y), size w x h, with `margin` around it: the picture's own pixel grid is
     * the screen's, so a box at a fractional spot is drawn there, as Chrome draws it. The result is moved to the
     * GPU at once (NUi.gpu), so the main thread never uploads it while animating.
     */
    static Drawn draw(float x, float y, float w, float h, float margin, Painter p) {
        int m = (int) Math.ceil(margin);
        int left = (int) Math.floor(x) - m, top = (int) Math.floor(y) - m;
        int right = (int) Math.ceil(x + w) + m, bottom = (int) Math.ceil(y + h) + m;
        Bitmap bm = Bitmap.createBitmap(Math.max(1, right - left), Math.max(1, bottom - top), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        p.paint(c, new RectF(x - left, y - top, x - left + w, y - top + h));
        return new Drawn(NUi.gpu(bm), left, top);
    }
}
