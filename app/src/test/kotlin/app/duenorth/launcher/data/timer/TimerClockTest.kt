package app.duenorth.launcher.data.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerClockTest {
    private val emom = TimerSetup(format = TimerFormat.Emom, everySec = 60, emomRounds = 12)
    private fun run(setup: TimerSetup = emom, leadIn: Long = 10_000) = TimerRun(setup, leadInMs = leadIn, startedAt = 1_000)

    @Test
    fun `the lead-in counts down first`() {
        val s = TimerClock.at(run(), now = 1_000 + 2_500)
        assertEquals(ClockPhase.LeadIn, s.phase)
        assertEquals(8, s.shownSec) // 7.5 s left reads as 8, like a countdown should
        assertEquals(-1, s.stepIndex)
    }

    @Test
    fun `emom round 5 with 38 seconds left`() {
        // 10 s lead-in, then 4 full rounds and 22 s into the 5th.
        val s = TimerClock.at(run(), now = 1_000 + 10_000 + 4 * 60_000 + 22_000)
        assertEquals(ClockPhase.Work, s.phase)
        assertEquals(5, s.round)
        assertEquals(38, s.shownSec)
        assertEquals(4, s.stepIndex)
    }

    @Test
    fun `it ends on its own`() {
        val s = TimerClock.at(run(), now = 1_000 + 10_000 + 12 * 60_000 + 5)
        assertEquals(ClockPhase.Done, s.phase)
        assertEquals(12 * 60_000L, s.workoutMs)
        assertEquals(12, TimerClock.roundsDone(run(), s))
    }

    @Test
    fun `pauses don't count`() {
        val start = run(leadIn = 0)
        val paused = start.pause(now = 1_000 + 30_000)
        // Ten minutes later it still says 0:30 left in round 1.
        assertEquals(30, TimerClock.at(paused, now = 1_000 + 630_000).shownSec)
        val resumed = paused.resume(now = 1_000 + 630_000)
        assertEquals(20, TimerClock.at(resumed, now = 1_000 + 640_000).shownSec)
        assertFalse(resumed.paused)
    }

    @Test
    fun `tabata switches between work and rest`() {
        val tabata = run(TimerSetup(format = TimerFormat.Tabata), leadIn = 0)
        assertEquals(ClockPhase.Work, TimerClock.at(tabata, now = 1_000 + 5_000).phase)
        val rest = TimerClock.at(tabata, now = 1_000 + 25_000)
        assertEquals(ClockPhase.Rest, rest.phase)
        assertEquals(1, rest.round)
        assertEquals(5, rest.shownSec)
        assertEquals(2, TimerClock.at(tabata, now = 1_000 + 31_000).round)
    }

    @Test
    fun `for time counts up and stops at the cap`() {
        val forTime = run(TimerSetup(format = TimerFormat.ForTime, capSec = 600), leadIn = 0)
        val s = TimerClock.at(forTime, now = 1_000 + 252_000)
        assertTrue(s.countsUp)
        assertEquals(252, s.shownSec)
        assertEquals(ClockPhase.Done, TimerClock.at(forTime, now = 1_000 + 601_000).phase)
    }

    @Test
    fun `for time without a cap runs until you finish`() {
        val open = run(TimerSetup(format = TimerFormat.ForTime, capSec = 0), leadIn = 0)
        assertEquals(ClockPhase.Work, TimerClock.at(open, now = 1_000 + 5 * 3_600_000L).phase)
        val finished = open.finish(now = 1_000 + 300_000)
        val s = TimerClock.at(finished, now = 1_000 + 900_000)
        assertEquals(ClockPhase.Done, s.phase)
        assertEquals(300_000L, s.workoutMs)
    }

    @Test
    fun `amrap counts the rounds you tap, and undo takes one back`() {
        var amrap = run(TimerSetup(format = TimerFormat.Amrap, amrapSec = 1200), leadIn = 0)
        amrap = amrap.addRound(now = 1_000 + 121_000).addRound(now = 1_000 + 250_000).addRound(now = 1_000 + 360_000)
        assertEquals(listOf(121_000L, 250_000L, 360_000L), amrap.splits)
        assertEquals(129_000L, TimerClock.slowestSplitMs(amrap))
        assertEquals(2, amrap.undoRound().splits.size)
    }

    @Test
    fun `taps during the lead-in don't count as rounds`() {
        val amrap = run(TimerSetup(format = TimerFormat.Amrap))
        assertEquals(amrap, amrap.addRound(now = 1_000 + 3_000))
    }

    @Test
    fun `skipping the lead-in starts the workout now`() {
        val skipped = run().skipLeadIn(now = 1_000 + 4_000)
        val s = TimerClock.at(skipped, now = 1_000 + 4_000)
        assertEquals(ClockPhase.Work, s.phase)
        assertEquals(60, s.shownSec)
    }

    @Test
    fun `ending early counts only the rounds you finished`() {
        val ended = run(leadIn = 0).finish(now = 1_000 + 150_000) // 2.5 rounds in
        val s = TimerClock.at(ended, now = 1_000 + 999_000)
        assertEquals(ClockPhase.Done, s.phase)
        assertEquals(2, TimerClock.roundsDone(ended, s))
    }
}
