package app.wird.shared.prayer

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.Qibla
import com.batoulapps.adhan2.SunnahTimes
import com.batoulapps.adhan2.data.CalendarUtil
import com.batoulapps.adhan2.data.DateComponents
import com.batoulapps.adhan2.data.TimeComponents
import com.batoulapps.adhan2.internal.SolarTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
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
        val maghrib: Instant
        val lastThirdOfNight: Instant
        if (method == PrayerMethod.JAAFRI) {
            maghrib = jaafriMaghrib(coordinates, components, params, times)
            val tomorrow = date.plus(1, DateTimeUnit.DAY)
            val tomorrowFajr = PrayerTimes(
                coordinates,
                DateComponents(tomorrow.year, tomorrow.month.ordinal + 1, tomorrow.day),
                params,
            ).fajr
            lastThirdOfNight = lastThirdOfNight(maghrib, tomorrowFajr)
        } else {
            maghrib = times.maghrib
            lastThirdOfNight = SunnahTimes(times).lastThirdOfTheNight
        }
        return PrayerSchedule(
            date = date.toString(),
            times = listOf(
                PrayerTime(PrayerName.FAJR, times.fajr.toEpochMilliseconds()),
                PrayerTime(PrayerName.SUNRISE, times.sunrise.toEpochMilliseconds()),
                PrayerTime(PrayerName.DHUHR, times.dhuhr.toEpochMilliseconds()),
                PrayerTime(PrayerName.ASR, times.asr.toEpochMilliseconds()),
                PrayerTime(PrayerName.MAGHRIB, maghrib.toEpochMilliseconds()),
                PrayerTime(PrayerName.ISHA, times.isha.toEpochMilliseconds()),
            ),
            lastThirdOfNightEpochMillis = lastThirdOfNight.toEpochMilliseconds(),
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
        val tomorrowSchedule: PrayerSchedule?
        if (upcoming != null) {
            next = upcoming
            tomorrow = false
            tomorrowSchedule = null
        } else {
            val nextDay = scheduleFor(
                today.plus(1, DateTimeUnit.DAY), latitude, longitude, method, madhab,
            )
            tomorrowSchedule = nextDay
            next = PrayerTime(PrayerName.FAJR, nextDay.timeOf(PrayerName.FAJR))
            tomorrow = true
        }

        val progress = computeProgress(
            today = today,
            schedule = schedule,
            tomorrowSchedule = tomorrowSchedule,
            nowEpochMillis = nowEpochMillis,
            latitude = latitude,
            longitude = longitude,
            method = method,
            madhab = madhab,
        )

        return PrayerSnapshot(
            nowEpochMillis = nowEpochMillis,
            schedule = schedule,
            currentPrayer = currentPrayer(schedule, nowEpochMillis),
            nextPrayer = next.name,
            nextPrayerEpochMillis = next.epochMillis,
            isNextPrayerTomorrow = tomorrow,
            remainingMillis = (next.epochMillis - nowEpochMillis).coerceAtLeast(0L),
            qiblaBearing = qiblaBearing(latitude, longitude),
            progress = progress,
        )
    }

    private fun computeProgress(
        today: LocalDate,
        schedule: PrayerSchedule,
        tomorrowSchedule: PrayerSchedule?,
        nowEpochMillis: Long,
        latitude: Double,
        longitude: Double,
        method: PrayerMethod,
        madhab: AsrMadhab,
    ): PrayerProgress {
        val fajr = schedule.timeOf(PrayerName.FAJR)
        val sunrise = schedule.timeOf(PrayerName.SUNRISE)
        val dhuhr = schedule.timeOf(PrayerName.DHUHR)
        val asr = schedule.timeOf(PrayerName.ASR)
        val maghrib = schedule.timeOf(PrayerName.MAGHRIB)
        val isha = schedule.timeOf(PrayerName.ISHA)

        val startName: PrayerName
        val endName: PrayerName
        val startMillis: Long
        val endMillis: Long
        val skyPhase: SkyPhase
        val skyStartMillis: Long
        val skyEndMillis: Long
        var lastThird: Long? = null

        when {
            nowEpochMillis < fajr -> {
                val yesterday = scheduleFor(
                    today.plus(-1, DateTimeUnit.DAY), latitude, longitude, method, madhab,
                )
                val yesterdayIsha = yesterday.timeOf(PrayerName.ISHA)
                val yesterdayLastThird = yesterday.lastThirdOfNightEpochMillis
                startName = PrayerName.ISHA
                endName = PrayerName.FAJR
                startMillis = yesterdayIsha
                endMillis = fajr
                lastThird = yesterdayLastThird
                if (nowEpochMillis < yesterdayLastThird) {
                    skyPhase = SkyPhase.ISHA_TO_LAST_THIRD
                    skyStartMillis = yesterdayIsha
                    skyEndMillis = yesterdayLastThird
                } else {
                    skyPhase = SkyPhase.LAST_THIRD_TO_FAJR
                    skyStartMillis = yesterdayLastThird
                    skyEndMillis = fajr
                }
            }
            nowEpochMillis < sunrise -> {
                startName = PrayerName.FAJR
                endName = PrayerName.SUNRISE
                startMillis = fajr
                endMillis = sunrise
                skyPhase = SkyPhase.FAJR_TO_SUNRISE
                skyStartMillis = fajr
                skyEndMillis = sunrise
            }
            nowEpochMillis < dhuhr -> {
                startName = PrayerName.SUNRISE
                endName = PrayerName.DHUHR
                startMillis = sunrise
                endMillis = dhuhr
                skyPhase = SkyPhase.SUNRISE_TO_ASR
                skyStartMillis = sunrise
                skyEndMillis = asr
            }
            nowEpochMillis < asr -> {
                startName = PrayerName.DHUHR
                endName = PrayerName.ASR
                startMillis = dhuhr
                endMillis = asr
                skyPhase = SkyPhase.SUNRISE_TO_ASR
                skyStartMillis = sunrise
                skyEndMillis = asr
            }
            nowEpochMillis < maghrib -> {
                startName = PrayerName.ASR
                endName = PrayerName.MAGHRIB
                startMillis = asr
                endMillis = maghrib
                skyPhase = SkyPhase.ASR_TO_MAGHRIB
                skyStartMillis = asr
                skyEndMillis = maghrib
            }
            nowEpochMillis < isha -> {
                startName = PrayerName.MAGHRIB
                endName = PrayerName.ISHA
                startMillis = maghrib
                endMillis = isha
                skyPhase = SkyPhase.MAGHRIB_TO_ISHA
                skyStartMillis = maghrib
                skyEndMillis = isha
            }
            else -> {
                val nextDay = tomorrowSchedule ?: scheduleFor(
                    today.plus(1, DateTimeUnit.DAY), latitude, longitude, method, madhab,
                )
                val tomorrowFajr = nextDay.timeOf(PrayerName.FAJR)
                val tonightLastThird = schedule.lastThirdOfNightEpochMillis
                startName = PrayerName.ISHA
                endName = PrayerName.FAJR
                startMillis = isha
                endMillis = tomorrowFajr
                lastThird = tonightLastThird
                if (nowEpochMillis < tonightLastThird) {
                    skyPhase = SkyPhase.ISHA_TO_LAST_THIRD
                    skyStartMillis = isha
                    skyEndMillis = tonightLastThird
                } else {
                    skyPhase = SkyPhase.LAST_THIRD_TO_FAJR
                    skyStartMillis = tonightLastThird
                    skyEndMillis = tomorrowFajr
                }
            }
        }

        val span = (endMillis - startMillis).coerceAtLeast(1L)
        val fraction = ((nowEpochMillis - startMillis).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
        val skySpan = (skyEndMillis - skyStartMillis).coerceAtLeast(1L)
        val skyProgress = ((nowEpochMillis - skyStartMillis).toDouble() / skySpan.toDouble()).coerceIn(0.0, 1.0)
        return PrayerProgress(
            startName = startName,
            endName = endName,
            startEpochMillis = startMillis,
            endEpochMillis = endMillis,
            fraction = fraction,
            skyPhase = skyPhase,
            skyProgress = skyProgress,
            lastThirdEpochMillis = lastThird,
            isInLastThird = lastThird != null && nowEpochMillis >= lastThird,
        )
    }

    /**
     * Resolves the next entry on the full timeline including [PrayerName.SUNRISE].
     * After Isha, rolls over to tomorrow's Fajr with [UpcomingPrayerEvent.isTomorrow] set to `true`.
     */
    fun nextScheduleEvent(
        latitude: Double,
        longitude: Double,
        method: PrayerMethod,
        madhab: AsrMadhab,
        nowEpochMillis: Long,
        timeZoneId: String,
    ): UpcomingPrayerEvent {
        val zone = TimeZone.of(timeZoneId)
        val today = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(zone).date
        val todaySchedule = scheduleFor(today, latitude, longitude, method, madhab)
        val upcoming = todaySchedule.times.firstOrNull { it.epochMillis > nowEpochMillis }
        return if (upcoming != null) {
            UpcomingPrayerEvent(
                name = upcoming.name,
                epochMillis = upcoming.epochMillis,
                isTomorrow = false,
                schedule = todaySchedule,
            )
        } else {
            val tomorrowSchedule = scheduleFor(
                today.plus(1, DateTimeUnit.DAY), latitude, longitude, method, madhab,
            )
            val fajr = tomorrowSchedule.times.first { it.name == PrayerName.FAJR }
            UpcomingPrayerEvent(
                name = fajr.name,
                epochMillis = fajr.epochMillis,
                isTomorrow = true,
                schedule = tomorrowSchedule,
            )
        }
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
            PrayerMethod.KARACHI -> CalculationMethod.KARACHI.parameters
            PrayerMethod.MWL -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            PrayerMethod.ISNA -> CalculationMethod.NORTH_AMERICA.parameters
            PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA.parameters
            PrayerMethod.DUBAI -> CalculationMethod.DUBAI.parameters
            PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN.parameters
            // adhan2 0.0.7 lacks a Ja'fari/Tehran preset and a maghribAngle field.
            // Use OTHER with Leva Institute (Qom) Fajr/Isha angles; Maghrib (4°) is computed below.
            PrayerMethod.JAAFRI -> CalculationMethod.OTHER.parameters.copy(
                fajrAngle = JAAFRI_FAJR_ANGLE,
                ishaAngle = JAAFRI_ISHA_ANGLE,
                methodAdjustments = PrayerAdjustments(dhuhr = 1),
            )
        }
        return base.copy(
            madhab = when (madhab) {
                AsrMadhab.HANAFI -> Madhab.HANAFI
                AsrMadhab.SHAFI -> Madhab.SHAFI
            },
            highLatitudeRule = HighLatitudeRule.recommendedFor(coordinates),
        )
    }

    /**
     * Computes Ja'fari (Twelver) Maghrib at [JAAFRI_MAGHRIB_ANGLE] below the western horizon.
     * Falls back to sunset (`times.maghrib`) and clamps to `[times.maghrib, times.isha]` so
     * high-latitude dates always stay chronological.
     */
    private fun jaafriMaghrib(
        coordinates: Coordinates,
        components: DateComponents,
        params: CalculationParameters,
        times: PrayerTimes,
    ): Instant {
        val hours = SolarTime(components, coordinates)
            .timeForSolarAngle(-JAAFRI_MAGHRIB_ANGLE, afterTransit = true)
        val candidate = TimeComponents.fromDouble(hours)?.let { tc ->
            CalendarUtil.roundedMinute(tc.dateComponents(components), params.rounding)
                .toInstant(TimeZone.UTC)
        } ?: return times.maghrib
        return when {
            candidate < times.maghrib -> times.maghrib
            candidate > times.isha -> times.isha
            else -> candidate
        }
    }

    /** Matches adhan2's [SunnahTimes] formula (2/3 of the night, rounded to the nearest minute). */
    private fun lastThirdOfNight(maghrib: Instant, tomorrowFajr: Instant): Instant {
        val nightSeconds = (tomorrowFajr.toEpochMilliseconds() - maghrib.toEpochMilliseconds()) / 1_000L
        val offsetSeconds = (nightSeconds * (2.0 / 3.0)).toInt()
        val raw = CalendarUtil.add(maghrib, offsetSeconds, DateTimeUnit.SECOND)
        return CalendarUtil.roundedMinute(raw).toInstant(TimeZone.UTC)
    }

    // Leva Research Institute, Qom (Shia Ithna-Ashari / Ja'fari).
    private const val JAAFRI_FAJR_ANGLE = 16.0
    private const val JAAFRI_MAGHRIB_ANGLE = 4.0
    private const val JAAFRI_ISHA_ANGLE = 14.0

    /** Obligatory prayers in order; Sunrise is intentionally excluded. */
    private val NEXT_PRAYER_ORDER = listOf(
        PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA,
    )
}
