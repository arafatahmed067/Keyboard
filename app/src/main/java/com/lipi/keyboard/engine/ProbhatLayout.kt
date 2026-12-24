package com.lipi.keyboard.engine

data class KeySpec(
    val label: String,
    val output: String,
    val hint: String? = null,
    val accessibilityLabel: String = label,
    val weight: Float = 1f,
    val action: KeyAction = KeyAction.CHARACTER
)

enum class KeyAction {
    CHARACTER,
    SHIFT,
    BACKSPACE,
    MODE_SYMBOLS,
    MODE_ALPHA,
    LANGUAGE_SWITCH,
    EMOJI_PANEL,
    SPACE,
    ENTER,
    HASANTA
}

object ProbhatLayout {

    val numberRow: List<KeySpec> = listOf(
        KeySpec("১", "১", "1"), KeySpec("২", "২", "2"),
        KeySpec("৩", "৩", "3"), KeySpec("৪", "৪", "4"),
        KeySpec("৫", "৫", "5"), KeySpec("৬", "৬", "6"),
        KeySpec("৭", "৭", "7"), KeySpec("৮", "৮", "8"),
        KeySpec("৯", "৯", "9"), KeySpec("০", "০", "0")
    )

    val extraKarRow: List<KeySpec> = listOf(
        KeySpec("ে", "ে", "ৈ", accessibilityLabel = "E-kar"),
        KeySpec("ৈ", "ৈ", accessibilityLabel = "Oi-kar"),
        KeySpec("ো", "ো", "ৌ", accessibilityLabel = "O-kar"),
        KeySpec("ৌ", "ৌ", accessibilityLabel = "Ou-kar"),
        KeySpec("ৃ", "ৃ", accessibilityLabel = "Rri-kar"),
        KeySpec("্", "\u09CD", accessibilityLabel = "Hasanta conjunct joiner", action = KeyAction.HASANTA),
        KeySpec("ঁ", "ঁ", accessibilityLabel = "Chandrabindu"),
        KeySpec("ৎ", "ৎ", accessibilityLabel = "Khanda ta"),
        KeySpec("ঞ", "ঞ", accessibilityLabel = "Nyo"),
        KeySpec("।", "।", "॥", accessibilityLabel = "Danda")
    )

    val normalRows: List<List<KeySpec>> = listOf(
        listOf(
            KeySpec("দ", "দ", "ধ"), KeySpec("ূ", "ূ", "ঊ"), KeySpec("ী", "ী", "ঈ"),
            KeySpec("র", "র", "ড়"), KeySpec("ট", "ট", "ঠ"), KeySpec("এ", "এ", "ঐ"),
            KeySpec("ু", "ু", "উ"), KeySpec("ি", "ি", "ই"), KeySpec("ও", "ও", "ঔ"),
            KeySpec("প", "প", "ফ")
        ),
        listOf(
            KeySpec("া", "া", "অ"), KeySpec("স", "স", "ষ"), KeySpec("ড", "ড", "ঢ"),
            KeySpec("ত", "ত", "থ"), KeySpec("গ", "গ", "ঘ"), KeySpec("হ", "হ", "ঃ"),
            KeySpec("জ", "জ", "ঝ"), KeySpec("ক", "ক", "খ"), KeySpec("ল", "ল", "ং")
        ),
        listOf(
            KeySpec("য়", "য়", "য"), KeySpec("শ", "শ", "ঢ়"), KeySpec("চ", "চ", "ছ"),
            KeySpec("আ", "আ", "ঋ"), KeySpec("ব", "ব", "ভ"), KeySpec("ন", "ন", "ণ"),
            KeySpec("ম", "ম", "ঙ")
        )
    )

    val shiftedRows: List<List<KeySpec>> = listOf(
        listOf(
            KeySpec("ধ", "ধ", "দ"), KeySpec("ঊ", "ঊ", "ূ"), KeySpec("ঈ", "ঈ", "ী"),
            KeySpec("ড়", "ড়", "র"), KeySpec("ঠ", "ঠ", "ট"), KeySpec("ঐ", "ঐ", "এ"),
            KeySpec("উ", "উ", "ু"), KeySpec("ই", "ই", "ি"), KeySpec("ঔ", "ঔ", "ও"),
            KeySpec("ফ", "ফ", "প")
        ),
        listOf(
            KeySpec("অ", "অ", "া"), KeySpec("ষ", "ষ", "স"), KeySpec("ঢ", "ঢ", "ড"),
            KeySpec("থ", "থ", "ত"), KeySpec("ঘ", "ঘ", "গ"), KeySpec("ঃ", "ঃ", "হ"),
            KeySpec("ঝ", "ঝ", "জ"), KeySpec("খ", "খ", "ক"), KeySpec("ং", "ং", "ল")
        ),
        listOf(
            KeySpec("য", "য", "য়"), KeySpec("ঢ়", "ঢ়", "শ"), KeySpec("ছ", "ছ", "চ"),
            KeySpec("ঋ", "ঋ", "আ"), KeySpec("ভ", "ভ", "ব"), KeySpec("ণ", "ণ", "ন"),
            KeySpec("ঙ", "ঙ", "ম")
        )
    )

    fun rows(shifted: Boolean): List<List<KeySpec>> = if (shifted) shiftedRows else normalRows
}
