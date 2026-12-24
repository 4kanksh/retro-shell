package app.minimal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.RoundedCorner
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.max

/** Random numbers that are the same every time, so that the case never changes. */
class Dice(private var seed: Long) {
    fun next(): Double {
        seed = seed * 16807 % 2147483647
        return seed / 2147483647.0
    }

    fun <T> pick(list: List<T>): T = list[(next() * list.size).toInt()]
}

/** Such as "9a5a22", or "d8d6c6aa" with how solid it is at the end. */
private fun hex(value: String): Int {
    val number = value.toLong(16)
    return (if (value.length == 6) number or 0xFF000000 else (number shr 8) or (number and 0xFF shl 24)).toInt()
}

/** A small tile of grey specks that makes a flat colour look like metal. */
fun grain(strength: Int): BitmapShader {
    val dice = Dice(7)
    val dots = IntArray(128 * 128) {
        val shade = if (dice.next() < 0.5) 0 else 255
        Color.argb((dice.next() * strength).toInt(), shade, shade, shade)
    }
    return BitmapShader(Bitmap.createBitmap(dots, 128, 128, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
}

/** How round the corners of the phone's screen are, in pixels, so that the case can have the same shape. */
class Corners(private val top: Float, private val bottom: Float) {
    /**
     * The outline of a screen of this size, moved inwards by [inset]. The corners stay parallel to those of the screen.
     * The scales are for a canvas that isn't in pixels; the other sizes are in units of that canvas.
     */
    fun outline(width: Float, height: Float, inset: Float, scaleX: Float = 1f, scaleY: Float = 1f): Path {
        fun across(radius: Float) = max(0f, radius / scaleX - inset)
        fun down(radius: Float) = max(0f, radius / scaleY - inset)
        val radii = floatArrayOf(
            across(top), down(top), across(top), down(top), across(bottom), down(bottom), across(bottom), down(bottom),
        )
        return Path().apply { addRoundRect(inset, inset, width - inset, height - inset, radii, Path.Direction.CW) }
    }

    companion object {
        /** Older phones don't tell, and some have square corners. Then the case is as round as an iPod. */
        fun of(display: Display?, dp: Float): Corners {
            fun radius(vararg positions: Int): Float {
                if (display == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 28 * dp
                val widest = positions.maxOf { display.getRoundedCorner(it)?.radius ?: 0 }
                return if (widest > 0) widest.toFloat() else 28 * dp
            }
            return Corners(
                top = radius(RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT),
                bottom = radius(RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT),
            )
        }
    }
}

/** One of Android's own fonts, also on phones where the user has chosen another font for everything. */
fun systemFont(file: String, weight: Int): Typeface {
    val font = File("/system/fonts", file)
    val found = if (font.canRead()) {
        runCatching { Typeface.Builder(font).setFontVariationSettings("'wght' $weight").build() }.getOrNull()
    } else {
        null
    }
    return found ?: Typeface.create(if ("Mono" in file) "monospace" else "sans-serif", if (weight > 500) Typeface.BOLD else Typeface.NORMAL)
}

/** The case of the iPod, which fills the whole screen behind everything else. */
class PodCase(private val pod: Pod, screen: Int, private val dp: Float, private val corners: Corners) : Case(screen) {
    private val metal = Paint()
    private val specks = Paint().apply { shader = grain(22) }
    private val shade = Paint()
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var outlines: List<Pair<Path, Pod.Rim>> = emptyList()

    /** How much of the top belongs to the camera, in the units of [PodHome]. Null until it is known. */
    private var above: Float? = null

    fun arrange(above: Float) {
        if (this.above == above) return
        this.above = above
        prepare()
    }

    private fun order(): CircuitBoard.Order? {
        if (!pod.isClear || bounds.isEmpty) return null
        return CircuitBoard.Order(bounds.width(), bounds.height(), pod.isGrey, above ?: return null)
    }

    private fun prepare() {
        order()?.let { CircuitBoard.prepare(it, corners) { invalidateSelf() } }
    }

    override fun onBoundsChange(bounds: Rect) {
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        metal.shader = if (pod.body == null) {
            LinearGradient(width * 0.14f, 0f, width * 0.88f, height, pod.colours, null, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, 0f, height, pod.colours, null, Shader.TileMode.CLAMP)
        }
        val unit = width / PodHome.WIDTH
        val none = pod.sides and 0xFFFFFF
        val side = 26 / PodHome.WIDTH
        shade.shader = LinearGradient(
            0f, 0f, width, 0f, intArrayOf(pod.sides, none, none, pod.sides), floatArrayOf(0f, side, 1 - side, 1f), Shader.TileMode.CLAMP,
        )
        outlines = if (pod.body == null) {
            listOf(corners.outline(width, height, 2 * dp) to Pod.Rim(0f, 2 * dp, 0x1FFFFFFF))
        } else {
            pod.rims.map { corners.outline(width, height, it.inset * unit) to Pod.Rim(it.inset, it.thick * unit, it.colour) }
        }
        prepare()
    }

    override fun paint(canvas: Canvas) {
        val board = order()?.let(CircuitBoard::picture)
        if (board != null) return canvas.drawBitmap(board, 0f, 0f, null)
        canvas.drawRect(bounds, metal)
        if (pod.isClear) return
        if (pod.body == null) canvas.drawRect(bounds, specks)
        if (pod.sides != 0) canvas.drawRect(bounds, shade)
        for ((path, rim) in outlines) {
            edge.strokeWidth = rim.thick
            edge.color = rim.colour
            canvas.drawPath(path, edge)
        }
    }
}

/** Streaks of rain on a window at night, for a screen that is 366 wide and 410 high in the units of [PodHome]. */
class RainDrawable(private val unit: Float) : SimpleDrawable() {
    private val sky = Paint()
    private val drop = Paint()

    override fun onBoundsChange(bounds: Rect) {
        sky.shader = LinearGradient(
            bounds.left.toFloat(), bounds.top.toFloat(), bounds.left + 366 * unit, bounds.top + 120 * unit,
            intArrayOf(0xFF0C3F86.toInt(), 0xFF0E2F6C.toInt(), 0xFF152A52.toInt()), null, Shader.TileMode.CLAMP,
        )
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRect(bounds, sky)
        val dice = Dice(77)
        repeat(150) {
            val x = (dice.next() * 183).toInt() * 2
            val length = 6 + (dice.next() * dice.next() * 60).toInt()
            val y = (dice.next() * (404 - length)).toInt()
            val strength = 0.05 + dice.next() * 0.17
            box(canvas, x, y, length, Color.argb((strength * 255).toInt(), 120, 190, 255))
            if (dice.next() < 0.4) box(canvas, x, y + length, 2, Color.argb(((strength + 0.1) * 255).toInt(), 220, 240, 255))
        }
    }

    private fun box(canvas: Canvas, x: Int, y: Int, height: Int, colour: Int) {
        drop.color = colour
        canvas.drawRect(bounds.left + x * unit, bounds.top + y * unit, bounds.left + (x + 2) * unit, bounds.top + (y + height) * unit, drop)
    }
}

/**
 * A drawn circuit board behind clear plastic. It has thousands of parts, so it is drawn once, in the background, and kept.
 * All sizes are those of a screen that is [PodHome.WIDTH] wide, like in [PodHome].
 */
object CircuitBoard {
    /** Everything that changes the picture. */
    data class Order(val width: Int, val height: Int, val isGrey: Boolean, val above: Float)

    private val main = Handler(Looper.getMainLooper())
    private var ready: Pair<Order, Bitmap>? = null
    private var isDrawing = false

    fun picture(order: Order): Bitmap? = ready?.takeIf { it.first == order }?.second

    /** Another theme was chosen, so the large picture isn't needed any more. */
    fun forget() {
        ready = null
    }

    fun prepare(order: Order, corners: Corners, onReady: () -> Unit) {
        if (picture(order) != null) return
        if (isDrawing) {
            // Someone else is waiting for it already, perhaps for another size.
            main.postDelayed({ if (picture(order) != null) onReady() else prepare(order, corners, onReady) }, 100)
            return
        }
        isDrawing = true
        thread(name = "circuit board") {
            val drawn = runCatching { draw(order, corners) }.getOrNull()
            main.post {
                isDrawing = false
                if (drawn == null) return@post
                ready = order to drawn
                onReady()
            }
        }
    }

    fun draw(order: Order, corners: Corners): Bitmap {
        val (width, height, isGrey, above) = order
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // The same unit as the screen and the wheel, which lie on top. A wide phone gets a wider board.
        val unit = minOf(width / PodHome.WIDTH, height / PodHome.HEIGHT)
        val wide = width / PodHome.WIDTH
        canvas.scale(wide, unit)
        Artist(canvas, PodPlan(Pod.Body.CLEAR, height / unit, above), isGrey) { corners.outline(PodHome.WIDTH, height / unit, it, wide, unit) }.draw()
        return bitmap
    }

    /** Draws for a phone that is [PodPlan.LONG] long, and moves or stretches what is below the black glass for others. */
    private class Artist(
        private val canvas: Canvas,
        private val plan: PodPlan,
        private val isGrey: Boolean,
        /** The shape of the screen, moved inwards. */
        private val outline: (inset: Float) -> Path,
    ) {
        private val height = plan.height

        private var dice = Dice(1939685896)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val print = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = systemFont("DroidSansMono.ttf", 400) }

        private fun shade(value: String) = hex(if (isGrey) GREYS[value] ?: value else value)

        private fun number(from: Int, until: Int) = from + dice.next().toFloat() * (until - from)

        private fun fade(x: Float, y: Float, toX: Float, toY: Float, from: String, to: String) =
            LinearGradient(x, y, toX, toY, shade(from), shade(to), Shader.TileMode.CLAMP)

        private fun colour(value: String) {
            fill.shader = null
            fill.color = shade(value)
        }

        private fun colour(value: Shader) {
            fill.color = Color.BLACK
            fill.shader = value
        }

        private fun pen(value: String, thick: Float) {
            line.color = shade(value)
            line.strokeWidth = thick
        }

        private fun box(x: Float, y: Float, w: Float, h: Float, value: String) {
            colour(value)
            canvas.drawRect(x, y, x + w, y + h, fill)
        }

        private fun box(x: Float, y: Float, w: Float, h: Float, value: Shader) {
            colour(value)
            canvas.drawRect(x, y, x + w, y + h, fill)
        }

        /** Several boxes of one colour, each with four numbers. */
        private fun boxes(value: String, vararg all: Float) {
            for (i in all.indices step 4) box(all[i], all[i + 1], all[i + 2], all[i + 3], value)
        }

        private fun path(points: FloatArray, isClosed: Boolean) = Path().apply {
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
            if (isClosed) close()
        }

        private fun shape(value: String, vararg points: Float) {
            colour(value)
            canvas.drawPath(path(points, isClosed = true), fill)
        }

        private fun shape(value: Shader, vararg points: Float) {
            colour(value)
            canvas.drawPath(path(points, isClosed = true), fill)
        }

        private fun wire(value: String, thick: Float, vararg points: Float) {
            pen(value, thick)
            canvas.drawPath(path(points, isClosed = false), line)
        }

        private fun dot(x: Float, y: Float, radius: Float, value: String, rim: String? = null, thick: Float = 3f) {
            colour(value)
            canvas.drawCircle(x, y, radius, fill)
            if (rim == null) return
            pen(rim, thick)
            canvas.drawCircle(x, y, radius, line)
        }

        private fun plate(x: Float, y: Float, w: Float, h: Float, corner: Float, value: Shader, rim: String? = null, thick: Float = 3f) {
            colour(value)
            canvas.drawRoundRect(x, y, x + w, y + h, corner, corner, fill)
            if (rim != null) outline(x, y, w, h, corner, rim, thick)
        }

        private fun outline(x: Float, y: Float, w: Float, h: Float, corner: Float, rim: String, thick: Float) {
            pen(rim, thick)
            canvas.drawRoundRect(x, y, x + w, y + h, corner, corner, line)
        }

        /** One colour, as a shader. */
        private fun plain(value: String) = fade(0f, 0f, 1f, 0f, value, value)

        private fun write(text: String, x: Float, y: Float, size: Float, value: String) {
            print.textSize = size
            print.color = shade(value)
            canvas.drawText(text, x, y, print)
        }

        fun draw() {
            box(0f, 0f, PodHome.WIDTH, height, fade(0f, 0f, PodHome.WIDTH, 0f, "34352f", "5f5e53"))
            belowTheGlass {
                // The board has units of its own, with the middle of the wheel at 760, 680.
                canvas.translate(PodHome.WIDTH / 2, PodPlan.LONG - plan.body.wheelAboveBottom)
                canvas.scale(0.322f, 0.344f)
                canvas.translate(-760f, -680f)
                board()
            }
            plastic()
            if (isGrey) belowTheGlass { sticker() }
        }

        private inline fun belowTheGlass(draw: () -> Unit) {
            canvas.save()
            canvas.translate(0f, height)
            canvas.scale(1f, plan.stretch)
            canvas.translate(0f, -PodPlan.LONG)
            draw()
            canvas.restore()
        }

        /** Moves parts of the board that belong together. */
        private inline fun moved(down: Float, draw: () -> Unit) {
            canvas.save()
            canvas.translate(0f, down)
            draw()
            canvas.restore()
        }

        private fun board() {
            val top = 96f
            val bottom = 1325f
            box(98f, top, 1294f, bottom - top, fade(98f, top, 1392f, bottom, "0c1814", "1a2a22"))
            val rest = dice
            dice = Dice(91)
            repeat(32) {
                val x = number(100, 1100)
                val y = number(110, 1240)
                box(x, y, number(60, 200), number(40, 130), dice.pick(listOf("1f3a2f99", "0f1a1688", "2b463a77")))
            }
            dice = rest
            repeat(95) { tracks() }
            dice = Dice(4711)
            parts(1110, 140, 1185, 330, 34)
            parts(1190, 440, 1250, 760, 24)
            parts(1130, 900, 1180, 1310, 48)
            parts(1185, 1190, 1225, 1310, 14)
            parts(1095, 1100, 1130, 1310, 16)
            parts(1230, 1286, 1378, 1310, 10)
            parts(385, 140, 1105, 232, 105)
            parts(385, 232, 470, 330, 16)
            parts(1030, 232, 1110, 330, 16)
            dice = rest
            parts(110, 140, 380, 392, 100)
            parts(285, 490, 322, 690, 14)
            parts(112, 700, 372, 1310, 255)
            parts(1185, 146, 1378, 420, 95)
            parts(1262, 556, 1378, 1275, 165)
            parts(1196, 750, 1262, 1070, 48)
            parts(440, 1130, 590, 1305, 50)
            parts(880, 1140, 1090, 1305, 55)
            repeat(330) {
                val x = dice.pick(listOf(number(110, 375), number(1190, 1380), number(450, 1090)))
                val isMiddle = x > 400 && x < 1100
                val y = when {
                    !isMiddle -> number(125, 1310)
                    dice.next() < 0.35 -> number(135, 235)
                    else -> number(1130, 1310)
                }
                dot(x, y, 2.6f, "cfccb4")
            }
            boxes(
                "1c6b4a", 242f, 1226f, 50f, 42f, 395f, 1240f, 46f, 36f, 300f, 1255f, 60f, 18f, 190f, 258f, 34f, 26f, 322f, 740f, 16f, 60f,
                640f, 150f, 52f, 30f,
            )
            wires()
            chip(207f, 158f, 96f, 96f, hasPins = true, "27", "R4")
            capacitors()
            moved(-100f) {
                coil()
                cable()
            }
            moved(-204f) {
                chip(1190f, 382f, 52f, 62f)
                chip(1270f, 372f, 48f, 54f)
                chip(1288f, 470f, 22f, 34f)
                chip(1322f, 470f, 22f, 34f)
                for (y in 360 until 455 step 14) box(1330f, y.toFloat(), 46f, 6f, dice.pick(listOf("c7c6ae", "8d8b77")))
            }
            moved(-100f) {
                chip(1257f, 538f, 92f, 108f, hasPins = false, "K4M", "512", "-75")
                for (y in 542 until 645 step 9) box(1349f, y.toFloat(), 14f, 4.5f, "c4c2ac")
                box(1262f, 526f, 82f, 5f, "c4c2ac")
                for (i in 0 until 9) box(1284f, 672f + i * 10, number(60, 98), 3.5f, "b9b7a2")
                wire("e6e3cf", 5f, 1300f, 672f, 1300f, 705f)
            }
            moved(40f) {
                box(1184f, 1036f, 102f, 104f, "0b0c0d")
                box(1184f, 1036f, 102f, 2f, "3a3d3f")
                box(1230f, 1156f, 66f, 84f, "0a0b0c")
                box(1296f, 1160f, 8f, 76f, "c4c2ac")
                dot(1175f, 1124f, 16f, "e8c21a")
                dot(1170f, 1119f, 6f, "fff08a")
                belowTheWheel()
            }
            moved(-204f) { metalStrip() }
        }

        /** Thin tracks side by side. */
        private fun tracks() {
            val x = dice.pick(listOf(number(110, 380), number(1180, 1370), number(420, 980)))
            val isMiddle = x > 400 && x < 1000
            val y = when {
                !isMiddle -> number(120, 1290)
                dice.next() < 0.3 -> number(130, 200)
                else -> number(1120, 1300)
            }
            val count = number(2, 7).toInt()
            val isUpright = dice.next() < 0.5
            val length = number(25, 80)
            for (i in 0 until count) {
                val away = i * 7f
                if (isUpright) wire("7c8a7c", 1.6f, x + away, y, x + away, y + length)
                else wire("7c8a7c", 1.6f, x, y + away, x + length, y + away)
            }
        }

        /** Rows of up to five tiny parts, anywhere between two corners. */
        private fun parts(left: Int, top: Int, right: Int, bottom: Int, rows: Int) = repeat(rows) {
            val isUpright = dice.next() < 0.5
            val count = number(1, 6).toInt()
            val x = number(left, right)
            val y = number(top, bottom)
            val body = dice.pick(listOf("0c0f0e", "0c0f0e", "141816", "0c0f0e", "5e4f33", "33362f"))
            val ends = dice.pick(listOf("f0f2e2", "a9ae9c", "7d8576", "c9ccb8", "5c665b"))
            for (i in 0 until count) {
                val partX = if (isUpright) x + i * 11 else x
                val partY = if (isUpright) y else y + i * 11
                if (partX > right || partY > bottom) break
                if (isUpright) {
                    box(partX, partY, 6f, 15f, ends)
                    box(partX, partY + 4.5f, 6f, 6f, body)
                } else {
                    box(partX, partY, 15f, 6f, ends)
                    box(partX + 4.5f, partY, 6f, 6f, body)
                }
            }
        }

        private fun wires() {
            pen("8f9686", 3f)
            for (radius in listOf(484f, 496f)) for ((from, until) in listOf(2.2f to 2.62f, 3.75f to 4.05f, 5.4f to 5.65f)) {
                canvas.drawArc(
                    760 - radius, 680 - radius, 760 + radius, 680 + radius,
                    Math.toDegrees(from.toDouble()).toFloat(), Math.toDegrees((until - from).toDouble()).toFloat(), false, line,
                )
            }
            moved(40f) {
                wire("a3a897", 4f, 345f, 925f, 386f, 968f, 386f, 1312f)
                wire("a3a897", 4f, 410f, 950f, 410f, 1000f, 442f, 1022f, 492f, 1022f)
                wire("a3a897", 4f, 421f, 1010f, 421f, 1312f)
                wire("c3c0a8", 4f, 1112f, 950f, 1112f, 1000f, 1080f, 1022f, 1030f, 1022f)
                wire("d0cdb5", 3f, 1112f, 1010f, 1112f, 1290f)
                wire("c3c7b5", 4f, 470f, 1050f, 575f, 1110f)
            }
            for (x in listOf(450f, 1050f)) dot(x, 322f, 9f, "0c1210", "c9c7ae", 4f)
        }

        private fun chip(x: Float, y: Float, w: Float, h: Float, hasPins: Boolean = false, vararg text: String) {
            if (hasPins) {
                for (pin in 6 until w.toInt() - 6 step 10) box(x + pin, y - 9, 5f, h + 18, "c4c2ac")
                for (pin in 6 until h.toInt() - 6 step 10) box(x - 9, y + pin, w + 18, 5f, "c4c2ac")
            }
            box(x + 3, y + 4, w, h, "00000088")
            box(x, y, w, h, fade(x, y, x + w, y + h, "2b2e2f", "101213"))
            box(x, y, w, 2f, "54585a")
            text.forEachIndexed { i, row -> write(row, x + w * 0.14f, y + h * 0.42f + i * 17, 15f, "7d8282") }
        }

        private fun capacitors() {
            capacitor(142f, 141f, 30f, 34f, "45463f")
            capacitor(142f, 211f, 26f, 58f)
            capacitor(1253f, 266f, 20f, 42f)
            capacitor(160f, 506f, 36f, 18f)
            capacitor(1252f, 712f, 24f, 58f)
            capacitor(157f, 930f, 28f, 60f)
            capacitor(222f, 888f, 42f, 28f)
            capacitor(276f, 948f, 52f, 28f)
            capacitor(338f, 1006f, 24f, 52f)
            capacitor(154f, 1080f, 34f, 64f)
            capacitor(206f, 1080f, 34f, 64f)
            capacitor(1333f, 886f, 26f, 54f)
            capacitor(1326f, 976f, 24f, 34f, "7a3f22")
            capacitor(1338f, 1164f, 28f, 18f)
            capacitor(1372f, 1206f, 16f, 42f, "8a4a2c")
            capacitor(525f, 1182f, 20f, 52f)
            capacitor(886f, 1172f, 20f, 50f)
            capacitor(922f, 1172f, 20f, 50f)
            capacitor(880f, 1252f, 18f, 48f)
            capacitor(138f, 300f, 28f, 56f)
            capacitor(238f, 306f, 48f, 27f)
            capacitor(300f, 352f, 26f, 46f)
            capacitor(150f, 742f, 30f, 56f)
            capacitor(226f, 752f, 48f, 27f)
            capacitor(140f, 846f, 46f, 26f)
            capacitor(1336f, 352f, 26f, 50f)
            capacitor(1216f, 352f, 46f, 26f)
            capacitor(1346f, 640f, 24f, 50f)
            capacitor(430f, 150f, 24f, 48f)
            capacitor(560f, 158f, 46f, 26f)
            capacitor(900f, 152f, 24f, 48f)
            capacitor(985f, 160f, 46f, 26f)
        }

        private fun capacitor(x: Float, y: Float, w: Float, h: Float, body: String = "a07f45") {
            box(x + 3, y + 4, w, h, "00000077")
            if (h > w) {
                val end = h * 0.24f
                box(x, y, w, h, fade(x, y, x + w, y, "e6e3cf", "a9a690"))
                box(x, y + end, w, h - 2 * end, fade(x, 0f, x + w, 0f, body, "6f5527"))
            } else {
                val end = w * 0.24f
                box(x, y, w, h, fade(x, y, x, y + h, "e6e3cf", "a9a690"))
                box(x + end, y, w - 2 * end, h, fade(0f, y, 0f, y + h, body, "6f5527"))
            }
        }

        private fun coil() {
            box(132f, 632f, 72f, 76f, "0d1010")
            box(140f, 640f, 58f, 40f, "1d2122")
            write("222", 146f, 672f, 20f, "a9ab9c")
            shape("b9b8a6", 134f, 686f, 186f, 684f, 160f, 706f, 140f, 706f)
        }

        /** The orange cable on the left. */
        private fun cable() {
            val copper = fade(92f, 500f, 335f, 790f, "a4561c", "c9761f")
            shape(copper, 236f, 585f, 276f, 585f, 276f, 770f, 262f, 790f, 100f, 790f, 100f, 744f, 236f, 744f)
            shape("59401f", 212f, 588f, 236f, 588f, 236f, 744f, 212f, 730f)
            wire("e39a3f", 5f, 250f, 590f, 250f, 757f, 100f, 757f)
            wire("8a4a12", 4f, 264f, 590f, 264f, 772f, 100f, 772f)
            shape(
                fade(92f, 500f, 335f, 590f, "6d3410", "a3541a"),
                92f, 502f, 250f, 496f, 338f, 512f, 334f, 580f, 300f, 596f, 92f, 590f,
            )
            write("RS821-0372-0", 136f, 528f, 22f, "f0dcc0")
            write("ASSY # 631-010", 136f, 552f, 22f, "f0dcc0")
            write("REV 2005", 136f, 577f, 22f, "f0dcc0")
        }

        private fun belowTheWheel() {
            for ((row, y) in (1104 until 1204 step 16).withIndex()) for (x in 560 + row % 2 * 11 until 876 step 22) {
                if (dice.next() < 0.95) box(x.toFloat(), y.toFloat(), 11f, 9f, dice.pick(listOf("cfd0ba", "b4b7a3", "dcdac4")))
            }
            for (x in 600 until 880 step 14) for (y in listOf(1212f, 1223f)) box(x.toFloat(), y, 7f, 6f, "aeb09c")
            for (x in listOf(630f, 726f, 792f)) {
                for (pin in 4 until 40 step 9) box(x + pin, 1222f, 4f, 50f, "c4c2ac")
                box(x, 1228f, 44f, 38f, "17191a")
            }
            for (x in 684 until 720 step 12) for (y in 1230 until 1268 step 9) box(x.toFloat(), y.toFloat(), 7f, 5f, "cfccb4")
            wire("d0cdb5", 3f, 850f, 1218f, 866f, 1218f, 866f, 1264f, 850f, 1264f)
            wire("d0cdb5", 3f, 926f, 1218f, 910f, 1218f, 910f, 1264f, 926f, 1264f)
            for (y in listOf(1226f, 1287f)) for (x in listOf(520f, 1020f)) {
                plate(x - 15, y - 22, 30f, 44f, 14f, fade(x - 15, y - 22, x + 15, y + 22, "f3f1e0", "a19f8b"))
                dot(x, y, 6f, "6b6a5c")
            }
            dot(560f, 1250f, 17f, "2a2f2d", "6b7068")
            dot(968f, 1238f, 17f, "2a2f2d", "6b7068")
        }

        private fun metalStrip() {
            box(88f, 212f, 1316f, 92f, fade(88f, 212f, 1404f, 304f, "4c5250", "b6b7a9"))
            box(88f, 236f, 1316f, 22f, "14181861")
            box(88f, 284f, 1316f, 8f, "fffff538")
            box(88f, 298f, 1316f, 5f, "d9d8c8")
            box(440f, 232f, 560f, 4f, "1c1d1b")
            plate(104f, 228f, 102f, 68f, 16f, plain("20262a"), "c9c8b8", 4f)
            plate(1284f, 228f, 104f, 68f, 16f, plain("20262a"), "c9c8b8", 4f)
            for (x in listOf(222f, 1194f)) {
                plate(x, 206f, 78f, 76f, 10f, fade(x, 206f, x + 78, 282f, "f1eedc", "b3b09c"))
                dot(x + 38, 244f, 17f, "cfccb8", "77766a")
                dot(x + 38, 244f, 7f, "2b2b27")
            }
            box(1008f, 230f, 44f, 12f, "e2b52c")
            box(1085f, 228f, 60f, 9f, "cfc9f0")
        }

        /** The case around the board, and the black glass around the screen. Its edges follow the shape of the phone's screen. */
        private fun plastic() {
            side(0f, isRight = false)
            side(419f, isRight = true)
            // The bright edges of the plastic, up one side, along the top and down the other. The bottom is covered later.
            pen("ffffff55", 0.8f)
            canvas.drawPath(outline(5.5f), line)
            pen("d8d6c6aa", 1f)
            canvas.drawPath(outline(11.5f), line)
            belowTheGlass {
                plate(3f, 664f, 11f, 85f, 2f, fade(3f, 0f, 14f, 0f, "e07f1a", "a9530d"))
                box(13f, 693f, 4f, 16f, "b8681c")
                dot(8f, 704f, 1.8f, "3b1c05", "e8b06a", 0.6f)
                box(0f, 927f, 432f, 33f, fade(0f, 927f, 432f, 960f, "3f4039", "a5a392"))
                box(13f, 927f, 406f, 1.2f, "e0decd")
                box(13f, 934f, 406f, 0.8f, "ffffff44")
                plate(70f, 937f, 42f, 9f, 3f, plain("23241f"), "b5b3a0", 0.8f)
                plate(318f, 937f, 56f, 9f, 3f, plain("23241f"), "b5b3a0", 0.8f)
            }
            glass()
            belowTheGlass {
                val top = plan.body.glassBottom
                box(14f, top - 3, 404f, 2f, "c9c8b8")
                box(0f, top, 432f, PodPlan.LONG - top, fade(0f, top, 432f, PodPlan.LONG, "0408084d", "06090905"))
                pen("f0eede80", 1.4f)
                val round = floatArrayOf(0f, 0f, 0f, 0f, 18f, 18f, 18f, 18f)
                canvas.drawPath(Path().apply { addRoundRect(13f, top + 41, 419f, 927f, round, Path.Direction.CW) }, line)
            }
            pen("ebe9d78c", 1.6f)
            canvas.drawPath(outline(2f), line)
        }

        /** With something scribbled on it. */
        private fun sticker() {
            dice = Dice(23)
            canvas.translate(52f, 873f)
            canvas.rotate(1.15f)
            box(-19f, -47f, 38f, 94f, "f8f8f8")
            box(-16f, -44f, 32f, 88f, "e6e6e6")
            for (row in 0 until 9) {
                pen("9a9a9a", 1.1f + dice.next().toFloat() * 0.8f)
                val y = -38 + row * 9.4f
                var x = -12f
                val scribble = Path().apply { moveTo(x, y) }
                while (x < 9) {
                    x += number(2, 6)
                    scribble.lineTo(x, y + number(-3, 4))
                }
                canvas.drawPath(scribble, line)
            }
            for (row in 0 until 26) {
                dice.next()
                box(9f, -40 + row * 3.1f, 5f, 1 + dice.next().toFloat() * 1.4f, "9a9a9a")
            }
        }

        /** Round like the screen at the top, and nearly square where it meets the metal strip. */
        private fun glass() {
            val radii = floatArrayOf(20f, 20f, 20f, 20f, 12f, 12f, 12f, 12f)
            val shape = Path().apply { addRoundRect(12.5f, plan.glassTop, 419.5f, plan.glassBottom, radii, Path.Direction.CW) }
            shape.op(outline(13f), Path.Op.INTERSECT)
            colour(fade(0f, plan.glassTop, 0f, plan.glassBottom, "0b0c0e", "060708"))
            canvas.drawPath(shape, fill)
            pen("55564d", 1.2f)
            canvas.drawPath(shape, line)
        }

        private fun side(x: Float, isRight: Boolean) {
            box(x, 0f, 13f, height, if (isRight) fade(x, 0f, x + 13, 0f, "8d8b7c", "4a4a42") else fade(x, 0f, x + 13, 0f, "2a2b27", "77776a"))
            var y = 40f
            while (y < height - 30) {
                box(x + 3, y, 7f, number(12, 40), dice.pick(listOf("1a1b18aa", "b5b3a066", "5d5c5088")))
                y += number(50, 120)
            }
        }
    }

    /** The same board as in a black and white photo: every colour of the drawing with its shade of grey. */
    private val GREYS = mapOf(
        "00000077" to "6b6b6b77", "00000088" to "6b6b6b88", "0408084d" to "0000000d", "060708" to "060606",
        "0a0b0c" to "6c6c6c", "0b0c0d" to "747474", "0b0c0e" to "0c0c0c", "0c0f0e" to "4e4e4e",
        "0c1210" to "6a6a6a", "0c1814" to "9b9b9b", "0d1010" to "6e6e6e", "0f1a1688" to "00000014",
        "101213" to "686868", "141816" to "5a5a5a", "17191a" to "6e6e6e", "1a1b18aa" to "242424b0",
        "1a2a22" to "a9a9a9", "1c1d1b" to "7c7c7c", "1c6b4a" to "868686", "1d2122" to "808080",
        "1f3a2f99" to "ffffff1c", "20262a" to "a8a8a8", "23241f" to "5a5a5a", "2a2b27" to "9a9a9a",
        "2a2f2d" to "808080", "2b2b27" to "5a5a5a", "2b2e2f" to "7c7c7c", "2b463a77" to "ffffff26",
        "33362f" to "666666", "34352f" to "8c8c8c", "3a3d3f" to "8e8e8e", "3b1c05" to "5a5a5a",
        "3f4039" to "9c9c9c", "45463f" to "767676", "4a4a42" to "a2a2a2", "4c5250" to "a4a4a4",
        "54585a" to "929292", "55564d" to "d8d8d8", "59401f" to "8e8e8e", "5c665b" to "858585",
        "5d5c5088" to "5c5c5c99", "5e4f33" to "7b7b7b", "5f5e53" to "bababa", "6b6a5c" to "7a7a7a",
        "6b7068" to "c0c0c0", "6d3410" to "c6c6c6", "6f5527" to "7a7a7a", "77766a" to "8c8c8c",
        "77776a" to "dadada", "7a3f22" to "7a7a7a", "7c8a7c" to "cdcdcd", "7d8282" to "b8b8b8",
        "7d8576" to "c0c0c0", "8a4a12" to "a2a2a2", "8a4a2c" to "868686", "8d8b77" to "c2c2c2",
        "8d8b7c" to "e0e0e0", "8f9686" to "dedede", "a07f45" to "9c9c9c", "a19f8b" to "bcbcbc",
        "a3541a" to "d8d8d8", "a3a897" to "d6d6d6", "a4561c" to "bdbdbd", "a5a392" to "cacaca",
        "a9530d" to "a6a6a6", "a9a690" to "c4c4c4", "a9ab9c" to "c6c6c6", "a9ae9c" to "d2d2d2",
        "aeb09c" to "d0d0d0", "b3b09c" to "d6d6d6", "b4b7a3" to "cccccc", "b5b3a0" to "ececec",
        "b5b3a066" to "ffffff77", "b6b7a9" to "bebebe", "b8681c" to "b8b8b8", "b9b7a2" to "dcdcdc",
        "b9b8a6" to "dedede", "c3c0a8" to "e2e2e2", "c3c7b5" to "e2e2e2", "c4c2ac" to "d8d8d8",
        "c7c6ae" to "e6e6e6", "c9761f" to "cbcbcb", "c9c7ae" to "f0f0f0", "c9c8b8" to "ffffff",
        "c9ccb8" to "e4e4e4", "cfc9f0" to "d6d6d6", "cfccb4" to "ececec", "cfccb8" to "dcdcdc",
        "cfd0ba" to "e4e4e4", "d0cdb5" to "e8e8e8", "d8d6c6aa" to "ffffffcc", "d9d8c8" to "ececec",
        "dcdac4" to "f0f0f0", "e07f1a" to "cfcfcf", "e0decd" to "f6f6f6", "e2b52c" to "e2e2e2",
        "e39a3f" to "e6e6e6", "e6e3cf" to "f4f4f4", "e8b06a" to "e8e8e8", "e8c21a" to "a8a8a8",
        "ebe9d78c" to "ffffffd0", "f0dcc0" to "ffffff", "f0eede80" to "ffffffb0", "f0f2e2" to "f2f2f2",
        "f1eedc" to "efefef", "f3f1e0" to "f0f0f0", "fff08a" to "b2b2b2", "ffffff44" to "f7f7f744",
        "ffffff55" to "ffffff88",
    )
}
