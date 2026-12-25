package app.minimal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private fun rgba(red: Int, green: Int, blue: Int, solid: Double = 1.0) = Color.argb((solid * 255).roundToInt(), red, green, blue)

private fun fade(x0: Float, y0: Float, x1: Float, y1: Float, vararg stops: Pair<Float, Int>) = LinearGradient(
    x0, y0, x1, y1, IntArray(stops.size) { stops[it].second }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP,
)

/** Fine dark and light specks, like metal or matt plastic. Each is [cell] units wide. */
private fun specks(strength: Double, cell: Float, seed: Long): Paint {
    val dice = Dice(seed)
    val side = 256
    val dots = IntArray(side * side) {
        val value = (dice.next() + dice.next() + dice.next()) / 1.5 - 1
        val shade = if (value > 0) 255 else 0
        rgba(shade, shade, shade, abs(value) * strength)
    }
    val tile = Bitmap.createBitmap(dots, side, side, Bitmap.Config.ARGB_8888)
    return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(cell, cell) })
        }
    }
}

/** Reads a drawing such as "M0 0 L10 5 Q12 8 14 5 Z". */
private fun shape(drawing: String) = Path().apply {
    for (step in Regex("[MLQZ][^MLQZ]*").findAll(drawing)) {
        val at = Regex("-?[0-9.]+").findAll(step.value).map { it.value.toFloat() }.toList()
        when (step.value[0]) {
            'M' -> moveTo(at[0], at[1])
            'L' -> lineTo(at[0], at[1])
            'Q' -> quadTo(at[0], at[1], at[2], at[3])
            else -> close()
        }
    }
}

