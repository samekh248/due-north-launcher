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
    ) = NotificationFacts("$pkg/$title/$time", pkg, category, summary, number, title, conversation, messages, text, time)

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
    fun `notifications are counted per app, without group summaries`() {
        val counts = NotificationDigest.countByApp(
            listOf(
                n("spotify", null, "a"),
                n("notion", null, "b"),
                n("notion", null, "c", time = 1),
                n("notion", null, "2 updates", summary = true),
            ),
        )
        assertEquals(mapOf("spotify" to 1, "notion" to 2), counts)
    }
}
