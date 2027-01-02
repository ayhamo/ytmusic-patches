package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** A new user's lyrics order, in Morphe's provider ids (SungLyrics.DEFAULT_ORDER). */
public class LyricsOrderTest {
    @Test
    public void theOrderIsTheUsersList() {
        List<String> on = new ArrayList<>(), off = new ArrayList<>();
        for (String t : SungLyrics.DEFAULT_ORDER.split(",")) {
            if (t.isEmpty()) continue;
            if (t.startsWith("-")) off.add(t.substring(1));
            else on.add(t);
        }
        assertEquals(Arrays.asList("LrcRed", "bLyrics", "Unison", "Apple", "LyricsPlus", "Musixmatch", "LRCLIB",
                "SimpMusic", "Genius"), on);
        assertEquals(Arrays.asList("Captions", "Spotify", "YTMusic", "QQ", "NetEase", "KuGou", "Luna", "PetitLyrics", "AMLL", "LunaBeat", "Lyricify",
                "Deezer", "SpicyLyrics", "Kuwo"), off);
    }

    @Test
    public void linesAllAtZeroAreNotSynced() {
        List<Planner.LineShape> zero = new ArrayList<>(), timed = new ArrayList<>();
        for (int i = 0; i < 20; i++) zero.add(new Planner.LineShape(0, Double.NaN, 4, null, false));
        for (int i = 0; i < 4; i++) timed.add(new Planner.LineShape(10 + i, Double.NaN, 4, null, false));
        assertEquals(false, SungLyrics.timed(zero));
        assertEquals(true, SungLyrics.timed(timed));
        assertEquals(false, SungLyrics.timed(timed.subList(0, 3)));
    }
}
