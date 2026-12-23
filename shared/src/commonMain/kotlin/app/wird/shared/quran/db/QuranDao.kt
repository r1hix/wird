package app.wird.shared.quran.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

data class JuzStartRow(
    val juz: Int,
    @ColumnInfo(name = "surah_id") val surahId: Int,
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int,
    val page: Int,
)

data class BookmarkJoinedRow(
    @ColumnInfo(name = "ayah_id") val ayahId: Int,
    @ColumnInfo(name = "surah_id") val surahId: Int,
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
    @ColumnInfo(name = "surah_name") val surahName: String,
    @ColumnInfo(name = "surah_arabic") val surahArabic: String,
    @ColumnInfo(name = "text_uthmani") val textUthmani: String,
    @ColumnInfo(name = "translation_en") val translationEn: String,
)

@Dao
interface QuranDao {
    @Query("SELECT * FROM surahs ORDER BY id ASC")
    suspend fun getAllSurahs(): List<SurahEntity>

    @Query("SELECT * FROM surahs WHERE id = :surahId LIMIT 1")
    suspend fun getSurah(surahId: Int): SurahEntity?

    @Query("SELECT * FROM ayahs WHERE surah_id = :surahId ORDER BY ayah_number ASC")
    suspend fun getAyahsForSurah(surahId: Int): List<AyahEntity>

    @Query(
        """
        SELECT a.juz AS juz, a.surah_id AS surah_id, a.ayah_number AS ayah_number, a.page AS page
        FROM ayahs a
        INNER JOIN (
            SELECT juz, MIN(id) AS first_id FROM ayahs GROUP BY juz
        ) first_ayah ON a.id = first_ayah.first_id
        ORDER BY a.juz ASC
        """,
    )
    suspend fun getJuzStarts(): List<JuzStartRow>

    @Query(
        """
        SELECT * FROM ayahs
        WHERE translation_en LIKE '%' || :query || '%'
           OR text_uthmani LIKE '%' || :query || '%'
        ORDER BY id ASC
        LIMIT 50
        """,
    )
    suspend fun searchAyahs(query: String): List<AyahEntity>

    @Query(
        """
        SELECT b.ayah_id AS ayah_id,
               b.surah_id AS surah_id,
               b.ayah_number AS ayah_number,
               b.created_at_millis AS created_at_millis,
               s.name_simple AS surah_name,
               s.name_arabic AS surah_arabic,
               a.text_uthmani AS text_uthmani,
               a.translation_en AS translation_en
        FROM bookmarks b
        INNER JOIN ayahs a ON a.id = b.ayah_id
        INNER JOIN surahs s ON s.id = b.surah_id
        ORDER BY b.created_at_millis DESC
        """,
    )
    fun observeBookmarks(): Flow<List<BookmarkJoinedRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE ayah_id = :ayahId")
    suspend fun deleteBookmark(ayahId: Int)
}
