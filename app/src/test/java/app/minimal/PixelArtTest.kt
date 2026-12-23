package app.minimal

import app.minimal.Landscape.Shade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelArtTest {
    private fun icon(label: String, packageName: String = "com.example.x") = PixelIcon.of(AppEntry("k", packageName, label))

    @Test
    fun `every picture has the same size`() = PixelIcon.entries.forEach { icon ->
        assertEquals(icon.name, 10, icon.dots.size)
        assertTrue(icon.name, icon.dots.all { row -> row.length == 11 && row.all { it == '#' || it == '.' } })
    }

    @Test
    fun `common apps get their own picture`() {
        assertEquals(PixelIcon.PHONE, icon("Phone"))
        assertEquals(PixelIcon.WHATSAPP, icon("WhatsApp"))
        assertEquals(PixelIcon.SPOTIFY, icon("Spotify"))
        assertEquals(PixelIcon.SPARKLE, icon("Gemini"))
        assertEquals(PixelIcon.MUSIC, icon("YouTube Music"))
        assertEquals(PixelIcon.PLAY, icon("YouTube"))
        assertEquals(PixelIcon.SHOP, icon("Play Store"))
        assertEquals(PixelIcon.TASKS, icon("Tasks", "com.google.android.apps.tasks"))
        assertEquals(PixelIcon.TASKS, icon("Microsoft To Do"))
        assertEquals(PixelIcon.TASKS, icon("Todoist"))
        assertEquals(PixelIcon.CHAT, icon("Messages"))
    }

    @Test
    fun `music apps are recognised`() {
        listOf("YouTube Music", "Apple Music", "Amazon Music", "JioSaavn", "Gaana", "Wynk", "SoundCloud", "Deezer", "TIDAL")
            .forEach { assertEquals(it, PixelIcon.MUSIC, icon(it)) }
    }

    @Test
    fun `payment apps are not taken for a phone or a shop`() {
        listOf("Google Pay", "GPay", "PhonePe", "Paytm", "BHIM", "Amazon Pay", "super.money", "Super Money", "supermoney").forEach { assertEquals(it, PixelIcon.WALLET, icon(it)) }
        assertEquals(PixelIcon.SHOP, icon("Google Play Store"))
    }

    @Test
    fun `the package decides when the name says nothing`() {
        assertEquals(PixelIcon.PHONE, icon("Telefon", "com.google.android.dialer"))
        assertEquals(PixelIcon.APP, icon("Something", "com.example.thing"))
    }

    @Test
    fun `the landscape fills the bottom and leaves the sky open`() {
        for (night in listOf(true, false)) {
            val picture = Landscape.draw(night, sky = true)
            assertEquals(Landscape.HEIGHT, picture.size)
            assertTrue(picture.all { it.size == Landscape.WIDTH })
            assertFalse(Shade.NONE in picture.last())
            assertTrue(Shade.NONE in picture.first())
        }
    }

    @Test
    fun `without a sky there is no sun and nothing above the hills`() {
        val picture = Landscape.draw(night = true, sky = false)
        assertFalse(picture.any { Shade.ACCENT in it })
        assertTrue(picture.take(18).all { row -> row.all { it == Shade.NONE } })
    }
}
