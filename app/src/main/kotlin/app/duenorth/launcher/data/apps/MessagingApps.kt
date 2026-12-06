package app.duenorth.launcher.data.apps

/**
 * The rules for settings › home › messaging apps: which messengers the
 * messages row on home opens, and in what order.
 *
 * A messenger is saved by its *component name* in short form, like
 * `org.thoughtcrime.securesms/.RoutingActivity` (the app's package, then the
 * screen that opens when you tap its icon). That's stable across reboots and
 * app updates, and it means a backup file restores the same apps on a new phone.
 *
 *   saved list            meaning on home
 *   ───────────────────   ─────────────────────────────────────────
 *   []                    messages opens your default texting app
 *   [signal]              messages opens signal
 *   [signal, whatsapp, …] messages unfolds them in place (first = top)
 *
 * Everything here is plain Kotlin with no Android calls, so it's unit-tested
 * on the JVM (see MessagingAppsTest).
 */
object MessagingApps {
    // There's no limit on how many: home's list unfolds and scrolls for as many as you add.

    /** Adds [key] at the end, unless it's already there. */
    fun add(list: List<String>, key: String): List<String> =
        if (key in list) list else list + key

    fun remove(list: List<String>, key: String): List<String> = list - key

    /** Swaps [key] with the one above it. The first one stays put. */
    fun moveUp(list: List<String>, key: String): List<String> {
        val index = list.indexOf(key)
        if (index <= 0) return list
        return list.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    /** Saved as one comma-separated string (component names never contain commas). */
    fun encode(list: List<String>): String = list.joinToString(",")

    /** Reads [encode]'s output back; tolerates blanks and repeats. */
    fun decode(text: String?): List<String> =
        text.orEmpty().split(',').map(String::trim).filter(String::isNotEmpty).distinct()

    /**
     * Turns saved keys into installed apps, keeping the saved order. An app
     * that's been uninstalled just drops out (its key stays saved, so it comes
     * back if you reinstall it).
     */
    fun <T> resolve(keys: List<String>, installed: List<T>, keyOf: (T) -> String): List<T> {
        val byKey = installed.associateBy(keyOf) // first match wins: the personal profile comes first
        return keys.mapNotNull(byKey::get)
    }

    /**
     * Well-known messengers, suggested first in settings even though they
     * don't say "I'm a messaging app" to Android. (SMS apps do: see
     * AppsRepository.messengerPackages.) Only package names: nothing is sent anywhere.
     */
    val KnownMessengers: Set<String> = setOf(
        "org.thoughtcrime.securesms", // signal
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "com.facebook.orca", // messenger
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.discord",
        "com.Slack",
        "com.microsoft.teams",
        "ch.threema.app",
        "im.vector.app", // element
        "chat.simplex.app",
        "com.wire",
        "jp.naver.line.android",
        "com.viber.voip",
        "com.kakao.talk",
        "com.tencent.mm", // wechat
        "com.beeper.android",
        "com.instagram.barcelona",
        "org.briarproject.briar.android",
        "com.textra",
        "xyz.klinker.messenger", // pulse
        "org.fossify.messages",
    )
}
