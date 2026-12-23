package app.minimal

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

/** The two themes with a music player. */
enum class MusicStyle(val id: String, val label: Int) {
    CASSETTE("cassette", R.string.music_cassette),
    RADIO("radio", R.string.music_radio),
}

/**
 * The way without notification access, for the sharing build: hears what Spotify plays. Spotify only says so if the user
 * turned on Device Broadcast Status in its settings.
 */
class MusicReceiver(private val onChange: () -> Unit) : BroadcastReceiver() {
    @SuppressLint("UnspecifiedRegisterReceiverFlag") // The flag doesn't exist before Android 13.
    fun register(context: Context) {
        val filter = IntentFilter(TRACK).apply { addAction(PLAYBACK) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(this, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(this, filter)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // The phone itself knows better.
        if (MusicAccess.isAllowed(context)) return
        // Any app could send this, so a message that can't be read is skipped.
        val changed = runCatching { read(intent) }.getOrNull() ?: return
        if (NowPlaying.set(changed, null)) onChange()
    }

    private fun read(intent: Intent): Music? {
        val now = System.currentTimeMillis()
        val since = intent.getLongExtra("timeSent", now).coerceIn(0, now)
        return when (intent.action) {
            TRACK -> {
                val title = intent.text("track").ifEmpty { return null }
                val length = Music.length(intent.getIntExtra("length", 0).toLong())
                NowPlaying.music.with(Music.Track(intent.text("id").ifEmpty { title }, title, intent.text("artist"), length, since))
            }
            PLAYBACK -> NowPlaying.music.with(
                Music.Playback(intent.getBooleanExtra("playing", false), intent.getIntExtra("playbackPosition", 0).toLong(), since),
            )
            else -> null
        }
    }

    private fun Intent.text(name: String) = getStringExtra(name).orEmpty().trim().take(200)

    companion object {
        private const val TRACK = "${NowPlaying.SPOTIFY}.metadatachanged"
        private const val PLAYBACK = "${NowPlaying.SPOTIFY}.playbackstatechanged"
    }
}

/** Explains the permission before the phone's settings open. Nothing is turned on without this. */
fun BaseActivity.askForMusic(ui: Ui) = ui.menu(
    getString(R.string.music_access_title),
    listOf(MenuItem(getString(R.string.control_agree)) {
        if (!MusicAccess.openPermission(this)) ui.message(getString(R.string.cannot_open))
    }),
    body = getString(R.string.music_access_body),
)

/** The music player on the home screen: a cassette or a radio, with three buttons below it. */
@SuppressLint("ViewConstructor")
class MusicWidget(
    context: Context,
    private val ui: Ui,
    val style: MusicStyle,
    private val onOpen: () -> Unit,
    private val onOptions: () -> Unit,
) : LinearLayout(context) {
    private val shades = checkNotNull(ui.look.shades)
    private val quietColour = shades.middle
    private val title = line(if (style == MusicStyle.RADIO) Ui.ROW else Ui.BODY)
    private val artist = line(Ui.BODY).apply { setTextColor(quietColour) }
    private val time = line(Ui.BODY).apply { setTextColor(quietColour) }
    private val status = line(Ui.BODY).apply { setTextColor(quietColour) }
    private val art = Art(context)
    private val heading = LinearLayout(context)
    private val details = LinearLayout(context)
    private val panel = ui.column()
    private val play = button(RockerKey.PLAY, RockerKey.PAUSE_SYMBOL, R.string.music_pause, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    private val tick = Runnable { advance() }
    private var frame = 0
    private var leftReel = 0.0
    private var rightReel = 0.0
    private var isOnScreen = false
    private var shown: Music.Track? = null

    /** Only the song and the buttons, for a home screen that has no room for more. */
    var isSlim = false
        set(value) {
            field = value
            val extra = if (value) View.GONE else View.VISIBLE
            art.visibility = extra
            details.visibility = extra
            if (style == MusicStyle.RADIO) heading.visibility = extra
        }

    init {
        orientation = VERTICAL
        panel.apply {
            background = GradientDrawable().apply {
                setColor(ui.look.background)
                setStroke(ui.dp(2), ui.look.foreground)
            }
            setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))
            setOnClickListener { onOpen() }
            setOnLongClickListener {
                onOptions()
                true
            }
        }
        val stretch = { LayoutParams(0, WRAP_CONTENT, 1f) }
        if (style == MusicStyle.RADIO) {
            heading.addView(status, stretch())
            heading.addView(time)
            panel.addView(heading)
            panel.addView(title, spaced(12))
            details.addView(artist, stretch())
            panel.addView(details, spaced(10))
            panel.addView(art, spaced(14))
        } else {
            // The label of the tape is filled, like the date.
            title.setTextColor(ui.look.background)
            title.setBackgroundColor(shades.accent)
            title.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
            heading.addView(title, stretch())
            panel.addView(heading)
            panel.addView(art, spaced(8))
            details.addView(artist, stretch())
            details.addView(time)
            panel.addView(details, spaced(10))
        }
        addView(panel, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(LinearLayout(context).apply {
            val previous = button(
                RockerKey.PREVIOUS, RockerKey.PREVIOUS_SYMBOL, R.string.music_previous, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            )
            val next = button(RockerKey.NEXT, RockerKey.NEXT_SYMBOL, R.string.music_next, KeyEvent.KEYCODE_MEDIA_NEXT)
            // The outer keys can be tapped all the way to the edge, which is much wider than they look.
            addView(previous, LayoutParams(0, ui.dp(48), 1f))
            addView(play, LayoutParams(ui.dp(2) * (RockerKey.WIDTH + 4), ui.dp(48)))
            addView(next, LayoutParams(0, ui.dp(48), 1f))
        }, spaced(8))
    }

    /** Without a song the player stays, with still reels or low bars. */
    fun refresh() {
        val music = NowPlaying.current()
        val track = music.track
        shown = track
        title.text = track?.title ?: context.getString(R.string.music_nothing)
        artist.text = track?.artist ?: context.getString(R.string.music_open)
        status.text = when {
            track == null -> context.getString(style.label)
            music.isPlaying -> context.getString(R.string.music_now_playing)
            else -> context.getString(R.string.music_paused)
        }
        panel.contentDescription = when (track) {
            null -> context.getString(R.string.music_nothing_description)
            else -> context.getString(R.string.music_description, track.title, track.artist)
        }
        play.symbol = if (music.isPlaying) RockerKey.PAUSE_SYMBOL else RockerKey.PLAY_SYMBOL
        play.contentDescription = context.getString(if (music.isPlaying) R.string.music_pause else R.string.music_play)
        advance()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        isOnScreen = isVisible
        if (isVisible) advance() else removeCallbacks(tick)
    }

    /** Moves the picture and the time, and comes back only as often as something changes. */
    private fun advance() {
        removeCallbacks(tick)
        if (!isOnScreen) return
        val now = System.currentTimeMillis()
        val music = NowPlaying.current(now)
        if (music.track != shown) return refresh()
        val length = music.track?.length ?: 0
        val label = when {
            music.track == null -> ""
            length > 0 -> "${Music.time(music.position(now))} / ${Music.time(length)}"
            else -> Music.time(music.position(now))
        }
        if (time.text.toString() != label) time.text = label
        val moves = music.isPlaying && !isSlim && ValueAnimator.areAnimatorsEnabled()
        val progress = music.progress(now)
        if (moves) {
            frame++
            val (left, right) = Cassette.turns(progress, FRAME / 1000.0)
            leftReel = (leftReel + left) % 1
            rightReel = (rightReel + right) % 1
        }
        art.show(progress, music.isPlaying)
        if (music.isPlaying) postDelayed(tick, if (moves) FRAME else 1000)
    }

    private fun line(size: Int): TextView = ui.text("", size).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun spaced(top: Int) = LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(top) }

    private fun button(part: RockerKey, symbol: List<String>, label: Int, key: Int) = Key(context, part, symbol).apply {
        contentDescription = context.getString(label)
        setOnClickListener { NowPlaying.pressOrSend(context, key) }
    }

    /** One of the three keys. It stands out a little, and sinks while it is pressed. */
    private inner class Key(context: Context, private val part: RockerKey, symbol: List<String>) : View(context) {
        private val edge = Paint().apply { color = quietColour }
        private val face = Paint().apply { color = shades.soft }
        private val mark = Paint().apply { color = shades.accent }

        var symbol = symbol
            set(value) {
                field = value
                invalidate()
            }

        init {
            isClickable = true
            isFocusable = true
        }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val dot = ui.dp(2)
            val keyWidth = RockerKey.WIDTH * dot
            // The outer keys sit against the middle one.
            val left = when (part) {
                RockerKey.PREVIOUS -> width - keyWidth
                RockerKey.PLAY -> (width - keyWidth) / 2
                RockerKey.NEXT -> 0
            }
            val top = (height - (part.height + RockerKey.DEPTH) * dot) / 2
            fun paint(x: Int, y: Int, paint: Paint) {
                val startX = (left + x * dot).toFloat()
                val startY = (top + y * dot).toFloat()
                canvas.drawRect(startX, startY, startX + dot, startY + dot, paint)
            }
            val sunk = isPressed || isFocused
            val down = if (sunk) RockerKey.SINK else 0
            if (!sunk) {
                for (y in 0 until part.height + RockerKey.DEPTH) for (x in 0 until RockerKey.WIDTH) {
                    val isSide = (1..RockerKey.DEPTH).any { part.dots.getOrNull(y - it)?.get(x)?.equals('.') == false }
                    // Black and white show the side as every other dot.
                    if (isSide && part.dots.getOrNull(y)?.get(x) != 'o' && (!shades.isTwoColour || (x + y) % 2 == 0)) paint(x, y, edge)
                }
            }
            part.dots.forEachIndexed { y, row ->
                row.forEachIndexed { x, dotMark -> if (dotMark != '.') paint(x, y + down, if (dotMark == '#') edge else face) }
            }
            val startX = (RockerKey.WIDTH - symbol[0].length) / 2
            val startY = (part.height - symbol.size) / 2
            symbol.forEachIndexed { y, row ->
                row.forEachIndexed { x, dotMark -> if (dotMark == '#') paint(startX + x, startY + y + down, mark) }
            }
        }
    }

