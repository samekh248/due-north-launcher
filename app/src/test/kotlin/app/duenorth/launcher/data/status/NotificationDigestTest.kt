package app.duenorth.launcher.data.status

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationDigestTest {

    private fun n(
        pkg: String,
        category: String?,
        title: String? = null,
        summary: Boolean = false,
        number: Int = 0,
        messages: Int = 0,
        conversation: String? = null,
        text: String? = null,
        time: Long = 0,
        ongoing: Boolean = false,
    ) = NotificationFacts("$pkg/$title/$time", pkg, category, summary, number, title, conversation, messages, text, time, ongoing)

    @Test
    fun `missed calls are counted and group summaries skipped`() {
        val digest = NotificationDigest.from(
            listOf(
                n("dialer", "missed_call", "missed call"),
                n("dialer", "missed_call", "missed call", time = 1),
                n("dialer", "missed_call", "2 missed calls", summary = true),
            ),
            messagingPackage = null,
        )
        assertEquals(2, digest.missedCalls)
    }

    @Test
    fun `a missed call notification with a number counts that many`() {
        val digest = NotificationDigest.from(listOf(n("dialer", "missed_call", number = 3)), null)
        assertEquals(3, digest.missedCalls)
    }

    @Test
    fun `only the default messaging app counts as messages, newest sender first`() {
        val digest = NotificationDigest.from(
            listOf(
                n("sms", "msg", "Sam", messages = 2, time = 10),
                n("sms", "msg", "Alex", time = 20),
                n("chat.app", "msg", "Someone", messages = 5),
            ),
            messagingPackage = "sms",
        )
        assertEquals(3, digest.messages?.count)
        assertEquals(listOf("Alex", "Sam"), digest.messages?.senders)
    }

    @Test
    fun `several messengers add up, and each keeps its own count`() {
        val digest = NotificationDigest.from(
            listOf(
                n("signal", "msg", "Ana", messages = 2, time = 30),
                n("whatsapp", "msg", "Family", messages = 5, time = 10),
                n("other.chat", "msg", "Nope", messages = 9),
            ),
            messagingPackages = setOf("signal", "whatsapp"),
        )
        assertEquals(7, digest.messages?.count)
        assertEquals(listOf("Ana", "Family"), digest.messages?.senders)
        assertEquals(2, digest.messagesByApp["signal"]?.count)
        assertEquals(5, digest.messagesByApp["whatsapp"]?.count)
        assertNull(digest.messagesByApp["other.chat"])
    }

    @Test
    fun `no messages gives no summary`() {
        assertNull(NotificationDigest.from(emptyList(), "sms").messages)
    }

    @Test
    fun `proton calendar reminders are picked up`() {
        val digest = NotificationDigest.from(
            listOf(
                n("me.proton.android.calendar", "event", "Dentist", text = "2:30 – 3:00 PM", time = 5),
                n("me.proton.android.calendar", null, "Older", time = 1),
            ),
            null,
        )
        assertEquals(NotificationDigest.CalendarReminder("Dentist", "2:30 – 3:00 PM"), digest.calendarReminder)
    }

    @Test
    fun `other apps' events are not reminders`() {
        assertNull(NotificationDigest.from(listOf(n("com.other.calendar", "event", "x")), null).calendarReminder)
    }

    @Test
    fun `notifications are summed up per app, newest words, without group summaries`() {
        val byApp = NotificationDigest.byApp(
            listOf(
                n("spotify", null, "a"),
                n("notion", null, "b", text = "older"),
                n("notion", null, "c", text = "newest", time = 1),
                n("notion", null, "2 updates", summary = true, time = 2),
            ),
        )
        assertEquals(NotificationDigest.AppSummary(1, "a", null), byApp["spotify"])
        assertEquals(NotificationDigest.AppSummary(2, "c", "newest"), byApp["notion"])
    }

    @Test
    fun `an app that only shows a group summary still counts`() {
        val byApp = NotificationDigest.byApp(listOf(n("gmail", null, "3 new emails", summary = true, text = "from ana")))
        assertEquals(NotificationDigest.AppSummary(1, "3 new emails", "from ana"), byApp["gmail"])
    }

    @Test
    fun `messengers that don't label their notifications still count, but status and ongoing ones don't`() {
        val digest = NotificationDigest.from(
            listOf(
                n("telegram", null, "Ana", time = 3), // no category: counts
                n("telegram", "service", "Connecting…"), // a status, not a message
                n("telegram", null, "Telegram is running", ongoing = true), // ongoing: never
                n("signal", "msg", "Sam", time = 2),
            ),
            messagingPackages = setOf("telegram", "signal"),
        )
        assertEquals(2, digest.messages?.count)
        assertEquals(listOf("Ana", "Sam"), digest.messages?.senders)
    }

    @Test
    fun `a messenger that only shows a group summary still counts`() {
        val digest = NotificationDigest.from(
            listOf(n("sms", "msg", "2 new messages", summary = true, number = 2)),
            messagingPackage = "sms",
        )
        assertEquals(2, digest.messages?.count)
    }

    @Test
    fun `pinned apps leave out ongoing notifications`() {
        val byApp = NotificationDigest.byApp(listOf(n("spotify", "transport", "Song", ongoing = true)))
        assertNull(byApp["spotify"])
    }
}
