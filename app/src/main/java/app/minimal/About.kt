package app.minimal

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

private const val PROFILE = "https://github.com/4kanksh"

/** "About" in settings: why the app was made, and by whom. */
class AboutActivity : BaseActivity() {
    override val isSettings get() = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = ui.text(getString(R.string.about), Ui.TITLE).apply { setPadding(0, 0, 0, ui.dp(24)) }
        val message = listOf(R.string.about_time, R.string.about_fun, R.string.about_hope).map { line ->
            ui.text(getString(line)).apply {
                setPadding(0, 0, 0, ui.dp(20))
                setLineSpacing(ui.dp(4).toFloat(), 1f)
            }
        }
        // Without the word that test versions have behind the number.
        val version = BuildConfig.VERSION_NAME.substringBefore('-')
        val builtBy = credit(getString(R.string.about_built_by, version)).apply { setPadding(0, ui.dp(4), 0, ui.dp(4)) }
        val github = credit(getString(R.string.about_github)).apply {
            // Room below the line, so it is easy to tap.
            setPadding(0, 0, 0, ui.dp(24))
            setOnClickListener {
                if (!attempt { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PROFILE))) }) ui.message(getString(R.string.cannot_open))
            }
        }
        val content = ui.column(title, *message.toTypedArray(), builtBy, github).apply {
            setPadding(ui.dp(32), ui.dp(40), ui.dp(32), ui.dp(24))
        }
        show(ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(content)
        })
    }

    /** As large as the message, but in the phone's plain font and faded, the same in every theme. */
    private fun credit(value: String) = TextView(this).apply {
        text = value
        typeface = Typeface.SANS_SERIF
        setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.text("").textSize)
        setTextColor(ui.look.foreground and 0xFFFFFF or (0x8C shl 24))
    }
}
