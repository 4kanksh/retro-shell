package app.minimal

import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Small pictures for the handheld themes, 11 dots wide and 10 high. The [words] say which apps they are for. */
enum class PixelIcon(picture: String, private vararg val words: String) {
    // The order matters: the first match wins, so "YouTube Music" is music and "Play Store" is a shop.
    SPARKLE(
        """
        .....#.....
        .....#.....
        ....###....
        ...#####...
        .#########.
        ...#####...
        ....###....
        .....#...#.
        .....#..###
        .........#.
        """, "gemini", "assistant", "chatgpt", "claude", "copilot"),
    WHATSAPP(
        """
        ...#####...
        .##.....##.
        .#.##....#.
        #..##.....#
        #..#......#
        #..##..##.#
        #...#####.#
        .#...###.#.
        .#.......#.
        ##.#####...
        """, "whatsapp"),
    SPOTIFY(
        """
        ...#####...
        .#########.
        ##.......##
        #.#######.#
        ###.....###
        ##.#####.##
        ####...####
        .##.###.##.
        .#########.
        ...#####...
        """, "spotify"),
    WALLET(
        """
        .########..
        #........#.
        ###########
        #.........#
        #.....#####
        #.....#.#.#
        #.....#####
        #.........#
        #.........#
        ###########
        """, "google pay", "gpay", "phonepe", "paytm", "bhim", "amazon pay", "paypal", "payment", "wallet", "nbu.paisa",
        "super.money", "super money", "supermoney", "money.super", " upi"),
    CHAT(
        """
        ###########
        #.........#
        #.#######.#
        #.........#
        #.#####...#
        #.........#
        ###..######
        ..#.#......
        ..##.......
        ..#........
        """, "telegram", "signal", "message", "messenger", "chat", "sms", "discord"),
    MUSIC(
        """
        ....#######
        ....#######
        ....#.....#
        ....#.....#
        ....#.....#
        ....#.....#
        ..###...###
        .####..####
        .####..####
        ..##....##.
        """, "music", "podcast", "radio", "soundcloud", "saavn", "gaana", "wynk", "deezer", "tidal"),
    SHOP(
        """
        ...#####...
        ..#.....#..
        ..#.....#..
        ###########
        #.........#
        #..#...#..#
        #..#...#..#
        #...###...#
        #.........#
        ###########
        """, "store", "shop", "amazon", "flipkart", "market", "vending"),
    CAMERA(
        """
        ...####....
        ..#....#...
        ###########
        #...###...#
        #..#...#..#
        #..#...#..#
        #..#...#..#
        #...###...#
        #.........#
        ###########
        """, "camera"),
    PICTURE(
        """
        ###########
        #.........#
        #.##......#
        #.##...#..#
        #.....###.#
        #..#.######
        #.#########
        ###########
        ###########
        ###########
        """, "photo", "gallery", "instagram", "pinterest", "snapseed"),
    PLAY(
        """
        ###########
        #.........#
        #..##.....#
        #..####...#
        #..######.#
        #..######.#
        #..####...#
        #..##.....#
        #.........#
        ###########
        """, "youtube", "netflix", "video", "hotstar", "movies"),
    MAIL(
        """
        ###########
        ##.......##
        #.#.....#.#
        #..#...#..#
        #...#.#...#
        #....#....#
        #.........#
        #.........#
        #.........#
        ###########
        """, "mail", "outlook"),
    CALENDAR(
        """
        ..#.....#..
        ###########
        ###########
        #.........#
        #.##.##.#.#
        #.........#
        #.##.##.#.#
        #.........#
        #.........#
        ###########
        """, "calendar"),
    CALCULATOR(
        """
        .#########.
        .#.......#.
        .#.#####.#.
        .#.......#.
        .#.#.#.#.#.
        .#.......#.
        .#.#.#.#.#.
        .#.......#.
        .#.#.###.#.
        .#########.
        """, "calculator"),
    CLOCK(
        """
        ...#####...
        ..#.....#..
        .#...#...#.
        #....#....#
        #....#....#
        #....###..#
        #.........#
        .#.......#.
        ..#.....#..
        ...#####...
        """, "clock", "alarm"),
    MAP(
        """
        ...#####...
        ..#######..
        ..##...##..
        ..##...##..
        ..#######..
        ...#####...
        ...#####...
        ....###....
        .....#.....
        .....#.....
        """, "maps", "uber", "ola ", "navigation"),
    PERSON(
        """
        ....###....
        ...#####...
        ...#####...
        ...#####...
        ....###....
        ...........
        ..#######..
        .#########.
        ###########
        ###########
        """, "contacts", "people"),
    TASKS(
        """
        ###########
        #.........#
        #.......#.#
        #......##.#
        #.#...##..#
        #.##.##...#
        #..###....#
        #...#.....#
        #.........#
        ###########
        """, "tasks", "to do", "to-do", "todo", "reminder", "ticktick", "checklist"),
    FILE(
        """
        .######....
        .#....##...
        .#....###..
        .#......#..
        .#.####.#..
        .#......#..
        .#.####.#..
        .#......#..
        .#......#..
        .########..
        """, "files", "documents", "docs", "notes", "keep"),
    GLOBE(
        """
        ...#####...
        ..#..#..#..
        .#..#.#..#.
        #...#.#...#
        ###########
        ###########
        #...#.#...#
        .#..#.#..#.
        ..#..#..#..
        ...#####...
        """, "chrome", "browser", "firefox", "edge", "opera", "brave"),
    GEAR(
        """
        ....###....
        .##.###.##.
        .#########.
        ..###.###..
        ###.....###
        ###.....###
        ..###.###..
        .#########.
        .##.###.##.
        ....###....
        """, "settings"),
    PHONE(
        """
        .#########.
        ###########
        ##.#####.##
        ##..###..##
        ...#####...
        ..##...##..
        .###.#.###.
        .###...###.
        .#########.
        .#########.
        """, "phone", "dialer"),
    APP(
        """
        ###########
        #.........#
        ###########
        #.........#
        #.........#
        #.........#
        #.........#
        #.........#
        #.........#
        ###########
        """);

