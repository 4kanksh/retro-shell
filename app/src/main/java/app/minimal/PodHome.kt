package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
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

/** What the home screen does for the iPod. */
class PodActions(
    val open: (AppEntry) -> Unit,
    val options: (AppEntry) -> Unit,
    val openMusic: () -> Unit,
    val setUpMusic: () -> Unit,
    val openClock: () -> Unit,
    val openScreenTime: () -> Unit,
    val openSettings: () -> Unit,
)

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
    private val actions: PodActions,
) : FrameLayout(context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var unit = 0f

    /** The view that fills the whole phone screen. Its padding keeps this one clear of the camera and the bar at the bottom. */
    var frame: View? = null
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
    private val strip = line("", 18, pod.quiet).apply {
        gravity = Gravity.CENTER_VERTICAL
        setOnClickListener { showMusic(true) }
    }
    private val appsScreen = ui.column()

    private val cover = Cover(context)
    private val title = line("", 24).apply {
        isSingleLine = false
        maxLines = 2
    }
    private val artist = line("", 18, pod.quiet)
    private val album = line("", 24)
    private val track = line("", 18, pod.quiet)
    private val source = line("", 24)
    private val state = line("", 18, pod.quiet)

    /** The album and the app, each below a line. */
    private val extras = ui.column()
    private val progress = Progress(context)
    private val leftLabel = line("", 20)
    private val rightLabel = line("", 20)
    private val musicScreen = ui.column()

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
        musicScreen.apply {
            addView(summary, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(progress)
            addView(labels)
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
        fix(progress, height = 9)
        sizes += {
            musicScreen.setPadding(px(12), px(20), px(12), px(28))
            details.setPadding(px(14), 0, 0, 0)
            labels.setPadding(0, px(10), 0, 0)
        }

        screen.apply {
            addView(bar)
            addView(rule())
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

    // Sizes

    private fun px(units: Int) = (units * unit).roundToInt()

    private fun fix(view: View, height: Int) {
        view.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        sizes += { view.layoutParams.height = px(height) }
    }

    /** A thin line across the screen. */
    private fun rule(space: Int = 0) = View(context).apply {
        setBackgroundColor(pod.quiet)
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
        // The circuit board fills the whole phone screen, so what lies on top of it is measured there too.
        val above = if (pod.isClear) frame?.paddingTop ?: 0 else 0
        val below = if (pod.isClear) frame?.paddingBottom ?: 0 else 0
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
        val bezel = px(9)
        val edge = 0xFF050506.toInt()
        val rounded = GradientDrawable().apply {
            setColor(if (pod.isClear) edge else ui.look.background)
            setStroke(bezel, edge)
            cornerRadius = px(10).toFloat()
        }
        // The blue screen has square corners inside its round frame.
        screen.background = if (pod.isClear) {
            LayerDrawable(arrayOf(rounded, ColorDrawable(ui.look.background))).apply { setLayerInset(1, bezel, bezel, bezel, bezel) }
        } else {
            rounded
        }
        screen.setPadding(bezel, bezel, bezel, bezel)
        val wheelSize = px(if (pod.isClear) CircuitBoard.WHEEL else 340)
        val full = height + above + below
        // In the middle of the black glass, or else what is left over goes above, between and below, so that a longer phone
        // doesn't leave one large gap.
        val free = full - px(SCREEN) - wheelSize
        val wanted = if (pod.isClear) {
            (px(CircuitBoard.GLASS_TOP) + full - px(CircuitBoard.GLASS_ABOVE_BOTTOM) - px(SCREEN)) / 2
        } else {
            free * 14 / 100
        }
        // Only its black frame may be next to the camera.
        val top = maxOf(if (above > 0) -bezel else 0, wanted - above)
        screen.layoutParams = LayoutParams(px(384), px(SCREEN), Gravity.CENTER_HORIZONTAL).apply { topMargin = top }
        wheel.layoutParams = LayoutParams(wheelSize, wheelSize, Gravity.CENTER_HORIZONTAL).apply {
            topMargin = if (pod.isClear) {
                height + below - px(CircuitBoard.WHEEL_ABOVE_BOTTOM) - wheelSize / 2
            } else {
                top + px(SCREEN) + (free - top) * 55 / 100
            }
        }
        fitToday()
    }

    /** True where the wheel is, so that turning it isn't taken for a swipe. */
    fun isOnWheel(x: Float, y: Float) = wheel.covers(x - wheel.left, y - wheel.top)

    // Title bar

    fun showBattery(percent: Int, isCharging: Boolean, description: String) {
        battery.percent = percent
        battery.isCharging = isCharging
        battery.contentDescription = description
        battery.invalidate()
    }

    /** Null hides it. */
    fun showToday(value: CharSequence?, description: CharSequence? = null) {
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

    /** Call when the user comes home: with music on, the player is what they most likely want. */
    fun comeHome() {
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

    fun showApps(new: List<AppEntry>) {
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
            // Do not disturb can refuse this.
            attempt {
                val direction = if (steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                repeat(kotlin.math.abs(steps)) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0) }
            }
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

    fun refresh() {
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
                val share = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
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

    /** The song's cover in three tones of dots, or a note if there is none. */
    private inner class Cover(context: Context) : View(context) {
        private val paint = Paint().apply { isFilterBitmap = false }
        private val line = Paint().apply { color = pod.quiet }
        private val place = Rect()
        private var source: Bitmap? = null
        private var dots: Bitmap? = null

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun show(new: Bitmap?) {
            if (new === source) return
            source = new
            dots = new?.let { runCatching { draw(it) }.getOrNull() }
            invalidate()
        }

        private fun draw(picture: Bitmap): Bitmap {
            val side = minOf(picture.width, picture.height)
            val square = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
            // In halves, because one large step would skip most of the picture.
            var small = square.copy(Bitmap.Config.ARGB_8888, false)
            while (small.width > DOTS * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, small.width / 2, true)
            small = Bitmap.createScaledBitmap(small, DOTS, DOTS, true)
            val pixels = IntArray(DOTS * DOTS)
            small.getPixels(pixels, 0, DOTS, 0, 0, DOTS, DOTS)
            val light = IntArray(pixels.size) {
                val colour = pixels[it]
                ((colour shr 16 and 0xFF) * 30 + (colour shr 8 and 0xFF) * 59 + (colour and 0xFF) * 11) / 100
            }
            val tones = intArrayOf(ui.look.background, pod.quiet, ui.look.foreground)
            val drawn = Dither.tones(light, DOTS).map { tones[it] }.toIntArray()
            return Bitmap.createBitmap(drawn, DOTS, DOTS, Bitmap.Config.ARGB_8888)
        }

        /** Every dot has the same number of pixels, and the frame is around them. */
        override fun onMeasure(width: Int, height: Int) {
            val side = maxOf(1, px(172) / DOTS) * DOTS + 2 * frame()
            setMeasuredDimension(side, side)
        }

        private fun frame() = maxOf(1, ui.dp(1))

        override fun onDraw(canvas: Canvas) {
            val frame = frame()
            canvas.drawColor(pod.quiet)
            place.set(frame, frame, width - frame, height - frame)
            val picture = dots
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
        var share = 0f
            set(value) {
                if (field == value) return
                field = value
                invalidate()
            }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(pod.dim)
            paint.color = pod.progress
            canvas.drawRect(0f, 0f, width * share, height.toFloat(), paint)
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
            paint.color = if (isCharging) ui.look.foreground else pod.quiet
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
        private const val SCREEN = 428
        private const val DOTS = 86
    }
}
