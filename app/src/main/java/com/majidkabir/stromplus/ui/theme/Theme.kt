package com.majidkabir.stromplus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.majidkabir.stromplus.core.Level

/** The app's own colours: the same as the iOS app, so both read the same. */
object Palette {
    val cheap = Color(0xFF21A86B)
    val normal = Color(0xFFF2A626)
    val expensive = Color(0xFFE64A3D)
    val saving = Color(0xFF219E66)
    val spot = Color(0xFF3D7AF2)
    val grid = Color(0xFF8C66E6)
    val supplier = Color(0xFFFA9E33)
    val sun = Color(0xFFFAB81A)
    val night = Color(0xFF5C6BE0)
    val battery = Color(0xFF1AC2C9)
    val gridFlow = Color(0xFF6EA8FF)
    val brand = Color(0xFF1473B8)
    val brandDeep = Color(0xFF14245F)
}

val Level.color: Color
    get() = when (this) {
        Level.CHEAP -> Palette.cheap
        Level.NORMAL -> Palette.normal
        Level.EXPENSIVE -> Palette.expensive
    }

/** Background and card colours, light and dark, like iOS's grouped lists. */
@Immutable
data class Surfaces(val page: Color, val card: Color, val muted: Color, val line: Color, val dark: Boolean)

val LocalSurfaces = staticCompositionLocalOf { Surfaces(Color(0xFFF2F2F7), Color.White, Color(0xFF8A8A8E), Color(0x1F000000), false) }

@Composable
fun StromTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) {
        darkColorScheme(
            primary = Color(0xFF5AA6FF), onPrimary = Color.Black, background = Color.Black, surface = Color(0xFF1C1C1E),
            surfaceContainer = Color(0xFF1C1C1E), onSurface = Color.White, onSurfaceVariant = Color(0xFF98989F),
            secondaryContainer = Color(0xFF1F3A5C), onSecondaryContainer = Color.White, outline = Color(0xFF48484A),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0A6CD6), onPrimary = Color.White, background = Color(0xFFF2F2F7), surface = Color.White,
            surfaceContainer = Color.White, onSurface = Color.Black, onSurfaceVariant = Color(0xFF6C6C70),
            secondaryContainer = Color(0xFFDCEBFB), onSecondaryContainer = Color(0xFF0A3D7A), outline = Color(0xFFC7C7CC),
        )
    }
    val surfaces = if (dark) {
        Surfaces(Color.Black, Color(0xFF1C1C1E), Color(0xFF98989F), Color(0x33FFFFFF), true)
    } else {
        Surfaces(Color(0xFFF2F2F7), Color.White, Color(0xFF6C6C70), Color(0x1F000000), false)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalSurfaces provides surfaces) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
