package app.wird.android

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.wird.shared.prayer.PrayerAlertMode
import app.wird.shared.prayer.PrayerNotificationPlanner
import app.wird.shared.prayer.PrayerNotificationSettings
import app.wird.shared.prayer.PrayerNotificationSettingsRepository
import app.wird.shared.prayer.PrayerScheduleFingerprint
import app.wird.shared.prayer.PrayerSettings
import app.wird.shared.prayer.PrayerSettingsRepository
import app.wird.shared.prayer.ScheduledPrayerNotification
import java.time.ZoneId

/**
 * Schedules, cancels, and delivers local prayer alerts on Android using [AlarmManager].
 *
 * Custom short adhan recordings (< 30s) can be placed in `androidApp/src/main/res/raw/` as
 * `adhan_short.(ogg|mp3|wav)` and `fajr_adhan_short.(ogg|mp3|wav)`. When absent, channels fall
 * back cleanly to the system default notification sound.
 */
object PrayerNotificationScheduler {

    private const val PREFS_NAME = "wird_prayer_notifications"
    private const val KEY_REQUEST_CODES = "scheduled_request_codes"
    private const val KEY_LAST_FINGERPRINT = "last_fingerprint"

    private const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    private const val EXTRA_TITLE = "extra_title"
    private const val EXTRA_BODY = "extra_body"
    private const val EXTRA_MODE = "extra_mode"
    private const val EXTRA_REQUEST_CODE = "extra_request_code"

    private const val CHANNEL_SILENT = "wird_prayer_silent"
    private const val CHANNEL_SOUND = "wird_prayer_sound"
    private const val CHANNEL_ADHAN_CUSTOM = "wird_prayer_adhan_custom"
    private const val CHANNEL_ADHAN_FALLBACK = "wird_prayer_adhan_default"
    private const val CHANNEL_FAJR_ADHAN_CUSTOM = "wird_prayer_fajr_adhan_custom"
    private const val CHANNEL_FAJR_ADHAN_FALLBACK = "wird_prayer_fajr_adhan_default"
    private const val CHANNEL_ALARM = "wird_prayer_alarm"

    private const val DEFAULT_MAX_DAYS_AHEAD = 7

    fun areNotificationsAllowed(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val silent = NotificationChannel(
            CHANNEL_SILENT,
            "Silent prayer alerts",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Silent notifications for prayer times and reminders."
            setSound(null, null)
            enableVibration(false)
        }

        val notifAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val sound = NotificationChannel(
            CHANNEL_SOUND,
            "Prayer reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Default sound notifications for prayer times and reminders."
            setSound(defaultSoundUri, notifAudio)
            enableVibration(true)
        }

        val adhanUri = rawSoundUri(context, "adhan_short")
        val adhanChannel = NotificationChannel(
            if (adhanUri != null) CHANNEL_ADHAN_CUSTOM else CHANNEL_ADHAN_FALLBACK,
            "Adhan (short)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Short adhan notification sound (under 30s)."
            setSound(adhanUri ?: defaultSoundUri, notifAudio)
            enableVibration(true)
        }

        val fajrUri = rawSoundUri(context, "fajr_adhan_short") ?: adhanUri
        val fajrChannel = NotificationChannel(
            if (fajrUri != null) CHANNEL_FAJR_ADHAN_CUSTOM else CHANNEL_FAJR_ADHAN_FALLBACK,
            "Fajr adhan (short)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Short Fajr adhan notification sound (under 30s)."
            setSound(fajrUri ?: defaultSoundUri, notifAudio)
            enableVibration(true)
        }

        val alarmAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: defaultSoundUri
        val alarm = NotificationChannel(
            CHANNEL_ALARM,
            "Prayer alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Full alarm ringtone that loops until dismissed."
            setSound(alarmUri, alarmAudio)
            enableVibration(true)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannels(listOf(silent, sound, adhanChannel, fajrChannel, alarm))
    }

    fun rescheduleFromStorage(context: Context, force: Boolean = true) {
        val prayerSettings = PrayerSettingsRepository().settings.value
        val notificationSettings = PrayerNotificationSettingsRepository().settings.value
        reschedule(context, prayerSettings, notificationSettings, force = force)
    }

    fun reschedule(
        context: Context,
        prayerSettings: PrayerSettings,
        notificationSettings: PrayerNotificationSettings,
        force: Boolean = false,
    ) {
        val appContext = context.applicationContext
        val timeZoneId = ZoneId.systemDefault().id
        val fingerprint = PrayerScheduleFingerprint.of(
            prayerSettings = prayerSettings,
            notificationSettings = notificationSettings,
            timeZoneId = timeZoneId,
        ).toString() + "|exact=${canScheduleExactAlarms(appContext)}|allowed=${areNotificationsAllowed(appContext)}"

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!force && prefs.getString(KEY_LAST_FINGERPRINT, null) == fingerprint) {
            return
        }

        ensureChannels(appContext)
        cancelAll(appContext)
        prefs.edit().putString(KEY_LAST_FINGERPRINT, fingerprint).apply()

        if (!notificationSettings.hasAnyEnabledAlert() || !areNotificationsAllowed(appContext)) {
            return
        }

        val plan = PrayerNotificationPlanner.buildPlan(
            prayerSettings = prayerSettings,
            notificationSettings = notificationSettings,
            nowEpochMillis = System.currentTimeMillis(),
            timeZoneId = timeZoneId,
            maxNotifications = PrayerNotificationPlanner.ANDROID_DEFAULT_MAX,
            maxDaysAhead = DEFAULT_MAX_DAYS_AHEAD,
        )

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = canScheduleExactAlarms(appContext)
        val savedCodes = mutableSetOf<String>()

        plan.forEach { item ->
            val requestCode = requestCodeFor(item.id)
            val pendingIntent = alarmPendingIntent(appContext, item, requestCode)
            savedCodes += requestCode.toString()

            scheduleSingle(
                context = appContext,
                alarmManager = alarmManager,
                triggerAtMillis = item.triggerAtEpochMillis,
                mode = item.mode,
                canExact = canExact,
                pendingIntent = pendingIntent,
            )
        }

        prefs.edit().putStringSet(KEY_REQUEST_CODES, savedCodes).apply()
    }

