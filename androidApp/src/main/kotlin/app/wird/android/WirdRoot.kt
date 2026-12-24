package app.wird.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.wird.shared.prayer.PrayerViewModel
import app.wird.shared.quran.QuranViewModel
import kotlinx.coroutines.flow.StateFlow

private val Tabs = listOf("Prayer", "Quran")

/** Two-tab root shell: Prayer and Quran. Hides the tab bar while reading a Surah. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WirdRoot(
    prayerViewModel: PrayerViewModel,
    quranViewModel: QuranViewModel,
    audioController: AudioController,
    pendingDeepLinkFlow: StateFlow<PendingDeepLink?>,
    onDeepLinkHandled: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAudioSheet by remember { mutableStateOf(false) }
    val quranState by quranViewModel.uiState.collectAsState()
    val audioState by audioController.viewModel.uiState.collectAsState()
    val pendingDeepLink by pendingDeepLinkFlow.collectAsState()
    val hideBottomBar = tab == 1 && quranState.reader != null

    LaunchedEffect(pendingDeepLink, quranState.isReady) {
        when (val link = pendingDeepLink) {
            is PendingDeepLink.Prayer -> {
                tab = 0
                onDeepLinkHandled()
            }
            is PendingDeepLink.Quran -> {
                tab = 1
                if (!quranState.isReady) return@LaunchedEffect
                if (link.surahId != null) {
                    quranViewModel.openSurah(link.surahId, link.ayahNumber)
                } else {
                    quranViewModel.continueReading()
                }
                onDeepLinkHandled()
            }
            null -> Unit
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = if (hideBottomBar) Modifier.navigationBarsPadding() else Modifier,
            ) {
                if (audioState.isActive) {
                    AudioMiniPlayerBar(
                        state = audioState,
                        onOpenCurrentSurah = {
                            val surahId = audioState.currentSurahId ?: return@AudioMiniPlayerBar
                            tab = 1
                            quranViewModel.openSurah(surahId, audioState.currentAyahNumber ?: 1)
                        },
                        onOpenReciterSheet = { showAudioSheet = true },
                        onTogglePlayPause = audioController::togglePlayPause,
                        onPrevious = audioController::skipPrevious,
                        onNext = audioController::skipNext,
                        onClose = audioController::stop,
                    )
                }
                if (!hideBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Tabs.forEachIndexed { index, title ->
                            NavigationBarItem(
                                selected = tab == index,
                                onClick = { tab = index },
                                icon = {},
                                label = { Text(title) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> PrayerScreen(prayerViewModel)
                else -> QuranScreen(
                    viewModel = quranViewModel,
                    audioController = audioController,
                    onOpenReciterSheet = { showAudioSheet = true },
                )
            }
        }
    }

    if (showAudioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            AudioSettingsSheet(
                state = audioState,
                onSelectReciter = audioController::selectReciter,
                onClearCache = audioController::clearCache,
            )
        }
    }
}
