package focusstack.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val scheme = darkColorScheme(
    primary = Color(0xFF4DD0C4),
    onPrimary = Color(0xFF00201D),
    secondary = Color(0xFF7AA7FF),
    tertiary = Color(0xFFFFB454),
    background = Color(0xFF0F1419),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF171E26),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF222B36),
    onSurfaceVariant = Color(0xFF9FB0C0),
    outline = Color(0xFF3A4856),
    error = Color(0xFFFF6B6B),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
