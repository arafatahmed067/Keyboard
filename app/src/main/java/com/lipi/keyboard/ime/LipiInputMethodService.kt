package com.lipi.keyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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
import com.lipi.keyboard.audio.TypewriterSoundEngine
import com.lipi.keyboard.audio.TypewriterSoundKind
import com.lipi.keyboard.clipboard.ClipboardDatabaseHelper
import com.lipi.keyboard.clipboard.ClipboardEntry
import com.lipi.keyboard.clipboard.ClipboardLogic
import com.lipi.keyboard.engine.AvroPhoneticEngine
import com.lipi.keyboard.engine.EnterActionKind
import com.lipi.keyboard.engine.EnterBehavior
import com.lipi.keyboard.engine.GraphemeUtils
import com.lipi.keyboard.engine.KeyAction
import com.lipi.keyboard.engine.KeySpec
import com.lipi.keyboard.engine.PendingAutoCorrect
import com.lipi.keyboard.engine.TypingHelpers
import com.lipi.keyboard.engine.WordSuggestionEngine
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardPreferences
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.settings.PreferredInputLanguage
import com.lipi.keyboard.ui.companion.MainActivity
import com.lipi.keyboard.ui.keyboard.LipiKeyboardView
import com.lipi.keyboard.ui.theme.DesignStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native Android InputMethodService powering Lipi Keyboard.
 *
 * Includes:
 * - Accurate IME window bottom-inset tracking (with OEM fallback) so the keyboard
 *   always sits fully ABOVE Android's system navigation bar & IME hint buttons.
 * - Multiline-aware Enter handling (never dismisses keyboard on its own).
 * - Grapheme-safe Backspace swipe-left-to-select-and-delete with drag-up Save to clipboard.
 * - Unlimited offline SQLite Clipboard Manager with 24h expiry, pinning, dedup & chunked reads.
 * - Single organized top-bar Mode button + Space bar long-press cycle.
 * - Existing features preserved: Avro, Probhat, English, suggestions, SymSpell auto-correct
 *   with single-Backspace undo, learned words, auto-cap, double-space period, themes, Typewriter audio.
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
    private var suggestionJob: Job? = null
    private var clipboardNoticeJob: Job? = null

    private lateinit var preferences: KeyboardPreferences
    private lateinit var typewriterSound: TypewriterSoundEngine
    private lateinit var clipboardDb: ClipboardDatabaseHelper
    private var clipboardManager: ClipboardManager? = null

    @Volatile
    private var wordEngine: WordSuggestionEngine = WordSuggestionEngine()

    private val _settings = MutableStateFlow(KeyboardSettings())
    private val _uiState = MutableStateFlow(KeyboardUiState())
    val uiState: StateFlow<KeyboardUiState> = _uiState.asStateFlow()

    private val _bottomInsetPx = MutableStateFlow(0)
    private var currentInputView: View? = null

    private var currentEnterBehavior = EnterBehavior(
        kind = EnterActionKind.INSERT_NEWLINE,
        actionId = EditorInfo.IME_ACTION_NONE,
        label = "↵"
    )
    private var currentIsMultiLine = false
    private var lastShiftTapTimeMs = 0L
    private var pendingAutoCorrect: PendingAutoCorrect? = null
    private val restoredIgnoredWords = HashSet<String>()
    private var lastRepeatSoundMs = 0L
    private var lastRepeatHapticMs = 0L
    private var hasSyncedLearnedWords = false

    // Backspace swipe-left-to-select state
    private var swipeActive = false
    private var swipeFullTextBeforeCursor = ""
    private var swipeBoundaries = IntArray(1) { 0 }
    private var swipeAnchorDocPos = 0
    private var swipeSupportsSelection = false
    private var swipeLastGraphemeCount = 0
    private var swipeSelectedUtf16Len = 0
    private var lastSwipeTickMs = 0L

    // Suppress self-triggered clipboard listener callback during Save-to-clipboard
    @Volatile
    private var ignoreNextPrimaryClipChange = false

    private val primaryClipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (ignoreNextPrimaryClipChange) {
            ignoreNextPrimaryClipChange = false
            return@OnPrimaryClipChangedListener
        }
        captureCurrentPrimaryClip()
    }

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        preferences = KeyboardPreferences(applicationContext)
        typewriterSound = TypewriterSoundEngine(applicationContext)
        clipboardDb = ClipboardDatabaseHelper(applicationContext)
        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching {
            clipboardManager?.addPrimaryClipChangedListener(primaryClipListener)
        }

        serviceScope.launch(Dispatchers.IO) {
            typewriterSound.prepare()
            val loadedEngine = WordSuggestionEngine.loadFromAssets(applicationContext)
            val cfg = _settings.value
            loadedEngine.importLearnedWords(cfg.learnedEnWords, cfg.learnedBnWords)
            wordEngine = loadedEngine
            hasSyncedLearnedWords = true
        }

        // Clean expired clips immediately on service start
        refreshClipboardAsync(cleanExpired = true)

        serviceScope.launch {
            preferences.settings.collect { loaded ->
                _settings.value = loaded
                if (hasSyncedLearnedWords) {
                    wordEngine.importLearnedWords(loaded.learnedEnWords, loaded.learnedBnWords)
                }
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
        // Allow keyboard background to extend edge-to-edge behind system nav buttons
        // while we apply exact bottom inset padding ONCE to the interactive content column.
        window?.window?.let { imeWindow ->
            WindowCompat.setDecorFitsSystemWindows(imeWindow, false)
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(lifecycle))
            setContent {
                val settings by _settings.collectAsState()
                val state by uiState.collectAsState()
                val bottomInsetPx by _bottomInsetPx.collectAsState()
                LipiKeyboardView(
                    state = state,
                    settings = settings,
                    bottomInsetPx = bottomInsetPx,
                    onKeyPressDown = ::handleKeyPressDown,
                    onKeyPress = ::handleKeyPress,
                    onDeleteWordRepeat = {
                        currentInputConnection?.let { handleDeleteWord(it, _uiState.value) }
                    },
                    onBackspaceRepeatTick = ::performThrottledBackspaceFeedback,
                    onSwipeSelectStart = ::handleSwipeSelectStart,
                    onSwipeSelectDelta = ::handleSwipeSelectDelta,
                    onSwipeSelectHoverSaveChanged = { hovering ->
                        _uiState.update { it.copy(isHoveringSaveToClipboard = hovering) }
                    },
                    onSwipeSelectEnd = ::handleSwipeSelectEnd,
                    onLongPressHint = ::handleLongPressHint,
                    onSuggestionPick = ::commitSuggestion,
                    onSelectBanglaLayout = ::switchBanglaLayout,
                    onSelectMode = ::switchMode,
                    onCycleLanguage = ::cycleInputMode,
                    onToggleModeChooser = { show ->
                        if (!_uiState.value.isPasswordField) {
                            _uiState.update { it.copy(showModeChooser = show) }
                        }
                    },
                    onToggleClipboard = ::toggleClipboardPanel,
                    onClipboardPaste = ::handleClipboardPaste,
                    onClipboardTogglePin = ::handleClipboardTogglePin,
                    onClipboardDelete = ::handleClipboardDelete,
                    onClipboardClearRecent = ::handleClipboardClearRecent,
                    onClipboardRefreshExpired = { refreshClipboardAsync(cleanExpired = true) },
                    onCloseClipboard = ::closePanelToTypingMode,
                    onOpenSettings = ::openSettingsActivity,
                    onEmojiSelected = ::handleEmojiSelected,
                    onEmojiCategorySelected = { category ->
                        _uiState.update { it.copy(emojiCategory = category, emojiSearchQuery = "") }
                    },
                    onEmojiSearchToggle = { focused ->
                        _uiState.update { it.copy(isEmojiSearchFocused = focused) }
                    },
                    onEmojiBackspace = {
                        currentInputConnection?.let { handleBackspace(it, _uiState.value) }
                    },
                    onEmojiDeleteWord = {
                        currentInputConnection?.let { handleDeleteWord(it, _uiState.value) }
                    },
                    onCloseEmoji = ::closePanelToTypingMode
                )
            }
        }

        currentInputView = composeView

        // Measure the real bottom inset inside the IME window (navigationBars + tappableElement),
        // with OEM fallback when the IME window reports 0 although system buttons overlap.
        ViewCompat.setOnApplyWindowInsetsListener(composeView) { view, insets ->
            _bottomInsetPx.value = computeBottomInsetPx(view, insets)
            insets
        }
        composeView.post {
            _bottomInsetPx.value = computeBottomInsetPx(composeView, ViewCompat.getRootWindowInsets(composeView))
            ViewCompat.requestApplyInsets(composeView)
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
        currentInputView?.let { view ->
            _bottomInsetPx.value = computeBottomInsetPx(view, ViewCompat.getRootWindowInsets(view))
            ViewCompat.requestApplyInsets(view)
        }
        // Clean expired clips and capture anything copied while the keyboard was hidden
        refreshClipboardAsync(cleanExpired = true)
        captureCurrentPrimaryClip()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        currentInputView?.let { view ->
            view.post {
                _bottomInsetPx.value = computeBottomInsetPx(view, ViewCompat.getRootWindowInsets(view))
                ViewCompat.requestApplyInsets(view)
            }
        }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        suggestionJob?.cancel()
        cancelSwipeSelectionState()
        currentInputConnection?.finishComposingText()
        pendingAutoCorrect = null
        _uiState.update {
            it.copy(
                composingRaw = "",
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                showModeChooser = false
            )
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        suggestionJob?.cancel()
        cancelSwipeSelectionState()
        val inputType = attribute?.inputType ?: InputType.TYPE_NULL
        val imeOptions = attribute?.imeOptions ?: 0
        val isPassword = TypingHelpers.isPasswordField(inputType)
        val isNoSuggestion = TypingHelpers.isNoSuggestionField(inputType)
        currentIsMultiLine = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        currentEnterBehavior = TypingHelpers.resolveEnterBehavior(inputType, imeOptions)
        pendingAutoCorrect = null
        restoredIgnoredWords.clear()

        val restoredMode = if (isPassword) {
            KeyboardMode.ENGLISH
        } else if (_settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
            KeyboardMode.ENGLISH
        } else {
            KeyboardMode.BANGLA
        }

        val shouldCap = !isNoSuggestion &&
            restoredMode == KeyboardMode.ENGLISH &&
            _settings.value.autoCapitalizeEnabled &&
            TypingHelpers.shouldAutoCapitalize(readTextBeforeCursor(currentInputConnection, 32))

        _uiState.update { current ->
            current.copy(
                isPasswordField = isPassword,
                isNoSuggestionField = isNoSuggestion,
                mode = restoredMode,
                isShifted = shouldCap,
                isCapsLocked = false,
                composingRaw = "",
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                emojiSearchQuery = "",
                showModeChooser = false,
                enterLabel = currentEnterBehavior.label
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

        // Ignore our own setSelection updates during Backspace swipe-to-select
        if (swipeActive) return

        if (newSelStart != oldSelStart || newSelEnd != oldSelEnd) {
            if (pendingAutoCorrect != null &&
                !TypingHelpers.canRestoreAutoCorrect(readTextBeforeCursor(currentInputConnection, 64), pendingAutoCorrect)
            ) {
                pendingAutoCorrect = null
            }
        }

        if (_uiState.value.composingRaw.isEmpty()) return

        val leftCandidatesSpan = candidatesStart >= 0 && candidatesEnd >= 0 &&
            (newSelStart < candidatesStart || newSelEnd > candidatesEnd)
        val lostCandidates = candidatesStart == -1 && candidatesEnd == -1 &&
            (newSelStart != oldSelStart || newSelEnd != oldSelEnd)

        if (leftCandidatesSpan || lostCandidates) {
            suggestionJob?.cancel()
            currentInputConnection?.finishComposingText()
            _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        suggestionJob?.cancel()
        cancelSwipeSelectionState()
        currentInputConnection?.finishComposingText()
        pendingAutoCorrect = null
        _uiState.update {
            it.copy(
                composingRaw = "",
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                showModeChooser = false
            )
        }
    }

    override fun onDestroy() {
        suggestionJob?.cancel()
        clipboardNoticeJob?.cancel()
        runCatching {
            clipboardManager?.removePrimaryClipChangedListener(primaryClipListener)
        }
        runCatching {
            clipboardDb.close()
        }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        typewriterSound.release()
        serviceScope.cancel()
        store.clear()
        super.onDestroy()
    }

    /**
     * Computes the real bottom inset height in pixels for the IME window so the keyboard
     * never overlaps Android's navigation bar or hide/switch-keyboard buttons.
     */
    private fun computeBottomInsetPx(view: View, insets: WindowInsetsCompat?): Int {
        if (insets != null) {
            val navBottom = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()).bottom
            val tappableBottom = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.tappableElement()).bottom
            val combined = maxOf(navBottom, tappableBottom)
            if (combined > 0) return combined
        }

        // Fallback 1 (API 30+): query WindowManager's currentWindowMetrics insets
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wmInsets = runCatching {
                getSystemService(WindowManager::class.java)?.currentWindowMetrics?.windowInsets
            }.getOrNull()
            if (wmInsets != null) {
                val navBottom = wmInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
                val tappableBottom = wmInsets.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()).bottom
                val combined = maxOf(navBottom, tappableBottom)
                if (combined > 0) return combined
            }
        }

        // Fallback 2 (OEM ROMs reporting 0 inside IME window despite overlapping bar):
        // use Android's system navigation bar height dimension if the device uses a software nav bar.
        if (hasLikelySoftwareNavigationBar()) {
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val resName = if (isLandscape) "navigation_bar_height_landscape" else "navigation_bar_height"
            val resId = resources.getIdentifier(resName, "dimen", "android")
                .takeIf { it > 0 }
                ?: resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (resId > 0) {
                val dimenPx = runCatching { resources.getDimensionPixelSize(resId) }.getOrDefault(0)
                if (dimenPx > 0) return dimenPx
            }
        }
        return 0
    }

    private fun hasLikelySoftwareNavigationBar(): Boolean {
        val showNavResId = resources.getIdentifier("config_showNavigationBar", "bool", "android")
        if (showNavResId > 0) {
            val configured = runCatching { resources.getBoolean(showNavResId) }.getOrDefault(false)
            if (configured) return true
        }
        return !ViewConfiguration.get(this).hasPermanentMenuKey()
    }

    private fun openSettingsActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { startActivity(intent) }
    }

    // --- Clipboard Manager ---

    private fun captureCurrentPrimaryClip() {
        if (_uiState.value.isPasswordField) return
        val clip = runCatching { clipboardManager?.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return
        val isSensitive = ClipboardDatabaseHelper.isClipSensitive(clip.description)
        val text = runCatching {
            clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        }.getOrDefault("")

        if (ClipboardLogic.shouldSkipCapture(_uiState.value.isPasswordField, isSensitive, text)) {
            return
        }

        val now = System.currentTimeMillis()
        serviceScope.launch(Dispatchers.IO) {
            clipboardDb.saveText(text, now)
            val entries = clipboardDb.getActiveEntries(System.currentTimeMillis())
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(clipboardEntries = entries) }
            }
        }
    }

    private fun refreshClipboardAsync(cleanExpired: Boolean) {
        serviceScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (cleanExpired) {
                clipboardDb.deleteExpired(now)
            }
            val entries = clipboardDb.getActiveEntries(now)
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(clipboardEntries = entries) }
            }
        }
    }

    private fun toggleClipboardPanel() {
        performFeedback(TypewriterSoundKind.SHIFT)
        val current = _uiState.value
        if (current.mode == KeyboardMode.CLIPBOARD) {
            closePanelToTypingMode()
        } else {
            suggestionJob?.cancel()
            pendingAutoCorrect = null
            currentInputConnection?.let(::commitActiveComposing)
            _uiState.update {
                it.copy(
                    mode = KeyboardMode.CLIPBOARD,
                    suggestions = emptyList(),
                    isEmojiSearchFocused = false,
                    showModeChooser = false
                )
            }
            refreshClipboardAsync(cleanExpired = true)
        }
    }

    private fun handleClipboardPaste(entry: ClipboardEntry) {
        performFeedback(TypewriterSoundKind.SPACE)
        val ic = currentInputConnection ?: return
        serviceScope.launch(Dispatchers.IO) {
            val fullText = clipboardDb.getFullTextById(entry.id) ?: return@launch
            withContext(Dispatchers.Main.immediate) {
                pendingAutoCorrect = null
                ic.commitText(fullText, 1)
                showClipboardNotice("Pasted")
                closePanelToTypingMode()
            }
        }
    }

    private fun handleClipboardTogglePin(id: Long) {
        performFeedback(TypewriterSoundKind.SHIFT)
        serviceScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            clipboardDb.togglePin(id, now)
            val entries = clipboardDb.getActiveEntries(now)
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(clipboardEntries = entries) }
            }
        }
    }

    private fun handleClipboardDelete(id: Long) {
        performFeedback(TypewriterSoundKind.BACKSPACE)
        serviceScope.launch(Dispatchers.IO) {
            clipboardDb.deleteById(id)
            val entries = clipboardDb.getActiveEntries(System.currentTimeMillis())
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(clipboardEntries = entries) }
            }
        }
    }

    private fun handleClipboardClearRecent() {
        performFeedback(TypewriterSoundKind.BACKSPACE)
        serviceScope.launch(Dispatchers.IO) {
            clipboardDb.clearRecent()
            val entries = clipboardDb.getActiveEntries(System.currentTimeMillis())
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(clipboardEntries = entries) }
            }
        }
    }

    private fun showClipboardNotice(message: String) {
        clipboardNoticeJob?.cancel()
        _uiState.update { it.copy(clipboardNotice = message) }
        clipboardNoticeJob = serviceScope.launch {
            delay(1600L)
            _uiState.update { state ->
                if (state.clipboardNotice == message) state.copy(clipboardNotice = null) else state
            }
        }
    }

    private fun closePanelToTypingMode() {
        switchMode(
            if (_uiState.value.isPasswordField || _settings.value.lastLanguage == PreferredInputLanguage.ENGLISH) {
                KeyboardMode.ENGLISH
            } else {
                KeyboardMode.BANGLA
            }
        )
    }

    // --- Backspace swipe-left to select & delete (grapheme-safe) ---

    private fun handleSwipeSelectStart() {
        val ic = currentInputConnection ?: return
        suggestionJob?.cancel()
        pendingAutoCorrect = null
        // Commit any active Avro composing text before starting selection
        commitActiveComposing(ic)

        val extracted = runCatching {
            ic.getExtractedText(ExtractedTextRequest().apply { flags = 0 }, 0)
        }.getOrNull()

        if (extracted != null && extracted.text != null && extracted.selectionEnd >= 0) {
            val fullText = extracted.text
            val safeSelEnd = extracted.selectionEnd.coerceIn(0, fullText.length)
            swipeFullTextBeforeCursor = fullText.subSequence(0, safeSelEnd).toString()
            swipeAnchorDocPos = extracted.startOffset.coerceAtLeast(0) + safeSelEnd
            swipeSupportsSelection = true
        } else {
            swipeFullTextBeforeCursor = readTextBeforeCursor(ic, 10_000)
            swipeAnchorDocPos = swipeFullTextBeforeCursor.length
            swipeSupportsSelection = false
        }

        swipeBoundaries = GraphemeUtils.graphemeBoundaries(swipeFullTextBeforeCursor)
        swipeActive = true
        swipeLastGraphemeCount = 0
        swipeSelectedUtf16Len = 0

        _uiState.update {
            it.copy(
                swipeSelectActive = true,
                swipeSelectedCount = 0,
                swipeSelectedPreview = "",
                swipeSelectionUnsupportedFallback = !swipeSupportsSelection,
                isHoveringSaveToClipboard = false,
                showModeChooser = false
            )
        }
    }

    private fun handleSwipeSelectDelta(dragLeftDp: Float) {
        if (!swipeActive) return
        val ic = currentInputConnection ?: return
        val totalGraphemes = (swipeBoundaries.size - 1).coerceAtLeast(0)
        val targetGraphemes = GraphemeUtils.computeSwipeGraphemeCount(dragLeftDp, totalGraphemes)

        if (targetGraphemes == swipeLastGraphemeCount) return

        // Light haptic tick as selection grows
        if (targetGraphemes > swipeLastGraphemeCount && _settings.value.hapticEnabled) {
            val now = SystemClock.uptimeMillis()
            if (now - lastSwipeTickMs >= 32L) {
                lastSwipeTickMs = now
                triggerHaptic(isStrong = false)
            }
        }

        swipeLastGraphemeCount = targetGraphemes
        val boundaryIndex = (totalGraphemes - targetGraphemes).coerceIn(0, swipeBoundaries.size - 1)
        val startInBefore = swipeBoundaries[boundaryIndex]
        swipeSelectedUtf16Len = (swipeFullTextBeforeCursor.length - startInBefore).coerceAtLeast(0)
        val previewText = if (swipeSelectedUtf16Len > 0) {
            swipeFullTextBeforeCursor.substring(startInBefore)
        } else {
            ""
        }

        if (swipeSupportsSelection) {
            val selStart = (swipeAnchorDocPos - swipeSelectedUtf16Len).coerceAtLeast(0)
            val ok = runCatching { ic.setSelection(selStart, swipeAnchorDocPos) }.getOrDefault(false)
            if (!ok) {
                swipeSupportsSelection = false
            }
        }

        _uiState.update {
            it.copy(
                swipeSelectActive = true,
                swipeSelectedCount = targetGraphemes,
                swipeSelectedPreview = previewText,
                swipeSelectionUnsupportedFallback = !swipeSupportsSelection
            )
        }
    }

    private fun handleSwipeSelectEnd(saveToClipboard: Boolean) {
        if (!swipeActive) return
        val ic = currentInputConnection
        val selectedUtf16 = swipeSelectedUtf16Len
        val selectedText = if (selectedUtf16 > 0 && selectedUtf16 <= swipeFullTextBeforeCursor.length) {
            swipeFullTextBeforeCursor.substring(swipeFullTextBeforeCursor.length - selectedUtf16)
        } else {
            ""
        }
        val usedSelection = swipeSupportsSelection
        val anchor = swipeAnchorDocPos
        val isPassword = _uiState.value.isPasswordField

        cancelSwipeSelectionState()

        if (ic == null || selectedUtf16 <= 0) return

        if (saveToClipboard && !isPassword) {
            // Save selected text to clipboard history and DO NOT delete it
            if (selectedText.isNotEmpty()) {
                val now = System.currentTimeMillis()
                serviceScope.launch(Dispatchers.IO) {
                    clipboardDb.saveText(selectedText, now)
                    val entries = clipboardDb.getActiveEntries(now)
                    withContext(Dispatchers.Main.immediate) {
                        _uiState.update { it.copy(clipboardEntries = entries) }
                    }
                }
                runCatching {
                    ignoreNextPrimaryClipChange = true
                    clipboardManager?.setPrimaryClip(ClipData.newPlainText("Lipi", selectedText))
                }
                if (_settings.value.hapticEnabled) {
                    triggerHaptic(isStrong = true)
                }
                showClipboardNotice("Saved to clipboard")
            }
            if (usedSelection) {
                runCatching { ic.setSelection(anchor, anchor) }
            }
            return
        }

        // Delete exactly the selected text
        if (usedSelection) {
            val selectedNow = runCatching { ic.getSelectedText(0) }.getOrNull()
            if (!selectedNow.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(selectedUtf16, 0)
            }
        } else {
            ic.deleteSurroundingText(selectedUtf16, 0)
        }

        val state = _uiState.value
        if (!state.isNoSuggestionField) {
            val before = readTextBeforeCursor(ic, 48)
            val shouldCap = state.mode == KeyboardMode.ENGLISH &&
                _settings.value.autoCapitalizeEnabled &&
                !state.isCapsLocked &&
                TypingHelpers.shouldAutoCapitalize(before)
            _uiState.update { it.copy(isShifted = state.isCapsLocked || shouldCap) }
            refreshSuggestionsAsync(before, state, _settings.value)
        }
    }

    private fun cancelSwipeSelectionState() {
        swipeActive = false
        swipeFullTextBeforeCursor = ""
        swipeBoundaries = IntArray(1) { 0 }
        swipeAnchorDocPos = 0
        swipeSupportsSelection = false
        swipeLastGraphemeCount = 0
        swipeSelectedUtf16Len = 0
        _uiState.update {
            if (it.swipeSelectActive || it.isHoveringSaveToClipboard) {
                it.copy(
                    swipeSelectActive = false,
                    swipeSelectedCount = 0,
                    swipeSelectedPreview = "",
                    swipeSelectionUnsupportedFallback = false,
                    isHoveringSaveToClipboard = false
                )
            } else {
                it
            }
        }
    }

    // --- Language / mode switching ---

    /**
     * Long-press on Space bar cycles: Avro -> Probhat -> English -> Avro.
     */
    private fun cycleInputMode() {
        val state = _uiState.value
        if (state.isPasswordField) return
        when {
            state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.AVRO -> {
                switchBanglaLayout(BanglaLayoutMode.PROBHAT)
            }
            state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT -> {
                switchMode(KeyboardMode.ENGLISH)
            }
            else -> {
                switchBanglaLayout(BanglaLayoutMode.AVRO)
            }
        }
    }

    private fun switchBanglaLayout(layout: BanglaLayoutMode) {
        if (_uiState.value.isPasswordField) return
        performFeedback(TypewriterSoundKind.SHIFT)
        suggestionJob?.cancel()
        pendingAutoCorrect = null
        currentInputConnection?.let(::commitActiveComposing)
        _uiState.update {
            it.copy(
                mode = KeyboardMode.BANGLA,
                banglaLayout = layout,
                isShifted = false,
                isCapsLocked = false,
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                showModeChooser = false
            )
        }
        serviceScope.launch {
            preferences.setBanglaLayout(layout)
        }
    }

    private fun switchMode(nextMode: KeyboardMode) {
        if (_uiState.value.isPasswordField && nextMode == KeyboardMode.BANGLA) return
        performFeedback(TypewriterSoundKind.SHIFT)
        suggestionJob?.cancel()
        pendingAutoCorrect = null
        currentInputConnection?.let(::commitActiveComposing)
        val ic = currentInputConnection
        val autoCap = nextMode == KeyboardMode.ENGLISH &&
            !_uiState.value.isNoSuggestionField &&
            _settings.value.autoCapitalizeEnabled &&
            TypingHelpers.shouldAutoCapitalize(readTextBeforeCursor(ic, 32))
        _uiState.update {
            it.copy(
                mode = nextMode,
                isShifted = autoCap,
                isCapsLocked = false,
                suggestions = emptyList(),
                isEmojiSearchFocused = false,
                showModeChooser = false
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

    private fun handleKeyPressDown(spec: KeySpec) {
        val kind = when (spec.action) {
            KeyAction.SPACE -> TypewriterSoundKind.SPACE
            KeyAction.BACKSPACE -> TypewriterSoundKind.BACKSPACE
            KeyAction.SHIFT, KeyAction.LANGUAGE_SWITCH, KeyAction.MODE_SYMBOLS, KeyAction.MODE_ALPHA -> TypewriterSoundKind.SHIFT
            KeyAction.ENTER -> TypewriterSoundKind.ENTER
            else -> TypewriterSoundKind.LETTER
        }
        performFeedback(kind)
    }

    private fun performThrottledBackspaceFeedback() {
        val now = SystemClock.uptimeMillis()
        val cfg = _settings.value
        if (cfg.hapticEnabled && TypingHelpers.shouldEmitRepeatFeedback(now, lastRepeatHapticMs, TypingHelpers.BACKSPACE_HAPTIC_MIN_GAP_MS)) {
            lastRepeatHapticMs = now
            triggerHaptic(isStrong = false)
        }
        if (cfg.soundEnabled && cfg.soundVolume > 0.01f &&
            TypingHelpers.shouldEmitRepeatFeedback(now, lastRepeatSoundMs, TypingHelpers.BACKSPACE_SOUND_MIN_GAP_MS)
        ) {
            lastRepeatSoundMs = now
            triggerSound(TypewriterSoundKind.BACKSPACE, cfg)
        }
    }

    private fun handleLongPressHint(hint: String) {
        performFeedback(TypewriterSoundKind.SHIFT)
        val ic = currentInputConnection ?: return
        val state = _uiState.value
        if (state.isEmojiSearchFocused) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery + hint) }
            return
        }
        pendingAutoCorrect = null
        handleCharacterKey(ic, state, hint, bypassAvro = state.banglaLayout == BanglaLayoutMode.PROBHAT)
    }

    private fun handleKeyPress(spec: KeySpec) {
        val ic = currentInputConnection ?: return
        val state = _uiState.value

        if (state.isEmojiSearchFocused && spec.action == KeyAction.CHARACTER) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery + spec.output) }
            return
        }

        when (spec.action) {
            KeyAction.CHARACTER, KeyAction.HASANTA -> {
                pendingAutoCorrect = null
                handleCharacterKey(ic, state, spec.output)
            }
            KeyAction.SHIFT -> handleShift()
            KeyAction.BACKSPACE -> handleBackspace(ic, state)
            KeyAction.SPACE -> handleSpace(ic, state)
            KeyAction.ENTER -> handleEnter(ic, state)
            KeyAction.LANGUAGE_SWITCH -> cycleInputMode()
            KeyAction.MODE_SYMBOLS -> {
                suggestionJob?.cancel()
                pendingAutoCorrect = null
                commitActiveComposing(ic)
                _uiState.update { current ->
                    val next = if (current.mode == KeyboardMode.SYMBOLS_1) KeyboardMode.SYMBOLS_2 else KeyboardMode.SYMBOLS_1
                    current.copy(mode = next, suggestions = emptyList(), isEmojiSearchFocused = false)
                }
            }
            KeyAction.MODE_ALPHA -> closePanelToTypingMode()
            KeyAction.EMOJI_PANEL -> {
                if (state.mode == KeyboardMode.EMOJI) {
                    closePanelToTypingMode()
                } else {
                    switchMode(KeyboardMode.EMOJI)
                }
            }
        }
    }

    private fun handleCharacterKey(
        ic: InputConnection,
        state: KeyboardUiState,
        output: String,
        bypassAvro: Boolean = false
    ) {
        val cfg = _settings.value
        val useAvro = !bypassAvro &&
            !state.isPasswordField &&
            state.mode == KeyboardMode.BANGLA &&
            state.banglaLayout == BanglaLayoutMode.AVRO

        if (useAvro && output.length == 1 && (output[0].isLetterOrDigit() || "^:.`_$,".contains(output[0]))) {
            val nextRaw = state.composingRaw + output
            val result = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
            val preview = result.suggestions.firstOrNull() ?: result.primary
            ic.setComposingText(preview, 1)
            _uiState.update {
                it.copy(
                    composingRaw = nextRaw,
                    suggestions = result.suggestions,
                    isShifted = if (state.isShifted && !state.isCapsLocked) false else state.isShifted
                )
            }
            if (!state.isNoSuggestionField && cfg.banglaSuggestionsEnabled) {
                suggestionJob?.cancel()
                val engine = wordEngine
                suggestionJob = serviceScope.launch(Dispatchers.Default) {
                    val enriched = engine.enrichAvroSuggestions(result.suggestions)
                    withContext(Dispatchers.Main.immediate) {
                        if (_uiState.value.composingRaw == nextRaw) {
                            _uiState.update { it.copy(suggestions = enriched) }
                        }
                    }
                }
            }
            return
        }

        // High-confidence English auto-correct on punctuation (.,!?;:)] )
        if (state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            cfg.englishAutoCorrectEnabled &&
            TypingHelpers.isPunctuationCommitTrigger(output)
        ) {
            val before = readTextBeforeCursor(ic, 48)
            val typed = TypingHelpers.trailingEnglishWord(before)
            if (typed.isNotEmpty()) {
                val corrected = wordEngine.autoCorrectEnglish(typed, restoredIgnoredWords)
                if (corrected != null) {
                    ic.deleteSurroundingTextInCodePoints(typed.length, 0)
                    ic.commitText("$corrected$output", 1)
                    pendingAutoCorrect = PendingAutoCorrect(original = typed, corrected = corrected, trailingTrigger = output)
                    learnWordIfAllowed(corrected, isBangla = false, state = state, cfg = cfg)
                    _uiState.update { it.copy(suggestions = emptyList(), isShifted = state.isCapsLocked) }
                    return
                } else {
                    learnWordIfAllowed(typed, isBangla = false, state = state, cfg = cfg)
                }
            }
        }

        commitActiveComposing(ic)
        ic.commitText(output, 1)

        val before = if (!state.isNoSuggestionField) readTextBeforeCursor(ic, 48) else ""
        val autoCapNext = state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            cfg.autoCapitalizeEnabled &&
            !state.isCapsLocked &&
            TypingHelpers.shouldAutoCapitalize(before)

        _uiState.update {
            it.copy(
                isShifted = when {
                    state.isCapsLocked -> true
                    autoCapNext -> true
                    state.isShifted -> false
                    else -> false
                }
            )
        }
        refreshSuggestionsAsync(before, state, cfg)
    }

    private fun refreshSuggestionsAsync(before: String, state: KeyboardUiState, cfg: KeyboardSettings) {
        suggestionJob?.cancel()
        if (state.isNoSuggestionField) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        val mode = state.mode
        val layout = state.banglaLayout
        val engine = wordEngine
        suggestionJob = serviceScope.launch(Dispatchers.Default) {
            val next = when {
                mode == KeyboardMode.ENGLISH && cfg.englishSuggestionsEnabled -> {
                    val word = TypingHelpers.trailingEnglishWord(before)
                    if (word.isNotEmpty()) engine.suggestEnglish(word, 3) else emptyList()
                }
                mode == KeyboardMode.BANGLA && layout == BanglaLayoutMode.PROBHAT && cfg.banglaSuggestionsEnabled -> {
                    val bnWord = TypingHelpers.trailingBanglaWord(before)
                    if (bnWord.isNotEmpty()) engine.suggestBangla(bnWord, 3) else emptyList()
                }
                else -> emptyList()
            }
            withContext(Dispatchers.Main.immediate) {
                _uiState.update { it.copy(suggestions = next) }
            }
        }
    }

    private fun handleSpace(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery + " ") }
            return
        }

        suggestionJob?.cancel()
        val cfg = _settings.value
        if (state.composingRaw.isNotEmpty()) {
            val committed = state.suggestions.firstOrNull() ?: AvroPhoneticEngine.transliterate(state.composingRaw)
            commitActiveComposing(ic)
            learnWordIfAllowed(committed, isBangla = true, state = state, cfg = cfg)
            ic.commitText(" ", 1)
            pendingAutoCorrect = null
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }

        val before = readTextBeforeCursor(ic, 64)

        // English double-space for period
        if (state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            cfg.doubleSpacePeriodEnabled &&
            TypingHelpers.isDoubleSpacePeriodTrigger(before)
        ) {
            pendingAutoCorrect = null
            ic.deleteSurroundingTextInCodePoints(1, 0)
            ic.commitText(". ", 1)
            val shouldCap = cfg.autoCapitalizeEnabled && !state.isCapsLocked
            _uiState.update { it.copy(suggestions = emptyList(), isShifted = shouldCap || state.isCapsLocked) }
            return
        }

        // English auto-correct on space
        if (state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            cfg.englishAutoCorrectEnabled
        ) {
            val typed = TypingHelpers.trailingEnglishWord(before)
            val corrected = wordEngine.autoCorrectEnglish(typed, restoredIgnoredWords)
            if (corrected != null) {
                ic.deleteSurroundingTextInCodePoints(typed.length, 0)
                ic.commitText("$corrected ", 1)
                pendingAutoCorrect = PendingAutoCorrect(original = typed, corrected = corrected, trailingTrigger = " ")
                learnWordIfAllowed(corrected, isBangla = false, state = state, cfg = cfg)
                val shouldCap = cfg.autoCapitalizeEnabled &&
                    !state.isCapsLocked &&
                    TypingHelpers.shouldAutoCapitalize(readTextBeforeCursor(ic, 24))
                _uiState.update { it.copy(suggestions = emptyList(), isShifted = shouldCap || state.isCapsLocked) }
                return
            } else if (typed.isNotEmpty()) {
                learnWordIfAllowed(typed, isBangla = false, state = state, cfg = cfg)
            }
        } else if (state.mode == KeyboardMode.BANGLA && state.banglaLayout == BanglaLayoutMode.PROBHAT) {
            val bnWord = TypingHelpers.trailingBanglaWord(before)
            if (bnWord.isNotEmpty()) {
                learnWordIfAllowed(bnWord, isBangla = true, state = state, cfg = cfg)
            }
        }

        pendingAutoCorrect = null
        ic.commitText(" ", 1)
        val shouldCap = state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            cfg.autoCapitalizeEnabled &&
            !state.isCapsLocked &&
            TypingHelpers.shouldAutoCapitalize(readTextBeforeCursor(ic, 24))
        _uiState.update { it.copy(suggestions = emptyList(), isShifted = shouldCap || state.isCapsLocked) }
    }

    private fun handleBackspace(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused && state.emojiSearchQuery.isNotEmpty()) {
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery.dropLast(1)) }
            return
        }

        if (state.composingRaw.isNotEmpty()) {
            val nextRaw = state.composingRaw.dropLast(1)
            if (nextRaw.isEmpty()) {
                suggestionJob?.cancel()
                ic.setComposingText("", 1)
                ic.finishComposingText()
                _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
            } else {
                val result = AvroPhoneticEngine.transliterateWithSuggestions(nextRaw)
                val preview = result.suggestions.firstOrNull() ?: result.primary
                ic.setComposingText(preview, 1)
                _uiState.update { it.copy(composingRaw = nextRaw, suggestions = result.suggestions) }
                if (!state.isNoSuggestionField && _settings.value.banglaSuggestionsEnabled) {
                    suggestionJob?.cancel()
                    val engine = wordEngine
                    suggestionJob = serviceScope.launch(Dispatchers.Default) {
                        val enriched = engine.enrichAvroSuggestions(result.suggestions)
                        withContext(Dispatchers.Main.immediate) {
                            if (_uiState.value.composingRaw == nextRaw) {
                                _uiState.update { it.copy(suggestions = enriched) }
                            }
                        }
                    }
                }
            }
            return
        }

        // Single Backspace right after English auto-correct restores exact original AND prevents re-correcting it
        val pending = pendingAutoCorrect
        if (pending != null) {
            val before = readTextBeforeCursor(ic, pending.corrected.length + 4)
            if (TypingHelpers.canRestoreAutoCorrect(before, pending)) {
                val deleteCount = pending.corrected.length + pending.trailingTrigger.length
                ic.deleteSurroundingTextInCodePoints(deleteCount, 0)
                ic.commitText(pending.original, 1)
                restoredIgnoredWords.add(pending.original.lowercase())
                learnWordIfAllowed(pending.original, isBangla = false, state = state, cfg = _settings.value)
                pendingAutoCorrect = null
                refreshSuggestionsAsync(pending.original, state, _settings.value)
                return
            }
            pendingAutoCorrect = null
        }

        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val before = readTextBeforeCursor(ic, 32)
            val graphemeUtf16 = GraphemeUtils.utf16LengthForLastGraphemes(before, 1)
            if (graphemeUtf16 > 0) {
                ic.deleteSurroundingText(graphemeUtf16, 0)
            } else {
                ic.deleteSurroundingTextInCodePoints(1, 0)
            }
        }

        if (!state.isNoSuggestionField) {
            val before = readTextBeforeCursor(ic, 48)
            val shouldCap = state.mode == KeyboardMode.ENGLISH &&
                _settings.value.autoCapitalizeEnabled &&
                !state.isCapsLocked &&
                TypingHelpers.shouldAutoCapitalize(before)
            _uiState.update { it.copy(isShifted = state.isCapsLocked || shouldCap) }
            refreshSuggestionsAsync(before, state, _settings.value)
        }
    }

    /**
     * Deletes a whole word at once after holding Backspace for 2000ms (2 seconds).
     */
    private fun handleDeleteWord(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused && state.emojiSearchQuery.isNotEmpty()) {
            val dropLen = TypingHelpers.deleteLastWordLength(state.emojiSearchQuery)
            _uiState.update { it.copy(emojiSearchQuery = it.emojiSearchQuery.dropLast(dropLen)) }
            return
        }
        if (state.composingRaw.isNotEmpty()) {
            suggestionJob?.cancel()
            ic.setComposingText("", 1)
            ic.finishComposingText()
            _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
            return
        }
        pendingAutoCorrect = null
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = readTextBeforeCursor(ic, 80)
        val count = TypingHelpers.deleteLastWordLength(before)
        if (count > 0) {
            ic.deleteSurroundingText(count, 0)
        }
        if (!state.isNoSuggestionField) {
            val after = readTextBeforeCursor(ic, 48)
            refreshSuggestionsAsync(after, state, _settings.value)
        }
    }

    /**
     * Runs the editor action (Send, Search, Go, Next, Done) on single-line action fields,
     * or inserts a newline on multiline / NO_ENTER_ACTION fields.
     * NEVER hides the keyboard by itself.
     */
    private fun handleEnter(ic: InputConnection, state: KeyboardUiState) {
        if (state.isEmojiSearchFocused) {
            _uiState.update { it.copy(isEmojiSearchFocused = false) }
            return
        }
        suggestionJob?.cancel()
        pendingAutoCorrect = null
        commitActiveComposing(ic)

        if (currentEnterBehavior.kind == EnterActionKind.PERFORM_ACTION) {
            ic.performEditorAction(currentEnterBehavior.actionId)
        } else if (currentIsMultiLine) {
            ic.commitText("\n", 1)
        } else {
            val committed = runCatching { ic.commitText("\n", 1) }.getOrDefault(false)
            if (!committed) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }

        val shouldCap = state.mode == KeyboardMode.ENGLISH &&
            !state.isNoSuggestionField &&
            _settings.value.autoCapitalizeEnabled &&
            !state.isCapsLocked
        _uiState.update { it.copy(suggestions = emptyList(), isShifted = state.isCapsLocked || shouldCap) }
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
        performFeedback(TypewriterSoundKind.SPACE)
        suggestionJob?.cancel()
        val ic = currentInputConnection ?: return
        val state = _uiState.value
        pendingAutoCorrect = null

        val isBangla = state.mode == KeyboardMode.BANGLA
        if (state.composingRaw.isNotEmpty()) {
            ic.commitText("$text ", 1)
            learnWordIfAllowed(text, isBangla = true, state = state, cfg = _settings.value)
            _uiState.update { it.copy(composingRaw = "", suggestions = emptyList()) }
            return
        }

        val before = readTextBeforeCursor(ic, 48)
        val activeWord = if (state.mode == KeyboardMode.ENGLISH) {
            TypingHelpers.trailingEnglishWord(before)
        } else {
            TypingHelpers.trailingBanglaWord(before)
        }
        if (activeWord.isNotEmpty()) {
            ic.deleteSurroundingTextInCodePoints(activeWord.length, 0)
        }
        ic.commitText("$text ", 1)
        learnWordIfAllowed(text, isBangla = isBangla, state = state, cfg = _settings.value)
        _uiState.update { it.copy(suggestions = emptyList()) }
    }

    private fun learnWordIfAllowed(word: String, isBangla: Boolean, state: KeyboardUiState, cfg: KeyboardSettings) {
        if (state.isNoSuggestionField || state.isPasswordField || !cfg.learnWordsEnabled) return
        if (word.length < 2) return
        wordEngine.recordWordUsage(word, isBangla)
        serviceScope.launch(Dispatchers.IO) {
            preferences.recordLearnedWord(word, isBangla)
        }
    }

    private fun handleEmojiSelected(emoji: String) {
        performFeedback(TypewriterSoundKind.LETTER)
        pendingAutoCorrect = null
        currentInputConnection?.commitText(emoji, 1)
        serviceScope.launch {
            preferences.recordRecentEmoji(emoji)
        }
    }

    private fun readTextBeforeCursor(ic: InputConnection?, maxChars: Int): String {
        return runCatching { ic?.getTextBeforeCursor(maxChars, 0)?.toString() ?: "" }.getOrDefault("")
    }

    private fun performFeedback(soundKind: TypewriterSoundKind) {
        val cfg = _settings.value
        if (cfg.hapticEnabled) {
            val isStrong = soundKind == TypewriterSoundKind.SPACE || soundKind == TypewriterSoundKind.ENTER
            triggerHaptic(isStrong)
        }
        if (cfg.soundEnabled && cfg.soundVolume > 0.01f) {
            triggerSound(soundKind, cfg)
        }
    }

    private fun triggerHaptic(isStrong: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                val effect = if (isStrong) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                vibrator?.vibrate(VibrationEffect.createPredefined(effect))
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                val duration = if (isStrong) 20L else 11L
                vibrator?.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            else -> {
                window?.window?.decorView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
    }

    private fun triggerSound(soundKind: TypewriterSoundKind, cfg: KeyboardSettings) {
        if (cfg.designStyle == DesignStyle.TYPEWRITER) {
            typewriterSound.play(soundKind, cfg.soundVolume)
        } else {
            val audio = getSystemService(AUDIO_SERVICE) as? AudioManager
            if (audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                val fx = when (soundKind) {
                    TypewriterSoundKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                    TypewriterSoundKind.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                    TypewriterSoundKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                    else -> AudioManager.FX_KEYPRESS_STANDARD
                }
                audio.playSoundEffect(fx, cfg.soundVolume)
            }
        }
    }
}
