package com.cura.medicalai.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val CuraDarkColorScheme = darkColorScheme(
    primary = CuraColors.Emerald,
    onPrimary = Color(0xFF04120C),
    primaryContainer = CuraColors.EmeraldContainer,
    onPrimaryContainer = Color(0xFFB7F5DE),
    secondary = CuraColors.Sky,
    onSecondary = Color(0xFF03141F),
    secondaryContainer = CuraColors.SkyContainer,
    onSecondaryContainer = Color(0xFFC8E7FF),
    tertiary = CuraColors.Elevated,
    onTertiary = Color(0xFF251800),
    background = CuraColors.DarkBackground,
    onBackground = CuraColors.OnDark,
    surface = CuraColors.DarkSurface,
    onSurface = CuraColors.OnDark,
    surfaceVariant = CuraColors.DarkSurfaceElevated,
    onSurfaceVariant = CuraColors.OnDarkMuted,
    outline = CuraColors.DarkOutline,
    outlineVariant = CuraColors.DarkOutline,
    error = CuraColors.Critical,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF3F1215),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainer = CuraColors.DarkSurface,
    surfaceContainerHigh = CuraColors.DarkSurfaceElevated,
    surfaceContainerHighest = CuraColors.DarkSurfaceElevated,
    surfaceContainerLow = CuraColors.DarkSurface,
    surfaceContainerLowest = Color(0xFF070D10),
)

private val CuraLightColorScheme = lightColorScheme(
    primary = CuraColors.EmeraldDark,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB7F5DE),
    onPrimaryContainer = Color(0xFF002117),
    secondary = CuraColors.Sky,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8E7FF),
    onSecondaryContainer = Color(0xFF001E2E),
    tertiary = CuraColors.Warning,
    onTertiary = Color(0xFFFFFFFF),
    background = CuraColors.LightBackground,
    onBackground = CuraColors.OnLight,
    surface = CuraColors.LightSurface,
    onSurface = CuraColors.OnLight,
    surfaceVariant = CuraColors.LightSurfaceElevated,
    onSurfaceVariant = CuraColors.OnLightMuted,
    outline = CuraColors.LightOutline,
    outlineVariant = CuraColors.LightOutline,
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    surfaceContainer = CuraColors.LightSurfaceElevated,
    surfaceContainerHigh = Color(0xFFE9EEF3),
    surfaceContainerHighest = Color(0xFFE3E9EE),
    surfaceContainerLow = Color(0xFFF4F7FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
)

private val CuraTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 52.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

/**
 * Cura theme. Dark is the default medical theme; light (#F8FAFC) is supported
 * when the system requests it explicitly.
 */
@Composable
fun CuraTheme(
    darkTheme: Boolean = true,
    forceLight: Boolean = false,
    content: @Composable () -> Unit,
) {
    val useDark = if (forceLight) false else true
    val colorScheme = if (useDark) CuraDarkColorScheme else CuraLightColorScheme

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !useDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CuraTypography,
        content = content,
    )
}
