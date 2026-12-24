package app.wird.shared.prayer

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PrayerStateTest {
    private val zoneId = "Asia/Karachi"

    @Test
    fun repositorySeedsIslamabadAndPersists() {
        val store = MapSettings()
        val repo = PrayerSettingsRepository(store)
        assertEquals(33.6844, repo.latitude)
        assertEquals(73.0479, repo.longitude)
        assertEquals("Islamabad", repo.cityName)
        assertEquals(PrayerMethod.KARACHI, repo.method)
        assertTrue(repo.settings.value.isDefaultLocation)

        repo.setLocation(51.5074, -0.1278, "London")
        repo.setMethod(PrayerMethod.JAAFRI)
        repo.setMadhab(AsrMadhab.SHAFI)

        val reloaded = PrayerSettingsRepository(store).settings.value
        assertEquals(51.5074, reloaded.latitude)
        assertEquals("London", reloaded.cityName)
        assertEquals(PrayerMethod.JAAFRI, reloaded.method)
        assertEquals(AsrMadhab.SHAFI, reloaded.madhab)
        assertEquals(false, reloaded.isDefaultLocation)
    }

    @Test
    fun repositoryIgnoresInvalidCoordinates() {
        val repo = PrayerSettingsRepository(MapSettings())
        repo.setLocation(91.0, 0.0, "Nowhere")
        repo.setLocation(Double.NaN, 0.0, "Nowhere")
        assertEquals("Islamabad", repo.cityName)
    }

    @Test
    fun viewModelReactsToActionsAndRollsOverAfterIsha() = runTest {
        val repo = PrayerSettingsRepository(MapSettings())
        val zone = TimeZone.of(zoneId)
        val ishaToday = PrayerCalculator.scheduleFor(
            kotlinx.datetime.LocalDate(2026, 12, 5), repo.latitude, repo.longitude, repo.method, repo.madhab,
        ).timeOf(PrayerName.ISHA)
        val start = ishaToday - 30_000 // 30s before Isha
        val vm = PrayerViewModel(
            repository = repo,
            notificationRepository = PrayerNotificationSettingsRepository(MapSettings()),
            scope = backgroundScope,
            nowMillis = { start + testScheduler.currentTime },
            timeZoneId = { zoneId },
        )

        // Renders immediately, before anything is collected.
        assertEquals(PrayerName.ISHA, vm.uiState.value.snapshot.nextPrayer)

        var latest = vm.uiState.value
        vm.uiState.onEach { latest = it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(30_000L, latest.snapshot.remainingMillis)

        advanceTimeBy(31_000)
        runCurrent()
        assertEquals(PrayerName.FAJR, latest.snapshot.nextPrayer)
        assertTrue(latest.snapshot.isNextPrayerTomorrow)

        vm.setMadhab(AsrMadhab.SHAFI)
        vm.setMethod(PrayerMethod.EGYPTIAN)
        vm.updateLocation(21.4225, 39.8262, "Makkah")
        runCurrent()
        assertEquals(AsrMadhab.SHAFI, latest.settings.madhab)
        assertEquals(PrayerMethod.EGYPTIAN, latest.settings.method)
        assertEquals("Makkah", latest.settings.cityName)
        assertEquals(PrayerCalculator.qiblaBearing(21.4225, 39.8262), latest.snapshot.qiblaBearing)
        // Keep zone referenced for clarity of the test's timeline.
        assertEquals(zoneId, zone.id)
    }

    @Test
    fun snapshotProgressTracksNightAndDayWindows() {
        val date = kotlinx.datetime.LocalDate(2026, 12, 5)
        val lat = 33.6844
        val lon = 73.0479
        val method = PrayerMethod.KARACHI
        val madhab = AsrMadhab.HANAFI
        val yesterday = PrayerCalculator.scheduleFor(
            kotlinx.datetime.LocalDate(2026, 12, 4), lat, lon, method, madhab,
        )
        val today = PrayerCalculator.scheduleFor(date, lat, lon, method, madhab)

        // Pre-Fajr, after yesterday's last third start
        val preFajrSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, yesterday.lastThirdOfNightEpochMillis + 60_000L, zoneId,
        )
        assertEquals(PrayerName.ISHA, preFajrSnap.progress.startName)
        assertEquals(PrayerName.FAJR, preFajrSnap.progress.endName)
        assertEquals(yesterday.lastThirdOfNightEpochMillis, preFajrSnap.progress.lastThirdEpochMillis)
        assertTrue(preFajrSnap.progress.isInLastThird)
        assertEquals(SkyPhase.LAST_THIRD_TO_FAJR, preFajrSnap.progress.skyPhase)
        assertTrue(preFajrSnap.progress.fraction in 0.0..1.0)
        assertTrue(preFajrSnap.progress.skyProgress in 0.0..1.0)

        // Midpoint of Dhuhr -> Asr
        val midDhuhr = (today.timeOf(PrayerName.DHUHR) + today.timeOf(PrayerName.ASR)) / 2L
        val dhuhrSnap = PrayerCalculator.getSnapshot(lat, lon, method, madhab, midDhuhr, zoneId)
        assertEquals(PrayerName.DHUHR, dhuhrSnap.progress.startName)
        assertEquals(PrayerName.ASR, dhuhrSnap.progress.endName)
        assertEquals(SkyPhase.SUNRISE_TO_ASR, dhuhrSnap.progress.skyPhase)
        assertEquals(null, dhuhrSnap.progress.lastThirdEpochMillis)
        assertEquals(false, dhuhrSnap.progress.isInLastThird)
        assertTrue(kotlin.math.abs(dhuhrSnap.progress.fraction - 0.5) < 0.01)
        assertTrue(dhuhrSnap.progress.skyProgress > 0.5 && dhuhrSnap.progress.skyProgress < 1.0)

        // Morning gap (Sunrise -> Dhuhr) shares SUNRISE_TO_ASR sky phase
        val morningMid = (today.timeOf(PrayerName.SUNRISE) + today.timeOf(PrayerName.DHUHR)) / 2L
        val morningSnap = PrayerCalculator.getSnapshot(lat, lon, method, madhab, morningMid, zoneId)
        assertEquals(SkyPhase.SUNRISE_TO_ASR, morningSnap.progress.skyPhase)
        assertTrue(morningSnap.progress.skyProgress in 0.0..0.6)

        // Fajr -> Sunrise
        val fajrSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, today.timeOf(PrayerName.FAJR) + 60_000L, zoneId,
        )
        assertEquals(PrayerName.FAJR, fajrSnap.progress.startName)
        assertEquals(PrayerName.SUNRISE, fajrSnap.progress.endName)
        assertEquals(SkyPhase.FAJR_TO_SUNRISE, fajrSnap.progress.skyPhase)

        // Asr -> Maghrib
        val asrSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, today.timeOf(PrayerName.ASR) + 60_000L, zoneId,
        )
        assertEquals(SkyPhase.ASR_TO_MAGHRIB, asrSnap.progress.skyPhase)

        // Maghrib -> Isha
        val maghribSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, today.timeOf(PrayerName.MAGHRIB) + 60_000L, zoneId,
        )
        assertEquals(SkyPhase.MAGHRIB_TO_ISHA, maghribSnap.progress.skyPhase)

        // Post-Isha rollover uses tonight's last third
        val postIshaSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, today.timeOf(PrayerName.ISHA) + 60_000L, zoneId,
        )
        assertEquals(PrayerName.ISHA, postIshaSnap.progress.startName)
        assertEquals(PrayerName.FAJR, postIshaSnap.progress.endName)
        assertEquals(SkyPhase.ISHA_TO_LAST_THIRD, postIshaSnap.progress.skyPhase)
        assertEquals(today.lastThirdOfNightEpochMillis, postIshaSnap.progress.lastThirdEpochMillis)
        assertEquals(false, postIshaSnap.progress.isInLastThird)
        assertTrue(postIshaSnap.isNextPrayerTomorrow)

        // Pre-Fajr before yesterday's last third is also ISHA_TO_LAST_THIRD
        val earlyNightSnap = PrayerCalculator.getSnapshot(
            lat, lon, method, madhab, yesterday.lastThirdOfNightEpochMillis - 60_000L, zoneId,
        )
        assertEquals(SkyPhase.ISHA_TO_LAST_THIRD, earlyNightSnap.progress.skyPhase)
        assertEquals(false, earlyNightSnap.progress.isInLastThird)
    }
}
