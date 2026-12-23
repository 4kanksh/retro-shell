package app.minimal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlin.random.Random

/** The Space theme: white stars, drawn with squares of [dot] pixels. */
class SkyDrawable(private val dot: Int) : Backdrop() {
    private val paint = Paint().apply { color = Color.WHITE }
    private var stars = emptyList<Sky.Star>()
    private var shooting: Sky.ShootingStar? = null

    /** When the current shooting star started, or when the next one will. */
    private var shootingAt = 0L

    override fun onBoundsChange(bounds: Rect) = placeStars()

    private fun placeStars() {
        stars = Sky.stars(bounds.width() / dot, bounds.height() / dot, seed)
    }

    override fun start(now: Long) {
        // The sky may have been replaced while another screen was open.
        placeStars()
        shooting = null
        shootingAt = now + Random.nextLong(2000, 6000)
    }

    override fun step(now: Long): Long {
        if (shooting != null && now >= shootingAt + Sky.FLIGHT_TIME) {
            shooting = null
            shootingAt = now + Random.nextLong(7_000, 20_000)
        } else if (shooting == null && now >= shootingAt) {
            shooting = Sky.shootingStar(bounds.width() / dot, bounds.height() / dot, Random)
            shootingAt = now
        }
        // Twinkling needs few frames. Only a shooting star needs smooth movement.
        return if (shooting == null) 150 else 16
    }

    override fun paint(canvas: Canvas, now: Long) {
        for (star in stars) {
            val reach = Sky.reach(star, now)
            if (reach < 0) continue
            square(canvas, star.x - reach, star.y, 2 * reach + 1, 1)
            square(canvas, star.x, star.y - reach, 1, 2 * reach + 1)
        }
        shooting?.let { star -> Sky.dots(star, now - shootingAt).forEach { square(canvas, it.x, it.y, 1, 1) } }
    }

    private fun square(canvas: Canvas, x: Int, y: Int, width: Int, height: Int) = canvas.drawRect(
        (x * dot).toFloat(), (y * dot).toFloat(), ((x + width) * dot).toFloat(), ((y + height) * dot).toFloat(), paint,
    )

    companion object {
        /** Shared by all screens, so that they show the same sky. */
        private var seed = Random.nextInt()

        /** Scatters the stars anew on every screen. */
        fun newSky() {
            seed = Random.nextInt()
        }
    }
}
