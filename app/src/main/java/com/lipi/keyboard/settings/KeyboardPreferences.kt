package com.lipi.keyboard.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lipi.keyboard.engine.EmojiCatalog
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lipiDataStore by preferencesDataStore(name = "lipi_keyboard_prefs")

enum class BanglaLayoutMode(val label: String, val shortLabel: String) {
    AVRO("Avro Phonetic", "অভ্র"),
    PROBHAT("Probhat", "প্রভাত")
}

enum class PreferredInputLanguage {
    BANGLA,
    ENGLISH
}

data class KeyboardSettings(
    val designStyle: DesignStyle = DesignStyle.TYPEWRITER,
    val palette: LipiPalette = LipiPalette.PORCELAIN,
    val banglaLayout: BanglaLayoutMode = BanglaLayoutMode.AVRO,
    val lastLanguage: PreferredInputLanguage = PreferredInputLanguage.BANGLA,
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.8f,
    val typewriterSoundAutoEnabled: Boolean = false,
    val showNumberRow: Boolean = false,
    val heightScale: Float = 1.0f,
    val englishSuggestionsEnabled: Boolean = true,
    val englishAutoCorrectEnabled: Boolean = true,
    val banglaSuggestionsEnabled: Boolean = true,
    val autoCapitalizeEnabled: Boolean = true,
    val doubleSpacePeriodEnabled: Boolean = true,
    val learnWordsEnabled: Boolean = true,
    val learnedEnWords: Map<String, Int> = emptyMap(),
    val learnedBnWords: Map<String, Int> = emptyMap(),
    val recentEmojis: List<String> = EmojiCatalog.defaultRecents
)

class KeyboardPreferences(private val context: Context) {

    private object Keys {
        val DESIGN_STYLE = stringPreferencesKey("design_style")
        val PALETTE = stringPreferencesKey("palette")
        val BANGLA_LAYOUT = stringPreferencesKey("bangla_layout")
        val LAST_LANGUAGE = stringPreferencesKey("last_language")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val TYPEWRITER_SOUND_AUTO_ENABLED = booleanPreferencesKey("typewriter_sound_auto_enabled")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val HEIGHT_SCALE = floatPreferencesKey("height_scale")
        val EN_SUGGESTIONS = booleanPreferencesKey("en_suggestions_enabled")
        val EN_AUTO_CORRECT = booleanPreferencesKey("en_auto_correct_enabled")
        val BN_SUGGESTIONS = booleanPreferencesKey("bn_suggestions_enabled")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize_enabled")
        val DOUBLE_SPACE_PERIOD = booleanPreferencesKey("double_space_period_enabled")
        val LEARN_WORDS = booleanPreferencesKey("learn_words_enabled")
        val LEARNED_EN = stringPreferencesKey("learned_en_words")
        val LEARNED_BN = stringPreferencesKey("learned_bn_words")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
    }

