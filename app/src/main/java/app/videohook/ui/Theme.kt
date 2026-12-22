package app.videohook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.videohook.R

// Deep water for the surfaces, and the orange of a fishing float only where something is moving.
private val Light = lightColorScheme(
    primary = Color(0xFF0A4F59),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6E8),
    onPrimaryContainer = Color(0xFF06343B),
    secondaryContainer = Color(0xFFCFE6E8),
    onSecondaryContainer = Color(0xFF06343B),
    tertiary = Color(0xFFE8571F),
    background = Color(0xFFEDF3F2),
    onBackground = Color(0xFF0C2328),
    surface = Color.White,
    onSurface = Color(0xFF0C2328),
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceVariant = Color(0xFFDDE8E8),
    onSurfaceVariant = Color(0xFF4A6167),
    outline = Color(0xFF7F979C),
    outlineVariant = Color(0xFFC5D4D5),
    error = Color(0xFFAE2A1F),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8ED8DC),
    onPrimary = Color(0xFF00363C),
    primaryContainer = Color(0xFF17444B),
    onPrimaryContainer = Color(0xFFC9EEF0),
    secondaryContainer = Color(0xFF17444B),
    onSecondaryContainer = Color(0xFFC9EEF0),
    tertiary = Color(0xFFFF8A5C),
    background = Color(0xFF07191D),
    onBackground = Color(0xFFE3EFEF),
    surface = Color(0xFF0E272D),
    onSurface = Color(0xFFE3EFEF),
    surfaceContainerLow = Color(0xFF0E272D),
    surfaceContainerHigh = Color(0xFF123037),
    surfaceVariant = Color(0xFF1B383F),
    onSurfaceVariant = Color(0xFF9DB5B8),
    outline = Color(0xFF6B868B),
    outlineVariant = Color(0xFF2A474E),
    error = Color(0xFFFFB4A8),
)

private val ReadexPro = FontFamily(
    Font(R.font.readex_pro_regular, FontWeight.Normal),
    Font(R.font.readex_pro_medium, FontWeight.Medium),
    Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
)

private val HookTypography = Typography().run {
    fun TextStyle.readex(weight: FontWeight = FontWeight.Normal) = copy(fontFamily = ReadexPro, fontWeight = weight, letterSpacing = 0.sp)
    copy(
        headlineMedium = headlineMedium.readex(FontWeight.SemiBold),
        titleMedium = titleMedium.readex(FontWeight.SemiBold),
        titleSmall = titleSmall.readex(FontWeight.Medium),
        bodyLarge = bodyLarge.readex(),
        bodyMedium = bodyMedium.readex(),
        bodySmall = bodySmall.readex(),
        labelLarge = labelLarge.readex(FontWeight.Medium),
        labelMedium = labelMedium.readex(FontWeight.Medium),
    )
}

@Composable
fun HookTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = HookTypography, content = content)
}
