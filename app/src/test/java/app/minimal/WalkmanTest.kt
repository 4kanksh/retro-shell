package app.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkmanTest {
    @Test
    fun `each button is found where it is drawn`() = Walkman.entries.forEach { walkman ->
        Walkman.Key.entries.forEach { key ->
            val place = walkman.place(key)
            assertEquals("$walkman", key, walkman.key(place.x, place.y))
        }
    }

    @Test
    fun `the words above the round buttons belong to them`() = Walkman.entries.forEach { walkman ->
        assertEquals(Walkman.Key.BACK, walkman.key(walkman.back.x, walkman.back.y - 60))
        assertEquals(Walkman.Key.OPTION, walkman.key(walkman.option.x, walkman.option.y - 60))
    }

    @Test
    fun `the case and the screen are not buttons`() = Walkman.entries.forEach { walkman ->
        assertNull(walkman.key(216f, walkman.glass.bottom - 1))
        assertNull(walkman.key(20f, 940f))
        assertNull(walkman.key(216f, 940f))
    }

    @Test
    fun `everything is inside the drawing`() = Walkman.entries.forEach { walkman ->
        assertTrue(walkman.glass.left > 0 && walkman.glass.right < WalkmanPlan.WIDTH && walkman.glass.top > WalkmanPlan.CLEAR)
        assertTrue(walkman.screen.top > walkman.glass.top && walkman.screen.bottom < walkman.glass.bottom)
        assertTrue(walkman.middle.y + walkman.ring < WalkmanPlan.HEIGHT)
        assertEquals(960f, Walkman.BLACK.y(1350f), 0.01f)
    }

    @Test
    fun `it fills the phone it was drawn for`() {
        val plan = WalkmanPlan(1080, 2400, 105)
        assertEquals(2.5f, plan.unit, 0.001f)
        assertEquals(0f, plan.left, 0.01f)
        assertEquals(0f, plan.top, 0.01f)
    }

    @Test
    fun `it fits on other phones and stays clear of the camera`() {
        for ((width, height, above) in listOf(Triple(1080, 1920, 0), Triple(1080, 2160, 60), Triple(1080, 2640, 160), Triple(1440, 3200, 200), Triple(2076, 2152, 100))) {
            val plan = WalkmanPlan(width, height, above)
            assertTrue(plan.left >= -0.01f && plan.top >= -0.01f)
            assertTrue(plan.left + WalkmanPlan.WIDTH * plan.unit <= width + 0.01f)
            assertTrue("$height", plan.top + WalkmanPlan.HEIGHT * plan.unit <= height + 0.01f)
            assertTrue(plan.top + WalkmanPlan.CLEAR * plan.unit >= above - 0.01f)
        }
    }
}
