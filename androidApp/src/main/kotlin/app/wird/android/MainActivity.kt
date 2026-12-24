package app.wird.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.wird.shared.prayer.PrayerSettingsRepository
import app.wird.shared.prayer.PrayerViewModel

/** Keeps the shared [PrayerViewModel] alive across configuration changes. */
class PrayerHolder : ViewModel() {
    val prayer = PrayerViewModel(PrayerSettingsRepository())

    override fun onCleared() {
        prayer.clear()
    }
}

class MainActivity : ComponentActivity() {
    private val holder: PrayerHolder by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PrayerHolder() as T
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WirdTheme { WirdRoot(holder.prayer) } }
    }
}
