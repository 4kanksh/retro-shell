package app.minimal

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A cassette made of square dots, without its texts and keys. The tape moves from the left reel to the right one while the
 * song plays, so the left one gets thinner and the right one thicker.
 */
object Cassette {
    const val WIDTH = 160
    const val HEIGHT = 114

    /** The rows with the reels and the times, which a home screen without room for them leaves out. */
    val WINDOW = 36..76

    enum class Shade { NONE, SHELL, EDGE, LABEL, BAND, TAPE, INSIDE, HUB, MARK }

    private const val LEFT = 52
    private const val RIGHT = 107
    private const val MIDDLE = 53
    private const val FULL = 24.0
    private const val EMPTY = 9.0
    private const val SPEED = 32.5

    /** The radius of each reel. The two together always hold the same amount of tape. */
    fun tapes(progress: Float): Pair<Double, Double> {
        val whole = FULL * FULL + EMPTY * EMPTY
        val left = sqrt(FULL * FULL - (FULL * FULL - EMPTY * EMPTY) * progress.coerceIn(0f, 1f))
        return left to sqrt(whole - left * left)
    }

    /** How far each reel turns in [seconds], in whole turns. As on a real tape, the reel with less tape turns faster. */
    fun turns(progress: Float, seconds: Double): Pair<Double, Double> {
        val (left, right) = tapes(progress)
        return seconds * SPEED / (2 * PI * left) to seconds * SPEED / (2 * PI * right)
    }

    /** All dots, row by row. [left] and [right] say how far the reels have turned. */
    fun draw(progress: Float, left: Double, right: Double): Array<Shade> {
        val dots = still.copyOf()
        val (leftTape, rightTape) = tapes(progress)
        dots.reel(LEFT, leftTape, left)
        dots.reel(RIGHT, rightTape, right)
        return dots
    }

    /** Everything that never moves. */
    private val still: Array<Shade> by lazy {
        Array(WIDTH * HEIGHT) { Shade.NONE }.apply {
            box(0, 0, WIDTH - 1, HEIGHT - 1, 4, Shade.EDGE)
            box(1, 1, WIDTH - 2, HEIGHT - 2, 4, Shade.SHELL)
            for (x in listOf(4, WIDTH - 6)) for (y in listOf(4, HEIGHT - 6)) box(x, y, x + 1, y + 1, 0, Shade.MARK)
            // The paper label, with two lines to write on.
            box(9, 6, 150, 82, 6, Shade.LABEL)
            box(12, 21, 147, 21, 0, Shade.BAND)
            box(12, 33, 147, 33, 0, Shade.BAND)
            box(9, 36, 150, 70, 0, Shade.BAND)
            pill(31, 36, 128, 70, Shade.LABEL)
            pill(32, 37, 127, 69, Shade.SHELL)
            pill(34, 39, 125, 67, Shade.INSIDE)
            // The raised part at the bottom, which holds the keys.
            area(24, 85, 135, 113) { x, y ->
                val slope = ((113 - y) / 4.0).roundToInt()
                if (y == 85) x in 31..128 else x == 24 + slope || x == 135 - slope
            }
            for (centre in listOf(15, 144)) area(centre - 3, 96, centre + 3, 102) { x, y -> distance(x - centre, y - 99) <= 2.6 }
        }
    }

    private fun distance(x: Int, y: Int) = hypot(x.toDouble(), y.toDouble())

    private fun Array<Shade>.area(
        left: Int, top: Int, right: Int, bottom: Int, shade: Shade = Shade.MARK, isInside: (Int, Int) -> Boolean,
    ) {
        for (y in top..bottom) for (x in left..right) if (isInside(x, y)) this[y * WIDTH + x] = shade
    }

    /** [cut] is how much is missing from each corner. */
    private fun Array<Shade>.box(left: Int, top: Int, right: Int, bottom: Int, cut: Int, shade: Shade) =
        area(left, top, right, bottom, shade) { x, y -> minOf(x - left, right - x) + minOf(y - top, bottom - y) >= cut }

    private fun Array<Shade>.pill(left: Int, top: Int, right: Int, bottom: Int, shade: Shade) {
        val radius = (bottom - top) / 2
        area(left, top, right, bottom, shade) { x, y ->
            distance(x - x.coerceIn(left + radius, right - radius), y - top - radius) <= radius + 0.2
        }
    }

