package com.searchdroid.browser.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.searchdroid.browser.model.LookMode

/**
 * Exact color palette lifted from Search's Design.swift.
 * Every color is a light/dark pair; nothing else in the UI needs to know the mode.
 */
@Immutable
data class SearchPalette(
    val isDark: Boolean,
    val ground: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val hairline: Color,
    val wash: Color,
    val hover: Color,
    val frame: Color,
    val safe: Color,
    val unsafe: Color,
    val tile: Color,
    val pinLive: Color,
    val privateAccent: Color
)

val LightSearchPalette = SearchPalette(
    isDark = false,
    ground = Color(0xFFFFFFFF),
    ink = Color(0xFF171717),
    muted = Color(0xFF8C8C8C),
    faint = Color(0xFFD4D4D4),
    hairline = Color(0xFFE8E8E8),
    wash = Color(0xFFEFEFEF),
    hover = Color(0xFFF6F6F6),
    frame = Color(0xFFF4F4F4),
    safe = Color(0xFF14803D),
    unsafe = Color(0xFFB5540A),
    tile = Color(0x14000000),
    pinLive = Color(0x1A000000),
    privateAccent = Color(0xFF525252)
)

val DarkSearchPalette = SearchPalette(
    isDark = true,
    ground = Color(0xFF1C1C1C),
    ink = Color(0xFFEDEDED),
    muted = Color(0xFF949494),
    faint = Color(0xFF525252),
    hairline = Color(0xFF333333),
    wash = Color(0xFF2D2D2D),
    hover = Color(0xFF262626),
    frame = Color(0xFF131313),
    safe = Color(0xFF4ADE80),
    unsafe = Color(0xFFFABF24),
    tile = Color(0x16FFFFFF),
    pinLive = Color(0x1DFFFFFF),
    privateAccent = Color(0xFFA3A3A3)
)

/** Space accent colors matching Search's space palette. */
val SpaceAccentColors = listOf(
    Color(0xFF525252), // Neutral
    Color(0xFF2563EB), // Blue
    Color(0xFF7C3AED), // Violet
    Color(0xFFDB2777), // Pink
    Color(0xFFDC2626), // Red
    Color(0xFFD97706), // Amber
    Color(0xFF059669), // Emerald
    Color(0xFF0891B2)  // Cyan
)

val LocalSearchPalette = staticCompositionLocalOf { LightSearchPalette }

@Composable
fun SearchTheme(
    lookMode: LookMode,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (lookMode) {
        LookMode.SYSTEM -> systemDark
        LookMode.LIGHT -> false
        LookMode.DARK -> true
    }
    val palette = if (dark) DarkSearchPalette else LightSearchPalette
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.ground,
            secondary = palette.muted,
            onSecondary = palette.ground,
            background = palette.frame,
            onBackground = palette.ink,
            surface = palette.ground,
            onSurface = palette.ink,
            surfaceVariant = palette.wash,
            onSurfaceVariant = palette.muted,
            outline = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = palette.ground,
            secondary = palette.muted,
            onSecondary = palette.ground,
            background = palette.frame,
            onBackground = palette.ink,
            surface = palette.ground,
            onSurface = palette.ink,
            surfaceVariant = palette.wash,
            onSurfaceVariant = palette.muted,
            outline = palette.hairline
        )
    }

    CompositionLocalProvider(LocalSearchPalette provides palette) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
