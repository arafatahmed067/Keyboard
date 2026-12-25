package com.lipi.keyboard.ui.keyboard

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.engine.GraphemeUtils
import com.lipi.keyboard.engine.TypingHelpers
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette
import com.lipi.keyboard.ui.theme.TypewriterArvoFontFamily
import com.lipi.keyboard.ui.theme.TypewriterColors
import com.lipi.keyboard.ui.theme.TypewriterTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class KeyVisualKind {
    CHAR,
    FUNCTION,
    ACCENT,
    BACKSPACE
}

enum class TypewriterCapShape {
    ROUND,
    PILL,
    SPACEBAR
}

enum class TypewriterGlyphIcon {
    NONE,
    SHIFT,
    SHIFT_ACTIVE,
    CAPS_LOCK,
    BACKSPACE,
    ENTER,
    EMOJI,
    GLOBE
}

/**
 * Shared key preview overlay request rendered once inside LipiKeyboardView
 * (replaces per-key Popup windows for zero window-creation jank).
 */
data class KeyPreviewRequest(
    val label: String,
    val columnFraction: Float,
    val rowFromTop: Int
)

/**
 * Shared surface styling modifier ensuring all 5 design styles keep visual parity
 * across keycaps, toolbar mode chips, suggestion chips, emoji search bar,
 * category tabs, and action buttons.
 */
