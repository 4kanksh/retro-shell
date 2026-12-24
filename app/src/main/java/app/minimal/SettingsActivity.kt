package app.minimal

import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.concurrent.Executors

class SettingsActivity : BaseActivity() {
    override val isSettings get() = true
    private lateinit var rows: LinearLayout
    private val loader = Executors.newSingleThreadExecutor()
    private var installed: List<AppEntry> = emptyList()
    private var explainAfterRestart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rows = ui.column().apply {
            setPadding(ui.dp(24), ui.dp(32), ui.dp(24), ui.dp(24))
            // The same gesture that opens this screen from the home screen. Only around the list: a row is as wide as the list.
            setOnLongClickListener {
                finish()
                true
            }
        }
        show(ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(rows)
        })
        if (savedInstanceState?.getBoolean(EXPLAIN) == true) rows.post { if (!isFinishing) explainLook() }
        val repository = AppRepository(this)
        loader.execute {
            val loaded = repository.load()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                installed = loaded
                render()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        loader.shutdownNow()
        super.onDestroy()
    }

    private fun render() {
        val roles = getSystemService(RoleManager::class.java)
        val isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        val hidden = prefs.hidden.let { keys -> apps { it.key in keys } }
        val paused = prefs.paused.let { packages -> apps { it.packageName in packages } }
        rows.removeAllViews()
        rows.addView(ui.text(getString(R.string.settings), Ui.TITLE).apply {
            setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(24))
        })
        rows.addView(ui.button(getString(if (isHome) R.string.change_home_app else R.string.set_home_app)) {
            val opened = if (isHome) {
                attempt { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            } else {
                askToBeHomeApp()
            }
            if (!opened) ui.message(getString(R.string.cannot_open))
        })
        rows.addView(ui.button(getString(R.string.theme, themeName())) { chooseTheme() })
        rows.addView(ui.button(getString(R.string.paused_apps, paused.size)) { showPaused(paused) })
        if (BuildConfig.HAS_CONTROLS) {
            rows.addView(ui.button(getString(R.string.content_blocking)) { showContentBlocking() })
            listOf(Control.LOCK, Control.SESSIONS).forEach { control ->
                addSwitch(getString(control.label), control in prefs.controls) { toggle(control) }
            }
        }
        rows.addView(ui.button(getString(R.string.screen_time)) {
            startActivity(Intent(this, ScreenTimeActivity::class.java))
        })
        if (UsageRepository(this).hasAccess()) {
            addSwitch(getString(R.string.show_screen_time), prefs.showScreenTime) {
                prefs.showScreenTime = !prefs.showScreenTime
            }
        }
        // On the iPod and the Walkman the player is one of the two screens, so it is always there.
        if (ui.look.isPlayer && needsMusicAccess()) {
            rows.addView(ui.button(getString(R.string.music_widget, getString(R.string.music_not_set_up))) { askForMusic(ui) })
        }
        if (ui.look.shades != null) {
            rows.addView(ui.button(getString(R.string.music_widget, getString(musicLabel()))) { changeMusic() })
        }
        rows.addView(ui.button(getString(R.string.hidden_apps, hidden.size)) { showHidden(hidden) })
        rows.addView(ui.button(getString(R.string.how_to_use)) { startActivity(Intent(this, HelpActivity::class.java)) })
        rows.addView(ui.button(getString(R.string.about)) { startActivity(Intent(this, AboutActivity::class.java)) })
        rows.addView(ui.button(getString(R.string.font_license)) {
            val license = resources.openRawResource(R.raw.font_license).bufferedReader().use { it.readText() }
            ui.message(getString(R.string.font_license), license)
        })
    }

    private fun musicLabel(): Int {
        return if (!prefs.showMusic) R.string.off else if (needsMusicAccess()) R.string.music_not_set_up else R.string.on
    }

    private fun needsMusicAccess() = MusicAccess.isMissing(this)

    private fun changeMusic() {
        if (prefs.showMusic && needsMusicAccess()) return askForMusic(ui)
        prefs.showMusic = !prefs.showMusic
        render()
        if (prefs.showMusic) explainMusic()
    }

    /** After a new theme: the iPod and the Walkman explain their buttons the first time, the others what their player needs. */
    private fun explainLook() = if (ui.look.isPlayer) startActivity(Intent(this, PlayerTipsActivity::class.java)) else explainMusic()

    /** Says what the player still needs, if anything. */
    private fun explainMusic() {
        if (!MusicAccess.isAvailable(this)) {
            ui.message(getString(R.string.music_title), getString(R.string.music_help_spotify))
        } else if (needsMusicAccess()) {
            askForMusic(ui)
        }
    }

    private fun addSwitch(label: String, on: Boolean, change: () -> Unit) {
        rows.addView(ui.button(switchText(label, on)) {
            change()
            render()
        })
    }

    private fun switchText(label: String, on: Boolean) =
        getString(R.string.switch_row, label, getString(if (on) R.string.on else R.string.off))

    /** Comes back after each change, so that the new state is visible and both can be set in one go. */
    private fun showContentBlocking() = ui.menu(
        getString(R.string.content_blocking),
        listOf(Control.SHORTS, Control.REELS).map { control ->
            MenuItem(switchText(getString(control.label), control in prefs.controls)) {
                showContentBlocking(after = control)
            }
        },
        close = R.string.close,
    )

    private fun showContentBlocking(after: Control) {
        toggle(after)
        // The explanation of the permission comes first. The menu would cover it.
        if (after !in prefs.controls || ControlService.isAllowed(this)) showContentBlocking()
    }

    private fun toggle(control: Control) {
        val turnOn = control !in prefs.controls
        prefs.controls = if (turnOn) prefs.controls + control else prefs.controls - control
        ControlService.refresh()
        if (turnOn && !ControlService.isAllowed(this)) askForControl()
    }

    /** Night, Cassette, Radio, iPod and Walkman ask a second question. */
    private fun chooseTheme() = ui.menu(
        getString(R.string.theme_title),
        listOf(MenuItem(getString(R.string.theme_night)) { chooseNight() }) +
            Look.entries.filter { !it.isNight && it.shades == null && !it.isPlayer }.map(::lookItem) +
            MusicStyle.entries.map { style -> MenuItem(getString(style.label)) { chooseColour(style) } } +
            MenuItem(getString(R.string.theme_pod)) { choosePlayer(R.string.theme_pod) { it.pod != null } } +
            MenuItem(getString(R.string.theme_walkman)) { choosePlayer(R.string.theme_walkman) { it.walkman != null } },
    )

    private fun chooseNight() = ui.menu(getString(R.string.theme_night), Look.entries.filter { it.isNight }.map(::lookItem))

    private fun lookItem(look: Look) = MenuItem(getString(look.label)) {
        prefs.look = look
        // Choosing Stars again is a way to get a new sky.
        if (look == Look.SPACE) SkyDrawable.newSky()
        if (look != ui.look || look == Look.SPACE) recreate()
    }

    /** The second question for Cassette and Radio. Nothing changes until a colour is chosen. */
    private fun chooseColour(style: MusicStyle) = ui.menu(
        getString(R.string.colour_title, getString(style.label)),
        Look.entries.filter { it.shades != null }.map { look ->
            MenuItem(getString(look.label)) {
                prefs.musicStyle = style
                prefs.look = look
                if (look == ui.look) {
                    render()
                    if (prefs.showMusic) explainMusic()
                } else {
                    explainAfterRestart = prefs.showMusic
                    recreate()
                }
            }
        },
    )

    /** The second question for the iPod and the Walkman. Nothing changes until a case is chosen. */
    private fun choosePlayer(title: Int, belongs: (Look) -> Boolean) = ui.menu(
        getString(title),
        Look.entries.filter(belongs).map { look ->
            MenuItem(getString(look.label)) {
                if (look == ui.look) return@MenuItem
                prefs.look = look
                explainAfterRestart = if (look.walkman != null) !prefs.knowsWalkman else !prefs.knowsPod
                recreate()
            }
        },
    )

    private fun themeName(): String {
        val name = getString(ui.look.label)
        if (ui.look.isNight) return getString(R.string.theme_with_colour, getString(R.string.theme_night), name)
        if (ui.look.pod != null) return getString(R.string.theme_with_colour, getString(R.string.theme_pod), name)
        if (ui.look.walkman != null) return getString(R.string.theme_with_colour, getString(R.string.theme_walkman), name)
        return if (ui.look.shades == null) name else getString(R.string.theme_with_colour, getString(prefs.musicStyle.label), name)
    }

    /** A new colour starts this screen again, which would close the explanation of the music player. */
    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putBoolean(EXPLAIN, explainAfterRestart)
    }

    /** Only installed apps: an app that was uninstalled has nothing left to show. */
    private fun apps(wanted: (AppEntry) -> Boolean): List<AppEntry> {
        val apps = installed.filter(wanted).map { it.copy(customName = prefs.customName(it.key)) }
        return AppLogic.search(apps, emptySet(), "")
    }

    private fun showPaused(apps: List<AppEntry>) {
        if (apps.isEmpty()) return ui.message(getString(R.string.no_paused_apps))
        ui.menu(getString(R.string.paused_title), apps.map { app ->
            MenuItem(app.name) {
                prefs.paused -= app.packageName
                render()
            }
        })
    }

    private fun showHidden(apps: List<AppEntry>) {
        if (apps.isEmpty()) return ui.message(getString(R.string.no_hidden_apps))
        ui.menu(getString(R.string.hidden_title), apps.map { app ->
            MenuItem(app.name) {
                prefs.hidden -= app.key
                render()
            }
        })
    }

    private companion object {
        const val EXPLAIN = "explain_music"
    }
}
