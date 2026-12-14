package app.duenorth.launcher.data.status

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.duenorth.launcher.DueNorthApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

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

    /**
     * Lives from connect to disconnect. A Service has no lifecycleScope of its
     * own (that's an Activity thing), so we make one and cancel it ourselves.
     */
    private var scope: CoroutineScope? = null

    /** A notification changed while nobody was looking: re-read when home comes back. */
    private var missed = false

    override fun onListenerConnected() {
        repository.onConnected(snapshot())
        scope?.cancel()
        scope = MainScope().apply {
            launch {
                repository.watched.collect { watched ->
                    if (watched && missed) refreshNow()
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(refresh) // a pending read would only find access gone
        scope?.cancel()
        scope = null
        repository.onDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refreshSoon()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refreshSoon()

    /**
     * Notifications often arrive in bursts: a group summary plus its
     * children, a chat app updating three conversations, a download ticking
     * its progress every second. Instead of re-reading everything for each
     * one, we wait a moment and read once for the whole burst.
     *
     *   posted ─┐
     *   posted ─┼─(150 ms quiet)─▶ snapshot() ─▶ repository
     *   removed─┘
     */
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { repository.publish(snapshot()) }

    /**
     * The system calls us for every notification change, even while another
     * app covers home. Some apps update theirs every second (navigation,
     * a download's progress bar, a stopwatch), and re-reading every
     * notification each time adds up. So while home isn't looking we only
     * note that something changed, and read once when it comes back:
     *
     *   home showing   posted ─▶ (150 ms) ─▶ snapshot() ─▶ home
     *   home covered   posted ─▶ missed = true            (no work)
     *   home returns   missed? ─▶ snapshot() straight away ─▶ home
     */
    private fun refreshSoon() {
        handler.removeCallbacks(refresh)
        if (!repository.isWatched) {
            missed = true
            return
        }
        handler.postDelayed(refresh, COALESCE_MS)
    }

    private fun refreshNow() {
        missed = false
        handler.removeCallbacks(refresh)
        refresh.run()
    }

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    /** Re-reads every active notification. Simpler (and as cheap) as tracking diffs for a handful. */
    private fun snapshot(): List<NotificationFacts> =
        try {
            activeNotifications.orEmpty().map { it.toFacts() }
        } catch (_: SecurityException) {
            emptyList() // access was switched off between the callback and this call
        }

    private companion object {
        /** Long enough to catch a burst, short enough that a missed call still feels instant. */
        const val COALESCE_MS = 150L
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
        isOngoing = isOngoing,
    )
}
