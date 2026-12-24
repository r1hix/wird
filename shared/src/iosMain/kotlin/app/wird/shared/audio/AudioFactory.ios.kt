package app.wird.shared.audio

import io.ktor.client.HttpClient
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

private const val AUDIO_CACHE_DIR = "audio"

/** Creates the iOS [AyahAudioCache] backed by Application Support + Okio + Ktor Darwin. */
@OptIn(ExperimentalForeignApi::class)
fun createAyahAudioCache(): AyahAudioCache {
    val fm = NSFileManager.defaultManager
    val appSupport = fm.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    ) ?: error("Unable to resolve Application Support directory")

    val audioUrl = appSupport.URLByAppendingPathComponent(AUDIO_CACHE_DIR)
        ?: error("Unable to resolve audio cache directory")
    val path = audioUrl.path ?: error("Invalid audio cache directory path")
    return AyahAudioCache(
        fileSystem = FileSystem.SYSTEM,
        cacheDir = path.toPath(),
        httpClient = HttpClient(),
    )
}

/** Convenience factory exposed to Swift so it only calls `AudioFactory_iosKt.createQuranAudioViewModel()`. */
fun createQuranAudioViewModel(): QuranAudioViewModel =
    QuranAudioViewModel(
        cache = createAyahAudioCache(),
        ioDispatcher = Dispatchers.IO,
    )
