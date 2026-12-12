package app.duenorth.launcher.data.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFieldsTest {

    @Test
    fun `each format asks for its own numbers, the main one first`() {
        assertEquals(listOf(SetupField.Every, SetupField.EmomRounds), TimerFormat.Emom.fields())
        assertEquals(listOf(SetupField.Work, SetupField.Rest, SetupField.IntervalRounds), TimerFormat.Intervals.fields())
        assertEquals(listOf(SetupField.Cap), TimerFormat.ForTime.fields())
    }

    @Test
    fun `a notch moves times by the usual steps and rounds by one`() {
        val setup = TimerSetup(format = TimerFormat.Emom, everySec = 60, emomRounds = 12)
        assertEquals(75, SetupField.Every.step(setup, up = true).everySec)
        assertEquals(55, SetupField.Every.step(setup, up = false).everySec)
        assertEquals(13, SetupField.EmomRounds.step(setup, up = true).emomRounds)
    }

    @Test
    fun `rounds never go below one or above the max`() {
        val one = TimerSetup(emomRounds = 1)
        assertEquals(1, SetupField.EmomRounds.step(one, up = false).emomRounds)
        val max = TimerSetup(emomRounds = TimerSetup.MAX_ROUNDS)
        assertEquals(TimerSetup.MAX_ROUNDS, SetupField.EmomRounds.step(max, up = true).emomRounds)
    }

    @Test
    fun `cap and rest step down to none and back up`() {
        val none = SetupField.Cap.step(TimerSetup(capSec = 60), up = false)
        assertEquals(0, none.capSec)
        assertEquals("none", SetupField.Cap.display(none))
        assertEquals(60, SetupField.Cap.step(none, up = true).capSec)
        assertEquals(0, SetupField.Rest.step(TimerSetup(restSec = 5), up = false).restSec)
        assertEquals(5, SetupField.Rest.step(TimerSetup(restSec = 0), up = true).restSec)
    }

    @Test
    fun `presets read as they show`() {
        assertEquals("none", SetupField.Cap.presetLabel(0))
        assertEquals("1:30", SetupField.Every.presetLabel(90))
        assertEquals("12", SetupField.EmomRounds.presetLabel(12))
        assertEquals(15 * 60, SetupField.Cap.set(TimerSetup(), 15 * 60).capSec)
    }

    @Test
    fun `saving keeps the newest first, once, and removing drops it`() {
        val amrap = TimerSetup(format = TimerFormat.Amrap, amrapSec = 20 * 60)
        val emom = TimerSetup(format = TimerFormat.Emom)
        val saved = emptyList<TimerSetup>().withSaved(amrap).withSaved(emom).withSaved(amrap)
        assertEquals(listOf(amrap, emom), saved)
        assertTrue(saved.hasSaved(amrap.copy(everySec = 120))) // same workout, other formats' numbers don't count
        assertFalse(saved.withoutSaved(amrap).hasSaved(amrap))
    }

    @Test
    fun `saved workouts are capped`() {
        val many = (1..SAVED_COUNT + 3).fold(emptyList<TimerSetup>()) { list, i ->
            list.withSaved(TimerSetup(format = TimerFormat.Amrap, amrapSec = i * 60))
        }
        assertEquals(SAVED_COUNT, many.size)
        assertEquals((SAVED_COUNT + 3) * 60, many.first().amrapSec)
    }
}
