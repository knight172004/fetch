package com.knight.fetch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Accent = Color(0xFF6C8CFF)
val AccentDim = Color(0xFF2A3557)
val Danger = Color(0xFFFF5D5D)
val Success = Color(0xFF4ADE80)

private val DarkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF05060A),
    primaryContainer = AccentDim,
    onPrimaryContainer = Color(0xFFDCE3FF),
    secondary = Color(0xFF9AA4C4),
    onSecondary = Color(0xFF0A0B10),
    secondaryContainer = Color(0xFF1B1E28),
    onSecondaryContainer = Color(0xFFDCE3FF),
    background = Color.Black,
    onBackground = Color(0xFFF3F4F8),
    surface = Color(0xFF090A0C),
    onSurface = Color(0xFFF3F4F8),
    surfaceVariant = Color(0xFF15161B),
    onSurfaceVariant = Color(0xFFB4B9C7),
    surfaceContainer = Color(0xFF0E0F13),
    outline = Color(0xFF2A2D36),
    outlineVariant = Color(0xFF1C1E25),
    error = Danger,
    onError = Color.Black,
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2B4CD7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE3FF),
    onPrimaryContainer = Color(0xFF0A1B52),
    background = Color.White,
    onBackground = Color(0xFF0B0C10),
    surface = Color(0xFFF7F8FB),
    onSurface = Color(0xFF0B0C10),
    surfaceVariant = Color(0xFFEDEFF4),
    onSurfaceVariant = Color(0xFF464A57),
    outline = Color(0xFFC9CCD6),
    error = Color(0xFFC0271F),
)

private val FetchTypography = Typography().let { base ->
    base.copy(
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    )
}

@Composable
fun FetchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = FetchTypography,
        content = content,
    )
}
