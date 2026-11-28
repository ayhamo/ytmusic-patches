package app.ayham.extension.music.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LandscapeLayoutTest {

    private static final float EMU_DENSITY = 2.8125f;

    private static LandscapeLayout.Spec emulator(int insetL) {
        return LandscapeLayout.of(2340, 1080, EMU_DENSITY, insetL, 0, 0, 0,
                152, 60, 67, 158, 60, 135, 0);
    }

    private static LandscapeLayout.Spec tablet(int creditsH, int lyricH, int scrubberH,
                                               int transportH, int volumeH, int chipsH) {
        return LandscapeLayout.of(2560, 1600, 2.0f, 0, 0, 0, 0,
                creditsH, lyricH, scrubberH, transportH, volumeH, chipsH, 120);
    }

    @Test
    public void availableOnlyForWideEnoughLandscape() {
        // 832 x 384 dp
        assertTrue(LandscapeLayout.available(2340, 1080, EMU_DENSITY));
        assertFalse(LandscapeLayout.available(1080, 2340, EMU_DENSITY));
        assertFalse(LandscapeLayout.available(1080, 1080, EMU_DENSITY));
        // Wider than tall but only 400 dp wide.
        assertFalse(LandscapeLayout.available(1125, 600, EMU_DENSITY));
        // Exactly 560 dp counts.
        assertTrue(LandscapeLayout.available(1120, 600, 2.0f));
        assertFalse(LandscapeLayout.available(1118, 600, 2.0f));
    }

    @Test
    public void emulatorIsCompactAndFits() {
        LandscapeLayout.Spec s = emulator(0);
        assertTrue(s.compact);
        assertEquals(Math.round(20 * EMU_DENSITY), s.gutter);
        assertEquals(Math.round(10 * EMU_DENSITY), s.artCorner);

        // Two equal columns covering the window (832 dp is under 1100 dp).
        assertEquals(0, s.leftL);
        assertEquals(s.leftR, s.rightL);
        assertEquals(2340, s.rightR);
        assertEquals(s.leftR - s.leftL, s.rightR - s.rightL);

        // The art: a square inside the left column's content and the row's height.
        int rowT = Math.round(24 * EMU_DENSITY);
        int rowB = 1080 - Math.round(8 * EMU_DENSITY);
        assertTrue(s.artSize > 0);
        assertTrue(s.artL >= s.leftL + s.gutter);
        assertTrue(s.artL + s.artSize <= s.leftR - s.gutter);
        assertTrue(s.artT >= rowT);
        assertTrue(s.artT + s.artSize <= rowB);
        // Height runs out first here, so the art fills the row's height.
        assertEquals(rowB - rowT, s.artSize);
        // Centred horizontally in the column content.
        int leftGap = s.artL - (s.leftL + s.gutter);
        int rightGap = (s.leftR - s.gutter) - (s.artL + s.artSize);
        assertTrue(Math.abs(leftGap - rightGap) <= 1);
        // No actions row: it sits at the row's bottom.
        assertEquals(rowB, s.actionsTop);

        // Main pane narrower than 560 dp here, so it fills the column content.
        assertEquals(s.rightL + s.gutter, s.mainL);
        assertEquals(s.rightR - s.gutter, s.mainR);

        // The stack in order with the compact gaps (2 / 0 / 0 / 0 dp).
        int g = Math.round(2 * EMU_DENSITY);
        assertEquals(s.creditsY + 152 + g, s.lyricY);
        assertEquals(s.lyricY + 60, s.scrubberY);
        assertEquals(s.scrubberY + 67, s.transportY);
        assertEquals(s.transportY + 158, s.volumeY);
        assertEquals(s.volumeY + 60, s.chipsY);
        assertEquals(s.chipsY + 135, s.paneBottom);
        assertTrue(s.creditsY >= 0);
        assertTrue(s.paneBottom <= 1080);
        assertTrue(s.creditsY >= rowT);
        assertTrue(s.paneBottom <= rowB);

        // Centred vertically in the row.
        int above = s.creditsY - rowT;
        int below = rowB - s.paneBottom;
        assertTrue(Math.abs(above - below) <= 1);
    }

    @Test
    public void tabletIsHeldTo1100dpAndCentred() {
        LandscapeLayout.Spec s = tablet(150, 60, 60, 160, 60, 130);
        assertFalse(s.compact);
        assertEquals(60, s.gutter);
        // 1100 dp = 2200 px, centred in 2560 px.
        assertEquals(2200, s.rightR - s.leftL);
        assertEquals(s.leftL, 2560 - s.rightR);
        assertEquals(180, s.leftL);
        assertEquals(1280, s.leftR);
        assertEquals(s.leftR - s.leftL, s.rightR - s.rightL);

        // Right column content is 980 px, under 560 dp = 1120 px.
        assertEquals(1340, s.mainL);
        assertEquals(2320, s.mainR);

        // The non-compact gaps: 10, 8, 12 dp and 12 dp before the chips.
        assertEquals(s.creditsY + 150 + 20, s.lyricY);
        assertEquals(s.lyricY + 60, s.scrubberY);
        assertEquals(s.scrubberY + 60 + 16, s.transportY);
        assertEquals(s.transportY + 160 + 24, s.volumeY);
        assertEquals(s.volumeY + 60 + 24, s.chipsY);
        assertEquals(s.chipsY + 130, s.paneBottom);

        // The art fits and leaves the 24 dp gap and the actions row below it.
        int rowB = 1600 - 40;
        assertEquals(rowB - 120, s.actionsTop);
        assertTrue(s.artT + s.artSize <= s.actionsTop - 48);
        assertTrue(s.artSize <= 980);
    }

    @Test
    public void mainPaneNeverWiderThanItsColumnContent() {
        // The row is capped at 1100 dp, so a column's content is at most 490 dp
        // and PLAYER_MAX_WIDTH (560 dp) never bites in landscape: the pane fills
        // the content on a very wide window too.
        LandscapeLayout.Spec s = LandscapeLayout.of(4000, 1400, 1.0f, 0, 0, 0, 0,
                100, 40, 40, 100, 40, 80, 60);
        assertEquals(1100, s.rightR - s.leftL);
        assertEquals(1450, s.leftL);
        assertEquals(s.rightL + 30, s.mainL);
        assertEquals(s.rightR - 30, s.mainR);
        assertTrue(s.mainR - s.mainL <= 560);
    }

    @Test
    public void aStackTallerThanTheRowStartsAtItsTop() {
        // the emulator on its side with YT's own heights: 675 px of stack in a 619 px row
        LandscapeLayout.Spec s = LandscapeLayout.of(2340, 1080, 2.8125f, 0, 135, 0, 236,
                152, 90, 337, 0, 90, 0, 135);
        assertEquals(135 + 68, s.creditsY);
    }

    @Test
    public void hiddenElementTakesNoGap() {
        LandscapeLayout.Spec s = tablet(150, 0, 60, 160, 0, 130);
        // No lyric: the credits gap moves in front of the scrubber, once.
        assertEquals(s.creditsY + 150 + 20, s.scrubberY);
        assertEquals(s.creditsY + 150, s.lyricY);
        // No volume: one 12 dp gap before the chips, not two.
        assertEquals(s.transportY + 160 + 24, s.chipsY);
        assertEquals(s.chipsY + 130, s.paneBottom);

        // No credits: nothing above, so no gap before the lyric.
        LandscapeLayout.Spec n = tablet(0, 60, 60, 160, 60, 0);
        assertEquals(n.creditsY, n.lyricY);
        // No chips: the pane ends at the volume bar.
        assertEquals(n.volumeY + 60, n.paneBottom);
    }

    @Test
    public void noActionsMeansNoGapUnderArt() {
        LandscapeLayout.Spec with = tablet(150, 60, 60, 160, 60, 130);
        LandscapeLayout.Spec without = LandscapeLayout.of(2560, 1600, 2.0f, 0, 0, 0, 0,
                150, 60, 60, 160, 60, 130, 0);
        assertTrue(without.artSize >= with.artSize);
        assertEquals(1600 - 40, without.actionsTop);
    }

    @Test
    public void insetsPushContentIn() {
        LandscapeLayout.Spec plain = emulator(0);
        LandscapeLayout.Spec cut = emulator(100);
        assertEquals(100, cut.leftL);
        assertEquals(2340, cut.rightR);
        assertEquals(cut.leftR - cut.leftL, cut.rightR - cut.rightL);
        assertTrue(cut.artL >= 100 + cut.gutter);
        assertTrue(cut.mainL > plain.mainL);

        // Top and bottom insets move the rows down and up.
        LandscapeLayout.Spec tb = LandscapeLayout.of(2340, 1080, EMU_DENSITY, 0, 50, 0, 40,
                152, 60, 67, 158, 60, 135, 0);
        // The art is height-bound here, so it starts right under the handle strip.
        assertEquals(50 + Math.round(24 * EMU_DENSITY), tb.artT);
        assertTrue(tb.paneBottom <= 1080 - 40);
        assertTrue(tb.creditsY >= 50);
    }
}
