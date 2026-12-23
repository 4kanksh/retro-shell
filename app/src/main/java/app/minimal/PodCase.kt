package app.minimal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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
private class Dice(private var seed: Long) {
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
class PodCase(private val pod: Pod, private val screen: Int, private val dp: Float, private val corners: Corners) : SimpleDrawable() {
    private val paint = Paint()
    private val specks = Paint().apply { shader = grain(22) }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        color = 0x1FFFFFFF
    }
    private var outline = Path()

    /** The app list is open. It has the colour of the screen. */
    var isCovered = false
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    override fun onBoundsChange(bounds: Rect) {
        paint.shader = LinearGradient(
            bounds.width() * 0.14f, 0f, bounds.width() * 0.88f, bounds.height().toFloat(), pod.top, pod.bottom, Shader.TileMode.CLAMP,
        )
        outline = corners.outline(bounds.width().toFloat(), bounds.height().toFloat(), 2 * dp)
        if (pod.isClear && !bounds.isEmpty) CircuitBoard.prepare(bounds.width(), bounds.height(), corners) { invalidateSelf() }
    }

    override fun draw(canvas: Canvas) {
        if (isCovered) return canvas.drawColor(screen)
        val board = if (pod.isClear) CircuitBoard.picture(bounds.width(), bounds.height()) else null
        if (board != null) return canvas.drawBitmap(board, 0f, 0f, null)
        canvas.drawRect(bounds, paint)
        if (pod.isClear) return
        canvas.drawRect(bounds, specks)
        canvas.drawPath(outline, edge)
    }
}

/**
 * A drawn circuit board behind clear plastic. It has thousands of parts, so it is drawn once, in the background, and kept.
 * All sizes are those of a screen that is [PodHome.WIDTH] wide, like in [PodHome].
 */
object CircuitBoard {
    /** The wheel lies over the middle of the board. */
    const val WHEEL = 288

    /** From the middle of the wheel to the bottom of the screen. */
    const val WHEEL_ABOVE_BOTTOM = 241

    /** The black glass around the screen, from the top and from the bottom of the phone. */
    const val GLASS_TOP = 14
    const val GLASS_ABOVE_BOTTOM = 401
    private val main = Handler(Looper.getMainLooper())
    private var ready: Bitmap? = null
    private var isDrawing = false

    fun picture(width: Int, height: Int): Bitmap? = ready?.takeIf { it.width == width && it.height == height }

    /** Another theme was chosen, so the large picture isn't needed any more. */
    fun forget() {
        ready = null
    }

