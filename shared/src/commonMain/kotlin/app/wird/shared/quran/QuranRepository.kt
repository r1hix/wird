package app.wird.shared.quran

import app.wird.shared.quran.db.AyahEntity
import app.wird.shared.quran.db.BookmarkEntity
import app.wird.shared.quran.db.QuranDao
import app.wird.shared.quran.db.SurahEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class QuranRepository(
    private val dao: QuranDao,
) {
    suspend fun loadSurahs(): List<Surah> = dao.getAllSurahs().map { it.toDomain() }

    suspend fun loadSurah(surahId: Int): Surah? = dao.getSurah(surahId)?.toDomain()

    suspend fun loadAyahsForSurah(surahId: Int): List<Ayah> =
        dao.getAyahsForSurah(surahId).map { it.toDomain() }

    suspend fun loadJuzSummaries(surahsById: Map<Int, Surah>): List<JuzSummary> =
        dao.getJuzStarts().map { row ->
            val surah = surahsById[row.surahId]
            JuzSummary(
                juz = row.juz,
                startSurahId = row.surahId,
                startSurahName = surah?.nameSimple ?: "Surah ${row.surahId}",
                startSurahArabic = surah?.nameArabic ?: "",
                startAyahNumber = row.ayahNumber,
                startPage = row.page,
            )
        }

    fun observeBookmarks(): Flow<List<Bookmark>> =
        dao.observeBookmarks().map { rows ->
            rows.map { row ->
                Bookmark(
                    ayahId = row.ayahId,
                    surahId = row.surahId,
                    surahName = row.surahName,
                    surahArabic = row.surahArabic,
                    ayahNumber = row.ayahNumber,
                    previewArabic = row.textUthmani,
                    previewTranslation = row.translationEn,
                    createdAtMillis = row.createdAtMillis,
                )
            }
        }

    suspend fun setBookmark(ayah: Ayah, bookmarked: Boolean, nowMillis: Long) {
        if (bookmarked) {
            dao.upsertBookmark(
                BookmarkEntity(
                    ayahId = ayah.id,
                    surahId = ayah.surahId,
                    ayahNumber = ayah.ayahNumber,
                    createdAtMillis = nowMillis,
                ),
            )
        } else {
            dao.deleteBookmark(ayah.id)
        }
    }

    suspend fun removeBookmark(ayahId: Int) {
        dao.deleteBookmark(ayahId)
    }

    suspend fun search(query: String, surahsById: Map<Int, Surah>): List<SearchResult> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        return dao.searchAyahs(trimmed).map { entity ->
            SearchResult(
                ayahId = entity.id,
                surahId = entity.surahId,
                surahName = surahsById[entity.surahId]?.nameSimple ?: "Surah ${entity.surahId}",
                ayahNumber = entity.ayahNumber,
                textUthmani = entity.textUthmani,
                translationEn = entity.translationEn,
            )
        }
    }

    private fun SurahEntity.toDomain() = Surah(
        id = id,
        nameArabic = nameArabic,
        nameSimple = nameSimple,
        nameTranslation = nameTranslation,
        revelationPlace = revelationPlace,
        bismillahPre = bismillahPre,
        ayahCount = ayahCount,
        startPage = startPage,
        startJuz = startJuz,
    )

    private fun AyahEntity.toDomain() = Ayah(
        id = id,
        surahId = surahId,
        ayahNumber = ayahNumber,
        textUthmani = textUthmani,
        textTajweed = textTajweed,
        textIndopak = textIndopak,
        tajweedSpans = TajweedParser.parse(textTajweed),
        translationEn = translationEn,
        juz = juz,
        page = page,
        hizbQuarter = hizbQuarter,
        sajdah = sajdah,
    )
}
