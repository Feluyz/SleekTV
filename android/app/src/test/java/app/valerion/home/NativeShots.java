package app.valerion.home;

import java.io.File;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What the picture tests share (ListShots, WeatherShots): sample apps and inputs, a stand-in for NativeHome, and a way
 * to bring every animation to its end before a picture. (The dock Home's own tests went with it to old-home-archive,
 * 2026-11-25.)
 */
final class NativeShots {
    private NativeShots() {}

    static final File WEB = new File("../../web");

    // the projector's apps as samples: package, name
    static final String[][] APPS = {
        { "com.google.android.youtube.tv", "YouTube" },
        { "com.netflix.ninja", "Netflix" },
        { "com.disney.disneyplus", "Disney+" },
        { "com.amazon.amazonvideo.livingroom", "Prime Video" },
        { "com.wbd.stream", "HBO Max" },
        { "com.apple.atve.androidtv.appletv", "Apple TV" },
        { "com.spotify.tv.android", "Spotify" },
        { "ee.telia.teliatv", "Telia TV" },
        { "com.google.android.youtube.tvmusic", "YouTube Music" },
        { "com.hisense.odinbrowser", "Browser" },
        { "tv.twitch.android.app", "Twitch" },
        { "com.android.vending", "Play Store" },
        { "com.google.android.apps.mediashell", "Cast" },
        { "com.android.tv.settings", "Settings" },
    };

    static NData sampleData() throws Exception {
        JSONArray a = new JSONArray();
        for (String[] s : APPS) a.put(new JSONObject().put("pkg", s[0]).put("label", s[1]));
        String inputs = "[{\"id\":\"hdmi1\",\"label\":\"HDMI 1\",\"sub\":\"\"},{\"id\":\"hdmi2\",\"label\":\"HDMI 2\",\"sub\":\"PS5\"},{\"id\":\"usb\",\"label\":\"USB\",\"sub\":\"\"}]";
        NData d = new NData();
        d.build(a.toString(), inputs, null);
        return d;
    }

    /** The projector side, as samples (HDMI 2 is the PS5, on). */
    static class TestHost implements NCommon.Host {
        @Override public void open(NData.App app) {}
        @Override public void appInfo(NData.App app) {}
        @Override public void dockChanged(java.util.List<NData.App> apps, boolean rebuild) {}
        @Override public java.util.List<NCommon.Input> inputs() {
            return java.util.Arrays.asList(new NCommon.Input("hdmi1", "HDMI 1", "", false, false),
                new NCommon.Input("hdmi2", "HDMI 2", "PS5", true, true), new NCommon.Input("usb", "USB", "", false, false));
        }
        @Override public void openInput(String id) {}
        @Override public void clean(int kind) {}
        @Override public void googleTv() {}
        @Override public void allSettings() {}
        @Override public void powerOnDone() {}
    }

    /** Every ViewPropertyAnimator jumps to its end and runs its end action (Paparazzi does not run them). */
    static void endAll(android.view.View root) throws Exception {
        java.lang.reflect.Field fa = android.view.View.class.getDeclaredField("mAnimator");
        fa.setAccessible(true);
        Class<?> vpa = android.view.ViewPropertyAnimator.class;
        java.lang.reflect.Field fp = vpa.getDeclaredField("mPendingAnimations"), fe = vpa.getDeclaredField("mPendingOnEndAction");
        fp.setAccessible(true); fe.setAccessible(true);
        java.lang.reflect.Method set = vpa.getDeclaredMethod("setValue", int.class, float.class);
        set.setAccessible(true);
        for (int pass = 0; pass < 6; pass++) {
            java.util.List<android.view.View> all = new java.util.ArrayList<>();
            collect(root, all);
            boolean any = false;
            for (android.view.View v : all) {
                Object an = fa.get(v);
                if (an == null) continue;
                java.util.List<?> pend = (java.util.List<?>) fp.get(an);
                Runnable end = (Runnable) fe.get(an);
                if (pend.isEmpty() && end == null) continue;
                any = true;
                for (Object h : new java.util.ArrayList<>(pend)) {
                    java.lang.reflect.Field n = h.getClass().getDeclaredField("mNameConstant"), f = h.getClass().getDeclaredField("mFromValue"), d = h.getClass().getDeclaredField("mDeltaValue");
                    n.setAccessible(true); f.setAccessible(true); d.setAccessible(true);
                    set.invoke(an, n.getInt(h), f.getFloat(h) + d.getFloat(h));
                }
                pend.clear();
                fe.set(an, null);
                if (end != null) end.run();
            }
            if (!any) break;
        }
    }

    private static void collect(android.view.View v, java.util.List<android.view.View> out) {
        out.add(v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }
}
