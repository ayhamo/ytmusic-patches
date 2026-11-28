package app.ayham.extension.music.automix;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Best Mix order and Restore order (best-mix.md rules 1, 2, 7) on YouTube Music's queue, through
 * Morphe's Jam bridge (YouTubeMusicBridge.QueueAccess): the queue's songs after the playing one
 * (not the Autoplay lane), and that part put in a new order by YT's own queue moves, the ones its
 * drag-to-reorder makes. Each entry is moved, never fetched again; the playing one keeps its place.
 */
public final class QueueOrder {
    private static final String TAG = "AyhamBestMix";
    private static final String JAM = "app.morphe.extension.music.patches.jam.YouTubeMusicBridge";
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** Apple lookups at a time (they go to the network). */
    private static final int APPLE_AT_ONCE = 6;

    private QueueOrder() {
    }

    /** The upcoming order before the last sort: the playing song and the ids after it. */
    private static volatile String undoCurrent;
    private static volatile List<String> undoIds;
    private static volatile boolean busy;

    /** Rule 1: Restore is offered while the queue Best Mix sorted still plays (the playing song is one of it). */
    public static boolean canRestore() {
        List<String> ids = undoIds;
        if (ids == null) return false;
        String cur = Automix.currentId();
        return cur == null || cur.equals(undoCurrent) || ids.contains(cur);
    }

    public static boolean busy() {
        return busy;
    }

    /** YT's queue through the Jam bridge, or null when no player has made one yet. */
    private static final class Jam {
        Object access;
        Class<?> type;
        java.util.concurrent.Executor exec;

        Object[] items() throws Exception {
            Object[] a = (Object[]) type.getMethod("patch_jamItems").invoke(access);
            return a == null ? new Object[0] : a;
        }

        int current() throws Exception {
            return (int) type.getMethod("patch_jamCurrent").invoke(access);
        }

        String id(Object item) throws Exception {
            return (String) type.getMethod("patch_jamVideoId", Object.class).invoke(access, item);
        }

        /** Casting: the queue lives on the other device, and the bridge only edits a local one. */
        boolean local() {
            try {
                return (boolean) type.getMethod("patch_jamLocal").invoke(access);
            } catch (Throwable t) {
                return true;
            }
        }
    }

    private static Jam jam() {
        try {
            Class<?> bridge = Class.forName(JAM);
            java.lang.reflect.Field f = bridge.getDeclaredField("queue");
            f.setAccessible(true);
            Object access = ((java.lang.ref.WeakReference<?>) f.get(null)).get();
            if (access == null) return null;
            Jam j = new Jam();
            j.access = access;
            j.type = Class.forName(JAM + "$QueueAccess");
            j.exec = (java.util.concurrent.Executor) j.type.getMethod("patch_jamExecutor").invoke(access);
            return j;
        } catch (Throwable t) {
            Log.w(TAG, "no queue bridge", t);
            return null;
        }
    }

    /** The queue as it is now (on YT's queue thread): {current index, its id, the ids after it}. */
    private static final class Snapshot {
        int index;
        String current;
        List<String> ids = new ArrayList<>();
        List<Object> upcoming = new ArrayList<>();
    }

    private static Snapshot snapshot(Jam j) throws Exception {
        if (!j.local()) throw new Refused("not while casting");
        Object[] items = j.items();
        int cur = j.current();
        if (items.length == 0 || cur < 0 || cur >= items.length) throw new Refused("YouTube Music's queue isn't ready");
        Snapshot s = new Snapshot();
        s.index = cur;
        s.current = j.id(items[cur]);
        for (int i = cur + 1; i < items.length; i++) {
            s.upcoming.add(items[i]);
            s.ids.add(j.id(items[i]));
        }
        return s;
    }

    /** A refusal said as it is. */
    private static final class Refused extends Exception {
        Refused(String why) {
            super(why);
        }
    }

