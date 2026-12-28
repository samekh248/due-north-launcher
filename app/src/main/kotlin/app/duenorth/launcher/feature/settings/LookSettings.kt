package app.duenorth.launcher.feature.settings

import app.duenorth.launcher.core.designsystem.AccentColor
import app.duenorth.launcher.core.designsystem.IconColor
import app.duenorth.launcher.data.settings.CustomColors
import app.duenorth.launcher.data.settings.GlassStrength
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.ThemeMode

/*
 * settings › look, in five sections. Each section is a small-caps label with
 * clear space above it; the rows under it are the settings in that group.
 *
 *   THEME
 *   mode ............ system  dark  light
 *   glass ........... clear  frosted  solid
 *   ─────
 *   COLOUR
 *   accent .......... ◉ ● ● ● ● ● ● ●  (+)
 *   icons ........... ◉ ● ● ● ● ● ● ● ●  (+)
 *   ♪ ☎ ✉ ◎ ▦ ⚙     (preview, in the icon colour)
 *   ─────
 *   BACKGROUND
 *   background image, background glow, glow drift, album art behind the glass
 *   ─────
 *   TITLE
 *   ghost word, scrolling text
 *   ─────
 *   WORDS ON HOME
 *   matrix text
 */
internal fun lookItems(s: LauncherSettings, actions: SettingsActions, backgroundStatus: String?): List<SettingItem> {
    val update = actions::update
    fun toggle(key: String, title: String, sub: String, on: Boolean, flip: (LauncherSettings) -> LauncherSettings) =
        SettingItem.Toggle(key, title, sub, on) { update(flip) }
    return listOfNotNull(
        SettingItem.Label("theme_label", "theme"),
        SettingItem.Choice(
            key = "mode",
            title = "mode",
            options = ThemeMode.entries.map { mode ->
                SettingItem.Choice.Option(mode.label, mode == s.themeMode) { update { it.copy(themeMode = mode) } }
            },
        ),
        SettingItem.Choice(
            key = "glass",
            title = "glass",
            options = GlassStrength.entries.map { strength ->
                SettingItem.Choice.Option(strength.label, strength == s.glass) { update { it.copy(glass = strength) } }
            },
        ),
        SettingItem.Label("colour_label", "colour"),
        SettingItem.Swatches(
            key = "accent",
            title = "accent",
            sub = s.mode.accent?.let { "${colourName(s.accent)} · ${s.mode.name} uses its own (${colourName(it)})" }
                ?: "${colourName(s.accent)} · applies instantly",
            options = accentSwatches(s.accent, s.customColors) { accent -> update { it.copy(accent = accent) } },
            current = s.accent,
            onCustom = { accent -> update { it.copy(accent = accent) } },
            onCustomDone = { accent -> update { it.rememberCustom(accent) } },
        ),
        // Home's icons: neutral (the spec's look), a swatch, or your own colour.
        SettingItem.Swatches(
            key = "icon_color",
            title = "icons",
            sub = "${s.iconColor.shade?.let(::colourName) ?: "neutral"} · home and quick access",
            options = iconSwatches(s.iconColor, s.customColors) { color -> update { it.copy(iconColor = color) } },
            current = s.iconColor.shade,
            onCustom = { accent -> update { it.copy(iconColor = IconColor(accent)) } },
            onCustomDone = { accent -> update { it.rememberCustom(accent) } },
        ),
        SettingItem.IconPreview("icon_preview", "how home's icons look"),
        SettingItem.Label("background_label", "background"),
        SettingItem.Action(
            "background", "background image",
            backgroundStatus ?: if (s.backgroundImage != 0L) "your photo · tap to change" else "glows only · tap to pick a photo",
            actions::chooseBackground,
        ),
        if (s.backgroundImage != 0L) {
            SettingItem.Action("background_clear", "use glows only", "remove your photo", actions::clearBackground)
        } else {
            null
        },
        toggle("glow", "background glow", "soft accent light behind the glass", s.showGlow) {
            it.copy(showGlow = !it.showGlow)
        },
        toggle("glow_drift", "glow drift", "the background drifts slowly and follows the tilt of your phone", s.glowDrift) {
            it.copy(glowDrift = !it.glowDrift)
        },
        toggle(
            "album_art_background",
            "album art behind the glass",
            "while music plays, its cover replaces the background",
            s.albumArtBackground,
        ) {
            it.copy(albumArtBackground = !it.albumArtBackground)
        },
        SettingItem.Label("title_label", "title"),
        toggle("ghost_word", "ghost word", "faint day name behind the title", s.showGhostWord) {
            it.copy(showGhostWord = !it.showGhostWord)
        },
        SettingItem.TextEntry(
            key = "marquee_text",
            title = "scrolling text",
            sub = if (s.mode.marqueeText != null) "${s.mode.name} has its own text (settings › modes)"
            else "your words glide slowly across the top of home, just above the day",
            value = s.marqueeText,
            placeholder = "type something",
            maxLength = MARQUEE_MAX_LENGTH,
            onChange = { text -> update { it.copy(marqueeText = text) } },
            extraSearch = "marquee ticker message custom words",
        ),
        SettingItem.Label("words_label", "words on home"),
        SettingItem.Toggle(
            key = "matrix_text",
            title = "matrix text",
            sub = if (s.reduceMotion) "resting while reduce motion is on (settings › accessibility)"
            else "home's words arrive in an alien script, then turn into letters",
            on = s.matrixText,
            extraSearch = "decode scramble animation code",
            onFlip = { update { it.copy(matrixText = !it.matrixText) } },
        ),
    )
}

/** "orange", or "custom #3a7bff" for one you made. */
internal fun colourName(accent: AccentColor): String = if (accent.isCustom) "custom ${accent.label}" else accent.label

/** Adds [accent] to "your colours" (newest first). Presets are left out. */
internal fun LauncherSettings.rememberCustom(accent: AccentColor): LauncherSettings =
    copy(customColors = CustomColors.remember(customColors, accent))

/**
 * The swatches for an accent: the eight presets, then your colours.
 * [selected] null means none is picked (a mode using "same as look").
 */
internal fun accentSwatches(
    selected: AccentColor?,
    yours: List<String>,
    onPick: (AccentColor) -> Unit,
): List<SettingItem.Swatches.Swatch> = (AccentColor.presets + CustomColors.swatches(yours)).map { accent ->
    SettingItem.Swatches.Swatch(accent.label, accent, accent == selected) { onPick(accent) }
}

/** Neutral, the eight presets, then your colours. */
private fun iconSwatches(
    selected: IconColor,
    yours: List<String>,
    onPick: (IconColor) -> Unit,
): List<SettingItem.Swatches.Swatch> = (IconColor.presets + CustomColors.swatches(yours).map(::IconColor)).map { color ->
    SettingItem.Swatches.Swatch(color.label, color.shade, color == selected) { onPick(color) }
}
