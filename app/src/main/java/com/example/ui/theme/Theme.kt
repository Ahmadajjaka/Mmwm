package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

val LocalSeasonalThemeSpec = staticCompositionLocalOf { SeasonalThemeSpec.None }

private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = IndigoContainerLight,
    onPrimaryContainer = IndigoPrimary,
    secondary = IndustrialOrange,
    onSecondary = Color.White,
    secondaryContainer = OrangeContainerLight,
    onSecondaryContainer = Color(0xFF9A3412),
    tertiary = SlateTeal,
    onTertiary = Color.White,
    tertiaryContainer = ProfitGreenContainerLight,
    onTertiaryContainer = Color(0xFF14532D),
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceContainerLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    error = LossRedLight,
    onError = Color.White,
    errorContainer = LossRedContainerLight,
    onErrorContainer = Color(0xFF991B1B)
)

private val DarkColorScheme = darkColorScheme(
    primary = IndigoPrimaryDark,
    onPrimary = Color(0xFF0B1120),
    primaryContainer = IndigoContainerDark,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = IndustrialOrangeDark,
    onSecondary = Color(0xFF431407),
    secondaryContainer = OrangeContainerDark,
    onSecondaryContainer = OrangeContainerLight,
    tertiary = SlateTealDark,
    onTertiary = Color(0xFF042F2E),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceContainerDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    error = LossRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = LossRedContainerDark,
    onErrorContainer = LossRedContainerLight
)

private val RamadanColorScheme = darkColorScheme(
    primary = RamadanGoldPrimary,
    onPrimary = RamadanOnPrimary,
    primaryContainer = RamadanGoldContainer,
    onPrimaryContainer = RamadanGoldSoft,
    secondary = RamadanGoldSoft,
    onSecondary = RamadanOnPrimary,
    secondaryContainer = RamadanNavyElevated,
    onSecondaryContainer = RamadanGoldSoft,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF042F2E),
    background = RamadanNavyBg,
    onBackground = RamadanOnSurface,
    surface = RamadanNavySurface,
    onSurface = RamadanOnSurface,
    surfaceVariant = RamadanNavyElevated,
    onSurfaceVariant = RamadanOnSurfaceVariant,
    outline = RamadanOutline,
    outlineVariant = RamadanOutline,
    error = LossRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = LossRedContainerDark,
    onErrorContainer = LossRedContainerLight
)

private val EidLightColorScheme = lightColorScheme(
    primary = EidEmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EidEmeraldContainerLight,
    onPrimaryContainer = EidEmeraldPrimary,
    secondary = EidGoldAccent,
    onSecondary = Color.White,
    secondaryContainer = EidGoldContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = EidEmeraldContainerLight,
    onTertiaryContainer = EidOnSurfaceLight,
    background = EidSurfaceLight,
    onBackground = EidOnSurfaceLight,
    surface = EidSurfaceContainerLight,
    onSurface = EidOnSurfaceLight,
    surfaceVariant = EidSurfaceVariantLight,
    onSurfaceVariant = EidOnSurfaceVariantLight,
    outline = EidOutlineLight,
    outlineVariant = EidOutlineLight,
    error = LossRedLight,
    onError = Color.White,
    errorContainer = LossRedContainerLight,
    onErrorContainer = Color(0xFF991B1B)
)

private val EidDarkColorScheme = darkColorScheme(
    primary = EidEmeraldPrimaryDark,
    onPrimary = Color(0xFF022C22),
    primaryContainer = EidEmeraldContainerDark,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = EidGoldAccentDark,
    onSecondary = Color(0xFF451A03),
    secondaryContainer = EidGoldContainerDark,
    onSecondaryContainer = EidGoldGreeting,
    tertiary = Color(0xFF6EE7B7),
    onTertiary = Color(0xFF022C22),
    background = EidSurfaceDark,
    onBackground = EidOnSurfaceDark,
    surface = EidSurfaceContainerDark,
    onSurface = EidOnSurfaceDark,
    surfaceVariant = EidSurfaceVariantDark,
    onSurfaceVariant = EidOnSurfaceVariantDark,
    outline = EidOutlineDark,
    outlineVariant = EidOutlineDark,
    error = LossRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = LossRedContainerDark,
    onErrorContainer = LossRedContainerLight
)

val MamoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MamoAccountingTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    seasonalThemeSpec: SeasonalThemeSpec = SeasonalThemeResolver.resolveCurrent(),
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when (seasonalThemeSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanColorScheme
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> if (isDark) EidDarkColorScheme else EidLightColorScheme
        SeasonalOccasion.NONE -> if (isDark) DarkColorScheme else LightColorScheme
    }

    val extendedColors = when (seasonalThemeSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanExtendedColors
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> if (isDark) EidDarkExtendedColors else EidLightExtendedColors
        SeasonalOccasion.NONE -> if (isDark) DarkExtendedColors else LightExtendedColors
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalMamoColors provides extendedColors,
        LocalSeasonalThemeSpec provides seasonalThemeSpec
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MamoTypography,
            shapes = MamoShapes,
            content = content
        )
    }
}
