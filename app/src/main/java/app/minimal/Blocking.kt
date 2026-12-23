package app.minimal

/** A feed of short videos that can be blocked. Apps rename their screens now and then, so [screens] may need updates. */
enum class ShortVideos(private val ending: String, val screens: List<String>) {
    SHORTS(".android.youtube", listOf("reel_recycler", "reel_watch_player", "reel_player_page_container")),

    /** Not "reel_viewer_root": that is Instagram's name for stories. */
    REELS(".instagram.android", listOf("clips_viewer_view_pager"));

    /** Modified versions, such as those by ReVanced and Morphe, only differ in how their package name starts. */
    fun isIn(packageName: String): Boolean = packageName.endsWith(ending)
}

/** Decides how to leave a blocked screen: back first, and the home screen if that doesn't help. */
class Exit {
    enum class Step { WAIT, BACK, HOME }

    private var lastStep: Long? = null
    private var backs = 0

    /** A blocked screen is visible at [now], in milliseconds. */
    fun next(now: Long): Step {
        val since = lastStep?.let { now - it }
        if (since != null && since < SETTLE) return Step.WAIT
        if (since == null || since > FORGET) backs = 0
        lastStep = now
        if (backs == MAX_BACKS) {
            backs = 0
            return Step.HOME
        }
        backs++
        return Step.BACK
    }

    companion object {
        /** An app needs this long to show that it went back. */
        const val SETTLE = 700L
        private const val FORGET = 3000L
        private const val MAX_BACKS = 2
    }
}
