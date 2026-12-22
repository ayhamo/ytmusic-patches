package app.ayham.extension.music.automix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * versions.md "Auto's tools" rule 10, the build-up: the playing song's last beat rolling into the next
 * song's drop (test_automix_plan.mjs' cases, 2026-12-22).
 */
public class BuildUpTest {
    @Before
    @After
    public void clear() {
        Planner.forgetMoves();
    }

    private static Analysis.Curve curve(double step, int n, DoubleUnaryOperator f) {
        Analysis.Curve c = new Analysis.Curve();
        c.start = 0;
        c.step = step;
        c.values = new double[n];
        for (int i = 0; i < n; i++) c.values[i] = f.applyAsDouble(i * step);
        return c;
    }

    /** 120 BPM, bar 2 s, downbeats at 0.4 + 2k: its level in dB, bass and voice by time. */
    private static Analysis song(DoubleUnaryOperator level, DoubleUnaryOperator bass, DoublePredicate sung) {
        Analysis a = PlannerTest.song("s", 120, 200, 1);
        a.firstDownbeatSec = a.tailGrid.firstDownbeatSec = 0.4;
        a.introEndSec = 0;
        a.loudnessCurve = curve(0.1, 2000, level);
        a.bassCurve = curve(0.25, 800, bass);
        Analysis.VocalWindow w = new Analysis.VocalWindow();
        w.startSec = 0;
        w.fps = 20;
        w.curve = new float[4000];
        for (int i = 0; i < 4000; i++) w.curve[i] = sung.test(i / 20.0) ? 0.9f : 0.02f;
        a.vocals.add(w);
        return a;
    }

    private static Analysis plain() {
        return song(t -> -10, t -> 0.6, t -> false);
    }

    private static Analysis drop(double at, DoublePredicate sung) {
        return song(t -> t < at ? -16 : -10, t -> t < at ? 0.1 : 0.6, sung);
    }

    private static Analysis b() {
        return drop(32.4, t -> false);
    }

    /** Auto's plain blend of 4 bars: A 170.4-178.4 s, both at x1. */
    private static Planner.Plan plan() {
        Planner.Plan p = new Planner.Plan();
        p.style = "blend";
        p.v2 = true;
        p.bars = 4;
        p.durationSec = 8;
        p.mixOutTrackTime = 170.4;
        p.mixInTrackTime = 0.4;
        p.beatSec = 0.5;
        p.barSec = 2;
        p.curves = new Curves();
        p.curves.durationSec = 8;
        return p;
    }

    private static Planner.Build build(Planner.Plan p, Analysis a, Analysis b) {
        Planner.Picks t = Planner.autoTools(p, a, b, null, true);
        return t == null ? null : t.build;
    }

    private static double at(double[][] c, double x) {
        int k = 0;
        while (k < c.length && c[k][0] < x - 1e-9) k++;
        double[] q = c[Math.max(0, k - 1)], r = c[Math.min(k, c.length - 1)];
        return r[0] == q[0] ? r[1] : q[1] + (r[1] - q[1]) * (x - q[0]) / (r[0] - q[0]);
    }

    private static void rises(double[][] c) {
        for (int i = 1; i < c.length; i++) assertTrue(Arrays.deepToString(c), c[i][0] > c[i - 1][0]);
    }

