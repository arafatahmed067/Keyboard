package com.lipi.keyboard.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lipi.keyboard.R

/**
 * Slab-serif Arvo typeface used for Typewriter legends.
 * Android automatically falls back to Noto Sans Bengali for Unicode Bangla glyphs
 * so vowel signs (ি ী ু ূ ্) and conjuncts render cleanly without clipping.
 */
val TypewriterArvoFontFamily = FontFamily(
    Font(resId = R.font.arvo_regular, weight = FontWeight.Normal),
    Font(resId = R.font.arvo_regular, weight = FontWeight.Medium),
    Font(resId = R.font.arvo_bold, weight = FontWeight.SemiBold),
    Font(resId = R.font.arvo_bold, weight = FontWeight.Bold)
)

enum class DesignStyle(val label: String, val tagline: String) {
    LIQUID_GLASS("Liquid Glass", "Refractive layered lens"),
    GLASSMORPHISM("Glassmorphism", "Frosted matte panes"),
    NEUMORPHISM("Neumorphism", "Soft extruded surface"),
    CLAYMORPHISM("Claymorphism", "Sculpted tactile caps"),
    TYPEWRITER("Typewriter", "Machined chrome & steel levers")
}

/**
 * Resolved color tokens for DesignStyle.TYPEWRITER.
 * Inspired by The-habib/Typewriter (MIT License), tinted dynamically by
 * all 5 LipiPalette themes so every palette visibly shapes the deck,
 * chrome rims, steel levers, legends, active switch pill, and Backspace.
 */
data class TypewriterColors(
    val isDark: Boolean,
    val accent: Color,
    val accentInk: Color,
    val trayTop: Color,
    val trayMid: Color,
    val trayBottom: Color,
    val trayWellShadow: Color,
    val barBg: Color,
    val barActiveChip: Color,
    val barDivider: Color,
    val rodBase: Color,
    val rodLight: Color,
    val rodDark: Color,
    val rodTip: Color,
    val stemColor: Color,
    val slotDark: Color,
    val slotRimLight: Color,
    val chromeBright: Color,
    val chromeMid: Color,
    val chromeDark: Color,
    val moatGap: Color,
    val cupWallTop: Color,
    val cupWallBottom: Color,
    val faceTop: Color,
    val faceMid: Color,
    val faceBottom: Color,
    val facePressedTop: Color,
    val facePressedBottom: Color,
    val fnFaceTop: Color,
    val fnFaceBottom: Color,
    val backspaceTop: Color,
    val backspaceMid: Color,
    val backspaceBottom: Color,
    val backspacePressedTop: Color,
    val backspacePressedBottom: Color,
    val backspaceIconCore: Color,
    val backspaceIconBevel: Color,
    val inkPrimary: Color,
    val inkPressed: Color,
    val inkHint: Color,
    val backspaceInk: Color,
    val shadowColor: Color,
    val popupBg: Color,
    val popupBorder: Color
)

object TypewriterTheme {
    private val cache = HashMap<LipiPalette, TypewriterColors>(LipiPalette.entries.size)

    fun forPalette(palette: LipiPalette): TypewriterColors =
        cache.getOrPut(palette) { buildForPalette(palette) }