    fun cancelAll(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val existing = prefs.getStringSet(KEY_REQUEST_CODES, emptySet()).orEmpty()
        existing.forEach { rawCode ->
            val code = rawCode.toIntOrNull() ?: return@forEach
            val intent = Intent(appContext, PrayerNotificationReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                appContext,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        prefs.edit().remove(KEY_REQUEST_CODES).apply()
    }

    internal fun showNotification(context: Context, intent: Intent) {
        ensureChannels(context)
        if (!areNotificationsAllowed(context)) return

        val title = intent.getStringExtra(EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val mode = intent.getStringExtra(EXTRA_MODE)
            ?.let { raw -> PrayerAlertMode.entries.firstOrNull { it.name == raw } }
            ?: PrayerAlertMode.SOUND
        val notificationId = intent.getIntExtra(EXTRA_REQUEST_CODE, 0)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(WidgetDeepLink.EXTRA_TAB, WidgetDeepLink.TAB_PRAYER)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = channelIdFor(context, mode)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        when (mode) {
            PrayerAlertMode.SILENT -> {
                builder
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
            PrayerAlertMode.ALARM -> {
                val dismissIntent = Intent(context, PrayerAlarmDismissReceiver::class.java).apply {
                    putExtra(EXTRA_REQUEST_CODE, notificationId)
                }
                val dismissPending = PendingIntent.getBroadcast(
                    context,
                    notificationId + 1_000_000,
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .addAction(0, "Dismiss", dismissPending)
                    .setDeleteIntent(dismissPending)
            }
            PrayerAlertMode.SOUND,
            PrayerAlertMode.ADHAN,
            PrayerAlertMode.FAJR_ADHAN,
            PrayerAlertMode.OFF,
            -> {
                builder
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
        }

        val notification = builder.build()
        if (mode == PrayerAlertMode.ALARM) {
            notification.flags = notification.flags or Notification.FLAG_INSISTENT
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notificationId, notification)
    }

    internal fun dismissNotification(context: Context, notificationId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationId)
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        mode: PrayerAlertMode,
        canExact: Boolean,
        pendingIntent: PendingIntent,
    ) {
        if (mode == PrayerAlertMode.ALARM && canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(WidgetDeepLink.EXTRA_TAB, WidgetDeepLink.TAB_PRAYER)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    pendingIntent,
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            return
        }

        if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun alarmPendingIntent(
        context: Context,
        item: ScheduledPrayerNotification,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, PrayerNotificationReceiver::class.java).apply {
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
            putExtra(EXTRA_TITLE, item.title)
            putExtra(EXTRA_BODY, item.body)
            putExtra(EXTRA_MODE, item.mode.name)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun channelIdFor(context: Context, mode: PrayerAlertMode): String = when (mode) {
        PrayerAlertMode.SILENT -> CHANNEL_SILENT
        PrayerAlertMode.ADHAN -> if (rawSoundUri(context, "adhan_short") != null) {
            CHANNEL_ADHAN_CUSTOM
        } else {
            CHANNEL_ADHAN_FALLBACK
        }
        PrayerAlertMode.FAJR_ADHAN -> if (
            rawSoundUri(context, "fajr_adhan_short") != null ||
            rawSoundUri(context, "adhan_short") != null
        ) {
            CHANNEL_FAJR_ADHAN_CUSTOM
        } else {
            CHANNEL_FAJR_ADHAN_FALLBACK
        }
        PrayerAlertMode.ALARM -> CHANNEL_ALARM
        PrayerAlertMode.SOUND, PrayerAlertMode.OFF -> CHANNEL_SOUND
    }

    private fun rawSoundUri(context: Context, rawName: String): Uri? {
        val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
        if (resId == 0) return null
        return Uri.parse("android.resource://${context.packageName}/$resId")
    }

    private fun requestCodeFor(id: String): Int =
        (id.hashCode() and 0x0FFF_FFFF).let { if (it == 0) 1 else it }
}

class PrayerNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerNotificationScheduler.showNotification(context, intent)
    }
}

class PrayerAlarmDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("extra_request_code", 0)
        if (id != 0) PrayerNotificationScheduler.dismissNotification(context, id)
    }
}

class PrayerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> PrayerNotificationScheduler.rescheduleFromStorage(context, force = true)
        }
    }
}
