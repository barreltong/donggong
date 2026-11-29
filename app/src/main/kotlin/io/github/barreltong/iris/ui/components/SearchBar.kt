package io.github.barreltong.iris.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.barreltong.iris.core.IrisBridge
import io.github.barreltong.iris.data.AutocompleteQuery
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.RecentSearch
import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.TagSuggestion
import io.github.barreltong.iris.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IrisSearchBar(
    input: SearchInput,
    onInputChange: (SearchInput) -> Unit,
    onSearch: (SearchInput) -> Unit,
    favorites: Favorites,
    recentSearches: List<RecentSearch>,
    onRemoveRecentSearch: (String) -> Unit,
    onClearAllRecentSearches: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    trailingAction: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    suggestionProvider: suspend (String) -> List<TagSuggestion> = IrisBridge::getTagSuggestions,
    emptyPlaceholder: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }

    fun focusDraft() { requester.requestFocus(); keyboard?.show() }
    fun search(value: SearchInput = input) {
        val confirmed = value.confirm()
        onInputChange(confirmed)
        if (confirmed.draft.isNotBlank()) return
        keyboard?.hide()
        focusManager.clearFocus()
        onSearch(confirmed)
    }

    LaunchedEffect(input.draft, isFocused) {
        suggestions = emptyList()
        val query = AutocompleteQuery.from(input.completionDraft)
        if (isFocused && query != null) {
            delay(250)
            val result = try { suggestionProvider(query.request) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
            currentCoroutineContext().ensureActive()
            // 작품 수나 이름순으로 재정렬하지 않고 Pupil과 같은 서버 추천 순서를 유지합니다.
            suggestions = result.filter(query::accepts).distinctBy { it.type to it.tag }.take(30)
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (isFocused) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column {
                if (input.tags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 104.dp).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        input.tags.forEachIndexed { index, tag ->
                            val colors = tagColors(tag)
                            InputChip(
                                selected = false,
                                colors = InputChipDefaults.inputChipColors(containerColor = colors.container, labelColor = colors.content,
                                    trailingIconColor = colors.content),
                                onClick = { onInputChange(input.edit(index)); focusDraft() },
                                shape = CircleShape,
                                label = { Text(tag.replace('_', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)) },
                                trailingIcon = {
                                    IconButton(onClick = { onInputChange(input.remove(index)) }, modifier = Modifier.size(32.dp).testTag("remove-tag:$tag")) {
                                        Icon(Icons.Rounded.Clear, tr("태그 삭제", "Remove tag"), modifier = Modifier.size(16.dp))
                                    }
                                },
                                modifier = Modifier.testTag("tag-chip:$tag")
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    IconButton(onClick = { search() }, enabled = input.draft.isBlank() || input.canConfirm, modifier = Modifier.testTag("submit-search")) {
                        Icon(Icons.Rounded.Search, tr("검색", "Search"))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (input.draft.isEmpty()) {
                            Text(if (input.tags.isEmpty() && emptyPlaceholder != null) emptyPlaceholder else tr(if (input.tags.isEmpty()) "태그, 작가, 작품 검색..." else "다음 태그 입력...", if (input.tags.isEmpty()) "Search tags, artists, galleries..." else "Add another tag..."),
                                fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        TagBackspace(deleteEmpty = {
                            if (input.draft.isEmpty() && input.tags.isNotEmpty()) {
                                onInputChange(input.edit(input.tags.lastIndex)); true
                            } else false
                        }) {
                        BasicTextField(
                            value = input.draft,
                            onValueChange = { onInputChange(input.copy(draft = it)) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search() }),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 13.dp)
                                .testTag("tag-draft").focusRequester(requester)
                                .onFocusChanged { isFocused = it.isFocused; onFocusChanged?.invoke(it.isFocused) }
                                .onPreviewKeyEvent {
                                    if (it.type == KeyEventType.KeyDown && it.key == Key.Backspace && input.draft.isEmpty() && input.tags.isNotEmpty()) {
                                        onInputChange(input.edit(input.tags.lastIndex)); true
                                    } else false
                                }
                        )
                        }
                    }
                    if (input.draft.isNotBlank()) {
                        IconButton(onClick = { onInputChange(input.confirm()); focusDraft() }, enabled = input.canConfirm, modifier = Modifier.testTag("confirm-tag")) {
                            Icon(Icons.Rounded.Add, tr("태그 확정", "Confirm tag"))
                        }
                    }
                    if (isFocused) {
                        IconButton(onClick = { keyboard?.hide(); focusManager.clearFocus() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("키보드 내리기", "Hide keyboard"))
                        }
                    }
                    if (!input.isEmpty) {
                        IconButton(onClick = { onInputChange(SearchInput()); suggestions = emptyList(); onSearch(SearchInput()) }, modifier = Modifier.testTag("clear-tags")) {
                            Icon(Icons.Rounded.Clear, tr("모두 지우기", "Clear all"))
                        }
                    }
                    trailingAction?.invoke()
                }
            }
        }

        if (favorites.allChips.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(favorites.allChips, key = { it }) { tag ->
                    TagChip(tag = tag, isFavorite = true, onClick = {
                        onInputChange(input.addTag(it, replaceDraft = false)); focusDraft()
                    })
                }
            }
        }
        // Inline panels follow the actual chip height and disappear completely when closed.
        if (isFocused && (suggestions.isNotEmpty() || (input.isEmpty && recentSearches.isNotEmpty()))) {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                if (input.isEmpty && recentSearches.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("최근 검색", "Recent searches"), fontSize = 12.sp)
                        onClearAllRecentSearches?.let { TextButton(onClick = it) { Text(tr("모두 지우기", "Clear all")) } }
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                        items(recentSearches, key = { it.query }) { recent ->
                            Row(Modifier.fillMaxWidth().clickable { search(recent.input()) }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.History, null, Modifier.size(16.dp))
                                Text(recent.displayLabel, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { onRemoveRecentSearch(recent.query) }) { Icon(Icons.Rounded.Clear, tr("검색 기록 삭제", "Delete search history"), Modifier.size(16.dp)) }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                        items(suggestions, key = { "${it.type}:${it.tag}" }) { suggestion ->
                            val tag = if (suggestion.type.isBlank()) suggestion.tag else "${suggestion.type}:${suggestion.tag}"
                            val colors = tagColors(tag)
                            Row(Modifier.fillMaxWidth().clickable {
                                onInputChange(input.completeSuggestion(tag)); focusDraft()
                            }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(tagIcon(suggestion.type), null, Modifier.size(16.dp), tint = colors.content)
                                Text(tag.replace('_', ' '), fontSize = 13.sp, color = colors.content, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                                if (suggestion.count > 0) Text("${suggestion.count}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