/** Draws on its [canvas], in units. Every shape is filled with the last [ink], every line is drawn with the last [edge]. */
class Pen {
    lateinit var canvas: Canvas
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val letters = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = FONT
        strokeJoin = Paint.Join.ROUND
    }

    fun ink(colour: Int) {
        fill.shader = null
        fill.color = colour
    }

    fun ink(shader: Shader) {
        fill.color = Color.BLACK
        fill.shader = shader
    }

    fun edge(width: Float, colour: Int) {
        line.strokeWidth = width
        line.color = colour
    }

    fun disc(x: Float, y: Float, radius: Float, paint: Paint = fill) = canvas.drawCircle(x, y, radius, paint)
    fun ring(x: Float, y: Float, radius: Float) = canvas.drawCircle(x, y, radius, line)
    fun box(x: Float, y: Float, width: Float, height: Float) = canvas.drawRect(x, y, x + width, y + height, fill)
    fun frame(x: Float, y: Float, width: Float, height: Float, radius: Float = 0f) =
        canvas.drawRoundRect(x, y, x + width, y + height, radius, radius, line)

    fun round(x: Float, y: Float, width: Float, height: Float, radius: Float) =
        canvas.drawRoundRect(x, y, x + width, y + height, radius, radius, fill)

    fun oval(x: Float, y: Float, across: Float, down: Float, turned: Float = 0f, isLine: Boolean = false) = inside(x, y) {
        canvas.rotate(turned)
        canvas.scale(1f, down / across)
        canvas.drawCircle(0f, 0f, across, if (isLine) line else fill)
    }

    /** From one angle to another, clockwise from the right, in radians. */
    fun arc(x: Float, y: Float, radius: Float, from: Double, to: Double) = canvas.drawArc(
        x - radius, y - radius, x + radius, y + radius, (from * 180 / PI).toFloat(), ((to - from) * 180 / PI).toFloat(), false, line,
    )

    fun shape(vararg points: Float) = canvas.drawPath(corners(points).apply { close() }, fill)
    fun lines(vararg points: Float) = canvas.drawPath(corners(points), line)
    fun fill(path: Path) = canvas.drawPath(path, fill)
    fun trace(path: Path) = canvas.drawPath(path, line)
    fun cover(area: RectF, paint: Paint? = null) = canvas.drawRect(area, paint ?: fill)

    private fun corners(points: FloatArray) = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    }

    /** Draws with this place as the middle, and optionally larger or turned by quarters. */
    fun inside(x: Float, y: Float, scaleX: Float = 1f, scaleY: Float = scaleX, quarters: Int = 0, draw: () -> Unit) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scaleX, scaleY)
        canvas.rotate(quarters * 90f)
        draw()
        canvas.restore()
    }

    fun within(area: Area, draw: () -> Unit) {
        canvas.save()
        canvas.clipRect(area.left, area.top, area.right, area.bottom)
        draw()
        canvas.restore()
    }

    /** Only inside this circle. */
    fun clip(place: Round, radius: Float, draw: () -> Unit) {
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(place.x, place.y, radius, Path.Direction.CW) })
        draw()
        canvas.restore()
    }

    fun picture(picture: Bitmap, area: Area) =
        canvas.drawBitmap(picture, null, RectF(area.left, area.top, area.right, area.bottom), PICTURE)

    /** The word fills the width from [x0] to [x1]. Its capitals are [capital] high, around the height [y]. */
    fun word(text: String, x0: Float, x1: Float, y: Float, capital: Float, colour: Int, bold: Float = 0f) {
        letters.textSize = 100f
        val path = Path()
        letters.getTextPath(text, 0, text.length, 0f, 0f, path)
        val bounds = RectF()
        @Suppress("DEPRECATION")
        path.computeBounds(bounds, true)
        val scale = (x1 - x0) / bounds.width()
        stretched(path, x0 - bounds.left * scale, y + capital / 2, scale, capital / (100 * CAPITAL), colour, bold)
    }

    /** The name of the maker, in the same way. */
    fun name(x0: Float, x1: Float, y: Float, capital: Float, colour: Int) =
        stretched(NAME, x0, y + capital / 2, (x1 - x0) / NAME_WIDTH, capital / 1000, colour, bold = 42f)

    private fun stretched(path: Path, x: Float, y: Float, scaleX: Float, scaleY: Float, colour: Int, bold: Float) = inside(x, y, scaleX, scaleY) {
        ink(colour)
        fill(path)
        if (bold > 0) {
            edge(bold, colour)
            trace(path)
        }
    }

    /** One line of text with capitals of this height around [y]. What doesn't fit ends in dots. */
    fun text(
        text: String, x: Float, y: Float, capital: Float, colour: Int, room: Float = 400f, bold: Float = 0f, side: Paint.Align = Paint.Align.LEFT,
    ) {
        letters.textSize = capital / CAPITAL
        letters.color = colour
        letters.textAlign = side
        letters.style = if (bold > 0) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
        letters.strokeWidth = letters.textSize * bold / 100
        val shown = TextUtils.ellipsize(text, letters, room, TextUtils.TruncateAt.END).toString()
        canvas.drawText(shown, x, y + capital / 2, letters)
        letters.style = Paint.Style.FILL
    }

    // Symbols

    /** Points right, or a number of quarters further. */
    fun arrow(x: Float, y: Float, size: Float, colour: Int, quarters: Int = 0) = inside(x, y, quarters = quarters) {
        ink(colour)
        shape(size, 0f, -size * 0.8f, -size * 0.75f, -size * 0.8f, size * 0.75f)
    }

    fun skip(x: Float, y: Float, size: Float, colour: Int, isBack: Boolean = false) = inside(x, y, if (isBack) -1f else 1f, 1f) {
        arrow(-size * 0.55f, 0f, size * 0.75f, colour)
        arrow(size * 0.6f, 0f, size * 0.75f, colour)
        box(size * 1.25f, -size * 0.58f, size * 0.28f, size * 1.16f)
    }

    fun pause(x: Float, y: Float, size: Float, colour: Int) {
        ink(colour)
        for (left in listOf(-0.5f, 0.16f)) box(x + size * left, y - size * 0.62f, size * 0.36f, size * 1.24f)
    }

    fun note(x: Float, y: Float, size: Float, colour: Int) = inside(x, y, size / 24) {
        ink(colour)
        shape(7f, 1f, 23f, 1f, 23f, 6f, 7f, 6f)
        edge(2.4f, colour)
        lines(8.2f, 3f, 8.2f, 20f)
        lines(21.8f, 3f, 21.8f, 18f)
        oval(5f, 20f, 4.4f, 3.3f, turned = -20f)
        oval(18.6f, 18.4f, 4.4f, 3.3f, turned = -20f)
    }

    fun person(x: Float, y: Float, size: Float, colour: Int) = inside(x, y, size / 24) {
        ink(colour)
        disc(12f, 7f, 6f)
        box(9.4f, 11f, 5.2f, 6f)
        fill(SHOULDERS)
    }

    fun record(x: Float, y: Float, size: Float, colour: Int, hole: Int, isFlat: Boolean) {
        val middle = size / 2
        val turned = if (isFlat) 0f else -40f
        ink(colour)
        oval(x + middle, y + middle, size * 0.54f, size * if (isFlat) 0.44f else 0.36f, turned)
        ink(hole)
        oval(x + middle, y + middle, size * 0.17f, size * if (isFlat) 0.14f else 0.10f, turned)
        if (!isFlat) return
        edge(size * 0.05f, hole)
        oval(x + middle, y + middle, size * 0.34f, size * 0.27f, isLine = true)
    }

    companion object {
        val FONT by lazy { systemFont("Roboto-Regular.ttf", 400) }

        /** How high the capitals of that font are. */
        const val CAPITAL = 0.711f
        private val PICTURE = Paint(Paint.FILTER_BITMAP_FLAG)
        private val SHOULDERS = shape("M1 23 Q2 15.5 12 15.5 Q22 15.5 23 23 Z")
        private const val NAME_WIDTH = 4171f
        private val NAME by lazy {
            shape(
                "M623 -924 L686 -1013 L734 -1013 L740 -667 L679 -667 Q632 -816 544 -890 Q457 -964 352 -964 Q262 -964 205 -915 " +
                    "Q149 -866 149 -798 Q149 -757 171 -723 Q193 -690 243 -666 Q293 -642 417 -616 Q563 -586 618 -561 Q706 -522 750 -457 Q794 " +
                    "-393 794 -300 Q794 -162 698 -79 Q584 20 414 20 Q258 20 128 -89 L49 10 L0 10 L0 -360 L59 -360 Q147 -43 419 -43 Q529 -43 " +
                    "591 -94 Q652 -145 652 -222 Q652 -275 625 -311 Q598 -348 542 -370 Q510 -382 387 -408 Q222 -445 151 -484 Q80 -523 47 " +
                    "-579 Q14 -636 14 -717 Q14 -853 106 -939 Q197 -1026 352 -1026 Q500 -1026 623 -924 Z M1433 -1026 Q1575 -1026 1694 -957 " +
                    "Q1813 -889 1880 -771 Q1947 -653 1947 -505 Q1947 -280 1800 -130 Q1652 20 1435 20 Q1290 20 1175 -48 Q1061 -116 995 -232 " +
                    "Q928 -348 928 -502 Q928 -730 1074 -878 Q1219 -1026 1433 -1026 Z M1437 -961 Q1357 -961 1298 -916 Q1239 -872 1204 -773 " +
                    "Q1169 -675 1169 -503 Q1169 -323 1201 -230 Q1233 -137 1295 -92 Q1356 -47 1438 -47 Q1559 -47 1632 -151 Q1704 -255 1704 " +
                    "-512 Q1704 -692 1673 -782 Q1642 -872 1580 -916 Q1519 -961 1437 -961 Z M2066 -1000 L2376 -1000 L2918 -314 L2918 -780 " +
                    "Q2918 -849 2878 -891 Q2839 -932 2767 -937 L2767 -1000 L3132 -1000 L3132 -937 Q3055 -929 3022 -891 Q2989 -854 2989 -780 " +
                    "L2989 0 L2911 0 L2295 -790 L2295 -243 Q2295 -149 2338 -106 Q2381 -63 2444 -63 L2461 -63 L2461 0 L2057 0 L2057 -63 " +
                    "L2085 -63 Q2145 -63 2185 -110 Q2226 -158 2226 -232 L2226 -878 Q2181 -937 2110 -937 L2066 -937 L2066 -1000 Z M3162 " +
                    "-1000 L3659 -1000 L3659 -937 L3590 -937 Q3554 -937 3540 -928 Q3525 -919 3525 -904 Q3525 -887 3538 -865 L3746 -507 " +
                    "L3892 -798 Q3910 -834 3910 -864 Q3910 -898 3886 -918 Q3863 -937 3815 -937 L3784 -937 L3784 -1000 L4171 -1000 L4171 " +
                    "-937 Q4104 -936 4064 -910 Q4023 -885 3995 -829 L3794 -432 L3794 -118 Q3794 -90 3809 -76 Q3824 -63 3857 -63 L3960 -63 " +
                    "L3960 0 L3412 0 L3412 -63 L3515 -63 Q3550 -63 3565 -76 Q3579 -89 3579 -118 L3579 -397 L3310 -860 Q3284 -905 3255 -921 " +
                    "Q3226 -937 3183 -937 L3162 -937 L3162 -1000 Z",
            )
        }
    }
}

