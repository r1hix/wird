package app.wird.shared.quran

enum class QuranScript {
    UTHMANI,
    INDOPAK,
}

/**
 * Color-coded Tajweed rule families mapped from Quran.com's 17 Mushaf rule classes.
 * Follows the Dar Al-Ma'rifah color-coded Mushaf convention.
 */
enum class TajweedRule {
    NONE,
    SILENT,
    GHUNNAH,
    IDGHAM_NO_GHUNNAH,
    IQLAB,
    QALQALAH,
    MADDAH_NORMAL,
    MADDAH_STRONG,
}

data class TajweedSpan(
    val text: String,
    val rule: TajweedRule,
)

data class Surah(
    val id: Int,
    val nameArabic: String,
    val nameSimple: String,
    val nameTranslation: String,
    val revelationPlace: String,
    val bismillahPre: Boolean,
    val ayahCount: Int,
    val startPage: Int,
    val startJuz: Int,
)

data class Ayah(
    val id: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val textUthmani: String,
    val textTajweed: String,
    val textIndopak: String,
    val tajweedSpans: List<TajweedSpan>,
    val translationEn: String,
    val juz: Int,
    val page: Int,
    val hizbQuarter: Int,
    val sajdah: Boolean,
) {
    /** Plain Arabic text for the currently selected script (used when Tajweed colors are off). */
    fun textFor(script: QuranScript): String = when (script) {
        QuranScript.UTHMANI -> textUthmani
        QuranScript.INDOPAK -> textIndopak
    }
}

data class JuzSummary(
    val juz: Int,
    val startSurahId: Int,
    val startSurahName: String,
    val startSurahArabic: String,
    val startAyahNumber: Int,
    val startPage: Int,
)

data class Bookmark(
    val ayahId: Int,
    val surahId: Int,
    val surahName: String,
    val surahArabic: String,
    val ayahNumber: Int,
    val previewArabic: String,
    val previewTranslation: String,
    val createdAtMillis: Long,
)

data class SearchResult(
    val ayahId: Int,
    val surahId: Int,
    val surahName: String,
    val ayahNumber: Int,
    val textUthmani: String,
    val translationEn: String,
)

data class QuranSettings(
    val script: QuranScript = QuranScript.UTHMANI,
    val tajweedEnabled: Boolean = false,
    val showTranslation: Boolean = true,
    val fontSizeSp: Float = 26f,
    val lastReadSurahId: Int = 1,
    val lastReadAyahNumber: Int = 1,
)

enum class QuranIndexTab {
    SURAHS,
    JUZ,
    SAVED,
}

data class QuranReaderState(
    val surah: Surah,
    val ayahs: List<Ayah>,
    val initialAyahNumber: Int = 1,
    val isLoading: Boolean = false,
)

data class QuranUiState(
    val isReady: Boolean = false,
    val settings: QuranSettings = QuranSettings(),
    val surahs: List<Surah> = emptyList(),
    val juzSummaries: List<JuzSummary> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val bookmarkedAyahIds: Set<Int> = emptySet(),
    val lastReadSurah: Surah? = null,
    val activeTab: QuranIndexTab = QuranIndexTab.SURAHS,
    val reader: QuranReaderState? = null,
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: String? = null,
)
