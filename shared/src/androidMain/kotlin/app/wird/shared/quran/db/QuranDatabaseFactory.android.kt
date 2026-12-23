package app.wird.shared.quran.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.wird.shared.quran.QuranRepository
import app.wird.shared.quran.QuranViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers

private const val DB_FILE_NAME = "quran.db"

/**
 * Copies the bundled `quran.db` asset into app-internal database storage on first run
 * (atomically via a temp file) and opens it with Room 3 + [BundledSQLiteDriver].
 */
fun createQuranDatabase(context: Context): QuranDatabase {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath(DB_FILE_NAME)
    if (!dbFile.exists() || dbFile.length() == 0L) {
        dbFile.parentFile?.mkdirs()
        val tmpFile = File(dbFile.parentFile, "$DB_FILE_NAME.tmp")
        appContext.assets.open(DB_FILE_NAME).use { input ->
            tmpFile.outputStream().use { output -> input.copyTo(output) }
        }
        if (!tmpFile.renameTo(dbFile)) {
            tmpFile.copyTo(dbFile, overwrite = true)
            tmpFile.delete()
        }
    }
    return Room.databaseBuilder<QuranDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}

/** Convenience factory keeping Room 3 encapsulated inside `:shared`. */
fun createQuranViewModel(context: Context): QuranViewModel {
    val database = createQuranDatabase(context)
    return QuranViewModel(repository = QuranRepository(database.quranDao()))
}
