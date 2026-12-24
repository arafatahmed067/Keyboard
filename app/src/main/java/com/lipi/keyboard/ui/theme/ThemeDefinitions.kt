package com.lipi.keyboard.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class DesignStyle(val label: String, val tagline: String) {
    LIQUID_GLASS("Liquid Glass", "Refractive layered lens"),
    GLASSMORPHISM("Glassmorphism", "Frosted matte panes"),
    NEUMORPHISM("Neumorphism", "Soft extruded surface"),
    CLAYMORPHISM("Claymorphism", "Sculpted tactile caps")
}

enum class LipiPalette(
    val displayName: String,
    val isDark: Boolean,
    val accent: Color,
    val accentText: Color,
    val surfaceBase: Color,
    val surfaceAlt: Color,
    val keyBg: Color,
    val keyFnBg: Color,
    val keyText: Color,
    val keyHint: Color,
    val shadowDark: Color,
    val shadowLight: Color,
    val borderColor: Color
) {
    PORCELAIN(
        displayName = "Porcelain Mist",
        isDark = false,
        accent = Color(0xFF0D6E6E),
        accentText = Color(0xFFFFFFFF),
        surfaceBase = Color(0xFFE6EAF0),
        surfaceAlt = Color(0xFFDCE1E9),
        keyBg = Color(0xFFF4F6FA),
        keyFnBg = Color(0xFFD4DBE6),
        keyText = Color(0xFF0F172A),
        keyHint = Color(0xFF475569),
        shadowDark = Color(0x380F172A),
        shadowLight = Color(0xEBFFFFFF),
        borderColor = Color(0xB8FFFFFF)
    ),
    MIDNIGHT(
        displayName = "Midnight Slate",
        isDark = true,
        accent = Color(0xFF2DD4BF),
        accentText = Color(0xFF062825),
        surfaceBase = Color(0xFF182030),
        surfaceAlt = Color(0xFF111827),
        keyBg = Color(0xFF232E44),
        keyFnBg = Color(0xFF1B2436),
        keyText = Color(0xFFF1F5F9),
        keyHint = Color(0xFF94A3B8),
        shadowDark = Color(0xA6020612),
        shadowLight = Color(0x2494A3B8),
        borderColor = Color(0x24FFFFFF)
    ),
    EMERALD(
        displayName = "Padma Teal",
        isDark = true,
        accent = Color(0xFF34D399),
        accentText = Color(0xFF042F2E),
        surfaceBase = Color(0xFF123033),
        surfaceAlt = Color(0xFF0D2426),
        keyBg = Color(0xFF1A4044),
        keyFnBg = Color(0xFF133235),
        keyText = Color(0xFFECFDF5),
        keyHint = Color(0xFF86B5AE),
        shadowDark = Color(0x99021012),
        shadowLight = Color(0x245EEAD4),
        borderColor = Color(0x2EA7F3D0)
    ),
    TERRACOTTA(
        displayName = "Bengal Clay",
        isDark = false,
        accent = Color(0xFFB45309),
        accentText = Color(0xFFFFFFFF),
        surfaceBase = Color(0xFFEFE3D6),
        surfaceAlt = Color(0xFFE5D5C4),
        keyBg = Color(0xFFFAF2EA),
        keyFnBg = Color(0xFFDFCBB7),
        keyText = Color(0xFF2C1B12),
        keyHint = Color(0xFF75533E),
        shadowDark = Color(0x3D6E4428),
        shadowLight = Color(0xEBFFFCF8),
        borderColor = Color(0xADFFFFFF)
    ),
    INDIGO(
        displayName = "Monsoon Ink",
        isDark = true,
        accent = Color(0xFF60A5FA),
        accentText = Color(0xFF081B38),
        surfaceBase = Color(0xFF1D2440),
        surfaceAlt = Color(0xFF151B32),
        keyBg = Color(0xFF273056),
        keyFnBg = Color(0xFF1E2544),
        keyText = Color(0xFFEEF2FF),
        keyHint = Color(0xFFA5B4FC),
        shadowDark = Color(0xA8070A1A),
        shadowLight = Color(0x24A5B4FC),
        borderColor = Color(0x29C7D2FE)
    );

    val cornerRadiusForStyle: (DesignStyle) -> Dp
        get() = { style ->
            when (style) {
                DesignStyle.LIQUID_GLASS -> 13.dp
                DesignStyle.GLASSMORPHISM -> 10.dp
                DesignStyle.NEUMORPHISM -> 12.dp
                DesignStyle.CLAYMORPHISM -> 16.dp
            }
        }
}
