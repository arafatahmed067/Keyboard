package com.lipi.keyboard

import com.lipi.keyboard.engine.EmojiCatalog
import com.lipi.keyboard.engine.EmojiCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiCatalogTest {

    @Test
    fun containsNoExcludedPeopleOrAdultOrRudeEmoji() {
        val explicitBlocked = listOf(
            "🍆", "🍑", "💦", "👅", "🫦", "💋", "🔞", "🖕",
            "💏", "💑", "👪", "🫂", "🤰", "🤱", "👼", "🎅", "🤶",
            "👨", "👩", "🧑", "👦", "👧", "👶", "🧒", "👴", "👵", "🧓",
            "👮", "👷", "💂", "🕵", "🧙", "🧚", "🧛", "🧜", "🧝", "🧞", "🧟",
            "🏃", "🚶", "💃", "🕺", "🧘", "🏊", "🚴", "🤸", "🤼", "🤾",
            "👰", "🤵", "🤴", "👸", "🦸", "🦹", "🥷", "🤡", "👻", "💀",
            "🏻", "🏼", "🏽", "🏾", "🏿"
        )
        val allChars = EmojiCatalog.all.map { it.char }

        for (blocked in explicitBlocked) {
            assertFalse(
                "Excluded emoji '$blocked' must not appear in EmojiCatalog.all",
                allChars.any { it.contains(blocked) }
            )
        }
        assertTrue(EmojiCatalog.all.none { EmojiCatalog.excludedChars.contains(it.char) })
    }

    @Test
    fun allNonRecentCategoriesArePopulated() {
        EmojiCategory.entries
            .filter { it != EmojiCategory.RECENT }
            .forEach { category ->
                val items = EmojiCatalog.filter(category, query = "", recents = emptyList(), paint = null)
                assertTrue("Category ${category.name} should have emojis", items.isNotEmpty())
            }
    }

    @Test
    fun searchAndRecentsWorkSafely() {
        val mango = EmojiCatalog.filter(EmojiCategory.SMILEYS, query = "aam", recents = emptyList(), paint = null)
        assertTrue(mango.any { it.char == "🥭" })

        val pushed = EmojiCatalog.pushRecent(listOf("😊", "❤️"), "🇧🇩")
        assertTrue(pushed.first() == "🇧🇩")
    }
}
