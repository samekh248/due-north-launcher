package app.duenorth.launcher.data.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerPlanTest {

    @Test
    fun `emom is one work step per round`() {
        val steps = TimerSetup(format = TimerFormat.Emom, everySec = 60, emomRounds = 12).steps()
        assertEquals(12, steps.size)
        assertEquals(List(12) { 60_000L }, steps.map { it.lengthMs })
        assertEquals((1..12).toList(), steps.map { it.round })
        assertEquals("emom · 12 × 1:00", TimerSetup(format = TimerFormat.Emom).summary())
    }

    @Test
    fun `every 2 minutes is called e2mom`() {
        val setup = TimerSetup(format = TimerFormat.Emom, everySec = 120, emomRounds = 5)
        assertEquals("e2mom", setup.emomName())
        assertEquals("e2mom · 5 × 2:00", setup.summary())
        assertEquals(600, setup.totalSec())
        assertEquals("emom", setup.copy(everySec = 90).emomName())
    }

    @Test
    fun `tabata is 20 on 10 off, with no rest after the last round`() {
        val steps = TimerSetup(format = TimerFormat.Tabata, tabataRounds = 8).steps()
        assertEquals(15, steps.size)
        assertEquals(StepKind.Work, steps.first().kind)
        assertEquals(StepKind.Work, steps.last().kind)
        assertEquals(230, TimerSetup(format = TimerFormat.Tabata).totalSec()) // 8×20 + 7×10
    }

    @Test
    fun `intervals with no rest are just work steps`() {
        val steps = TimerSetup(format = TimerFormat.Intervals, workSec = 30, restSec = 0, intervalRounds = 4).steps()
        assertEquals(List(4) { StepKind.Work }, steps.map { it.kind })
    }

    @Test
    fun `for time with no cap is open-ended`() {
        val setup = TimerSetup(format = TimerFormat.ForTime, capSec = 0)
        assertNull(setup.steps().single().lengthMs)
        assertNull(setup.totalSec())
        assertEquals("for time · no cap", setup.summary())
        assertEquals("for time · cap 15:00", setup.copy(capSec = 900).summary())
    }

    @Test
    fun `clock reads like a clock`() {
        assertEquals("0:05", clock(5))
        assertEquals("1:15", clock(75))
        assertEquals("20:00", clock(1200))
        assertEquals("1:00:00", clock(3600))
    }

    @Test
    fun `steppers take bigger steps for longer times`() {
        assertEquals(15, timeStep(10, up = true))
        assertEquals(75, timeStep(60, up = true))
        assertEquals(55, timeStep(60, up = false))
        assertEquals(330, timeStep(300, up = true))
        assertEquals(1260, timeStep(1200, up = true))
        assertEquals(1170, timeStep(1200, up = false))
    }

    @Test
    fun `numbers out of range are pulled back in`() {
        val wild = TimerSetup(emomRounds = 0, everySec = -5, amrapSec = 10_000_000, restSec = -1).sanitized()
        assertEquals(1, wild.emomRounds)
        assertEquals(TimerSetup.MIN_SEC, wild.everySec)
        assertEquals(TimerSetup.MAX_SEC, wild.amrapSec)
        assertEquals(0, wild.restSec)
    }
}
