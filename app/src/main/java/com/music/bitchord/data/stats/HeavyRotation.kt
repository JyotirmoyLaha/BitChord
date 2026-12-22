package com.music.bitchord.data.stats

import com.music.bitchord.data.model.Song
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Home's two rows made from this listener's own plays, on the device and signed out alike. */
data class HeavyRotation(
    /** What has been played most over the last [WINDOW_DAYS] days. */
    val onRepeat: List<Song> = emptyList(),
    /** Played a lot before that, and not once since. */
    val oldFavourites: List<Song> = emptyList(),
) {
    companion object {
        const val WINDOW_DAYS = 30L
        const val MAX_SONGS = 24

        /** Fewer than this is not a row yet. */
        const val MIN_SONGS = 4
        const val MIN_RECENT_PLAYS = 3
        const val MIN_OLD_PLAYS = 5
    }
}

/** Works both rows out of [entries], one per track per month. */
internal fun heavyRotationOf(
    entries: List<TrackEntry>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): HeavyRotation {
    class Totals(val newest: TrackEntry, val recentMs: Long, val recentPlays: Int, val ms: Long, val plays: Int)

    val since = today.minusDays(HeavyRotation.WINDOW_DAYS - 1)
    val songs = entries
        // A file's address only opens on the phone that played it, and other devices' plays are in here too.
        .filterNot { it.id.startsWith("content://") || it.id.startsWith("file://") || it.id.isBlank() }
        .groupBy { it.id }
        .values
        .filter { months -> months.none { it.countsAsPodcast() } }
        .map { months ->
            // Keyed YYYY-MM-DD, so text order is date order. Entries from before days were kept go by their last play.
            val recent = months.map { entry ->
                if (entry.days.isNotEmpty()) {
                    val days = entry.days.filterKeys { it >= since.toString() }.values
                    days.sumOf { it.ms } to days.sumOf { it.plays }
                } else if (Instant.ofEpochMilli(entry.last).atZone(zone).toLocalDate() >= since) {
                    entry.ms to entry.plays
                } else {
                    0L to 0
                }
            }
            Totals(
                newest = months.maxBy { it.last },
                recentMs = recent.sumOf { it.first },
                recentPlays = recent.sumOf { it.second },
                ms = months.sumOf { it.ms },
                plays = months.sumOf { it.plays },
            )
        }

    fun List<Totals>.row() = map { it.newest.toSong() }
        .take(HeavyRotation.MAX_SONGS)
        .takeIf { it.size >= HeavyRotation.MIN_SONGS }
        .orEmpty()

    return HeavyRotation(
        onRepeat = songs.filter { it.recentPlays >= HeavyRotation.MIN_RECENT_PLAYS }
            .rankedByTimeAndPlays(ms = { it.recentMs }, plays = { it.recentPlays })
            .row(),
        oldFavourites = songs.filter { it.recentMs == 0L && it.recentPlays == 0 && it.plays >= HeavyRotation.MIN_OLD_PLAYS }
            .rankedByTimeAndPlays(ms = { it.ms }, plays = { it.plays })
            .row(),
    )
}

private fun TrackEntry.toSong() = Song(
    videoId = id,
    title = title,
    artist = artist,
    thumbnailUrl = art,
    artistId = artistId,
    albumId = albumId,
    albumName = album,
)
