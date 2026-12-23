package app.minimal

import app.minimal.Music.Playback
import app.minimal.Music.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTest {
    private val start = 1_000_000L
    private val song = Track("a", "Song", "Artist", length = 200_000, since = start)
    private val playing = Music().with(song).with(Playback(true, 0, start))

    @Test
    fun `no song is known until one plays`() {
        assertFalse(Music().isKnown(start))
        assertFalse(Music().with(song).isKnown(start))
        assertTrue(playing.isKnown(start))
    }

    @Test
    fun `the time runs while playing and stops on pause`() {
        assertEquals(60_000, playing.position(start + 60_000))
        val paused = playing.with(Playback(false, 60_000, start + 60_000))
        assertEquals(60_000, paused.position(start + 90_000))
        assertEquals(0.3f, paused.progress(start + 90_000), 0.001f)
        assertEquals(200_000, playing.position(start + 900_000))
    }

    @Test
    fun `a podcast at double speed ends twice as soon`() {
        val fast = Music().with(song).with(Playback(true, 0, start, speed = 2f))
        assertEquals(120_000, fast.position(start + 60_000))
        assertTrue(fast.isKnown(start + 120_000))
        assertFalse(fast.isKnown(start + 131_000))
    }

    @Test
    fun `the next song starts at zero and the same song keeps its place`() {
        val next = playing.with(song.copy(id = "b", title = "Next", since = start + 200_000))
        assertEquals(5_000, next.position(start + 205_000))
        assertTrue(next.isKnown(start + 390_000))
        assertEquals(60_000, playing.with(song.copy(since = start + 50_000)).position(start + 60_000))
    }

    @Test
    fun `an old message changes nothing`() {
        assertEquals(playing, playing.with(Playback(false, 0, start - 1)))
        assertEquals(playing, playing.with(song.copy(id = "old", since = start - 1)))
    }

    @Test
    fun `a paused song stays and it goes when Spotify falls silent`() {
        val paused = playing.with(Playback(false, 1_000, start + 1_000))
        assertTrue(paused.isKnown(start + 86_400_000))
        assertTrue(playing.isKnown(start + 210_000))
        assertFalse(playing.isKnown(start + 231_000))
    }

    @Test
    fun `length is understood in seconds and in milliseconds`() {
        assertEquals(245_000, Music.length(245))
        assertEquals(245_000, Music.length(245_000))
        assertEquals(0, Music.length(-1))
    }

    @Test
    fun `times are easy to read`() {
        assertEquals("0:05", Music.time(5_400))
        assertEquals("4:05", Music.time(245_000))
        assertEquals("1:02:03", Music.time(3_723_000))
    }

    @Test
    fun `the tape moves from left to right`() {
        fun tape(progress: Float, right: Boolean) = Cassette.draw(progress, 0.0, 0.0).sumOf { row ->
            (if (right) row.drop(62) else row.take(48)).count { it == 'o' }
        }
        assertTrue(tape(0f, right = false) > tape(1f, right = false))
        assertTrue(tape(0f, right = true) < tape(1f, right = true))
        for (progress in listOf(0f, 0.5f, 1f)) {
            val picture = Cassette.draw(progress, 0.1, 0.2)
            assertEquals(Cassette.HEIGHT, picture.size)
            assertTrue(picture.all { it.length == Cassette.WIDTH })
        }
    }

    @Test
    fun `the reels turn without a jump`() {
        assertNotEquals(Cassette.draw(0.5f, 0.0, 0.0), Cassette.draw(0.5f, 0.05, 0.05))
        assertEquals(Cassette.draw(0.5f, 0.0, 0.0), Cassette.draw(0.5f, 1.0, 1.0))
    }

    @Test
    fun `the reel with less tape turns faster`() {
        val (leftAtStart, rightAtStart) = Cassette.turns(0f, 1.0)
        val (leftAtEnd, rightAtEnd) = Cassette.turns(1f, 1.0)
        assertTrue(leftAtStart < rightAtStart)
        assertTrue(leftAtEnd > rightAtEnd)
    }

    @Test
    fun `the bars stay inside the radio`() = repeat(500) { frame ->
        val heights = Bars.heights(frame)
        assertEquals(Bars.COUNT, heights.size)
        assertTrue(heights.all { it in 1..Bars.HIGHEST })
    }
}
