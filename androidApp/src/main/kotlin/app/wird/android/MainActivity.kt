package app.wird.android

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.wird.shared.audio.createQuranAudioViewModel
import app.wird.shared.prayer.PrayerNotificationSettingsRepository
import app.wird.shared.prayer.PrayerScheduleFingerprint
import app.wird.shared.prayer.PrayerSettingsRepository
import app.wird.shared.prayer.PrayerViewModel
import app.wird.shared.quran.db.createQuranViewModel
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One-shot navigation request from an Android Home Screen widget tap. */
sealed interface PendingDeepLink {
    data object Prayer : PendingDeepLink
    data class Quran(val surahId: Int?, val ayahNumber: Int) : PendingDeepLink
}

/** Keeps shared ViewModels, audio controller, and widget sync alive across configuration changes. */
class WirdHolder(application: Application) : AndroidViewModel(application) {
    val prayer = PrayerViewModel(
        repository = PrayerSettingsRepository(),
        notificationRepository = PrayerNotificationSettingsRepository(),
    )
    val quran = createQuranViewModel(application)
    val audioViewModel = createQuranAudioViewModel(application)
    val audio = AudioController(application, audioViewModel)
    val pendingDeepLink = MutableStateFlow<PendingDeepLink?>(null)

    init {
        quran.bindAudioPlayback(audioViewModel.uiState)

        viewModelScope.launch {
            prayer.uiState
                .map { it.settings }
                .distinctUntilChanged()
                .collect { settings ->
                    WirdWidgetStore.savePrayerSettings(application, settings)
                    runCatching { NextPrayerWidget().updateAll(application) }
                }
        }

        viewModelScope.launch {
            prayer.uiState
                .map { state ->
                    PrayerScheduleFingerprint.of(
                        prayerSettings = state.settings,
                        notificationSettings = state.notifications,
                        timeZoneId = ZoneId.systemDefault().id,
                    ) to state
                }
                .distinctUntilChanged { old, new -> old.first == new.first }
                .collect { (_, state) ->
                    PrayerNotificationScheduler.reschedule(
                        context = application,
                        prayerSettings = state.settings,
                        notificationSettings = state.notifications,
                        force = false,
                    )
                }
        }

        viewModelScope.launch {
            quran.uiState
                .map { state ->
                    if (!state.isReady) return@map null
                    val surah = state.lastReadSurah ?: return@map null
                    val ayahNumber = state.settings.lastReadAyahNumber
                    val matchingAyah = state.reader
                        ?.takeIf { it.surah.id == surah.id }
                        ?.ayahs
                        ?.firstOrNull { it.ayahNumber == ayahNumber }
                    WidgetQuranData(
                        surahId = surah.id,
                        surahName = surah.nameSimple,
                        surahNameArabic = surah.nameArabic,
                        ayahNumber = ayahNumber,
                        ayahCount = surah.ayahCount,
                        juz = matchingAyah?.juz ?: surah.startJuz,
                        previewTranslation = matchingAyah?.translationEn
                            ?: "${surah.nameTranslation} · ${surah.ayahCount} ayahs",
                    )
                }
                .distinctUntilChanged()
                .collect { data ->
                    data ?: return@collect
                    val previous = WirdWidgetStore.loadQuranSnapshot(application)
                    val resolved = if (
                        previous.surahId == data.surahId &&
                        previous.ayahNumber == data.ayahNumber &&
                        data.previewTranslation.contains(" · ") &&
                        !previous.previewTranslation.contains(" · ")
                    ) {
                        data.copy(previewTranslation = previous.previewTranslation)
                    } else {
                        data
                    }
                    WirdWidgetStore.saveQuranSnapshot(application, resolved)
                    runCatching { ReadQuranWidget().updateAll(application) }
                }
        }
    }

    fun consumeDeepLink() {
        pendingDeepLink.value = null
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
        handleWidgetIntent(intent)
        setContent {
            WirdTheme {
                WirdRoot(
                    prayerViewModel = holder.prayer,
                    quranViewModel = holder.quran,
                    audioController = holder.audio,
                    pendingDeepLinkFlow = holder.pendingDeepLink,
                    onDeepLinkHandled = holder::consumeDeepLink,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val state = holder.prayer.uiState.value
        PrayerNotificationScheduler.reschedule(
            context = applicationContext,
            prayerSettings = state.settings,
            notificationSettings = state.notifications,
            force = true,
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.getStringExtra(WidgetDeepLink.EXTRA_TAB)) {
            WidgetDeepLink.TAB_PRAYER -> holder.pendingDeepLink.value = PendingDeepLink.Prayer
            WidgetDeepLink.TAB_QURAN -> {
                val surahId = intent.getIntExtra(WidgetDeepLink.EXTRA_SURAH_ID, -1).takeIf { it in 1..114 }
                val ayah = intent.getIntExtra(WidgetDeepLink.EXTRA_AYAH_NUMBER, 1).coerceAtLeast(1)
                holder.pendingDeepLink.value = PendingDeepLink.Quran(surahId, ayah)
            }
        }
    }
}
