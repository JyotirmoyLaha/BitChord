package com.music.bitchord.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.spotify.SPOTIFY_ALBUM_PREFIX
import com.music.bitchord.data.spotify.SPOTIFY_ARTIST_PREFIX
import com.music.bitchord.data.spotify.SpotifyCategory
import com.music.bitchord.data.spotify.SpotifyHomeSection
import com.music.bitchord.data.spotify.SpotifyItem
import com.music.bitchord.data.spotify.SpotifyKind
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.data.spotify.SpotifyPlaylist
import com.music.bitchord.data.spotify.SpotifySearchResult
import com.music.bitchord.data.spotify.SpotifyTrack
import com.music.bitchord.data.spotify.SpotifyWeb
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.ui.components.TopBarContentGap
import com.music.bitchord.ui.components.TopBarContentHeight
import com.music.bitchord.sharedui.resources.spotify_logo
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

/** One section's contents, or why Spotify wouldn't give them. */
private data class SpotifyShelf<T>(val items: List<T> = emptyList(), val error: String? = null, val loading: Boolean = true)

// Spotify's dark Encore palette (the app has no light theme): base background,
// the "tinted" fill its chips and shortcut tiles use, and its two text colours.
private val SpotifyGreen = Color(0xFF1ED760)
private val OnSpotifyGreen = Color(0xFF000000)
private val SpBg = Color(0xFF121212)
private val SpTinted = Color(0xFF2A2A2A)
private val SpText = Color(0xFFFFFFFF)
private val SpSubdued = Color(0xFFB3B3B3)
private val SpPlaceholder = Color(0xFF535353)

/** Where the tabs start in the bar's row: past its 44dp back circle and gutter. */
private val SpotifyBarStart = 70.dp

/** Recent searches for this session, newest first, as Spotify keeps them. */
private val recentSearches = androidx.compose.runtime.mutableStateListOf<SpotifyItem>()

private fun rememberSearch(item: SpotifyItem) {
    recentSearches.removeAll { it.kind == item.kind && it.id == item.id }
    recentSearches.add(0, item)
    if (recentSearches.size > 20) recentSearches.removeAt(recentSearches.lastIndex)
}

/** The three pages Spotify's own app splits itself into. */
private enum class SpotifyTab { HOME, SEARCH, LIBRARY }

/**
 * The signed-in Spotify account laid out the way Spotify's app is: a Home page
 * with shortcuts and Spotify's own home rows, a Search page with genres to
 * browse, and Your Library with its playlists, albums and artists. The three
 * are separate pages under one tab row and can be swiped between.
 *
 * Every tap ends on an ordinary page or play: albums and artists open through
 * [onOpenPage] with a `spotify:` id, which the detail page resolves and
 * matches to YouTube Music; playlists through [onOpenPlaylist]; a single track
 * goes to [onPlayTrack].
 */
