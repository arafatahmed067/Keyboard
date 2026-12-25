package com.lipi.keyboard.ui.keyboard

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.lipi.keyboard.ui.theme.TypewriterColors
import kotlin.math.abs
import kotlin.math.max

/**
 * Refined mechanical undercarriage for DesignStyle.TYPEWRITER.
 *
 * Key craft upgrades:
 * - Vertical rods, slots, cavity, and springs are deliberately faint and calm so
 *   they add texture without competing with the letters.
 * - ALL undercarriage geometry is clipped strictly inside the keybed area above
 *   the bottom row margin and `bottomInsetPx` — zero leftover rod ends appear
 *   under the bottom row, and the system navigation bar area is a plain
 *   continuation of the keyboard background.
 * - Zero allocations per frame: animated getters are read solely in `onDrawBehind`.
 */
@Composable
fun TypewriterTrayBackground(
    colors: TypewriterColors,
    pressedColumnState: () -> Float?,
    dipState: () -> Float,
    spaceDipState: () -> Float,
    topChromeHeightDp: Float = 45f,
    bottomInsetPx: Float = 0f,
    bottomBreathingDp: Float = 8f,
    showSlots: Boolean = true,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            if (w <= 4f || h <= 4f) {
                return@drawWithCache onDrawBehind {}
            }

            val u = w / 1320f
            val topBarPx = topChromeHeightDp.dp.toPx()
            val bottomClearPx = bottomInsetPx.coerceAtLeast(0f) + bottomBreathingDp.dp.toPx()
            // Keep undercarriage strictly above the empty area under the bottom row
            val keybedBottomY = (h - bottomClearPx - 14.dp.toPx()).coerceAtLeast(topBarPx + 36f)
            val keybedTopY = topBarPx + 6.dp.toPx()

            // Calm background fill continuing cleanly all the way behind Android system buttons
            val bgSplitY = ((h - bottomInsetPx.coerceAtLeast(0f)) / h).coerceIn(0.45f, 1f)
            val trayBrush = Brush.verticalGradient(
                0f to colors.trayTop,
                bgSplitY * 0.68f to colors.trayMid,
                bgSplitY to colors.trayBottom,
                1f to colors.trayBottom
            )
            val softboxBrush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (colors.isDark) 0.032f else 0.18f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, (keybedTopY + keybedBottomY) * 0.42f),
                radius = w * 0.65f
            )

            // 10 faint, slim vertical rods centered under the key columns
            val slotCount = 10
            val sideInset = 6.dp.toPx()
            val colWidth = (w - sideInset * 2f) / slotCount.toFloat()
            val slotTopY = keybedTopY + 2.dp.toPx()
            val slotH = 12.dp.toPx()
            val slotW = 3.2.dp.toPx()
            val barW = 2.0.dp.toPx()
            val rodBottomLimit = (keybedBottomY - 10.dp.toPx()).coerceAtLeast(slotTopY + 12f)

            val slotXs = FloatArray(slotCount) { i -> sideInset + (i + 0.5f) * colWidth }
            val rodFractions = FloatArray(slotCount) { i -> (i + 0.5f) / slotCount.toFloat() }

            val rodAlphaScale = if (colors.isDark) 0.22f else 0.18f
            val rodBrushes = Array(slotCount) { i ->
                val left = slotXs[i] - barW * 0.5f
                Brush.horizontalGradient(
                    0f to colors.rodDark.copy(alpha = rodAlphaScale),
                    0.45f to colors.rodBase.copy(alpha = rodAlphaScale * 0.85f),
                    0.7f to colors.rodLight.copy(alpha = rodAlphaScale * 0.72f),
                    1f to colors.rodDark.copy(alpha = rodAlphaScale * 0.8f),
                    startX = left,
                    endX = left + barW
                )
            }

            // Very faint recessed slot pockets at top edge (never competing with letters)
            val slotBrush = Brush.verticalGradient(
                0f to colors.slotDark.copy(alpha = if (colors.isDark) 0.26f else 0.14f),
                1f to Color.Transparent,
                startY = slotTopY,
                endY = slotTopY + slotH
            )

            // Subtle twin helical spacebar springs positioned directly behind the bottom row
            val springLeftX = w * 0.36f
            val springRightX = w * 0.64f
            val springSpan = 20.dp.toPx()
            val springBaseTopY = (rodBottomLimit - springSpan - 4.dp.toPx()).coerceAtLeast(keybedTopY)
            val coilRadius = 2.8.dp.toPx()
            val leftSpringPath = buildSpringPath(springLeftX, springBaseTopY, springSpan, coilRadius)
            val rightSpringPath = buildSpringPath(springRightX, springBaseTopY, springSpan, coilRadius)
            val springColor = colors.rodBase.copy(alpha = if (colors.isDark) 0.16f else 0.14f)
            val crossBarColor = colors.rodBase.copy(alpha = if (colors.isDark) 0.14f else 0.12f)

            val slotCorner = CornerRadius(slotW * 0.5f, slotW * 0.5f)
            val rodCorner = CornerRadius(barW * 0.5f, barW * 0.5f)
            val cavityCorner = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            val cavityH = max(24f, keybedBottomY - keybedTopY)
            val springStroke = Stroke(
                width = max(0.8f, 1.0.dp.toPx()),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            val wellColor = colors.trayWellShadow.copy(alpha = if (colors.isDark) 0.22f else 0.08f)
            val dividerY = topBarPx
            val dividerInset = 10.dp.toPx()
            val hairlineWidth = max(0.75f, 0.8.dp.toPx())

            onDrawBehind {
                // 1. Seamless deck background filling behind keys AND system nav buttons
                drawRect(
                    brush = trayBrush,
                    topLeft = Offset.Zero,
                    size = Size(w, h)
                )
                drawCircle(
                    brush = softboxBrush,
                    radius = w * 0.65f,
                    center = Offset(w * 0.5f, (keybedTopY + keybedBottomY) * 0.42f)
                )
                // Delicate top highlight line (no harsh outer rounded border)
                drawLine(
                    color = colors.chromeBright.copy(alpha = if (colors.isDark) 0.09f else 0.48f),
                    start = Offset.Zero,
                    end = Offset(w, 0f),
                    strokeWidth = hairlineWidth
                )
                // Soft top-bar separator aligned with key margins
                drawLine(
                    color = colors.barDivider,
                    start = Offset(dividerInset, dividerY),
                    end = Offset(w - dividerInset, dividerY),
                    strokeWidth = hairlineWidth
                )

                if (!showSlots) return@onDrawBehind

                // 2. Clip ALL tray well / rod / spring drawing strictly above the bottom empty zone
                clipRect(
                    left = 0f,
                    top = topBarPx,
                    right = w,
                    bottom = keybedBottomY
                ) {
                    // Very subtle recessed tray bed
                    drawRoundRect(
                        color = wellColor,
                        topLeft = Offset(sideInset, keybedTopY),
                        size = Size(w - sideInset * 2f, cavityH),
                        cornerRadius = cavityCorner
                    )

                    val pressedCol = pressedColumnState()
                    val dip = dipState()
                    val spaceDip = spaceDipState()

                    // 3. Faint steel rods behind columns (fade smoothly — zero protruding ends)
                    for (i in 0 until slotCount) {
                        val cx = slotXs[i]
                        val dist = if (pressedCol != null) abs(rodFractions[i] - pressedCol) else 1f
                        val kick = if (dist < 0.095f) (1f - dist / 0.095f).coerceIn(0f, 1f) * dip else 0f

                        drawRoundRect(
                            brush = slotBrush,
                            topLeft = Offset(cx - slotW * 0.5f, slotTopY),
                            size = Size(slotW, slotH),
                            cornerRadius = slotCorner
                        )

                        val rodLeft = cx - barW * 0.5f
                        val rodTop = slotTopY + 2.dp.toPx() + kick * 10f * u
                        val rodHeight = max(8f, rodBottomLimit - rodTop)
                        drawRoundRect(
                            brush = rodBrushes[i],
                            topLeft = Offset(rodLeft, rodTop),
                            size = Size(barW, rodHeight),
                            cornerRadius = rodCorner
                        )
                    }

                    // 4. Faint stabilizer crossbar & springs tucked safely inside the bottom keybed
                    val compressOffset = spaceDip * 2.dp.toPx()
                    drawPath(
                        path = leftSpringPath,
                        color = springColor,
                        style = springStroke
                    )
                    drawPath(
                        path = rightSpringPath,
                        color = springColor,
                        style = springStroke
                    )
                    drawRoundRect(
                        color = crossBarColor,
                        topLeft = Offset(w * 0.31f, (rodBottomLimit - 6.dp.toPx()) + compressOffset),
                        size = Size(w * 0.38f, 2.2.dp.toPx()),
                        cornerRadius = rodCorner
                    )
                }
            }
        }
    )
}

private fun buildSpringPath(sx: Float, topY: Float, span: Float, coilRadius: Float): Path {
    val turns = 5
    val pitch = span / turns
    return Path().apply {
        for (k in 0 until turns) {
            val y0 = topY + k * pitch
            val yMid = y0 + pitch * 0.5f
            val yNext = y0 + pitch
            moveTo(sx - coilRadius, y0)
            cubicTo(
                sx - coilRadius * 0.3f, yMid + pitch * 0.14f,
                sx + coilRadius * 0.3f, yNext - pitch * 0.12f,
                sx + coilRadius, yMid
            )
        }
    }
}
