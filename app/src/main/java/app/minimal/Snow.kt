package app.minimal

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** The Snow theme's snowfall. Free of Android classes so it can be tested on a computer. */
object Snow {
    private const val FLAKES = 56

    /** The share of the screen that the hardiest and the weakest flakes fall before they are gone. */
    private const val MELT_FIRST = 0.4f
    private const val MELT_LAST = 1.15f

    /** A melting flake stays in each smaller shape for this share of the screen. */
    private const val MELT_STEP = 0.025f

    /** From smallest to largest. A flake melts through all shapes below its own, because fading would turn it grey. */
    enum class Shape(vararg val dots: String) {
        DOT("#"),
        CROSS(".#.", "###", ".#."),
        SMALL("..#..", "#.#.#", ".###.", "#.#.#", "..#.."),
        MEDIUM("...#...", "#..#..#", ".#.#.#.", "..###..", ".#.#.#.", "#..#..#", "...#..."),
        LARGE(
            "....#.#....", ".....#.....", ".#..###..#.", "#.#..#..#.#", "...#.#.#...", "....###....",
            "...#.#.#...", "#.#..#..#.#", ".#..###..#.", ".....#.....", "....#.#....",
        ),
    }

    /** [depth] runs from 0 (far away: small and slow) to 1 (close: large and fast). Times are in milliseconds. */
    data class Flake(
        val shape: Shape,
        val depth: Float,
        val fallTime: Long,
        val offset: Long,
        val sway: Float,
        val swayTime: Long,
        val turnTime: Long,
        val seed: Int,
    )

    /** Where a flake is, as a share of the screen's width and height. Can lie just outside it. */
    data class Place(val x: Float, val y: Float, val shape: Shape, val turned: Boolean)

    /** Flakes from far to close, so that close ones are drawn on top. */
    fun flakes(random: Random): List<Flake> = List(FLAKES) {
        val depth = random.nextFloat()
        val fallTime = when {
            depth > 0.66f -> random.nextLong(15_000, 20_000)
            depth > 0.33f -> random.nextLong(22_000, 28_000)
            else -> random.nextLong(30_000, 38_000)
        }
        Flake(
            shape = Shape.entries[(depth * Shape.entries.size).toInt()],
            depth = depth,
            fallTime = fallTime,
            offset = random.nextLong(fallTime),
            sway = 0.02f + 0.04f * depth * random.nextFloat(),
            swayTime = random.nextLong(9_000, 16_000),
            turnTime = random.nextLong(1_500, 4_000),
            seed = random.nextInt(),
        )
    }.sortedBy { it.depth }

    /** Sideways push as a share of the width. Two slow waves, squared: mostly calm, with a gust now and then. */
    fun wind(time: Long): Float {
        val wave = 0.65f * wave(time, 24_000) + 0.35f * wave(time + 1_700, 8_000)
        return wave * abs(wave) * 0.1f
    }

    /** Null while the flake has melted and the next one hasn't started falling. */
    fun place(flake: Flake, time: Long): Place? {
        val clock = time + flake.offset
        val fall = clock / flake.fallTime
        // Starts above the screen. Every fall has its own column and melts at its own height.
        val y = (clock % flake.fallTime).toFloat() / flake.fallTime * (MELT_LAST + ABOVE) - ABOVE
        val chance = Random(flake.seed + fall)
        val column = chance.nextFloat()
        val meltAt = MELT_FIRST + (MELT_LAST - MELT_FIRST) * chance.nextFloat()
        val left = floor((meltAt - y) / MELT_STEP).toInt()
        if (left < 0) return null
        val x = column + flake.sway * wave(clock, flake.swayTime) + wind(time) * (0.3f + 0.7f * flake.depth)
        return Place(
            // A flake blown off one side comes back on the other, out of sight.
            x = (x + EDGE).mod(1 + 2 * EDGE) - EDGE,
            y = y,
            shape = Shape.entries[minOf(left, flake.shape.ordinal)],
            turned = clock / flake.turnTime % 2 == 1L,
        )
    }

    private fun wave(time: Long, length: Long) = sin(2 * PI * (time % length) / length).toFloat()

    private const val ABOVE = 0.05f
    private const val EDGE = 0.05f
}
