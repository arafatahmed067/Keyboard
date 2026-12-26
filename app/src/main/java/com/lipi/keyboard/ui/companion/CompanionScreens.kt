package com.lipi.keyboard.ui.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.audio.TypewriterSoundKind
import com.lipi.keyboard.clipboard.ClipboardLogic
import com.lipi.keyboard.engine.AvroPhoneticEngine
import com.lipi.keyboard.engine.KeyAction
import com.lipi.keyboard.ime.KeyboardMode
import com.lipi.keyboard.ime.KeyboardUiState
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.ui.keyboard.LipiKeyboardView
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette

private data class CompanionColors(
    val bg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val doneBg: Color,
    val doneInk: Color
)

@Composable
private fun rememberCompanionColors(palette: LipiPalette, systemDark: Boolean): CompanionColors {
    val useDark = palette.isDark || systemDark
    return remember(palette, useDark) {
        if (useDark) {
            val baseBg = if (palette.isDark) palette.surfaceAlt else lerp(Color(0xFF101318), palette.surfaceAlt, 0.25f)
            val cardBg = if (palette.isDark) palette.surfaceBase else lerp(Color(0xFF1B2028), palette.surfaceBase, 0.20f)
            val accent = if (palette.isDark) palette.accent else lerp(palette.accent, Color.White, 0.30f)
            CompanionColors(
                bg = baseBg,
                cardBg = cardBg,
                cardBorder = Color.White.copy(alpha = 0.12f),
                textPrimary = Color(0xFFF3F4F6),
                textSecondary = Color(0xFFB6BFC9),
                accent = accent,
                onAccent = if (palette.isDark) palette.accentText else Color(0xFF0A1416),
                doneBg = Color(0xFF16A34A).copy(alpha = 0.22f),
                doneInk = Color(0xFF86EFAC)
            )
        } else {
            CompanionColors(
                bg = lerp(Color(0xFFF4F5F7), palette.surfaceBase, 0.48f),
                cardBg = lerp(Color.White, palette.keyBg, 0.35f),
                cardBorder = lerp(Color(0xFFE5E7EB), palette.accent, 0.16f),
                textPrimary = palette.keyText,
                textSecondary = palette.keyHint,
                accent = palette.accent,
                onAccent = palette.accentText,
                doneBg = Color(0xFFDCFCE7),
                doneInk = Color(0xFF166534)
            )
        }
    }
}