@Composable
fun SpotifyLibraryScreen(
    onOpenPlaylist: (SpotifyPlaylist) -> Unit,
    onOpenPage: (browseId: String, title: String, subtitle: String, imageUrl: String?) -> Unit,
    onPlayTrack: (SpotifyTrack) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenTokenSetup: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val cookie by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    if (cookie.isBlank()) {
        SpotifyWelcome(onOpenLogin, onOpenTokenSetup, contentPadding, modifier)
        return
    }

    var home by remember { mutableStateOf(SpotifyShelf<SpotifyHomeSection>()) }
    var albums by remember { mutableStateOf(SpotifyShelf<SpotifyItem>()) }
    var artists by remember { mutableStateOf(SpotifyShelf<SpotifyItem>()) }
    var playlists by remember { mutableStateOf(SpotifyShelf<SpotifyPlaylist>()) }

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<SpotifySearchResult?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var categories by remember { mutableStateOf(SpotifyShelf<SpotifyCategory>()) }

    // Reload whenever the app comes back to the front, so playlists, saves and
    // Spotify's own feed changed on another device show up without reopening.
    var reloads by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        var first = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (first) first = false else reloads++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(cookie, reloads) {
        // Each section on its own: one Spotify refuses must not blank the rest.
        coroutineScope {
            suspend fun <T> load(block: suspend () -> List<T>): SpotifyShelf<T> =
                runCatching { block() }.fold(
                    onSuccess = { SpotifyShelf(it, loading = false) },
                    onFailure = { SpotifyShelf(error = it.message, loading = false) },
                )
            launch { home = load { SpotifyWeb.home() } }
            launch { categories = load { SpotifyWeb.browseAll() } }
            launch { albums = load { SpotifyWeb.savedAlbums() } }
            launch { artists = load { SpotifyWeb.followedArtists() } }
            launch { playlists = load { SpotifyLibrary.playlists() } }
        }
    }

    LaunchedEffect(query, cookie) {
        val q = query.trim()
        if (q.isEmpty()) {
            results = null
            searchError = null
            searching = false
            return@LaunchedEffect
        }
        // Typing restarts this effect, so only a pause actually searches.
        delay(400)
        searching = true
        searchError = null
        runCatching { SpotifyWeb.search(q) }
            .onSuccess { results = it }
            .onFailure { searchError = it.message }
        searching = false
    }

    val spotify = stringResource(R.string.spotify)
    val open: (SpotifyItem) -> Unit = { item ->
        when (item.kind) {
            SpotifyKind.TRACK -> item.track?.let(onPlayTrack)
            SpotifyKind.ALBUM -> onOpenPage(SPOTIFY_ALBUM_PREFIX + item.id, item.title, item.subtitle, item.imageUrl)
            SpotifyKind.ARTIST -> onOpenPage(SPOTIFY_ARTIST_PREFIX + item.id, item.title, spotify, item.imageUrl)
            SpotifyKind.PLAYLIST -> onOpenPlaylist(
                SpotifyPlaylist(id = item.id, name = item.title, owner = item.subtitle.ifBlank { null }, imageUrl = item.imageUrl),
            )
        }
    }
    // Playlists come from a different endpoint; as cards they're ordinary items.
    val playlistItems = remember(playlists.items) {
        playlists.items.map {
            SpotifyItem(SpotifyKind.PLAYLIST, it.id, it.name, it.owner.orEmpty(), it.imageUrl)
        }
    }

    var savedTab by rememberSaveable { mutableIntStateOf(0) }
    val pager = rememberPagerState(initialPage = savedTab) { SpotifyTab.entries.size }
    LaunchedEffect(pager.currentPage) { savedTab = pager.currentPage }
    val scope = rememberCoroutineScope()

    val topInset = contentPadding.calculateTopPadding()
    val bottomInset = contentPadding.calculateBottomPadding()
    // The tabs ride in the app bar's own row, beside its back button, the way
    // Spotify's chips share a row with the profile picture: the bar is 52dp
    // under the status bar and the page's top padding ends 12dp below it.
    val barRowTop = topInset - TopBarContentGap - TopBarContentHeight
    val pagePadding = PaddingValues(top = topInset, bottom = bottomInset)

    Box(modifier.fillMaxSize().background(SpBg)) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            key = { it },
        ) { page ->
            when (SpotifyTab.entries[page]) {
                SpotifyTab.HOME -> HomeTab(
                    home = home,
                    playlists = playlists,
                    playlistItems = playlistItems,
                    albums = albums,
                    onOpen = open,
                    padding = pagePadding,
                )
                SpotifyTab.SEARCH -> SearchTab(
                    categories = categories,
                    query = query,
                    onQueryChange = { query = it },
                    results = results,
                    searching = searching,
                    error = searchError,
                    onOpen = open,
                    padding = pagePadding,
                )
                SpotifyTab.LIBRARY -> LibraryTab(
                    playlists = playlists,
                    playlistItems = playlistItems,
                    albums = albums,
                    artists = artists,
                    onOpen = open,
                    padding = pagePadding,
                )
            }
        }

        // The tab row stays put while each page scrolls under it.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(top = barRowTop.coerceAtLeast(0.dp), start = SpotifyBarStart)
                .height(TopBarContentHeight)
                .horizontalScroll(rememberScrollState())
                .padding(end = 16.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.spotify_logo),
                contentDescription = null,
                tint = SpotifyGreen,
                modifier = Modifier.size(28.dp),
            )
            SpotifyTab.entries.forEach { tab ->
                val label = when (tab) {
                    SpotifyTab.HOME -> stringResource(R.string.spotify_tab_home)
                    SpotifyTab.SEARCH -> stringResource(R.string.spotify_tab_search)
                    SpotifyTab.LIBRARY -> stringResource(R.string.spotify_tab_library)
                }
                SpotifyChip(
                    label = label,
                    selected = pager.currentPage == tab.ordinal,
                    onClick = { scope.launch { pager.animateScrollToPage(tab.ordinal) } },
                )
            }
        }
    }
}

