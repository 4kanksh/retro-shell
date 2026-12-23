package app.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurveTest {
    @Test
    fun `lines are level in the middle of the screen`() {
        assertEquals(0f, Curve.degrees(1200f, 2400f), 0.001f)
        assertEquals(0f, Curve.rise(1200f, 1080f, 2400f), 0.001f)
    }

    @Test
    fun `the top and the bottom lean equally far in opposite directions`() {
        assertEquals(Curve.degrees(300f, 2400f), -Curve.degrees(2100f, 2400f), 0.001f)
        assertEquals(Curve.rise(0f, 1080f, 2400f), -Curve.rise(2400f, 1080f, 2400f), 0.001f)
    }

    @Test
    fun `text leans more towards the edge but stays readable`() {
        assertTrue(Curve.degrees(200f, 2400f) > Curve.degrees(800f, 2400f))
        assertTrue(Curve.degrees(0f, 2400f) in 4f..8f)
    }

    @Test
    fun `text leans as much as the grid does halfway to the edge`() {
        val slope = Curve.rise(400f, 1080f, 2400f) / 1080
        assertEquals(Math.toDegrees(kotlin.math.atan(slope.toDouble())).toFloat(), Curve.degrees(400f, 2400f), 0.001f)
    }

    @Test
    fun `a screen without a size is level`() = assertEquals(0f, Curve.degrees(0f, 0f), 0f)
}
