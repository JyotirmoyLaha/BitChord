package com.music.bitchord.data.spotify

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.util.TimeZone

/*
 * The rest of the signed-in account, past the playlists [SpotifyLibrary] reads:
 * the home feed, saved albums, followed artists, catalogue search, and album
 * and artist pages.
 *
 * All of it goes through the web player's own GraphQL endpoint, the one the
 * playlists already use. Spotify's public REST API (api.spotify.com/v1) was
 * tried first and answers this account's web-player token with 429 on every
 * call, so it is not an option.
 *
 * Each operation is pinned to the persisted-query hash the web player sends
 * for it, read out of open.spotify.com's JavaScript (November 2026). Spotify
 * replaces these with web player releases; when one stops answering, its
 * section shows the error and the hash here needs refreshing from the current
 * bundle — search it for `"<operationName>","query","<hash>"`.
 *
 * Nothing here plays from Spotify: every track is matched to YouTube Music the
 * way a playlist's are (see MainViewModel.openSpotifyPage).
 */

/** A page id for a Spotify album: this plus the album id. */
const val SPOTIFY_ALBUM_PREFIX = "spotify:album:"

/** A page id for a Spotify artist's top tracks: this plus the artist id. */
const val SPOTIFY_ARTIST_PREFIX = "spotify:artist:"

/** Every Spotify page id starts with this; see [SPOTIFY_PAGE_PREFIX] and the ids above. */
const val SPOTIFY_ANY_PREFIX = "spotify:"

enum class SpotifyKind { TRACK, ALBUM, ARTIST, PLAYLIST }

/** One card on a shelf or one search hit: what it is, and enough to show and open it. */
data class SpotifyItem(
    val kind: SpotifyKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    /** Only for [SpotifyKind.TRACK]: what matching it to YouTube Music needs. */
    val track: SpotifyTrack? = null,
    /** A playlist's own blurb ("Badshah's essential tracks..."), which Spotify's cards show under the cover. */
    val description: String? = null,
)

/** One row of the home feed, with Spotify's own title for it. */
data class SpotifyHomeSection(val title: String, val items: List<SpotifyItem>)

/** A Home filter chip ("Music", "Podcasts"): its label and the facet id the home query takes for it. */
data class SpotifyHomeChip(val id: String, val label: String)

/** The home feed and the chips that filter it. */
data class SpotifyHomePage(val sections: List<SpotifyHomeSection>, val chips: List<SpotifyHomeChip>)

/** What an artist's Spotify page holds besides its name. */
data class SpotifyArtistPage(
    val picture: String?,
    val monthlyListeners: Int?,
    val topTracks: List<SpotifyTrack>,
    val popularReleases: List<SpotifyItem>,
    val albums: List<SpotifyItem>,
    val singles: List<SpotifyItem>,
    val fansAlsoLike: List<SpotifyItem>,
    val appearsOn: List<SpotifyItem>,
)

/** One "Browse all" card: a Spotify page (genre, mood, chart) with its art and colour. */
data class SpotifyCategory(val uri: String, val title: String, val imageUrl: String?, val color: Long?)

data class SpotifySearchResult(
    val tracks: List<SpotifyItem>,
    val albums: List<SpotifyItem>,
    val artists: List<SpotifyItem>,
    val playlists: List<SpotifyItem>,
)

object SpotifyWeb {
    // The versions open.spotify.com sends as of December 2026; older ones keep
    // answering for a while but with whatever the feed looked like back then.
    private const val HOME = "b15801631eddd11480e2ffff75f2e7e68678c3f2fa4e9893829ee6b7dff1ff0b"
    private const val SEARCH = "dd4baf2c2759133c5422531bda654eadd8363589991778e0496abb8b9d9a40bc"
    private const val ALBUM = "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f"
    private const val ARTIST = "eafb1620d783ece118e72fbfede2b0064483e029d3c1aafafa1c2de0e25a89e7"
    // The web player's Search page: its "Browse all" cards, and the page each opens.
    private const val BROWSE_ALL = "dbd8b55e09a58afc52eab438bc228ba28fd72ac2f2148c6c26354980e4579001"
    private const val BROWSE_PAGE = "6725ed9af4252225fb94a93debf333e019889f1e2ee732642a3285d0f342ed2d"

    /** The account's home page: Made For You, recents, mixes — whatever Spotify puts there. */
    suspend fun home(): List<SpotifyHomeSection> = homePage("").sections

