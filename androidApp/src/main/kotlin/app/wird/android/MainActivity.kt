package app.wird.android

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import app.wird.shared.audio.createQuranAudioViewModel
import app.wird.shared.prayer.PrayerSettingsRepository
import app.wird.shared.prayer.PrayerViewModel
import app.wird.shared.quran.db.createQuranViewModel

/** Keeps shared ViewModels and audio controller alive across configuration changes. */
class WirdHolder(application: Application) : AndroidViewModel(application) {
    val prayer = PrayerViewModel(PrayerSettingsRepository())
    val quran = createQuranViewModel(application)
    val audioViewModel = createQuranAudioViewModel(application)
    val audio = AudioController(application, audioViewModel)

    init {
        quran.bindAudioPlayback(audioViewModel.uiState)
    }

    override fun onCleared() {
        audio.release()
        audioViewModel.clear()
        prayer.clear()
        quran.clear()
    }
}

class MainActivity : ComponentActivity() {
    private val holder: WirdHolder by viewModels {
        ViewModelProvider.AndroidViewModelFactory.getInstance(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WirdTheme { WirdRoot(holder.prayer, holder.quran, holder.audio) } }
    }
}
