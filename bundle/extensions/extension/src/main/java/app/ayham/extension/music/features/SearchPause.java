package app.ayham.extension.music.features;

import java.util.concurrent.Callable;
import java.util.function.LongSupplier;

/**
 * The automatic video searches wait after YouTube refuses one (403 or 429): 2 minutes, and twice as long
 * after each further refusal, at most 16. An answer sets it back. A search the listener asked for always
 * goes out, and its answer counts too. Kept for this run of the app only.
 */
final class SearchPause {
    static final long FIRST_MS = 2 * 60_000, MOST_MS = 16 * 60_000;

    /** An HTTP answer that is an error, with its code. */
    static final class HttpError extends Exception {
        final int code;

        HttpError(int code) {
            super("HTTP " + code);
            this.code = code;
        }
    }

    /** An automatic search not sent: YouTube refused one a short while ago. Says nothing about the song. */
    static final class Waiting extends Exception {
        Waiting(long ms) {
            super("searches wait " + (ms + 999) / 1000 + " s more: YouTube refused one");
        }
    }

    private final LongSupplier clock;
    /** The pause running or the last one; 0: none since the last good answer. */
    private long lengthMs, untilMs;

    SearchPause(LongSupplier clock) {
        this.clock = clock;
    }

    /** What is left of the pause, 0 when searches may go out. */
    synchronized long leftMs() {
        return lengthMs == 0 ? 0 : Math.max(0, untilMs - clock.getAsLong());
    }

    /** The song whose canvas the listener just chose about: its next search is theirs. */
    private String chosen;

    synchronized void chose(String songId) {
        chosen = songId;
    }

    private synchronized boolean take(String songId) {
        if (songId == null || !songId.equals(chosen)) return false;
        chosen = null;
        return true;
    }

    /** A search for [songId]: the first one after the listener's choice is theirs, any other automatic. */
    <T> T search(String songId, Callable<T> search) throws Exception {
        return take(songId) ? asked(search) : automatic(search);
    }

    /** A search nobody asked for: [Waiting] during a pause, without asking YouTube. */
    <T> T automatic(Callable<T> search) throws Exception {
        long left = leftMs();
        if (left > 0) throw new Waiting(left);
        return asked(search);
    }

    /** The listener's own search: never held back. */
    <T> T asked(Callable<T> search) throws Exception {
        try {
            T answer = search.call();
            answered();
            return answer;
        } catch (HttpError e) {
            if (e.code == 403 || e.code == 429) refused();
            throw e;
        }
    }

    private synchronized void answered() {
        lengthMs = 0;
    }

    /** A refusal while the pause runs (the listener's search) leaves it as it is. */
    private synchronized void refused() {
        if (leftMs() > 0) return;
        lengthMs = lengthMs == 0 ? FIRST_MS : Math.min(MOST_MS, lengthMs * 2);
        untilMs = clock.getAsLong() + lengthMs;
    }
}
