package app.ayham.extension.music.features;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AnimatedCoverZoomTest {
    @Test
    public void theZoomHoldsOnceTheBarsAreCroppedOff() {
        float z = AnimatedCover.nextZoom(1f, 1.173913f);   // bars seen
        assertEquals(1.173913f, z, 1e-4);
        assertEquals(z, AnimatedCover.nextZoom(z, 1f), 1e-6); // cropped off: no zoom out
    }

    @Test
    public void aZoomedFrameIsNotMeasuredAgain() {
        // read before the new zoom is drawn, the bars are still there: no second zoom on top
        assertEquals(1.173913f, AnimatedCover.nextZoom(1.173913f, 1.173913f), 1e-6);
        assertEquals(1f, AnimatedCover.nextZoom(1f, 1f), 1e-6);
        assertEquals(1.6f, AnimatedCover.nextZoom(1f, 2f), 1e-6);
    }

    private static int[] barred(int w, int h, int top, int bottom) {
        int[] px = new int[w * h];
        for (int y = top; y < h - bottom; y++) for (int x = 0; x < w; x++) px[y * w + x] = 0xFFB0B0B0;
        return px;
    }

    @Test
    public void aWidePictureInATallClipFillsIt() {
        assertEquals(48f / 16, AnimatedCover.stripZoom(barred(27, 48, 16, 16), 27, 48), 1e-4);
        assertEquals(1f, AnimatedCover.stripZoom(barred(27, 48, 6, 6), 27, 48), 0f);     // the letterbox zoom's
        assertEquals(1f, AnimatedCover.stripZoom(barred(27, 48, 22, 8), 27, 48), 0f);    // a dark scene, not bars
        assertEquals(1f, AnimatedCover.stripZoom(new int[27 * 48], 27, 48), 0f);
    }

    @Test
    public void onlyAVideosPictureIsWide() {
        assertEquals(true, ArtBackdrop.wide(1280, 720));
        assertEquals(true, ArtBackdrop.wide(480, 360));
        assertEquals(false, ArtBackdrop.wide(544, 544));
        assertEquals(false, ArtBackdrop.wide(-1, -1));
    }
}
