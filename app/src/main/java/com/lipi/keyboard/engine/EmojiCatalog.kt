package com.lipi.keyboard.engine

enum class EmojiCategory(val label: String, val icon: String) {
    RECENT("Recent", "↺"),
    SMILEYS("Smileys", "😊"),
    GESTURES("People", "👍"),
    HEARTS("Hearts", "❤️"),
    NATURE("Nature", "🌸"),
    FOOD("Food", "☕"),
    OBJECTS("Objects", "🎉"),
    FLAGS("Flags", "🇧🇩")
}

data class EmojiEntry(
    val char: String,
    val name: String,
    val keywords: List<String>,
    val category: EmojiCategory
)

object EmojiCatalog {

    val defaultRecents = listOf("😊", "❤️", "🙏", "👍", "😂", "🇧🇩", "☕", "✨")

    val all: List<EmojiEntry> = listOf(
        // Smileys
        EmojiEntry("😀", "Grinning", listOf("happy", "smile", "hashi"), EmojiCategory.SMILEYS),
        EmojiEntry("😊", "Smiling eyes", listOf("happy", "warm", "smile"), EmojiCategory.SMILEYS),
        EmojiEntry("😂", "Tears of joy", listOf("laugh", "funny", "lol"), EmojiCategory.SMILEYS),
        EmojiEntry("🥰", "Smiling hearts", listOf("love", "valobasha"), EmojiCategory.SMILEYS),
        EmojiEntry("😍", "Heart eyes", listOf("love", "crush"), EmojiCategory.SMILEYS),
        EmojiEntry("😘", "Blowing kiss", listOf("kiss", "love"), EmojiCategory.SMILEYS),
        EmojiEntry("😎", "Cool", listOf("sunglasses", "chill"), EmojiCategory.SMILEYS),
        EmojiEntry("🤔", "Thinking", listOf("think", "hmm"), EmojiCategory.SMILEYS),
        EmojiEntry("😅", "Relief grin", listOf("phew", "awkward"), EmojiCategory.SMILEYS),
        EmojiEntry("😭", "Loudly crying", listOf("cry", "sad"), EmojiCategory.SMILEYS),
        EmojiEntry("😉", "Wink", listOf("wink", "joke"), EmojiCategory.SMILEYS),
        EmojiEntry("🥺", "Pleading", listOf("cute", "please"), EmojiCategory.SMILEYS),
        EmojiEntry("🤗", "Hugging", listOf("hug", "warm"), EmojiCategory.SMILEYS),
        EmojiEntry("😇", "Halo", listOf("angel", "good"), EmojiCategory.SMILEYS),
        EmojiEntry("🤩", "Star struck", listOf("wow", "amazed"), EmojiCategory.SMILEYS),
        EmojiEntry("😴", "Sleeping", listOf("sleep", "night"), EmojiCategory.SMILEYS),
        EmojiEntry("😌", "Relieved", listOf("calm", "peace"), EmojiCategory.SMILEYS),
        EmojiEntry("🥳", "Partying", listOf("party", "birthday"), EmojiCategory.SMILEYS),

        // Gestures
        EmojiEntry("👍", "Thumbs up", listOf("ok", "yes", "bhalo"), EmojiCategory.GESTURES),
        EmojiEntry("👎", "Thumbs down", listOf("no", "bad"), EmojiCategory.GESTURES),
        EmojiEntry("🙏", "Folded hands", listOf("thanks", "dhonnobad", "pray"), EmojiCategory.GESTURES),
        EmojiEntry("👏", "Clapping", listOf("bravo", "congrats"), EmojiCategory.GESTURES),
        EmojiEntry("🤝", "Handshake", listOf("agree", "hello"), EmojiCategory.GESTURES),
        EmojiEntry("👋", "Waving hand", listOf("hi", "bye"), EmojiCategory.GESTURES),
        EmojiEntry("✌️", "Victory", listOf("peace"), EmojiCategory.GESTURES),
        EmojiEntry("👌", "OK hand", listOf("perfect", "nice"), EmojiCategory.GESTURES),
        EmojiEntry("💪", "Strong", listOf("power", "gym"), EmojiCategory.GESTURES),
        EmojiEntry("🙌", "Raising hands", listOf("celebrate"), EmojiCategory.GESTURES),
        EmojiEntry("🤲", "Palms up", listOf("dua", "pray"), EmojiCategory.GESTURES),

        // Hearts
        EmojiEntry("❤️", "Red heart", listOf("love", "valobasha"), EmojiCategory.HEARTS),
        EmojiEntry("🧡", "Orange heart", listOf("love"), EmojiCategory.HEARTS),
        EmojiEntry("💛", "Yellow heart", listOf("love", "friend"), EmojiCategory.HEARTS),
        EmojiEntry("💚", "Green heart", listOf("love", "bangladesh"), EmojiCategory.HEARTS),
        EmojiEntry("💙", "Blue heart", listOf("love", "calm"), EmojiCategory.HEARTS),
        EmojiEntry("🤍", "White heart", listOf("pure", "love"), EmojiCategory.HEARTS),
        EmojiEntry("💔", "Broken heart", listOf("sad"), EmojiCategory.HEARTS),
        EmojiEntry("✨", "Sparkles", listOf("shine", "star"), EmojiCategory.HEARTS),
        EmojiEntry("🔥", "Fire", listOf("hot", "awesome"), EmojiCategory.HEARTS),
        EmojiEntry("💯", "Hundred", listOf("perfect"), EmojiCategory.HEARTS),
        EmojiEntry("✅", "Check mark", listOf("done", "yes"), EmojiCategory.HEARTS),
        EmojiEntry("⭐", "Star", listOf("favorite"), EmojiCategory.HEARTS),

        // Nature
        EmojiEntry("🌸", "Cherry blossom", listOf("flower", "ful"), EmojiCategory.NATURE),
        EmojiEntry("🌺", "Hibiscus", listOf("flower", "bangla"), EmojiCategory.NATURE),
        EmojiEntry("🌹", "Rose", listOf("golap", "love"), EmojiCategory.NATURE),
        EmojiEntry("🌻", "Sunflower", listOf("flower", "sun"), EmojiCategory.NATURE),
        EmojiEntry("🌿", "Herb", listOf("leaf", "green"), EmojiCategory.NATURE),
        EmojiEntry("🌧️", "Rain", listOf("brishti", "monsoon"), EmojiCategory.NATURE),
        EmojiEntry("☀️", "Sun", listOf("morning", "rod"), EmojiCategory.NATURE),
        EmojiEntry("🌙", "Crescent moon", listOf("moon", "eid"), EmojiCategory.NATURE),
        EmojiEntry("🌊", "Wave", listOf("river", "nodi"), EmojiCategory.NATURE),
        EmojiEntry("🦋", "Butterfly", listOf("projapoti"), EmojiCategory.NATURE),

        // Food
        EmojiEntry("☕", "Tea or coffee", listOf("cha", "coffee"), EmojiCategory.FOOD),
        EmojiEntry("🍵", "Green tea", listOf("cha", "drink"), EmojiCategory.FOOD),
        EmojiEntry("🍚", "Rice", listOf("bhat", "food"), EmojiCategory.FOOD),
        EmojiEntry("🍛", "Curry rice", listOf("biryani", "khana"), EmojiCategory.FOOD),
        EmojiEntry("🥭", "Mango", listOf("aam", "fruit"), EmojiCategory.FOOD),
        EmojiEntry("🍉", "Watermelon", listOf("tormuj", "fruit"), EmojiCategory.FOOD),
        EmojiEntry("🍰", "Cake", listOf("mishti", "sweet"), EmojiCategory.FOOD),
        EmojiEntry("🍕", "Pizza", listOf("food"), EmojiCategory.FOOD),
        EmojiEntry("🥥", "Coconut", listOf("dab"), EmojiCategory.FOOD),
        EmojiEntry("🌶️", "Chili", listOf("jhal", "spicy"), EmojiCategory.FOOD),

        // Objects
        EmojiEntry("🎉", "Party", listOf("celebrate", "congrats"), EmojiCategory.OBJECTS),
        EmojiEntry("🎁", "Gift", listOf("upohar", "present"), EmojiCategory.OBJECTS),
        EmojiEntry("📱", "Phone", listOf("android", "mobile"), EmojiCategory.OBJECTS),
        EmojiEntry("📚", "Books", listOf("boi", "study"), EmojiCategory.OBJECTS),
        EmojiEntry("🎵", "Music", listOf("gaan", "song"), EmojiCategory.OBJECTS),
        EmojiEntry("📸", "Camera", listOf("chobi", "photo"), EmojiCategory.OBJECTS),
        EmojiEntry("✍️", "Writing", listOf("lekha", "note"), EmojiCategory.OBJECTS),
        EmojiEntry("💡", "Idea", listOf("light", "smart"), EmojiCategory.OBJECTS),
        EmojiEntry("🚀", "Rocket", listOf("launch", "fast"), EmojiCategory.OBJECTS),

        // Flags
        EmojiEntry("🇧🇩", "Bangladesh", listOf("bd", "bangla", "flag"), EmojiCategory.FLAGS),
        EmojiEntry("🇮🇳", "India", listOf("in", "kolkata", "flag"), EmojiCategory.FLAGS),
        EmojiEntry("🇬🇧", "United Kingdom", listOf("uk", "english"), EmojiCategory.FLAGS),
        EmojiEntry("🇺🇸", "United States", listOf("us", "america"), EmojiCategory.FLAGS),
        EmojiEntry("🇨🇦", "Canada", listOf("ca", "flag"), EmojiCategory.FLAGS),
        EmojiEntry("🇸🇬", "Singapore", listOf("sg", "flag"), EmojiCategory.FLAGS)
    )

    private val byChar = all.associateBy { it.char }

    fun filter(category: EmojiCategory, query: String, recents: List<String>): List<EmojiEntry> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isNotEmpty()) {
            return all.filter { entry ->
                entry.name.lowercase().contains(trimmed) ||
                    entry.keywords.any { it.contains(trimmed) } ||
                    entry.char == trimmed
            }
        }
        return if (category == EmojiCategory.RECENT) {
            recents.mapNotNull { byChar[it] }
        } else {
            all.filter { it.category == category }
        }
    }

    fun pushRecent(recents: List<String>, emoji: String, limit: Int = 16): List<String> {
        return (listOf(emoji) + recents.filterNot { it == emoji }).take(limit)
    }
}
