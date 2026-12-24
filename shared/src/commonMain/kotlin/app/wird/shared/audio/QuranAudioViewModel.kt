package app.wird.shared.audio

import app.wird.shared.quran.Surah
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Shared coordinator for ayah audio playback preferences, EveryAyah URL resolution,
 * active verse tracking, and automatic background Surah caching.
 * Native audio engines (Media3 on Android, AVQueuePlayer on iOS) render the audio and
 * report live playback state back into this ViewModel.
 */
class QuranAudioViewModel(
    private val cache: AyahAudioCache,
    private val settingsRepository: AudioSettingsRepository = AudioSettingsRepository(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _uiState = MutableStateFlow(
        AudioPlaybackState(
            reciter = settingsRepository.reciter.value,
            playbackSpeed = settingsRepository.playbackSpeed.value,
            loopMode = settingsRepository.loopMode.value,
        ),
    )
    val uiState: StateFlow<AudioPlaybackState> = _uiState.asStateFlow()

    private var cacheJob: Job? = null

    init {
        scope.launch {
            settingsRepository.reciter.collect { reciter ->
                _uiState.update { it.copy(reciter = reciter) }
            }
        }
        scope.launch {
            settingsRepository.playbackSpeed.collect { speed ->
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        scope.launch {
            settingsRepository.loopMode.collect { mode ->
                _uiState.update { it.copy(loopMode = mode) }
            }
        }
        refreshCacheSize()
    }

    /**
     * Resolves a full Surah's tracks (using local cached paths whenever available) and
     * starts caching any uncached ayahs in the background from [startAyahNumber] onward.
     */
    fun preparePlayback(surah: Surah, startAyahNumber: Int): List<AyahAudioTrack> {
        val reciter = settingsRepository.reciter.value
        val clampedStart = startAyahNumber.coerceIn(1, surah.ayahCount.coerceAtLeast(1))
        val tracks = EveryAyahResolver.buildSurahTracks(
            reciter = reciter,
            surahId = surah.id,
            surahName = surah.nameSimple,
            ayahCount = surah.ayahCount,
            localPathLookup = { sId, ayahNum -> cache.cachedPathOrNull(reciter, sId, ayahNum) },
        )
        val initialCached = tracks.count { it.isCached }

        _uiState.update {
            it.copy(
                isActive = true,
                isBuffering = !tracks[clampedStart - 1].isCached,
                reciter = reciter,
                currentSurahId = surah.id,
                currentSurahName = surah.nameSimple,
                currentAyahNumber = clampedStart,
                totalAyahs = surah.ayahCount,
                cachedAyahCount = initialCached,
                errorMessage = null,
            )
        }

        scheduleSurahCaching(reciter, surah.id, clampedStart, surah.ayahCount)
        return tracks
    }

    /** Updates persisted reciter preference. Caller may restart active playback if desired. */
    fun setReciter(reciter: Reciter) {
        settingsRepository.setReciter(reciter)
        val current = _uiState.value
        val surahId = current.currentSurahId
        if (surahId != null && current.totalAyahs > 0) {
            scope.launch(ioDispatcher) {
                val cachedCount = cache.countCachedAyahs(reciter, surahId, current.totalAyahs)
                _uiState.update {
                    if (it.reciter == reciter && it.currentSurahId == surahId) {
                        it.copy(cachedAyahCount = cachedCount)
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun setPlaybackSpeed(speed: PlaybackSpeed) {
        settingsRepository.setPlaybackSpeed(speed)
    }

    fun setLoopMode(mode: LoopMode) {
        settingsRepository.setLoopMode(mode)
    }

    fun cycleLoopMode(): LoopMode {
        val next = settingsRepository.loopMode.value.next()
        settingsRepository.setLoopMode(next)
        return next
    }

    fun updatePlaybackStatus(
        isPlaying: Boolean,
        isBuffering: Boolean,
        surahId: Int?,
        ayahNumber: Int?,
    ) {
        _uiState.update { current ->
            val resolvedSurahId = surahId ?: current.currentSurahId
            val resolvedAyah = ayahNumber ?: current.currentAyahNumber
            current.copy(
                isActive = resolvedSurahId != null,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                currentSurahId = resolvedSurahId,
                currentAyahNumber = resolvedAyah,
                errorMessage = if (isPlaying) null else current.errorMessage,
            )
        }
    }

    fun reportError(message: String?) {
        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message,
            )
        }
    }

    fun onStopped() {
        cacheJob?.cancel()
        cacheJob = null
        _uiState.update { current ->
            AudioPlaybackState(
                reciter = current.reciter,
                playbackSpeed = current.playbackSpeed,
                loopMode = current.loopMode,
                cacheSizeBytes = current.cacheSizeBytes,
            )
        }
    }

    fun refreshCacheSize() {
        scope.launch(ioDispatcher) {
            val size = cache.cacheSizeBytes()
            _uiState.update { it.copy(cacheSizeBytes = size) }
        }
    }

    fun clearCache() {
        cacheJob?.cancel()
        cacheJob = null
        scope.launch(ioDispatcher) {
            cache.clearCache()
            _uiState.update {
                it.copy(
                    cachedAyahCount = 0,
                    cacheSizeBytes = 0L,
                )
            }
        }
    }

    fun clear() {
        cacheJob?.cancel()
        scope.cancel()
    }

    private fun scheduleSurahCaching(
        reciter: Reciter,
        surahId: Int,
        startAyah: Int,
        ayahCount: Int,
    ) {
        cacheJob?.cancel()
        cacheJob = scope.launch(ioDispatcher) {
            cache.cacheSurahFrom(
                reciter = reciter,
                surahId = surahId,
                startAyah = startAyah,
                ayahCount = ayahCount,
            ) { cachedCount ->
                val totalSize = cache.cacheSizeBytes()
                _uiState.update { current ->
                    if (current.currentSurahId == surahId && current.reciter == reciter) {
                        current.copy(
                            cachedAyahCount = cachedCount,
                            cacheSizeBytes = totalSize,
                        )
                    } else {
                        current.copy(cacheSizeBytes = totalSize)
                    }
                }
            }
        }
    }
}
