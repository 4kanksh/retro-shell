package app.minimal

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.provider.AlarmClock
import android.text.Editable
import android.text.TextWatcher
import android.text.method.ReplacementTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Space
import android.widget.TextClock
import android.widget.TextView
import java.util.concurrent.Executors

/** The home screen, with the list of all apps on top of it when the user swipes up. */
class HomeActivity : BaseActivity() {
    private lateinit var repository: AppRepository
    private lateinit var home: View
    private lateinit var battery: TextView
    private lateinit var screenTime: TextView
    private lateinit var usage: UsageRepository
    private lateinit var warning: TextView
    private lateinit var favouriteRows: LinearLayout
    private lateinit var searchRow: View

    /** Only in Cassette and Radio: the space below the apps. */
    private var landscapeSpace: View? = null
    private lateinit var drawerLine: View

    private lateinit var content: LinearLayout
    private lateinit var clock: TextView
    private var clockSize = 0f
    private var hasScreenTime = false
    private var todayText = ""
    private var player: MusicWidget? = null

    /** Only in the iPod and Walkman themes. It takes the place of everything else on the home screen. */
    private var playerHome: PlayerHome? = null
    private var case: Case? = null
    private val music = MusicReceiver { showMusic() }
    private lateinit var sessions: MusicSessions

    /** The lines above the favourites, for the CRT theme. */
    private var homeRows: List<View> = emptyList()
    private lateinit var drawer: View
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var noResults: TextView

    private val loader = Executors.newSingleThreadExecutor()
    private val adapter = AppAdapter()

    /** Null until the first load finishes, so the empty home screen hint never flashes. */
    private var installed: List<AppEntry>? = null
    private var apps: List<AppEntry> = emptyList()

