package app.valerion.home;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * After a system update (NativeHome.setupAfterUpdate; owner 2026-11-24: "puts our tweaks back if an update breaks
 * something", later "no button needed then"). Checks what chats 1-7 set on the projector (docs/TWEAKS.md) and puts back what this app may
 * write itself (it holds WRITE_SECURE_SETTINGS): the Home watcher, the screensaver, AdGuard's Private DNS. Apps that
 * came back on are only reported: disabling stays a job for the computer (adb, docs/DEBLOAT.md, project rule).
 * Worker thread.
 */
final class NSetup {
    private static final String TAG = "ValerionHome";

    /** The debloat batches 1-5 (docs/DEBLOAT.md), less Google Assistant (owner: it stays on). */
    static final String[] OFF = {
        "android.autoinstalls.config.google.gtvpai", "com.android.printspooler", "com.android.providers.calendar",
        "com.android.providers.contacts", "com.google.android.feedback", "com.google.android.marvin.talkback",
        "com.google.android.partnersetup", "com.google.android.play.games", "com.google.android.syncadapters.calendar",
        "com.vt.alexa", "com.vt.factory", "com.vt.fte", "com.vt.hishow", "com.vt.storemode", "com.vt.tv.b2b",
        "com.vt.tv.calmanconnector", "com.vt.tv.dlna", "com.vt.tv.evservice", "com.vt.tv.interactive",
        "com.vt.tv.mediacenter", "com.vt.tv.singlelisten", "tv.mopa.ginga",
    };

    static final String WATCHER = "app.valerion.home/app.valerion.home.HomeWatch";
    static final String DREAM = "app.valerion.home/.HomeDream";
    static final String DNS = "dns.adguard-dns.com";

    static final class Result {
        int fixed;                                    // settings put back now
        final List<String> what = new ArrayList<>();  // their names ("Private DNS")
        final List<String> back = new ArrayList<>();  // apps on again (labels): need the computer
        int checked, unseen;                          // apps read; apps that could not be read (not there, or hidden)
        boolean cannot;                               // the permission to write settings is gone
        String title() { return cannot || !back.isEmpty() ? "Needs a look" : fixed > 0 ? "Setup put back" : "All in place"; }
        String sub() {
            if (cannot) return "Home may no longer change settings.";
            String put = what.isEmpty() ? "" : String.join(", ", what) + " put back. ";
            if (!back.isEmpty()) return put + (back.size() == 1 ? "On again: " : "On again (" + back.size() + "): ") + String.join(", ", back) + ".";
            return what.isEmpty() ? "Everything is as it was set up." : put.trim();
        }
        String icon() { return cannot || !back.isEmpty() ? NSvg.INFO : NSvg.CHECK; }
    }

    static Result run(Context c) {
        Result r = new Result();
        ContentResolver cr = c.getContentResolver();
        boolean canWrite = c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
        r.cannot = !canWrite;
        String svcs = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (svcs == null || !svcs.contains(WATCHER) || Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
            if (canWrite) { HomeWatch.ensureOn(c); r.fixed++; r.what.add("Home button"); }
        }
        if (put(cr, canWrite, true, "screensaver_components", DREAM)) { r.fixed++; r.what.add("Screensaver"); }
        boolean dns = put(cr, canWrite, false, "private_dns_mode", "hostname");
        dns |= put(cr, canWrite, false, "private_dns_specifier", DNS);
        if (dns) { r.fixed++; r.what.add("Private DNS"); }
        PackageManager pm = c.getPackageManager();
        for (String p : OFF) {
            try {
                int s = pm.getApplicationEnabledSetting(p);
                r.checked++;
                if (s == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || s == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                    r.back.add(String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, PackageManager.MATCH_DISABLED_COMPONENTS))));
            } catch (Exception notThere) { r.unseen++; }   // removed by an update, or not visible to Home (<queries>)
        }
        // "checked 22, unseen 0": proof the apps were really read (a hidden package would only add to unseen)
        Log.e(TAG, "setup: put back " + r.what + ", apps checked " + r.checked + " unseen " + r.unseen + ", on again " + r.back
            + (r.cannot ? ", cannot write" : ""));
        return r;
    }

    /** One setting: true when it was wrong and is put back. */
    private static boolean put(ContentResolver cr, boolean canWrite, boolean secure, String key, String want) {
        String now = secure ? Settings.Secure.getString(cr, key) : Settings.Global.getString(cr, key);
        if (want.equals(now) || !canWrite) return false;
        try {
            if (secure) Settings.Secure.putString(cr, key, want); else Settings.Global.putString(cr, key, want);
            return true;
        } catch (Exception e) { Log.e(TAG, "setup: " + key + " " + e); return false; }
    }
}