    private fun Array<Shade>.reel(centre: Int, tape: Double, turned: Double) {
        fun isInWindow(x: Int, y: Int) = distance(x - x.coerceIn(48, 111), y - MIDDLE) <= 14.2
        area(34, 39, 125, 67, Shade.TAPE) { x, y -> isInWindow(x, y) && distance(x - centre, y - MIDDLE) <= tape }
        area(34, 39, 125, 67, Shade.HUB) { x, y ->
            val distance = distance(x - centre, y - MIDDLE)
            isInWindow(x, y) && distance <= tape && distance > tape - 1
        }
        area(centre - 9, MIDDLE - 9, centre + 9, MIDDLE + 9, Shade.HUB) { x, y -> distance(x - centre, y - MIDDLE) <= 8.4 }
        area(centre - 7, MIDDLE - 7, centre + 7, MIDDLE + 7, Shade.INSIDE) { x, y -> distance(x - centre, y - MIDDLE) <= 6.4 }
        repeat(TEETH) { tooth ->
            val angle = 2 * PI * (tooth.toDouble() / TEETH - turned)
            val isSteep = abs(sin(angle)) > 0.7
            for (step in 0..6) {
                val distance = 3.6 + step / 2.0
                val x = (centre + cos(angle) * distance).roundToInt()
                val y = (MIDDLE + sin(angle) * distance).roundToInt()
                this[y * WIDTH + x] = Shade.HUB
                // Thicker where a tooth meets the hub.
                if (distance > 4.5) this[(if (isSteep) y else y + 1) * WIDTH + if (isSteep) x + 1 else x] = Shade.HUB
            }
        }
    }

    private const val TEETH = 6
}

/** The three keys inside the cassette. [left] and [right] are the columns that can be tapped, which are more than the key itself. */
enum class TapeKey(val left: Int, val right: Int, val face: Int, val top: Int, val height: Int) {
    PREVIOUS(24, 66, 38, 91, 17),
    PLAY(66, 94, 66, 89, 21),
    NEXT(94, 136, 94, 91, 17);

    /** '#' is the edge, 'o' the face and '.' nothing. */
    val dots: List<String> by lazy {
        List(height) { y ->
            String(CharArray(WIDTH) { x ->
                when {
                    !covers(x, y) -> '.'
                    covers(x - 1, y) && covers(x + 1, y) && covers(x, y - 1) && covers(x, y + 1) -> 'o'
                    else -> '#'
                }
            })
        }
    }

    /** Only the outer ends are round. */
    private fun covers(x: Int, y: Int): Boolean {
        if (x !in 0 until WIDTH || y !in 0 until height) return false
        val radius = if (ordinal == 1) 3 else 6
        val across = maxOf(if (ordinal < 2) radius - x else 0, if (ordinal > 0) x - (WIDTH - 1 - radius) else 0, 0)
        val down = maxOf(radius - y, y - (height - 1 - radius), 0)
        return hypot(across.toDouble(), down.toDouble()) <= radius + 0.3
    }

    companion object {
        const val WIDTH = 28

        /** How far a key stands out, and how far it sinks. */
        const val DEPTH = 2

        /** The rows that can be tapped, down to the end of the cassette. */
        const val TOP = 86

        val PLAY_SYMBOL = listOf(1, 2, 3, 4, 5, 4, 3, 2, 1).map { "#".repeat(it).padEnd(5, '.') }
        val NEXT_SYMBOL = PLAY_SYMBOL.map { it + it }
        val PREVIOUS_SYMBOL = NEXT_SYMBOL.map { it.reversed() }
        val PAUSE_SYMBOL = List(9) { "###.###" }
    }
}

/** A name too long for the label slides to its end and back, with a rest at both ends. */
object Sliding {
    private const val REST = 25

    /** How far to move left by, from 0 to [extra]. Both are in dots, and one [frame] moves half a dot. */
    fun offset(extra: Float, frame: Int): Float {
        if (extra <= 0) return 0f
        val way = (extra * 2).toInt() + 1
        val step = frame % (2 * (way + REST))
        return when {
            step < REST -> 0f
            step < REST + way -> (step - REST) / 2f
            step < 2 * REST + way -> extra
            else -> extra - (step - 2 * REST - way) / 2f
        }.coerceIn(0f, extra)
    }
}
