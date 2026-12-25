package com.lipi.keyboard.engine

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

/**
 * Offline frequency-based word suggestion & SymSpell English auto-correct engine.
 *
 * Features:
 * - Precomputed SymSpell delete index up to edit distance 2 (for sub-millisecond lookups).
 * - Full Damerau-Levenshtein distance (substitution, insertion, deletion, adjacent swap).
 * - QWERTY neighbouring-key distance weighting so adjacent-key typos outrank distant edits.
 * - High-confidence auto-correct guard on space & punctuation.
 * - Restored-word ignore set (words reverted with Backspace are not auto-corrected again).
 * - On-device learned word frequency boosting (never synced anywhere).
 * - Bangla (Avro & Probhat): suggest-only, NEVER auto-replaces user text.
 *
 * Word list provenance:
 *   Base vocabulary & mid/tail frequencies from hermitdave/FrequencyWords
 *   (OpenSubtitles 2018, MIT License, Copyright (c) 2016 Hermit Dave).
 *   Top everyday entries include manually adjusted ranking weights (see WORDLIST_LICENSE.md).
 */
class WordSuggestionEngine(
    enEntries: List<Pair<String, Int>> = DEFAULT_EN_FALLBACK,
    bnEntries: List<Pair<String, Int>> = DEFAULT_BN_FALLBACK
) {
    data class WordFreq(val word: String, val freq: Int)

    private data class CandidateScore(
        val word: String,
        val distance: Int,
        val score: Double
    )

    private val enList: List<WordFreq>
    private val enFreqMap: Map<String, Int>
    private val enByFirstChar: Map<Char, List<WordFreq>>
    private val symSpellDeletes: Map<String, List<String>>
    private val bnList: List<WordFreq>
    private val bnByFirstChar: Map<Char, List<WordFreq>>

    private val learnedEnCounts = ConcurrentHashMap<String, Int>()
    private val learnedBnCounts = ConcurrentHashMap<String, Int>()

    init {
        val sortedEn = enEntries
            .map { (w, f) -> WordFreq(w.lowercase(), f) }
            .filter { it.word.isNotEmpty() }
            .distinctBy { it.word }
            .sortedByDescending { it.freq }
        enList = sortedEn
        enFreqMap = sortedEn.associate { it.word to it.freq }
        enByFirstChar = sortedEn.groupBy { it.word.first() }
        symSpellDeletes = buildSymSpellDeleteIndex(sortedEn.take(MAX_SYMSPELL_WORDS))

        val sortedBn = bnEntries
            .map { (w, f) -> WordFreq(w, f) }
            .filter { it.word.isNotEmpty() }
            .distinctBy { it.word }
            .sortedByDescending { it.freq }
        bnList = sortedBn
        bnByFirstChar = sortedBn.groupBy { it.word.first() }
    }

    /**
     * Imports previously learned on-device word counts from local DataStore.
     */
    fun importLearnedWords(enMap: Map<String, Int>, bnMap: Map<String, Int>) {
        learnedEnCounts.clear()
        enMap.forEach { (word, count) ->
            val clean = word.trim().lowercase()
            if (clean.length >= 2 && count > 0) learnedEnCounts[clean] = count
        }
        learnedBnCounts.clear()
        bnMap.forEach { (word, count) ->
            val clean = word.trim()
            if (clean.length >= 2 && count > 0) learnedBnCounts[clean] = count
        }
    }

    /**
     * Records a word typed by the user (strictly on-device; caller must skip
     * password, email, and URL fields).
     */
    fun recordWordUsage(word: String, isBangla: Boolean) {
        val clean = if (isBangla) word.trim() else word.trim().lowercase()
        if (clean.length < 2 || clean.length > 32) return
        if (!isBangla && clean.any { !((it in 'a'..'z') || it == '\'') }) return
        if (isBangla && clean.first() !in '\u0980'..'\u09FF') return
        val map = if (isBangla) learnedBnCounts else learnedEnCounts
        map.merge(clean, 1) { old, inc -> (old + inc).coerceAtMost(1000) }
    }

    fun clearLearnedWords() {
        learnedEnCounts.clear()
        learnedBnCounts.clear()
    }

    fun learnedCountTotal(): Int = learnedEnCounts.size + learnedBnCounts.size

    /**
     * Returns offline English suggestions matching the typed prefix, learned words,
     * or closest SymSpell typo correction (Damerau-Levenshtein <= 2).
     */
    fun suggestEnglish(prefix: String, limit: Int = 3): List<String> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase()
        val results = LinkedHashSet<String>()

        // Curated instant contraction/typo match first
        CURATED_EN_CORRECTIONS[lower]?.let { fixed ->
            results.add(applyCaseLike(fixed, clean))
        }

        // Exact prefix matches combining base frequency + learned usage boost
        val prefixMatches = ArrayList<Pair<String, Double>>()
        val seen = HashSet<String>()
        enByFirstChar[lower.first()]?.forEach { entry ->
            if (entry.word.startsWith(lower) && seen.add(entry.word)) {
                val learnedBoost = (learnedEnCounts[entry.word] ?: 0) * LEARNED_SUGGEST_BONUS
                prefixMatches.add(entry.word to (entry.freq.toDouble() + learnedBoost))
            }
        }
        learnedEnCounts.forEach { (word, count) ->
            if (word.startsWith(lower) && seen.add(word)) {
                prefixMatches.add(word to (50_000.0 + count * LEARNED_SUGGEST_BONUS))
            }
        }
        prefixMatches.sortByDescending { it.second }
        for ((word, _) in prefixMatches) {
            results.add(applyCaseLike(word, clean))
            if (results.size >= limit) return results.toList()
        }

        // SymSpell fuzzy suggestions up to Damerau-Levenshtein distance 2
        if (lower.length >= 2) {
            val ranked = findSymSpellCandidates(lower, maxEditDistance = if (lower.length >= 5) 2 else 1)
            for (cand in ranked) {
                results.add(applyCaseLike(cand.word, clean))
                if (results.size >= limit) break
            }
        }

        return results.take(limit)
    }

    /**
     * Computes a high-confidence English auto-correction on space or punctuation.
     * Returns null when the typed word is already known, was previously restored
     * by Backspace ([ignoredWords]), is an acronym, or confidence is too low.
     */
    fun autoCorrectEnglish(
        word: String,
        ignoredWords: Set<String> = emptySet()
    ): String? {
        val clean = word.trim()
        if (clean.length < 2) return null
        if (clean.any { !((it in 'a'..'z') || (it in 'A'..'Z') || it == '\'') }) return null
        // Never alter ALL-CAPS acronyms (OK, API, APK, USA, PDF, etc.)
        if (clean.length >= 2 && clean.all { it.isUpperCase() }) return null

        val lower = clean.lowercase()
        // Never re-correct a word the user explicitly restored with Backspace
        if (ignoredWords.contains(lower)) return null
        // If user frequently typed this exact word, treat it as valid
        if ((learnedEnCounts[lower] ?: 0) >= 3) return null

        // Curated high-confidence contraction/typo map always takes priority
        CURATED_EN_CORRECTIONS[lower]?.let { fixed ->
            val cased = applyCaseLike(fixed, clean)
            return if (cased != clean) cased else null
        }

        // Already a known English word — leave untouched
        if (enFreqMap.containsKey(lower)) return null
        if (lower.length < 3) return null

        val maxDist = if (lower.length >= 5) 2 else 1
        val candidates = findSymSpellCandidates(lower, maxEditDistance = maxDist)
        val best = candidates.firstOrNull() ?: return null

        // High-confidence guard:
        // - Distance 1: accept top candidate with reasonable frequency
        // - Distance 2: require long enough word + strong frequency/clarity margin
        val bestFreq = effectiveEnFreq(best.word)
        val confident = when (best.distance) {
            1 -> bestFreq >= 7_000
            2 -> {
                val runnerUp = candidates.getOrNull(1)
                val clearWinner = runnerUp == null || best.score >= runnerUp.score + 0.55
                lower.length >= 5 && bestFreq >= 30_000 && clearWinner
            }
            else -> false
        }
        if (!confident) return null

        val cased = applyCaseLike(best.word, clean)
        return if (cased != clean) cased else null
    }

    /**
     * Returns offline Unicode Bangla prefix suggestions for Probhat mode.
     * Suggest-only: caller must NEVER auto-replace the user's text.
     */
    fun suggestBangla(prefix: String, limit: Int = 3): List<String> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val matches = ArrayList<Pair<String, Double>>()
        val seen = HashSet<String>()

        bnByFirstChar[clean.first()]?.forEach { entry ->
            if (entry.word.startsWith(clean) && seen.add(entry.word)) {
                val learnedBoost = (learnedBnCounts[entry.word] ?: 0) * LEARNED_BN_BONUS
                matches.add(entry.word to (entry.freq.toDouble() + learnedBoost))
            }
        }
        learnedBnCounts.forEach { (word, count) ->
            if (word.startsWith(clean) && seen.add(word)) {
                matches.add(word to (12_000.0 + count * LEARNED_BN_BONUS))
            }
        }
        matches.sortByDescending { it.second }
        return matches.take(limit).map { it.first }
    }

    /**
     * Combines Avro's phonetic transliteration candidates (always kept first)
     * with high-frequency Bangla word completions & learned words.
     */
    fun enrichAvroSuggestions(
        avroSuggestions: List<String>,
        limit: Int = 4
    ): List<String> {
        val combined = LinkedHashSet<String>()
        avroSuggestions.forEach { combined.add(it) }
        val topBangla = avroSuggestions.firstOrNull()
        if (!topBangla.isNullOrEmpty() && topBangla.first() in '\u0980'..'\u09FF') {
            val completions = suggestBangla(topBangla, limit = 3)
            for (word in completions) {
                if (combined.size >= limit) break
                combined.add(word)
            }
        }
        return combined.take(limit)
    }

    private fun effectiveEnFreq(word: String): Int {
        val base = enFreqMap[word] ?: 0
        val learned = (learnedEnCounts[word] ?: 0) * 15_000
        return base + learned
    }

    private fun findSymSpellCandidates(lower: String, maxEditDistance: Int): List<CandidateScore> {
        val matchedWords = LinkedHashSet<String>()
        val queries = generateDeletes(lower, maxEditDistance)
        queries.add(lower)

        for (q in queries) {
            symSpellDeletes[q]?.let { bucket ->
                for (w in bucket) {
                    if (abs(w.length - lower.length) <= maxEditDistance) {
                        matchedWords.add(w)
                    }
                }
            }
        }

        val scored = ArrayList<CandidateScore>(matchedWords.size)
        for (candidate in matchedWords) {
            if (candidate == lower) continue
            val dist = damerauLevenshtein(lower, candidate, maxEditDistance)
            if (dist <= 0 || dist > maxEditDistance) continue

            val freq = effectiveEnFreq(candidate).coerceAtLeast(1)
            val freqScore = ln(freq.toDouble() + 1.0)
            val keyPenalty = substitutionKeyDistanceCost(lower, candidate)
            val firstCharBonus = if (candidate[0] == lower[0]) 0.45 else 0.0
            val editCost = dist * 3.1 + keyPenalty * 0.85
            val finalScore = freqScore + firstCharBonus - editCost
            scored.add(CandidateScore(candidate, dist, finalScore))
        }

        scored.sortWith(compareBy<CandidateScore> { it.distance }.thenByDescending { it.score })
        return scored.take(6)
    }

    /**
     * Builds the SymSpell delete index up to edit distance 2 (prefix-capped for
     * fast startup and compact memory footprint on low-RAM Android devices).
     */
    private fun buildSymSpellDeleteIndex(words: List<WordFreq>): Map<String, List<String>> {
        val index = HashMap<String, MutableList<String>>(words.size * 4)
        for (entry in words) {
            val w = entry.word
            if (w.length < 2) continue
            val maxDel = if (w.length >= 5) 2 else 1
            val keyWord = if (w.length > SYMSPELL_PREFIX_LEN) w.substring(0, SYMSPELL_PREFIX_LEN) else w
            val deletes = generateDeletes(keyWord, maxDel)
            deletes.add(keyWord)
            for (d in deletes) {
                val list = index.getOrPut(d) { ArrayList(2) }
                if (list.size < MAX_BUCKET_SIZE) {
                    list.add(w)
                }
            }
        }
        return index
    }

    private fun generateDeletes(word: String, maxDistance: Int): MutableSet<String> {
        val result = HashSet<String>()
        if (maxDistance <= 0 || word.length <= 1) return result
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(word to 0)
        while (queue.isNotEmpty()) {
            val (curr, depth) = queue.removeFirst()
            if (depth >= maxDistance || curr.length <= 1) continue
            for (i in curr.indices) {
                val deleted = curr.removeRange(i, i + 1)
                if (result.add(deleted) && depth + 1 < maxDistance && deleted.length > 2) {
                    queue.add(deleted to (depth + 1))
                }
            }
        }
        return result
    }

    /**
     * Optimal String Alignment / Damerau-Levenshtein distance with early cutoff
     * at [maxDistance]. Supports insertion, deletion, substitution, and adjacent swap.
     */
    internal fun damerauLevenshtein(a: String, b: String, maxDistance: Int = 2): Int {
        val la = a.length
        val lb = b.length
        if (abs(la - lb) > maxDistance) return maxDistance + 1
        if (a == b) return 0

        val dp = Array(la + 1) { IntArray(lb + 1) }
        for (i in 0..la) dp[i][0] = i
        for (j in 0..lb) dp[0][j] = j

        for (i in 1..la) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..lb) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDistance) return maxDistance + 1
        }
        return dp[la][lb]
    }

    /**
     * Measures average QWERTY physical key distance for substituted character pairs
     * so adjacent-key slips (e.g. `s` vs `a`, `m` vs `n`) receive a lower penalty.
     */
    internal fun substitutionKeyDistanceCost(typed: String, candidate: String): Double {
        if (typed.length != candidate.length) return 0.55
        var penalty = 0.0
        var diffs = 0
        for (i in typed.indices) {
            if (typed[i] != candidate[i]) {
                diffs++
                val p1 = QWERTY_COORDS[typed[i]]
                val p2 = QWERTY_COORDS[candidate[i]]
                if (p1 != null && p2 != null) {
                    val dist = hypot(p1.first - p2.first, p1.second - p2.second)
                    penalty += (dist / 2.2).coerceIn(0.15, 1.8)
                } else {
                    penalty += 1.0
                }
            }
        }
        return if (diffs == 0) 0.0 else penalty / diffs
    }

    private fun applyCaseLike(target: String, sample: String): String {
        if (target == "I" || target.startsWith("I'")) return target
        if (sample.isNotEmpty() && sample.all { it.isUpperCase() } && sample.length > 1) {
            return target.uppercase()
        }
        if (sample.isNotEmpty() && sample[0].isUpperCase()) {
            return target.replaceFirstChar { it.uppercaseChar() }
        }
        return target
    }

    companion object {
        private const val MAX_SYMSPELL_WORDS = 4500
        private const val SYMSPELL_PREFIX_LEN = 12
        private const val MAX_BUCKET_SIZE = 18
        private const val LEARNED_SUGGEST_BONUS = 22_000.0
        private const val LEARNED_BN_BONUS = 5_000.0

        private val QWERTY_COORDS: Map<Char, Pair<Double, Double>> = mapOf(
            'q' to (0.0 to 0.0), 'w' to (1.0 to 0.0), 'e' to (2.0 to 0.0), 'r' to (3.0 to 0.0), 't' to (4.0 to 0.0),
            'y' to (5.0 to 0.0), 'u' to (6.0 to 0.0), 'i' to (7.0 to 0.0), 'o' to (8.0 to 0.0), 'p' to (9.0 to 0.0),
            'a' to (0.35 to 1.0), 's' to (1.35 to 1.0), 'd' to (2.35 to 1.0), 'f' to (3.35 to 1.0), 'g' to (4.35 to 1.0),
            'h' to (5.35 to 1.0), 'j' to (6.35 to 1.0), 'k' to (7.35 to 1.0), 'l' to (8.35 to 1.0),
            'z' to (0.85 to 2.0), 'x' to (1.85 to 2.0), 'c' to (2.85 to 2.0), 'v' to (3.85 to 2.0),
            'b' to (4.85 to 2.0), 'n' to (5.85 to 2.0), 'm' to (6.85 to 2.0)
        )

        private val CURATED_EN_CORRECTIONS: Map<String, String> = mapOf(
            "im" to "I'm",
            "i'm" to "I'm",
            "ive" to "I've",
            "ill" to "I'll",
            "dont" to "don't",
            "cant" to "can't",
            "wont" to "won't",
            "didnt" to "didn't",
            "doesnt" to "doesn't",
            "isnt" to "isn't",
            "arent" to "aren't",
            "wasnt" to "wasn't",
            "werent" to "weren't",
            "couldnt" to "couldn't",
            "shouldnt" to "shouldn't",
            "wouldnt" to "wouldn't",
            "havent" to "haven't",
            "hasnt" to "hasn't",
            "youre" to "you're",
            "theyre" to "they're",
            "thats" to "that's",
            "whats" to "what's",
            "heres" to "here's",
            "theres" to "there's",
            "teh" to "the",
            "hte" to "the",
            "adn" to "and",
            "taht" to "that",
            "wiht" to "with",
            "thier" to "their",
            "recieve" to "receive",
            "becuase" to "because",
            "definately" to "definitely",
            "seperate" to "separate",
            "tommorow" to "tomorrow",
            "untill" to "until",
            "writting" to "writing",
            "occured" to "occurred",
            "goverment" to "government",
            "accomodate" to "accommodate",
            "thnaks" to "thanks",
            "pleaes" to "please",
            "hellp" to "hello",
            "frend" to "friend",
            "bueatiful" to "beautiful",
            "mesage" to "message",
            "keybord" to "keyboard",
            "phoen" to "phone",
            "yuo" to "you",
            "hwo" to "how",
            "i" to "I"
        )

        val DEFAULT_EN_FALLBACK: List<Pair<String, Int>> = listOf(
            "the" to 999999, "to" to 900000, "you" to 850000, "and" to 820000,
            "it" to 760000, "is" to 740000, "that" to 720000, "in" to 700000,
            "hello" to 500000, "world" to 450000, "keyboard" to 400000,
            "thank" to 380000, "thanks" to 370000, "good" to 360000,
            "great" to 350000, "morning" to 340000, "love" to 330000,
            "friend" to 320000, "message" to 310000, "please" to 300000,
            "with" to 290000, "have" to 285000, "this" to 280000,
            "from" to 275000, "what" to 270000, "when" to 265000,
            "where" to 260000, "will" to 255000, "would" to 250000,
            "could" to 245000, "should" to 240000, "about" to 235000,
            "their" to 230000, "there" to 225000, "because" to 220000,
            "typewriter" to 215000, "typing" to 210000, "definitely" to 205000,
            "separate" to 200000, "receive" to 195000, "tomorrow" to 190000,
            "beautiful" to 185000, "something" to 180000, "everything" to 175000
        )

        val DEFAULT_BN_FALLBACK: List<Pair<String, Int>> = listOf(
            "আমি" to 90000, "বাংলা" to 89500, "বাংলাদেশ" to 89000,
            "আমার" to 88500, "ভালোবাসি" to 88000, "ভালো" to 87500,
            "ধন্যবাদ" to 87000, "তুমি" to 86500, "আপনি" to 86000,
            "আমরা" to 85500, "তোমার" to 85000, "আপনার" to 84500,
            "কেমন" to 84000, "আছেন" to 83500, "আছি" to 83000,
            "অভ্র" to 82500, "প্রভাত" to 82000, "ভাষা" to 81500,
            "বৃষ্টি" to 81000, "অঞ্চল" to 80500, "স্বাধীন" to 80000,
            "দেশের" to 79500, "দেশ" to 79000, "সকাল" to 78500
        )

        fun loadFromAssets(context: Context): WordSuggestionEngine {
            val en = readWordListAsset(context, "en_words.txt").ifEmpty { DEFAULT_EN_FALLBACK }
            val bn = readWordListAsset(context, "bn_words.txt").ifEmpty { DEFAULT_BN_FALLBACK }
            return WordSuggestionEngine(en, bn)
        }

        private fun readWordListAsset(context: Context, fileName: String): List<Pair<String, Int>> {
            return runCatching {
                context.assets.open(fileName).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.mapNotNull { line ->
                        val tab = line.indexOf('\t')
                        if (tab <= 0) return@mapNotNull null
                        val w = line.substring(0, tab).trim()
                        val f = line.substring(tab + 1).trim().toIntOrNull() ?: return@mapNotNull null
                        if (w.isEmpty()) null else w to f
                    }.toList()
                }
            }.getOrDefault(emptyList())
        }
    }
}
