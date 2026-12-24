package app.wird.shared.prayer

import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone

/**
 * Owns prayer UI state. Native UIs only render [uiState] and forward the three actions. Call
 * [clear] when the owning screen/scene is destroyed.
 */
class PrayerViewModel(
        private val repository: PrayerSettingsRepository,
        private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
        timeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) {
    constructor() :
            this(
                    repository = PrayerSettingsRepository(),
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            )

    private val useCase = PrayerUseCase(repository, scope, nowMillis, timeZoneId)

    val uiState: StateFlow<PrayerUiState> = useCase.state

    fun updateLocation(lat: Double, lon: Double, city: String) {
        repository.setLocation(lat, lon, city)
    }

    fun setMethod(method: PrayerMethod) {
        repository.setMethod(method)
    }

    fun setMadhab(madhab: AsrMadhab) {
        repository.setMadhab(madhab)
    }

    fun clear() {
        scope.cancel()
    }
}
