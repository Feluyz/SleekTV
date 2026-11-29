package app.valerion.home;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The web Home's soft interface sounds (web/sounds.js), made the same way: low sine thumps whose pitch falls fast,
 * a soft swell when an app opens, all through a gentle 500 Hz low-pass. No sound files. The owner chose these in
 * the web Home (2026-11-05: "thumps, not ticks") and asked for the same here (2026-11-10). Quieter at night.
 *
 * Each sound is made once (on its own thread, at start) into a short static AudioTrack; playing one is a restart
 * of that track on the sound thread, so the main thread never waits for audio.
 */
final class NSound {
    private static final int RATE = 44100;
    private static final float OUT = 0.5f;                       // web: out.gain 0.5 * level
    private static final int NIGHT_FROM = 22, NIGHT_TO = 7;     // web CFG.sounds.night
    private static final float NIGHT_VOLUME = 0.4f;

    static boolean on = true;
    private final ExecutorService thread = Executors.newSingleThreadExecutor();
    private final Map<String, AudioTrack> tracks = new HashMap<>();
    private long lastMove;

    NSound() {
        thread.execute(() -> {
            for (String n : new String[] { "move", "select", "back", "edge", "open" }) {
                try { tracks.put(n, track(render(n))); } catch (Exception | Error e) { android.util.Log.e("ValerionHome", "sound " + n, e); }
            }
        });
    }

    /** Plays a sound: "move", "select", "back", "edge" or "open". A held arrow does not buzz (35 ms apart at least). */
    void play(String name) {
        if (!on) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (name.equals("move")) { if (now - lastMove < 35) return; lastMove = now; }
        final float v = level();
        thread.execute(() -> {
            AudioTrack t = tracks.get(name);
            if (t == null) return;
            try {
                if (t.getPlayState() != AudioTrack.PLAYSTATE_STOPPED) t.stop();
                t.reloadStaticData();
                t.setVolume(v);
                t.play();
            } catch (IllegalStateException ignored) {}
        });
    }

    void release() {
        thread.execute(() -> { for (AudioTrack t : tracks.values()) t.release(); tracks.clear(); });
        thread.shutdown();
    }

    private static float level() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= NIGHT_FROM || h < NIGHT_TO ? NIGHT_VOLUME : 1f;
    }

    private static AudioTrack track(short[] pcm) {
        AudioTrack t = new AudioTrack.Builder()
            // media, as the web Home's sounds (WebView): the same volume as everything else on the projector
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.length * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build();
        t.write(pcm, 0, pcm.length);
        return t;
    }

    // ---------------- making the sounds (web/sounds.js SOUNDS, the same numbers) ----------------

    /** One sound as 16-bit samples. Package-private for the tests. */
    static short[] render(String name) {
        float[] buf = new float[(int) (RATE * 1.0)];
        float t0 = 0.005f;                                     // web: ac.currentTime + 0.005
        switch (name) {
            case "move":   thump(buf, t0, 125, 62, 0.55f, 0.10f, 0.05f); break;
            case "select": thump(buf, t0, 150, 50, 0.80f, 0.20f, 0.07f); break;
            case "back":   thump(buf, t0, 105, 46, 0.65f, 0.16f, 0.06f); break;
            case "edge":   thump(buf, t0, 80, 42, 0.60f, 0.13f, 0.05f); break;
            // web opts.open "C": two notes blooming (OK's own thump plays with it)
            case "open":   swell(buf, t0 + 0.03f, 65, 98, 0.2f, 0.7f); swell(buf, t0 + 0.12f, 98, 147, 0.12f, 0.65f); break;
            default: break;
        }
        lowpass(buf, 500, 0.5);
        int end = buf.length;
        while (end > 1 && Math.abs(buf[end - 1]) < 1e-5f) end--;   // no silent tail to play
        short[] out = new short[end];
        for (int i = 0; i < end; i++) out[i] = (short) Math.max(-32767, Math.min(32767, Math.round(buf[i] * OUT * 32767)));
        return out;
    }

    /** Web Audio's exponentialRampToValueAtTime from v0 at t0 to v1 at t1, read at t. */
    private static double exp(double v0, double v1, double t0, double t1, double t) {
        if (t <= t0) return v0;
        if (t >= t1) return v1;
        return v0 * Math.pow(v1 / v0, (t - t0) / (t1 - t0));
    }

    /** A soft thump: a sine falling from f0 to f1 Hz over drop s, gain up to g in 8 ms, gone after len s. */
    private static void thump(float[] buf, float t, double f0, double f1, double g, double len, double drop) {
        double phase = 0;
        int a = Math.round(t * RATE), b = Math.min(buf.length, Math.round((float) ((t + len + 0.02) * RATE)));
        for (int i = a; i < b; i++) {
            double s = (double) i / RATE;
            double f = exp(f0, f1, t, t + drop, s);
            double e = s < t + 0.008 ? exp(0.0001, g, t, t + 0.008, s) : exp(g, 0.0001, t + 0.008, t + len, s);
            phase += 2 * Math.PI * f / RATE;
            buf[i] += (float) (Math.sin(phase) * e);
        }
    }

    /** A soft rise with no attack: fades in, glides up from f0 to f1, fades out. */
    private static void swell(float[] buf, float t, double f0, double f1, double g, double len) {
        double phase = 0;
        int a = Math.round(t * RATE), b = Math.min(buf.length, Math.round((float) ((t + len + 0.02) * RATE)));
        for (int i = a; i < b; i++) {
            double s = (double) i / RATE;
            double f = exp(f0, f1, t, t + len, s);
            double e = s < t + len * 0.35 ? exp(0.0001, g, t, t + len * 0.35, s) : exp(g, 0.0001, t + len * 0.35, t + len, s);
            phase += 2 * Math.PI * f / RATE;
            buf[i] += (float) (Math.sin(phase) * e);
        }
    }

    /** Web Audio's BiquadFilter "lowpass" (the Audio EQ Cookbook; for a low-pass Web Audio reads Q in dB). */
    private static void lowpass(float[] x, double fc, double qDb) {
        double w = 2 * Math.PI * fc / RATE, cs = Math.cos(w), al = Math.sin(w) / (2 * Math.pow(10, qDb / 20));
        double b0 = (1 - cs) / 2, b1 = 1 - cs, b2 = (1 - cs) / 2, a0 = 1 + al, a1 = -2 * cs, a2 = 1 - al;
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < x.length; i++) {
            double x0 = x[i], y0 = (b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
            x2 = x1; x1 = x0; y2 = y1; y1 = y0;
            x[i] = (float) y0;
        }
    }
}
