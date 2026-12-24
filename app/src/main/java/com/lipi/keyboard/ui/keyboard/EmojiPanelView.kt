package com.lipi.keyboard.ui.keyboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipi.keyboard.engine.EmojiCatalog
import com.lipi.keyboard.engine.EmojiCategory
import com.lipi.keyboard.ui.theme.DesignStyle
import com.lipi.keyboard.ui.theme.LipiPalette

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
    onBackToKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = remember(selectedCategory, searchQuery, recents) {
        EmojiCatalog.filter(selectedCategory, searchQuery, recents)
    }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        // Themed Search / ABC row
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = if (isSearchFocused) KeyVisualKind.CHAR else KeyVisualKind.FUNCTION,
                        pressed = isSearchFocused
                    )
                    .clickable { onSearchToggle(!isSearchFocused) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = searchQuery.ifEmpty { "Search emoji (tap & type)…" },
                    color = if (searchQuery.isEmpty()) palette.keyHint else palette.keyText,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .lipiSurface(
                        designStyle = designStyle,
                        palette = palette,
                        kind = KeyVisualKind.ACCENT
                    )
                    .clickable(onClick = onBackToKeyboard)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ABC",
                    color = palette.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Themed Category strip
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EmojiCategory.entries.forEach { category ->
                val active = category == selectedCategory && searchQuery.isEmpty()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .then(
                            if (active) {
                                Modifier.lipiSurface(
                                    designStyle = designStyle,
                                    palette = palette,
                                    kind = KeyVisualKind.ACCENT,
                                    cornerRadiusOverride = 8.dp
                                )
                            } else {
                                Modifier.lipiSurface(
                                    designStyle = designStyle,
                                    palette = palette,
                                    kind = KeyVisualKind.FUNCTION,
                                    cornerRadiusOverride = 8.dp
                                )
                            }
                        )
                        .clickable { onCategorySelected(category) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = category.icon, fontSize = 15.sp)
                }
            }
        }

        // Emoji grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier.fillMaxWidth().height(166.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(entries, key = { it.char }) { entry ->
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clickable { onEmojiSelected(entry.char) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = entry.char, fontSize = 22.sp)
                }
            }
        }
    }
}