    /** The turning reels or the jumping bars, made of square dots. */
    private inner class Art(context: Context) : View(context) {
        private val line = Paint().apply { color = ui.look.foreground }
        private val tape = Paint().apply { color = shades.middle }
        private var progress = 0f
        private var playing = false

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun show(progress: Float, playing: Boolean) {
            this.progress = progress
            this.playing = playing
            invalidate()
        }

        override fun onMeasure(width: Int, height: Int) {
            val wide = MeasureSpec.getSize(width)
            val high = if (style == MusicStyle.RADIO) ui.dp(5) * Bars.HIGHEST else dot(wide) * Cassette.HEIGHT
            setMeasuredDimension(wide, high)
        }

        private fun dot(wide: Int) = (wide / Cassette.WIDTH).coerceAtLeast(1)

        override fun onDraw(canvas: Canvas) = if (style == MusicStyle.RADIO) drawBars(canvas) else drawCassette(canvas)

        private fun drawBars(canvas: Canvas) {
            val step = width / Bars.COUNT
            val gap = ui.dp(2)
            val high = ui.dp(5)
            val heights = if (playing) Bars.heights(frame / 2) else List(Bars.COUNT) { 1 }
            heights.forEachIndexed { bar, count ->
                repeat(count) { block ->
                    val left = (bar * step).toFloat()
                    val bottom = (height - block * high).toFloat()
                    canvas.drawRect(left, bottom - high + gap, left + step - gap, bottom, line)
                }
            }
        }

        private fun drawCassette(canvas: Canvas) {
            val dot = dot(width).toFloat()
            val start = (width - dot * Cassette.WIDTH) / 2
            Cassette.draw(progress, leftReel, rightReel).forEachIndexed { y, row ->
                row.forEachIndexed { x, mark ->
                    // Black and white show the tape as every other dot.
                    val solid = mark == '#' || (mark == 'o' && (!shades.isTwoColour || (x + y) % 2 == 0))
                    if (solid) {
                        val left = start + x * dot
                        canvas.drawRect(left, y * dot, left + dot, (y + 1) * dot, if (mark == '#') line else tape)
                    }
                }
            }
        }
    }

    private companion object {
        const val FRAME = 80L
    }
}