// ---- Signed out ----

@Composable
private fun SpotifyWelcome(
    onOpenLogin: () -> Unit,
    onOpenTokenSetup: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 32.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.spotify_logo),
            contentDescription = null,
            tint = SpText,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.spotify_welcome_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = SpText,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.spotify_connect_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = SpSubdued,
        )
        Spacer(Modifier.height(32.dp))
        PillButton(stringResource(R.string.spotify_sign_in), filled = true, onClick = onOpenLogin)
        Spacer(Modifier.height(12.dp))
        PillButton(stringResource(R.string.spotify_use_spdc_token), filled = false, onClick = onOpenTokenSetup)
    }
}

@Composable
private fun PillButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val outline = SpSubdued
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(if (filled) SpotifyGreen else outline.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = if (filled) OnSpotifyGreen else SpText,
        )
    }
}

// ---- Home ----

@Composable
private fun HomeTab(
    home: SpotifyShelf<SpotifyHomeSection>,
    playlists: SpotifyShelf<SpotifyPlaylist>,
    playlistItems: List<SpotifyItem>,
    albums: SpotifyShelf<SpotifyItem>,
    onOpen: (SpotifyItem) -> Unit,
    padding: PaddingValues,
) {
    // Spotify's first home row is its recents; it becomes the shortcut grid on
    // top, as in the app, when it is big enough to fill one. Otherwise the grid
    // is made of the account's own playlists and albums.
    val first = home.items.firstOrNull()
    val firstIsGrid = first != null && first.items.size >= 4
    val shortcuts = if (firstIsGrid) first!!.items.take(8) else (playlistItems + albums.items).take(8)
    val sections = if (firstIsGrid) home.items.drop(1) else home.items

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        // Spotify's Home goes straight from the chips to the shortcut grid.
        item(key = "top") { Spacer(Modifier.height(8.dp)) }
        if (shortcuts.isNotEmpty()) {
            item(key = "shortcuts") { ShortcutGrid(shortcuts, onOpen) }
        }

        sectionState(home, emptyRes = null, key = "home")
        itemsIndexed(sections, key = { index, section -> "home:$index:${section.title}" }) { _, section ->
            Column {
                SectionHeader(section.title)
                ItemRow(section.items, onOpen)
            }
        }

        // Without a home feed, the page still has the account's own things on it.
        if (!home.loading && sections.isEmpty()) {
            if (playlistItems.isNotEmpty()) {
                item(key = "fb:pl") {
                    Column {
                        SectionHeader(stringResource(R.string.spotify_your_playlists))
                        ItemRow(playlistItems, onOpen)
                    }
                }
            }
            if (albums.items.isNotEmpty()) {
                item(key = "fb:al") {
                    Column {
                        SectionHeader(stringResource(R.string.spotify_saved_albums))
                        ItemRow(albums.items, onOpen)
                    }
                }
            }
            if (playlists.loading) sectionState(playlists, emptyRes = null, key = "fb")
        }
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }
}

