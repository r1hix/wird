package app.wird.shared.quran

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuranSettingsRepositoryTest {

    @Test
    fun defaultsToUthmaniWithTajweedOffAndTranslationOn() {
        val repo = QuranSettingsRepository(MapSettings())
        val s = repo.settings.value
        assertEquals(QuranScript.UTHMANI, s.script)
        assertFalse(s.tajweedEnabled)
        assertTrue(s.showTranslation)
        assertEquals(QuranSettingsRepository.DEFAULT_FONT_SIZE, s.fontSizeSp)
        assertEquals(1, s.lastReadSurahId)
        assertEquals(1, s.lastReadAyahNumber)
    }

    @Test
    fun switchingToIndoPakDisablesTajweedAndEnablingTajweedRestoresUthmani() {
        val repo = QuranSettingsRepository(MapSettings())
        repo.setTajweedEnabled(true)
        assertTrue(repo.settings.value.tajweedEnabled)
        assertEquals(QuranScript.UTHMANI, repo.settings.value.script)

        repo.setScript(QuranScript.INDOPAK)
        assertEquals(QuranScript.INDOPAK, repo.settings.value.script)
        assertFalse(repo.settings.value.tajweedEnabled)

        repo.setTajweedEnabled(true)
        assertEquals(QuranScript.UTHMANI, repo.settings.value.script)
        assertTrue(repo.settings.value.tajweedEnabled)
    }

    @Test
    fun clampsFontSizeAndIgnoresInvalidLastRead() {
        val repo = QuranSettingsRepository(MapSettings())
        repo.setFontSizeSp(10f)
        assertEquals(QuranSettingsRepository.MIN_FONT_SIZE, repo.settings.value.fontSizeSp)
        repo.setFontSizeSp(99f)
        assertEquals(QuranSettingsRepository.MAX_FONT_SIZE, repo.settings.value.fontSizeSp)

        repo.setLastRead(2, 255)
        assertEquals(2, repo.settings.value.lastReadSurahId)
        assertEquals(255, repo.settings.value.lastReadAyahNumber)

        repo.setLastRead(0, 5)
        repo.setLastRead(115, 5)
        repo.setLastRead(1, 0)
        assertEquals(2, repo.settings.value.lastReadSurahId)
        assertEquals(255, repo.settings.value.lastReadAyahNumber)
    }
}
