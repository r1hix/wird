package app.wird.shared.audio

import android.content.Context
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path.Companion.toPath

private const val AUDIO_CACHE_DIR = "audio"

/** Creates the Android [AyahAudioCache] backed by app-internal files storage + Okio + Ktor. */
fun createAyahAudioCache(context: Context): AyahAudioCache {
    val dir = context.applicationContext.filesDir.resolve(AUDIO_CACHE_DIR)
    return AyahAudioCache(
        fileSystem = FileSystem.SYSTEM,
        cacheDir = dir.absolutePath.toPath(),
        httpClient = HttpClient(),
    )
}

/** Convenience factory keeping cache wiring encapsulated inside `:shared`. */
fun createQuranAudioViewModel(context: Context): QuranAudioViewModel =
    QuranAudioViewModel(
        cache = createAyahAudioCache(context),
        ioDispatcher = Dispatchers.IO,
    )
