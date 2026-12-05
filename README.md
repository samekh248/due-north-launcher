# due north

A personal Android launcher inspired by the Zune / Metro design language:
big lowercase type, a frosted glass "well" on a raised screen, and an accent
colour that only ever marks live data.

Kotlin + Jetpack Compose · Android 15–17 (API 35–37) · tested on Pixel 11 Pro ·
no permissions, fully offline.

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
    APP --> SH[DueNorthShell<br/>title · ghost word · arrow · bottom bar]
    SH --> ND[NavDisplay<br/>Navigation 3]
    ND --> H[HomeScreen]
    ND --> AA[AllAppsScreen]
    ND --> NP[NowPlayingScreen]
    ND --> S[SettingsScreen]
    ND --> SC[SettingsCategoryScreen]

    AA --> AVM[AllAppsViewModel]
    S --> SVM[SettingsViewModel]
    SC --> SVM
    AVM --> AR[(AppsRepository<br/>LauncherApps)]
    SVM --> SR[(SettingsRepository<br/>DataStore)]
    MA --> SR
```

Layers, top to bottom. Each one only talks to the one below it:

| Layer | Folder | What lives there |
|---|---|---|
| **UI: screens** | `feature/*` | One folder per screen: a composable + its ViewModel |
| **UI: design system** | `core/designsystem` | Tokens (colour, type, motion) and shared components |
| **Navigation** | `navigation/` | Routes, the `Navigator` (IA rules), shell chrome per route |
| **Data** | `data/*` | Repositories: the only code that touches Android system APIs or storage |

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
    home -- "⌕" --> search[all apps, search focused]
    home -- "music row" --> np[now playing]
    home -- "⚙" --> settings
    settings --> cat[category:<br/>home · look · privacy ·<br/>music · accessibility · about]
```

Max depth is home → settings → category: every setting is 2 taps away.
The Home button always returns to home; Back never leaves the launcher.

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
| Gradle | 9.9.3 | Build tool (wrapper) |

## Privacy

The manifest requests **no permissions** (not even internet). App visibility
uses a narrow `<queries>` block for launchable apps, not `QUERY_ALL_PACKAGES`.
Settings are stored in app-private storage, and backup is off.

## Fonts

Outfit and Inter are bundled (SIL Open Font License, see `licenses/`).
