package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.heyjb.assistant.domain.model.AppThemeMode

private fun schemeFor(mode: AppThemeMode) = when (mode) {
    AppThemeMode.MIDNIGHT_NAVY -> darkColorScheme(
        primary = ElectricBlue,
        onPrimary = TextPrimary,
        primaryContainer = MidnightCardElevated,
        onPrimaryContainer = CyanGlow,
        secondary = CyberPurple,
        onSecondary = TextPrimary,
        secondaryContainer = ColorTokens.PurpleContainer,
        onSecondaryContainer = VioletSoft,
        tertiary = NeonCyan,
        onTertiary = MidnightVoid,
        background = MidnightVoid,
        onBackground = TextPrimary,
        surface = MidnightSurface,
        onSurface = TextPrimary,
        surfaceVariant = MidnightCard,
        onSurfaceVariant = TextSecondary,
        outline = OutlineSubtle,
        error = RoseError,
        onError = TextPrimary
    )
    AppThemeMode.OBSIDIAN_CYBER -> darkColorScheme(
        primary = NeonCyan,
        onPrimary = ObsidianVoid,
        primaryContainer = ObsidianCard,
        onPrimaryContainer = CyanGlow,
        secondary = ElectricBlue,
        onSecondary = TextPrimary,
        secondaryContainer = ObsidianCard,
        onSecondaryContainer = VioletSoft,
        tertiary = CyberPurple,
        onTertiary = TextPrimary,
        background = ObsidianVoid,
        onBackground = TextPrimary,
        surface = ObsidianSurface,
        onSurface = TextPrimary,
        surfaceVariant = ObsidianCard,
        onSurfaceVariant = TextSecondary,
        outline = OutlineSubtle,
        error = RoseError,
        onError = TextPrimary
    )
    AppThemeMode.DEEP_AURORA -> darkColorScheme(
        primary = CyberPurple,
        onPrimary = TextPrimary,
        primaryContainer = AuroraCard,
        onPrimaryContainer = VioletSoft,
        secondary = NeonCyan,
        onSecondary = AuroraVoid,
        secondaryContainer = AuroraCard,
        onSecondaryContainer = CyanGlow,
        tertiary = ElectricBlue,
        onTertiary = TextPrimary,
        background = AuroraVoid,
        onBackground = TextPrimary,
        surface = AuroraSurface,
        onSurface = TextPrimary,
        surfaceVariant = AuroraCard,
        onSurfaceVariant = TextSecondary,
        outline = OutlineSubtle,
        error = RoseError,
        onError = TextPrimary
    )
}

private object ColorTokens {
    val PurpleContainer = androidx.compose.ui.graphics.Color(0xFF261C4A)
}

@Composable
fun HeyJbTheme(
    themeMode: AppThemeMode = AppThemeMode.MIDNIGHT_NAVY,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = schemeFor(themeMode),
        typography = Typography,
        content = content
    )
}
