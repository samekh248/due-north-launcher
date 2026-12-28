# due north

A personal Android launcher inspired by the Zune / Metro design language:
big lowercase type, a frosted glass "well" on a raised screen, and an accent
colour that only ever marks live data.

Kotlin + Jetpack Compose · Android 15–17 (API 35–37) · tested on Pixel 11 Pro ·
no internet permission, fully offline. Live data is opt-in.

> Design source of truth: `design/due-north-home-design-spec.md` in the project
> (Round 7). Tokens from it live in `core/designsystem/`.

## Run it

1. Open the folder in **Android Studio** (latest stable).
2. Plug in the Pixel (Developer options › USB debugging on) and press **Run ▶**.
3. To make it your home screen: press Home, and pick **due north**, or go to
   *Settings › Apps › Default apps › Home app*.

Every push also builds on GitHub Actions; the debug APK is attached to each
run under **Artifacts** (`due-north-debug-apk`).

```bash
./gradlew assembleDebug        # build the APK
./gradlew testDebugUnitTest    # fast JVM unit tests (no device)
./gradlew lintDebug            # Android lint
```

## How the app is put together

```mermaid
flowchart TD
    subgraph Android
        MA[MainActivity<br/>HOME launcher entry point]
    end
    MA --> TH[DueNorthTheme<br/>colours · type · motion]
    TH --> APP[DueNorthApp]
    APP --> SH[DueNorthShell<br/>title · ghost word · arrow]
    SH --> ND[NavDisplay<br/>Navigation 3]
    ND --> H[HomeScreen]
    ND --> AA[AllAppsScreen]
    ND --> NP[NowPlayingScreen]
    ND --> S[SettingsScreen]
    ND --> SC[SettingsCategoryScreen]
    ND --> SS[SettingsSearchScreen]

    H --> HVM[HomeViewModel]
    AA --> AVM[AllAppsViewModel]
    S --> SVM[SettingsViewModel]
    SC --> SVM
    SS --> SVM
    AVM --> AR[(AppsRepository<br/>LauncherApps)]
    SVM --> SR[(SettingsRepository<br/>DataStore)]
    MA --> SR
    HVM --> DS[(DeviceStatus<br/>camera · alarm · defaults)]
    HVM --> NS[(NotificationStatus<br/>missed calls · messages)]
    HVM --> NPR[(NowPlaying<br/>MediaSession)]
    HVM --> CR[(Calendar<br/>CalendarContract)]
    NP --> NPR
    LS[StatusListenerService<br/>notification access] --> NS
```

Layers, top to bottom. Each one only talks to the one below it:

| Layer | Folder | What lives there |
|---|---|---|
| **UI: screens** | `feature/*` | One folder per screen: a composable + its ViewModel |
| **UI: design system** | `core/designsystem` | Tokens (colour, type, motion) and shared components |
| **Navigation** | `navigation/` | Routes, the `Navigator` (IA rules), shell chrome per route |
| **Data** | `data/*` | Repositories: the only code that touches Android system APIs or storage |

### Folder map

```
app/src/main/kotlin/app/duenorth/launcher/
├── MainActivity.kt          the one Activity (Home button, intents from outside)
├── DueNorthApplication.kt   process start: builds the AppContainer
├── AppContainer.kt          hand-written DI: every repository, created once
├── DueNorthApp.kt           root composable: shell + NavDisplay + routes
├── navigation/              routes, Navigator (IA rules), shell chrome, screen transitions
├── core/
│   ├── designsystem/        tokens (Color, Type, Layout, Motion, MusicTokens) + shared components
│   └── util/                small helpers (day word, launch animation)
├── feature/                 one folder per screen: composables (+ ViewModel where it has one)
│   ├── home/  allapps/  appmenu/  settings/
│   ├── music/               hub, album, artist, playlists, queue, downloads
│   └── nowplaying/          now playing + lyrics
└── data/
    ├── apps/                installed apps, icons, quick access, default apps
    ├── settings/            LauncherSettings (DataStore), backup
    ├── status/              home's live lines: device, calendar, notifications, now playing
    ├── background/          your photo behind the glass
    ├── storage/             JsonFile: safe one-file JSON saves (temp file + rename)
    └── music/
        ├── library/         Song/Album/Artist, the library, play history, playlists
        ├── playback/        MusicPlayer (UI side) ⇄ PlaybackService (Media3), queue, Android Auto
        ├── artwork/         album covers: loading, caching, sharing with Android Auto
        ├── plex/            Plex sign-in, sync, downloads
        └── online/          opt-in look-ups: missing covers, synced lyrics
```

How the music pieces talk to each other:

```mermaid
flowchart LR
    subgraph library
        MS[MediaStoreSource<br/>files on the phone] --> LR[LibraryRepository]
        PX[PlexAccount<br/>plex/] --> LR
        LR --> ML[(MusicLibrary<br/>built off the main thread)]
    end
    subgraph playback
        MP[MusicPlayer<br/>MediaController] <--> PS[PlaybackService<br/>ExoPlayer + MediaSession]
        MP --> QS[(QueueStore)]
    end
    ML --> UI[music screens]
    UI -- play / pause / skip --> MP
    MP -- PlayerState --> UI
    AL[ArtworkLoader<br/>artwork/] --> UI
    AL --> PS
```

Unidirectional data flow (like React + a store):

