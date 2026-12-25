package com.lipi.keyboard

import android.text.InputType
import com.lipi.keyboard.engine.KeySpec
import com.lipi.keyboard.engine.PendingAutoCorrect
import com.lipi.keyboard.engine.TypingHelpers
import com.lipi.keyboard.engine.WordSuggestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingHelpersAndSuggestionsTest {

    private val engine = WordSuggestionEngine()

    @Test
    fun longPressResolvesHintCharacter() {
        val withHint = KeySpec(label = "দ", output = "দ", hint = "ধ")
        val noHint = KeySpec(label = "q", output = "q", hint = null)
        val blankHint = KeySpec(label = "a", output = "a", hint = "")

        assertEquals("ধ", TypingHelpers.resolveLongPressOutput(withHint))
        assertNull(TypingHelpers.resolveLongPressOutput(noHint))
        assertNull(TypingHelpers.resolveLongPressOutput(blankHint))
    }

    @Test
    fun probhatDandaCommitsBanglaDanda() {
        assertEquals("।", TypingHelpers.primaryPeriodOutput(isBanglaMode = true))
        assertEquals(".", TypingHelpers.primaryPeriodOutput(isBanglaMode = false))
    }

    @Test
    fun autoCapitalizeMatchesSentenceStarts() {
        assertTrue(TypingHelpers.shouldAutoCapitalize(""))
        assertTrue(TypingHelpers.shouldAutoCapitalize("Hello. "))
        assertTrue(TypingHelpers.shouldAutoCapitalize("Wait! "))
        assertTrue(TypingHelpers.shouldAutoCapitalize("Why? "))
        assertTrue(TypingHelpers.shouldAutoCapitalize("Line one\n"))
        assertFalse(TypingHelpers.shouldAutoCapitalize("Hello world"))
        assertFalse(TypingHelpers.shouldAutoCapitalize("Hello."))
        assertFalse(TypingHelpers.shouldAutoCapitalize("mid word"))
    }

    @Test
    fun doubleSpaceTriggersPeriodOnlyAfterWordChar() {
        assertTrue(TypingHelpers.isDoubleSpacePeriodTrigger("Hello "))
        assertTrue(TypingHelpers.isDoubleSpacePeriodTrigger("2026 "))
        assertFalse(TypingHelpers.isDoubleSpacePeriodTrigger(""))
        assertFalse(TypingHelpers.isDoubleSpacePeriodTrigger(" "))
        assertFalse(TypingHelpers.isDoubleSpacePeriodTrigger("Hello  "))
        assertFalse(TypingHelpers.isDoubleSpacePeriodTrigger("Hello. "))
    }

    @Test
    fun backspaceRepeatSpeedsUp() {
        val d0 = TypingHelpers.backspaceRepeatDelayMs(0)
        val d5 = TypingHelpers.backspaceRepeatDelayMs(5)
        val d15 = TypingHelpers.backspaceRepeatDelayMs(15)
        assertTrue(d0 > d5)
        assertTrue(d5 > d15)
    }

    @Test
    fun noSuggestionFieldDisablesSmartTypingForSensitiveTypes() {
        assertTrue(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertTrue(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS))
        assertTrue(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        assertTrue(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(TypingHelpers.isNoSuggestionField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL))
    }

    @Test
    fun englishSuggestionsAndAutoCorrectWithRestore() {
        val suggestions = engine.suggestEnglish("hel", limit = 3)
        assertTrue(suggestions.contains("hello"))

        assertEquals("don't", engine.autoCorrectEnglish("dont"))
        assertEquals("I'm", engine.autoCorrectEnglish("im"))
        assertEquals("the", engine.autoCorrectEnglish("teh"))
        assertEquals("receive", engine.autoCorrectEnglish("recieve"))
        assertEquals("hello", engine.autoCorrectEnglish("helo"))
        assertNull(engine.autoCorrectEnglish("USA"))
        assertNull(engine.autoCorrectEnglish("hello"))

        val pending = PendingAutoCorrect(original = "dont", corrected = "don't")
        assertTrue(TypingHelpers.canRestoreAutoCorrect("I don't ", pending))
        assertFalse(TypingHelpers.canRestoreAutoCorrect("I don't know", pending))
    }

    @Test
    fun banglaSuggestionsAndAvroEnrichment() {
        val probhat = engine.suggestBangla("বাং", limit = 3)
        assertTrue(probhat.contains("বাংলা"))
        assertTrue(probhat.contains("বাংলাদেশ"))

        val enriched = engine.enrichAvroSuggestions(listOf("বাংলা", "bangla"), limit = 4)
        assertEquals("বাংলা", enriched.first())
        assertTrue(enriched.contains("বাংলাদেশ"))
        assertNotNull(engine.suggestBangla("ভাল", limit = 2).firstOrNull())
    }

    @Test
    fun backspaceHoldTimingsAndWordDelete() {
        assertEquals(350L, TypingHelpers.BACKSPACE_INITIAL_DELAY_MS)
        assertEquals(2000L, TypingHelpers.BACKSPACE_WORD_DELETE_THRESHOLD_MS)
        assertFalse(TypingHelpers.shouldDeleteWholeWordOnHold(1999L))
        assertTrue(TypingHelpers.shouldDeleteWholeWordOnHold(2000L))
        assertTrue(TypingHelpers.backspaceRepeatDelayForElapsedMs(400L) > TypingHelpers.backspaceRepeatDelayForElapsedMs(1400L))

        assertEquals(5, TypingHelpers.deleteLastWordLength("hello world"))
        assertEquals(6, TypingHelpers.deleteLastWordLength("hello world "))
        assertEquals(5, TypingHelpers.deleteLastWordLength("আমি বাংলা"))
        assertEquals(0, TypingHelpers.deleteLastWordLength(""))
    }

    @Test
    fun backspaceFeedbackThrottling() {
        assertFalse(TypingHelpers.shouldEmitRepeatFeedback(1050L, 1000L, 72L))
        assertTrue(TypingHelpers.shouldEmitRepeatFeedback(1080L, 1000L, 72L))
    }

    @Test
    fun symSpellDistanceTwoAndIgnoredWordsAndPunctuationRestore() {
        assertEquals(1, engine.damerauLevenshtein("definately", "definitely", 2))
        assertEquals(2, engine.damerauLevenshtein("definatly", "definitely", 2))
        assertTrue(engine.substitutionKeyDistanceCost("hellp", "hello") < engine.substitutionKeyDistanceCost("hella", "hello"))
        assertEquals("definitely", engine.autoCorrectEnglish("definatly"))
        assertEquals("separate", engine.autoCorrectEnglish("seprate"))
        assertEquals("tomorrow", engine.autoCorrectEnglish("tomorow"))

        // Ignored word (restored by Backspace) must NEVER be auto-corrected again
        assertNull(engine.autoCorrectEnglish("helo", ignoredWords = setOf("helo")))

        // Punctuation trigger restore
        assertTrue(TypingHelpers.isPunctuationCommitTrigger("."))
        assertTrue(TypingHelpers.isPunctuationCommitTrigger(","))
        assertFalse(TypingHelpers.isPunctuationCommitTrigger("a"))
        val punctPending = PendingAutoCorrect(original = "helo", corrected = "hello", trailingTrigger = ",")
        assertTrue(TypingHelpers.canRestoreAutoCorrect("hello,", punctPending))
    }

    @Test
    fun onDeviceLearnedWordsBoostAndClear() {
        val local = WordSuggestionEngine()
        local.recordWordUsage("lipikeyboard", isBangla = false)
        local.recordWordUsage("lipikeyboard", isBangla = false)
        local.recordWordUsage("lipikeyboard", isBangla = false)
        assertTrue(local.suggestEnglish("lipi", limit = 3).contains("lipikeyboard"))
        assertNull(local.autoCorrectEnglish("lipikeyboard"))
        assertEquals(1, local.learnedCountTotal())

        local.clearLearnedWords()
        assertEquals(0, local.learnedCountTotal())
    }
}
