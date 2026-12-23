package app.minimal

import kotlin.math.atan2
import kotlin.math.hypot

/** The colours of one iPod case. The [Look] has the colours of its screen. */
class Pod(
    /** The case from top to bottom. Behind clear plastic there is a circuit board instead. */
    val top: Int,
    val bottom: Int,
    val isClear: Boolean,
    /** The wheel, its symbols and its middle button. */
    val wheelTop: Int,
    val wheelBottom: Int,
    val symbol: Int,
    val buttonTop: Int,
    val buttonBottom: Int,
    /** On the screen: quiet text and lines, the highlighted row, and the part of the song that has played. */
    val quiet: Int,
    val dim: Int,
    val progress: Int,
)

/** The wheel without any drawing. Places are given from its middle, where 1 is its edge. */
object Wheel {
    enum class Part { MENU, NEXT, PLAY, PREVIOUS, BUTTON }

    const val BUTTON = 0.35f

    /** Null outside the wheel. */
    fun part(x: Float, y: Float): Part? {
        val distance = hypot(x, y)
        return when {
            distance > 1 -> null
            distance <= BUTTON -> Part.BUTTON
            y < 0 && -y >= kotlin.math.abs(x) -> Part.MENU
            y > 0 && y >= kotlin.math.abs(x) -> Part.PLAY
            x > 0 -> Part.NEXT
            else -> Part.PREVIOUS
        }
    }

    /** Counts the steps while a finger turns the wheel. */
    class Turn(x: Float, y: Float) {
        private var last = degrees(x, y)
        private var rest = 0f
        var hasTurned = false
            private set

        /** How many steps were passed since the last call. Clockwise is positive. */
        fun moveTo(x: Float, y: Float): Int {
            // The middle has no direction.
            if (hypot(x, y) < 0.1f) return 0
            val now = degrees(x, y)
            var change = now - last
            if (change > 180) change -= 360
            if (change < -180) change += 360
            last = now
            rest += change
            val steps = (rest / STEP).toInt()
            rest -= steps * STEP
            if (steps != 0) hasTurned = true
            return steps
        }

        private fun degrees(x: Float, y: Float) = Math.toDegrees(atan2(y, x).toDouble()).toFloat()
    }

    private const val STEP = 22f
}

/** Turns an album cover into three tones of dots, like a picture on an old screen. */
object Dither {
    private val PATTERN = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    /** [light] goes from 0 to 255. The result has 0 for dark, 1 for middle and 2 for light. */
    fun tones(light: IntArray, width: Int): IntArray {
        val darkest = light.minOrNull() ?: return IntArray(0)
        // A dark cover uses all tones too, but an even area stays even.
        val range = (light.max() - darkest).takeIf { it > 40 }
        return IntArray(light.size) { at ->
            val value = if (range == null) light[at] / 255f else (light[at] - darkest) / range.toFloat()
            val threshold = (PATTERN[(at / width) % 4 * 4 + (at % width) % 4] + 0.5f) / 16
            (value * 2 + threshold).toInt().coerceIn(0, 2)
        }
    }
}
