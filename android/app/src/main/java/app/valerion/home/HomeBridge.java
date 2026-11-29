package app.valerion.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Home asks Android: the apps and the inputs, opening them, Settings pages, the saved list order and the start
 * picture. (Until 2026-11-25 this was also the web Home's JavaScript bridge; that Home is now only in
 * old-home-archive.) Anything that opens a screen runs on the main thread.
 */
final class HomeBridge {
    private static final String TAG = "ValerionHome";
    // apps Home never lists: this Home itself and Google TV's home (kept enabled for the remote's buttons)
    private static final String[] SKIP = { "app.valerion.home", "com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith" };
    static final String LAUNCHERX = "com.google.android.apps.tv.launcherx";

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, String> inputIds = new ConcurrentHashMap<>(); // "hdmi2" -> the real TV input id

    HomeBridge(Context ctx) { this.ctx = ctx; }

    // ---------------- the start picture ----------------
    // Home starts on the scene saved ready at the last run (NativeHome.saveNextStart: its first picture is on disk,
    // so it rises from black at once), else on a random one.

    private String startScene;

    /**
     * Picks this start's scene: the saved one if it is still one of Home's pictures, else a random one. Prefs only
     * (main thread). (2026-11-25: it used to pick from the web page's old picture list, so the saved picture of the
     * list Home was never found.)
     */
    String pickStart() {
        String next = prefs().getString("nextStart", "");
        startScene = NScene.indexOf(next) >= 0 ? next : NScene.SCENES[(int) (Math.random() * NScene.SCENES.length)].id;
        return startScene;
    }

    /** The scene pickStart() picked. */
    String startSceneId() { return startScene; }

