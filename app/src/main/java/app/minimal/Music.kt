package app.minimal

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the music app last said about the song. All times are in milliseconds. */
data class Music(val track: Track? = null, val playback: Playback? = null) {
    data class Track(val id: String, val title: String, val artist: String, val length: Long, val since: Long)
    data class Playback(val playing: Boolean, val position: Long, val since: Long, val speed: Float = 1f)

    val isPlaying get() = playback?.playing == true

    fun with(new: Track): Music = when {
        track == null || (new.id != track.id && new.since >= track.since) -> copy(track = new)
        // The same song announced again is still where it was.
        else -> this
    }

    /** The phone repeats the last message to an app that starts listening, so an older one can come after a newer one. */
    fun with(new: Playback): Music = if (playback == null || new.since >= playback.since) copy(playback = new) else this

    fun position(now: Long): Long {
        val track = track ?: return 0
        val playback = playback ?: return 0
        val changed = track.since > playback.since
        val since = if (changed) track.since else playback.since
        val start = if (changed) 0 else playback.position
        val position = start + if (playback.playing) ((now - since).coerceAtLeast(0) * playback.speed).toLong() else 0
        return if (track.length > 0) position.coerceIn(0, track.length) else position.coerceAtLeast(0)
    }

    /** From 0 to 1. */
    fun progress(now: Long): Float = track?.length?.takeIf { it > 0 }?.let { position(now).toFloat() / it } ?: 0f

    /** A paused song stays. False without a song, or if the app stopped without saying so. */
    fun isKnown(now: Long): Boolean {
        val track = track ?: return false
        val playback = playback ?: return false
        if (!playback.playing) return true
        val quiet = now - maxOf(track.since, playback.since)
        val left = if (track.length > 0) track.length - (if (track.since > playback.since) 0 else playback.position) else UNKNOWN
        return quiet < left / playback.speed + GRACE
    }

    companion object {
        private const val GRACE = 30_000L
        private const val UNKNOWN = 3 * 3_600_000L

        /** Spotify's guide says seconds, but milliseconds are sent too. No song is shorter than 20 seconds in milliseconds. */
        fun length(value: Long): Long = if (value in 1 until 20_000) value * 1000 else value.coerceAtLeast(0)

        fun time(milliseconds: Long): String {
            val seconds = milliseconds / 1000
            val end = (seconds % 60).toString().padStart(2, '0')
            return if (seconds < 3600) "${seconds / 60}:$end" else "${seconds / 3600}:${(seconds / 60 % 60).toString().padStart(2, '0')}:$end"
        }
    }
}

/** The window of a cassette. The tape moves from the left reel to the right one while the song plays. */
object Cassette {
    const val WIDTH = 110
    const val HEIGHT = 29
    private const val HUB = 7.0
    private const val FULL = 13.0
    private const val EMPTY = 8.0
    private const val SPEED = 22.0
    private const val LEFT = 27
    private const val RIGHT = 82

    private fun tapes(progress: Float): Pair<Double, Double> {
        val done = progress.coerceIn(0f, 1f)
        return FULL - (FULL - EMPTY) * done to EMPTY + (FULL - EMPTY) * done
    }

    /** How far each reel turns in [seconds], in whole turns. As on a real tape, the reel with less tape turns faster. */
    fun turns(progress: Float, seconds: Double): Pair<Double, Double> {
        val (left, right) = tapes(progress)
        return seconds * SPEED / (2 * PI * left) to seconds * SPEED / (2 * PI * right)
    }

    /** '#' is the line colour, 'o' the tape and '.' nothing. [left] and [right] say how far the reels have turned. */
    fun draw(progress: Float, left: Double, right: Double): List<String> {
        val done = progress.coerceIn(0f, 1f)
        val (leftTape, rightTape) = tapes(progress)
        val middle = HEIGHT / 2
        fun reel(x: Int, y: Int, centre: Int, tape: Double, turned: Double): Char? {
            val dx = (x - centre).toDouble()
            val dy = (y - middle).toDouble()
            val distance = hypot(dx, dy)
            if (distance > maxOf(tape, HUB)) return null
            if (distance > HUB) return 'o'
            if (distance > HUB - 1.2) return '#'
            // Three teeth, a third of a turn apart.
            val turn = ((atan2(dy, dx) / (2 * PI) - turned) * 3).mod(1.0)
            return if (distance > 2.2 && abs(turn - 0.5) < 0.15) '#' else '.'
        }
        return List(HEIGHT) { y ->
            String(CharArray(WIDTH) { x ->
                val edge = x == 0 || y == 0 || x == WIDTH - 1 || y == HEIGHT - 1
                val label = x in 48..61 && y in 8..20
                when {
                    edge -> '#'
                    label -> if (x == 48 || x == 61 || y == 8 || y == 20) '#' else if (x < 49 + (12 * done).roundToInt()) 'o' else '.'
                    else -> reel(x, y, LEFT, leftTape, left) ?: reel(x, y, RIGHT, rightTape, right) ?: '.'
                }
            })
        }
    }
}

/** The bars of the radio. They only decorate: the app can't hear the music. */
object Bars {
    const val COUNT = 24
    const val HIGHEST = 7

    fun heights(frame: Int): List<Int> = List(COUNT) { bar ->
        val wave = sin(frame * 0.9 + bar * 1.7) + sin(frame * 0.53 + bar * 2.9)
        (1 + (wave + 2) / 4 * (HIGHEST - 1)).roundToInt()
    }
}
