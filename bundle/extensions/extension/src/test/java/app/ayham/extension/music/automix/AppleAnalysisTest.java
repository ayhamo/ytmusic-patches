package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * spec/automix/apple-cases.json against AppleAnalysis (apple-analysis.md rules 4 and 5), built the
 * way the extension's scripts/apple_analysis_tests.mjs builds them; then rule 3's envelope on clicks.
 */
@SuppressWarnings("unchecked")
public class AppleAnalysisTest {

    private static Map<String, Object> cases() throws Exception {
        File f = new File(specDir(), "automix/apple-cases.json");
        return (Map<String, Object>) Json.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    private static double[] beatList(Map<String, Object> b) {
        int count = (int) Json.num(b, "count");
        double start = Json.num(b, "startMs"), step = Json.num(b, "stepMs");
        double[] out = new double[count];
        for (int i = 0; i < count; i++) out[i] = start + i * step;
        return out;
    }

    private static double[] barList(double[] beats, Map<String, Object> bars) {
        int every = (int) Json.num(bars, "every"), from = (int) Json.num(bars, "fromBeat");
        double plus = Json.num(bars, "plusMs");
        List<Double> out = new ArrayList<>();
        for (int i = 0; i < beats.length; i++) if (i >= from && (i - from) % every == 0) out.add(beats[i] + plus);
        double[] a = new double[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    private static AppleAnalysis.Envelope envelope(double[] beatsMs, List<Object> pulses, double durationSec) {
        float[] values = new float[(int) Math.round(durationSec / 0.01)];
        for (Object o : pulses) {
            Map<String, Object> p = (Map<String, Object>) o;
            double from = Json.num(p, "from"), to = Json.num(p, "to"), lag = Json.num(p, "lagMs") / 1000, value = Json.num(p, "value");
            for (double ms : beatsMs) {
                double t = ms / 1000;
                if (t < from || t >= to) continue;
                long i = Math.round((t + lag) / 0.01);
                if (i >= 0 && i < values.length && value > values[(int) i]) values[(int) i] = (float) value;
            }
        }
        AppleAnalysis.Envelope e = new AppleAnalysis.Envelope();
        e.start = 0;
        e.step = 0.01;
        e.values = values;
        return e;
    }

    private static boolean near(Double got, Double want, double tol) {
        if (got == null || want == null) return got == want;
        return Math.abs(got - want) <= tol;
    }

    @Test
    public void offsetCases() throws Exception {
        List<String> fails = new ArrayList<>();
        int n = 0;
        for (Object o : (List<Object>) cases().get("offset")) {
            Map<String, Object> c = (Map<String, Object>) o, e = (Map<String, Object>) c.get("expect");
            String name = (String) c.get("name");
            double[] beats = beatList((Map<String, Object>) c.get("beats"));
            AppleAnalysis.Attrs attrs = new AppleAnalysis.Attrs();
            attrs.beatsMs = beats;
            double dur = Json.num(c, "durationSec");
            AppleAnalysis.Check r = AppleAnalysis.checkOffset(attrs, envelope(beats, (List<Object>) c.get("pulses"), dur), dur, Json.num(c, "appleDurationSec"));
            if (r.ok != Boolean.TRUE.equals(e.get("ok"))) fails.add(name + ": ok " + r.ok + " (" + r.why + ")");
            if (e.containsKey("why") && !e.get("why").equals(r.why)) fails.add(name + ": why '" + r.why + "', expected '" + e.get("why") + "'");
            if (e.containsKey("whyStartsWith") && (r.why == null || !r.why.startsWith((String) e.get("whyStartsWith"))))
                fails.add(name + ": why '" + r.why + "'");
            if (e.containsKey("offsetSec") && !near(r.offsetSec, Json.num(e, "offsetSec"), 0.006))
                fails.add(name + ": offset " + r.offsetSec + ", expected " + e.get("offsetSec"));
            n++;
        }
        assertEquals(7, n);
        assertTrue(String.join("\n", fails), fails.isEmpty());
    }

    @Test
    public void mapCases() throws Exception {
        List<String> fails = new ArrayList<>();
        int n = 0;
        for (Object o : (List<Object>) cases().get("map")) {
            Map<String, Object> c = (Map<String, Object>) o, e = (Map<String, Object>) c.get("expect");
            String name = (String) c.get("name");
            double[] beats = beatList((Map<String, Object>) c.get("beats"));
            AppleAnalysis.Attrs attrs = new AppleAnalysis.Attrs();
            attrs.beatsMs = beats;
            attrs.barsMs = barList(beats, (Map<String, Object>) c.get("bars"));
            Map<String, Object> key = (Map<String, Object>) c.get("key");
            attrs.tonic = (String) key.get("tonic");
            attrs.mode = (String) key.get("mode");
            Analysis a = new Analysis();
            assertTrue(name, AppleAnalysis.into(a, attrs, Json.num(c, "offsetSec"), Json.num(c, "durationSec"), Collections.emptyList()));
            for (Map.Entry<String, Object> x : e.entrySet()) {
                Object got = field(a, x.getKey());
                Object want = x.getValue();
                boolean ok = want instanceof Number
                        ? got instanceof Number && near(((Number) got).doubleValue(), ((Number) want).doubleValue(), 1e-6 * Math.max(1, Math.abs(((Number) want).doubleValue())) + 1e-9)
                        : want == null ? got == null : want.equals(got);
                if (!ok) fails.add(name + ": " + x.getKey() + " " + got + ", expected " + want);
            }
            n++;
        }
        assertEquals(4, n);
        assertTrue(String.join("\n", fails), fails.isEmpty());
    }

    /** The case's field names on our analysis; no key reads as null (the schema's null). */
    private static Object field(Analysis a, String k) {
        switch (k) {
            case "bpm": return a.bpm;
            case "beatIntervalSec": return a.beatIntervalSec;
            case "firstDownbeatSec": return a.firstDownbeatSec;
            case "gridConfidence": return a.gridConfidence;
            case "tailGridBpm": return a.tailGrid == null ? null : a.tailGrid.bpm;
            case "headBeatsFirst": return a.headBeats == null || a.headBeats.beats.length == 0 ? null : a.headBeats.beats[0];
            case "headBeatsDownbeatsFirst": return a.headBeats == null || a.headBeats.downbeats.length == 0 ? null : a.headBeats.downbeats[0];
            case "headBeatsConfidence": return a.headBeats == null ? null : a.headBeats.confidence;
            case "tailBeats": return a.tailBeats != null;
            case "keyName": return a.keyName;
            case "camelot": return a.camelotNum > 0 ? a.camelotNum + String.valueOf(a.camelotLetter) : null;
            case "keyConfidence": return a.keyName == null ? null : a.keyConfidence;
            default: throw new AssertionError("no field " + k);
        }
    }

    @Test
    public void vocalCases() throws Exception {
        int n = 0;
        for (Object o : (List<Object>) cases().get("vocals")) {
            Map<String, Object> c = (Map<String, Object>) o, e = (Map<String, Object>) c.get("expect"), w = (Map<String, Object>) c.get("window");
            String name = (String) c.get("name");
            AppleAnalysis.Attrs attrs = new AppleAnalysis.Attrs();
            attrs.vocals = new ArrayList<>();
            for (Object s : (List<Object>) c.get("spans")) {
                Map<String, Object> m = (Map<String, Object>) s;
                AppleAnalysis.Span sp = new AppleAnalysis.Span();
                sp.startMs = Json.num(m, "startInMilliseconds");
                sp.endMs = Json.num(m, "endInMilliseconds");
                sp.strength = (String) m.get("strength");
                attrs.vocals.add(sp);
            }
            double start = Json.num(w, "startSec");
            List<Analysis.VocalWindow> got = AppleAnalysis.vocals(attrs, Json.num(c, "offsetSec"),
                    Collections.singletonList(new double[]{start, Json.num(w, "lengthSec")}));
            assertEquals(name, 1, got.size());
            Analysis.VocalWindow v = got.get(0);
            assertEquals(name + ": fps", Json.num(e, "fps"), v.fps, 0);
            assertEquals(name + ": length", (int) Json.num(e, "length"), v.curve.length);
            for (Object p : (List<Object>) e.get("at")) {
                double[] at = Json.nums(p);
                assertEquals(name + ": at " + at[0] + " s", at[1], v.curve[(int) Math.round((at[0] - start) * v.fps)], 1e-6);
            }
            n++;
        }
        assertEquals(1, n);
    }

    /** Rule 3 on a click every half second: Apple's times on it as they are, and found again moved by 150 ms. */
    @Test
    public void envelopeOnClicks() {
        int sr = AppleAnalysis.ENV_RATE;
        double dur = 120;
        double[] beatsMs = new double[240];
        for (int i = 0; i < beatsMs.length; i++) beatsMs[i] = 250 + i * 500;
        AppleAnalysis.Attrs attrs = new AppleAnalysis.Attrs();
        attrs.beatsMs = beatsMs;
        for (double shift : new double[]{0, 0.15}) {
            float[] mono = new float[(int) (dur * sr)];
            for (double ms : beatsMs) {
                int at = (int) Math.round((ms / 1000 + shift) * sr);
                for (int k = 0; k < 40 && at + k < mono.length; k++) mono[at + k] = (float) (0.8 * Math.exp(-k / 8.0));
            }
            AppleAnalysis.Envelope env = AppleAnalysis.onsetEnvelope(mono, mono.length, sr);
            AppleAnalysis.Check c = AppleAnalysis.checkOffset(attrs, env, dur, dur);
            assertTrue("shift " + shift + ": " + c.why, c.ok);
            assertEquals("shift " + shift + ": " + c.why, shift, c.offsetSec, 0.02);
            assertEquals(shift == 0 ? "on Apple's times" : "moved", c.why);
        }
    }

    @Test
    public void appleRecordRoundTrips() {
        Analysis a = new Analysis();
        a.fileKey = "abc";
        a.durationSec = 200;
        a.analysisVersion = AppleAnalysis.VERSION;
        a.appleAnalysis = new Analysis.AppleRef();
        a.appleAnalysis.id = "1433976958";
        a.appleAnalysis.offsetSec = 0.12;
        a.appleAnalysis.why = "moved";
        Analysis b = Analysis.fromJson((Map<String, Object>) Json.parse(Json.write(a.toJson())));
        assertNotNull(b.appleAnalysis);
        assertEquals("1433976958", b.appleAnalysis.id);
        assertEquals(0.12, b.appleAnalysis.offsetSec, 1e-12);
        assertEquals("moved", b.appleAnalysis.why);
        assertEquals(Analysis.VERSION + "+apple1", b.analysisVersion);
        Analysis ours = new Analysis();
        ours.fileKey = "x";
        assertFalse(Json.write(ours.toJson()).contains("appleAnalysis"));
        assertNull(Analysis.fromJson((Map<String, Object>) Json.parse(Json.write(ours.toJson()))).appleAnalysis);
    }

    /** Rule 7's log line never carries a link. */
    @Test
    public void reasonsCarryNoLinks() {
        assertEquals("status 404", AppleAnalysis.reason(new IllegalStateException("http 404 for https://example.invalid/v1/x")));
        String r = AppleAnalysis.reason(new java.io.IOException("Unable to resolve host \"amp-api.music.apple.com\" via https://x"));
        assertFalse(r.contains("http") || r.contains("://"));
        assertEquals("no web player token", AppleAnalysis.reason(new IllegalStateException("no web player token")));
    }

    private static File specDir() {
        for (File d = new File("").getAbsoluteFile(); d != null; d = d.getParentFile()) {
            File s = new File(d, "spec/automix");
            if (s.isDirectory()) return s.getParentFile();
        }
        throw new AssertionError("spec/ not found above " + new File("").getAbsolutePath());
    }
}
