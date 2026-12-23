package app.minimal

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Shown once, when the app is first opened. The gestures can't be seen anywhere, so the user tries each one here. */
class TutorialActivity : BaseActivity() {
    private enum class Gesture { SWIPE_UP, HOLD_APP, HOLD_EMPTY }

    private enum class Page(val title: Int, val body: Int, val gesture: Gesture? = null, val hint: Int = 0) {
        WELCOME(R.string.tutorial_welcome, R.string.tutorial_welcome_body),
        ALL_APPS(R.string.tutorial_apps, R.string.tutorial_apps_body, Gesture.SWIPE_UP, R.string.tutorial_apps_try),
        HOLD_APP(R.string.tutorial_hold, R.string.tutorial_hold_body, Gesture.HOLD_APP, R.string.tutorial_hold_try),
        PAUSE(R.string.tutorial_pause, R.string.tutorial_pause_body),
        SETTINGS(R.string.settings, R.string.tutorial_settings_body, Gesture.HOLD_EMPTY, R.string.tutorial_settings_try),
        HOME_APP(R.string.tutorial_home, R.string.tutorial_home_body),
    }

    private lateinit var root: FrameLayout
    private lateinit var hint: TextView
    private var page = Page.WELCOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        show(root)
        go(Page.entries[savedInstanceState?.getInt(PAGE) ?: 0])
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page.ordinal)
    }

    @Deprecated("Replaced by a newer back API, but still called for apps that target Android 15")
    @SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() {
        if (page == Page.WELCOME) end() else go(Page.entries[page.ordinal - 1])
    }

    @Deprecated("Replaced by a newer result API that needs an extra library")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (isHomeApp()) end()
    }

    private fun isHomeApp() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    private fun go(to: Page) {
        page = to
        // Becoming the home app can restart the app, and the tutorial must not start over then.
        if (to == Page.entries.last()) prefs.needsTutorial = false
        root.removeAllViews()
        root.addView(build(to))
    }

    private fun next() = if (page == Page.entries.last()) end() else go(Page.entries[page.ordinal + 1])

    private fun end() {
        prefs.needsTutorial = false
        finish()
    }

    /** Says that the gesture worked, and moves on after a moment. */
    private fun practised() {
        val from = page
        hint.text = getString(R.string.tutorial_done)
        root.postDelayed({ if (!isDestroyed && page == from) next() }, 800)
    }

    private fun build(page: Page): View {
        val counter = ui.text(getString(R.string.tutorial_page, page.ordinal + 1, Page.entries.size))
        val title = ui.text(getString(page.title), Ui.TITLE).apply { setPadding(0, ui.dp(24), 0, ui.dp(16)) }
        hint = ui.text(if (page.hint == 0) "" else getString(page.hint)).apply { setPadding(0, ui.dp(24), 0, ui.dp(16)) }
        val text = ui.column(counter, title, ui.text(getString(page.body)), hint)
            .apply { setPadding(ui.dp(8), 0, ui.dp(8), 0) }
        val content = ui.column(text)
        if (page.gesture == Gesture.HOLD_APP) {
            content.addView(ui.row(getString(R.string.tutorial_example)).apply {
                setOnLongClickListener {
                    practised()
                    true
                }
            })
        }
        // The text gets the space that is left, so the buttons stay on screen however large the phone's text is.
        // A page with a gesture doesn't scroll, because scrolling would take the gesture away.
        val area = if (page.gesture == null) {
            ScrollView(this).apply {
                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
            }
        } else {
            FrameLayout(this)
        }
        area.addView(content)
        val screen = ui.column(
            area.apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f) },
            *buttons(page).toTypedArray(),
        ).apply { setPadding(ui.dp(24), ui.dp(48), ui.dp(24), ui.dp(40)) }
        return SwipeLayout(this, onSwipeUp = if (page.gesture == Gesture.SWIPE_UP) ::practised else null).apply {
            addView(screen)
            if (page.gesture == Gesture.HOLD_EMPTY) {
                setOnLongClickListener {
                    practised()
                    true
                }
            }
        }
    }

    /** Every page can be passed with a button, for people who can't make the gesture or who use a screen reader. */
    private fun buttons(page: Page): List<View> = when {
        page != Page.HOME_APP -> listOf(
            ui.button(getString(if (page == Page.WELCOME) R.string.tutorial_start else R.string.tutorial_next)) { next() },
            ui.button(getString(R.string.tutorial_skip)) { end() },
        )
        isHomeApp() -> listOf(ui.button(getString(R.string.tutorial_finish)) { end() })
        else -> listOf(
            ui.button(getString(R.string.set_home_app)) { if (!askToBeHomeApp()) ui.message(getString(R.string.cannot_open)) },
            ui.button(getString(R.string.tutorial_not_now)) { end() },
        )
    }

    private companion object {
        const val PAGE = "page"
    }
}
