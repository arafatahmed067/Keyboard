package com.lipi.keyboard.ime

import com.lipi.keyboard.clipboard.ClipboardEntry
import com.lipi.keyboard.engine.EmojiCategory
import com.lipi.keyboard.settings.BanglaLayoutMode

enum class KeyboardMode {
    ENGLISH,
    BANGLA,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI,
    CLIPBOARD
}

data class KeyboardUiState(
    val mode: KeyboardMode = KeyboardMode.BANGLA,
    val banglaLayout: BanglaLayoutMode = BanglaLayoutMode.AVRO,
    val isShifted: Boolean = false,
    val isCapsLocked: Boolean = false,
    val isPasswordField: Boolean = false,
    val isNoSuggestionField: Boolean = false,
    val composingRaw: String = "",
    val suggestions: List<String> = emptyList(),
    val emojiCategory: EmojiCategory = EmojiCategory.RECENT,
    val emojiSearchQuery: String = "",
    val isEmojiSearchFocused: Boolean = false,
    val showModeChooser: Boolean = false,
    val enterLabel: String = "↵",
    val clipboardEntries: List<ClipboardEntry> = emptyList(),
    val clipboardNotice: String? = null,
    val swipeSelectActive: Boolean = false,
    val swipeSelectedCount: Int = 0,
    val swipeSelectedPreview: String = "",
    val swipeSelectionUnsupportedFallback: Boolean = false,
    val isHoveringSaveToClipboard: Boolean = false
)
