package app.wird.shared.quran

import app.wird.shared.audio.AudioPlaybackState
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns all Quran index, reader, search, bookmark, and display-setting state.
 * Native UIs only render [uiState] and forward user actions.
 */
class QuranViewModel(
    private val repository: QuranRepository,
    private val settingsRepository: QuranSettingsRepository = QuranSettingsRepository(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _uiState = MutableStateFlow(QuranUiState(settings = settingsRepository.settings.value))
    val uiState: StateFlow<QuranUiState> = _uiState.asStateFlow()

    private var surahsById: Map<Int, Surah> = emptyMap()
    private var openJob: Job? = null
    private var searchJob: Job? = null
    private var audioFollowJob: Job? = null

    init {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { current ->
                    current.copy(
                        settings = settings,
                        lastReadSurah = surahsById[settings.lastReadSurahId] ?: current.lastReadSurah,
                    )
                }
            }
        }
        scope.launch {
            repository.observeBookmarks().collect { bookmarks ->
                _uiState.update { current ->
                    current.copy(
                        bookmarks = bookmarks,
                        bookmarkedAyahIds = bookmarks.mapTo(HashSet(bookmarks.size)) { it.ayahId },
                    )
                }
            }
        }
        scope.launch {
            runCatching {
                val surahs = repository.loadSurahs()
                val byId = surahs.associateBy { it.id }
                val juzs = repository.loadJuzSummaries(byId)
                surahsById = byId
                _uiState.update { current ->
                    current.copy(
                        isReady = true,
                        surahs = surahs,
                        juzSummaries = juzs,
                        lastReadSurah = byId[current.settings.lastReadSurahId] ?: surahs.firstOrNull(),
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Unable to load Quran database") }
            }
        }
    }

    fun selectTab(tab: QuranIndexTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openSurah(surahId: Int, ayahNumber: Int = 1) {
        openJob?.cancel()
        openJob = scope.launch {
            val surah = surahsById[surahId] ?: repository.loadSurah(surahId) ?: return@launch
            _uiState.update {
                it.copy(
                    reader = QuranReaderState(
                        surah = surah,
                        ayahs = emptyList(),
                        initialAyahNumber = ayahNumber,
                        isLoading = true,
                    ),
                )
            }
            val ayahs = repository.loadAyahsForSurah(surahId)
            val clampedAyah = ayahNumber.coerceIn(1, (ayahs.size).coerceAtLeast(1))
            _uiState.update {
                it.copy(
                    reader = QuranReaderState(
                        surah = surah,
                        ayahs = ayahs,
                        initialAyahNumber = clampedAyah,
                        isLoading = false,
                    ),
                )
            }
            settingsRepository.setLastRead(surahId, clampedAyah)
        }
    }

    fun continueReading() {
        val settings = _uiState.value.settings
        openSurah(settings.lastReadSurahId, settings.lastReadAyahNumber)
    }

    fun closeReader() {
        openJob?.cancel()
        _uiState.update { it.copy(reader = null) }
    }

    fun markLastRead(surahId: Int, ayahNumber: Int) {
        settingsRepository.setLastRead(surahId, ayahNumber)
    }

    /**
     * Automatically advances the persisted "Continue Reading" position whenever active
     * audio playback moves to a different `(surahId, ayahNumber)`.
     */
    fun bindAudioPlayback(audioState: StateFlow<AudioPlaybackState>) {
        audioFollowJob?.cancel()
        var lastSynced: Pair<Int, Int>? = null
        audioFollowJob = scope.launch {
            audioState.collect { audio ->
                val surahId = audio.currentSurahId
                val ayahNumber = audio.currentAyahNumber
                if (!audio.isActive || surahId == null || ayahNumber == null) {
                    lastSynced = null
                    return@collect
                }
                val key = surahId to ayahNumber
                if (key != lastSynced) {
                    lastSynced = key
                    settingsRepository.setLastRead(surahId, ayahNumber)
                }
            }
        }
    }

    fun openAdjacentSurah(delta: Int) {
        val currentId = _uiState.value.reader?.surah?.id ?: return
        val nextId = currentId + delta
        if (nextId in 1..114) {
            openSurah(nextId, 1)
        }
    }

    fun setScript(script: QuranScript) {
        settingsRepository.setScript(script)
    }

    fun setTajweedEnabled(enabled: Boolean) {
        settingsRepository.setTajweedEnabled(enabled)
    }

    fun setShowTranslation(show: Boolean) {
        settingsRepository.setShowTranslation(show)
    }

    fun setFontSizeSp(sizeSp: Float) {
        settingsRepository.setFontSizeSp(sizeSp)
    }

    fun toggleBookmark(ayah: Ayah) {
        val currentlyBookmarked = ayah.id in _uiState.value.bookmarkedAyahIds
        scope.launch {
            repository.setBookmark(ayah, !currentlyBookmarked, nowMillis())
        }
    }

    fun removeBookmark(ayahId: Int) {
        scope.launch {
            repository.removeBookmark(ayahId)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = scope.launch {
            _uiState.update { it.copy(isSearching = true) }
            delay(180)
            val results = repository.search(trimmed, surahsById)
            _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false) }
    }

    fun clear() {
        scope.cancel()
    }
}
