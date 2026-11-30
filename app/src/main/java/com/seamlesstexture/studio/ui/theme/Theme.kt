package com.seamlesstexture.studio.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class StudioThemePreset(val title: String, val preferenceKey: String) {
    GRAPHITE("Graphite Studio", "graphite"),
    MIDNIGHT("Midnight Blue", "midnight"),
    EMERALD("Emerald Material", "emerald"),
    BRONZE("Bronze Atelier", "bronze"),
    PORCELAIN("Porcelain Light", "porcelain");

    companion object {
        fun fromKey(key: String?): StudioThemePreset =
            entries.firstOrNull { it.preferenceKey == key } ?: GRAPHITE
    }
}

private data class StudioPalette(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val border: Color,
    val accent: Color,
    val secondary: Color,
    val text: Color,
    val muted: Color,
    val danger: Color,
    val success: Color
)

private val palettes = mapOf(
    StudioThemePreset.GRAPHITE to StudioPalette(
        Color(0xFF121417), Color(0xFF1B1F24), Color(0xFF232830), Color(0xFF2E3540),
        Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFFECEFF4), Color(0xFF9AA4B2),
        Color(0xFFEF4444), Color(0xFF22C55E)
    ),
    StudioThemePreset.MIDNIGHT to StudioPalette(
        Color(0xFF0B1220), Color(0xFF111D31), Color(0xFF1B2B43), Color(0xFF2B3D56),
        Color(0xFF62C7FF), Color(0xFF8CA8FF), Color(0xFFEAF2FF), Color(0xFF9EADC5),
        Color(0xFFFF7373), Color(0xFF52D6A2)
    ),
    StudioThemePreset.EMERALD to StudioPalette(
        Color(0xFF0D1714), Color(0xFF15231E), Color(0xFF20342B), Color(0xFF31483D),
        Color(0xFF65D6A4), Color(0xFFB4D98B), Color(0xFFEDF6F0), Color(0xFFA0B5A9),
        Color(0xFFFF7777), Color(0xFF65D6A4)
    ),
    StudioThemePreset.BRONZE to StudioPalette(
        Color(0xFF191511), Color(0xFF28211A), Color(0xFF382D22), Color(0xFF514234),
        Color(0xFFE0AC70), Color(0xFFC58B55), Color(0xFFF6EEE4), Color(0xFFB8A898),
        Color(0xFFE76D5A), Color(0xFF8DCB91)
    ),
    StudioThemePreset.PORCELAIN to StudioPalette(
        Color(0xFFF3F5F8), Color(0xFFFFFFFF), Color(0xFFE9EDF2), Color(0xFFD2D9E2),
        Color(0xFF2368C8), Color(0xFF657B98), Color(0xFF202A35), Color(0xFF637184),
        Color(0xFFB42318), Color(0xFF18794E)
    )
)

object StudioColors {
    var selectedTheme by mutableStateOf(StudioThemePreset.GRAPHITE)
        private set
    private var customAccent by mutableStateOf<Color?>(null)
    private val palette: StudioPalette get() = palettes.getValue(selectedTheme)

    val BgCharcoal: Color get() = palette.background
    val SurfaceGraphite: Color get() = palette.surface
    val SurfaceElevated: Color get() = palette.elevated
    val BorderSubtle: Color get() = palette.border
    val AccentCyan: Color get() = customAccent ?: palette.accent
    val AccentOnPrimary: Color
        get() {
            fun linear(channel: Float): Float =
                if (channel <= 0.04045f) channel / 12.92f
                else Math.pow(((channel + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
            val c = AccentCyan
            val luminance = 0.2126f * linear(c.red) + 0.7152f * linear(c.green) + 0.0722f * linear(c.blue)
            return if (luminance > 0.42f) Color(0xFF101318) else Color.White
        }
    val AccentAmber: Color get() = palette.secondary
    val TextPrimary: Color get() = palette.text
    val TextMuted: Color get() = palette.muted
    val DangerRed: Color get() = palette.danger
    val SuccessGreen: Color get() = palette.success
    val isLight: Boolean get() = selectedTheme == StudioThemePreset.PORCELAIN

    fun selectTheme(theme: StudioThemePreset) {
        selectedTheme = theme
        customAccent = null
    }

    fun setAccentArgb(argb: Int?) {
        customAccent = argb?.let { Color(it) }
    }

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("seamless_studio_appearance", Context.MODE_PRIVATE)
        selectedTheme = StudioThemePreset.fromKey(prefs.getString("theme", "graphite"))
        val accent = prefs.getInt("accent_argb", 0)
        customAccent = if (accent == 0) null else Color(accent)
        StudioAppearanceSettings.artworkEnabled = prefs.getBoolean("artwork_enabled", true)
        StudioAppearanceSettings.artworkOpacity =
            prefs.getFloat("artwork_opacity", 0.075f).coerceIn(0.02f, 0.18f)
    }

    fun persist(context: Context) {
        val prefs = context.getSharedPreferences("seamless_studio_appearance", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("theme", selectedTheme.preferenceKey)
            .putInt("accent_argb", customAccent?.toArgb() ?: 0)
            .putBoolean("artwork_enabled", StudioAppearanceSettings.artworkEnabled)
            .putFloat("artwork_opacity", StudioAppearanceSettings.artworkOpacity)
            .apply()
    }
}

object StudioAppearanceSettings {
    var artworkEnabled by mutableStateOf(true)
    var artworkOpacity by mutableFloatStateOf(0.075f)
}

private val StudioTypography = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun SeamlessTextureStudioTheme(content: @Composable () -> Unit) {
    val p = palettes.getValue(StudioColors.selectedTheme)
    val scheme = if (StudioColors.isLight) {
        lightColorScheme(
            primary = StudioColors.AccentCyan,
            onPrimary = StudioColors.AccentOnPrimary,
            secondary = StudioColors.AccentAmber,
            onSecondary = StudioColors.AccentOnPrimary,
            background = p.background,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.elevated,
            onSurfaceVariant = p.muted,
            outline = p.border,
            error = p.danger
        )
    } else {
        darkColorScheme(
            primary = StudioColors.AccentCyan,
            onPrimary = StudioColors.AccentOnPrimary,
            secondary = StudioColors.AccentAmber,
            onSecondary = StudioColors.AccentOnPrimary,
            background = p.background,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.elevated,
            onSurfaceVariant = p.muted,
            outline = p.border,
            error = p.danger
        )
    }
    MaterialTheme(colorScheme = scheme, typography = StudioTypography, content = content)
}