    /**
     * Rule 7: the songs after [current] put in the order of [ids], the others after them as they
     * were, in one go on YT's queue thread. Answers how many entries moved.
     */
    private static int write(Jam j, String current, List<String> ids) throws Exception {
        Snapshot s = snapshot(j);
        if (current != null && !current.equals(s.current)) throw new Refused("another song is playing now");
        List<Object> want = BestMix.reordered(s.upcoming, ids, it -> {
            try {
                return j.id(it);
            } catch (Exception e) {
                return "";
            }
        });
        List<int[]> moves = BestMix.moves(s.upcoming, want);
        if (moves.isEmpty()) return 0;
        Method move;
        try {
            move = j.type.getMethod("patch_jamMove", int.class, int.class);
        } catch (NoSuchMethodException e) {
            throw new Refused("this Morphe version can't move songs in the queue");
        }
        int base = s.index + 1;
        try {
            for (int[] m : moves) move.invoke(j.access, base + m[0], base + m[1]);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Log.w(TAG, "a queue move failed", e.getCause());
            throw new Refused("YouTube Music's queue refused the new order");
        }
        // checked as YT lists it now
        Object[] after = j.items();
        int idx = j.current();
        if (idx != s.index) Log.w(TAG, "the queue's index moved from " + s.index + " to " + idx);
        boolean same = after.length == base + want.size();
        for (int k = 0; same && k < want.size(); k++) same = after[base + k] == want.get(k);
        if (!same) Log.w(TAG, "the queue reads back in another order than sent");
        Log.i(TAG, moves.size() + " queue moves for the " + s.upcoming.size() + " songs after the playing one");
        return moves.size();
    }

    /** Best Mix order (rules 2-8): [done] gets the overview's line, on the main thread. */
    public static void bestMix(Consumer<String> done) {
        Jam j = jam();
        Context c = Automix.context();
        if (j == null || c == null) {
            done.accept("Not sorted: start a song in YouTube Music first.");
            return;
        }
        if (busy) {
            done.accept("Not sorted: Best Mix is already sorting.");
            return;
        }
        busy = true;
        Consumer<String> end = line -> main.post(() -> {
            busy = false;
            done.accept(line);
        });
        j.exec.execute(() -> {
            Snapshot q;
            try {
                q = snapshot(j);
            } catch (Throwable t) {
                end.accept("Not sorted: " + why(t) + ".");
                return;
            }
            // the sort off YT's queue thread: saved analyses read from disk, Apple's from the network
            new Thread(() -> {
                try {
                    List<String> ids = q.ids.subList(0, Math.min(BestMix.MAX_SONGS, q.ids.size()));
                    Map<String, Analysis> analyses = new HashMap<>();
                    Map<String, BestMix.Summary> summaries = summaries(c, q.current, ids, analyses);
                    Planner.Settings s = Automix.settings();
                    // the bench's way (rule 6): Auto, the length the planner picks
                    s.bars = 0;
                    s.userBars = false;
                    BestMix.PlanPair plan = (from, to) -> BestMix.planCost(s, from, to, analyses.get(from), analyses.get(to));
                    List<BestMix.Song> songs = new ArrayList<>();
                    for (String id : ids) songs.add(song(id, summaries, analyses));
                    long t0 = System.nanoTime();
                    BestMix.Result r = BestMix.sortQueue(songs, song(q.current, summaries, analyses), plan);
                    if (r.refused != null) {
                        end.accept("Not sorted: " + r.refused + ".");
                        return;
                    }
                    List<String> order = new ArrayList<>();
                    for (int i : r.order) order.add(ids.get(i));
                    int apple = 0;
                    for (BestMix.Summary x : summaries.values()) if ("apple".equals(x.source)) apple++;
                    Log.i(TAG, BestMix.said(r) + " in " + (System.nanoTime() - t0) / 1000000 + " ms | from Apple: " + apple
                            + " | no data: " + (ids.size() - countIn(ids, summaries)));
                    if (order.equals(ids)) {
                        end.accept(BestMix.ALREADY + ".");
                        return;
                    }
                    j.exec.execute(() -> {
                        try {
                            int moved = write(j, q.current, order);
                            if (moved > 0) {
                                undoCurrent = q.current;
                                undoIds = new ArrayList<>(q.ids);
                                Automix.refreshQueue();
                                end.accept(BestMix.said(r) + ".");
                            } else end.accept(BestMix.ALREADY + ".");
                        } catch (Throwable t) {
                            if (!(t instanceof Refused)) Log.w(TAG, "Best Mix failed", t);
                            end.accept("Not sorted: " + why(t) + ".");
                        }
                    });
                } catch (Throwable t) {
                    Log.w(TAG, "Best Mix failed", t);
                    end.accept("Not sorted: " + why(t) + ".");
                }
            }, "AyhamBestMix").start();
        });
    }

