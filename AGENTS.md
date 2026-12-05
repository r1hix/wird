# AGENTS.md — Wird (KMP)

## Architecture & Rules
- **Modules:** `:shared` (Kotlin Multiplatform), `:androidApp` (Jetpack Compose), `:iosApp` (SwiftUI + `WirdWidgets` WidgetKit/ActivityKit target).
- **Zero Bloat:** No accounts, analytics, streaks, gamification, or backend servers. Everything runs local-first.
- **State Ownership:** Business logic, repositories, and `StateFlow` ViewModels live strictly in `:shared/commonMain`. Native UIs are thin renderers.
- **Libraries:**
  - Prayer/Qibla: `com.batoulapps.adhan:adhan2:0.0.7`
  - DB: `androidx.room3` (`3.0.3`) + `androidx.sqlite:sqlite-bundled` (`BundledSQLiteDriver`, KSP only, `@ConstructedBy` on `RoomDatabase`)
  - Swift Interop: `co.touchlab.skie` (exposes `StateFlow` as Swift `AsyncSequence`, `suspend` as `async`)
  - Prefs/IO: `com.russhwolf:multiplatform-settings`, `okio`, `ktor-client-core`

## Git Workflow (Strict)
- Never commit directly to `main`.
- Create one branch per feature/layer: `feat/scaffold`, `feat/prayer-core`, `feat/prayer-ui`, `feat/quran-db`, `feat/quran-reader`, `feat/ios-widgets`.
- Before finishing any branch, verify compilation (`./gradlew :shared:check :androidApp:assembleDebug` and `xcodebuild` for iOS) and leave a clean working tree with atomic commits.

## UI & Design Tokens
- **Navigation:** 2 bottom tabs only (`Prayer`, `Quran`). Secondary actions use modal bottom sheets or top popovers.
- **Colors (Light / Dark):**
  - Background: `#FAF6EE` / `#121211`
  - Card Surface: `#F2ECE1` / `#1C1B19`
  - Primary Text: `#1C1B18` / `#ECE8DF`
  - Secondary Text: `#6E6A61` / `#9A958C`
  - Accent (active prayer/ayah/controls): `#2D6A4F` / `#52B788`
- **Typography:** Arabic Quran text requires `2.0x` line-height multiplier so IndoPak Nastaleeq diacritics never clip.