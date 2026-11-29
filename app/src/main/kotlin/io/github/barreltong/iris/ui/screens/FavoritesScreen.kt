package io.github.barreltong.iris.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LabelOff
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import io.github.barreltong.iris.core.IrisBridge
import io.github.barreltong.iris.data.DbManager
import io.github.barreltong.iris.data.FavoriteTagFilter
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.Gallery
import io.github.barreltong.iris.data.SearchInput
import io.github.barreltong.iris.data.TagInfo
import io.github.barreltong.iris.data.TagSuggestion
import io.github.barreltong.iris.ui.theme.tr
import io.github.barreltong.iris.ui.components.IrisSearchBar
import io.github.barreltong.iris.ui.components.GalleryCard
import io.github.barreltong.iris.ui.components.PaginationBar
import io.github.barreltong.iris.ui.components.TagChip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val FAVORITES_PAGE_SIZE = 25
private const val GALLERY_FETCH_CONCURRENCY = 8
private val FavoriteSearchSaver = listSaver<SearchInput, String>(
    save = { it.tags + it.draft },
    restore = { SearchInput(it.dropLast(1), it.lastOrNull().orEmpty()) }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FavoritesScreen(
    favorites: Favorites,
    onFavoriteToggle: (String, String, Gallery?) -> Unit,
    onStartReader: (Long, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    listingMode: String = "scroll",
    cardViewMode: String = "detailed",
    modifier: Modifier = Modifier,
    cachedGalleries: suspend (List<Long>) -> Map<Long, Gallery> = DbManager::getCachedGalleries,
    galleryDetail: suspend (Long) -> Gallery = IrisBridge::getDetail,
    tagSuggestions: suspend (String) -> List<TagSuggestion> = IrisBridge::getTagSuggestions
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var currentPage by rememberSaveable { mutableIntStateOf(1) }
    var visibleCount by rememberSaveable { mutableIntStateOf(FAVORITES_PAGE_SIZE) }
    var loadedById by remember { mutableStateOf<Map<Long, Gallery>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(false) }
    var selectedDetailId by remember { mutableStateOf<Long?>(null) }
    var loadGeneration by remember { mutableIntStateOf(0) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var searchInput by rememberSaveable(stateSaver = FavoriteSearchSaver) { mutableStateOf(SearchInput()) }
    var activeTags by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val tagChips = favorites.allChips.filterNot { it.startsWith("artist:") || it.startsWith("group:") }
    val allIds = remember(favorites.galleries) { favorites.galleries.toList() }
    var previousListingMode by rememberSaveable { mutableStateOf(listingMode) }
    val searching = activeTags.isNotEmpty()
    val matchingIds = remember(allIds, loadedById, activeTags) {
        if (!searching) allIds else allIds.filter { id -> loadedById[id]?.let { FavoriteTagFilter.matches(it, activeTags) } == true }
    }
    val totalPages = maxOf(1, (matchingIds.size + FAVORITES_PAGE_SIZE - 1) / FAVORITES_PAGE_SIZE)
    val page = currentPage.coerceIn(1, totalPages)
    val pageIds = matchingIds.drop((page - 1) * FAVORITES_PAGE_SIZE).take(FAVORITES_PAGE_SIZE)
    val desiredIds = when {
        selectedTab != 0 -> emptyList()
        searching -> allIds // Search every saved gallery, including pages not previously displayed.
        listingMode == "pagination" -> pageIds
        else -> allIds.take(visibleCount)
    }
    val displayedIds = if (listingMode == "pagination") pageIds else if (searching) matchingIds else allIds.take(visibleCount)
    val visibleGalleries = displayedIds.mapNotNull { loadedById[it] }
    val unavailable = desiredIds.count { it !in loadedById }

    fun applySearch(input: SearchInput) {
        val confirmed = input.confirm()
        searchInput = confirmed
        if (confirmed.draft.isNotBlank()) return
        activeTags = confirmed.tags
        currentPage = 1
        visibleCount = FAVORITES_PAGE_SIZE
        keyboard?.hide()
        focusManager.clearFocus()
        scope.launch { if (cardViewMode == "grid") gridState.scrollToItem(0) else listState.scrollToItem(0) }
    }
    fun searchSaved(tag: String) = applySearch(SearchInput.restore(tag))

    LaunchedEffect(totalPages, isLoading) {
        if (!isLoading && (loadedById.isNotEmpty() || allIds.isEmpty()) && currentPage > totalPages) currentPage = totalPages
    }
    LaunchedEffect(listingMode) {
        if (previousListingMode != listingMode) {
            currentPage = 1; visibleCount = FAVORITES_PAGE_SIZE; previousListingMode = listingMode
        }
    }

    LaunchedEffect(desiredIds, loadAttempt) {
        val generation = ++loadGeneration
        loadedById = loadedById.filterKeys { it in allIds }
        isLoading = desiredIds.isNotEmpty()
        try {
            if (desiredIds.isEmpty()) return@LaunchedEffect
            val cached = try { cachedGalleries(desiredIds).filterValues { !it.isError } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyMap() }
            currentCoroutineContext().ensureActive()
            if (generation != loadGeneration) return@LaunchedEffect
            loadedById = loadedById + cached
            val missing = desiredIds.filterNot { it in loadedById }
            for (chunk in missing.chunked(GALLERY_FETCH_CONCURRENCY)) {
                val fetched = coroutineScope {
                    chunk.map { id -> async {
                        try { galleryDetail(id) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                    } }.awaitAll()
                }.filterNotNull().filter { !it.isError && it.id in chunk }
                currentCoroutineContext().ensureActive()
                if (generation != loadGeneration) return@LaunchedEffect
                loadedById = loadedById + fetched.associateBy { it.id }
                for (gallery in fetched) {
                    try { DbManager.cacheGallery(gallery) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { /* Results remain usable when the metadata cache is unavailable. */ }
                }
            }
        } finally {
            if (generation == loadGeneration) isLoading = false
        }
    }

    LaunchedEffect(listingMode, cardViewMode, searching, allIds) {
        if (listingMode == "pagination" || searching) return@LaunchedEffect
        snapshotFlow {
            val nearEnd = if (cardViewMode == "grid") {
                val info = gridState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 6 && info.totalItemsCount > 0
            } else {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4 && info.totalItemsCount > 0
            }
            nearEnd && !isLoading && visibleCount < allIds.size
        }.distinctUntilChanged().filter { it }.collect {
            visibleCount = minOf(allIds.size, visibleCount + FAVORITES_PAGE_SIZE)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(tr("즐겨찾기", "Favorites"), fontWeight = FontWeight.Bold) },
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface))
        },
        bottomBar = {
            if (selectedTab == 0 && listingMode == "pagination" && matchingIds.isNotEmpty()) {
                PaginationBar(currentPage = page, totalCount = matchingIds.size, pageSize = FAVORITES_PAGE_SIZE,
                    onPageSelected = { target -> currentPage = target; scope.launch {
                        if (cardViewMode == "grid") gridState.scrollToItem(0) else listState.scrollToItem(0)
                    } })
            }
        }, modifier = modifier
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, modifier = Modifier.testTag("favorite-tab-galleries"), text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("작품", "Galleries"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(favorites.galleries.size.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, modifier = Modifier.testTag("favorite-tab-tags"), text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("태그", "Tags"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(tagChips.size.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, modifier = Modifier.testTag("favorite-tab-artists"), text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("작가", "Artists"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(favorites.artists.size.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, modifier = Modifier.testTag("favorite-tab-circles"), text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("서클", "Circles"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(favorites.groups.size.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                })
            }
            if (selectedTab == 0) {
                IrisSearchBar(input = searchInput, onInputChange = { searchInput = it }, onSearch = ::applySearch,
                    favorites = favorites, recentSearches = emptyList(), onRemoveRecentSearch = {},
                    suggestionProvider = tagSuggestions, emptyPlaceholder = tr("즐겨찾기 작품에서 태그 검색...", "Search tags in saved galleries..."))
                if (searching) {
                    Text(tr("검색 결과 ${matchingIds.size}개", "${matchingIds.size} matches"),
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag("favorite-match-count"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (isLoading && visibleGalleries.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!isLoading && unavailable > 0) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("작품 ${unavailable}개를 확인하지 못했습니다", "$unavailable galleries could not be checked"), modifier = Modifier.weight(1f))
                        TextButton(onClick = { loadAttempt++ }) { Text(tr("다시 시도", "Retry")) }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        allIds.isEmpty() -> EmptyFavoritesState()
                        isLoading && visibleGalleries.isEmpty() -> LoadingState()
                        visibleGalleries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (searching) tr("조건에 맞는 즐겨찾기 작품이 없습니다", "No saved galleries match these tags")
                                else tr("작품을 불러오지 못했습니다", "Could not load galleries"))
                        }
                        cardViewMode == "grid" -> LazyVerticalGrid(columns = GridCells.Adaptive(145.dp), state = gridState,
                            contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()) {
                            items(visibleGalleries, key = { it.id }) { gallery ->
                                FavoriteGalleryCard(gallery, favorites, onFavoriteToggle, onStartReader, ::searchSaved, { selectedDetailId = gallery.id }, "grid")
                            }
                        }
                        else -> LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                            items(visibleGalleries, key = { it.id }) { gallery ->
                                FavoriteGalleryCard(gallery, favorites, onFavoriteToggle, onStartReader, ::searchSaved, { selectedDetailId = gallery.id }, cardViewMode)
                            }
                        }
                    }
                }
            } else if (selectedTab == 1) {
                if (tagChips.isEmpty()) EmptyTagsState() else LazyColumn(Modifier.fillMaxSize().padding(10.dp)) {
                    item { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        tagChips.forEach { chip -> TagChip(chip, onClick = onSearchTag, isFavorite = true, onLongClick = { tag ->
                            val parsed = TagInfo.parse(tag); onFavoriteToggle(parsed.type, parsed.value, null)
                        }) }
                    } }
                }
            } else {
                val type = if (selectedTab == 2) "artist" else "group"
                val entries = if (selectedTab == 2) favorites.artists else favorites.groups
                key(type) { CreatorFavoritesList(type, entries.toList(), onFavoriteToggle, onSearchTag) }
            }
        }
    }

    selectedDetailId?.let { id ->
        ModalBottomSheet(onDismissRequest = { selectedDetailId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = { BottomSheetDefaults.DragHandle() }, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
            DetailSheetContent(galleryId = id, favorites = favorites, onFavoriteToggle = onFavoriteToggle,
                onStartReader = { target, start -> selectedDetailId = null; onStartReader(target, start) },
                onSearchTag = { tag -> selectedDetailId = null; searchSaved(tag) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FavoriteGalleryCard(
    gallery: Gallery,
    favorites: Favorites,
    onFavoriteToggle: (String, String, Gallery?) -> Unit,
    onStartReader: (Long, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onLongClick: () -> Unit,
    viewMode: String
) {
    GalleryCard(
        gallery = gallery,
        isFavorite = true,
        onFavoriteToggle = { onFavoriteToggle("gallery", gallery.id.toString(), gallery) },
        onClick = { onStartReader(gallery.id, 0) },
        onTagClick = onSearchTag,
        onLongClick = onLongClick,
        favorites = favorites,
        onTagLongClick = { tag ->
            val parsed = TagInfo.parse(tag)
            onFavoriteToggle(parsed.type, parsed.value, null)
        },
        viewMode = viewMode
    )
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun EmptyFavoritesState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(72.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.BookmarkBorder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("즐겨찾기한 작품이 없습니다", "No favorite galleries"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(tr("작품 상세 화면에서 하트 아이콘을 눌러 추가해보세요", "Tap the heart icon on a gallery details screen to add one"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyTagsState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(72.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.LabelOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("즐겨찾기한 태그가 없습니다", "No favorite tags"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(tr("태그를 길게 눌러 즐겨찾기에 추가할 수 있습니다", "Long-press a tag to add it to favorites"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
