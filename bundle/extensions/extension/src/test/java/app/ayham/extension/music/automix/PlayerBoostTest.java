package app.ayham.extension.music.automix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Test;

/**
 * Our player's boost is the decks' boost (the Judas jump, 2026-11-28): the same gain, the same
 * ceiling, the same rule for when there is one, and never Android's LoudnessEnhancer, a compressor
 * that played a loud master 2 to 4 dB under its level, so a mix's decks stepped it up.
 */
public class PlayerBoostTest {
    @Test
    public void aBoostTooSmallToHearGetsNoEffectOnEitherSide() {
        // Judas: +0.01 dB set the enhancer on, and with it the drop
        assertFalse(PlayerBoost.wanted(0.01));
        assertFalse(PlayerBoost.wanted(0));
        assertFalse(PlayerBoost.wanted(-3));
        assertFalse(PlayerBoost.wanted(Double.NaN));
        assertTrue(PlayerBoost.wanted(0.05));
        assertTrue(PlayerBoost.wanted(6));
        // no effect asked for: nothing is touched on the session (no Android call made)
        assertNull(PlayerBoost.attach("x", 1, 0.01));
    }

    @Test
    public void thePlayersLimiterIsTheDecks() {
        assertEquals(AddonPcm.DECK_CEILING_DBFS, PlayerBoost.CEILING_DBFS, 1e-6);
        assertEquals(app.ayham.extension.music.addons.AtmosWav.RELEASE_SEC * 1000, PlayerBoost.RELEASE_MS, 1e-3);
    }

    private static String source(String name) throws Exception {
        Path p = Paths.get("src/main/java/app/ayham/extension/music/automix", name);
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    @Test
    public void bothSidesUseTheSameRuleAndNoEnhancer() throws Exception {
        String direct = source("AddonDirect.java"), pcm = source("AddonPcm.java");
        assertTrue("our player boosts through PlayerBoost", direct.contains("PlayerBoost.attach("));
        assertTrue("the decks bake a boost by the same rule", pcm.contains("PlayerBoost.wanted(db)"));
        assertFalse("LoudnessEnhancer is a compressor, not a gain", direct.contains("new android.media.audiofx.LoudnessEnhancer"));
    }
}