/** The case of the player, which fills the whole phone screen behind everything else. */
class WalkmanCase(private val walkman: Walkman, screen: Int) : Case(screen) {
    private var above = 0
    private val fine = if (walkman.isSilver) specks(0.13, 0.8f, 7) else specks(0.055, 0.8f, 23)
    private val rough = if (walkman.isSilver) specks(0.07, 1.7f, 77) else null
    private val button = specks(0.09, 0.9f, 152)
    private val centre = specks(0.17, 0.9f, 31)
    private val centreRough = specks(0.08, 2f, 5)

    /** How many pixels at the top belong to the camera. */
    fun arrange(above: Int) {
        if (this.above == above) return
        this.above = above
        invalidateSelf()
    }

    override fun paint(canvas: Canvas) {
        val plan = WalkmanPlan(bounds.width(), bounds.height(), above)
        // The edges of the phone, in units.
        val edges = RectF(
            -plan.left / plan.unit, -plan.top / plan.unit,
            (bounds.width() - plan.left) / plan.unit, (bounds.height() - plan.top) / plan.unit,
        )
        canvas.save()
        canvas.translate(plan.left, plan.top)
        canvas.scale(plan.unit, plan.unit)
        val pen = Pen().also { it.canvas = canvas }
        if (walkman.isSilver) pen.silver(edges) else pen.black(edges)
        canvas.restore()
    }

