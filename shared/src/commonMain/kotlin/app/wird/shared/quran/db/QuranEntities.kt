package app.wird.shared.quran.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "name_arabic") val nameArabic: String,
    @ColumnInfo(name = "name_simple") val nameSimple: String,
    @ColumnInfo(name = "name_translation") val nameTranslation: String,
    @ColumnInfo(name = "revelation_place") val revelationPlace: String,
    @ColumnInfo(name = "bismillah_pre") val bismillahPre: Boolean,
    @ColumnInfo(name = "ayah_count") val ayahCount: Int,
    @ColumnInfo(name = "start_page") val startPage: Int,
    @ColumnInfo(name = "start_juz") val startJuz: Int,
)

@Entity(
    tableName = "ayahs",
    indices = [
        Index(value = ["surah_id"]),
        Index(value = ["juz"]),
        Index(value = ["page"]),
        Index(value = ["surah_id", "ayah_number"], unique = true),
    ],
)
data class AyahEntity(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "surah_id") val surahId: Int,
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int,
    @ColumnInfo(name = "text_uthmani") val textUthmani: String,
    @ColumnInfo(name = "text_tajweed") val textTajweed: String,
    @ColumnInfo(name = "text_indopak") val textIndopak: String,
    @ColumnInfo(name = "translation_en") val translationEn: String,
    val juz: Int,
    val page: Int,
    @ColumnInfo(name = "hizb_quarter") val hizbQuarter: Int,
    val sajdah: Boolean,
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["surah_id", "ayah_number"], unique = true)],
)
data class BookmarkEntity(
    @PrimaryKey @ColumnInfo(name = "ayah_id") val ayahId: Int,
    @ColumnInfo(name = "surah_id") val surahId: Int,
    @ColumnInfo(name = "ayah_number") val ayahNumber: Int,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
)
