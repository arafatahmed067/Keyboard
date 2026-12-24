package com.lipi.keyboard.ui.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.settings.BanglaLayoutMode
import com.lipi.keyboard.settings.KeyboardSettings
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette

@Composable
fun LipiCompanionApp(
    settings: KeyboardSettings,
    onOpenImeSettings: () -> Unit,
    onOpenInputPicker: () -> Unit,
    onSelectDesignStyle: (DesignStyle) -> Unit,
    onSelectPalette: (LipiPalette) -> Unit,
    onSelectBanglaLayout: (BanglaLayoutMode) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleNumberRow: (Boolean) -> Unit,
    onHeightChange: (Float) -> Unit
) {
    var previewText by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF3F4F6))
                .safeDrawingPadding()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Lipi Keyboard",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111827)
                )
                Text(
                    text = "Offline Bangla & English keyboard with Avro phonetic typing, Probhat layout, and customizable tactile styles.",
                    fontSize = 15.sp,
                    color = Color(0xFF4B5563),
                    lineHeight = 22.sp
                )
            }

            // Setup Steps
            SectionCard(title = "Setup in two steps") {
                Text(
                    text = "1. Enable Lipi Keyboard in Android Languages & Input settings.",
                    fontSize = 14.sp,
                    color = Color(0xFF374151)
                )
                Button(
                    onClick = onOpenImeSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D6E6E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Open Keyboard Settings", fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "2. Select Lipi Keyboard as your active input method.",
                    fontSize = 14.sp,
                    color = Color(0xFF374151)
                )
                OutlinedButton(
                    onClick = onOpenInputPicker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Switch Active Keyboard", color = Color(0xFF0D6E6E), fontWeight = FontWeight.SemiBold)
                }
            }

            // Live Input Test Area
            SectionCard(title = "Try typing here") {
                OutlinedTextField(
                    value = previewText,
                    onValueChange = { previewText = it },
                    placeholder = { Text("Tap to test Lipi Keyboard (ami, bangla, amar)...") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2
                )
            }

            // Bangla Layout Selector
            SectionCard(title = "Bangla layout") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BanglaLayoutMode.entries.forEach { mode ->
                        val active = mode == settings.banglaLayout
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0xFF0D6E6E) else Color(0xFFE5E7EB))
                                .clickable { onSelectBanglaLayout(mode) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) Color.White else Color(0xFF1F2937),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            // Design Style Selector (all 4 required styles)
            SectionCard(title = "Keyboard design style") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesignStyle.entries.forEach { style ->
                        val active = style == settings.designStyle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) Color(0xFF0D6E6E) else Color(0xFFE5E7EB),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .background(if (active) Color(0xFF0D6E6E).copy(alpha = 0.08f) else Color.White)
                                .clickable { onSelectDesignStyle(style) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(style.label, fontWeight = FontWeight.SemiBold, color = Color(0xFF111827))
                                Text(style.tagline, fontSize = 12.sp, color = Color(0xFF6B7280))
                            }
                            if (active) {
                                Text("Active", color = Color(0xFF0D6E6E), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Color Palette Selector
            SectionCard(title = "Color palette") {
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
                                        color = if (active) Color(0xFF0D6E6E) else Color(0xFFD1D5DB),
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
                                color = if (active) Color(0xFF0D6E6E) else Color(0xFF4B5563),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Preferences
            SectionCard(title = "Typing preferences") {
                ToggleRow("Haptic vibration", settings.hapticEnabled, onToggleHaptic)
                ToggleRow("Key press sound", settings.soundEnabled, onToggleSound)
                ToggleRow("Show number row", settings.showNumberRow, onToggleNumberRow)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Keyboard height", fontSize = 14.sp, color = Color(0xFF1F2937))
                        Text("${(settings.heightScale * 100).toInt()}%", fontSize = 14.sp, color = Color(0xFF4B5563))
                    }
                    Slider(
                        value = settings.heightScale,
                        onValueChange = onHeightChange,
                        valueRange = 0.85f..1.25f
                    )
                }
            }

            // Privacy Guarantee
            SectionCard(title = "Privacy") {
                Text(
                    text = "Lipi Keyboard requests no internet permission, collects no keystrokes, has no cloud sync, and keeps all preferences on your device via Jetpack DataStore. Password fields automatically switch to literal English input without suggestions.",
                    fontSize = 13.sp,
                    color = Color(0xFF4B5563),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(18.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF111827)
        )
        content()
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = Color(0xFF1F2937))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
