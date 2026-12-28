package app.duenorth.launcher.data.settings

import android.content.ContentResolver
import android.net.Uri
import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import java.io.IOException
import java.io.StringReader
import java.io.StringWriter
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * settings › about › backup layout: saves settings to a small text file the
 * user picks (Google Drive, Downloads, a USB stick…), and reads one back.
 *
 * It uses the Storage Access Framework: the system file picker hands us a
 * `content://` Uri for just that one file. No storage permission is needed,
 * and we can't see any other file.
 */
class SettingsBackup(private val contentResolver: ContentResolver) {

    suspend fun write(uri: Uri, settings: LauncherSettings): Boolean = withContext(Dispatchers.IO) {
        try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(SettingsCodec.encode(settings).toByteArray()) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** Null if the file can't be read or isn't a Due North backup. */
    suspend fun read(uri: Uri): LauncherSettings? = withContext(Dispatchers.IO) {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                // A real backup is a few hundred bytes; refuse anything huge.
                val bytes = stream.readNBytes(MAX_BYTES)
                SettingsCodec.decode(bytes.decodeToString())
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024
    }
}

/**
 * Turns settings into text and back. Pure Kotlin + java.util.Properties
 * (plain `key=value` lines), so it's unit-tested on the JVM: see SettingsCodecTest.
 *
 *   # due north backup
 *   format=1
 *   theme_mode=Dark
 *   accent=Orange
 *   …
 */
object SettingsCodec {
    /** 2: modes. A format 1 file (from before modes) still restores: its home becomes everyday. */
    private const val FORMAT = "2"

    fun encode(s: LauncherSettings): String {
        val props = Properties().apply {
            setProperty("format", FORMAT)
            setProperty("theme_mode", s.themeMode.name)
            setProperty("accent", s.accent.key)
            setProperty("icon_color", s.iconColor.key)
            setProperty("custom_colors", CustomColors.encode(s.customColors))
            setProperty("glow_drift", s.glowDrift.toString())
            setProperty("album_art_background", s.albumArtBackground.toString())
            setProperty("glass", s.glass.name)
            setProperty("show_status_lines", s.showStatusLines.toString())
            setProperty("show_ghost_word", s.showGhostWord.toString())
            setProperty("marquee_text", s.marqueeText)
            setProperty("show_glow", s.showGlow.toString())
            setProperty("matrix_text", s.matrixText.toString())
            setProperty("messaging_apps", SavedList.encode(s.messagingApps))
            setProperty("hidden_apps", SavedList.encode(s.hiddenApps))
            setProperty("modes", ModesJson.encode(s.modes))
            setProperty("active_mode", s.activeModeId)
            setProperty("default_mode", s.defaultModeId)
            setProperty("music_on_home", s.musicOnHome.toString())
            setProperty("online_album_art", s.onlineAlbumArt.toString())
            setProperty("online_lyrics", s.onlineLyrics.toString())
            setProperty("plex_offline", s.plexOffline.toString())
            setProperty("download_limit_gb", s.downloadLimitGb.toString())
            setProperty("text_size", s.textSize.name)
            setProperty("reduce_motion", s.reduceMotion.toString())
            setProperty("hand", s.hand.name)
            setProperty("high_contrast", s.highContrast.toString())
        }
        return StringWriter().also { props.store(it, "due north backup") }.toString()
    }

    /** Unknown or missing values fall back to defaults; a file without `format` is rejected. */
    fun decode(text: String): LauncherSettings? {
        val props = Properties()
        try {
            props.load(StringReader(text))
        } catch (_: IllegalArgumentException) {
            return null // malformed escape sequences
        }
        if (props.getProperty("format") == null) return null
        val d = LauncherSettings()
        fun bool(key: String, default: Boolean) = props.getProperty(key)?.toBooleanStrictOrNull() ?: default
        // Format 1 had no modes: build them from its home, like an app update does.
        val saved = ModesJson.decode(props.getProperty("modes"))
        val modes = if (saved == null) {
            Modes.fromLegacy(
                hiddenHomeRows = SavedList.decode(props.getProperty("hidden_home_rows")).toSet(),
                pinnedApps = SavedList.decode(props.getProperty("pinned_apps")),
                quickAccess = SavedList.decode(props.getProperty("arrow_shortcuts")),
                quickAccessOn = bool("arrow_shortcuts_on", true),
                musicShortcuts = SavedList.decode(props.getProperty("music_shortcuts")),
                musicOnly = bool("music_only", false),
            )
        } else {
            Modes.Migrated(saved, props.getProperty("active_mode") ?: d.activeModeId, props.getProperty("default_mode") ?: d.defaultModeId)
        }
        return LauncherSettings(
            themeMode = enumOr(props.getProperty("theme_mode"), d.themeMode),
            accent = AccentColor.fromKey(props.getProperty("accent")) ?: d.accent,
            iconColor = IconColor.fromKey(props.getProperty("icon_color")) ?: d.iconColor,
            customColors = CustomColors.decode(props.getProperty("custom_colors")),
            glowDrift = bool("glow_drift", d.glowDrift),
            albumArtBackground = bool("album_art_background", d.albumArtBackground),
            glass = enumOr(props.getProperty("glass"), d.glass),
            showStatusLines = bool("show_status_lines", d.showStatusLines),
            showGhostWord = bool("show_ghost_word", d.showGhostWord),
            marqueeText = props.getProperty("marquee_text") ?: d.marqueeText,
            showGlow = bool("show_glow", d.showGlow),
            matrixText = bool("matrix_text", d.matrixText),
            messagingApps = SavedList.decode(props.getProperty("messaging_apps")),
            hiddenApps = SavedList.decode(props.getProperty("hidden_apps")),
            modes = modes.modes,
            activeModeId = Modes.find(modes.modes, modes.activeId).id,
            defaultModeId = Modes.find(modes.modes, modes.defaultId).id,
            musicOnHome = bool("music_on_home", d.musicOnHome),
            onlineAlbumArt = bool("online_album_art", d.onlineAlbumArt),
            onlineLyrics = bool("online_lyrics", d.onlineLyrics),
            plexOffline = bool("plex_offline", d.plexOffline),
            downloadLimitGb = props.getProperty("download_limit_gb")?.toIntOrNull()?.coerceAtLeast(0) ?: d.downloadLimitGb,
            textSize = enumOr(props.getProperty("text_size"), d.textSize),
            reduceMotion = bool("reduce_motion", d.reduceMotion),
            hand = enumOr(props.getProperty("hand"), d.hand),
            highContrast = bool("high_contrast", d.highContrast),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