    @Test
    public void rollsIntoTheDrop() {
        Planner.Plan p = plan();
        p.curves.out.put("rate", new double[][]{{0, 1}});
        Planner.Picks t = Planner.autoTools(p, plain(), b(), null, true);
        assertNotNull(t.build);
        assertNull(t.lane);
        assertNull(t.fx);
        assertNull(t.looping);
        assertNull(t.cue);
        Planner.applyTools(p, t);
        assertEquals("the window ends on the drop", 32.4, p.mixInTrackTime + p.durationSec, 1e-6);
        double[][] want = {{4, 173.9, 0.5}, {6, 173.9, 0.25}, {7, 173.9, 0.125}};
        for (int k = 0; k < 3; k++) assertArrayEquals(want[k], p.cuesOut[k], 1e-9);
        assertEquals(Arrays.asList("build", "echoTail"), p.tools.moves);
        assertTrue(p.tools.build);
        assertEquals("custom", p.preset);
        assertTrue("the tempo stays", p.curves.out.containsKey("rate"));
        double[][] g = p.curves.out.get("gain"), in = p.curves.in.get("gain"), bass = p.curves.in.get("bassDb");
        for (double[][] c : new double[][][]{g, in, bass, p.curves.out.get("highpassHz"), p.curves.out.get("echoSend")}) rises(c);
        double[][] heard = {{5.9, 1}, {6.1, 1}, {6.2, 0}, {6.35, 1}, {7.2, 1}, {7.1, 0}, {8, 0}};
        for (double[] h : heard) assertEquals("A at " + h[0], h[1], at(g, h[0]), 1e-6);
        assertEquals(0.75, at(in, 5.9), 1e-9);
        assertEquals(0.45, at(in, 7.5), 1e-9);
        assertEquals(1, at(in, 8), 1e-9);
        assertEquals(-54, at(bass, 7.9), 1e-9);
        assertEquals(0, at(bass, 8), 1e-9);

        // (without the loudness trim, which turns A down over the window as in any mix)
        p.trim = null;
        // on the decks: A's last beat repeats, then half of it, then a quarter; B reaches its drop at the end
        Mix m = Mix.blend(p, "a", "b", 200);
        assertEquals(174.3, m.out.trackAt(m.t0 + 3.9), 1e-6);
        assertEquals(173.9, m.out.trackAt(m.t0 + 4.5), 1e-6);
        assertEquals(174.0, m.out.trackAt(m.t0 + 6.35), 1e-6);
        assertEquals(173.925, m.out.trackAt(m.t0 + 7.9), 1e-6);
        assertEquals(32.4, m.in.trackAt(m.t0 + 8), 1e-6);
        assertEquals(1, m.out.gain.at(m.t0 + 5.9), 1e-6);
        assertEquals(0, m.out.gain.at(m.t0 + 6.2), 1e-6);
        assertTrue(m.fx);
        assertEquals(0.25, m.echoSec, 1e-9);
    }

    /** A sped up to B's tempo: the chops keep the mix's beat, and none runs past the drop. */
    @Test
    public void aSpedUpSongKeepsTheMixsBeat() {
        Planner.Plan p = plan();
        p.outRate = 1.05;
        p.durationSec = p.curves.durationSec = 7.619;
        Planner.applyTools(p, Planner.autoTools(p, plain(), b(), null, true));
        assertNotNull(p.tools);
        assertTrue(p.tools.build);
        rises(p.curves.out.get("gain"));
        assertEquals(7.619, p.curves.out.get("gain")[p.curves.out.get("gain").length - 1][0], 1e-9);
    }

