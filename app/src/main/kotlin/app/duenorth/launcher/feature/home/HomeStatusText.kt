package app.duenorth.launcher.feature.home

import app.duenorth.launcher.data.status.CalendarEvent
import app.duenorth.launcher.data.status.CameraState
import app.duenorth.launcher.data.status.NotificationDigest
import app.duenorth.launcher.data.status.NowPlaying
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/*
 * The words under each pinned row ("northern lights · paused", "1 missed
 * call"). Pure functions of plain data, so every phrase is unit-tested in
 * HomeStatusTextTest without a device.
 *
 * null means "no status line": the row shows just its name.
 */
object HomeStatusText {

    /**
     *   playing   arooj aftab · last night
     *   paused    last night · paused
     *   nothing   youtube music              (your music app, unless it's just "music")
     */
    fun music(nowPlaying: NowPlaying?, defaultApp: String?): String? = when {
        nowPlaying == null -> defaultApp.unlessSameAs("music")
        nowPlaying.isPlaying -> listOfNotNull(nowPlaying.artist?.takeIf { it.isNotBlank() }, nowPlaying.title)
            .joinToString(" · ").lowercase()
        else -> "${nowPlaying.title.lowercase()} · paused"
    }

    /**
     * A pinned app's line: how many notifications are waiting, then the newest
     * one's words. The count comes first so it survives when a long message
     * is cut off with "…".
     *
     *   1 new · ana: see you at 6
     *   3 new · your order has shipped
     */
    fun pinnedApp(summary: NotificationDigest.AppSummary?): String? {
        if (summary == null || summary.count == 0) return null
        val words = listOfNotNull(summary.latestTitle, summary.latestText)
            .joinToString(": ")
            .replace(Whitespace, " ") // a multi-line message becomes one line
            .lowercase()
        return if (words.isEmpty()) "${summary.count} new" else "${summary.count} new · $words"
    }

    fun phone(missedCalls: Int): String? = when (missedCalls) {
        0 -> null
        1 -> "1 missed call"
        else -> "$missedCalls missed calls"
    }

    fun messages(summary: NotificationDigest.MessageSummary?): String? {
        if (summary == null || summary.count == 0) return null
        val from = when (summary.senders.size) {
            0 -> return "${summary.count} new"
            1 -> summary.senders.first().lowercase()
            else -> "${summary.senders.size} people"
        }
        return "${summary.count} new from $from"
    }

    fun camera(state: CameraState): String? = when {
        state.cameraCount == 0 -> null
        state.torchOn -> "torch on"
        state.unavailable > 0 -> "in use"
        else -> "ready"
    }

    /**
     * Calendar, in order of preference:
     *  1. a reminder from a private calendar app (Proton) that's on screen now,
     *  2. today's events from the phone's calendar ("2:30 dentist · 3 more today"),
     *  3. the date and the next alarm ("sat, dec 5 · alarm 7:00 am").
     */
    fun calendar(
        reminder: NotificationDigest.CalendarReminder?,
        events: List<CalendarEvent>?,
        nowMillis: Long,
        now: LocalDateTime,
        dateText: String,
        nextAlarm: LocalDateTime?,
        formatEventTime: (Long) -> String,
        formatAlarmTime: (LocalDateTime) -> String,
    ): String {
        reminder?.let { r ->
            val detail = r.detail?.takeIf { it.isNotBlank() }?.let { " · ${it.lowercase()}" }.orEmpty()
            return "${r.title.lowercase()}$detail"
        }
        events?.let { list -> agenda(list, nowMillis, formatEventTime)?.let { return it } }
        val alarm = nextAlarm?.let { alarmPhrase(now, it, formatAlarmTime(it)) }
        return listOfNotNull(dateText, alarm).joinToString(" · ")
    }

    /** "2:30 dentist · 3 more today", "now · standup", "all day · holiday", or null if nothing's left. */
    fun agenda(events: List<CalendarEvent>, nowMillis: Long, formatTime: (Long) -> String): String? {
        val timed = events.filter { !it.allDay && it.end > nowMillis }.sortedBy { it.begin }
        val lead = timed.firstOrNull()
        if (lead == null) {
            val allDay = events.filter { it.allDay }
            val first = allDay.firstOrNull() ?: return null
            return "all day · ${first.displayTitle()}" + more(allDay.size - 1)
        }
        val head = if (lead.begin <= nowMillis) "now · ${lead.displayTitle()}" else "${formatTime(lead.begin)} ${lead.displayTitle()}"
        return head + more(timed.size - 1)
    }

    /** "alarm 7:00 am", "alarm 7:00 am tomorrow", "alarm mon 7:00 am", or null if over a week away. */
    fun alarmPhrase(now: LocalDateTime, alarm: LocalDateTime, time: String, locale: Locale = Locale.getDefault()): String? {
        val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), alarm.toLocalDate())
        return when {
            days < 0 -> null
            days == 0L -> "alarm $time"
            days == 1L -> "alarm $time tomorrow"
            days < 7 -> "alarm ${alarm.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).lowercase(locale)} $time"
            else -> null
        }
    }

    /** A default app's name, unless it just repeats the row's own name ("maps" under "maps"). */
    fun defaultApp(label: String?, rowName: String): String? = label.unlessSameAs(rowName)

    private fun more(count: Int) = if (count > 0) " · $count more today" else ""

    private fun CalendarEvent.displayTitle() = title.trim().lowercase().ifEmpty { "busy" }

    private fun String?.unlessSameAs(rowName: String): String? =
        this?.takeUnless { it.equals(rowName, ignoreCase = true) }
}

/** Compiled once: pinned app lines are rebuilt on every notification. */
private val Whitespace = Regex("\\s+")
