package app.ayham.extension.music.addons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import org.junit.Test;

/** protocol.md §7, credit versions: the aside's names are read against the credit folded, as artists are (§7 rule 5). */
public class CreditVersionTest {
    @Test
    public void anAccentOnOneSideOnlyIsStillTheCredit() {
        assertTrue(TrackMatcher.parseTitle("Halo (Beyonce Version)", "Beyoncé").versions.isEmpty());
        assertTrue(TrackMatcher.parseTitle("Halo (Beyoncé Version)", "Beyonce").versions.isEmpty());
        assertTrue(TrackMatcher.parseTitle("Simarik (Tarkan Version)", "Tarkan").versions.isEmpty());
    }

    @Test
    public void anotherWordStillMakesItAVersion() {
        assertEquals(Collections.singleton("version"), TrackMatcher.parseTitle("Halo (Beyonce Fan Version)", "Beyoncé").versions);
    }

    /** The, with and feat may join the names (audit 2026-11-28). */
    @Test
    public void joiningWordsBetweenTheNames() {
        assertTrue(TrackMatcher.parseTitle("Home (The Lumineers with Ana Version)", "The Lumineers, Ana").versions.isEmpty());
        assertTrue(TrackMatcher.parseTitle("Home (Lumineers feat Ana Version)", "The Lumineers feat. Ana").versions.isEmpty());
    }

    /** A version or noise word is never a name: "(Karaoke Kings Version)" stays a karaoke take. */
    @Test
    public void aVersionWordInTheCreditKeepsItATake() {
        assertTrue(TrackMatcher.parseTitle("Dreams (Karaoke Kings Version)", "Stevie Lane, Karaoke Kings").versions.contains("karaoke"));
        assertTrue(!TrackMatcher.parseTitle("Dreams (Official Kings Version)", "Official Kings").versions.isEmpty());
    }
}
