package app.minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RockerTest {
    @Test
    fun `every key has its full size`() = RockerKey.entries.forEach { key ->
        assertEquals(key.height, key.dots.size)
        assertTrue(key.dots.all { it.length == RockerKey.WIDTH })
        assertTrue(key.dots[key.height / 2].let { it.first() == '#' && it.last() == '#' })
    }

    @Test
    fun `the outer keys mirror each other and are round only on the outside`() {
        assertEquals(RockerKey.PREVIOUS.dots, RockerKey.NEXT.dots.map { it.reversed() })
        assertEquals('.', RockerKey.PREVIOUS.dots.first().first())
        assertEquals('#', RockerKey.PREVIOUS.dots.first().last())
    }

    @Test
    fun `the symbols fit on the keys`() {
        val symbols = listOf(RockerKey.NEXT_SYMBOL, RockerKey.PREVIOUS_SYMBOL, RockerKey.PLAY_SYMBOL, RockerKey.PAUSE_SYMBOL)
        assertTrue(symbols.all { symbol -> symbol.size == 5 && symbol.all { it.length == symbol[0].length && it.length < RockerKey.WIDTH } })
    }
}
