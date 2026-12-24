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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wird.shared.audio.AudioPlaybackState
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
private fun SkipPrevIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(14.dp)) {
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
    Canvas(modifier.size(14.dp)) {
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
    Canvas(modifier.size(12.dp)) {
        val stroke = 1.8.dp.toPx()
        val pad = size.width * 0.14f
        drawLine(color, Offset(pad, pad), Offset(size.width - pad, size.height - pad), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width - pad, pad), Offset(pad, size.height - pad), stroke, StrokeCap.Round)
    }
}

@Composable
fun AudioMiniPlayerBar(
    state: AudioPlaybackState,
    onOpenCurrentSurah: () -> Unit,
    onOpenReciterSheet: () -> Unit,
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
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Track & reciter info
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenCurrentSurah),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${state.currentSurahName ?: "Surah"} · ${state.currentAyahNumber ?: 1}/${state.totalAyahs}",
                    color = scheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.isSurahFullyCached) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    )
                }
            }
            val subtitle = when {
                state.errorMessage != null -> state.errorMessage ?: ""
                state.isSurahFullyCached -> "${state.reciter.displayName} · Offline"
                state.cachedAyahCount > 0 -> "${state.reciter.displayName} · Cached ${state.cachedAyahCount}/${state.totalAyahs}"
                else -> state.reciter.displayName
            }
            Text(
                text = subtitle,
                color = if (state.errorMessage != null) scheme.error else scheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenReciterSheet),
            )
        }

        Spacer(Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onPrevious),
            contentAlignment = Alignment.Center,
        ) {
            SkipPrevIcon(scheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .size(38.dp)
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
                state.isPlaying -> PauseIcon(scheme.onPrimary, iconSize = 14.dp)
                else -> PlayIcon(scheme.onPrimary, iconSize = 14.dp)
            }
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            SkipNextIcon(scheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .size(28.dp)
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
    onClearCache: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Reciter", color = scheme.onSurface, fontSize = 20.sp, fontFamily = FontFamily.Serif)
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
                        .padding(horizontal = 16.dp, vertical = 13.dp),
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

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.background)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Offline audio cache", color = scheme.onSurface, fontSize = 15.sp)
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
