package app.minimal

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityWindowInfo

/** A feature that needs the accessibility permission. */
enum class Control(val id: String, val label: Int) {
    SHORTS("shorts", R.string.block_shorts),
    REELS("reels", R.string.block_reels),
    LOCK("lock", R.string.double_tap_lock),
    SESSIONS("sessions", R.string.session_length),
}

/**
 * Leaves Shorts and Reels, turns the screen off, and brings the pause back when a session ends. It hears from an app only while
 * its short videos are blocked, and looks at which app is in front only when a session ends. Nothing is stored.
 */
class ControlService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val recheck = Runnable { leaveBlockedScreen() }
    private val sessions = mutableMapOf<String, Runnable>()
    private val exit = Exit()

    override fun onServiceConnected() {
        running = this
        update()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        running = null
        handler.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) = leaveBlockedScreen()

    private fun blocked(): List<ShortVideos> {
        val on = Prefs(this).controls
        return listOfNotNull(
            ShortVideos.SHORTS.takeIf { Control.SHORTS in on },
            ShortVideos.REELS.takeIf { Control.REELS in on },
        )
    }

    /** Listens only to the apps that something is blocked in. */
    private fun update() {
        val feeds = blocked()
        val packages = AppRepository(this).packages().filter { app -> feeds.any { it.isIn(app) } }
        serviceInfo = serviceInfo?.apply {
            eventTypes = if (packages.isEmpty()) {
                0
            } else {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            }
            packageNames = packages.toTypedArray()
        }
    }

    private fun leaveBlockedScreen() {
        val root = rootInActiveWindow ?: return
        val app = root.packageName?.toString() ?: return
        val feed = blocked().find { it.isIn(app) } ?: return
        val visible = feed.screens.any { screen ->
            root.findAccessibilityNodeInfosByViewId("$app:id/$screen").any { it.isVisibleToUser }
        }
        if (!visible) return
        when (exit.next(SystemClock.uptimeMillis())) {
            Exit.Step.WAIT -> Unit
            Exit.Step.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            Exit.Step.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        }
        // A screen that stays open may not send another event.
        handler.removeCallbacks(recheck)
        handler.postDelayed(recheck, Exit.SETTLE + 50)
    }

    private fun startSession(app: AppEntry, minutes: Int) {
        sessions.remove(app.packageName)?.let(handler::removeCallbacks)
        val end = Runnable { endSession(app) }
        sessions[app.packageName] = end
        handler.postDelayed(end, minutes * 60_000L)
    }

    /** Only an app that is in front gets the pause. One that was left already shows it when it is next opened. */
    private fun endSession(app: AppEntry) {
        if (rootInActiveWindow?.packageName == NOTIFICATION_PANEL) {
            sessions[app.packageName]?.let { handler.postDelayed(it, 2000) }
            return
        }
        sessions.remove(app.packageName)
        val inFront = windows.any {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPictureMode &&
                it.root?.packageName == app.packageName
        }
        if (inFront && Control.SESSIONS in Prefs(this).controls) {
            startActivity(PauseActivity.intent(this, app, timeUp = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    companion object {
        private const val NOTIFICATION_PANEL = "com.android.systemui"

        /** Set only while Android keeps the service connected, so it can't outlive it. */
        @SuppressLint("StaticFieldLeak")
        private var running: ControlService? = null

        fun isAllowed(context: Context): Boolean =
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.packageName == context.packageName }

        /** Call after a block is turned on or off, or when the installed apps change. */
        fun refresh() {
            running?.update()
        }

        fun lock() {
            running?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        fun startSession(app: AppEntry, minutes: Int) {
            running?.startSession(app, minutes)
        }

        fun openPermission(context: Context): Boolean =
            attempt { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }
}
