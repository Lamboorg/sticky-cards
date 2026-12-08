package com.lamboorg.stickycards.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.intl.LocaleList

/** Sticky colours: 1 red, 2 orange, 3 yellow, 4 light green, ★ green. */
val LevelColors = listOf(
    Color(0xFFE43D3D),
    Color(0xFFFA8B3D),
    Color(0xFFF8D530),
    Color(0xFFD2F54C),
    Color(0xFF70E13C),
)
val LevelLabels = listOf("1", "2", "3", "4", "★")

fun levelColor(level: Int): Color = LevelColors[level.coerceIn(0, 4)]
fun levelMuted(level: Int): Color = lerp(levelColor(level), Color.Black, 0.55f)
fun onLevel(level: Int): Color = if (level >= 2) Color(0xFF3A3A3A) else Color.White

val Accent = Color(0xFF4A86C6)
val OnBlue = Color(0xFF2B8FE6)
val KunRed = Color(0xFFE8484B)
val Grey = Color(0xFF8E8E93)

// the dark "sheet" used by the dictionary, details and study cards (like the original)
val SheetBg = Color(0xFF262626)
val SheetText = Color(0xFFF2F2F2)
val SheetSub = Color(0xFFBDBDBD)
val SheetHeader = Color(0xFF6B6B6B)
val SheetLine = Color(0xFF3C3C3C)
val ChartBg = Color(0xFF333333)

class Pal(
    val dark: Boolean,
    val bg: Color,
    val row: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val bar: Color,
    val segBg: Color,
    val segSel: Color,
    val boxBg: Color,
)

val LightPal = Pal(
    dark = false, bg = Color(0xFFE5E5EA), row = Color.White, text = Color(0xFF111111), sub = Color(0xFF8E8E93),
    line = Color(0xFFD1D1D6), bar = Color(0xFFF7F7F7), segBg = Color(0xFFE3E3E8), segSel = Color.White, boxBg = Color(0xFFF2F2F2),
)
val DarkPal = Pal(
    dark = true, bg = Color(0xFF000000), row = Color(0xFF1C1C1E), text = Color(0xFFF2F2F2), sub = Color(0xFF8E8E93),
    line = Color(0xFF38383A), bar = Color(0xFF121212), segBg = Color(0xFF2C2C2E), segSel = Color(0xFF5A5A5E), boxBg = Color(0xFF2C2C2E),
)

val LocalPal = staticCompositionLocalOf { LightPal }

@Composable
fun StickyTheme(dark: Boolean, content: @Composable () -> Unit) {
    val pal = if (dark) DarkPal else LightPal
    val scheme = if (dark) darkColorScheme(primary = Accent, surface = pal.row, background = pal.bg)
    else lightColorScheme(primary = Accent, surface = pal.row, background = pal.bg)
    MaterialTheme(colorScheme = scheme) {
        // Japanese glyph shapes for kanji even if the phone's language isn't Japanese
        CompositionLocalProvider(
            LocalPal provides pal,
            LocalContentColor provides pal.text,
            LocalTextStyle provides LocalTextStyle.current.copy(localeList = LocaleList("ja-JP")),
        ) { content() }
    }
}