/** Spotify's two-column grid of compact shortcut tiles at the top of Home. */
@Composable
private fun ShortcutGrid(items: List<SpotifyItem>, onOpen: (SpotifyItem) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
    ) {
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item ->
                    ShortcutTile(item, Modifier.weight(1f)) { onOpen(item) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ShortcutTile(item: SpotifyItem, modifier: Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SpTinted)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .background(SpBg),
        )
        Text(
            text = item.title,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = SpText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

// ---- Search ----

/** Genres to browse when nothing's typed yet; a tile searches for its name. */
private val BrowseGenres = listOf(
    "Pop" to Color(0xFF8D67AB),
    "Hip-Hop" to Color(0xFFBA5D07),
    "Bollywood" to Color(0xFFE8115B),
    "Rock" to Color(0xFF006450),
    "Indie" to Color(0xFF608108),
    "Dance / Electronic" to Color(0xFF0D73EC),
    "Chill" to Color(0xFF477D95),
    "Workout" to Color(0xFF777777),
    "Party" to Color(0xFFAF2896),
    "Romance" to Color(0xFFDC148C),
    "Focus" to Color(0xFF503750),
    "Sleep" to Color(0xFF1E3264),
    "Jazz" to Color(0xFF8C1932),
    "Lo-Fi" to Color(0xFF148A08),
    "K-Pop" to Color(0xFFE91429),
    "Classical" to Color(0xFF7D4B32),
)

private enum class SearchFilter { ALL, SONGS, ARTISTS, ALBUMS, PLAYLISTS }

/**
 * Spotify's Search page. At rest it is the page title, the white search bar and
 * "Browse all". Tapping the bar turns it into the dark, focused bar with Cancel,
 * and until something is typed the page shows recent searches instead of genres.
 * Results come as one mixed list under filter chips, as on Spotify's phone app.
 */
@Composable
private fun SearchTab(
    categories: SpotifyShelf<SpotifyCategory>,
    query: String,
    onQueryChange: (String) -> Unit,
    results: SpotifySearchResult?,
    searching: Boolean,
    error: String?,
    onOpen: (SpotifyItem) -> Unit,
    padding: PaddingValues,
) {
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(query) { if (query.isBlank()) filter = SearchFilter.ALL }
    val openAndRemember: (SpotifyItem) -> Unit = { rememberSearch(it); onOpen(it) }
    val active = focused || query.isNotEmpty()
    var category by remember { mutableStateOf<SpotifyCategory?>(null) }
    category?.let { open ->
        BackHandler { category = null }
        CategoryPage(open, onOpen, padding, onClose = { category = null })
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        if (!active) {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.spotify_tab_search),
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                )
            }
        } else {
            item(key = "activeTop") { Spacer(Modifier.height(8.dp)) }
        }
        item(key = "field") {
            SearchField(query, onQueryChange, active, onFocusChange = { focused = it })
        }

        if (query.isBlank()) {
            if (active) {
                recentSearchList(openAndRemember)
                return@LazyColumn
            }
            item(key = "browse") {
                Text(
                    text = stringResource(R.string.spotify_browse_all),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                )
            }
            val cards = categories.items
            if (cards.isNotEmpty()) {
                // Spotify's own cards, with their artwork and colours.
                items(cards.chunked(2), key = { "c:" + it.first().uri }) { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        pair.forEach { card ->
                            GenreTile(
                                name = card.title,
                                color = card.color?.let { Color(it) } ?: SpTinted,
                                imageUrl = card.imageUrl,
                                modifier = Modifier.weight(1f),
                            ) { category = card }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else if (categories.loading) {
                item(key = "cardsLoading") { LoadingRow() }
            } else {
                // Spotify wouldn't give its cards: genres that search for their name.
                items(BrowseGenres.chunked(2), key = { "g:" + it.first().first }) { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        pair.forEach { (name, color) ->
                            GenreTile(name, color, imageUrl = null, modifier = Modifier.weight(1f)) { onQueryChange(name) }
                        }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(16.dp)) }
            return@LazyColumn
        }

        val r = results
        if (r != null && error == null) {
            item(key = "filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                ) {
                    val available = SearchFilter.entries.filter { f ->
                        when (f) {
                            SearchFilter.ALL -> true
                            SearchFilter.SONGS -> r.tracks.isNotEmpty()
                            SearchFilter.ARTISTS -> r.artists.isNotEmpty()
                            SearchFilter.ALBUMS -> r.albums.isNotEmpty()
                            SearchFilter.PLAYLISTS -> r.playlists.isNotEmpty()
                        }
                    }
                    items(available, key = { it.name }) { f ->
                        SpotifyChip(
                            label = stringResource(filterLabel(f)),
                            selected = filter == f,
                            onClick = { filter = f },
                        )
                    }
                }
            }
        }
        searchResults(r, searching, error, filter, openAndRemember)
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }
}

/** What the focused, empty search page shows: recent searches, or an invitation. */
private fun LazyListScope.recentSearchList(onOpen: (SpotifyItem) -> Unit) {
    if (recentSearches.isEmpty()) {
        item(key = "recentEmpty") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 96.dp),
            ) {
                Text(
                    text = stringResource(R.string.spotify_search_empty_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.spotify_search_empty_subtitle),
                    fontSize = 13.sp,
                    color = SpSubdued,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }
    item(key = "recentTitle") {
        Text(
            text = stringResource(R.string.spotify_recent_searches),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = SpText,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        )
    }
    items(recentSearches.toList(), key = { "r:${it.kind}:${it.id}" }) { item ->
        ItemListRow(
            item = item,
            showKind = true,
            trailing = {
                IconButton(onClick = { recentSearches.remove(item) }) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = SpSubdued, modifier = Modifier.size(20.dp))
                }
            },
        ) { onOpen(item) }
    }
    item(key = "recentClear") {
        Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .border(1.dp, SpSubdued.copy(alpha = 0.6f), CircleShape)
                    .clickable { recentSearches.clear() }
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.spotify_clear_recent),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                )
            }
        }
    }
}

