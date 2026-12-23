package app.minimal

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLogicTest {
    private fun app(name: String, custom: String? = null, pkg: String = name.lowercase()) =
        AppEntry("$pkg/Main", pkg, name, custom)

    private fun names(apps: List<AppEntry>) = apps.map { it.name }

    private val apps = listOf(app("YouTube"), app("Google Maps"), app("Maps"), app("Bitmap"), app("camera"))

    @Test fun `an empty search lists everything in alphabetical order, ignoring case`() =
        assertEquals(
            listOf("Bitmap", "camera", "Google Maps", "Maps", "YouTube"),
            names(AppLogic.search(apps, emptySet(), "  ")),
        )

    @Test fun `a match at the start beats a later word, which beats the middle of a word`() =
        assertEquals(listOf("Maps", "Google Maps", "Bitmap"), names(AppLogic.search(apps, emptySet(), "map")))

    @Test fun `hidden apps are left out of the list and the search`() {
        assertEquals(4, AppLogic.search(apps, setOf("maps/Main"), "").size)
        assertEquals(emptyList<AppEntry>(), AppLogic.search(apps, setOf("youtube/Main"), "you"))
    }

    @Test fun `a renamed app is found by both names and sorted by the new one`() {
        val renamed = listOf(app("Instagram", custom = "Waste of time"), app("Notes"))
        assertEquals(listOf("Waste of time"), names(AppLogic.search(renamed, emptySet(), "insta")))
        assertEquals(listOf("Waste of time"), names(AppLogic.search(renamed, emptySet(), "waste")))
        assertEquals(listOf("Notes", "Waste of time"), names(AppLogic.search(renamed, emptySet(), "")))
    }

    @Test fun `search ignores accents`() =
        assertEquals(listOf("Pokémon"), names(AppLogic.search(listOf(app("Pokémon")), emptySet(), "POKEMON")))

    @Test fun `favourites keep the user's order and skip removed apps`() =
        assertEquals(
            listOf("YouTube", "Maps"),
            names(AppLogic.favourites(listOf("youtube/Main", "gone/Main", "maps/Main"), apps)),
        )

    @Test fun `a favourite survives an update that changes its activity`() =
        assertEquals(listOf("Maps"), names(AppLogic.favourites(listOf("maps/OldMain"), apps)))

    @Test fun `a changed activity is not guessed when the package has several apps`() {
        val two = listOf(AppEntry("g/A", "g", "One"), AppEntry("g/B", "g", "Two"))
        assertEquals(emptyList<AppEntry>(), AppLogic.favourites(listOf("g/Old"), two))
    }

    @Test fun `favourites stop at the limit and are never added twice`() {
        assertEquals(7, AppLogic.MAX_FAVOURITES)
        val full = (1..AppLogic.MAX_FAVOURITES).map { "app$it" }
        assertEquals(full, AppLogic.add(full, "one more"))
        assertEquals(listOf("a"), AppLogic.add(listOf("a"), "a"))
        assertEquals(listOf("a", "b"), AppLogic.add(listOf("a"), "b"))
    }

    @Test fun `moving stops at both ends`() {
        val keys = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), AppLogic.move(keys, "b", -1))
        assertEquals(listOf("a", "c", "b"), AppLogic.move(keys, "b", 1))
        assertEquals(keys, AppLogic.move(keys, "a", -1))
        assertEquals(keys, AppLogic.move(keys, "c", 1))
        assertEquals(keys, AppLogic.move(keys, "missing", 1))
    }

    @Test fun `text sizes snap to the font's dots`() {
        assertEquals(16f, AppLogic.snapToPixelGrid(3f), 0f)
        assertEquals(64f, AppLogic.snapToPixelGrid(57.75f), 0f)
        assertEquals(48f, AppLogic.snapToPixelGrid(55f), 0f)
        assertEquals(56f, AppLogic.snapToPixelGrid(55f, dots = 8), 0f)
        assertEquals(44f, AppLogic.snapToPixelGrid(40f, dots = 11), 0f)
    }
}
