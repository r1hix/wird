package app.wird.shared.prayer

/**
 * Calculation method. Default is [KARACHI].
 * [JAAFRI] follows the Twelver / Shia Ithna-Ashari convention (Leva Institute, Qom:
 * 16° Fajr, 4° Maghrib, 14° Isha).
 */
enum class PrayerMethod { KARACHI, MWL, ISNA, UMM_AL_QURA, DUBAI, EGYPTIAN, JAAFRI }

/** Asr shadow-length convention. */
enum class AsrMadhab { HANAFI, SHAFI }

/** The six timeline entries shown on the prayer screen. */
enum class PrayerName { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }

/** User-configurable prayer inputs, persisted by [PrayerSettingsRepository]. */
data class PrayerSettings(
    val latitude: Double,
    val longitude: Double,
    val cityName: String,
    val method: PrayerMethod,
    val madhab: AsrMadhab,
    /** True until the user (or location services) supplies real coordinates. */
    val isDefaultLocation: Boolean,
)

/** A single prayer time as an absolute instant (UTC epoch milliseconds). */
data class PrayerTime(
    val name: PrayerName,
    val epochMillis: Long,
)

/** The full schedule for one local calendar day. */
data class PrayerSchedule(
    /** Local date, ISO-8601 (`yyyy-MM-dd`). */
    val date: String,
    /** Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha in chronological order. */
    val times: List<PrayerTime>,
    /** Start of the last third of the night (Sunnah time for Tahajjud/Witr). */
    val lastThirdOfNightEpochMillis: Long,
) {
    fun timeOf(name: PrayerName): Long = times.first { it.name == name }.epochMillis
}

/** Six time-of-day sky states for the mosque arch illustration. */
enum class SkyPhase {
    FAJR_TO_SUNRISE,
    SUNRISE_TO_ASR,
    ASR_TO_MAGHRIB,
    MAGHRIB_TO_ISHA,
    ISHA_TO_LAST_THIRD,
    LAST_THIRD_TO_FAJR,
}

/**
 * Current position within the active day/night interval for the hero progress bar
 * and the six-state sky illustration.
 */
data class PrayerProgress(
    val startName: PrayerName,
    val endName: PrayerName,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    /** Clamped progress fraction in `[0.0, 1.0]`. */
    val fraction: Double,
    /** Current visual sky phase across the six periods of the day. */
    val skyPhase: SkyPhase,
    /** Clamped progress fraction in `[0.0, 1.0]` within [skyPhase]. */
    val skyProgress: Double,
    /** Active night's last-third start instant when in the Isha→Fajr night window; otherwise `null`. */
    val lastThirdEpochMillis: Long? = null,
    /** True when the current instant is at or past [lastThirdEpochMillis]. */
    val isInLastThird: Boolean = false,
)

/**
 * Everything a UI, widget or Live Activity needs at a given instant.
 * Immutable so it is safe to hand across the Kotlin/Swift boundary.
 */
data class PrayerSnapshot(
    val nowEpochMillis: Long,
    val schedule: PrayerSchedule,
    /** Prayer that is currently in progress, or `null` (before Fajr, or between Sunrise and Dhuhr). */
    val currentPrayer: PrayerName?,
    /** Next obligatory prayer (Sunrise is not a prayer, so it is skipped). */
    val nextPrayer: PrayerName,
    val nextPrayerEpochMillis: Long,
    /** True when [nextPrayer] is tomorrow's Fajr (after Isha). */
    val isNextPrayerTomorrow: Boolean,
    val remainingMillis: Long,
    /** Qibla bearing from true north, in `[0.0, 360.0)`. */
    val qiblaBearing: Double,
    /** Progress within the active interval (e.g., Dhuhr→Asr or Isha→Fajr). */
    val progress: PrayerProgress,
)

/**
 * Next entry on the daily timeline, including [PrayerName.SUNRISE].
 * Used by widgets where users expect Sunrise between Fajr and Dhuhr.
 */
data class UpcomingPrayerEvent(
    val name: PrayerName,
    val epochMillis: Long,
    val isTomorrow: Boolean,
    val schedule: PrayerSchedule,
)

/** State rendered by the native UIs. */
data class PrayerUiState(
    val settings: PrayerSettings,
    val snapshot: PrayerSnapshot,
    val notifications: PrayerNotificationSettings = PrayerNotificationSettings(),
)
