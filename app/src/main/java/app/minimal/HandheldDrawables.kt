package app.minimal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

abstract class SimpleDrawable : Drawable() {
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** The faint lines between the dots of an old handheld screen, drawn over everything. */
class PixelGrid(color: Int, period: Int) : SimpleDrawable() {
    private val paint = Paint().apply {
        val faint = Color.argb(51, Color.red(color), Color.green(color), Color.blue(color))
        val pixels = IntArray(period * period) { if (it < period || it % period == 0) faint else 0 }
        val tile = Bitmap.createBitmap(pixels, period, period, Bitmap.Config.ARGB_8888)
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun draw(canvas: Canvas) = canvas.drawRect(bounds, paint)
}

/** A picture made of squares of [dot] pixels. It swaps colours together with the row that it belongs to. */
class PixelPicture(private val dots: List<String>, private val dot: Int, private val look: Look) : SimpleDrawable() {
    private val paint = Paint().apply { color = look.foreground }

    override fun getIntrinsicWidth() = dots.maxOf { it.length } * dot
    override fun getIntrinsicHeight() = dots.size * dot
    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val wanted = if (state.any { it in Ui.ACTIVE_STATES }) look.background else look.foreground
        if (wanted == paint.color) return false
        paint.color = wanted
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) = dots.forEachIndexed { y, row ->
        row.forEachIndexed { x, mark ->
            if (mark == '#') {
                val left = bounds.left + x * dot.toFloat()
                val top = bounds.top + y * dot.toFloat()
                canvas.drawRect(left, top, left + dot, top + dot, paint)
            }
        }
    }

    companion object {
        val ARROW = listOf("#....", "###..", "#####", "###..", "#....")
        val NO_ARROW = List(5) { "....." }
    }
}

/** Two thin frames, one inside the other, like a menu in an old game. */
class DoubleFrame(color: Int, private val thick: Int) : SimpleDrawable() {
    private val paint = Paint().apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = thick.toFloat()
    }

    override fun draw(canvas: Canvas) {
        for (step in 0..1) {
            val inset = thick / 2f + step * thick * 2
            canvas.drawRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset, paint)
        }
    }

    override fun getPadding(padding: Rect): Boolean {
        padding.set(thick * 4, thick * 4, thick * 4, thick * 4)
        return true
    }
}

/** The background of the handheld home screen: a landscape along the bottom, in the space that is left there. */
class LandscapeBackdrop(private val look: Look, private val shades: Shades) : SimpleDrawable() {
    private val paint = Paint().apply { isFilterBitmap = false }
    private val whole = picture(sky = true)
    private val hills = picture(sky = false)

    /** Where the free space starts. Null shows no landscape. */
    var freeFrom: Int? = null
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    private fun picture(sky: Boolean): Bitmap {
        val dots = Landscape.draw(night = Color.luminance(look.background) < 0.5f, sky = sky).flatten().map {
            when (it) {
                Landscape.Shade.NONE -> 0
                Landscape.Shade.BACKGROUND -> look.background
                Landscape.Shade.SOFT -> shades.soft
                Landscape.Shade.MIDDLE -> shades.middle
                Landscape.Shade.INK -> look.foreground
                Landscape.Shade.ACCENT -> shades.sun
            }
        }
        return Bitmap.createBitmap(dots.toIntArray(), Landscape.WIDTH, Landscape.HEIGHT, Bitmap.Config.ARGB_8888)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(look.background)
        val from = freeFrom ?: return
        val height = bounds.width() * Landscape.HEIGHT / Landscape.WIDTH
        val top = bounds.bottom - height
        canvas.save()
        canvas.clipRect(bounds.left, from, bounds.right, bounds.bottom)
        // Half a sun would look like a mistake, so the sky stays empty if it doesn't fit.
        canvas.drawBitmap(if (from <= top) whole else hills, null, Rect(bounds.left, top, bounds.right, bounds.bottom), paint)
        canvas.restore()
    }
}