    private fun Pen.silver(edges: RectF) {
        ink(
            fade(
                edges.left, 0f, edges.right, 0f, 0f to rgba(112, 119, 114), 0.03f to rgba(133, 140, 134), 0.048f to rgba(165, 170, 166),
                0.062f to rgba(186, 190, 186), 0.078f to rgba(150, 156, 152), 0.10f to rgba(137, 144, 140), 0.35f to rgba(122, 130, 123),
                0.90f to rgba(115, 125, 119), 0.94f to rgba(107, 116, 112), 0.96f to rgba(92, 101, 98), 0.98f to rgba(76, 83, 82),
                1f to rgba(54, 60, 61),
            ),
        )
        cover(edges)
        ink(
            fade(
                0f, edges.top, 0f, edges.bottom, 0f to rgba(215, 217, 210, 0.36), 0.10f to rgba(205, 207, 200, 0.32),
                0.55f to rgba(200, 204, 196, 0.22), 0.85f to rgba(200, 204, 196, 0.0), 1f to rgba(200, 204, 196, 0.0),
            ),
        )
        cover(edges)
        cover(edges, fine)
        rough?.let { cover(edges, it) }
        end(edges, isTop = true)
        end(edges, isTop = false)

        name(159f, 273f, walkman.y(99f) + 1, 19f, INK)
        val glass = walkman.glass
        ink(rgba(225, 230, 225, 0.35))
        round(glass.left, glass.top + 1.4f, glass.width, glass.height, 15f)
        ink(0xFF060609.toInt())
        round(glass.left, glass.top, glass.width, glass.height, 15f)
        edge(1.5f, rgba(20, 24, 25, 0.8))
        frame(glass.left, glass.top, glass.width, glass.height, 15f)
        val screen = walkman.screen
        ink(fade(0f, screen.top, 0f, screen.bottom, 0f to 0xFF111116.toInt(), 0.8f to 0xFF0D0D13.toInt(), 1f to 0xFF171826.toInt()))
        box(screen.left, screen.top, screen.width, screen.height)
        silverButtons()
    }

    /** The case bends away at the top and at the bottom. */
    private fun Pen.end(edges: RectF, isTop: Boolean) {
        val wide = edges.width() / WalkmanPlan.WIDTH
        fun x(at: Int) = edges.left + at * wide
        fun y(at: Int) = if (isTop) edges.top + at else edges.bottom - WalkmanPlan.HEIGHT + at
        val (side, bend, middle) = if (isTop) Triple(56, 34, 1) else Triple(922, 941, 971)
        val near = if (isTop) bend + 3 else bend - 3
        fun Path.line() {
            moveTo(x(-4), y(side))
            quadTo(x(1), y(near), x(24), y(bend))
            quadTo(x(216), y(middle), x(408), y(bend))
            quadTo(x(431), y(near), x(436), y(side))
        }
        val outer = if (isTop) edges.top else edges.bottom
        ink(
            if (isTop) {
                fade(0f, outer, 0f, outer + 40, 0f to rgba(18, 24, 24, 0.40), 1f to rgba(18, 24, 24, 0.13))
            } else {
                fade(0f, outer - 35, 0f, outer, 0f to rgba(18, 24, 24, 0.20), 1f to rgba(18, 24, 24, 0.46))
            },
        )
        fill(Path().apply {
            line()
            lineTo(x(436), outer)
            lineTo(x(-4), outer)
            close()
        })
        edge(1.5f, if (isTop) rgba(232, 236, 230, 0.20) else rgba(210, 218, 212, 0.12))
        trace(Path().apply { line() })
    }

