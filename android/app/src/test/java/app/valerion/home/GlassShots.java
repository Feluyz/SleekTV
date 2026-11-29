package app.valerion.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.View;

import java.io.File;
import java.io.FileInputStream;

import app.cash.paparazzi.Paparazzi;
import org.junit.Rule;
import org.junit.Test;

/**
 * Home's notices as glass (owner 2026-11-25: "glass, not a solid colour"): the PS5 notice, the banner, the toast,
 * and Close apps' progress card over Home's picture, on each of the three pictures. bash tools/test/paparazzi.sh GlassShots
 */
public class GlassShots {
    @Rule public Paparazzi paparazzi = Shots.paparazzi(1920, 1080);

    @Test public void notices() throws Exception {
        Context c = paparazzi.getContext();
        for (String scene : new String[] { "greenforest", "darkpeak", "snowpeak" }) {
            NList h = ListShots.screen(c, scene, 6, new ListShots.RealInputs(false));
            h.inputCameOn("hdmi2", "PS5");
            HomeClean.Result r = new HomeClean.Result(HomeClean.CACHE, 9, 152_000_000L, false, "152 MB");
            h.banner(r.icon(), r.title(), r.sub(), false);
            NativeShots.endAll(h);
            paparazzi.snapshot(h, "glass-" + scene + "-ps5");

            h = ListShots.screen(c, scene, 6);
            h.toast("Netflix is off Home.");
            r = new HomeClean.Result(HomeClean.CLOSE, 3, 0, false, "");
            h.banner(r.icon(), r.title(), r.sub(), false);
            NativeShots.endAll(h);
            paparazzi.snapshot(h, "glass-" + scene + "-toast");

            paparazzi.snapshot(new Card(c, scene), "glass-" + scene + "-card");
        }
    }

    /** HomeClean's window as it looks while it runs: Home's picture, the progress card (with its bar) over it. */
    static final class Card extends View {
        private final NUi ui;
        private final Bitmap pic, frost;
        Card(Context c, String id) throws Exception {
            super(c);
            ui = new NUi(c, 1920, 1080);
            NScene.Spec spec = NScene.spec(id);
            for (NScene.Spec x : NScene.LIST) if (x.id.equals(id)) spec = x;
            NScene s = NScene.load(p -> new FileInputStream(new File(NativeShots.WEB, p)), spec, 1920);
            pic = s.renderPlain(ui).copy(Bitmap.Config.ARGB_8888, false);
            frost = NCommon.frostOf(pic);
        }
        @Override protected void onDraw(Canvas c) {
            c.drawBitmap(pic, null, new RectF(0, 0, getWidth(), getHeight()), null);
            RectF b = NCommon.bannerBox(ui, "Closing apps", "Netflix", ui.rem(25), true);
            NCommon.drawBanner(ui, c, b, HomeClean.icon(HomeClean.CLOSE), "Closing apps", "Netflix", true, frost, b.left, b.top);
            RectF t = NCommon.bannerBar(ui, b);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setColor(NUi.argb(0.18f, 255, 255, 255));
            c.drawRoundRect(t, t.height() / 2f, t.height() / 2f, p);
            p.setColor(NUi.argb(0.92f, 255, 255, 255));
            c.drawRoundRect(new RectF(t.left, t.top, t.left + t.width() * 0.4f, t.bottom), t.height() / 2f, t.height() / 2f, p);
        }
    }
}
