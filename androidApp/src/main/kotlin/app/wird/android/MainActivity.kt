package app.wird.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import app.wird.shared.AppInfo

private val LightColors = lightColorScheme(
    background = Color(0xFFFAF6EE),
    surface = Color(0xFFF2ECE1),
    onBackground = Color(0xFF1C1B18),
    onSurface = Color(0xFF1C1B18),
    onSurfaceVariant = Color(0xFF6E6A61),
    primary = Color(0xFF2D6A4F),
)

private val DarkColors = darkColorScheme(
    background = Color(0xFF121211),
    surface = Color(0xFF1C1B19),
    onBackground = Color(0xFFECE8DF),
    onSurface = Color(0xFFECE8DF),
    onSurfaceVariant = Color(0xFF9A958C),
    primary = Color(0xFF52B788),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { WirdPlaceholder() }
    }
}

@Composable
private fun WirdPlaceholder() {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = AppInfo.name,
                    fontSize = 40.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
