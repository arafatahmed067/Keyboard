package com.lipi.keyboard.ui.keyboard

import android.graphics.Paint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.engine.EmojiCatalog
import com.lipi.keyboard.engine.EmojiCategory
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette
import com.lipi.keyboard.ui.theme.TypewriterArvoFontFamily
import com.lipi.keyboard.ui.theme.TypewriterTheme

@Composable
fun EmojiPanelView(
    selectedCategory: EmojiCategory,
    searchQuery: String,
    isSearchFocused: Boolean,
    recents: List<String>,
    designStyle: DesignStyle,
    palette: LipiPalette,
    onCategorySelected: (EmojiCategory) -> Unit,
    onEmojiSelected: (String) -> Unit,
    onSearchToggle: (Boolean) -> Unit,
    onBackspace: () -> Unit = {},
    onDeleteWordRepeat: () -> Unit = {},
    onBackspaceRepeatTick: () -> Unit = {},
    onBackToKeyboard: () -> Unit,
    panelHeight: Dp? = null,
    modifier: Modifier = Modifier
) {
    val glyphPaint = remember { Paint() }
    val entries = remember(selectedCategory, searchQuery, recents) {
        EmojiCatalog.filter(selectedCategory, searchQuery, recents, glyphPaint)
    }
    val isTypewriter = designStyle == DesignStyle.TYPEWRITER
    val tw = TypewriterTheme.forPalette(palette)
    val fontFamily = if (isTypewriter) TypewriterArvoFontFamily else FontFamily.Default
    val textColor = if (isTypewriter) tw.inkPrimary else palette.keyText
    val hintColor = if (isTypewriter) tw.inkHint else palette.keyHint

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (panelHeight != null) Modifier.height(panelHeight) else Modifier)
            .padding(horizontal = 3.dp, vertical = 2.dp)
    ) {
        // Search / ABC / Backspace row
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = if (isSearchFocused) KeyVisualKind.CHAR else KeyVisualKind.FUNCTION,
                        pressed = isSearchFocused,
                        cornerRadiusOverride = if (isTypewriter) 17.dp else null
                    )
                    .clickable { onSearchToggle(!isSearchFocused) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = searchQuery.ifEmpty { "Search emoji (tap & type)…" },
                    color = if (searchQuery.isEmpty()) hintColor else textColor,
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = KeyVisualKind.ACCENT,
                        cornerRadiusOverride = if (isTypewriter) 17.dp else null
                    )
                    .clickable(onClick = onBackToKeyboard)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ABC",
                    color = if (isTypewriter) tw.accentInk else palette.accentText,
                    fontFamily = fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            KeycapSurface(
                label = "⌫",
                accessibilityLabel = "Backspace",
                kind = KeyVisualKind.BACKSPACE,
                capShape = TypewriterCapShape.PILL,
                glyphIcon = if (isTypewriter) TypewriterGlyphIcon.BACKSPACE else TypewriterGlyphIcon.NONE,
                designStyle = designStyle,
                palette = palette,
                showPopupPreview = false,
                repeatOnHold = true,
                modifier = Modifier.width(46.dp).height(34.dp),
                onTap = onBackspace,
                onDeleteWordRepeat = onDeleteWordRepeat,
                onBackspaceRepeatTick = onBackspaceRepeatTick
            )
        }

        // Scrollable Category strip for all 14 family-safe categories
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(EmojiCategory.entries, key = { it.name }) { category ->
                val active = category == selectedCategory && searchQuery.isEmpty()
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(30.dp)
                        .lipiSurface(
                            designStyle = designStyle,
                            palette = palette,
                            kind = if (active) KeyVisualKind.ACCENT else KeyVisualKind.FUNCTION,
                            pressed = active,
                            cornerRadiusOverride = if (isTypewriter) 15.dp else 8.dp
                        )
                        .clickable { onCategorySelected(category) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = category.icon, fontSize = 15.sp)
                }
            }
        }

        // Lazy Emoji grid (filtered by device Paint.hasGlyph support)
        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (panelHeight != null) Modifier.weight(1f) else Modifier.height(168.dp)),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(entries, key = { it.char }) { entry ->
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clickable { onEmojiSelected(entry.char) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = entry.char, fontSize = 22.sp)
                }
            }
        }
    }
}
