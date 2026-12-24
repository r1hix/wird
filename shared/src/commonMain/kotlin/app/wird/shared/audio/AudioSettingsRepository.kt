package app.wird.shared.audio

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local-first persistence for the user's selected Quran audio settings. */
class AudioSettingsRepository(private val store: Settings = Settings()) {

    private val _reciter = MutableStateFlow(loadReciter())
    private val _playbackSpeed = MutableStateFlow(loadSpeed())
    private val _loopMode = MutableStateFlow(loadLoopMode())

    val reciter: StateFlow<Reciter> = _reciter.asStateFlow()
    val playbackSpeed: StateFlow<PlaybackSpeed> = _playbackSpeed.asStateFlow()
    val loopMode: StateFlow<LoopMode> = _loopMode.asStateFlow()

    fun setReciter(reciter: Reciter) {
        store.putString(KEY_RECITER, reciter.id)
        _reciter.value = reciter
    }

    fun setPlaybackSpeed(speed: PlaybackSpeed) {
        store.putString(KEY_SPEED, speed.name)
        _playbackSpeed.value = speed
    }

    fun setLoopMode(mode: LoopMode) {
        store.putString(KEY_LOOP_MODE, mode.name)
        _loopMode.value = mode
    }

    private fun loadReciter(): Reciter {
        val id = store.getStringOrNull(KEY_RECITER)
        return Reciter.entries.firstOrNull { it.id == id } ?: DEFAULT_RECITER
    }

    private fun loadSpeed(): PlaybackSpeed {
        val name = store.getStringOrNull(KEY_SPEED)
        return PlaybackSpeed.entries.firstOrNull { it.name == name } ?: DEFAULT_SPEED
    }

    private fun loadLoopMode(): LoopMode {
        val name = store.getStringOrNull(KEY_LOOP_MODE)
        return LoopMode.entries.firstOrNull { it.name == name } ?: DEFAULT_LOOP_MODE
    }

    companion object {
        val DEFAULT_RECITER = Reciter.ALAFASY
        val DEFAULT_SPEED = PlaybackSpeed.NORMAL
        val DEFAULT_LOOP_MODE = LoopMode.OFF
        private const val KEY_RECITER = "audio.reciter"
        private const val KEY_SPEED = "audio.playbackSpeed"
        private const val KEY_LOOP_MODE = "audio.loopMode"
    }
}