```mermaid
sequenceDiagram
    participant U as You
    participant C as Composable
    participant VM as ViewModel
    participant R as Repository
    U->>C: tap "high contrast"
    C->>VM: update { it.copy(highContrast = true) }
    VM->>R: save (DataStore, async)
    R-->>VM: new LauncherSettings (Flow)
    VM-->>C: StateFlow emits
    C-->>U: recomposes, colours cross-fade
```

## Navigation (information architecture)

```mermaid
flowchart LR
    home((home)) -- "(→)" --> apps[all apps A–Z]
    home -- "music row" --> np[now playing]
    home -- "settings row (last)" --> settings
    settings --> cat[category:<br/>home · look · privacy ·<br/>music · accessibility · about]
    settings -. "type in the search field" .-> hits[matching settings, inline]
```

Max depth is home → settings → category: every setting is 2 taps away.
The Home button always returns to home; Back never leaves the launcher.
Now playing opened from home's music row has the music hub under it, so Back goes
now playing → music hub → home.

**Music only mode** (settings › home screen › music only) swaps the root: the
launcher opens to the music hub and home is never shown.

```mermaid
flowchart LR
    hub((music hub)) -- "(→)" --> apps[all apps A–Z]
    hub -- "⚙ beside the arrow" --> settings
    hub -- "album, artist, mini player…" --> deeper[album · artist · now playing]
    settings --> cat[category]
```

The Home button and Back then return to the hub instead (see `Navigator.setRoot`).

**Now playing** opens on the whole cover, edge to edge from the top of the screen.
Its bottom edge is the seek bar, and swiping the cover skips. Under it are three
pivots, level with the back arrow. The words stay put and only the highlight moves.
Swipe between them or tap a word.

```mermaid
flowchart LR
    p1["now playing<br/>title + controls"] <--> p2["up next<br/>the queue"] <--> p3[lyrics]
```

## Matrix text

*settings › look › matrix text* (off by default): home's words arrive in an alien
script, then turn into letters. It plays each time home shows up, in about two thirds of a second.

```mermaid
flowchart LR
    show([home becomes visible]) --> hold["ﾒｦｱﾇﾐ<br/>all symbols, flickering"]
    hold --> settle["mｦsﾇﾐ<br/>letters lock in"]
    settle --> done["music"]
    done -- "home hidden: rewind" --> show
```

The real text is always laid out underneath and only the drawing changes, so nothing
shifts, taps work at once and TalkBack reads the real names. Timing is in `Decode.kt`,
drawing in `DecodingText.kt`. Reduce motion switches it off.

## Libraries (verified 2026-12-05)

All versions live in `gradle/libs.versions.toml`.

| Library | Version | Why |
|---|---|---|
| Android Gradle Plugin | 9.5.3 | Build; has Kotlin built in |
| Kotlin | 2.5.0 | Language + Compose compiler |
| Compose BOM | 2026.12.00 | UI toolkit (Compose 1.13) |
| Navigation 3 | 1.2.2 | Back stack you own as a list |
| Lifecycle | 2.11.1 | ViewModel, lifecycle-aware state |
| DataStore | 1.3.0 | Settings storage |
| Haze | 2.2.0 | Real backdrop blur for the glass well |
| Gradle | 9.9.3 | Build tool (wrapper) |

## Home status lines: where each word comes from

```mermaid
flowchart LR
    subgraph free[No permission]
        cam[CameraManager callbacks] --> camera["camera · ready / in use / torch on"]
        alarm[AlarmManager next alarm] --> cal
        def[default apps] --> browser["browser · chrome"]
        def --> maps
    end
    subgraph na[Notification access, opt-in]
        notif[notifications] --> phone["phone · 1 missed call"]
        notif --> msgs["messages · 2 new from sam"]
        notif --> proton[Proton Calendar reminders] --> cal
        media[MediaSession] --> music["music · northern lights · paused"]
    end
    subgraph rc[READ_CALENDAR, opt-in]
        db[CalendarContract] --> cal["calendar · 2:30 dentist · 3 more today"]
    end
```

The calendar row prefers an on-screen Proton reminder, then today's events,
then the date and next alarm. **Proton Calendar doesn't share events with
Android's calendar database**, so it's read through its reminder
notifications, or fully if you bridge it in with a sync app (e.g. Sync
Provider for Proton, or ICSx⁵ with a share link).

## Privacy

The manifest has **no internet permission**, so nothing can leave the phone.
Two opt-in sources, both switched on from *settings › privacy* (never asked
at launch):

| Source | What it gives | How it's granted |
|---|---|---|
| Notification access | missed calls, new messages, now playing, Proton reminders | Android's notification-access page |
| `READ_CALENDAR` | today's events | standard permission prompt |

Notifications are reduced to counts and names in memory and never stored.
App visibility uses a narrow `<queries>` block for launchable apps, not
`QUERY_ALL_PACKAGES`. Settings are stored in app-private storage, backup is
off; *settings › about › backup layout* saves them to a file you pick.
*settings › look › background image* uses the system photo picker (no
storage permission) and keeps a screen-sized private copy of the one photo.

## Fonts

Outfit and Inter are bundled (SIL Open Font License, see `licenses/`).
The workout timer uses Kanit Bold and ExtraBold Italic (same licence), cut down to
Latin and given tabular digits by `tools/make_timer_font.py`.
