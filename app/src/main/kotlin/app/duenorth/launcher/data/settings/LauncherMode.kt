package app.duenorth.launcher.data.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Modes: different homes for different parts of your day.
 *
 *   everyday ●○○   music · phone · messages · calendar · camera …
 *   workout  ○●○   music · phone · messages · strava · clock
 *   music    ○○●   (opens straight to the music hub)
 *
 * Each mode keeps its own rows, pinned apps and quick access, and can have
 * its own accent and scrolling text. Everything else (dark/light, glass,
 * text size, one-handed…) is shared. You switch by tapping the dots at the
 * top of home and picking one: nothing ever switches on its own.
 *
 * @Serializable: the list of modes is saved as one small JSON string inside
 * the settings DataStore (see SettingsRepository), so it travels with every
 * other setting, backups included.
 */
@Serializable
data class LauncherMode(
    /** Stable id: "everyday", "workout", "music" for the built-ins, "my-1"… for yours. */
    val id: String,
    /** What the picker and settings show. You can rename any mode. */
    val name: String,
    /** Home (the list of rows) or the music hub. */
    val opensTo: ModeRoot = ModeRoot.Home,
    /** Built-in rows switched off in this mode, by HomeRow name ("Camera"…). */
    val hiddenHomeRows: Set<String> = emptySet(),
    /**
     * Rows that start off and you switch on (the workout timer), by HomeRow name.
     * null = this mode's defaults (the timer is on in workout only), so modes
     * saved before the timer existed get it in workout without a migration.
     */
    val addedHomeRows: Set<String>? = null,
    /** Your own app rows, in order (component names, see SavedList). */
    val pinnedApps: List<String> = emptyList(),
    /** Apps around the arrow when you hold it (see QuickAccessList for the empty / "none" rules). */
    val quickAccess: List<String> = emptyList(),
    /** Holding the arrow opens quick access. Off: settings comes back as home's last row. */
    val quickAccessOn: Boolean = true,
    /** In a music mode, quick access holds albums, artists and playlists instead (see MusicShortcutRef). */
    val musicShortcuts: List<String> = emptyList(),
    /**
     * This mode's own accent; null uses the one from settings › look.
     * Saved as its key ("Lime" or "#3a7bff"), see [AccentKeySerializer].
     */
    @Serializable(with = AccentKeySerializer::class)
    val accent: AccentColor? = null,
    /** This mode's own scrolling text; null uses the one from settings › look. */
    val marqueeText: String? = null,
) {
    val builtIn: Boolean get() = id in Modes.BUILT_IN_IDS

    /** The start-off rows that are on in this mode (see [addedHomeRows]). */
    val shownAddedRows: Set<String> get() = addedHomeRows ?: Modes.defaultAddedRows(id)
}

/**
 * Saves a mode's accent as one short string: a preset's name ("Lime", the
 * same text the old enum wrote, so saved modes still load) or "#rrggbb".
 * A key we can't read (say, from a newer version) becomes null, "same as
 * look", rather than failing the whole list of modes.
 *
 * A KSerializer is kotlinx.serialization's hook for "write this type my way".
 */
@OptIn(ExperimentalSerializationApi::class)
object AccentKeySerializer : KSerializer<AccentColor?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("AccentKey", PrimitiveKind.STRING).nullable

    override fun serialize(encoder: Encoder, value: AccentColor?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value.key)
    }

    override fun deserialize(decoder: Decoder): AccentColor? =
        if (decoder.decodeNotNullMark()) AccentColor.fromKey(decoder.decodeString()) else decoder.decodeNull()
}

/** Where a mode opens: home's list of rows, or the music hub. */
@Serializable
enum class ModeRoot { Home, Music }

/**
 * The rules for the list of modes, as plain Kotlin with no Android calls,
 * so they're unit-tested on the JVM (see ModesTest).
 */
object Modes {
    const val EVERYDAY = "everyday"
    const val WORKOUT = "workout"
    const val MUSIC = "music"
    val BUILT_IN_IDS = setOf(EVERYDAY, WORKOUT, MUSIC)

    /** Three built in, plus up to three of your own. */
    const val MAX = 6

    /** Longest name the picker shows comfortably in one line. */
    const val MAX_NAME_LENGTH = 20

    /** The built-in modes as they come out of the box. */
    val builtIns: List<LauncherMode> = listOf(
        LauncherMode(EVERYDAY, "everyday"),
        // A lean start: music, phone and messages. You add the rest.
        LauncherMode(
            WORKOUT, "workout",
            hiddenHomeRows = setOf("Camera", "Browser", "Calendar", "Maps"),
            accent = AccentColor.Lime,
        ),
        LauncherMode(MUSIC, "music", opensTo = ModeRoot.Music),
    )

    /** Start-off rows a mode shows until you change them: the timer, in workout. */
    fun defaultAddedRows(id: String): Set<String> = if (id == WORKOUT) setOf("Timer") else emptySet()

