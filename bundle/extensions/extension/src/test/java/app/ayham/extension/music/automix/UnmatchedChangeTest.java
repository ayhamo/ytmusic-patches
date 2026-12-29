package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.function.DoubleUnaryOperator;

import org.junit.Before;
import org.junit.Test;

/** Two songs whose beats can't be matched: the change as radio does it, and an echo out in the next song's beat. */
public class UnmatchedChangeTest {
    private static final DoubleUnaryOperator LOUD = t -> -10;

    @Before
    public void noHistory() {
        Planner.forgetMoves();
    }

    /** 8 LU a second quieter from [from] on. */
    private static DoubleUnaryOperator fades(double from) {
        return t -> t < from ? -10 : -10 - 8 * (t - from);
    }

    private static Analysis.Curve curve(double dur, DoubleUnaryOperator f) {
        Analysis.Curve c = new Analysis.Curve();
        c.step = 0.1;
        c.values = new double[(int) Math.round(dur / c.step)];
        for (int i = 0; i < c.values.length; i++) c.values[i] = f.applyAsDouble(i * c.step);
        return c;
    }

    /** 200 s on a steady grid from 0 s, as loud as [level] says. */
    private static Analysis song(String id, double bpm, DoubleUnaryOperator level) {
        Analysis a = PlannerTest.song(id, bpm, 200, 1);
        a.firstDownbeatSec = 0;
        a.tailGrid.firstDownbeatSec = 0;
        a.introEndSec = 0;
        a.loudnessCurve = curve(200, level);
        a.bassCurve = curve(200, t -> level.applyAsDouble(t) > -30 ? 1 : 0);
        return a;
    }

    private static Planner.Plan plan(Analysis a, Analysis b, Planner.Sung sung, MixOverride ov) {
        return Planner.plan(new Planner.Settings(), "a", "b", a, b, 200, 20, 26.5, sung, ov, 1, 1);
    }

    private static Planner.Plan plan(Analysis a, Analysis b) {
        return plan(a, b, null, null);
    }

    @Test
    public void theNextSongStartsWhereThePlayingOneHasDropped() {
        Planner.Plan p = plan(song("a", 120, fades(190)), song("b", 80, LOUD));
        assertTrue(p.toString(), p.segue && p.handoff);
        assertEquals(191, p.mixOutTrackTime, 1.2);
        assertTrue(p.durationSec >= 0.6 && p.durationSec <= 3);
        assertEquals(1, p.rate, 0);
        for (double[] q : p.curves.in.get("gain")) assertTrue(q[0] < 0.1 || q[1] > 0.99);
    }

    @Test
    public void aSongThatStopsDeadGetsItTooAndThePlayerLetsItThrough() {
        Planner.Plan p = plan(song("a", 120, LOUD), song("b", 80, LOUD));
        assertTrue(p.toString(), p.segue);
        assertTrue(p.mixOutTrackTime > 199 && p.mixOutTrackTime + p.durationSec <= 200);
        assertTrue(p.durationSec < 1);
        assertTrue("refused at " + p.durationSec + " s", Planner.longEnough(p));
        p.segue = false;
        assertFalse("any other mix still needs 1 s", Planner.longEnough(p));
    }

    /** The decks' own fader, not only the plan's curve. */
    @Test
    public void itIsPlayedAtFullLevelFromTheStart() {
        for (Analysis a : new Analysis[]{song("a", 120, fades(190)), song("a", 120, LOUD)}) {
            Planner.Plan p = plan(a, song("b", 80, LOUD));
            Mix m = Mix.blend(p, "a", "b", 200);
            assertEquals(0, m.in.gain.at(m.t0 - 0.001), 1e-6);
            assertTrue(p.durationSec + " s: " + m.in.gain.at(m.t0 + 0.02), m.in.gain.at(m.t0 + 0.02) > 0.99);
            assertEquals(1, m.out.gain.at(m.t0), 1e-3);
            assertEquals(0, m.out.gain.at(m.t0 + m.D), 1e-3);
            // YT is asked for the next song after the decks took over, and before the playing one ends
            assertTrue("asked at " + m.askAt, m.askAt > 0 && m.askAt < m.outEnd);
        }
        Planner.Plan other = plan(song("a", 120, LOUD), song("b", 80, LOUD));
        other.segue = false;
        Mix m = Mix.blend(other, "a", "b", 200);
        assertEquals("any other fade is still equal power", Math.sqrt(0.5), m.in.gain.at(m.t0 + m.D / 2), 0.01);
    }

    /** It is the next song's first sound that has to land on the beat, not the plan's start. */
    @Test
    public void theFirstSoundLandsOnThePlayingSongsBeat() {
        for (double silent : new double[]{0, 0.3, 1.2}) {
            for (double[] s : new double[][]{{120, 190}, {97, 189.3}, {133, 190.7}}) {
                Planner.Plan p = plan(song("a", s[0], fades(s[1])), song("b", s[0] * 0.67, t -> t < silent - 0.01 ? -90 : -10));
                assertTrue(p.toString(), p.segue);
                double beats = (p.mixOutTrackTime + silent - p.mixInTrackTime) / (60 / s[0]);
                assertEquals(s[0] + ", " + silent + " s of silence", Math.round(beats), beats, 0.06);
            }
        }
    }