    fun prepare(width: Int, height: Int, corners: Corners, onReady: () -> Unit) {
        if (picture(width, height) != null) return
        if (isDrawing) {
            // Someone else is waiting for it already, perhaps for another size.
            main.postDelayed({ if (picture(width, height) != null) onReady() else prepare(width, height, corners, onReady) }, 100)
            return
        }
        isDrawing = true
        thread(name = "circuit board") {
            val drawn = runCatching {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    val canvas = Canvas(bitmap)
                    // The same unit as the screen and the wheel, which lie on top. A wide phone gets a wider board.
                    val unit = minOf(width / PodHome.WIDTH, height / PodHome.HEIGHT)
                    val wide = width / PodHome.WIDTH
                    canvas.scale(wide, unit)
                    Artist(canvas, height / unit) { corners.outline(PodHome.WIDTH, height / unit, it, wide, unit) }.draw()
                }
            }.getOrNull()
            main.post {
                isDrawing = false
                if (drawn == null) return@post
                ready = drawn
                onReady()
            }
        }
    }

    /** Draws for a phone that is [LONG] long. On others only the black glass around the screen is longer or shorter. */
    private class Artist(
        private val canvas: Canvas,
        private val height: Float,
        /** The shape of the screen, moved inwards. */
        private val outline: (inset: Float) -> Path,
    ) {
        private var dice = Dice(1263960926)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val print = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = systemFont("DroidSansMono.ttf", 400) }

        private fun number(from: Int, until: Int) = from + dice.next().toFloat() * (until - from)

        private fun fade(x: Float, y: Float, toX: Float, toY: Float, from: String, to: String) =
            LinearGradient(x, y, toX, toY, hex(from), hex(to), Shader.TileMode.CLAMP)

        private fun colour(value: String) {
            fill.shader = null
            fill.color = hex(value)
        }

        private fun colour(value: Shader) {
            fill.color = Color.BLACK
            fill.shader = value
        }

        private fun pen(value: String, thick: Float) {
            line.color = hex(value)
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
            print.color = hex(value)
            canvas.drawText(text, x, y, print)
        }

        fun draw() {
            box(0f, 0f, PodHome.WIDTH, height, fade(0f, 0f, PodHome.WIDTH, 0f, "34352f", "5f5e53"))
            canvas.save()
            canvas.translate(0f, height - LONG)
            canvas.save()
            // The board has units of its own, with the middle of the wheel at 760, 680.
            canvas.translate(PodHome.WIDTH / 2, LONG - WHEEL_ABOVE_BOTTOM)
            canvas.scale(0.322f, 0.344f)
            canvas.translate(-760f, -680f)
            board()
            canvas.restore()
            canvas.restore()
            plastic()
        }

        private fun board() {
            box(98f, 300f, 1294f, 985f, fade(98f, 300f, 1392f, 1285f, "0c1814", "1a2a22"))
            val rest = dice
            dice = Dice(91)
            repeat(26) {
                box(number(100, 1100), number(310, 1200), number(60, 200), number(40, 130), dice.pick(listOf("1f3a2f99", "0f1a1688", "2b463a77")))
            }
            dice = rest
            repeat(70) { tracks() }
            dice = Dice(4711)
            parts(1115, 330, 1180, 470, 16)
            parts(1190, 560, 1250, 780, 16)
            parts(1130, 900, 1180, 1270, 44)
            parts(1185, 1150, 1225, 1270, 14)
            parts(1090, 1050, 1130, 1270, 16)
            parts(1230, 1246, 1378, 1270, 10)
            dice = rest
            parts(110, 320, 375, 480, 55)
            parts(290, 600, 330, 780, 14)
            parts(112, 800, 372, 1270, 210)
            parts(1185, 350, 1378, 520, 55)
            parts(1262, 655, 1378, 1235, 135)
            parts(1185, 790, 1262, 1030, 40)
            parts(440, 1090, 590, 1265, 50)
            parts(880, 1100, 1090, 1265, 55)
            repeat(260) {
                val x = dice.pick(listOf(number(110, 375), number(1190, 1380), number(450, 1090)))
                val y = if (x > 400 && x < 1100) number(1090, 1270) else number(320, 1270)
                dot(x, y, 2.6f, "cfccb4")
            }
            boxes(
                "1c6b4a", 242f, 1186f, 50f, 42f, 395f, 1200f, 46f, 36f, 300f, 1215f, 60f, 18f, 190f, 462f, 34f, 26f, 345f, 790f, 16f, 60f,
            )
            wires()
            chip(207f, 362f, 96f, 96f, hasPins = true, "27", "R4")
            capacitors()
            coil()
            cable()
            chip(1190f, 382f, 52f, 62f)
            chip(1270f, 372f, 48f, 54f)
            chip(1288f, 470f, 22f, 34f)
            chip(1322f, 470f, 22f, 34f)
            for (y in 360 until 455 step 14) box(1330f, y.toFloat(), 46f, 6f, dice.pick(listOf("c7c6ae", "8d8b77")))
            chip(1257f, 538f, 92f, 108f, hasPins = false, "K4M", "512", "-75")
            for (y in 542 until 645 step 9) box(1349f, y.toFloat(), 14f, 4.5f, "c4c2ac")
            box(1262f, 526f, 82f, 5f, "c4c2ac")
            for (i in 0 until 9) box(1284f, 672f + i * 10, number(60, 98), 3.5f, "b9b7a2")
            wire("e6e3cf", 5f, 1300f, 672f, 1300f, 705f)
            box(1184f, 1036f, 102f, 104f, "0b0c0d")
            box(1184f, 1036f, 102f, 2f, "3a3d3f")
            box(1230f, 1156f, 66f, 84f, "0a0b0c")
            box(1296f, 1160f, 8f, 76f, "c4c2ac")
            dot(1175f, 1124f, 16f, "e8c21a")
            dot(1170f, 1119f, 6f, "fff08a")
            belowTheWheel()
            metalStrip()
        }

        /** Thin tracks side by side. */
        private fun tracks() {
            val x = dice.pick(listOf(number(110, 380), number(1180, 1370), number(420, 980)))
            val y = if (x > 400 && x < 1000) number(1080, 1260) else number(320, 1260)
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
            for (radius in listOf(462f, 474f)) for ((from, until) in listOf(2.2f to 2.62f, 3.75f to 4.05f, 5.4f to 5.65f)) {
                canvas.drawArc(
                    760 - radius, 680 - radius, 760 + radius, 680 + radius,
                    Math.toDegrees(from.toDouble()).toFloat(), Math.toDegrees((until - from).toDouble()).toFloat(), false, line,
                )
            }
            wire("a3a897", 4f, 345f, 925f, 386f, 968f, 386f, 1312f)
            wire("a3a897", 4f, 410f, 950f, 410f, 1000f, 442f, 1022f, 492f, 1022f)
            wire("a3a897", 4f, 421f, 1010f, 421f, 1312f)
            wire("c3c0a8", 4f, 1112f, 950f, 1112f, 1000f, 1080f, 1022f, 1030f, 1022f)
            wire("d0cdb5", 3f, 1112f, 1010f, 1112f, 1290f)
            wire("c3c7b5", 4f, 470f, 1050f, 575f, 1110f)
            for (x in listOf(450f, 1050f)) dot(x, 347f, 9f, "0c1210", "c9c7ae", 4f)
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
            capacitor(142f, 345f, 30f, 34f, "45463f")
            capacitor(142f, 415f, 26f, 58f)
            capacitor(157f, 890f, 28f, 60f)
            capacitor(222f, 848f, 42f, 28f)
            capacitor(276f, 908f, 52f, 28f)
            capacitor(338f, 966f, 24f, 52f)
            capacitor(154f, 1040f, 34f, 64f)
            capacitor(206f, 1040f, 34f, 64f)
            capacitor(160f, 606f, 36f, 18f)
            capacitor(1252f, 762f, 24f, 58f)
            capacitor(1333f, 846f, 26f, 54f)
            capacitor(1326f, 936f, 24f, 34f, "7a3f22")
            capacitor(1338f, 1124f, 28f, 18f)
            capacitor(1372f, 1166f, 16f, 42f, "8a4a2c")
            capacitor(525f, 1142f, 20f, 52f)
            capacitor(886f, 1132f, 20f, 50f)
            capacitor(922f, 1132f, 20f, 50f)
            capacitor(880f, 1212f, 18f, 48f)
            capacitor(1253f, 470f, 20f, 42f)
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
            canvas.save()
            canvas.translate(0f, height - LONG)
            plate(3f, 712f, 11f, 85f, 2f, fade(3f, 0f, 14f, 0f, "e07f1a", "a9530d"))
            box(13f, 741f, 4f, 16f, "b8681c")
            dot(8f, 752f, 1.8f, "3b1c05", "e8b06a", 0.6f)
            box(0f, 927f, 432f, 33f, fade(0f, 927f, 432f, 960f, "3f4039", "a5a392"))
            box(13f, 927f, 406f, 1.2f, "e0decd")
            box(13f, 934f, 406f, 0.8f, "ffffff44")
            plate(70f, 937f, 42f, 9f, 3f, plain("23241f"), "b5b3a0", 0.8f)
            plate(318f, 937f, 56f, 9f, 3f, plain("23241f"), "b5b3a0", 0.8f)
            canvas.restore()
            glass()
            canvas.translate(0f, height - LONG)
            box(14f, 556f, 404f, 2f, "c9c8b8")
            box(0f, 559f, 432f, 401f, fade(0f, 559f, 432f, 960f, "0408084d", "06090905"))
            box(0f, 559f, 432f, 401f, RadialGradient(40f, 840f, 130f, hex("e1ebd71f"), hex("e1ebd700"), Shader.TileMode.CLAMP))
            pen("f0eede80", 1.4f)
            val round = floatArrayOf(0f, 0f, 0f, 0f, 18f, 18f, 18f, 18f)
            canvas.drawPath(Path().apply { addRoundRect(13f, 600f, 419f, 927f, round, Path.Direction.CW) }, line)
            canvas.translate(0f, LONG - height)
            pen("ebe9d78c", 1.6f)
            canvas.drawPath(outline(2f), line)
        }

        /** Round like the screen at the top, and nearly square where it meets the metal strip. */
        private fun glass() {
            val bottom = height - GLASS_ABOVE_BOTTOM
            val shape = Path().apply { addRoundRect(12f, GLASS_TOP.toFloat(), 420f, bottom, 12f, 12f, Path.Direction.CW) }
            shape.op(outline(13f), Path.Op.INTERSECT)
            colour(fade(0f, 14f, 0f, bottom, "0b0c0e", "060708"))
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

    private const val LONG = 960f
}
