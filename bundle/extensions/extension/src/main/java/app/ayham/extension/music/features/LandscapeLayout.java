package app.ayham.extension.music.features;

/**
 * BitChord's landscape player, turned into pixel rectangles for YT's views.
 *
 * Pure arithmetic, no Android calls, so it runs in plain JUnit. Every rule
 * names the BitChord line it copies. Paths are short for
 * sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/.
 */
final class LandscapeLayout {

    // NowPlayingScreen.kt:482 LANDSCAPE_PLAYER_MIN_WIDTH
    static final float MIN_WIDTH_DP = 560f;
    // LandscapePlayer.kt:83 LANDSCAPE_PLAYER_MAX_WIDTH
    static final float ROW_MAX_WIDTH_DP = 1100f;
    // LandscapePlayer.kt:91 LANDSCAPE_COMPACT_HEIGHT
    static final float COMPACT_HEIGHT_DP = 440f;
    // LandscapePlayer.kt:97 LANDSCAPE_GUTTER_COMPACT
    static final float GUTTER_COMPACT_DP = 20f;
    // NowPlayingScreen.kt:450 PLAYER_GUTTER
    static final float GUTTER_DP = 30f;
    // NowPlayingScreen.kt:457 PLAYER_MAX_WIDTH
    static final float PANE_MAX_WIDTH_DP = 560f;
    // LandscapePlayer.kt:112 LANDSCAPE_ART_CORNER
    static final float ART_CORNER_DP = 10f;
    // LandscapePlayer.kt:118 LANDSCAPE_HANDLE_STRIP
    static final float HANDLE_STRIP_DP = 24f;

    private LandscapeLayout() {
    }

    /** NowPlayingScreen.kt:690: wider than tall, and at least 560 dp wide. */
    static boolean available(int windowWidthPx, int windowHeightPx, float density) {
        if (density <= 0f) return false;
        return windowWidthPx > windowHeightPx && windowWidthPx / density >= MIN_WIDTH_DP;
    }

    /** Where everything goes, in window pixels. */
    static final class Spec {
        public boolean compact;
        public int gutter;
        /** The left column's outer edges (the gutter is inside them). */
        public int leftL, leftR;
        /** The right column's outer edges (the gutter is inside them). */
        public int rightL, rightR;
        /** The main pane after its max width, centred in the right column's content. */
        public int mainL, mainR;
        /** The sleeve: a square. */
        public int artL, artT, artSize, artCorner;
        /** Top of the row under the sleeve; the row's bottom when there is no row. */
        public int actionsTop;
        /** Top of each element of the main pane. A hidden element gets the Y it would start at. */
        public int creditsY, lyricY, scrubberY, transportY, volumeY, chipsY;
        /** Bottom of the main pane's stack. */
        public int paneBottom;
    }

