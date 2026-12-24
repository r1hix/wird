package app.wird.android

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.wird.shared.prayer.ALLOWED_REMINDER_MINUTES
import app.wird.shared.prayer.AsrMadhab
import app.wird.shared.prayer.OBLIGATORY_PRAYERS
import app.wird.shared.prayer.PrayerAlertConfig
import app.wird.shared.prayer.PrayerAlertMode
import app.wird.shared.prayer.PrayerMethod
import app.wird.shared.prayer.PrayerName
import app.wird.shared.prayer.PrayerSnapshot
import app.wird.shared.prayer.PrayerUiState
import app.wird.shared.prayer.PrayerViewModel
import app.wird.shared.prayer.SkyPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val HijriFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

private fun formatTime(epochMillis: Long): String =
    TimeFormat.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

private fun formatHijriDate(epochMillis: Long): String = runCatching {
    val localDate = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    HijriFormat.format(HijrahDate.from(localDate))
}.getOrDefault("")

private fun hijriDayOfMonth(epochMillis: Long): Int = runCatching {
    val localDate = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    HijrahDate.from(localDate).get(ChronoField.DAY_OF_MONTH)
}.getOrDefault(15)

private fun formatCountdown(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
    if (totalSeconds <= 0L) return "Now"
    if (totalSeconds < 60L) return "in ${totalSeconds}s"
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours == 0L -> "in ${minutes}m"
        minutes == 0L -> "in ${hours}h"
        else -> "in ${hours}h ${minutes}m"
    }
}

private fun PrayerName.title(): String = when (this) {
    PrayerName.FAJR -> "Fajr"
    PrayerName.SUNRISE -> "Sunrise"
    PrayerName.DHUHR -> "Dhuhr"
    PrayerName.ASR -> "Asr"
    PrayerName.MAGHRIB -> "Maghrib"
    PrayerName.ISHA -> "Isha"
}

private fun PrayerMethod.title(): String = when (this) {
    PrayerMethod.KARACHI -> "Karachi"
    PrayerMethod.MWL -> "Muslim World League"
    PrayerMethod.ISNA -> "ISNA"
    PrayerMethod.UMM_AL_QURA -> "Umm al-Qura"
    PrayerMethod.DUBAI -> "Dubai"
    PrayerMethod.EGYPTIAN -> "Egyptian"
    PrayerMethod.JAAFRI -> "Ja'fari (Ithna Ashari)"
}

private fun AsrMadhab.title(): String = when (this) {
    AsrMadhab.HANAFI -> "Hanafi"
    AsrMadhab.SHAFI -> "Standard"
}

private fun AsrMadhab.subtitle(): String? = when (this) {
    AsrMadhab.HANAFI -> null
    AsrMadhab.SHAFI -> "Shafi'i, Maliki, Hanbali"
}

