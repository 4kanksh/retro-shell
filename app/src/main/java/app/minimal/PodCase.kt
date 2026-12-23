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
import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread
import kotlin.math.max

/** Random numbers that are the same every time, so that the case never changes. */
private class Dice(private var seed: Long) {
    fun next(): Double {
        seed = seed * 16807 % 2147483647
        return seed / 2147483647.0
    }

    fun between(from: Int, until: Int): Int = from + Math.floor(next() * (until - from)).toInt()
    fun <T> pick(list: List<T>): T = list[between(0, list.size)]
}

/** Such as "9a5a22", or "c9cfc899" with how solid it is at the end. */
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

/** The case of the iPod, which fills the whole screen behind everything else. */
class PodCase(private val pod: Pod, private val dp: Float) : SimpleDrawable() {
    private val paint = Paint()
    private val specks = Paint().apply { shader = grain(22) }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        color = 0x1FFFFFFF
    }

    /** The app list is open. It has a plain background. */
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
        if (pod.isClear && !bounds.isEmpty) CircuitBoard.prepare(bounds.width(), bounds.height()) { invalidateSelf() }
    }

    override fun draw(canvas: Canvas) {
        if (isCovered) return canvas.drawColor(Color.BLACK)
        val board = if (pod.isClear) CircuitBoard.picture(bounds.width(), bounds.height()) else null
        if (board != null) return canvas.drawBitmap(board, 0f, 0f, null)
        canvas.drawRect(bounds, paint)
        if (pod.isClear) return
        canvas.drawRect(bounds, specks)
        canvas.drawRoundRect(dp, dp, bounds.width() - dp, bounds.height() - dp, 28 * dp, 28 * dp, edge)
    }
}

/**
 * A made-up circuit board behind smoked plastic. It has thousands of parts, so it is drawn once, in the background, and kept.
 * All sizes are those of a screen that is [WIDTH] wide.
 */
object CircuitBoard {
    private const val WIDTH = 432f
    private const val HEIGHT = 960f
    private const val SMOKE = 0.42f
    private val main = Handler(Looper.getMainLooper())
    private var ready: Bitmap? = null
    private var isDrawing = false

    fun picture(width: Int, height: Int): Bitmap? = ready?.takeIf { it.width == width && it.height == height }

    /** Another theme was chosen, so the large picture isn't needed any more. */
    fun forget() {
        ready = null
    }

