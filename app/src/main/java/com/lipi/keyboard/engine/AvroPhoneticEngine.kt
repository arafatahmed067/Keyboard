package com.lipi.keyboard.engine

/**
 * Lipi Keyboard — Rule-Based Avro-Style Phonetic Transliteration Engine.
 *
 * Original implementation supporting:
 * - Independent vowels & dependent vowel kars (কার)
 * - Full Bangla consonants including aspirates
 * - Automatic hasanta (্) conjunct formation (যুক্তাক্ষর)
 * - y-phala (্য), r-phala (্র), reph (র্)
 * - Anusvara (ং), visarga (ঃ), chandrabindu (ঁ), khanda-ta (ৎ)
 * - Bangla numerals (০-৯), danda (।), explicit ZWNJ/ZWJ separators
 * - Supplemental local orthographic disambiguation suggestions
 */
object AvroPhoneticEngine {

    private const val HASANTA = '\u09CD'
    private const val ZWJ = '\u200D'
    private const val ZWNJ = '\u200C'
    private const val NUKTA = '\u09BC'

    data class TransliterationResult(
        val primary: String,
        val suggestions: List<String>
    )

    private enum class PatternType {
        NORMAL, REPH, Y_PHALA, CHANDRABINDU, VISARGA, KHANDA_TA, INHERENT_O
    }

    private data class PatternEntry(
        val latin: String,
        val bn: String,
        val isVowel: Boolean = false,
        val forceKar: String? = null,
        val noConjunct: Boolean = false,
        val type: PatternType = PatternType.NORMAL
    )

    private val banglaConsonants = setOf(
        "ক", "খ", "গ", "ঘ", "ঙ",
        "চ", "ছ", "জ", "ঝ", "ঞ",
        "ট", "ঠ", "ড", "ঢ", "ণ",
        "ত", "থ", "দ", "ধ", "ন",
        "প", "ফ", "ব", "ভ", "ম",
        "য", "র", "ল", "শ", "ষ",
        "স", "হ", "ড়", "ঢ়", "য়",
        "ড়", "ঢ়", "য়"
    )

    private val banglaDigits = mapOf(
        '0' to '০', '1' to '১', '2' to '২', '3' to '৩', '4' to '৪',
        '5' to '৫', '6' to '৬', '7' to '৭', '8' to '৮', '9' to '৯'
    )

    private val vowelToKar = mapOf(
        "আ" to "া", "ই" to "ি", "ঈ" to "ী", "উ" to "ু", "ঊ" to "ূ",
        "ঋ" to "ৃ", "এ" to "ে", "ঐ" to "ৈ", "ও" to "ো", "ঔ" to "ৌ"
    )

    private val asciiVowels = setOf('a', 'e', 'i', 'o', 'u', 'A', 'E', 'I', 'O', 'U')
    private val asciiLetters = (('a'..'z') + ('A'..'Z')).toSet()

