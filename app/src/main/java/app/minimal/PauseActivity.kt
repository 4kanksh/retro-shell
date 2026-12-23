package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import java.util.concurrent.Executors

/** Shown before a distracting app opens: today's use, a question, and a countdown. */
class PauseActivity : BaseActivity() {
    private lateinit var app: AppEntry
    private lateinit var log: OpenLog
    private lateinit var todayText: TextView
    private lateinit var openButton: TextView
    private lateinit var reasonRows: Map<Reason, TextView>

    private val loader = Executors.newSingleThreadExecutor()
    private val tick = Runnable { showCountdown() }
    private var reason: Reason? = null
    private var minutes: Int? = null

    /** When the wait is over. Null until today's openings are known, because they decide how long it is. */
    private var readyAt: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = AppEntry(
            key = intent.getStringExtra(KEY) ?: return finish(),
            packageName = intent.getStringExtra(PACKAGE) ?: return finish(),
            label = intent.getStringExtra(NAME).orEmpty(),
        )
        log = OpenLog(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        show(build())
        loadToday()
    }

    /** Leaving ends the pause, so the wait can't be sat out somewhere else. */
    override fun onStop() {
        super.onStop()
        finish()
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(tick)
        loader.shutdownNow()
        super.onDestroy()
    }

    private fun build(): View {
        fun padded(text: TextView) = text.apply { setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8)) }
        todayText = padded(ui.text(""))
        reasonRows = Reason.entries.associateWith { choice ->
            ui.button(getString(choice.label)) {
                reason = choice
                reasonRows.forEach { (each, row) -> row.isSelected = each == choice }
                showCountdown()
            }
        }
        openButton = ui.row().apply { setOnClickListener { open() } }
        // Without the service nothing would happen at the end, so there is no point in asking.
        val asksLength = Control.SESSIONS in prefs.controls && ControlService.isAllowed(this)
        if (!asksLength) minutes = 0
        val content = ui.column(
            padded(ui.text(app.label, Ui.TITLE)),
            *listOfNotNull(if (timeUp()) padded(ui.text(getString(R.string.time_up))) else null).toTypedArray(),
            todayText,
            Space(this).apply { minimumHeight = ui.dp(24) },
            padded(ui.text(getString(R.string.why))),
            *reasonRows.values.toTypedArray(),
            *(if (asksLength) arrayOf(padded(ui.text(getString(R.string.how_long))), lengthChoices()) else emptyArray()),
            Space(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(32), 1f) },
            openButton,
            ui.button(getString(R.string.go_back)) { leave() },
        ).apply { setPadding(ui.dp(24), ui.dp(48), ui.dp(24), ui.dp(40)) }
        return ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(content)
        }
    }

    private fun lengthChoices(): View {
        val choices = LENGTHS.associateWith { length -> ui.button(getString(R.string.minutes, length)) {} }
        choices.forEach { (length, cell) ->
            cell.setOnClickListener {
                minutes = length
                choices.forEach { (each, other) -> other.isSelected = each == length }
                showCountdown()
            }
        }
        return LinearLayout(this).apply {
            choices.values.forEach {
                // The wide letters of the handheld themes need an equal share each, on two lines.
                if (ui.look.shades == null) addView(it) else addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
        }
    }

    private fun timeUp() = intent.getBooleanExtra(TIME_UP, false)

    /** After a session, the app is right behind this screen, so closing it isn't enough. */
    private fun leave() {
        if (timeUp()) startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    @Deprecated("Replaced by a newer back API, but still called for apps that target Android 15")
    @SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() = leave()

    private fun loadToday() {
        val counted = log.today(app.packageName)
        loader.execute {
            val usage = UsageRepository(this)
            // The wait must still work if the phone refuses to say how the app was used.
            val today = if (usage.hasAccess()) runCatching { usage.today(app.packageName) }.getOrNull() else null
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val opens = maxOf(counted, today?.first ?: 0)
                todayText.text = listOfNotNull(
                    if (opens == 0) getString(R.string.not_opened) else resources.getQuantityString(R.plurals.opened, opens, opens),
                    today?.second?.takeIf { it > 0 }?.let { getString(R.string.time_today, ui.duration(it)) },
                ).joinToString("\n")
                readyAt = SystemClock.elapsedRealtime() + UsageLogic.pauseSeconds(opens) * 1000L
                showCountdown()
            }
        }
    }

    private fun showCountdown() {
        val left = (readyAt ?: return) - SystemClock.elapsedRealtime()
        openButton.removeCallbacks(tick)
        openButton.isEnabled = left <= 0 && reason != null && minutes != null
        openButton.text = when {
            left > 0 -> ((left + 999) / 1000).toInt().let { resources.getQuantityString(R.plurals.wait, it, it) }
            reason == null -> getString(R.string.choose_reason)
            minutes == null -> getString(R.string.choose_length)
            else -> getString(R.string.open)
        }
        if (left > 0) openButton.postDelayed(tick, (left - 1) % 1000 + 1)
    }

    private fun open() {
        val chosen = reason ?: return
        val length = minutes ?: return
        if (AppRepository(this).open(app)) {
            log.add(app.packageName, chosen)
            if (length > 0) ControlService.startSession(app, length)
            finish()
        } else {
            ui.message(getString(R.string.cannot_open))
        }
    }

    companion object {
        private const val KEY = "key"
        private const val PACKAGE = "package"
        private const val NAME = "name"
        private const val TIME_UP = "time_up"
        private val LENGTHS = listOf(5, 10, 15, 30)

        /** With [timeUp] it is shown over the app, because the chosen minutes have passed. */
        fun intent(context: Context, app: AppEntry, timeUp: Boolean = false): Intent =
            Intent(context, PauseActivity::class.java)
                .putExtra(KEY, app.key).putExtra(PACKAGE, app.packageName).putExtra(NAME, app.name).putExtra(TIME_UP, timeUp)
    }
}
