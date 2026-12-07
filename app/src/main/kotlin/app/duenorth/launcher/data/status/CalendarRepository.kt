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
     * (ContentObserver), and every few minutes so finished events drop off.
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
                    send(query())
                    delay(REFRESH_MS)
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

    private companion object {
        const val TAG = "CalendarRepository"
        const val REFRESH_MS = 5 * 60 * 1000L
    }
}
