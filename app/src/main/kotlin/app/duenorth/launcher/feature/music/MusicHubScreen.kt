package app.duenorth.launcher.feature.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import app.duenorth.launcher.core.designsystem.components.BottomStrip
import app.duenorth.launcher.core.designsystem.components.ToggleSwitch
import app.duenorth.launcher.data.settings.Hand
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.duenorth.launcher.appContainer
import app.duenorth.launcher.core.designsystem.DueNorthLayout
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.MusicLayout
import app.duenorth.launcher.core.designsystem.MusicMotion
import app.duenorth.launcher.core.designsystem.components.ListRow
import app.duenorth.launcher.core.designsystem.components.ToggleRow
import app.duenorth.launcher.data.music.plex.PlexPlaylist
import app.duenorth.launcher.data.music.plex.PlexState
import app.duenorth.launcher.core.designsystem.components.SectionLabel
import app.duenorth.launcher.core.designsystem.entrance
import app.duenorth.launcher.core.designsystem.icons.MusicIcons
import app.duenorth.launcher.core.designsystem.jumpLetter
import app.duenorth.launcher.core.designsystem.pivot
import app.duenorth.launcher.core.designsystem.rememberEntrance
import app.duenorth.launcher.core.designsystem.tileName
import app.duenorth.launcher.data.music.library.Album
import app.duenorth.launcher.data.music.library.LetterSection
import app.duenorth.launcher.data.music.library.LibraryState
import app.duenorth.launcher.data.music.library.MusicLibrary
import app.duenorth.launcher.data.music.library.PlayHistory
import app.duenorth.launcher.data.music.library.formatLongDuration
import app.duenorth.launcher.data.music.library.songCount
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The hub's sections, in swipe order. Their labels are the pivot words and the ghost word. */
enum class MusicPivot(val label: String) { Home("home"), Artists("artists"), Albums("albums"), Songs("songs"), Playlists("playlists") }

/**
 * The music hub: big pivot words you swipe between, the library underneath,
 * and the mini player at the bottom.
 *
 *   music                      ← shell title; slides left a step per pivot
 *   home  artists  albums …    ← pivot words: the current one bright, the row
 *   ─────────────────────────     follows your finger as you swipe
 *   [ list for the pivot ]
 *   ──── mini player ────
 *
 * [pivot] is owned by DueNorthApp so the shell's ghost word and title
 * parallax can follow it.
 */