@Composable
fun LipiCompanionApp(
    settings: KeyboardSettings,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    onOpenImeSettings: () -> Unit,
    onOpenInputPicker: () -> Unit,
    onSelectDesignStyle: (DesignStyle) -> Unit,
    onSelectPalette: (LipiPalette) -> Unit,
    onSelectBanglaLayout: (BanglaLayoutMode) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onSoundVolumeChange: (Float) -> Unit,
    onToggleNumberRow: (Boolean) -> Unit,
    onToggleEnglishSuggestions: (Boolean) -> Unit,
    onToggleEnglishAutoCorrect: (Boolean) -> Unit,
    onToggleBanglaSuggestions: (Boolean) -> Unit,
    onToggleAutoCapitalize: (Boolean) -> Unit,
    onToggleDoubleSpacePeriod: (Boolean) -> Unit,
    onToggleLearnWords: (Boolean) -> Unit,
    onClearLearnedWords: () -> Unit,
    onHeightChange: (Float) -> Unit,
    onPreviewKeySound: (TypewriterSoundKind) -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val colors = rememberCompanionColors(settings.palette, systemDark)
    val useDarkScheme = settings.palette.isDark || systemDark
    val scheme = if (useDarkScheme) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.bg,
            surface = colors.cardBg,
            onSurface = colors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.bg,
            surface = colors.cardBg,
            onSurface = colors.textPrimary
        )
    }

    var testInputText by remember { mutableStateOf("") }
    var livePreviewText by remember { mutableStateOf("Tap keys below to feel & hear! ") }
    var previewClipStore by remember { mutableStateOf(mapOf<Long, String>()) }
    var livePreviewState by remember {
        mutableStateOf(
            KeyboardUiState(
                mode = KeyboardMode.BANGLA,
                banglaLayout = settings.banglaLayout,
                enterLabel = "↵"
            )
        )
    }
    val scroll = rememberScrollState()
    val learnedTotal = settings.learnedEnWords.size + settings.learnedBnWords.size
    val step3Done = testInputText.isNotBlank()

    MaterialTheme(colorScheme = scheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .safeDrawingPadding()
                .verticalScroll(scroll)
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Lipi Keyboard • লিপি কিবোর্ড",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Offline Bangla & English keyboard (সম্পূর্ণ অফলাইন — ইন্টারনেট ছাড়াই চলে)",
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }

            // 3-STEP BILINGUAL SETUP GUIDE (ticks each completed step automatically)
            SectionCard(title = "3-step setup • ৩ ধাপে চালু করুন", colors = colors) {
                SetupStepRow(
                    step = 1,
                    done = isImeEnabled,
                    title = "Enable Lipi Keyboard • লিপি চালু করুন",
                    subtitle = if (isImeEnabled) "Done — enabled in system settings." else "Turn on Lipi Keyboard in Android settings.",
                    colors = colors
                )
                Button(
                    onClick = onOpenImeSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isImeEnabled) colors.doneBg else colors.accent,
                        contentColor = if (isImeEnabled) colors.doneInk else colors.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text(
                        text = if (isImeEnabled) "✓ Opened / Manage Settings" else "1. Open Keyboard Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SetupStepRow(
                    step = 2,
                    done = isImeSelected,
                    title = "Select Lipi Keyboard • কিবোর্ড বেছে নিন",
                    subtitle = if (isImeSelected) "Done — Lipi is your active keyboard." else "Pick Lipi Keyboard as your active input method.",
                    colors = colors
                )
                OutlinedButton(
                    onClick = onOpenInputPicker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text(
                        text = if (isImeSelected) "✓ Active (Tap to switch)" else "2. Select Active Keyboard",
                        color = colors.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SetupStepRow(
                    step = 3,
                    done = step3Done,
                    title = "Try typing here • এখানে লিখে দেখুন",
                    subtitle = if (step3Done) "Great! You are ready to type." else "Tap the box below and type ami, bangla, or hello.",
                    colors = colors
                )
                OutlinedTextField(
                    value = testInputText,
                    onValueChange = { testInputText = it },
                    placeholder = { Text("Tap & type here… (এখানে লিখুন)", color = colors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
            }

            // 1. LANGUAGES
            SectionCard(title = "Languages • ভাষা", colors = colors) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BanglaLayoutMode.entries.forEach { mode ->
                        val active = mode == settings.banglaLayout
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) colors.accent else colors.cardBorder.copy(alpha = 0.45f))
                                .clickable { onSelectBanglaLayout(mode) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mode.shortLabel} (${mode.label})",
                                color = if (active) colors.onAccent else colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                Text(
                    text = "Tip: Tap the Mode button in the top bar or long-press the Space bar to switch between অভ্র, প্রভাত, and EN. Slide left on Backspace to select and delete.",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }

            // 2. LOOK (Design styles + all 5 palettes + interactive preview)
            SectionCard(title = "Look • চেহারা", colors = colors) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = livePreviewText.ifEmpty { "Tap keys below…" },
                        fontSize = 14.sp,
                        fontFamily = if (settings.designStyle == DesignStyle.TYPEWRITER) FontFamily.Serif else FontFamily.Default,
                        color = if (livePreviewText.isEmpty()) colors.textSecondary else colors.textPrimary,
                        maxLines = 2
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
                ) {
                    LipiKeyboardView(
                        state = livePreviewState.copy(banglaLayout = settings.banglaLayout),
                        settings = settings,
                        onKeyPressDown = { spec ->
                            val kind = when (spec.action) {
                                KeyAction.SPACE -> TypewriterSoundKind.SPACE
                                KeyAction.BACKSPACE -> TypewriterSoundKind.BACKSPACE
                                KeyAction.SHIFT, KeyAction.LANGUAGE_SWITCH, KeyAction.MODE_SYMBOLS, KeyAction.MODE_ALPHA -> TypewriterSoundKind.SHIFT
                                KeyAction.ENTER -> TypewriterSoundKind.ENTER
                                else -> TypewriterSoundKind.LETTER
                            }
                            onPreviewKeySound(kind)
                        },
                        onKeyPress = { spec ->
                            when (spec.action) {
                                KeyAction.BACKSPACE -> {
                                    if (livePreviewState.composingRaw.isNotEmpty()) {
                                        val nextRaw = livePreviewState.composingRaw.dropLast(1)
                                        val res = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
                                        livePreviewState = livePreviewState.copy(
                                            composingRaw = nextRaw,
                                            suggestions = if (nextRaw.isEmpty()) emptyList() else res.suggestions
                                        )
                                    } else if (livePreviewText.isNotEmpty()) {
                                        livePreviewText = livePreviewText.dropLast(1)
                                    }
                                }
                                KeyAction.SPACE -> {
                                    if (livePreviewState.composingRaw.isNotEmpty()) {
                                        val committed = livePreviewState.suggestions.firstOrNull()
                                            ?: AvroPhoneticEngine.transliterate(livePreviewState.composingRaw)
                                        livePreviewText += "$committed "
                                        livePreviewState = livePreviewState.copy(composingRaw = "", suggestions = emptyList())
                                    } else {
                                        livePreviewText += " "
                                    }
                                }
                                KeyAction.ENTER -> livePreviewText += "\n"
                                KeyAction.SHIFT -> livePreviewState = livePreviewState.copy(isShifted = !livePreviewState.isShifted)
                                KeyAction.LANGUAGE_SWITCH -> {
                                    val next = if (livePreviewState.mode == KeyboardMode.BANGLA) KeyboardMode.ENGLISH else KeyboardMode.BANGLA
                                    livePreviewState = livePreviewState.copy(mode = next, composingRaw = "", suggestions = emptyList(), isShifted = false)
                                }
                                KeyAction.MODE_SYMBOLS -> {
                                    val next = if (livePreviewState.mode == KeyboardMode.SYMBOLS_1) KeyboardMode.SYMBOLS_2 else KeyboardMode.SYMBOLS_1
                                    livePreviewState = livePreviewState.copy(mode = next)
                                }
                                KeyAction.MODE_ALPHA -> livePreviewState = livePreviewState.copy(mode = KeyboardMode.ENGLISH)
                                KeyAction.EMOJI_PANEL -> {
                                    val next = if (livePreviewState.mode == KeyboardMode.EMOJI) KeyboardMode.ENGLISH else KeyboardMode.EMOJI
                                    livePreviewState = livePreviewState.copy(mode = next)
                                }
                                else -> {
                                    val useAvro = livePreviewState.mode == KeyboardMode.BANGLA && settings.banglaLayout == BanglaLayoutMode.AVRO
                                    if (useAvro && spec.output.length == 1 && spec.output[0].isLetterOrDigit()) {
                                        val nextRaw = livePreviewState.composingRaw + spec.output
                                        val res = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
                                        livePreviewState = livePreviewState.copy(composingRaw = nextRaw, suggestions = res.suggestions)
                                    } else {
                                        livePreviewText += spec.output
                                        if (livePreviewState.isShifted) {
                                            livePreviewState = livePreviewState.copy(isShifted = false)
                                        }
                                    }
                                }
                            }
                        },
                        onCycleLanguage = {
                            livePreviewState = when {
                                livePreviewState.mode == KeyboardMode.BANGLA && settings.banglaLayout == BanglaLayoutMode.AVRO -> {
                                    onSelectBanglaLayout(BanglaLayoutMode.PROBHAT)
                                    livePreviewState.copy(mode = KeyboardMode.BANGLA, banglaLayout = BanglaLayoutMode.PROBHAT, composingRaw = "", suggestions = emptyList())
                                }
                                livePreviewState.mode == KeyboardMode.BANGLA && settings.banglaLayout == BanglaLayoutMode.PROBHAT -> {
                                    livePreviewState.copy(mode = KeyboardMode.ENGLISH, composingRaw = "", suggestions = emptyList())
                                }
                                else -> {
                                    onSelectBanglaLayout(BanglaLayoutMode.AVRO)
                                    livePreviewState.copy(mode = KeyboardMode.BANGLA, banglaLayout = BanglaLayoutMode.AVRO, composingRaw = "", suggestions = emptyList())
                                }
                            }
                        },
                        onToggleModeChooser = { show -> livePreviewState = livePreviewState.copy(showModeChooser = show) },
                        onToggleClipboard = {
                            val opening = livePreviewState.mode != KeyboardMode.CLIPBOARD
                            livePreviewState = livePreviewState.copy(
                                mode = if (opening) KeyboardMode.CLIPBOARD else KeyboardMode.ENGLISH,
                                showModeChooser = false
                            )
                        },
                        onClipboardPaste = { entry ->
                            val full = previewClipStore[entry.id] ?: entry.preview
                            livePreviewText += full
                            livePreviewState = livePreviewState.copy(mode = KeyboardMode.ENGLISH)
                        },
                        onClipboardTogglePin = { id ->
                            val now = System.currentTimeMillis()
                            livePreviewState = livePreviewState.copy(
                                clipboardEntries = ClipboardLogic.togglePin(livePreviewState.clipboardEntries, id, now)
                            )
                        },
                        onClipboardDelete = { id ->
                            previewClipStore = previewClipStore - id
                            livePreviewState = livePreviewState.copy(
                                clipboardEntries = livePreviewState.clipboardEntries.filterNot { it.id == id }
                            )
                        },
                        onClipboardClearRecent = {
                            val now = System.currentTimeMillis()
                            val kept = ClipboardLogic.clearRecent(livePreviewState.clipboardEntries, now)
                            val keptIds = kept.map { it.id }.toSet()
                            previewClipStore = previewClipStore.filterKeys { it in keptIds }
                            livePreviewState = livePreviewState.copy(clipboardEntries = kept)
                        },
                        onClipboardRefreshExpired = {
                            val now = System.currentTimeMillis()
                            livePreviewState = livePreviewState.copy(
                                clipboardEntries = ClipboardLogic.filterActive(livePreviewState.clipboardEntries, now)
                            )
                        },
                        onCloseClipboard = {
                            livePreviewState = livePreviewState.copy(mode = KeyboardMode.ENGLISH)
                        },
                        onLongPressHint = { hint -> livePreviewText += hint },
                        onSuggestionPick = { word ->
                            livePreviewText += "$word "
                            livePreviewState = livePreviewState.copy(composingRaw = "", suggestions = emptyList())
                        },
                        onSelectBanglaLayout = { layout ->
                            onSelectBanglaLayout(layout)
                            livePreviewState = livePreviewState.copy(mode = KeyboardMode.BANGLA, banglaLayout = layout, composingRaw = "", suggestions = emptyList())
                        },
                        onSelectMode = { mode ->
                            livePreviewState = livePreviewState.copy(mode = mode, composingRaw = "", suggestions = emptyList())
                        },
                        onEmojiSelected = { emoji -> livePreviewText += emoji },
                        onEmojiCategorySelected = { cat -> livePreviewState = livePreviewState.copy(emojiCategory = cat, emojiSearchQuery = "") },
                        onEmojiSearchToggle = { focused -> livePreviewState = livePreviewState.copy(isEmojiSearchFocused = focused) },
                        onEmojiBackspace = {
                            if (livePreviewState.emojiSearchQuery.isNotEmpty()) {
                                livePreviewState = livePreviewState.copy(emojiSearchQuery = livePreviewState.emojiSearchQuery.dropLast(1))
                            } else if (livePreviewText.isNotEmpty()) {
                                livePreviewText = livePreviewText.dropLast(1)
                            }
                        },
                        onCloseEmoji = { livePreviewState = livePreviewState.copy(mode = KeyboardMode.ENGLISH) }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesignStyle.entries.forEach { style ->
                        val active = style == settings.designStyle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) colors.accent else colors.cardBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .background(if (active) colors.accent.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onSelectDesignStyle(style) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = style.label,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = if (style == DesignStyle.TYPEWRITER) FontFamily.Serif else FontFamily.Default,
                                    color = colors.textPrimary
                                )
                                Text(style.tagline, fontSize = 12.sp, color = colors.textSecondary)
                            }
                            if (active) {
                                Text("Active", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Text(
                    text = "All 5 palettes tint Typewriter's deck, rims, legends, active switch, and Backspace.",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LipiPalette.entries.forEach { palette ->
                        val active = palette == settings.palette
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable { onSelectPalette(palette) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceBase)
                                    .border(
                                        width = if (active) 3.dp else 1.dp,
                                        color = if (active) colors.accent else colors.cardBorder,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent)
                                )
                            }
                            Text(
                                text = palette.displayName.split(" ").first(),
                                fontSize = 11.sp,
                                color = if (active) colors.accent else colors.textSecondary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // 3. SOUND AND VIBRATION
            SectionCard(title = "Sound and vibration • শব্দ ও ভাইব্রেশন", colors = colors) {
                ToggleRow("Haptic vibration", settings.hapticEnabled, colors, onToggleHaptic)
                ToggleRow("Key press sound", settings.soundEnabled, colors, onToggleSound)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Sound volume", fontSize = 14.sp, color = colors.textPrimary)
                        Text("${(settings.soundVolume * 100).toInt()}%", fontSize = 14.sp, color = colors.textSecondary)
                    }
                    Slider(
                        value = settings.soundVolume,
                        onValueChange = onSoundVolumeChange,
                        enabled = settings.soundEnabled,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                    )
                }
                ToggleRow("Show number row", settings.showNumberRow, colors, onToggleNumberRow)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Keyboard height", fontSize = 14.sp, color = colors.textPrimary)
                        Text("${(settings.heightScale * 100).toInt()}%", fontSize = 14.sp, color = colors.textSecondary)
                    }
                    Slider(
                        value = settings.heightScale,
                        onValueChange = onHeightChange,
                        valueRange = 0.85f..1.25f,
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                    )
                }
            }

            // 4. TYPING
            SectionCard(title = "Typing • টাইপিং", colors = colors) {
                ToggleRow("English word suggestions", settings.englishSuggestionsEnabled, colors, onToggleEnglishSuggestions)
                ToggleRow("English auto-correct on space & punctuation", settings.englishAutoCorrectEnabled, colors, onToggleEnglishAutoCorrect)
                ToggleRow("Bangla word suggestions (suggest only)", settings.banglaSuggestionsEnabled, colors, onToggleBanglaSuggestions)
                ToggleRow("English auto-capitalise sentences", settings.autoCapitalizeEnabled, colors, onToggleAutoCapitalize)
                ToggleRow("Double-space for period (. )", settings.doubleSpacePeriodEnabled, colors, onToggleDoubleSpacePeriod)
                ToggleRow("Learn words I type often (on device only)", settings.learnWordsEnabled, colors, onToggleLearnWords)
                OutlinedButton(
                    onClick = onClearLearnedWords,
                    enabled = learnedTotal > 0,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (learnedTotal > 0) "Clear learned words ($learnedTotal saved)" else "No learned words yet",
                        color = if (learnedTotal > 0) colors.accent else colors.textSecondary
                    )
                }
                Text(
                    text = "One Backspace restores an auto-corrected English word and stops re-correcting it. Bangla words are never replaced automatically. Suggestions, auto-correct, and learning turn off in password, email, and URL fields.",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
            }

            // 5. ABOUT AND LICENCES
            SectionCard(title = "About and licences • পরিচিতি ও লাইসেন্স", colors = colors) {
                Text(
                    text = "Lipi Keyboard is fully offline with zero INTERNET permission, no analytics, and no cloud sync. All settings and learned words stay strictly on this device in Jetpack DataStore.",
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    lineHeight = 19.sp
                )
                Text(
                    text = "Typewriter design reference & bundled WAV click samples: The-habib/Typewriter (MIT License, Copyright (c) 2026 Habib). Slab-serif font: Arvo (SIL Open Font License 1.1).",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
                Text(
                    text = "Word lists (en_words.txt, bn_words.txt): modified derivatives based on hermitdave/FrequencyWords (OpenSubtitles 2018, MIT License, Copyright (c) 2016 Hermit Dave). Top everyday words carry manually adjusted ranking weights for keyboard responsiveness — see assets/WORDLIST_LICENSE.md.",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun SetupStepRow(
    step: Int,
    done: Boolean,
    title: String,
    subtitle: String,
    colors: CompanionColors
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (done) colors.doneBg else colors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (done) "✓" else step.toString(),
                color = if (done) colors.doneInk else colors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    colors: CompanionColors,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardBg)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        content()
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    colors: CompanionColors,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent
            )
        )
    }
}
