package com.lipi.keyboard.engine

import kotlin.math.floor

/**
 * Pure Kotlin grapheme-cluster segmentation and Backspace swipe-selection math.
 *
 * Ensures Bangla conjuncts (e.g. ক্ষ, জ্ঞ, স্ক্র), vowel signs/kars (া ি ী ু ূ ৃ ে ৈ ো ৌ),
 * nukta/chandrabindu/anusvara/visarga, ZWJ/ZWNJ sequences, surrogate pairs, skin-tone
 * modifiers, variation selectors, regional-indicator flags, and ZWJ emoji are NEVER split.
 *
 * Pure JVM (no Android ICU stubs) so it runs identically on API 24..35 and JUnit unit tests.
 */
object GraphemeUtils {

    /** Horizontal left drag threshold (dp) before Backspace enters selection mode. */
    const val BACKSPACE_SWIPE_SLOP_DP: Float = 18f

    /**
     * Returns sorted UTF-16 grapheme boundary indices for [text], always starting with 0
     * and ending with [text.length].
     */
    fun graphemeBoundaries(text: String): IntArray {
        val len = text.length
        if (len == 0) return intArrayOf(0)

        val boundaries = ArrayList<Int>(len + 1)
        boundaries.add(0)

        var i = 0
        while (i < len) {
            val startCp = text.codePointAt(i)
            val startWidth = Character.charCount(startCp)

            // Keep CRLF as a single cluster
            if (startCp == '\r'.code && i + 1 < len && text[i + 1] == '\n') {
                i += 2
                boundaries.add(i)
                continue
            }

            var j = i + startWidth
            var regionalCount = if (isRegionalIndicator(startCp)) 1 else 0
            var prevCp = startCp

            while (j < len) {
                val nextCp = text.codePointAt(j)
                val nextWidth = Character.charCount(nextCp)

                val extend = when {
                    // Never join across newline boundaries
                    prevCp == '\n'.code || prevCp == '\r'.code || nextCp == '\n'.code || nextCp == '\r'.code -> false

                    // Bangla / Indic conjunct continuation: consonant + Hasanta (U+09CD) + consonant/ZWJ/ZWNJ
                    isBanglaVirama(prevCp) && (isBanglaLetter(nextCp) || isJoinControl(nextCp)) -> true

                    // ZWJ joins following emoji or Bangla consonant (e.g. র‍্যা = র + ্ + ZWJ + য + া)
                    prevCp == ZWJ && (isEmojiExtendable(nextCp) || isBanglaLetter(nextCp) || isBanglaVirama(nextCp)) -> true

                    // ZWNJ after Bangla virama stays with the cluster
                    prevCp == ZWNJ && isBanglaVirama(nextCp) -> true

                    // Always attach combining marks, Bangla vowel signs/kars, virama, nukta, variation selectors, modifiers, keycaps, tags
                    isExtendMark(nextCp) -> true

                    // Keep a ZWJ or ZWNJ attached to the preceding grapheme base
                    isJoinControl(nextCp) -> true

                    // Pair consecutive regional indicators into flag emojis (2 per flag)
                    isRegionalIndicator(prevCp) && isRegionalIndicator(nextCp) && (regionalCount % 2 == 1) -> true

                    else -> false
                }

                if (!extend) break

                if (isRegionalIndicator(nextCp)) {
                    regionalCount++
                }
                prevCp = nextCp
                j += nextWidth
            }

            i = j
            boundaries.add(i)
        }

        return boundaries.toIntArray()
    }

    fun countGraphemes(text: String): Int = (graphemeBoundaries(text).size - 1).coerceAtLeast(0)

    /**
     * Returns the UTF-16 length of the last [graphemeCount] grapheme clusters in [textBeforeCursor].
     */
    fun utf16LengthForLastGraphemes(textBeforeCursor: String, graphemeCount: Int): Int {
        if (graphemeCount <= 0 || textBeforeCursor.isEmpty()) return 0
        val boundaries = graphemeBoundaries(textBeforeCursor)
        val total = boundaries.size - 1
        val startIdx = (total - graphemeCount).coerceIn(0, total)
        return textBeforeCursor.length - boundaries[startIdx]
    }