    private fun Pen.silverButtons() {
        val scale = 0.757f
        val x = walkman::lowerX
        val y = walkman::y
        val middle = walkman.middle
        fun groove(at: Float, down: Float, radius: Float, thick: Float) {
            edge(thick + 1.6f, rgba(205, 212, 206, 0.42))
            ring(at, down + 1, radius)
            edge(thick, 0xFF15191B.toInt())
            ring(at, down, radius)
            edge(thick * 0.22f, rgba(110, 122, 124, 0.22))
            ring(at, down, radius + thick * 0.12f)
        }
        word("HOME", x(123f), x(187f), y(770f), 16f, INK, 3.5f)
        word("PWR OFF", x(403f), x(508f), y(770f), 16f, INK, 3.5f)
        val wide = 200 * scale
        groove(middle.x, middle.y, wide, 8.6f)
        edge(1.7f, rgba(225, 232, 230, 0.75))
        arc(middle.x, middle.y, wide + 1, -0.10, 0.12)
        arc(middle.x, middle.y, wide + 1, 3.02, 3.22)

        fun small(place: Round, label: String, left: Float, right: Float, top: Int, bottom: Int) {
            val radius = 50 * scale
            ink(fade(place.x, place.y - radius, place.x, place.y + radius, 0f to top, 1f to bottom))
            disc(place.x, place.y, radius + 4)
            disc(place.x, place.y, radius, button)
            groove(place.x, place.y, 57 * scale, 8.4f)
            edge(1.5f, rgba(214, 220, 218, 0.8))
            ring(place.x, place.y, radius + 1.2f)
            edge(2.6f, rgba(240, 244, 243, 0.85))
            arc(place.x, place.y, 57 * scale, 2.85, 3.35)
            arc(place.x, place.y, 57 * scale, -0.25, 0.18)
            word(label, x(left), x(right), place.y + 1, 17f, INK, 3f)
        }
        small(walkman.back, "BACK", 118f, 186f, 0xFF949A98.toInt(), 0xFF8F9594.toInt())
        small(walkman.option, "OPTION", 411f, 504f, 0xFF7C8A86.toInt(), 0xFF74827E.toInt())

        val radius = 88 * scale
        ink(
            fade(
                middle.x - radius * 0.8f, middle.y - radius * 0.8f, middle.x + radius * 0.7f, middle.y + radius * 0.7f,
                0f to rgba(98, 110, 109), 0.5f to rgba(114, 125, 126), 0.85f to rgba(140, 153, 153), 1f to rgba(128, 141, 141),
            ),
        )
        disc(middle.x, middle.y, radius)
        disc(middle.x, middle.y, radius, centre)
        disc(middle.x, middle.y, radius, centreRough)
        edge(2.6f, 0xFF12171A.toInt())
        ring(middle.x, middle.y, radius)
        edge(1f, rgba(215, 224, 222, 0.45))
        ring(middle.x, middle.y, radius + 2)
        ink(INK)
        shape(x(268f), middle.y - 10, x(312f), middle.y, x(268f), middle.y + 10)
        box(x(320f), middle.y - 10, 7.8f, 20f)
        box(x(335f), middle.y - 10, 7.8f, 20f)
        edge(1.6f, rgba(30, 38, 40, 0.75))
        lines(middle.x - 1, middle.y + 23, middle.x + 2.5f, middle.y + 27, middle.x - 1, middle.y + 31)

        fun point(at: Float, down: Float, quarters: Int) = inside(at, down, quarters = quarters) {
            ink(INK)
            shape(8.5f, 0f, -8f, -7f, -8f, 7f)
        }
        point(middle.x, y(815f), 3)
        point(middle.x, y(1165f), 1)
        point(x(132f), middle.y, 2)
        point(x(481f), middle.y, 0)
        logo(x(430f), y(1170f), scale / 3.5f)
    }

    /** The round "W." of the silver one: discs that grow and shrink along a line. */
    private fun Pen.logo(left: Float, top: Float, scale: Float) = inside(left, top, scale) {
        ink(0xFF20293A.toInt())
        LOGO.toList().windowed(2).forEachIndexed { index, (from, to) ->
            for (step in 0..32) {
                val share = step / 32f
                val slim = if (index > 0) 1 - 0.2f * sin(PI * share).toFloat() else 1f
                disc(
                    from[0] + (to[0] - from[0]) * share, from[1] + (to[1] - from[1]) * share, (from[2] + (to[2] - from[2]) * share) * slim,
                )
            }
        }
        disc(378f, 177f, 46f)
    }

    private fun Pen.black(edges: RectF) {
        ink(
            fade(
                edges.left, 0f, edges.right, 0f, 0f to rgba(34, 35, 40), 0.014f to rgba(46, 47, 56), 0.10f to rgba(45, 47, 56),
                0.55f to rgba(51, 54, 63), 0.93f to rgba(63, 66, 78), 0.975f to rgba(68, 72, 84), 1f to rgba(82, 84, 94),
            ),
        )
        cover(edges)
        ink(
            fade(
                0f, edges.top, 0f, edges.bottom, 0f to rgba(150, 152, 172, 0.42), 0.012f to rgba(130, 133, 155, 0.24),
                0.10f to rgba(120, 124, 145, 0.15), 0.6f to rgba(110, 114, 130, 0.02), 1f to rgba(0, 0, 0, 0.10),
            ),
        )
        cover(edges)
        cover(edges, fine)

        val glass = walkman.glass
        ink(rgba(150, 155, 172, 0.55))
        round(glass.left, glass.top + 1.3f, glass.width, glass.height, 8f)
        ink(0xFF0A0A0D.toInt())
        round(glass.left, glass.top, glass.width, glass.height, 8f)
        edge(2f, 0xFF060608.toInt())
        frame(glass.left, glass.top, glass.width, glass.height, 8f)
        edge(1f, rgba(140, 145, 160, 0.35))
        frame(glass.left + 4, glass.top + 4, glass.width - 8, glass.height - 8, 6f)
        ink(fade(glass.left, 0f, glass.right, glass.height * 0.3f, 0f to rgba(120, 122, 135, 0.05), 1f to rgba(120, 122, 135, 0.15)))
        round(glass.left, glass.top, glass.width, glass.height, 8f)
        name(walkman.upperX(294f), walkman.upperX(468f), walkman.y(123f), 18.5f, PRINT)
        val screen = walkman.screen
        ink(fade(screen.left, screen.bottom, screen.right, screen.top, 0f to 0xFF17171C.toInt(), 0.5f to 0xFF1D1D22.toInt(), 1f to 0xFF36363B.toInt()))
        box(screen.left, screen.top, screen.width, screen.height)
        ink(rgba(120, 122, 140, 0.10))
        box(screen.left, screen.top, screen.width, walkman.listTop - screen.top)
        blackButtons()
    }

