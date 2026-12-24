package app.wird.shared.quran

import app.wird.shared.audio.AudioPlaybackState
import app.wird.shared.quran.db.AyahEntity
import app.wird.shared.quran.db.BookmarkEntity
import app.wird.shared.quran.db.BookmarkJoinedRow
import app.wird.shared.quran.db.JuzStartRow
import app.wird.shared.quran.db.QuranDao
import app.wird.shared.quran.db.SurahEntity
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class QuranViewModelTest {

    private class FakeQuranDao : QuranDao {
        val surahs = listOf(
            SurahEntity(1, "الفاتحة", "Al-Fatihah", "The Opener", "makkah", false, 2, 1, 1),
            SurahEntity(2, "البقرة", "Al-Baqarah", "The Cow", "madinah", true, 1, 2, 1),
        )
        val ayahs = listOf(
            AyahEntity(
                id = 1,
                surahId = 1,
                ayahNumber = 1,
                textUthmani = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ",
                textTajweed = "بِسْمِ <tajweed class=ham_wasl>ٱ</tajweed>للَّهِ",
                textIndopak = "بِسۡمِ اللهِ",
                translationEn = "In the name of Allah, the Entirely Merciful.",
                juz = 1,
                page = 1,
                hizbQuarter = 1,
                sajdah = false,
            ),
            AyahEntity(
                id = 2,
                surahId = 1,
                ayahNumber = 2,
                textUthmani = "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَـٰلَمِينَ",
                textTajweed = "ٱلْحَمْدُ",
                textIndopak = "اَلۡحَمۡدُ",
                translationEn = "All praise is due to Allah, Lord of the worlds.",
                juz = 1,
                page = 1,
                hizbQuarter = 1,
                sajdah = false,
            ),
            AyahEntity(
                id = 8,
                surahId = 2,
                ayahNumber = 1,
                textUthmani = "الٓمٓ",
                textTajweed = "الٓمٓ",
                textIndopak = "الٓمّٓ",
                translationEn = "Alif, Lam, Meem.",
                juz = 1,
                page = 2,
                hizbQuarter = 1,
                sajdah = false,
            ),
        )
        private val bookmarks = MutableStateFlow<List<BookmarkEntity>>(emptyList())

        override suspend fun getAllSurahs() = surahs
        override suspend fun getSurah(surahId: Int) = surahs.firstOrNull { it.id == surahId }
        override suspend fun getAyahsForSurah(surahId: Int) = ayahs.filter { it.surahId == surahId }
        override suspend fun getJuzStarts() = listOf(JuzStartRow(1, 1, 1, 1))
        override suspend fun searchAyahs(query: String) =
            ayahs.filter { it.translationEn.contains(query, ignoreCase = true) }

        override fun observeBookmarks(): Flow<List<BookmarkJoinedRow>> =
            bookmarks.map { list ->
                list.sortedByDescending { it.createdAtMillis }.map { b ->
                    val s = surahs.first { it.id == b.surahId }
                    val a = ayahs.first { it.id == b.ayahId }
                    BookmarkJoinedRow(b.ayahId, b.surahId, b.ayahNumber, b.createdAtMillis, s.nameSimple, s.nameArabic, a.textUthmani, a.translationEn)
                }
            }

        override suspend fun upsertBookmark(bookmark: BookmarkEntity) {
            bookmarks.value = bookmarks.value.filterNot { it.ayahId == bookmark.ayahId } + bookmark
        }

        override suspend fun deleteBookmark(ayahId: Int) {
            bookmarks.value = bookmarks.value.filterNot { it.ayahId == ayahId }
        }
    }

    @Test
    fun loadsIndexOpensSurahAndTogglesBookmark() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vmScope = TestScope(dispatcher)
        val vm = QuranViewModel(
            repository = QuranRepository(FakeQuranDao()),
            settingsRepository = QuranSettingsRepository(MapSettings()),
            scope = vmScope,
            nowMillis = { 1000L },
        )

        advanceUntilIdle()
        assertTrue(vm.uiState.value.isReady)
        assertEquals(2, vm.uiState.value.surahs.size)
        assertEquals(1, vm.uiState.value.juzSummaries.size)
        assertEquals(QuranScript.UTHMANI, vm.uiState.value.settings.script)
        assertFalse(vm.uiState.value.settings.tajweedEnabled)

        vm.openSurah(1, 2)
        advanceUntilIdle()
        val reader = assertNotNull(vm.uiState.value.reader)
        assertEquals(1, reader.surah.id)
        assertEquals(2, reader.ayahs.size)
        assertEquals(2, reader.initialAyahNumber)
        assertEquals(2, vm.uiState.value.settings.lastReadAyahNumber)

        val ayah = reader.ayahs.first()
        vm.toggleBookmark(ayah)
        advanceUntilIdle()
        assertTrue(ayah.id in vm.uiState.value.bookmarkedAyahIds)

        vm.toggleBookmark(ayah)
        advanceUntilIdle()
        assertFalse(ayah.id in vm.uiState.value.bookmarkedAyahIds)

        vm.closeReader()
        assertNull(vm.uiState.value.reader)
        vm.clear()
    }

    @Test
    fun searchesOfflineAndClearsResults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vmScope = TestScope(dispatcher)
        val vm = QuranViewModel(
            repository = QuranRepository(FakeQuranDao()),
            settingsRepository = QuranSettingsRepository(MapSettings()),
            scope = vmScope,
        )
        advanceUntilIdle()

        vm.updateSearchQuery("Merciful")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.searchResults.size)
        assertEquals(1, vm.uiState.value.searchResults.first().ayahId)

        vm.clearSearch()
        assertEquals("", vm.uiState.value.searchQuery)
        assertTrue(vm.uiState.value.searchResults.isEmpty())
        vm.clear()
    }

    @Test
    fun audioPlaybackUpdatesContinueReadingPosition() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vmScope = TestScope(dispatcher)
        val audioState = MutableStateFlow(AudioPlaybackState())
        val vm = QuranViewModel(
            repository = QuranRepository(FakeQuranDao()),
            settingsRepository = QuranSettingsRepository(MapSettings()),
            scope = vmScope,
        )
        vm.bindAudioPlayback(audioState)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.settings.lastReadSurahId)
        assertEquals(1, vm.uiState.value.settings.lastReadAyahNumber)

        // Inactive audio should not change last read.
        audioState.value = AudioPlaybackState(isActive = false, currentSurahId = 2, currentAyahNumber = 1)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.settings.lastReadSurahId)

        // Active playback advances last read surah & ayah.
        audioState.value = AudioPlaybackState(isActive = true, isPlaying = true, currentSurahId = 1, currentAyahNumber = 2)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.settings.lastReadSurahId)
        assertEquals(2, vm.uiState.value.settings.lastReadAyahNumber)

        audioState.value = AudioPlaybackState(isActive = true, isPlaying = true, currentSurahId = 2, currentAyahNumber = 1)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.settings.lastReadSurahId)
        assertEquals(1, vm.uiState.value.settings.lastReadAyahNumber)
        assertEquals("Al-Baqarah", vm.uiState.value.lastReadSurah?.nameSimple)

        // Stopping audio preserves the last played position.
        audioState.value = AudioPlaybackState(isActive = false)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.settings.lastReadSurahId)
        assertEquals(1, vm.uiState.value.settings.lastReadAyahNumber)

        vm.clear()
    }
}
