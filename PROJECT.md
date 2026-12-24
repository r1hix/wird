# Wird — Lightweight Offline Quran & Prayer App

A local-first, zero-bloat Quran, prayer times, and Qibla app built with **Kotlin Multiplatform (KMP)** for shared domain/data logic and **100% native UIs** (**SwiftUI** on iOS, **Jetpack Compose** on Android).

## Core Principles
- **Zero Bloat:** No accounts, streaks, leaderboards, social feeds, or backend servers.
- **Offline-First:** Astronomical prayer math and the full Quran database run locally on-device with zero network dependency for core features.
- **Native System Integration:** First-class SwiftUI Lock Screen widgets, Home Screen widgets, Dynamic Island Live Activities, and native media lock-screen controls.

---

## Tech Stack

### `:shared` (Kotlin Multiplatform)
- **Prayer & Qibla Engine:** `com.batoulapps.adhan:adhan2` (offline astronomical calculations, configurable calculation methods including custom Jaafri / Twelver [Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha], Hanafi/Shafi'i Asr madhab, Qibla bearing, Sunnah night thirds).
- **Local Database:** `Room KMP` + `BundledSQLiteDriver` backed by a pre-populated `quran.db` (~4 MB) built from Tarteel's **Quranic Universal Library (QUL)** datasets (Uthmani KFGQPC Hafs, IndoPak Nastaleeq, Saheeh International English translation).
- **Preferences:** `Multiplatform Settings` (coordinates, calculation method, madhab, selected font/script, reciter, last-read position).
- **Audio & Caching:** `Okio` + `Ktor` client for mapping `(surah, ayah)` to EveryAyah/QUL CDN streams and caching played Surahs locally.
- **Swift Interop:** `Touchlab SKIE` (`StateFlow` -> Swift `AsyncSequence`, `suspend` -> `async`, exhaustive sealed enums).

### `:iosApp` (SwiftUI)
- **UI:** SwiftUI with dynamic `.ttf` Arabic font switching (`Uthmani` vs. `IndoPak`) and RTL layout handling.
- **Audio:** `AVQueuePlayer` + `MPNowPlayingInfoCenter` for background ayah playback and Dynamic Island / Lock Screen media controls.
- **Widgets & Live Activities:** Native `WidgetKit` (Home Screen + Lock Screen widgets) and `ActivityKit` (Dynamic Island prayer countdowns) linking `:shared` directly for zero-bridge local prayer calculation.

### `:androidApp` (Jetpack Compose)
- **UI:** Jetpack Compose + Material 3 following the same minimalist design tokens.
- **Audio:** `androidx.media3` (`ExoPlayer` + `MediaSessionService`) for background ayah streaming and lock-screen controls.
- **Widgets:** `Jetpack Glance` for Home Screen prayer time widgets.

---

## Project Structure

```text
wird-kmp/
├── gradle/
│   └── libs.versions.toml          # KMP, Room, SKIE, Adhan2, Compose versions
├── shared/
│   └── src/
│       ├── commonMain/
│       │   ├── data/
│       │   │   ├── db/             # Room entities, DAOs (Surah, Ayah, Bookmark)
│       │   │   ├── prefs/          # User settings (method, madhab, font, coords)
│       │   │   └── audio/          # EveryAyah URL resolver + Okio file cache
│       │   ├── domain/
│       │   │   ├── prayer/         # Adhan2 wrapper (times, next prayer, Qibla)
│       │   │   └── quran/          # Script/translation models & search use-cases
│       │   ├── presentation/       # Shared ViewModels / StateFlows exposed via SKIE
│       │   └── resources/
│       │       └── quran.db        # Pre-packaged QUL SQLite database
│       ├── androidMain/            # Platform DB driver init, location provider
│       └── iosMain/                # iOS file-copy DB initializer, CoreLocation bridge
├── androidApp/
│   └── src/main/
│       ├── assets/fonts/           # Uthmani.ttf, IndoPak.ttf
│       └── kotlin/.../
│           ├── ui/prayer/          # Prayer dashboard, Qibla compass, settings sheet
│           ├── ui/quran/           # Surah list, Ayah reader, floating audio bar
│           ├── service/            # Media3 background audio service
│           └── widget/             # Glance Home Screen widget
└── iosApp/
    ├── iosApp/
    │   ├── Resources/Fonts/        # Uthmani.ttf, IndoPak.ttf
    │   ├── Features/
    │   │   ├── Prayer/             # Prayer dashboard, Qibla, method/madhab sheet
    │   │   └── Quran/              # Surah index, Ayah reader, font/script popover
    │   └── Audio/                  # AVQueuePlayer + NowPlaying controller
    └── WirdWidgets/                # Native WidgetKit + ActivityKit extension
        ├── LockScreenWidgets.swift # Circular/Rectangular next-prayer widgets
        ├── HomeWidgets.swift       # Small/Medium daily prayer schedule
        └── PrayerLiveActivity.swift# Dynamic Island countdown (Fajr / Maghrib)
    ```
---

## MVP Scope (v1)

- Prayer Dashboard: Today's 5 prayers + Sunrise/Tahajjud, live countdown to next prayer, 1-tap switcher for calculation method (Karachi, MWL, ISNA, Umm Al-Qura, Dubai, Egyptian, Jaafri (Twelver) — Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha) and Asr school (Hanafi vs. Shafi'i; Jaafri typically pairs with Shafi'i), plus Qibla compass.

- Quran Reader: Fast Surah/Juz jump, live toggle between Uthmani and IndoPak Nastaleeq fonts, font size slider, toggleable Saheeh International English translation, and automatic last-read resume.

- Ayah Audio: Tap any ayah to play from that verse onward, auto-scroll active verse, background playback, and automatic local caching of streamed Surahs.

- iOS Widgets & Dynamic Island: Lock Screen next-prayer widget and Dynamic Island Live Activity countdown.