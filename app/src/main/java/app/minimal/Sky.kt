package app.minimal

import kotlin.math.max
import kotlin.random.Random

/** The Space theme's sky, measured in dots of the pixel font. Free of Android classes so it can be tested on a computer. */
object Sky {
    /** One star for roughly this many dots of sky. Higher means emptier. */
    private const val DOTS_PER_STAR = 5000
    private const val TWINKLE_STEP = 150L

    /** How far a shooting star flies, how long its tail is, and how many milliseconds it is visible. */
    private const val FLIGHT = 150
    private const val TAIL = 48
    private const val TAIL_GAP = 4
    const val FLIGHT_TIME = 900L

    data class Dot(val x: Int, val y: Int)

    data class Star(val x: Int, val y: Int, val bright: Boolean, val period: Long, val offset: Long)

    /** Flies sideways by [direction] (1 or -1) and down at half that speed. */
    data class ShootingStar(val x: Int, val y: Int, val direction: Int)

    /** The same [seed] always gives the same sky, so the stars stay put when moving between screens. */
    fun stars(width: Int, height: Int, seed: Int): List<Star> {
        if (width <= 0 || height <= 0) return emptyList()
        val random = Random(seed)
        return List(width * height / DOTS_PER_STAR) {
            val period = random.nextLong(3000, 11_000)
            Star(random.nextInt(width), random.nextInt(height), random.nextInt(5) == 0, period, random.nextLong(period))
        }
    }

    /** How far a star's arms reach at [time]: 0 is a single dot, and -1 means that it is out for a moment. */
    fun reach(star: Star, time: Long): Int {
        val step = (time + star.offset) % star.period / TWINKLE_STEP
        return when {
            star.bright -> if (step == 1L) 2 else if (step == 3L) 0 else 1
            else -> if (step < 2) -1 else 0
        }
    }

    fun shootingStar(width: Int, height: Int, random: Random): ShootingStar {
        val x = random.nextInt(max(width, 1))
        // Towards the far side, so that it doesn't leave the screen at once.
        return ShootingStar(x, random.nextInt(max(height / 2, 1)), if (x < width / 2) 1 else -1)
    }

    /** The dots to draw after [elapsed] milliseconds. The tail thins out instead of turning grey. */
    fun dots(star: ShootingStar, elapsed: Long): List<Dot> {
        if (elapsed !in 0 until FLIGHT_TIME) return emptyList()
        val head = ((FLIGHT + TAIL - TAIL_GAP) * elapsed / FLIGHT_TIME).toInt()
        return (0 until TAIL)
            .filter { it < TAIL / 3 || it % (if (it < TAIL * 2 / 3) 2 else TAIL_GAP) == 0 }
            .map { head - it }
            .filter { it in 0..FLIGHT }
            .map { Dot(star.x + star.direction * it, star.y + it / 2) }
    }
}
