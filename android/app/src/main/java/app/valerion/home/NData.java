package app.valerion.home;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The apps for Home: every app and console (All apps) and the ones on Home's list in the owner's order. */
final class NData {
    /** An app, or a console on an HDMI input (inputId; ps: the PlayStation mark in Inputs). */
    static final class App {
        final String pkg, label; final String inputId; final boolean ps;
        App(String pkg, String label, String inputId, boolean ps) { this.pkg = pkg; this.label = label; this.inputId = inputId; this.ps = ps; }
        boolean device() { return inputId != null; }
    }

    // the projector's own tools, never wanted on Home
    static final Set<String> HIDDEN = new HashSet<>(Arrays.asList("com.android.tv.settings", "com.awol.link",
        "com.hgt.controller", "com.vt.laserpoweronassistant", "com.vt.tv.ai_sense", "com.vt.tv.laserprojectorui",
        "com.vt.tv.mobiledeviceconnectiontips", "com.vt.tv.protector", "com.vt.tv.tvcenter"));

    // the first order before the owner arranged anything (2026-11-04)
    static final String[] DOCK_ORDER = { "com.google.android.youtube.tv", "com.netflix.ninja", "com.disney.disneyplus",
        "com.amazon.amazonvideo.livingroom", "com.wbd.stream", "ee.telia.teliatv", "com.google.android.youtube.tvmusic",
        "com.hisense.odinbrowser", "com.spotify.tv.android", "input:hdmi2" };
    static final int DOCK_MAX = 10, DOCK_SIZE = 6;

    /** On Home's list, in the saved order (NList shows the first 9 and keeps the rest saved). */
    final List<App> dock = new ArrayList<>();
    /** Every app and console, in Android's order (All apps sorts them A to Z). */
    final List<App> all = new ArrayList<>();

    /** Builds the lists: apps (JSON as HomeBridge.getApps), inputs (as getInputs), the saved order (JSON or null). */
    void build(String appsJson, String inputsJson, String savedDock) {
        Map<String, App> byPkg = new LinkedHashMap<>();
        dock.clear();
        all.clear();
        try {
            JSONArray a = new JSONArray(appsJson);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String pkg = o.getString("pkg");
                if (!HIDDEN.contains(pkg)) byPkg.put(pkg, new App(pkg, o.optString("label", pkg), null, false));
            }
        } catch (Exception ignored) {}
        try {
            JSONArray in = new JSONArray(inputsJson);
            for (int i = 0; i < in.length(); i++) {
                JSONObject o = in.getJSONObject(i);
                String sub = o.optString("sub", "");
                if (sub.isEmpty()) continue; // only inputs with a device on them
                boolean ps = sub.toLowerCase(java.util.Locale.ROOT).matches(".*(ps5|ps4|playstation).*");
                String pkg = "input:" + o.getString("id");
                byPkg.put(pkg, new App(pkg, sub, o.getString("id"), ps));
            }
        } catch (Exception ignored) {}
        List<String> pkgs = new ArrayList<>();
        boolean saved = false;
        if (savedDock != null) {
            try {
                JSONArray d = new JSONArray(savedDock);
                saved = true;
                for (int i = 0; i < d.length(); i++) {
                    String p = d.getString(i);
                    if (byPkg.containsKey(p) && !pkgs.contains(p)) pkgs.add(p);
                }
            } catch (Exception ignored) {}
        }
        if (!saved) {
            for (String p : DOCK_ORDER) if (byPkg.containsKey(p)) pkgs.add(p);
            if (pkgs.isEmpty()) for (String p : byPkg.keySet()) { if (pkgs.size() >= DOCK_SIZE) break; pkgs.add(p); }
        }
        for (String p : pkgs) { if (dock.size() >= DOCK_MAX) break; dock.add(byPkg.get(p)); }
        all.addAll(byPkg.values());
    }

    /** On the projector: HomeBridge's apps and inputs, and the saved order. */
    static NData fromBridge(HomeBridge b) {
        NData d = new NData();
        d.build(b.getApps(), b.getInputs(), b.savedDock());
        return d;
    }
}
