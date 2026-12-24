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
        val vm = PrayerViewModel(repo, backgroundScope, { start + testScheduler.currentTime }, { zoneId })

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
}
