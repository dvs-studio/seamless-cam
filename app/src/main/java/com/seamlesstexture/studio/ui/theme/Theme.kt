package com.seamlesstexture.studio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object StudioColors {
    val BgCharcoal = Color(0xFF121417)
    val SurfaceGraphite = Color(0xFF1B1F24)
    val SurfaceElevated = Color(0xFF232830)
    val BorderSubtle = Color(0xFF2E3540)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentAmber = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFECEFF4)
    val TextMuted = Color(0xFF9AA4B2)
    val DangerRed = Color(0xFFEF4444)
    val SuccessGreen = Color(0xFF22C55E)
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioColors.AccentCyan,
    onPrimary = StudioColors.BgCharcoal,
    secondary = StudioColors.AccentAmber,
    onSecondary = StudioColors.BgCharcoal,
    background = StudioColors.BgCharcoal,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.SurfaceGraphite,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.SurfaceElevated,
    onSurfaceVariant = StudioColors.TextMuted,
    outline = StudioColors.BorderSubtle,
    error = StudioColors.DangerRed
)

private val StudioTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp
    )
)

@Composable
fun SeamlessTextureStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        content = content
    )
}