    private val rawPatterns = listOf(
        // Multi-character conjuncts & special sequences
        PatternEntry("ngchh", "ঞ্ছ"),
        PatternEntry("ngch", "ঞ্চ"),
        PatternEntry("ngkh", "ঙ্খ"),
        PatternEntry("nggh", "ঙ্ঘ"),
        PatternEntry("ngjh", "ঞ্ঝ"),
        PatternEntry("shchh", "শ্ছ"),
        PatternEntry("shch", "শ্চ"),
        PatternEntry("ShTh", "ষ্ঠ"),
        PatternEntry("Shth", "ষ্ঠ"),
        PatternEntry("ShT", "ষ্ট"),
        PatternEntry("ShN", "ষ্ণ"),
        PatternEntry("chh", "ছ"),
        PatternEntry("kSh", "ক্ষ"),
        PatternEntry("ksh", "ক্ষ"),
        PatternEntry("kkh", "ক্ষ"),
        PatternEntry("kSS", "ক্ষ"),
        PatternEntry("NGg", "ঙ্গ"),
        PatternEntry("ngg", "ঙ্গ"),
        PatternEntry("ngk", "ঙ্ক"),
        PatternEntry("ngc", "ঞ্চ"),
        PatternEntry("ngj", "ঞ্জ"),
        PatternEntry("jng", "জ্ঞ"),
        PatternEntry("GG", "জ্ঞ"),
        PatternEntry("gg", "জ্ঞ"),
        PatternEntry("rri", "ঋ", isVowel = true),
        PatternEntry("RRI", "ঋ", isVowel = true),
        PatternEntry("OI", "ঐ", isVowel = true),
        PatternEntry("oi", "ঐ", isVowel = true),
        PatternEntry("OU", "ঔ", isVowel = true),
        PatternEntry("ou", "ঔ", isVowel = true),
        PatternEntry("ee", "ঈ", isVowel = true),
        PatternEntry("oo", "উ", isVowel = true),
        PatternEntry("OO", "ঊ", isVowel = true),
        PatternEntry("ng", "ং", noConjunct = true),
        PatternEntry("Ng", "ঙ"),
        PatternEntry("NG", "ঞ"),
        PatternEntry("kh", "খ"),
        PatternEntry("gh", "ঘ"),
        PatternEntry("ch", "চ"),
        PatternEntry("jh", "ঝ"),
        PatternEntry("Th", "ঠ"),
        PatternEntry("Dh", "ঢ"),
        PatternEntry("th", "থ"),
        PatternEntry("dh", "ধ"),
        PatternEntry("ph", "ফ"),
        PatternEntry("bh", "ভ"),
        PatternEntry("sh", "শ"),
        PatternEntry("Sh", "ষ"),
        PatternEntry("Rh", "ঢ়"),
        PatternEntry("rr", "র্", noConjunct = true, type = PatternType.REPH),
        PatternEntry("t`", "ৎ", noConjunct = true, type = PatternType.KHANDA_TA),
        PatternEntry("t_", "ৎ", noConjunct = true, type = PatternType.KHANDA_TA),
        PatternEntry(",,", "$HASANTA$ZWNJ", noConjunct = true),
        PatternEntry("..", ".", noConjunct = true),
        PatternEntry("::", ":", noConjunct = true),
        PatternEntry("^^", "^", noConjunct = true),
        PatternEntry("$$", "$", noConjunct = true),

        // Single vowels
        PatternEntry("a", "আ", isVowel = true),
        PatternEntry("A", "আ", isVowel = true),
        PatternEntry("i", "ই", isVowel = true),
        PatternEntry("I", "ঈ", isVowel = true),
        PatternEntry("u", "উ", isVowel = true),
        PatternEntry("U", "ঊ", isVowel = true),
        PatternEntry("e", "এ", isVowel = true),
        PatternEntry("E", "এ", isVowel = true),
        PatternEntry("o", "অ", isVowel = true, type = PatternType.INHERENT_O),
        PatternEntry("O", "ও", isVowel = true, forceKar = "ো"),

        // Single consonants
        PatternEntry("k", "ক"), PatternEntry("K", "ক"),
        PatternEntry("g", "গ"), PatternEntry("G", "গ"),
        PatternEntry("c", "চ"), PatternEntry("C", "চ"),
        PatternEntry("j", "জ"), PatternEntry("J", "জ"),
        PatternEntry("T", "ট"), PatternEntry("D", "ড"),
        PatternEntry("N", "ণ"), PatternEntry("t", "ত"),
        PatternEntry("d", "দ"), PatternEntry("n", "ন"),
        PatternEntry("p", "প"), PatternEntry("P", "প"),
        PatternEntry("f", "ফ"), PatternEntry("F", "ফ"),
        PatternEntry("b", "ব"), PatternEntry("B", "ব"),
        PatternEntry("v", "ভ"), PatternEntry("V", "ভ"),
        PatternEntry("m", "ম"), PatternEntry("M", "ম"),
        PatternEntry("z", "য"),
        PatternEntry("Z", "য", type = PatternType.Y_PHALA),
        PatternEntry("y", "য়"), PatternEntry("Y", "য়"),
        PatternEntry("r", "র"), PatternEntry("R", "ড়"),
        PatternEntry("l", "ল"), PatternEntry("L", "ল"),
        PatternEntry("S", "শ"), PatternEntry("s", "স"),
        PatternEntry("h", "হ"), PatternEntry("H", "হ"),
        PatternEntry("w", "ব"), PatternEntry("W", "ব"),
        PatternEntry("q", "ক"), PatternEntry("Q", "ক"),
        PatternEntry("x", "ক্স"), PatternEntry("X", "ক্স"),

        // Diacritics & punctuation
        PatternEntry("^", "ঁ", noConjunct = true, type = PatternType.CHANDRABINDU),
        PatternEntry(":", "ঃ", noConjunct = true, type = PatternType.VISARGA),
        PatternEntry(".", "।", noConjunct = true),
        PatternEntry("$", "৳", noConjunct = true),
        PatternEntry("`", "", noConjunct = true)
    )

    private val patternsByFirstChar: Map<Char, List<PatternEntry>> =
        rawPatterns
            .sortedByDescending { it.latin.length }
            .groupBy { it.latin[0] }

