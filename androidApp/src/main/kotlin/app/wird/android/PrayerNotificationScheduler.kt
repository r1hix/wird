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
import app.wird.shared.prayer.PrayerName
import app.wird.shared.prayer.PrayerNotificationPlanner
import app.wird.shared.prayer.PrayerNotificationSettings
import app.wird.shared.prayer.PrayerNotificationSettingsRepository
import app.wird.shared.prayer.PrayerScheduleFingerprint
import app.wird.shared.prayer.PrayerSettings
import app.wird.shared.prayer.PrayerSettingsRepository
import app.wird.shared.prayer.ScheduledPrayerNotification
import java.time.ZoneId

/**
 * Schedules, cancels, and delivers local prayer notifications and intrusive alarms on Android.
 *
 * Custom short adhan recordings (< 30s) can be placed in `androidApp/src/main/res/raw/` as
 * `adhan_short.(ogg|mp3|wav)` and `fajr_adhan_short.(ogg|mp3|wav)`. When absent, alerts fall
 * back cleanly to the system default notification/alarm sound.
 */
object PrayerNotificationScheduler {

    private const val PREFS_NAME = "wird_prayer_notifications"
    private const val KEY_REQUEST_CODES = "scheduled_request_codes"
    private const val KEY_LAST_FINGERPRINT = "last_fingerprint"

    private const val EXTRA_TITLE = "extra_title"
    private const val EXTRA_BODY = "extra_body"
    private const val EXTRA_MODE = "extra_mode"
    private const val EXTRA_PRAYER = "extra_prayer"
    private const val EXTRA_RINGTONE_ID = "extra_ringtone_id"
    private const val EXTRA_INTRUSIVE = "extra_intrusive"
    private const val EXTRA_REQUEST_CODE = "extra_request_code"

    private const val CHANNEL_SILENT = "wird_prayer_silent"
    private const val CHANNEL_TONE = "wird_prayer_tone"
    private const val CHANNEL_ALARM_DEFAULT = "wird_prayer_alarm_default"
    private const val CHANNEL_ADHAN_CUSTOM = "wird_prayer_adhan_custom"
    private const val CHANNEL_ADHAN_DEFAULT = "wird_prayer_adhan_default"
    private const val CHANNEL_ADHAN_ALARM_CUSTOM = "wird_prayer_adhan_alarm_custom"
    private const val CHANNEL_FAJR_ADHAN_CUSTOM = "wird_prayer_fajr_adhan_custom"
    private const val CHANNEL_FAJR_ADHAN_DEFAULT = "wird_prayer_fajr_adhan_default"
    private const val CHANNEL_FAJR_ADHAN_ALARM_CUSTOM = "wird_prayer_fajr_adhan_alarm_custom"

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
        val notifAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarmAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val defaultNotifUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val defaultAlarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: defaultNotifUri
        val toneUri = rawSoundUri(context, "prayer_tone")
        val adhanUri = rawSoundUri(context, "adhan_short")
        val fajrUri = rawSoundUri(context, "fajr_adhan_short") ?: adhanUri