private fun filterLabel(f: SearchFilter): Int = when (f) {
    SearchFilter.ALL -> R.string.spotify_filter_all
    SearchFilter.SONGS -> R.string.spotify_section_songs
    SearchFilter.ARTISTS -> R.string.spotify_section_artists
    SearchFilter.ALBUMS -> R.string.spotify_section_albums
    SearchFilter.PLAYLISTS -> R.string.spotify_section_playlists
}

/**
 * Spotify's search bar: a white 48dp bar with a bold grey prompt at rest, and
 * a smaller dark bar with a Cancel button beside it once focused.
 */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    active: Boolean,
    onFocusChange: (Boolean) -> Unit,
) {
    val focus = LocalFocusManager.current
    val bg = if (active) SpTinted else Color.White
    val fg = if (active) SpText else Color.Black
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .height(if (active) 40.dp else 48.dp)
                .clip(RoundedCornerShape(if (active) 4.dp else 6.dp))
                .background(bg)
                .padding(start = 12.dp, end = 4.dp),
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(if (active) 20.dp else 24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.spotify_search_prompt),
                        fontSize = if (active) 14.sp else 16.sp,
                        fontWeight = if (active) FontWeight.Normal else FontWeight.Bold,
                        color = if (active) SpSubdued else SpPlaceholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = fg, fontSize = if (active) 14.sp else 16.sp),
                    cursorBrush = SolidColor(SpotifyGreen),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFocusChange(it.isFocused) },
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (active) {
            Text(
                text = stringResource(android.R.string.cancel),
                fontSize = 14.sp,
                color = SpText,
                modifier = Modifier
                    .clickable {
                        onQueryChange("")
                        focus.clearFocus()
                    }
                    .padding(start = 14.dp, top = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/**
 * A "Browse all" card as Spotify draws it: its colour, the title top-left, and
 * the category's artwork tilted 25 degrees into the bottom-right corner.
 */
@Composable
private fun GenreTile(name: String, color: Color, imageUrl: String?, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(96.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .clickable(onClick = onClick),
    ) {
        val corner = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = 16.dp, y = 4.dp)
            .size(64.dp)
            .rotate(25f)
            .clip(RoundedCornerShape(4.dp))
        if (imageUrl != null) {
            AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = corner)
        } else {
            Box(corner.background(Color.Black.copy(alpha = 0.22f)))
        }
        Text(
            text = name,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp).padding(end = 36.dp),
        )
    }
}

