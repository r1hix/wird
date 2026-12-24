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

/** Placeholder ringtone bundled option (used on iOS where browsing system ringtones is disallowed). */
data class RingtoneOption(
    val id: String,
    val name: String,
)

const val DEFAULT_RINGTONE_ID: String = "dawn"
const val DEFAULT_RINGTONE_NAME: String = "Dawn"

/** Bundled iOS ringtone choices (drop matching `.caf` files into the app bundle). */
val BUNDLED_RINGTONES: List<RingtoneOption> = listOf(
    RingtoneOption("dawn", "Dawn"),
    RingtoneOption("chimes", "Chimes"),
    RingtoneOption("soft_bells", "Soft bells"),
)

/** Alert mode options shown in the per-prayer alert sheet. */
enum class PrayerAlertMode {
    ADHAN,
    RINGTONE,
    TONE,
    SILENT,
    OFF,
}

/** Per-prayer notification configuration. */
data class PrayerAlertConfig(
    val mode: PrayerAlertMode = PrayerAlertMode.OFF,
    /** Selected ringtone ID (bundled tone ID on iOS; content URI string on Android). */
    val ringtoneId: String = DEFAULT_RINGTONE_ID,
    /** Display label for the selected ringtone. */
    val ringtoneName: String = DEFAULT_RINGTONE_NAME,
    /**
     * When true and [mode] supports sound (`ADHAN`, `RINGTONE`, `TONE`), schedules a
     * full-screen intrusive alarm (AlarmKit on iOS 26+, AlarmManager on Android).
     */
    val intrusiveAlarm: Boolean = false,
    /** Minutes before prayer start (0 = off, otherwise 10, 15 or 30). */
    val remindBeforeMinutes: Int = 0,
    /** Fajr-only: minutes before Sunrise (0 = off, otherwise 10, 15 or 30). */
    val remindBeforeSunriseMinutes: Int = 0,
) {
    /** True when the mode produces sound (and therefore supports [intrusiveAlarm]). */
    val supportsSound: Boolean
        get() = mode == PrayerAlertMode.ADHAN ||
            mode == PrayerAlertMode.RINGTONE ||
            mode == PrayerAlertMode.TONE

    /** True when an intrusive alarm should actually be scheduled for this prayer. */
    val isAlarmActive: Boolean
        get() = intrusiveAlarm && supportsSound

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

    fun hasAnyIntrusiveAlarm(): Boolean =
        OBLIGATORY_PRAYERS.any { forPrayer(it).isAlarmActive }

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

/** A single concrete local alert ready to be scheduled by Android or iOS. */
data class ScheduledPrayerNotification(
    val id: String,
    val prayer: PrayerName,
    val kind: ScheduledNotificationKind,
    val triggerAtEpochMillis: Long,
    val mode: PrayerAlertMode,
    val ringtoneId: String = DEFAULT_RINGTONE_ID,
    val useIntrusiveAlarm: Boolean = false,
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
