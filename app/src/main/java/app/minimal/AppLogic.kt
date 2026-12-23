package app.minimal

import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** An installed app. [label] is its own name; [customName] is the name the user gave it, if any. */
data class AppEntry(
    val key: String,
    val packageName: String,
    val label: String,
    val customName: String? = null,
) {
    val name: String get() = customName ?: label
}

/** The launcher's rules, kept free of Android classes so they can be tested on a computer. */
object AppLogic {
    const val MAX_FAVOURITES = 7

    private val accents = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalise(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase(Locale.ROOT).trim()

    /**
     * Visible apps that match [query] by their custom or original name. Names that start with the query come first, then
     * names with a word that starts with it, then the rest. Each group is in alphabetical order.
     */
    fun search(apps: List<AppEntry>, hidden: Set<String>, query: String): List<AppEntry> {
        val collator = Collator.getInstance()
        val visible = apps.filter { it.key !in hidden }.sortedWith { a, b -> collator.compare(a.name, b.name) }
        val wanted = normalise(query)
        if (wanted.isEmpty()) return visible
        return visible
            .mapNotNull { app -> rank(app, wanted)?.let { app to it } }
            .sortedBy { it.second }
            .map { it.first }
    }

    private fun rank(app: AppEntry, wanted: String): Int? =
        listOfNotNull(app.customName, app.label).mapNotNull { name ->
            val text = normalise(name)
            when {
                text.startsWith(wanted) -> 0
                text.contains(" $wanted") -> 1
                text.contains(wanted) -> 2
                else -> null
            }
        }.minOrNull()

    /**
     * The installed favourites, in the user's order. An update can change which activity an app opens with, so a key that no
     * longer exists falls back to the same package when that leaves no doubt.
     */
    fun favourites(keys: List<String>, apps: List<AppEntry>): List<AppEntry> =
        keys.mapNotNull { key ->
            apps.find { it.key == key } ?: apps.filter { it.packageName == key.substringBefore('/') }.singleOrNull()
        }.distinct().take(MAX_FAVOURITES)

    fun add(keys: List<String>, key: String): List<String> =
        if (key in keys || keys.size >= MAX_FAVOURITES) keys else keys + key

    fun move(keys: List<String>, key: String, by: Int): List<String> {
        val from = keys.indexOf(key)
        val to = from + by
        if (from < 0 || to !in keys.indices) return keys
        return keys.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** DotGothic16 is 16 [dots] tall, Press Start 2P is 8 and Pixelify Sans is 11, so multiples of that many pixels give every dot the same size. */
    fun snapToPixelGrid(pixels: Float, dots: Int = 16): Float = max(1, (pixels / dots).roundToInt()) * dots.toFloat()
}
