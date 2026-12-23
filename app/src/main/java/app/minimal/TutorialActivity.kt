package app.minimal

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.view.View

/** One page, shown once when the app is first opened: the gestures can't be seen anywhere. */
class TutorialActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show(build())
    }

    @Deprecated("Replaced by a newer back API, but still called for apps that target Android 15")
    @SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() = end()

    @Deprecated("Replaced by a newer result API that needs an extra library")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (isHomeApp()) end()
    }

    private fun isHomeApp() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    private fun end() {
        prefs.needsTutorial = false
        finish()
    }

    private fun build(): View {
        val tips = listOf(
            Tip(R.string.tutorial_swipe, R.string.tutorial_swipe_result),
            Tip(R.string.tutorial_hold, R.string.tutorial_hold_result),
        )
        val podTips = listOf(
            Tip(R.string.tutorial_wheel, R.string.tutorial_wheel_result),
            Tip(R.string.tutorial_menu, R.string.tutorial_menu_result),
        )
        return tipPage(this, ui, R.string.tutorial_title, tips, podTips, buttons())
    }

    private fun buttons(): List<View> = if (isHomeApp()) {
        listOf(ui.button(getString(R.string.tutorial_finish)) { end() })
    } else {
        listOf(
            ui.button(getString(R.string.set_home_app)) {
                // Becoming the home app can restart the app, and the tutorial must not come back then.
                prefs.needsTutorial = false
                if (!askToBeHomeApp()) ui.message(getString(R.string.cannot_open))
            },
            ui.button(getString(R.string.tutorial_not_now)) { end() },
        )
    }
}
