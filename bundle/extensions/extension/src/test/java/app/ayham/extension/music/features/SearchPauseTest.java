package app.ayham.extension.music.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

/** The automatic video searches wait after YouTube refuses one. */
public class SearchPauseTest {
    private static final long MIN = 60_000;
    private long now = 5;
    private int sent;
    private final SearchPause p = new SearchPause(() -> now);

    /** One search answered with [code]; what came of it: "ok", "HTTP n" or "waits". */
    private String search(boolean automatic, int code) throws Exception {
        java.util.concurrent.Callable<String> c = () -> {
            sent++;
            if (code != 200) throw new SearchPause.HttpError(code);
            return "ok";
        };
        try {
            return automatic ? p.automatic(c) : p.asked(c);
        } catch (SearchPause.Waiting e) {
            return "waits";
        } catch (SearchPause.HttpError e) {
            return e.getMessage();
        }
    }

    @Test
    public void afterARefusalTheSecondSearchIsNotSent() throws Exception {
        assertEquals("HTTP 403", search(true, 403));
        assertEquals("waits", search(true, 200));
        assertEquals(1, sent);
        now += 2 * MIN - 1;
        assertEquals("waits", search(true, 200));
        now += 1;
        assertEquals("ok", search(true, 200));
        assertEquals(2, sent);
    }

    @Test
    public void eachFurtherRefusalDoublesItUpTo16Minutes() throws Exception {
        for (long min : new long[]{2, 4, 8, 16, 16}) {
            assertEquals("HTTP 429", search(true, 429));
            assertEquals(min * MIN, p.leftMs());
            now += min * MIN;
        }
        assertEquals("ok", search(true, 200));
        assertEquals("HTTP 429", search(true, 429));
        assertEquals(2 * MIN, p.leftMs());
    }

    @Test
    public void theListenersSearchAlwaysGoesOut() throws Exception {
        search(true, 403);
        now += MIN;
        assertEquals("HTTP 403", search(false, 403));
        assertEquals(MIN, p.leftMs()); // neither longer nor started again
        assertEquals("ok", search(false, 200));
        assertEquals("ok", search(true, 200)); // its answer ends the pause
        assertEquals(4, sent);
    }

    @Test
    public void afterAChoiceTheSongsNextSearchIsTheListeners() throws Exception {
        search(true, 403);
        p.chose("songA");
        assertEquals("waits", searchFor("songB", 200));
        assertEquals("HTTP 403", searchFor("songA", 403)); // sent, refused again
        assertEquals("waits", searchFor("songA", 200)); // once only: the second search is not sent
        assertEquals(2, sent);
        p.chose("songA");
        assertEquals("ok", searchFor("songA", 200));
        assertEquals("ok", searchFor("songA", 200)); // a good answer ends the pause for all
        assertEquals("ok", searchFor(null, 200));
    }

    private String searchFor(String song, int code) throws Exception {
        try {
            return p.search(song, () -> {
                sent++;
                if (code != 200) throw new SearchPause.HttpError(code);
                return "ok";
            });
        } catch (SearchPause.Waiting e) {
            return "waits";
        } catch (SearchPause.HttpError e) {
            return e.getMessage();
        }
    }

    @Test
    public void otherFailuresDoNotPause() throws Exception {
        assertEquals("HTTP 500", search(true, 500));
        assertEquals("HTTP 404", search(true, 404));
        try {
            p.automatic(() -> {
                throw new java.io.IOException("no network");
            });
            fail();
        } catch (java.io.IOException e) {
            // as it was
        }
        assertEquals("ok", search(true, 200));
    }
}
