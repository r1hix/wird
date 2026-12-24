package app.wird.shared.audio

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/**
 * Local-first Okio cache for EveryAyah MP3 files, keyed by `{reciterFolder}/{SSSAAA}.mp3`.
 * Downloads write atomically to a `.tmp` file before moving into place so interrupted
 * transfers never leave corrupt audio on disk.
 */
class AyahAudioCache(
    private val fileSystem: FileSystem,
    private val cacheDir: Path,
    private val downloader: suspend (url: String) -> ByteArray?,
) {
    constructor(
        fileSystem: FileSystem,
        cacheDir: Path,
        httpClient: HttpClient,
    ) : this(
        fileSystem = fileSystem,
        cacheDir = cacheDir,
        downloader = { url ->
            val response = httpClient.get(url)
            if (response.status.isSuccess()) {
                response.readRawBytes()
            } else {
                null
            }
        },
    )

    private val mutex = Mutex()
    private val inFlight = mutableSetOf<String>()

    fun localPathFor(reciter: Reciter, surahId: Int, ayahNumber: Int): Path =
        cacheDir / EveryAyahResolver.relativeCachePath(reciter, surahId, ayahNumber)

    fun isCached(reciter: Reciter, surahId: Int, ayahNumber: Int): Boolean {
        val path = localPathFor(reciter, surahId, ayahNumber)
        return (fileSystem.metadataOrNull(path)?.size ?: 0L) > 0L
    }

    fun cachedPathOrNull(reciter: Reciter, surahId: Int, ayahNumber: Int): String? {
        val path = localPathFor(reciter, surahId, ayahNumber)
        return if ((fileSystem.metadataOrNull(path)?.size ?: 0L) > 0L) path.toString() else null
    }

    fun countCachedAyahs(reciter: Reciter, surahId: Int, ayahCount: Int): Int =
        (1..ayahCount).count { isCached(reciter, surahId, it) }

    /**
     * Ensures a single ayah MP3 is present on disk. Returns its path on success, or `null`
     * if the download fails or is already being fetched by another caller.
     */
    suspend fun ensureCached(reciter: Reciter, surahId: Int, ayahNumber: Int): Path? {
        val finalPath = localPathFor(reciter, surahId, ayahNumber)
        if ((fileSystem.metadataOrNull(finalPath)?.size ?: 0L) > 0L) {
            return finalPath
        }

        val key = EveryAyahResolver.relativeCachePath(reciter, surahId, ayahNumber)
        val acquired = mutex.withLock {
            if (key in inFlight) false else {
                inFlight.add(key)
                true
            }
        }
        if (!acquired) return null

        val tmpPath = finalPath.parent?.resolve("${finalPath.name}.tmp")
            ?: run {
                mutex.withLock { inFlight.remove(key) }
                return null
            }

        return try {
            val url = EveryAyahResolver.remoteUrl(reciter, surahId, ayahNumber)
            val bytes = downloader(url) ?: return null
            if (bytes.isEmpty()) return null

            finalPath.parent?.let { fileSystem.createDirectories(it) }
            fileSystem.sink(tmpPath).buffer().use { sink ->
                sink.write(bytes)
            }
            fileSystem.atomicMove(tmpPath, finalPath)
            finalPath
        } catch (ce: CancellationException) {
            runCatching { fileSystem.delete(tmpPath, mustExist = false) }
            throw ce
        } catch (_: Throwable) {
            runCatching { fileSystem.delete(tmpPath, mustExist = false) }
            null
        } finally {
            mutex.withLock { inFlight.remove(key) }
        }
    }

    /**
     * Caches the entire Surah in playback order: `startAyah..ayahCount`, then `1 until startAyah`.
     * Reports the cumulative cached ayah count for this Surah after each successful file.
     */
    suspend fun cacheSurahFrom(
        reciter: Reciter,
        surahId: Int,
        startAyah: Int,
        ayahCount: Int,
        onProgress: (cachedCount: Int) -> Unit = {},
    ) {
        if (ayahCount < 1) return
        val clampedStart = startAyah.coerceIn(1, ayahCount)
        val order = (clampedStart..ayahCount) + (1 until clampedStart)
        var cachedCount = countCachedAyahs(reciter, surahId, ayahCount)
        onProgress(cachedCount)

        for (ayah in order) {
            if (isCached(reciter, surahId, ayah)) continue
            val saved = ensureCached(reciter, surahId, ayah)
            if (saved != null) {
                cachedCount = countCachedAyahs(reciter, surahId, ayahCount)
                onProgress(cachedCount)
            }
        }
    }

    fun cacheSizeBytes(): Long {
        if (!fileSystem.exists(cacheDir)) return 0L
        return directorySize(cacheDir)
    }

    fun clearCache() {
        if (!fileSystem.exists(cacheDir)) return
        fileSystem.deleteRecursively(cacheDir, mustExist = false)
    }

    private fun directorySize(dir: Path): Long {
        var total = 0L
        for (entry in fileSystem.listOrNull(dir).orEmpty()) {
            val meta = fileSystem.metadataOrNull(entry) ?: continue
            total += if (meta.isDirectory) {
                directorySize(entry)
            } else {
                meta.size ?: 0L
            }
        }
        return total
    }
}
