package app.wird.android

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    background = Color(0xFFFAF6EE),
    surface = Color(0xFFFAF6EE),
    surfaceContainerLow = Color(0xFFF2ECE1),
    surfaceContainer = Color(0xFFF2ECE1),
    surfaceContainerHigh = Color(0xFFF2ECE1),
    onBackground = Color(0xFF1C1B18),
    onSurface = Color(0xFF1C1B18),
    onSurfaceVariant = Color(0xFF6E6A61),
    primary = Color(0xFF2D6A4F),
    onPrimary = Color(0xFFFAF6EE),
    primaryContainer = Color(0x262D6A4F),
    onPrimaryContainer = Color(0xFF2D6A4F),
    outlineVariant = Color(0x1F1C1B18),
)

private val DarkColors = darkColorScheme(
    background = Color(0xFF121211),
    surface = Color(0xFF121211),
    surfaceContainerLow = Color(0xFF1C1B19),
    surfaceContainer = Color(0xFF1C1B19),
    surfaceContainerHigh = Color(0xFF1C1B19),
    onBackground = Color(0xFFECE8DF),
    onSurface = Color(0xFFECE8DF),
    onSurfaceVariant = Color(0xFF9A958C),
    primary = Color(0xFF52B788),
    onPrimary = Color(0xFF121211),
    primaryContainer = Color(0x2652B788),
    onPrimaryContainer = Color(0xFF52B788),
    outlineVariant = Color(0x1FECE8DF),
)

@Composable
fun WirdTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
