package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

class Pal(
    val dark: Boolean,
    val bg: Color, val surface: Color, val surface2: Color, val border: Color,
    val text: Color, val text2: Color, val text3: Color,
    val primary: Color, val primarySoft: Color, val onPrimary: Color,
    val success: Color, val successSoft: Color, val danger: Color, val dangerSoft: Color,
    val warn: Color, val warnSoft: Color, val star: Color,
)

val LightPal = Pal(
    false, Color(0xFFF6F5F2), Color(0xFFFFFFFF), Color(0xFFEFEDE8), Color(0xFFE2DFD8),
    Color(0xFF1B1A18), Color(0xFF55514B), Color(0xFF706B64),
    Color(0xFF226452), Color(0xFFE5F0E9), Color(0xFFFFFFFF),
    Color(0xFF1F7A4D), Color(0xFFE3F3EA), Color(0xFFC2342E), Color(0xFFFBE7E5),
    Color(0xFF9A5800), Color(0xFFFBF0DC), Color(0xFFC98A04),
)

val DarkPal = Pal(
    true, Color(0xFF121214), Color(0xFF1B1B1F), Color(0xFF25252A), Color(0xFF33333A),
    Color(0xFFEEEEF0), Color(0xFFB9B9C1), Color(0xFF9A9AA4),
    Color(0xFF9BD9BD), Color(0xFF223C31), Color(0xFF0B2233),
    Color(0xFF4CC38A), Color(0xFF15301F), Color(0xFFFF8A80), Color(0xFF3A1C1A),
    Color(0xFFE7B04B), Color(0xFF3A2C10), Color(0xFFF2C14E),
)

val LocalPal = staticCompositionLocalOf { LightPal }

/** theme: "system" | "light" | "dark" */
@Composable
fun AppTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalPal provides if (dark) DarkPal else LightPal, content = content)
}

val pal: Pal @Composable get() = LocalPal.current
