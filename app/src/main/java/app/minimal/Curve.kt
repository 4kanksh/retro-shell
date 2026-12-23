package app.minimal

import kotlin.math.atan

/** The bulging glass of the CRT theme. The grid and the text both use it, so that they always lean the same way. */
object Curve {
    /** How far a line at the very top rises in the middle of the screen, as a part of the screen's width. */
    private const val BULGE = 0.052f

    /** From 1 at the top of the screen through 0 in the middle to -1 at the bottom. */
    private fun height(y: Float, screen: Float): Float = if (screen <= 0) 0f else 1 - 2 * y / screen

    /** How far above [y] the control point is of a curve that crosses a screen of [width] by [screen] pixels. */
    fun rise(y: Float, width: Float, screen: Float): Float = 2 * BULGE * width * height(y, screen)

    /** The lean of text in the right half of the screen, in degrees. Text in the left half leans the opposite way. */
    fun degrees(y: Float, screen: Float): Float = Math.toDegrees(atan(2.0 * BULGE * height(y, screen))).toFloat()
}
