package app.wird.android

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.wird.shared.prayer.AsrMadhab
import app.wird.shared.prayer.PrayerMethod
import app.wird.shared.prayer.PrayerName
import app.wird.shared.prayer.PrayerUiState
import app.wird.shared.prayer.PrayerViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.roundToInt

private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

private fun formatTime(epochMillis: Long): String =
    TimeFormat.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

private fun formatCountdown(millis: Long): String {
    val total = (millis.coerceAtLeast(0) / 1000)
    return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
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
    PrayerMethod.JAAFRI -> "Jaafri (Twelver)"
}

private fun AsrMadhab.title(): String = when (this) {
    AsrMadhab.HANAFI -> "Hanafi"
    AsrMadhab.SHAFI -> "Shafi'i"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerScreen(viewModel: PrayerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var showQibla by remember { mutableStateOf(false) }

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
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (granted) {
            refreshLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Header(state, locating, ::requestLocation, { showMethod = true }, { showQibla = true }) }
        item { HeroCard(state) }
        item { ScheduleCard(state) }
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
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) { QiblaSheet(state) }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 13.sp,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun Header(
    state: PrayerUiState,
    locating: Boolean,
    onRefresh: () -> Unit,
    onMethod: () -> Unit,
    onQibla: () -> Unit,
) {
    val settings = state.settings
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.clickable(onClick = onRefresh),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (locating) "Locating…" else settings.cityName,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 28.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
            )
            if (settings.isDefaultLocation && !locating) {
                Text(
                    text = "Set location",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("${settings.method.title()} · ${settings.madhab.title()}", onMethod)
            Pill("Qibla ${state.snapshot.qiblaBearing.roundToInt()}°", onQibla)
        }
    }
}

@Composable
private fun HeroCard(state: PrayerUiState) {
    val snap = state.snapshot
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (snap.isNextPrayerTomorrow) "NEXT · TOMORROW" else "NEXT PRAYER",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
        )
        Text(
            text = snap.nextPrayer.title(),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 40.sp,
            fontFamily = FontFamily.Serif,
        )
        Text(
            text = formatTime(snap.nextPrayerEpochMillis),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp,
        )
        Text(
            text = formatCountdown(snap.remainingMillis),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 44.sp,
            fontWeight = FontWeight.Light,
            fontFamily = FontFamily.Monospace,
        )
        snap.currentPrayer?.let {
            Text(
                text = "${it.title()} time is active",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ScheduleCard(state: PrayerUiState) {
    val snap = state.snapshot
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 8.dp),
    ) {
        PrayerName.entries.forEach { name ->
            ScheduleRow(
                title = name.title(),
                millis = snap.schedule.timeOf(name),
                muted = name == PrayerName.SUNRISE,
                highlighted = name == snap.nextPrayer && !snap.isNextPrayerTomorrow,
                active = name == snap.currentPrayer,
            )
        }
        ScheduleRow(
            title = "Last third of night",
            millis = snap.schedule.lastThirdOfNightEpochMillis,
            muted = true,
            highlighted = false,
            active = false,
        )
    }
}

@Composable
private fun ScheduleRow(title: String, millis: Long, muted: Boolean, highlighted: Boolean, active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val textColor = when {
        highlighted || active -> scheme.primary
        muted -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) scheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = textColor, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (active) {
            Box(Modifier.padding(end = 10.dp).size(6.dp).clip(CircleShape).background(scheme.primary))
        }
        Text(formatTime(millis), color = textColor, fontSize = 17.sp)
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 20.sp,
        fontFamily = FontFamily.Serif,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        if (selected) Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
    }
}

@Composable
private fun MethodSheet(state: PrayerUiState, viewModel: PrayerViewModel) {
    Column(Modifier.padding(bottom = 32.dp)) {
        SheetTitle("Calculation method")
        PrayerMethod.entries.forEach {
            OptionRow(it.title(), it == state.settings.method) { viewModel.setMethod(it) }
        }
        Spacer(Modifier.height(12.dp))
        SheetTitle("Asr (madhab)")
        AsrMadhab.entries.forEach {
            OptionRow(it.title(), it == state.settings.madhab) { viewModel.setMadhab(it) }
        }
        if (state.settings.method == PrayerMethod.JAAFRI) {
            Text(
                text = "Jaafri (Twelver): 16° Fajr · 4° Maghrib · 14° Isha (Leva Institute, Qom). Asr typically uses Shafi'i.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun QiblaSheet(state: PrayerUiState) {
    val bearing = state.snapshot.qiblaBearing.toFloat()
    val heading = rememberHeading(state.settings.latitude, state.settings.longitude)
    val relative = heading?.let { (bearing - it + 540f) % 360f - 180f }
    val aligned = relative != null && abs(relative) <= 3f
    val scheme = MaterialTheme.colorScheme
    val needleColor = if (aligned) scheme.primary else scheme.onSurface
    val ring = scheme.onSurfaceVariant.copy(alpha = 0.35f)

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetTitle("Qibla")
        Canvas(
            Modifier
                .size(220.dp)
                .graphicsLayer { rotationZ = relative ?: bearing },
        ) {
            val c = center
            val r = size.minDimension / 2
            drawCircle(ring, radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            drawLine(needleColor, c, Offset(c.x, c.y - r * 0.85f), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(needleColor, radius = 8.dp.toPx(), center = Offset(c.x, c.y - r * 0.85f))
            drawCircle(ring, radius = 5.dp.toPx(), center = c)
        }
        Text(
            text = "${state.snapshot.qiblaBearing.roundToInt()}°",
            color = if (aligned) scheme.primary else scheme.onSurface,
            fontSize = 36.sp,
            fontWeight = FontWeight.Light,
        )
        Text(
            text = when {
                heading == null -> "No compass sensor — needle shows bearing from north"
                aligned -> "Aligned with the Qibla"
                else -> "Turn until the needle points up"
            },
            color = if (aligned) scheme.primary else scheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
    }
}
