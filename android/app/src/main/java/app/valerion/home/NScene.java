package app.valerion.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;

import java.io.IOException;
import java.io.InputStream;

/**
 * One of Home's pictures: the photo with a soft shade at the bottom, drawn once into one picture (Art), and its
 * blurred "glass" copy (the clock's frosted fill, the whole-screen menus' background). The clock is not part of the
 * picture: NClock draws it over it (since 2026-11-25 also in the screensaver; the old dock clock went with the dock).
 * What goes on screen is a copy moved to the GPU (NUi.gpuCopy). Load and draw on a worker thread.
 */
final class NScene {
    /** Where the files come from: the app's assets, or the web folder in the picture tests. */
    interface Source { InputStream open(String webPath) throws IOException; }

    static final class Spec {
        final String id; final float light;   // light: the photo's brightness (1 = as it is)
        Spec(String id, float light) { this.id = id; this.light = light; }
    }

    /**
     * Home's pictures (owner 2026-11-25: sharp, calm and dark, no fog; green liked, dark blue boring; picked green 9,
     * earlier 1 and 8 = photos-src zd/ze/zf): tools/make-calm-scene.py, the calm look baked in. A new id goes into
     * build.gradle's homeScenes too.
     */
    static final Spec[] LIST = { new Spec("greenforest", 1f), new Spec("darkpeak", 1f), new Spec("snowpeak", 1f) };

    /** The scenes in use. */
    static final Spec[] SCENES = LIST;

    static int indexOf(String id) {
        for (int i = 0; i < SCENES.length; i++) if (SCENES[i].id.equals(id)) return i;
        return -1;
    }

    static Spec spec(String id) { int i = indexOf(id); return SCENES[Math.max(0, i)]; }

    final Spec spec;
    /** The photo at the scene's light: also the Home button's cover picture if the cover copy failed. */
    final Bitmap photo;
    /** The blurred copy: the clock's glass and the menus' frosted background. */
    final Bitmap glass;
    private Bitmap scratch;   // worker only

    private NScene(Spec spec, Bitmap photo, Bitmap glass) { this.spec = spec; this.photo = photo; this.glass = glass; }

    /**
     * Decodes a scene's pictures (slow: call off the main thread). The 4K photo only on a screen wider than 2560, and
     * the 1080 one if the 4K file is missing.
     */
    static NScene load(Source src, Spec spec, int screenW) throws IOException {
        String b = "scenes/scene-" + spec.id;
        Bitmap photo;
        try { photo = decode(src, b + (screenW > 2560 ? "@2x" : "") + ".jpg", true); }
        catch (IOException e) { if (screenW <= 2560) throw e; photo = decode(src, b + ".jpg", true); }
        if (spec.light < 1f) new Canvas(photo).drawColor(NUi.argb(1f - spec.light, 0, 0, 0));
        photo.setHasAlpha(false);
        return new NScene(spec, photo, decode(src, b + "-glass.jpg", false));
    }

    private static Bitmap decode(Source src, String path, boolean mutable) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        o.inMutable = mutable;
        try (InputStream in = src.open(path)) {
            Bitmap bm = BitmapFactory.decodeStream(in, null, o);
            if (bm == null) throw new IOException("can't read " + path);
            return bm;
        }
    }

    /** A scene picture (one full-screen layer for the GPU), and its plain-memory copy for the Home button's cover. */
    static final class Art {
        final Bitmap flat;
        /** A plain-memory copy for the Home button's cover (HomeWatch: its window may be drawn without the GPU), or null. */
        final Bitmap cover;
        Art(Bitmap flat, Bitmap cover) { this.flat = flat; this.cover = cover; }
    }

    Art render(NUi ui) { return render(ui, false); }

    /** The picture (worker thread); cover: also a plain-memory copy (8 MB at 1080p). */
    Art render(NUi ui, boolean cover) {
        draw(ui);
        Bitmap flat = NUi.gpuCopy(scratch);
        return new Art(flat, cover ? scratch.copy(Bitmap.Config.ARGB_8888, false) : null);
    }

    /** The picture in plain memory only, no GPU copy (NativeHome saves it as the next start's first picture): release() after. */
    Bitmap renderPlain(NUi ui) { draw(ui); return scratch; }

    /**
     * After render() Home uses only the result (copies) and the glass: the photo and scratch go at once (2026-11-25
     * measurement: Home held 220-270 MB until the garbage collector came by). Never render() again after this.
     */
    void keepGlassOnly() {
        for (Bitmap b : new Bitmap[] { photo, scratch }) if (b != null && !b.isRecycled()) b.recycle();
        scratch = null;
    }

    /** Frees the scene's pictures at once (a scene loaded only to be saved: NativeHome.saveNextStart). */
    void release() {
        for (Bitmap b : new Bitmap[] { photo, glass, scratch }) if (b != null && !b.isRecycled()) b.recycle();
        scratch = null;
    }

    private void draw(NUi ui) {
        int W = ui.w, H = ui.h;
        if (scratch == null) scratch = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(scratch);
        c.drawBitmap(photo, null, new Rect(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        // a soft shade at the bottom, a fixed part of the picture
        Paint scrim = new Paint();
        scrim.setShader(new LinearGradient(0, 0, 0, H, new int[] { 0x00000000, 0x00000000, NUi.argb(0.55f, 0, 0, 0) },
            new float[] { 0f, 0.58f, 1f }, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, scrim);
        scratch.setHasAlpha(false);
    }
}
