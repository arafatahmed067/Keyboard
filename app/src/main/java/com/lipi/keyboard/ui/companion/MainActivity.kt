package com.lipi.keyboard.ui.companion

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.lipi.keyboard.settings.KeyboardPreferences
import com.lipi.keyboard.settings.KeyboardSettings
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var preferences: KeyboardPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = KeyboardPreferences(applicationContext)

        setContent {
            val settings by preferences.settings.collectAsState(initial = KeyboardSettings())
            val scope = rememberCoroutineScope()

            LipiCompanionApp(
                settings = settings,
                onOpenImeSettings = {
                    startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                },
                onOpenInputPicker = {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showInputMethodPicker()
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
                onToggleHaptic = { enabled ->
                    scope.launch { preferences.setHapticEnabled(enabled) }
                },
                onToggleSound = { enabled ->
                    scope.launch { preferences.setSoundEnabled(enabled) }
                },
                onToggleNumberRow = { enabled ->
                    scope.launch { preferences.setShowNumberRow(enabled) }
                },
                onHeightChange = { scale ->
                    scope.launch { preferences.setHeightScale(scale) }
                }
            )
        }
    }
}
