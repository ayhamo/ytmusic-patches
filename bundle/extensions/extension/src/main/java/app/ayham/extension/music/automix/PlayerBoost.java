package app.ayham.extension.music.automix;

import android.os.Build;
import android.util.Log;

import java.util.Locale;

/**
 * The fit's boost on our player (its volume stops at 1), as the mix decks have it: a plain gain and
 * a safety limiter at the decks' ceiling (AddonPcm.write bakes the same into their samples).
 *
 * Not Android's LoudnessEnhancer: it is a compressor, not a gain. On a loud master it pulled the
 * song well under its set level (Judas, 2026-11-28, a +0.01 dB boost: 2.2 to 3.8 dB under, drifting),
 * so the mix decks, at the true level, stepped the volume up when a mix took over.
 */
final class PlayerBoost {
    private static final String TAG = "AyhamDirect";
    private PlayerBoost() {
    }

    /** A boost under this is not heard, and no effect on the session is the only one sure to change nothing. */
    static final double MIN_DB = 0.05;
    /** The limiter: the decks' ceiling and their limiter's release (AtmosWav.RELEASE_SEC); a fast attack, no look-ahead. */
    static final float CEILING_DBFS = (float) AddonPcm.DECK_CEILING_DBFS;
    static final float ATTACK_MS = 1, RELEASE_MS = 80, RATIO = 20;

    /** Whether a boost of [db] gets an effect at all. */
    static boolean wanted(double db) {
        return !Double.isNaN(db) && db >= MIN_DB;
    }

    /** The effect on [session] for a boost of [db] (null when none: too small, or no effect could be made). Release it with [release]. */
    static Object attach(String id, int session, double db) {
        if (!wanted(db)) return null;
        if (Build.VERSION.SDK_INT < 28) {
            Log.w(TAG, String.format(Locale.US, "%s: no gain effect before Android 9: it plays %.2f dB under YouTube", id, db));
            return null;
        }
        try {
            android.media.audiofx.DynamicsProcessing.Config cfg = new android.media.audiofx.DynamicsProcessing.Config.Builder(
                    android.media.audiofx.DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                    false, 0, false, 0, false, 0, true).build();
            android.media.audiofx.DynamicsProcessing dp = new android.media.audiofx.DynamicsProcessing(0, session, cfg);
            dp.setInputGainAllChannelsTo((float) db);
            dp.setLimiterAllChannelsTo(new android.media.audiofx.DynamicsProcessing.Limiter(true, true, 0, ATTACK_MS, RELEASE_MS, RATIO, CEILING_DBFS, 0));
            dp.setEnabled(true);
            Log.i(TAG, String.format(Locale.US, "%s: boosted %+.2f dB toward YouTube's loudness (a gain and a %.1f dBFS limiter on session %d)", id, db, CEILING_DBFS, session));
            return dp;
        } catch (Throwable t) {
            Log.w(TAG, String.format(Locale.US, "%s: no gain effect: it plays %.2f dB under YouTube", id, db), t);
            return null;
        }
    }

    static void release(Object fx) {
        if (!(fx instanceof android.media.audiofx.AudioEffect)) return;
        try {
            ((android.media.audiofx.AudioEffect) fx).release();
        } catch (Throwable ignored) {
        }
    }
}
