package app.wird.shared.audio

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local-first persistence for the user's selected Quran reciter. */
class AudioSettingsRepository(private val store: Settings = Settings()) {

    private val state = MutableStateFlow(loadReciter())

    val reciter: StateFlow<Reciter> = state.asStateFlow()

    fun setReciter(reciter: Reciter) {
        store.putString(KEY_RECITER, reciter.id)
        state.value = reciter
    }

    private fun loadReciter(): Reciter {
        val id = store.getStringOrNull(KEY_RECITER)
        return Reciter.entries.firstOrNull { it.id == id } ?: DEFAULT_RECITER
    }

    companion object {
        val DEFAULT_RECITER = Reciter.ALAFASY
        private const val KEY_RECITER = "audio.reciter"
    }
}
