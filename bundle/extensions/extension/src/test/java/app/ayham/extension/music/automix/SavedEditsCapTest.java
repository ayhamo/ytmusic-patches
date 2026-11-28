package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;

import org.junit.Test;

/** editor.md §1: the saved pair edits keep 500 unlocked and 500 locked (300 each until 2026-11-28). */
public class SavedEditsCapTest {
    private static MixOverride edit(boolean lock) {
        MixOverride o = new MixOverride();
        o.bars = 8;
        o.lock = lock;
        return o;
    }

    /** What Automix.setOverride does with the saved edits, without the app's storage. */
    private static String save(LinkedHashMap<String, MixOverride> saved, String key, MixOverride ov) {
        String refused = MixOverride.lockRefused(saved, key, ov);
        if (refused == null) MixOverride.keep(saved, key, ov);
        return refused;
    }

    @Test
    public void fiveHundredLockedAreKeptAndTheFiveHundredAndFirstIsRefused() {
        LinkedHashMap<String, MixOverride> saved = new LinkedHashMap<>();
        for (int i = 0; i < 500; i++) assertNull(save(saved, "a" + i + ">b" + i, edit(true)));
        assertEquals(500, saved.size());
        assertEquals("500 pairs are locked already: unlock one first", save(saved, "a500>b500", edit(true)));
        assertFalse(saved.containsKey("a500>b500"));
        assertEquals(500, saved.size());
        // a pair already locked saves again; an unlocked edit still comes in; unlocking one makes room
        assertNull(save(saved, "a7>b7", edit(true)));
        assertNull(save(saved, "a500>b500", edit(false)));
        assertNull(save(saved, "a0>b0", edit(false)));
        assertNull(save(saved, "a501>b501", edit(true)));
        assertEquals(502, saved.size());
    }

    @Test
    public void fiveHundredUnlockedAreKeptOldestFirstOut() {
        LinkedHashMap<String, MixOverride> saved = new LinkedHashMap<>();
        assertNull(save(saved, "locked>one", edit(true)));
        for (int i = 0; i < 500; i++) assertNull(save(saved, "a" + i + ">b" + i, edit(false)));
        assertEquals(501, saved.size());
        assertTrue(saved.containsKey("a0>b0"));
        // the 501st unlocked: the oldest unlocked goes, the lock stays
        assertNull(save(saved, "a500>b500", edit(false)));
        assertEquals(501, saved.size());
        assertFalse(saved.containsKey("a0>b0"));
        assertTrue(saved.containsKey("a1>b1"));
        assertTrue(saved.containsKey("locked>one"));
        assertTrue(saved.containsKey("a500>b500"));
    }
}