fun Modifier.lipiSurface(
    designStyle: DesignStyle,
    palette: LipiPalette,
    kind: KeyVisualKind = KeyVisualKind.CHAR,
    pressed: Boolean = false,
    cornerRadiusOverride: Dp? = null
): Modifier {
    val cornerRadius = cornerRadiusOverride ?: palette.cornerRadiusForStyle(designStyle)
    val shape = RoundedCornerShape(cornerRadius)
    val isDark = palette.isDark
    val tw = TypewriterTheme.forPalette(palette)

    val backgroundModifier = when (designStyle) {
        DesignStyle.LIQUID_GLASS -> {
            val brush = when (kind) {
                KeyVisualKind.ACCENT -> Brush.linearGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.94f), palette.accent.copy(alpha = 0.78f))
                )
                KeyVisualKind.FUNCTION -> if (isDark) {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.08f)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xB8EBF2FA), Color(0x8CCBD5E1)))
                }
                KeyVisualKind.CHAR, KeyVisualKind.BACKSPACE -> if (isDark) {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xE0FFFFFF), Color(0x9EF1F5F9)))
                }
            }
            Modifier.clip(shape).background(brush)
        }
        DesignStyle.GLASSMORPHISM -> {
            val fill = when (kind) {
                KeyVisualKind.ACCENT -> palette.accent
                KeyVisualKind.FUNCTION -> if (isDark) Color.White.copy(alpha = 0.09f) else Color(0x140F172A)
                KeyVisualKind.CHAR, KeyVisualKind.BACKSPACE -> if (isDark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.78f)
            }
            Modifier.clip(shape).background(fill)
        }
        DesignStyle.NEUMORPHISM -> {
            val fill = when (kind) {
                KeyVisualKind.ACCENT -> palette.accent
                KeyVisualKind.FUNCTION -> palette.surfaceAlt
                KeyVisualKind.CHAR, KeyVisualKind.BACKSPACE -> palette.surfaceBase
            }
            Modifier.clip(shape).background(fill)
        }
        DesignStyle.CLAYMORPHISM -> {
            val fill = when (kind) {
                KeyVisualKind.ACCENT -> palette.accent
                KeyVisualKind.FUNCTION -> palette.keyFnBg
                KeyVisualKind.CHAR, KeyVisualKind.BACKSPACE -> palette.keyBg
            }
            Modifier.clip(shape).background(fill)
        }
        DesignStyle.TYPEWRITER -> {
            val brush = when {
                kind == KeyVisualKind.BACKSPACE -> Brush.verticalGradient(listOf(tw.backspaceTop, tw.backspaceMid, tw.backspaceBottom))
                kind == KeyVisualKind.ACCENT -> Brush.verticalGradient(listOf(tw.accent, tw.accent))
                pressed -> Brush.verticalGradient(listOf(tw.facePressedTop, tw.facePressedBottom))
                kind == KeyVisualKind.FUNCTION -> Brush.verticalGradient(listOf(tw.fnFaceTop, tw.fnFaceBottom))
                else -> Brush.verticalGradient(listOf(tw.faceTop, tw.faceMid, tw.faceBottom))
            }
            Modifier.clip(shape).background(brush)
        }
    }

    val borderModifier = when (designStyle) {
        DesignStyle.LIQUID_GLASS -> Modifier.border(
            width = 0.75.dp,
            color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.80f),
            shape = shape
        )
        DesignStyle.GLASSMORPHISM -> Modifier.border(
            width = 0.75.dp,
            color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f),
            shape = shape
        )
        DesignStyle.TYPEWRITER -> Modifier.border(
            width = 0.85.dp,
            color = if (kind == KeyVisualKind.ACCENT) tw.accent else tw.chromeMid.copy(alpha = if (isDark) 0.56f else 0.74f),
            shape = shape
        )
        DesignStyle.NEUMORPHISM, DesignStyle.CLAYMORPHISM -> Modifier
    }

    return this
        .drawBehind {
            val r = cornerRadius.toPx()
            val cr = CornerRadius(r, r)
            when (designStyle) {
                DesignStyle.NEUMORPHISM -> {
                    val shift = if (pressed) 0.75.dp.toPx() else 1.8.dp.toPx()
                    drawRoundRect(
                        color = if (pressed) palette.shadowDark.copy(alpha = 0.7f) else palette.shadowLight.copy(alpha = 0.82f),
                        topLeft = Offset(-shift, -shift),
                        size = size,
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = if (pressed) palette.shadowLight.copy(alpha = 0.7f) else palette.shadowDark.copy(alpha = 0.78f),
                        topLeft = Offset(shift, shift),
                        size = size,
                        cornerRadius = cr
                    )
                }
                DesignStyle.CLAYMORPHISM -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = palette.shadowDark.copy(alpha = 0.28f),
                            topLeft = Offset(0f, 2.2.dp.toPx()),
                            size = size,
                            cornerRadius = cr
                        )
                    }
                }
                DesignStyle.LIQUID_GLASS -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = palette.shadowDark.copy(alpha = if (isDark) 0.26f else 0.10f),
                            topLeft = Offset(0f, 1.6.dp.toPx()),
                            size = size,
                            cornerRadius = cr
                        )
                    }
                }
                DesignStyle.TYPEWRITER -> {
                    if (!pressed) {
                        drawRoundRect(
                            color = tw.shadowColor.copy(alpha = if (isDark) 0.28f else 0.14f),
                            topLeft = Offset(0f, 1.2.dp.toPx()),
                            size = size,
                            cornerRadius = cr
                        )
                    }
                }
                DesignStyle.GLASSMORPHISM -> Unit
            }
        }
        .then(backgroundModifier)
        .drawWithContent {
            drawContent()
            when (designStyle) {
                DesignStyle.LIQUID_GLASS -> {
                    val inset = cornerRadius.toPx() * 0.45f
                    if (size.width > inset * 2) {
                        drawLine(
                            color = Color.White.copy(alpha = if (isDark) 0.26f else 0.78f),
                            start = Offset(inset, 1.2.dp.toPx()),
                            end = Offset(size.width - inset, 1.2.dp.toPx()),
                            strokeWidth = 0.9.dp.toPx()
                        )
                    }
                }
                DesignStyle.CLAYMORPHISM -> {
                    drawRoundRect(
                        color = if (pressed) Color.Black.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f),
                        topLeft = Offset(0f, size.height - 2.dp.toPx()),
                        size = Size(size.width, 2.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (isDark) 0.09f else 0.36f),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, 1.8.dp.toPx())
                    )
                }
                DesignStyle.TYPEWRITER -> {
                    val inset = 1.2.dp.toPx()
                    val r = (cornerRadius.toPx() - inset).coerceAtLeast(2f)
                    drawRoundRect(
                        color = tw.moatGap.copy(alpha = 0.20f),
                        topLeft = Offset(inset, inset),
                        size = Size((size.width - inset * 2f).coerceAtLeast(1f), (size.height - inset * 2f).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 0.6.dp.toPx())
                    )
                }
                DesignStyle.NEUMORPHISM, DesignStyle.GLASSMORPHISM -> Unit
            }
        }
        .then(borderModifier)
}

/**
 * Tactile multi-touch keycap component across all 5 design styles.
 *
 * Key optimizations:
 * - Animation state (`pressProgress`) is read ONLY inside `graphicsLayer` and draw blocks —
 *   NEVER during composition, eliminating per-frame recompositions.
 * - Typewriter caps render all 3 machined layers (chrome bezel, cup wall, porcelain dish)
 *   inside ONE cached `drawWithCache` call instead of 3 nested clipped Boxes.
 * - Legends place the hint (10sp, high contrast) CENTERED at the top inside the circle
 *   and nudge the main glyph slightly below center so nothing clips at 360dp width.
 * - Uses a shared overlay callback instead of per-key Popup windows.
 * - Backspace hold: 350ms start, accelerating repeat, switches to whole-word delete
 *   at 2000ms (2s), and stops immediately on release OR finger slide-off.
 */
