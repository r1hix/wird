package app.wird.shared.quran

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-first persistence for Quran reader preferences and last-read position.
 * Defaults to Uthmani script with Tajweed off and Saheeh International translation on.
 */
class QuranSettingsRepository(private val store: Settings = Settings()) {

    private val state = MutableStateFlow(load())

    val settings: StateFlow<QuranSettings> = state.asStateFlow()

    fun setScript(script: QuranScript) {
        store.putString(KEY_SCRIPT, script.name)
        // Tajweed markup aligns with Uthmani text only.
        if (script == QuranScript.INDOPAK) {
            store.putBoolean(KEY_TAJWEED, false)
        }
        refresh()
    }

    fun setTajweedEnabled(enabled: Boolean) {
        store.putBoolean(KEY_TAJWEED, enabled)
        // Turning Tajweed on automatically switches to Uthmani script so rules stay accurate.
        if (enabled) {
            store.putString(KEY_SCRIPT, QuranScript.UTHMANI.name)
        }
        refresh()
    }

    fun setShowTranslation(show: Boolean) {
        store.putBoolean(KEY_SHOW_TRANSLATION, show)
        refresh()
    }

    fun setFontSizeSp(sizeSp: Float) {
        store.putFloat(KEY_FONT_SIZE, sizeSp.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE))
        refresh()
    }

    fun setLastRead(surahId: Int, ayahNumber: Int) {
        if (surahId !in 1..114 || ayahNumber < 1) return
        store.putInt(KEY_LAST_SURAH, surahId)
        store.putInt(KEY_LAST_AYAH, ayahNumber)
        refresh()
    }

    private fun refresh() {
        state.value = load()
    }

    private fun load(): QuranSettings {
        val script = enumOrDefault(store.getStringOrNull(KEY_SCRIPT), DEFAULT_SCRIPT)
        val rawTajweed = store.getBoolean(KEY_TAJWEED, false)
        return QuranSettings(
            script = script,
            tajweedEnabled = rawTajweed && script == QuranScript.UTHMANI,
            showTranslation = store.getBoolean(KEY_SHOW_TRANSLATION, true),
            fontSizeSp = store.getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE).coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
            lastReadSurahId = store.getInt(KEY_LAST_SURAH, 1).coerceIn(1, 114),
            lastReadAyahNumber = store.getInt(KEY_LAST_AYAH, 1).coerceAtLeast(1),
        )
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    companion object {
        val DEFAULT_SCRIPT = QuranScript.UTHMANI
        const val DEFAULT_FONT_SIZE = 26f
        const val MIN_FONT_SIZE = 20f
        const val MAX_FONT_SIZE = 40f

        private const val KEY_SCRIPT = "quran.script"
        private const val KEY_TAJWEED = "quran.tajweed"
        private const val KEY_SHOW_TRANSLATION = "quran.showTranslation"
        private const val KEY_FONT_SIZE = "quran.fontSizeSp"
        private const val KEY_LAST_SURAH = "quran.lastReadSurahId"
        private const val KEY_LAST_AYAH = "quran.lastReadAyahNumber"
    }
}
