package app.wird.shared.prayer

/** Obligatory prayers that support per-prayer alerts (Sunrise is exposed via Fajr). */
val OBLIGATORY_PRAYERS: List<PrayerName> = listOf(
    PrayerName.FAJR,
    PrayerName.DHUHR,
    PrayerName.ASR,
    PrayerName.MAGHRIB,
    PrayerName.ISHA,
)

/** Allowed lead times (in minutes) for pre-prayer and before-sunrise reminders. */
val ALLOWED_REMINDER_MINUTES: List<Int> = listOf(0, 10, 15, 30)

/** Alert sound / behavior mode for an individual prayer. */
enum class PrayerAlertMode {
    OFF,
    SILENT,
    SOUND,
    ADHAN,
    /** Fajr-specific short adhan (normalized to [ADHAN] for other prayers). */
    FAJR_ADHAN,
    ALARM,
}

/** Per-prayer notification configuration. */
data class PrayerAlertConfig(
    val mode: PrayerAlertMode = PrayerAlertMode.OFF,
    /** Minutes before prayer start (0 = off, otherwise 10, 15 or 30). */
    val remindBeforeMinutes: Int = 0,
    /** Fajr-only: minutes before Sunrise (0 = off, otherwise 10, 15 or 30). */
    val remindBeforeSunriseMinutes: Int = 0,
) {
    /** True when either the prayer-time alert or a reminder is active for [prayer]. */
    fun isEnabledFor(prayer: PrayerName): Boolean =
        mode != PrayerAlertMode.OFF ||
            remindBeforeMinutes > 0 ||
            (prayer == PrayerName.FAJR && remindBeforeSunriseMinutes > 0)
}

/** Persisted notification preferences across all obligatory prayers. */
data class PrayerNotificationSettings(
    val alerts: Map<PrayerName, PrayerAlertConfig> = defaultAlerts(),
    val hasSeenTapHint: Boolean = false,
) {
    fun forPrayer(prayer: PrayerName): PrayerAlertConfig =
        alerts[prayer] ?: PrayerAlertConfig()

    fun hasAnyEnabledAlert(): Boolean =
        OBLIGATORY_PRAYERS.any { forPrayer(it).isEnabledFor(it) }

    companion object {
        fun defaultAlerts(): Map<PrayerName, PrayerAlertConfig> =
            OBLIGATORY_PRAYERS.associateWith { PrayerAlertConfig() }
    }
}

/** Distinguishes the prayer-time alert from pre-prayer and before-sunrise reminders. */
enum class ScheduledNotificationKind {
    PRAYER_TIME,
    REMINDER_BEFORE_PRAYER,
    REMINDER_BEFORE_SUNRISE,
}

/** A single concrete local notification ready to be scheduled by Android or iOS. */
data class ScheduledPrayerNotification(
    val id: String,
    val prayer: PrayerName,
    val kind: ScheduledNotificationKind,
    val triggerAtEpochMillis: Long,
    val mode: PrayerAlertMode,
    val title: String,
    val body: String,
    val minutesBefore: Int = 0,
)

/**
 * Snapshot of every input that invalidates scheduled prayer notifications.
 * Native schedulers compare this against the last scheduled key to avoid redundant churn.
 */
data class PrayerScheduleFingerprint(
    val latitude: Double,
    val longitude: Double,
    val method: PrayerMethod,
    val madhab: AsrMadhab,
    val timeZoneId: String,
    val alerts: Map<PrayerName, PrayerAlertConfig>,
) {
    companion object {
        fun of(
            prayerSettings: PrayerSettings,
            notificationSettings: PrayerNotificationSettings,
            timeZoneId: String,
        ): PrayerScheduleFingerprint = PrayerScheduleFingerprint(
            latitude = prayerSettings.latitude,
            longitude = prayerSettings.longitude,
            method = prayerSettings.method,
            madhab = prayerSettings.madhab,
            timeZoneId = timeZoneId,
            alerts = notificationSettings.alerts,
        )
    }
}
