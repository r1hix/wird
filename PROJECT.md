# Wird — Lightweight Offline Quran & Prayer App

A local-first, zero-bloat Quran, prayer times, and Qibla app built with **Kotlin Multiplatform (KMP)** for shared domain/data logic and **100% native UIs** (**SwiftUI** on iOS, **Jetpack Compose** on Android).

## Core Principles
- **Zero Bloat:** No accounts, streaks, leaderboards, social feeds, or backend servers.
- **Offline-First:** Astronomical prayer math and the full Quran database run locally on-device with zero network dependency for core features.
- **Native System Integration:** First-class SwiftUI Lock Screen widgets, Home Screen widgets, and native media lock-screen controls.

---

## Tech Stack

### `:shared` (Kotlin Multiplatform)
- **Prayer & Qibla Engine:** `com.batoulapps.adhan:adhan2` (offline astronomical calculations, configurable calculation methods including custom Ja'fari / Ithna Ashari [Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha], Hanafi / Standard Asr madhab, Qibla bearing, Sunnah night thirds, `PrayerProgress` + six-state `SkyPhase`, and `nextScheduleEvent` including Sunrise for widgets).
- **Local Database:** `Room 3 KMP` + `BundledSQLiteDriver` backed by a pre-populated `quran.db` (~4 MB) built from Tarteel's **Quranic Universal Library (QUL)** datasets (Uthmani KFGQPC Hafs, Tajweed markup, IndoPak Nastaleeq, Saheeh International English translation).
- **Preferences:** `Multiplatform Settings` (coordinates, calculation method, madhab, selected font/script, Tajweed toggle, translation toggle, reciter, playback speed, loop mode, last-read position).
- **Audio & Caching:** `Okio` + `Ktor` client for mapping `(surah, ayah)` to EveryAyah CDN streams, silent background Surah caching, persisted `PlaybackSpeed` (`1×`, `1.5×`, `2×`), and `LoopMode` (`Off`, `Surah`, `Ayah`). Active playback automatically updates the persisted **Continue Reading** ayah.
- **Swift Interop:** `Touchlab SKIE` (`StateFlow` -> Swift `AsyncSequence`, `suspend` -> `async`, exhaustive sealed enums; build telemetry disabled).

### `:iosApp` (SwiftUI)
- **UI:** SwiftUI with dynamic `.ttf` Arabic font switching (`Uthmani` vs. `IndoPak`), Tajweed color spans, and RTL layout handling.
- **Audio:** `AVQueuePlayer` + `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter` for background ayah playback and lock-screen media controls.
- **Widgets:** Native `WidgetKit` (Home Screen + Lock Screen **Next Prayer** including Sunrise and **Read Quran** widgets), linking `:shared` directly and syncing preferences via the `group.app.wird.shared` App Group.

### `:androidApp` (Jetpack Compose)
- **UI:** Jetpack Compose + Material 3 following the same minimalist design tokens.
- **Audio:** `androidx.media3` (`ExoPlayer` + `MediaSessionService`) for background ayah streaming and lock-screen controls.
- **Widgets:** `Jetpack Glance` for resizable Home Screen **Next Prayer** (including Sunrise) and **Read Quran** widgets with deep links into the app.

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
│           ├── WirdAudioService.kt   # Media3 background playback service
│           ├── WidgetState.kt        # SharedPreferences store, color tokens & refresh receiver
│           ├── NextPrayerWidget.kt   # Glance Next Prayer (incl. Sunrise) widget
│           └── ReadQuranWidget.kt    # Glance Continue Reading widget
└── iosApp/
    ├── project.yml                   # XcodeGen spec (iosApp + WirdWidgets)
    ├── Shared/
    │   └── WirdSharedState.swift     # App Group store & design tokens
    ├── iosApp/
    │   ├── PrayerStore.swift / PrayerView.swift
    │   ├── QuranStore.swift  / QuranView.swift
    │   ├── AudioStore.swift  / AudioMiniPlayerView.swift
    │   └── ContentView.swift / WirdApp.swift
    └── WirdWidgets/                  # Native WidgetKit extension
        ├── WirdWidgetsBundle.swift   # Registers widgets
        ├── NextPrayerWidget.swift    # Home & Lock Screen next prayer/sunrise widget
        └── ReadQuranWidget.swift     # Home & Lock Screen Continue Reading widget
```

---

## MVP Scope (v1) — Complete

- **Prayer Dashboard:** Hijri date header, Qibla bearing pill, hero card with six-state time-of-day mosque arch (stars, sun arc, Hijri lunar phase), live interval & last-third-of-night progress bar, 5 obligatory prayer rows with active-prayer highlight and Sunrise/last-third subtitles, calculation method switcher (Karachi, MWL, ISNA, Umm Al-Qura, Dubai, Egyptian, **Ja'fari (Ithna Ashari)** — Leva Institute, Qom: 16° Fajr, 4° Maghrib, 14° Isha) and Asr school (**Hanafi** vs. **Standard**), plus Qibla compass.
- **Quran Reader:** Fast Surah/Juz/Saved jump, ornamental Bismillah banner, right-aligned Arabic with per-ayah Play and Bookmark icons, `Reading` sheet with `Done` button, Uthmani vs. IndoPak Nastaleeq toggle, Tajweed color highlighting with live preview, Saheeh International English translation, font size slider, offline search, and automatic last-read resume.
- **Ayah Audio:** Tap any ayah (or its Play icon) to play from that verse onward, auto-scroll active verse, background playback, mini player with Loop button (`Off` / `Surah` / `Ayah`), tap-to-open Audio sheet with Speed (`1×`, `1.5×`, `2×`), Loop, Reciter, and Audio storage management, silent background Surah caching, and automatic **Continue Reading** updates as audio advances.
- **Widgets (iOS & Android):** Home Screen (and iOS Lock Screen) **Next Prayer** widget (including Sunrise) and **Read Quran** widget. Lock-screen audio controls use each platform's native media player (iOS Now Playing / Android Media3 session notification).

---

## v1.1 Features (Pending)

- **Prayer Notifications:** Local scheduled notifications for upcoming prayer times.
- **Manual City:** Search/pick a city manually as an alternative to GPS location.
- **Hijri Sunset Rollover & ±1–2 Day Adjustment:** Roll over the Hijri date at Maghrib (sunset) with a manual ±1–2 day offset setting.
- **Ayah-Repeat / Memorization Mode (Minimal):** Lightweight repeat-per-ayah control for memorization without extra clutter.
- **Download Full Surah:** Explicit one-tap download of an entire Surah's audio for offline playback.
- **Home Screen Widgets:** Carry the new subtle 6-state sky/moon cue into the Medium Next Prayer widget for continuity between the app and Home Screen.