    /** Restore order (rule 1): the songs Best Mix moved back in their old order; songs added since stay after them. */
    public static void restore(Consumer<String> done) {
        List<String> ids = undoIds;
        Jam j = jam();
        if (ids == null) {
            done.accept("Not restored: nothing to restore.");
            return;
        }
        if (j == null) {
            done.accept("Not restored: start a song in YouTube Music first.");
            return;
        }
        if (busy) {
            done.accept("Not restored: Best Mix is sorting.");
            return;
        }
        busy = true;
        j.exec.execute(() -> {
            String line;
            try {
                Snapshot s = snapshot(j);
                if (!s.current.equals(undoCurrent) && !ids.contains(s.current)) {
                    // the queue was replaced (a new playlist, a radio): nothing of it to put back
                    undoIds = null;
                    line = "Not restored: the queue was replaced.";
                } else {
                    write(j, null, ids);
                    undoIds = null;
                    Automix.refreshQueue();
                    line = "Best Mix: the queue is back in its old order.";
                }
            } catch (Throwable t) {
                if (!(t instanceof Refused)) Log.w(TAG, "restore failed", t);
                line = "Not restored: " + why(t) + ".";
            }
            String said = line;
            main.post(() -> {
                busy = false;
                done.accept(said);
            });
        });
    }

    private static String why(Throwable t) {
        return t instanceof Refused ? t.getMessage() : "something went wrong";
    }

    private static BestMix.Song song(String id, Map<String, BestMix.Summary> summaries, Map<String, Analysis> analyses) {
        return new BestMix.Song(id, summaries.get(id), analyses.containsKey(id));
    }

    private static int countIn(List<String> ids, Map<String, BestMix.Summary> summaries) {
        int n = 0;
        for (String id : ids) if (summaries.containsKey(id)) n++;
        return n;
    }

    /**
     * Rule 3: each song's summary from its saved analysis (then it can be planned too), else from
     * Apple's (BestMix.apple), else none. Analyses are not waited for: only saved ones count.
     */
    private static Map<String, BestMix.Summary> summaries(Context c, String current, List<String> ids, Map<String, Analysis> analyses)
            throws Exception {
        Map<String, BestMix.Summary> out = new HashMap<>();
        List<String> needApple = new ArrayList<>();
        LinkedHashSet<String> all = new LinkedHashSet<>();
        all.add(current);
        all.addAll(ids);
        for (String id : all) {
            if (id == null || id.isEmpty()) continue;
            Analysis a = Analyzer.get(c, id);
            if (a != null && !a.stub && a.durationSec > 0) {
                analyses.put(id, a);
                out.put(id, BestMix.fromOurs(a));
            } else needApple.add(id);
        }
        if (BestMix.apple == null) BestMix.apple = AppleAnalysis.BEST_MIX;
        BestMix.AppleSource apple = BestMix.apple;
        if (apple == null || needApple.isEmpty()) return out;
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(APPLE_AT_ONCE, needApple.size()));
        try {
            List<Future<BestMix.Apple>> found = new ArrayList<>();
            for (String id : needApple) found.add(pool.submit(() -> apple.find(id)));
            for (int i = 0; i < found.size(); i++) {
                try {
                    BestMix.Apple ap = found.get(i).get();
                    if (ap != null && ap.attributes != null && ap.durationSec > 0) out.put(needApple.get(i), BestMix.fromApple(ap.attributes, ap.durationSec));
                } catch (Exception e) {
                    // that song gets no summary
                }
            }
        } finally {
            pool.shutdownNow();
        }
        return out;
    }
}