    static Spec of(int windowW, int windowH, float density,
                   int insetL, int insetT, int insetR, int insetB,
                   int creditsH, int lyricH, int scrubberH, int transportH,
                   int volumeH, int chipsH, int actionsH) {
        Spec s = new Spec();

        // LandscapePlayer.kt:163 content inside the safe-drawing insets.
        int areaL = insetL;
        int areaT = insetT;
        int areaW = Math.max(0, windowW - insetL - insetR);
        int areaH = Math.max(0, windowH - insetT - insetB);

        // LandscapePlayer.kt:166-167 compact below 440 dp, and its gutter.
        s.compact = areaH < px(COMPACT_HEIGHT_DP, density);
        s.gutter = px(s.compact ? GUTTER_COMPACT_DP : GUTTER_DP, density);
        s.artCorner = px(ART_CORNER_DP, density);

        // LandscapePlayer.kt:164 and 172: the row held to 1100 dp, centred (TopCenter).
        int rowW = Math.min(areaW, px(ROW_MAX_WIDTH_DP, density));
        int rowL = areaL + center(areaW - rowW);
        int rowR = rowL + rowW;
        // LandscapePlayer.kt:174-177 top = handle strip, bottom = 8 / 20 dp.
        int rowT = areaT + px(HANDLE_STRIP_DP, density);
        int rowB = areaT + areaH - px(s.compact ? 8f : 20f, density);
        int rowH = Math.max(0, rowB - rowT);

        // LandscapePlayer.kt:180 and 215: two columns, weight 1 each.
        int half = Math.round(rowW / 2f);
        s.leftL = rowL;
        s.leftR = rowL + half;
        s.rightL = s.leftR;
        s.rightR = rowR;

        // LandscapePlayer.kt:183 the left column's padding(horizontal = gutter).
        int leftCL = s.leftL + s.gutter;
        int leftCW = Math.max(0, s.leftR - s.gutter - leftCL);
        // LandscapePlayer.kt:199-200 the 12 / 24 dp gap, then the actions row.
        // With no row there is no gap either.
        int gapUnderArt = actionsH > 0 ? px(s.compact ? 12f : 24f, density) : 0;
        int boxH = Math.max(0, rowH - gapUnderArt - Math.max(0, actionsH));
        // LandscapePlayer.kt:191-197 a square of min(width, height), centred in its box.
        s.artSize = Math.min(leftCW, boxH);
        s.artL = leftCL + center(leftCW - s.artSize);
        s.artT = rowT + center(boxH - s.artSize);
        s.actionsTop = actionsH > 0 ? rowT + boxH + gapUnderArt : rowB;

        // LandscapePlayer.kt:223 the main pane's padding(horizontal = gutter).
        int rightCL = s.rightL + s.gutter;
        int rightCW = Math.max(0, s.rightR - s.gutter - rightCL);
        // LandscapePlayer.kt:425-426 widthIn(max = PLAYER_MAX_WIDTH).fillMaxWidth(),
        // centred by the Box's contentAlignment = Center (LandscapePlayer.kt:224).
        int mainW = Math.min(rightCW, px(PANE_MAX_WIDTH_DP, density));
        s.mainL = rightCL + center(rightCW - mainW);
        s.mainR = s.mainL + mainW;

        // LandscapePlayer.kt:437-446 the stack and its gaps. The caption
        // (LandscapePlayer.kt:428-436) is left out. The chips come last, after
        // the volume's gap. A gap is only laid when its element is shown and
        // something is already above it.
        int gapCredits = px(s.compact ? 2f : 10f, density);   // LandscapePlayer.kt:438
        int gapTransport = px(s.compact ? 0f : 8f, density);  // LandscapePlayer.kt:441
        int gapVolume = px(s.compact ? 0f : 12f, density);    // LandscapePlayer.kt:444

        int[] heights = {creditsH, lyricH, scrubberH, transportH, volumeH, chipsH};
        // BitChord's credits spacer sits before the lyric strip, which is
        // optional, so with no lyric it lands before the scrubber instead.
        int[] gaps = {0, gapCredits, lyricH > 0 ? 0 : gapCredits, gapTransport, gapVolume, gapVolume};
        int[] offsets = new int[heights.length];
        int y = 0;
        boolean any = false;
        for (int i = 0; i < heights.length; i++) {
            int h = Math.max(0, heights[i]);
            if (h > 0 && any) y += gaps[i];
            offsets[i] = y;
            if (h > 0) {
                y += h;
                any = true;
            }
        }
        int total = y;
        // LandscapePlayer.kt:224 centred vertically in the column (Alignment.Center). Ours: a stack
        // taller than the row (YT's views are taller than BitChord's on a phone on its side) starts
        // at the row's top rather than going up under the page's top bar.
        int top = rowT + Math.max(0, center(rowH - total));
        s.creditsY = top + offsets[0];
        s.lyricY = top + offsets[1];
        s.scrubberY = top + offsets[2];
        s.transportY = top + offsets[3];
        s.volumeY = top + offsets[4];
        s.chipsY = top + offsets[5];
        s.paneBottom = top + total;
        return s;
    }

    /** dp to px, rounded as Compose's roundToPx does. */
    private static int px(float dp, float density) {
        return Math.round(dp * density);
    }

    /** Compose's Alignment.Center offset for the given spare space. */
    private static int center(int space) {
        return Math.round(space / 2f);
    }
}
