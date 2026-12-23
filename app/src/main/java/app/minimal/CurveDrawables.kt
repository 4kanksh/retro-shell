package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup

private fun stroke(color: Int, thick: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    style = Paint.Style.STROKE
    strokeWidth = thick.toFloat()
}

/** The CRT theme's background: a dark green grid on black that bulges like an old monitor. */
class CurvedGrid(thick: Int, private val cell: Int) : Drawable() {
    private val paint = stroke(0xFF0E5A33.toInt(), thick)
    private val path = Path()

    override fun onBoundsChange(bounds: Rect) {
        path.reset()
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        // One line past each edge, because the outer lines bend into view.
        val rows = (height / 2 / cell).toInt() + 1
        for (row in -rows..rows) {
            val y = height / 2 + row * cell
            path.moveTo(0f, y)
            path.quadTo(width / 2, y - Curve.rise(y, width, height), width, y)
        }
        val columns = (width / 2 / cell).toInt() + 1
        for (column in -columns..columns) {
            val x = width / 2 + column * cell
            path.moveTo(x, 0f)
            path.quadTo(x + column * cell * 0.16f, height / 2, x, height)
        }
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** A line across the screen that follows the grid. */
@SuppressLint("ViewConstructor")
class CurvedLine(context: Context, color: Int, private val thick: Int) : View(context) {
    private val paint = stroke(color, thick)
    private val path = Path()

    /** Where the line is on the screen. Set by [follow]. */
    private var rise = 0f

    fun follow(y: Float, screenWidth: Int, screenHeight: Int) {
        val wanted = Curve.rise(y, screenWidth.toFloat(), screenHeight.toFloat())
        if (wanted == rise) return
        rise = wanted
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val y = height - thick.toFloat()
        path.reset()
        path.moveTo(0f, y)
        path.quadTo(width / 2f, y - rise, width.toFloat(), y)
        canvas.drawPath(path, paint)
    }
}

/** The middle of [view] on this screen, as if nothing were tilted. */
fun ViewGroup.middleOf(view: View): Float {
    val place = Rect(0, 0, view.width, view.height)
    offsetDescendantRectToMyCoords(view, place)
    return place.exactCenterY()
}
