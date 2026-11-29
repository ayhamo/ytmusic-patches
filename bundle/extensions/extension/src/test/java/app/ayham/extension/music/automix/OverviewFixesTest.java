package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The overview after a stopped mix, and its look's placement and dimming (editor.md §14, playback.md rules 1, 2, 5). */
public class OverviewFixesTest {
    private static Planner.Plan plan(double inBpm) {
        return Planner.plan(new Planner.Settings(), "a", "b", PlannerTest.song("a", 120, 200, 0.9), PlannerTest.song("b", inBpm, 180, 0.9),
                200, 60, 60 + PlannerTest.EARLIEST_LEAD, null, null);
    }

    /** playback.md rules 2 and 5: a mix the listener stopped is not a finished one; it is planned again from where it is. */
    @Test
    public void aMixTheListenerStoppedLeavesTheSongToBePlannedAgain() {
        // ■ 7 s into the loop mix, before our Next: planned again from here (it had stayed "done")
        assertEquals("idle", Automix.stateAfterMix(true, false, true, false));
        // a seek of theirs on the playing song during the mix: the same
        assertEquals("idle", Automix.stateAfterMix(true, false, true, false));
        // a mix that played to its end: done (rule 2 plans it again from before its mix point)
        assertEquals("done", Automix.stateAfterMix(true, true, false, true));
        // cut short by going back (rule 1), or failing on its own: done
        assertEquals("done", Automix.stateAfterMix(true, false, false, true));
        assertEquals("done", Automix.stateAfterMix(true, false, false, false));
        // a pause after our Next: the queue moved on, the outgoing song is done
        assertEquals("done", Automix.stateAfterMix(true, false, true, true));
        // never taken over: planned again from here
        assertEquals("idle", Automix.stateAfterMix(false, false, false, false));
        assertEquals("idle", Automix.stateAfterMix(false, false, true, false));
    }

    /** "Planning the mix…" only while a plan is made; never over a song left "done" (rule 2). */
    @Test
    public void theOverviewSaysPlanningOnlyWhileAPlanIsMade() {
        assertEquals("Planning the mix…", Automix.noPlanWhy(false, false));
        assertFalse(Automix.noPlanWhy(false, true).startsWith("Planning"));
        assertEquals("A plain crossfade is playing", Automix.noPlanWhy(true, false));
        assertEquals("A plain crossfade is playing", Automix.noPlanWhy(true, true));
    }

    /** §14 rule 7: centred on the window's bottom edge, half over it, whole inside the room under the drawing. */
    @Test
    public void theLengthPillSitsHalfOverTheWindowsEdgeAndWholeInTheRoomUnderIt() {
        float d = 2.75f, h = 200 * d, edge = 2 * d, room = 18 * d;
        float ph = 24 * d;
        float top = Overview.pillTop(h, edge, ph, room);
        // its centre on the window's bottom edge
        assertEquals(h - edge, top + ph / 2, 0.01);
        assertTrue(top + ph <= h + room);
        // a tall pill (a large font): moved up so all of it shows
        float tall = 44 * d;
        float t2 = Overview.pillTop(h, edge, tall, room);
        assertEquals(h + room, t2 + tall, 0.01);
        assertTrue(t2 + tall / 2 < h - edge);
        // no room at all: inside the drawing
        assertEquals(h - ph, Overview.pillTop(h, edge, ph, 0), 0.01);
        assertTrue(Overview.pillTop(10, 2, 40, 0) >= 0);
    }

    /** §14 rule 6: a stand-in fade is editable and has its Preview too. */
    @Test
    public void aStandInFadeHasItsPlayButton() {
        Overview o = new Overview();
        o.plan = plan(126);
        o.D = o.plan.durationSec;
        o.toId = "b";
        o.editable = true;
        o.provisional = true;
        o.previewAt = o.plan.mixOutTrackTime - 25;
        o.at = -100;
        assertEquals("preview", o.playMode(false));
        // nothing editable (a live mix's next pair): none
        o.editable = false;
        assertEquals("", o.playMode(false));
    }

    /**
     * §14 rule 3: dimmed only where not heard, the playing song after the window and the next song
     * before it; the playing song before the window and the next song after it stay in full colour.
     */
    @Test
    public void onlyTheUnheardSidesAreDimmed() {
        Overview o = new Overview();
        o.plan = plan(126);
        o.curves = o.plan.curves;
        o.D = o.plan.durationSec;
        for (double t = -10; t < 0; t += 0.5) {
            assertTrue("A before the window, " + t, o.heard(0, t));
            assertFalse("B before the window, " + t, o.heard(1, t));
        }
        for (double t = 0; t <= o.D; t += 0.5) {
            assertTrue("A in the window, " + t, o.heard(0, t));
            assertTrue("B in the window, " + t, o.heard(1, t));
        }
        for (double t = o.D + 0.5; t < o.D + 10; t += 0.5) {
            assertFalse("A after the window, " + t, o.heard(0, t));
            assertTrue("B after the window, " + t, o.heard(1, t));
        }
    }

    /** §14 rule 3 on a loop mix: A full up to its release, then dimmed; B full from its entry on. */
    @Test
    public void aLoopMixIsDimmedFromAsReleaseAndBeforeBsEntry() {
        Overview o = new Overview();
        o.loop = PlannerTest.loopPlan();
        o.x = Planner.loopSchedule(o.loop, 0);
        o.curves = Curves.loop(o.loop);
        o.D = o.x.elementAt;
        assertTrue(o.heard(0, -5));
        assertFalse(o.heard(0, o.x.releaseAt + 1));
        assertFalse(o.heard(1, -1));
        assertTrue(o.heard(1, o.D + 5));
    }
}
