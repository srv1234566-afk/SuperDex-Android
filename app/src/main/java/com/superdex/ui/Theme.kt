package com.superdex.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8ABEFF),
    onPrimary = Color(0xFF00233F),
    secondary = Color(0xFF79D6B0),
    background = Color(0xFF081426),
    onBackground = Color(0xFFE3ECF7),
    surface = Color(0xFF172943),
    onSurface = Color(0xFFE3ECF7),
    surfaceVariant = Color(0xFF243F60),
    onSurfaceVariant = Color(0xFFB9CCE2),
    outline = Color(0xFF5D7898),
    error = Color(0xFFFF8A8A)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF1F5FA8),
    onPrimary = Color.White,
    secondary = Color(0xFF1E8E69),
    background = Color(0xFFEFF4FA),
    onBackground = Color(0xFF14233A),
    surface = Color(0xFFF7FAFE),
    onSurface = Color(0xFF14233A),
    surfaceVariant = Color(0xFFDCE7F4),
    onSurfaceVariant = Color(0xFF3D5470),
    outline = Color(0xFF7D93AC),
    error = Color(0xFFB3261E)
)

@Composable
fun DexTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}

/** Wallpaper bawaan (gradien). */
class Wallpaper(val name: String, val dark: List<Color>, val light: List<Color>) {
    fun brush(isDark: Boolean) = Brush.linearGradient(if (isDark) dark else light)
}

val Wallpapers = listOf(
    Wallpaper("Midnight", listOf(Color(0xFF071426), Color(0xFF12345A), Color(0xFF315C83)),
        listOf(Color(0xFFBFD8F2), Color(0xFF8DB5E0), Color(0xFF6B98C9))),
    Wallpaper("Aurora", listOf(Color(0xFF06222B), Color(0xFF0F5C5A), Color(0xFF5B3FA0)),
        listOf(Color(0xFFC6F0E4), Color(0xFF9ADBD0), Color(0xFFC4B3F0))),
    Wallpaper("Sunset", listOf(Color(0xFF241236), Color(0xFF8A2F5F), Color(0xFFE4793F)),
        listOf(Color(0xFFFFE2C2), Color(0xFFFFB38A), Color(0xFFF08AA6))),
    Wallpaper("Graphite", listOf(Color(0xFF111419), Color(0xFF232A33), Color(0xFF3A4654)),
        listOf(Color(0xFFE6EAEF), Color(0xFFC9D1DB), Color(0xFFA9B5C4))),
    Wallpaper("Forest", listOf(Color(0xFF07201A), Color(0xFF145040), Color(0xFF3E8A5E)),
        listOf(Color(0xFFD5F0D8), Color(0xFFA8DDB0), Color(0xFF7CC38E)))
)
