package app.duenorth.launcher.data.settings

/**
 * The rules for the ordered lists settings keep: your messengers
 * (settings › home › messaging apps), your pinned apps, and which built-in
 * rows are hidden from home.
 *
 * An app is saved by its *component name* in short form, like
 * `org.thoughtcrime.securesms/.RoutingActivity` (the app's package, then the
 * screen that opens when you tap its icon). That's stable across reboots and
 * app updates, and it means a backup file restores the same apps on a new phone.
 *
 *   pinned apps           meaning on home
 *   ───────────────────   ─────────────────────────────────────────
 *   []                    just the built-in rows
 *   [spotify, notion]     two more rows, spotify first, above settings
 *
 * Everything here is plain Kotlin with no Android calls, so it's unit-tested
 * on the JVM (see SavedListTest).
 */
object SavedList {
    // There's no limit on how many: home's list scrolls for as many as you add.

    /** Adds [key] at the end, unless it's already there. */
    fun add(list: List<String>, key: String): List<String> =
        if (key in list) list else list + key

    /** Like [add], but stops at [max] (the arrow's arc only has room for so many). */
    fun addUpTo(list: List<String>, key: String, max: Int): List<String> =
        if (list.size >= max) list else add(list, key)

    fun remove(list: List<String>, key: String): List<String> = list - key

    /** Adds [key] if it's missing, removes it if it's there. */
    fun toggle(list: List<String>, key: String): List<String> =
        if (key in list) remove(list, key) else add(list, key)

    /** Swaps [key] with the one above it. The first one stays put. */
    fun moveUp(list: List<String>, key: String): List<String> {
        val index = list.indexOf(key)
        if (index <= 0) return list
        return list.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    /** Saved as one comma-separated string (component names and row names never contain commas). */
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
}
