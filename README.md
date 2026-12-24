# Wird

A lightweight, offline-first **Quran, Prayer Times, and Qibla** app built with **Kotlin Multiplatform (KMP)** for shared domain/data logic and **100% native UIs** (**SwiftUI** on iOS, **Jetpack Compose** on Android).

No accounts. No analytics. No streaks, gamification, or backend servers.

## Features

### Prayer & Qibla
- Offline astronomical prayer times powered by [`adhan2`](https://github.com/batoulapps/adhan2-kotlin).
- Today's 5 obligatory prayers plus **Sunrise** and **Last third of night** (Tahajjud / Witr).
- Live countdown to the next obligatory prayer, rolling over to tomorrow's Fajr after Isha.
- 7 calculation methods: Karachi, Muslim World League (MWL), ISNA, Umm Al-Qura, Dubai, Egyptian, and **Jaafri (Twelver)** (Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha).
- Asr shadow-length toggle: **Hanafi** vs. **Shafi'i**.
- Qibla compass using device heading (falls back to bearing from true north).

### Quran Reader
- Pre-bundled offline `quran.db` (~4 MB) managed with **Room 3 KMP** + `BundledSQLiteDriver`.
- Browse by **Surahs**, **Juz**, or **Saved** bookmarks.
- Instant toggle between **Uthmani** (KFGQPC Hafs) and **IndoPak Nastaleeq** fonts with `2.0x` line-height multiplier so diacritics never clip.
- Color-coded **Tajweed** highlighting (Uthmani script) with legend.
- Toggleable **Saheeh International** English translation and adjustable font size.
- Offline Arabic & English search.
- Automatic **Continue Reading** tracking that stays synced with both reading and audio playback.

### Ayah Audio
- Tap any ayah to stream from that verse onward with auto-scroll and active-verse highlighting.
- 4 curated Murattal reciters via EveryAyah: Mishary Alafasy (default), Mahmoud Al-Husary, Muhammad Al-Minshawi, and Abdur-Rahman As-Sudais.
- Automatic background Surah caching with **Okio** + **Ktor** for offline replay and cache size management.
- Native background engines:
  - **Android:** `androidx.media3` (`ExoPlayer` + `MediaSessionService`).
  - **iOS:** `AVQueuePlayer` + `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter`.
- Advancing audio automatically updates the persisted **Continue Reading** ayah across the app (and the iOS **Read Quran** widget).

### Widgets (iOS & Android)
- **Next Prayer Widget** — Computes times locally from `:shared`'s `PrayerCalculator` and includes **Sunrise** in the progression (`Fajr → Sunrise → Dhuhr → Asr → Maghrib → Isha → tomorrow's Fajr`).
  - **iOS (`WidgetKit`):** Small, Medium, and Lock Screen (`accessoryRectangular`, `accessoryCircular`, `accessoryInline`) with live system countdowns.
  - **Android (`Jetpack Glance`):** Resizable Home Screen widget (compact & wide daily schedule) refreshing automatically at each prayer/sunrise boundary.
- **Read Quran Widget** — Shows your last-read Surah (English + Arabic), Ayah/Juz, progress bar, and deep-links straight back to that verse.
  - **iOS (`WidgetKit`):** Small, Medium, and Lock Screen (`accessoryRectangular`, `accessoryCircular`) with bundled Uthmani font.
  - **Android (`Jetpack Glance`):** Resizable Home Screen widget (compact & wide with translation preview).
- **Lock Screen Media Controls** — Handled natively by iOS (`AVQueuePlayer` + `MPNowPlayingInfoCenter`) and Android (`Media3 MediaSessionService` + `ExoPlayer` notification/lock-screen controls).

## Architecture

```text
islam-app/
├── shared/                       # Kotlin Multiplatform core (commonMain, androidMain, iosMain)
│   └── src/commonMain/
│       ├── kotlin/app/wird/shared/
│       │   ├── prayer/           # Adhan2 calculator, PrayerUseCase, PrayerViewModel, settings
│       │   ├── quran/            # Room 3 schema/DAO, repository, Tajweed parser, QuranViewModel
│       │   └── audio/            # EveryAyah resolver, Okio cache, reciter settings, QuranAudioViewModel
│       └── resources/            # Pre-packaged quran.db, Uthmani.ttf, IndoPak.ttf
├── androidApp/                   # Jetpack Compose + Material 3 + Media3 + Glance widgets
│   └── src/main/kotlin/app/wird/android/
└── iosApp/                       # SwiftUI + WidgetKit (XcodeGen)
    ├── Shared/                   # Shared App Group models & design tokens
    ├── iosApp/                   # App views, stores (Prayer/Quran/Audio), AVQueuePlayer
    ├── WirdWidgets/              # NextPrayerWidget, ReadQuranWidget
    └── project.yml               # XcodeGen project specification
```

- **State Ownership:** Business logic, repositories, and `StateFlow` ViewModels live strictly in `:shared/commonMain`. Native UIs are thin renderers.
- **Swift Interop:** [SKIE](https://skie.touchlab.co/) exposes `StateFlow` as Swift `AsyncSequence` and Kotlin enums as exhaustive Swift enums. SKIE build telemetry is disabled.
- **Navigation:** Two bottom tabs only (`Prayer`, `Quran`). Secondary controls live in modal bottom sheets.
- **Deep Links (iOS):** `wird://prayer` and `wird://quran?surah=<id>&ayah=<n>`.

## Design Tokens

| Token | Light | Dark |
|---|---|---|
| Background | `#FAF6EE` | `#121211` |
| Card Surface | `#F2ECE1` | `#1C1B19` |
| Primary Text | `#1C1B18` | `#ECE8DF` |
| Secondary Text | `#6E6A61` | `#9A958C` |
| Accent | `#2D6A4F` | `#52B788` |

## Prerequisites

- **JDK 21** (required by `adhan2-jvm` host unit tests)
- **Android SDK** (compileSdk 36, minSdk 26)
- **Xcode** (iOS 17.0 deployment target, Swift 6)
- **XcodeGen** (`brew install xcodegen`) for regenerating `iosApp/iosApp.xcodeproj`

## Build & Test

### Shared tests & Android debug APK
```bash
./gradlew :shared:check :androidApp:assembleDebug
```

### iOS Simulator build
```bash
cd iosApp
xcodegen generate
xcodebuild -project iosApp.xcodeproj -scheme iosApp -destination 'generic/platform=iOS Simulator' build
```

> **Note:** On a physical iOS device, enable the `group.app.wird.shared` App Group capability on both `app.wird.ios` and `app.wird.ios.widgets` in your Apple Developer team so widgets share live location, calculation method, and last-read state with the app.

## Git Workflow

- Never commit directly to `main`.
- One branch per feature/layer (`feat/scaffold`, `feat/prayer-core`, `feat/prayer-ui`, `feat/quran-db`, `feat/quran-reader`, `feat/ayah-audio`, `feat/ios-widgets`).
- Verify both Gradle and `xcodebuild` before finishing a branch and leave a clean working tree with atomic commits.

## Attribution

- **Prayer & Qibla calculations:** [`com.batoulapps.adhan:adhan2`](https://github.com/batoulapps/adhan2-kotlin)
- **Quran text & translation:** [Quranic Universal Library (QUL)](https://qul.tarteel.ai/) (Uthmani KFGQPC Hafs, IndoPak Nastaleeq, Saheeh International)
- **Ayah audio streams:** [EveryAyah](https://everyayah.com/)
