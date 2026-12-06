package app.duenorth.launcher.data.status

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Parcelable
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import app.duenorth.launcher.DueNorthApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

/**
 * The system runs this "service" (a background component with no UI) and
 * calls it whenever a notification is posted or removed. It does no work of
 * its own: it just reduces notifications to [NotificationFacts] and hands
 * them to the repository.
 *
 * Declared in AndroidManifest.xml with BIND_NOTIFICATION_LISTENER_SERVICE,
 * which means only the system can bind to it. All callbacks arrive on the
 * main thread.
 */
class StatusListenerService : NotificationListenerService() {

    private val repository: NotificationStatusRepository
        get() = (application as DueNorthApplication).container.notificationStatus

    override fun onListenerConnected() {
        repository.onConnected(snapshot())
    }

    override fun onListenerDisconnected() {
        repository.onDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        repository.publish(snapshot())
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        repository.publish(snapshot())
    }

    /** Re-reads every active notification. Simpler (and as cheap) as tracking diffs for a handful. */
    private fun snapshot(): List<NotificationFacts> =
        try {
            activeNotifications.orEmpty().map { it.toFacts() }
        } catch (_: SecurityException) {
            emptyList() // access was switched off between the callback and this call
        }
}

private fun StatusBarNotification.toFacts(): NotificationFacts {
    val n = notification
    val extras = n.extras
    return NotificationFacts(
        key = key,
        packageName = packageName,
        category = n.category,
        isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        number = n.number,
        title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
        messageCount = extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)?.size ?: 0,
        text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        postTime = postTime,
    )
}
