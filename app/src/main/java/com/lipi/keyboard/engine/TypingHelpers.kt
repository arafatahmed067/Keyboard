package com.lipi.keyboard.engine

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Tracks the most recently applied English auto-correction so one Backspace
 * immediately restores the exact text the user originally typed.
 */
data class PendingAutoCorrect(
    val original: String,
    val corrected: String,
    val trailingTrigger: String = " "
)

/**
 * Resolved Enter key behavior and visible label for the active EditorInfo.
 */
enum class EnterActionKind {
    INSERT_NEWLINE,
    PERFORM_ACTION
}

data class EnterBehavior(
    val kind: EnterActionKind,
    val actionId: Int,
    val label: String
)

object TypingHelpers {

    /**
     * Resolves whether Enter runs an editor action (Send, Search, Go, Next, Done)
     * or inserts a new line.
     * In multiline fields (`TYPE_TEXT_FLAG_MULTI_LINE`) or when `IME_FLAG_NO_ENTER_ACTION`
     * is set, Enter ALWAYS inserts a new line instead of running the action.
     */
    fun resolveEnterBehavior(inputType: Int, imeOptions: Int): EnterBehavior {
        val isMultiLine = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (isMultiLine || noEnterAction) {
            return EnterBehavior(
                kind = EnterActionKind.INSERT_NEWLINE,
                actionId = EditorInfo.IME_ACTION_NONE,
                label = "↵"
            )
        }
        return when (val action = imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> EnterBehavior(EnterActionKind.PERFORM_ACTION, action, "Search")
            EditorInfo.IME_ACTION_SEND -> EnterBehavior(EnterActionKind.PERFORM_ACTION, action, "Send")
            EditorInfo.IME_ACTION_GO -> EnterBehavior(EnterActionKind.PERFORM_ACTION, action, "Go")
            EditorInfo.IME_ACTION_NEXT -> EnterBehavior(EnterActionKind.PERFORM_ACTION, action, "Next")
            EditorInfo.IME_ACTION_DONE -> EnterBehavior(EnterActionKind.PERFORM_ACTION, action, "Done")
            else -> EnterBehavior(EnterActionKind.INSERT_NEWLINE, EditorInfo.IME_ACTION_NONE, "↵")
        }
    }

    /**
     * Returns true for password, email, and URL/URI fields where suggestions,
     * auto-correct, word learning, auto-capitalise, and double-space period
     * must all be disabled.
     */
    fun isNoSuggestionField(inputType: Int): Boolean {
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
        }
        if (klass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false
    }

