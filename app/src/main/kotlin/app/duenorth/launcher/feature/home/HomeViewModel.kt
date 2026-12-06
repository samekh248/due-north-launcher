package app.duenorth.launcher.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.status.CalendarRepository
import app.duenorth.launcher.data.status.DefaultApps
import app.duenorth.launcher.data.status.DeviceStatusRepository
import app.duenorth.launcher.data.status.NotificationDigest
import app.duenorth.launcher.data.status.NotificationStatusRepository
import app.duenorth.launcher.data.status.NowPlaying
import app.duenorth.launcher.data.status.NowPlayingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Gathers every live source into one map: row → status line.
 *
 *   camera ───┐
 *   clock ────┤
 *   calendar ─┼──▶ combine ──▶ HomeStatusText (pure) ──▶ Map<HomeRow, String?>
 *   notifs ───┤
 *   music ────┤
 *   defaults ─┘
 *
 * Each source is a Flow that pushes changes (no polling), so a missed call
 * shows up on home the moment its notification lands.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val device: DeviceStatusRepository,
    calendar: CalendarRepository,
    private val notificationRepository: NotificationStatusRepository,
    private val nowPlayingRepository: NowPlayingRepository,
    settings: StateFlow<LauncherSettings?>,
) : ViewModel() {

    /** What's playing (any app), for the music row's art and controls. */
    val nowPlaying: StateFlow<NowPlaying?> = nowPlayingRepository.nowPlaying

    fun togglePlayPause() = nowPlayingRepository.togglePlayPause()

    fun skipNext() = nowPlayingRepository.skipNext()

    fun skipPrevious() = nowPlayingRepository.skipPrevious()


    /** Bumped every time home comes to the front: re-checks defaults and permissions. */
    private val resumes = MutableStateFlow(0)

    fun onResume() {
        notificationRepository.ensureConnected()
        resumes.update { it + 1 }
    }

    private val defaults = resumes
        .mapLatest { device.defaultApps() }
        .onStart { emit(DefaultApps()) }

    // flatMapLatest: when permission is granted later, the next resume starts a fresh query.
    private val events = resumes.flatMapLatest { calendar.todayEvents() }

    /**
     * Whose notifications count as "messages": your messengers from settings ›
     * home › messaging apps, or the default texting app if you haven't picked any.
     * (A saved messenger looks like "org.thoughtcrime.securesms/.RoutingActivity":
     * the package is the part before the slash.)
     */
    private val messagingPackages = combine(settings, defaults) { s, apps ->
        val picked = s?.messagingApps.orEmpty().map { it.substringBefore('/') }.toSet()
        picked.ifEmpty { setOfNotNull(apps.messagingPackage) }
    }

    private val digest = combine(notificationRepository.facts, messagingPackages) { facts, packages ->
        NotificationDigest.from(facts, packages)
    }

    /** Package name → status line, for each messenger when the messages row unfolds. */
    val messengerStatuses: StateFlow<Map<String, String?>> =
        digest.mapLatest { d -> d.messagesByApp.mapValues { (_, summary) -> HomeStatusText.messages(summary) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Package name → waiting notifications (count + newest words), for the line under each pinned app. */
    val notificationsByApp: StateFlow<Map<String, NotificationDigest.AppSummary>> =
        notificationRepository.facts.mapLatest { NotificationDigest.byApp(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val deviceFacts = combine(device.camera, device.clock, events) { camera, clock, todays ->
        Triple(camera, clock, todays)
    }

    private val appFacts = combine(digest, nowPlayingRepository.nowPlaying, defaults) { d, playing, apps ->
        Triple(d, playing, apps)
    }

    val statuses: StateFlow<Map<HomeRow, String?>> =
        combine(deviceFacts, appFacts) { (camera, clock, todays), (d, playing, apps) ->
            val now = LocalDateTime.now()
            mapOf(
                HomeRow.Music to HomeStatusText.music(playing, apps.music),
                HomeRow.Phone to HomeStatusText.phone(d.missedCalls),
                HomeRow.Messages to HomeStatusText.messages(d.messages),
                HomeRow.Camera to HomeStatusText.camera(camera),
                HomeRow.Browser to HomeStatusText.defaultApp(apps.browser, "browser"),
                HomeRow.Calendar to HomeStatusText.calendar(
                    reminder = d.calendarReminder,
                    events = todays,
                    nowMillis = System.currentTimeMillis(),
                    now = now,
                    dateText = device.formatDate(now),
                    nextAlarm = clock.nextAlarm,
                    formatEventTime = { millis ->
                        device.formatTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()))
                    },
                    formatAlarmTime = device::formatTime,
                ),
                HomeRow.Maps to HomeStatusText.defaultApp(apps.maps, "maps"),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** True if there are missed calls, so the phone row opens the call log instead of the keypad. */
    val hasMissedCalls: StateFlow<Boolean> =
        combine(digest, resumes) { d, _ -> d.missedCalls > 0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
}
