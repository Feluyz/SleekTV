package app.valerion.home;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.util.Log;

import java.util.List;

/**
 * Now playing on Home (owner 2026-11-24, variant 2: bottom right). Android shares other apps' media sessions only
 * with a notification listener the owner allowed: this service, switched on once over ADB
 * (`cmd notification allow_listener app.valerion.home/app.valerion.home.NowPlaying`, docs/TWEAKS.md).
 * It reads no notifications; it only gives NativeHome the playing session's title, artist, cover and position.
 */
public class NowPlaying extends NotificationListenerService {
    private static final String TAG = "ValerionHome";

    /** One reading: what plays and where it is. */
    static final class Info {
        final String title, artist, app; final Bitmap cover; final boolean playing;
        final long position, duration, at;   // ms; `at` = elapsedRealtime when position was read
        Info(String title, String artist, String app, Bitmap cover, boolean playing, long position, long duration, long at) {
            this.title = title; this.artist = artist; this.app = app; this.cover = cover; this.playing = playing;
            this.position = position; this.duration = duration; this.at = at;
        }
        /** Where the song is now (0..1), or -1 when unknown. */
        float progress(long now) {
            if (duration <= 0 || position < 0) return -1;
            long p = position + (playing ? now - at : 0);
            return Math.max(0f, Math.min(1f, p / (float) duration));
        }
    }

    interface Listener { void changed(Info info); }

    /**
     * Watches the active media sessions from Home's own process (allowed once this listener is enabled), calling
     * back on the main thread. Returns null when the owner has not allowed it.
     */
    static Watch watch(Context c, Listener l) {
        try { return new Watch(c, l); }
        catch (SecurityException notAllowed) { Log.e(TAG, "nowplaying: not allowed"); return null; }
        catch (Exception e) { Log.e(TAG, "nowplaying: " + e); return null; }
    }

    static final class Watch {
        private final Context c;
        private final Listener l;
        private final MediaSessionManager msm;
        private final ComponentName me;
        private final Handler main = new Handler(Looper.getMainLooper());
        private MediaController ctl;
        private final MediaController.Callback cb = new MediaController.Callback() {
            @Override public void onPlaybackStateChanged(PlaybackState s) { send(); }
            @Override public void onMetadataChanged(MediaMetadata m) { send(); }
            @Override public void onSessionDestroyed() { pick(null); }
        };
        private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::pick;

        Watch(Context c, Listener l) {
            this.c = c;
            this.l = l;
            msm = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            me = new ComponentName(c, NowPlaying.class);
            msm.addOnActiveSessionsChangedListener(changed, me, main);   // throws when not allowed
            pick(msm.getActiveSessions(me));
        }

        /** The first session that plays (or the first one at all), our own sound effects never count. */
        private void pick(List<MediaController> list) {
            if (list == null) { try { list = msm.getActiveSessions(me); } catch (Exception e) { list = null; } }
            MediaController best = null;
            if (list != null) for (MediaController m : list) {
                if (c.getPackageName().equals(m.getPackageName())) continue;
                PlaybackState s = m.getPlaybackState();
                if (best == null || (s != null && s.getState() == PlaybackState.STATE_PLAYING)) best = m;
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) break;
            }
            if (ctl != null && (best == null || !best.getSessionToken().equals(ctl.getSessionToken()))) ctl.unregisterCallback(cb);
            if (best != null && (ctl == null || !best.getSessionToken().equals(ctl.getSessionToken()))) best.registerCallback(cb, main);
            ctl = best;
            send();
        }

        private void send() {
            l.changed(read());
        }

        /** The session as an Info, or null when nothing plays or is paused with a song. */
        Info read() {
            MediaController m = ctl;
            if (m == null) return null;
            PlaybackState s = m.getPlaybackState();
            MediaMetadata md = m.getMetadata();
            if (s == null || md == null) return null;
            int st = s.getState();
            if (st != PlaybackState.STATE_PLAYING && st != PlaybackState.STATE_PAUSED && st != PlaybackState.STATE_BUFFERING) return null;
            String title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (title == null || title.trim().isEmpty()) return null;
            String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null) artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            Bitmap cover = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (cover == null) cover = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            String app = label(m.getPackageName());
            return new Info(title.trim(), artist == null ? "" : artist.trim(), app, cover, st != PlaybackState.STATE_PAUSED,
                s.getPosition(), md.getLong(MediaMetadata.METADATA_KEY_DURATION), s.getLastPositionUpdateTime());
        }

        // the playing app's name, looked up once per app (read() runs on every play, pause and seek)
        private String labelPkg, labelName;
        private String label(String pkg) {
            if (pkg.equals(labelPkg)) return labelName;
            String name = pkg;
            try { name = String.valueOf(c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0))); }
            catch (Exception ignored) {}
            labelPkg = pkg;
            labelName = name;
            return name;
        }

        void stop() {
            try { msm.removeOnActiveSessionsChangedListener(changed); } catch (Exception ignored) {}
            if (ctl != null) ctl.unregisterCallback(cb);
            ctl = null;
        }
    }
}
