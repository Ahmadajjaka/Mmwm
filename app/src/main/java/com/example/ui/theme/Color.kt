package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand & Hardware Store Palette (Royal Electric Blue + Ink Navy + Vibrant Hardware Orange)
val IndigoPrimary = Color(0xFF0A35E8)
val IndigoPrimaryDark = Color(0xFF5B82FF)
val IndigoContainerLight = Color(0xFFEAF0FF)
val IndigoContainerDark = Color(0xFF13266B)

val IndustrialOrange = Color(0xFFFF6A1A)
val IndustrialOrangeDark = Color(0xFFFF8642)
val OrangeContainerLight = Color(0xFFFFF0E8)
val OrangeContainerDark = Color(0xFF5E2004)

val SlateTeal = Color(0xFF1D4DFF)
val SlateTealDark = Color(0xFF82A2FF)

val LimeActionGreen = Color(0xFF22C55E)
val ForestActionGreen = Color(0xFF0728B8)
val AmberActionOrange = Color(0xFFFF6A1A)
val MintBannerBg = Color(0xFFEAF0FF)

// Royal Blue Canvas + Crisp Architectural White Cards (Unified Brand Identity)
val DarkPetrolCanvas = Color(0xFF081B66)
val DarkPetrolCanvasEnd = Color(0xFF0A35E8)
val DarkPetrolElevated = Color(0xFF112980)
val DarkPetrolBorder = Color(0xFF2846B8)
val DarkBottomNavBg = Color(0xFF071242)
val SoftMintSheet = Color(0xFFFCFCFD)
val VibrantEmerald = Color(0xFF335CFF)
val DeepEmeraldAction = Color(0xFF16A34A)
val HeroOrangeCta = Color(0xFFFF6A1A)

// Royal Electric Blue Hero Surfaces
val DeepForestHeroStart = Color(0xFF081B66)
val DeepForestHeroEnd = Color(0xFF0A35E8)

// Executive Financial Command Center Tokens (Charcoal-Black & Metallic Gold)
val ExecutiveCharcoal = Color(0xFF0D0F14)
val ExecutiveCharcoalElevated = Color(0xFF171B24)
val ExecutiveGold = Color(0xFFD4AF37)
val ExecutiveGoldSoft = Color(0xFFF3E2A9)
val ExecutiveGoldDeep = Color(0xFFB5882A)
val ExecutiveNavy = Color(0xFF081B66)

val SurfaceLight = Color(0xFFFCFCFD)
val SurfaceContainerLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEEF2FF)
val OnSurfaceLight = Color(0xFF12183A)
val OnSurfaceVariantLight = Color(0xFF525B7A)
val OutlineLight = Color(0xFFD5DDF5)

val SurfaceDark = Color(0xFF070D22)
val SurfaceContainerDark = Color(0xFF0D1638)
val SurfaceVariantDark = Color(0xFF152254)
val OnSurfaceDark = Color(0xFFF4F7FF)
val OnSurfaceVariantDark = Color(0xFFB3C0EB)
val OutlineDark = Color(0xFF253775)

// Financial Semantic Colors (Preserved for clear accounting profit/loss separation)
val ProfitGreenLight = Color(0xFF16A34A)
val ProfitGreenContainerLight = Color(0xFFDCFCE7)
val ProfitGreenDark = Color(0xFF4ADE80)
val ProfitGreenContainerDark = Color(0xFF14532D)

val LossRedLight = Color(0xFFC53030)
val LossRedContainerLight = Color(0xFFFDE8E8)
val LossRedDark = Color(0xFFF87171)
val LossRedContainerDark = Color(0xFF7F1D1D)

val WarningAmberLight = Color(0xFFD97706)
val WarningAmberContainerLight = Color(0xFFFEF3C7)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberContainerDark = Color(0xFF78350F)

@Immutable
data class MamoExtendedColors(
    val profit: Color,
    val profitContainer: Color,
    val loss: Color,
    val lossContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val brandIndigo: Color,
    val brandOrange: Color,
    val cardBorder: Color,
    val limeGreen: Color,
    val forestGreen: Color,
    val amberTile: Color,
    val mintBanner: Color,
    val darkCanvasStart: Color = DarkPetrolCanvas,
    val darkCanvasEnd: Color = DarkPetrolCanvasEnd,
    val darkElevated: Color = DarkPetrolElevated,
    val darkBorder: Color = DarkPetrolBorder,
    val softSheetBg: Color = SoftMintSheet,
    val bottomNavBg: Color = DarkBottomNavBg
)

val LightExtendedColors = MamoExtendedColors(
    profit = ProfitGreenLight,
    profitContainer = ProfitGreenContainerLight,
    loss = LossRedLight,
    lossContainer = LossRedContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    brandIndigo = IndigoPrimary,
    brandOrange = IndustrialOrange,
    cardBorder = OutlineLight,
    limeGreen = LimeActionGreen,
    forestGreen = ForestActionGreen,
    amberTile = AmberActionOrange,
    mintBanner = MintBannerBg,
    darkCanvasStart = DarkPetrolCanvas,
    darkCanvasEnd = DarkPetrolCanvasEnd,
    darkElevated = DarkPetrolElevated,
    darkBorder = DarkPetrolBorder,
    softSheetBg = SoftMintSheet,
    bottomNavBg = DarkBottomNavBg
)

