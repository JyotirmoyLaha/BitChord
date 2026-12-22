package com.music.bitchord

import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.HeavyRotation
import com.music.bitchord.data.stats.TrackEntry
import com.music.bitchord.data.stats.heavyRotationOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Home's On Repeat and Old Favourites rows. */
class HeavyRotationTest {

    private val today = LocalDate.of(2026, 12, 22)

    private fun track(id: String, plays: Int, daysAgo: Long, perDay: Boolean = true): TrackEntry {
        val date = today.minusDays(daysAgo)
        val ms = plays * 200_000L
        return TrackEntry(
            id = id,
            album = "Album",
            ms = ms,
            plays = plays,
            last = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            days = if (perDay) mutableMapOf(date.toString() to DayStats(ms, plays)) else mutableMapOf(),
        )
    }

    private fun rows(vararg entries: TrackEntry) = heavyRotationOf(entries.toList(), today, ZoneOffset.UTC)
    private fun many(prefix: String, plays: Int, daysAgo: Long) =
        (1..4).map { track("$prefix$it", plays + it, daysAgo) }.toTypedArray()

    @Test
    fun `recent plays go on repeat, most played first`() {
        val rows = rows(*many("a", 3, daysAgo = 2))
        assertEquals(listOf("a4", "a3", "a2", "a1"), rows.onRepeat.map { it.videoId })
        assertTrue(rows.oldFavourites.isEmpty())
    }

    @Test
    fun `songs left alone for a month are old favourites`() {
        val rows = rows(*many("b", 6, daysAgo = 60))
        assertEquals(4, rows.oldFavourites.size)
        assertTrue(rows.onRepeat.isEmpty())
    }

    @Test
    fun `a favourite played again recently is no longer old`() {
        val rows = rows(*many("b", 6, daysAgo = 60), track("b1", 1, daysAgo = 1), track("b9", 9, daysAgo = 90))
        assertEquals(setOf("b2", "b3", "b4", "b9"), rows.oldFavourites.map { it.videoId }.toSet())
    }

    @Test
    fun `the window is thirty days with today in it`() {
        assertEquals(4, rows(*many("a", 3, daysAgo = 29)).onRepeat.size)
        assertTrue(rows(*many("a", 3, daysAgo = 30)).onRepeat.isEmpty())
    }

    @Test
    fun `months without daily counts go by their last play`() {
        val old = (1..4).map { track("c$it", 8, daysAgo = 100, perDay = false) }
        assertEquals(4, heavyRotationOf(old, today, ZoneOffset.UTC).oldFavourites.size)
    }

    @Test
    fun `too few songs, files and podcasts make no row`() {
        assertEquals(HeavyRotation(), rows(track("a", 9, 1), track("b", 9, 1), track("c", 9, 1)))
        val unplayable = (1..5).map { track("content://media/$it", 9, 1) } + (1..5).map { track("p$it", 9, 1).copy(podcast = true) }
        assertEquals(HeavyRotation(), heavyRotationOf(unplayable, today, ZoneOffset.UTC))
    }
}