    fun prepare(width: Int, height: Int, onReady: () -> Unit) {
        if (picture(width, height) != null) return
        if (isDrawing) {
            // Someone else is waiting for it already, perhaps for another size.
            main.postDelayed({ if (picture(width, height) != null) onReady() else prepare(width, height, onReady) }, 100)
            return
        }
        isDrawing = true
        thread(name = "circuit board") {
            val drawn = runCatching {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    val canvas = Canvas(bitmap)
                    val scale = max(width / WIDTH, height / HEIGHT)
                    canvas.scale(scale, scale)
                    Artist(canvas, width / scale, height / scale).draw()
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

    private class Artist(private val canvas: Canvas, private val seenWidth: Float, private val seenHeight: Float) {
        private val dice = Dice(91)
        private val used = mutableListOf<FloatArray>()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val print = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }

        private fun box(x: Float, y: Float, w: Float, h: Float, colour: String) {
            fill.shader = null
            fill.color = hex(colour)
            canvas.drawRect(x, y, x + w, y + h, fill)
        }

        private fun shine(x: Float, y: Float, w: Float, h: Float, from: String, to: String, sideways: Boolean = false) {
            fill.color = Color.BLACK
            fill.shader = LinearGradient(
                x, y, if (sideways) x + w else x + w * 0.4f, if (sideways) y else y + h, hex(from), hex(to), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(x, y, x + w, y + h, fill)
            fill.shader = null
        }

        private fun dot(x: Float, y: Float, radius: Float, colour: String) {
            fill.shader = null
            fill.color = hex(colour)
            canvas.drawCircle(x, y, radius, fill)
        }

        private fun shadow(x: Float, y: Float, w: Float, h: Float, depth: Float) {
            fill.shader = null
            fill.color = Color.BLACK
            fill.setShadowLayer(depth * 1.6f, depth, depth * 1.6f, 0xCC000000.toInt())
            canvas.drawRect(x, y, x + w, y + h, fill)
            fill.clearShadowLayer()
        }

        private fun write(text: String, x: Float, y: Float, size: Float, colour: String) {
            print.textSize = size
            print.color = hex(colour)
            canvas.drawText(text, x, y, print)
        }

        private fun isFree(x: Float, y: Float, w: Float, h: Float, gap: Float) =
            used.none { x < it[0] + it[2] + gap && x + w + gap > it[0] && y < it[1] + it[3] + gap && y + h + gap > it[1] }

        private fun take(x: Float, y: Float, w: Float, h: Float) = used.add(floatArrayOf(x, y, w, h))

        private fun number(from: Int, until: Int) = dice.between(from, until).toFloat()

        fun draw() {
            shine(0f, 0f, WIDTH, HEIGHT, "2f3f37", "1f2b26")
            repeat(34) { copperArea() }
            repeat(135) { tracks() }
            repeat(30) { solderPoints() }
            chip(20f, 510f, 34f, 28f)
            chip(366f, 880f, 38f, 34f)
            chip(196f, 14f, 40f, 22f)
            ribbon()
            connector(150f, 512f, 24)
            connector(60f, 20f, 16)
            connector(150f, 930f, 20)
            listOf(24 to 566, 384 to 574, 62 to 840, 300 to 900, 330 to 20, 380 to 520).zip(listOf(26, 28, 28, 30, 28, 26)).forEach { (at, width) ->
                can(at.first.toFloat(), at.second.toFloat(), width.toFloat(), 12f)
            }
            coil(344f, 552f, 20f)
            coil(34f, 884f, 22f)
            coil(392f, 702f, 20f)
            repeat(44) {
                val x = number(4, 412)
                val rows = listOf(number(490, 560), number(780, 945), number(4, 46), number(560, 880))
                capacitor(x, dice.pick(rows))
            }
            repeat(2600) { rowOfParts() }
            repeat(300) {
                val x = number(4, 428)
                val y = number(4, 956)
                if (isFree(x - 2, y - 2, 4f, 4f, 0f)) {
                    dot(x, y, 1.9f, "b8954c")
                    dot(x - 0.5f, y - 0.5f, 1f, "e6cd8d")
                }
            }
            plastic()
        }

        /** Copper under the varnish. */
        private fun copperArea() {
            val x = number(-20, 400)
            val y = number(-20, 940)
            val w = number(30, 120)
            val h = number(20, 90)
            val cut = 8f
            val shape = Path().apply {
                moveTo(x + cut, y)
                lineTo(x + w - cut, y)
                lineTo(x + w, y + cut)
                lineTo(x + w, y + h - cut)
                lineTo(x + w - cut, y + h)
                lineTo(x + cut, y + h)
                lineTo(x, y + h - cut)
                lineTo(x, y + cut)
                close()
            }
            fill.color = hex(dice.pick(listOf("37493fcc", "2d3c35cc", "3f5146b3")))
            canvas.drawPath(shape, fill)
            line.color = hex("1a2420")
            line.strokeWidth = 0.8f
            canvas.drawPath(shape, line)
        }

        private fun hole(x: Float, y: Float, radius: Float) {
            dot(x, y, radius, "8f8a6d")
            dot(x - 0.3f, y - 0.3f, radius * 0.75f, "c3bfa4")
            dot(x, y, radius * 0.45f, "101512")
        }

        /** A bundle of tracks side by side that bends once. */
        private fun tracks() {
            val isUpright = dice.next() < 0.5
            val count = dice.between(3, 12)
            val x = number(-20, 420)
            val y = number(-20, 950)
            val side = if (dice.next() < 0.5) 1 else -1
            val first = number(12, 70)
            val slope = number(6, 34)
            val last = number(12, 70)
            for (track in 0 until count) {
                val across = track * 2.1f
                val bend = first - across * 0.414f * side
                val end = across + side * slope
                val points = listOf(
                    0f to across, bend to across, bend + slope to end, bend + slope + last + (track % 2) * 4 to end,
                ).map { (along, off) -> if (isUpright) x + off to y + along else x + along to y + off }
                for ((shift, colour, thick) in listOf(Triple(0.45f, "141d18", 1.1f), Triple(0f, "566e60", 0.95f))) {
                    line.color = hex(colour)
                    line.strokeWidth = thick
                    canvas.drawPath(
                        Path().apply {
                            points.forEachIndexed { i, (px, py) -> if (i == 0) moveTo(px + shift, py + shift) else lineTo(px + shift, py + shift) }
                        },
                        line,
                    )
                }
                if (track % 2 == 0) hole(points[3].first, points[3].second, 1.25f)
                if (track % 3 == 0) hole(points[0].first, points[0].second, 1.1f)
            }
        }

        private fun solderPoints() {
            val x = number(0, 420)
            val y = number(0, 950)
            // The limits are rolled again for every point, which leaves ragged edges.
            var column = 0
            while (column < dice.between(3, 8)) {
                var row = 0
                while (row < dice.between(1, 4)) hole(x + column * 4, y + row++ * 4, 1.2f)
                column++
            }
        }

        private fun code() = dice.pick(listOf("K", "S", "PP", "TL", "WM", "BC", "AT")) + dice.between(1000, 9999) +
            dice.pick(listOf("A", "B", "C", "-F", "E"))

        private fun chip(x: Float, y: Float, w: Float, h: Float) {
            take(x - 5, y - 5, w + 10, h + 10)
            line.color = hex("c9cfc899")
            line.strokeWidth = 0.6f
            canvas.drawRect(x - 6.5f, y - 6.5f, x + w + 6.5f, y + h + 6.5f, line)
            var pin = 3f
            while (pin < w - 3) {
                shine(x + pin, y - 4.5f, 1.6f, h + 9, "e2e1da", "8e8d86", sideways = true)
                box(x + pin, y - 4.5f, 1.6f, 1f, "ffffff99")
                box(x + pin, y + h + 3.4f, 1.6f, 1.1f, "5d5c57")
                pin += 3.1f
            }
            pin = 3f
            while (pin < h - 3) {
                box(x - 4.5f, y + pin, w + 9, 1.6f, "bdbcb4")
                box(x - 4.5f, y + pin, 1.2f, 1.6f, "f0efe8")
                box(x + w + 3.3f, y + pin, 1.2f, 1.6f, "6b6a65")
                pin += 3.1f
            }
            shadow(x, y, w, h, 2f)
            shine(x, y, w, h, "2f3134", "141517")
            box(x, y, w, 0.7f, "5b5e61")
            box(x, y, 0.7f, h, "46494c")
            dot(x + 5, y + 5, 1.5f, "0a0b0c")
            val size = minOf(6f, w / 8)
            write(code(), x + w * 0.14f, y + h * 0.46f, size, "9a9d9c")
            write(code(), x + w * 0.14f, y + h * 0.46f + size * 1.35f, size * 0.85f, "7c7f7e")
        }

        /** The orange cable on the left. */
        private fun ribbon() {
            take(0f, 640f, 64f, 140f)
            val shape = Path().apply {
                moveTo(0f, 650f)
                lineTo(56f, 650f)
                lineTo(56f, 676f)
                lineTo(34f, 684f)
                lineTo(30f, 772f)
                lineTo(0f, 772f)
                close()
            }
            fill.color = hex("9a5a22")
            fill.setShadowLayer(5f, 0f, 3f, 0xCC000000.toInt())
            canvas.drawPath(shape, fill)
            fill.clearShadowLayer()
            canvas.save()
            canvas.clipPath(shape)
            shine(0f, 640f, 60f, 140f, "d08a3e", "8a4c1a")
            line.strokeWidth = 1f
            for (wire in 0 until 10) {
                line.color = hex(if (wire % 2 == 1) "e3a55c" else "a7652a")
                canvas.drawPath(
                    Path().apply {
                        moveTo(3 + wire * 2.8f, 772f)
                        lineTo(3 + wire * 2.8f, 684f)
                        lineTo(10 + wire * 4.4f, 674f)
                        lineTo(10 + wire * 4.4f, 650f)
                    },
                    line,
                )
            }
            write("FLEX-0372-A", 5f, 664f, 6f, "4c2608")
            write("REV 05", 5f, 671f, 5f, "4c2608")
            shine(0f, 700f, 34f, 10f, "ffffff40", "ffffff00")
            canvas.restore()
            for (contact in 0 until 11) shine(6 + contact * 4.4f, 645f, 2.6f, 7f, "f1d490", "a47a2e")
        }

        private fun connector(x: Float, y: Float, pins: Int) {
            val w = pins * 4 + 8f
            take(x - 2, y - 5, w + 4, 22f)
            for (pin in 0 until pins) shine(x + 5 + pin * 4, y - 4, 2f, 19f, "f0d99a", "8d6c2c")
            shadow(x, y, w, 11f, 1.5f)
            shine(x, y, w, 11f, "d6d0bd", "9f9986")
            box(x + 3, y + 4, w - 6, 3.4f, "6d675a")
            for (pin in 0 until pins) box(x + 5 + pin * 4, y + 4, 1.6f, 3.4f, "d9b765")
        }

        /** A shiny metal box. */
        private fun can(x: Float, y: Float, w: Float, h: Float) {
            if (!isFree(x, y, w, h, 2f)) return
            take(x, y, w, h)
            fill.color = hex("999999")
            fill.setShadowLayer(3f, 0f, 2f, 0xCC000000.toInt())
            canvas.drawRoundRect(x, y, x + w, y + h, 3f, 3f, fill)
            fill.clearShadowLayer()
            fill.shader = LinearGradient(
                x, y, x + w, y + h,
                listOf("8c8f90", "e4e6e5", "a5a8a8", "d5d7d6", "7d8081").map(::hex).toIntArray(), null, Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(x, y, x + w, y + h, 3f, 3f, fill)
            fill.shader = null
            line.color = hex("5f6263")
            line.strokeWidth = 0.6f
            canvas.drawRoundRect(x + 1.6f, y + 1.6f, x + w - 1.6f, y + h - 1.6f, 2f, 2f, line)
            write("${dice.between(12, 40)}.000", x + 3.4f, y + h / 2 + 1.6f, 4.4f, "4d5051")
        }

        private fun coil(x: Float, y: Float, size: Float) {
            if (!isFree(x, y, size, size, 2f)) return
            take(x, y, size, size)
            shadow(x, y, size, size, 1.5f)
            shine(x, y, size, size, "8d9091", "5c5f61")
            line.color = hex("b0733f")
            line.strokeWidth = 0.9f
            var radius = 3f
            while (radius < size / 2 - 2) {
                canvas.drawCircle(x + size / 2, y + size / 2, radius, line)
                radius += 1.7f
            }
            dot(x + size / 2, y + size / 2, 2.6f, "6a6d6f")
        }

        private fun capacitor(x: Float, y: Float) {
            if (!isFree(x, y, 17f, 9f, 1.5f)) return
            take(x, y, 17f, 9f)
            shadow(x, y, 17f, 9f, 1.2f)
            box(x, y + 1, 17f, 7f, "c9c8c2")
            shine(x + 1.6f, y, 13.8f, 9f, "d39a45", "93621f")
            box(x + 2.4f, y, 2.6f, 9f, "5f3d12")
            write("107", x + 6.4f, y + 6.4f, 4.6f, "4a2f0d")
        }

        /** Up to six tiny parts of one kind next to each other. */
        private fun rowOfParts() {
            val isUpright = dice.next() < 0.5
            val count = dice.between(1, 7)
            val kind = dice.pick(listOf('c', 'c', 'c', 'b', 'b', 'c', 'r'))
            val x = number(4, 426)
            val y = number(4, 954)
            val w = if (isUpright) count * GAP else LONG
            val h = if (isUpright) LONG else count * GAP
            if (x + w > 430 || !isFree(x, y, w, h, 1.6f)) return
            take(x, y, w, h)
            for (i in 0 until count) part(if (isUpright) x + i * GAP else x, if (isUpright) y else y + i * GAP, isUpright, kind)
            if (dice.next() < 0.35 && isFree(x, y - 5, 14f, 4f, 0f)) {
                write((if (kind == 'r') "R" else "C") + dice.between(1, 400), x, y - 1.2f, 3.6f, "cdd3cccc")
            }
        }

        private fun part(x: Float, y: Float, isUpright: Boolean, kind: Char) {
            val w = if (isUpright) SHORT else LONG
            val h = if (isUpright) LONG else SHORT
            box(x + 0.8f, y + 1.1f, w, h, "00000099")
            when (kind) {
                'c' -> shine(x, y, w, h, "bd9f76", "836845")
                'b' -> shine(x, y, w, h, "a19888", "6e675b")
                else -> shine(x, y, w, h, "3a3d40", "222426")
            }
            if (isUpright) {
                box(x, y, w, END, "e6e5df")
                box(x, y + h - END, w, END, "a3a29b")
            } else {
                box(x, y, END, h, "e6e5df")
                box(x + w - END, y, END, h, "a3a29b")
            }
            box(x, y, w, 0.5f, "ffffff59")
        }

        /** The smoked plastic in front, with its bright edge and six screws. */
        private fun plastic() {
            fill.color = Color.argb((SMOKE * 255).toInt(), 9, 12, 13)
            canvas.drawRect(0f, 0f, seenWidth, seenHeight, fill)
            fill.color = Color.BLACK
            fill.shader = LinearGradient(
                0f, 0f, seenWidth, seenHeight,
                listOf("ffffff21", "ffffff05", "ffffff14", "ffffff00", "0000006b").map(::hex).toIntArray(),
                floatArrayOf(0f, 0.3f, 0.52f, 0.56f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, seenWidth, seenHeight, fill)
            fill.shader = null
            val shine = 0.42f - SMOKE * 0.42f
            for ((thick, inset, strength) in listOf(Triple(9f, 4.5f, 0.8f), Triple(2f, 10f, 1.3f), Triple(1f, 14f, 0.6f))) {
                line.color = Color.argb((shine * strength * 255).toInt(), 222, 230, 232)
                line.strokeWidth = thick
                val corner = 28 - inset * 0.6f
                canvas.drawRoundRect(inset, inset, seenWidth - inset, seenHeight - inset, corner, corner, line)
            }
            for (y in listOf(30f, 494f, seenHeight - 24)) for (x in listOf(25f, seenWidth - 25)) screw(x, y)
        }

        private fun screw(x: Float, y: Float) {
            fill.color = Color.BLACK
            fill.shader = RadialGradient(x - 2, y - 2, 8f, hex("c6c8c7"), hex("5b5d5d"), Shader.TileMode.CLAMP)
            fill.alpha = 175
            canvas.drawCircle(x, y, 7f, fill)
            fill.shader = null
            line.color = hex("1c1d1eaf")
            line.strokeWidth = 1.8f
            canvas.drawLine(x - 3.6f, y - 1.5f, x + 3.6f, y + 1.5f, line)
            canvas.drawLine(x + 1.5f, y - 3.6f, x - 1.5f, y + 3.6f, line)
        }
    }

    private const val LONG = 6.4f
    private const val SHORT = 3.6f
    private const val GAP = 5.2f
    private const val END = 1.5f
}
