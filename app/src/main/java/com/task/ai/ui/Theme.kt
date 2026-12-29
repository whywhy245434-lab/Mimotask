package com.task.ai.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.task.ai.data.AppUiStyle

object TaskPalette {
    val CoralPrimary = Color(0xFFE85064)
    val CoralDeep = Color(0xFFC9384D)
    val CoralSoft = Color(0xFFFF7A8A)
    val MintSuccess = Color(0xFF10B981)
    val MintBgDark = Color(0xFF0E2B24)
    val MintBgLight = Color(0xFFE6F7F0)
    val AmberWarn = Color(0xFFF59E0B)

    // Refined obsidian-to-plum dark hero gradient with subtle coral warmth
    val HeroGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF1E1E28), Color(0xFF2D2235), Color(0xFF4A2538))
    )

    // Crisp coral accent gradient for user chat bubbles
    val UserBubbleGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFE85064), Color(0xFFD93F58))
    )
}

data class TaskStyleTokens(
    val heroGradient: Brush,
    val userBubbleGradient: Brush,
    val cardCornerRadius: Dp,
    val cardBorderWidth: Dp,
    val accentColor: Color,
    val previewSwatches: List<Color>
)

private data class StylePalette(
    val tokens: TaskStyleTokens,
    val background: Color,
    val surface: Color,
    val ink: Color
)

private fun AppUiStyle.palette(dark: Boolean): StylePalette {
    fun tone(day: Long, night: Long) = Color(if (dark) night else day)
    return when (this) {
        AppUiStyle.MINIMAL_GALLERY -> StylePalette(
            TaskStyleTokens(
                heroGradient = Brush.linearGradient(listOf(Color(0xFF17181C), Color(0xFF494E59))),
                userBubbleGradient = Brush.linearGradient(listOf(Color(0xFF393D46), Color(0xFF191A1E))),
                cardCornerRadius = 16.dp,
                cardBorderWidth = 0.8.dp,
                accentColor = tone(0xFF252830, 0xFFE0E2E9),
                previewSwatches = listOf(Color(0xFFF7F8FA), Color(0xFFC3C7D0), Color(0xFF252830))
            ),
            background = tone(0xFFF6F7F9, 0xFF101114),
            surface = tone(0xFFFFFFFF, 0xFF1B1C20),
            ink = tone(0xFF18191D, 0xFFF4F5F7)
        )
        AppUiStyle.GOOGLE_VIBRANT -> StylePalette(
            TaskStyleTokens(
                heroGradient = Brush.linearGradient(listOf(Color(0xFF0752C8), Color(0xFF5442CB), Color(0xFF007B91))),
                userBubbleGradient = Brush.linearGradient(listOf(Color(0xFF0964DB), Color(0xFF5141D3))),
                cardCornerRadius = 28.dp,
                cardBorderWidth = 1.dp,
                accentColor = tone(0xFF0959CA, 0xFFA7CBFF),
                previewSwatches = listOf(Color(0xFF2275FA), Color(0xFF78DDF4), Color(0xFF8774FF))
            ),
            background = tone(0xFFEEF4FF, 0xFF0B1426),
            surface = tone(0xFFFCFDFF, 0xFF16233A),
            ink = tone(0xFF11294B, 0xFFE6F0FF)
        )
        AppUiStyle.WARM_PAPER -> StylePalette(
            TaskStyleTokens(
                heroGradient = Brush.linearGradient(listOf(Color(0xFF633B31), Color(0xFFA55235))),
                userBubbleGradient = Brush.linearGradient(listOf(Color(0xFFA45133), Color(0xFF863B29))),
                cardCornerRadius = 10.dp,
                cardBorderWidth = 1.dp,
                accentColor = tone(0xFF99442B, 0xFFFFB394),
                previewSwatches = listOf(Color(0xFFFFF5DC), Color(0xFFE1B68A), Color(0xFFAD5538))
            ),
            background = tone(0xFFF5EDDF, 0xFF201A16),
            surface = tone(0xFFFFFBF2, 0xFF302720),
            ink = tone(0xFF402D22, 0xFFFFEFDD)
        )
        AppUiStyle.CYBER_NOIR -> StylePalette(
            TaskStyleTokens(
                heroGradient = Brush.linearGradient(listOf(Color(0xFF006572), Color(0xFF12132D), Color(0xFF652BCB))),
                userBubbleGradient = Brush.linearGradient(listOf(Color(0xFF007480), Color(0xFF6030CB))),
                cardCornerRadius = 22.dp,
                cardBorderWidth = 1.2.dp,
                accentColor = Color(0xFF50F2E4),
                previewSwatches = listOf(Color(0xFF090A13), Color(0xFF50F2E4), Color(0xFFA071FF))
            ),
            background = Color(0xFF070810),
            surface = Color(0xFF121323),
            ink = Color(0xFFF1F1FF)
        )
    }
}

private val dayPalettes = AppUiStyle.entries.associateWith { it.palette(false) }
internal val AppUiStyle.previewTokens get() = dayPalettes.getValue(this).tokens
internal val ColorScheme.isDark get() = background.luminance() < 0.5f

val LocalTaskStyleTokens = staticCompositionLocalOf { AppUiStyle.MINIMAL_GALLERY.previewTokens }

private fun StylePalette.colorScheme(dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = tokens.accentColor,
    onPrimary = if (dark) background else Color.White,
    primaryContainer = lerp(surface, tokens.accentColor, if (dark) 0.19f else 0.12f),
    onPrimaryContainer = ink,
    secondary = lerp(ink, tokens.accentColor, 0.45f),
    onSecondary = if (dark) background else Color.White,
    secondaryContainer = lerp(surface, tokens.accentColor, 0.09f),
    onSecondaryContainer = ink,
    background = background,
    onBackground = ink,
    surface = surface,
    onSurface = ink,
    surfaceTint = tokens.accentColor,
    surfaceVariant = lerp(surface, ink, 0.07f),
    onSurfaceVariant = lerp(surface, ink, 0.72f),
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = lerp(surface, tokens.accentColor, 0.04f),
    surfaceContainerHigh = lerp(surface, tokens.accentColor, 0.07f),
    surfaceContainerHighest = lerp(surface, tokens.accentColor, 0.1f),
    outline = lerp(surface, ink, 0.42f),
    outlineVariant = lerp(surface, tokens.accentColor, 0.17f)
)

private val TaskTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.0).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

@Composable
fun TaskTheme(
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL_GALLERY,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val dark = darkTheme || uiStyle == AppUiStyle.CYBER_NOIR
    val palette = remember(uiStyle, dark) {
        if (dark) uiStyle.palette(true) else dayPalettes.getValue(uiStyle)
    }
    val colors = remember(palette) { palette.colorScheme(dark) }
    CompositionLocalProvider(LocalTaskStyleTokens provides palette.tokens) {
        MaterialTheme(colorScheme = colors, typography = TaskTypography, content = content)
    }
}
