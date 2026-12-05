package app.wird.shared.prayer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * Reactive prayer state. [state] re-emits every [tickMillis] (countdown) and whenever the
 * settings change, rolling over to tomorrow's Fajr after Isha. Only ticks while subscribed.
 *
 * For one-shot, ViewModel-free access (widgets, Live Activities) use the stateless
 * [Companion.getSnapshot].
 */
class PrayerUseCase(
    private val repository: PrayerSettingsRepository,
    scope: CoroutineScope,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
    private val tickMillis: Long = 1_000L,
) {
    /**
     * Settings and the snapshot computed from them, always consistent with each other.
     * The initial value is computed synchronously, so the UI can render immediately.
     */
    val state: StateFlow<PrayerUiState> = repository.settings
        .flatMapLatest { settings -> ticker().map { uiStateFor(settings) } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), uiStateFor(repository.settings.value))

    /** Computes the state for the current settings and clock, without any coroutine. */
    fun currentState(): PrayerUiState = uiStateFor(repository.settings.value)

    private fun uiStateFor(settings: PrayerSettings): PrayerUiState =
        PrayerUiState(settings, snapshotFor(settings))

    private fun snapshotFor(settings: PrayerSettings): PrayerSnapshot = getSnapshot(
        latitude = settings.latitude,
        longitude = settings.longitude,
        method = settings.method,
        madhab = settings.madhab,
        nowEpochMillis = nowMillis(),
        timeZoneId = timeZoneId(),
    )

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(tickMillis)
        }
    }

    companion object {
        /** Stateless and synchronous; delegates to [PrayerCalculator.getSnapshot]. */
        fun getSnapshot(
            latitude: Double,
            longitude: Double,
            method: PrayerMethod,
            madhab: AsrMadhab,
            nowEpochMillis: Long,
            timeZoneId: String,
        ): PrayerSnapshot = PrayerCalculator.getSnapshot(
            latitude, longitude, method, madhab, nowEpochMillis, timeZoneId,
        )
    }
}
