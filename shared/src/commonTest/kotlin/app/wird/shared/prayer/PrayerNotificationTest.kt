package app.wird.shared.prayer

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PrayerNotificationTest {

    private val zoneId = "Asia/Karachi"
    private val baseDate = LocalDate(2026, 12, 5)
    private val defaultPrayerSettings = PrayerSettings(
        latitude = 33.6844,
        longitude = 73.0479,
        cityName = "Islamabad",
        method = PrayerMethod.KARACHI,
        madhab = AsrMadhab.HANAFI,
        isDefaultLocation = false,
    )

    @Test
    fun repositoryDefaultsAllAlertsOffAndPersistsChanges() {
        val store = MapSettings()
        val repo = PrayerNotificationSettingsRepository(store)
        assertFalse(repo.settings.value.hasSeenTapHint)
        assertFalse(repo.settings.value.hasAnyEnabledAlert())
        OBLIGATORY_PRAYERS.forEach { prayer ->
            val cfg = repo.settings.value.forPrayer(prayer)
            assertEquals(PrayerAlertMode.OFF, cfg.mode)
            assertEquals(0, cfg.remindBeforeMinutes)
            assertEquals(0, cfg.remindBeforeSunriseMinutes)
            assertFalse(cfg.isEnabledFor(prayer))
        }

        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.FAJR_ADHAN)
        repo.setRemindBefore(PrayerName.FAJR, 15)
        repo.setRemindBeforeSunrise(10)
        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.ALARM)
        repo.setRemindBefore(PrayerName.ASR, 30)
        repo.markTapHintSeen()

        val reloaded = PrayerNotificationSettingsRepository(store).settings.value
        assertTrue(reloaded.hasSeenTapHint)
        assertTrue(reloaded.hasAnyEnabledAlert())
        assertEquals(PrayerAlertMode.FAJR_ADHAN, reloaded.forPrayer(PrayerName.FAJR).mode)
        assertEquals(15, reloaded.forPrayer(PrayerName.FAJR).remindBeforeMinutes)
        assertEquals(10, reloaded.forPrayer(PrayerName.FAJR).remindBeforeSunriseMinutes)
        assertEquals(PrayerAlertMode.ALARM, reloaded.forPrayer(PrayerName.ASR).mode)
        assertEquals(30, reloaded.forPrayer(PrayerName.ASR).remindBeforeMinutes)
    }

    @Test
    fun repositoryValidatesInputsAndNormalizesFajrAdhan() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.DHUHR, PrayerAlertMode.FAJR_ADHAN)
        assertEquals(PrayerAlertMode.ADHAN, repo.settings.value.forPrayer(PrayerName.DHUHR).mode)

        repo.setAlertMode(PrayerName.SUNRISE, PrayerAlertMode.ADHAN)
        repo.setRemindBefore(PrayerName.SUNRISE, 15)
        repo.setRemindBefore(PrayerName.ASR, 7)
        repo.setRemindBeforeSunrise(25)

        assertEquals(0, repo.settings.value.forPrayer(PrayerName.ASR).remindBeforeMinutes)
        assertEquals(0, repo.settings.value.forPrayer(PrayerName.FAJR).remindBeforeSunriseMinutes)
        assertFalse(repo.settings.value.forPrayer(PrayerName.ASR).isEnabledFor(PrayerName.ASR))
        assertFalse(repo.settings.value.forPrayer(PrayerName.FAJR).isEnabledFor(PrayerName.FAJR))
    }

    @Test
    fun applyToAllMapsFajrAdhanToStandardAdhanAndKeepsSunriseReminderFajrOnly() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.FAJR_ADHAN)
        repo.setRemindBefore(PrayerName.FAJR, 10)
        repo.setRemindBeforeSunrise(15)

        repo.applyToAll(PrayerName.FAJR)

        val settings = repo.settings.value
        assertEquals(PrayerAlertMode.FAJR_ADHAN, settings.forPrayer(PrayerName.FAJR).mode)
        assertEquals(10, settings.forPrayer(PrayerName.FAJR).remindBeforeMinutes)
        assertEquals(15, settings.forPrayer(PrayerName.FAJR).remindBeforeSunriseMinutes)

        listOf(PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA).forEach { prayer ->
            val cfg = settings.forPrayer(prayer)
            assertEquals(PrayerAlertMode.ADHAN, cfg.mode)
            assertEquals(10, cfg.remindBeforeMinutes)
            assertEquals(0, cfg.remindBeforeSunriseMinutes)
        }
    }

    @Test
    fun applyToAllFromNonFajrPreservesFajrSunriseReminder() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setRemindBeforeSunrise(30)
        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.SILENT)
        repo.setRemindBefore(PrayerName.ASR, 15)

        repo.applyToAll(PrayerName.ASR)

        val settings = repo.settings.value
        OBLIGATORY_PRAYERS.forEach { prayer ->
            assertEquals(PrayerAlertMode.SILENT, settings.forPrayer(prayer).mode)
            assertEquals(15, settings.forPrayer(prayer).remindBeforeMinutes)
        }
        assertEquals(30, settings.forPrayer(PrayerName.FAJR).remindBeforeSunriseMinutes)
    }

    @Test
    fun plannerRespectsIosCapSortsChronologicallyAndSkipsPastTimes() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.FAJR_ADHAN)
        repo.setRemindBefore(PrayerName.FAJR, 15)
        repo.setRemindBeforeSunrise(10)
        repo.applyToAll(PrayerName.FAJR)

        val todaySchedule = PrayerCalculator.scheduleFor(
            baseDate,
            defaultPrayerSettings.latitude,
            defaultPrayerSettings.longitude,
            defaultPrayerSettings.method,
            defaultPrayerSettings.madhab,
        )
        // Start right after Dhuhr begins, so today's Fajr, Sunrise reminder, and Dhuhr are in the past.
        val now = todaySchedule.timeOf(PrayerName.DHUHR) + 1_000L

        val plan = PrayerNotificationPlanner.buildPlan(
            prayerSettings = defaultPrayerSettings,
            notificationSettings = repo.settings.value,
            nowEpochMillis = now,
            timeZoneId = zoneId,
            maxNotifications = PrayerNotificationPlanner.IOS_MAX_PENDING,
            maxDaysAhead = 14,
        )

        assertEquals(PrayerNotificationPlanner.IOS_MAX_PENDING, plan.size)
        assertTrue(plan.all { it.triggerAtEpochMillis > now })
        assertEquals(plan.sortedBy { it.triggerAtEpochMillis }.map { it.id }, plan.map { it.id })

        val first = plan.first()
        assertEquals(PrayerName.ASR, first.prayer)
        assertEquals(ScheduledNotificationKind.REMINDER_BEFORE_PRAYER, first.kind)
        assertEquals(todaySchedule.timeOf(PrayerName.ASR) - 15 * 60_000L, first.triggerAtEpochMillis)
        assertEquals(PrayerAlertMode.SOUND, first.mode)

        // Check sunrise reminder exists and triggers 10 min before Sunrise.
        val sunriseReminder = plan.first { it.kind == ScheduledNotificationKind.REMINDER_BEFORE_SUNRISE }
        assertEquals(PrayerName.FAJR, sunriseReminder.prayer)
        assertEquals(10, sunriseReminder.minutesBefore)
        assertEquals(PrayerAlertMode.SOUND, sunriseReminder.mode)
    }

    @Test
    fun plannerUsesSilentModeForRemindersWhenMainAlertIsSilent() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.MAGHRIB, PrayerAlertMode.SILENT)
        repo.setRemindBefore(PrayerName.MAGHRIB, 10)

        val todaySchedule = PrayerCalculator.scheduleFor(
            baseDate,
            defaultPrayerSettings.latitude,
            defaultPrayerSettings.longitude,
            defaultPrayerSettings.method,
            defaultPrayerSettings.madhab,
        )
        val now = todaySchedule.timeOf(PrayerName.DHUHR)
        val plan = PrayerNotificationPlanner.buildPlan(
            prayerSettings = defaultPrayerSettings,
            notificationSettings = repo.settings.value,
            nowEpochMillis = now,
            timeZoneId = zoneId,
            maxNotifications = 10,
            maxDaysAhead = 1,
        )

        val reminder = plan.first { it.kind == ScheduledNotificationKind.REMINDER_BEFORE_PRAYER }
        assertEquals(PrayerAlertMode.SILENT, reminder.mode)
        val main = plan.first { it.kind == ScheduledNotificationKind.PRAYER_TIME }
        assertEquals(PrayerAlertMode.SILENT, main.mode)
    }

    @Test
    fun plannerChangesWithLocationMethodAndTimeZone() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.ADHAN)
        val now = PrayerCalculator.scheduleFor(
            baseDate,
            defaultPrayerSettings.latitude,
            defaultPrayerSettings.longitude,
            defaultPrayerSettings.method,
            defaultPrayerSettings.madhab,
        ).timeOf(PrayerName.FAJR) - 2 * 60 * 60_000L

        val karachiPlan = PrayerNotificationPlanner.buildPlan(
            defaultPrayerSettings, repo.settings.value, now, zoneId, maxNotifications = 3, maxDaysAhead = 3,
        )
        val londonSettings = defaultPrayerSettings.copy(latitude = 51.5074, longitude = -0.1278, cityName = "London")
        val londonPlan = PrayerNotificationPlanner.buildPlan(
            londonSettings, repo.settings.value, now, "Europe/London", maxNotifications = 3, maxDaysAhead = 3,
        )
        val isnaPlan = PrayerNotificationPlanner.buildPlan(
            defaultPrayerSettings.copy(method = PrayerMethod.ISNA),
            repo.settings.value, now, zoneId, maxNotifications = 3, maxDaysAhead = 3,
        )

        assertTrue(karachiPlan.first().triggerAtEpochMillis != londonPlan.first().triggerAtEpochMillis)
        assertTrue(karachiPlan.first().triggerAtEpochMillis != isnaPlan.first().triggerAtEpochMillis)
    }

    @Test
    fun viewModelEmitsNotificationUpdates() = runTest {
        val prayerRepo = PrayerSettingsRepository(MapSettings())
        val notifRepo = PrayerNotificationSettingsRepository(MapSettings())
        val now = PrayerCalculator.scheduleFor(
            baseDate, prayerRepo.latitude, prayerRepo.longitude, prayerRepo.method, prayerRepo.madhab,
        ).timeOf(PrayerName.DHUHR)
        val vm = PrayerViewModel(prayerRepo, notifRepo, backgroundScope, { now }, { zoneId })

        var latest = vm.uiState.value
        vm.uiState.onEach { latest = it }.launchIn(backgroundScope)
        runCurrent()
        assertFalse(latest.notifications.hasAnyEnabledAlert())

        vm.setPrayerAlertMode(PrayerName.ASR, PrayerAlertMode.ADHAN)
        vm.setPrayerRemindBefore(PrayerName.ASR, 15)
        vm.markAlertHintSeen()
        runCurrent()

        assertTrue(latest.notifications.hasSeenTapHint)
        assertEquals(PrayerAlertMode.ADHAN, latest.notifications.forPrayer(PrayerName.ASR).mode)
        assertEquals(15, latest.notifications.forPrayer(PrayerName.ASR).remindBeforeMinutes)
        assertTrue(latest.notifications.forPrayer(PrayerName.ASR).isEnabledFor(PrayerName.ASR))
        assertFalse(latest.notifications.forPrayer(PrayerName.MAGHRIB).isEnabledFor(PrayerName.MAGHRIB))
    }
}
