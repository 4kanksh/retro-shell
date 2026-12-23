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

    @Test
    fun `a cover becomes three tones`() {
        val tones = Dither.tones(IntArray(64) { it * 4 }, 8)
        assertEquals(64, tones.size)
        assertEquals(setOf(0, 1, 2), tones.toSet())
        assertEquals(0, tones.first())
        assertEquals(2, tones.last())
    }

    @Test
    fun `an even cover stays even`() {
        assertTrue(Dither.tones(IntArray(16), 4).all { it == 0 })
        assertTrue(Dither.tones(IntArray(16) { 255 }, 4).all { it == 2 })
    }
}
