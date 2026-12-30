package registropro.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Lavagna e gesso: verde scuro, bianco sporco, giallo per ciò che conta.
private val Light = lightColorScheme(
    primary = Color(0xFF0F4D40), onPrimary = Color(0xFFF7F5EA), primaryContainer = Color(0xFFCBE7DC), onPrimaryContainer = Color(0xFF06291F),
    secondary = Color(0xFF4A635A), onSecondary = Color.White, secondaryContainer = Color(0xFFD9E8E0), onSecondaryContainer = Color(0xFF142720),
    tertiary = Color(0xFF735A00), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFE08A), onTertiaryContainer = Color(0xFF2B2100),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFFDAD5), onErrorContainer = Color(0xFF410400),
    background = Color(0xFFF5F7F3), onBackground = Color(0xFF171D1A), surface = Color(0xFFF5F7F3), onSurface = Color(0xFF171D1A),
    surfaceVariant = Color(0xFFDDE5DF), onSurfaceVariant = Color(0xFF45504A), outline = Color(0xFF717D76), outlineVariant = Color(0xFFC3CCC6),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFEBEFEA), surfaceContainerHigh = Color(0xFFE5EAE5), surfaceContainerHighest = Color(0xFFDFE5DF),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF93D3BF), onPrimary = Color(0xFF00382C), primaryContainer = Color(0xFF14493C), onPrimaryContainer = Color(0xFFCBE7DC),
    secondary = Color(0xFFB2CCC0), onSecondary = Color(0xFF1E352C), secondaryContainer = Color(0xFF2B4239), onSecondaryContainer = Color(0xFFD9E8E0),
    tertiary = Color(0xFFF2C94C), onTertiary = Color(0xFF3C2F00), tertiaryContainer = Color(0xFF574500), onTertiaryContainer = Color(0xFFFFE08A),
    error = Color(0xFFFFB4AA), onError = Color(0xFF690003), errorContainer = Color(0xFF7A1D16), onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF0E1512), onBackground = Color(0xFFDEE4DF), surface = Color(0xFF0E1512), onSurface = Color(0xFFDEE4DF),
    surfaceVariant = Color(0xFF404944), onSurfaceVariant = Color(0xFFBFC9C2), outline = Color(0xFF89938D), outlineVariant = Color(0xFF3A4540),
    surfaceContainerLowest = Color(0xFF09100D), surfaceContainerLow = Color(0xFF17201C), surfaceContainer = Color(0xFF1B2420), surfaceContainerHigh = Color(0xFF252F2A), surfaceContainerHighest = Color(0xFF303A35),
)

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (dark) Dark else Light,
    shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
    content = content,
)
