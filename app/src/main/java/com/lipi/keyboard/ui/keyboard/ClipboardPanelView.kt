package com.lipi.keyboard.ui.keyboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.clipboard.ClipboardEntry
import com.lipi.keyboard.clipboard.ClipboardLogic
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette
import com.lipi.keyboard.ui.theme.TypewriterArvoFontFamily
import com.lipi.keyboard.ui.theme.TypewriterTheme
import kotlinx.coroutines.delay

/**
 * In-keyboard Clipboard Manager matching the exact keyboard height and active theme/style.
 *
 * Features:
 * - Two sections: "Pinned" on top, "Recent" below (newest first)
 * - Automatic filtering so expired items are NEVER displayed
 * - Live remaining time label for unpinned items (refreshes every 30s while open)
 * - Pin/Unpin and Delete buttons per item
 * - "Clear recent" with in-panel confirmation (never removes pinned items)
 * - Clear empty state, smooth LazyColumn scrolling, and back button
 */
@Composable
fun ClipboardPanelView(
    entries: List<ClipboardEntry>,
    panelHeight: Dp,
    designStyle: DesignStyle,
    palette: LipiPalette,
    onPasteEntry: (ClipboardEntry) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onClearRecent: () -> Unit,
    onRefreshExpired: () -> Unit,
    onBackToKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClearRecent by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Keep expiry timestamps fresh while the panel stays open
    LaunchedEffect(Unit) {
        nowMs = System.currentTimeMillis()
        onRefreshExpired()
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
            onRefreshExpired()
        }
    }

    val (pinnedItems, recentItems) = remember(entries, nowMs) {
        ClipboardLogic.partitionPinnedAndRecent(entries, nowMs)
    }

    val isTypewriter = designStyle == DesignStyle.TYPEWRITER
    val tw = TypewriterTheme.forPalette(palette)
    val fontFamily = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default
    val textColor = if (isTypewriter) tw.inkPrimary else palette.keyText
    val hintColor = if (isTypewriter) tw.inkHint else palette.keyHint
    val accentColor = if (isTypewriter) tw.accent else palette.accent
    val accentInk = if (isTypewriter) tw.accentInk else palette.accentText
    val dangerColor = Color(0xFFDC2626)

    // Dismiss confirmation automatically if there are no recent items left
    if (recentItems.isEmpty() && confirmClearRecent) {
        confirmClearRecent = false
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(panelHeight)
            .padding(horizontal = 3.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header row: Back button, Title, Clear recent button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = KeyVisualKind.FUNCTION,
                        cornerRadiusOverride = if (isTypewriter) 16.dp else 9.dp
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = "Back to keyboard"
                    }
                    .clickable(onClick = onBackToKeyboard)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BackArrowIcon(color = textColor, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Back",
                        color = textColor,
                        fontFamily = fontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Text(
                text = "Clipboard",
                color = textColor,
                fontFamily = fontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp)
            )

            val totalActive = pinnedItems.size + recentItems.size
            if (totalActive > 0) {
                Text(
                    text = "($totalActive)",
                    color = hintColor,
                    fontFamily = fontFamily,
                    fontSize = 11.5.sp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (recentItems.isNotEmpty() && !confirmClearRecent) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .lipiSurface(
                            designStyle = designStyle,
                            palette = palette,
                            kind = KeyVisualKind.FUNCTION,
                            cornerRadiusOverride = if (isTypewriter) 15.dp else 8.dp
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = "Clear recent clipboard items"
                        }
                        .clickable { confirmClearRecent = true }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Clear recent",
                        color = dangerColor,
                        fontFamily = fontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // In-panel confirmation bar for "Clear recent" (never uses dialogs inside IME window)
        if (confirmClearRecent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(dangerColor.copy(alpha = if (palette.isDark) 0.18f else 0.10f))
                    .border(1.dp, dangerColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Delete ${recentItems.size} recent item${if (recentItems.size == 1) "" else "s"}? Pinned stay safe.",
                    color = textColor,
                    fontFamily = fontFamily,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(textColor.copy(alpha = 0.12f))
                        .clickable { confirmClearRecent = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Cancel",
                        color = textColor,
                        fontFamily = fontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(dangerColor)
                        .clickable {
                            confirmClearRecent = false
                            onClearRecent()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Clear",
                        color = Color.White,
                        fontFamily = fontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Main content: Empty state or Pinned + Recent LazyColumn
        if (pinnedItems.isEmpty() && recentItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = KeyVisualKind.FUNCTION,
                        cornerRadiusOverride = 12.dp
                    )
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClipboardVectorIcon(
                        color = hintColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Nothing copied yet",
                        color = textColor,
                        fontFamily = fontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Recent clips stay for 24 hours. Pin anything to keep it permanently.",
                        color = hintColor,
                        fontFamily = fontFamily,
                        fontSize = 11.5.sp,
                        maxLines = 2
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (pinnedItems.isNotEmpty()) {
                    item(key = "section_pinned") {
                        SectionHeader(
                            title = "Pinned",
                            count = pinnedItems.size,
                            color = accentColor,
                            fontFamily = fontFamily
                        )
                    }
                    items(pinnedItems, key = { "pin_${it.id}" }) { entry ->
                        ClipboardItemCard(
                            entry = entry,
                            timeLeftText = "Pinned",
                            designStyle = designStyle,
                            palette = palette,
                            fontFamily = fontFamily,
                            textColor = textColor,
                            hintColor = hintColor,
                            accentColor = accentColor,
                            accentInk = accentInk,
                            dangerColor = dangerColor,
                            onPaste = { onPasteEntry(entry) },
                            onTogglePin = { onTogglePin(entry.id) },
                            onDelete = { onDeleteEntry(entry.id) }
                        )
                    }
                }

                if (recentItems.isNotEmpty()) {
                    item(key = "section_recent") {
                        SectionHeader(
                            title = "Recent",
                            count = recentItems.size,
                            color = hintColor,
                            fontFamily = fontFamily
                        )
                    }
                    items(recentItems, key = { "rec_${it.id}" }) { entry ->
                        ClipboardItemCard(
                            entry = entry,
                            timeLeftText = ClipboardLogic.formatTimeLeft(entry.expiresAtMs, nowMs),
                            designStyle = designStyle,
                            palette = palette,
                            fontFamily = fontFamily,
                            textColor = textColor,
                            hintColor = hintColor,
                            accentColor = accentColor,
                            accentInk = accentInk,
                            dangerColor = dangerColor,
                            onPaste = { onPasteEntry(entry) },
                            onTogglePin = { onTogglePin(entry.id) },
                            onDelete = { onDeleteEntry(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
    color: Color,
    fontFamily: FontFamily
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = color,
            fontFamily = fontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Text(
            text = "· $count",
            color = color.copy(alpha = 0.75f),
            fontFamily = fontFamily,
            fontSize = 10.5.sp
        )
    }
}

@Composable
private fun ClipboardItemCard(
    entry: ClipboardEntry,
    timeLeftText: String,
    designStyle: DesignStyle,
    palette: LipiPalette,
    fontFamily: FontFamily,
    textColor: Color,
    hintColor: Color,
    accentColor: Color,
    accentInk: Color,
    dangerColor: Color,
    onPaste: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val isTypewriter = designStyle == DesignStyle.TYPEWRITER
    val cardModifier = Modifier
        .fillMaxWidth()
        .lipiSurface(
            designStyle = designStyle,
            palette = palette,
            kind = KeyVisualKind.CHAR,
            cornerRadiusOverride = if (isTypewriter) 12.dp else 10.dp
        )
        .then(
            if (entry.isPinned) {
                Modifier.border(
                    width = 1.dp,
                    color = accentColor.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(if (isTypewriter) 12.dp else 10.dp)
                )
            } else {
                Modifier
            }
        )

    Row(
        modifier = cardModifier
            .clickable(onClick = onPaste)
            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.preview,
                color = textColor,
                fontFamily = fontFamily,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timeLeftText,
                    color = if (entry.isPinned) accentColor else hintColor,
                    fontFamily = fontFamily,
                    fontSize = 10.sp,
                    fontWeight = if (entry.isPinned) FontWeight.SemiBold else FontWeight.Normal
                )
                if (entry.totalLength > ClipboardLogic.PREVIEW_MAX_CHARS) {
                    Text(
                        text = "• ${entry.totalLength} chars",
                        color = hintColor.copy(alpha = 0.85f),
                        fontFamily = fontFamily,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Pin / Unpin button
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (entry.isPinned) accentColor else textColor.copy(alpha = 0.07f)
                )
                .semantics {
                    role = Role.Button
                    contentDescription = if (entry.isPinned) "Unpin clip" else "Pin clip"
                }
                .clickable(onClick = onTogglePin),
            contentAlignment = Alignment.Center
        ) {
            PinVectorIcon(
                color = if (entry.isPinned) accentInk else textColor.copy(alpha = 0.78f),
                filled = entry.isPinned,
                modifier = Modifier.size(15.dp)
            )
        }

        // Delete button
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(textColor.copy(alpha = 0.07f))
                .semantics {
                    role = Role.Button
                    contentDescription = "Delete clip"
                }
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            TrashVectorIcon(
                color = dangerColor.copy(alpha = 0.88f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun ClipboardVectorIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Board body
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.20f),
            size = Size(w * 0.64f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
            style = stroke
        )
        // Top clip tab
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.34f, h * 0.10f),
            size = Size(w * 0.32f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = stroke
        )
        // Two text lines
        drawLine(
            color = color,
            start = Offset(w * 0.33f, h * 0.48f),
            end = Offset(w * 0.67f, h * 0.48f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.33f, h * 0.66f),
            end = Offset(w * 0.57f, h * 0.66f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun BackArrowIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.13f
        val path = Path().apply {
            moveTo(w * 0.55f, h * 0.22f)
            lineTo(w * 0.24f, h * 0.50f)
            lineTo(w * 0.55f, h * 0.78f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.27f, h * 0.50f),
            end = Offset(w * 0.80f, h * 0.50f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun PinVectorIcon(color: Color, filled: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.32f, h * 0.18f)
            lineTo(w * 0.68f, h * 0.18f)
            lineTo(w * 0.62f, h * 0.48f)
            lineTo(w * 0.76f, h * 0.60f)
            lineTo(w * 0.24f, h * 0.60f)
            lineTo(w * 0.38f, h * 0.48f)
            close()
        }
        if (filled) {
            drawPath(body, color = color)
        }
        drawPath(body, color = color, style = stroke)
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.60f),
            end = Offset(w * 0.50f, h * 0.88f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun TrashVectorIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Lid
        drawLine(
            color = color,
            start = Offset(w * 0.20f, h * 0.27f),
            end = Offset(w * 0.80f, h * 0.27f),
            strokeWidth = w * 0.105f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.39f, h * 0.16f),
            end = Offset(w * 0.61f, h * 0.16f),
            strokeWidth = w * 0.105f,
            cap = StrokeCap.Round
        )
        // Bin
        val bin = Path().apply {
            moveTo(w * 0.28f, h * 0.27f)
            lineTo(w * 0.33f, h * 0.84f)
            lineTo(w * 0.67f, h * 0.84f)
            lineTo(w * 0.72f, h * 0.27f)
        }
        drawPath(bin, color = color, style = stroke)
        drawLine(
            color = color,
            start = Offset(w * 0.44f, h * 0.44f),
            end = Offset(w * 0.44f, h * 0.69f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.56f, h * 0.44f),
            end = Offset(w * 0.56f, h * 0.69f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
    }
}
