package app.duenorth.launcher.feature.settings

import app.duenorth.launcher.data.settings.LauncherMode
import app.duenorth.launcher.data.settings.LauncherSettings
import app.duenorth.launcher.data.settings.ModeRoot
import app.duenorth.launcher.data.settings.Modes
import app.duenorth.launcher.feature.home.HomeRow

/**
 * settings › modes: your modes, one row each. Tap one and its options open
 * right there under it (one at a time), so every setting stays two taps from
 * home instead of needing a third screen:
 *
 *   YOUR MODES · 4 OF 6
 *   everyday                         on now · default · 7 rows
 *   workout                          5 rows · lime
 *     name ............ workout
 *     accent .......... ◉ ● ● ● … (+)   same as look, the swatches, custom
 *     scrolling text .. push · pull · legs
 *     default mode .... off
 *     switch to workout
 *     move earlier
 *     reset workout
 *   music                            opens to the music hub
 *   add a mode
 *
 * Rows, pins and quick access for a mode are in settings › home screen
 * (the "editing" line at its top), next to where they've always been.
 */
internal fun modeItems(
    s: LauncherSettings,
    options: ModeOptions,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = buildList {
    val words = "modes mode workout music everyday switch default"
    add(SettingItem.Label("modes_label", "your modes · ${s.modes.size} of ${Modes.MAX}"))
    s.modes.forEachIndexed { index, mode ->
        val open = mode.id == options.openId
        add(
            SettingItem.Action(
                "mode/${mode.id}", mode.name.ifBlank { "unnamed" }, modeSummary(s, mode),
                onClick = { options.onOpen(if (open) null else mode.id) },
                extraSearch = words,
            ),
        )
        if (open) addAll(openModeItems(s, mode, index, options, update))
    }
    if (Modes.canAdd(s.modes)) {
        add(
            SettingItem.Action(
                "mode_add", "add a mode", "starts as a copy of ${s.mode.name}",
                onClick = {
                    var added: String? = null
                    update { current ->
                        val (modes, id) = Modes.add(current.modes, current.mode)
                        added = id
                        current.copy(modes = modes)
                    }
                    added?.let(options.onOpen)
                },
                extraSearch = "$words new create custom",
            ),
        )
    } else {
        add(SettingItem.Info("mode_full", "six modes is the most", "delete one of yours to add another"))
    }
}

/** The options under an open mode. */
private fun openModeItems(
    s: LauncherSettings,
    mode: LauncherMode,
    index: Int,
    options: ModeOptions,
    update: ((LauncherSettings) -> LauncherSettings) -> Unit,
): List<SettingItem> = buildList {
    val id = mode.id
    fun edit(change: (LauncherMode) -> LauncherMode) = update { it.editMode(id, change) }

    add(
        SettingItem.TextEntry(
            key = "mode/$id/name", title = "name", sub = "what the picker calls it",
            value = mode.name, placeholder = "name this mode", maxLength = Modes.MAX_NAME_LENGTH,
            // Saved as you type; lowercase like everything else. Spaces are tidied when shown.
            onChange = { text -> edit { it.copy(name = text.lowercase()) } },
        ),
    )
    // The first swatch, "same as look", follows settings › look and shows which colour that is right now.
    add(
        SettingItem.Swatches(
            key = "mode/$id/accent", title = "accent",
            sub = mode.accent?.let { "${colourName(it)} · only in ${mode.name}" } ?: "same as look (${colourName(s.accent)})",
            options = listOf(SettingItem.Swatches.Swatch("same as look", s.accent, mode.accent == null) { edit { it.copy(accent = null) } }) +
                accentSwatches(mode.accent, s.customColors) { accent -> edit { it.copy(accent = accent) } },
            current = mode.accent ?: s.accent,
            onCustom = { accent -> edit { it.copy(accent = accent) } },
            onCustomDone = { accent -> update { it.rememberCustom(accent) } },
        ),
    )
    add(
        SettingItem.TextEntry(
            key = "mode/$id/marquee", title = "scrolling text",
            sub = if (mode.marqueeText == null) "empty: the same as look's" else "only in ${mode.name}",
            value = mode.marqueeText.orEmpty(), placeholder = "same as look", maxLength = MARQUEE_MAX_LENGTH,
            onChange = { text -> edit { it.copy(marqueeText = text.ifEmpty { null }) } },
        ),
    )
    // The built-ins keep what they're for; your own modes can open either way.
    if (!mode.builtIn) {
        add(
            SettingItem.Choice(
                key = "mode/$id/opens", title = "opens to",
                options = listOf(
                    SettingItem.Choice.Option("home", mode.opensTo == ModeRoot.Home) { edit { it.copy(opensTo = ModeRoot.Home) } },
                    SettingItem.Choice.Option("music hub", mode.opensTo == ModeRoot.Music) { edit { it.copy(opensTo = ModeRoot.Music) } },
                ),
            ),
        )
    }
    val isDefault = id == s.defaultModeId
    if (isDefault) {
        add(SettingItem.Locked("mode/$id/default", "default mode", "due north starts here after your phone restarts. pick another mode to change it"))
    } else {
        add(
            SettingItem.Toggle("mode/$id/default", "default mode", "start here after your phone restarts", on = false) {
                update { it.copy(defaultModeId = id) }
            },
        )
    }
    if (id != s.activeModeId) {
        add(
            SettingItem.Action("mode/$id/switch", "switch to ${mode.name}", "you'll see it when you go home", onClick = {
                update { it.copy(activeModeId = id) }
            }),
        )
    }
    if (index > 0) {
        add(SettingItem.Action("mode/$id/earlier", "move earlier", "in the picker", onClick = { update { it.copy(modes = Modes.moveEarlier(it.modes, id)) } }))
    }
    val original = Modes.original(id)
    if (original != null) {
        add(
            SettingItem.Action("mode/$id/reset", "reset ${mode.name}", "back to how it came: rows, pins, quick access, look", onClick = {
                edit { original }
            }),
        )
    } else {
        add(
            SettingItem.Action("mode/$id/delete", "delete ${mode.name}", "its rows and pins go with it", onClick = {
                options.onOpen(null)
                update { current ->
                    // Leaving the mode you're in (or your default) lands on your default (or everyday).
                    val default = if (current.defaultModeId == id) Modes.EVERYDAY else current.defaultModeId
                    current.copy(
                        modes = Modes.delete(current.modes, id),
                        defaultModeId = default,
                        activeModeId = if (current.activeModeId == id) default else current.activeModeId,
                    )
                }
            }),
        )
    }
}

/** The accent line under a mode's name: "on now · default · 5 of 7 rows · lime". */
internal fun modeSummary(s: LauncherSettings, mode: LauncherMode): String = listOfNotNull(
    "on now".takeIf { mode.id == s.activeModeId },
    "default".takeIf { mode.id == s.defaultModeId },
    if (mode.opensTo == ModeRoot.Music) {
        "opens to the music hub"
    } else {
        HomeRow.visible(mode).size.let { "$it rows" }
    },
    mode.pinnedApps.size.takeIf { it > 0 && mode.opensTo == ModeRoot.Home }?.let { "$it pinned" },
    mode.accent?.let(::colourName),
).joinToString(" · ")