    private fun Pen.blackButtons() {
        val scale = 0.62f
        val x = walkman::lowerX
        val y = walkman::y
        val middle = walkman.middle
        word("HOME", x(134f), x(212f), y(830f), 13f, PRINT, 7f)
        word("POWER", x(547f), x(641f), y(827f), 13f, 0xFFB4B7C0.toInt(), 2f)

        /** A thin groove, with light on its lower side. */
        fun groove(thick: Float, draw: () -> Unit) {
            edge(1.1f, rgba(150, 155, 172, 0.38))
            inside(1f, 1.3f) { draw() }
            edge(thick, 0xFF111217.toInt())
            draw()
        }
        groove(1.6f) { frame(x(91f), y(851f), x(687f) - x(91f), y(1234f) - y(851f), 8f) }

        fun key(place: Round, radius: Float, dark: Int, light: Int, thick: Float) {
            ink(fade(place.x - radius, place.y + radius, place.x + radius, place.y - radius, 0f to dark, 1f to light))
            disc(place.x, place.y, radius)
            groove(1.8f) { ring(place.x, place.y, radius) }
            // The shadow of the upper edge.
            edge(thick, rgba(8, 8, 11, 0.92))
            clip(place, radius + 0.8f) { ring(place.x + thick * 0.10f, place.y - thick * 0.34f, radius + thick * 0.42f) }
        }
        key(middle, 195 * scale, rgba(46, 46, 54), rgba(54, 57, 67), 5f)
        key(walkman.back, 65 * scale, rgba(45, 45, 53), rgba(50, 51, 60), 3f)
        word("BACK", x(137f), x(209f), y(917f), 13.5f, PRINT, 5f)
        key(walkman.option, 65 * scale, rgba(51, 54, 63), rgba(58, 61, 71), 3f)
        word("OPTION", x(547f), x(640f), y(914f), 13.5f, 0xFFA7AAB4.toInt(), 3f)

        val radius = 92 * scale
        ink(fade(middle.x - radius, middle.y + radius, middle.x + radius, middle.y - radius, 0f to rgba(42, 44, 51), 1f to rgba(50, 53, 63)))
        disc(middle.x, middle.y, radius)
        edge(5f, 0xFF0C0D11.toInt())
        ring(middle.x, middle.y, radius)
        edge(1.3f, rgba(150, 155, 172, 0.55))
        ring(middle.x, middle.y, radius - 3)
        arc(middle.x, middle.y, radius + 3.2f, 0.3, 2.8)
        inside(middle.x, middle.y, 0.61f) {
            ink(0xFFFAFBFC.toInt())
            shape(-49f, -15f, -5f, 1f, -49f, 17f)
            box(20f, -16f, 10f, 33f)
            box(37f, -16f, 10f, 33f)
            edge(4.3f, 0xFFFAFBFC.toInt())
            lines(1f, 17f, 13f, -16f)
        }
        inside(middle.x, y(897f), quarters = 3) {
            // Turned, so from the tip to the foot.
            ink(fade(8f, 0f, -8f, 0f, 0f to 0xFFD5D7DC.toInt(), 1f to 0xFF7F828B.toInt()))
            shape(8f, 0f, -7f, -9.5f, -7f, 9.5f)
        }
        inside(middle.x, y(1185f), quarters = 1) {
            ink(0xFFE8EAED.toInt())
            shape(8f, 0f, -7f, -9.5f, -7f, 9.5f)
        }
        skip(x(236f), middle.y, 11f, 0xFF8D9099.toInt(), isBack = true)
        skip(x(535f), middle.y, 11f, 0xFF8D9099.toInt())

        // The word is drawn as lines, 965 wide and 95 high.
        val wide = (x(685f) - x(444f)) / 965
        inside(x(444f) - 55 * wide, y(1258f), wide, (y(1284f) - y(1258f)) / 95) {
            edge(21f, 0xFFC9CBD5.toInt())
            trace(WORD)
        }
    }

    private companion object {
        const val INK = 0xFF141A1B.toInt()
        const val PRINT = 0xFFEFF0F3.toInt()

        /** Places the line of the "W." goes through, each with its thickness. */
        val LOGO = arrayOf(
            floatArrayOf(88f, 104f, 24f), floatArrayOf(92f, 132f, 25f), floatArrayOf(130f, 194f, 26f),
            floatArrayOf(178f, 100f, 30f), floatArrayOf(238f, 188f, 34f), floatArrayOf(308f, 86f, 46f),
        )

        private fun letterA(x: Int) =
            "M${238 + x} 88 L${276 + x} 20 Q${286 + x} 4 ${297 + x} 20 L${337 + x} 88 M${262 + x} 66 L${314 + x} 66 "
        val WORD by lazy {
            shape(
                "M65 6 L71 62 Q74 86 96 86 L116 86 Q136 86 136 66 L136 8 M136 66 Q136 86 156 86 L184 86 Q205 86 207 64 L211 6 " +
                    letterA(0) + "M366 6 L372 66 Q375 86 396 86 L454 86 M482 6 L482 90 M574 8 L512 42 Q498 49 512 56 L580 90 " +
                    "M482 49 L504 49 M606 90 L606 26 Q608 4 624 20 L674 68 L724 20 Q740 4 741 26 L745 90 " + letterA(530) +
                    "M902 90 L902 26 Q904 4 920 18 L992 78 Q1009 92 1010 70 L1013 6",
            )
        }
    }
}