    /**
     * The home feed for one chip ([facet] is a [SpotifyHomeChip.id]; blank for
     * "All"), with the chips Spotify offers. Consecutive rows with the same
     * title are one row to Spotify's app ("Made for you" comes as several
     * one-card sections), so they are joined here.
     */
    suspend fun homePage(facet: String): SpotifyHomePage {
        val root = SpotifyLibrary.query(
            "home",
            HOME,
            buildJsonObject {
                put("timeZone", TimeZone.getDefault().id)
                put("sp_t", "")
                put("facet", facet)
                put("sectionItemsLimit", 15)
                put("includeHomeChapterVideoCards", false)
                put("homeEndUserIntegration", "INTEGRATION_WEB_PLAYER")
                put("includeEpisodeContentRatingsV2", false)
            },
        )
        // The page's sections are the objects carrying `sectionItems`; found by
        // shape rather than by a fixed path, which Spotify has moved before.
        val sections = mutableListOf<JsonObject>()
        collect(root["data"]) { it.containsKey("sectionItems") }.forEach(sections::add)
        val parsed = sections.mapNotNull { section ->
            val title = section.obj("data")?.obj("title")?.let { it.str("transformedLabel") ?: it.str("text") }
                ?: return@mapNotNull null
            val raw = section.obj("sectionItems")?.arr("items").objects()
            val items = raw.mapNotNull(::parseItem)
            if (title.isBlank() || items.isEmpty()) null else SpotifyHomeSection(title, items)
        }
        val merged = mutableListOf<SpotifyHomeSection>()
        for (section in parsed) {
            val last = merged.lastOrNull()
            if (last != null && last.title.equals(section.title, ignoreCase = true)) {
                merged[merged.lastIndex] = last.copy(
                    items = (last.items + section.items).distinctBy { it.kind to it.id },
                )
            } else {
                merged += section
            }
        }
        // The chips ride along in the same response, as objects with an id and a label.
        val chips = collect(root["data"]) { it.containsKey("homeChips") }
            .flatMap { it.arr("homeChips").objects() }
            .mapNotNull { chip ->
                val id = chip.str("id") ?: return@mapNotNull null
                val label = chip.obj("label")?.let { it.str("transformedLabel") ?: it.str("text") }
                    ?: chip.str("label") ?: return@mapNotNull null
                SpotifyHomeChip(id, label)
            }
            .distinctBy { it.id }
        return SpotifyHomePage(merged, chips)
    }

    /**
     * Spotify's "Browse all" cards, each with the artwork and colour Spotify
     * gives it. A card is an item whose uri is a `spotify:page:` and whose
     * content carries a `cardRepresentation`; found by shape, as [home] is.
     */
    suspend fun browseAll(): List<SpotifyCategory> {
        val root = SpotifyLibrary.query(
            "browseAll",
            BROWSE_ALL,
            buildJsonObject {
                put("pagePagination", pagination(0, 10))
                put("sectionPagination", pagination(0, 99))
                put("browseEndUserIntegration", "INTEGRATION_WEB_PLAYER")
            },
        )
        return collect(root["data"]) { it.str("uri")?.startsWith("spotify:page:") == true && it.containsKey("content") }
            .mapNotNull { item ->
                val card = collect(item["content"]) { it.containsKey("cardRepresentation") }
                    .firstOrNull()?.obj("cardRepresentation") ?: return@mapNotNull null
                val title = card.obj("title")?.let { it.str("transformedLabel") ?: it.str("text") }
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SpotifyCategory(
                    uri = item.str("uri")!!,
                    title = title,
                    imageUrl = card.obj("artwork")?.arr("sources").objects().firstNotNullOfOrNull { it.str("url") },
                    color = card.obj("backgroundColor")?.str("hex")?.removePrefix("#")?.toLongOrNull(16)
                        ?.let { 0xFF000000L or it },
                )
            }
            .distinctBy { it.uri }
    }

    /** One "Browse all" page — its shelves of playlists, albums and the rest. */
    suspend fun browsePage(uri: String): List<SpotifyHomeSection> {
        val root = SpotifyLibrary.query(
            "browsePage",
            BROWSE_PAGE,
            buildJsonObject {
                put("pagePagination", pagination(0, 10))
                put("sectionPagination", pagination(0, 20))
                put("uri", uri)
                put("browseEndUserIntegration", "INTEGRATION_WEB_PLAYER")
                put("includeEpisodeContentRatingsV2", false)
            },
        )
        return collect(root["data"]) { it.containsKey("sectionItems") }.mapNotNull { section ->
            val title = section.obj("data")?.obj("title")?.let { it.str("transformedLabel") ?: it.str("text") }
                ?: return@mapNotNull null
            val items = section.obj("sectionItems")?.arr("items").objects().mapNotNull(::parseItem)
            if (title.isBlank() || items.isEmpty()) null else SpotifyHomeSection(title, items)
        }
    }

    private fun pagination(offset: Int, limit: Int) = buildJsonObject {
        put("offset", offset)
        put("limit", limit)
    }

    suspend fun savedAlbums(): List<SpotifyItem> =
        SpotifyLibrary.libraryItems("Albums").mapNotNull(::parseItem).filter { it.kind == SpotifyKind.ALBUM }