    @Test
    public void silenceAtTheHeadIsSkipped() {
        Planner.Plan p = plan(song("a", 120, fades(190)), song("b", 80, t -> t < 1 ? -90 : -10));
        assertTrue(p.toString(), p.segue);
        assertTrue("in at " + p.mixInTrackTime, p.mixInTrackTime > 0.4 && p.mixInTrackTime <= 1);
    }

    @Test
    public void noHoleBeforeASongThatStartsQuietly() {
        assertFalse(plan(song("a", 120, fades(190)), song("b", 80, t -> t < 8 ? -25 : -10)).segue);
    }

    @Test
    public void matchedPairsAndPickedLengthsKeepTheirMix() {
        assertFalse(plan(song("a", 120, fades(190)), song("b", 122, LOUD)).segue);
        MixOverride ov = new MixOverride();
        ov.bars = 4;
        assertFalse(plan(song("a", 120, fades(190)), song("b", 80, LOUD), null, ov).segue);
    }

    private static MixOverride placed(double out, double in) {
        MixOverride ov = new MixOverride();
        if (out >= 0) ov.out = window(out);
        if (in >= 0) ov.in = window(in);
        return ov;
    }

    private static MixOverride.Position window(double sec) {
        return MixOverride.Position.secondsOnly(0, sec);
    }

    @Test
    public void movedInTheEditorItKeepsItsLengthAndFaders() {
        Analysis a = song("a", 120, fades(190)), b = song("b", 80, LOUD);
        Planner.Plan own = plan(a, b), p = plan(a, b, null, placed(own.mixOutTrackTime - 1.23, 0.4));
        assertTrue(p.toString(), p.segue && p.handoff && !p.fallback);
        assertEquals(own.mixOutTrackTime - 1.23, p.mixOutTrackTime, 1e-6);   // not snapped to a downbeat
        assertEquals(0.4, p.mixInTrackTime, 1e-6);
        assertEquals(own.durationSec, p.durationSec, 1e-9);
        Mix m = Mix.blend(p, "a", "b", 200);
        assertTrue(m.in.gain.at(m.t0 + 0.02) > 0.99);
        // the overview lets it go no further than the planner does
        assertEquals(200 - 0.1 - own.durationSec, Planner.windowLimits(own, 200, 200, 26.5)[1], 1e-9);
        // held inside the song; one already played: the planner's own
        assertEquals(200 - 0.1 - own.durationSec, plan(a, b, null, placed(199.9, -1)).mixOutTrackTime, 1e-6);
        assertEquals(own.mixOutTrackTime, plan(a, b, null, placed(5, -1)).mixOutTrackTime, 1e-6);
    }

    @Test
    public void movedWithAChoiceOfItsOwnItIsAsPicked() {
        Analysis a = song("a", 120, fades(190)), b = song("b", 80, LOUD);
        MixOverride length = placed(180, -1), preset = placed(180, -1), match = placed(180, -1);
        length.bars = 4;
        preset.preset = "smooth";
        match.beatMatch = "off";
        for (MixOverride ov : new MixOverride[]{length, preset, match}) {
            Planner.Plan p = plan(a, b, null, ov);
            assertFalse(p.toString(), p.segue || p.handoff);
        }
    }

    @Test
    public void theLastLineIsSungToItsEnd() {
        Planner.Sung sung = new Planner.Sung();
        sung.out = new double[][]{{150, 192}};
        Planner.Plan p = plan(song("a", 120, t -> t < 190 ? -10 : t < 196 ? -19 : -60), song("b", 80, LOUD), sung, null);
        assertTrue(p.toString(), p.segue);
        assertTrue("out at " + p.mixOutTrackTime, p.mixOutTrackTime >= 191.7 && p.mixOutTrackTime < 192.6);
    }

    @Test
    public void anEchoOutRepeatsInTheNextSongsBeat() {
        // both sing to the end and from the start, and the next song starts too quietly for a radio change
        Planner.Sung sung = new Planner.Sung();
        sung.out = new double[][]{{140, 185.4}, {186.1, 200}};
        sung.in = new double[][]{{0, 60}};
        int seen = 0;
        for (double bpm : new double[]{80, 88, 150, 165}) {
            Planner.Plan p = plan(song("a", 120, LOUD), song("b", bpm, t -> t < 8 ? -20 : -10), sung, null);
            if (p.echo == null) continue;
            seen++;
            double k = p.echo.delaySec / (60 / bpm);
            assertTrue(bpm + ": " + p.echo.delaySec, Math.abs(k - 0.5) < 1e-6 || Math.abs(k - 1) < 1e-6 || Math.abs(k - 2) < 1e-6);
            assertEquals(p.echo.fromSec, p.echo.preSec + p.echo.delaySec, 1e-6);
            assertEquals("the echo lasts as long as the mix", p.durationSec, p.echo.beats * p.echo.delaySec, 1e-6);
            assertEquals("the beat before the last is sung: only the last one is fed", 0.5, p.echo.fromSec, 1e-6);
            double[][] hp = p.curves.out.get("highpassHz");
            assertNotNull(hp);
            assertEquals("the bass goes on the catch, not before it", 20, hp[0][1], 1e-6);
            for (double[] q : hp) assertTrue(q[0] < 0.1 || q[1] == 200);
        }
        assertTrue("only " + seen + " of 4 pairs got an echo", seen >= 3);
    }
}
