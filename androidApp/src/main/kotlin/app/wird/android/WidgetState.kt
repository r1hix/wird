package app.wird.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.appwidget.updateAll
import app.wird.shared.prayer.AsrMadhab
import app.wird.shared.prayer.PrayerMethod
import app.wird.shared.prayer.PrayerName
import app.wird.shared.prayer.PrayerSettings
import app.wird.shared.prayer.PrayerSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Intent extras used by Android widgets to deep-link into the right tab and ayah. */
object WidgetDeepLink {
    const val EXTRA_TAB = "wird_tab"
    const val EXTRA_SURAH_ID = "wird_surah_id"
    const val EXTRA_AYAH_NUMBER = "wird_ayah_number"
    const val TAB_PRAYER = "prayer"
    const val TAB_QURAN = "quran"
}

/** Shared light/dark color tokens matching AGENTS.md for Glance widgets. */
internal object WidgetColors {
    val background = ColorProvider(day = Color(0xFFFAF6EE), night = Color(0xFF121211))
    val card = ColorProvider(day = Color(0xFFF2ECE1), night = Color(0xFF1C1B19))
    val primaryText = ColorProvider(day = Color(0xFF1C1B18), night = Color(0xFFECE8DF))
    val secondaryText = ColorProvider(day = Color(0xFF6E6A61), night = Color(0xFF9A958C))
    val accent = ColorProvider(day = Color(0xFF2D6A4F), night = Color(0xFF52B788))
    val accentSoft = ColorProvider(day = Color(0x262D6A4F), night = Color(0x2E52B788))
}

internal data class WidgetPrayerData(
    val latitude: Double,
    val longitude: Double,
    val cityName: String,
    val method: PrayerMethod,
    val madhab: AsrMadhab,
)

internal data class WidgetQuranData(
    val surahId: Int,
    val surahName: String,
    val surahNameArabic: String,
    val ayahNumber: Int,
    val ayahCount: Int,
    val juz: Int,
    val previewTranslation: String,
) {
    val progress: Float
        get() = if (ayahCount > 0) (ayahNumber.toFloat() / ayahCount.toFloat()).coerceIn(0f, 1f) else 0f
}

internal fun PrayerName.widgetTitle(): String = when (this) {
    PrayerName.FAJR -> "Fajr"
    PrayerName.SUNRISE -> "Sunrise"
    PrayerName.DHUHR -> "Dhuhr"
    PrayerName.ASR -> "Asr"
    PrayerName.MAGHRIB -> "Maghrib"
    PrayerName.ISHA -> "Isha"
}

internal object WirdWidgetStore {
    private const val PREFS_NAME = "wird_widgets"

    private const val KEY_LAT = "prayer.lat"
    private const val KEY_LON = "prayer.lon"
    private const val KEY_CITY = "prayer.city"
    private const val KEY_METHOD = "prayer.method"
    private const val KEY_MADHAB = "prayer.madhab"

    private const val KEY_SURAH_ID = "quran.surahId"
    private const val KEY_SURAH_NAME = "quran.surahName"
    private const val KEY_SURAH_ARABIC = "quran.surahArabic"
    private const val KEY_AYAH = "quran.ayah"
    private const val KEY_AYAH_COUNT = "quran.ayahCount"
    private const val KEY_JUZ = "quran.juz"
    private const val KEY_PREVIEW = "quran.preview"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePrayerSettings(context: Context, settings: PrayerSettings) {
        prefs(context).edit()
            .putString(KEY_LAT, settings.latitude.toString())
            .putString(KEY_LON, settings.longitude.toString())
            .putString(KEY_CITY, settings.cityName)
            .putString(KEY_METHOD, settings.method.name)
            .putString(KEY_MADHAB, settings.madhab.name)
            .apply()
    }

    fun loadPrayerSettings(context: Context): WidgetPrayerData {
        val p = prefs(context)
        val lat = p.getString(KEY_LAT, null)?.toDoubleOrNull() ?: PrayerSettingsRepository.DEFAULT_LATITUDE
        val lon = p.getString(KEY_LON, null)?.toDoubleOrNull() ?: PrayerSettingsRepository.DEFAULT_LONGITUDE
        val city = p.getString(KEY_CITY, null) ?: PrayerSettingsRepository.DEFAULT_CITY
        val methodName = p.getString(KEY_METHOD, null)
        val madhabName = p.getString(KEY_MADHAB, null)
        val method = PrayerMethod.entries.firstOrNull { it.name == methodName }
            ?: PrayerSettingsRepository.DEFAULT_METHOD
        val madhab = AsrMadhab.entries.firstOrNull { it.name == madhabName }
            ?: PrayerSettingsRepository.DEFAULT_MADHAB
        return WidgetPrayerData(lat, lon, city, method, madhab)
    }

    fun saveQuranSnapshot(context: Context, data: WidgetQuranData) {
        prefs(context).edit()
            .putInt(KEY_SURAH_ID, data.surahId)
            .putString(KEY_SURAH_NAME, data.surahName)
            .putString(KEY_SURAH_ARABIC, data.surahNameArabic)
            .putInt(KEY_AYAH, data.ayahNumber)
            .putInt(KEY_AYAH_COUNT, data.ayahCount)
            .putInt(KEY_JUZ, data.juz)
            .putString(KEY_PREVIEW, data.previewTranslation)
            .apply()
    }

    fun loadQuranSnapshot(context: Context): WidgetQuranData {
        val p = prefs(context)
        return WidgetQuranData(
            surahId = p.getInt(KEY_SURAH_ID, 1),
            surahName = p.getString(KEY_SURAH_NAME, null) ?: "Al-Fatihah",
            surahNameArabic = p.getString(KEY_SURAH_ARABIC, null) ?: "الفاتحة",
            ayahNumber = p.getInt(KEY_AYAH, 1),
            ayahCount = p.getInt(KEY_AYAH_COUNT, 7),
            juz = p.getInt(KEY_JUZ, 1),
            previewTranslation = p.getString(KEY_PREVIEW, null)
                ?: "In the name of Allah, the Entirely Merciful, the Especially Merciful.",
        )
    }

    fun scheduleNextPrayerRefresh(context: Context, triggerAtMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, PrayerWidgetRefreshReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            1001,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            alarmManager.set(AlarmManager.RTC, triggerAtMillis + 2_000L, pendingIntent)
        }
    }
}

/** Lightweight broadcast receiver fired near each prayer/sunrise boundary to refresh the widget. */
class PrayerWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                NextPrayerWidget().updateAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
