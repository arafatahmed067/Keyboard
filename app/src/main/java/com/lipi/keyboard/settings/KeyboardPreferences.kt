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
    val designStyle: DesignStyle = DesignStyle.LIQUID_GLASS,
    val palette: LipiPalette = LipiPalette.PORCELAIN,
    val banglaLayout: BanglaLayoutMode = BanglaLayoutMode.AVRO,
    val lastLanguage: PreferredInputLanguage = PreferredInputLanguage.BANGLA,
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val showNumberRow: Boolean = false,
    val heightScale: Float = 1.0f,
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
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val HEIGHT_SCALE = floatPreferencesKey("height_scale")
        val RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
    }

    val settings: Flow<KeyboardSettings> = context.lipiDataStore.data.map { prefs ->
        val style = runCatching {
            DesignStyle.valueOf(prefs[Keys.DESIGN_STYLE] ?: DesignStyle.LIQUID_GLASS.name)
        }.getOrDefault(DesignStyle.LIQUID_GLASS)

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
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
            heightScale = (prefs[Keys.HEIGHT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
            recentEmojis = recents
        )
    }

    suspend fun setDesignStyle(style: DesignStyle) {
        context.lipiDataStore.edit { it[Keys.DESIGN_STYLE] = style.name }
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
        context.lipiDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.lipiDataStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun setHeightScale(scale: Float) {
        context.lipiDataStore.edit { it[Keys.HEIGHT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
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
}
