package app.minimal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.hypot

/** The click wheel: a ring that turns under the finger and can be pressed on four sides, around a round button. */
@SuppressLint("ViewConstructor")
class PodWheel(
    context: Context,
    private val pod: Pod,
    private val onTurn: (Int) -> Unit,
    private val onPress: (Wheel.Part) -> Unit,
) : FrameLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specks = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grain(pod.buttonGrain) }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val word = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = when {
            pod.body == null -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> systemFont("Roboto-Regular.ttf", if (pod.hasLightWheel) 400 else 700)
        }
        textAlign = Paint.Align.CENTER
        letterSpacing = if (pod.body == null || pod.hasLightWheel) 0.05f else 0f
        color = pod.symbol
    }
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var turn: Wheel.Turn? = null
    private var startX = 0f
    private var startY = 0f
    private var isMoved = false
    private var pressed: Wheel.Part? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Only for screen readers and keyboards, which need one thing to press for each part. A finger uses the wheel itself. */
    private val parts = Wheel.Part.entries.associateWith { part ->
        View(context).apply {
            isFocusable = true
            setOnClickListener { onPress(part) }
        }
    }

    init {
        setWillNotDraw(false)
        parts.values.forEach { addView(it) }
        describe(isPlaying = false)
    }

    fun describe(isPlaying: Boolean) = parts.forEach { (part, view) ->
        val label = when (part) {
            Wheel.Part.MENU -> R.string.pod_menu_description
            Wheel.Part.NEXT -> R.string.music_next
            Wheel.Part.PREVIOUS -> R.string.music_previous
            Wheel.Part.PLAY -> if (isPlaying) R.string.music_pause else R.string.music_play
            Wheel.Part.BUTTON -> R.string.pod_button_description
        }
        view.contentDescription = context.getString(label)
    }

    /** False in the corners, which belong to the case. */
    fun covers(x: Float, y: Float) = hypot(x - width / 2f, y - height / 2f) <= width / 2f

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val size = (right - left) * 3 / 10
        val middle = (right - left) / 2
        val away = (right - left) * 34 / 100
        parts.forEach { (part, view) ->
            val x = middle + if (part == Wheel.Part.NEXT) away else if (part == Wheel.Part.PREVIOUS) -away else 0
            val y = middle + if (part == Wheel.Part.PLAY) away else if (part == Wheel.Part.MENU) -away else 0
            view.layout(x - size / 2, y - size / 2, x + size / 2, y + size / 2)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility") // The parts can be clicked instead.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x * 2 / width - 1
        val y = event.y * 2 / height - 1
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val part = Wheel.part(x, y) ?: return false
                startX = event.x
                startY = event.y
                isMoved = false
                pressed = part
                turn = if (part == Wheel.Part.BUTTON) null else Wheel.Turn(x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isMoved && hypot(event.x - startX, event.y - startY) > slop * 2) {
                    isMoved = true
                    pressed = null
                }
                val steps = turn?.moveTo(x, y) ?: 0
                if (steps != 0) {
                    pressed = null
                    onTurn(steps)
                }
            }
            MotionEvent.ACTION_UP -> {
                val part = pressed.takeIf { turn?.hasTurned != true }
                pressed = null
                turn = null
                if (part != null) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onPress(part)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = null
                turn = null
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val size = width.toFloat()
        val middle = size / 2
        val unit = size / 340
        disc(canvas, middle, middle - unit, unit, pod.wheelTop, pod.wheelBottom, bright = 0x1A)
        canvas.save()
        canvas.translate(middle, middle)
        canvas.scale(unit, unit)
        paint.shader = null
        Wheel.Part.entries.forEach { part ->
            paint.color = pod.symbol
            paint.alpha = if (part == pressed) 110 else 255
            word.alpha = paint.alpha
            when (part) {
                Wheel.Part.MENU -> {
                    word.textSize = 21f
                    canvas.drawText(context.getString(R.string.pod_menu), 0f, -115.5f, word)
                }
                Wheel.Part.NEXT -> canvas.drawPath(SKIP, paint)
                Wheel.Part.PREVIOUS -> {
                    canvas.save()
                    canvas.scale(-1f, 1f)
                    canvas.drawPath(SKIP, paint)
                    canvas.restore()
                }
                Wheel.Part.PLAY -> canvas.drawPath(PLAY, paint)
                Wheel.Part.BUTTON -> Unit
            }
        }
        canvas.restore()
        val radius = middle * pod.button
        disc(canvas, middle, radius, unit, pod.buttonTop, pod.buttonBottom, bright = 0x26)
        if (pod.hasGrain) canvas.drawCircle(middle, middle, radius, specks)
        if (pod.ring != 0) {
            edge.strokeWidth = unit * 1.6f
            edge.color = pod.ring
            canvas.drawCircle(middle, middle, radius, edge)
        }
        if (pressed == Wheel.Part.BUTTON) {
            paint.shader = null
            paint.color = 0x40000000
            canvas.drawCircle(middle, middle, radius, paint)
        }
    }

    /** A disc with a dark outline, and a light edge where the light from above meets it. */
    private fun disc(canvas: Canvas, middle: Float, radius: Float, unit: Float, top: Int, bottom: Int, bright: Int) {
        paint.color = -0x1000000
        paint.shader = LinearGradient(
            middle + radius * 0.3f, middle - radius, middle - radius * 0.3f, middle + radius, top, bottom, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(middle, middle, radius, paint)
        if (pod.hasLightWheel) {
            edge.strokeWidth = unit * 1.1f
            edge.color = 0x61000000
            return canvas.drawCircle(middle, middle, radius, edge)
        }
        edge.strokeWidth = unit * 1.6f
        edge.shader = LinearGradient(
            0f, middle - radius, 0f, middle + radius, (bright shl 24) or 0xFFFFFF, 0x59000000, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(middle, middle, radius - unit * 1.6f, edge)
        edge.shader = null
        edge.strokeWidth = unit
        edge.color = 0x99000000.toInt()
        canvas.drawCircle(middle, middle, radius, edge)
    }

    /** The symbols, around the middle of a wheel that is 340 wide. */
    private companion object {
        fun shape(middleX: Float, middleY: Float, build: Path.() -> Unit) = Path().apply {
            build()
            val scale = 19f / 22
            transform(android.graphics.Matrix().apply {
                setTranslate(-17f, -11f)
                postScale(scale, scale)
                postTranslate(middleX, middleY)
            })
        }

        fun Path.triangle(left: Float, right: Float) {
            moveTo(left, 0f)
            lineTo(right, 11f)
            lineTo(left, 22f)
            close()
        }

        val SKIP = shape(116f, 0f) {
            triangle(0f, 14f)
            triangle(14f, 28f)
            addRect(29f, 0f, 33f, 22f, Path.Direction.CW)
        }
        val PLAY = shape(0f, 123f) {
            triangle(0f, 16f)
            addRect(20f, 0f, 25f, 22f, Path.Direction.CW)
            addRect(29f, 0f, 34f, 22f, Path.Direction.CW)
        }
    }
}
