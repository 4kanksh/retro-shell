package app.minimal

import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.hypot

/** One iPod case. The [Look] has the colours of its screen. */
class Pod(
    /** The case from top to bottom. Behind clear plastic there is a circuit board instead. */
    val colours: IntArray,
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
    /** Null for the cases with a larger wheel, which leave the bars of the phone alone. */
    val body: Body? = null,
    /** Fine specks on the case and the middle button, like on metal. */
    val hasGrain: Boolean = body == null,
    /** How strong the specks on the middle button are. */
    val buttonGrain: Int = 50,
    /** The board behind clear plastic is in shades of grey. */
    val isGrey: Boolean = false,
    /** Lines around the edge of the case, and a shade along its left and right side. */
    val rims: List<Rim> = emptyList(),
    val sides: Int = 0,
    /** Around the screen. */
    val frame: Int = 0xFF050506.toInt(),
    /** A thin line in that frame. */
    val bevel: Int = 0,
    /** The middle button, as a part of the wheel, and a line around it. */
    val button: Float = Wheel.BUTTON,
    val ring: Int = 0,
    /** A light wheel has a dark edge and thin letters. */
    val hasLightWheel: Boolean = false,
    val display: Display = Display.PLAIN,
    /** The dark, middle and light colour of the cover, if they aren't the colours of the screen. */
    val cover: IntArray? = null,
    /** Covers keep their own colours, like on the real one. */
    val hasRealCovers: Boolean = false,
    /** The song and its artist, where they stand out. */
    val accent: Int = 0,
) {
    val isClear get() = body == Body.CLEAR

    /**
     * The shape of a case that is measured on the whole phone screen, in the units of [PodPlan].
     */
    enum class Body(val screenTop: Float, val glassBottom: Float, val wheel: Int, val wheelAboveBottom: Float) {
        CLEAR(34f, 474f, 300, 255f),
        SOLID(40f, 480f, 300, 255f),
    }

    /** What the screen looks like: plain, with the time in blocks like in a terminal, or like a window in the rain. */
    enum class Display { PLAIN, TERMINAL, RAIN }

    class Rim(val inset: Float, val thick: Float, val colour: Int)
}

/**
 * Where the parts of the iPod are, for a phone screen that is 432 wide and [height] high.
 * The drawings are made for one that is [LONG] high. The first [above] of it belong to the camera.
 */
class PodPlan(val body: Pod.Body, val height: Float, above: Float) {
    /** Of the black frame around the screen. Only that frame may be next to the camera. */
    val screenTop: Float

    /** The black glass in clear plastic. */
    val glassTop: Float
    val glassBottom: Float

    /** How much longer the part below the glass is than in the drawings. */
    val stretch: Float
    val wheelMiddle: Float

    init {
        val least = above - BEZEL
        screenTop = maxOf(least, body.screenTop)
        glassTop = screenTop - EDGE
        glassBottom = screenTop + SCREEN + EDGE
        stretch = (height - glassBottom) / (LONG - body.glassBottom)
        // On a very short phone with a large camera the wheel would touch the screen.
        wheelMiddle = maxOf(height - body.wheelAboveBottom * stretch, screenTop + SCREEN + 4 + body.wheel / 2)
    }

    companion object {
        const val LONG = 960f

        /** The height of the screen with its frame, and how thick that frame is. */
        const val SCREEN = 428
        const val BEZEL = 9
        private const val EDGE = 12
    }
}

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

/** Draws an album cover in the colours of a theme or in its own, with thin dark lines across it like on an old television. */
object ScreenLines {
    /**
     * [light] goes from 0 to 255, row by row. [tones] are the dark, middle and light colour, and every [band] rows have one line.
     * The result has a colour for each pixel.
     */
    fun draw(light: IntArray, width: Int, tones: IntArray, band: Int): IntArray {
        if (light.isEmpty()) return IntArray(0)
        val counts = IntArray(256)
        light.forEach { counts[it]++ }
        // Without the few darkest and lightest pixels, so that a speck doesn't decide about the whole picture.
        val few = light.size / 200
        val darkest = level(counts, few)
        val lightest = level(counts, light.size - 1 - few)
        // A dark cover uses all tones too, but an even area stays even.
        val isEven = lightest - darkest <= 40
        val colours = IntArray(256) {
            val value = if (isEven) it / 255f else (it - darkest) / (lightest - darkest).toFloat()
            between(tones, value.coerceIn(0f, 1f))
        }
        val bright = IntArray(256) { shade(colours[it], 1.08f) }
        val dark = IntArray(256) { shade(colours[it], 0.5f) }
        val brightRows = maxOf(1, band * 3 / 5)
        return IntArray(light.size) { (if (it / width % band < brightRows) bright else dark)[light[it]] }
    }

    /** The light of the pixel at [place], if all were sorted from dark to light. */
    private fun level(counts: IntArray, place: Int): Int {
        var passed = 0
        return counts.indices.first { passed += counts[it]; passed > place }
    }

    private fun between(tones: IntArray, value: Float): Int {
        val from = if (value < 0.5f) tones[0] else tones[1]
        val to = if (value < 0.5f) tones[1] else tones[2]
        val share = if (value < 0.5f) value * 2 else value * 2 - 1
        return parts { part(from, it) + (part(to, it) - part(from, it)) * share }
    }

    /** The same lines over the picture's own [colours]. They are lighter, because these colours are already less even. */
    fun draw(colours: IntArray, width: Int, band: Int): IntArray {
        val brightRows = maxOf(1, band * 3 / 5)
        return IntArray(colours.size) { shade(colours[it], if (it / width % band < brightRows) 1.08f else 0.62f) }
    }

    private fun shade(colour: Int, by: Float) = parts { part(colour, it) * by }

    private fun part(colour: Int, shift: Int) = colour shr shift and 0xFF

    private inline fun parts(value: (Int) -> Float): Int {
        var colour = 0xFF shl 24
        for (shift in 16 downTo 0 step 8) colour = colour or (value(shift).roundToInt().coerceIn(0, 255) shl shift)
        return colour
    }
}
