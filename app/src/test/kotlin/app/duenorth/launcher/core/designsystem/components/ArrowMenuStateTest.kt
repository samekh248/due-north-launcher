package app.duenorth.launcher.core.designsystem.components

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

/** Quick access's bubbles must all start tucked inside the arrow, every time it opens. */
class ArrowMenuStateTest {

    /** Stands in for the screen: hands out a new frame, 16 ms later, whenever an animation asks. */
    private class FakeFrames : MonotonicFrameClock {
        private var now = 0L
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            yield() // let the other animations have their turn
            now += 16_000_000L
            return onFrame(now)
        }
    }

    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    private val menu = ArrowMenu(
        items = List(COUNT) { i -> ArrowMenuItem("app$i", "app $i") {} },
        onOpen = { _, _ -> },
    )
    private val secondBubble = Offset(200f, 0f)

    /** Every animation the menu starts runs under this job, so a test can wait for them. */
    private val animations = Job()

    private suspend fun waitForAnimations() = animations.children.forEach { it.join() }

    /** A menu with three bubbles in a row, already open and resting (finger lifted). */
    private suspend fun CoroutineScope.openMenu(): ArrowMenuState {
        val state = ArrowMenuState(CoroutineScope(coroutineContext + FakeFrames() + animations))
        state.arrowCenter = Offset.Zero
        state.centers = List(COUNT) { i -> Offset(100f * (i + 1), 0f) }
        state.bubblePx = 40f
        state.reachPx = 30f
        state.open(COUNT, fullMotion = true, NoHaptics, hasOptions = List(COUNT) { true })
        waitForAnimations()
        state.release(menu, NoHaptics)
        assertEquals(List(COUNT) { 1f }, state.bubbleSizes())
        return state
    }

    private fun ArrowMenuState.bubbleSizes() = List(COUNT) { grow(it) }

    @Test
    fun `the bubble that opened an app is tucked away for next time`(): Unit = runBlocking {
        val state = openMenu()

        state.tapAt(secondBubble, menu)
        assertEquals(1, state.launching)
        waitForAnimations()

        assertEquals(ArrowMenuState.Phase.Closed, state.phase)
        assertEquals(List(COUNT) { 0f }, state.bubbleSizes())
    }

    @Test
    fun `pressing again while an app is still opening tucks every bubble away`(): Unit = runBlocking {
        val state = openMenu()

        state.tapAt(secondBubble, menu)
        repeat(5) { yield() } // a few frames into the swell
        state.press(ringMillis = 400)
        waitForAnimations()

        assertEquals(null, state.launching)
        assertEquals(List(COUNT) { 0f }, state.bubbleSizes())
        assertEquals(0f, state.frost.value)
    }

    private companion object {
        const val COUNT = 3
    }
}
