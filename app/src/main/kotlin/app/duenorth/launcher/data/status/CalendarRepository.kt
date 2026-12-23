package app.duenorth.launcher.data.status

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** One occurrence of an event today. Times are epoch milliseconds. */
data class CalendarEvent(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

/**
 * Today's events from Android's calendar database (CalendarContract). That
 * database holds every calendar app that syncs to the phone: Google,
 * Exchange, DAVx⁵, ICSx⁵, Sync Provider for Proton, and so on.
 *
 * Needs READ_CALENDAR, which the user grants from settings › privacy. Without
 * it, [todayEvents] emits null and home falls back to the date + next alarm.
 */
class CalendarRepository(private val context: Context) {

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * Live list of today's events. Re-queries when any calendar changes
     * (ContentObserver), and again whenever an event starts or ends (so home
     * flips to "now · standup" on the minute, not up to 5 minutes late), at
     * midnight, and at least every few minutes.
     */
    fun todayEvents(): Flow<List<CalendarEvent>?> {
        if (!hasPermission()) return flowOf(null)
        return callbackFlow {
            fun refresh() {
                launch { send(query()) }
            }
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh()
            }
            context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
            launch {
                while (true) {
                    val events = query()
                    send(events)
                    delay(nextRefreshMs(events, System.currentTimeMillis(), tomorrowStartMillis()))
                }
            }
            awaitClose { context.contentResolver.unregisterContentObserver(observer) }
        }
            .conflate()
            .flowOn(Dispatchers.IO) // the query reads a database: keep it off the main thread
    }

    private fun query(): List<CalendarEvent>? {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // The Instances table expands repeating events into real occurrences for a time range.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, start); ContentUris.appendId(it, end) }
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        return try {
            context.contentResolver.query(
                uri,
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            CalendarEvent(
                                title = c.getString(0).orEmpty(),
                                begin = c.getLong(1),
                                end = c.getLong(2),
                                allDay = c.getInt(3) == 1,
                            ),
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Calendar permission was revoked", e)
            null
        }
    }

    private fun tomorrowStartMillis(): Long {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    internal companion object {
        private const val TAG = "CalendarRepository"
        const val REFRESH_MS = 5 * 60 * 1000L

        /** Read just after a boundary, so the event really has started (or ended) by then. */
        const val BOUNDARY_SLACK_MS = 1_000L

        /**
         * How long to wait before reading again: until the next moment the
         * status line would change (an event starting or ending, or midnight,
         * when "today" moves on), but never longer than [REFRESH_MS].
         *
         *   now ──┬── 9:58 ─────────── 10:00 standup ───── 10:15 ends ──
         *         └─ wait ~2 min, read: "now · standup"
         *
         * Pure, so it's unit-tested (CalendarRepositoryTest).
         */
        fun nextRefreshMs(events: List<CalendarEvent>?, nowMillis: Long, midnightMillis: Long): Long {
            val next = events.orEmpty()
                .filterNot { it.allDay }
                .flatMap { listOf(it.begin, it.end) }
                .plus(midnightMillis)
                .filter { it > nowMillis }
                .minOrNull()
                ?: return REFRESH_MS
            return (next - nowMillis + BOUNDARY_SLACK_MS).coerceAtMost(REFRESH_MS)
        }
    }
}
