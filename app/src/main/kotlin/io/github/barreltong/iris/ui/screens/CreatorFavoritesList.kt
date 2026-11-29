package io.github.barreltong.iris.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.barreltong.iris.data.Gallery
import io.github.barreltong.iris.ui.theme.tr

/** Artist and circle favorites share the existing stored favorite categories. */
@Composable
internal fun CreatorFavoritesList(
    type: String,
    entries: List<String>,
    onFavoriteToggle: (String, String, Gallery?) -> Unit,
    onSearchTag: (String) -> Unit
) {
    if (entries.isEmpty()) {
        Text(tr("즐겨찾기한 항목이 없습니다. 작품 상세 정보에서 작가나 서클을 길게 눌러 추가하세요.",
            "No favorites yet. Long-press an artist or circle in gallery details to add one."), Modifier.padding(24.dp))
    } else {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
            items(entries, key = { it }) { name ->
                ListItem(
                    headlineContent = { Text(name.replace('_', ' ')) },
                    leadingContent = { Icon(if (type == "artist") Icons.Rounded.Brush else Icons.Rounded.Groups, null) },
                    trailingContent = {
                        IconButton(onClick = { onFavoriteToggle(type, name, null) }, modifier = Modifier.testTag("remove-creator:$type:$name")) {
                            Icon(Icons.Rounded.Favorite, tr("즐겨찾기에서 제거", "Remove from favorites"), tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier.testTag("creator-item:$type:$name").clickable { onSearchTag("$type:$name") }
                )
            }
        }
    }
}