    /**
     * Extracts the last [graphemeCount] complete grapheme clusters from [textBeforeCursor].
     */
    fun extractLastGraphemes(textBeforeCursor: String, graphemeCount: Int): String {
        val utf16Len = utf16LengthForLastGraphemes(textBeforeCursor, graphemeCount)
        if (utf16Len <= 0) return ""
        return textBeforeCursor.substring(textBeforeCursor.length - utf16Len)
    }

    /**
     * Computes how many grapheme clusters to select given how far LEFT (in dp) the finger
     * has moved from Backspace touch-down.
     *
     * Smoothly accelerates so short drags give crisp single-character control while a single
     * long swipe across the keyboard can select the ENTIRE text (clamped to [availableGraphemes]).
     */
    fun computeSwipeGraphemeCount(dragLeftDp: Float, availableGraphemes: Int): Int {
        if (availableGraphemes <= 0 || dragLeftDp < BACKSPACE_SWIPE_SLOP_DP) return 0
        val pastSlop = dragLeftDp - BACKSPACE_SWIPE_SLOP_DP
        val raw = when {
            pastSlop <= 54f -> 1f + (pastSlop / 12f)
            pastSlop <= 130f -> 5.5f + ((pastSlop - 54f) / 5.0f)
            pastSlop <= 210f -> 20.7f + ((pastSlop - 130f) / 2.2f)
            else -> {
                val far = pastSlop - 210f
                57.0f + (far * 1.4f) + (far * far * 0.14f)
            }
        }
        return floor(raw.toDouble()).toInt().coerceIn(1, availableGraphemes)
    }

    private const val ZWJ = 0x200D
    private const val ZWNJ = 0x200C

    private fun isJoinControl(cp: Int): Boolean = cp == ZWJ || cp == ZWNJ

    private fun isBanglaVirama(cp: Int): Boolean = cp == 0x09CD

    private fun isBanglaLetter(cp: Int): Boolean =
        (cp in 0x0985..0x09B9) || cp == 0x09CE || (cp in 0x09DC..0x09DF) || cp == 0x09F0 || cp == 0x09F1

    private fun isBanglaExtendSign(cp: Int): Boolean =
        cp in 0x0981..0x0983 || // Chandrabindu, Anusvara, Visarga
            cp == 0x09BC || // Nukta
            cp in 0x09BE..0x09C4 || // Vowel signs া ি ী ু ূ ৃ ৄ
            cp == 0x09C7 || cp == 0x09C8 || // ে ৈ
            cp == 0x09CB || cp == 0x09CC || // ো ৌ
            cp == 0x09CD || // Hasanta / Virama
            cp == 0x09D7 || // AU length mark
            cp == 0x09E2 || cp == 0x09E3 || // Vocalic L vowel signs
            cp == 0x09FE // Sandhi mark

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    private fun isEmojiModifier(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF

    private fun isVariationSelector(cp: Int): Boolean =
        cp == 0xFE0E || cp == 0xFE0F || cp in 0xE0100..0xE01EF

    private fun isTagChar(cp: Int): Boolean = cp in 0xE0020..0xE007F

    private fun isExtendMark(cp: Int): Boolean {
        if (isBanglaExtendSign(cp) || isEmojiModifier(cp) || isVariationSelector(cp) || isTagChar(cp)) {
            return true
        }
        if (cp == 0x20E3) return true // Combining enclosing keycap
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun isEmojiExtendable(cp: Int): Boolean {
        // Broad emoji / pictograph / symbol ranges that participate in ZWJ sequences
        return cp in 0x2600..0x27BF ||
            cp in 0x2B00..0x2BFF ||
            cp in 0x1F000..0x1FAFF ||
            cp == 0x200D ||
            cp == 0x2640 || cp == 0x2642 ||
            cp == 0x2764 || cp == 0x27A1 ||
            isEmojiModifier(cp)
    }
}
