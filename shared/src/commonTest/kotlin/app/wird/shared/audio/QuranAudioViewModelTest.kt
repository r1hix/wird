package app.wird.shared.audio

import app.wird.shared.quran.Surah
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

@OptIn(ExperimentalCoroutinesApi::class)
class QuranAudioViewModelTest {

    private val alFatihah = Surah(
        id = 1,
        nameArabic = "الفاتحة",
        nameSimple = "Al-Fatihah",
        nameTranslation = "The Opener",
        revelationPlace = "makkah",
        bismillahPre = false,
        ayahCount = 4,
        startPage = 1,
        startJuz = 1,
    )

    @Test
    fun cachesSurahInPlaybackOrderAndReusesLocalPaths() = runTest {
        val fs = FakeFileSystem()
        val fetched = mutableListOf<String>()
        val cache = AyahAudioCache(
            fileSystem = fs,
            cacheDir = "/audio".toPath(),
            downloader = { url ->
                fetched += url.substringAfterLast('/')
                ByteArray(12) { 1 }
            },
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm = QuranAudioViewModel(
            cache = cache,
            settingsRepository = AudioSettingsRepository(MapSettings()),
            scope = TestScope(dispatcher),
            ioDispatcher = dispatcher,
        )

        val tracksFirst = vm.preparePlayback(alFatihah, startAyahNumber = 3)
        assertEquals(4, tracksFirst.size)
        assertTrue(tracksFirst.none { it.isCached })
        assertTrue(vm.uiState.value.isActive)
        assertEquals(3, vm.uiState.value.currentAyahNumber)

        advanceUntilIdle()
        // Should cache starting from ayah 3, wrapping around to 1..2.
        assertEquals(listOf("001003.mp3", "001004.mp3", "001001.mp3", "001002.mp3"), fetched)
        assertTrue(vm.uiState.value.isSurahFullyCached)
        assertEquals(4, vm.uiState.value.cachedAyahCount)
        assertEquals(48L, vm.uiState.value.cacheSizeBytes)

        // Second playback resolves directly to local files without re-downloading.
        fetched.clear()
        val tracksSecond = vm.preparePlayback(alFatihah, startAyahNumber = 1)
        assertTrue(tracksSecond.all { it.isCached })
        assertNotNull(tracksSecond.first().localPath)
        advanceUntilIdle()
        assertTrue(fetched.isEmpty())

        vm.clearCache()
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.cacheSizeBytes)
        assertEquals(0, vm.uiState.value.cachedAyahCount)
        vm.clear()
    }

    @Test
    fun failedDownloadLeavesNoTempFileAndReciterPersists() = runTest {
        val fs = FakeFileSystem()
        val cache = AyahAudioCache(
            fileSystem = fs,
            cacheDir = "/audio".toPath(),
            downloader = { null },
        )
        val settings = MapSettings()
        val settingsRepo = AudioSettingsRepository(settings)
        settingsRepo.setReciter(Reciter.HUSARY)

        assertNull(cache.ensureCached(Reciter.HUSARY, 1, 1))
        assertFalse(cache.isCached(Reciter.HUSARY, 1, 1))
        assertEquals(0L, cache.cacheSizeBytes())

        // Reloading from the same backing store retains the chosen reciter.
        assertEquals(Reciter.HUSARY, AudioSettingsRepository(settings).reciter.value)
    }

    @Test
    fun updatesPlaybackStatusAndStopsCleanly() = runTest {
        val fs = FakeFileSystem()
        val cache = AyahAudioCache(
            fileSystem = fs,
            cacheDir = "/audio".toPath(),
            downloader = { ByteArray(4) { 2 } },
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm = QuranAudioViewModel(
            cache = cache,
            settingsRepository = AudioSettingsRepository(MapSettings()),
            scope = TestScope(dispatcher),
            ioDispatcher = dispatcher,
        )

        vm.preparePlayback(alFatihah, 1)
        vm.updatePlaybackStatus(isPlaying = true, isBuffering = false, surahId = 1, ayahNumber = 2)
        assertTrue(vm.uiState.value.isPlaying)
        assertFalse(vm.uiState.value.isBuffering)
        assertEquals(2, vm.uiState.value.currentAyahNumber)

        vm.reportError("Offline")
        assertFalse(vm.uiState.value.isPlaying)
        assertEquals("Offline", vm.uiState.value.errorMessage)

        vm.onStopped()
        assertFalse(vm.uiState.value.isActive)
        assertNull(vm.uiState.value.currentSurahId)
        assertNull(vm.uiState.value.errorMessage)
        vm.clear()
    }

    @Test
    fun speedAndLoopModePersistAndSurviveStop() = runTest {
        val fs = FakeFileSystem()
        val cache = AyahAudioCache(
            fileSystem = fs,
            cacheDir = "/audio".toPath(),
            downloader = { ByteArray(4) { 2 } },
        )
        val settings = MapSettings()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm = QuranAudioViewModel(
            cache = cache,
            settingsRepository = AudioSettingsRepository(settings),
            scope = TestScope(dispatcher),
            ioDispatcher = dispatcher,
        )

        assertEquals(PlaybackSpeed.NORMAL, vm.uiState.value.playbackSpeed)
        assertEquals(LoopMode.OFF, vm.uiState.value.loopMode)

        vm.setPlaybackSpeed(PlaybackSpeed.FAST)
        assertEquals(LoopMode.SURAH, vm.cycleLoopMode())
        assertEquals(LoopMode.AYAH, vm.cycleLoopMode())
        advanceUntilIdle()

        assertEquals(PlaybackSpeed.FAST, vm.uiState.value.playbackSpeed)
        assertEquals(LoopMode.AYAH, vm.uiState.value.loopMode)

        // Survives stop
        vm.onStopped()
        assertEquals(PlaybackSpeed.FAST, vm.uiState.value.playbackSpeed)
        assertEquals(LoopMode.AYAH, vm.uiState.value.loopMode)

        // Survives reload from storage
        val reloaded = AudioSettingsRepository(settings)
        assertEquals(PlaybackSpeed.FAST, reloaded.playbackSpeed.value)
        assertEquals(LoopMode.AYAH, reloaded.loopMode.value)
        assertEquals(LoopMode.OFF, vm.cycleLoopMode())
        vm.clear()
    }
}
