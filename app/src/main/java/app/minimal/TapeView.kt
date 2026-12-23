package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup

/** The player of the Cassette theme: the song is written on the label by hand, and the keys are part of the cassette. */
@SuppressLint("ViewConstructor")
class TapeView(context: Context, private val look: Look, shades: Shades) : ViewGroup(context) {
    private val isDark = Color.luminance(look.background) < Color.luminance(look.foreground)
    private val isTwoColour = shades.isTwoColour
    private val paper = if (isDark) look.foreground else look.background
    private val ink = if (isDark) look.background else look.foreground
    private val shell = if (isDark) shades.soft else look.foreground
    private val mark = if (isTwoColour) paper else shades.middle
    private val colours = Cassette.Shade.entries.associateWith {
        when (it) {
            Cassette.Shade.NONE -> Color.TRANSPARENT
            Cassette.Shade.SHELL -> shell
            Cassette.Shade.EDGE, Cassette.Shade.HUB -> look.foreground
            Cassette.Shade.LABEL -> paper
            // Only navy has an accent of its own.
            Cassette.Shade.BAND -> if (!isDark) shades.soft else if (shades.accent == look.foreground) shades.middle else shades.accent
            Cassette.Shade.TAPE -> shades.middle
            Cassette.Shade.INSIDE -> look.background
            Cassette.Shade.MARK -> mark
        }
    }
    private val picture = Bitmap.createBitmap(Cassette.WIDTH, Cassette.HEIGHT, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(Cassette.WIDTH * Cassette.HEIGHT)
    /** Unfiltered, or the dots get soft edges. */
    private val solid = Paint().apply { isFilterBitmap = false }
    private val print = Paint().apply {
        typeface = resources.getFont(R.font.press_start_2p)
        color = ink
        isAntiAlias = false
    }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.nothing_you_could_do)
        color = ink
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val bounds = Rect()
    private val keys = listOf(
        Key(TapeKey.PREVIOUS, TapeKey.PREVIOUS_SYMBOL, R.string.music_previous, KeyEvent.KEYCODE_MEDIA_PREVIOUS),
        Key(TapeKey.PLAY, TapeKey.PLAY_SYMBOL, R.string.music_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
        Key(TapeKey.NEXT, TapeKey.NEXT_SYMBOL, R.string.music_next, KeyEvent.KEYCODE_MEDIA_NEXT),
    )
    private var dot = 1
    private var frame = 0
    private var artist = ""
    private var title = ""
    private var elapsed = ""
    private var left = ""

    /** Without the reels and the times, for a home screen that has no room for them. */
    var isSlim = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    init {
        setWillNotDraw(false)
        keys.forEach(::addView)
    }

    fun write(artist: String, title: String, isPlaying: Boolean) {
        this.artist = artist
        this.title = title
        keys[1].apply {
            symbol = if (isPlaying) TapeKey.PAUSE_SYMBOL else TapeKey.PLAY_SYMBOL
            contentDescription = context.getString(if (isPlaying) R.string.music_pause else R.string.music_play)
        }
        invalidate()
    }

    fun show(progress: Float, leftReel: Double, rightReel: Double, elapsed: String, left: String, frame: Int) {
        this.elapsed = elapsed
        this.left = left
        this.frame = frame
        Cassette.draw(progress, leftReel, rightReel).forEachIndexed { index, shade ->
            // Black and white show the areas in between as every other dot.
            pixels[index] = if (isTwoColour && (shade == Cassette.Shade.BAND || shade == Cassette.Shade.TAPE)) {
                if ((index % Cassette.WIDTH + index / Cassette.WIDTH) % 2 == 0) Color.WHITE else Color.BLACK
            } else {
                colours.getValue(shade)
            }
        }
        picture.setPixels(pixels, 0, Cassette.WIDTH, 0, 0, Cassette.WIDTH, Cassette.HEIGHT)
        invalidate()
    }

    private val hiddenRows get() = if (isSlim) Cassette.WINDOW.count() else 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wide = MeasureSpec.getSize(widthMeasureSpec)
        // Whole pixels keep every dot the same size.
        dot = (wide / Cassette.WIDTH).coerceAtLeast(1)
        setMeasuredDimension(wide, dot * (Cassette.HEIGHT - hiddenRows))
    }

