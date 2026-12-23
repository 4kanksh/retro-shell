package app.minimal

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** What to do, and what it does. */
class Tip(val action: Int, val result: Int)

/** A page of tips. Those for the iPod come last, under a line that says so. */
fun tipPage(context: Context, ui: Ui, title: Int, tips: List<Tip>, podTips: List<Tip> = emptyList(), buttons: List<View> = emptyList()): View {
    val content = ui.column(ui.text(context.getString(title), Ui.TITLE)).apply { setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(24)) }
    fun add(tip: Tip) {
        content.addView(ui.text(context.getString(tip.action), Ui.ROW).apply { setPadding(0, ui.dp(24), 0, ui.dp(4)) })
        content.addView(ui.text(context.getString(tip.result)))
    }
    tips.forEach(::add)
    if (podTips.isNotEmpty()) {
        val quiet = ui.look.pod?.quiet ?: ui.look.foreground
        content.addView(View(context).apply { setBackgroundColor(quiet) }, LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(1)).apply {
            topMargin = ui.dp(32)
            bottomMargin = ui.dp(16)
        })
        content.addView(ui.text(context.getString(R.string.tips_pod)).apply { setTextColor(quiet) })
        podTips.forEach(::add)
    }
    // The text gets the space that is left, so the buttons stay on screen however large the phone's text is.
    val area = ScrollView(context).apply {
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        addView(content)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
    }
    val screen = ui.column(area, *buttons.toTypedArray()).apply { setPadding(ui.dp(24), ui.dp(40), ui.dp(24), ui.dp(24)) }
    // The outer view's own padding is for the phone's bars.
    return FrameLayout(context).apply { addView(screen) }
}

/** "How to use" in settings. */
class HelpActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tips = listOf(
            Tip(R.string.help_find, R.string.help_find_result),
            Tip(R.string.help_change, R.string.help_change_result),
            Tip(R.string.help_pause, R.string.help_pause_result),
            Tip(R.string.help_music, R.string.help_music_result),
        )
        val podTips = listOf(
            Tip(R.string.tutorial_wheel, R.string.help_wheel_result),
            Tip(R.string.help_button, R.string.help_button_result),
            Tip(R.string.tutorial_menu, R.string.help_menu_result),
        )
        show(tipPage(this, ui, R.string.how_to_use, tips, podTips))
    }
}

/** Shown once, when the iPod is first chosen: how the wheel works, and what the music player needs to show the song. */
class PodTipsActivity : BaseActivity() {
    private var asks = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs.knowsPod = true
        asks = MusicAccess.isMissing(this)
        val tips = listOf(
            Tip(R.string.tutorial_wheel, R.string.help_wheel_result),
            Tip(R.string.help_button, R.string.help_button_result),
            Tip(R.string.tutorial_menu, R.string.pod_tips_menu_result),
        )
        val access = Tip(R.string.pod_setup_title, R.string.pod_tips_access)
        val buttons = if (asks) {
            listOf(
                ui.button(getString(R.string.pod_setup)) { openMusicPermission(ui) },
                ui.button(getString(R.string.tutorial_not_now)) { finish() },
            )
        } else {
            listOf(ui.button(getString(R.string.tutorial_finish)) { finish() })
        }
        show(tipPage(this, ui, R.string.pod_tips_title, if (asks) tips + access else tips, buttons = buttons))
    }

    /** Back from the phone's settings with access: nothing is left to do here. */
    override fun onResume() {
        super.onResume()
        if (asks && !MusicAccess.isMissing(this)) finish()
    }
}