@Composable
fun MusicHubScreen(
    pivot: Int,
    onPivotChange: (Int) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (id: String, name: String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val libraryState by container.musicLibrary.state.collectAsStateWithLifecycle()
    val player by container.musicPlayer.state.collectAsStateWithLifecycle()

    // Coming back from Android settings (or the permission dialog): look again.
    LifecycleResumeEffect(Unit) {
        container.musicLibrary.recheckAccess()
        onPauseOrDispose { }
    }

    when (val state = libraryState) {
        is LibraryState.NeedsSource -> MusicFirstRun(accessLost = state.accessLost, modifier = modifier)
        LibraryState.Loading -> MusicMessage("reading your music…", modifier)
        is LibraryState.Ready ->
            if (state.library.isEmpty) {
                val offline = container.settingsRepository.settings.collectAsStateWithLifecycle().value?.plexOffline == true
                MusicMessage(
                    if (offline) "plex offline mode is on and nothing is downloaded yet. switch it off in settings › music."
                    else "no songs found yet. copy some music onto the phone and it shows up here by itself.",
                    modifier,
                )
            } else {
                // One-handed: offline mode lives in the bottom strip, beside the gear and arrow.
                val plex by container.plex.state.collectAsStateWithLifecycle()
                if (plex is PlexState.SignedIn && DueNorthTheme.hand.oneHanded) {
                    BottomStrip { OfflineStripSwitch() }
                }
                Column(modifier.fillMaxSize()) {
                    Hub(state.library, player.current?.id, pivot, onPivotChange, onOpenAlbum, onOpenArtist, onOpenPlaylist, onOpenDownloads, Modifier.weight(1f))
                    MiniPlayer(
                        state = player,
                        onOpen = onOpenNowPlaying,
                        onToggle = container.musicPlayer::togglePlayPause,
                        modifier = Modifier.padding(horizontal = DueNorthLayout.ContentPadding),
                    )
                }
            }
    }
}

/**
 * Offline mode, signed in to Plex, so you can switch to "downloaded songs
 * only" before you lose signal. Where it sits depends on where the buttons are:
 *
 *   one-handed: in the bottom strip, beside the gear and the arrow
 *
 *     ──── mini player ────
 *     offline ( ●)  ⚙ (→)
 *
 *   two-handed: the arrow is up top, so there's no bottom strip; it's the
 *   first row of music home instead ([OfflineModeRow]).
 *
 * Without Plex every song is on the phone already, so there's nothing to switch.
 */
@Composable
private fun OfflineModeRow(modifier: Modifier = Modifier) {
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val offline = settings?.plexOffline == true
    ToggleRow(
        title = "offline mode",
        sub = if (offline) "only downloaded songs" else "streaming from plex",
        on = offline,
        onClick = { container.settingsRepository.update { it.copy(plexOffline = !it.plexOffline) } },
        modifier = modifier,
    )
}

/**
 * The compact offline switch for the one-handed bottom strip: the word and
 * the switch, one 60dp tap target. It hugs the gear/arrow side of the strip.
 */
@Composable
private fun OfflineStripSwitch() {
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val offline = settings?.plexOffline == true
    val hand = DueNorthTheme.hand
    // The strip is mirrored for the right hand; text and switch should still read
    // "offline ( ●)" left to right, so lay this part out left to right and place it
    // with absolute alignment: next to the arrow's side of the screen.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.fillMaxSize(),
            contentAlignment = if (hand == Hand.Left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight,
        ) {
            Row(
                Modifier
                    .height(DueNorthLayout.TapTarget)
                    .clickable(onClickLabel = "change offline mode", role = Role.Switch) {
                        container.settingsRepository.update { it.copy(plexOffline = !it.plexOffline) }
                    }
                    // TalkBack reads it as one switch: "offline mode, on".
                    .semantics(mergeDescendants = true) {
                        contentDescription = "offline mode"
                        stateDescription = if (offline) "on" else "off"
                    }
                    .padding(horizontal = DueNorthLayout.RowInset),
                horizontalArrangement = Arrangement.spacedBy(DueNorthLayout.IconGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("offline", style = DueNorthTheme.type.itemNameSmall, color = DueNorthTheme.colors.text, maxLines = 1)
                ToggleSwitch(on = offline)
            }
        }
    }
}

@Composable
private fun Hub(
    library: MusicLibrary,
    /** Only the playing song's id, so the hub skips redrawing on play/pause and position changes. */
    currentSongId: String?,
    pivot: Int,
    onPivotChange: (Int) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (id: String, name: String) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier,
) {
    val musicPlayer = appContainer().musicPlayer
    // One menu state for the whole hub: press and hold any song or album.
    val menus = rememberMusicMenus()
    val pivots = MusicPivot.entries
    val pager = rememberPagerState(initialPage = pivot) { pivots.size }
    val scope = rememberCoroutineScope()
    val fullMotion = DueNorthTheme.motion.fullMotion

    // Two-way sync between the pager and [pivot] (owned by DueNorthApp):
    //
    //   you swipe          pager ──▶ pivot     (the shell's ghost word follows)
    //   Home button        pivot ──▶ pager     (pivot set to music home)
    //
    // Coming back to the hub (from an album, say), the pager restores the page it
    // was on. If the Home button changed [pivot] meanwhile, [pivot] must win:
    // so the pager's first page is never reported back (it would undo the Home
    // button), and a page that doesn't match [pivot] jumps there straight away.
    //
    // While the pager glides to [pivot] for the Home button, the pages it passes on
    // the way aren't reported ([steering]). Reporting them (songs → home passes
    // artists) changed [pivot] mid-glide, which restarted the effect below and
    // stopped the glide on artists.
    val reportPivot by rememberUpdatedState(onPivotChange)
    var steering by remember { mutableStateOf(false) }
    LaunchedEffect(pager) {
        // Report the page as it is now (a late-arriving value from mid-glide could be stale).
        snapshotFlow { pager.currentPage }.drop(1).collect { if (!steering) reportPivot(pager.currentPage) }
    }
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(pivot) {
        if (pager.currentPage != pivot && !pager.isScrollInProgress) {
            steering = true
            try {
                // Just arrived: snap (the screen is still rising in). Already here: glide.
                if (fullMotion && arrived) pager.animateScrollToPage(pivot) else pager.scrollToPage(pivot)
            } finally {
                steering = false
            }
        }
        arrived = true
    }

    // The jump grid (A–Z) is open for this list, or null.
    var jumpFor by rememberSaveable { mutableStateOf<MusicPivot?>(null) }
    val artistList = rememberLazyListState()
    val songList = rememberLazyListState()

    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            PivotHeaders(pager, pivots) { page ->
                scope.launch { if (fullMotion) pager.animateScrollToPage(page) else pager.scrollToPage(page) }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                // Pages next door are composed ahead of time, so a swipe never waits.
                beyondViewportPageCount = 1,
            ) { page ->
                when (pivots[page]) {
                    MusicPivot.Home -> HomePage(library, menus, onOpenAlbum, onOpenArtist, onOpenPlaylist)
                    MusicPivot.Artists -> ArtistsPage(library, artistList, menus, onOpenArtist, onJump = { jumpFor = MusicPivot.Artists })
                    MusicPivot.Albums -> AlbumsPage(library.albums, menus, onOpenAlbum, onOpenArtist)
                    MusicPivot.Songs -> SongsPage(library, currentSongId, songList, menus, onOpenAlbum, onOpenArtist, onJump = { jumpFor = MusicPivot.Songs }) { index ->
                        musicPlayer.play(library.songs, index)
                    }
                    MusicPivot.Playlists -> PlaylistsPage(library, onOpenPlaylist, onOpenDownloads)
                }
            }
        }

        val sections: List<LetterSection<*>> = when (jumpFor) {
            MusicPivot.Artists -> library.artistSections
            MusicPivot.Songs -> library.songSections
            else -> emptyList()
        }
        JumpGrid(
            visible = jumpFor != null,
            available = sections.map { it.letter }.toSet(),
            onPick = { letter ->
                val list = if (jumpFor == MusicPivot.Artists) artistList else songList
                val index = headerIndex(sections, letter)
                jumpFor = null
                scope.launch { list.scrollToItem(index) }
            },
            onDismiss = { jumpFor = null },
        )
        MusicMenuHost(menus)
    }
}

