package app.wird.shared.quran.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.wird.shared.quran.QuranRepository
import app.wird.shared.quran.QuranViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

private const val DB_NAME = "quran"
private const val DB_EXT = "db"

/**
 * Copies the bundled `quran.db` resource into Application Support on first run
 * and opens it with Room 3 + [BundledSQLiteDriver].
 */
@OptIn(ExperimentalForeignApi::class)
fun createQuranDatabase(): QuranDatabase {
    val fm = NSFileManager.defaultManager
    val appSupport = fm.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    ) ?: error("Unable to resolve Application Support directory")

    val dbUrl = appSupport.URLByAppendingPathComponent("$DB_NAME.$DB_EXT")
        ?: error("Unable to resolve Quran database path")
    val dbPath = dbUrl.path ?: error("Invalid Quran database path")

    if (!fm.fileExistsAtPath(dbPath)) {
        val bundledUrl = NSBundle.mainBundle.URLForResource(DB_NAME, withExtension = DB_EXT)
            ?: error("Bundled $DB_NAME.$DB_EXT not found in app resources")
        val tmpUrl = appSupport.URLByAppendingPathComponent("$DB_NAME.$DB_EXT.tmp")
            ?: error("Unable to resolve temp database path")
        tmpUrl.path?.let { if (fm.fileExistsAtPath(it)) fm.removeItemAtURL(tmpUrl, error = null) }
        val copied = fm.copyItemAtURL(bundledUrl, toURL = tmpUrl, error = null)
        check(copied) { "Failed to copy bundled Quran database" }
        val moved = fm.moveItemAtURL(tmpUrl, toURL = dbUrl, error = null)
        check(moved) { "Failed to finalize copied Quran database" }
    }

    return Room.databaseBuilder<QuranDatabase>(name = dbPath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}

/** Convenience factory exposed to Swift so it only needs `QuranViewModelFactory.create()`. */
fun createQuranViewModel(): QuranViewModel {
    val database = createQuranDatabase()
    return QuranViewModel(repository = QuranRepository(database.quranDao()))
}
