package app.ayham.extension.music.addons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Guests, the explicit mark, vowel signs, short names and takes in other languages (protocol.md §7). */
public class TrackMatcherNamesTest {
    private static TrackMatcher.Target song(String title, String artist) {
        TrackMatcher.Target t = new TrackMatcher.Target();
        t.title = title;
        t.artist = artist;
        t.durationSec = 200.0;
        return t;
    }

    private static TrackMatcher.Candidate row(String title, String artist) {
        TrackMatcher.Candidate c = new TrackMatcher.Candidate();
        c.title = title;
        c.artist = artist;
        c.durationSec = 200.0;
        return c;
    }

    private static List<String> order(TrackMatcher.Target t, TrackMatcher.Candidate... rows) {
        List<String> out = new ArrayList<>();
        for (TrackMatcher.Candidate c : TrackMatcher.ranked(Arrays.asList(rows), t)) out.add(c.title);
        return out;
    }

    @Test
    public void theSongsOwnGuestsGoFirst() {
        assertEquals("Night Drive", order(song("Night Drive", "Mara"), row("Night Drive (with Otto)", "Mara"), row("Night Drive", "Mara")).get(0));
        assertEquals("Night Drive (feat. Otto)", order(song("Night Drive (feat. Otto)", "Mara"),
                row("Night Drive", "Mara"), row("Night Drive (feat. Otto)", "Mara")).get(0));
    }

    @Test
    public void theExplicitMarkIsAPreference() {
        TrackMatcher.Target t = song("Loud", "Mara");
        t.isExplicit = true;
        TrackMatcher.Candidate clean = row("Loud", "Mara"), marked = row("Loud", "Mara");
        clean.explicit = false;
        marked.explicit = true;
        List<TrackMatcher.Candidate> got = TrackMatcher.ranked(Arrays.asList(clean, marked), t);
        assertEquals(2, got.size());   // never refused
        assertTrue(got.get(0) == marked);
        assertEquals("Loud", order(song("Loud", "Mara"), row("Loud (Clean)", "Mara"), row("Loud", "Mara")).get(0));
    }

    @Test
    public void onlyATagSaysCleanOrExplicit() {
        assertEquals(Boolean.FALSE, TrackMatcher.saysExplicit("Loud (Clean Version)"));
        assertEquals(Boolean.TRUE, TrackMatcher.saysExplicit("Loud - Explicit"));
        assertNull(TrackMatcher.saysExplicit("Loud (Clean Cut Remix)"));
        assertNull(TrackMatcher.saysExplicit("Clean"));
    }

    @Test
    public void vowelSignsTellSongsApart() {
        assertTrue(order(song("माता", "Mara"), row("मति", "Mara")).isEmpty());
        assertFalse(order(song("माता", "Mara"), row("माता", "Mara")).isEmpty());
        assertFalse(order(song("น้ำตา", "Mara"), row("น้ำตา", "Mara")).isEmpty());
    }

    @Test
    public void anXAndOneLetterNames() {
        assertEquals(Arrays.asList(Arrays.asList("harbour")), TrackMatcher.artistNames("X Harbour"));
        assertEquals(2, TrackMatcher.artistNames("Little Mo X & Otto Lane").size());
        assertEquals(2, TrackMatcher.artistNames("Mara x Otto").size());
        assertEquals(Arrays.asList(Arrays.asList("v")), TrackMatcher.artistNames("V"));
        assertEquals(TrackMatcher.artistNames("ABC"), TrackMatcher.artistNames("A.B.C."));
    }

    @Test
    public void oneTakeInTwoLanguagesIsOneTake() {
        assertFalse(order(song("Loud (Live)", "Mara"), row("Loud (ライブ)", "Mara")).isEmpty());
        assertTrue(order(song("Loud", "Mara"), row("Loud (кавер)", "Mara")).isEmpty());
    }

    @Test
    public void aCleanVersionIsTheSameTake() {
        for (String tag : new String[]{"(Clean Version)", "(Clean Edit)", "(Explicit Version)"})
            assertFalse(tag, order(song("Loud", "Mara"), row("Loud " + tag, "Mara")).isEmpty());
    }
}