@Composable
fun KeycapSurface(
    label: String,
    hint: String? = null,
    accessibilityLabel: String = label,
    kind: KeyVisualKind = KeyVisualKind.CHAR,
    capShape: TypewriterCapShape = TypewriterCapShape.ROUND,
    glyphIcon: TypewriterGlyphIcon = TypewriterGlyphIcon.NONE,
    designStyle: DesignStyle,
    palette: LipiPalette,
    showPopupPreview: Boolean = true,
    repeatOnHold: Boolean = false,
    columnFraction: Float = 0.5f,
    rowFromTop: Int = 0,
    modifier: Modifier = Modifier,
    onPressDown: () -> Unit = {},
    onVisualPressChanged: (Boolean, Float) -> Unit = { _, _ -> },
    onShowPreview: (KeyPreviewRequest?) -> Unit = {},
    onTap: () -> Unit,
    onDeleteWordRepeat: (() -> Unit)? = null,
    onBackspaceRepeatTick: (() -> Unit)? = null,
    onLongPressHint: ((String) -> Unit)? = null,
    onLongPressAction: (() -> Unit)? = null,
    enableSwipeSelect: Boolean = false,
    saveToClipboardChipBounds: Rect? = null,
    onSwipeSelectStart: () -> Unit = {},
    onSwipeSelectDelta: (Float) -> Unit = {},
    onSwipeSelectHoverSaveChanged: (Boolean) -> Unit = {},
    onSwipeSelectEnd: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var pressed by remember { mutableStateOf(false) }
    var keyOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnPressDown by rememberUpdatedState(onPressDown)
    val latestOnDeleteWordRepeat by rememberUpdatedState(onDeleteWordRepeat)
    val latestOnBackspaceRepeatTick by rememberUpdatedState(onBackspaceRepeatTick)
    val latestOnLongPress by rememberUpdatedState(onLongPressHint)
    val latestOnLongPressAction by rememberUpdatedState(onLongPressAction)
    val latestOnVisualChanged by rememberUpdatedState(onVisualPressChanged)
    val latestOnShowPreview by rememberUpdatedState(onShowPreview)
    val latestHint by rememberUpdatedState(hint)
    val latestLabel by rememberUpdatedState(label)
    val latestShowPopup by rememberUpdatedState(showPopupPreview)
    val latestRepeat by rememberUpdatedState(repeatOnHold)
    val latestColFrac by rememberUpdatedState(columnFraction)
    val latestRow by rememberUpdatedState(rowFromTop)
    val latestSwipeSelect by rememberUpdatedState(enableSwipeSelect)
    val latestSaveChipBounds by rememberUpdatedState(saveToClipboardChipBounds)
    val latestOnSwipeStart by rememberUpdatedState(onSwipeSelectStart)
    val latestOnSwipeDelta by rememberUpdatedState(onSwipeSelectDelta)
    val latestOnSwipeHoverSave by rememberUpdatedState(onSwipeSelectHoverSaveChanged)
    val latestOnSwipeEnd by rememberUpdatedState(onSwipeSelectEnd)

    val isHeavy = capShape == TypewriterCapShape.SPACEBAR || glyphIcon == TypewriterGlyphIcon.ENTER
    val pressProgressState = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) {
            tween(durationMillis = if (isHeavy) 40 else 32)
        } else {
            spring(dampingRatio = 0.72f, stiffness = if (isHeavy) 680f else 860f)
        },
        label = "key_press_progress"
    )

    val isTypewriter = designStyle == DesignStyle.TYPEWRITER
    val tw = TypewriterTheme.forPalette(palette)

    val textColor = if (isTypewriter) {
        when {
            kind == KeyVisualKind.BACKSPACE -> tw.backspaceInk
            kind == KeyVisualKind.ACCENT -> tw.accentInk
            pressed -> tw.inkPressed
            else -> tw.inkPrimary
        }
    } else if (kind == KeyVisualKind.ACCENT) {
        palette.accentText
    } else {
        palette.keyText
    }

    val hintColor = if (isTypewriter) {
        when {
            kind == KeyVisualKind.ACCENT -> tw.accentInk.copy(alpha = 0.85f)
            kind == KeyVisualKind.BACKSPACE -> tw.backspaceInk.copy(alpha = 0.85f)
            else -> tw.inkHint
        }
    } else if (kind == KeyVisualKind.ACCENT) {
        palette.accentText.copy(alpha = 0.82f)
    } else {
        palette.keyHint
    }

    val hasCenteredHint = !hint.isNullOrEmpty() && glyphIcon == TypewriterGlyphIcon.NONE && capShape == TypewriterCapShape.ROUND
    val fontFamily = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default

    val legendStyle = remember(fontFamily, label, kind, textColor, isTypewriter, hasCenteredHint) {
        TextStyle(
            color = textColor,
            fontFamily = fontFamily,
            fontSize = when {
                label.length > 4 -> 10.5.sp
                label.length > 2 -> 12.sp
                hasCenteredHint -> if (isTypewriter) 15.sp else 16.5.sp
                isTypewriter -> 17.sp
                else -> 19.sp
            },
            lineHeight = when {
                label.length > 2 -> 14.sp
                hasCenteredHint -> if (isTypewriter) 17.5.sp else 19.sp
                else -> 22.sp
            },
            fontWeight = if (kind == KeyVisualKind.ACCENT || kind == KeyVisualKind.BACKSPACE) {
                FontWeight.SemiBold
            } else {
                FontWeight.Medium
            },
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = true)
        )
    }

    val hintStyle = remember(fontFamily, hintColor, isTypewriter) {
        TextStyle(
            color = hintColor,
            fontFamily = fontFamily,
            fontSize = if (isTypewriter) 8.5.sp else 9.5.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    }

    val maxSinkPx = with(density) { 2.4.dp.toPx() }
    val slideSlopPx = with(density) { 10.dp.toPx() }
    val saveChipHitPadPx = with(density) { 12.dp.toPx() }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                keyOriginInRoot = coords.positionInRoot()
            }
            .semantics {
                role = Role.Button
                contentDescription = accessibilityLabel
            }
            .pointerInput(repeatOnHold, enableSwipeSelect) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    latestOnVisualChanged(true, latestColFrac)
                    latestOnPressDown()

                    val shouldShowPopup = latestShowPopup && latestLabel.length <= 3 && !latestRepeat
                    if (shouldShowPopup) {
                        latestOnShowPreview(KeyPreviewRequest(latestLabel, latestColFrac, latestRow))
                    }

                    var longPressTriggered = false
                    var holdRepeatStarted = false
                    var swipeStarted = false
                    var hoveringSaveChip = false
                    var longPressJob: Job? = null
                    var repeatJob: Job? = null

                    if (latestRepeat) {
                        val downAtMs = SystemClock.uptimeMillis()
                        if (!latestSwipeSelect) {
                            // Non-swipeable Backspace (e.g. emoji search): preserve immediate delete on down
                            latestOnTap()
                            holdRepeatStarted = true
                        }
                        repeatJob = scope.launch {
                            delay(TypingHelpers.BACKSPACE_INITIAL_DELAY_MS)
                            if (swipeStarted) return@launch
                            holdRepeatStarted = true
                            latestOnTap()
                            while (true) {
                                delay(TypingHelpers.backspaceRepeatDelayForElapsedMs(SystemClock.uptimeMillis() - downAtMs))
                                if (swipeStarted) break
                                val elapsed = SystemClock.uptimeMillis() - downAtMs
                                latestOnBackspaceRepeatTick?.invoke()
                                if (TypingHelpers.shouldDeleteWholeWordOnHold(elapsed) && latestOnDeleteWordRepeat != null) {
                                    latestOnDeleteWordRepeat?.invoke()
                                } else {
                                    latestOnTap()
                                }
                            }
                        }
                    } else if (latestOnLongPressAction != null) {
                        longPressJob = scope.launch {
                            delay(420L)
                            longPressTriggered = true
                            latestOnShowPreview(null)
                            latestOnLongPressAction?.invoke()
                        }
                    } else if (!latestHint.isNullOrEmpty() && latestOnLongPress != null) {
                        val h = latestHint
                        longPressJob = scope.launch {
                            delay(400L)
                            if (!h.isNullOrEmpty()) {
                                longPressTriggered = true
                                latestOnShowPreview(KeyPreviewRequest(h, latestColFrac, latestRow))
                                latestOnLongPress?.invoke(h)
                            }
                        }
                    }

                    var releasedCleanly = false
                    var slidOff = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            releasedCleanly = true
                            change.consume()
                            break
                        }
                        if (!change.pressed) break

                        val pos = change.position
                        if (latestRepeat && latestSwipeSelect) {
                            val dragLeftPx = down.position.x - pos.x
                            val dragLeftDp = with(density) { dragLeftPx.toDp().value }

                            if (!swipeStarted && !holdRepeatStarted && dragLeftDp >= GraphemeUtils.BACKSPACE_SWIPE_SLOP_DP) {
                                swipeStarted = true
                                repeatJob?.cancel()
                                repeatJob = null
                                latestOnSwipeStart()
                                latestOnSwipeDelta(dragLeftDp)
                                change.consume()
                            } else if (swipeStarted) {
                                val fingerInRoot = keyOriginInRoot + pos
                                val chipBounds = latestSaveChipBounds
                                val nowHovering = chipBounds != null &&
                                    fingerInRoot.x >= chipBounds.left - saveChipHitPadPx &&
                                    fingerInRoot.x <= chipBounds.right + saveChipHitPadPx &&
                                    fingerInRoot.y >= chipBounds.top - saveChipHitPadPx &&
                                    fingerInRoot.y <= chipBounds.bottom + saveChipHitPadPx

                                if (nowHovering != hoveringSaveChip) {
                                    hoveringSaveChip = nowHovering
                                    latestOnSwipeHoverSave(nowHovering)
                                }
                                // While dragging onto the Save to clipboard chip, keep the selection locked!
                                if (!hoveringSaveChip) {
                                    latestOnSwipeDelta(dragLeftDp.coerceAtLeast(0f))
                                }
                                change.consume()
                            } else if (!swipeStarted) {
                                // Only cancel before swipe starts if finger drifts far right/vertically off Backspace
                                if (pos.x > size.width + slideSlopPx ||
                                    pos.y < -slideSlopPx * 1.5f ||
                                    pos.y > size.height + slideSlopPx
                                ) {
                                    slidOff = true
                                    break
                                }
                            }
                        } else {
                            // Standard keys: cancel hold-repeat & tap cleanly when finger slides off the key cell
                            if (pos.x < -slideSlopPx || pos.x > size.width + slideSlopPx ||
                                pos.y < -slideSlopPx || pos.y > size.height + slideSlopPx
                            ) {
                                slidOff = true
                                break
                            }
                        }
                    }

                    longPressJob?.cancel()
                    repeatJob?.cancel()
                    pressed = false
                    latestOnShowPreview(null)
                    latestOnVisualChanged(false, latestColFrac)

                    if (swipeStarted) {
                        val save = hoveringSaveChip
                        if (hoveringSaveChip) {
                            latestOnSwipeHoverSave(false)
                        }
                        latestOnSwipeEnd(save)
                    } else if (latestRepeat && latestSwipeSelect) {
                        // Backspace tap (released before hold delay & without swiping left)
                        if (releasedCleanly && !slidOff && !holdRepeatStarted) {
                            latestOnTap()
                        }
                    } else if (releasedCleanly && !slidOff && !latestRepeat && !longPressTriggered) {
                        latestOnTap()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (isTypewriter) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val capWidth: Dp
                val capHeight: Dp
                when (capShape) {
                    TypewriterCapShape.ROUND -> {
                        // ~5dp visible gap between neighbouring round caps while the full cell handles touch
                        val diam = min(maxWidth - 5.dp, maxHeight - 4.dp).coerceAtLeast(24.dp)
                        capWidth = diam
                        capHeight = diam
                    }
                    TypewriterCapShape.PILL -> {
                        capWidth = (maxWidth - 5.dp).coerceAtLeast(30.dp)
                        capHeight = (maxHeight - 5.dp).coerceAtLeast(28.dp)
                    }
                    TypewriterCapShape.SPACEBAR -> {
                        capWidth = (maxWidth - 5.dp).coerceAtLeast(64.dp)
                        capHeight = (maxHeight - 6.dp).coerceAtLeast(28.dp)
                    }
                }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            // Read pressProgressState ONLY inside graphicsLayer (zero recomposition!)
                            translationY = pressProgressState.value * maxSinkPx
                        }
                        .size(width = capWidth, height = capHeight)
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val outerR = if (capShape == TypewriterCapShape.ROUND) size.minDimension / 2f else h / 2f
                            // Thinner, subtler metal rims so the letter dish has maximum breathing room
                            val bezelInset = if (capShape == TypewriterCapShape.ROUND) 1.6.dp.toPx() else 1.9.dp.toPx()
                            val cupInset = 0.6.dp.toPx()
                            val faceInset = bezelInset + cupInset
                            val outerCr = CornerRadius(outerR, outerR)
                            val cupCr = CornerRadius((outerR - bezelInset).coerceAtLeast(1f), (outerR - bezelInset).coerceAtLeast(1f))
                            val faceCr = CornerRadius((outerR - faceInset).coerceAtLeast(1f), (outerR - faceInset).coerceAtLeast(1f))

                            val bezelBrush = if (capShape == TypewriterCapShape.ROUND) {
                                Brush.sweepGradient(
                                    0.00f to tw.chromeMid,
                                    0.12f to tw.chromeBright,
                                    0.28f to tw.chromeMid,
                                    0.42f to tw.chromeDark,
                                    0.58f to tw.chromeBright,
                                    0.74f to tw.chromeMid,
                                    0.88f to tw.chromeDark,
                                    1.00f to tw.chromeMid
                                )
                            } else {
                                Brush.linearGradient(
                                    0.00f to tw.chromeBright,
                                    0.22f to tw.chromeMid,
                                    0.50f to tw.chromeDark,
                                    0.78f to tw.chromeMid,
                                    1.00f to tw.chromeBright
                                )
                            }

                            val skirtBrush = Brush.horizontalGradient(
                                0.00f to tw.chromeDark,
                                0.18f to tw.chromeMid,
                                0.50f to tw.chromeDark,
                                0.82f to tw.chromeMid,
                                1.00f to tw.chromeDark
                            )
                            val cupBrush = Brush.verticalGradient(
                                0f to tw.cupWallTop,
                                1f to tw.cupWallBottom
                            )
                            val faceRestBrush = when (kind) {
                                KeyVisualKind.BACKSPACE -> Brush.verticalGradient(
                                    0f to tw.backspaceTop,
                                    0.28f to tw.backspaceMid,
                                    1f to tw.backspaceBottom
                                )
                                KeyVisualKind.ACCENT -> Brush.verticalGradient(
                                    0f to tw.accent,
                                    1f to tw.accent.copy(alpha = 0.88f)
                                )
                                KeyVisualKind.FUNCTION -> Brush.verticalGradient(
                                    0f to tw.fnFaceTop,
                                    1f to tw.fnFaceBottom
                                )
                                KeyVisualKind.CHAR -> Brush.verticalGradient(
                                    0f to tw.faceTop,
                                    0.55f to tw.faceMid,
                                    1f to tw.faceBottom
                                )
                            }
                            val facePressedBrush = when (kind) {
                                KeyVisualKind.BACKSPACE -> Brush.verticalGradient(
                                    0f to tw.backspacePressedTop,
                                    1f to tw.backspacePressedBottom
                                )
                                else -> Brush.verticalGradient(
                                    0f to tw.facePressedTop,
                                    1f to tw.facePressedBottom
                                )
                            }
                            val moatStroke = Stroke(width = 0.55.dp.toPx())
                            val rimHighlightStroke = Stroke(width = 0.65.dp.toPx())
                            val innerStroke = Stroke(width = 1.0.dp.toPx())
                            val dishVignette = Brush.verticalGradient(
                                0.0f to (if (kind == KeyVisualKind.BACKSPACE) Color(0xFF42040C) else tw.moatGap).copy(
                                    alpha = if (tw.isDark) 0.24f else 0.09f
                                ),
                                0.52f to Color.Transparent,
                                1.0f to Color.White.copy(
                                    alpha = if (kind == KeyVisualKind.BACKSPACE) 0.18f else if (tw.isDark) 0.08f else 0.22f
                                )
                            )
                            val shadowBaseColor = tw.shadowColor
                            val stemColor = tw.stemColor.copy(alpha = 0.28f)
                            val stemW = 1.8.dp.toPx()
                            val dropMaxPx = 1.8.dp.toPx()
                            val dropMinPx = 0.35.dp.toPx()

                            onDrawBehind {
                                val p = pressProgressState.value
                                val dropPx = dropMinPx + (1f - p) * (dropMaxPx - dropMinPx)
                                val shadowAlpha = 0.10f + (1f - p) * 0.14f

                                // Soft floor shadow + subtle cylindrical side skirt
                                drawRoundRect(
                                    color = shadowBaseColor.copy(alpha = shadowAlpha),
                                    topLeft = Offset(0.25.dp.toPx(), dropPx + 1.0.dp.toPx()),
                                    size = size,
                                    cornerRadius = outerCr
                                )
                                drawRoundRect(
                                    brush = skirtBrush,
                                    topLeft = Offset(0.15.dp.toPx(), dropPx),
                                    size = Size(w - 0.3.dp.toPx(), h),
                                    cornerRadius = outerCr
                                )
                                if (capShape == TypewriterCapShape.ROUND && p < 0.85f) {
                                    drawLine(
                                        color = stemColor,
                                        start = Offset(w * 0.5f, h * 0.92f),
                                        end = Offset(w * 0.5f, h + 1.6.dp.toPx()),
                                        strokeWidth = stemW
                                    )
                                }

                                // Layer 1: Thinner machined chrome outer bezel ring
                                drawRoundRect(
                                    brush = bezelBrush,
                                    topLeft = Offset.Zero,
                                    size = size,
                                    cornerRadius = outerCr
                                )
                                drawRoundRect(
                                    color = tw.moatGap.copy(alpha = 0.36f),
                                    topLeft = Offset.Zero,
                                    size = size,
                                    cornerRadius = outerCr,
                                    style = moatStroke
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = if (p > 0.4f) 0.12f else if (tw.isDark) 0.18f else 0.48f),
                                    topLeft = Offset(0.9.dp.toPx(), 0.9.dp.toPx()),
                                    size = Size((w - 1.8.dp.toPx()).coerceAtLeast(1f), (h - 1.8.dp.toPx()).coerceAtLeast(1f)),
                                    cornerRadius = CornerRadius((outerR - 0.9.dp.toPx()).coerceAtLeast(1f), (outerR - 0.9.dp.toPx()).coerceAtLeast(1f)),
                                    style = rimHighlightStroke
                                )

                                // Layer 2: Recessed cup wall
                                drawRoundRect(
                                    brush = cupBrush,
                                    topLeft = Offset(bezelInset, bezelInset),
                                    size = Size((w - bezelInset * 2f).coerceAtLeast(1f), (h - bezelInset * 2f).coerceAtLeast(1f)),
                                    cornerRadius = cupCr
                                )

                                // Layer 3: Concave porcelain/anodized face (or carmine Backspace)
                                drawRoundRect(
                                    brush = if (p > 0.35f) facePressedBrush else faceRestBrush,
                                    topLeft = Offset(faceInset, faceInset),
                                    size = Size((w - faceInset * 2f).coerceAtLeast(1f), (h - faceInset * 2f).coerceAtLeast(1f)),
                                    cornerRadius = faceCr
                                )
                                drawRoundRect(
                                    brush = dishVignette,
                                    topLeft = Offset(faceInset + 0.4.dp.toPx(), faceInset + 0.4.dp.toPx()),
                                    size = Size((w - (faceInset + 0.4.dp.toPx()) * 2f).coerceAtLeast(1f), (h - (faceInset + 0.4.dp.toPx()) * 2f).coerceAtLeast(1f)),
                                    cornerRadius = faceCr,
                                    style = innerStroke
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    KeyLegendContent(
                        label = label,
                        hint = if (hasCenteredHint) hint else null,
                        glyphIcon = glyphIcon,
                        legendStyle = legendStyle,
                        hintStyle = hintStyle,
                        tw = tw,
                        pressed = pressed,
                        isActiveShift = kind == KeyVisualKind.ACCENT,
                        isTypewriter = true,
                        centeredTopHint = hasCenteredHint
                    )
                }
            }
        } else {
            // Full outer cell handles touch; visual 3dp side inset creates a crisp 6dp gap with zero dead zones
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 3.dp)
                    .graphicsLayer {
                        val s = 1f - (pressProgressState.value * 0.045f)
                        scaleX = s
                        scaleY = s
                        translationY = pressProgressState.value * (maxSinkPx * 0.65f)
                    }
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = kind,
                        pressed = pressed
                    )
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                KeyLegendContent(
                    label = label,
                    hint = if (hasCenteredHint) hint else null,
                    glyphIcon = glyphIcon,
                    legendStyle = legendStyle,
                    hintStyle = hintStyle,
                    tw = tw,
                    pressed = pressed,
                    isActiveShift = kind == KeyVisualKind.ACCENT,
                    isTypewriter = false,
                    centeredTopHint = hasCenteredHint
                )
            }
        }
    }
}

