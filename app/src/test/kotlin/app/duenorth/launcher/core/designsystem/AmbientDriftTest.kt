package app.duenorth.launcher.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class AmbientDriftTest {
    @Test fun pingPongGoesThereAndBack() {
        assertEquals(0f, pingPong(0, 1_000), 0.0001f)
        assertEquals(0.5f, pingPong(500, 1_000), 0.0001f)
        assertEquals(1f, pingPong(1_000, 1_000), 0.0001f)
        assertEquals(0.5f, pingPong(1_500, 1_000), 0.0001f)
        assertEquals(0f, pingPong(2_000, 1_000), 0.0001f)
    }

    @Test fun glowStepsAboutSixTimesASecond() =
        // ~115 px over 20 s, linear: a pixel every ~174 ms.
        assertEquals(173L, ambientStepMs(periodMs = 20_000, travelPx = 115f, slope = 1f))

    @Test fun fastMotionNeverStepsFasterThanAFrame() =
        assertEquals(16L, ambientStepMs(periodMs = 1_000, travelPx = 1_000f, slope = 1f))

    @Test fun nothingToMoveStepsRarely() =
        assertEquals(500L, ambientStepMs(periodMs = 20_000, travelPx = 0f, slope = 1f))
}