/** What the screen shows of the music. The texts are empty if they aren't known. */
class WalkmanSong(
    val title: String,
    val artist: String,
    val album: String = "",
    val number: String = "",
    val position: String = "",
    val length: String = "",
    val progress: Float = 0f,
    val isPlaying: Boolean = false,
    /** From 0 to 1 while it is being changed, otherwise null. */
    val volume: Float? = null,
)

/** Draws everything on the lit screen that isn't an app or the time. */
class WalkmanScreen(private val walkman: Walkman, private val bright: Int, private val volumeLabel: String) {
    private val x = walkman::upperX
    private val y = walkman::y
    private val quiet = walkman.quiet
    private val screen = walkman.screen

    /** Where the cover goes. On the silver one it has a thin border, and the same space above and below it. */
    val picture = if (walkman.isSilver) {
        val down = (y(198f) + y(570f)) / 2
        Area(screen.middle - 126, down - 126, screen.middle + 126, down + 126)
    } else {
        Area(x(384f) - 80, y(342f) - 80, x(384f) + 80, y(342f) + 80)
    }

    /** The line above the song at the bottom of the app screen, with a note before the song. */
    fun strip(pen: Pen) = pen.run {
        val top = screen.bottom - walkman.stripHeight
        ink(walkman.rule)
        box(screen.left, top, screen.width, 1f)
        note(screen.left + 12, top + 9, walkman.stripText - 0.5f, quiet)
    }

    fun battery(pen: Pen, percent: Int) = pen.run {
        if (walkman.isSilver) {
            val left = x(448f)
            val top = walkman.header - 6.5f
            edge(1.5f, quiet)
            frame(left + 3, top, 33f, 12f, 2f)
            ink(quiet)
            box(left, top + 3.5f, 3f, 5f)
            edge(5f, quiet)
            // It empties towards the right.
            within(Area(left + 34 - 29 * percent / 100f, top + 2, left + 34, top + 10)) {
                for (i in -1..3) lines(left + 12 + i * 8, top + 12, left + 18 + i * 8, top)
            }
        } else {
            val left = x(577f)
            edge(1.3f, GREY)
            frame(left, walkman.header - 6, 24f, 12f, 2f)
            ink(GREY)
            box(left - 2.5f, walkman.header - 2.5f, 2.5f, 5f)
            val blocks = (percent + 24) / 25
            for (i in 4 - blocks until 4) box(left + 3 + i * 5, walkman.header - 3.5f, 3.4f, 7f)
        }
    }

    fun music(pen: Pen, song: WalkmanSong, cover: Bitmap?) {
        if (cover != null) {
            pen.picture(cover, picture)
        } else {
            val size = picture.height * 0.4f
            pen.ink(walkman.pick)
            pen.box(picture.left, picture.top, picture.width, picture.height)
            pen.note(picture.middle - size / 2, (picture.top + picture.bottom) / 2 - size / 2, size, quiet)
        }
        if (walkman.isSilver) {
            pen.edge(BORDER, quiet)
            pen.frame(picture.left - BORDER / 2, picture.top - BORDER / 2, picture.width + BORDER, picture.height + BORDER)
        }
        if (walkman.isSilver) pen.silver(song) else pen.black(song)
    }

    private fun Pen.silver(song: WalkmanSong) {
        if (song.isPlaying) arrow(x(133f), walkman.header, 8f, 0xFF58B073.toInt()) else pause(x(133f), walkman.header, 12f, quiet)
        note(x(154f), walkman.header - 7, 14f, quiet)
        val left = x(168f)
        val right = x(482f)
        note(x(131f), y(592f) - 10, 19f, bright)
        text(song.title, left, y(592f), 14f, bright, right - left, bold = 5f)
        if (song.volume != null) {
            volume(song.volume, left, right, y(628f), 11.5f)
            track(left, right, y(657f) - 2, 4f, song.volume)
            return
        }
        if (song.artist.isNotEmpty()) {
            person(x(134f), y(628f) - 8, 16f, quiet)
            text(song.artist, left, y(628f), 11.5f, quiet, right - left, bold = 2f)
        }
        if (song.album.isNotEmpty()) {
            record(x(134f), y(657f) - 8, 17f, bright, 0xFF14141D.toInt(), isFlat = false)
            text(song.album, left, y(657f), 11.5f, quiet, right - left, bold = 2f)
        }
    }

