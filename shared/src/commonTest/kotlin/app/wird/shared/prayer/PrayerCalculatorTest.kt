package app.wird.shared.prayer

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrayerCalculatorTest {
    private val lat = 33.6844
    private val lon = 73.0479
    private val zoneId = "Asia/Karachi"
    private val zone = TimeZone.of(zoneId)
    private val date = LocalDate(2026, 12, 5)

    private fun schedule(madhab: AsrMadhab = AsrMadhab.HANAFI) =
        PrayerCalculator.scheduleFor(date, lat, lon, PrayerMethod.KARACHI, madhab)

    private fun at(hour: Int, minute: Int, d: LocalDate = date): Long =
        LocalDateTime(d.year, d.month.ordinal + 1, d.day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun snapshot(now: Long) =
        PrayerCalculator.getSnapshot(lat, lon, PrayerMethod.KARACHI, AsrMadhab.HANAFI, now, zoneId)

    @Test
    fun hanafiAsrIsLaterThanShafi() {
        val hanafi = schedule(AsrMadhab.HANAFI).timeOf(PrayerName.ASR)
        val shafi = schedule(AsrMadhab.SHAFI).timeOf(PrayerName.ASR)
        assertTrue(hanafi > shafi, "Hanafi Asr ($hanafi) must be after Shafi'i Asr ($shafi)")
        // Other prayers are unaffected by madhab.
        assertEquals(schedule(AsrMadhab.HANAFI).timeOf(PrayerName.DHUHR), schedule(AsrMadhab.SHAFI).timeOf(PrayerName.DHUHR))
    }

    @Test
    fun scheduleIsChronologicalWithLastThirdAfterIsha() {
        val s = schedule()
        assertEquals(
            listOf(PrayerName.FAJR, PrayerName.SUNRISE, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA),
            s.times.map { it.name },
        )
        assertEquals(s.times.sortedBy { it.epochMillis }, s.times)
        assertTrue(s.lastThirdOfNightEpochMillis > s.timeOf(PrayerName.ISHA))
        assertTrue(s.lastThirdOfNightEpochMillis < at(6, 0, LocalDate(2026, 12, 6)))
    }

    @Test
    fun qiblaBearingMatchesExpectedAzimuth() {
        // Reference great-circle initial bearings to the Kaaba (21.4225N, 39.8262E).
        assertEquals(255.91, PrayerCalculator.qiblaBearing(33.6844, 73.0479), 0.1)   // Islamabad
        assertEquals(58.48, PrayerCalculator.qiblaBearing(40.7128, -74.0060), 0.1)   // New York
        assertEquals(118.99, PrayerCalculator.qiblaBearing(51.5074, -0.1278), 0.1)   // London
        assertEquals(295.15, PrayerCalculator.qiblaBearing(-6.2088, 106.8456), 0.1)  // Jakarta
        assertEquals(277.50, PrayerCalculator.qiblaBearing(-33.8688, 151.2093), 0.1) // Sydney
    }

    @Test
    fun qiblaBearingIsAlwaysInRange() {
        for (la in -90..90 step 15) for (lo in -180..180 step 20) {
            val b = PrayerCalculator.qiblaBearing(la.toDouble(), lo.toDouble())
            assertTrue(b >= 0.0 && b < 360.0, "bearing $b out of range for $la,$lo")
        }
    }

    @Test
    fun nextPrayerResolvesDaytimeTransitions() {
        val s = schedule()
        fun next(now: Long) = snapshot(now).nextPrayer

        assertEquals(PrayerName.FAJR, next(s.timeOf(PrayerName.FAJR) - 60_000))
        // Between Fajr and Dhuhr (including Sunrise) the next prayer is Dhuhr.
        assertEquals(PrayerName.DHUHR, next(s.timeOf(PrayerName.FAJR) + 60_000))
        assertEquals(PrayerName.DHUHR, next(s.timeOf(PrayerName.SUNRISE) + 60_000))
        assertEquals(PrayerName.ASR, next(s.timeOf(PrayerName.DHUHR) + 60_000))
        assertEquals(PrayerName.MAGHRIB, next(s.timeOf(PrayerName.ASR) + 60_000))
        assertEquals(PrayerName.ISHA, next(s.timeOf(PrayerName.MAGHRIB) + 60_000))
        // Exactly at a prayer time, that prayer has begun, so the next one is the following prayer.
        assertEquals(PrayerName.ASR, next(s.timeOf(PrayerName.DHUHR)))

        val mid = snapshot(s.timeOf(PrayerName.DHUHR) + 60_000)
        assertFalse(mid.isNextPrayerTomorrow)
        assertEquals(PrayerName.DHUHR, mid.currentPrayer)
        assertEquals(s.timeOf(PrayerName.ASR), mid.nextPrayerEpochMillis)
        assertEquals(s.timeOf(PrayerName.ASR) - mid.nowEpochMillis, mid.remainingMillis)
    }

    @Test
    fun currentPrayerIsNullBeforeFajrAndBetweenSunriseAndDhuhr() {
        val s = schedule()
        assertNull(snapshot(s.timeOf(PrayerName.FAJR) - 60_000).currentPrayer)
        assertEquals(PrayerName.FAJR, snapshot(s.timeOf(PrayerName.FAJR) + 60_000).currentPrayer)
        assertNull(snapshot(s.timeOf(PrayerName.SUNRISE) + 60_000).currentPrayer)
    }

    @Test
    fun nextPrayerRollsOverToTomorrowFajrAfterIsha() {
        val today = schedule()
        val tomorrow = PrayerCalculator.scheduleFor(
            LocalDate(2026, 12, 6), lat, lon, PrayerMethod.KARACHI, AsrMadhab.HANAFI,
        )
        val now = today.timeOf(PrayerName.ISHA) + 60_000
        val snap = snapshot(now)

        assertEquals(PrayerName.FAJR, snap.nextPrayer)
        assertTrue(snap.isNextPrayerTomorrow)
        assertEquals(PrayerName.ISHA, snap.currentPrayer)
        assertEquals(tomorrow.timeOf(PrayerName.FAJR), snap.nextPrayerEpochMillis)
        assertEquals(tomorrow.timeOf(PrayerName.FAJR) - now, snap.remainingMillis)
        assertTrue(snap.remainingMillis > 0)

        // Late evening still counts as "today"; after local midnight, today's Fajr is next.
        val lateNight = snapshot(at(23, 59))
        assertTrue(lateNight.isNextPrayerTomorrow)
        val afterMidnight = snapshot(at(0, 30, LocalDate(2026, 12, 6)))
        assertFalse(afterMidnight.isNextPrayerTomorrow)
        assertEquals(PrayerName.FAJR, afterMidnight.nextPrayer)
        assertEquals(tomorrow.timeOf(PrayerName.FAJR), afterMidnight.nextPrayerEpochMillis)
    }

    @Test
    fun snapshotIsStatelessAndDeterministic() {
        val now = at(12, 0)
        assertEquals(snapshot(now), snapshot(now))
        assertNotNull(snapshot(now).schedule.times.firstOrNull())
    }

    @Test
    fun jaafriUsesLevaInstituteAnglesWithPostSunsetMaghrib() {
        val karachi = PrayerCalculator.scheduleFor(date, lat, lon, PrayerMethod.KARACHI, AsrMadhab.SHAFI)
        val jaafri = PrayerCalculator.scheduleFor(date, lat, lon, PrayerMethod.JAAFRI, AsrMadhab.SHAFI)

        // Chronological order preserved.
        assertEquals(jaafri.times.sortedBy { it.epochMillis }, jaafri.times)

        // Fajr 16° is later than Karachi 18°.
        assertTrue(jaafri.timeOf(PrayerName.FAJR) > karachi.timeOf(PrayerName.FAJR))
        // Sunrise and Dhuhr match (same astronomical event + 1-min safety adjustment).
        assertEquals(karachi.timeOf(PrayerName.SUNRISE), jaafri.timeOf(PrayerName.SUNRISE))
        assertEquals(karachi.timeOf(PrayerName.DHUHR), jaafri.timeOf(PrayerName.DHUHR))
        // Asr respects passed madhab.
        assertEquals(karachi.timeOf(PrayerName.ASR), jaafri.timeOf(PrayerName.ASR))
        // Maghrib is at 4° below the horizon: roughly 15–25 minutes after sunset (Karachi Maghrib).
        val maghribDiffMin = (jaafri.timeOf(PrayerName.MAGHRIB) - karachi.timeOf(PrayerName.MAGHRIB)) / 60_000L
        assertTrue(maghribDiffMin in 12..30, "Expected Jaafri Maghrib 12–30m after sunset, got ${maghribDiffMin}m")
        // Isha 14° is earlier than Karachi 18°, and strictly after Maghrib.
        assertTrue(jaafri.timeOf(PrayerName.ISHA) < karachi.timeOf(PrayerName.ISHA))
        assertTrue(jaafri.timeOf(PrayerName.ISHA) > jaafri.timeOf(PrayerName.MAGHRIB))

        // Last third of the night lies between Isha and tomorrow's Fajr and matches 2/3 of Jaafri night.
        val tomorrowJaafri = PrayerCalculator.scheduleFor(
            LocalDate(2026, 12, 6), lat, lon, PrayerMethod.JAAFRI, AsrMadhab.SHAFI,
        )
        assertTrue(jaafri.lastThirdOfNightEpochMillis > jaafri.timeOf(PrayerName.ISHA))
        assertTrue(jaafri.lastThirdOfNightEpochMillis < tomorrowJaafri.timeOf(PrayerName.FAJR))
        val expectedLastThird = jaafri.timeOf(PrayerName.MAGHRIB) +
            ((tomorrowJaafri.timeOf(PrayerName.FAJR) - jaafri.timeOf(PrayerName.MAGHRIB)) * 2.0 / 3.0).toLong()
        assertTrue(
            kotlin.math.abs(jaafri.lastThirdOfNightEpochMillis - expectedLastThird) <= 60_000L,
            "lastThird must be within 1 minute of 2/3 between Jaafri Maghrib and tomorrow Fajr",
        )
    }

    @Test
    fun jaafriHandlesUtcMidnightWrapAndHighLatitudes() {
        // New York in June: sunset & Maghrib occur after 00:00 UTC the next calendar day.
        val nycSummer = PrayerCalculator.scheduleFor(
            LocalDate(2026, 6, 21), 40.7128, -74.0060, PrayerMethod.JAAFRI, AsrMadhab.SHAFI,
        )
        assertEquals(nycSummer.times.sortedBy { it.epochMillis }, nycSummer.times)
        val nycKarachi = PrayerCalculator.scheduleFor(
            LocalDate(2026, 6, 21), 40.7128, -74.0060, PrayerMethod.KARACHI, AsrMadhab.SHAFI,
        )
        val nycMaghribDiffMin = (nycSummer.timeOf(PrayerName.MAGHRIB) - nycKarachi.timeOf(PrayerName.MAGHRIB)) / 60_000L
        assertTrue(nycMaghribDiffMin in 15..40, "Expected NYC Jaafri Maghrib 15–40m after sunset, got ${nycMaghribDiffMin}m")

        // Reykjavik in summer (sun sets, but deep twilight never occurs): must stay chronological.
        val highLat = PrayerCalculator.scheduleFor(
            LocalDate(2026, 6, 21), 64.1466, -21.9426, PrayerMethod.JAAFRI, AsrMadhab.SHAFI,
        )
        assertEquals(highLat.times.sortedBy { it.epochMillis }, highLat.times)
    }

    @Test
    fun nextScheduleEventIncludesSunriseAndRollsOverAfterIsha() {
        val s = schedule()
        fun event(now: Long) =
            PrayerCalculator.nextScheduleEvent(lat, lon, PrayerMethod.KARACHI, AsrMadhab.HANAFI, now, zoneId)

        val beforeFajr = event(s.timeOf(PrayerName.FAJR) - 60_000)
        assertEquals(PrayerName.FAJR, beforeFajr.name)
        assertFalse(beforeFajr.isTomorrow)

        val afterFajr = event(s.timeOf(PrayerName.FAJR) + 60_000)
        assertEquals(PrayerName.SUNRISE, afterFajr.name)
        assertEquals(s.timeOf(PrayerName.SUNRISE), afterFajr.epochMillis)
        assertFalse(afterFajr.isTomorrow)

        val afterSunrise = event(s.timeOf(PrayerName.SUNRISE) + 60_000)
        assertEquals(PrayerName.DHUHR, afterSunrise.name)
        assertFalse(afterSunrise.isTomorrow)

        val afterIsha = event(s.timeOf(PrayerName.ISHA) + 60_000)
        val tomorrow = PrayerCalculator.scheduleFor(
            LocalDate(2026, 12, 6), lat, lon, PrayerMethod.KARACHI, AsrMadhab.HANAFI,
        )
        assertEquals(PrayerName.FAJR, afterIsha.name)
        assertTrue(afterIsha.isTomorrow)
        assertEquals(tomorrow.timeOf(PrayerName.FAJR), afterIsha.epochMillis)
    }
}
