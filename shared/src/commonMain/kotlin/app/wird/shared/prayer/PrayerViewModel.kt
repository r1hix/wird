package app.wird.shared.prayer

import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone

/**
 * Owns prayer UI state. Native UIs only render [uiState] and forward actions. Call
 * [clear] when the owning screen/scene is destroyed.
 */
class PrayerViewModel(
    private val repository: PrayerSettingsRepository,
    private val notificationRepository: PrayerNotificationSettingsRepository = PrayerNotificationSettingsRepository(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    timeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) {
    constructor(
        repository: PrayerSettingsRepository,
        scope: CoroutineScope,
        nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
        timeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
    ) : this(
        repository = repository,
        notificationRepository = PrayerNotificationSettingsRepository(),
        scope = scope,
        nowMillis = nowMillis,
        timeZoneId = timeZoneId,
    )

    constructor() : this(
        repository = PrayerSettingsRepository(),
        notificationRepository = PrayerNotificationSettingsRepository(),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    private val useCase = PrayerUseCase(repository, scope, nowMillis, timeZoneId)

    val uiState: StateFlow<PrayerUiState> = combine(
        useCase.state,
        notificationRepository.settings,
    ) { prayerState, notifications ->
        prayerState.copy(notifications = notifications)
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = useCase.currentState().copy(
            notifications = notificationRepository.settings.value,
        ),
    )

    fun updateLocation(lat: Double, lon: Double, city: String) {
        repository.setLocation(lat, lon, city)
    }

    fun setMethod(method: PrayerMethod) {
        repository.setMethod(method)
    }

    fun setMadhab(madhab: AsrMadhab) {
        repository.setMadhab(madhab)
    }

    fun setPrayerAlertMode(prayer: PrayerName, mode: PrayerAlertMode) {
        notificationRepository.setAlertMode(prayer, mode)
    }

    fun setPrayerRingtone(prayer: PrayerName, id: String, name: String) {
        notificationRepository.setRingtone(prayer, id, name)
    }

    fun setPrayerIntrusiveAlarm(prayer: PrayerName, enabled: Boolean) {
        notificationRepository.setIntrusiveAlarm(prayer, enabled)
    }

    fun setPrayerRemindBefore(prayer: PrayerName, minutes: Int) {
        notificationRepository.setRemindBefore(prayer, minutes)
    }

    fun setFajrRemindBeforeSunrise(minutes: Int) {
        notificationRepository.setRemindBeforeSunrise(minutes)
    }

    fun applyAlertToAll(sourcePrayer: PrayerName) {
        notificationRepository.applyToAll(sourcePrayer)
    }

    fun markAlertHintSeen() {
        notificationRepository.markTapHintSeen()
    }

    fun buildNotificationPlan(
        nowEpochMillis: Long,
        timeZoneId: String,
        maxNotifications: Int,
        maxDaysAhead: Int,
    ): List<ScheduledPrayerNotification> = PrayerNotificationPlanner.buildPlan(
        prayerSettings = repository.settings.value,
        notificationSettings = notificationRepository.settings.value,
        nowEpochMillis = nowEpochMillis,
        timeZoneId = timeZoneId,
        maxNotifications = maxNotifications,
        maxDaysAhead = maxDaysAhead,
    )

    fun clear() {
        scope.cancel()
    }
}
