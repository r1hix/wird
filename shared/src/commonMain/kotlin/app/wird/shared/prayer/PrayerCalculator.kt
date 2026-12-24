package app.wird.shared.prayer

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.Qibla
import com.batoulapps.adhan2.SunnahTimes
import com.batoulapps.adhan2.data.DateComponents
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Stateless, synchronous wrapper around adhan2. Safe to call from any thread, and directly
 * from Swift (`PrayerCalculator.shared`) for WidgetKit / ActivityKit timelines.
 */
object PrayerCalculator {

    /** Computes the schedule for a local calendar [date]. */
    fun scheduleFor(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        method: PrayerMethod,
        madhab: AsrMadhab,
    ): PrayerSchedule {
        val coordinates = Coordinates(latitude, longitude)
        val components = DateComponents(date.year, date.month.ordinal + 1, date.day)
        val params = parametersFor(coordinates, method, madhab)
        val times = PrayerTimes(coordinates, components, params)
        val sunnah = SunnahTimes(times)
        return PrayerSchedule(
            date = date.toString(),
            times = listOf(
                PrayerTime(PrayerName.FAJR, times.fajr.toEpochMilliseconds()),
                PrayerTime(PrayerName.SUNRISE, times.sunrise.toEpochMilliseconds()),
                PrayerTime(PrayerName.DHUHR, times.dhuhr.toEpochMilliseconds()),
                PrayerTime(PrayerName.ASR, times.asr.toEpochMilliseconds()),
                PrayerTime(PrayerName.MAGHRIB, times.maghrib.toEpochMilliseconds()),
                PrayerTime(PrayerName.ISHA, times.isha.toEpochMilliseconds()),
            ),
            lastThirdOfNightEpochMillis = sunnah.lastThirdOfTheNight.toEpochMilliseconds(),
        )
    }

    /** Qibla bearing from true north in degrees, `0.0 <= bearing < 360.0`. */
    fun qiblaBearing(latitude: Double, longitude: Double): Double {
        val raw = Qibla(Coordinates(latitude, longitude)).direction
        val normalized = ((raw % 360.0) + 360.0) % 360.0
        return if (normalized >= 360.0) 0.0 else normalized
    }

    /**
     * Resolves the full state at [nowEpochMillis] for the local day in [timeZoneId].
     * After Isha, the next prayer rolls over to tomorrow's Fajr.
     */
    fun getSnapshot(
        latitude: Double,
        longitude: Double,
        method: PrayerMethod,
        madhab: AsrMadhab,
        nowEpochMillis: Long,
        timeZoneId: String,
    ): PrayerSnapshot {
        val zone = TimeZone.of(timeZoneId)
        val today = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(zone).date
        val schedule = scheduleFor(today, latitude, longitude, method, madhab)

        val upcoming = NEXT_PRAYER_ORDER
            .map { PrayerTime(it, schedule.timeOf(it)) }
            .firstOrNull { it.epochMillis > nowEpochMillis }

        val next: PrayerTime
        val tomorrow: Boolean
        if (upcoming != null) {
            next = upcoming
            tomorrow = false
        } else {
            val tomorrowSchedule = scheduleFor(
                today.plus(1, DateTimeUnit.DAY), latitude, longitude, method, madhab,
            )
            next = PrayerTime(PrayerName.FAJR, tomorrowSchedule.timeOf(PrayerName.FAJR))
            tomorrow = true
        }

        return PrayerSnapshot(
            nowEpochMillis = nowEpochMillis,
            schedule = schedule,
            currentPrayer = currentPrayer(schedule, nowEpochMillis),
            nextPrayer = next.name,
            nextPrayerEpochMillis = next.epochMillis,
            isNextPrayerTomorrow = tomorrow,
            remainingMillis = (next.epochMillis - nowEpochMillis).coerceAtLeast(0L),
            qiblaBearing = qiblaBearing(latitude, longitude),
        )
    }

    private fun currentPrayer(schedule: PrayerSchedule, now: Long): PrayerName? {
        val last = NEXT_PRAYER_ORDER.lastOrNull { schedule.timeOf(it) <= now } ?: return null
        // Fajr's window closes at sunrise; the gap until Dhuhr belongs to no prayer.
        if (last == PrayerName.FAJR && now >= schedule.timeOf(PrayerName.SUNRISE)) return null
        return last
    }

    private fun parametersFor(
        coordinates: Coordinates,
        method: PrayerMethod,
        madhab: AsrMadhab,
    ): CalculationParameters {
        val base = when (method) {
            PrayerMethod.KARACHI -> CalculationMethod.KARACHI
            PrayerMethod.MWL -> CalculationMethod.MUSLIM_WORLD_LEAGUE
            PrayerMethod.ISNA -> CalculationMethod.NORTH_AMERICA
            PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA
            PrayerMethod.DUBAI -> CalculationMethod.DUBAI
            PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN
        }.parameters
        return base.copy(
            madhab = when (madhab) {
                AsrMadhab.HANAFI -> Madhab.HANAFI
                AsrMadhab.SHAFI -> Madhab.SHAFI
            },
            highLatitudeRule = HighLatitudeRule.recommendedFor(coordinates),
        )
    }

    /** Obligatory prayers in order; Sunrise is intentionally excluded. */
    private val NEXT_PRAYER_ORDER = listOf(
        PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA,
    )
}
