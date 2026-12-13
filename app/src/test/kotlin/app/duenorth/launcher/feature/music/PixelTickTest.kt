package app.duenorth.launcher.feature.music

import org.junit.Assert.assertEquals
import org.junit.Test

class PixelTickTest {
    @Test fun fourMinuteSongOnThousandPixelsTicksEveryPixel() =
        assertEquals(240L, pixelTickMs(durationMs = 240_000, widthPx = 1_000))

    @Test fun veryShortSongNeverTicksFasterThanAFrame() =
        assertEquals(16L, pixelTickMs(durationMs = 5_000, widthPx = 1_000))

    @Test fun veryLongSongStillTicksTwiceASecond() =
        assertEquals(POSITION_TICK_MS, pixelTickMs(durationMs = 3_600_000, widthPx = 1_000))

    @Test fun beforeTheBarIsMeasuredFallsBackToTheDefault() =
        assertEquals(POSITION_TICK_MS, pixelTickMs(durationMs = 240_000, widthPx = 0))
}