    /**
     * Supplemental local orthographic disambiguation for common Banglish inputs
     * where lowercase 'o' may represent 'ো' or 'nn'/'ny' reflects standard spelling.
     */
    private val contextualDisambiguation = mapOf(
        "bhalobashi" to listOf("ভালোবাসি", "ভালবাসি"),
        "valobashi" to listOf("ভালোবাসি", "ভালবাসি"),
        "bhalobasha" to listOf("ভালোবাসা", "ভালবাসা"),
        "dhonnobad" to listOf("ধন্যবাদ"),
        "dhonyobad" to listOf("ধন্যবাদ"),
        "kemon" to listOf("কেমন"),
        "tomar" to listOf("তোমার"),
        "tumi" to listOf("তুমি"),
        "bhalo" to listOf("ভালো", "ভাল"),
        "bangladesh" to listOf("বাংলাদেশ"),
        "shobai" to listOf("সবাই"),
        "sobai" to listOf("সবাই"),
        "shundor" to listOf("সুন্দর"),
        "sundor" to listOf("সুন্দর"),
        "shokal" to listOf("সকাল"),
        "sokal" to listOf("সকাল"),
        "kobita" to listOf("কবিতা"),
        "bondhu" to listOf("বন্ধু"),
        "kotha" to listOf("কথা"),
        "manush" to listOf("মানুষ"),
        "jibon" to listOf("জীবন"),
        "shomoy" to listOf("সময়"),
        "somoy" to listOf("সময়"),
        "ekhon" to listOf("এখন"),
        "korbo" to listOf("করব", "করবো"),
        "jabo" to listOf("যাব", "যাবো"),
        "khabo" to listOf("খাব", "খাবো"),
        "ache" to listOf("আছে"),
        "hobe" to listOf("হবে"),
        "cholo" to listOf("চলো", "চল"),
        "choto" to listOf("ছোট", "ছোটো"),
        "boro" to listOf("বড়", "বড়ো"),
        "nomoshkar" to listOf("নমস্কার"),
        "bhasha" to listOf("ভাষা", "ভাশা"),
        "jao" to listOf("যাও", "জাও"),
        "bristi" to listOf("বৃষ্টি"),
        "brishti" to listOf("বৃষ্টি"),
        "shrishti" to listOf("সৃষ্টি"),
        "drishti" to listOf("দৃষ্টি"),
        "koshto" to listOf("কষ্ট"),
        "ekti" to listOf("একটি"),
        "kolkata" to listOf("কলকাতা"),
        "korte" to listOf("করতে", "কর্তে"),
        "swadhin" to listOf("স্বাধীন"),
        "bishwas" to listOf("বিশ্বাস"),
        "byartho" to listOf("ব্যর্থ"),
        "probhat" to listOf("প্রভাত"),
        "avro" to listOf("অভ্র"),
        "dhaka" to listOf("ঢাকা"),
        "chottogram" to listOf("চট্টগ্রাম"),
        "sylhet" to listOf("সিলেট"),
        "onchol" to listOf("অঞ্চল")
    )

    private val vowelOrKarChars = "অআইঈউঊঋএঐওঔািীুূৃেৈোৌ"
    private val consonantOAlternationRegex = Regex("([bcdfghjklmnpqrstvwxyz])o(?=[bcdfghjklmnpqrstvwxyz])", RegexOption.IGNORE_CASE)
    private val asciiWordRegex = Regex("^[a-zA-Z]+$")

    private fun lastUnit(sb: StringBuilder): String {
        if (sb.isEmpty()) return ""
        val last = sb[sb.length - 1]
        if (last == NUKTA && sb.length >= 2) {
            return sb.substring(sb.length - 2)
        }
        return last.toString()
    }

    private fun endsWithConsonant(sb: StringBuilder): Boolean {
        if (sb.isEmpty()) return false
        val unit = lastUnit(sb)
        if (unit == HASANTA.toString() || unit == ZWJ.toString() || unit == ZWNJ.toString()) return false
        return banglaConsonants.contains(unit) || (unit.length == 2 && unit[1] == NUKTA)
    }

    private fun endsWithVowelOrKar(sb: StringBuilder): Boolean {
        return sb.isNotEmpty() && vowelOrKarChars.contains(sb[sb.length - 1])
    }

