package app.minimal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** The Terminal theme: the thin dark lines of an old monitor, drawn over everything. One line of [thick] pixels every [period]. */
class ScanLines(thick: Int, period: Int) : Drawable() {
    private val paint = Paint().apply {
        val pixels = IntArray(period) { if (it < thick) Color.argb(150, 0, 0, 0) else 0 }
        val tile = Bitmap.createBitmap(pixels, 1, period, Bitmap.Config.ARGB_8888)
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun draw(canvas: Canvas) = canvas.drawRect(bounds, paint)
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** The Terminal theme: the block that blinks below the apps. It stays on when the phone's animations are off. */
class BlinkingCursor(color: Int) : Backdrop() {
    private val paint = Paint().apply { this.color = color }

    override fun step(now: Long): Long = BLINK - now % BLINK

    override fun paint(canvas: Canvas, now: Long) {
        if (now / BLINK % 2 == 0L) canvas.drawRect(bounds, paint)
    }

    private companion object {
        const val BLINK = 550L
    }
}
