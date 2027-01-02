package app.ayham.extension.music.addons;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What a streamed file's end says: cut short, or another edit than YouTube's. */
public class EndOfFileTest {
    @Test
    public void aFileWithNoSoundNearItsEndIsCut() {
        assertNotNull(AddonPrep.endRefusal(Double.NaN, 0, 0, 185));
        // the seek landed on the last sound there is, a minute before
        assertNotNull(AddonPrep.endRefusal(120, 44100, 44100, 185));
        assertNull(AddonPrep.endRefusal(184.9, 2 * 44100, 44100, 185));
    }

    private static OffsetFit.Result at(double sec) {
        OffsetFit.Result r = new OffsetFit.Result();
        r.offsetSec = sec;
        r.score = 0.95;
        return r;
    }

    @Test
    public void anotherPlaceNearTheEndIsAnotherEdit() {
        assertTrue(AddonPrep.otherEdit(0.02, at(3.71)));
        assertFalse(AddonPrep.otherEdit(0.02, at(0.03)));
        OffsetFit.Result none = at(3.71);
        none.none = "no match";
        assertFalse(AddonPrep.otherEdit(0.02, none));
    }

    private static final int RATE = OffsetFit.FIT_RATE;

    /** [sec] of noise bursts, one bar of two seconds after the other; [same]: the same bar each time, with a little noise on it. */
    private static float[] bars(int sec, boolean same, int seed) {
        float[] x = new float[sec * RATE];
        java.util.Random own = new java.util.Random(seed);
        for (int bar = 0; bar < sec / 2; bar++) {
            java.util.Random r = new java.util.Random(same ? 1 : 100 + bar);
            for (int beat = 0; beat < 8; beat++) {
                float level = 0.05f + 0.5f * r.nextFloat();
                float low = 0;
                for (int i = 0; i < RATE / 4; i++) {
                    low += 0.08f * ((float) r.nextGaussian() * level - low);
                    x[bar * 2 * RATE + beat * RATE / 4 + i] = low + 0.002f * (float) own.nextGaussian();
                }
            }
        }
        return x;
    }

    private static float[] from(float[] x, double sec) {
        return java.util.Arrays.copyOfRange(x, (int) (sec * RATE), x.length);
    }

    @Test
    public void aSongThatRepeatsItselfIsItsOwnEdit() {
        for (int seed = 2; seed < 6; seed++) {
            OffsetFit.Result r = AddonPrep.endFit(OffsetFit.Side.of(bars(60, true, seed)), OffsetFit.Side.of(bars(60, true, seed + 50)), 20, 12, 0);
            assertNull(r.none);
            assertFalse(AddonPrep.otherEdit(0, r));
        }
    }

    @Test
    public void aPartLeftOutBeforeTheEndIsFound() {
        float[] yt = bars(60, false, 2);
        OffsetFit.Result r = AddonPrep.endFit(OffsetFit.Side.of(yt), OffsetFit.Side.of(from(yt, 3.7)), 20, 12, 0);
        assertNull(r.none);
        assertTrue(AddonPrep.otherEdit(0, r));
        org.junit.Assert.assertEquals(-3.7, r.offsetSec, 0.01);
    }
}
