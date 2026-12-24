package com.lipi.keyboard.ime

import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lipi.keyboard.engine.AvroPhoneticEngine
import com.lipi.keyboard.engine.KeyAction
import com.lipi.keyboard.engine.KeySpec
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardPreferences
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.settings.PreferredInputLanguage
import com.lipi.keyboard.ui.keyboard.LipiKeyboardView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Native Android InputMethodService powering Lipi Keyboard.
 *
 * Audit corrections applied:
 * - Safe LifecycleRegistry currentState transitions across onCreate, onCreateInputView,
 *   onWindowShown, onWindowHidden, and onDestroy (avoids invalid duplicate ON_START crashes).
 * - Persists both Bangla layout (Avro/Probhat) and last language (Bangla/English) in DataStore.
 * - Inline one-tap mode switching across অভ্র, প্রভাত, EN, and Emoji directly inside the keyboard.
 * - Guarded onUpdateSelection so async editor callbacks do not prematurely wipe active composing text.
 * - Removes deprecated HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING on modern Android APIs.
 */
class LipiInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferences: KeyboardPreferences
    private val _settings = MutableStateFlow(KeyboardSettings())
    private val _uiState = MutableStateFlow(KeyboardUiState())
    val uiState: StateFlow<KeyboardUiState> = _uiState.asStateFlow()

    private var currentImeAction = EditorInfo.IME_ACTION_UNSPECIFIED
    private var lastShiftTapTimeMs = 0L

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        preferences = KeyboardPreferences(applicationContext)
        serviceScope.launch {
            preferences.settings.collect { loaded ->
                _settings.value = loaded
                _uiState.update { state ->
                    val preferredMode = if (state.isPasswordField) {
                        KeyboardMode.ENGLISH
                    } else if (state.mode == KeyboardMode.BANGLA || state.mode == KeyboardMode.ENGLISH) {
                        if (loaded.lastLanguage == PreferredInputLanguage.ENGLISH) {
                            KeyboardMode.ENGLISH
                        } else {
                            KeyboardMode.BANGLA
                        }
                    } else {
                        state.mode
                    }
                    state.copy(
                        banglaLayout = loaded.banglaLayout,
                        mode = preferredMode
                    )
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(lifecycle))
            setContent {
                val settings by _settings.collectAsState()
                val state by uiState.collectAsState()
                LipiKeyboardView(
                    state = state,
                    settings = settings,
                    onKeyPress = ::handleKeyPress,
                    onSuggestionPick = ::commitSuggestion,
                    onSelectBanglaLayout = ::switchBanglaLayout,
                    onSelectMode = ::switchMode,
                    onEmojiSelected = ::handleEmojiSelected,
                    onEmojiCategorySelected = { category ->
                        _uiState.update { it.copy(emojiCategory = category, emojiSearchQuery = "") }
                    },
                    onEmojiSearchToggle = { focused ->
                        _uiState.update { it.copy(isEmojiSearchFocused = focused) }
                    },
                    onCloseEmoji = {
                        switchMode(
                            if (_uiState.value.isPasswordField || _settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
                                KeyboardMode.ENGLISH
                            } else {
                                KeyboardMode.BANGLA
                            }
                        )
                    }
                )
            }
        }

        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)

        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }
        return composeView
    }

    override fun onWindowShown() {
        super.onWindowShown()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        currentInputConnection?.finishComposingText()
        _uiState.update { it.copy(composingRaw = "", suggestions = emptyList(), isEmojiSearchFocused = false) }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val inputType = attribute?.inputType ?: InputType.TYPE_NULL
        val isPassword = isSensitiveInput(inputType)
        currentImeAction = (attribute?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION

        val enterLabel = when (currentImeAction) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "↵"
        }

        val restoredMode = if (isPassword) {
            KeyboardMode.ENGLISH
        } else if (_settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
            KeyboardMode.ENGLISH
        } else {
            KeyboardMode.BANGLA
        }

        _uiState.update { current ->
            current.copy(
                isPasswordField = isPassword,
                mode = restoredMode,
                composingRaw = "",
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                emojiSearchQuery = "",
                enterLabel = enterLabel
            )
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (_uiState.value.composingRaw.isEmpty()) return

        // Only clear/commit composing when the user genuinely moves the cursor outside the composing span
        val leftCandidatesSpan = candidatesStart >= 0 && candidatesEnd >= 0 &&
            (newSelStart < candidatesStart || newSelEnd > candidatesEnd)
        val lostCandidates = candidatesStart == -1 && candidatesEnd == -1 &&
            (newSelStart != oldSelStart || newSelEnd != oldSelEnd)

        if (leftCandidatesSpan || lostCandidates) {
            currentInputConnection?.finishComposingText()
            _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        currentInputConnection?.finishComposingText()
        _uiState.update { it.copy(composingRaw = "", suggestions = emptyList(), isEmojiSearchFocused = false) }
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        serviceScope.cancel()
        store.clear()
        super.onDestroy()
    }

    private fun switchBanglaLayout(layout: BanglaLayoutMode) {
        if (_uiState.value.isPasswordField) return
        performFeedback()
        currentInputConnection?.let(::commitActiveComposing)
        _uiState.update {
            it.copy(
                mode = KeyboardMode.BANGLA,
                banglaLayout = layout,
                isShifted = false,
                isCapsLocked = false,
                isEmojiSearchFocused = false
            )
        }
        serviceScope.launch {
            preferences.setBanglaLayout(layout)
        }
    }

    private fun switchMode(nextMode: KeyboardMode) {
        if (_uiState.value.isPasswordField && nextMode == KeyboardMode.BANGLA) return
        performFeedback()
        currentInputConnection?.let(::commitActiveComposing)
        _uiState.update {
            it.copy(
                mode = nextMode,
                isShifted = false,
                isCapsLocked = false,
                isEmojiSearchFocused = false
            )
        }
        if (nextMode == KeyboardMode.BANGLA || nextMode == KeyboardMode.ENGLISH) {
            serviceScope.launch {
                preferences.setLastLanguage(
                    if (nextMode == KeyboardMode.ENGLISH) PreferredInputLanguage.ENGLISH
                    else PreferredInputLanguage.BANGLA
                )
            }
        }
    }

    private fun isSensitiveInput(inputType: Int): Boolean {
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
        if (klass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false
    }

    private fun handleKeyPress(spec: KeySpec) {
        performFeedback()
        val ic = currentInputConnection ?: return
        val state = _uiState.value

        if (state.isEmojiSearchFocused && spec.action == KeyAction.CHARACTER) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery + spec.output) }
            return
        }

        when (spec.action) {
            KeyAction.CHARACTER, KeyAction.HASANTA -> handleCharacterKey(ic, state, spec.output)
            KeyAction.SHIFT -> handleShift()
            KeyAction.BACKSPACE -> handleBackspace(ic, state)
            KeyAction.SPACE -> {
                if (state.isEmojiSearchFocused) {
                    _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery + " ") }
                } else {
                    commitActiveComposing(ic)
                    ic.commitText(" ", 1)
                }
            }
            KeyAction.ENTER -> handleEnter(ic, state)
            KeyAction.LANGUAGE_SWITCH -> {
                if (!state.isPasswordField) {
                    val next = if (state.mode == KeyboardMode.BANGLA) KeyboardMode.ENGLISH else KeyboardMode.BANGLA
                    switchMode(next)
                }
            }
            KeyAction.MODE_SYMBOLS -> {
                commitActiveComposing(ic)
                _uiState.update { current ->
                    val next = if (current.mode == KeyboardMode.SYMBOLS_1) KeyboardMode.SYMBOLS_2 else KeyboardMode.SYMBOLS_1
                    current.copy(mode = next, isEmojiSearchFocused = false)
                }
            }
            KeyAction.MODE_ALPHA -> {
                switchMode(
                    if (state.isPasswordField || _settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
                        KeyboardMode.ENGLISH
                    } else {
                        KeyboardMode.BANGLA
                    }
                )
            }
            KeyAction.EMOJI_PANEL -> {
                val target = if (state.mode == KeyboardMode.EMOJI) {
                    if (state.isPasswordField || _settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
                        KeyboardMode.ENGLISH
                    } else {
                        KeyboardMode.BANGLA
                    }
                } else {
                    KeyboardMode.EMOJI
                }
                switchMode(target)
            }
        }
    }

    private fun handleCharacterKey(ic: InputConnection, state: KeyboardUiState, output: String) {
        val useAvro = !state.isPasswordField &&
            state.mode == KeyboardMode.BANGLA &&
            state.banglaLayout == BanglaLayoutMode.AVRO

        if (useAvro && output.length == 1 && (output[0].isLetterOrDigit() || "^:.`_$,".contains(output[0]))) {
            val nextRaw = state.composingRaw + output
            val result = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
            val preview = result.suggestions.firstOrNull() ?: result.primary
            ic.setComposingText(preview, 1)
            _uiState.update { it.copy(composingRaw = nextRaw, suggestions = result.suggestions) }
            if (state.isShifted && !state.isCapsLocked) {
                _uiState.update { it.copy(isShifted = false) }
            }
            return
        }

        commitActiveComposing(ic)
        ic.commitText(output, 1)
        if (state.isShifted && !state.isCapsLocked) {
            _uiState.update { it.copy(isShifted = false) }
        }
    }

    private fun handleBackspace(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused && state.emojiSearchQuery.isNotEmpty()) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery.dropLast(1)) }
            return
        }

        if (state.composingRaw.isNotEmpty()) {
            val nextRaw = state.composingRaw.dropLast(1)
            if (nextRaw.isEmpty()) {
                ic.setComposingText("", 1)
                ic.finishComposingText()
                _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
            } else {
                val result = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
                val preview = result.suggestions.firstOrNull() ?: result.primary
                ic.setComposingText(preview, 1)
                _uiState.update { it.copy(composingRaw = nextRaw, suggestions = result.suggestions) }
            }
            return
        }

        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingTextInCodePoints(1, 0)
        }
    }

    private fun handleEnter(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused) {
            _uiState.update { it.copy(isEmojiSearchFocused = false) }
            return
        }
        commitActiveComposing(ic)
        val shouldPerformAction = currentImeAction != EditorInfo.IME_ACTION_UNSPECIFIED &&
            currentImeAction != EditorInfo.IME_ACTION_NONE
        if (shouldPerformAction) {
            ic.performEditorAction(currentImeAction)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun handleShift() {
        val now = System.currentTimeMillis()
        val isDoubleTap = now - lastShiftTapTimeMs < 320L
        lastShiftTapTimeMs = now

        _uiState.update { current ->
            when {
                current.isCapsLocked -> current.copy(isShifted = false, isCapsLocked = false)
                isDoubleTap && current.isShifted -> current.copy(isShifted = true, isCapsLocked = true)
                else -> current.copy(isShifted = !current.isShifted, isCapsLocked = false)
            }
        }
    }

    private fun commitActiveComposing(ic: InputConnection) {
        val state = _uiState.value
        if (state.composingRaw.isNotEmpty()) {
            val topText = state.suggestions.firstOrNull()
                ?: AvroPhoneticEngine.transliterate(state.composingRaw)
            ic.commitText(topText, 1)
            _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
        }
    }

    private fun commitSuggestion(text: String) {
        performFeedback()
        val ic = currentInputConnection ?: return
        ic.commitText("$text ", 1)
        _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
    }

    private fun handleEmojiSelected(emoji: String) {
        performFeedback()
        currentInputConnection?.commitText(emoji, 1)
        serviceScope.launch {
            preferences.recordRecentEmoji(emoji)
        }
    }

    private fun performFeedback() {
        val cfg = _settings.value
        if (cfg.hapticEnabled) {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                window?.window?.decorView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
        if (cfg.soundEnabled) {
            val audio = getSystemService(AUDIO_SERVICE) as? AudioManager
            audio?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }
}