val DarkExtendedColors = MamoExtendedColors(
    profit = ProfitGreenDark,
    profitContainer = ProfitGreenContainerDark,
    loss = LossRedDark,
    lossContainer = LossRedContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    brandIndigo = IndigoPrimaryDark,
    brandOrange = IndustrialOrangeDark,
    cardBorder = OutlineDark,
    limeGreen = Color(0xFF22C55E),
    forestGreen = IndigoPrimaryDark,
    amberTile = IndustrialOrangeDark,
    mintBanner = Color(0xFF101D4F),
    darkCanvasStart = DarkPetrolCanvas,
    darkCanvasEnd = DarkPetrolCanvasEnd,
    darkElevated = DarkPetrolElevated,
    darkBorder = DarkPetrolBorder,
    softSheetBg = SurfaceDark,
    bottomNavBg = DarkBottomNavBg
)

// Seasonal Theme: Ramadan (Deep Night Navy & Metallic Gold)
val RamadanNavyBg = Color(0xFF091322)
val RamadanNavySurface = Color(0xFF101E33)
val RamadanNavyElevated = Color(0xFF172945)
val RamadanTopBarBg = Color(0xFF0B192E)
val RamadanGoldPrimary = Color(0xFFE5B94C)
val RamadanGoldSoft = Color(0xFFF7DC88)
val RamadanGoldContainer = Color(0xFF332609)
val RamadanOnPrimary = Color(0xFF181102)
val RamadanOnSurface = Color(0xFFF8FAFC)
val RamadanOnSurfaceVariant = Color(0xFFCBD5E1)
val RamadanOutline = Color(0xFF2B4162)

val RamadanExtendedColors = MamoExtendedColors(
    profit = Color(0xFF4ADE80),
    profitContainer = Color(0xFF113526),
    loss = Color(0xFFF87171),
    lossContainer = Color(0xFF45121B),
    warning = RamadanGoldPrimary,
    warningContainer = RamadanGoldContainer,
    brandIndigo = RamadanGoldSoft,
    brandOrange = Color(0xFFF59E0B),
    cardBorder = RamadanOutline,
    limeGreen = Color(0xFF4ADE80),
    forestGreen = Color(0xFF16A34A),
    amberTile = RamadanGoldPrimary,
    mintBanner = Color(0xFF13263E),
    darkCanvasStart = RamadanNavyBg,
    darkCanvasEnd = RamadanNavySurface,
    darkElevated = RamadanNavyElevated,
    darkBorder = RamadanOutline,
    softSheetBg = RamadanNavySurface,
    bottomNavBg = Color(0xFF070F1C)
)

// Seasonal Theme: Eid al-Fitr & Eid al-Adha (Festive Emerald Green & Warm Gold)
val EidEmeraldPrimary = Color(0xFF065F46)
val EidEmeraldPrimaryDark = Color(0xFF34D399)
val EidEmeraldContainerLight = Color(0xFFD1FAE5)
val EidEmeraldContainerDark = Color(0xFF064E3B)
val EidGoldAccent = Color(0xFFD97706)
val EidGoldAccentDark = Color(0xFFFCD34D)
val EidGoldContainerLight = Color(0xFFFEF3C7)
val EidGoldContainerDark = Color(0xFF78350F)
val EidTopBarBg = Color(0xFF064E3B)
val EidGoldGreeting = Color(0xFFFDE68A)

val EidSurfaceLight = Color(0xFFF1FBF6)
val EidSurfaceContainerLight = Color(0xFFFFFFFF)
val EidSurfaceVariantLight = Color(0xFFE1F5EB)
val EidOnSurfaceLight = Color(0xFF062C20)
val EidOnSurfaceVariantLight = Color(0xFF355E4E)
val EidOutlineLight = Color(0xFFB6DEC9)

val EidSurfaceDark = Color(0xFF051B14)
val EidSurfaceContainerDark = Color(0xFF0A291F)
val EidSurfaceVariantDark = Color(0xFF11382B)
val EidOnSurfaceDark = Color(0xFFECFDF5)
val EidOnSurfaceVariantDark = Color(0xFFA7F3D0)
val EidOutlineDark = Color(0xFF1F5342)

val EidLightExtendedColors = MamoExtendedColors(
    profit = Color(0xFF059669),
    profitContainer = EidEmeraldContainerLight,
    loss = LossRedLight,
    lossContainer = LossRedContainerLight,
    warning = EidGoldAccent,
    warningContainer = EidGoldContainerLight,
    brandIndigo = EidEmeraldPrimary,
    brandOrange = EidGoldAccent,
    cardBorder = EidOutlineLight,
    limeGreen = Color(0xFF10B981),
    forestGreen = EidEmeraldPrimary,
    amberTile = Color(0xFFF59E0B),
    mintBanner = EidSurfaceVariantLight,
    darkCanvasStart = EidTopBarBg,
    darkCanvasEnd = EidEmeraldPrimary,
    darkElevated = Color(0xFF095742),
    darkBorder = Color(0xFF10B981),
    softSheetBg = EidSurfaceLight,
    bottomNavBg = Color(0xFF043D2E)
)

val EidDarkExtendedColors = MamoExtendedColors(
    profit = EidEmeraldPrimaryDark,
    profitContainer = EidEmeraldContainerDark,
    loss = LossRedDark,
    lossContainer = LossRedContainerDark,
    warning = EidGoldAccentDark,
    warningContainer = EidGoldContainerDark,
    brandIndigo = EidEmeraldPrimaryDark,
    brandOrange = EidGoldAccentDark,
    cardBorder = EidOutlineDark,
    limeGreen = Color(0xFF10B981),
    forestGreen = Color(0xFF059669),
    amberTile = EidGoldAccent,
    mintBanner = EidSurfaceVariantDark,
    darkCanvasStart = EidTopBarBg,
    darkCanvasEnd = EidEmeraldPrimary,
    darkElevated = Color(0xFF095742),
    darkBorder = Color(0xFF10B981),
    softSheetBg = EidSurfaceLight,
    bottomNavBg = Color(0xFF043D2E)
)

val LocalMamoColors = staticCompositionLocalOf { LightExtendedColors }
