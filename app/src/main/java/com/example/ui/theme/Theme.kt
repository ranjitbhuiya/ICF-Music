package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.AccentPreset
import com.example.model.AppThemeMode

private val IcfMusicShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun buildColorScheme(
    themeMode: AppThemeMode,
    accentPreset: AccentPreset,
    systemDark: Boolean
): Pair<ColorScheme, Boolean> {
    val isDark = when (themeMode) {
        AppThemeMode.OBSIDIAN_BLACK -> true
        AppThemeMode.MIDNIGHT_SLATE -> true
        AppThemeMode.CRISP_LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val (primary, secondary, primaryContainerDark, primaryContainerLight) = when (accentPreset) {
        AccentPreset.ROYAL_PURPLE -> Quad(
            RoyalPurple,
            RoyalPurpleLight,
            RoyalPurpleContainerDark,
            RoyalPurpleContainerLight
        )
        AccentPreset.ELECTRIC_BLUE -> Quad(
            ElectricBlue,
            CyanPulseLight,
            ElectricBlueContainerDark,
            ElectricBlueContainerLight
        )
        AccentPreset.CYAN_PULSE -> Quad(
            CyanPulse,
            ElectricBlueLight,
            CyanPulseContainerDark,
            CyanPulseContainerLight
        )
        AccentPreset.EMERALD_WAVE -> Quad(
            EmeraldWave,
            CyanPulseLight,
            EmeraldWaveContainerDark,
            EmeraldWaveContainerLight
        )
    }

    val scheme = if (isDark) {
        val isMidnight = themeMode == AppThemeMode.MIDNIGHT_SLATE
        darkColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainerDark,
            onPrimaryContainer = NavSelectedLavender,
            secondary = secondary,
            onSecondary = ObsidianBlack,
            secondaryContainer = if (isMidnight) MidnightSurfaceContainerHigh else ObsidianSurfaceContainerHigh,
            onSecondaryContainer = TextPrimaryWhite,
            tertiary = FavoriteHeartRed,
            onTertiary = Color.White,
            background = if (isMidnight) MidnightBackground else ObsidianBlack,
            onBackground = TextPrimaryWhite,
            surface = if (isMidnight) MidnightSurface else ObsidianSurface,
            onSurface = TextPrimaryWhite,
            surfaceVariant = if (isMidnight) MidnightSurfaceContainer else ObsidianSurfaceVariant,
            onSurfaceVariant = TextSecondarySlate,
            surfaceContainerLowest = if (isMidnight) MidnightBackground else ObsidianBlack,
            surfaceContainerLow = if (isMidnight) MidnightSurface else ObsidianSurface,
            surfaceContainer = if (isMidnight) MidnightSurfaceContainer else ObsidianSurfaceContainer,
            surfaceContainerHigh = if (isMidnight) MidnightSurfaceContainerHigh else ObsidianSurfaceContainerHigh,
            surfaceContainerHighest = if (isMidnight) Color(0xFF283956) else Color(0xFF28203D),
            outline = if (isMidnight) MidnightOutline else ObsidianOutline,
            outlineVariant = if (isMidnight) MidnightSurfaceContainerHigh else ObsidianOutlineVariant,
            error = ErrorCrimson,
            onError = Color.White,
            errorContainer = ErrorContainerDark,
            onErrorContainer = Color(0xFFFFDADA)
        )
    } else {
        lightColorScheme(
            primary = if (accentPreset == AccentPreset.ROYAL_PURPLE) RoyalPurpleDark else primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainerLight,
            onPrimaryContainer = CrispLightOnSurface,
            secondary = if (accentPreset == AccentPreset.ROYAL_PURPLE) RoyalPurple else ElectricBlueDark,
            onSecondary = Color.White,
            secondaryContainer = CrispLightSurfaceContainerHigh,
            onSecondaryContainer = CrispLightOnSurface,
            tertiary = FavoriteHeartRed,
            onTertiary = Color.White,
            background = CrispLightBackground,
            onBackground = CrispLightOnSurface,
            surface = CrispLightSurface,
            onSurface = CrispLightOnSurface,
            surfaceVariant = CrispLightSurfaceContainer,
            onSurfaceVariant = CrispLightOnSurfaceVariant,
            surfaceContainerLowest = CrispLightSurface,
            surfaceContainerLow = CrispLightBackground,
            surfaceContainer = CrispLightSurfaceContainer,
            surfaceContainerHigh = CrispLightSurfaceContainerHigh,
            surfaceContainerHighest = Color(0xFFD9D0EE),
            outline = CrispLightOutline,
            outlineVariant = Color(0xFFE2DAF2),
            error = Color(0xFFD32F2F),
            onError = Color.White
        )
    }

    return scheme to isDark
}

private data class Quad(
    val first: Color,
    val second: Color,
    val third: Color,
    val fourth: Color
)

private tailrec fun android.content.Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext?.findActivityOrNull()
    else -> null
}

@Composable
fun IcfMusicTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN_BLACK,
    accentPreset: AccentPreset = AccentPreset.ROYAL_PURPLE,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val (colorScheme, isDark) = buildColorScheme(themeMode, accentPreset, systemDark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(view, isDark) {
            runCatching {
                val window = view.context.findActivityOrNull()?.window
                if (window != null) {
                    val insetsController = WindowCompat.getInsetsController(window, view)
                    insetsController.isAppearanceLightStatusBars = !isDark
                    insetsController.isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = IcfMusicTypography,
        shapes = IcfMusicShapes,
        content = content
    )
}