/** One "Browse all" category: its title over its colour, then Spotify's shelves for it. */
@Composable
private fun CategoryPage(
    category: SpotifyCategory,
    onOpen: (SpotifyItem) -> Unit,
    padding: PaddingValues,
    onClose: () -> Unit,
) {
    var page by remember(category.uri) { mutableStateOf(SpotifyShelf<SpotifyHomeSection>()) }
    LaunchedEffect(category.uri) {
        page = runCatching { SpotifyWeb.browsePage(category.uri) }.fold(
            onSuccess = { SpotifyShelf(it, loading = false) },
            onFailure = { SpotifyShelf(error = it.message, loading = false) },
        )
    }
    val tint = category.color?.let { Color(it) } ?: SpTinted
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "head") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tint.copy(alpha = 0.7f), SpBg)))
                    .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = SpText)
                }
                Text(
                    text = category.title,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        sectionState(page, emptyRes = R.string.spotify_no_results, key = "cat")
        itemsIndexed(page.items, key = { i, sec -> "cat:$i:${sec.title}" }) { _, section ->
            Column {
                SectionHeader(section.title)
                ItemRow(section.items, onOpen)
            }
        }
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }
}

private fun LazyListScope.searchResults(
    results: SpotifySearchResult?,
    searching: Boolean,
    error: String?,
    filter: SearchFilter,
    onOpen: (SpotifyItem) -> Unit,
) {
    if (searching && results == null) {
        item(key = "searching") { LoadingRow() }
        return
    }
    if (error != null) {
        item(key = "error") { ErrorText(error) }
        return
    }
    val r = results ?: return
    if (r.tracks.isEmpty() && r.albums.isEmpty() && r.artists.isEmpty() && r.playlists.isEmpty()) {
        item(key = "none") {
            Text(
                text = stringResource(R.string.spotify_no_results),
                fontSize = 13.sp,
                color = SpSubdued,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            )
        }
        return
    }
    fun list(key: String, rows: List<SpotifyItem>) =
        items(rows, key = { "$key:${it.kind}:${it.id}" }) {
            ItemListRow(it, showKind = it.kind != SpotifyKind.TRACK || filter == SearchFilter.ALL, artSize = if (it.kind == SpotifyKind.ARTIST) 56 else 48) { onOpen(it) }
        }

    when (filter) {
        SearchFilter.SONGS -> list("s", r.tracks)
        SearchFilter.ARTISTS -> list("a", r.artists)
        SearchFilter.ALBUMS -> list("b", r.albums)
        SearchFilter.PLAYLISTS -> list("p", r.playlists)
        SearchFilter.ALL -> {
            // One mixed list, the best match first, as Spotify's phone app shows "All".
            val top = r.artists.firstOrNull() ?: r.tracks.firstOrNull() ?: r.albums.firstOrNull() ?: r.playlists.first()
            val rows = buildList {
                add(top)
                addAll(r.tracks.filter { it != top }.take(4))
                addAll(r.artists.filter { it != top }.take(2))
                addAll(r.albums.take(3))
                addAll(r.playlists.take(3))
            }
            list("all", rows)
        }
    }
}

// ---- Your Library ----

private enum class LibraryFilter { PLAYLISTS, ALBUMS, ARTISTS }

private enum class LibrarySort(val label: Int) {
    RECENTS(R.string.spotify_sort_recents),
    ALPHABETICAL(R.string.spotify_sort_alphabetical),
    CREATOR(R.string.spotify_sort_creator),
}

/**
 * Your Library as Spotify lays it out: the title with a search button, filter
 * chips, then a sort row ("Recents" and a menu) with the list/grid switch on
 * its right, and the items under it.
 */
