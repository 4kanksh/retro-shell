package app.minimal

import android.app.Activity
import android.app.role.RoleManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
import android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS

/** Applies the chosen theme and keeps content clear of the system bars, camera cut-out and keyboard. */
abstract class BaseActivity : Activity() {
    protected lateinit var prefs: Prefs
    protected lateinit var ui: Ui

    /** Settings and the pages below it have long lines, so Cassette and Radio use a narrower font there. */
    protected open val isSettings get() = false

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        val look = prefs.look
        setTheme(look.style)
        super.onCreate(savedInstanceState)
        ui = Ui(this, look, isSettings)
        window.isNavigationBarContrastEnforced = false
    }

    override fun onResume() {
        super.onResume()
        if (prefs.look != ui.look) recreate()
    }

    /** Explains the accessibility permission before the phone's settings open. Nothing is turned on without this. */
    protected fun askForControl() = ui.menu(
        getString(R.string.control_title),
        listOf(MenuItem(getString(R.string.control_agree)) {
            if (!ControlService.openPermission(this)) ui.message(getString(R.string.cannot_open))
        }),
        body = getString(R.string.control_explanation),
    )

    /** Opens the phone's own question. False if it can't be opened. */
    protected fun askToBeHomeApp(): Boolean = attempt {
        val roles = getSystemService(RoleManager::class.java)
        @Suppress("DEPRECATION")
        startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 0)
    }

    /** Before Android 11, the bar stays visible after a swipe or a menu until it is hidden again. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideStatusBar()
    }

    protected fun show(content: View) {
        content.background = ui.backdrop()
        content.foreground = ui.overlay()
        // Before Android 11 the system keeps content clear of the bars and the keyboard by itself.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            content.setOnApplyWindowInsetsListener { view, insets ->
                // The space of the hidden status bar stays free, so nothing jumps when the bar comes and goes.
                val bars = insets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
                val keyboard = insets.getInsets(WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
                WindowInsets.CONSUMED
            }
        }
        setContentView(content)
        window.hideStatusBar()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val darkIcons = APPEARANCE_LIGHT_STATUS_BARS or APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (Color.luminance(ui.look.background) < 0.5f) 0 else darkIcons, darkIcons)
        }
    }
}

/** Hides the phone's own clock and icons. Swiping down from the top shows them for a moment. */
fun Window.hideStatusBar() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.statusBars())
        }
    } else {
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility = decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}
