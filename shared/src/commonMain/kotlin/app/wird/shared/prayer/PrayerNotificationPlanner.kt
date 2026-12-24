package app.wird.shared.prayer

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Pure, deterministic planner that turns prayer settings + per-prayer alert preferences
 * into a chronologically sorted list of future local notifications / alarms.
 *
 * iOS caps pending local notifications at 64 per app; passing [maxNotifications] = [IOS_MAX_PENDING]
 * guarantees the nearest ~6 days are always filled first.
 */
object PrayerNotificationPlanner {

    const val IOS_MAX_PENDING: Int = 64
    const val IOS_MAX_ALARMS: Int = 25
    const val ANDROID_DEFAULT_MAX: Int = 120
    const val DEFAULT_DAYS_AHEAD: Int = 14
    const val NOTIFICATION_ID_PREFIX: String = "wird.prayer."

    fun buildPlan(
        prayerSettings: PrayerSettings,
        notificationSettings: PrayerNotificationSettings,
        nowEpochMillis: Long,
        timeZoneId: String,
        maxNotifications: Int = IOS_MAX_PENDING,
        maxDaysAhead: Int = DEFAULT_DAYS_AHEAD,
    ): List<ScheduledPrayerNotification> {
        if (maxNotifications <= 0 || maxDaysAhead < 0) return emptyList()
        if (!notificationSettings.hasAnyEnabledAlert()) return emptyList()

        val zone = TimeZone.of(timeZoneId)
        val today = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(zone).date
        val planned = mutableListOf<ScheduledPrayerNotification>()

        for (dayOffset in 0..maxDaysAhead) {
            val date = today.plus(dayOffset, DateTimeUnit.DAY)
            val dateKey = date.toString()
            val schedule = PrayerCalculator.scheduleFor(
                date = date,
                latitude = prayerSettings.latitude,
                longitude = prayerSettings.longitude,
                method = prayerSettings.method,
                madhab = prayerSettings.madhab,
            )

            for (prayer in OBLIGATORY_PRAYERS) {
                val config = notificationSettings.forPrayer(prayer)
                val prayerTimeMillis = schedule.timeOf(prayer)
                val prayerTitle = displayName(prayer)

                if (config.mode != PrayerAlertMode.OFF && prayerTimeMillis > nowEpochMillis) {
                    planned += ScheduledPrayerNotification(
                        id = "${NOTIFICATION_ID_PREFIX}${prayer.name.lowercase()}.$dateKey.main",
                        prayer = prayer,
                        kind = ScheduledNotificationKind.PRAYER_TIME,
                        triggerAtEpochMillis = prayerTimeMillis,
                        mode = config.mode,
                        ringtoneId = config.ringtoneId,
                        useIntrusiveAlarm = config.isAlarmActive,
                        title = prayerTitle,
                        body = "Time for $prayerTitle",
                    )
                }

                if (config.remindBeforeMinutes > 0) {
                    val trigger = prayerTimeMillis - config.remindBeforeMinutes * MILLIS_PER_MINUTE
                    if (trigger > nowEpochMillis) {
                        planned += ScheduledPrayerNotification(
                            id = "${NOTIFICATION_ID_PREFIX}${prayer.name.lowercase()}.$dateKey.before",
                            prayer = prayer,
                            kind = ScheduledNotificationKind.REMINDER_BEFORE_PRAYER,
                            triggerAtEpochMillis = trigger,
                            mode = reminderModeFor(config.mode),
                            useIntrusiveAlarm = false,
                            title = "$prayerTitle in ${config.remindBeforeMinutes} min",
                            body = "$prayerTitle prayer begins in ${config.remindBeforeMinutes} minutes",
                            minutesBefore = config.remindBeforeMinutes,
                        )
                    }
                }

                if (prayer == PrayerName.FAJR && config.remindBeforeSunriseMinutes > 0) {
                    val sunriseMillis = schedule.timeOf(PrayerName.SUNRISE)
                    val trigger = sunriseMillis - config.remindBeforeSunriseMinutes * MILLIS_PER_MINUTE
                    if (trigger > nowEpochMillis) {
                        planned += ScheduledPrayerNotification(
                            id = "${NOTIFICATION_ID_PREFIX}fajr.$dateKey.sunrise",
                            prayer = PrayerName.FAJR,
                            kind = ScheduledNotificationKind.REMINDER_BEFORE_SUNRISE,
                            triggerAtEpochMillis = trigger,
                            mode = reminderModeFor(config.mode),
                            useIntrusiveAlarm = false,
                            title = "Sunrise in ${config.remindBeforeSunriseMinutes} min",
                            body = "Fajr ends at sunrise in ${config.remindBeforeSunriseMinutes} minutes",
                            minutesBefore = config.remindBeforeSunriseMinutes,
                        )
                    }
                }
            }
        }

        return planned
            .sortedWith(compareBy({ it.triggerAtEpochMillis }, { it.id }))
            .take(maxNotifications)
    }

    /** Reminders stay silent if the prayer itself is silent; otherwise use a short tone. */
    private fun reminderModeFor(mainMode: PrayerAlertMode): PrayerAlertMode =
        if (mainMode == PrayerAlertMode.SILENT) PrayerAlertMode.SILENT else PrayerAlertMode.TONE

    private fun displayName(prayer: PrayerName): String = when (prayer) {
        PrayerName.FAJR -> "Fajr"
        PrayerName.SUNRISE -> "Sunrise"
        PrayerName.DHUHR -> "Dhuhr"
        PrayerName.ASR -> "Asr"
        PrayerName.MAGHRIB -> "Maghrib"
        PrayerName.ISHA -> "Isha"
    }

    private const val MILLIS_PER_MINUTE = 60_000L
}
