package app.duenorth.launcher.data.status

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarRepositoryTest {

    private val minute = 60_000L
    private val now = 1_000_000_000L
    private val farMidnight = now + 12 * 60 * minute

    private fun event(beginIn: Long, endIn: Long, allDay: Boolean = false) =
        CalendarEvent("event", now + beginIn, now + endIn, allDay)

    @Test
    fun `waits until the next event starts`() {
        val wait = CalendarRepository.nextRefreshMs(listOf(event(2 * minute, 30 * minute)), now, farMidnight)
        assertEquals(2 * minute + CalendarRepository.BOUNDARY_SLACK_MS, wait)
    }

    @Test
    fun `waits until an event that is on now ends`() {
        val wait = CalendarRepository.nextRefreshMs(listOf(event(-10 * minute, 3 * minute)), now, farMidnight)
        assertEquals(3 * minute + CalendarRepository.BOUNDARY_SLACK_MS, wait)
    }

    @Test
    fun `never waits longer than the regular refresh`() {
        val wait = CalendarRepository.nextRefreshMs(listOf(event(60 * minute, 90 * minute)), now, farMidnight)
        assertEquals(CalendarRepository.REFRESH_MS, wait)
    }

    @Test
    fun `all day events and finished events don't count`() {
        val events = listOf(event(-60 * minute, -30 * minute), event(1 * minute, 2 * minute, allDay = true))
        assertEquals(CalendarRepository.REFRESH_MS, CalendarRepository.nextRefreshMs(events, now, farMidnight))
    }

    @Test
    fun `wakes at midnight when the day moves on`() {
        val wait = CalendarRepository.nextRefreshMs(emptyList(), now, midnightMillis = now + minute)
        assertEquals(minute + CalendarRepository.BOUNDARY_SLACK_MS, wait)
    }

    @Test
    fun `an unreadable calendar still refreshes on the regular beat`() {
        assertEquals(CalendarRepository.REFRESH_MS, CalendarRepository.nextRefreshMs(null, now, farMidnight))
    }
}
