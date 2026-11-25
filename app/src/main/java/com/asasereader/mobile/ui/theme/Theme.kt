package com.asasereader.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.asasereader.mobile.data.model.ThemeMode

// 桌面端 Apple Books 温润纸感配色
object AsaseColors {
    val LightBgPage = Color(0xFFFAF8F5)
    val LightBgCard = Color(0xFFFFFFFF)
    val LightBgInput = Color(0xFFF3F0EA)
    val LightBorder = Color(0xFFE2DDD6)
    val LightTextMain = Color(0xFF18191C)
    val LightTextMuted = Color(0xFF7C766D)
    val LightPrimary = Color(0xFFDF5C48)

    val DarkBgPage = Color(0xFF181716)
    val DarkBgCard = Color(0xFF242220)
    val DarkBgInput = Color(0xFF2B2825)
    val DarkBorder = Color(0xFF38332E)
    val DarkTextMain = Color(0xFFEDE8E1)
    val DarkTextMuted = Color(0xFF9E978E)
    val DarkPrimary = Color(0xFFFF7A50)
}

private val LightColorScheme = lightColorScheme(
    primary = AsaseColors.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE8E4),
    onPrimaryContainer = Color(0xFF6B2216),
    secondary = Color(0xFF7C766D),
    onSecondary = Color.White,
    secondaryContainer = AsaseColors.LightBgInput,
    onSecondaryContainer = AsaseColors.LightTextMain,
    background = AsaseColors.LightBgPage,
    onBackground = AsaseColors.LightTextMain,
    surface = AsaseColors.LightBgCard,
    onSurface = AsaseColors.LightTextMain,
    surfaceVariant = AsaseColors.LightBgInput,
    onSurfaceVariant = AsaseColors.LightTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AsaseColors.LightBgPage,
    surfaceContainer = Color(0xFFF5F2EC),
    surfaceContainerHigh = AsaseColors.LightBgInput,
    outline = AsaseColors.LightBorder,
    outlineVariant = Color(0xFFEBE6DF)
)

private val DarkColorScheme = darkColorScheme(
    primary = AsaseColors.DarkPrimary,
    onPrimary = Color(0xFF2B1209),
    primaryContainer = Color(0xFF4B2418),
    onPrimaryContainer = Color(0xFFFFD6C9),
    secondary = AsaseColors.DarkTextMuted,
    onSecondary = Color(0xFF1E1C1A),
    secondaryContainer = AsaseColors.DarkBgInput,
    onSecondaryContainer = AsaseColors.DarkTextMain,
    background = AsaseColors.DarkBgPage,
    onBackground = AsaseColors.DarkTextMain,
    surface = AsaseColors.DarkBgCard,
    onSurface = AsaseColors.DarkTextMain,
    surfaceVariant = AsaseColors.DarkBgInput,
    onSurfaceVariant = AsaseColors.DarkTextMuted,
    surfaceContainerLowest = Color(0xFF141312),
    surfaceContainerLow = AsaseColors.DarkBgPage,
    surfaceContainer = AsaseColors.DarkBgCard,
    surfaceContainerHigh = AsaseColors.DarkBgInput,
    outline = AsaseColors.DarkBorder,
    outlineVariant = Color(0xFF2E2A26)
)

@Composable
fun AsaseReaderTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography(),
        content = content
    )
}