        val channels = listOf(
            NotificationChannel(CHANNEL_SILENT, "Silent prayer alerts", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Silent notifications for prayer times and reminders."
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(CHANNEL_TONE, "Prayer tones & reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Short tone notifications for prayer times and reminders."
                setSound(toneUri ?: defaultNotifUri, notifAudio)
                enableVibration(true)
            },
            NotificationChannel(CHANNEL_ALARM_DEFAULT, "Prayer alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Intrusive alarm that loops until stopped."
                setSound(defaultAlarmUri, alarmAudio)
                enableVibration(true)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(
                if (adhanUri != null) CHANNEL_ADHAN_CUSTOM else CHANNEL_ADHAN_DEFAULT,
                "Adhan (short)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Short adhan notification sound (under 30s)."
                setSound(adhanUri ?: defaultNotifUri, notifAudio)
                enableVibration(true)
            },
            NotificationChannel(
                if (fajrUri != null) CHANNEL_FAJR_ADHAN_CUSTOM else CHANNEL_FAJR_ADHAN_DEFAULT,
                "Fajr adhan (short)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Short Fajr adhan notification sound (under 30s)."
                setSound(fajrUri ?: defaultNotifUri, notifAudio)
                enableVibration(true)
            },
        )
        nm.createNotificationChannels(channels)

        if (adhanUri != null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ADHAN_ALARM_CUSTOM, "Adhan alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Intrusive adhan alarm that loops until stopped."
                    setSound(adhanUri, alarmAudio)
                    enableVibration(true)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (fajrUri != null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_FAJR_ADHAN_ALARM_CUSTOM, "Fajr adhan alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Intrusive Fajr adhan alarm that loops until stopped."
                    setSound(fajrUri, alarmAudio)
                    enableVibration(true)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }

    private fun ensureRingtoneChannel(
        context: Context,
        ringtoneId: String,
        intrusive: Boolean,
    ): String {
        val parsedUri = parseRingtoneUri(context, ringtoneId)
        if (parsedUri == null) {
            return if (intrusive) CHANNEL_ALARM_DEFAULT else CHANNEL_TONE
        }
        val hash = (ringtoneId.hashCode() and 0x0FFF_FFFF).toString(16)
        val channelId = if (intrusive) "wird_prayer_alarm_rt_$hash" else "wird_prayer_rt_$hash"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(channelId) != null) return channelId

        val audio = AudioAttributes.Builder()
            .setUsage(if (intrusive) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            channelId,
            if (intrusive) "Prayer ringtone alarm" else "Prayer ringtone",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(parsedUri, audio)
            enableVibration(true)
            if (intrusive) {
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        }
        nm.createNotificationChannel(channel)
        return channelId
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
                intrusiveAlarm = item.useIntrusiveAlarm,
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
            ?: PrayerAlertMode.TONE
        val prayer = intent.getStringExtra(EXTRA_PRAYER)
            ?.let { raw -> PrayerName.entries.firstOrNull { it.name == raw } }
            ?: PrayerName.FAJR
        val ringtoneId = intent.getStringExtra(EXTRA_RINGTONE_ID).orEmpty()
        val intrusive = intent.getBooleanExtra(EXTRA_INTRUSIVE, false)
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

        val channelId = channelIdFor(context, mode, prayer, ringtoneId, intrusive)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        when {
            mode == PrayerAlertMode.SILENT -> {
                builder
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
            intrusive -> {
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
                    .addAction(0, "Stop", dismissPending)
                    .setDeleteIntent(dismissPending)
            }
            else -> {
                builder
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
            }
        }

        val notification = builder.build()
        if (intrusive && mode != PrayerAlertMode.SILENT && mode != PrayerAlertMode.OFF) {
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
        intrusiveAlarm: Boolean,
        canExact: Boolean,
        pendingIntent: PendingIntent,
    ) {
        if (intrusiveAlarm && canExact) {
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
            putExtra(EXTRA_TITLE, item.title)
            putExtra(EXTRA_BODY, item.body)
            putExtra(EXTRA_MODE, item.mode.name)
            putExtra(EXTRA_PRAYER, item.prayer.name)
            putExtra(EXTRA_RINGTONE_ID, item.ringtoneId)
            putExtra(EXTRA_INTRUSIVE, item.useIntrusiveAlarm)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun channelIdFor(
        context: Context,
        mode: PrayerAlertMode,
        prayer: PrayerName,
        ringtoneId: String,
        intrusive: Boolean,
    ): String = when (mode) {
        PrayerAlertMode.SILENT, PrayerAlertMode.OFF -> CHANNEL_SILENT
        PrayerAlertMode.TONE -> if (intrusive) CHANNEL_ALARM_DEFAULT else CHANNEL_TONE
        PrayerAlertMode.RINGTONE -> ensureRingtoneChannel(context, ringtoneId, intrusive)
        PrayerAlertMode.ADHAN -> {
            val isFajr = prayer == PrayerName.FAJR
            val hasFajr = rawSoundUri(context, "fajr_adhan_short") != null
            val hasAdhan = rawSoundUri(context, "adhan_short") != null
            when {
                intrusive && isFajr && (hasFajr || hasAdhan) -> CHANNEL_FAJR_ADHAN_ALARM_CUSTOM
                intrusive && hasAdhan -> CHANNEL_ADHAN_ALARM_CUSTOM
                intrusive -> CHANNEL_ALARM_DEFAULT
                isFajr && (hasFajr || hasAdhan) -> CHANNEL_FAJR_ADHAN_CUSTOM
                isFajr -> CHANNEL_FAJR_ADHAN_DEFAULT
                hasAdhan -> CHANNEL_ADHAN_CUSTOM
                else -> CHANNEL_ADHAN_DEFAULT
            }
        }
    }

    private fun parseRingtoneUri(context: Context, ringtoneId: String): Uri? {
        if (ringtoneId.startsWith("content://") || ringtoneId.startsWith("file://")) {
            return runCatching { Uri.parse(ringtoneId) }.getOrNull()
        }
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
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
