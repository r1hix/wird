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
            assertEquals(DEFAULT_RINGTONE_ID, cfg.ringtoneId)
            assertEquals(DEFAULT_RINGTONE_NAME, cfg.ringtoneName)
            assertFalse(cfg.intrusiveAlarm)
            assertEquals(0, cfg.remindBeforeMinutes)
            assertEquals(0, cfg.remindBeforeSunriseMinutes)
            assertFalse(cfg.isEnabledFor(prayer))
        }

        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.RINGTONE)
        repo.setRingtone(PrayerName.FAJR, "chimes", "Chimes")
        repo.setIntrusiveAlarm(PrayerName.FAJR, true)
        repo.setRemindBefore(PrayerName.FAJR, 15)
        repo.setRemindBeforeSunrise(10)
        repo.markTapHintSeen()

        val reloaded = PrayerNotificationSettingsRepository(store).settings.value
        assertTrue(reloaded.hasSeenTapHint)
        assertTrue(reloaded.hasAnyEnabledAlert())
        assertTrue(reloaded.hasAnyIntrusiveAlarm())
        val fajr = reloaded.forPrayer(PrayerName.FAJR)
        assertEquals(PrayerAlertMode.RINGTONE, fajr.mode)
        assertEquals("chimes", fajr.ringtoneId)
        assertEquals("Chimes", fajr.ringtoneName)
        assertTrue(fajr.intrusiveAlarm)
        assertTrue(fajr.isAlarmActive)
        assertEquals(15, fajr.remindBeforeMinutes)
        assertEquals(10, fajr.remindBeforeSunriseMinutes)
    }

    @Test
    fun intrusiveAlarmIsActiveOnlyForRingtoneMode() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setIntrusiveAlarm(PrayerName.ASR, true)
        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.OFF)
        assertFalse(repo.settings.value.forPrayer(PrayerName.ASR).isAlarmActive)

        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.SILENT)
        assertFalse(repo.settings.value.forPrayer(PrayerName.ASR).isAlarmActive)

        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.TONE)
        assertFalse(repo.settings.value.forPrayer(PrayerName.ASR).isAlarmActive)

        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.ADHAN)
        assertFalse(repo.settings.value.forPrayer(PrayerName.ASR).isAlarmActive)

        repo.setAlertMode(PrayerName.ASR, PrayerAlertMode.RINGTONE)
        assertTrue(repo.settings.value.forPrayer(PrayerName.ASR).isAlarmActive)
    }

    @Test
    fun repositoryValidatesInputsAndMigratesLegacyValues() {
        val store = MapSettings()
        store.putString("prayer.alert.fajr.mode", "FAJR_ADHAN")
        store.putString("prayer.alert.dhuhr.mode", "SOUND")
        store.putString("prayer.alert.asr.mode", "ALARM")

        val repo = PrayerNotificationSettingsRepository(store)
        assertEquals(PrayerAlertMode.ADHAN, repo.settings.value.forPrayer(PrayerName.FAJR).mode)
        assertEquals(PrayerAlertMode.TONE, repo.settings.value.forPrayer(PrayerName.DHUHR).mode)
        assertEquals(PrayerAlertMode.TONE, repo.settings.value.forPrayer(PrayerName.ASR).mode)
        assertTrue(repo.settings.value.forPrayer(PrayerName.ASR).intrusiveAlarm)

        repo.setAlertMode(PrayerName.SUNRISE, PrayerAlertMode.ADHAN)
        repo.setRemindBefore(PrayerName.SUNRISE, 15)
        repo.setRemindBefore(PrayerName.MAGHRIB, 7)
        repo.setRemindBeforeSunrise(25)
        repo.setRingtone(PrayerName.MAGHRIB, "  ", "Blank")

        assertEquals(0, repo.settings.value.forPrayer(PrayerName.MAGHRIB).remindBeforeMinutes)
        assertEquals(0, repo.settings.value.forPrayer(PrayerName.FAJR).remindBeforeSunriseMinutes)
        assertEquals(DEFAULT_RINGTONE_ID, repo.settings.value.forPrayer(PrayerName.MAGHRIB).ringtoneId)
    }

    @Test
    fun applyToAllCopiesRingtoneAndAlarmAndKeepsSunriseReminderFajrOnly() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.RINGTONE)
        repo.setRingtone(PrayerName.FAJR, "soft_bells", "Soft bells")
        repo.setIntrusiveAlarm(PrayerName.FAJR, true)
        repo.setRemindBefore(PrayerName.FAJR, 10)
        repo.setRemindBeforeSunrise(15)

        repo.applyToAll(PrayerName.FAJR)

        val settings = repo.settings.value
        OBLIGATORY_PRAYERS.forEach { prayer ->
            val cfg = settings.forPrayer(prayer)
            assertEquals(PrayerAlertMode.RINGTONE, cfg.mode)
            assertEquals("soft_bells", cfg.ringtoneId)
            assertEquals("Soft bells", cfg.ringtoneName)
            assertTrue(cfg.intrusiveAlarm)
            assertEquals(10, cfg.remindBeforeMinutes)
            val expectedSunrise = if (prayer == PrayerName.FAJR) 15 else 0
            assertEquals(expectedSunrise, cfg.remindBeforeSunriseMinutes)
        }
    }

    @Test
    fun plannerRespectsIosCapSortsChronologicallyAndSetsAlarmFlag() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.FAJR, PrayerAlertMode.RINGTONE)
        repo.setIntrusiveAlarm(PrayerName.FAJR, true)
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

        val firstReminder = plan.first()
        assertEquals(PrayerName.ASR, firstReminder.prayer)
        assertEquals(ScheduledNotificationKind.REMINDER_BEFORE_PRAYER, firstReminder.kind)
        assertEquals(PrayerAlertMode.TONE, firstReminder.mode)
        assertFalse(firstReminder.useIntrusiveAlarm)

        val firstMain = plan.first { it.kind == ScheduledNotificationKind.PRAYER_TIME }
        assertEquals(PrayerName.ASR, firstMain.prayer)
        assertTrue(firstMain.useIntrusiveAlarm)
    }

    @Test
    fun plannerUsesSilentModeForRemindersWhenMainAlertIsSilent() {
        val repo = PrayerNotificationSettingsRepository(MapSettings())
        repo.setAlertMode(PrayerName.MAGHRIB, PrayerAlertMode.SILENT)
        repo.setIntrusiveAlarm(PrayerName.MAGHRIB, true)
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
        assertFalse(reminder.useIntrusiveAlarm)

        val main = plan.first { it.kind == ScheduledNotificationKind.PRAYER_TIME }
        assertEquals(PrayerAlertMode.SILENT, main.mode)
        assertFalse(main.useIntrusiveAlarm)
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
    fun viewModelEmitsRingtoneAndIntrusiveAlarmUpdates() = runTest {
        val prayerRepo = PrayerSettingsRepository(MapSettings())
        val notifRepo = PrayerNotificationSettingsRepository(MapSettings())
        val now = PrayerCalculator.scheduleFor(
            baseDate, prayerRepo.latitude, prayerRepo.longitude, prayerRepo.method, prayerRepo.madhab,
        ).timeOf(PrayerName.DHUHR)
        val vm = PrayerViewModel(prayerRepo, notifRepo, backgroundScope, { now }, { zoneId })

        var latest = vm.uiState.value
        vm.uiState.onEach { latest = it }.launchIn(backgroundScope)
        runCurrent()

        vm.setPrayerAlertMode(PrayerName.ASR, PrayerAlertMode.RINGTONE)
        vm.setPrayerRingtone(PrayerName.ASR, "chimes", "Chimes")
        vm.setPrayerIntrusiveAlarm(PrayerName.ASR, true)
        vm.setPrayerRemindBefore(PrayerName.ASR, 15)
        vm.markAlertHintSeen()
        runCurrent()

        val asr = latest.notifications.forPrayer(PrayerName.ASR)
        assertTrue(latest.notifications.hasSeenTapHint)
        assertEquals(PrayerAlertMode.RINGTONE, asr.mode)
        assertEquals("chimes", asr.ringtoneId)
        assertEquals("Chimes", asr.ringtoneName)
        assertTrue(asr.isAlarmActive)
        assertEquals(15, asr.remindBeforeMinutes)
    }
}
