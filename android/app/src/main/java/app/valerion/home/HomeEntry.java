package app.valerion.home;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Opens Home from ADB (`am start -n app.valerion.home/.HomeEntry`) the same way the Home button watcher does
 * (CATEGORY_HOME), so Android keeps one Home in its home task instead of a second one in an app task. Not in Google
 * TV's app row since 2026-11-10 (the manifest says why). Draws nothing (Theme.NoDisplay) and closes at once.
 */
public class HomeEntry extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        HomeWatch.ensureOn(this);   // opened after this app was stopped: the watcher back on
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(this, NativeHome.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int tour = getIntent() != null ? getIntent().getIntExtra("sceneSeconds", 0) : 0;
        if (tour > 0) i.putExtra("sceneSeconds", tour);
        startActivity(i);
        finish();
    }
}
