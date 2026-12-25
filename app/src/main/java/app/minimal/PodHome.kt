package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * The home screen of the iPod: a screen with either the favourite apps or the song, and the click wheel below it.
 * Everything is sized in units of a phone that is 432 wide, and grows or shrinks together.
 */
@SuppressLint("ViewConstructor")
class PodHome(
    context: Context,
    private val ui: Ui,
    private val pod: Pod,
    private val today: TextView,
    private val warning: TextView,
    private val actions: PlayerActions,
) : FrameLayout(context), PlayerHome {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var unit = 0f
    private val isTerminal = pod.display == Pod.Display.TERMINAL
    private val isRain = pod.display == Pod.Display.RAIN

    override var frame: View? = null
    private var arranged: List<Int> = emptyList()

    /** Texts with their size, and views with what to do once the unit is known. */
    private val texts = mutableListOf<Pair<TextView, Int>>()
    private val sizes = mutableListOf<() -> Unit>()

    private val heading = line("", 18)
    private val clock = ui.style(TextClock(context), Ui.BODY).apply {
        format12Hour = "h:mm"
        format24Hour = "HH:mm"
        gravity = Gravity.CENTER
        texts += this to 18
        setOnClickListener { actions.openClock() }
    }
    private val battery = BatteryIcon(context)
    private val rows = ui.column()
    private val strip = line("", 18, if (isRain) pod.accent else pod.quiet).apply {
        gravity = Gravity.CENTER_VERTICAL
        setOnClickListener { showMusic(true) }
    }
    private val appsScreen = ui.column()

    private val cover = Cover(context)
    private val title = line("", 24).apply {
        if (isRain) setTextColor(pod.accent)
        isSingleLine = false
        maxLines = 2
    }
    private val artist = line("", 18, if (isRain) pod.accent else pod.quiet)
    private val album = line("", 24)
    private val track = line("", 18, pod.quiet)
    private val source = line("", 24)
    private val state = line("", 18, pod.quiet)

    /** The album and the app, each below a line. */
    private val extras = ui.column()
    private val progress = Progress(context)
    private val leftLabel = line("", 20)
    private val rightLabel = line("", 20)
    private val musicScreen = FrameLayout(context)

    /** Takes the place of the player until the phone may tell which song is playing. */
    private val setupScreen = ui.column()
    private val setupRow = line(context.getString(R.string.pod_setup), 23)
    private val setupHint = line("", 18, pod.quiet)
    private var needsSetup = false

    private val screen = ui.column()
    val wheel = PodWheel(context, pod, ::turn, ::press)

    private var apps: List<AppEntry> = emptyList()
    private var selected = 0
    private var isMusic = false
    private var hasToday = false
    private var fullToday: CharSequence = ""
    private var shown: Music.Track? = null
    private var isOnScreen = false
    private val tick = Runnable { advance() }
    private var showsVolume = false
    private val hideVolume = Runnable {
        showsVolume = false
        advance()
    }

    init {
        val bar = FrameLayout(context).apply {
            addView(heading, LayoutParams(WRAP_CONTENT, MATCH_PARENT))
            addView(today, LayoutParams(WRAP_CONTENT, MATCH_PARENT))
            addView(clock, LayoutParams(WRAP_CONTENT, MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
            addView(battery, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        }
        listOf(heading, today).forEach { it.gravity = Gravity.CENTER_VERTICAL }
        today.apply {
            texts += this to 18
            isSingleLine = true
            setPadding(0, 0, 0, 0)
            minHeight = 0
            setOnClickListener { actions.openScreenTime() }
        }
        sizes += {
            bar.setPadding(px(10), 0, px(10), 0)
            clock.minWidth = px(64)
        }

        warning.apply {
            texts += this to 18
            maxLines = 2
            minHeight = 0
            background = null
            setTextColor(ui.look.foreground)
        }
        appsScreen.apply {
            addView(rows)
            addView(Space(context), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(rule())
            addView(warning)
            addView(strip)
        }
        sizes += {
            strip.setPadding(px(12), 0, px(12), 0)
            warning.setPadding(px(12), 0, px(12), 0)
        }
        listOf(warning, strip).forEach { fix(it, height = 46) }

        addMusic()
        musicScreen.apply {
            isClickable = true
            setOnClickListener { actions.openMusic() }
            setOnLongClickListener {
                actions.openSettings()
                true
            }
        }
        val setupTitle = line(context.getString(R.string.pod_setup_title), 24)
        val setupBody = line(context.getString(R.string.pod_setup_body), 18, pod.quiet).apply {
            isSingleLine = false
            maxLines = 2
        }
        listOf(setupTitle, setupBody, setupHint).forEach { it.gravity = Gravity.CENTER_HORIZONTAL }
        setupRow.apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(pod.dim)
            setOnClickListener { actions.setUpMusic() }
        }
        setupScreen.apply {
            addView(Space(context), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(Note(context), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
            listOf(setupTitle, setupBody).forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            addView(Space(context), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(setupRow)
            addView(setupHint, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            setOnLongClickListener {
                actions.openSettings()
                true
            }
        }
        fix(setupRow, height = 46)
        sizes += {
            setupTitle.setPadding(px(12), px(18), px(12), px(6))
            setupBody.setPadding(px(12), 0, px(12), 0)
            setupHint.setPadding(px(12), px(16), px(12), px(20))
            setupRow.setPadding(px(12), 0, px(12), 0)
            setupRow.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, Arrow(ui.look.foreground, maxOf(1, px(2))), null)
        }
        screen.apply {
            addView(bar)
            addView(rule().apply { if (isTerminal) setBackgroundColor(ui.look.foreground) })
            addView(
                FrameLayout(context).apply {
                    addView(appsScreen)
                    addView(musicScreen)
                    addView(setupScreen)
                },
                LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f),
            )
        }
        fix(bar, height = 38)
        addView(screen)
        addView(wheel)
        showMusic(false)
    }

    /** The cover on the left with the texts beside it, and the time below them. */
    private fun addMusic() {
        fun block(top: TextView, bottom: TextView) = ui.column(top, bottom).apply { sizes += { setPadding(0, 0, 0, px(8)) } }
        listOf(block(album, track), block(source, state)).forEach { extras.addView(ui.column(rule(space = 8), it)) }
        val details = ui.column(block(title, artist), extras)
        val summary = LinearLayout(context).apply {
            addView(cover, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(details, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val labels = LinearLayout(context).apply {
            addView(leftLabel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(rightLabel)
        }
        val player = ui.column().apply {
            addView(summary, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(progress)
            addView(labels)
        }
        musicScreen.addView(player, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        fix(progress, height = if (isTerminal) 14 else 9)
        sizes += {
            player.setPadding(px(12), px(20), px(12), px(28))
            details.setPadding(px(14), 0, 0, 0)
            labels.setPadding(0, px(10), 0, 0)
        }
    }

    // Sizes

    private fun px(units: Int) = (units * unit).roundToInt()

    private fun fix(view: View, height: Int) {
        view.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        sizes += { view.layoutParams.height = px(height) }
    }

    /** A thin line across the screen. */
    private fun rule(space: Int = 0) = View(context).apply {
        setBackgroundColor(if (isRain) (pod.quiet and 0xFFFFFF) or (0x80 shl 24) else pod.quiet)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, maxOf(1, ui.dp(1)))
        sizes += { (layoutParams as LinearLayout.LayoutParams).bottomMargin = px(space) }
    }

    private fun line(value: String, size: Int, colour: Int = ui.look.foreground): TextView = ui.text(value).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(colour)
        texts += this to size
    }

    private fun resize(view: TextView, size: Int) =
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, AppLogic.snapToPixelGrid(size * unit, dots = 11))

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        // Most cases fill the whole phone screen, so what lies on top of them is measured there too.
        val above = if (pod.body != null) frame?.paddingTop ?: 0 else 0
        val below = if (pod.body != null) frame?.paddingBottom ?: 0 else 0
        val room = listOf(width, height, above, below)
        val wanted = minOf(width / WIDTH, (height + above + below) / HEIGHT)
        // The padding comes after the first measuring, so this can happen twice.
        if (room != arranged && wanted > 0) {
            arranged = room
            unit = wanted
            arrange(height, above, below)
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    private fun arrange(height: Int, above: Int, below: Int) {
        texts.forEach { (view, size) -> resize(view, size) }
        sizes.forEach { it() }
        sizeRows()
        val bezel = px(PodPlan.BEZEL)
        val rounded = GradientDrawable().apply {
            setColor(if (pod.body != null) pod.frame else ui.look.background)
            setStroke(bezel, pod.frame)
            cornerRadius = px(10).toFloat()
        }
        // The screen has square corners inside its round frame.
        screen.background = if (pod.body == null) {
            rounded
        } else {
            val line = GradientDrawable().apply {
                setStroke(maxOf(1, px(1)), pod.bevel)
                cornerRadius = px(7).toFloat()
            }
            val inside = if (isRain) RainDrawable(unit) else ColorDrawable(ui.look.background)
            LayerDrawable(arrayOf(rounded, line, inside)).apply {
                setLayerInset(1, px(3), px(3), px(3), px(3))
                setLayerInset(2, bezel, bezel, bezel, bezel)
            }
        }
        screen.setPadding(bezel, bezel, bezel, bezel)
        val top: Int
        val wheelTop: Int
        val wheelSize = px(pod.body?.wheel ?: 340)
        if (pod.body == null) {
            // What is left over goes above, between and below, so that a longer phone doesn't leave one large gap.
            val free = height - px(PodPlan.SCREEN) - wheelSize
            top = free * 14 / 100
            wheelTop = top + px(PodPlan.SCREEN) + (free - top) * 55 / 100
        } else {
            val plan = PodPlan(pod.body, (height + above + below) / unit, above / unit)
            top = (plan.screenTop * unit).roundToInt() - above
            wheelTop = (plan.wheelMiddle * unit).roundToInt() - wheelSize / 2 - above
            (frame?.background as? PodCase)?.arrange(above / unit)
        }
        screen.layoutParams = LayoutParams(px(384), px(PodPlan.SCREEN), Gravity.CENTER_HORIZONTAL).apply { topMargin = top }
        wheel.layoutParams = LayoutParams(wheelSize, wheelSize, Gravity.CENTER_HORIZONTAL).apply { topMargin = wheelTop }
        fitToday()
    }

    override fun isInUse(x: Float, y: Float) = wheel.covers(x - wheel.left, y - wheel.top)

    // Title bar

    override fun showBattery(percent: Int, isCharging: Boolean, description: String) {
        battery.percent = percent
        battery.isCharging = isCharging
        battery.contentDescription = description
        battery.invalidate()
    }

    override fun showToday(value: CharSequence?, description: CharSequence?) {
        hasToday = value != null
        fullToday = value ?: ""
        today.contentDescription = description
        fitToday()
        showHeading()
    }

    /** Leaves out how often apps were opened if that would touch the clock. */
    private fun fitToday() {
        val room = px(350) / 2 - px(40)
        val fits = unit == 0f || today.paint.measureText(fullToday.toString()) <= room
        today.text = if (fits) fullToday else fullToday.toString().substringBefore("  ")
    }

    private fun showHeading() {
        val music = NowPlaying.current()
        heading.text = context.getString(
            when {
                !isMusic -> R.string.pod_home
                music.track == null -> R.string.music_title
                music.isPlaying -> R.string.music_now_playing
                else -> R.string.music_paused
            },
        )
        val showsToday = !isMusic && hasToday
        today.visibility = if (showsToday) View.VISIBLE else View.GONE
        heading.visibility = if (showsToday) View.GONE else View.VISIBLE
    }

    // The two screens

    override fun comeHome() {
        select(0)
        showMusic(NowPlaying.current().isPlaying)
    }

    private fun showMusic(value: Boolean) {
        isMusic = value
        appsScreen.visibility = if (value) View.GONE else View.VISIBLE
        removeCallbacks(hideVolume)
        showsVolume = false
        refresh()
    }

    override fun showApps(new: List<AppEntry>) {
        apps = new
        rows.removeAllViews()
        new.forEachIndexed { index, app ->
            rows.addView(ui.text(app.name).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                        intArrayOf(pod.quiet, ui.look.foreground),
                    ),
                )
                setOnClickListener {
                    select(index)
                    actions.open(app)
                }
                setOnLongClickListener {
                    select(index)
                    actions.options(app)
                    true
                }
            })
        }
        if (new.isEmpty()) rows.addView(ui.text(context.getString(R.string.home_hint)))
        sizeRows()
        select(selected)
    }

    private fun sizeRows() {
        if (unit == 0f) return
        for (index in 0 until rows.childCount) {
            val row = rows.getChildAt(index) as TextView
            resize(row, if (apps.isEmpty()) 18 else 23)
            row.setPadding(px(12), if (apps.isEmpty()) px(12) else 0, px(12), 0)
            row.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, if (apps.isEmpty()) WRAP_CONTENT else px(46))
        }
        mark()
    }

    private fun select(index: Int) {
        selected = index.coerceIn(0, maxOf(0, apps.size - 1))
        mark()
    }

    private fun mark() {
        if (apps.isEmpty()) return
        for (index in 0 until rows.childCount) {
            val row = rows.getChildAt(index) as TextView
            if (index == selected) row.setBackgroundColor(pod.dim) else row.background = null
            val arrow = if (index == selected) Arrow(ui.look.foreground, maxOf(1, px(2))) else null
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, arrow, null)
        }
    }

    // The wheel

    private fun turn(steps: Int) {
        if (isMusic) {
            audio.changeVolume(steps)
            showsVolume = true
            removeCallbacks(hideVolume)
            postDelayed(hideVolume, 1500)
            advance()
        } else {
            val before = selected
            select(selected + steps)
            if (selected == before) return
        }
        wheel.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun press(part: Wheel.Part) = when (part) {
        Wheel.Part.MENU -> showMusic(!isMusic)
        Wheel.Part.NEXT -> NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_NEXT)
        Wheel.Part.PREVIOUS -> NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        Wheel.Part.PLAY -> NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        Wheel.Part.BUTTON -> when {
            !isMusic -> apps.getOrNull(selected)?.let(actions.open) ?: Unit
            needsSetup -> actions.setUpMusic()
            else -> actions.openMusic()
        }
    }

    // The song

    override fun refresh() {
        val music = NowPlaying.current()
        val song = music.track
        shown = song
        needsSetup = song == null && MusicAccess.isMissing(context)
        musicScreen.visibility = if (isMusic && !needsSetup) View.VISIBLE else View.GONE
        setupScreen.visibility = if (isMusic && needsSetup) View.VISIBLE else View.GONE
        showHeading()
        strip.text = when {
            song == null -> context.getString(R.string.music_nothing)
            song.artist.isEmpty() -> song.title
            else -> context.getString(R.string.pod_song, song.title, song.artist)
        }
        strip.contentDescription = context.getString(R.string.pod_strip_description, strip.text)
        title.text = song?.title ?: context.getString(R.string.music_nothing)
        artist.text = song?.artist ?: context.getString(R.string.music_open)
        val extra = NowPlaying.details.takeIf { song != null }
        album.text = extra?.album.orEmpty()
        track.text = extra?.number?.takeIf { it > 0 }?.let { context.getString(R.string.pod_track, it) }.orEmpty()
        source.text = if (song == null) "" else NowPlaying.appName(context)
        state.text = if (song == null) "" else context.getString(if (music.isPlaying) R.string.pod_playing else R.string.music_paused)
        listOf(album, source).forEachIndexed { index, text ->
            extras.getChildAt(index).visibility = if (text.text.isEmpty()) View.GONE else View.VISIBLE
        }
        cover.show(extra?.cover)
        musicScreen.contentDescription = when (song) {
            null -> context.getString(R.string.music_nothing_description)
            else -> context.getString(R.string.music_description, song.title, song.artist)
        }
        wheel.describe(music.isPlaying)
        advance()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        isOnScreen = isVisible
        if (isVisible) advance() else removeCallbacks(tick)
    }

    /** Moves the time once a second, but only while it can be seen. */
    private fun advance() {
        removeCallbacks(tick)
        if (!isOnScreen) return
        val now = System.currentTimeMillis()
        val music = NowPlaying.current(now)
        if (music.track != shown) return refresh()
        if (isMusic) {
            val length = music.track?.length ?: 0
            if (showsVolume) {
                val share = audio.volume()
                progress.share = share
                leftLabel.text = context.getString(R.string.pod_volume)
                rightLabel.text = context.getString(R.string.battery, (share * 100).roundToInt())
                setupHint.text = context.getString(R.string.pod_setup_volume, leftLabel.text, rightLabel.text)
            } else {
                setupHint.text = context.getString(R.string.help_button)
                progress.share = music.progress(now)
                leftLabel.text = if (music.track == null) "" else Music.time(music.position(now))
                rightLabel.text = if (length > 0) "-${Music.time(length - music.position(now))}" else ""
            }
        }
        if (music.isPlaying) postDelayed(tick, 1000)
    }

    /** The song's cover with lines across it, or a note if there is none. */
    private inner class Cover(context: Context) : View(context) {
        private val paint = Paint().apply { isFilterBitmap = false }
        private val line = Paint().apply { color = pod.quiet }
        private val place = Rect()
        private val tones = if (pod.hasRealCovers) null else pod.cover ?: intArrayOf(ui.look.background, pod.quiet, ui.look.foreground)
        private var source: Bitmap? = null
        private var drawn: Bitmap? = null

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun show(new: Bitmap?) {
            if (new === source) return
            source = new
            redraw()
        }

        /** The first cover can come before the size of the screen is known. */
        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = redraw()

        private fun redraw() {
            drawn = if (width == 0) null else source?.let { runCatching { linedCover(it, size(), tones, maxOf(2, px(2))) }.getOrNull() }
            invalidate()
        }

        /** The picture is as large as its place, so that all lines are equally thick. The frame is around it. */
        override fun onMeasure(width: Int, height: Int) {
            val side = size() + 2 * frame()
            setMeasuredDimension(side, side)
        }

        private fun size() = maxOf(1, px(172))

        private fun frame() = maxOf(1, ui.dp(1))

        override fun onDraw(canvas: Canvas) {
            val frame = frame()
            canvas.drawColor(if (isRain) ui.look.foreground else pod.cover?.get(1) ?: pod.quiet)
            place.set(frame, frame, width - frame, height - frame)
            val picture = drawn
            if (picture != null) return canvas.drawBitmap(picture, null, place, paint)
            canvas.save()
            canvas.clipRect(place)
            canvas.drawColor(ui.look.background)
            drawNote(canvas, width, height, width / 20, line)
            canvas.restore()
        }
    }

    /** A music note in the middle, made of square dots. */
    private fun drawNote(canvas: Canvas, width: Int, height: Int, dot: Int, paint: Paint) {
        val note = PixelIcon.MUSIC.dots
        val left = (width - note[0].length * dot) / 2
        val top = (height - note.size * dot) / 2
        note.forEachIndexed { y, row ->
            row.forEachIndexed { x, mark ->
                if (mark == '#') {
                    val startX = (left + x * dot).toFloat()
                    val startY = (top + y * dot).toFloat()
                    canvas.drawRect(startX, startY, startX + dot, startY + dot, paint)
                }
            }
        }
    }

    private inner class Note(context: Context) : View(context) {
        private val paint = Paint().apply { color = ui.look.foreground }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onMeasure(width: Int, height: Int) = setMeasuredDimension(px(6) * 11, px(6) * 10)

        override fun onDraw(canvas: Canvas) = drawNote(canvas, width, height, px(6), paint)
    }

    private inner class Progress(context: Context) : View(context) {
        private val paint = Paint()
        private val bracket = Rect()
        var share = 0f
            set(value) {
                if (field == value) return
                field = value
                invalidate()
            }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            if (isRain) paint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF8FF0FF.toInt(), pod.progress, Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            if (isTerminal) return drawBlocks(canvas)
            canvas.drawColor(if (isRain) 0x30FFFFFF else pod.dim)
            paint.color = pod.progress
            canvas.drawRect(0f, 0f, width * share, height.toFloat(), paint)
        }

        /** Blocks for what has played and dashes for the rest, between brackets. */
        private fun drawBlocks(canvas: Canvas) {
            val letters = Paint(leftLabel.paint).apply { color = ui.look.foreground }
            letters.getTextBounds("[", 0, 1, bracket)
            val base = height / 2f - bracket.exactCenterY()
            canvas.drawText("[", 0f, base, letters)
            canvas.drawText("]", width - letters.measureText("]"), base, letters)
            val filled = (share * BLOCKS).roundToInt()
            for (i in 0 until BLOCKS) {
                val left = (14 + i * 10.5f) * unit
                val half = if (i < filled) px(12) / 2f else maxOf(1, px(2)) / 2f
                paint.color = if (i < filled) pod.progress else pod.quiet
                canvas.drawRect(left, height / 2f - half, left + 7 * unit, height / 2f + half, paint)
            }
        }
    }

    /** Filled as far as the battery is. Brighter while it charges. */
    private inner class BatteryIcon(context: Context) : View(context) {
        private val paint = Paint()
        var percent = 0
        var isCharging = false

        override fun onMeasure(width: Int, height: Int) = setMeasuredDimension(px(28), px(13))

        override fun onDraw(canvas: Canvas) {
            val thick = maxOf(1, px(2)).toFloat()
            paint.color = if (isCharging || isTerminal || isRain) ui.look.foreground else pod.quiet
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = thick
            canvas.drawRect(thick / 2, thick / 2, width - thick / 2, height - thick / 2, paint)
            paint.style = Paint.Style.FILL
            val inner = thick * 1.5f
            canvas.drawRect(inner, inner, inner + (width - 2 * inner) * percent / 100, height - inner, paint)
        }
    }

    /** Points to the right, on the highlighted row. */
    private class Arrow(colour: Int, private val dot: Int) : SimpleDrawable() {
        private val paint = Paint().apply { color = colour }

        override fun getIntrinsicWidth() = 3 * dot
        override fun getIntrinsicHeight() = 5 * dot

        override fun draw(canvas: Canvas) = intArrayOf(0, 1, 2, 1, 0).forEachIndexed { y, x ->
            val left = (bounds.left + x * dot).toFloat()
            val top = (bounds.top + y * dot).toFloat()
            canvas.drawRect(left, top, left + dot, top + dot, paint)
        }
    }

    companion object {
        const val WIDTH = 432f

        /** The least height that has room for everything. */
        const val HEIGHT = 850f
        private const val BLOCKS = 30
    }
}
