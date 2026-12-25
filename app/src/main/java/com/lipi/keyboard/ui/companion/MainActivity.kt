package com.lipi.keyboard.ui.companion

import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.lifecycleScope
import com.lipi.keyboard.audio.TypewriterSoundEngine
import com.lipi.keyboard.audio.TypewriterSoundKind
import com.lipi.keyboard.settings.KeyboardPreferences
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.ui.theme.DesignStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: KeyboardPreferences
    private lateinit var typewriterSound: TypewriterSoundEngine
    private val isImeEnabled = mutableStateOf(false)
    private val isImeSelected = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = KeyboardPreferences(applicationContext)
        typewriterSound = TypewriterSoundEngine(applicationContext)
        refreshImeStatus()

        lifecycleScope.launch(Dispatchers.IO) {
            typewriterSound.prepare()
        }

        setContent {
            val settings by preferences.settings.collectAsState(initial = KeyboardSettings())
            val enabled by isImeEnabled
            val selected by isImeSelected
            val scope = rememberCoroutineScope()

            LipiCompanionApp(
                settings = settings,
                isImeEnabled = enabled,
                isImeSelected = selected,
                onOpenImeSettings = {
                    runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                },
                onOpenInputPicker = {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                    window?.decorView?.postDelayed({ refreshImeStatus() }, 450L)
                },
                onSelectDesignStyle = { style ->
                    scope.launch { preferences.setDesignStyle(style) }
                },
                onSelectPalette = { palette ->
                    scope.launch { preferences.setPalette(palette) }
                },
                onSelectBanglaLayout = { layout ->
                    scope.launch { preferences.setBanglaLayout(layout) }
                },
                onToggleHaptic = { value ->
                    scope.launch { preferences.setHapticEnabled(value) }
                },
                onToggleSound = { value ->
                    scope.launch { preferences.setSoundEnabled(value) }
                },
                onSoundVolumeChange = { vol ->
                    scope.launch { preferences.setSoundVolume(vol) }
                },
                onToggleNumberRow = { value ->
                    scope.launch { preferences.setShowNumberRow(value) }
                },
                onToggleEnglishSuggestions = { value ->
                    scope.launch { preferences.setEnglishSuggestionsEnabled(value) }
                },
                onToggleEnglishAutoCorrect = { value ->
                    scope.launch { preferences.setEnglishAutoCorrectEnabled(value) }
                },
                onToggleBanglaSuggestions = { value ->
                    scope.launch { preferences.setBanglaSuggestionsEnabled(value) }
                },
                onToggleAutoCapitalize = { value ->
                    scope.launch { preferences.setAutoCapitalizeEnabled(value) }
                },
                onToggleDoubleSpacePeriod = { value ->
                    scope.launch { preferences.setDoubleSpacePeriodEnabled(value) }
                },
                onToggleLearnWords = { value ->
                    scope.launch { preferences.setLearnWordsEnabled(value) }
                },
                onClearLearnedWords = {
                    scope.launch { preferences.clearLearnedWords() }
                },
                onHeightChange = { scale ->
                    scope.launch { preferences.setHeightScale(scale) }
                },
                onPreviewKeySound = { kind ->
                    playPreviewFeedback(settings, kind)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshImeStatus()
        }
    }

    private fun refreshImeStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        val pkg = packageName
        val enabledList = runCatching { imm?.enabledInputMethodList.orEmpty() }.getOrDefault(emptyList())
        isImeEnabled.value = enabledList.any { it.packageName == pkg }

        val defaultIme = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        isImeSelected.value = defaultIme.startsWith("$pkg/")
    }

    private fun playPreviewFeedback(settings: KeyboardSettings, kind: TypewriterSoundKind) {
        if (settings.hapticEnabled) {
            val isStrong = kind == TypewriterSoundKind.SPACE || kind == TypewriterSoundKind.ENTER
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
                    vibrator?.vibrate(VibrationEffect.createOneShot(if (isStrong) 20L else 11L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
        }
        if (settings.soundEnabled && settings.soundVolume > 0.01f) {
            if (settings.designStyle == DesignStyle.TYPEWRITER) {
                typewriterSound.play(kind, settings.soundVolume)
            } else {
                val audio = getSystemService(AUDIO_SERVICE) as? AudioManager
                if (audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    val fx = when (kind) {
                        TypewriterSoundKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                        TypewriterSoundKind.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                        TypewriterSoundKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                        else -> AudioManager.FX_KEYPRESS_STANDARD
                    }
                    audio.playSoundEffect(fx, settings.soundVolume)
                }
            }
        }
    }

    override fun onDestroy() {
        typewriterSound.release()
        super.onDestroy()
    }
}