    private fun Pen.black(song: WalkmanSong) {
        val header = walkman.header
        edge(1.5f, DARK)
        lines(x(154f), header - 5, x(170f), header + 5)
        lines(x(163f), header - 6, x(155f), header + 5)
        for (left in listOf(197f, 222f)) {
            edge(1.5f, GREY)
            frame(x(left), header - 5, 11f, 10f)
            ink(GREY)
            box(x(left) + 3, header - 2, 5f, 4f)
        }
        ink(0xFFA9AAB0.toInt())
        round(x(556f), y(224f), 36f, 18f, 2f)
        word("MP3", x(564f), x(607f), y(236.5f), 9.5f, 0xFF222227.toInt(), 5f)

        val line = y(500f)
        val left = x(152f)
        val right = x(617f)
        if (song.volume != null) {
            volume(song.volume, left, right, line, 11.5f)
        } else {
            text(song.position, left, line, 11.5f, quiet)
            text(song.number, x(386f), line, 11.5f, quiet, side = Paint.Align.CENTER)
            text(song.length, right, line, 11.5f, 0xFFA9AAB1.toInt(), side = Paint.Align.RIGHT)
            edge(1.4f, GREY)
            lines(x(260f), line - 4, x(266f), line + 4, x(278f), line + 4)
            lines(x(264f), line + 4, x(272f), line - 4, x(278f), line - 4)
        }
        track(left, right, y(524f), 3f, song.volume ?: song.progress)

        val start = x(222f)
        note(x(187f), y(565f) - 8, 15f, quiet)
        text(song.title, start, y(565f), 13.5f, bright, right - start, bold = 4f)
        if (song.artist.isNotEmpty()) {
            person(x(188f), y(604f) - 7.5f, 14f, 0xFFA9AAB1.toInt())
            text(song.artist, start, y(604f), 11f, 0xFFD3D4D9.toInt(), right - start, bold = 2f)
        }
        if (song.album.isNotEmpty()) {
            record(x(187f), y(643f) - 8, 16f, 0xFFA9AAB1.toInt(), 0xFF1B1B20.toInt(), isFlat = true)
            text(song.album, start, y(643f), 11f, 0xFFD3D4D9.toInt(), right - start, bold = 2f)
        }
        symbols()
    }

    /** The row at the bottom. It only decorates, like on the real one. */
    private fun Pen.symbols() {
        val down = y(698f)
        skip(x(178f), down, 7f, DARK)
        edge(1.6f, DARK)
        lines(x(158f), down - 4, x(158f), down + 4)
        skip(x(287f), down, 8f, GREY, isBack = true)
        box(x(372f), down - 5, 2.4f, 10f)
        box(x(390f), down - 5, 2.4f, 10f)
        box(x(377f), down - 1, 6f, 2f)
        skip(x(487f), down, 8f, GREY)
        edge(1.6f, GREY)
        frame(x(573f), down - 7.5f, 28f, 15f, 2f)
        word("31", x(584f), x(609f), down, 8f, GREY, 6f)
    }

    /** In the same size as the texts it takes the place of. */
    private fun Pen.volume(share: Float, left: Float, right: Float, down: Float, capital: Float) {
        text(volumeLabel, left, down, capital, quiet)
        text((share * 100).roundToInt().toString(), right, down, capital, quiet, side = Paint.Align.RIGHT)
    }

    private fun Pen.track(left: Float, right: Float, top: Float, height: Float, share: Float) {
        ink(if (walkman.isSilver) walkman.rule else 0xFF4B4C53.toInt())
        box(left, top, right - left, height)
        ink(if (walkman.isSilver) bright else 0xFFE9EAEE.toInt())
        box(left, top, (right - left) * share, height)
    }

    private companion object {
        const val GREY = 0xFF8B8C94.toInt()
        const val DARK = 0xFF74757D.toInt()
        const val BORDER = 1.4f
    }
}

/** The middle of the song's cover as a square of [size] pixels. */
fun squareCover(picture: Bitmap, size: Int): Bitmap {
    val side = minOf(picture.width, picture.height)
    val square = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
    // In halves, because one large step would skip most of the picture.
    var small = square.copy(Bitmap.Config.ARGB_8888, false)
    while (small.width > size * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, small.width / 2, true)
    return Bitmap.createScaledBitmap(small, size, size, true)
}

/** The song's cover with lines across it, in three colours or in its own if [tones] is null. [size] and [band], the thickness of the lines, are in pixels. */
fun linedCover(picture: Bitmap, size: Int, tones: IntArray?, band: Int): Bitmap {
    val pixels = IntArray(size * size)
    squareCover(picture, size).getPixels(pixels, 0, size, 0, 0, size, size)
    if (tones == null) return Bitmap.createBitmap(ScreenLines.draw(pixels, size, band), size, size, Bitmap.Config.ARGB_8888)
    val light = IntArray(pixels.size) {
        val colour = pixels[it]
        ((colour shr 16 and 0xFF) * 30 + (colour shr 8 and 0xFF) * 59 + (colour and 0xFF) * 11) / 100
    }
    return Bitmap.createBitmap(ScreenLines.draw(light, size, tones, band), size, size, Bitmap.Config.ARGB_8888)
}
