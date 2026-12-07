package app.duenorth.launcher.feature.home

import app.duenorth.launcher.data.status.CalendarEvent
import app.duenorth.launcher.data.status.CameraState
import app.duenorth.launcher.data.status.NotificationDigest
import app.duenorth.launcher.data.status.NowPlaying
import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStatusTextTest {

    private val noon = LocalDateTime.of(2026, 12, 5, 12, 0) // a saturday

    @Test
    fun music() {
        val track = NowPlaying("Northern Lights", "x", null, isPlaying = false, packageName = "p")
        assertEquals("northern lights · paused", HomeStatusText.music(track, "youtube music"))
        assertEquals("aurora · northern lights", HomeStatusText.music(track.copy(artist = "Aurora", isPlaying = true), null))
        assertEquals("northern lights", HomeStatusText.music(track.copy(artist = null, isPlaying = true), null))
        assertEquals("youtube music", HomeStatusText.music(null, "youtube music"))
        assertNull(HomeStatusText.music(null, "music"))
    }

    @Test
    fun phone() {
        assertNull(HomeStatusText.phone(0))
        assertEquals("1 missed call", HomeStatusText.phone(1))
        assertEquals("4 missed calls", HomeStatusText.phone(4))
    }

    @Test
    fun messages() {
        assertEquals("2 new from sam", HomeStatusText.messages(NotificationDigest.MessageSummary(2, listOf("Sam"))))
        assertEquals("5 new from 3 people", HomeStatusText.messages(NotificationDigest.MessageSummary(5, listOf("a", "b", "c"))))
        assertNull(HomeStatusText.messages(null))
    }

    @Test
    fun camera() {
        assertEquals("ready", HomeStatusText.camera(CameraState(cameraCount = 3)))
        assertEquals("in use", HomeStatusText.camera(CameraState(cameraCount = 3, unavailable = 1)))
        assertEquals("torch on", HomeStatusText.camera(CameraState(cameraCount = 3, torchOn = true)))
        assertNull(HomeStatusText.camera(CameraState()))
    }

    @Test
    fun `agenda shows the next event and how many more`() {
        val events = listOf(
            CalendarEvent("Done", 0, 10, false),
            CalendarEvent("Dentist", 100, 200, false),
            CalendarEvent("Gym", 300, 400, false),
            CalendarEvent("Dinner", 500, 600, false),
        )
        assertEquals("2:30 dentist · 2 more today", HomeStatusText.agenda(events, 50) { "2:30" })
        assertEquals("now · dentist · 2 more today", HomeStatusText.agenda(events, 150) { "2:30" })
        assertNull(HomeStatusText.agenda(events, 1_000) { "" })
    }

    @Test
    fun `all-day events show when nothing timed is left`() {
        val events = listOf(CalendarEvent("Holiday", 0, 1, allDay = true))
        assertEquals("all day · holiday", HomeStatusText.agenda(events, 50) { "" })
    }

    @Test
    fun `alarm phrases`() {
        assertEquals("alarm 7:00 pm", HomeStatusText.alarmPhrase(noon, noon.withHour(19), "7:00 pm", Locale.US))
        assertEquals("alarm 7:00 am tomorrow", HomeStatusText.alarmPhrase(noon, noon.plusDays(1).withHour(7), "7:00 am", Locale.US))
        assertEquals("alarm mon 7:00 am", HomeStatusText.alarmPhrase(noon, noon.plusDays(2).withHour(7), "7:00 am", Locale.US))
        assertNull(HomeStatusText.alarmPhrase(noon, noon.plusDays(9), "7:00 am", Locale.US))
    }

    @Test
    fun `calendar prefers a proton reminder, then events, then date and alarm`() {
        fun calendar(reminder: NotificationDigest.CalendarReminder?, events: List<CalendarEvent>?) = HomeStatusText.calendar(
            reminder, events, nowMillis = 50, now = noon, dateText = "sat, dec 5", nextAlarm = noon.plusDays(1).withHour(7),
            formatEventTime = { "2:30" }, formatAlarmTime = { "7:00 am" },
        )
        assertEquals("dentist · in 15 min", calendar(NotificationDigest.CalendarReminder("Dentist", "In 15 min"), null))
        assertEquals("2:30 gym", calendar(null, listOf(CalendarEvent("Gym", 100, 200, false))))
        assertEquals("sat, dec 5 · alarm 7:00 am tomorrow", calendar(null, emptyList()))
    }

    @Test
    fun `default app names that repeat the row are hidden`() {
        assertNull(HomeStatusText.defaultApp("Maps", "maps"))
        assertEquals("chrome", HomeStatusText.defaultApp("chrome", "browser"))
    }

    @Test
    fun `pinned app phrases`() {
        fun s(count: Int, title: String?, text: String?) = NotificationDigest.AppSummary(count, title, text)
        assertNull(HomeStatusText.pinnedApp(null))
        assertNull(HomeStatusText.pinnedApp(s(0, null, null)))
        assertEquals("1 new · ana: see you at 6", HomeStatusText.pinnedApp(s(1, "Ana", "See you\nat 6")))
        assertEquals("3 new · your order has shipped", HomeStatusText.pinnedApp(s(3, null, "Your order has shipped")))
        assertEquals("2 new", HomeStatusText.pinnedApp(s(2, null, null)))
    }
}
