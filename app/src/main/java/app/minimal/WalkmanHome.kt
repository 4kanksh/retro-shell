package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.AudioManager
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The home screen of the Walkman: a screen with either the favourite apps or the song, and the buttons below it.
 * The case behind it is a [WalkmanCase]. All sizes are in the units of [WalkmanPlan].
 */
@SuppressLint("ViewConstructor")
class WalkmanHome(
    context: Context,
    private val ui: Ui,
    private val walkman: Walkman,
    private val today: TextView,
    private val warning: TextView,
    private val actions: PlayerActions,
) : FrameLayout(context), PlayerHome {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val art = WalkmanScreen(walkman, ui.look.foreground, context.getString(R.string.pod_volume))
    override var frame: View? = null

    /** Null until the size is known. */
    private var plan: WalkmanPlan? = null
    private var above = 0
    private val pen = Pen()

    /** Where the children go, and how large their text is. */
    private val areas = mutableMapOf<View, Area>()
    private val texts = mutableListOf<Pair<TextView, Float>>()

    private val clock = ui.style(TextClock(context), Ui.BODY).apply {
        format12Hour = walkman.clockFormat
        format24Hour = "HH:mm"
        isAllCaps = true
        gravity = Gravity.CENTER
        setTextColor(walkman.quiet)
        setOnClickListener { actions.openClock() }
    }
    private val battery = View(context)
    private val rows = FrameLayout(context)
    private val strip = ui.text("").apply { setOnClickListener { showMusic(true) } }

    /** Covers the screen while it shows the song. The song itself is drawn below it. */
    private val song = View(context).apply {
        setOnClickListener { if (needsSetup) actions.setUpMusic() else actions.openMusic() }
        setOnLongClickListener {
            actions.openSettings()
            true
        }
    }
    private val keys = WalkmanKeys(context, walkman, ::press, ::hold, ::drawCase)

    private var apps: List<AppEntry> = emptyList()
    private var selected = 0
    private var isMusic = false
    private var needsSetup = false
    private var percent = 0
    private var fullToday: CharSequence = ""
    private var shown: Music.Track? = null
    private var isOnScreen = false
    private var source: Bitmap? = null
    private var cover: Bitmap? = null
    private val tick = Runnable { advance() }
    private var showsVolume = false
    private val hideVolume = Runnable {
        showsVolume = false
        advance()
    }

    init {
        setWillNotDraw(false)
        val screen = walkman.screen
        val header = Area(screen.left, screen.top, screen.right, walkman.listTop)
        val foot = Area(screen.left, screen.bottom - walkman.stripHeight, screen.right, screen.bottom)
        fun add(view: View, area: Area) {
            areas[view] = area
            addView(view)
        }
        add(today.apply { setOnClickListener { actions.openScreenTime() } }, Area(screen.left, header.top, walkman.clockMiddle - 40, header.bottom))
        add(clock, Area(walkman.clockMiddle - 40, header.top, walkman.clockMiddle + 40, header.bottom))
        add(battery, Area(screen.right - 50, header.top, screen.right, header.bottom))
        add(rows, Area(screen.left, walkman.listTop, screen.right, foot.top))
        add(strip, foot)
        // A warning takes the place of the song, which is still one button away.
        add(warning, foot)
        add(song, Area(screen.left, walkman.listTop, screen.right, screen.bottom))
        add(keys, Area(0f, walkman.glass.bottom, WalkmanPlan.WIDTH, WalkmanPlan.HEIGHT))
        listOf(today to walkman.todayText, clock to walkman.clockText, strip to walkman.stripText, warning to walkman.stripText).forEach { (view, size) ->
            texts += view to size
            view.includeFontPadding = false
            view.isSingleLine = true
            view.minHeight = 0
            if (view !== clock) {
                view.ellipsize = TextUtils.TruncateAt.END
                view.gravity = Gravity.CENTER_VERTICAL
            }
        }
        listOf(today, strip).forEach { it.setTextColor(walkman.quiet) }
        warning.setTextColor(ui.look.foreground)
        warning.setBackgroundColor(walkman.pick)
        showMusic(false)
    }

    // Sizes

    private fun px(units: Float) = (units * (plan?.unit ?: 0f)).roundToInt()

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        above = frame?.paddingTop ?: 0
        val whole = height + above + (frame?.paddingBottom ?: 0)
        // Only the keyboard makes this so low, and then the app list covers the player.
        if (width > 0 && height > 0) {
            val new = WalkmanPlan(width, whole, above)
            if (new.unit != plan?.unit || new.top != plan?.top || new.left != plan?.left) {
                plan = new
                (frame?.background as? WalkmanCase)?.arrange(above)
                arrange()
            }
        }
        areas.forEach { (view, area) ->
            view.measure(
                MeasureSpec.makeMeasureSpec(px(area.width), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(px(area.height), MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val plan = plan ?: return
        areas.forEach { (view, area) ->
            val x = (plan.left + area.left * plan.unit).roundToInt()
            val y = (plan.top + area.top * plan.unit).roundToInt() - above
            view.layout(x, y, x + view.measuredWidth, y + view.measuredHeight)
        }
    }

    private fun arrange() {
        texts.forEach { (view, size) -> view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * (plan?.unit ?: 0f)) }
        today.setPadding(px(10f), 0, 0, 0)
        strip.setPadding(px(36f), 0, px(10f), 0)
        warning.setPadding(px(16f), 0, px(10f), 0)
        sizeRows()
        fitToday()
        drawCover()
    }

    override fun isInUse(x: Float, y: Float) = keys.isHeld

    /** The case again, as it is behind the buttons. */
    private fun drawCase(canvas: Canvas) {
        val case = (frame?.background as? WalkmanCase)?.takeIf { !it.isCovered } ?: return
        canvas.save()
        canvas.translate(-keys.left.toFloat(), -(keys.top + above).toFloat())
        case.draw(canvas)
        canvas.restore()
    }

    // The line at the top

    override fun showBattery(percent: Int, isCharging: Boolean, description: String) {
        this.percent = percent
        battery.contentDescription = description
        invalidate()
    }

    override fun showToday(value: CharSequence?, description: CharSequence?) {
        fullToday = value ?: ""
        today.contentDescription = description
        fitToday()
        showParts()
    }

    /** Leaves out how often apps were opened if that would touch the clock. */
    private fun fitToday() {
        val room = px(areas.getValue(today).width - 14)
        val fits = plan == null || today.paint.measureText(fullToday.toString()) <= room
        today.text = if (fits) fullToday else fullToday.toString().substringBefore("  ")
    }

    // The two screens

    override fun comeHome() {
        select(0)
        showMusic(NowPlaying.current().isPlaying)
    }

    private fun showMusic(value: Boolean) {
        isMusic = value
        removeCallbacks(hideVolume)
        showsVolume = false
        refresh()
    }

    private fun showParts() {
        fun show(view: View, isShown: Boolean) {
            view.visibility = if (isShown) View.VISIBLE else View.GONE
        }
        show(song, isMusic)
        show(rows, !isMusic)
        show(strip, !isMusic)
        show(today, !isMusic && fullToday.isNotEmpty())
        // The home screen decides whether there is a warning, by its visibility. Its text stays when the song covers it.
        warning.alpha = if (isMusic) 0f else 1f
    }

    override fun showApps(new: List<AppEntry>) {
        apps = new
        rows.removeAllViews()
        new.forEachIndexed { index, app ->
            rows.addView(ui.text(app.name).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()), intArrayOf(walkman.quiet, ui.look.foreground),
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
        val unit = plan?.unit ?: return
        for (index in 0 until rows.childCount) {
            val row = rows.getChildAt(index) as TextView
            row.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (apps.isEmpty()) walkman.stripText else walkman.rowText) * unit)
            row.setPadding(px(16f), if (apps.isEmpty()) px(16f) else 0, px(34f), 0)
            val top = (index * walkman.rowHeight * unit).roundToInt()
            val bottom = ((index + 1) * walkman.rowHeight * unit).roundToInt()
            row.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, if (apps.isEmpty()) LayoutParams.WRAP_CONTENT else bottom - top).apply {
                topMargin = top
            }
        }
    }

    private fun select(index: Int) {
        selected = index.coerceIn(0, maxOf(0, apps.size - 1))
        if (apps.isEmpty()) return
        for (at in 0 until rows.childCount) {
            val row = rows.getChildAt(at)
            row.isSelected = at == selected
            row.background = if (at == selected) Highlight(walkman.pick, ui.look.foreground) { plan?.unit ?: 0f } else null
        }
    }

    // The buttons

    private fun press(key: Walkman.Key) = when (key) {
        Walkman.Key.UP -> move(-1)
        Walkman.Key.DOWN -> move(1)
        Walkman.Key.LEFT -> NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        Walkman.Key.RIGHT -> NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_NEXT)
        Walkman.Key.MIDDLE -> when {
            !isMusic -> apps.getOrNull(selected)?.let(actions.open) ?: Unit
            needsSetup -> actions.setUpMusic()
            else -> playOrPause()
        }
        Walkman.Key.BACK -> showMusic(!isMusic)
        Walkman.Key.OPTION -> if (isMusic) actions.openMusic() else apps.getOrNull(selected)?.let(actions.options) ?: Unit
    }

    /** False if holding this button does nothing more than pressing it. */
    private fun hold(key: Walkman.Key): Boolean {
        when (key) {
            Walkman.Key.MIDDLE -> playOrPause()
            Walkman.Key.BACK -> actions.openAllApps()
            Walkman.Key.OPTION -> actions.openSettings()
            else -> return false
        }
        return true
    }

    private fun playOrPause() = NowPlaying.pressOrSend(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    /** Down the list, or louder and quieter: up is louder. */
    private fun move(rows: Int) {
        if (!isMusic) return select(selected + rows)
        audio.changeVolume(-rows)
        showsVolume = true
        removeCallbacks(hideVolume)
        postDelayed(hideVolume, 1500)
        advance()
    }

    // The song

    override fun refresh() {
        val music = NowPlaying.current()
        val track = music.track
        shown = track
        needsSetup = track == null && MusicAccess.isMissing(context)
        strip.text = when {
            track == null -> context.getString(R.string.music_nothing)
            track.artist.isEmpty() -> track.title
            else -> context.getString(R.string.pod_song, track.title, track.artist)
        }
        strip.contentDescription = context.getString(R.string.pod_strip_description, strip.text)
        song.contentDescription = when {
            needsSetup -> context.getString(R.string.pod_setup)
            track == null -> context.getString(R.string.music_nothing_description)
            else -> context.getString(R.string.music_description, track.title, track.artist)
        }
        val picture = NowPlaying.details.cover.takeIf { track != null }
        if (picture !== source) {
            source = picture
            drawCover()
        }
        keys.describe(isMusic, music.isPlaying)
        showParts()
        advance()
    }

    private fun drawCover() {
        val size = px(art.picture.width)
        cover = if (size == 0) null else source?.let { runCatching { linedCover(it, size, null, maxOf(2, px(2f))) }.getOrNull() }
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        isOnScreen = isVisible
        if (isVisible) advance() else removeCallbacks(tick)
    }

    /** Moves the time once a second, but only while it can be seen. */
    private fun advance() {
        removeCallbacks(tick)
        invalidate()
        if (!isOnScreen) return
        val music = NowPlaying.current()
        if (music.track != shown) return refresh()
        if (music.isPlaying) postDelayed(tick, 1000)
    }

    private fun song(): WalkmanSong {
        val volume = if (showsVolume) audio.volume() else null
        val now = System.currentTimeMillis()
        val music = NowPlaying.current(now)
        val track = music.track ?: return WalkmanSong(
            title = context.getString(if (needsSetup) R.string.pod_setup else R.string.music_nothing),
            artist = context.getString(if (needsSetup) R.string.walkman_setup_body else R.string.music_open),
            volume = volume,
        )
        val details = NowPlaying.details
        return WalkmanSong(
            title = track.title,
            artist = track.artist,
            album = details.album,
            number = when {
                details.number <= 0 -> ""
                details.count < details.number -> details.number.toString()
                else -> context.getString(R.string.walkman_track, details.number, details.count)
            },
            position = Music.time(music.position(now)).padStart(5, '0'),
            length = if (track.length > 0) Music.time(track.length).padStart(5, '0') else "",
            progress = music.progress(now),
            isPlaying = music.isPlaying,
            volume = volume,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val plan = plan ?: return
        canvas.save()
        canvas.translate(plan.left, plan.top - above)
        canvas.scale(plan.unit, plan.unit)
        pen.canvas = canvas
        art.battery(pen, percent)
        if (isMusic) art.music(pen, song(), cover) else art.strip(pen)
        canvas.restore()
    }

    /** Behind the highlighted app, with an arrow at its end. */
    private class Highlight(colour: Int, private val bright: Int, private val unit: () -> Float) : SimpleDrawable() {
        private val pen = Pen()
        private val fill = Paint().apply { color = colour }

        override fun draw(canvas: Canvas) {
            val unit = unit()
            canvas.drawRect(bounds, fill)
            canvas.save()
            canvas.translate(bounds.right - 16 * unit, bounds.exactCenterY())
            canvas.scale(unit, unit)
            pen.canvas = canvas
            pen.arrow(0f, 0f, 6f, bright)
            canvas.restore()
        }
    }
}

/** The buttons of the Walkman. They are drawn on the case, so this only draws the one that is pressed, a little lower. */
@SuppressLint("ViewConstructor")
class WalkmanKeys(
    context: Context,
    private val walkman: Walkman,
    private val onPress: (Walkman.Key) -> Unit,
    private val onHold: (Walkman.Key) -> Boolean,
    private val drawCase: (Canvas) -> Unit,
) : FrameLayout(context) {
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var pressed: Walkman.Key? = null
        set(value) {
            if (value != null) {
                sunk = value
                pressedAt = SystemClock.uptimeMillis()
            } else if (field != null) {
                releasedAt = SystemClock.uptimeMillis()
            }
            field = value
            invalidate()
        }

    /** The button that was pressed last. It may still be coming up. */
    private var sunk: Walkman.Key? = null
    private var pressedAt = 0L
    private var releasedAt = 0L

    /** The press has already been used up by holding the button. */
    var isHeld = false
        private set

    private val holding = Runnable {
        val key = pressed ?: return@Runnable
        if (key == Walkman.Key.UP || key == Walkman.Key.DOWN) {
            isHeld = true
            repeat()
        } else if (onHold(key)) {
            isHeld = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            pressed = null
        }
    }
    private val repeating = Runnable { repeat() }

    /** Only for screen readers and keyboards, which need one thing to press for each button. A finger uses the drawing. */
    private val parts = Walkman.Key.entries.associateWith { key ->
        View(context).apply {
            isFocusable = true
            setOnClickListener { onPress(key) }
            if (key == Walkman.Key.MIDDLE || key == Walkman.Key.BACK || key == Walkman.Key.OPTION) setOnLongClickListener { onHold(key) }
        }
    }

    init {
        setWillNotDraw(false)
        parts.values.forEach { addView(it) }
    }

    fun describe(isMusic: Boolean, isPlaying: Boolean) = parts.forEach { (key, view) ->
        val label = when (key) {
            Walkman.Key.UP -> if (isMusic) R.string.walkman_louder else R.string.walkman_up
            Walkman.Key.DOWN -> if (isMusic) R.string.walkman_quieter else R.string.walkman_down
            Walkman.Key.LEFT -> R.string.music_previous
            Walkman.Key.RIGHT -> R.string.music_next
            Walkman.Key.MIDDLE -> if (!isMusic) R.string.walkman_open else if (isPlaying) R.string.music_pause else R.string.music_play
            Walkman.Key.BACK -> R.string.walkman_back
            Walkman.Key.OPTION -> if (isMusic) R.string.walkman_option_music else R.string.walkman_option
        }
        view.contentDescription = context.getString(label)
    }

    /** This view is as wide as the player, and starts at the lower edge of its glass. */
    private fun unit() = width / WalkmanPlan.WIDTH

    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) = parts.forEach { (key, view) ->
        val place = walkman.place(key)
        val x = place.x * unit()
        val y = (place.y - walkman.glass.bottom) * unit()
        val size = maxOf(place.radius, 24f) * unit()
        view.layout((x - size).roundToInt(), (y - size).roundToInt(), (x + size).roundToInt(), (y + size).roundToInt())
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility") // The parts can be clicked instead.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                release()
                val key = walkman.key(event.x / unit(), event.y / unit() + walkman.glass.bottom) ?: return false
                startX = event.x
                startY = event.y
                pressed = key
                postDelayed(holding, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (!isHeld && pressed != null && hypot(event.x - startX, event.y - startY) > slop * 2) release()
            MotionEvent.ACTION_UP -> {
                val key = pressed.takeIf { !isHeld }
                release()
                if (key != null) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onPress(key)
                }
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun repeat() {
        val key = pressed ?: return
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onPress(key)
        postDelayed(repeating, REPEAT)
    }

    private fun release() {
        removeCallbacks(holding)
        removeCallbacks(repeating)
        isHeld = false
        pressed = null
    }

    override fun onDetachedFromWindow() {
        release()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val key = sunk ?: return
        val now = SystemClock.uptimeMillis()
        val down = soft((now - pressedAt) / DOWN)
        // A short tap goes all the way down as well.
        val up = if (pressed != null) 0f else soft((now - maxOf(releasedAt, pressedAt + STAY)) / UP)
        if (up == 1f) {
            sunk = null
            return
        }
        canvas.save()
        canvas.scale(unit(), unit())
        canvas.translate(0f, -walkman.glass.bottom)
        val depth = down * (1 - up)
        when (key) {
            Walkman.Key.MIDDLE, Walkman.Key.BACK, Walkman.Key.OPTION -> drawCap(canvas, walkman.cap(key), depth)
            Walkman.Key.UP -> drawRing(canvas, 0f, -1f, depth)
            Walkman.Key.DOWN -> drawRing(canvas, 0f, 1f, depth)
            Walkman.Key.LEFT -> drawRing(canvas, -1f, 0f, depth)
            Walkman.Key.RIGHT -> drawRing(canvas, 1f, 0f, depth)
        }
        canvas.restore()
        if (down < 1f || pressed == null) postInvalidateOnAnimation()
    }

    /** The round button, slightly smaller and lower, with the shadow of the edge around it. */
    private fun drawCap(canvas: Canvas, cap: Round, depth: Float) {
        canvas.clipPath(circle(cap))
        moved(canvas, 0f, 0.8f * depth, 1 - 0.014f * depth, cap)
        shade.shader = RadialGradient(
            cap.x, cap.y + cap.radius * 0.03f, cap.radius, intArrayOf(dark(depth * flat), dark(depth * flat), dark(depth * (flat + edge))),
            floatArrayOf(0f, 0.9f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cap.x, cap.y, cap.radius, shade)
    }

    /** The ring goes down on the side of the arrow. [x] and [y] say which side that is. */
    private fun drawRing(canvas: Canvas, x: Float, y: Float, depth: Float) {
        val ring = walkman.cap(Walkman.Key.UP)
        val radius = ring.radius
        canvas.clipPath(circle(ring))
        for ((key, gap) in listOf(Walkman.Key.MIDDLE to 5f, Walkman.Key.BACK to 11.2f, Walkman.Key.OPTION to 11.2f)) {
            val cap = walkman.cap(key)
            canvas.clipOutPath(circle(Round(cap.x, cap.y, cap.radius + if (walkman.isSilver || key == Walkman.Key.MIDDLE) gap else 3.6f)))
        }
        canvas.save()
        // Only the arrow and the edge behind it move.
        val from = radius * 0.6f
        canvas.clipRect(
            ring.x + if (x > 0) from else -radius, ring.y + if (y > 0) from else -radius,
            ring.x + if (x < 0) -from else radius, ring.y + if (y < 0) -from else radius,
        )
        moved(canvas, -0.6f * x * depth, -0.6f * y * depth, 1f, ring)
        canvas.restore()
        shade.shader = LinearGradient(
            ring.x + x * radius * 0.05f, ring.y + y * radius * 0.05f, ring.x + x * radius * 0.9f, ring.y + y * radius * 0.9f,
            intArrayOf(dark(0f), dark(depth * flat * 0.16f), dark(depth * flat * 0.84f), dark(depth * flat)),
            floatArrayOf(0f, 0.25f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(ring.x, ring.y, radius, shade)
        val outer = radius + 8
        shade.shader = RadialGradient(
            ring.x - x * 8, ring.y - y * 8, outer, intArrayOf(dark(0f), dark(0f), dark(depth * edge)),
            floatArrayOf(0f, 1 - 4.8f / outer, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(ring.x, ring.y, radius, shade)
    }

    /** Draws the case with this place moved and scaled. */
    private fun moved(canvas: Canvas, x: Float, y: Float, scale: Float, place: Round) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale, place.x, place.y)
        // Back from units to the pixels of this view.
        canvas.translate(0f, walkman.glass.bottom)
        canvas.scale(1 / unit(), 1 / unit())
        drawCase(canvas)
        canvas.restore()
    }

    private val flat = if (walkman.isSilver) 0.06f else 0.10f
    private val edge = if (walkman.isSilver) 0.16f else 0.22f

    private fun dark(share: Float) = (share * 255).roundToInt() shl 24

    private fun circle(place: Round) = Path().apply { addCircle(place.x, place.y, place.radius, Path.Direction.CW) }

    /** From 0 to 1, slowly at both ends. */
    private fun soft(share: Float) = share.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        const val REPEAT = 130L

        /** Milliseconds for going down, before coming up, and for coming up. */
        const val DOWN = 60f
        const val STAY = 100L
        const val UP = 130f
    }
}
