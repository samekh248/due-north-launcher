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
    /** "Signal is running"-style notifications that stay until the app stops: never a new message. */
    val isOngoing: Boolean = false,
)

/** What home's status lines need from notifications, already counted. */
data class NotificationDigest(
    val missedCalls: Int = 0,
    /** All your messengers together: the messages row's status line. */
    val messages: MessageSummary? = null,
    val calendarReminder: CalendarReminder? = null,
    /** The same, per messenger (package name → summary): the lines under each unfolded app. */
    val messagesByApp: Map<String, MessageSummary> = emptyMap(),
) {
    data class MessageSummary(val count: Int, val senders: List<String>)

    /** One app's waiting notifications, for the line under a pinned app: how many, and the newest one's words. */
    data class AppSummary(val count: Int, val latestTitle: String?, val latestText: String?)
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

        /** Shortcut for a single messaging app (or none). */
        fun from(facts: List<NotificationFacts>, messagingPackage: String?): NotificationDigest =
            from(facts, setOfNotNull(messagingPackage))

        /**
         * @param messagingPackages the apps the messages row opens (your picks in
         *   settings, or else the default SMS/RCS app): only their messages count.
         */
        fun from(facts: List<NotificationFacts>, messagingPackages: Set<String>): NotificationDigest {
            val items = facts.filterNot { it.isGroupSummary }

            val missedCalls = items
                .filter { it.category == CATEGORY_MISSED_CALL }
                .sumOf { it.number.coerceAtLeast(1) }

            // From your messengers, anything that looks like a message counts. Group
            // summaries are only used for a messenger that shows nothing but a summary.
            val messageItems = facts
                .filter { it.packageName in messagingPackages && looksLikeMessage(it) }
                .groupBy { it.packageName }
                .flatMap { (_, list) -> list.filterNot { it.isGroupSummary }.ifEmpty { list } }
            val messages = summarize(messageItems)
            val messagesByApp = messageItems.groupBy { it.packageName }.mapValues { (_, list) -> summarize(list)!! }

            val reminder = items
                .filter { isPrivateCalendarApp(it.packageName) && it.category != CATEGORY_MESSAGE }
                .filter { it.category == null || it.category == CATEGORY_EVENT || it.category == CATEGORY_REMINDER }
                .maxByOrNull { it.postTime }
                ?.let { n -> n.title?.trim()?.takeIf(String::isNotEmpty)?.let { CalendarReminder(it, n.text?.trim()) } }

            return NotificationDigest(missedCalls, messages, reminder, messagesByApp)
        }

        /**
         * Each app's waiting notifications (package name → summary), for the
         * status lines under pinned apps. Group summaries are skipped when the
         * app also shows the notifications inside them, so a bundle of 3 counts
         * as 3, not 4. An app that only shows a summary still counts as 1.
         * The newest notification supplies the words.
         */
        fun byApp(facts: List<NotificationFacts>): Map<String, AppSummary> =
            // Ongoing ones ("playing", "syncing…") aren't news, so they're left out.
            facts.filterNot { it.isOngoing }.groupBy { it.packageName }.mapValues { (_, all) ->
                val list = all.filterNot { it.isGroupSummary }.ifEmpty { all }
                val newest = list.maxBy { it.postTime }
                AppSummary(
                    count = list.size,
                    latestTitle = (newest.conversationTitle ?: newest.title)?.trim()?.takeIf(String::isNotEmpty),
                    latestText = newest.text?.trim()?.takeIf(String::isNotEmpty),
                )
            }

        /**
         * Is this notification (from one of your messengers) a message?
         *
         *   says it's a message (category "msg")          → yes
         *   holds a conversation (MessagingStyle)         → yes
         *   says nothing about itself (no category)       → yes: many messengers never set one
         *   anything else ("service", "progress", "call") → no: "connected", "sending…", calls
         *   ongoing ("signal is running")                 → never
         */
        internal fun looksLikeMessage(f: NotificationFacts): Boolean = when {
            f.isOngoing -> false
            f.category == CATEGORY_MESSAGE || f.messageCount > 0 -> true
            else -> f.category == null
        }

        /** Counts messages and lists who they're from, newest first. Null for none. */
        private fun summarize(messageItems: List<NotificationFacts>): MessageSummary? {
            if (messageItems.isEmpty()) return null
            return MessageSummary(
                count = messageItems.sumOf { maxOf(it.messageCount, it.number, 1) },
                senders = messageItems
                    .sortedByDescending { it.postTime }
                    .mapNotNull { (it.conversationTitle ?: it.title)?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct(),
            )
        }
    }
}
