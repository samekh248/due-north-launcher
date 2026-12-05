package app.duenorth.launcher.data.status

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.telecom.TelecomManager
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Camera availability, as the system reports it to everyone (no permission needed). */
data class CameraState(val cameraCount: Int = 0, val unavailable: Int = 0, val torchOn: Boolean = false)

/** "sat, dec 5" plus the next alarm, if one is set. */
data class ClockState(val now: LocalDateTime, val nextAlarm: LocalDateTime?)

/** Which app opens for each job, and its name. Null when there's no default yet. */
data class DefaultApps(
    val music: String? = null,
    val browser: String? = null,
    val maps: String? = null,
    val calendar: String? = null,
    val dialerPackage: String? = null,
    val messagingPackage: String? = null,
)

/**
 * Facts about the phone itself that need NO permission:
 * camera availability and torch, the date and next alarm, default apps.
 */
class DeviceStatusRepository(private val context: Context, appScope: CoroutineScope) {

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Cameras: the system tells every app when a camera is opened or closed
     * by anyone, and when the torch goes on or off. Callbacks fire once for
     * each camera right after registering, so we start with the real state.
     */
    val camera: StateFlow<CameraState> = callbackFlow {
        val manager = context.getSystemService(CameraManager::class.java)
        val ids = try { manager.cameraIdList.toSet() } catch (_: CameraAccessException) { emptySet() }
        val unavailable = mutableSetOf<String>()
        val torch = mutableSetOf<String>()
        fun emit() = trySend(CameraState(ids.size, unavailable.count { it in ids }, torch.isNotEmpty()))

        val availability = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) { unavailable -= cameraId; emit() }
            override fun onCameraUnavailable(cameraId: String) { unavailable += cameraId; emit() }
        }
        val torchCallback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (enabled) torch += cameraId else torch -= cameraId
                emit()
            }
        }
        emit()
        manager.registerAvailabilityCallback(availability, mainHandler)
        manager.registerTorchCallback(torchCallback, mainHandler)
        awaitClose {
            manager.unregisterAvailabilityCallback(availability)
            manager.unregisterTorchCallback(torchCallback)
        }
    }.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), CameraState())

    /**
     * Now + next alarm. Updates when an alarm is set or cleared, at midnight,
     * and when the time or time zone changes. All system broadcasts; no polling.
     */
    val clock: Flow<ClockState> = callbackFlow {
        val alarms = context.getSystemService(AlarmManager::class.java)
        fun emit() {
            val next = alarms.nextAlarmClock?.triggerTime?.let {
                LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault())
            }
            trySend(ClockState(LocalDateTime.now(), next))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = emit()
        }
        val filter = IntentFilter().apply {
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emit()
        awaitClose { context.unregisterReceiver(receiver) }
    }

    /** Looks up the user's default apps. Call again on resume: defaults can change any time. */
    suspend fun defaultApps(): DefaultApps = withContext(Dispatchers.IO) {
        DefaultApps(
            music = defaultLabel(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)),
            browser = defaultLabel(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)),
            maps = defaultLabel(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)),
            calendar = defaultLabel(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)),
            dialerPackage = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            messagingPackage = Telephony.Sms.getDefaultSmsPackage(context),
        )
    }

    /** "chrome", or null if there's no default (the system would show a chooser). */
    private fun defaultLabel(intent: Intent): String? {
        val pm = context.packageManager
        val info = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return null
        // With no default chosen, the system resolves to its own chooser ("android").
        if (info.activityInfo.packageName == "android") return null
        return info.loadLabel(pm).toString().lowercase(Locale.getDefault())
    }

    /** "7:00 am" or "19:00", following the phone's 12/24-hour setting. */
    fun formatTime(time: LocalDateTime): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm a"
        return time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())).lowercase(Locale.getDefault())
    }

    /** "sat, dec 5" in the phone's language and date order. */
    fun formatDate(time: LocalDateTime): String {
        val locale = Locale.getDefault()
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        return time.format(DateTimeFormatter.ofPattern(pattern, locale)).lowercase(locale)
    }
}
