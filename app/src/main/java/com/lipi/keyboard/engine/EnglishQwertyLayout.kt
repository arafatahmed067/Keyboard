package com.lipi.keyboard.engine

object EnglishQwertyLayout {

    val numberRow: List<KeySpec> = ('1'..'9').map { KeySpec(it.toString(), it.toString()) } +
        KeySpec("0", "0")

    private val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    private val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    private val row3 = listOf("z", "x", "c", "v", "b", "n", "m")

    fun rows(shifted: Boolean): List<List<KeySpec>> {
        fun transform(list: List<String>) = list.map { ch ->
            val value = if (shifted) ch.uppercase() else ch
            KeySpec(label = value, output = value)
        }
        return listOf(transform(row1), transform(row2), transform(row3))
    }

    val symbolsPage1: List<List<KeySpec>> = listOf(
        numberRow,
        listOf("@", "#", "৳", "_", "&", "-", "+", "(", ")", "/").map { KeySpec(it, it) },
        listOf("*", "\"", "'", ":", ";", "!", "?").map { KeySpec(it, it) }
    )

    val symbolsPage2: List<List<KeySpec>> = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "△").map { KeySpec(it, it) },
        listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}").map { KeySpec(it, it) },
        listOf("%", "©", "®", "™", "[", "]", "\\").map { KeySpec(it, it) }
    )
}
