package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Notices vertical swipes anywhere inside it, including those that start on a row. [canSwipeDown] is checked when the finger
 * lands, so scrolling a list back to its top doesn't turn into a swipe halfway through. A touch that starts where [ignores] is true is
 * never a swipe.
 */
@SuppressLint("ViewConstructor")
class SwipeLayout(
    context: Context,
    private val onSwipeUp: (() -> Unit)? = null,
    private val onSwipeDown: (() -> Unit)? = null,
    private val canSwipeDown: () -> Boolean = { true },
    private val ignores: (Float, Float) -> Boolean = { _, _ -> false },
    private val onDoubleTap: () -> Unit = {},
) : FrameLayout(context) {
    private val distance = ViewConfiguration.get(context).scaledTouchSlop * 3
    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(event: MotionEvent): Boolean {
            onDoubleTap()
            return true
        }
    })
    private var startX = 0f
    private var startY = 0f
    private var downAllowed = false
    private var handled = false
    private var ignored = false

    /** A list asks for this as soon as it scrolls. Ignored, because a swipe on the list must still be noticed. */
    override fun requestDisallowInterceptTouchEvent(disallow: Boolean) = Unit

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = track(event)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Only empty spots arrive here: a tap on an app or the clock is handled by that view.
        taps.onTouchEvent(event)
        if (handled && event.actionMasked != MotionEvent.ACTION_DOWN) return true
        if (track(event)) {
            // Stops the press from also counting as a tap or a long press.
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.onTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        super.onTouchEvent(event)
        return true
    }

    private fun track(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                downAllowed = canSwipeDown()
                handled = false
                ignored = ignores(startX, startY)
            }
            MotionEvent.ACTION_MOVE -> if (!handled && !ignored) {
                val dx = event.x - startX
                val dy = event.y - startY
                if (abs(dy) > distance && abs(dy) > abs(dx) * 1.5f) {
                    val action = (if (dy < 0) onSwipeUp else onSwipeDown.takeIf { downAllowed }) ?: return false
                    handled = true
                    action()
                    return true
                }
            }
        }
        return false
    }
}
