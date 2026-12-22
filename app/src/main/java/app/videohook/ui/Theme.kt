package app.videohook.ui

import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.videohook.R

// Quiet greys with one calm accent. The orange of a fishing float only shows where something is moving.
private val Light = lightColorScheme(
    primary = Color(0xFF2C5F69),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3ECED),
    onPrimaryContainer = Color(0xFF2C5F69),
    secondaryContainer = Color(0xFFE3ECED),
    onSecondaryContainer = Color(0xFF2C5F69),
    tertiary = Color(0xFFDB7440),
    background = Color(0xFFF4F6F6),
    onBackground = Color(0xFF1A2427),
    surface = Color.White,
    onSurface = Color(0xFF1A2427),
    surfaceContainerLow = Color(0xFFF4F6F6),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE2E8E9),
    surfaceVariant = Color(0xFFE3ECED),
    onSurfaceVariant = Color(0xFF5E6D72),
    outline = Color(0xFF8A989C),
    outlineVariant = Color(0xFFE2E8E9),
    error = Color(0xFFA6382D),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC4CA),
    onPrimary = Color(0xFF10272C),
    primaryContainer = Color(0xFF203034),
    onPrimaryContainer = Color(0xFF9CC4CA),
    secondaryContainer = Color(0xFF203034),
    onSecondaryContainer = Color(0xFF9CC4CA),
    tertiary = Color(0xFFE68A5A),
    background = Color(0xFF0F1517),
    onBackground = Color(0xFFE4EAEB),
    surface = Color(0xFF172023),
    onSurface = Color(0xFFE4EAEB),
    surfaceContainerLow = Color(0xFF0F1517),
    surfaceContainer = Color(0xFF1C272A),
    surfaceContainerHigh = Color(0xFF1C272A),
    surfaceContainerHighest = Color(0xFF253135),
    surfaceVariant = Color(0xFF203034),
    onSurfaceVariant = Color(0xFF94A3A7),
    outline = Color(0xFF66767A),
    outlineVariant = Color(0xFF253135),
    error = Color(0xFFEFA79C),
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
        titleLarge = titleLarge.readex(FontWeight.SemiBold),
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
    // The language can differ from the phone's, and then only the texts know which way to run.
    val direction = if (LocalConfiguration.current.layoutDirection == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = HookTypography) {
        CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
    }
}