    val dots: List<String> = rows(picture)

    companion object {
        /** Goes by the name first, because that is what the user sees. */
        fun of(app: AppEntry): PixelIcon = find(app.label) ?: find(app.packageName) ?: APP

        private fun find(text: String) = text.lowercase().let { name ->
            entries.firstOrNull { icon -> icon.words.any { it in name } }
        }
    }
}

private fun rows(picture: String) = picture.trimIndent().trim().lines()

/** The hills at the bottom of the handheld home screen. Each dot is one of the theme's few colours. */
object Landscape {
    const val WIDTH = 90
    const val HEIGHT = 46

    enum class Shade { NONE, BACKGROUND, SOFT, MIDDLE, INK, ACCENT }

    private val TREE = rows(
        """
        ...###...
        .##oo##..
        #oo#ooo#.
        #o#oo#o#.
        .#######.
        ...##....
        ...##....
        ...##....
        ...##....
        ...##....
        ...##....
        """,
    )
    private val CLOUD = rows(
        """
        ...####....
        .#......##.
        #.........#
        ###########
        """,
    )
    private val TREES = listOf(10 to 28, 22 to 30, 70 to 29, 80 to 27)
    private val STARS = listOf(4 to 3, 27 to 14, 52 to 12, 86 to 4)

    /** Rows from top to bottom. At [night] the background is dark. Without [sky] only the hills and trees are left. */
    fun draw(night: Boolean, sky: Boolean): List<List<Shade>> {
        val picture = List(HEIGHT) { MutableList(WIDTH) { Shade.NONE } }
        fun set(x: Int, y: Int, shade: Shade) {
            if (y in 0 until HEIGHT && x in 0 until WIDTH) picture[y][x] = shade
        }
        fun put(dots: List<String>, left: Int, top: Int, line: Shade, fill: Shade) = dots.forEachIndexed { y, row ->
            row.forEachIndexed { x, dot ->
                if (dot == '#') set(left + x, top + y, line)
                if (dot == 'o') set(left + x, top + y, fill)
            }
        }
        if (sky) {
            for (y in 0 until 18) for (x in 0 until 18) {
                val distance = hypot(x - 8.5, y - 8.5)
                if (distance >= 9) continue
                val stripe = y > 9 && y % 3 == 0
                set(62 + x, 3 + y, if (distance > 7.8 && !night) Shade.INK else if (stripe) Shade.BACKGROUND else Shade.ACCENT)
            }
            put(CLOUD, 8, 8, Shade.MIDDLE, Shade.NONE)
            put(CLOUD, 36, 3, Shade.MIDDLE, Shade.NONE)
            if (night) STARS.forEach { (x, y) -> set(x, y, Shade.INK) }
        }
        for (x in 0 until WIDTH) {
            val far = (24 - 5 * sin(x / 11.0 + 1)).roundToInt()
            val near = (33 - 4 * sin(x / 16.0 + 4)).roundToInt()
            for (y in far until HEIGHT) {
                val even = (x + y) % 2 == 0
                set(x, y, when {
                    y == near || (!night && (y == far || y >= 40)) -> Shade.INK
                    y == far -> Shade.MIDDLE
                    y < near -> if (night) (if (even) Shade.BACKGROUND else Shade.SOFT) else if (even) Shade.MIDDLE else Shade.SOFT
                    y < near + 3 && !even -> if (night) Shade.MIDDLE else Shade.SOFT
                    else -> if (night) Shade.SOFT else Shade.MIDDLE
                })
            }
        }
        TREES.forEach { (x, y) -> put(TREE, x, y, Shade.INK, if (night) Shade.BACKGROUND else Shade.SOFT) }
        return picture
    }
}
