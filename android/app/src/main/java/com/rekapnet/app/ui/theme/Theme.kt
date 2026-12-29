package com.rekapnet.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class RekapColors(
    val canvas: Color,
    val card: Color,
    val cardSubtle: Color,
    val divider: Color,
    val controlBorder: Color,
    val ink: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val primarySoftInk: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val accentSoftInk: Color,
    val warnSoft: Color,
    val warnInk: Color,
    val isDark: Boolean,
)

val LightRekapColors = RekapColors(
    canvas = Color(0xFFF6F5F1),
    card = Color(0xFFFFFFFF),
    cardSubtle = Color(0xFFEFEEE9),
    divider = Color(0xFFDDDCD6),
    controlBorder = Color(0xFF848A86),
    ink = Color(0xFF1B1E1D),
    muted = Color(0xFF505754),
    primary = Color(0xFF0F5C4D),
    onPrimary = Color(0xFFFFFFFF),
    primarySoft = Color(0xFFE6F2EF),
    primarySoftInk = Color(0xFF0F5C4D),
    accent = Color(0xFFB84A27),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFFBEDE7),
    accentSoftInk = Color(0xFF9A3A1B),
    warnSoft = Color(0xFFFDF3DF),
    warnInk = Color(0xFF7C4D00),
    isDark = false,
)

val DarkRekapColors = RekapColors(
    canvas = Color(0xFF121615),
    card = Color(0xFF1A201E),
    cardSubtle = Color(0xFF232A27),
    divider = Color(0xFF2E3733),
    controlBorder = Color(0xFF6E7873),
    ink = Color(0xFFECEEEB),
    muted = Color(0xFFA5AEA9),
    primary = Color(0xFF57BFA9),
    onPrimary = Color(0xFF0B231E),
    primarySoft = Color(0xFF18352F),
    primarySoftInk = Color(0xFF7BD4C1),
    accent = Color(0xFFF29676),
    onAccent = Color(0xFF2B0E06),
    accentSoft = Color(0xFF3B2018),
    accentSoftInk = Color(0xFFF7AD92),
    warnSoft = Color(0xFF352912),
    warnInk = Color(0xFFF2C76E),
    isDark = true,
)

val LocalRekapColors = staticCompositionLocalOf { LightRekapColors }

@Composable
fun RekapNetTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val palette = if (darkTheme) DarkRekapColors else LightRekapColors
    val m3 = if (darkTheme) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.cardSubtle,
            onSurfaceVariant = palette.muted,
            outline = palette.controlBorder,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.cardSubtle,
            onSurfaceVariant = palette.muted,
            outline = palette.controlBorder,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = palette.card.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = palette.card.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    CompositionLocalProvider(LocalRekapColors provides palette) {
        MaterialTheme(colorScheme = m3, content = content)
    }
}
