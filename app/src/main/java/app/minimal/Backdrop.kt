package app.minimal

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.SystemClock

/**
 * A moving black background. It stops while its screen isn't visible, and stands still when the phone's animations are off,
 * which battery saver also does.
 */
abstract class Backdrop : Drawable() {
    private val next = Runnable { advance() }
    private var moving = false

    init {
        // A view only reports changes. Starting out hidden makes sure that the first one sets things in motion.
        setVisible(false, false)
    }

    /** The screen came into view. */
    protected open fun start(now: Long) = Unit

    /** Prepares the picture for [now] and returns how many milliseconds it stays the same. */
    protected abstract fun step(now: Long): Long

    protected abstract fun paint(canvas: Canvas, now: Long)

    final override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        unscheduleSelf(next)
        moving = visible && ValueAnimator.areAnimatorsEnabled()
        if (visible) start(now())
        if (moving) advance()
        return changed
    }

    private fun now() = if (moving) SystemClock.uptimeMillis() else 0

    private fun advance() {
        val now = now()
        val delay = step(now)
        invalidateSelf()
        scheduleSelf(next, now + delay)
    }

    final override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        paint(canvas, now())
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