/**
 * The pivot words. The row slides so the current word sits at the left
 * edge, and it follows the pager continuously while your finger drags.
 * (Only graphicsLayer reads the scroll position: dragging redraws, never
 * re-composes.)
 *
 * The words wrap round, like a panorama: after the last one the first ones
 * come again, so every section is always in sight and one tap away.
 *
 *   on home        home  artists  albums  songs  playlists
 *   on playlists   playlists  home  artists  albums …     ← the repeat
 */
@Composable
private fun PivotHeaders(pager: PagerState, pivots: List<MusicPivot>, onPick: (Int) -> Unit) {
    val colors = DueNorthTheme.colors
    // Right-handed mode mirrors the layout (right to left): the row starts at the right
    // edge and the words run leftwards, so "slide to the current word" goes the other way.
    //
    //   left to right   |home  artists  albums …          slides left  (−x)
    //   right to left    … albums  artists  home|         slides right (+x)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // How far each word starts from the row's start edge (left, or right when mirrored).
    val starts = remember { mutableStateListOf<Float>().apply { repeat(pivots.size) { add(0f) } } }
    Box(
        Modifier
            .fillMaxWidth()
            .height(MusicLayout.PivotRowHeight)
            .padding(start = DueNorthLayout.ContentPadding),
    ) {
        Row(
            // unbounded: every word is measured at its full width, even the ones past the
            // screen edge, so each has a real position to slide to (and to tap).
            Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .graphicsLayer {
                val page = pager.currentPage
                val fraction = pager.currentPageOffsetFraction
                val from = starts.getOrElse(page) { 0f }
                val toPage = (page + if (fraction >= 0) 1 else -1).coerceIn(0, pivots.lastIndex)
                val to = starts.getOrElse(toPage) { from }
                val shift = from + (to - from) * kotlin.math.abs(fraction)
                translationX = if (rtl) shift else -shift
            },
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.PivotGap),
        ) {
            pivots.forEachIndexed { index, p ->
                val selected = pager.currentPage == index
                Text(
                    text = p.label,
                    style = DueNorthTheme.type.pivot,
                    color = if (selected) colors.text else colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .onGloballyPositioned {
                            val left = it.positionInParent().x
                            val rowWidth = it.parentLayoutCoordinates?.size?.width ?: 0
                            // Mirrored: measure from the row's right edge to the word's right edge.
                            starts[index] = if (rtl) rowWidth - (left + it.size.width) else left
                        }
                        .clickable(onClickLabel = "show ${p.label}", role = Role.Tab) { onPick(index) },
                )
            }
            // The repeat: the same words again, after the last. Never the current one
            // (that's always the first copy), so they're all in the dimmer colour.
            pivots.forEachIndexed { index, p ->
                Text(
                    text = p.label,
                    style = DueNorthTheme.type.pivot,
                    color = colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable(onClickLabel = "show ${p.label}", role = Role.Tab) { onPick(index) },
                )
            }
        }
    }
}

