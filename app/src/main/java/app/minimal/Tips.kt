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

/** Tips for one theme, under a line with its name. */
class Section(val title: Int, val tips: List<Tip>)

/** How the buttons of the iPod and the Walkman work. */
private fun podTips(menu: Int) = listOf(
    Tip(R.string.tutorial_wheel, R.string.help_wheel_result),
    Tip(R.string.help_button, R.string.help_button_result),
    Tip(R.string.tutorial_menu, menu),
)

private val walkmanTips = listOf(
    Tip(R.string.walkman_tips_arrows, R.string.walkman_tips_arrows_result),
    Tip(R.string.help_button, R.string.walkman_tips_middle_result),
    Tip(R.string.walkman_tips_back, R.string.walkman_tips_back_result),
    Tip(R.string.walkman_tips_option, R.string.walkman_tips_option_result),
)

/** A page of tips. Those for a single theme come last. */
fun tipPage(context: Context, ui: Ui, title: Int, tips: List<Tip>, sections: List<Section> = emptyList(), buttons: List<View> = emptyList()): View {
    val content = ui.column(ui.text(context.getString(title), Ui.TITLE)).apply { setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(24)) }
    fun add(tip: Tip) {
        content.addView(ui.text(context.getString(tip.action), Ui.ROW).apply { setPadding(0, ui.dp(24), 0, ui.dp(4)) })
        content.addView(ui.text(context.getString(tip.result)))
    }
    tips.forEach(::add)
    val quiet = ui.look.pod?.quiet ?: ui.look.walkman?.quiet ?: ui.look.foreground
    sections.forEach { section ->
        content.addView(View(context).apply { setBackgroundColor(quiet) }, LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(1)).apply {
            topMargin = ui.dp(32)
            bottomMargin = ui.dp(16)
        })
        content.addView(ui.text(context.getString(section.title)).apply { setTextColor(quiet) })
        section.tips.forEach(::add)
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
        val sections = listOf(
            Section(R.string.tips_pod, podTips(menu = R.string.help_menu_result)),
            Section(R.string.tips_walkman, walkmanTips),
        )
        show(tipPage(this, ui, R.string.how_to_use, tips, sections))
    }
}

/** Shown once, when the iPod or the Walkman is first chosen: how the buttons work, and what the music player needs to show the song. */
class PlayerTipsActivity : BaseActivity() {
    private var asks = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isWalkman = ui.look.walkman != null
        if (isWalkman) prefs.knowsWalkman = true else prefs.knowsPod = true
        asks = MusicAccess.isMissing(this)
        val tips = if (isWalkman) walkmanTips else podTips(menu = R.string.pod_tips_menu_result)
        val access = Tip(R.string.pod_setup_title, R.string.pod_tips_access)
        val buttons = if (asks) {
            listOf(
                ui.button(getString(R.string.pod_setup)) { openMusicPermission(ui) },
                ui.button(getString(R.string.tutorial_not_now)) { finish() },
            )
        } else {
            listOf(ui.button(getString(R.string.tutorial_finish)) { finish() })
        }
        val title = if (isWalkman) R.string.walkman_tips_title else R.string.pod_tips_title
        show(tipPage(this, ui, title, if (asks) tips + access else tips, buttons = buttons))
    }

    /** Back from the phone's settings with access: nothing is left to do here. */
    override fun onResume() {
        super.onResume()
        if (asks && !MusicAccess.isMissing(this)) finish()
    }
}
