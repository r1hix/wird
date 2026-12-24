package app.wird.shared.prayer

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-first persistence for prayer inputs, backed by multiplatform-settings.
 * Defaults to Islamabad so the UI can render before any location permission is granted.
 */
class PrayerSettingsRepository(private val store: Settings = Settings()) {

    constructor() : this(Settings())

    private val state = MutableStateFlow(load())

    /** Current settings; updates after every setter. */
    val settings: StateFlow<PrayerSettings> = state.asStateFlow()

    val latitude: Double get() = state.value.latitude
    val longitude: Double get() = state.value.longitude
    val cityName: String get() = state.value.cityName
    val method: PrayerMethod get() = state.value.method
    val madhab: AsrMadhab get() = state.value.madhab

    /** Persists a location. Non-finite or out-of-range coordinates are ignored. */
    fun setLocation(latitude: Double, longitude: Double, cityName: String) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        store.putDouble(KEY_LATITUDE, latitude)
        store.putDouble(KEY_LONGITUDE, longitude)
        store.putString(KEY_CITY, cityName)
        store.putBoolean(KEY_USER_LOCATION, true)
        refresh()
    }

    fun setMethod(method: PrayerMethod) {
        store.putString(KEY_METHOD, method.name)
        refresh()
    }

    fun setMadhab(madhab: AsrMadhab) {
        store.putString(KEY_MADHAB, madhab.name)
        refresh()
    }

    private fun refresh() {
        state.value = load()
    }

    /** Reads storage, seeding defaults for any key that is unset. */
    private fun load(): PrayerSettings {
        if (!store.hasKey(KEY_LATITUDE) || !store.hasKey(KEY_LONGITUDE) || !store.hasKey(KEY_CITY)) {
            store.putDouble(KEY_LATITUDE, DEFAULT_LATITUDE)
            store.putDouble(KEY_LONGITUDE, DEFAULT_LONGITUDE)
            store.putString(KEY_CITY, DEFAULT_CITY)
            store.putBoolean(KEY_USER_LOCATION, false)
        }
        return PrayerSettings(
            latitude = store.getDouble(KEY_LATITUDE, DEFAULT_LATITUDE),
            longitude = store.getDouble(KEY_LONGITUDE, DEFAULT_LONGITUDE),
            cityName = store.getString(KEY_CITY, DEFAULT_CITY),
            method = enumOrDefault(store.getStringOrNull(KEY_METHOD), DEFAULT_METHOD),
            madhab = enumOrDefault(store.getStringOrNull(KEY_MADHAB), DEFAULT_MADHAB),
            isDefaultLocation = !store.getBoolean(KEY_USER_LOCATION, false),
        )
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    companion object {
        const val DEFAULT_LATITUDE = 33.6844
        const val DEFAULT_LONGITUDE = 73.0479
        const val DEFAULT_CITY = "Islamabad"
        val DEFAULT_METHOD = PrayerMethod.KARACHI
        val DEFAULT_MADHAB = AsrMadhab.HANAFI

        private const val KEY_LATITUDE = "prayer.latitude"
        private const val KEY_LONGITUDE = "prayer.longitude"
        private const val KEY_CITY = "prayer.cityName"
        private const val KEY_METHOD = "prayer.method"
        private const val KEY_MADHAB = "prayer.madhab"
        private const val KEY_USER_LOCATION = "prayer.userLocation"
    }
}
