package app.valerion.home;

import com.android.ide.common.rendering.api.SessionParams;
import com.android.resources.Density;
import com.android.resources.Keyboard;
import com.android.resources.KeyboardState;
import com.android.resources.LayoutDirection;
import com.android.resources.Navigation;
import com.android.resources.NightMode;
import com.android.resources.ScreenOrientation;
import com.android.resources.ScreenRatio;
import com.android.resources.ScreenRound;
import com.android.resources.ScreenSize;
import com.android.resources.TouchScreen;
import com.android.resources.UiMode;

import java.io.File;
import java.util.Collections;

import app.cash.paparazzi.DeviceConfig;
import app.cash.paparazzi.EnvironmentKt;
import app.cash.paparazzi.Paparazzi;
import app.cash.paparazzi.Snapshot;
import app.cash.paparazzi.SnapshotHandler;

/**
 * Paparazzi set up as the projector's screen (1920x1080 at density 320, a TV), writing each picture as
 * build/native-cmp/native-NAME.png at full size (no scaling).
 */
final class Shots {
    private Shots() {}

    static final File OUT = new File("../../build/native-cmp");

    static Paparazzi paparazzi(int w, int h) {
        DeviceConfig tv = new DeviceConfig(h, w, 320, 320, ScreenOrientation.LANDSCAPE, UiMode.TELEVISION, NightMode.NOTNIGHT,
            Density.XHIGH, 1f, LayoutDirection.LTR, "en", ScreenRatio.LONG, ScreenSize.XLARGE, Keyboard.NOKEY,
            TouchScreen.NOTOUCH, KeyboardState.HIDDEN, false, Navigation.DPAD, ScreenRound.NOTROUND, "2026");
        return new Paparazzi(EnvironmentKt.detectEnvironment(), tv, "android:Theme.Material.NoActionBar.Fullscreen",
            SessionParams.RenderingMode.NORMAL, false, 0.0, new Png(), Collections.emptySet(), true, false, false, true);
    }

    /**
     * Writes each snapshot as a PNG named after it. The test compiles against Android's classes, which have no
     * java.awt, so the frame handler is a proxy and ImageIO is reached by reflection (it is there when tests run).
     */
    static final class Png implements SnapshotHandler {
        @Override public FrameHandler newFrameHandler(Snapshot s, int frames, int fps) {
            return (FrameHandler) java.lang.reflect.Proxy.newProxyInstance(Shots.class.getClassLoader(),
                new Class<?>[] { FrameHandler.class }, (proxy, m, args) -> {
                    if (m.getName().equals("handle")) {
                        OUT.mkdirs();
                        Class<?> io = Class.forName("javax.imageio.ImageIO");
                        Class<?> ri = Class.forName("java.awt.image.RenderedImage");
                        io.getMethod("write", ri, String.class, File.class).invoke(null, args[0], "png", new File(OUT, "native-" + s.getName() + ".png"));
                    }
                    return null;
                });
        }
        @Override public void close() {}
    }
}