    /** The picked scene's photo, or null (decodes a JPEG: the worker thread; only when drawing the scene failed). */
    Drawable startPhoto() {
        if (startScene == null || !startScene.matches("[a-z0-9]+")) return null;
        try (java.io.InputStream in = ctx.getAssets().open("web/scenes/scene-" + startScene + ".jpg")) {
            Bitmap bm = android.graphics.BitmapFactory.decodeStream(in);
            return bm == null ? null : new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bm);
        } catch (Exception e) { return null; }
    }

    java.io.File startFile(String id) { return new java.io.File(ctx.getNoBackupFilesDir(), "start-" + id + ".jpg"); }
    void setNextStart(String id) { prefs().edit().putString("nextStart", id).apply(); }

    /** Home shows a new picture: it becomes the cover the Home button watcher puts over Google TV's home. */
    void sceneNow(Bitmap litPhoto) {
        if (litPhoto != null) HomeWatch.picture = new android.graphics.drawable.BitmapDrawable(ctx.getResources(), litPhoto);
    }

    // ---------------- apps and inputs ----------------

    /** Every app with a TV (or phone) launcher entry, as JSON [{pkg, label}], Home itself and Google TV left out. */
    String getApps() {
        PackageManager pm = ctx.getPackageManager();
        Map<String, ResolveInfo> apps = new LinkedHashMap<>();
        for (String cat : new String[] { Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER }) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = ri.activityInfo.packageName;
                if (!apps.containsKey(p) && !skipped(p)) apps.put(p, ri);
            }
        }
        JSONArray out = new JSONArray();
        for (ResolveInfo ri : apps.values()) {
            try { out.put(new JSONObject().put("pkg", ri.activityInfo.packageName).put("label", String.valueOf(ri.loadLabel(pm)))); }
            catch (Exception e) { Log.w(TAG, "app " + ri.activityInfo.packageName, e); }
        }
        return out.toString();
    }

    /** HDMI inputs: id like "hdmi2" (the saved list's "input:hdmi2"), label "HDMI 2", sub = its custom name ("PS5"). */
    String getInputs() {
        JSONArray out = new JSONArray();
        TvInputManager tim = (TvInputManager) ctx.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return out.toString();
        Pattern hw = Pattern.compile("HW(\\d+)$"), num = Pattern.compile("(\\d+)");
        for (TvInputInfo info : tim.getTvInputList()) {
            if (!info.isPassthroughInput() || info.getParentId() != null) continue; // skip CEC devices under an HDMI port
            try {
                String label = String.valueOf(info.loadLabel(ctx));
                CharSequence custom = info.loadCustomLabel(ctx);
                String sub = custom == null ? "" : custom.toString().trim();
                if (sub.equals(label)) sub = "";
                String n = null;
                Matcher m = hw.matcher(info.getId());
                if (m.find()) n = m.group(1);
                else { Matcher k = num.matcher(label); if (k.find()) n = k.group(1); }
                String id = (info.getType() == TvInputInfo.TYPE_HDMI ? "hdmi" : "input") + (n != null ? n : Integer.toHexString(info.getId().hashCode()));
                inputIds.put(id, info.getId());
                out.put(new JSONObject().put("id", id).put("label", label).put("sub", sub));
            } catch (Exception e) { Log.w(TAG, "input " + info.getId(), e); }
        }
        return out.toString();
    }

    /** Our id ("hdmi1") for TvInputManager's id of an input, or null. */
    String inputIdOf(String real) {
        if (inputIds.isEmpty()) getInputs();
        for (Map.Entry<String, String> e : inputIds.entrySet()) if (e.getValue().equals(real)) return e.getKey();
        return null;
    }

    /**
     * Whether the device on this input is on. This board reports CONNECTED_STANDBY for every HDMI port, empty or not,
     * and CONNECTED only while a device is on (checked 2026-11-10: PS5 on HDMI 1 in rest mode 1, on 0).
     */
    boolean inputOn(String id) {
        String real = inputIds.get(id);
        if (real == null) { getInputs(); real = inputIds.get(id); }
        TvInputManager tim = (TvInputManager) ctx.getSystemService(Context.TV_INPUT_SERVICE);
        if (real == null || tim == null) return false;
        try { return tim.getInputState(real) == TvInputManager.INPUT_STATE_CONNECTED; } catch (Exception e) { return false; }
    }

    /**
     * A device is known on this port, on or resting: the board lists each HDMI-CEC device as its own input under the
     * port (getParentId; 2026-11-24: the PS5 as HDMI100004 under HDMI 1). The input state cannot tell an empty port
     * from a device that is off. `parents` = inputParents(), read once for all ports.
     */
    boolean inputKnown(String id, java.util.Set<String> parents) {
        String real = inputIds.get(id);
        return real != null && parents.contains(real);
    }

    /** The ports that have an HDMI-CEC device listed under them (one read of the system's input list). */
    java.util.Set<String> inputParents() {
        java.util.Set<String> out = new java.util.HashSet<>();
        TvInputManager tim = (TvInputManager) ctx.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return out;
        try { for (TvInputInfo info : tim.getTvInputList()) if (info.getParentId() != null) out.add(info.getParentId()); }
        catch (Exception e) { Log.w(TAG, "inputParents", e); }
        return out;
    }

    /** The list as the owner arranged it (JSON array of packages and "input:hdmiN"), or null before the first save. */
    String savedDock() { return prefs().getString("dock", null); }
    void saveDock(String json) { prefs().edit().putString("dock", json).apply(); }

    // ---------------- opening things ----------------

    void launch(String pkg) {
        main.post(() -> {
            PackageManager pm = ctx.getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) { comeBack("That app can't be opened."); return; }
            start(i);
        });
    }

    void openInput(String id) {
        main.post(() -> {
            String real = inputIds.get(id);
            if (real == null) { getInputs(); real = inputIds.get(id); }
            if (real == null) { comeBack("That input isn't there."); return; }
            start(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(real)));
        });
    }

    void openSettings() { main.post(() -> startSettings(new Intent(Settings.ACTION_SETTINGS))); }

    void openAppInfo(String pkg) {
        main.post(() -> startSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))));
    }

    /**
     * Google TV's own home screen (in Apps only mode its plain version), on purpose: the Home button watcher lets it
     * stay until the next Home press, which brings this Home back (HomeWatch.passGoogleTv).
     */
    boolean openGoogleTvHome() {
        PackageManager pm = ctx.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(LAUNCHERX);
        ResolveInfo best = null;
        for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) if (best == null || ri.priority > best.priority) best = ri;
        if (best == null) return false;
        HomeWatch.passGoogleTv();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .setComponent(new ComponentName(best.activityInfo.packageName, best.activityInfo.name));
        if (tryStart(i)) return true;
        HomeWatch.endPass();
        return false;
    }

    // Apps that Close apps and Clear cache never touch: this Home, the projector's own parts and Google's system parts.
    // com.awol. / com.hgt.: the projector maker's own (network control, the built-in sound system), found 2026-11-10.
    private static final String[] KEEP_RUNNING = { "app.valerion.home", "android", "com.android.", "com.vt.", "com.hisense.",
        "com.awol.", "com.hgt.",
        "com.mediatek.", "com.mstar.", "com.google.android.apps.tv.", "com.google.android.gms", "com.google.android.tv",
        "com.google.android.katniss", "com.google.android.tungsten", "com.google.android.inputmethod" };

    static boolean keep(String p) {
        for (String k : KEEP_RUNNING) if (k.endsWith(".") ? p.startsWith(k) : (p.equals(k) || p.startsWith(k + "."))) return true;
        return false;
    }

    // ---------------- helpers ----------------

    /** Home's answer when nothing opened (main thread): Home back at once, and why. */
    interface Failed { void say(String why); }
    Failed failed;

    private void comeBack(String why) {
        Failed f = failed;
        if (f != null) main.post(() -> f.say(why));
    }

    private boolean skipped(String p) { for (String s : SKIP) if (s.equals(p)) return true; return false; }

    private SharedPreferences prefs() { return ctx.getSharedPreferences("home", Context.MODE_PRIVATE); }

    /** Settings afresh: Close apps / Clear cache leave Settings' task on the last app's App info page (review 2026-11-10). */
    private void startSettings(Intent i) { start(i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)); }

    private void start(Intent i) {
        if (!tryStart(i)) comeBack("That can't be opened.");
    }

    private boolean tryStart(Intent i) {
        try {
            if (i.resolveActivity(ctx.getPackageManager()) == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (ctx instanceof Activity) ((Activity) ctx).startActivity(i); else ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "start " + i, e);
            return false;
        }
    }
}
