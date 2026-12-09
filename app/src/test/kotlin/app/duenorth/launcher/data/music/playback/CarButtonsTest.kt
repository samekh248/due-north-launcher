package app.duenorth.launcher.data.music.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

/** The car's repeat button steps through modes in the same order as the phone's. */
class CarButtonsTest {
    @Test
    fun `repeat goes off, all, one, then back to off`() {
        assertEquals(Player.REPEAT_MODE_ALL, CarButtons.nextRepeat(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, CarButtons.nextRepeat(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, CarButtons.nextRepeat(Player.REPEAT_MODE_ONE))
    }
}
