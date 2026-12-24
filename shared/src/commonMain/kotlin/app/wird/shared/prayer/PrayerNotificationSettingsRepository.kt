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
        store.putString(modeKey(prayer), mode.name)
        refresh()
    }

    fun setRingtone(prayer: PrayerName, id: String, name: String) {
        if (prayer !in OBLIGATORY_PRAYERS) return
        if (id.isBlank()) return
        store.putString(ringtoneIdKey(prayer), id)
        store.putString(ringtoneNameKey(prayer), name.ifBlank { DEFAULT_RINGTONE_NAME })
        refresh()
    }

    fun setIntrusiveAlarm(prayer: PrayerName, enabled: Boolean) {
        if (prayer !in OBLIGATORY_PRAYERS) return
        store.putBoolean(intrusiveKey(prayer), enabled)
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
     * Copies [sourcePrayer]'s alert mode, ringtone, intrusive-alarm flag, and
     * "remind before" lead time to every obligatory prayer.
     * Fajr's "before sunrise" reminder is left untouched.
     */
    fun applyToAll(sourcePrayer: PrayerName) {
        if (sourcePrayer !in OBLIGATORY_PRAYERS) return
        val source = state.value.forPrayer(sourcePrayer)
        OBLIGATORY_PRAYERS.forEach { target ->
            store.putString(modeKey(target), source.mode.name)
            store.putString(ringtoneIdKey(target), source.ringtoneId)
            store.putString(ringtoneNameKey(target), source.ringtoneName)
            store.putBoolean(intrusiveKey(target), source.intrusiveAlarm)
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
            val rawMode = store.getStringOrNull(modeKey(prayer))
            val mode = parseMode(rawMode)
            val legacyAlarm = rawMode == "ALARM"
            val ringtoneId = store.getStringOrNull(ringtoneIdKey(prayer))
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_RINGTONE_ID
            val ringtoneName = store.getStringOrNull(ringtoneNameKey(prayer))
                ?.takeIf { it.isNotBlank() } ?: DEFAULT_RINGTONE_NAME
            val intrusive = store.getBoolean(intrusiveKey(prayer), legacyAlarm)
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
                ringtoneId = ringtoneId,
                ringtoneName = ringtoneName,
                intrusiveAlarm = intrusive,
                remindBeforeMinutes = before,
                remindBeforeSunriseMinutes = beforeSunrise,
            )
        }
        return PrayerNotificationSettings(
            alerts = alerts,
            hasSeenTapHint = store.getBoolean(KEY_TAP_HINT_SEEN, false),
        )
    }

    private fun parseMode(name: String?): PrayerAlertMode = when (name) {
        "FAJR_ADHAN" -> PrayerAlertMode.ADHAN
        "SOUND", "ALARM" -> PrayerAlertMode.TONE
        else -> PrayerAlertMode.entries.firstOrNull { it.name == name } ?: PrayerAlertMode.OFF
    }

    private fun modeKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.mode"
    private fun ringtoneIdKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.ringtoneId"
    private fun ringtoneNameKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.ringtoneName"
    private fun intrusiveKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.intrusive"
    private fun beforeKey(prayer: PrayerName): String = "prayer.alert.${prayer.name.lowercase()}.before"

    companion object {
        private const val KEY_FAJR_BEFORE_SUNRISE = "prayer.alert.fajr.beforeSunrise"
        private const val KEY_TAP_HINT_SEEN = "prayer.alert.tapHintSeen"
    }
}