    private fun buildForPalette(p: LipiPalette): TypewriterColors {
        return if (!p.isDark) {
            // Light enamel deck tinted gently with the selected palette (Porcelain vs Bengal Clay)
            val deckTop = lerp(Color(0xFFF0F2F6), p.surfaceBase, 0.55f)
            val deckMid = lerp(Color(0xFFE3E6EC), p.surfaceBase, 0.65f)
            val deckBot = lerp(Color(0xFFD6DAE3), p.surfaceAlt, 0.72f)
            val rimTint = lerp(Color(0xFFC2C7D2), p.accent, 0.14f)
            val rodTint = lerp(Color(0xFF7B818E), p.surfaceAlt, 0.25f)
            val faceTop = lerp(Color(0xFFF6F7FA), p.keyBg, 0.68f)
            val faceMid = lerp(Color(0xFFECEEF3), p.keyBg, 0.52f)
            val faceBot = lerp(Color(0xFFDCE0E8), p.keyFnBg, 0.48f)
            val bsBase = if (p == LipiPalette.TERRACOTTA) Color(0xFFB3261E) else Color(0xFFC41E3A)
            val bsTop = lerp(bsBase, Color(0xFF6B0B16), 0.36f)
            val bsBot = lerp(bsBase, p.accent, 0.10f)

            TypewriterColors(
                isDark = false,
                accent = p.accent,
                accentInk = p.accentText,
                trayTop = deckTop,
                trayMid = deckMid,
                trayBottom = deckBot,
                trayWellShadow = lerp(Color(0x28161920), p.shadowDark, 0.32f),
                barBg = deckTop,
                barActiveChip = p.accent,
                barDivider = lerp(Color(0x22181B22), p.accent, 0.18f),
                rodBase = rodTint,
                rodLight = lerp(Color(0xFFE4E7EE), p.shadowLight, 0.4f),
                rodDark = lerp(Color(0xFF3E434E), p.keyText, 0.22f),
                rodTip = lerp(Color(0xFF282C34), p.keyText, 0.32f),
                stemColor = lerp(Color(0xFF565B66), p.keyHint, 0.25f),
                slotDark = lerp(Color(0xFF14171D), p.keyText, 0.18f),
                slotRimLight = lerp(Color(0xCCFFFFFF), p.keyBg, 0.45f),
                chromeBright = Color(0xFFFFFFFF),
                chromeMid = rimTint,
                chromeDark = lerp(Color(0xFF353A45), p.keyText, 0.25f),
                moatGap = lerp(Color(0xFF222630), p.keyText, 0.22f),
                cupWallTop = lerp(Color(0xFF656A76), p.keyHint, 0.22f),
                cupWallBottom = lerp(Color(0xFFD0D4DE), p.keyBg, 0.35f),
                faceTop = faceTop,
                faceMid = faceMid,
                faceBottom = faceBot,
                facePressedTop = lerp(faceBot, p.keyText, 0.18f),
                facePressedBottom = lerp(faceMid, p.keyText, 0.10f),
                fnFaceTop = lerp(p.keyFnBg, Color.White, 0.38f),
                fnFaceBottom = lerp(p.keyFnBg, p.surfaceAlt, 0.35f),
                backspaceTop = bsTop,
                backspaceMid = bsBase,
                backspaceBottom = bsBot,
                backspacePressedTop = lerp(bsTop, Color.Black, 0.28f),
                backspacePressedBottom = bsTop,
                backspaceIconCore = Color(0xFFFFF5F6),
                backspaceIconBevel = Color(0xFF520812),
                inkPrimary = lerp(Color(0xFF1C2026), p.keyText, 0.58f),
                inkPressed = p.keyText,
                inkHint = lerp(p.keyHint, p.accent, 0.20f),
                backspaceInk = Color(0xFFFFF5F6),
                shadowColor = lerp(Color(0x5A12151B), p.shadowDark, 0.40f),
                popupBg = lerp(Color(0xFFFFFFFF), p.keyBg, 0.45f),
                popupBorder = lerp(rimTint, p.accent, 0.40f)
            )
        } else {
            // Dark anodized aluminum deck tinted distinctly by Midnight / Emerald / Indigo
            val deckTop = lerp(Color(0xFF1E222A), p.surfaceBase, 0.72f)
            val deckMid = lerp(Color(0xFF141820), p.surfaceAlt, 0.78f)
            val deckBot = lerp(Color(0xFF0C0F14), p.surfaceAlt, 0.85f)
            val rimTint = lerp(Color(0xFF949BA8), p.accent, 0.28f)
            val rodTint = lerp(Color(0xFF4F5765), p.surfaceBase, 0.35f)
            val faceTop = lerp(Color(0xFF2E333E), p.keyBg, 0.75f)
            val faceMid = lerp(Color(0xFF20252E), p.keyBg, 0.65f)
            val faceBot = lerp(Color(0xFF151920), p.surfaceAlt, 0.72f)
            val bsBase = lerp(Color(0xFFBA1A34), p.accent, 0.10f)
            val bsTop = lerp(bsBase, Color(0xFF5A0815), 0.40f)
            val bsBot = lerp(bsBase, Color(0xFF7E1122), 0.30f)

            TypewriterColors(
                isDark = true,
                accent = p.accent,
                accentInk = p.accentText,
                trayTop = deckTop,
                trayMid = deckMid,
                trayBottom = deckBot,
                trayWellShadow = Color(0x88000000),
                barBg = deckTop,
                barActiveChip = p.accent,
                barDivider = Color.White.copy(alpha = 0.14f),
                rodBase = rodTint,
                rodLight = lerp(Color(0xFFD0D6E2), p.accent, 0.24f),
                rodDark = lerp(Color(0xFF171A22), p.surfaceAlt, 0.6f),
                rodTip = Color(0xFF090B0F),
                stemColor = lerp(Color(0xFF3E4450), p.keyFnBg, 0.45f),
                slotDark = Color(0xFF030407),
                slotRimLight = lerp(Color(0x7098A2B4), p.accent, 0.25f),
                chromeBright = lerp(Color(0xFFF4F7FC), p.accent, 0.14f),
                chromeMid = rimTint,
                chromeDark = lerp(Color(0xFF1E222B), p.surfaceAlt, 0.60f),
                moatGap = Color(0xFF090B10),
                cupWallTop = Color(0xFF101319),
                cupWallBottom = lerp(Color(0xFF525A68), p.accent, 0.18f),
                faceTop = faceTop,
                faceMid = faceMid,
                faceBottom = faceBot,
                facePressedTop = lerp(faceBot, Color.Black, 0.35f),
                facePressedBottom = faceMid,
                fnFaceTop = lerp(p.keyFnBg, Color.White, 0.08f),
                fnFaceBottom = lerp(p.surfaceAlt, Color.Black, 0.16f),
                backspaceTop = bsTop,
                backspaceMid = bsBase,
                backspaceBottom = bsBot,
                backspacePressedTop = lerp(bsTop, Color.Black, 0.30f),
                backspacePressedBottom = bsTop,
                backspaceIconCore = Color(0xFFFFF0F2),
                backspaceIconBevel = Color(0xFF4A050F),
                inkPrimary = p.keyText,
                inkPressed = lerp(p.keyText, p.accent, 0.18f),
                inkHint = lerp(p.keyHint, Color.White, 0.22f),
                backspaceInk = Color(0xFFFFF2F4),
                shadowColor = Color(0xAD000000),
                popupBg = lerp(p.keyBg, p.surfaceBase, 0.4f),
                popupBorder = p.accent.copy(alpha = 0.78f)
            )
        }
    }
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
                DesignStyle.TYPEWRITER -> 24.dp
            }
        }
}
