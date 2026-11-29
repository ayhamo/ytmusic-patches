package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * A mix armed while YT is paused (the listener's ■ during Vaina Loca's loop mix, planned again from
 * where the song stood, emulator 2026-11-29): the engine waited for no clock and was aborted every
 * 8 s ("no clock from the audio track or YT's player within 8 s"), planned again and started again,
 * a new audio session each time. It waits for YT to play instead.
 */
public class AutomixArmPausedTest {
    private static final long AT = 159_512;

    /** In the 3 s before the takeover with YT paused: the engine is not started. */
    @Test
    public void aPausedPlayerInTheWindowWaits() {
        assertEquals(Engine.ARM_WAIT, Engine.armStep(156_600, AT, true));
        assertEquals(Engine.ARM_WAIT, Engine.armStep(AT - 601, AT, true));
    }

    /** Once YT plays (▶), the same spot starts the engine, as before. */
    @Test
    public void playingAgainStartsIt() {
        assertEquals(Engine.ARM_START, Engine.armStep(156_600, AT, false));
        assertEquals(Engine.ARM_START, Engine.armStep(AT - 3000, AT, false));
    }

    /** Too early waits; past 0.6 s ahead the point has passed, paused or not. */
    @Test
    public void theWindowEdgesStay() {
        assertEquals(Engine.ARM_WAIT, Engine.armStep(AT - 3001, AT, false));
        assertEquals(Engine.ARM_PASSED, Engine.armStep(AT - 600, AT, false));
        assertEquals(Engine.ARM_PASSED, Engine.armStep(AT - 600, AT, true));
    }

    /** The no-clock watchdog counts only time YT played: a pause starts its wait again. */
    @Test
    public void thePauseDoesNotCountTowardsNoClock() {
        long started = 1_000;
        assertEquals(20_000, Engine.noClockFrom(started, 20_000, true));
        assertEquals(started, Engine.noClockFrom(started, 20_000, false));
        assertEquals(8000, Engine.NO_CLOCK_MS);
    }
}