    fun transliterate(input: String): String {
        if (input.isEmpty()) return ""

        val out = StringBuilder(input.length * 2)
        var i = 0
        var lastWasConsonant = false
        var explicitBreak = false

        while (i < input.length) {
            val ch = input[i]

            if (ch.isWhitespace()) {
                out.append(ch)
                i++
                lastWasConsonant = false
                explicitBreak = false
                continue
            }

            val digit = banglaDigits[ch]
            if (digit != null) {
                out.append(digit)
                i++
                lastWasConsonant = false
                explicitBreak = false
                continue
            }

            val matched = patternsByFirstChar[ch]?.firstOrNull { entry ->
                input.startsWith(entry.latin, startIndex = i)
            }

            if (matched == null) {
                out.append(ch)
                i++
                lastWasConsonant = false
                explicitBreak = false
                continue
            }

            val nextIdx = i + matched.latin.length

            if (matched.latin == "ng" && nextIdx < input.length && asciiVowels.contains(input[nextIdx])) {
                if (lastWasConsonant && !explicitBreak && endsWithConsonant(out)) {
                    out.append(HASANTA)
                }
                out.append('ঙ')
                i = nextIdx
                lastWasConsonant = true
                explicitBreak = false
                continue
            }

            if (matched.latin == "`") {
                explicitBreak = true
                lastWasConsonant = false
                i = nextIdx
                continue
            }

            when (matched.type) {
                PatternType.REPH -> {
                    out.append("র্")
                    lastWasConsonant = false
                    explicitBreak = true
                }
                PatternType.Y_PHALA -> {
                    // Check 'র' FIRST so rZ outputs র‍্য (র + ZWJ + ্ + য) instead of reph র্য
                    if (out.endsWith("র") && !explicitBreak && lastWasConsonant) {
                        out.append(ZWJ).append(HASANTA).append('য')
                    } else if (lastWasConsonant && !explicitBreak && endsWithConsonant(out)) {
                        out.append(HASANTA).append('য')
                    } else {
                        out.append('য')
                    }
                    lastWasConsonant = true
                    explicitBreak = false
                }
                PatternType.INHERENT_O -> {
                    if (lastWasConsonant && !explicitBreak) {
                        explicitBreak = true
                        lastWasConsonant = false
                    } else if (endsWithVowelOrKar(out)) {
                        out.append('ও')
                        explicitBreak = false
                        lastWasConsonant = false
                    } else {
                        out.append('অ')
                        explicitBreak = false
                        lastWasConsonant = false
                    }
                }
                else -> {
                    val isMiddleY = matched.latin == "y" && i > 0 && asciiLetters.contains(input[i - 1])
                    if (isMiddleY && lastWasConsonant && !explicitBreak && endsWithConsonant(out)) {
                        out.append(HASANTA).append('য')
                        lastWasConsonant = true
                        explicitBreak = false
                    } else if (matched.isVowel) {
                        if (lastWasConsonant && !explicitBreak && endsWithConsonant(out)) {
                            out.append(matched.forceKar ?: vowelToKar[matched.bn].orEmpty())
                        } else {
                            out.append(matched.bn)
                        }
                        lastWasConsonant = false
                        explicitBreak = false
                    } else if (matched.noConjunct) {
                        out.append(matched.bn)
                        lastWasConsonant = false
                        explicitBreak = matched.latin != ",,"
                    } else {
                        if (lastWasConsonant && !explicitBreak && endsWithConsonant(out)) {
                            val prev = lastUnit(out)
                            if (prev != "য়" && prev != "ড়" && prev != "ঢ়" && prev != "য়" && prev != "ড়" && prev != "ঢ়") {
                                out.append(HASANTA)
                            }
                        }
                        out.append(matched.bn)
                        lastWasConsonant = true
                        explicitBreak = false
                    }
                }
            }
            i = nextIdx
        }

        return out.toString()
    }

    fun transliterateWithSuggestions(word: String): TransliterationResult {
        if (word.isEmpty()) return TransliterationResult("", emptyList())

        val primary = transliterate(word)
        val suggestions = LinkedHashSet<String>()

        contextualDisambiguation[word.lowercase()]?.let { suggestions.addAll(it) }
        if (primary.isNotEmpty()) suggestions.add(primary)

        if (consonantOAlternationRegex.containsMatchIn(word)) {
            val altLatin = consonantOAlternationRegex.replace(word) { "${it.groupValues[1]}O" }
            val altBn = transliterate(altLatin)
            if (altBn.isNotEmpty()) suggestions.add(altBn)
        }

        if (asciiWordRegex.matches(word)) {
            suggestions.add(word)
        }

        return TransliterationResult(
            primary = primary,
            suggestions = suggestions.take(4)
        )
    }
}
