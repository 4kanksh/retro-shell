package app.minimal

import kotlin.math.hypot

private const val KEY_WIDTH = 24

/** The wide key of an old phone, split by a square key in the middle. Made of dots, like the other pictures. */
enum class RockerKey(val height: Int) {
    PREVIOUS(16),
    PLAY(21),
    NEXT(16);

    /** The key itself: '#' is its edge, 'o' its face and '.' nothing. Lazy, because a key's shape depends on which one it is. */
    val dots: List<String> by lazy {
        List(height) { y ->
            String(CharArray(KEY_WIDTH) { x ->
                val isEdge = !covers(x - 1, y) || !covers(x + 1, y) || !covers(x, y - 1) || !covers(x, y + 1)
                if (!covers(x, y)) '.' else if (isEdge) '#' else 'o'
            })
        }
    }

    private fun covers(x: Int, y: Int): Boolean {
        if (x !in 0 until KEY_WIDTH || y !in 0 until height) return false
        // The two outer keys are only round at the ends of the rocker.
        val roundLeft = this != NEXT
        val roundRight = this != PREVIOUS
        val radius = if (this == PLAY) 4 else 7
        val dx = maxOf(if (roundLeft) radius - x else 0, if (roundRight) x - (KEY_WIDTH - 1 - radius) else 0, 0)
        val dy = maxOf(radius - y, y - (height - 1 - radius), 0)
        return hypot(dx.toFloat(), dy.toFloat()) <= radius + 0.3f
    }

    companion object {
        const val WIDTH = KEY_WIDTH

        /** How far a key stands out, and how far it sinks when it is pressed. */
        const val DEPTH = 3
        const val SINK = 2

        val NEXT_SYMBOL = listOf("#...#..", "##..##.", "#######", "##..##.", "#...#..")
        val PREVIOUS_SYMBOL = NEXT_SYMBOL.map { it.reversed() }
        val PLAY_SYMBOL = listOf("##...", "####.", "#####", "####.", "##...")
        val PAUSE_SYMBOL = List(5) { "##.##" }
    }
}