// ── Pages ───────────────────────────────────────────────────────────────────

/**
 * Music home: the hub's first section, and where the Home button lands in
 * music only mode. What you'd most likely want next, most personal first:
 *
 *   shuffle everything             1,203 songs · 82 h of music
 *   PLAYED LATELY     [▢][▢][▢] →   albums you've played from, newest first
 *   YOUR PLAYLISTS    road trip     the ones you play from most
 *                     focus
 *   ON REPEAT         song · artist your most played songs
 *   RECENTLY ADDED    [▢][▢][▢] →
 *   NEWEST SONGS      song · artist
 *
 * Sections you have nothing for yet (no plays, no playlists) stay out of the way.
 */
@Composable
private fun HomePage(
    library: MusicLibrary,
    menus: MusicMenus,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (id: String, name: String) -> Unit,
) {
    val container = appContainer()
    val musicPlayer = container.musicPlayer
    val entrance = rememberEntrance()
    val newest = library.newestSongs
    val plays by container.playHistory.plays.collectAsStateWithLifecycle()
    val playlists by container.playlists.playlists.collectAsStateWithLifecycle()
    val plexPlaylists by container.plex.playlists.collectAsStateWithLifecycle()
    val playedLately = remember(library, plays) { PlayHistory.albumsPlayedLately(plays, library) }
    val onRepeat = remember(library, plays) { PlayHistory.mostPlayed(plays, library, limit = HOME_ON_REPEAT) }
    // Your playlists and Plex's, ranked by how much you play from them: (id, name, songs).
    val usedPlaylists = remember(library, plays, playlists, plexPlaylists) {
        val all = playlists.map { Triple(it.id, it.name, it.songs(library)) } +
            plexPlaylists.map { Triple(it.id, it.name, container.plex.playlistSongs(it, library)) }
        // Offline mode: a playlist with nothing downloaded has nothing to play, so it isn't offered.
        val ranked = PlayHistory.playlistsUsedMost(all.map { (id, _, songs) -> id to songs.map { it.id } }, plays, limit = HOME_PLAYLISTS)
        ranked.mapNotNull { id -> all.firstOrNull { it.first == id } }.filter { it.third.isNotEmpty() }
    }
    val plex by container.plex.state.collectAsStateWithLifecycle()
    // One-handed, offline mode is in the bottom strip instead (see OfflineStripSwitch).
    val oneHanded = DueNorthTheme.hand.oneHanded
    LazyColumn(contentPadding = listPadding()) {
        if (plex is PlexState.SignedIn && !oneHanded) {
            item(key = "offline") { OfflineModeRow(Modifier.entrance(entrance, 0)) }
        }
        item(key = "shuffle") {
            ListRow(
                name = "shuffle everything",
                icon = MusicIcons.Shuffle,
                status = "${songCount(library.songs.size)} · ${formatLongDuration(library.totalDurationMs)} of music",
                onClick = { musicPlayer.play(library.songs, shuffle = true) },
                modifier = Modifier.entrance(entrance, 0),
            )
        }
        if (playedLately.isNotEmpty()) {
            item(key = "lately-label") { SectionLabel("played lately", Modifier.entrance(entrance, 1)) }
            item(key = "lately") {
                AlbumStrip(playedLately, "lately", menus, onOpenAlbum, onOpenArtist, Modifier.entrance(entrance, 1))
            }
        }
        if (usedPlaylists.isNotEmpty()) {
            item(key = "playlists-label") { SectionLabel("your playlists", Modifier.entrance(entrance, 2)) }
            items(usedPlaylists.size, key = { "pl-${usedPlaylists[it].first}" }) { i ->
                val (id, name, songs) = usedPlaylists[i]
                ListRow(
                    name = name.lowercase(),
                    icon = if (id.startsWith(PlexPlaylist.ID_PREFIX)) MusicIcons.Server else MusicIcons.Playlist,
                    status = songCount(songs.size),
                    onClick = { onOpenPlaylist(id, name) },
                    modifier = Modifier.entrance(entrance, 2),
                )
            }
        }
        if (onRepeat.isNotEmpty()) {
            item(key = "repeat-label") { SectionLabel("on repeat", Modifier.entrance(entrance, 3)) }
            items(onRepeat.size, key = { "rep-${onRepeat[it].id}" }) { i ->
                val song = onRepeat[i]
                Box {
                    SongRow(
                        song = song,
                        isCurrent = false,
                        showArt = true,
                        onClick = { musicPlayer.play(onRepeat, i) },
                        onLongClick = { menus.openFor = "rep-${song.id}" },
                        modifier = Modifier.entrance(entrance, 3),
                    )
                    if (menus.openFor == "rep-${song.id}") SongMenu(song, menus, onOpenAlbum, onOpenArtist)
                }
            }
        }
        item(key = "added-label") { SectionLabel("recently added", Modifier.entrance(entrance, 4)) }
        item(key = "added") {
            AlbumStrip(library.recentlyAdded, "added", menus, onOpenAlbum, onOpenArtist, Modifier.entrance(entrance, 4))
        }
        item(key = "newest-label") { SectionLabel("newest songs", Modifier.entrance(entrance, 5)) }
        items(newest.size, key = { "new-${newest[it].id}" }) { i ->
            val song = newest[i]
            Box {
                SongRow(
                    song = song,
                    isCurrent = false,
                    showArt = true,
                    onClick = { musicPlayer.play(newest, i) },
                    onLongClick = { menus.openFor = "new-${song.id}" },
                    modifier = Modifier.entrance(entrance, 6 + i),
                )
                if (menus.openFor == "new-${song.id}") SongMenu(song, menus, onOpenAlbum, onOpenArtist)
            }
        }
    }
}

