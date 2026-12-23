package app.minimal

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {
    private val width = 360
    private val height = 800

    @Test fun `the sky is sparse, inside the screen and the same on every screen`() {
        val stars = Sky.stars(width, height, 1)
        assertTrue("${stars.size} stars", stars.size in 25..60)
        assertTrue(stars.all { it.x in 0 until width && it.y in 0 until height })
        assertEquals(stars, Sky.stars(width, height, 1))
    }

    @Test fun `a screen without a size has no stars`() = assertEquals(emptyList<Sky.Star>(), Sky.stars(0, 0, 1))

    @Test fun `every star twinkles, but is steady most of the time`() {
        for (star in Sky.stars(width, height, 2)) {
            val reaches = (0 until star.period step 50).map { Sky.reach(star, it) }
            val usual = if (star.bright) 1 else 0
            assertTrue(reaches.any { it != usual })
            assertTrue(reaches.count { it == usual } > reaches.size * 0.8)
        }
    }

    @Test fun `a shooting star flies down, stays on one line and then disappears`() {
        val star = Sky.ShootingStar(100, 50, -1)
        val flight = (0 until Sky.FLIGHT_TIME step 16).map { Sky.dots(star, it) }
        assertTrue(flight.all { it.isNotEmpty() })
        assertTrue(flight.flatten().all { it.x <= 100 && it.y == 50 + abs(it.x - 100) / 2 })
        assertTrue(flight.last().first().y > flight.first().first().y)
        assertEquals(emptyList<Sky.Dot>(), Sky.dots(star, Sky.FLIGHT_TIME))
    }

    @Test fun `a shooting star starts in the top half and heads for the far side`() {
        val random = Random(3)
        repeat(100) {
            val star = Sky.shootingStar(width, height, random)
            assertTrue(star.y < height / 2)
            assertEquals(if (star.x < width / 2) 1 else -1, star.direction)
        }
    }
}
