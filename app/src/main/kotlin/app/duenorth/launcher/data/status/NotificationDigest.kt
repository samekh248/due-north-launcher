package app.duenorth.launcher.data.status

/**
 * The few facts we keep about one notification. Everything else (message
 * text, pictures, actions) is dropped the moment it arrives, so nothing
 * private sits in memory longer than it must, and nothing is ever stored.
 *
 * Plain Kotlin (no Android types), so [NotificationDigest.from] is unit-tested.
 */
data class NotificationFacts(
    val key: String,
    val packageName: String,
    /** e.g. "missed_call", "msg", "event", "reminder" (Notification.CATEGORY_*). */
    val category: String?,
    /** Group summaries repeat their children: we skip them so nothing is counted twice. */
    val isGroupSummary: Boolean,
    /** Notification.number: some apps put "3 new" here. 0 if unset. */
    val number: Int,
    val title: String?,
    val conversationTitle: String?,
    /** How many messages a MessagingStyle notification holds (0 if not one). */
    val messageCount: Int,
    val text: String?,
    val postTime: Long,
)

/** What home's status lines need from notifications, already counted. */
data class NotificationDigest(
    val missedCalls: Int = 0,
    val messages: MessageSummary? = null,
    val calendarReminder: CalendarReminder? = null,
) {
    data class MessageSummary(val count: Int, val senders: List<String>)
    data class CalendarReminder(val title: String, val detail: String?)

    companion object {
        // Notification.CATEGORY_* values, copied as plain strings so this file stays JVM-only.
        const val CATEGORY_MISSED_CALL = "missed_call"
        const val CATEGORY_MESSAGE = "msg"
        const val CATEGORY_EVENT = "event"
        const val CATEGORY_REMINDER = "reminder"

        /**
         * Calendar apps that keep events to themselves (not in Android's
         * calendar database), so their reminder notifications are the only
         * way to see them. Proton Calendar is end-to-end encrypted and
         * doesn't sync to the system calendar.
         */
        fun isPrivateCalendarApp(packageName: String): Boolean =
            packageName.startsWith("me.proton.") && "calendar" in packageName

        /**
         * @param messagingPackage the default SMS/RCS app: only its messages count
         *   under "messages" (that's the app the row opens).
         */
        fun from(facts: List<NotificationFacts>, messagingPackage: String?): NotificationDigest {
            val items = facts.filterNot { it.isGroupSummary }

            val missedCalls = items
                .filter { it.category == CATEGORY_MISSED_CALL }
                .sumOf { it.number.coerceAtLeast(1) }

            val messageItems = items.filter {
                it.packageName == messagingPackage && it.category == CATEGORY_MESSAGE
            }
            val messages = if (messageItems.isEmpty()) {
                null
            } else {
                MessageSummary(
                    count = messageItems.sumOf { maxOf(it.messageCount, it.number, 1) },
                    senders = messageItems
                        .sortedByDescending { it.postTime }
                        .mapNotNull { (it.conversationTitle ?: it.title)?.trim()?.takeIf(String::isNotEmpty) }
                        .distinct(),
                )
            }

            val reminder = items
                .filter { isPrivateCalendarApp(it.packageName) && it.category != CATEGORY_MESSAGE }
                .filter { it.category == null || it.category == CATEGORY_EVENT || it.category == CATEGORY_REMINDER }
                .maxByOrNull { it.postTime }
                ?.let { n -> n.title?.trim()?.takeIf(String::isNotEmpty)?.let { CalendarReminder(it, n.text?.trim()) } }

            return NotificationDigest(missedCalls, messages, reminder)
        }
    }
}