/** How many of your playlists and most played songs music home shows. */
private const val HOME_PLAYLISTS = 4
private const val HOME_ON_REPEAT = 5

@Composable
private fun ArtistsPage(library: MusicLibrary, state: LazyListState, menus: MusicMenus, onOpenArtist: (String) -> Unit, onJump: () -> Unit) {
    val entrance = rememberEntrance()
    LazyColumn(state = state, contentPadding = listPadding()) {
        // One header item per letter, then that letter's artists. items() only
        // builds the rows on screen, however many artists there are.
        var headerRow = 0
        library.artistSections.forEach { section ->
            val firstRow = headerRow + 1
            item(key = "h-${section.letter}", contentType = "letter") {
                LetterTile(section.letter, onJump, Modifier.entrance(entrance, firstRow - 1))
            }
            itemsIndexed(section.items, key = { _, artist -> "a-${artist.name}" }, contentType = { _, _ -> "artist" }) { i, artist ->
                Box {
                    ListRow(
                        name = artist.name.lowercase(),
                        status = artistStatus(artist.albums.size, artist.songs.size),
                        onClick = { onOpenArtist(artist.name) },
                        onLongClick = { menus.openFor = "artist-${artist.name}" },
                        onLongClickLabel = "more options",
                        modifier = Modifier.entrance(entrance, firstRow + i),
                    )
                    if (menus.openFor == "artist-${artist.name}") ArtistMenu(artist, menus)
                }
            }
            headerRow = firstRow + section.items.size
        }
    }
}