    /**
     * Strictly sensitive password fields (forces direct English mode).
     */
    fun isPasswordField(inputType: Int): Boolean {
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
        if (klass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false
    }

    /**
     * Auto-capitalise sentence starts in English: empty field start or after
     * `.`, `!`, `?`, or newline followed by optional whitespace.
     */
    fun shouldAutoCapitalize(textBeforeCursor: String): Boolean {
        if (textBeforeCursor.isEmpty()) return true
        if (textBeforeCursor.endsWith('\n')) return true
        val trimmedEnd = textBeforeCursor.trimEnd(' ', '\t')
        if (trimmedEnd.isEmpty()) return true
        val last = trimmedEnd.last()
        val hasSpaceAfterPunct = trimmedEnd.length < textBeforeCursor.length
        return hasSpaceAfterPunct && (last == '.' || last == '!' || last == '?')
    }

    /**
     * True when a double-space should replace the previous single space with ". ".
     */
    fun isDoubleSpacePeriodTrigger(textBeforeCursor: String): Boolean {
        if (textBeforeCursor.length < 2) return false
        if (textBeforeCursor.last() != ' ') return false
        val prev = textBeforeCursor[textBeforeCursor.length - 2]
        return prev.isLetterOrDigit() || prev == ')' || prev == '"' || prev == '\'' || prev == ']'
    }

    /**
     * True for punctuation marks that commit an English word and may trigger
     * high-confidence auto-correction.
     */
    fun isPunctuationCommitTrigger(output: String): Boolean {
        if (output.length != 1) return false
        return when (output[0]) {
            '.', ',', '!', '?', ';', ':', ')', ']' -> true
            else -> false
        }
    }

    /**
     * Output character for the primary punctuation key next to spacebar.
     */
    fun primaryPeriodOutput(isBanglaMode: Boolean): String = if (isBanglaMode) "।" else "."

    /**
     * Resolves the long-press alternate character for a key, if any.
     */
    fun resolveLongPressOutput(spec: KeySpec): String? {
        val h = spec.hint
        return if (!h.isNullOrEmpty()) h else null
    }

    /**
     * Backspace continuous repeat timings:
     * - Starts repeating after 350ms
     * - Accelerates smoothly while held
     * - Switches to whole-word delete after 2000ms (2 seconds)
     */
    const val BACKSPACE_INITIAL_DELAY_MS = 350L
    const val BACKSPACE_WORD_DELETE_THRESHOLD_MS = 2000L
    const val BACKSPACE_SOUND_MIN_GAP_MS = 72L
    const val BACKSPACE_HAPTIC_MIN_GAP_MS = 65L

    fun shouldDeleteWholeWordOnHold(heldDurationMs: Long): Boolean =
        heldDurationMs >= BACKSPACE_WORD_DELETE_THRESHOLD_MS

    fun backspaceRepeatDelayMs(repeatCount: Int): Long = when {
        repeatCount <= 2 -> 80L
        repeatCount <= 6 -> 60L
        repeatCount <= 12 -> 46L
        else -> 34L
    }

    fun backspaceRepeatDelayForElapsedMs(elapsedHeldMs: Long): Long = when {
        elapsedHeldMs >= BACKSPACE_WORD_DELETE_THRESHOLD_MS -> 115L
        elapsedHeldMs >= 1300L -> 36L
        elapsedHeldMs >= 800L -> 50L
        else -> 72L
    }

    fun shouldEmitRepeatFeedback(nowMs: Long, lastFeedbackMs: Long, minGapMs: Long): Boolean =
        (nowMs - lastFeedbackMs) >= minGapMs

    /**
     * Computes how many UTF-16 code units to delete to remove the last word
     * (plus any immediately trailing horizontal spaces) before the cursor.
     * Works safely for English, numbers, punctuation, and Unicode Bangla.
     */
    fun deleteLastWordLength(textBeforeCursor: String): Int {
        if (textBeforeCursor.isEmpty()) return 0
        var i = textBeforeCursor.length
        // First eat trailing spaces/tabs on the same line
        while (i > 0 && (textBeforeCursor[i - 1] == ' ' || textBeforeCursor[i - 1] == '\t')) {
            i--
        }
        if (i == 0) return textBeforeCursor.length
        if (textBeforeCursor[i - 1] == '\n') {
            return if (i < textBeforeCursor.length) textBeforeCursor.length - i else 1
        }
        val firstChar = textBeforeCursor[i - 1]
        val isWordChar: (Char) -> Boolean = { ch ->
            ch.isLetterOrDigit() ||
                ch == '\'' ||
                ch in '\u0980'..'\u09E5' ||
                ch in '\u09F0'..'\u09FF' ||
                ch == '\u200C' ||
                ch == '\u200D'
        }
        if (isWordChar(firstChar)) {
            while (i > 0 && isWordChar(textBeforeCursor[i - 1]) && textBeforeCursor[i - 1] != '।' && textBeforeCursor[i - 1] != '॥') {
                i--
            }
        } else {
            // Delete contiguous punctuation chunk
            while (i > 0 && !isWordChar(textBeforeCursor[i - 1]) && textBeforeCursor[i - 1] != ' ' && textBeforeCursor[i - 1] != '\t' && textBeforeCursor[i - 1] != '\n') {
                i--
            }
        }
        return (textBeforeCursor.length - i).coerceAtLeast(1)
    }

    /**
     * Checks whether the text immediately before cursor matches the just-applied
     * auto-correct output (with its trailing space or punctuation), so one
     * Backspace restores the exact original word.
     */
    fun canRestoreAutoCorrect(textBeforeCursor: String, pending: PendingAutoCorrect?): Boolean {
        if (pending == null) return false
        return textBeforeCursor.endsWith("${pending.corrected}${pending.trailingTrigger}")
    }

    /**
     * Extracts the trailing English word immediately before cursor.
     */
    fun trailingEnglishWord(textBeforeCursor: String): String {
        var i = textBeforeCursor.length - 1
        while (i >= 0) {
            val ch = textBeforeCursor[i]
            if ((ch in 'a'..'z') || (ch in 'A'..'Z') || ch == '\'') {
                i--
            } else {
                break
            }
        }
        return textBeforeCursor.substring(i + 1)
    }

    /**
     * Extracts the trailing Unicode Bangla word immediately before cursor.
     */
    fun trailingBanglaWord(textBeforeCursor: String): String {
        var i = textBeforeCursor.length - 1
        while (i >= 0) {
            val ch = textBeforeCursor[i]
            val isBangla = (ch in '\u0980'..'\u09E5') || (ch in '\u09F0'..'\u09FF') ||
                ch == '\u200C' || ch == '\u200D'
            if (isBangla && ch != '।' && ch != '॥') {
                i--
            } else {
                break
            }
        }
        return textBeforeCursor.substring(i + 1)
    }
}
