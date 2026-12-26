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
import androidx.compose.ui.unit.dp
import com.lipi.keyboard.ui.theme.TypewriterColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * High-performance mechanical undercarriage for DesignStyle.TYPEWRITER.
 *
 * Speed & visual craft rules:
 * - Reads animation state ONLY inside `onDrawBehind` via lambda getters —
 *   NEVER causes full-keyboard recomposition during typing animations.
 * - Precomputes ALL static `Brush`, `Path`, `Offset`, and coordinate arrays
 *   inside `drawWithCache` — zero allocations per frame.
 * - Renders 10 softer, cleaner steel type-bar rods aligned between key rows
 *   (no busy clutter behind legends) plus twin helical spacebar springs and
 *   CNC-milled top slots.
 */
@Composable
fun TypewriterTrayBackground(
    colors: TypewriterColors,
    pressedColumnState: () -> Float?,
    dipState: () -> Float,
    spaceDipState: () -> Float,
    topChromeHeightDp: Float = 72f,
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
            val keyH = h - bottomInsetPx.coerceAtLeast(0f)
            val deckRadius = 56f * u
            val topBarPx = topChromeHeightDp.dp.toPx()

            val trayBrush = Brush.verticalGradient(
                0f to colors.trayTop,
                0.55f to colors.trayMid,
                1f to colors.trayBottom
            )
            val softboxBrush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (colors.isDark) 0.055f else 0.28f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.34f),
                radius = w * 0.62f
            )
            val topBevelBrush = Brush.verticalGradient(
                0f to colors.chromeBright.copy(alpha = if (colors.isDark) 0.22f else 0.76f),
                0.45f to colors.chromeBright.copy(alpha = if (colors.isDark) 0.05f else 0.20f),
                1f to Color.Transparent
            )

            val slotCount = 10
            val slotSpanLeft = 178f * u
            val slotSpanRight = w - 178f * u
            val slotPitch = (slotSpanRight - slotSpanLeft) / (slotCount - 1)
            val slotTopY = topBarPx + 10f * u
            val slotH = 54f * u
            val slotW = 16f * u
            val barW = 9.5f * u
            val barBotBase = keyH - 54f * u

            val slotXs = FloatArray(slotCount) { i -> slotSpanLeft + i * slotPitch }
            val rodFractions = FloatArray(slotCount) { i -> (i + 0.5f) / slotCount.toFloat() }
            val slotBrush = Brush.verticalGradient(
                0f to colors.slotDark,
                0.7f to colors.slotDark.copy(alpha = 0.85f),
                1f to colors.rodDark.copy(alpha = 0.55f),
                startY = slotTopY,
                endY = slotTopY + slotH
            )
            val rodBrushes = Array(slotCount) { i ->
                val left = slotXs[i] - barW * 0.5f
                Brush.horizontalGradient(
                    0f to colors.rodDark.copy(alpha = 0.58f),
                    0.35f to colors.rodBase.copy(alpha = 0.52f),
                    0.56f to colors.rodLight.copy(alpha = 0.50f),
                    1f to colors.rodDark.copy(alpha = 0.52f),
                    startX = left,
                    endX = left + barW
                )
            }

            // Precomputed spring paths & brushes for spacebar undercarriage
            val spaceTopY = keyH - 134f * u
            val spaceBotY = keyH - 50f * u
            val springLeftX = w * 0.355f
            val springRightX = w * 0.645f
            val springBaseTopY = spaceTopY - 46f * u
            val springBaseBotY = spaceTopY + 4f * u
            val springSpan = max(14f * u, springBaseBotY - springBaseTopY)
            val coilRadius = 8.2f * u
            val leftSpringPath = buildSpringPath(springLeftX, springBaseTopY, springSpan, coilRadius)
            val rightSpringPath = buildSpringPath(springRightX, springBaseTopY, springSpan, coilRadius)
            val leftSpringBrush = Brush.horizontalGradient(
                0f to colors.rodDark.copy(alpha = 0.72f),
                0.4f to colors.chromeBright.copy(alpha = 0.82f),
                1f to colors.rodDark.copy(alpha = 0.68f),
                startX = springLeftX - coilRadius,
                endX = springLeftX + coilRadius
            )
            val rightSpringBrush = Brush.horizontalGradient(
                0f to colors.rodDark.copy(alpha = 0.72f),
                0.4f to colors.chromeBright.copy(alpha = 0.82f),
                1f to colors.rodDark.copy(alpha = 0.68f),
                startX = springRightX - coilRadius,
                endX = springRightX + coilRadius
            )
            val crossBarBrush = Brush.verticalGradient(
                0f to colors.rodDark.copy(alpha = 0.70f),
                0.4f to colors.rodLight.copy(alpha = 0.66f),
                1f to colors.rodDark.copy(alpha = 0.72f),
                startY = spaceBotY - 14f * u,
                endY = spaceBotY - 4f * u
            )

            val slotCorner = CornerRadius(7f * u, 7f * u)
            val rodCorner = CornerRadius(4.2f * u, 4.2f * u)
            val deckCorner = CornerRadius(deckRadius, deckRadius)
            val cavityCorner = CornerRadius(72f * u, 72f * u)
            val cavityTop = topBarPx + 52f * u
            val cavityH = max(36f, keyH - cavityTop - 52f * u)
            val thinStroke = Stroke(width = max(1f, 2f * u))
            val slotStroke = Stroke(width = max(1f, 1.3f * u))
            val springStroke = Stroke(
                width = max(1.1f, 2.1f * u),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            val rodTipColor = colors.rodTip.copy(alpha = 0.68f)
            val rodHighlightColor = colors.rodLight.copy(alpha = 0.28f)
            val wellColor = colors.trayWellShadow.copy(alpha = if (colors.isDark) 0.44f else 0.14f)
            val dividerY = topBarPx
            val dividerStartX = 24f * u
            val dividerEndX = w - 24f * u
            val slotRimAlpha = if (colors.isDark) 0.36f else 0.78f

            onDrawBehind {
                // 1. Machined deck body
                drawRoundRect(
                    brush = trayBrush,
                    topLeft = Offset.Zero,
                    size = Size(w, h + deckRadius),
                    cornerRadius = deckCorner
                )
                drawCircle(
                    brush = softboxBrush,
                    radius = w * 0.62f,
                    center = Offset(w * 0.5f, h * 0.34f)
                )
                drawRoundRect(
                    brush = topBevelBrush,
                    topLeft = Offset(1f, 1f),
                    size = Size(w - 2f, h + deckRadius),
                    cornerRadius = deckCorner,
                    style = thinStroke
                )
                drawLine(
                    color = colors.barDivider,
                    start = Offset(dividerStartX, dividerY),
                    end = Offset(dividerEndX, dividerY),
                    strokeWidth = max(1f, 1.8f * u)
                )

                if (!showSlots) return@onDrawBehind

                // 2. Soft recessed keybed cavity
                drawRoundRect(
                    color = wellColor,
                    topLeft = Offset(84f * u, cavityTop),
                    size = Size(w - 168f * u, cavityH),
                    cornerRadius = cavityCorner
                )

                // Read animated states ONLY inside draw
                val pressedCol = pressedColumnState()
                val dip = dipState()
                val spaceDip = spaceDipState()

                // 3. 10 softer, cleaner type-bar rods with CNC slots
                for (i in 0 until slotCount) {
                    val cx = slotXs[i]
                    val dist = if (pressedCol != null) abs(rodFractions[i] - pressedCol) else 1f
                    val kick = if (dist < 0.095f) (1f - dist / 0.095f).coerceIn(0f, 1f) * dip else 0f

                    // Recessed slot pocket
                    drawRoundRect(
                        brush = slotBrush,
                        topLeft = Offset(cx - slotW * 0.5f, slotTopY),
                        size = Size(slotW, slotH),
                        cornerRadius = slotCorner
                    )
                    drawRoundRect(
                        color = colors.moatGap.copy(alpha = 0.52f),
                        topLeft = Offset(cx - slotW * 0.5f, slotTopY),
                        size = Size(slotW, slotH),
                        cornerRadius = slotCorner,
                        style = slotStroke
                    )
                    drawLine(
                        color = colors.slotRimLight.copy(alpha = slotRimAlpha),
                        start = Offset(cx + slotW * 0.5f + 0.8f * u, slotTopY + 6f * u),
                        end = Offset(cx + slotW * 0.5f + 0.8f * u, slotTopY + slotH - 6f * u),
                        strokeWidth = max(0.8f, 1.2f * u),
                        cap = StrokeCap.Round
                    )

                    // Slim steel rod descending behind keys (dips slightly when matching column pressed)
                    val rodLeft = cx - barW * 0.5f
                    val rodTop = slotTopY + 8f * u + kick * 16f * u
                    val rodHeight = max(16f, barBotBase - rodTop)
                    drawRoundRect(
                        brush = rodBrushes[i],
                        topLeft = Offset(rodLeft, rodTop),
                        size = Size(barW, rodHeight),
                        cornerRadius = rodCorner
                    )
                    // Small dark tip at top inside slot
                    drawRoundRect(
                        color = rodTipColor,
                        topLeft = Offset(cx - barW * 0.42f, rodTop - 1.5f * u),
                        size = Size(barW * 0.84f, 12f * u),
                        cornerRadius = rodCorner
                    )
                    // Subtle sheen edge
                    drawLine(
                        color = rodHighlightColor,
                        start = Offset(rodLeft + 1.5f * u, rodTop + 14f * u),
                        end = Offset(rodLeft + 1.5f * u, rodTop + rodHeight - 4f * u),
                        strokeWidth = max(0.7f, 1.0f * u),
                        cap = StrokeCap.Round
                    )
                }

                // 4. Spacebar twin helical coil springs & stabilizer crossbar
                val compressOffset = spaceDip * 7f * u
                drawPath(
                    path = leftSpringPath,
                    brush = leftSpringBrush,
                    style = springStroke
                )
                drawPath(
                    path = rightSpringPath,
                    brush = rightSpringBrush,
                    style = springStroke
                )

                val crossY = spaceBotY - 12f * u + compressOffset
                drawRoundRect(
                    brush = crossBarBrush,
                    topLeft = Offset(w * 0.29f, crossY),
                    size = Size(w * 0.42f, 9f * u),
                    cornerRadius = rodCorner
                )

                // Short twin mounting ears under springs
                drawRoundRect(
                    color = colors.rodBase.copy(alpha = 0.56f),
                    topLeft = Offset(springLeftX - 24f * u, min(keyH - 16f * u, spaceBotY - 4f * u)),
                    size = Size(48f * u, 13f * u),
                    cornerRadius = rodCorner
                )
                drawRoundRect(
                    color = colors.rodBase.copy(alpha = 0.56f),
                    topLeft = Offset(springRightX - 24f * u, min(keyH - 16f * u, spaceBotY - 4f * u)),
                    size = Size(48f * u, 13f * u),
                    cornerRadius = rodCorner
                )
            }
        }
    )
}

private fun buildSpringPath(sx: Float, topY: Float, span: Float, coilRadius: Float): Path {
    val turns = 7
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
