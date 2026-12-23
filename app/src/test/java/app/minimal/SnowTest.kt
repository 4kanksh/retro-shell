package app.minimal

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnowTest {
    private val flakes = Snow.flakes(Random(1))

    @Test fun `every shape is a square with equal sides, so that it can be turned`() =
        Snow.Shape.entries.forEach { shape -> assertTrue(shape.dots.all { it.length == shape.dots.size }) }

    @Test fun `close flakes are larger and faster than far ones`() {
        assertEquals(Snow.Shape.entries.toSet(), flakes.map { it.shape }.toSet())
        val (far, close) = flakes.first() to flakes.last()
        assertTrue(close.shape > far.shape)
        assertTrue(close.fallTime < far.fallTime)
    }

    @Test fun `a flake only falls down, and shrinks to a dot before it is gone`() {
        for (flake in flakes) {
            // One complete fall, from its first moment.
            val start = flake.fallTime - flake.offset
            val fall = (0 until flake.fallTime step 20).map { Snow.place(flake, start + it) }
            val seen = fall.takeWhile { it != null }.filterNotNull()
            assertTrue(fall.drop(seen.size).all { it == null })
            assertTrue(seen.first().y < 0)
            assertTrue(seen.zipWithNext().all { (a, b) -> b.y > a.y && b.shape <= a.shape })
            assertEquals(flake.shape, seen.first().shape)
            assertEquals(Snow.Shape.DOT, seen.last().shape)
            assertTrue(seen.last().y in 0.35f..1.2f)
        }
    }

    @Test fun `flakes never jump sideways on the screen`() {
        for (flake in flakes) for (time in 0L until 60_000 step 33) {
            val (a, b) = (Snow.place(flake, time) ?: continue) to (Snow.place(flake, time + 33) ?: continue)
            val newFall = b.y < a.y
            val wrapped = abs(b.x - a.x) > 1
            assertTrue(newFall || wrapped || abs(b.x - a.x) < 0.01f)
        }
    }

    @Test fun `there is more snow at the top than at the bottom`() {
        val heights = (0L until 120_000 step 500).flatMap { time -> flakes.mapNotNull { Snow.place(it, time)?.y } }
        assertTrue(heights.count { it in 0f..0.4f } > 2 * heights.count { it in 0.6f..1f })
    }

    @Test fun `the wind is gentle and blows both ways`() {
        val wind = (0L until 24_000 step 100).map(Snow::wind)
        assertTrue(wind.all { abs(it) <= 0.1f })
        assertTrue(wind.any { it > 0.02f } && wind.any { it < -0.02f })
        assertNotNull(flakes.firstNotNullOfOrNull { Snow.place(it, 0) })
        assertNull(flakes.map { Snow.place(it, 0) }.find { it != null && it.x !in -0.05f..1.05f })
    }
}
