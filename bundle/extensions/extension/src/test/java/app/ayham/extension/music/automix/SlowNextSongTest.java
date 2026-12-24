package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The next song still loads when the mix is over: the deck plays on instead of handing over to a silent player. */
public class SlowNextSongTest {
    private static final double NEVER = Double.NEGATIVE_INFINITY;

    @Test
    public void aPlayerThatPlaysGetsEightSeconds() {
        assertEquals(38, Engine.forceAt(30, 58, false, NEVER), 0);
        assertEquals(38, Engine.forceAt(30, 58, false, 12), 0);
    }

    @Test
    public void oneThatLoadsGetsTwenty() {
        assertEquals(50, Engine.forceAt(30, 58, true, NEVER), 0);
    }

    @Test
    public void oneThatCameLateGetsItsEightSecondsFromThere() {
        assertEquals(49, Engine.forceAt(30, 58, false, 41), 0);
        // loading again and again doesn't move it past the wait
        assertEquals(58, Engine.forceAt(30, 70, false, 65), 0);
    }

    @Test
    public void neverPastTheDecodedSong() {
        assertEquals(34, Engine.forceAt(30, 34, true, NEVER), 0);
        assertEquals(34, Engine.forceAt(30, 34, false, 33), 0);
    }

    @Test
    public void aPlayerPlaysOnceItsPositionMoves() {
        Engine.LoadWatch w = new Engine.LoadWatch();
        assertTrue(w.loading());
        assertFalse(w.read(9000, 0, 1));
        assertTrue(w.loading());
        assertFalse(w.read(9100, 100, 1.1));
        assertFalse(w.loading());
        // positions that move only every 250 ms still play
        for (long t = 100; t < 5000; t += 50) {
            w.read(9100 + t / 250 * 250, t, t / 1000.0);
            assertFalse(w.loading());
        }
        assertEquals(NEVER, w.playsFrom, 0);
    }

    @Test
    public void aLateStartIsToldOnce() {
        Engine.LoadWatch w = new Engine.LoadWatch();
        for (long t = 0; t <= 12000; t += 100) assertFalse(w.read(9000, t, t / 1000.0));
        assertTrue(w.loading());
        assertTrue(w.read(9100, 12100, 12.1));
        assertEquals(12.1, w.playsFrom, 0);
        assertFalse(w.loading());
        assertFalse(w.read(9200, 12200, 12.2));
    }

    @Test
    public void ourSeekIsNotPlaying() {
        Engine.LoadWatch w = new Engine.LoadWatch();
        w.read(1000, 0, 0);
        w.read(1100, 100, 0.1);
        w.seeked();
        assertFalse(w.read(40000, 200, 0.2));
        w.read(40000, 900, 0.9);
        assertTrue(w.loading());
        assertTrue(w.read(40100, 1700, 1.7));
        assertEquals(1.7, w.playsFrom, 0);
    }
}
