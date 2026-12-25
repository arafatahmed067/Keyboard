package com.lipi.keyboard.ui.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.engine.EmojiCategory
import com.lipi.keyboard.engine.EnglishQwertyLayout
import com.lipi.keyboard.engine.KeyAction
import com.lipi.keyboard.engine.KeySpec
import com.lipi.keyboard.engine.ProbhatLayout
import com.lipi.keyboard.engine.TypingHelpers
import com.lipi.keyboard.ime.KeyboardMode
import com.lipi.keyboard.ime.KeyboardUiState
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette
import com.lipi.keyboard.ui.theme.TypewriterArvoFontFamily
import com.lipi.keyboard.ui.theme.TypewriterTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LipiKeyboardView(
    state: KeyboardUiState,
    settings: KeyboardSettings,
    onKeyPressDown: (KeySpec) -> Unit = {},
    onKeyPress: (KeySpec) -> Unit,
    onDeleteWordRepeat: () -> Unit = {},
    onBackspaceRepeatTick: () -> Unit = {},
    onLongPressHint: (String) -> Unit = {},
    onSuggestionPick: (String) -> Unit,
    onSelectBanglaLayout: (BanglaLayoutMode) -> Unit,
    onSelectMode: (KeyboardMode) -> Unit,
    onCycleLanguage: () -> Unit = {},
    onToggleModeChooser: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onEmojiSelected: (String) -> Unit,
    onEmojiCategorySelected: (EmojiCategory) -> Unit,
    onEmojiSearchToggle: (Boolean) -> Unit,
    onEmojiBackspace: () -> Unit = {},
    onEmojiDeleteWord: () -> Unit = {},
    onCloseEmoji: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = settings.palette
    val style = settings.designStyle
    val isTypewriter = style == DesignStyle.TYPEWRITER
    val tw = TypewriterTheme.forPalette(palette)
    val rowHeight = (46f * settings.heightScale).dp

    // State objects passed as lambdas — NEVER read `.value` during composition!
    val pressedColumnState = remember { mutableStateOf<Float?>(null) }
    var isAnyKeyPressed by remember { mutableStateOf(false) }
    var isSpacePressed by remember { mutableStateOf(false) }
    var activePreview by remember { mutableStateOf<KeyPreviewRequest?>(null) }

    val rodDipState = animateFloatAsState(
        targetValue = if (isAnyKeyPressed) 1f else 0f,
        animationSpec = if (isAnyKeyPressed) tween(40) else spring(dampingRatio = 0.65f, stiffness = 700f),
        label = "typewriter_rod_dip"
    )
    val spaceDipState = animateFloatAsState(
        targetValue = if (isSpacePressed) 1f else 0f,
        animationSpec = if (isSpacePressed) tween(52) else spring(dampingRatio = 0.62f, stiffness = 540f),
        label = "typewriter_space_spring"
    )

    val onVisualPress: (Boolean, Float) -> Unit = remember {
        { down, colFrac ->
            if (down) {
                pressedColumnState.value = colFrac
                isAnyKeyPressed = true
            } else {
                isAnyKeyPressed = false
            }
        }
    }

    val onShowPreview: (KeyPreviewRequest?) -> Unit = remember {
        { req -> activePreview = req }
    }

    val trayBg = when (style) {
        DesignStyle.LIQUID_GLASS -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.80f) else palette.surfaceBase.copy(alpha = 0.72f)
        DesignStyle.GLASSMORPHISM -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.88f) else palette.surfaceBase.copy(alpha = 0.82f)
        DesignStyle.NEUMORPHISM -> palette.surfaceBase
        DesignStyle.CLAYMORPHISM -> palette.surfaceAlt
        DesignStyle.TYPEWRITER -> Color.Transparent
    }

    val hGap = if (isTypewriter) 0.dp else 4.dp
    val twFont = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default
    val barTextColor = if (isTypewriter) tw.inkPrimary else palette.keyText
    val barHintColor = if (isTypewriter) tw.inkHint else palette.keyHint

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isTypewriter) Modifier else Modifier.background(trayBg))
    ) {
        val keyboardWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val rowStepPx = with(LocalDensity.current) { (rowHeight + if (isTypewriter) 4.dp else 5.dp).toPx() }
        val topHeaderOffsetPx = with(LocalDensity.current) { 78.dp.toPx() }

        if (isTypewriter) {
            TypewriterTrayBackground(
                colors = tw,
                pressedColumnState = { pressedColumnState.value },
                dipState = { rodDipState.value },
                spaceDipState = { spaceDipState.value },
                topChromeHeightDp = 72f,
                showSlots = state.mode != KeyboardMode.EMOJI,
                modifier = Modifier.matchParentSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isTypewriter) 3.dp else 4.dp,
                    vertical = if (isTypewriter) 4.dp else 5.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isTypewriter) 4.dp else 5.dp)
        ) {
            // 1. ALWAYS-VISIBLE top bar: [অভ্র | প্রভাত | EN] + Settings shortcut icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTypewriter) 3.dp else 6.dp)
            ) {
                ModeChip(
                    label = "অভ্র",
                    active = state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.AVRO,
                    style = style,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectBanglaLayout(BanglaLayoutMode.AVRO) }
                )
                ModeChip(
                    label = "প্রভাত",
                    active = state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT,
                    style = style,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectBanglaLayout(BanglaLayoutMode.PROBHAT) }
                )
                ModeChip(
                    label = "EN",
                    active = state.mode == KeyboardMode.ENGLISH,
                    style = style,
                    palette = palette,
                    modifier = Modifier.weight(0.85f),
                    onClick = { onSelectMode(KeyboardMode.ENGLISH) }
                )
                // Settings shortcut icon button
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Open Lipi Keyboard Settings"
                        }
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    SettingsGearIcon(
                        color = barTextColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 2. Fixed-height suggestion strip (never collapses — keyboard height NEVER jumps!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTypewriter) 2.dp else 6.dp)
            ) {
                when {
                    state.isNoSuggestionField -> {
                        Text(
                            text = if (state.isPasswordField) "Password input — direct mode"
                            else "Direct input — suggestions off",
                            color = barHintColor,
                            fontFamily = twFont,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                    state.suggestions.isNotEmpty() -> {
                        state.suggestions.forEachIndexed { index, candidate ->
                            if (isTypewriter && index > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(16.dp)
                                        .background(tw.barDivider)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .then(
                                        if (isTypewriter) {
                                            Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(
                                                    if (index == 0) tw.accent.copy(alpha = if (tw.isDark) 0.24f else 0.14f)
                                                    else Color.Transparent
                                                )
                                        } else {
                                            Modifier.lipiSurface(
                                                designStyle = style,
                                                palette = palette,
                                                kind = if (index == 0) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                                                cornerRadiusOverride = 7.dp
                                            )
                                        }
                                    )
                                    .clickable { onSuggestionPick(candidate) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = candidate,
                                    color = if (index == 0 && !isTypewriter) palette.accentText else barTextColor,
                                    fontFamily = twFont,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    else -> {
                        // Subtle idle spacer text so the fixed bar looks intentional & calm
                        Text(
                            text = if (state.mode == KeyboardMode.BANGLA) {
                                if (state.banglaLayout == BanglaLayoutMode.AVRO) "অভ্র ফোনেটিক" else "প্রভাত"
                            } else {
                                "English"
                            },
                            color = barHintColor.copy(alpha = 0.65f),
                            fontFamily = twFont,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
            }

            if (state.mode == KeyboardMode.EMOJI) {
                EmojiPanelView(
                    selectedCategory = state.emojiCategory,
                    searchQuery = state.emojiSearchQuery,
                    isSearchFocused = state.isEmojiSearchFocused,
                    recents = settings.recentEmojis,
                    designStyle = style,
                    palette = palette,
                    onCategorySelected = onEmojiCategorySelected,
                    onEmojiSelected = onEmojiSelected,
                    onSearchToggle = onEmojiSearchToggle,
                    onBackspace = onEmojiBackspace,
                    onDeleteWordRepeat = onEmojiDeleteWord,
                    onBackspaceRepeatTick = onBackspaceRepeatTick,
                    onBackToKeyboard = onCloseEmoji
                )
                return@Column
            }

            // Visible slot throat above Row 1 exposing the 10 softer CNC-milled typebar pockets
            if (isTypewriter) {
                Spacer(modifier = Modifier.height(22.dp))
            }

            var currentRowIdx = 0

            // Probhat kar/hasanta strip (9 evenly spaced keys — duplicate danda removed) OR optional number row
            if (state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT) {
                KeyRow(
                    keys = ProbhatLayout.extraKarRow,
                    rowHeight = rowHeight * 0.80f,
                    style = style,
                    palette = palette,
                    hGap = hGap,
                    rowFromTop = currentRowIdx++,
                    onPressDown = onKeyPressDown,
                    onVisualPress = onVisualPress,
                    onShowPreview = onShowPreview,
                    onKeyPress = onKeyPress,
                    onLongPressHint = onLongPressHint
                )
            } else if (settings.showNumberRow && state.mode != KeyboardMode.SYMBOLS_1) {
                val numbers = if (state.mode == KeyboardMode.BANGLA) ProbhatLayout.numberRow else EnglishQwertyLayout.numberRow
                KeyRow(
                    keys = numbers,
                    rowHeight = rowHeight * 0.80f,
                    style = style,
                    palette = palette,
                    hGap = hGap,
                    rowFromTop = currentRowIdx++,
                    onPressDown = onKeyPressDown,
                    onVisualPress = onVisualPress,
                    onShowPreview = onShowPreview,
                    onKeyPress = onKeyPress,
                    onLongPressHint = onLongPressHint
                )
            }

            val rows = when (state.mode) {
                KeyboardMode.BANGLA -> if (state.banglaLayout == BanglaLayoutMode.PROBHAT) {
                    ProbhatLayout.rows(state.isShifted)
                } else {
                    EnglishQwertyLayout.rows(state.isShifted)
                }
                KeyboardMode.ENGLISH -> EnglishQwertyLayout.rows(state.isShifted)
                KeyboardMode.SYMBOLS_1 -> EnglishQwertyLayout.symbolsPage1
                KeyboardMode.SYMBOLS_2 -> EnglishQwertyLayout.symbolsPage2
                KeyboardMode.EMOJI -> emptyList()
            }

            if (rows.size >= 3) {
                KeyRow(
                    keys = rows[0],
                    rowHeight = rowHeight,
                    style = style,
                    palette = palette,
                    hGap = hGap,
                    rowFromTop = currentRowIdx++,
                    onPressDown = onKeyPressDown,
                    onVisualPress = onVisualPress,
                    onShowPreview = onShowPreview,
                    onKeyPress = onKeyPress,
                    onLongPressHint = onLongPressHint
                )
                KeyRow(
                    keys = rows[1],
                    rowHeight = rowHeight,
                    style = style,
                    palette = palette,
                    hGap = hGap,
                    horizontalInset = if (isTypewriter) 14.dp else 12.dp,
                    rowFromTop = currentRowIdx++,
                    onPressDown = onKeyPressDown,
                    onVisualPress = onVisualPress,
                    onShowPreview = onShowPreview,
                    onKeyPress = onKeyPress,
                    onLongPressHint = onLongPressHint
                )

                val isSymbolLayer = state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2
                val shiftSpec = if (isSymbolLayer) {
                    KeySpec("sym", "", action = KeyAction.MODE_SYMBOLS)
                } else {
                    KeySpec("shift", "", action = KeyAction.SHIFT)
                }
                val backspaceSpec = KeySpec("⌫", "", action = KeyAction.BACKSPACE)
                val shiftIcon = when {
                    isSymbolLayer -> TypewriterGlyphIcon.NONE
                    state.isCapsLocked -> TypewriterGlyphIcon.CAPS_LOCK
                    state.isShifted -> TypewriterGlyphIcon.SHIFT_ACTIVE
                    else -> TypewriterGlyphIcon.SHIFT
                }
                val row3Idx = currentRowIdx++

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    KeycapSurface(
                        label = if (state.mode == KeyboardMode.SYMBOLS_1) "=\\<"
                        else if (state.mode == KeyboardMode.SYMBOLS_2) "123"
                        else if (state.isCapsLocked) "⇪"
                        else "⇧",
                        accessibilityLabel = "Shift",
                        kind = if (state.isShifted) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                        capShape = TypewriterCapShape.PILL,
                        glyphIcon = if (isTypewriter) shiftIcon else TypewriterGlyphIcon.NONE,
                        designStyle = style,
                        palette = palette,
                        showPopupPreview = false,
                        columnFraction = 0.06f,
                        rowFromTop = row3Idx,
                        modifier = Modifier.weight(1.45f).height(rowHeight),
                        onPressDown = { onKeyPressDown(shiftSpec) },
                        onVisualPressChanged = onVisualPress,
                        onShowPreview = onShowPreview,
                        onTap = { onKeyPress(shiftSpec) }
                    )
                    rows[2].forEachIndexed { idx, key ->
                        val frac = (idx + 1.5f) / (rows[2].size + 3f)
                        KeycapSurface(
                            label = key.label,
                            hint = key.hint,
                            accessibilityLabel = key.accessibilityLabel,
                            kind = KeyVisualKind.CHAR,
                            capShape = TypewriterCapShape.ROUND,
                            designStyle = style,
                            palette = palette,
                            columnFraction = frac,
                            rowFromTop = row3Idx,
                            modifier = Modifier.weight(1f).height(rowHeight),
                            onPressDown = { onKeyPressDown(key) },
                            onVisualPressChanged = onVisualPress,
                            onShowPreview = onShowPreview,
                            onTap = { onKeyPress(key) },
                            onLongPressHint = onLongPressHint
                        )
                    }
                    KeycapSurface(
                        label = "⌫",
                        accessibilityLabel = "Backspace",
                        kind = KeyVisualKind.BACKSPACE,
                        capShape = TypewriterCapShape.PILL,
                        glyphIcon = if (isTypewriter) TypewriterGlyphIcon.BACKSPACE else TypewriterGlyphIcon.NONE,
                        designStyle = style,
                        palette = palette,
                        showPopupPreview = false,
                        repeatOnHold = true,
                        columnFraction = 0.94f,
                        rowFromTop = row3Idx,
                        modifier = Modifier.weight(1.45f).height(rowHeight),
                        onPressDown = { onKeyPressDown(backspaceSpec) },
                        onVisualPressChanged = onVisualPress,
                        onShowPreview = onShowPreview,
                        onTap = { onKeyPress(backspaceSpec) },
                        onDeleteWordRepeat = onDeleteWordRepeat,
                        onBackspaceRepeatTick = onBackspaceRepeatTick
                    )
                }
            }

            // Bottom control row: [123] [Emoji (ONLY one!)] [Globe cycle/chooser] [Space] [. / ।] [Enter]
            val symSpec = KeySpec(
                label = "mode",
                output = "",
                action = if (state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2) {
                    KeyAction.MODE_ALPHA
                } else {
                    KeyAction.MODE_SYMBOLS
                }
            )
            val emojiSpec = KeySpec("emoji", "", action = KeyAction.EMOJI_PANEL)
            val langSpec = KeySpec("lang", "", action = KeyAction.LANGUAGE_SWITCH)
            val spaceSpec = KeySpec("space", " ", action = KeyAction.SPACE)
            val isBangla = state.mode == KeyboardMode.BANGLA
            val dandaOutput = TypingHelpers.primaryPeriodOutput(isBangla)
            val periodSpec = KeySpec(
                label = dandaOutput,
                output = dandaOutput,
                hint = if (isBangla) "॥" else ",",
                accessibilityLabel = if (isBangla) "Danda" else "Period"
            )
            val enterSpec = KeySpec("enter", "", action = KeyAction.ENTER)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(hGap)
            ) {
                KeycapSurface(
                    label = if (state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2) "ABC" else if (isTypewriter) "123" else "?123",
                    accessibilityLabel = "Switch symbols",
                    kind = KeyVisualKind.FUNCTION,
                    capShape = TypewriterCapShape.PILL,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.08f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(1.32f).height(rowHeight),
                    onPressDown = { onKeyPressDown(symSpec) },
                    onVisualPressChanged = onVisualPress,
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(symSpec) }
                )
                KeycapSurface(
                    label = "😊",
                    accessibilityLabel = "Emoji panel",
                    kind = KeyVisualKind.FUNCTION,
                    capShape = TypewriterCapShape.ROUND,
                    glyphIcon = TypewriterGlyphIcon.EMOJI,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.19f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(1f).height(rowHeight),
                    onPressDown = { onKeyPressDown(emojiSpec) },
                    onVisualPressChanged = onVisualPress,
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(emojiSpec) }
                )
                KeycapSurface(
                    label = "🌐",
                    accessibilityLabel = "Cycle language (long-press for chooser)",
                    kind = KeyVisualKind.FUNCTION,
                    capShape = TypewriterCapShape.ROUND,
                    glyphIcon = TypewriterGlyphIcon.GLOBE,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.28f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(1f).height(rowHeight),
                    onPressDown = { onKeyPressDown(langSpec) },
                    onVisualPressChanged = onVisualPress,
                    onShowPreview = onShowPreview,
                    onTap = onCycleLanguage,
                    onLongPressAction = { onToggleModeChooser(true) }
                )
                KeycapSurface(
                    label = if (isBangla) {
                        if (state.banglaLayout == BanglaLayoutMode.AVRO) "অভ্র বাংলা" else "প্রভাত বাংলা"
                    } else {
                        "English"
                    },
                    accessibilityLabel = "Space",
                    kind = KeyVisualKind.CHAR,
                    capShape = TypewriterCapShape.SPACEBAR,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.50f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(3.75f).height(rowHeight),
                    onPressDown = {
                        isSpacePressed = true
                        onKeyPressDown(spaceSpec)
                    },
                    onVisualPressChanged = { down, frac ->
                        isSpacePressed = down
                        onVisualPress(down, frac)
                    },
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(spaceSpec) }
                )
                KeycapSurface(
                    label = periodSpec.label,
                    hint = periodSpec.hint,
                    accessibilityLabel = periodSpec.accessibilityLabel,
                    kind = KeyVisualKind.FUNCTION,
                    capShape = TypewriterCapShape.ROUND,
                    designStyle = style,
                    palette = palette,
                    columnFraction = 0.78f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(0.95f).height(rowHeight),
                    onPressDown = { onKeyPressDown(periodSpec) },
                    onVisualPressChanged = onVisualPress,
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(periodSpec) },
                    onLongPressHint = onLongPressHint
                )
                KeycapSurface(
                    label = state.enterLabel,
                    accessibilityLabel = "Enter",
                    kind = if (isTypewriter) KeyVisualKind.FUNCTION else KeyVisualKind.ACCENT,
                    capShape = TypewriterCapShape.PILL,
                    glyphIcon = if (isTypewriter) TypewriterGlyphIcon.ENTER else TypewriterGlyphIcon.NONE,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.92f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(1.52f).height(rowHeight),
                    onPressDown = { onKeyPressDown(enterSpec) },
                    onVisualPressChanged = onVisualPress,
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(enterSpec) }
                )
            }

            if (isTypewriter) {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // ONE shared key preview overlay (replaces per-key Popup windows)
        val preview = activePreview
        if (preview != null && state.mode != KeyboardMode.EMOJI) {
            val previewWidthPx = with(LocalDensity.current) { 46.dp.toPx() }
            val previewHeightPx = with(LocalDensity.current) { 48.dp.toPx() }
            val targetX = (preview.columnFraction * keyboardWidthPx - previewWidthPx * 0.5f)
                .coerceIn(8f, (keyboardWidthPx - previewWidthPx - 8f).coerceAtLeast(8f))
            val targetY = (topHeaderOffsetPx + preview.rowFromTop * rowStepPx - previewHeightPx - 8f)
                .coerceAtLeast(4f)

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = targetX
                        translationY = targetY
                    }
                    .size(width = 46.dp, height = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isTypewriter) tw.popupBg else palette.keyBg)
                    .border(
                        width = 1.5.dp,
                        color = if (isTypewriter) tw.popupBorder else palette.accent,
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preview.label,
                    color = if (isTypewriter) tw.inkPrimary else palette.keyText,
                    fontFamily = twFont,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Globe long-press Mode Chooser overlay
        if (state.showModeChooser) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable { onToggleModeChooser(false) },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isTypewriter) tw.trayTop else palette.surfaceBase)
                        .border(1.5.dp, if (isTypewriter) tw.accent else palette.accent, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Choose input language",
                        fontFamily = twFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = barTextColor
                    )
                    ChooserOptionRow(
                        label = "অভ্র — Avro Phonetic",
                        active = state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.AVRO,
                        accent = if (isTypewriter) tw.accent else palette.accent,
                        accentInk = if (isTypewriter) tw.accentInk else palette.accentText,
                        textColor = barTextColor,
                        fontFamily = twFont,
                        onClick = {
                            onToggleModeChooser(false)
                            onSelectBanglaLayout(BanglaLayoutMode.AVRO)
                        }
                    )
                    ChooserOptionRow(
                        label = "প্রভাত — Probhat Layout",
                        active = state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT,
                        accent = if (isTypewriter) tw.accent else palette.accent,
                        accentInk = if (isTypewriter) tw.accentInk else palette.accentText,
                        textColor = barTextColor,
                        fontFamily = twFont,
                        onClick = {
                            onToggleModeChooser(false)
                            onSelectBanglaLayout(BanglaLayoutMode.PROBHAT)
                        }
                    )
                    ChooserOptionRow(
                        label = "EN — English QWERTY",
                        active = state.mode == KeyboardMode.ENGLISH,
                        accent = if (isTypewriter) tw.accent else palette.accent,
                        accentInk = if (isTypewriter) tw.accentInk else palette.accentText,
                        textColor = barTextColor,
                        fontFamily = twFont,
                        onClick = {
                            onToggleModeChooser(false)
                            onSelectMode(KeyboardMode.ENGLISH)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChooserOptionRow(
    label: String,
    active: Boolean,
    accent: Color,
    accentInk: Color,
    textColor: Color,
    fontFamily: FontFamily,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent else textColor.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            fontFamily = fontFamily,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) accentInk else textColor
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    style: DesignStyle,
    palette: LipiPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isTypewriter = style == DesignStyle.TYPEWRITER
    val tw = TypewriterTheme.forPalette(palette)
    Box(
        modifier = modifier
            .height(28.dp)
            .then(
                if (isTypewriter) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) tw.barActiveChip else tw.faceTop.copy(alpha = 0.35f))
                } else {
                    Modifier.lipiSurface(
                        designStyle = style,
                        palette = palette,
                        kind = if (active) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                        pressed = active,
                        cornerRadiusOverride = 8.dp
                    )
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isTypewriter) {
                if (active) tw.accentInk else tw.inkPrimary
            } else if (active) {
                palette.accentText
            } else {
                palette.keyText
            },
            fontFamily = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun SettingsGearIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val outerR = size.minDimension * 0.44f
        val innerR = size.minDimension * 0.24f
        val ringR = size.minDimension * 0.32f
        val toothW = size.minDimension * 0.13f

        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val sx = cx + (ringR * cos(angle)).toFloat()
            val sy = cy + (ringR * sin(angle)).toFloat()
            val ex = cx + (outerR * cos(angle)).toFloat()
            val ey = cy + (outerR * sin(angle)).toFloat()
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = toothW, cap = StrokeCap.Round)
        }
        drawCircle(color = color, radius = innerR, center = Offset(cx, cy), style = Stroke(width = toothW * 0.9f))
    }
}

