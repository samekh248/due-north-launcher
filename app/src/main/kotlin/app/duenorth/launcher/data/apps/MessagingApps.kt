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
 * Saving, ordering and resolving the list is SavedList's job (shared with
 * pinned apps); this file only knows which apps look like messengers.
 */
object MessagingApps {
    // The list rules (add, remove, move up, save) live in SavedList, shared with pinned apps.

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