private fun prayerIconColor(name: PrayerName, dark: Boolean, accent: Color): Color = when (name) {
    PrayerName.FAJR -> accent
    PrayerName.SUNRISE, PrayerName.DHUHR -> if (dark) Color(0xFFE3B34C) else Color(0xFFA87D14)
    PrayerName.ASR -> if (dark) Color(0xFFE09145) else Color(0xFFB5651D)
    PrayerName.MAGHRIB -> if (dark) Color(0xFFD97E52) else Color(0xFFA84E24)
    PrayerName.ISHA -> if (dark) Color(0xFF8F9CE0) else Color(0xFF4B588E)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerScreen(viewModel: PrayerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()
    var locating by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var showQibla by remember { mutableStateOf(false) }
    var selectedAlertPrayer by remember { mutableStateOf<PrayerName?>(null) }
    var notificationsAllowed by remember {
        mutableStateOf(PrayerNotificationScheduler.areNotificationsAllowed(context))
    }
    var notificationsDenied by remember { mutableStateOf(false) }
    var exactAlarmsAllowed by remember {
        mutableStateOf(PrayerNotificationScheduler.canScheduleExactAlarms(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = PrayerNotificationScheduler.areNotificationsAllowed(context)
                if (notificationsAllowed) notificationsDenied = false
                exactAlarmsAllowed = PrayerNotificationScheduler.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val allowed = granted && PrayerNotificationScheduler.areNotificationsAllowed(context)
        notificationsAllowed = allowed
        notificationsDenied = !allowed
        PrayerNotificationScheduler.reschedule(
            context = context,
            prayerSettings = state.settings,
            notificationSettings = state.notifications,
            force = true,
        )
    }

    fun requestNotificationPermissionIfNeeded() {
        val allowed = PrayerNotificationScheduler.areNotificationsAllowed(context)
        notificationsAllowed = allowed
        if (allowed) {
            notificationsDenied = false
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val alreadyGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (alreadyGranted) {
                // System-level notifications toggle is disabled in app settings.
                notificationsDenied = true
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            notificationsDenied = true
        }
    }

    fun refreshLocation() {
        if (locating) return
        locating = true
        scope.launch {
            fetchLocation(context)?.let { viewModel.updateLocation(it.latitude, it.longitude, it.city) }
            locating = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> if (result.values.any { it }) refreshLocation() }

    fun requestLocation() {
        val granted = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (granted) {
            refreshLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            PrayerHeader(
                state = state,
                locating = locating,
                onRefresh = ::requestLocation,
                onQibla = { showQibla = true },
            )
        }
        item {
            NextPrayerHeroCard(
                snapshot = state.snapshot,
                dark = dark,
            )
        }
        item {
            PrayerScheduleList(
                state = state,
                dark = dark,
                onOpenMethod = { showMethod = true },
                onSelectPrayer = { prayer ->
                    viewModel.markAlertHintSeen()
                    notificationsAllowed = PrayerNotificationScheduler.areNotificationsAllowed(context)
                    exactAlarmsAllowed = PrayerNotificationScheduler.canScheduleExactAlarms(context)
                    selectedAlertPrayer = prayer
                },
            )
        }
    }

    selectedAlertPrayer?.let { prayer ->
        ModalBottomSheet(
            onDismissRequest = { selectedAlertPrayer = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            PrayerAlertSheet(
                prayer = prayer,
                prayerTimeText = formatTime(state.snapshot.schedule.timeOf(prayer)),
                config = state.notifications.forPrayer(prayer),
                notificationsAllowed = notificationsAllowed,
                notificationsDenied = notificationsDenied,
                exactAlarmsAllowed = exactAlarmsAllowed,
                onDismiss = { selectedAlertPrayer = null },
                onOpenSettings = { PrayerNotificationScheduler.openNotificationSettings(context) },
                onOpenExactAlarmSettings = { PrayerNotificationScheduler.openExactAlarmSettings(context) },
                onSelectMode = { mode ->
                    viewModel.setPrayerAlertMode(prayer, mode)
                    if (mode != PrayerAlertMode.OFF) {
                        requestNotificationPermissionIfNeeded()
                    }
                },
                onSelectRingtone = { id, name ->
                    viewModel.setPrayerRingtone(prayer, id, name)
                },
                onToggleIntrusiveAlarm = { enabled ->
                    viewModel.setPrayerIntrusiveAlarm(prayer, enabled)
                    if (enabled) {
                        requestNotificationPermissionIfNeeded()
                    }
                },
                onSelectRemindBefore = { minutes ->
                    viewModel.setPrayerRemindBefore(prayer, minutes)
                    if (minutes > 0) {
                        requestNotificationPermissionIfNeeded()
                    }
                },
                onSelectBeforeSunrise = { minutes ->
                    viewModel.setFajrRemindBeforeSunrise(minutes)
                    if (minutes > 0) {
                        requestNotificationPermissionIfNeeded()
                    }
                },
                onApplyToAll = {
                    viewModel.applyAlertToAll(prayer)
                    if (state.notifications.forPrayer(prayer).isEnabledFor(prayer)) {
                        requestNotificationPermissionIfNeeded()
                    }
                },
            )
        }
    }

    if (showMethod) {
        ModalBottomSheet(
            onDismissRequest = { showMethod = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) { MethodSheet(state, viewModel) }
    }
    if (showQibla) {
        ModalBottomSheet(
            onDismissRequest = { showQibla = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) { QiblaSheet(state) }
    }
}

@Composable
private fun PrayerHeader(
    state: PrayerUiState,
    locating: Boolean,
    onRefresh: () -> Unit,
    onQibla: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val settings = state.settings
    val hijri = remember(state.snapshot.schedule.date) {
        formatHijriDate(state.snapshot.nowEpochMillis)
    }
    val bearingText = "${state.snapshot.qiblaBearing.roundToInt()}°"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onRefresh)
                .defaultMinSize(minHeight = 48.dp)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (locating) "Locating…" else settings.cityName,
                    color = scheme.onBackground,
                    fontSize = 30.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                ChevronDownIcon(
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hijri.isNotEmpty()) {
                    Text(
                        text = hijri,
                        color = scheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (settings.isDefaultLocation && !locating) {
                    Text(
                        text = if (hijri.isNotEmpty()) "· Set location" else "Set location",
                        color = scheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainer)
                .border(0.75.dp, scheme.outlineVariant, CircleShape)
                .clickable(onClick = onQibla)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { contentDescription = "Qibla, ${state.snapshot.qiblaBearing.roundToInt()} degrees" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CompassBadgeIcon(color = scheme.primary)
            Text(
                text = bearingText,
                color = scheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

@Composable
private fun NextPrayerHeroCard(snapshot: PrayerSnapshot, dark: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val cardBase = scheme.surfaceContainer
    val accent = scheme.primary
    val skyPhase = snapshot.progress.skyPhase
    val hijriDay = remember(snapshot.schedule.date) {
        hijriDayOfMonth(snapshot.nowEpochMillis)
    }

    val targetTopTint = lerp(cardBase, accent, if (dark) 0.16f else 0.13f)
    val targetBottomTint = when (skyPhase) {
        SkyPhase.FAJR_TO_SUNRISE -> lerp(
            cardBase,
            if (dark) Color(0xFF9C7A68) else Color(0xFFE5BCA4),
            if (dark) 0.08f else 0.14f,
        )
        SkyPhase.SUNRISE_TO_ASR -> lerp(
            cardBase,
            if (dark) Color(0xFF5D89A3) else Color(0xFFBBD6E8),
            if (dark) 0.06f else 0.12f,
        )
        SkyPhase.ASR_TO_MAGHRIB -> lerp(
            cardBase,
            if (dark) Color(0xFFC2914E) else Color(0xFFEBC88A),
            if (dark) 0.09f else 0.16f,
        )
        SkyPhase.MAGHRIB_TO_ISHA -> lerp(
            cardBase,
            if (dark) Color(0xFF8A5872) else Color(0xFFD5A5B2),
            if (dark) 0.10f else 0.14f,
        )
        SkyPhase.ISHA_TO_LAST_THIRD, SkyPhase.LAST_THIRD_TO_FAJR -> lerp(
            cardBase,
            if (dark) Color(0xFF28426B) else Color(0xFF9FB0CA),
            if (dark) 0.10f else 0.11f,
        )
    }
    val topTint by animateColorAsState(targetTopTint, tween(600), label = "heroTop")
    val bottomTint by animateColorAsState(targetBottomTint, tween(600), label = "heroBottom")
    val shape = RoundedCornerShape(28.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(topTint, bottomTint),
                    start = Offset.Zero,
                    end = Offset(900f, 650f),
                ),
            )
            .border(0.75.dp, scheme.outlineVariant, shape)
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (snapshot.isNextPrayerTomorrow) "Next · Tomorrow" else "Next prayer",
                    color = scheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = snapshot.nextPrayer.title(),
                    color = scheme.onSurface,
                    fontSize = 48.sp,
                    lineHeight = 52.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatTime(snapshot.nextPrayerEpochMillis),
                    color = scheme.onSurfaceVariant,
                    fontSize = 17.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = formatCountdown(snapshot.remainingMillis),
                    color = accent,
                    fontSize = 28.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }

            PrayerArchIllustration(
                skyPhase = skyPhase,
                skyProgress = snapshot.progress.skyProgress.toFloat(),
                hijriDay = hijriDay,
                dark = dark,
                accent = accent,
                cardSurface = cardBase,
                modifier = Modifier.size(width = 96.dp, height = 132.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        IntervalProgressBar(snapshot = snapshot)
    }
}

@Composable
private fun IntervalProgressBar(snapshot: PrayerSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val progress = snapshot.progress
    val fraction = progress.fraction.toFloat().coerceIn(0f, 1f)
    val trackColor = scheme.onSurface.copy(alpha = 0.14f)
    val fillColor = scheme.primary
    val thumbSize = 14.dp
    val trackHeight = 6.dp

    val lastThird = progress.lastThirdEpochMillis
    val current = snapshot.currentPrayer
    val centerLabel = when {
        lastThird != null -> {
            val formatted = formatTime(lastThird)
            if (progress.isInLastThird) "Last third since $formatted" else "Last third at $formatted"
        }
        current != null -> "${current.title()} active"
        else -> "${snapshot.nextPrayer.title()} next"
    }
    val emphasizeCenter = progress.isInLastThird || current != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "${progress.startName.title()} to ${progress.endName.title()}, $centerLabel"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbSize),
            contentAlignment = Alignment.CenterStart,
        ) {
            val usableWidth = (maxWidth - thumbSize).coerceAtLeast(0.dp)
            val thumbOffset = usableWidth * fraction

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(trackColor),
            )
            Box(
                Modifier
                    .width(thumbOffset + thumbSize / 2)
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(fillColor),
            )
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(fillColor),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = progress.startName.title(),
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            Text(
                text = centerLabel,
                color = if (emphasizeCenter) scheme.primary else scheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = if (emphasizeCenter) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Text(
                text = progress.endName.title(),
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun PrayerScheduleList(
    state: PrayerUiState,
    dark: Boolean,
    onOpenMethod: () -> Unit,
    onSelectPrayer: (PrayerName) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val snap = state.snapshot
    val settings = state.settings
    val notifications = state.notifications
    val sunriseTime = formatTime(snap.schedule.timeOf(PrayerName.SUNRISE))
    val lastThirdTime = formatTime(snap.schedule.lastThirdOfNightEpochMillis)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (!notifications.hasSeenTapHint) {
            Text(
                text = "Tap a prayer to set its alert.",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        OBLIGATORY_PRAYERS.forEach { name ->
            val millis = snap.schedule.timeOf(name)
            val isNext = name == snap.nextPrayer && !snap.isNextPrayerTomorrow
            val isCurrent = name == snap.currentPrayer
            val isPast = millis < snap.nowEpochMillis && !isCurrent && !isNext
            val alertEnabled = notifications.forPrayer(name).isEnabledFor(name)
            val subtitle = when (name) {
                PrayerName.FAJR -> "Ends at sunrise, $sunriseTime"
                PrayerName.ISHA -> "Last third at $lastThirdTime"
                else -> null
            }

            PrayerRow(
                name = name,
                timeText = formatTime(millis),
                subtitle = subtitle,
                isNext = isNext,
                active = isCurrent,
                past = isPast,
                alertEnabled = alertEnabled,
                dark = dark,
                onClick = { onSelectPrayer(name) },
            )
        }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(thickness = 0.75.dp, color = scheme.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenMethod)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${settings.method.title()} method, ${settings.madhab.title()} Asr",
                color = scheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Text(
                text = "Change ›",
                color = scheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PrayerRow(
    name: PrayerName,
    timeText: String,
    subtitle: String?,
    isNext: Boolean,
    active: Boolean,
    past: Boolean,
    alertEnabled: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bgColor = if (active) {
        scheme.primary.copy(alpha = if (dark) 0.18f else 0.13f)
    } else {
        Color.Transparent
    }
    val rowAlpha = if (past) 0.68f else 1f
    val labelColor = scheme.onSurface
    val timeColor = if (isNext) scheme.primary else scheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (subtitle != null) 10.dp else 13.dp)
            .semantics {
                contentDescription = if (alertEnabled) {
                    "${name.title()}, $timeText"
                } else {
                    "${name.title()}, $timeText, alert off"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrayerTimeIcon(
            name = name,
            color = prayerIconColor(name, dark, scheme.primary),
            iconSize = 20.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = name.title(),
                    color = labelColor,
                    fontSize = 17.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                )
                if (active) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    )
                }
                if (!alertEnabled) {
                    BellSlashIcon(
                        color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Text(
            text = timeText,
            color = timeColor,
            fontSize = 17.sp,
            fontWeight = if (active || isNext) FontWeight.SemiBold else FontWeight.Normal,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

private data class StarSpec(val x: Float, val y: Float, val r: Float, val alpha: Float, val extra: Boolean)

private val ArchStars = listOf(
    StarSpec(0.24f, 0.27f, 1.3f, 0.85f, false),
    StarSpec(0.41f, 0.19f, 1.0f, 0.70f, false),
    StarSpec(0.62f, 0.22f, 1.4f, 0.90f, false),
    StarSpec(0.77f, 0.34f, 1.0f, 0.72f, false),
    StarSpec(0.32f, 0.39f, 0.9f, 0.65f, true),
    StarSpec(0.55f, 0.34f, 1.1f, 0.78f, true),
    StarSpec(0.20f, 0.44f, 1.2f, 0.80f, true),
    StarSpec(0.70f, 0.15f, 0.95f, 0.65f, true),
    StarSpec(0.49f, 0.46f, 0.85f, 0.60f, true),
    StarSpec(0.81f, 0.48f, 1.05f, 0.70f, true),
)

@Composable
private fun PrayerArchIllustration(
    skyPhase: SkyPhase,
    skyProgress: Float,
    hijriDay: Int,
    dark: Boolean,
    accent: Color,
    cardSurface: Color,
    modifier: Modifier = Modifier,
) {
    val p = skyProgress.coerceIn(0f, 1f)
    val targetTop = when (skyPhase) {
        SkyPhase.FAJR_TO_SUNRISE -> if (dark) Color(0xFF1E254D) else Color(0xFF2E3A70)
        SkyPhase.SUNRISE_TO_ASR -> if (dark) Color(0xFF2C506B) else Color(0xFF6AA4CE)
        SkyPhase.ASR_TO_MAGHRIB -> if (dark) Color(0xFF475769) else Color(0xFF7B9FB8)
        SkyPhase.MAGHRIB_TO_ISHA -> if (dark) Color(0xFF272042) else Color(0xFF3E3366)
        SkyPhase.ISHA_TO_LAST_THIRD -> if (dark) Color(0xFF0E1A36) else Color(0xFF17274D)
        SkyPhase.LAST_THIRD_TO_FAJR -> if (dark) Color(0xFF070E20) else Color(0xFF0C162E)
    }
    val targetMid = when (skyPhase) {
        SkyPhase.FAJR_TO_SUNRISE -> if (dark) Color(0xFF4F4670) else Color(0xFF816FA1)
        SkyPhase.SUNRISE_TO_ASR -> if (dark) Color(0xFF4B708A) else Color(0xFF9AC4E0)
        SkyPhase.ASR_TO_MAGHRIB -> if (dark) Color(0xFF9C7B4F) else Color(0xFFE7C284)
        SkyPhase.MAGHRIB_TO_ISHA -> if (dark) Color(0xFF5D3953) else Color(0xFF96597B)
        SkyPhase.ISHA_TO_LAST_THIRD -> if (dark) Color(0xFF18294C) else Color(0xFF233A68)
        SkyPhase.LAST_THIRD_TO_FAJR -> if (dark) Color(0xFF0D1833) else Color(0xFF142447)
    }
    val targetBottom = when (skyPhase) {
        SkyPhase.FAJR_TO_SUNRISE -> if (dark) Color(0xFFAA7D68) else Color(0xFFEAB79B)
        SkyPhase.SUNRISE_TO_ASR -> if (dark) Color(0xFF7090A3) else Color(0xFFD5E8F3)
        SkyPhase.ASR_TO_MAGHRIB -> if (dark) Color(0xFFB5784B) else Color(0xFFF2B87E)
        SkyPhase.MAGHRIB_TO_ISHA -> if (dark) Color(0xFF8E5850) else Color(0xFFDF927D)
        SkyPhase.ISHA_TO_LAST_THIRD -> if (dark) Color(0xFF223659) else Color(0xFF334E7F)
        SkyPhase.LAST_THIRD_TO_FAJR -> if (dark) Color(0xFF142240) else Color(0xFF1E3259)
    }

    val skyTop by animateColorAsState(targetTop, tween(600), label = "skyTop")
    val skyMid by animateColorAsState(targetMid, tween(600), label = "skyMid")
    val skyBottom by animateColorAsState(targetBottom, tween(600), label = "skyBottom")

    val isNight = skyPhase == SkyPhase.ISHA_TO_LAST_THIRD || skyPhase == SkyPhase.LAST_THIRD_TO_FAJR
    val borderColor = if (dark) Color(0xFFA28C63).copy(alpha = 0.55f) else Color(0xFFC2A26E).copy(alpha = 0.85f)
    val domeColor = when {
        isNight -> if (dark) Color(0xFF1F4D3B) else Color(0xFF1E4434)
        dark -> Color(0xFF346E55)
        else -> lerp(accent, Color(0xFF1A382B), 0.14f)
    }
    val minaretColor = when {
        isNight -> if (dark) Color(0xFF173A2C) else Color(0xFF2A5844)
        dark -> Color(0xFF275541)
        else -> lerp(accent, Color.White, 0.10f)
    }
    val doorwayColor = when {
        isNight -> if (dark) Color(0xFF2C261F) else Color(0xFFDCC9A9)
        dark -> cardSurface
        else -> lerp(cardSurface, Color(0xFFEADBC3), 0.45f)
    }
    val starColor = Color(0xFFFFF6DE)
    val moonColor = Color(0xFFF7E9C6)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val archPath = Path().apply {
            moveTo(w * 0.06f, h)
            lineTo(w * 0.06f, h * 0.39f)
            cubicTo(w * 0.06f, h * 0.20f, w * 0.36f, h * 0.14f, w * 0.50f, h * 0.04f)
            cubicTo(w * 0.64f, h * 0.14f, w * 0.94f, h * 0.20f, w * 0.94f, h * 0.39f)
            lineTo(w * 0.94f, h)
            close()
        }

        clipPath(archPath) {
            drawRect(
                brush = Brush.verticalGradient(listOf(skyTop, skyMid, skyBottom)),
                size = size,
            )

            // Stars: fading during Fajr, emerging during Maghrib, present at Isha, more/brighter in last third
            val (baseStarAlpha, includeExtra) = when (skyPhase) {
                SkyPhase.FAJR_TO_SUNRISE -> (0.85f * (1f - p * 0.85f)) to false
                SkyPhase.MAGHRIB_TO_ISHA -> (0.15f + 0.65f * p) to false
                SkyPhase.ISHA_TO_LAST_THIRD -> 0.72f to false
                SkyPhase.LAST_THIRD_TO_FAJR -> 0.95f to true
                SkyPhase.SUNRISE_TO_ASR, SkyPhase.ASR_TO_MAGHRIB -> 0f to false
            }
            if (baseStarAlpha > 0.02f) {
                ArchStars.forEach { star ->
                    if (!star.extra || includeExtra) {
                        drawCircle(
                            color = starColor.copy(alpha = (star.alpha * baseStarAlpha).coerceIn(0f, 1f)),
                            radius = star.r.dp.toPx() * 0.85f,
                            center = Offset(w * star.x, h * star.y),
                        )
                    }
                }
            }

            // Sun or Hijri-phase moon
            when (skyPhase) {
                SkyPhase.SUNRISE_TO_ASR -> {
                    // Sun climbs from low-left toward zenith (high around Dhuhr) and starts down toward right.
                    val angle = PI * (0.14 + 0.72 * p)
                    val cx = w * (0.50f - 0.26f * cos(angle).toFloat())
                    val cy = h * (0.52f - 0.29f * sin(angle).toFloat())
                    drawCircle(
                        color = Color(0xFFFFF1C7).copy(alpha = 0.28f),
                        radius = w * 0.17f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = Color(0xFFFFF4D2),
                        radius = w * 0.105f,
                        center = Offset(cx, cy),
                    )
                }
                SkyPhase.ASR_TO_MAGHRIB -> {
                    val cx = w * (0.64f + 0.09f * p)
                    val cy = h * (0.37f + 0.17f * p)
                    drawCircle(
                        color = Color(0xFFF6C284).copy(alpha = 0.30f),
                        radius = w * 0.19f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = Color(0xFFFAD39B),
                        radius = w * 0.115f,
                        center = Offset(cx, cy),
                    )
                }
                SkyPhase.ISHA_TO_LAST_THIRD, SkyPhase.LAST_THIRD_TO_FAJR -> {
                    val cx = if (skyPhase == SkyPhase.ISHA_TO_LAST_THIRD) {
                        w * (0.66f - 0.05f * p)
                    } else {
                        w * (0.61f - 0.07f * p)
                    }
                    val cy = if (skyPhase == SkyPhase.ISHA_TO_LAST_THIRD) {
                        h * (0.28f + 0.07f * p)
                    } else {
                        h * (0.35f + 0.10f * p)
                    }
                    drawHijriMoon(
                        center = Offset(cx, cy),
                        radius = w * 0.11f,
                        hijriDay = hijriDay,
                        litColor = moonColor,
                    )
                }
                SkyPhase.FAJR_TO_SUNRISE, SkyPhase.MAGHRIB_TO_ISHA -> Unit
            }

            // Twin minarets (fixed silhouette)
            val leftMinaret = Path().apply {
                moveTo(w * 0.14f, h)
                lineTo(w * 0.14f, h * 0.71f)
                lineTo(w * 0.20f, h * 0.635f)
                lineTo(w * 0.26f, h * 0.71f)
                lineTo(w * 0.26f, h)
                close()
            }
            val rightMinaret = Path().apply {
                moveTo(w * 0.74f, h)
                lineTo(w * 0.74f, h * 0.71f)
                lineTo(w * 0.80f, h * 0.635f)
                lineTo(w * 0.86f, h * 0.71f)
                lineTo(w * 0.86f, h)
                close()
            }
            drawPath(leftMinaret, minaretColor)
            drawPath(rightMinaret, minaretColor)

            // Central dome silhouette
            val dome = Path().apply {
                moveTo(w * 0.27f, h)
                lineTo(w * 0.27f, h * 0.78f)
                cubicTo(w * 0.27f, h * 0.635f, w * 0.41f, h * 0.60f, w * 0.50f, h * 0.49f)
                cubicTo(w * 0.59f, h * 0.60f, w * 0.73f, h * 0.635f, w * 0.73f, h * 0.78f)
                lineTo(w * 0.73f, h)
                close()
            }
            drawPath(dome, domeColor)

            // Doorway arch
            val door = Path().apply {
                moveTo(w * 0.42f, h)
                lineTo(w * 0.42f, h * 0.895f)
                quadraticTo(w * 0.42f, h * 0.835f, w * 0.50f, h * 0.805f)
                quadraticTo(w * 0.58f, h * 0.835f, w * 0.58f, h * 0.895f)
                lineTo(w * 0.58f, h)
                close()
            }
            drawPath(door, doorwayColor)
        }

        drawPath(archPath, color = borderColor, style = Stroke(width = 1.6.dp.toPx()))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHijriMoon(
    center: Offset,
    radius: Float,
    hijriDay: Int,
    litColor: Color,
) {
    val age = (hijriDay.toDouble() - 0.5).coerceIn(0.5, 29.5)
    val p = age / 29.530588
    val cosTheta = cos(2.0 * PI * p).toFloat()
    val waxing = p <= 0.5

    // Subtle earthshine disk
    drawCircle(color = litColor.copy(alpha = 0.14f), radius = radius, center = center)

    if (cosTheta < -0.96f) {
        drawCircle(color = litColor, radius = radius, center = center)
        return
    }
    if (cosTheta > 0.96f) return

    val rx = abs(cosTheta) * radius
    val outerRect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    val innerRect = Rect(center.x - rx, center.y - radius, center.x + rx, center.y + radius)
    val outerSweep = if (waxing) 180f else -180f
    val innerSweep = when {
        waxing && cosTheta >= 0f -> -180f
        waxing && cosTheta < 0f -> 180f
        !waxing && cosTheta >= 0f -> 180f
        else -> -180f
    }

    val litPath = Path().apply {
        arcTo(rect = outerRect, startAngleDegrees = -90f, sweepAngleDegrees = outerSweep, forceMoveTo = true)
        arcTo(rect = innerRect, startAngleDegrees = 90f, sweepAngleDegrees = innerSweep, forceMoveTo = false)
        close()
    }
    drawPath(litPath, color = litColor)
}

@Composable
private fun ChevronDownIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(14.dp)) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.36f)
            lineTo(size.width * 0.5f, size.height * 0.68f)
            lineTo(size.width * 0.8f, size.height * 0.36f)
        }
        drawPath(path, color = color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun CompassBadgeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val stroke = 1.75.dp.toPx()
        val r = size.minDimension * 0.42f
        drawCircle(color = color, radius = r, style = Stroke(stroke))
        val needle = Path().apply {
            moveTo(size.width * 0.67f, size.height * 0.33f)
            lineTo(size.width * 0.56f, size.height * 0.56f)
            lineTo(size.width * 0.33f, size.height * 0.67f)
            lineTo(size.width * 0.44f, size.height * 0.44f)
            close()
        }
        drawPath(needle, color = color, style = Stroke(stroke * 0.9f, join = StrokeJoin.Round))
    }
}

@Composable
private fun PrayerTimeIcon(name: PrayerName, color: Color, iconSize: Dp = 20.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (name) {
            PrayerName.FAJR, PrayerName.ISHA -> {
                val outer = Path().apply {
                    addOval(Rect(w * 0.12f, h * 0.12f, w * 0.88f, h * 0.88f))
                }
                val cut = Path().apply {
                    addOval(Rect(w * 0.34f, -h * 0.06f, w * 1.12f, h * 0.72f))
                }
                val crescent = Path().apply {
                    op(outer, cut, androidx.compose.ui.graphics.PathOperation.Difference)
                }
                drawPath(crescent, color = color, style = stroke)
            }
            PrayerName.SUNRISE, PrayerName.DHUHR, PrayerName.ASR -> {
                val c = Offset(w / 2f, h / 2f)
                val coreR = w * (if (name == PrayerName.ASR) 0.18f else 0.17f)
                drawCircle(color = color, radius = coreR, center = c, style = stroke)
                val rays = if (name == PrayerName.ASR) 6 else 8
                val inner = w * 0.29f
                val outer = w * 0.42f
                for (i in 0 until rays) {
                    val angle = (2.0 * PI * i / rays)
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = color,
                        start = Offset(c.x + dx * inner, c.y + dy * inner),
                        end = Offset(c.x + dx * outer, c.y + dy * outer),
                        strokeWidth = stroke.width,
                        cap = StrokeCap.Round,
                    )
                }
            }
            PrayerName.MAGHRIB -> {
                val horizonY = h * 0.74f
                drawLine(color, Offset(w * 0.12f, horizonY), Offset(w * 0.88f, horizonY), stroke.width, StrokeCap.Round)
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f, horizonY - h * 0.22f),
                    size = Size(w * 0.44f, h * 0.44f),
                    style = stroke,
                )
                drawLine(color, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.34f), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.18f, h * 0.46f), Offset(w * 0.27f, h * 0.52f), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.82f, h * 0.46f), Offset(w * 0.73f, h * 0.52f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun BellSlashIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bell = Path().apply {
            moveTo(w * 0.24f, h * 0.72f)
            lineTo(w * 0.76f, h * 0.72f)
            lineTo(w * 0.68f, h * 0.60f)
            lineTo(w * 0.68f, h * 0.42f)
            quadraticTo(w * 0.68f, h * 0.18f, w * 0.50f, h * 0.18f)
            quadraticTo(w * 0.32f, h * 0.18f, w * 0.32f, h * 0.42f)
            lineTo(w * 0.32f, h * 0.60f)
            close()
        }
        drawPath(bell, color = color, style = stroke)
        drawLine(
            color = color,
            start = Offset(w * 0.43f, h * 0.84f),
            end = Offset(w * 0.57f, h * 0.84f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.18f, h * 0.18f),
            end = Offset(w * 0.82f, h * 0.84f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerAlertSheet(
    prayer: PrayerName,
    prayerTimeText: String,
    config: PrayerAlertConfig,
    notificationsAllowed: Boolean,
    notificationsDenied: Boolean,
    exactAlarmsAllowed: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSelectMode: (PrayerAlertMode) -> Unit,
    onSelectRingtone: (id: String, name: String) -> Unit,
    onToggleIntrusiveAlarm: (Boolean) -> Unit,
    onSelectRemindBefore: (Int) -> Unit,
    onSelectBeforeSunrise: (Int) -> Unit,
    onApplyToAll: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var appliedBanner by remember { mutableStateOf(false) }
    var soundMenuExpanded by remember { mutableStateOf(false) }
    val soundLabel = when (config.mode) {
        PrayerAlertMode.RINGTONE -> config.ringtoneName
        PrayerAlertMode.ADHAN -> "Adhan"
        PrayerAlertMode.TONE -> "Short tone"
        PrayerAlertMode.SILENT -> "Silent"
        PrayerAlertMode.OFF -> "Off"
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) {
            val title = RingtoneManager.getRingtone(context, uri)?.getTitle(context)
                ?.takeIf { it.isNotBlank() } ?: "System ringtone"
            onSelectRingtone(uri.toString(), title)
        }
    }

    LaunchedEffect(appliedBanner) {
        if (appliedBanner) {
            delay(2_000)
            appliedBanner = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${prayer.title()}, $prayerTimeText",
                color = scheme.onSurface,
                fontSize = 20.sp,
                fontFamily = FontFamily.Serif,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = "Done",
                color = scheme.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }

        if (!notificationsAllowed && (notificationsDenied || config.isEnabledFor(prayer))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Notifications are turned off. Enable them in Settings.",
                    color = scheme.onSurface,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.primary),
                ) {
                    Text("Settings", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Single grouped settings card with one Sound row menu
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clickable { soundMenuExpanded = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Sound",
                    color = scheme.onSurface,
                    fontSize = 16.sp,
                )
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = soundLabel,
                            color = scheme.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ChevronDownIcon(color = scheme.primary, modifier = Modifier.size(12.dp))
                    }
                    DropdownMenu(
                        expanded = soundMenuExpanded,
                        onDismissRequest = { soundMenuExpanded = false },
                        containerColor = scheme.surfaceContainer,
                    ) {
                        Text(
                            text = "Ringtones",
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        DropdownMenuItem(
                            text = {
                                val title = if (config.mode == PrayerAlertMode.RINGTONE) {
                                    "${config.ringtoneName} (change…)"
                                } else {
                                    "Choose ringtone…"
                                }
                                Text(
                                    text = title,
                                    color = if (config.mode == PrayerAlertMode.RINGTONE) scheme.primary else scheme.onSurface,
                                    fontWeight = if (config.mode == PrayerAlertMode.RINGTONE) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                soundMenuExpanded = false
                                val currentUri = if (config.ringtoneId.startsWith("content://")) {
                                    runCatching { Uri.parse(config.ringtoneId) }.getOrNull()
                                } else {
                                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                                }
                                val picker = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_TYPE,
                                        RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_ALARM,
                                    )
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose ringtone")
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    if (currentUri != null) {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                                    }
                                }
                                onSelectMode(PrayerAlertMode.RINGTONE)
                                ringtonePickerLauncher.launch(picker)
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            thickness = 0.5.dp,
                            color = scheme.outlineVariant,
                        )
                        Text(
                            text = "Other",
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                        listOf(
                            PrayerAlertMode.ADHAN to "Adhan",
                            PrayerAlertMode.TONE to "Short tone",
                            PrayerAlertMode.SILENT to "Silent",
                            PrayerAlertMode.OFF to "Off",
                        ).forEach { (mode, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        color = if (config.mode == mode) scheme.primary else scheme.onSurface,
                                        fontWeight = if (config.mode == mode) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    soundMenuExpanded = false
                                    onSelectMode(mode)
                                },
                            )
                        }
                    }
                }
            }

            if (config.mode == PrayerAlertMode.RINGTONE) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = scheme.outlineVariant,
                )

                // Intrusive alarm toggle row (only shown when Ringtone is selected)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Intrusive alarm",
                            color = scheme.onSurface,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = "Full screen, rings even on silent",
                            color = scheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Switch(
                        checked = config.intrusiveAlarm,
                        onCheckedChange = onToggleIntrusiveAlarm,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = scheme.primary,
                            checkedThumbColor = scheme.onPrimary,
                        ),
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = scheme.outlineVariant,
            )

            ReminderDropdownRow(
                label = "Remind before ${prayer.title()}",
                selectedMinutes = config.remindBeforeMinutes,
                onSelect = onSelectRemindBefore,
            )

            if (prayer == PrayerName.FAJR) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = scheme.outlineVariant,
                )
                ReminderDropdownRow(
                    label = "Remind before sunrise",
                    selectedMinutes = config.remindBeforeSunriseMinutes,
                    onSelect = onSelectBeforeSunrise,
                )
            }
        }

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            config.isAlarmActive &&
            !exactAlarmsAllowed
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.background)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Allow exact alarms so alarms fire on the minute.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Allow",
                    color = scheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenExactAlarmSettings)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(
                onClick = {
                    onApplyToAll()
                    appliedBanner = true
                },
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.primary),
            ) {
                Text(
                    text = if (appliedBanner) "Applied to all prayers" else "Use for all prayers",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ReminderDropdownRow(
    label: String,
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val valueText = if (selectedMinutes == 0) "Off" else "$selectedMinutes min"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { expanded = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = scheme.onSurface,
            fontSize = 16.sp,
        )
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = valueText,
                    color = scheme.primary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                ChevronDownIcon(color = scheme.primary, modifier = Modifier.size(12.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = scheme.surfaceContainer,
            ) {
                ALLOWED_REMINDER_MINUTES.forEach { minutes ->
                    val optionLabel = if (minutes == 0) "Off" else "$minutes min"
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel,
                                color = if (minutes == selectedMinutes) scheme.primary else scheme.onSurface,
                                fontWeight = if (minutes == selectedMinutes) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(minutes)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 20.sp,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun MethodSheet(state: PrayerUiState, viewModel: PrayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SheetTitle("Calculation method")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background),
        ) {
            PrayerMethod.entries.forEachIndexed { idx, method ->
                val selected = method == state.settings.method
                SheetOptionRow(
                    label = method.title(),
                    selected = selected,
                    onClick = { viewModel.setMethod(method) },
                )
                if (idx < PrayerMethod.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = scheme.outlineVariant,
                    )
                }
            }
        }

        if (state.settings.method == PrayerMethod.JAAFRI) {
            Text(
                text = "Ja'fari (Ithna Ashari): 16° Fajr · 4° Maghrib · 14° Isha (Leva Institute, Qom). Asr typically uses Standard.",
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Spacer(Modifier.height(4.dp))
        SheetTitle("Asr (madhab)")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background),
        ) {
            AsrMadhab.entries.forEachIndexed { idx, madhab ->
                SheetOptionRow(
                    label = madhab.title(),
                    subtitle = madhab.subtitle(),
                    selected = madhab == state.settings.madhab,
                    onClick = { viewModel.setMadhab(madhab) },
                )
                if (idx < AsrMadhab.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = scheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetOptionRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = if (selected) scheme.primary else scheme.onSurface,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (selected) {
            Text("✓", color = scheme.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun shortestAngleDelta(from: Float, to: Float): Float =
    ((to - from + 540f) % 360f) - 180f

@Composable
private fun QiblaSheet(state: PrayerUiState) {
    val bearing = state.snapshot.qiblaBearing.toFloat()
    val heading = rememberHeading(state.settings.latitude, state.settings.longitude)
    val relative = heading?.let { (bearing - it + 540f) % 360f - 180f }
    val aligned = relative != null && abs(relative) <= 3f
    val scheme = MaterialTheme.colorScheme
    val needleColor = if (aligned) scheme.primary else scheme.onSurface
    val ring = scheme.onSurfaceVariant.copy(alpha = 0.28f)

    var smoothedRing by remember { mutableFloatStateOf(0f) }
    var smoothedNeedle by remember { mutableFloatStateOf(bearing) }
    LaunchedEffect(heading, bearing) {
        val targetRing = if (heading != null) -heading else 0f
        smoothedRing += shortestAngleDelta(smoothedRing, targetRing)
        val targetNeedle = relative ?: bearing
        smoothedNeedle += shortestAngleDelta(smoothedNeedle, targetNeedle)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetTitle("Qibla")
        Box(
            modifier = Modifier.size(244.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Fixed 12 o'clock alignment pointer outside the rotating ring
            Canvas(Modifier.size(244.dp)) {
                val tipY = 12.dp.toPx()
                val marker = Path().apply {
                    moveTo(center.x, tipY)
                    lineTo(center.x - 5.dp.toPx(), tipY - 8.dp.toPx())
                    lineTo(center.x + 5.dp.toPx(), tipY - 8.dp.toPx())
                    close()
                }
                drawPath(marker, color = if (aligned) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.5f))
            }

            // Rotating dial (inset by 12dp so stroke never clips at any angle)
            Canvas(
                Modifier
                    .size(244.dp)
                    .graphicsLayer { rotationZ = smoothedRing },
            ) {
                val r = size.minDimension / 2f - 18.dp.toPx()
                drawCircle(
                    color = ring,
                    radius = r,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                for (i in 0 until 12) {
                    val angle = (2.0 * PI * i / 12) - PI / 2.0
                    val inner = if (i % 3 == 0) r - 12.dp.toPx() else r - 6.dp.toPx()
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = if (i == 0) scheme.primary else ring,
                        start = Offset(center.x + dx * inner, center.y + dy * inner),
                        end = Offset(center.x + dx * r, center.y + dy * r),
                        strokeWidth = if (i % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Single tapered compass needle (inset well inside the dial)
            Canvas(
                Modifier
                    .size(244.dp)
                    .graphicsLayer { rotationZ = smoothedNeedle },
            ) {
                val r = size.minDimension / 2f - 18.dp.toPx()
                val tipY = center.y - r + 18.dp.toPx()
                val tailY = center.y + r * 0.36f
                val halfW = 6.5.dp.toPx()

                val northHalf = Path().apply {
                    moveTo(center.x, tipY)
                    lineTo(center.x - halfW, center.y)
                    lineTo(center.x + halfW, center.y)
                    close()
                }
                val southHalf = Path().apply {
                    moveTo(center.x, tailY)
                    lineTo(center.x - halfW * 0.78f, center.y)
                    lineTo(center.x + halfW * 0.78f, center.y)
                    close()
                }
                drawPath(southHalf, color = needleColor.copy(alpha = 0.25f), style = Fill)
                drawPath(northHalf, color = needleColor, style = Fill)
                drawCircle(color = scheme.background, radius = 4.5.dp.toPx(), center = center)
                drawCircle(color = needleColor, radius = 4.5.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
            }
        }
        Text(
            text = "${state.snapshot.qiblaBearing.roundToInt()}°",
            color = if (aligned) scheme.primary else scheme.onSurface,
            fontSize = 36.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            text = when {
                heading == null -> "No compass sensor — needle shows bearing from north"
                aligned -> "Aligned with the Qibla"
                else -> "Turn until the needle points up"
            },
            color = if (aligned) scheme.primary else scheme.onSurfaceVariant,
            fontSize = 14.sp,
            modifier = if (aligned) {
                Modifier
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            } else {
                Modifier
            },
        )
    }
}