@Composable
private fun KeyRow(
    keys: List<KeySpec>,
    rowHeight: Dp,
    style: DesignStyle,
    palette: LipiPalette,
    hGap: Dp,
    horizontalInset: Dp = 0.dp,
    rowFromTop: Int,
    onPressDown: (KeySpec) -> Unit,
    onVisualPress: (Boolean, Float) -> Unit,
    onShowPreview: (KeyPreviewRequest?) -> Unit,
    onKeyPress: (KeySpec) -> Unit,
    onLongPressHint: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalInset),
        horizontalArrangement = Arrangement.spacedBy(hGap)
    ) {
        val count = keys.size.coerceAtLeast(1)
        keys.forEachIndexed { idx, key ->
            val colFrac = (idx + 0.5f) / count.toFloat()
            KeycapSurface(
                label = key.label,
                hint = key.hint,
                accessibilityLabel = key.accessibilityLabel,
                kind = if (key.action == KeyAction.HASANTA) KeyVisualKind.FUNCTION else KeyVisualKind.CHAR,
                capShape = TypewriterCapShape.ROUND,
                designStyle = style,
                palette = palette,
                columnFraction = colFrac,
                rowFromTop = rowFromTop,
                modifier = Modifier.weight(key.weight).height(rowHeight),
                onPressDown = { onPressDown(key) },
                onVisualPressChanged = onVisualPress,
                onShowPreview = onShowPreview,
                onTap = { onKeyPress(key) },
                onLongPressHint = onLongPressHint
            )
        }
    }
}
