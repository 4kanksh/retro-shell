package app.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PodTest {
    private fun at(degrees: Int, distance: Float = 0.7f): Pair<Float, Float> {
        val angle = Math.toRadians(degrees.toDouble())
        return cos(angle).toFloat() * distance to sin(angle).toFloat() * distance
    }

    private fun turn(degrees: IntProgression): Pair<Int, Wheel.Turn> {
        val (x, y) = at(degrees.first)
        val turn = Wheel.Turn(x, y)
        return degrees.sumOf { step -> at(step).let { turn.moveTo(it.first, it.second) } } to turn
    }

    @Test
    fun `each side of the wheel is its own button`() {
        assertEquals(Wheel.Part.MENU, Wheel.part(0f, -0.7f))
        assertEquals(Wheel.Part.PLAY, Wheel.part(0f, 0.7f))
        assertEquals(Wheel.Part.NEXT, Wheel.part(0.7f, 0f))
        assertEquals(Wheel.Part.PREVIOUS, Wheel.part(-0.7f, 0f))
        assertEquals(Wheel.Part.BUTTON, Wheel.part(0.2f, 0.1f))
        assertNull(Wheel.part(0.9f, 0.9f))
    }

    @Test
    fun `turning clockwise counts up and the other way counts down`() {
        assertEquals(4, turn(0..90 step 5).first)
        assertEquals(-4, turn(90 downTo 0 step 5).first)
    }

    @Test
    fun `a whole round passes the place where the angle jumps`() = assertEquals(16, turn(0..360 step 5).first)

    @Test
    fun `a small movement is still a press`() {
        assertFalse(turn(0..15 step 5).second.hasTurned)
        assertTrue(turn(0..30 step 5).second.hasTurned)
    }

    private val tones = intArrayOf(0xFF000000.toInt(), 0xFF646464.toInt(), 0xFFC8C8C8.toInt())

    @Test
    fun `a cover goes from the dark to the light colour`() {
        val row = ScreenLines.draw(IntArray(256) { it }, 256, tones, 5)
        assertEquals(0xFF000000.toInt(), row.first())
        assertEquals(0xFFD8D8D8.toInt(), row.last())
        assertEquals(row.sorted(), row.toList())
    }

    @Test
    fun `two of five rows of a cover are dark`() {
        val rows = ScreenLines.draw(IntArray(10) { 255 }, 1, tones, 5)
        val bright = 0xFFD8D8D8.toInt()
        val dark = 0xFF646464.toInt()
        assertEquals(listOf(bright, bright, bright, dark, dark, bright, bright, bright, dark, dark), rows.toList())
    }

    @Test
    fun `a cover in its own colours has the same lines`() {
        val rows = ScreenLines.draw(IntArray(5) { 0xFF6432C8.toInt() }, 1, 5)
        assertEquals(listOf(0xFF6C36D8.toInt(), 0xFF3E1F7C.toInt()), listOf(rows[2], rows[3]))
        assertEquals(rows[0], rows[2])
        assertEquals(rows[3], rows[4])
        assertEquals(0, ScreenLines.draw(IntArray(0), 1, 5).size)
    }

    @Test
    fun `a dark cover uses all colours and an even one stays even`() {
        assertEquals(0xFFD8D8D8.toInt(), ScreenLines.draw(IntArray(61) { it }, 61, tones, 2).last())
        assertTrue(ScreenLines.draw(IntArray(16), 16, tones, 2).all { it == 0xFF000000.toInt() })
        assertTrue(ScreenLines.draw(IntArray(16) { 255 }, 16, tones, 2).all { it == 0xFFD8D8D8.toInt() })
        assertEquals(0, ScreenLines.draw(IntArray(0), 1, tones, 2).size)
    }

    @Test
    fun `the black frame is equally thick on a phone like the drawings`() {
        val plan = PodPlan(Pod.Body.CLEAR, PodPlan.LONG, above = 42f)
        assertEquals(34f, plan.screenTop)
        assertEquals(22f, plan.glassTop)
        assertEquals(474f, plan.glassBottom)
        assertEquals(1f, plan.stretch)
        assertEquals(705f, plan.wheelMiddle)
    }

    @Test
    fun `the black frame stays equally thick on other phones`() {
        for (height in listOf(850f, 960f, 1056f)) {
            val plan = PodPlan(Pod.Body.CLEAR, height, above = 50f)
            assertEquals(plan.screenTop - plan.glassTop, plan.glassBottom - plan.screenTop - PodPlan.SCREEN, 0.01f)
        }
    }

    @Test
    fun `nothing overlaps on short and long phones or below a large camera`() {
        for (body in Pod.Body.entries) for (height in listOf(850f, 864f, 936f, 960f, 1056f)) for (above in listOf(0f, 24f, 42f, 55f)) {
            val plan = PodPlan(body, height, above)
            assertTrue(plan.screenTop + PodPlan.BEZEL >= above)
            assertTrue("$body $height $above", plan.wheelMiddle - body.wheel / 2 > plan.screenTop + PodPlan.SCREEN)
            assertTrue("$body $height $above", plan.wheelMiddle + body.wheel / 2 < height - 24)
        }
    }

    @Test
    fun `every iPod has its own name for the settings`() {
        val pods = Look.entries.filter { it.pod != null }
        assertEquals(6, pods.map { it.id }.toSet().size)
        assertEquals(6, pods.map { it.label }.toSet().size)
    }
}
