package com.cura.medicalai.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Cura medical palette.
 * Dark (default): background #0B1215, cards #121E24,
 * emerald #10B981, sky #0EA5E9.
 * Light: background #F8FAFC.
 */
object CuraColors {
    // Dark
    val DarkBackground = Color(0xFF0B1215)
    val DarkSurface = Color(0xFF121E24)
    val DarkSurfaceElevated = Color(0xFF18262E)
    val DarkOutline = Color(0xFF24343D)
    val OnDark = Color(0xFFE7F1F4)
    val OnDarkMuted = Color(0xFF93A7B2)

    // Light
    val LightBackground = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFF1F5F9)
    val LightOutline = Color(0xFFD8E1E8)
    val OnLight = Color(0xFF0B1215)
    val OnLightMuted = Color(0xFF4A5C66)

    // Brand
    val Emerald = Color(0xFF10B981)
    val EmeraldDark = Color(0xFF059669)
    val EmeraldContainer = Color(0xFF052E24)
    val Sky = Color(0xFF0EA5E9)
    val SkyContainer = Color(0xFF082F49)

    // Semantic (lab classifications & alerts)
    val Normal = Color(0xFF10B981)
    val Elevated = Color(0xFFF59E0B)
    val Critical = Color(0xFFEF4444)
    val Unevaluable = Color(0xFF94A3B8)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
    val Info = Color(0xFF0EA5E9)

    // Call orb
    val OrbInner = Color(0xFF34D399)
    val OrbOuter = Color(0xFF0EA5E9)

    /** Streaks, due cards and study highlights. */
    val Gold = Color(0xFFFBBF24)
}