    private val start get() = (width - dot * Cassette.WIDTH) / 2

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) = keys.forEach { key ->
        key.layout(start + key.part.left * dot, (TapeKey.TOP - hiddenRows) * dot, start + key.part.right * dot, height)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.translate(start.toFloat(), 0f)
        if (isSlim) {
            drawRows(canvas, 0, Cassette.WINDOW.first, 0)
            drawRows(canvas, Cassette.WINDOW.last + 1, Cassette.HEIGHT, Cassette.WINDOW.first)
        } else {
            drawRows(canvas, 0, Cassette.HEIGHT, 0)
            print(canvas, elapsed, 16, 73)
            print(canvas, left, 144, 73, isRight = true)
        }
        print(canvas, "A", 15, 11)
        handwrite(canvas, artist, 20f, 10.6f, 0.42f)
        handwrite(canvas, title, 32.2f, 8.8f, 0.34f)
    }

    private fun drawRows(canvas: Canvas, from: Int, until: Int, at: Int) = canvas.drawBitmap(
        picture,
        Rect(0, from, Cassette.WIDTH, until),
        Rect(0, at * dot, Cassette.WIDTH * dot, (at + until - from) * dot),
        solid,
    )

    /** Square letters. [x] and [top] are where the drawn part starts, or ends with [isRight]. */
    private fun print(canvas: Canvas, text: String, x: Int, top: Int, isRight: Boolean = false) {
        if (text.isEmpty()) return
        print.textSize = 8f * dot
        print.getTextBounds(text, 0, text.length, bounds)
        // Letters sit on the same line, whatever their own height.
        val from = if (isRight) x * dot - bounds.right else x * dot - bounds.left
        canvas.drawText(text, from.toFloat(), ((top + 7) * dot).toFloat(), print)
    }

    /** One line in marker, in the middle of the label or sliding if it is too long. */
    private fun handwrite(canvas: Canvas, text: String, baseline: Float, size: Float, pen: Float) {
        marker.textSize = size * dot
        marker.strokeWidth = pen * dot
        val room = (WRITING_RIGHT - WRITING_LEFT) * dot.toFloat()
        val wide = marker.measureText(text)
        canvas.save()
        canvas.clipRect(WRITING_LEFT * dot, 7 * dot, WRITING_RIGHT * dot, 36 * dot)
        val from = if (wide <= room) (room - wide) / 2 else -Sliding.offset((wide - room) / dot, frame) * dot
        canvas.translate(WRITING_LEFT * dot + from, baseline * dot)
        // Lower and more upright letters than the font has, as if written with a thick marker. Other scripts stay as they are.
        if (text.all { it.code < 0x250 }) {
            canvas.scale(1f, 0.87f)
            canvas.skew(0.27f, 0f)
        }
        canvas.drawText(text, 0f, 0f, marker)
        canvas.restore()
    }

    /** One of the three keys. It stands out a little, and sinks while it is pressed. */
    private inner class Key(val part: TapeKey, symbol: List<String>, label: Int, code: Int) : View(context) {
        var symbol = symbol
            set(value) {
                field = value
                invalidate()
            }

        init {
            contentDescription = context.getString(label)
            isFocusable = true
            setOnClickListener { NowPlaying.pressOrSend(context, code) }
        }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            fun paint(x: Int, y: Int, colour: Int) {
                solid.color = colour
                val startX = ((part.face - part.left + x) * dot).toFloat()
                val startY = ((part.top - TapeKey.TOP + y) * dot).toFloat()
                canvas.drawRect(startX, startY, startX + dot, startY + dot, solid)
            }
            val isSunk = isPressed || isFocused
            val down = if (isSunk) TapeKey.DEPTH else 0
            if (!isSunk) {
                for (y in 0 until part.height + TapeKey.DEPTH) for (x in 0 until TapeKey.WIDTH) {
                    if ((1..TapeKey.DEPTH).any { part.dots.getOrNull(y - it)?.get(x)?.equals('.') == false }) paint(x, y, mark)
                }
            }
            part.dots.forEachIndexed { y, row ->
                row.forEachIndexed { x, it -> if (it != '.') paint(x, y + down, if (it == '#') mark else shell) }
            }
            val startX = (TapeKey.WIDTH - symbol[0].length) / 2
            val startY = (part.height - symbol.size) / 2
            symbol.forEachIndexed { y, row -> row.forEachIndexed { x, it -> if (it == '#') paint(startX + x, startY + y + down, paper) } }
        }
    }

    private companion object {
        const val WRITING_LEFT = 25
        const val WRITING_RIGHT = 147
    }
}
