package app.minimal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** The last 7 days: all apps together, or a single app when started with [forApp]. */
class ScreenTimeActivity : BaseActivity() {
    override val isSettings get() = true

    private lateinit var rows: LinearLayout
    private lateinit var usage: UsageRepository
    private val loader = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usage = UsageRepository(this)
        rows = ui.column().apply { setPadding(ui.dp(24), ui.dp(32), ui.dp(24), ui.dp(24)) }
        show(ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(rows)
        })
    }

    override fun onResume() {
        super.onResume()
        if (!usage.hasAccess()) return askForAccess()
        loader.execute {
            val installed = AppRepository(this).load()
            val days = usage.perDay(OpenLog.DAYS)
            runOnUiThread { if (!isDestroyed) render(installed, days) }
        }
    }

    override fun onDestroy() {
        loader.shutdownNow()
        super.onDestroy()
    }

    private fun askForAccess() {
        rows.removeAllViews()
        addTitle(getString(R.string.screen_time))
        addText(getString(R.string.usage_explanation))
        rows.addView(ui.button(getString(R.string.allow_usage)) {
            if (!usage.openAccessSettings()) ui.message(getString(R.string.cannot_open))
        })
    }

    private fun render(installed: List<AppEntry>, days: List<Map<String, Long>>) {
        rows.removeAllViews()
        val packageName = intent.getStringExtra(PACKAGE)
        if (packageName != null) {
            addTitle(intent.getStringExtra(NAME).orEmpty())
            addDays(days.map { it[packageName] ?: 0 })
            addReasons(packageName)
            return
        }
        addTitle(getString(R.string.screen_time))
        val names = installed.groupBy { it.packageName }.mapValues { (_, apps) ->
            apps.first().let { prefs.customName(it.key) ?: it.label }
        }
        addDays(days.map { UsageLogic.total(it, names.keys) })
        addText(getString(R.string.by_app))
        names.keys
            .associateWith { name -> days.sumOf { it[name] ?: 0 } }
            .filterValues { it >= 60_000 }
            .entries.sortedByDescending { it.value }
            .forEach { (app, time) ->
                val name = names.getValue(app)
                rows.addView(ui.pair(name, ui.duration(time)).apply {
                    setOnClickListener { startActivity(forApp(this@ScreenTimeActivity, app, name)) }
                })
            }
    }

    /** One bar per day. The longest day fills the width. */
    private fun addDays(times: List<Long>) {
        val longest = times.max().coerceAtLeast(1)
        val today = LocalDate.now()
        val format = DateTimeFormatter.ofPattern("EEE")
        times.forEachIndexed { index, time ->
            val day = today.minusDays((times.size - 1 - index).toLong())
            rows.addView(ui.bar(format.format(day), time.toFloat() / longest, ui.duration(time)))
        }
    }

    private fun addReasons(packageName: String) {
        val reasons = OpenLog(this).reasons(packageName)
        if (reasons.isEmpty()) return
        addText(getString(R.string.reasons_title))
        reasons.forEach { (reason, count) -> rows.addView(ui.pair(getString(reason.label), count.toString())) }
    }

    private fun addTitle(title: String) = rows.addView(ui.text(title, Ui.TITLE).apply {
        setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(24))
    })

    private fun addText(text: String) = rows.addView(ui.text(text).apply {
        setPadding(ui.dp(8), ui.dp(24), ui.dp(8), ui.dp(16))
    })

    companion object {
        private const val PACKAGE = "package"
        private const val NAME = "name"

        private fun forApp(context: Context, packageName: String, name: String) =
            Intent(context, ScreenTimeActivity::class.java).putExtra(PACKAGE, packageName).putExtra(NAME, name)
    }
}
