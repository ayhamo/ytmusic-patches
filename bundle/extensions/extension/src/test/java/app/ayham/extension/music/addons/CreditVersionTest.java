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
}