    @Test
    public void onlyWhereItFits() {
        // mid-line at the roll's start: a bar later or earlier (4 bars: over 2, else 3)
        assertEquals(2, build(plan(), song(t -> -10, t -> 0.6, t -> t >= 174 && t < 175.4), b()).cues[0][0], 1e-9);
        assertNull("never inside a line", build(plan(), song(t -> -10, t -> 0.6, t -> t >= 170 && t < 178), b()));
        Analysis unknown = plain();
        unknown.vocals.clear();
        assertNull("its voice unknown", build(plan(), unknown, b()));
        assertNull("B sings before its drop", build(plan(), plain(), drop(32.4, t -> t > 20 && t < 32.4)));
        assertNull("no drop", build(plan(), plain(), plain()));
        assertNull("too far into the song", build(plan(), plain(), drop(90.4, t -> false)));
        assertNull("a drop without a beat", build(plan(), plain(), song(t -> t < 32.4 ? -16 : -10, t -> 0.1, t -> false)));
        assertNull("A already quiet", build(plan(), song(t -> t >= 170 ? -20 : -10, t -> 0.6, t -> false), b()));
        Analysis weak = b();
        weak.gridConfidence = 0.5;
        assertNull("a weak grid", build(plan(), plain(), weak));
        Analysis noLevel = b();
        noLevel.loudnessCurve = null;
        assertNull("its level unknown", build(plan(), plain(), noLevel));
        Planner.Plan two = plan();
        two.bars = 2;
        two.durationSec = 4;
        assertNull("under 4 bars", build(two, plain(), b()));
        Planner.Plan clash = plan();
        clash.harmonic = new Planner.Harmonic();
        clash.harmonic.severeClash = true;
        assertNull("the keys clash", build(clash, plain(), b()));
        Planner.Plan glide = plan();
        glide.glide = new Planner.Glide(1.05, 16, 0.5);
        assertNull("a glide", build(glide, plain(), b()));
    }

    /** 8 bars: a 4-bar roll; mid-line there, a bar later before a bar earlier. */
    @Test
    public void anEightBarWindow() {
        Planner.Plan p = plan();
        p.bars = 8;
        p.durationSec = p.curves.durationSec = 16;
        p.mixOutTrackTime = 162.4;
        assertArrayEquals(new double[]{8, 169.9, 0.5}, build(p, plain(), b()).cues[0], 1e-9);
        assertArrayEquals(new double[]{12, 169.9, 0.25}, build(p, plain(), b()).cues[1], 1e-9);
        assertArrayEquals(new double[]{14, 169.9, 0.125}, build(p, plain(), b()).cues[2], 1e-9);
        assertEquals(10, build(p, song(t -> -10, t -> 0.6, t -> t >= 170 && t < 171), b()).cues[0][0], 1e-9);
        assertEquals(6, build(p, song(t -> -10, t -> 0.6, t -> t >= 170 && t < 173), b()).cues[0][0], 1e-9);
    }

    /** Auto's whole plan for the pair takes it; an edit of A's or B's jumps, or a preset, doesn't. */
    @Test
    public void autosOwnPlanTakesIt() {
        Planner.Settings s = new Planner.Settings();
        s.version = 3;
        Analysis next = b();
        next.introEndSec = 32.4;   // (no intro: a drop-in instead)
        Planner.Plan p = Planner.plan(s, "a", "b", plain(), next, 200, 60, 60 + PlannerTest.EARLIEST_LEAD, null);
        assertTrue(p.toString(), p.tools != null && p.tools.build);
        assertEquals(32.4, p.mixInTrackTime + p.durationSec * p.rate, 1e-6);
        double end = p.mixOutTrackTime + p.durationSec * p.outRate;
        for (double[] c : p.cuesOut) assertTrue(c[1] >= p.mixOutTrackTime && c[1] + c[2] <= end);
        MixOverride o = new MixOverride();
        o.cuesOut = new double[][]{{0, 150, 0.5}};
        Planner.Plan q = Planner.plan(s, "a", "b", plain(), next, 200, 60, 60 + PlannerTest.EARLIEST_LEAD, null, o, 1, 1);
        assertNull(q.tools);
        assertEquals(150, q.cuesOut[0][1], 1e-9);
    }

    /** Heard on either of the last two mixes: not again; Best Mix (no history) still sees it. */
    @Test
    public void notTwiceWithinThreeMixes() {
        Planner.heard("blend", Arrays.asList("build", "echoTail"));
        assertNull(build(plan(), plain(), b()));
        Planner.heard("blend");
        assertNull(build(plan(), plain(), b()));
        assertNotNull(Planner.autoTools(plan(), plain(), b(), null, false).build);
        Planner.heard("blend");
        assertNotNull(build(plan(), plain(), b()));
    }
}
