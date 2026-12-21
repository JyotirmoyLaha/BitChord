package com.music.bitchord.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.data.spotify.SPOTIFY_ALBUM_PREFIX
import com.music.bitchord.data.spotify.SPOTIFY_ARTIST_PREFIX
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.ui.theme.rememberArtworkPalette

// Spotify's dark Encore palette; see SpotifyLibraryScreen for where each comes from.
private val Green = Color(0xFF1ED760)
private val Bg = Color(0xFF121212)
private val Tinted = Color(0xFF2A2A2A)
private val TextBase = Color(0xFFFFFFFF)
private val Subdued = Color(0xFFB3B3B3)

/** How many of an artist's popular tracks show before "See more", as on Spotify. */
private const val ARTIST_PREVIEW = 5

/**
 * A Spotify playlist, album or artist laid out the way Spotify's app does it,
 * for the pages opened from the Spotify tab. The page itself (its songs and
 * their YouTube Music matches) is the same [DetailPage] every other release
 * page is built from; only the presentation is Spotify's.
 *
 * Release pages: the cover centred over a wash of its own colour that fades to
 * the page, a left-aligned title, owner and stats, then shuffle and the round
 * green play button on the right, and the tracks. Artist pages: the picture
 * full-bleed with the name over it, then a numbered "Popular" list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpotifyDetailScreen(
    page: DetailPage,
    currentSong: Song?,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onPlay: (List<Song>) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    /** A card on an artist's shelves: an album, single or related artist. */
    onOpenItem: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val isArtist = page.browseId.startsWith(SPOTIFY_ARTIST_PREFIX)
    val isAlbum = page.browseId.startsWith(SPOTIFY_ALBUM_PREFIX)
    val songs = (page.songs as? UiState.Success)?.data.orEmpty()
    val playable = remember(songs) { songs.filterNot { it.isUnresolvedSpotify } }
    var expanded by rememberSaveable(page.browseId) { mutableStateOf(false) }

    // The wash under the header: the cover's own colour, kept dark enough that
    // white text reads on it, as Spotify's gradient header is.
    val palette = rememberArtworkPalette(imageUrl = page.thumbnailUrl, dark = true)
    // Spotify's wash is the cover's own hue at full strength (a magenta cover
    // gives a magenta header), darkened only enough for white text.
    val wash = lerp(palette.accent, Color.Black, 0.45f)

    val play: (Song) -> Unit = { song ->
        when {
            song.isMatchPending -> Toast.makeText(context, R.string.spotify_matching_track, Toast.LENGTH_SHORT).show()
            song.isMatchMissing -> Toast.makeText(context, R.string.spotify_track_unavailable, Toast.LENGTH_SHORT).show()
            else -> onSongClick(playable, playable.indexOf(song).coerceAtLeast(0))
        }
    }

    val topInset = contentPadding.calculateTopPadding()
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        modifier = modifier.fillMaxSize().background(Bg),
    ) {
        item(key = "header") {
            if (isArtist) {
                Column {
                    ArtistHeader(page, wash, topInset)
                    // "12,345,678 monthly listeners", once Spotify has said.
                    if (page.subtitle.any { it.isDigit() }) {
                        Text(
                            text = page.subtitle,
                            fontSize = 13.sp,
                            color = Subdued,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                        )
                    }
                }
            } else {
                ReleaseHeader(page, songs, isAlbum, wash, topInset)
            }
        }
        item(key = "actions") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 0.dp, bottom = 4.dp),
            ) {
                // Share, as on Spotify's own page: the open.spotify.com link.
                val link = when {
                    page.browseId.startsWith(SPOTIFY_PAGE_PREFIX) ->
                        "https://open.spotify.com/playlist/" + page.browseId.removePrefix(SPOTIFY_PAGE_PREFIX)
                    isAlbum -> "https://open.spotify.com/album/" + page.browseId.removePrefix(SPOTIFY_ALBUM_PREFIX)
                    isArtist -> "https://open.spotify.com/artist/" + page.browseId.removePrefix(SPOTIFY_ARTIST_PREFIX)
                    else -> null
                }?.takeIf { !it.endsWith("/liked") }
                if (link != null) {
                    IconButton(onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, link)
                        }
                        context.startActivity(android.content.Intent.createChooser(send, null))
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = Subdued, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { if (playable.isNotEmpty()) onShuffle(playable) }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = Subdued, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (playable.isNotEmpty()) Green else Green.copy(alpha = 0.4f))
                        .combinedClickable(onClick = { if (playable.isNotEmpty()) onPlay(playable) }),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(30.dp))
                }
            }
        }
        if (isArtist && songs.isNotEmpty()) {
            item(key = "popular") {
                Text(
                    text = stringResource(R.string.spotify_popular),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextBase,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                )
            }
        }

        val shown = if (isArtist && !expanded) songs.take(ARTIST_PREVIEW) else songs
        itemsIndexed(shown, key = { i, s -> "t:$i:${s.videoId}" }) { index, song ->
            TrackRow(
                song = song,
                number = if (isArtist) index + 1 else null,
                showArt = !isAlbum,
                current = currentSong != null && currentSong.videoId == song.videoId,
                onClick = { play(song) },
                onMore = { if (!song.isUnresolvedSpotify) onSongLongPress(song) },
            )
        }
        if (isArtist && songs.size > ARTIST_PREVIEW) {
            item(key = "more") {
                Text(
                    text = stringResource(if (expanded) R.string.spotify_show_less else R.string.spotify_see_more),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Subdued,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .combinedClickable(onClick = { expanded = !expanded })
                        .padding(8.dp),
                )
            }
        }
        if (isArtist) {
            itemsIndexed(page.sections, key = { i, shelf -> "shelf:$i:${shelf.title}" }) { _, shelf ->
                Column {
                    Text(
                        text = shelf.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextBase,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(shelf.items, key = { it.browseId ?: it.title }) { item ->
                            ShelfCard(item) { onOpenItem(item) }
                        }
                    }
                }
            }
        }
        when (val state = page.songs) {
            is UiState.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = Green)
                }
            }
            is UiState.Error -> item(key = "error") {
                Text(
                    text = state.message,
                    fontSize = 13.sp,
                    color = Subdued,
                    modifier = Modifier.padding(16.dp),
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun ReleaseHeader(page: DetailPage, songs: List<Song>, isAlbum: Boolean, wash: Color, topInset: androidx.compose.ui.unit.Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to wash, 0.55f to lerp(wash, Bg, 0.5f), 1f to Bg))
            .padding(top = topInset + 8.dp),
    ) {
        AsyncImage(
            model = page.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(256.dp)
                .shadow(24.dp, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(Tinted),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = page.title,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            color = TextBase,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (page.subtitle.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = page.subtitle,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TextBase,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        val kind = stringResource(if (isAlbum) R.string.spotify_kind_album else R.string.spotify_kind_playlist)
        val minutes = songs.sumOf { durationSeconds(it.durationText) } / 60
        // Spotify's playlist page gives only the length ("4h 39min"); an
        // album's leads with what it is.
        val stats = buildList {
            if (isAlbum) add(kind)
            if (isAlbum && songs.isNotEmpty()) add(stringResource(R.string.spotify_song_count, songs.size))
            if (minutes > 0) add(formatLength(minutes))
        }.joinToString(" \u2022 ")
        Text(
            text = stats,
            fontSize = 13.sp,
            color = Subdued,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun ArtistHeader(page: DetailPage, wash: Color, topInset: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.1f)
            .background(wash),
    ) {
        AsyncImage(
            model = page.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Spotify darkens the bottom of the picture so the name over it reads.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Bg)),
        )
        Text(
            text = page.title,
            fontSize = 48.sp,
            lineHeight = 52.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextBase,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = topInset),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    song: Song,
    number: Int?,
    showArt: Boolean,
    current: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val unresolved = song.isUnresolvedSpotify
    val alpha = if (unresolved) 0.5f else 1f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onMore)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        if (number != null) {
            Text(
                text = number.toString(),
                fontSize = 16.sp,
                color = if (current) Green else Subdued,
                modifier = Modifier.width(28.dp),
            )
        }
        if (showArt) {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = alpha,
                modifier = Modifier.size(48.dp).background(Tinted),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                color = (if (current) Green else TextBase).copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (song.isExplicit == true) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Subdued.copy(alpha = alpha)),
                    ) {
                        Text("E", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Bg)
                    }
                }
                Text(
                    text = song.artist,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = Subdued.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onMore, enabled = !unresolved) {
            Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = Subdued.copy(alpha = alpha))
        }
    }
}

/** A shelf card: square cover (round for an artist), title and subtitle in 13sp. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfCard(item: ShelfItem, onClick: () -> Unit) {
    val artist = item.browseId?.startsWith(SPOTIFY_ARTIST_PREFIX) == true
    Column(
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(4.dp))
            .combinedClickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(140.dp)
                .clip(if (artist) CircleShape else RoundedCornerShape(4.dp))
                .background(Tinted),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = TextBase,
            maxLines = if (artist) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = if (artist) stringResource(R.string.spotify_kind_artist) else item.subtitle
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = Subdued,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "3:37" or "1:02:05" to seconds; zero for anything else. */
private fun durationSeconds(text: String?): Int {
    val parts = text?.split(':')?.map { it.trim().toIntOrNull() ?: return 0 } ?: return 0
    return parts.fold(0) { acc, n -> acc * 60 + n }
}

/** Spotify's length line: "45min", or "4h 39min" past the hour. */
private fun formatLength(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60}h ${minutes % 60}min" else "${minutes}min"
