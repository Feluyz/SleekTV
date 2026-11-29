package app.valerion.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * The Home button mode, from ADB only:
 *   am broadcast -n app.valerion.home/.HomeSwitch --es homeButton follow   (or direct, off: HomeWatch's mode)
 * Only senders holding android.permission.DUMP can reach it (the manifest): ADB's shell and the system. (The layout
 * and web/native switches went with the old Homes on 2026-11-25: old-home-archive/README.md.)
 */
public class HomeSwitch extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // keep "follow": filtering keys ("direct") breaks the Volume keys on this board
        if (i.hasExtra("homeButton")) HomeWatch.setMode(c, i.getStringExtra("homeButton"));
    }
}
