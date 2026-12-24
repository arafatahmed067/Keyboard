package com.lipi.keyboard.ui.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette

enum class KeyVisualKind {
    CHAR,
    FUNCTION,
    ACCENT
}

/**
 * Shared surface styling modifier ensuring Liquid Glass, Glassmorphism,
 * Neumorphism, and Claymorphism render authentically and consistently across
 * keycaps, mode switchers, suggestion chips, and emoji panel controls.
 */
fun Modifier.lipiSurface(
    designStyle: DesignStyle,
    palette: LipiPalette,
    kind: KeyVisualKind,
    pressed: Boolean = false,
    cornerRadiusOverride: Dp? = null
): Modifier {
    val cornerRadius = cornerRadiusOverride ?: palette.cornerRadiusForStyle(designStyle)
    val shape = RoundedCornerShape(cornerRadius)

    val backgroundBrush = when (designStyle) {
        DesignStyle.LIQUID_GLASS -> when (kind) {
            KeyVisualKind.ACCENT -> Brush.verticalGradient(
                listOf(palette.accent.copy(alpha = 0.96f), palette.accent.copy(alpha = 0.78f))
            )
            KeyVisualKind.FUNCTION -> Brush.verticalGradient(
                if (palette.isDark) listOf(Color(0x36FFFFFF), Color(0x16FFFFFF))
                else listOf(Color(0xCCF0F5FA), Color(0x99CBD5E1))
            )
            KeyVisualKind.CHAR -> Brush.verticalGradient(
                if (palette.isDark) listOf(Color(0x40FFFFFF), Color(0x1EFFFFFF))
                else listOf(Color(0xF0FFFFFF), Color(0xA6F1F5F9))
            )
        }
        DesignStyle.GLASSMORPHISM -> Brush.verticalGradient(
            when (kind) {
                KeyVisualKind.ACCENT -> listOf(palette.accent, palette.accent)
                KeyVisualKind.FUNCTION -> if (palette.isDark) listOf(Color(0x1CFFFFFF), Color(0x1CFFFFFF))
                    else listOf(Color(0x160F172A), Color(0x160F172A))
                KeyVisualKind.CHAR -> if (palette.isDark) listOf(Color(0x28FFFFFF), Color(0x28FFFFFF))
                    else listOf(Color(0xCCFFFFFF), Color(0xCCFFFFFF))
            }
        )
        DesignStyle.NEUMORPHISM -> {
            val base = when (kind) {
                KeyVisualKind.ACCENT -> palette.accent
                KeyVisualKind.FUNCTION -> palette.surfaceAlt
                KeyVisualKind.CHAR -> palette.surfaceBase
            }
            Brush.verticalGradient(listOf(base, base))
        }
        DesignStyle.CLAYMORPHISM -> {
            val base = when (kind) {
                KeyVisualKind.ACCENT -> palette.accent
                KeyVisualKind.FUNCTION -> palette.keyFnBg
                KeyVisualKind.CHAR -> palette.keyBg
            }
            Brush.verticalGradient(
                listOf(base.copy(alpha = 1f), base.copy(alpha = 0.92f))
            )
        }
    }

    val borderModifier = when (designStyle) {
        DesignStyle.LIQUID_GLASS -> Modifier.border(
            width = 1.dp,
            color = if (kind == KeyVisualKind.ACCENT) Color(0x70FFFFFF)
                else if (palette.isDark) Color(0x4AFFFFFF) else Color(0xF2FFFFFF),
            shape = shape
        )
        DesignStyle.GLASSMORPHISM -> Modifier.border(
            width = 1.dp,
            color = if (palette.isDark) Color(0x26FFFFFF) else Color(0xE0FFFFFF),
            shape = shape
        )
        DesignStyle.NEUMORPHISM, DesignStyle.CLAYMORPHISM -> Modifier
    }

    return this
        .drawBehind {
            val r = cornerRadius.toPx()
            when (designStyle) {
                DesignStyle.NEUMORPHISM -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = palette.shadowLight,
                            topLeft = Offset(-2.5.dp.toPx(), -2.5.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            color = palette.shadowDark,
                            topLeft = Offset(2.5.dp.toPx(), 2.5.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r)
                        )
                    } else {
                        drawRoundRect(
                            color = palette.shadowDark.copy(alpha = 0.35f),
                            topLeft = Offset(0.dp.toPx(), 1.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                }
                DesignStyle.CLAYMORPHISM -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = palette.shadowDark.copy(alpha = if (palette.isDark) 0.52f else 0.22f),
                            topLeft = Offset(0f, 3.5.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                }
                DesignStyle.LIQUID_GLASS -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = palette.shadowDark.copy(alpha = if (palette.isDark) 0.42f else 0.14f),
                            topLeft = Offset(0f, 2.5.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                }
                DesignStyle.GLASSMORPHISM -> Unit
            }
        }
        .clip(shape)
        .background(backgroundBrush)
        .drawWithContent {
            drawContent()
            // Style-specific specular rim or clay cushion bevel
            when (designStyle) {
                DesignStyle.LIQUID_GLASS -> {
                    val inset = 6.dp.toPx()
                    if (size.width > inset * 2) {
                        drawLine(
                            color = Color.White.copy(alpha = if (palette.isDark) 0.34f else 0.85f),
                            start = Offset(inset, 1.5.dp.toPx()),
                            end = Offset(size.width - inset, 1.5.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }
                }
                DesignStyle.CLAYMORPHISM -> {
                    // Subtle lower pillow shading + upper rim highlight
                    drawRect(
                        color = Color.Black.copy(alpha = if (palette.isDark) 0.22f else 0.08f),
                        topLeft = Offset(0f, size.height - 3.dp.toPx()),
                        size = Size(size.width, 3.dp.toPx())
                    )
                    drawRect(
                        color = Color.White.copy(alpha = if (palette.isDark) 0.12f else 0.45f),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, 2.5.dp.toPx())
                    )
                }
                DesignStyle.NEUMORPHISM, DesignStyle.GLASSMORPHISM -> Unit
            }
        }
        .then(borderModifier)
}

@Composable
fun KeycapSurface(
    label: String,
    hint: String? = null,
    accessibilityLabel: String = label,
    kind: KeyVisualKind = KeyVisualKind.CHAR,
    designStyle: DesignStyle,
    palette: LipiPalette,
    modifier: Modifier = Modifier,
    onTap: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "key_scale"
    )
    val textColor = if (kind == KeyVisualKind.ACCENT) palette.accentText else palette.keyText

    Box(
        modifier = modifier
            .scale(scale)
            .lipiSurface(designStyle = designStyle, palette = palette, kind = kind, pressed = pressed)
            .semantics {
                role = Role.Button
                contentDescription = accessibilityLabel
            }
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        val released = tryAwaitRelease()
                        pressed = false
                        if (released) onTap()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
            if (!hint.isNullOrEmpty()) {
                Text(
                    text = hint,
                    color = if (kind == KeyVisualKind.ACCENT) textColor.copy(alpha = 0.72f) else palette.keyHint,
                    fontSize = 8.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 3.dp)
                )
            }
            Text(
                text = label,
                color = textColor,
                fontSize = if (label.length > 2) 12.sp else 19.sp,
                fontWeight = if (kind == KeyVisualKind.ACCENT) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
