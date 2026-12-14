# Due North: notes for Claude

- Kotlin + Jetpack Compose launcher. minSdk 35, target/compile 37. Single module `:app`.
- Owner is a SaaS developer new to Android: keep code readable, explain Android-specific
  concepts in comments, prefer simple hand-written DI (`AppContainer`) over frameworks.
- UX, motion and information architecture come first. Design tokens live in
  `core/designsystem`; never hard-code colours, sizes or durations in screens.
- The accent colour is only for data (status lines, "on" words). Names and icons stay neutral.
  Home's icons use `colors.homeIcon` (neutral by default; the user can pick a colour in look › icons).
- Everything user-visible is lowercase, except small-caps labels.
- Respect `DueNorthTheme.motion` (reduce motion → cross-fades only; no ambient drift).
- Battery: slow endless motion uses `rememberAmbientDrift` (steps a pixel at a time) instead of
  `rememberInfiniteTransition`, and endless motion that must run every frame adds
  `Modifier.ambientFrameRate(active)` (~60 Hz). See `core/designsystem/AmbientDrift.kt` and `FrameRate.kt`.
- Text inputs use `DueNorthTextField`, never `BasicTextField` directly: it keeps typing left-to-right
  even when right-handed mode mirrors the layout.
- No new permissions without asking. Must work fully offline.
- Verify library versions with a web search before bumping; versions live in `gradle/libs.versions.toml`.
- Google Maven is not reachable from Claude's cloud sandbox: CI (GitHub Actions) is the build check.