@Composable
private fun KeyLegendContent(
    label: String,
    hint: String?,
    glyphIcon: TypewriterGlyphIcon,
    legendStyle: TextStyle,
    hintStyle: TextStyle,
    tw: TypewriterColors,
    pressed: Boolean,
    isActiveShift: Boolean,
    isTypewriter: Boolean,
    centeredTopHint: Boolean
) {
    if (glyphIcon != TypewriterGlyphIcon.NONE) {
        TypewriterVectorIcon(
            icon = glyphIcon,
            tw = tw,
            pressed = pressed,
            isActiveShift = isActiveShift,
            usePaletteInk = !isTypewriter,
            fallbackInk = legendStyle.color,
            modifier = Modifier.size(if (glyphIcon == TypewriterGlyphIcon.BACKSPACE) 21.dp else 18.dp)
        )
        return
    }

    if (centeredTopHint && !hint.isNullOrEmpty()) {
        // Centered top hint INSIDE the cap + main legend optically centered below
        Box(modifier = Modifier.fillMaxSize()) {
            Text(
                text = hint,
                style = hintStyle,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isTypewriter) 2.5.dp else 4.dp)
            )
            Text(
                text = label,
                style = legendStyle,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = if (isTypewriter) 7.5.dp else 9.dp)
            )
        }
    } else {
        Text(
            text = label,
            style = legendStyle,
            maxLines = 1
        )
    }
}

