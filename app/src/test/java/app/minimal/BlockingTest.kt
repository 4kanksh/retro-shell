package app.minimal

import app.minimal.Exit.Step.BACK
import app.minimal.Exit.Step.HOME
import app.minimal.Exit.Step.WAIT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingTest {
    private fun steps(vararg times: Long) = Exit().let { exit -> times.map(exit::next) }

    @Test fun `goes back once while the app is still closing the screen`() =
        assertEquals(listOf(BACK, WAIT, WAIT), steps(1000, 1100, 1600))

    @Test fun `goes to the home screen when going back twice doesn't help`() =
        assertEquals(listOf(BACK, BACK, HOME, BACK), steps(1000, 1800, 2600, 3400))

    @Test fun `opening a blocked screen again later starts with going back`() =
        assertEquals(listOf(BACK, BACK, BACK, BACK), steps(1000, 1800, 9000, 9800))

    @Test fun `the first moment after the phone starts counts too`() = assertEquals(listOf(BACK), steps(0))

    @Test fun `modified versions count too, but YouTube Music does not`() {
        val youTube = listOf("com.google.android.youtube", "app.revanced.android.youtube", "app.morphe.android.youtube")
        assertTrue(youTube.all(ShortVideos.SHORTS::isIn))
        assertFalse(ShortVideos.SHORTS.isIn("com.google.android.apps.youtube.music"))
        assertTrue(ShortVideos.REELS.isIn("com.instagram.android"))
        assertFalse(ShortVideos.REELS.isIn("com.whatsapp"))
    }

    @Test fun `Instagram stories are never blocked`() =
        assertFalse(ShortVideos.REELS.screens.any { it.startsWith("reel") })
}
