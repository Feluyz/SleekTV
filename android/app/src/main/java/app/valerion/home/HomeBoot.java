package app.valerion.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * After a power-on and after this app is updated: switch the Home button watcher back on if something (Device
 * Assistant's Turbo mode) took it out of Android's list. HomeWatch's own boot probe then brings Home forward.
 */
public class HomeBoot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        HomeWatch.ensureOn(c);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) HomeWatch.afterUpdate(c);
    }
}
