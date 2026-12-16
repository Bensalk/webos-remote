package com.bensalk.lgremote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.bensalk.lgremote.data.AppTheme
import com.bensalk.lgremote.tv.TvManager

/** One full set of app colours. */
class Palette(
    val bg: Color, val surface: Color, val key: Color, val keyPressed: Color,
    val text: Color, val dim: Color, val faint: Color,
    val red: Color, val redPressed: Color, val accent: Color, val green: Color, val amber: Color,
)

val DarkPalette = Palette(
    bg = Color(0xFF0E0F11), surface = Color(0xFF17181C), key = Color(0xFF24262B), keyPressed = Color(0xFF383B43),
    text = Color(0xFFEDEDF0), dim = Color(0xFF8B8D94), faint = Color(0xFF55575E),
    red = Color(0xFFA50034), redPressed = Color(0xFF7D0027), accent = Color(0xFFE0245E),
    green = Color(0xFF22C55E), amber = Color(0xFFF59E0B),
)

val LightPalette = Palette(
    bg = Color(0xFFF5F5F7), surface = Color(0xFFFFFFFF), key = Color(0xFFE8E8EC), keyPressed = Color(0xFFD0D0D8),
    text = Color(0xFF111113), dim = Color(0xFF5F616A), faint = Color(0xFF9A9CA5),
    red = Color(0xFFB0003A), redPressed = Color(0xFF880030), accent = Color(0xFFCC1A52),
    green = Color(0xFF16A34A), amber = Color(0xFFD97706),
)

/**
 * The active colours. Every screen reads Lg.X; because the palette is Compose state,
 * all screens redraw as soon as the theme changes.
 */
object Lg {
    var palette by mutableStateOf(DarkPalette)
        internal set

    val Bg get() = palette.bg
    val Surface get() = palette.surface
    val Key get() = palette.key
    val KeyPressed get() = palette.keyPressed
    val Text get() = palette.text
    val Dim get() = palette.dim
    val Faint get() = palette.faint
    val Red get() = palette.red
    val RedPressed get() = palette.redPressed
    val Accent get() = palette.accent
    val Green get() = palette.green
    val Amber get() = palette.amber
}

@Composable
fun LgTheme(content: @Composable () -> Unit) {
    val settings by TvManager.settings.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.theme) {
        AppTheme.Dark -> true
        AppTheme.Light -> false
        AppTheme.System -> systemDark
    }
    val p = if (useDark) DarkPalette else LightPalette

    // Built from the chosen palette directly, so text boxes, dialogs and menus get the right colours.
    val scheme = if (useDark) {
        darkColorScheme(
            primary = p.accent, onPrimary = Color.White, secondary = p.accent, onSecondary = Color.White,
            background = p.bg, onBackground = p.text, surface = p.surface, onSurface = p.text,
            surfaceVariant = p.key, onSurfaceVariant = p.dim,
            surfaceContainer = p.surface, surfaceContainerHigh = p.key, surfaceContainerHighest = p.key,
            surfaceContainerLow = p.surface, surfaceContainerLowest = p.bg, outline = p.faint,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = Color.White, secondary = p.accent, onSecondary = Color.White,
            background = p.bg, onBackground = p.text, surface = p.surface, onSurface = p.text,
            surfaceVariant = p.key, onSurfaceVariant = p.dim,
            surfaceContainer = p.surface, surfaceContainerHigh = p.key, surfaceContainerHighest = p.key,
            surfaceContainerLow = p.surface, surfaceContainerLowest = p.bg, outline = p.faint,
        )
    }

    // Set before the screens draw, so the first frame already has the right colours.
    if (Lg.palette !== p) Lg.palette = p

    MaterialTheme(colorScheme = scheme, content = content)
}
