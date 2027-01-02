package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import org.junit.Test;

/** A playlist's pages when one of them fails. */
public class PlaylistPagesTest {
    private final List<String> asked = new ArrayList<>();
    private final List<Long> waits = new ArrayList<>();
    private final int[] partOf = {0};

    private static String page(String next, String... ids) {
        StringBuilder b = new StringBuilder("{\"contents\":[");
        for (String id : ids) b.append("{\"musicResponsiveListItemRenderer\":{\"playlistItemData\":{\"videoId\":\"").append(id).append("\"}}},");
        return b + (next == null ? "{}" : "{\"continuationCommand\":{\"token\":\"" + next + "\"}}") + "]}";
    }

    /** Three pages; the page of [bad] fails its first [times] times, with an error or a broken answer. */
    private List<String> read(String bad, int times, boolean broken) {
        return read(bad, times, broken, -1);
    }

    private List<String> read(String bad, int times, boolean broken, int dropRow) {
        int[] left = {times};
        return PlaylistSongs.pages(new PlaylistSongs.Source() {
            @Override
            public String page(String token) throws Exception {
                asked.add(String.valueOf(token));
                if (String.valueOf(token).equals(bad) && left[0]-- > 0) {
                    if (broken) return "<html>";
                    throw new java.io.IOException("HTTP 503");
                }
                return token == null ? PlaylistPagesTest.page("B", "a1", "a2") : token.equals("B") ? PlaylistPagesTest.page("C", "b1") : PlaylistPagesTest.page(null, "c1");
            }

            @Override
            public void sleep(long ms) {
                waits.add(ms);
            }
        }, "PLtest", true, new HashMap<>(), new HashSet<>(), dropRow, partOf);
    }

    @Test
    public void aLaterPageIsAskedAgainTwice() {
        assertEquals(Arrays.asList("a1", "a2", "b1", "c1"), read("B", 2, false));
        assertEquals(Arrays.asList("null", "B", "B", "B", "C"), asked);
        assertEquals(Arrays.asList(1000L, 3000L), waits);
        assertEquals(0, partOf[0]);
    }

    @Test
    public void thenThePartReadIsSaidToBeAPart() {
        assertEquals(Arrays.asList("a1", "a2", "b1"), read("C", 9, true));
        assertEquals(Arrays.asList("null", "B", "C", "C", "C"), asked);
        assertEquals(3, partOf[0]);
    }

    @Test
    public void thePlayingSongsRowCountsAsRead() {
        assertEquals(Arrays.asList("a1", "b1"), read("C", 9, false, 1));
        assertEquals(3, partOf[0]);
        assertEquals(Arrays.asList("a1", "a2", "b1"), read("C", 9, false, 7)); // it is in the part not read
        assertEquals(3, partOf[0]);
    }

    @Test
    public void theFirstPageIsNotAskedAgain() {
        assertNull(read("null", 9, false));
        assertEquals(1, asked.size());
        assertEquals(0, partOf[0]);
    }

    @Test
    public void theLineSaysHowMany() {
        AnalyseQueue.State s = new AnalyseQueue.State();
        s.total = s.checked = s.before = 300;
        assertEquals("Queue analysed: 300 / 300, 300 analysed before.", AnalyseQueue.text(s));
        s.partOf = 300;
        assertEquals("Queue analysed: 300 / 300, 300 analysed before. Only part of the playlist could be read (300 songs).", AnalyseQueue.text(s));
    }
}