    val settings: Flow<KeyboardSettings> = context.lipiDataStore.data.map { prefs ->
        val style = runCatching {
            DesignStyle.valueOf(prefs[Keys.DESIGN_STYLE] ?: DesignStyle.TYPEWRITER.name)
        }.getOrDefault(DesignStyle.TYPEWRITER)

        val palette = runCatching {
            LipiPalette.valueOf(prefs[Keys.PALETTE] ?: LipiPalette.PORCELAIN.name)
        }.getOrDefault(LipiPalette.PORCELAIN)

        val banglaLayout = runCatching {
            BanglaLayoutMode.valueOf(prefs[Keys.BANGLA_LAYOUT] ?: BanglaLayoutMode.AVRO.name)
        }.getOrDefault(BanglaLayoutMode.AVRO)

        val lastLanguage = runCatching {
            PreferredInputLanguage.valueOf(prefs[Keys.LAST_LANGUAGE] ?: PreferredInputLanguage.BANGLA.name)
        }.getOrDefault(PreferredInputLanguage.BANGLA)

        val recentsRaw = prefs[Keys.RECENT_EMOJIS]
        val recents = if (recentsRaw.isNullOrBlank()) {
            EmojiCatalog.defaultRecents
        } else {
            recentsRaw.split("|").filter { it.isNotBlank() }
        }

        KeyboardSettings(
            designStyle = style,
            palette = palette,
            banglaLayout = banglaLayout,
            lastLanguage = lastLanguage,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
            soundVolume = (prefs[Keys.SOUND_VOLUME] ?: 0.8f).coerceIn(0f, 1f),
            typewriterSoundAutoEnabled = prefs[Keys.TYPEWRITER_SOUND_AUTO_ENABLED] ?: false,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
            heightScale = (prefs[Keys.HEIGHT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
            englishSuggestionsEnabled = prefs[Keys.EN_SUGGESTIONS] ?: true,
            englishAutoCorrectEnabled = prefs[Keys.EN_AUTO_CORRECT] ?: true,
            banglaSuggestionsEnabled = prefs[Keys.BN_SUGGESTIONS] ?: true,
            autoCapitalizeEnabled = prefs[Keys.AUTO_CAPITALIZE] ?: true,
            doubleSpacePeriodEnabled = prefs[Keys.DOUBLE_SPACE_PERIOD] ?: true,
            learnWordsEnabled = prefs[Keys.LEARN_WORDS] ?: true,
            learnedEnWords = decodeWordMap(prefs[Keys.LEARNED_EN]),
            learnedBnWords = decodeWordMap(prefs[Keys.LEARNED_BN]),
            recentEmojis = recents
        )
    }

    suspend fun setDesignStyle(style: DesignStyle) {
        context.lipiDataStore.edit { prefs ->
            prefs[Keys.DESIGN_STYLE] = style.name
            if (style == DesignStyle.TYPEWRITER && prefs[Keys.TYPEWRITER_SOUND_AUTO_ENABLED] != true) {
                prefs[Keys.TYPEWRITER_SOUND_AUTO_ENABLED] = true
                prefs[Keys.SOUND_ENABLED] = true
            }
        }
    }

    suspend fun setPalette(palette: LipiPalette) {
        context.lipiDataStore.edit { it[Keys.PALETTE] = palette.name }
    }

    suspend fun setBanglaLayout(mode: BanglaLayoutMode) {
        context.lipiDataStore.edit {
            it[Keys.BANGLA_LAYOUT] = mode.name
            it[Keys.LAST_LANGUAGE] = PreferredInputLanguage.BANGLA.name
        }
    }

    suspend fun setLastLanguage(lang: PreferredInputLanguage) {
        context.lipiDataStore.edit { it[Keys.LAST_LANGUAGE] = lang.name }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.lipiDataStore.edit {
            it[Keys.SOUND_ENABLED] = enabled
            it[Keys.TYPEWRITER_SOUND_AUTO_ENABLED] = true
        }
    }

    suspend fun setSoundVolume(volume: Float) {
        context.lipiDataStore.edit { it[Keys.SOUND_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun setHeightScale(scale: Float) {
        context.lipiDataStore.edit { it[Keys.HEIGHT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setEnglishSuggestionsEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.EN_SUGGESTIONS] = enabled }
    }

    suspend fun setEnglishAutoCorrectEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.EN_AUTO_CORRECT] = enabled }
    }

    suspend fun setBanglaSuggestionsEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.BN_SUGGESTIONS] = enabled }
    }

    suspend fun setAutoCapitalizeEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
    }

    suspend fun setDoubleSpacePeriodEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.DOUBLE_SPACE_PERIOD] = enabled }
    }

    suspend fun setLearnWordsEnabled(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.LEARN_WORDS] = enabled }
    }

    suspend fun recordLearnedWord(word: String, isBangla: Boolean) {
        val clean = if (isBangla) word.trim() else word.trim().lowercase()
        if (clean.length < 2 || clean.length > 32) return
        if (clean.contains('\t') || clean.contains('\n')) return
        val key = if (isBangla) Keys.LEARNED_BN else Keys.LEARNED_EN
        context.lipiDataStore.edit { prefs ->
            val current = decodeWordMap(prefs[key]).toMutableMap()
            current[clean] = ((current[clean] ?: 0) + 1).coerceAtMost(1000)
            val trimmed = current.entries
                .sortedByDescending { it.value }
                .take(MAX_LEARNED_WORDS)
                .associate { it.key to it.value }
            prefs[key] = encodeWordMap(trimmed)
        }
    }

    suspend fun clearLearnedWords() {
        context.lipiDataStore.edit { prefs ->
            prefs.remove(Keys.LEARNED_EN)
            prefs.remove(Keys.LEARNED_BN)
        }
    }

    suspend fun recordRecentEmoji(emoji: String) {
        context.lipiDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_EMOJIS]
                ?.split("|")
                ?.filter { it.isNotBlank() }
                ?: EmojiCatalog.defaultRecents
            val updated = EmojiCatalog.pushRecent(current, emoji)
            prefs[Keys.RECENT_EMOJIS] = updated.joinToString("|")
        }
    }

    companion object {
        private const val MAX_LEARNED_WORDS = 300

        private fun encodeWordMap(map: Map<String, Int>): String =
            map.entries.joinToString("\n") { "${it.key}\t${it.value}" }

        private fun decodeWordMap(raw: String?): Map<String, Int> {
            if (raw.isNullOrBlank()) return emptyMap()
            val out = LinkedHashMap<String, Int>()
            raw.lineSequence().forEach { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) {
                    val w = line.substring(0, tab)
                    val c = line.substring(tab + 1).toIntOrNull()
                    if (w.isNotBlank() && c != null && c > 0) {
                        out[w] = c
                    }
                }
            }
            return out
        }
    }
}
