package app.wird.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wird.shared.audio.AudioPlaybackState
import app.wird.shared.audio.LoopMode
import app.wird.shared.audio.PlaybackSpeed
import app.wird.shared.audio.Reciter
import java.util.Locale

internal fun formatCacheBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

@Composable
internal fun PlayIcon(color: Color, modifier: Modifier = Modifier, iconSize: Dp = 14.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.2f, h * 0.12f)
            lineTo(w * 0.88f, h * 0.5f)
            lineTo(w * 0.2f, h * 0.88f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
internal fun PauseIcon(color: Color, modifier: Modifier = Modifier, iconSize: Dp = 14.dp) {
    Canvas(modifier.size(iconSize)) {
        val barW = size.width * 0.24f
        val barH = size.height * 0.72f
        val top = (size.height - barH) / 2f
        val radius = CornerRadius(barW * 0.35f, barW * 0.35f)
        drawRoundRect(color, Offset(size.width * 0.18f, top), Size(barW, barH), radius)
        drawRoundRect(color, Offset(size.width * 0.58f, top), Size(barW, barH), radius)
    }
}

@Composable
internal fun BookmarkIcon(filled: Boolean, color: Color, modifier: Modifier = Modifier, iconSize: Dp = 16.dp) {
    Canvas(modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.12f)
            lineTo(w * 0.78f, h * 0.12f)
            lineTo(w * 0.78f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.67f)
            lineTo(w * 0.22f, h * 0.88f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = if (filled) Fill else Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun LoopIcon(color: Color, single: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val topPath = Path().apply {
                moveTo(w * 0.16f, h * 0.44f)
                lineTo(w * 0.16f, h * 0.34f)
                quadraticTo(w * 0.16f, h * 0.24f, w * 0.28f, h * 0.24f)
                lineTo(w * 0.80f, h * 0.24f)
            }
            val topArrow = Path().apply {
                moveTo(w * 0.68f, h * 0.12f)
                lineTo(w * 0.82f, h * 0.24f)
                lineTo(w * 0.68f, h * 0.36f)
            }
            val bottomPath = Path().apply {
                moveTo(w * 0.84f, h * 0.56f)
                lineTo(w * 0.84f, h * 0.66f)
                quadraticTo(w * 0.84f, h * 0.76f, w * 0.72f, h * 0.76f)
                lineTo(w * 0.20f, h * 0.76f)
            }
            val bottomArrow = Path().apply {
                moveTo(w * 0.32f, h * 0.64f)
                lineTo(w * 0.18f, h * 0.76f)
                lineTo(w * 0.32f, h * 0.88f)
            }
            drawPath(topPath, color, style = stroke)
            drawPath(topArrow, color, style = stroke)
            drawPath(bottomPath, color, style = stroke)
            drawPath(bottomArrow, color, style = stroke)
        }
        if (single) {
            Text(
                text = "1",
                color = color,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SkipPrevIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(color, Offset(w * 0.14f, h * 0.16f), Size(w * 0.14f, h * 0.68f), CornerRadius(2f, 2f))
        val path = Path().apply {
            moveTo(w * 0.86f, h * 0.16f)
            lineTo(w * 0.32f, h * 0.5f)
            lineTo(w * 0.86f, h * 0.84f)
            close()
        }
        drawPath(path, color = color)
    }
}

@Composable
private fun SkipNextIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.16f)
            lineTo(w * 0.68f, h * 0.5f)
            lineTo(w * 0.14f, h * 0.84f)
            close()
        }
        drawPath(path, color = color)
        drawRoundRect(color, Offset(w * 0.72f, h * 0.16f), Size(w * 0.14f, h * 0.68f), CornerRadius(2f, 2f))
    }
}

@Composable
private fun CloseIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(11.dp)) {
        val stroke = 1.8.dp.toPx()
        val pad = size.width * 0.14f
        drawLine(color, Offset(pad, pad), Offset(size.width - pad, size.height - pad), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width - pad, pad), Offset(pad, size.height - pad), stroke, StrokeCap.Round)
    }
}

@Composable
fun AudioMiniPlayerBar(
    state: AudioPlaybackState,
    onOpenAudioSettings: () -> Unit,
    onCycleLoop: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainer)
            .border(0.75.dp, scheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenAudioSettings)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Track & reciter info (tapping opens audio settings sheet)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${state.currentSurahName ?: "Surah"} · ${state.currentAyahNumber ?: 1}/${state.totalAyahs}",
                color = scheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = state.errorMessage ?: state.reciter.displayName
            Text(
                text = subtitle,
                color = if (state.errorMessage != null) scheme.error else scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onCycleLoop),
            contentAlignment = Alignment.Center,
        ) {
            LoopIcon(
                color = if (state.loopMode == LoopMode.OFF) scheme.onSurfaceVariant.copy(alpha = 0.7f) else scheme.primary,
                single = state.loopMode == LoopMode.AYAH,
            )
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onPrevious),
            contentAlignment = Alignment.Center,
        ) {
            SkipPrevIcon(scheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(scheme.primary)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.isBuffering -> CircularProgressIndicator(
                    color = scheme.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                state.isPlaying -> PauseIcon(scheme.onPrimary, iconSize = 13.dp)
                else -> PlayIcon(scheme.onPrimary, iconSize = 13.dp)
            }
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            SkipNextIcon(scheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            CloseIcon(scheme.onSurfaceVariant.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun AudioSettingsSheet(
    state: AudioPlaybackState,
    onSelectReciter: (Reciter) -> Unit,
    onSelectSpeed: (PlaybackSpeed) -> Unit,
    onSelectLoop: (LoopMode) -> Unit,
    onClearCache: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Audio", color = scheme.onSurface, fontSize = 20.sp, fontFamily = FontFamily.Serif)

        // Playback speed
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Speed", color = scheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = 0.8.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(scheme.background)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlaybackSpeed.entries.forEach { speed ->
                    val selected = speed == state.playbackSpeed
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .clickable { onSelectSpeed(speed) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = speed.label,
                            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // Loop mode
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Loop", color = scheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = 0.8.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(scheme.background)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LoopMode.entries.forEach { mode ->
                    val selected = mode == state.loopMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .clickable { onSelectLoop(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        // Reciter selector
        Text("Reciter", color = scheme.onSurfaceVariant, fontSize = 12.sp, letterSpacing = 0.8.sp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background),
        ) {
            Reciter.entries.forEachIndexed { idx, reciter ->
                val selected = reciter == state.reciter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectReciter(reciter) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = reciter.displayName,
                            color = if (selected) scheme.primary else scheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        )
                        Text(
                            text = reciter.subtitle,
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                    if (selected) {
                        Text("✓", color = scheme.primary, fontSize = 16.sp)
                    }
                }
                if (idx < Reciter.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = scheme.outlineVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Audio storage", color = scheme.onSurface, fontSize = 15.sp)
                Text(
                    text = "${formatCacheBytes(state.cacheSizeBytes)} stored on device",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            if (state.cacheSizeBytes > 0L) {
                Text(
                    text = "Clear",
                    color = scheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.primaryContainer)
                        .clickable(onClick = onClearCache)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
