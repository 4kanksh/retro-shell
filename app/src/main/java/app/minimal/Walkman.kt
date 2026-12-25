package app.minimal

import kotlin.math.abs
import kotlin.math.hypot

/** A part of the player, in the units of [WalkmanPlan]. */
class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val middle get() = (left + right) / 2
    fun has(x: Float, y: Float) = x in left..right && y in top..bottom
}

class Round(val x: Float, val y: Float, val radius: Float) {
    fun has(x: Float, y: Float) = hypot(x - this.x, y - this.y) <= radius
}

/**
 * The two players. They are drawn after photos, so their parts are given where they are in the photo: [upperX] and [y] turn
 * those into units for the screen, [lowerX] and [y] for the buttons. The [Look] has the colours of their screen.
 */
enum class Walkman(
    val isSilver: Boolean,
    private val upperMiddle: Float,
    private val upperScale: Float,
    private val lowerMiddle: Float,
    private val lowerScale: Float,
    /** Heights in the photo, each followed by the height in units. In between it is a straight line. */
    private val heights: FloatArray,
    /** On the screen: quiet text, the highlighted row and thin lines. */
    val quiet: Int,
    val pick: Int,
    val rule: Int,
    val rowText: Float,
    val stripText: Float,
    val stripHeight: Float,
    val todayText: Float,
    val clockText: Float,
    val clockFormat: String,
) {
    SILVER(
        true, 307.5f, 0.794f, 306f, 0.757f, floatArrayOf(57f, 17f, 1357f, 1023.85f),
        quiet = 0xFFC3C5CE.toInt(), pick = 0xFF343A52.toInt(), rule = 0xFF3A3C4A.toInt(),
        rowText = 22f, stripText = 15.5f, stripHeight = 34f, todayText = 15f, clockText = 16.5f, clockFormat = "hh:mma",
    ),
    BLACK(
        false, 388f, 0.619f, 387f, 0.608f,
        floatArrayOf(18f, 0f, 70f, 49f, 767f, 540f, 830f, 585f, 851f, 599f, 1234f, 863f, 1271f, 892f, 1350f, 960f),
        quiet = 0xFFC9CAD0.toInt(), pick = 0xFF41434F.toInt(), rule = 0xFF3D3E46.toInt(),
        rowText = 20.5f, stripText = 14.5f, stripHeight = 32f, todayText = 14f, clockText = 14.5f, clockFormat = "h:mma",
    );

    enum class Key { UP, DOWN, LEFT, RIGHT, MIDDLE, BACK, OPTION }

    fun upperX(photo: Float) = MIDDLE + (photo - upperMiddle) * upperScale
    fun lowerX(photo: Float) = MIDDLE + (photo - lowerMiddle) * lowerScale

    fun y(photo: Float): Float {
        var i = 0
        while (i < heights.size - 4 && photo > heights[i + 2]) i += 2
        val share = (photo - heights[i]) / (heights[i + 2] - heights[i])
        return heights[i + 1] + share * (heights[i + 3] - heights[i + 1])
    }

    /** The black glass, and the lit part inside it. */
    val glass = if (isSilver) Area(upperX(75f), y(136f), upperX(540f), y(710f)) else Area(upperX(93f), y(70f), upperX(684f), y(767f))
    val screen = if (isSilver) Area(upperX(108f), y(172f), upperX(500f), y(675f)) else Area(upperX(133f), y(174f), upperX(635f), y(738f))

    /** The middle of the line with the time and the battery, and where the apps begin below it. */
    val header = y(if (isSilver) 186f else 196f)
    val listTop = if (isSilver) header + 14 else y(213f)
    val clockMiddle = if (isSilver) (upperX(260f) + upperX(347f)) / 2 else (upperX(353f) + upperX(421f)) / 2
    val rowHeight = (screen.bottom - stripHeight - listTop) / AppLogic.MAX_FAVOURITES

    val back = if (isSilver) Round(lowerX(152f), y(862f), 49f) else Round(lowerX(172f), y(916f), 42f)
    val option = if (isSilver) Round(lowerX(457f), y(862f), 49f) else Round(lowerX(596f), y(913f), 42f)
    val middle = if (isSilver) Round(MIDDLE, y(993f), 68f) else Round(lowerX(386f), y(1041f), 58f)
    val ring = if (isSilver) 157f else 124f

    /** How far the four arrows are from the middle. */
    val arrow = if (isSilver) 128f else 93f

    /** What is at this place, if it is a button. The words above BACK and OPTION belong to them. */
    fun key(x: Float, y: Float): Key? {
        fun isOn(button: Round) =
            button.has(x, y) || (abs(x - button.x) < 45 && y < button.y && y > maxOf(button.y - 88, glass.bottom + 8))
        if (isOn(back)) return Key.BACK
        if (isOn(option)) return Key.OPTION
        if (middle.has(x, y)) return Key.MIDDLE
        val dx = x - middle.x
        val dy = y - middle.y
        return when {
            hypot(dx, dy) > ring + 6 -> null
            abs(dx) > abs(dy) -> if (dx > 0) Key.RIGHT else Key.LEFT
            else -> if (dy > 0) Key.DOWN else Key.UP
        }
    }

    /** The part of a round button that sinks when it is pressed. It is inside the dark line around it. */
    fun cap(key: Key): Round = when (key) {
        Key.MIDDLE -> Round(middle.x, middle.y, if (isSilver) 64.8f else 54.4f)
        Key.BACK -> Round(back.x, back.y, if (isSilver) 36.8f else 38.8f)
        Key.OPTION -> Round(option.x, option.y, if (isSilver) 36.8f else 38.8f)
        else -> Round(middle.x, middle.y, if (isSilver) 146.4f else 119.2f)
    }

    /** The middle of a button, and how large it is for a screen reader. */
    fun place(key: Key): Round = when (key) {
        Key.UP -> Round(middle.x, middle.y - arrow, 24f)
        Key.DOWN -> Round(middle.x, middle.y + arrow, 24f)
        Key.LEFT -> Round(middle.x - arrow, middle.y, 24f)
        Key.RIGHT -> Round(middle.x + arrow, middle.y, 24f)
        Key.MIDDLE -> middle
        Key.BACK -> back
        Key.OPTION -> option
    }
}

private const val MIDDLE = WalkmanPlan.WIDTH / 2

/**
 * Where the player is on a phone screen of this size. It is drawn [WIDTH] wide and [HEIGHT] high, as large as fits, and its
 * case goes on to the edges of the phone. The first [above] pixels belong to the camera, which must not cover the name.
 */
class WalkmanPlan(width: Int, height: Int, above: Int) {
    val unit = minOf(width / WIDTH, height / HEIGHT, (height - above) / (HEIGHT - CLEAR))
    val left = (width - WIDTH * unit) / 2
    val top = maxOf((height - HEIGHT * unit) / 2, above - CLEAR * unit)

    companion object {
        const val WIDTH = 432f
        const val HEIGHT = 960f

        /** Nothing is written above this. */
        const val CLEAR = 42f
    }
}