    suspend fun followedArtists(): List<SpotifyItem> =
        SpotifyLibrary.libraryItems("Artists").mapNotNull(::parseItem).filter { it.kind == SpotifyKind.ARTIST }

    suspend fun search(query: String): SpotifySearchResult {
        val root = SpotifyLibrary.query(
            "searchDesktop",
            SEARCH,
            buildJsonObject {
                put("searchTerm", query)
                put("offset", 0)
                put("limit", 10)
                put("numberOfTopResults", 5)
                put("includeAudiobooks", false)
                put("includeArtistHasConcertsField", false)
                put("includePreReleases", false)
                put("includeLocalConcertsField", false)
                put("includeAuthors", false)
            },
        )
        val search = root.obj("data")?.obj("searchV2")
            ?: throw IllegalStateException("Spotify search response was empty")
        fun section(vararg keys: String, kind: SpotifyKind): List<SpotifyItem> =
            keys.firstNotNullOfOrNull { search.obj(it) }?.arr("items").objects()
                .mapNotNull(::parseItem).filter { it.kind == kind }
        return SpotifySearchResult(
            tracks = section("tracksV2", "tracks", kind = SpotifyKind.TRACK),
            albums = section("albumsV2", "albums", kind = SpotifyKind.ALBUM),
            artists = section("artists", kind = SpotifyKind.ARTIST),
            playlists = section("playlists", kind = SpotifyKind.PLAYLIST),
        )
    }

    /** An album's cover and its tracks. */
    suspend fun album(albumId: String): Pair<String?, List<SpotifyTrack>> {
        val root = SpotifyLibrary.query(
            "getAlbum",
            ALBUM,
            buildJsonObject {
                put("uri", "spotify:album:$albumId")
                put("locale", "")
                put("offset", 0)
                put("limit", 50)
            },
        )
        val album = root.obj("data")?.obj("albumUnion")
            ?: throw IllegalStateException("Spotify album response was empty")
        val cover = largest(album.obj("coverArt"))
        val name = album.str("name")
        val list = (album.obj("tracksV2") ?: album.obj("tracks"))?.arr("items").objects().mapNotNull { entry ->
            val track = entry.obj("track") ?: entry.obj("item")?.obj("data") ?: entry
            parseTrack(track, albumName = name, albumCover = cover)
        }
        return cover to list
    }

    /** An artist's picture and most popular tracks. */
    suspend fun artist(artistId: String): Pair<String?, List<SpotifyTrack>> =
        artistPage(artistId).let { it.picture to it.topTracks }

    /**
     * Everything Spotify's artist page shows, from the same overview query:
     * the picture, monthly listeners, popular tracks, the discography shelves
     * and "Fans also like".
     */
    suspend fun artistPage(artistId: String): SpotifyArtistPage {
        val root = SpotifyLibrary.query(
            "queryArtistOverview",
            ARTIST,
            buildJsonObject {
                put("uri", "spotify:artist:$artistId")
                put("locale", "")
                put("includePrerelease", true)
                put("preReleaseV2", false)
                put("includeMusicVideoPreviews", false)
            },
        )
        val artist = root.obj("data")?.obj("artistUnion")
            ?: throw IllegalStateException("Spotify artist response was empty")
        val picture = largest(artist.obj("visuals")?.obj("avatarImage"))
        val discography = artist.obj("discography")
        val list = discography?.obj("topTracks")?.arr("items").objects().mapNotNull { entry ->
            parseTrack(entry.obj("track") ?: entry, albumName = null, albumCover = null)
        }
        // Discography shelves hold each release wrapped in `releases.items`.
        fun releases(shelf: JsonObject?): List<SpotifyItem> = shelf?.arr("items").objects().mapNotNull { entry ->
            release(entry.obj("releases")?.arr("items").objects().firstOrNull() ?: entry)
        }.distinctBy { it.id }
        val related = artist.obj("relatedContent")
        return SpotifyArtistPage(
            picture = picture,
            monthlyListeners = artist.obj("stats")?.int("monthlyListeners"),
            topTracks = list,
            popularReleases = releases(discography?.obj("popularReleasesAlbums")),
            albums = releases(discography?.obj("albums")),
            singles = releases(discography?.obj("singles")),
            fansAlsoLike = related?.obj("relatedArtists")?.arr("items").objects().mapNotNull(::parseItem)
                .filter { it.kind == SpotifyKind.ARTIST },
            appearsOn = releases(related?.obj("appearsOn")),
        )
    }

