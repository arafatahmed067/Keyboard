package com.lipi.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.lipi.keyboard.clipboard.ClipboardLogic
import com.lipi.keyboard.engine.EnterActionKind
import com.lipi.keyboard.engine.GraphemeUtils
import com.lipi.keyboard.engine.TypingHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardAndGraphemeTest {

    private val t0 = 1_700_000_000_000L
    private val oneHour = 60L * 60L * 1000L
    private val dayMs = ClipboardLogic.CLIP_EXPIRY_MS

    @Test
    fun unpinnedItemsExpireAfter24Hours() {
        var nextId = 1L
        val entries = ClipboardLogic.upsertEntry(emptyList(), "hello clip", t0) { nextId++ }
        assertEquals(1, entries.size)
        assertEquals(t0 + dayMs, entries.first().expiresAtMs)

        // Still active 1 minute before 24h
        val justBefore = ClipboardLogic.filterActive(entries, t0 + dayMs - 60_000L)
        assertEquals(1, justBefore.size)

        // Expired exactly at 24h
        val at24h = ClipboardLogic.filterActive(entries, t0 + dayMs)
        assertTrue(at24h.isEmpty())

        // Expired after 24h
        val after24h = ClipboardLogic.filterActive(entries, t0 + dayMs + oneHour)
        assertTrue(after24h.isEmpty())
    }

    @Test
    fun pinnedItemsSurviveExpiryAndUnpinStartsFresh24Hours() {
        var nextId = 1L
        var entries = ClipboardLogic.upsertEntry(emptyList(), "keep forever", t0) { nextId++ }
        val keepId = entries.first().id

        // Pin it
        entries = ClipboardLogic.togglePin(entries, keepId, t0 + oneHour)
        assertTrue(entries.first().isPinned)
        assertNull(entries.first().expiresAtMs)

        // Survives 30 days later
        val thirtyDaysLater = t0 + (30L * dayMs)
        val afterMonth = ClipboardLogic.filterActive(entries, thirtyDaysLater)
        assertEquals(1, afterMonth.size)
        assertTrue(afterMonth.first().isPinned)

        // Unpin starts a fresh 24-hour timer from the moment of unpinning
        val unpinned = ClipboardLogic.togglePin(afterMonth, keepId, thirtyDaysLater)
        assertFalse(unpinned.first().isPinned)
        assertEquals(thirtyDaysLater + dayMs, unpinned.first().expiresAtMs)

        // Still visible 23h after unpinning, expired at 24h after unpinning
        assertEquals(1, ClipboardLogic.filterActive(unpinned, thirtyDaysLater + 23L * oneHour).size)
        assertTrue(ClipboardLogic.filterActive(unpinned, thirtyDaysLater + dayMs).isEmpty())
    }

    @Test
    fun duplicateCopyMovesToTopAndRestartsTimerWithoutDuplicates() {
        var nextId = 1L
        var entries = ClipboardLogic.upsertEntry(emptyList(), "first", t0) { nextId++ }
        entries = ClipboardLogic.upsertEntry(entries, "second", t0 + 10_000L) { nextId++ }
        assertEquals(2, entries.size)
        assertEquals("second", entries[0].preview)
        assertEquals("first", entries[1].preview)

        // Re-copy "first" 12 hours later -> moves to top, no duplicate, timer resets to +24h from t1
        val t1 = t0 + 12L * oneHour
        entries = ClipboardLogic.upsertEntry(entries, "first", t1) { nextId++ }
        assertEquals(2, entries.size)
        assertEquals("first", entries[0].preview)
        assertEquals(t1 + dayMs, entries[0].expiresAtMs)
        assertEquals("second", entries[1].preview)

        // Original 24h mark passes: "second" expires, re-copied "first" survives!
        val afterOriginalDay = ClipboardLogic.filterActive(entries, t0 + dayMs + 60_000L)
        assertEquals(1, afterOriginalDay.size)
        assertEquals("first", afterOriginalDay[0].preview)
    }

    @Test
    fun duplicateOfPinnedItemStaysPinned() {
        var nextId = 1L
        var entries = ClipboardLogic.upsertEntry(emptyList(), "pin me", t0) { nextId++ }
        val id = entries.first().id
        entries = ClipboardLogic.togglePin(entries, id, t0)
        entries = ClipboardLogic.upsertEntry(entries, "pin me", t0 + 5_000L) { nextId++ }
        assertEquals(1, entries.size)
        assertTrue(entries.first().isPinned)
        assertNull(entries.first().expiresAtMs)
    }

    @Test
    fun clearRecentNeverRemovesPinnedItems() {
        var nextId = 1L
        var entries = ClipboardLogic.upsertEntry(emptyList(), "pinned note", t0) { nextId++ }
        val pinId = entries.first().id
        entries = ClipboardLogic.togglePin(entries, pinId, t0)
        entries = ClipboardLogic.upsertEntry(entries, "recent 1", t0 + 1_000L) { nextId++ }
        entries = ClipboardLogic.upsertEntry(entries, "recent 2", t0 + 2_000L) { nextId++ }

        val cleared = ClipboardLogic.clearRecent(entries, t0 + 3_000L)
        assertEquals(1, cleared.size)
        assertEquals("pinned note", cleared.first().preview)
        assertTrue(cleared.first().isPinned)
    }

    @Test
    fun clipboardGuardsAndFormatting() {
        assertTrue(ClipboardLogic.shouldSkipCapture(isPasswordField = true, isSensitiveClip = false, text = "secret"))
        assertTrue(ClipboardLogic.shouldSkipCapture(isPasswordField = false, isSensitiveClip = true, text = "token"))
        assertTrue(ClipboardLogic.shouldSkipCapture(isPasswordField = false, isSensitiveClip = false, text = ""))
        assertFalse(ClipboardLogic.shouldSkipCapture(isPasswordField = false, isSensitiveClip = false, text = "hello"))

        assertEquals("23h left", ClipboardLogic.formatTimeLeft(t0 + 23L * oneHour, t0))
        assertEquals("2h 15m left", ClipboardLogic.formatTimeLeft(t0 + 2L * oneHour + 15L * 60_000L, t0))
        assertEquals("14m left", ClipboardLogic.formatTimeLeft(t0 + 14L * 60_000L, t0))
        assertEquals("<1m left", ClipboardLogic.formatTimeLeft(t0 + 20_000L, t0))
        assertEquals("Expired", ClipboardLogic.formatTimeLeft(t0 - 1_000L, t0))
        assertEquals("", ClipboardLogic.formatTimeLeft(null, t0))

        // Long text preview with trailing emoji never breaks surrogate pairs
        val longEmoji = "a".repeat(ClipboardLogic.PREVIEW_MAX_CHARS - 1) + "😀😀"
        val preview = ClipboardLogic.buildPreview(longEmoji)
        assertTrue(preview.endsWith("…"))
        assertFalse(Character.isHighSurrogate(preview[preview.length - 2]))
    }

    @Test
    fun graphemeSegmentationProtectsBanglaConjunctsAndVowelSigns() {
        // "বাংলা" = বা (ব+া) + ং + লা (ল+া) -> 3 graphemes (actually ব+া+ং is 1 cluster because ং is combining mark!)
        val bangla = "বাংলা"
        assertEquals("লা", GraphemeUtils.extractLastGraphemes(bangla, 1))
        assertEquals(bangla, GraphemeUtils.extractLastGraphemes(bangla, 2))

        // Conjunct "ক্ষ" (ক + ্ + ষ) MUST stay one grapheme cluster
        val ksha = "কক্ষ"
        assertEquals(2, GraphemeUtils.countGraphemes(ksha))
        assertEquals("ক্ষ", GraphemeUtils.extractLastGraphemes(ksha, 1))

        // Complex conjunct with vowel sign "স্ক্রু" (স + ্ + ক + ্ + র + ু) -> 1 grapheme cluster
        val skru = "অস্ক্রু"
        assertEquals(2, GraphemeUtils.countGraphemes(skru))
        assertEquals("স্ক্রু", GraphemeUtils.extractLastGraphemes(skru, 1))

        // ZWJ Bangla ya-phala "র‍্যা" -> 1 grapheme cluster
        val rya = "র\u09CD\u200Dয\u09BE"
        assertEquals(1, GraphemeUtils.countGraphemes(rya))
        assertEquals(rya, GraphemeUtils.extractLastGraphemes(rya, 1))
    }

    @Test
    fun graphemeSegmentationProtectsEmojiSequences() {
        // Simple surrogate-pair emoji
        val smile = "hi😀"
        assertEquals(3, GraphemeUtils.countGraphemes(smile))
        assertEquals("😀", GraphemeUtils.extractLastGraphemes(smile, 1))

        // Skin-tone modifier emoji
        val wave = "ok👍🏽"
        assertEquals(3, GraphemeUtils.countGraphemes(wave))
        assertEquals("👍🏽", GraphemeUtils.extractLastGraphemes(wave, 1))

        // ZWJ family emoji
        val family = "a👨‍👩‍👧‍👦"
        assertEquals(2, GraphemeUtils.countGraphemes(family))
        assertEquals("👨‍👩‍👧‍👦", GraphemeUtils.extractLastGraphemes(family, 1))

        // Flag pairs (Bangladesh + US)
        val flags = "🇧🇩🇺🇸"
        assertEquals(2, GraphemeUtils.countGraphemes(flags))
        assertEquals("🇺🇸", GraphemeUtils.extractLastGraphemes(flags, 1))
    }

    @Test
    fun swipeAccelerationSelectsZeroAtStartAndEntireTextOnFullSwipe() {
        assertEquals(0, GraphemeUtils.computeSwipeGraphemeCount(0f, 100))
        assertEquals(0, GraphemeUtils.computeSwipeGraphemeCount(GraphemeUtils.BACKSPACE_SWIPE_SLOP_DP - 1f, 100))

        val small = GraphemeUtils.computeSwipeGraphemeCount(30f, 500)
        val medium = GraphemeUtils.computeSwipeGraphemeCount(120f, 500)
        val full = GraphemeUtils.computeSwipeGraphemeCount(320f, 500)

        assertTrue(small in 1..4)
        assertTrue(medium > small)
        assertEquals(500, full)

        // Sliding back right returns to 0
        assertEquals(0, GraphemeUtils.computeSwipeGraphemeCount(5f, 500))
    }

    @Test
    fun enterBehaviorRespectsMultilineAndEditorActions() {
        // Browser search box
        val search = TypingHelpers.resolveEnterBehavior(
            InputType.TYPE_CLASS_TEXT,
            EditorInfo.IME_ACTION_SEARCH
        )
        assertEquals(EnterActionKind.PERFORM_ACTION, search.kind)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, search.actionId)
        assertEquals("Search", search.label)

        // Single-line send chat
        val send = TypingHelpers.resolveEnterBehavior(
            InputType.TYPE_CLASS_TEXT,
            EditorInfo.IME_ACTION_SEND
        )
        assertEquals(EnterActionKind.PERFORM_ACTION, send.kind)
        assertEquals("Send", send.label)

        // Multiline notes app (even if an action flag is also set!) -> MUST insert newline
        val multilineWithSend = TypingHelpers.resolveEnterBehavior(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            EditorInfo.IME_ACTION_SEND
        )
        assertEquals(EnterActionKind.INSERT_NEWLINE, multilineWithSend.kind)
        assertEquals("↵", multilineWithSend.label)

        // IME_FLAG_NO_ENTER_ACTION -> MUST insert newline
        val noEnterAction = TypingHelpers.resolveEnterBehavior(
            InputType.TYPE_CLASS_TEXT,
            EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        )
        assertEquals(EnterActionKind.INSERT_NEWLINE, noEnterAction.kind)
        assertEquals("↵", noEnterAction.label)

        assertNotNull(TypingHelpers.resolveEnterBehavior(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_GO))
        assertEquals("Next", TypingHelpers.resolveEnterBehavior(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_NEXT).label)
        assertEquals("Done", TypingHelpers.resolveEnterBehavior(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE).label)
    }
}
