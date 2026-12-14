package app.duenorth.launcher.data.status

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Holds what [StatusListenerService] sees, for the rest of the app.
 *
 * Why a "notification listener"? It's ONE opt-in grant (settings › privacy ›
 * notification access) that covers three home rows without any runtime
 * permission or internet access:
 *
 *   missed call notification ─┐
 *   message notifications ────┼─▶ StatusListenerService ─▶ this repository ─▶ home
 *   media sessions (music) ───┘          (system binds it only while access is on)
 *
 * We keep counts and names in memory only; nothing is written to disk.
 */
class NotificationStatusRepository(private val context: Context) {

    private val _facts = MutableStateFlow<List<NotificationFacts>>(emptyList())
    private val _connected = MutableStateFlow(false)

    /** Current notifications, reduced to [NotificationFacts]. Empty without access. */
    val facts: StateFlow<List<NotificationFacts>> = _facts.asStateFlow()

    /**
     * Is anyone looking at [facts] right now? Only home reads them, and home
     * stops listening a few seconds after another app covers it (its
     * ViewModel uses `WhileSubscribed(5_000)`). `subscriptionCount` is a
     * StateFlow's own count of who is collecting it, so this needs no
     * extra bookkeeping.
     *
     * While nobody is looking, [StatusListenerService] skips re-reading
     * notifications and catches up the moment home comes back.
     */
    val isWatched: Boolean get() = _facts.subscriptionCount.value > 0

    /** [isWatched] as a Flow, so the listener can catch up when home comes back. */
    val watched: Flow<Boolean> = _facts.subscriptionCount.map { it > 0 }.distinctUntilChanged()

    /** True while the system has our listener bound (access is on and it's running). */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Our listener's name, which MediaSessionManager asks for as proof of access. */
    val listenerComponent = ComponentName(context, StatusListenerService::class.java)

    /** Has the user switched on notification access for Due North? Cheap; call on resume. */
    fun isAccessGranted(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * Access is on but our listener isn't running: ask the system to start it again.
     *
     * This happens after installing a new version of the app (or after the
     * system kills it to save memory): Android doesn't always reconnect a
     * notification listener on its own, so home would show no notifications
     * until you switched access off and on. Cheap; called each time home comes back.
     */
    fun ensureConnected() {
        if (_connected.value || !isAccessGranted()) return
        try {
            NotificationListenerService.requestRebind(listenerComponent)
        } catch (_: RuntimeException) {
            // The system refused (e.g. access was just switched off). Nothing to do.
        }
    }

    /** Opens the system page where the user turns our access on or off. */
    fun accessSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listenerComponent.flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    internal fun onConnected(facts: List<NotificationFacts>) {
        _connected.value = true
        _facts.value = facts
    }

    internal fun onDisconnected() {
        _connected.value = false
        _facts.value = emptyList()
    }

    internal fun publish(facts: List<NotificationFacts>) {
        _facts.value = facts
    }
}