    /** One album/single/EP card: its name, "2024 • Album", and its cover. */
    private fun release(o: JsonObject): SpotifyItem? {
        val uri = o.str("uri") ?: return null
        if (!uri.startsWith("spotify:album:")) return null
        val name = o.str("name")?.takeIf { it.isNotBlank() } ?: return null
        val year = o.obj("date")?.int("year")
        val type = o.str("type")?.lowercase()?.replaceFirstChar { it.uppercase() }?.replace("Ep", "EP")
        return SpotifyItem(
            SpotifyKind.ALBUM,
            uri.substringAfterLast(":"),
            name,
            listOfNotNull(year?.toString(), type).joinToString(" • "),
            largest(o.obj("coverArt")),
        )
    }

    // ---- Parsing ----

    /**
     * Any card the web player sends — a home shelf entry, a search hit, a
     * library row — down to what it is. They come wrapped to varying depths
     * (`item`, `content`, `data`), so this peels whichever wrappers are there
     * and decides the kind from the entity's own uri.
     */
    private fun parseItem(raw: JsonObject): SpotifyItem? {
        var node = raw
        while (true) node = node.obj("item") ?: node.obj("content") ?: break
        // The wrapper sometimes holds the uri while its `data` holds the fields.
        val data = node.obj("data") ?: node
        val uri = data.str("uri") ?: node.str("_uri") ?: node.str("uri") ?: raw.str("uri") ?: raw.str("_uri")
            ?: return null
        val id = uri.substringAfterLast(":")
        return when {
            uri.startsWith("spotify:track:") -> {
                val track = parseTrack(data, null, null) ?: return null
                SpotifyItem(SpotifyKind.TRACK, id, track.title, track.artist, track.imageUrl, track)
            }
            uri.startsWith("spotify:album:") -> SpotifyItem(
                SpotifyKind.ALBUM,
                id,
                data.str("name") ?: return null,
                artistNames(data.obj("artists")),
                largest(data.obj("coverArt")),
            )
            uri.startsWith("spotify:artist:") -> SpotifyItem(
                SpotifyKind.ARTIST,
                id,
                data.obj("profile")?.str("name") ?: data.str("name") ?: return null,
                "",
                largest(data.obj("visuals")?.obj("avatarImage")),
            )
            uri.startsWith("spotify:playlist:") -> SpotifyItem(
                SpotifyKind.PLAYLIST,
                id,
                data.str("name") ?: return null,
                data.obj("ownerV2")?.obj("data")?.str("name").orEmpty(),
                largest(data.obj("images")?.arr("items").objects().firstOrNull()),
                description = data.str("description")?.let(::plainText)?.takeIf { it.isNotBlank() },
            )
            else -> null
        }
    }

    /** Spotify's descriptions carry links and entities: `<a href=...>KR$NA</a> &amp; more`. */
    private fun plainText(html: String): String =
        html.replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'")
            .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .trim()

    private fun parseTrack(o: JsonObject, albumName: String?, albumCover: String?): SpotifyTrack? {
        val uri = o.str("uri") ?: o.str("_uri") ?: return null
        if (!uri.startsWith("spotify:track:")) return null
        val title = o.str("name")?.takeIf { it.isNotBlank() } ?: return null
        val album = o.obj("albumOfTrack")
        return SpotifyTrack(
            id = uri.substringAfterLast(":"),
            title = title,
            artist = artistNames(o.obj("artists")),
            album = album?.str("name") ?: albumName,
            durationMs = (o.obj("duration") ?: o.obj("trackDuration"))?.int("totalMilliseconds") ?: 0,
            imageUrl = largest(album?.obj("coverArt")) ?: albumCover,
        )
    }

    private fun artistNames(artists: JsonObject?): String =
        artists?.arr("items").objects()
            .mapNotNull { it.obj("profile")?.str("name") ?: it.str("name") }
            .filter { it.isNotBlank() }
            .joinToString(", ")

    /** The widest of an image's `sources`; Spotify lists them in no fixed order. */
    private fun largest(image: JsonObject?): String? =
        image?.arr("sources").objects()
            .mapNotNull { s -> s.str("url")?.let { it to (s.int("width") ?: 0) } }
            .maxByOrNull { it.second }?.first

    /** Every object under [element], at any depth, that [match] accepts — outermost first, not inside a match. */
    private fun collect(element: JsonElement?, match: (JsonObject) -> Boolean): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(e: JsonElement?) {
            when (e) {
                is JsonObject -> if (match(e)) out += e else e.values.forEach(::walk)
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(element)
        return out
    }

    private fun JsonObject?.obj(key: String): JsonObject? = this?.get(key)?.takeIf { it !is JsonNull } as? JsonObject
    private fun JsonObject?.arr(key: String): JsonArray? = this?.get(key)?.takeIf { it !is JsonNull } as? JsonArray
    private fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull
    private fun JsonArray?.objects(): List<JsonObject> = this.orEmpty().mapNotNull { it as? JsonObject }
}
