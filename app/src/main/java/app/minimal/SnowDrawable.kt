package app.minimal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.roundToInt
import kotlin.random.Random

/** The Snow theme: falling pixel snowflakes, drawn with squares of [dot] pixels. */
class SnowDrawable(private val dot: Int) : Backdrop() {
    /** Nothing is smoothed, so that the flakes stay pure white. */
    private val paint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }
    private val upright = Snow.Shape.entries.map { shape -> picture(shape.dots.size) { x, y -> shape.dots[y][x] == '#' } }
    private val turned = Snow.Shape.entries.map { shape -> picture(shape.dots.size) { x, y -> shape.dots[x][y] == '#' } }

    private fun picture(size: Int, filled: (Int, Int) -> Boolean): Bitmap {
        val width = size * dot
        val pixels = IntArray(width * width) { if (filled(it % width / dot, it / width / dot)) Color.WHITE else 0 }
        return Bitmap.createBitmap(pixels, width, width, Bitmap.Config.ARGB_8888)
    }

    override fun step(now: Long): Long = 33

    override fun paint(canvas: Canvas, now: Long) {
        for (flake in flakes) {
            val place = Snow.place(flake, now) ?: continue
            val picture = (if (place.turned) turned else upright)[place.shape.ordinal]
            canvas.drawBitmap(
                picture,
                (place.x * bounds.width() - picture.width / 2f).roundToInt().toFloat(),
                (place.y * bounds.height() - picture.height / 2f).roundToInt().toFloat(),
                paint,
            )
        }
    }

    private companion object {
        /** Shared by all screens, so that the snow carries on when moving between them. */
        val flakes = Snow.flakes(Random)
    }
}
