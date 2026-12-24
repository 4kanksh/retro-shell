package app.minimal

import android.graphics.Canvas
import android.media.AudioManager
import android.view.View
import kotlin.math.abs

/** What the home screen does for the iPod and the Walkman. */
class PlayerActions(
    val open: (AppEntry) -> Unit,
    val options: (AppEntry) -> Unit,
    val openAllApps: () -> Unit,
    val openMusic: () -> Unit,
    val setUpMusic: () -> Unit,
    val openClock: () -> Unit,
    val openScreenTime: () -> Unit,
    val openSettings: () -> Unit,
)

/** A home screen that is an old music player. It takes the place of everything else on the home screen. */
interface PlayerHome {
    /** The view that fills the whole phone screen. Its padding keeps the player clear of the camera and the bar at the bottom. */
    var frame: View?

    /** True while the finger uses the buttons, so that this isn't taken for a swipe. */
    fun isInUse(x: Float, y: Float): Boolean

    fun showBattery(percent: Int, isCharging: Boolean, description: String)

    /** Null hides it. */
    fun showToday(value: CharSequence?, description: CharSequence? = null)
    fun showApps(new: List<AppEntry>)

    /** Call when the song has changed. */
    fun refresh()

    /** Call when the user comes home: with music on, the player is what they most likely want. */
    fun comeHome()
}

/** The case of a player, behind everything else on the phone screen. */
abstract class Case(private val screen: Int) : SimpleDrawable() {
    /** The app list is open. It has the colour of the screen. */
    var isCovered = false
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    final override fun draw(canvas: Canvas) = if (isCovered) canvas.drawColor(screen) else paint(canvas)

    protected abstract fun paint(canvas: Canvas)
}

/** Do not disturb can refuse this. */
fun AudioManager.changeVolume(steps: Int) {
    attempt {
        val direction = if (steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(abs(steps)) { adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0) }
    }
}

/** From 0 to 1. */
fun AudioManager.volume(): Float = getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / getStreamMaxVolume(AudioManager.STREAM_MUSIC)
