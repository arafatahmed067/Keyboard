package com.lipi.keyboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.engine.EmojiCategory
import com.lipi.keyboard.engine.EnglishQwertyLayout
import com.lipi.keyboard.engine.KeyAction
import com.lipi.keyboard.engine.KeySpec
import com.lipi.keyboard.engine.ProbhatLayout
import com.lipi.keyboard.ime.KeyboardMode
import com.lipi.keyboard.ime.KeyboardUiState
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette

@Composable
fun LipiKeyboardView(
    state: KeyboardUiState,
    settings: KeyboardSettings,
    onKeyPress: (KeySpec) -> Unit,
    onSuggestionPick: (String) -> Unit,
    onSelectBanglaLayout: (BanglaLayoutMode) -> Unit,
    onSelectMode: (KeyboardMode) -> Unit,
    onEmojiSelected: (String) -> Unit,
    onEmojiCategorySelected: (EmojiCategory) -> Unit,
    onEmojiSearchToggle: (Boolean) -> Unit,
    onCloseEmoji: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = settings.palette
    val style = settings.designStyle
    val rowHeight = (46f * settings.heightScale).dp

    val trayBg = when (style) {
        DesignStyle.LIQUID_GLASS -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.78f) else palette.surfaceBase.copy(alpha = 0.68f)
        DesignStyle.GLASSMORPHISM -> if (palette.isDark) palette.surfaceAlt.copy(alpha = 0.86f) else palette.surfaceBase.copy(alpha = 0.80f)
        DesignStyle.NEUMORPHISM -> palette.surfaceBase
        DesignStyle.CLAYMORPHISM -> palette.surfaceAlt
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(trayBg)
            .navigationBarsPadding()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Inline 4-mode switcher / Suggestion bar (fully themed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (state.isPasswordField) {
                Text(
                    text = "Password input — direct mode",
                    color = palette.keyHint,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            } else if (state.suggestions.isNotEmpty()) {
                state.suggestions.forEachIndexed { index, candidate ->
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .lipiSurface(
                                designStyle = style,
                                palette = palette,
                                kind = if (index == 0) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                                cornerRadiusOverride = 8.dp
                            )
                            .clickable { onSuggestionPick(candidate) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = candidate,
                            color = if (index == 0) palette.accentText else palette.keyText,
                            fontSize = 13.sp,
                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            } else {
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
                    modifier = Modifier.weight(0.9f),
                    onClick = { onSelectMode(KeyboardMode.ENGLISH) }
                )
                ModeChip(
                    label = "Emoji",
                    active = state.mode == KeyboardMode.EMOJI,
                    style = style,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectMode(KeyboardMode.EMOJI) }
                )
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
                onBackToKeyboard = onCloseEmoji
            )
            return@Column
        }

        // Probhat kar/hasanta strip OR optional number row
        if (state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT) {
            KeyRow(
                keys = ProbhatLayout.extraKarRow,
                rowHeight = (rowHeight * 0.78f),
                style = style,
                palette = palette,
                onKeyPress = onKeyPress
            )
        } else if (settings.showNumberRow && state.mode != KeyboardMode.SYMBOLS_1) {
            val numbers = if (state.mode == KeyboardMode.BANGLA) ProbhatLayout.numberRow else EnglishQwertyLayout.numberRow
            KeyRow(
                keys = numbers,
                rowHeight = (rowHeight * 0.78f),
                style = style,
                palette = palette,
                onKeyPress = onKeyPress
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
            KeyRow(rows[0], rowHeight, style, palette, onKeyPress)
            KeyRow(rows[1], rowHeight, style, palette, onKeyPress, horizontalInset = 12.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KeycapSurface(
                    label = if (state.mode == KeyboardMode.SYMBOLS_1) "=\\<" else if (state.mode == KeyboardMode.SYMBOLS_2) "123" else if (state.isCapsLocked) "⇪" else "⇧",
                    accessibilityLabel = "Shift",
                    kind = if (state.isShifted) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                    designStyle = style,
                    palette = palette,
                    modifier = Modifier.weight(1.45f).height(rowHeight),
                    onTap = {
                        onKeyPress(
                            if (state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2) {
                                KeySpec("sym", "", action = KeyAction.MODE_SYMBOLS)
                            } else {
                                KeySpec("shift", "", action = KeyAction.SHIFT)
                            }
                        )
                    }
                )
                rows[2].forEach { key ->
                    KeycapSurface(
                        label = key.label,
                        hint = key.hint,
                        accessibilityLabel = key.accessibilityLabel,
                        kind = KeyVisualKind.CHAR,
                        designStyle = style,
                        palette = palette,
                        modifier = Modifier.weight(1f).height(rowHeight),
                        onTap = { onKeyPress(key) }
                    )
                }
                KeycapSurface(
                    label = "⌫",
                    accessibilityLabel = "Backspace",
                    kind = KeyVisualKind.FUNCTION,
                    designStyle = style,
                    palette = palette,
                    modifier = Modifier.weight(1.45f).height(rowHeight),
                    onTap = { onKeyPress(KeySpec("⌫", "", action = KeyAction.BACKSPACE)) }
                )
            }
        }

        // Bottom control row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KeycapSurface(
                label = if (state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2) "ABC" else "?123",
                accessibilityLabel = "Switch symbols",
                kind = KeyVisualKind.FUNCTION,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(1.3f).height(rowHeight),
                onTap = {
                    onKeyPress(
                        KeySpec(
                            label = "mode",
                            output = "",
                            action = if (state.mode == KeyboardMode.SYMBOLS_1 || state.mode == KeyboardMode.SYMBOLS_2) {
                                KeyAction.MODE_ALPHA
                            } else {
                                KeyAction.MODE_SYMBOLS
                            }
                        )
                    )
                }
            )
            KeycapSurface(
                label = "😊",
                accessibilityLabel = "Emoji panel",
                kind = KeyVisualKind.FUNCTION,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(1f).height(rowHeight),
                onTap = { onKeyPress(KeySpec("emoji", "", action = KeyAction.EMOJI_PANEL)) }
            )
            KeycapSurface(
                label = if (state.mode == KeyboardMode.BANGLA) "EN" else "বাং",
                accessibilityLabel = "Switch language",
                kind = KeyVisualKind.FUNCTION,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(1.1f).height(rowHeight),
                onTap = { onKeyPress(KeySpec("lang", "", action = KeyAction.LANGUAGE_SWITCH)) }
            )
            KeycapSurface(
                label = if (state.mode == KeyboardMode.BANGLA) {
                    if (state.banglaLayout == BanglaLayoutMode.AVRO) "অভ্র বাংলা" else "প্রভাত বাংলা"
                } else {
                    "Lipi English"
                },
                accessibilityLabel = "Space",
                kind = KeyVisualKind.CHAR,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(3.8f).height(rowHeight),
                onTap = { onKeyPress(KeySpec("space", " ", action = KeyAction.SPACE)) }
            )
            KeycapSurface(
                label = if (state.mode == KeyboardMode.BANGLA) "।" else ".",
                accessibilityLabel = "Period",
                kind = KeyVisualKind.FUNCTION,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(0.9f).height(rowHeight),
                onTap = { onKeyPress(KeySpec(".", ".")) }
            )
            KeycapSurface(
                label = state.enterLabel,
                accessibilityLabel = "Enter",
                kind = KeyVisualKind.ACCENT,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(1.5f).height(rowHeight),
                onTap = { onKeyPress(KeySpec("enter", "", action = KeyAction.ENTER)) }
            )
        }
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
    Box(
        modifier = modifier
            .height(28.dp)
            .lipiSurface(
                designStyle = style,
                palette = palette,
                kind = if (active) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                pressed = active,
                cornerRadiusOverride = 8.dp
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) palette.accentText else palette.keyText,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun KeyRow(
    keys: List<KeySpec>,
    rowHeight: Dp,
    style: DesignStyle,
    palette: LipiPalette,
    onKeyPress: (KeySpec) -> Unit,
    horizontalInset: Dp = 0.dp
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalInset),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        keys.forEach { key ->
            KeycapSurface(
                label = key.label,
                hint = key.hint,
                accessibilityLabel = key.accessibilityLabel,
                kind = if (key.action == KeyAction.HASANTA) KeyVisualKind.FUNCTION else KeyVisualKind.CHAR,
                designStyle = style,
                palette = palette,
                modifier = Modifier.weight(key.weight).height(rowHeight),
                onTap = { onKeyPress(key) }
            )
        }
    }
}
