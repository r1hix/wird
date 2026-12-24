package app.wird.shared.quran.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Database(
    entities = [SurahEntity::class, AyahEntity::class, BookmarkEntity::class],
    version = 1,
    exportSchema = true,
)
@ConstructedBy(QuranDatabaseConstructor::class)
abstract class QuranDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao
}

@Suppress("KotlinNoActualForExpect")
expect object QuranDatabaseConstructor : RoomDatabaseConstructor<QuranDatabase> {
    override fun initialize(): QuranDatabase
}
