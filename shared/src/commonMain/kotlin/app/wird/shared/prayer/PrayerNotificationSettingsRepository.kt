package app.wird.shared.prayer

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-first persistence for per-prayer notification settings, backed by multiplatform-settings.
 * All prayers default to [PrayerAlertMode.OFF] so permission is only requested when the user
 * turns an alert on.
 */
class PrayerNotificationSettingsRepository(private val store: Settings = Settings()) {

    constructor() : this(Settings())

    private val state = MutableStateFlow(load())

    val settings: StateFlow<PrayerNotificationSettings> = state.asStateFlow()

    fun setAlertMode(prayer: PrayerName, mode: PrayerAlertMode) {
        if (prayer !in OBLIGATORY_PRAYERS) return
        val normalized = normalizeMode(prayer, mode)
        store.putString(modeKey(prayer), normalized.name)
        refresh()
    }

    fun setRemindBefore(prayer: PrayerName, minutes: Int) {
        if (prayer !in OBLIGATORY_PRAYERS) return
        if (minutes !in ALLOWED_REMINDER_MINUTES) return
        store.putInt(beforeKey(prayer), minutes)
        refresh()
    }

    fun setRemindBeforeSunrise(minutes: Int) {
        if (minutes !in ALLOWED_REMINDER_MINUTES) return
        store.putInt(KEY_FAJR_BEFORE_SUNRISE, minutes)
        refresh()
    }

    /**
     * Copies [sourcePrayer]'s alert mode and "remind me before" lead time to every obligatory prayer.
     * - [PrayerAlertMode.FAJR_ADHAN] maps to [PrayerAlertMode.ADHAN] for non-Fajr prayers.
     * - Fajr's "before sunrise" reminder is left untouched.
     */
    fun applyToAll(sourcePrayer: PrayerName) {
        if (sourcePrayer !in OBLIGATORY_PRAYERS) return
        val source = state.value.forPrayer(sourcePrayer)
        OBLIGATORY_PRAYERS.forEach { target ->
            store.putString(modeKey(target), normalizeMode(target, source.mode).name)
            store.putInt(beforeKey(target), source.remindBeforeMinutes)
        }
        refresh()
    }

    fun markTapHintSeen() {
        if (state.value.hasSeenTapHint) return
        store.putBoolean(KEY_TAP_HINT_SEEN, true)
        refresh()
    }

    private fun refresh() {
        state.value = load()
    }

    private fun load(): PrayerNotificationSettings {
        val alerts = OBLIGATORY_PRAYERS.associateWith { prayer ->
            val mode = normalizeMode(
                prayer,
                enumOrDefault(store.getStringOrNull(modeKey(prayer)), PrayerAlertMode.OFF),
            )
            val before = store.getInt(beforeKey(prayer), 0)
                .takeIf { it in ALLOWED_REMINDER_MINUTES } ?: 0
            val beforeSunrise = if (prayer == PrayerName.FAJR) {
                store.getInt(KEY_FAJR_BEFORE_SUNRISE, 0)
                    .takeIf { it in ALLOWED_REMINDER_MINUTES } ?: 0
            } else {
                0
            }
            PrayerAlertConfig(
                mode = mode,
                remindBeforeMinutes = before,
                remindBeforeSunriseMinutes = beforeSunrise,
            )
        }
        return PrayerNotificationSettings(
            alerts = alerts,
            hasSeenTapHint = store.getBoolean(KEY_TAP_HINT_SEEN, false),
        )
    }

    private fun normalizeMode(prayer: PrayerName, mode: PrayerAlertMode): PrayerAlertMode =
        if (mode == PrayerAlertMode.FAJR_ADHAN && prayer != PrayerName.FAJR) {
            PrayerAlertMode.ADHAN
        } else {
            mode
        }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun modeKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.mode"
    private fun beforeKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.before"

    companion object {
        private const val KEY_FAJR_BEFORE_SUNRISE = "prayer.alert.fajr.beforeSunrise"
        private const val KEY_TAP_HINT_SEEN = "prayer.alert.tapHintSeen"
    }
}