@Composable
private fun TypewriterVectorIcon(
    icon: TypewriterGlyphIcon,
    tw: TypewriterColors,
    pressed: Boolean,
    isActiveShift: Boolean,
    usePaletteInk: Boolean,
    fallbackInk: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val u = minOf(w, h) / 48f
        val ink = when {
            usePaletteInk -> fallbackInk
            isActiveShift -> tw.accentInk
            pressed -> tw.inkPressed
            else -> tw.inkPrimary
        }

        when (icon) {
            TypewriterGlyphIcon.BACKSPACE -> {
                val outline = Path().apply {
                    moveTo(cx - 10f * u, cy - 12f * u)
                    lineTo(cx + 15f * u, cy - 12f * u)
                    quadraticTo(cx + 19f * u, cy - 12f * u, cx + 19f * u, cy - 8f * u)
                    lineTo(cx + 19f * u, cy + 8f * u)
                    quadraticTo(cx + 19f * u, cy + 12f * u, cx + 15f * u, cy + 12f * u)
                    lineTo(cx - 10f * u, cy + 12f * u)
                    lineTo(cx - 21f * u, cy)
                    close()
                }
                val bevelStroke = Stroke(width = 3.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val coreStroke = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(outline, tw.backspaceIconBevel, style = bevelStroke)
                drawLine(tw.backspaceIconBevel, Offset(cx - 2f * u, cy - 5f * u), Offset(cx + 9f * u, cy + 5f * u), 3.8f * u, StrokeCap.Round)
                drawLine(tw.backspaceIconBevel, Offset(cx + 9f * u, cy - 5f * u), Offset(cx - 2f * u, cy + 5f * u), 3.8f * u, StrokeCap.Round)
                drawPath(outline, tw.backspaceIconCore, style = coreStroke)
                drawLine(tw.backspaceIconCore, Offset(cx - 2f * u, cy - 5f * u), Offset(cx + 9f * u, cy + 5f * u), 2.6f * u, StrokeCap.Round)
                drawLine(tw.backspaceIconCore, Offset(cx + 9f * u, cy - 5f * u), Offset(cx - 2f * u, cy + 5f * u), 2.6f * u, StrokeCap.Round)
            }
            TypewriterGlyphIcon.SHIFT,
            TypewriterGlyphIcon.SHIFT_ACTIVE,
            TypewriterGlyphIcon.CAPS_LOCK -> {
                val arrow = Path().apply {
                    moveTo(cx, cy - 16f * u)
                    lineTo(cx - 15f * u, cy)
                    lineTo(cx - 7f * u, cy)
                    lineTo(cx - 7f * u, cy + 14f * u)
                    lineTo(cx + 7f * u, cy + 14f * u)
                    lineTo(cx + 7f * u, cy)
                    lineTo(cx + 15f * u, cy)
                    close()
                }
                if (icon == TypewriterGlyphIcon.SHIFT_ACTIVE || icon == TypewriterGlyphIcon.CAPS_LOCK || isActiveShift) {
                    drawPath(arrow, color = ink)
                }
                drawPath(arrow, color = ink, style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (icon == TypewriterGlyphIcon.CAPS_LOCK) {
                    drawLine(ink, Offset(cx - 8f * u, cy + 19f * u), Offset(cx + 8f * u, cy + 19f * u), 2.6f * u, StrokeCap.Round)
                }
            }
            TypewriterGlyphIcon.ENTER -> {
                val p = Path().apply {
                    moveTo(cx + 13f * u, cy - 9f * u)
                    lineTo(cx + 13f * u, cy + 4f * u)
                    lineTo(cx - 13f * u, cy + 4f * u)
                }
                drawPath(p, ink, style = Stroke(width = 2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val head = Path().apply {
                    moveTo(cx - 6f * u, cy - 3f * u)
                    lineTo(cx - 14f * u, cy + 4f * u)
                    lineTo(cx - 6f * u, cy + 11f * u)
                }
                drawPath(head, ink, style = Stroke(width = 2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            TypewriterGlyphIcon.EMOJI -> {
                drawCircle(ink, radius = 15f * u, center = Offset(cx, cy), style = Stroke(width = 2.4f * u))
                drawCircle(ink, radius = 2.2f * u, center = Offset(cx - 5.5f * u, cy - 3.5f * u))
                drawCircle(ink, radius = 2.2f * u, center = Offset(cx + 5.5f * u, cy - 3.5f * u))
                drawArc(
                    color = ink,
                    startAngle = 22f,
                    sweepAngle = 136f,
                    useCenter = false,
                    topLeft = Offset(cx - 8.5f * u, cy - 4f * u),
                    size = Size(17f * u, 13f * u),
                    style = Stroke(width = 2.2f * u, cap = StrokeCap.Round)
                )
            }
            TypewriterGlyphIcon.GLOBE -> {
                drawCircle(ink, radius = 15f * u, center = Offset(cx, cy), style = Stroke(width = 2.2f * u))
                drawOval(
                    color = ink,
                    topLeft = Offset(cx - 7f * u, cy - 15f * u),
                    size = Size(14f * u, 30f * u),
                    style = Stroke(width = 1.9f * u)
                )
                drawLine(ink, Offset(cx - 15f * u, cy), Offset(cx + 15f * u, cy), 1.9f * u)
            }
            TypewriterGlyphIcon.NONE -> Unit
        }
    }
}
