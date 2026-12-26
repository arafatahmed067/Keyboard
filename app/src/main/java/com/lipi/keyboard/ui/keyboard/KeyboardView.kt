package com.lipi.keyboard.ui.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.lipi.keyboard.clipboard.ClipboardEntry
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
    bottomInsetPx: Int = 0,
    onKeyPressDown: (KeySpec) -> Unit = {},
    onKeyPress: (KeySpec) -> Unit,
    onDeleteWordRepeat: () -> Unit = {},
    onBackspaceRepeatTick: () -> Unit = {},
    onSwipeSelectStart: () -> Unit = {},
    onSwipeSelectDelta: (Float) -> Unit = {},
    onSwipeSelectHoverSaveChanged: (Boolean) -> Unit = {},
    onSwipeSelectEnd: (Boolean) -> Unit = {},
    onLongPressHint: (String) -> Unit = {},
    onSuggestionPick: (String) -> Unit,
    onSelectBanglaLayout: (BanglaLayoutMode) -> Unit,
    onSelectMode: (KeyboardMode) -> Unit,
    onCycleLanguage: () -> Unit = {},
    onToggleModeChooser: (Boolean) -> Unit = {},
    onToggleClipboard: () -> Unit = {},
    onClipboardPaste: (ClipboardEntry) -> Unit = {},
    onClipboardTogglePin: (Long) -> Unit = {},
    onClipboardDelete: (Long) -> Unit = {},
    onClipboardClearRecent: () -> Unit = {},
    onClipboardRefreshExpired: () -> Unit = {},
    onCloseClipboard: () -> Unit = {},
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
    val density = LocalDensity.current
    val rowHeight = (52f * settings.heightScale).dp
    val rowGap = 9.dp
    val topBarHeight = 38.dp
    val topBreathingRoom = 7.dp
    val bottomBreathingRoom = 8.dp
    val bottomInsetDp = with(density) { bottomInsetPx.coerceAtLeast(0).toDp() }

    // Match panel height (Emoji / Clipboard) to the exact keyboard body height
    val hasExtraTopRow = (state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT) ||
        (settings.showNumberRow && state.mode != KeyboardMode.SYMBOLS_1)
    val extraTopRowHeight = if (hasExtraTopRow) (rowHeight * 0.82f + rowGap) else 0.dp
    val slotThroatHeight = if (isTypewriter) 18.dp else 0.dp
    val panelBodyHeight = (rowHeight * 4f) + (rowGap * 3f) + extraTopRowHeight + slotThroatHeight

    // State objects passed as lambdas — NEVER read `.value` during composition!
    val pressedColumnState = remember { mutableStateOf<Float?>(null) }
    var isAnyKeyPressed by remember { mutableStateOf(false) }
    var isSpacePressed by remember { mutableStateOf(false) }
    var activePreview by remember { mutableStateOf<KeyPreviewRequest?>(null) }
    var saveToClipboardChipBounds by remember { mutableStateOf<Rect?>(null) }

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
        DesignStyle.LIQUID_GLASS -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.86f) else palette.surfaceBase.copy(alpha = 0.78f)
        DesignStyle.GLASSMORPHISM -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.92f) else palette.surfaceBase.copy(alpha = 0.86f)
        DesignStyle.NEUMORPHISM -> palette.surfaceBase
        DesignStyle.CLAYMORPHISM -> palette.surfaceAlt
        DesignStyle.TYPEWRITER -> Color.Transparent
    }

    // Keep row spacing at 0dp so every key cell owns half the visual gap on each side (zero dead zones)
    val hGap = 0.dp
    val twFont = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default
    val barTextColor = if (isTypewriter) tw.inkPrimary else palette.keyText
    val barHintColor = if (isTypewriter) tw.inkHint else palette.keyHint
    val accentColor = if (isTypewriter) tw.accent else palette.accent
    val accentInk = if (isTypewriter) tw.accentInk else palette.accentText
    val isPanelMode = state.mode == KeyboardMode.EMOJI || state.mode == KeyboardMode.CLIPBOARD

    val currentModeLabel = when {
        state.isPasswordField -> "EN"
        state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT -> "প্রভাত"
        state.mode == KeyboardMode.BANGLA -> "অভ্র"
        state.mode == KeyboardMode.ENGLISH -> "EN"
        settings.lastLanguage == com.lipi.keyboard.settings.PreferredInputLanguage.ENGLISH -> "EN"
        state.banglaLayout == BanglaLayoutMode.PROBHAT -> "প্রভাত"
        else -> "অভ্র"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isTypewriter) Modifier else Modifier.background(trayBg))
    ) {
        val keyboardWidthPx = with(density) { maxWidth.toPx() }
        val rowStepPx = with(density) { (rowHeight + rowGap).toPx() }
        val topHeaderOffsetPx = with(density) { (6.dp + topBarHeight + topBreathingRoom + slotThroatHeight).toPx() }

        // Background ALWAYS fills behind Android's system navigation bar buttons.
        if (isTypewriter) {
            TypewriterTrayBackground(
                colors = tw,
                pressedColumnState = { pressedColumnState.value },
                dipState = { rodDipState.value },
                spaceDipState = { spaceDipState.value },
                topChromeHeightDp = 46f,
                bottomInsetPx = bottomInsetPx.coerceAtLeast(0).toFloat(),
                bottomBreathingDp = bottomBreathingRoom.value,
                showSlots = !isPanelMode,
                modifier = Modifier.matchParentSize()
            )
        }

        // All interactive keyboard content sits strictly ABOVE bottomInsetDp (applied ONCE here).
        // The area below bottomBreathingRoom is a plain continuation of the keyboard background.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 3.dp,
                    end = 3.dp,
                    top = 6.dp,
                    bottom = bottomBreathingRoom + bottomInsetDp
                )
        ) {
            // Single organized top bar: [Mode button] [suggestions area] [Clipboard icon] [Settings icon]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBarHeight)
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Single Mode Button (opens compact dropdown; locked to EN in password fields)
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .then(
                            if (isTypewriter) {
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (state.showModeChooser) accentColor
                                        else tw.faceTop.copy(alpha = 0.65f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (state.showModeChooser) accentColor else tw.chromeMid.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                            } else {
                                Modifier.lipiSurface(
                                    designStyle = style,
                                    palette = palette,
                                    kind = if (state.showModeChooser) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                                    pressed = state.showModeChooser,
                                    cornerRadiusOverride = 8.dp
                                )
                            }
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = "Input mode: $currentModeLabel"
                        }
                        .clickable(enabled = !state.isPasswordField) {
                            onToggleModeChooser(!state.showModeChooser)
                        }
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = currentModeLabel,
                            color = if (state.showModeChooser) accentInk else barTextColor,
                            fontFamily = twFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        if (!state.isPasswordField) {
                            ChevronDownIcon(
                                color = if (state.showModeChooser) accentInk else barTextColor.copy(alpha = 0.72f),
                                flipped = state.showModeChooser,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                // 2. Middle Suggestions / Swipe-select Save Chip / Notice Area (icons stay fixed!)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.swipeSelectActive && !state.isPasswordField -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Save to clipboard drop target chip (drag finger up here and release)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .onGloballyPositioned { coords ->
                                            saveToClipboardChipBounds = coords.boundsInRoot()
                                        }
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (state.isHoveringSaveToClipboard) accentColor
                                            else accentColor.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                        )
                                        .border(
                                            width = if (state.isHoveringSaveToClipboard) 1.5.dp else 1.dp,
                                            color = accentColor,
                                            shape = RoundedCornerShape(9.dp)
                                        )
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.isHoveringSaveToClipboard) {
                                            "Release to save!"
                                        } else if (state.swipeSelectedCount > 0) {
                                            "Save to clipboard (${state.swipeSelectedCount})"
                                        } else {
                                            "Save to clipboard"
                                        },
                                        color = if (state.isHoveringSaveToClipboard) accentInk else barTextColor,
                                        fontFamily = twFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (state.swipeSelectionUnsupportedFallback && state.swipeSelectedPreview.isNotEmpty()) {
                                    Text(
                                        text = state.swipeSelectedPreview.takeLast(8),
                                        color = accentColor,
                                        fontFamily = twFont,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                        state.swipeSelectActive && state.isPasswordField -> {
                            Text(
                                text = "Selected: ${state.swipeSelectedCount}",
                                color = barHintColor,
                                fontFamily = twFont,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        !state.clipboardNotice.isNullOrEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentColor.copy(alpha = if (palette.isDark) 0.26f else 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = state.clipboardNotice,
                                    color = barTextColor,
                                    fontFamily = twFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        state.isNoSuggestionField -> {
                            Text(
                                text = if (state.isPasswordField) "Password • direct"
                                else "Suggestions off",
                                color = barHintColor,
                                fontFamily = twFont,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        state.suggestions.isNotEmpty() -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isTypewriter) 2.dp else 4.dp)
                            ) {
                                state.suggestions.take(3).forEachIndexed { index, candidate ->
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
                                            .height(29.dp)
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
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = candidate,
                                            color = if (index == 0 && !isTypewriter) palette.accentText else barTextColor,
                                            fontFamily = twFont,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            Spacer(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                // 3. Clipboard icon button (fixed position)
                val clipboardActive = state.mode == KeyboardMode.CLIPBOARD
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (clipboardActive) accentColor.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                            else Color.Transparent
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = "Open Clipboard"
                        }
                        .clickable(onClick = onToggleClipboard),
                    contentAlignment = Alignment.Center
                ) {
                    ClipboardVectorIcon(
                        color = if (clipboardActive) accentColor else barTextColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // 4. Settings icon button (fixed position)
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

            // Calm 7dp breathing room between top bar and first key row / panel
            Spacer(modifier = Modifier.height(topBreathingRoom))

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
                    onBackToKeyboard = onCloseEmoji,
                    panelHeight = panelBodyHeight.coerceAtLeast(210.dp)
                )
                return@Column
            }

            if (state.mode == KeyboardMode.CLIPBOARD) {
                ClipboardPanelView(
                    entries = state.clipboardEntries,
                    panelHeight = panelBodyHeight.coerceAtLeast(210.dp),
                    designStyle = style,
                    palette = palette,
                    onPasteEntry = onClipboardPaste,
                    onTogglePin = onClipboardTogglePin,
                    onDeleteEntry = onClipboardDelete,
                    onClearRecent = onClipboardClearRecent,
                    onRefreshExpired = onClipboardRefreshExpired,
                    onBackToKeyboard = onCloseClipboard
                )
                return@Column
            }

            // Clear save chip bounds when swipe selection is not active
            if (!state.swipeSelectActive && saveToClipboardChipBounds != null) {
                saveToClipboardChipBounds = null
            }

            // Slot throat above row 1 shows the type-bar pockets
            if (isTypewriter) {
                Spacer(modifier = Modifier.height(slotThroatHeight))
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(rowGap)
            ) {
            var currentRowIdx = 0

            // Probhat kar/hasanta strip (9 evenly spaced keys) OR optional number row
            if (state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT) {
                KeyRow(
                    keys = ProbhatLayout.extraKarRow,
                    rowHeight = rowHeight * 0.82f,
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
                    rowHeight = rowHeight * 0.82f,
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
                KeyboardMode.EMOJI, KeyboardMode.CLIPBOARD -> emptyList()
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
                    horizontalInset = if (isTypewriter) 16.dp else 14.dp,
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
                        accessibilityLabel = "Backspace (slide left to select and delete)",
                        kind = KeyVisualKind.BACKSPACE,
                        capShape = TypewriterCapShape.PILL,
                        glyphIcon = if (isTypewriter) TypewriterGlyphIcon.BACKSPACE else TypewriterGlyphIcon.NONE,
                        designStyle = style,
                        palette = palette,
                        showPopupPreview = false,
                        repeatOnHold = true,
                        enableSwipeSelect = true,
                        saveToClipboardChipBounds = if (!state.isPasswordField) saveToClipboardChipBounds else null,
                        columnFraction = 0.94f,
                        rowFromTop = row3Idx,
                        modifier = Modifier.weight(1.45f).height(rowHeight),
                        onPressDown = { onKeyPressDown(backspaceSpec) },
                        onVisualPressChanged = onVisualPress,
                        onShowPreview = onShowPreview,
                        onTap = { onKeyPress(backspaceSpec) },
                        onDeleteWordRepeat = onDeleteWordRepeat,
                        onBackspaceRepeatTick = onBackspaceRepeatTick,
                        onSwipeSelectStart = onSwipeSelectStart,
                        onSwipeSelectDelta = onSwipeSelectDelta,
                        onSwipeSelectHoverSaveChanged = onSwipeSelectHoverSaveChanged,
                        onSwipeSelectEnd = onSwipeSelectEnd
                    )
                }
            }

            // Bottom control row: [123] [Emoji] [Space (expanded, long-press cycles mode)] [. / ।] [Enter]
            // (Globe key removed; freed width given to Space bar!)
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
                    modifier = Modifier.weight(1.28f).height(rowHeight),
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
                    label = if (isBangla) {
                        if (state.banglaLayout == BanglaLayoutMode.AVRO) "অভ্র বাংলা" else "প্রভাত বাংলা"
                    } else {
                        "English"
                    },
                    accessibilityLabel = "Space (long-press to switch language)",
                    kind = KeyVisualKind.CHAR,
                    capShape = TypewriterCapShape.SPACEBAR,
                    designStyle = style,
                    palette = palette,
                    showPopupPreview = false,
                    columnFraction = 0.50f,
                    rowFromTop = currentRowIdx,
                    modifier = Modifier.weight(4.75f).height(rowHeight),
                    onPressDown = {
                        isSpacePressed = true
                        onKeyPressDown(spaceSpec)
                    },
                    onVisualPressChanged = { down, frac ->
                        isSpacePressed = down
                        onVisualPress(down, frac)
                    },
                    onShowPreview = onShowPreview,
                    onTap = { onKeyPress(spaceSpec) },
                    onLongPressAction = if (state.isPasswordField) null else onCycleLanguage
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
                    glyphIcon = if (isTypewriter && state.enterLabel == "↵") TypewriterGlyphIcon.ENTER else TypewriterGlyphIcon.NONE,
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
            }
        }

        // ONE shared key preview overlay (replaces per-key Popup windows)
        val preview = activePreview
        if (preview != null && !isPanelMode) {
            val previewWidthPx = with(density) { 46.dp.toPx() }
            val previewHeightPx = with(density) { 48.dp.toPx() }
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

        // Compact Mode Dropdown Panel anchored under the Mode Button
        if (state.showModeChooser && !state.isPasswordField) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggleModeChooser(false) }
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 47.dp)
                        .width(214.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isTypewriter) tw.trayTop else palette.surfaceBase)
                        .border(
                            width = 1.25.dp,
                            color = accentColor.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* consume taps inside dropdown */ }
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ChooserOptionRow(
                        label = "অভ্র — Avro",
                        active = currentModeLabel == "অভ্র",
                        accent = accentColor,
                        accentInk = accentInk,
                        textColor = barTextColor,
                        fontFamily = twFont,
                        onClick = {
                            onToggleModeChooser(false)
                            onSelectBanglaLayout(BanglaLayoutMode.AVRO)
                        }
                    )
                    ChooserOptionRow(
                        label = "প্রভাত — Probhat",
                        active = currentModeLabel == "প্রভাত",
                        accent = accentColor,
                        accentInk = accentInk,
                        textColor = barTextColor,
                        fontFamily = twFont,
                        onClick = {
                            onToggleModeChooser(false)
                            onSelectBanglaLayout(BanglaLayoutMode.PROBHAT)
                        }
                    )
                    ChooserOptionRow(
                        label = "EN — English",
                        active = currentModeLabel == "EN",
                        accent = accentColor,
                        accentInk = accentInk,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) accent else textColor.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = fontFamily,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) accentInk else textColor
        )
        if (active) {
            Text(
                text = "✓",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accentInk
            )
        }
    }
}

@Composable
private fun ChevronDownIcon(
    color: Color,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (flipped) {
                moveTo(w * 0.14f, h * 0.68f)
                lineTo(w * 0.50f, h * 0.30f)
                lineTo(w * 0.86f, h * 0.68f)
            } else {
                moveTo(w * 0.14f, h * 0.32f)
                lineTo(w * 0.50f, h * 0.70f)
                lineTo(w * 0.86f, h * 0.32f)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = w * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