/** A sideways row of album tiles. Hold one for its menu. [keyPrefix] keeps two strips' menus apart. */
@Composable
private fun AlbumStrip(
    albums: List<Album>,
    keyPrefix: String,
    menus: MusicMenus,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.StripGap),
        contentPadding = PaddingValues(horizontal = DueNorthLayout.RowInset, vertical = MusicLayout.StripPaddingY),
        modifier = modifier,
    ) {
        items(albums, key = { it.id }) { album ->
            val key = "$keyPrefix-${album.id}"
            Box {
                AlbumTile(album, MusicLayout.ArtSmall, onClick = { onOpenAlbum(album) }, onLongClick = { menus.openFor = key })
                if (menus.openFor == key) AlbumMenu(album, menus, onOpenArtist)
            }
        }
    }
}

@Composable
private fun AlbumsPage(albums: List<Album>, menus: MusicMenus, onOpenAlbum: (Album) -> Unit, onOpenArtist: (String) -> Unit) {
    val entrance = rememberEntrance()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = listPadding(),
        horizontalArrangement = Arrangement.spacedBy(MusicLayout.GridGapX),
        verticalArrangement = Arrangement.spacedBy(MusicLayout.GridGapY),
    ) {
        itemsIndexed(albums, key = { _, album -> album.id }) { index, album ->
            Box {
                AlbumTile(
                    album = album,
                    artSize = null,
                    onClick = { onOpenAlbum(album) },
                    onLongClick = { menus.openFor = album.id },
                    modifier = Modifier.entrance(entrance, index),
                )
                if (menus.openFor == album.id) AlbumMenu(album, menus, onOpenArtist)
            }
        }
    }
}

@Composable
private fun SongsPage(
    library: MusicLibrary,
    currentSongId: String?,
    state: LazyListState,
    menus: MusicMenus,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (String) -> Unit,
    onJump: () -> Unit,
    onPlay: (Int) -> Unit,
) {
    val entrance = rememberEntrance()
    LazyColumn(state = state, contentPadding = listPadding()) {
        // Same shape as the artists page: a letter, then its songs. With a big
        // library that's tens of thousands of rows, so they're described with
        // items() (built only when they scroll into view), never one by one.
        var headerRow = 0
        library.songSections.forEach { section ->
            val firstRow = headerRow + 1
            item(key = "h-${section.letter}", contentType = "letter") {
                LetterTile(section.letter, onJump, Modifier.entrance(entrance, firstRow - 1))
            }
            itemsIndexed(section.items, key = { _, song -> "s-${song.id}" }, contentType = { _, _ -> "song" }) { i, song ->
                Box {
                    SongRow(
                        song = song,
                        isCurrent = currentSongId == song.id,
                        // Its place in library.songs, for "play from here".
                        onClick = { onPlay(library.indexOf(song.id).coerceAtLeast(0)) },
                        onLongClick = { menus.openFor = "s-${song.id}" },
                        modifier = Modifier.entrance(entrance, firstRow + i),
                    )
                    if (menus.openFor == "s-${song.id}") SongMenu(song, menus, onOpenAlbum, onOpenArtist)
                }
            }
            headerRow = firstRow + section.items.size
        }
    }
}

