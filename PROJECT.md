# Wird — Lightweight Offline Quran & Prayer App

A local-first, zero-bloat Quran, prayer times, and Qibla app built with **Kotlin Multiplatform (KMP)** for shared domain/data logic and **100% native UIs** (**SwiftUI** on iOS, **Jetpack Compose** on Android).

## Core Principles
- **Zero Bloat:** No accounts, streaks, leaderboards, social feeds, or backend servers.
- **Offline-First:** Astronomical prayer math and the full Quran database run locally on-device with zero network dependency for core features.
- **Native System Integration:** First-class SwiftUI Lock Screen widgets, Home Screen widgets, Dynamic Island Live Activities, and native media lock-screen controls.

---

## Tech Stack

### `:shared` (Kotlin Multiplatform)
- **Prayer & Qibla Engine:** `com.batoulapps.adhan:adhan2` (offline astronomical calculations, configurable calculation methods including custom Jaafri / Twelver [Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha], Hanafi/Shafi'i Asr madhab, Qibla bearing, Sunnah night thirds, and `nextScheduleEvent` including Sunrise for widgets).
- **Local Database:** `Room 3 KMP` + `BundledSQLiteDriver` backed by a pre-populated `quran.db` (~4 MB) built from Tarteel's **Quranic Universal Library (QUL)** datasets (Uthmani KFGQPC Hafs, Tajweed markup, IndoPak Nastaleeq, Saheeh International English translation).
- **Preferences:** `Multiplatform Settings` (coordinates, calculation method, madhab, selected font/script, Tajweed toggle, reciter, last-read position).
- **Audio & Caching:** `Okio` + `Ktor` client for mapping `(surah, ayah)` to EveryAyah CDN streams and caching played Surahs locally. Active playback automatically updates the persisted **Continue Reading** ayah.
- **Swift Interop:** `Touchlab SKIE` (`StateFlow` -> Swift `AsyncSequence`, `suspend` -> `async`, exhaustive sealed enums; build telemetry disabled).

### `:iosApp` (SwiftUI)
- **UI:** SwiftUI with dynamic `.ttf` Arabic font switching (`Uthmani` vs. `IndoPak`), Tajweed color spans, and RTL layout handling.
- **Audio:** `AVQueuePlayer` + `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter` for background ayah playback and lock-screen media controls.
- **Widgets & Live Activities:** Native `WidgetKit` (Home Screen + Lock Screen **Next Prayer** including Sunrise and **Read Quran** widgets) and `ActivityKit` (Spotify-style Quran audio Live Activity with interactive `AppIntents` controls and hold-to-reveal Arabic Ayah text in the Dynamic Island), linking `:shared` directly and syncing preferences via the `group.app.wird.shared` App Group.

### `:androidApp` (Jetpack Compose)
- **UI:** Jetpack Compose + Material 3 following the same minimalist design tokens.
- **Audio:** `androidx.media3` (`ExoPlayer` + `MediaSessionService`) for background ayah streaming and lock-screen controls.
- **Widgets:** `Jetpack Glance` (planned) for Home Screen prayer time widgets.

---

## Project Structure

```text
islam-app/
├── gradle/
│   └── libs.versions.toml            # KMP, Room 3, SKIE, Adhan2, Compose, Media3 versions
├── shared/
│   └── src/
│       ├── commonMain/
│       │   ├── kotlin/app/wird/shared/
│       │   │   ├── prayer/           # Adhan2 calculator, PrayerUseCase, PrayerViewModel, settings
│       │   │   ├── quran/            # Room 3 entities/DAOs, TajweedParser, QuranViewModel
│       │   │   └── audio/            # EveryAyahResolver, Okio AyahAudioCache, QuranAudioViewModel
│       │   └── resources/
│       │       ├── quran.db          # Pre-packaged QUL SQLite database
│       │       └── fonts/            # Uthmani.ttf, IndoPak.ttf
│       ├── androidMain/              # Platform DB driver & Okio cache factories
│       └── iosMain/                  # iOS DB copy & Okio cache factories
├── androidApp/
│   └── src/main/
│       └── kotlin/app/wird/android/
│           ├── PrayerScreen.kt       # Prayer dashboard, Qibla compass, method/madhab sheet
│           ├── QuranScreen.kt        # Surah/Juz/Saved index, Ayah reader, Tajweed & search sheets
│           ├── AudioUi.kt            # Floating mini player & reciter/cache sheet
│           ├── AudioController.kt    # MediaController bridge to background service
│           └── WirdAudioService.kt   # Media3 background playback service
└── iosApp/
    ├── project.yml                   # XcodeGen spec (iosApp + WirdWidgets)
    ├── Shared/
    │   └── WirdSharedState.swift     # App Group store, tokens, Live Activity attributes & intents
    ├── iosApp/
    │   ├── PrayerStore.swift / PrayerView.swift
    │   ├── QuranStore.swift  / QuranView.swift
    │   ├── AudioStore.swift  / AudioMiniPlayerView.swift
    │   └── ContentView.swift / WirdApp.swift
    └── WirdWidgets/                  # Native WidgetKit + ActivityKit extension
        ├── WirdWidgetsBundle.swift   # Registers widgets & Live Activity
        ├── NextPrayerWidget.swift    # Home & Lock Screen next prayer/sunrise widget
        ├── ReadQuranWidget.swift     # Home & Lock Screen Continue Reading widget
        └── WirdLiveActivity.swift    # Spotify-style audio Live Activity + Dynamic Island Arabic reveal
```

---

## MVP Scope (v1)

- **Prayer Dashboard:** Today's 5 prayers + Sunrise/Tahajjud, live countdown to next prayer, 1-tap switcher for calculation method (Karachi, MWL, ISNA, Umm Al-Qura, Dubai, Egyptian, Jaafri (Twelver) — Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha) and Asr school (Hanafi vs. Shafi'i; Jaafri typically pairs with Shafi'i), plus Qibla compass.
- **Quran Reader:** Fast Surah/Juz/Saved jump, live toggle between Uthmani and IndoPak Nastaleeq fonts, Tajweed color highlighting, font size slider, toggleable Saheeh International English translation, offline search, and automatic last-read resume.
- **Ayah Audio:** Tap any ayah to play from that verse onward, auto-scroll active verse, background playback, automatic local caching of streamed Surahs, and automatic **Continue Reading** updates as audio advances.
- **iOS Widgets & Dynamic Island:** Home & Lock Screen **Next Prayer** widget (including Sunrise), **Read Quran** widget, and Spotify-style audio Live Activity whose expanded Dynamic Island pops open the Arabic text for the currently playing Ayah.
