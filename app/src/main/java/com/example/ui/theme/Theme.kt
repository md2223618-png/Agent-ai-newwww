package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.AgentMood
import com.example.model.AppLanguage
import com.example.model.AppThemeStyle

data class AgentExtendedColors(
    val accent: Color,
    val accentSecondary: Color,
    val background: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val textMuted: Color,
    val success: Color,
    val isAmoled: Boolean
)

val LocalAgentColors = staticCompositionLocalOf {
    AgentExtendedColors(
        accent = CyanIris,
        accentSecondary = IndigoNeural,
        background = AmoledBg,
        surfaceGlass = AmoledSurface,
        surfaceElevated = AmoledSurfaceElevated,
        hairline = HairlineBorder,
        hairlineStrong = HairlineBorderStrong,
        textMuted = TextMuted,
        success = SuccessMint,
        isAmoled = true
    )
}

@Composable
fun AgentAITheme(
    activeMood: AgentMood = AgentMood.GF_ARIA,
    themeStyle: AppThemeStyle = AppThemeStyle.AMOLED_BLACK,
    appLanguage: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val isAmoled = themeStyle == AppThemeStyle.AMOLED_BLACK
    val bg = if (isAmoled) AmoledBg else ObsidianBg
    val surf = if (isAmoled) AmoledSurface else ObsidianSurface
    val surfElev = if (isAmoled) AmoledSurfaceElevated else ObsidianSurfaceElevated
    val surfHigh = if (isAmoled) AmoledSurfaceHigh else ObsidianSurfaceHigh

    val accent = when (activeMood) {
        AgentMood.GF_ARIA -> RoseQuartz
        AgentMood.PRO_JARVIS -> CyanIris
        AgentMood.BESTIE_CHILL -> AmberWarm
        AgentMood.CYBER_CODER -> VioletCyber
        AgentMood.ZEN_MENTOR -> EmeraldZen
    }
    val secondaryAccent = when (activeMood) {
        AgentMood.GF_ARIA -> VioletCyber
        AgentMood.PRO_JARVIS -> IndigoNeural
        AgentMood.BESTIE_CHILL -> RoseQuartz
        AgentMood.CYBER_CODER -> CyanIris
        AgentMood.ZEN_MENTOR -> CyanIris
    }

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = bg,
        primaryContainer = accent.copy(alpha = 0.16f),
        onPrimaryContainer = TextPrimary,
        secondary = secondaryAccent,
        onSecondary = bg,
        secondaryContainer = surfElev,
        onSecondaryContainer = TextPrimary,
        tertiary = CyanIris,
        background = bg,
        onBackground = TextPrimary,
        surface = surf,
        onSurface = TextPrimary,
        surfaceVariant = surfElev,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surf,
        surfaceContainer = surfElev,
        surfaceContainerHigh = surfHigh,
        outline = HairlineBorderStrong,
        outlineVariant = HairlineBorder,
        error = ErrorCrimson,
        onError = bg
    )

    val extended = AgentExtendedColors(
        accent = accent,
        accentSecondary = secondaryAccent,
        background = bg,
        surfaceGlass = surf,
        surfaceElevated = surfElev,
        hairline = HairlineBorder,
        hairlineStrong = HairlineBorderStrong,
        textMuted = TextMuted,
        success = SuccessMint,
        isAmoled = isAmoled
    )

    CompositionLocalProvider(
        LocalAgentColors provides extended,
        LocalAppStrings provides AppStrings.forLanguage(appLanguage)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AgentTypography,
            content = content
        )
    }
}