/** Art with the album name and artist under it. [artSize] null = fill the grid cell. */
@Composable
fun AlbumTile(
    album: Album,
    artSize: androidx.compose.ui.unit.Dp?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = DueNorthTheme.colors
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .then(if (artSize != null) Modifier.width(artSize) else Modifier.fillMaxWidth())
            .combinedClickable(
                onClickLabel = "open album",
                role = Role.Button,
                onLongClickLabel = "more options",
                onLongClick = onLongClick?.let { open -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); open() } },
                onClick = onClick,
            ),
    ) {
        AlbumArt(
            album.artworkKey,
            album.title,
            if (artSize != null) Modifier.size(artSize) else Modifier.fillMaxWidth().aspectRatio(1f),
        )
        Spacer(Modifier.height(MusicLayout.TileTextGap))
        Text(album.title.lowercase(), style = DueNorthTheme.type.tileName, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artist.lowercase(), style = DueNorthTheme.type.status, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── Jump grid ───────────────────────────────────────────────────────────────

/**
 * Tap a letter tile and the list gives way to every letter, a–z. Letters
 * with nothing under them are dim and can't be tapped. Back closes it.
 */
@Composable
private fun JumpGrid(visible: Boolean, available: Set<Char>, onPick: (Char) -> Unit, onDismiss: () -> Unit) {
    BackHandler(enabled = visible, onBack = onDismiss)
    val colors = DueNorthTheme.colors
    AnimatedVisibility(visible, enter = fadeIn(tween(MusicMotion.JUMP_GRID_IN_MS)), exit = fadeOut(tween(MusicMotion.JUMP_GRID_OUT_MS))) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(MusicLayout.JumpColumns),
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background.copy(alpha = MusicLayout.ScrimAlpha))
                .clickable(onClickLabel = "close", onClick = onDismiss),
            contentPadding = listPadding(),
            horizontalArrangement = Arrangement.spacedBy(MusicLayout.JumpGap),
            verticalArrangement = Arrangement.spacedBy(MusicLayout.JumpGap),
        ) {
            items(JUMP_LETTERS, key = { it }) { letter ->
                val enabled = letter in available
                val tint = if (enabled) colors.text else colors.text.copy(alpha = MusicLayout.FaintAlpha)
                Box(
                    Modifier
                        .height(MusicLayout.JumpCell)
                        .clip(RoundedCornerShape(MusicLayout.JumpCellRadius))
                        .border(MusicLayout.LetterTileStroke, tint, RoundedCornerShape(MusicLayout.JumpCellRadius))
                        .clickable(enabled = enabled, onClickLabel = "jump to $letter", role = Role.Button) { onPick(letter) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letter.toString(), style = DueNorthTheme.type.jumpLetter, color = tint)
                }
            }
        }
    }
}

private val JUMP_LETTERS: List<Char> = listOf('#') + ('a'..'z')

/** The list row index of a letter's header: every header and item before it counts. */
private fun headerIndex(sections: List<LetterSection<*>>, letter: Char): Int {
    var index = 0
    for (section in sections) {
        if (section.letter == letter) return index
        index += 1 + section.items.size
    }
    return 0
}

// ── Bits ────────────────────────────────────────────────────────────────────

@Composable
fun MusicMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = DueNorthTheme.type.itemNameSmall,
        color = DueNorthTheme.colors.textSecondary,
        modifier = modifier.padding(horizontal = DueNorthLayout.ContentPadding + DueNorthLayout.RowInset, vertical = DueNorthLayout.ContentPaddingTop),
    )
}

fun listPadding() = PaddingValues(
    start = DueNorthLayout.ContentPadding,
    end = DueNorthLayout.ContentPadding,
    top = DueNorthLayout.ContentPaddingTop,
    bottom = DueNorthLayout.ContentPaddingBottom,
)

fun artistStatus(albums: Int, songs: Int): String =
    "${if (albums == 1) "1 album" else "$albums albums"} · ${songCount(songs)}"