@Composable
private fun LibraryTab(
    playlists: SpotifyShelf<SpotifyPlaylist>,
    playlistItems: List<SpotifyItem>,
    albums: SpotifyShelf<SpotifyItem>,
    artists: SpotifyShelf<SpotifyItem>,
    onOpen: (SpotifyItem) -> Unit,
    padding: PaddingValues,
) {
    var filter by rememberSaveable { mutableStateOf<LibraryFilter?>(null) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENTS) }
    var sortMenu by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var libQuery by rememberSaveable { mutableStateOf("") }

    val base = when (filter) {
        LibraryFilter.PLAYLISTS -> playlistItems
        LibraryFilter.ALBUMS -> albums.items
        LibraryFilter.ARTISTS -> artists.items
        null -> playlistItems + albums.items + artists.items
    }
    val shown = remember(base, sort, libQuery) {
        val q = libQuery.trim()
        val matching = if (q.isEmpty()) base else base.filter {
            it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
        }
        when (sort) {
            LibrarySort.RECENTS -> matching
            LibrarySort.ALPHABETICAL -> matching.sortedBy { it.title.lowercase() }
            LibrarySort.CREATOR -> matching.sortedBy { it.subtitle.ifBlank { it.title }.lowercase() }
        }
    }
    val shelves = when (filter) {
        LibraryFilter.PLAYLISTS -> listOf(playlists)
        LibraryFilter.ALBUMS -> listOf(albums)
        LibraryFilter.ARTISTS -> listOf(artists)
        null -> listOf(playlists, albums, artists)
    }
    val loading = shelves.any { it.loading }
    val errors = shelves.mapNotNull { it.error }.distinct()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "title") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.spotify_tab_library),
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpText,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) libQuery = ""
                }) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = SpText)
                }
            }
        }
        if (searchOpen) {
            item(key = "libSearch") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SpTinted)
                        .padding(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = SpText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (libQuery.isEmpty()) {
                            Text(stringResource(R.string.spotify_search_library), fontSize = 13.sp, color = SpSubdued)
                        }
                        BasicTextField(
                            value = libQuery,
                            onValueChange = { libQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = SpText, fontSize = 13.sp),
                            cursorBrush = SolidColor(SpotifyGreen),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item(key = "filters") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                if (filter != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SpTinted)
                            .clickable { filter = null },
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = SpText, modifier = Modifier.size(18.dp))
                    }
                }
                LibraryFilter.entries.forEach { f ->
                    if (filter == null || filter == f) {
                        SpotifyChip(
                            label = stringResource(
                                when (f) {
                                    LibraryFilter.PLAYLISTS -> R.string.spotify_section_playlists
                                    LibraryFilter.ALBUMS -> R.string.spotify_section_albums
                                    LibraryFilter.ARTISTS -> R.string.spotify_section_artists
                                },
                            ),
                            selected = filter == f,
                            onClick = { filter = if (filter == f) null else f },
                        )
                    }
                }
            }
        }
        item(key = "sort") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { sortMenu = true }
                            .padding(vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = SpText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(sort.label), fontSize = 13.sp, color = SpText)
                    }
                    DropdownMenu(
                        expanded = sortMenu,
                        onDismissRequest = { sortMenu = false },
                        containerColor = SpTinted,
                    ) {
                        LibrarySort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(option.label),
                                        fontSize = 16.sp,
                                        color = if (option == sort) SpotifyGreen else SpText,
                                    )
                                },
                                trailingIcon = if (option == sort) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = SpotifyGreen) }
                                } else {
                                    null
                                },
                                onClick = {
                                    sort = option
                                    sortMenu = false
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { grid = !grid },
                ) {
                    Icon(
                        imageVector = if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = SpText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (grid) {
            items(shown.chunked(3), key = { row -> "g:" + row.joinToString { "${it.kind}${it.id}" } }) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    row.forEach { item -> GridCell(item, Modifier.weight(1f)) { onOpen(item) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            itemsIndexed(shown, key = { i, it -> "l:$i:${it.kind}:${it.id}" }) { _, item ->
                ItemListRow(item, showKind = true, artSize = 64) { onOpen(item) }
            }
        }

        when {
            loading -> item(key = "loading") { LoadingRow() }
            shown.isEmpty() && errors.isNotEmpty() -> items(errors, key = { "e:$it" }) { ErrorText(it) }
            shown.isEmpty() -> item(key = "empty") {
                Text(
                    text = stringResource(R.string.spotify_empty_playlists),
                    fontSize = 13.sp,
                    color = SpSubdued,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        item(key = "end") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GridCell(item: SpotifyItem, modifier: Modifier, onClick: () -> Unit) {
    val artist = item.kind == SpotifyKind.ARTIST
    Column(
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(if (artist) CircleShape else RoundedCornerShape(4.dp))
                .background(SpTinted),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            fontSize = 13.sp,
            color = SpText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(kindLabel(item.kind)),
            fontSize = 13.sp,
            color = SpSubdued,
            maxLines = 1,
        )
    }
}

// ---- Shared pieces ----

private fun kindLabel(kind: SpotifyKind): Int = when (kind) {
    SpotifyKind.TRACK -> R.string.spotify_kind_song
    SpotifyKind.ALBUM -> R.string.spotify_kind_album
    SpotifyKind.ARTIST -> R.string.spotify_kind_artist
    SpotifyKind.PLAYLIST -> R.string.spotify_kind_playlist
}

/** Spotify's pill: green when selected, a faint grey one otherwise. */
@Composable
private fun SpotifyChip(label: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    // Encore's filter chip: 32dp pill, 12dp sides, 13sp, tinted grey or green.
    val bg by animateColorAsState(if (selected) SpotifyGreen else SpTinted, label = "chip")
    val fg = if (selected) OnSpotifyGreen else SpText
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            color = fg,
            maxLines = 1,
        )
    }
}

private fun LazyListScope.sectionState(shelf: SpotifyShelf<*>, emptyRes: Int?, key: String) {
    when {
        shelf.loading -> item(key = "$key:loading") { LoadingRow() }
        shelf.error != null -> item(key = "$key:error") { ErrorText(shelf.error) }
        shelf.items.isEmpty() && emptyRes != null -> item(key = "$key:empty") {
            Text(
                text = stringResource(emptyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = SpSubdued,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp, color = SpotifyGreen)
    }
}

@Composable
private fun ErrorText(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        color = SpText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
    )
}

@Composable
private fun ItemRow(items: List<SpotifyItem>, onOpen: (SpotifyItem) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { index, item -> "${item.kind}:${item.id}:$index" }) { _, item ->
            SpotifyCard(item) { onOpen(item) }
        }
    }
}

/** A shelf card: square art (round for artists), bold title, grey subtitle. */
@Composable
private fun SpotifyCard(item: SpotifyItem, onClick: () -> Unit) {
    val artist = item.kind == SpotifyKind.ARTIST
    Column(
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(150.dp)
                .clip(if (artist) CircleShape else RoundedCornerShape(4.dp))
                .background(SpTinted),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Normal,
            color = SpText,
            maxLines = if (artist) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (artist) TextAlign.Center else TextAlign.Start,
        )
        val subtitle = if (artist) stringResource(R.string.spotify_kind_artist) else item.subtitle
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = SpSubdued,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (artist) TextAlign.Center else TextAlign.Start,
            )
        }
    }
}

/** A list row: art (round for artists), title, and "Kind • subtitle" under it. */
@Composable
private fun ItemListRow(
    item: SpotifyItem,
    showKind: Boolean,
    artSize: Int = 48,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val artist = item.kind == SpotifyKind.ARTIST
    val kind = stringResource(kindLabel(item.kind))
    val subtitle = when {
        artist -> kind
        showKind && item.subtitle.isNotBlank() -> "$kind • ${item.subtitle}"
        showKind -> kind
        else -> item.subtitle
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (artSize >= 64) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(artSize.dp)
                .clip(if (artist) CircleShape else RoundedCornerShape(if (artSize >= 64) 4.dp else 2.dp))
                .background(SpTinted),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = SpText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = SpSubdued,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}