    /** Modes whose home is drawn in the sporty face (Kanit italic, like the workout timer). */
    fun usesSportyType(id: String): Boolean = id == WORKOUT

    /** A built-in mode as it came out of the box (for "reset"), or null for one of yours. */
    fun original(id: String): LauncherMode? = builtIns.firstOrNull { it.id == id }

    /** The mode with [id], or the first mode if it's gone (deleted, or a bad backup). */
    fun find(modes: List<LauncherMode>, id: String?): LauncherMode =
        modes.firstOrNull { it.id == id } ?: modes.firstOrNull() ?: builtIns.first()

    /**
     * Builds the modes from settings saved before modes existed:
     *
     *   your rows, pins, quick access ──▶ everyday
     *   your music quick access ────────▶ music
     *   workout ◀── its out-of-the-box start
     *
     * If music only was on, music becomes the mode you're in and your default,
     * so the phone looks exactly as it did before the update.
     */
    fun fromLegacy(
        hiddenHomeRows: Set<String>,
        pinnedApps: List<String>,
        quickAccess: List<String>,
        quickAccessOn: Boolean,
        musicShortcuts: List<String>,
        musicOnly: Boolean,
    ): Migrated {
        val modes = builtIns.map { mode ->
            when (mode.id) {
                EVERYDAY -> mode.copy(
                    hiddenHomeRows = hiddenHomeRows,
                    pinnedApps = pinnedApps,
                    quickAccess = quickAccess,
                    quickAccessOn = quickAccessOn,
                )
                // Music only shared the hold-the-arrow switch with home, so carry it across.
                MUSIC -> mode.copy(musicShortcuts = musicShortcuts, quickAccessOn = quickAccessOn)
                else -> mode
            }
        }
        val start = if (musicOnly) MUSIC else EVERYDAY
        return Migrated(modes, activeId = start, defaultId = start)
    }

    data class Migrated(val modes: List<LauncherMode>, val activeId: String, val defaultId: String)

    fun canAdd(modes: List<LauncherMode>): Boolean = modes.size < MAX

    /**
     * Adds a copy of [from] at the end, named "new mode" (or "new mode 2"…),
     * and returns the new list with its id. Unchanged if the list is full.
     */
    fun add(modes: List<LauncherMode>, from: LauncherMode): Pair<List<LauncherMode>, String?> {
        if (!canAdd(modes)) return modes to null
        val ids = modes.mapTo(HashSet()) { it.id }
        val id = generateSequence(1) { it + 1 }.map { "my-$it" }.first { it !in ids }
        val names = modes.mapTo(HashSet()) { it.name }
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) "new mode" else "new mode $it" }.first { it !in names }
        return (modes + from.copy(id = id, name = name)) to id
    }

    /** Built-in modes can't be deleted (reset them instead); yours can. */
    fun delete(modes: List<LauncherMode>, id: String): List<LauncherMode> =
        if (id in BUILT_IN_IDS) modes else modes.filterNot { it.id == id }

    /** One place earlier in the picker. The first stays put. */
    fun moveEarlier(modes: List<LauncherMode>, id: String): List<LauncherMode> {
        val index = modes.indexOfFirst { it.id == id }
        if (index <= 0) return modes
        return modes.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    /** Applies [transform] to the mode with [id]. */
    fun edit(modes: List<LauncherMode>, id: String, transform: (LauncherMode) -> LauncherMode): List<LauncherMode> =
        modes.map { if (it.id == id) transform(it) else it }

    /** Names are trimmed, lowercase and short; blank keeps the old name. */
    fun cleanName(typed: String, old: String): String =
        typed.replace(Regex("\\s+"), " ").trim().lowercase().take(MAX_NAME_LENGTH).ifEmpty { old }

    /**
     * Repairs a list read from disk or a backup: the built-ins are always
     * there, ids are unique, and there are never more than [MAX].
     */
    fun sanitize(modes: List<LauncherMode>): List<LauncherMode> {
        val unique = modes.distinctBy { it.id }
        val missing = builtIns.filter { b -> unique.none { it.id == b.id } }
        val yours = (unique + missing).filterNot { it.builtIn }
        val keepYours = yours.take(MAX - BUILT_IN_IDS.size).mapTo(HashSet()) { it.id }
        return (unique + missing).filter { it.builtIn || it.id in keepYours }
    }
}

/**
 * Modes as text, for the settings file and backups. Tolerant on the way in:
 * unknown fields (from a newer version) are skipped, an accent that no longer
 * exists falls back to "same as look", and anything unreadable gives null so
 * the caller can rebuild the modes instead of crashing.
 */
object ModesJson {
    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val serializer = kotlinx.serialization.builtins.ListSerializer(LauncherMode.serializer())

    fun encode(modes: List<LauncherMode>): String = json.encodeToString(serializer, modes)

    fun decode(text: String?): List<LauncherMode>? {
        if (text.isNullOrBlank()) return null
        return try {
            Modes.sanitize(json.decodeFromString(serializer, text))
        } catch (_: kotlinx.serialization.SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