    private val appChanges = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packages: Array<String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packages: Array<String>, user: UserHandle, replacing: Boolean) = reload()
    }

    private val batteryChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = AppRepository(this)
        usage = UsageRepository(this)
        home = buildHome()
        drawer = buildDrawer()
        val screen = FrameLayout(this).apply {
            addView(home)
            addView(drawer)
        }
        show(screen)
        if (ui.isCurved) curve(screen)
        ui.look.shades?.let { showLandscape(screen, it) }
        if (ui.look.pod?.isClear != true) CircuitBoard.forget()
        playerHome?.frame = screen
        ui.look.walkman?.let { walkman -> case = WalkmanCase(walkman, ui.look.background).also { screen.background = it } }
        ui.look.pod?.let { pod ->
            // The frame of the iPod's screen may reach up beside the camera.
            if (pod.body != null) listOf(home as ViewGroup, screen).forEach {
                it.clipChildren = false
                it.clipToPadding = false
            }
            val dp = resources.displayMetrics.density
            case = PodCase(pod, ui.look.background, dp, Corners.of(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) display else null, dp)).also { screen.background = it }
        }
        closeDrawer()
        prefs.noticeFirstLaunch()
        // Keeps the home screen from flashing up before the tutorial. It comes back as soon as the tutorial covers it.
        if (prefs.needsTutorial) home.visibility = View.GONE
        repository.watch(appChanges)
        music.register(this)
        sessions = MusicSessions(this) { showMusic() }
        home.addOnLayoutChangeListener { view, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) view.post(::makeRoom)
        }
        reload()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(batteryChanges, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::showBattery)
    }

    override fun onResume() {
        super.onResume()
        render()
        loadScreenTime()
        showWarning()
        if (hasPlayer()) sessions.refresh() else sessions.stop()
        showMusic()
        playerHome?.comeHome()
        if (prefs.needsTutorial) startActivity(Intent(this, TutorialActivity::class.java))
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryChanges)
        closeDrawer()
    }

    override fun onDestroy() {
        repository.stopWatching(appChanges)
        unregisterReceiver(music)
        sessions.release()
        loader.shutdownNow()
        super.onDestroy()
    }

    /** The home button was pressed while the launcher was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeDrawer()
        playerHome?.comeHome()
    }

    @Deprecated("Replaced by a newer back API, but still called for apps that target Android 15")
    @SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() {
        // Back does nothing on the home screen itself: there is nothing behind it.
        closeDrawer()
    }

    // Loading

    private fun reload() {
        if (loader.isShutdown) return
        loader.execute {
            val loaded = repository.load()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (prefs.favourites == null) prefs.favourites = repository.firstFavourites(loaded)
                installed = loaded
                render()
                loadScreenTime()
                ControlService.refresh()
            }
        }
    }

    private fun loadScreenTime() {
        val packages = installed?.map { it.packageName }?.toSet() ?: return
        if (loader.isShutdown) return
        if (!prefs.showScreenTime || !usage.hasAccess()) {
            hasScreenTime = false
            makeRoom()
            return
        }
        loader.execute {
            val (opens, total) = usage.today(packages)
            runOnUiThread {
                val today = getString(R.string.time_today, ui.duration(total))
                if (ui.look.shades == null && playerHome == null) {
                    screenTime.text = today
                } else {
                    // The cassette screen has the least room, so it leaves out the number of openings.
                    val isShort = playerHome == null && prefs.musicStyle == MusicStyle.CASSETTE
                    todayText = if (isShort) ui.duration(total) else getString(R.string.time_and_opens, ui.duration(total), opens)
                    screenTime.text = todayText
                    screenTime.contentDescription = getString(R.string.time_and_opens_description, today, opens)
                }
                hasScreenTime = true
                makeRoom()
            }
        }
    }

    private fun render() {
        apps = installed?.map { it.copy(customName = prefs.customName(it.key)) } ?: return
        val favourites = favourites()
        playerHome?.let {
            it.showApps(favourites)
            return renderList()
        }
        favouriteRows.removeAllViews()
        favourites.forEach { app ->
            favouriteRows.addView(ui.appRow(app.name, FAVOURITE).apply {
                if (ui.isTerminal) {
                    text = getString(R.string.terminal_prompt, app.name)
                    contentDescription = app.name
                    gravity = Gravity.CENTER_VERTICAL or Gravity.END
                }
                if (ui.look.shades != null) {
                    picture(this, PixelIcon.of(app).dots)
                }
                setOnClickListener { open(app) }
                setOnLongClickListener {
                    showFavouriteMenu(app)
                    true
                }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        if (favourites.isEmpty()) favouriteRows.addView(ui.text(getString(R.string.home_hint)))
        if (ui.isTerminal) addCursor()
        makeRoom()
        renderList()
    }

    private fun renderList() {
        adapter.shown = AppLogic.search(apps, prefs.hidden, search.text.toString())
        adapter.notifyDataSetChanged()
        noResults.visibility = if (installed != null && adapter.shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun favourites() = AppLogic.favourites(prefs.favourites.orEmpty(), apps)

    // Home screen

    private fun buildHome(): View {
        if (ui.look.isPlayer) return buildPlayer()
        val clock: TextView = ui.style(TextClock(this), Ui.CLOCK).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            setOnClickListener { openSystemApp(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        }
        val date = ui.style(TextClock(this), Ui.BODY).apply {
            format12Hour = "EEE d MMM"
            format24Hour = "EEE d MMM"
            minHeight = ui.dp(48)
            setPadding(0, ui.dp(8), ui.dp(24), ui.dp(8))
            setOnClickListener {
                openSystemApp(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
            }
        }
        battery = ui.text("").apply { setPadding(0, ui.dp(8), 0, ui.dp(8)) }
        screenTime = ui.text("").apply {
            visibility = View.GONE
            minHeight = ui.dp(48)
            setPadding(0, ui.dp(8), ui.dp(24), ui.dp(8))
            setOnClickListener { startActivity(Intent(this@HomeActivity, ScreenTimeActivity::class.java)) }
        }
        warning = ui.row("", Ui.BODY).apply {
            visibility = View.GONE
            maxLines = 4
        }
        favouriteRows = ui.column()

        content = ui.column(
            clock,
            LinearLayout(this).apply {
                addView(date)
                addView(battery)
            },
            screenTime.apply { layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT) },
            warning.apply {
                layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = -ui.dp(8) }
            },
            Space(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f) },
            // Rows have their own side padding. Pulling them left lines their text up with the clock.
            favouriteRows.apply {
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = -ui.dp(8) }
            },
        ).apply { setPadding(ui.dp(32), ui.dp(48), ui.dp(24), ui.dp(40)) }

        if (ui.isTerminal) arrangeAsTerminal(content, clock, date)
        ui.look.shades?.let { arrangeAsHandheld(content, clock, date, it) }
        this.clock = clock
        clockSize = clock.textSize

        return SwipeLayout(this, onSwipeUp = ::openDrawer, onDoubleTap = ::lock).apply {
            addView(content)
            setOnLongClickListener {
                openSettings()
                true
            }
            accessibilityDelegate = HomeActions()
        }
    }

    /** The iPod and the Walkman bring their own clock and battery, and their own places for today's use and for warnings. */
    private fun buildPlayer(): View {
        screenTime = ui.text("")
        warning = ui.row("", Ui.BODY).apply { visibility = View.GONE }
        val actions = PlayerActions(
            open = ::open,
            options = ::showFavouriteMenu,
            openAllApps = ::openDrawer,
            openMusic = ::openMusic,
            setUpMusic = { askForMusic(ui) },
            openClock = { openSystemApp(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
            openScreenTime = { startActivity(Intent(this, ScreenTimeActivity::class.java)) },
            openSettings = ::openSettings,
        )
        val walkman = ui.look.walkman
        val view = if (walkman != null) {
            WalkmanHome(this, ui, walkman, screenTime, warning, actions).also { playerHome = it }
        } else {
            PodHome(this, ui, checkNotNull(ui.look.pod), screenTime, warning, actions).also { playerHome = it }
        }
        return SwipeLayout(this, onSwipeUp = ::openDrawer, onDoubleTap = ::lock, ignores = { x, y -> playerHome?.isInUse(x, y) == true }).apply {
            addView(view)
            setOnLongClickListener {
                openSettings()
                true
            }
            accessibilityDelegate = HomeActions()
        }
    }

    // Music

    /** The player is always there in its two themes, unless it is turned off in settings. */
    private fun showMusic() {
        playerHome?.let { return it.refresh() }
        val wanted = prefs.musicStyle.takeIf { hasPlayer() }
        if (ui.look.shades != null) spaceClock(isTight = wanted == MusicStyle.CASSETTE)
        if (player != null && player?.style != wanted) {
            content.removeView(player)
            player = null
            makeRoom()
        }
        if (wanted == null) return
        val shown = player ?: MusicWidget(
            this,
            ui,
            wanted,
            onOpen = ::openMusic,
            onOptions = ::openSettings,
        ).also { new ->
            player = new
            content.addView(new, content.indexOfChild(warning), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = ui.dp(8)
                // Keeps the first app clear of the buttons.
                bottomMargin = ui.dp(if (wanted == MusicStyle.CASSETTE) 12 else 20)
            })
        }
        shown.refresh()
        makeRoom()
    }

    /** The cassette is tall and sits closer to the clock. */
    private fun spaceClock(isTight: Boolean) =
        clock.setPadding(0, ui.dp(if (isTight) 18 else 28), 0, ui.dp(if (isTight) 4 else 20))

    private fun hasPlayer() = playerHome != null || (ui.look.shades != null && prefs.showMusic)

    private fun openMusic() {
        // Spotify is only a guess while nothing has played yet, so another music app does as well.
        val app = apps.find { it.packageName == NowPlaying.packageName } ?: apps.find { PixelIcon.of(it) == PixelIcon.MUSIC }
        if (app != null) open(app) else ui.message(getString(R.string.no_music_app))
    }

    /**
     * The apps always stay on the screen. If there isn't room for everything, the clock gets smaller in two steps, and
     * last the picture on the player goes.
     */
    private fun makeRoom() {
        playerHome?.let { return it.showToday(todayText.takeIf { hasScreenTime }, screenTime.contentDescription) }
        screenTime.visibility = if (hasScreenTime) View.VISIBLE else View.GONE
        for (step in 0..3) {
            when (step) {
                0 -> clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, clockSize)
                1 -> clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, minOf(clockSize, ui.clockSize(largestClock() * 0.7f)))
                2 -> ui.resize(clock, Ui.CLOCK)
            }
            player?.isSlim = step == 3
            if (home.height == 0) return
            content.measure(
                View.MeasureSpec.makeMeasureSpec(home.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            // That was only a trial. The real layout still has to follow.
            content.requestLayout()
            if (content.measuredHeight <= home.height) return
        }
    }

    private fun largestClock(): Float {
        val width = resources.displayMetrics.widthPixels
        // In Cassette and Radio the clock is as wide as the line above it.
        return minOf(if (ui.look.shades != null) width - 2f * ui.dp(24) else width * 0.8f, ui.dp(400).toFloat())
    }

    /** As wide as the screen allows. */
    private fun enlarge(clock: TextView) {
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.clockSize(largestClock()))
        clock.includeFontPadding = false
    }

    /** From top to bottom: date, battery and today's use, a large clock, and the apps with their pictures. */
    private fun arrangeAsHandheld(content: LinearLayout, clock: TextView, date: TextView, shades: Shades) {
        enlarge(clock)
        ui.label(date, shades).minHeight = ui.dp(40)
        val top = date.parent as LinearLayout
        val spacer = content.getChildAt(content.indexOfChild(favouriteRows) - 1)
        content.removeAllViews()
        top.addView(buildCorner(shades), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { gravity = Gravity.CENTER_VERTICAL })
        content.addView(top)
        content.addView(ui.line())
        content.addView(clock)
        content.addView(warning)
        content.addView(favouriteRows)
        content.addView(spacer)
        content.setPadding(ui.dp(24), ui.dp(24), ui.dp(24), 0)
        clock.setPadding(0, ui.dp(28), 0, ui.dp(20))
        (favouriteRows.layoutParams as LinearLayout.LayoutParams).topMargin = ui.dp(12)
        landscapeSpace = spacer
    }

    /** Today's use is a second small line under the battery, so that it takes no room from the apps. */
    private fun buildCorner(shades: Shades): View {
        (battery.parent as ViewGroup).removeView(battery)
        listOf(battery, screenTime).forEach {
            it.minHeight = 0
            it.setPadding(0, 0, 0, 0)
            it.gravity = Gravity.END
        }
        screenTime.setTextColor(shades.middle)
        // The whole corner is tapped instead. Clearing the listener alone would still swallow the tap.
        screenTime.setOnClickListener(null)
        screenTime.isClickable = false
        return ui.column(battery, screenTime).apply {
            (screenTime.layoutParams as LinearLayout.LayoutParams).apply {
                width = MATCH_PARENT
                topMargin = ui.dp(8)
            }
            (battery.layoutParams as LinearLayout.LayoutParams).width = MATCH_PARENT
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(40)
            setOnClickListener {
                if (hasScreenTime) startActivity(Intent(this@HomeActivity, ScreenTimeActivity::class.java))
            }
        }
    }

    /** The landscape takes what is left below the apps, and is hidden behind the app list. */
    private fun showLandscape(screen: FrameLayout, shades: Shades) {
        val backdrop = LandscapeBackdrop(ui.look, shades)
        screen.background = backdrop
        screen.viewTreeObserver.addOnPreDrawListener {
            val space = landscapeSpace
            backdrop.freeFrom = if (space == null || home.visibility != View.VISIBLE) {
                null
            } else {
                Rect().also { screen.offsetDescendantRectToMyCoords(space, it) }.top + ui.dp(8)
            }
            true
        }
    }

    private fun picture(row: TextView, dots: List<String>) {
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(PixelPicture(dots, ui.dp(2), ui.look), null, null, null)
        row.compoundDrawablePadding = ui.dp(14)
    }

    /** Everything on the right, a clock as wide as the screen allows, and the apps right below it. */
    private fun arrangeAsTerminal(content: LinearLayout, clock: TextView, date: TextView) {
        enlarge(clock)
        clock.gravity = Gravity.END
        date.isAllCaps = true
        battery.isAllCaps = true
        screenTime.isAllCaps = true
        screenTime.setPadding(ui.dp(24), ui.dp(8), 0, ui.dp(8))
        warning.gravity = Gravity.CENTER_VERTICAL or Gravity.END
        homeRows = listOf(clock, date.parent as View, screenTime, warning)
        content.gravity = Gravity.END
        favouriteRows.gravity = Gravity.END
        (date.parent as LinearLayout).gravity = Gravity.END
        (favouriteRows.layoutParams as LinearLayout.LayoutParams).apply {
            marginStart = 0
            marginEnd = -ui.dp(8)
        }
        content.addView(Space(this), 0, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        content.addView(Space(this), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        content.getChildAt(content.indexOfChild(favouriteRows) - 1).layoutParams =
            LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(16))
    }

    /** Puts the grid behind both screens and leans every line of text along it, also while the list scrolls. */
    private fun curve(screen: FrameLayout) {
        screen.background = CurvedGrid(ui.dp(1), ui.dp(48))
        // Leaves room for the first names to lean into. The list would cut them off.
        list.clipToPadding = false
        list.setPadding(0, ui.dp(16), 0, 0)
        screen.viewTreeObserver.addOnPreDrawListener {
            if (home.visibility == View.VISIBLE) {
                (homeRows + favouriteRows.children()).forEach { lean(screen, it, onTheRight = true) }
            } else {
                (listOf(searchRow) + list.children()).forEach { lean(screen, it, onTheRight = false) }
                (drawerLine as? CurvedLine)?.follow(screen.middleOf(drawerLine), screen.width, screen.height)
            }
            true
        }
    }

    private fun ViewGroup.children() = (0 until childCount).map(::getChildAt)

    private fun lean(screen: ViewGroup, view: View, onTheRight: Boolean) {
        val degrees = Curve.degrees(screen.middleOf(view), screen.height.toFloat())
        view.pivotX = if (onTheRight) view.width.toFloat() else 0f
        view.pivotY = view.height / 2f
        view.rotation = if (onTheRight) degrees else -degrees
    }

    private fun addCursor() {
        val cursor = View(this).apply { background = BlinkingCursor(ui.look.foreground) }
        favouriteRows.addView(cursor, LinearLayout.LayoutParams(ui.dp(16), ui.dp(30)).apply {
            topMargin = ui.dp(12)
            marginEnd = ui.dp(8)
        })
    }

    /** Offers the swipe and the long press as named actions, for people who use a screen reader. */
    private inner class HomeActions : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.addAction(AccessibilityAction(R.id.open_all_apps, getString(R.string.open_all_apps)))
            info.addAction(AccessibilityAction(R.id.open_settings, getString(R.string.open_settings)))
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            when (action) {
                R.id.open_all_apps -> openDrawer()
                R.id.open_settings -> openSettings()
                else -> return super.performAccessibilityAction(host, action, args)
            }
            return true
        }
    }

    private fun lock() {
        if (Control.LOCK in prefs.controls) ControlService.lock()
    }

    /** Says which features stopped because the phone or the user turned a permission off. */
    private fun showWarning() {
        val controls = if (ControlService.isAllowed(this)) emptySet() else prefs.controls
        if (usage.hasAccess()) prefs.usesScreenTime = true
        val noScreenTime = prefs.usesScreenTime && !usage.hasAccess()
        val stopped = controls.map { getString(it.label) } +
            listOfNotNull(if (noScreenTime) getString(R.string.screen_time) else null)
        warning.visibility = if (stopped.isEmpty()) View.GONE else View.VISIBLE
        warning.text = getString(R.string.stopped, stopped.joinToString())
        warning.setOnClickListener {
            ui.menu(
                getString(R.string.stopped_title),
                listOf(
                    MenuItem(getString(R.string.turn_on_again)) {
                        when {
                            controls.isEmpty() -> startActivity(Intent(this, ScreenTimeActivity::class.java))
                            else -> askForControl()
                        }
                    },
                    MenuItem(getString(R.string.stop_using)) {
                        if (controls.isEmpty()) prefs.usesScreenTime = false else prefs.controls = emptySet()
                        showWarning()
                    },
                ),
            )
        }
    }

    private fun showBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
        if (level < 0 || scale <= 0) return
        val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val percent = level * 100 / scale
        val text = getString(if (charging) R.string.battery_charging else R.string.battery, percent)
        playerHome?.let { return it.showBattery(percent, charging, text) }
        battery.text = text
    }

    // App drawer

    private fun buildDrawer(): View {
        search = ui.input(getString(R.string.search_hint)).apply {
            // Before the listener: this counts as a change of the text, and the list to search doesn't exist yet.
            if (ui.isTerminal) transformationMethod = Capitals
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(text: Editable?) {
                    renderList()
                    list.setSelection(0)
                }
            })
            setOnEditorActionListener { _, _, _ ->
                // Only after typing, so a stray tap on the keyboard can't open whichever app comes first.
                if (text.isNotBlank()) adapter.shown.firstOrNull()?.let(::open)
                true
            }
        }
        noResults = ui.text(getString(R.string.no_apps_found)).apply {
            setPadding(ui.dp(8), ui.dp(16), ui.dp(8), ui.dp(16))
        }
        list = ListView(this).apply {
            adapter = this@HomeActivity.adapter
            divider = null
            setSelector(android.R.color.transparent)
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, _, position, _ -> open(this@HomeActivity.adapter.shown[position]) }
            setOnItemLongClickListener { _, _, position, _ ->
                showAppMenu(this@HomeActivity.adapter.shown[position])
                true
            }
        }
        val shades = ui.look.shades
        searchRow = if (ui.isTerminal) {
            LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(ui.text(">", Ui.ROW).apply {
                    setPadding(ui.dp(8), 0, 0, 0)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
                addView(search, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
        } else if (shades != null) {
            LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(ui.label(ui.text(getString(R.string.apps)), shades).apply { minHeight = ui.dp(40) })
                addView(search, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = ui.dp(8) })
            }
        } else {
            search
        }
        drawerLine = if (ui.isCurved) {
            CurvedLine(this, ui.look.foreground, ui.dp(2)).apply {
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(20))
            }
        } else {
            ui.line()
        }
        val content = ui.column(
            searchRow,
            drawerLine,
            noResults,
            list.apply {
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                    if (shades != null) setMargins(0, ui.dp(16), 0, ui.dp(16))
                }
                if (shades != null) background = DoubleFrame(ui.look.foreground, ui.dp(2))
            },
        ).apply { setPadding(ui.dp(24), ui.dp(16), ui.dp(24), 0) }

        return SwipeLayout(this, onSwipeDown = ::closeDrawer, canSwipeDown = { !list.canScrollVertically(-1) }).apply { addView(content) }
    }

    private fun openDrawer() {
        search.setText("")
        home.visibility = View.GONE
        case?.isCovered = true
        drawer.visibility = View.VISIBLE
        search.requestFocus()
        search.post { keyboard().showSoftInput(search, 0) }
    }

    private fun closeDrawer() {
        keyboard().hideSoftInputFromWindow(search.windowToken, 0)
        drawer.visibility = View.GONE
        case?.isCovered = false
        home.visibility = View.VISIBLE
    }

    private fun keyboard() = getSystemService(InputMethodManager::class.java)

    private inner class AppAdapter : BaseAdapter() {
        var shown: List<AppEntry> = emptyList()
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View =
            (recycled as? TextView ?: ui.appRow()).apply {
                text = shown[position].name
                // The arrow marks the app that the keyboard's Go key opens.
                if (ui.look.shades != null) {
                    picture(this, if (position == 0 && search.text.isNotBlank()) PixelPicture.ARROW else PixelPicture.NO_ARROW)
                }
            }
    }

    // Menus

    private fun showAppMenu(app: AppEntry) {
        val favourites = favourites().map { it.key }
        val homeItem = when {
            app.key in favourites -> MenuItem(getString(R.string.remove_from_home)) { removeFavourite(app) }
            favourites.size >= AppLogic.MAX_FAVOURITES ->
                MenuItem(getString(R.string.home_full), enabled = false) {}
            else -> MenuItem(getString(R.string.add_to_home)) { saveFavourites(AppLogic.add(favourites, app.key)) }
        }
        ui.menu(
            app.name,
            listOf(
                homeItem,
                pauseItem(app),
                renameItem(app),
                MenuItem(getString(R.string.hide)) {
                    prefs.hidden += app.key
                    render()
                },
                MenuItem(getString(R.string.app_info)) { if (!repository.openInfo(app)) cannotOpen() },
            ),
        )
    }

    private fun showFavouriteMenu(app: AppEntry) {
        val keys = favourites().map { it.key }
        ui.menu(
            app.name,
            listOf(
                MenuItem(getString(R.string.move_up), enabled = app.key != keys.first()) {
                    saveFavourites(AppLogic.move(keys, app.key, -1))
                },
                MenuItem(getString(R.string.move_down), enabled = app.key != keys.last()) {
                    saveFavourites(AppLogic.move(keys, app.key, 1))
                },
                pauseItem(app),
                renameItem(app),
                MenuItem(getString(R.string.remove_from_home)) { removeFavourite(app) },
            ),
        )
    }

    private fun pauseItem(app: AppEntry) = when {
        app.packageName in prefs.paused -> MenuItem(getString(R.string.remove_pause)) { prefs.paused -= app.packageName }
        else -> MenuItem(getString(R.string.add_pause), enabled = repository.canPause(app)) { prefs.paused += app.packageName }
    }

    private fun renameItem(app: AppEntry) = MenuItem(getString(R.string.rename)) {
        ui.prompt(getString(R.string.rename), app.name, app.label) { name ->
            prefs.rename(app.key, if (name.trim() == app.label) "" else name)
            render()
        }
    }

    private fun removeFavourite(app: AppEntry) = saveFavourites(favourites().map { it.key } - app.key)

    private fun saveFavourites(keys: List<String>) {
        prefs.favourites = keys
        render()
    }

    // Opening things

    private fun open(app: AppEntry) {
        if (app.packageName in prefs.paused && repository.canPause(app)) {
            startActivity(PauseActivity.intent(this, app))
        } else if (!repository.open(app)) {
            cannotOpen()
        }
    }

    private fun openSystemApp(intent: Intent) {
        if (!attempt { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) cannotOpen()
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun cannotOpen() = ui.message(getString(R.string.cannot_open))

    /** Shows typed letters as capitals without changing what was typed. */
    private object Capitals : ReplacementTransformationMethod() {
        override fun getOriginal() = CharArray(26) { 'a' + it }
        override fun getReplacement() = CharArray(26) { 'A' + it }
    }

    private companion object {
        const val FAVOURITE = 28
    }
}
