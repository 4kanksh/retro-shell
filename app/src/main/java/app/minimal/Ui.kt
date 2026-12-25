package app.minimal

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * The themes. Only pure black and pure white are used, except in Terminal and CRT,
 * which glow green like an old monitor, and in Cassette and Radio, which have the few shades of an old handheld game.
 * iPod has the case and the wheel of an old music player around a dark screen. Each entry with a [pod] is one of its cases.
 * Walkman is another such player, with buttons instead of a wheel. Each entry with a [walkman] is one of its two models.
 * Cassette and Radio look the same apart from the music player, so each entry with [shades] is a colour that both of them offer.
 */
enum class Look(
    val id: String,
    val label: Int,
    val style: Int,
    val background: Int,
    val foreground: Int,
    val textScale: Float,
    val shades: Shades? = null,
    val pod: Pod? = null,
    val walkman: Walkman? = null,
) {
    DARK("dark", R.string.theme_dark, R.style.Dark, Color.BLACK, Color.WHITE, 1.35f),
    SPACE("space", R.string.theme_space, R.style.Dark, Color.BLACK, Color.WHITE, 1.35f),
    SNOW("snow", R.string.theme_snow, R.style.Dark, Color.BLACK, Color.WHITE, 1.35f),
    LIGHT("light", R.string.theme_light, R.style.Light, Color.WHITE, Color.BLACK, 1.35f),
    TERMINAL("terminal", R.string.theme_terminal, R.style.Terminal, Color.BLACK, 0xFF1FE07A.toInt(), 1f),
    CRT("crt", R.string.theme_crt, R.style.Terminal, Color.BLACK, 0xFF1FE07A.toInt(), 1f),
    HANDHELD_SAGE(
        "handheld_sage", R.string.colour_sage, R.style.HandheldSage, 0xFFABB894.toInt(), 0xFF1A2017.toInt(), 1f,
        Shades(soft = 0xFF93A07C.toInt(), middle = 0xFF5C6B4B.toInt(), accent = 0xFF1A2017.toInt(), sun = 0xFF93A07C.toInt()),
    ),
    HANDHELD_CREAM(
        "handheld_cream", R.string.colour_cream, R.style.HandheldCream, 0xFFE6E3D9.toInt(), 0xFF1A2017.toInt(), 1f,
        Shades(soft = 0xFFCBC8B9.toInt(), middle = 0xFF76786A.toInt(), accent = 0xFF1A2017.toInt(), sun = 0xFFCBC8B9.toInt()),
    ),
    HANDHELD_DARK_SAGE(
        "handheld_dark_sage", R.string.colour_dark_sage, R.style.HandheldDarkSage,
        0xFF1A2017.toInt(), 0xFFABB894.toInt(), 1f,
        Shades(soft = 0xFF2D3527.toInt(), middle = 0xFF859270.toInt(), accent = 0xFFABB894.toInt(), sun = 0xFFABB894.toInt()),
    ),
    HANDHELD_NAVY(
        "handheld_navy", R.string.colour_navy, R.style.HandheldNavy, 0xFF1E2740.toInt(), 0xFFF3F5F9.toInt(), 1f,
        Shades(soft = 0xFF33405F.toInt(), middle = 0xFF8D9CBD.toInt(), accent = 0xFF6B9DF0.toInt(), sun = 0xFF6B9DF0.toInt()),
    ),
    HANDHELD_BLACK(
        "handheld_black", R.string.colour_black, R.style.Dark, Color.BLACK, Color.WHITE, 1f,
        Shades(soft = Color.BLACK, middle = Color.WHITE, accent = Color.WHITE, sun = Color.WHITE),
    ),
    HANDHELD_WHITE(
        "handheld_white", R.string.colour_white, R.style.Light, Color.WHITE, Color.BLACK, 1f,
        Shades(soft = Color.WHITE, middle = Color.BLACK, accent = Color.BLACK, sun = Color.WHITE),
    ),
    POD_CHARCOAL(
        "pod_charcoal", R.string.pod_charcoal, R.style.Pod, Color.BLACK, 0xFFC5C8D0.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF323235.toInt(), 0xFF1C1C1E.toInt()),
            wheelTop = 0xFF0F0F10.toInt(), wheelBottom = 0xFF080809.toInt(), symbol = 0xFFBDBDBA.toInt(),
            buttonTop = 0xFF3A3A3D.toInt(), buttonBottom = 0xFF29292C.toInt(),
            quiet = 0xFF868A96.toInt(), dim = 0xFF232A36.toInt(), progress = 0xFF4F6F9F.toInt(),
            sides = 0x8C000000.toInt(), hasRealCovers = true,
        ),
    ),
    POD_SILVER(
        "pod_silver", R.string.pod_silver, R.style.Pod, Color.BLACK, 0xFFC6C2B4.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF77787B.toInt(), 0xFF4A4B4D.toInt()),
            wheelTop = 0xFFB9B5A6.toInt(), wheelBottom = 0xFFA19D8F.toInt(), symbol = 0xFF4B4941.toInt(),
            buttonTop = 0xFF5C5D60.toInt(), buttonBottom = 0xFF434446.toInt(),
            quiet = 0xFF8B887D.toInt(), dim = 0xFF2A2925.toInt(), progress = 0xFF8B887D.toInt(),
            sides = 0x8C000000.toInt(),
        ),
    ),
    /** Its screen glows blue, like a real one with a blue theme. */
    POD_SMOKED(
        "pod_smoked", R.string.pod_smoked, R.style.PodBlue, 0xFF07182B.toInt(), 0xFF97CFFF.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF1C2321.toInt(), 0xFF111615.toInt()),
            wheelTop = 0xFF131314.toInt(), wheelBottom = 0xFF070708.toInt(), symbol = 0xFFB9B9B6.toInt(),
            buttonTop = 0xFF57585A.toInt(), buttonBottom = 0xFF333436.toInt(),
            quiet = 0xFF5B9BD5.toInt(), dim = 0xFF12365C.toInt(), progress = 0xFF6DB4FF.toInt(),
            body = Pod.Body.CLEAR, button = 0.34f,
        ),
    ),
    /** The same case in shades of grey. */
    POD_GREY(
        "pod_grey", R.string.pod_grey, R.style.PodGrey, 0xFF050505.toInt(), 0xFFECECEC.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF9B9B9B.toInt(), 0xFFA9A9A9.toInt()),
            wheelTop = 0xFF282828.toInt(), wheelBottom = 0xFF222222.toInt(), symbol = Color.WHITE,
            buttonTop = 0xFF272727.toInt(), buttonBottom = 0xFF232323.toInt(),
            quiet = 0xFF9C9C9C.toInt(), dim = 0xFF2C2C2C.toInt(), progress = 0xFFD4D4D4.toInt(),
            body = Pod.Body.CLEAR, isGrey = true, bevel = 0xFF8A8A8A.toInt(), button = 0.36f, ring = 0xFF101010.toInt(),
        ),
    ),
    /** Black, with red text like in an old terminal. */
    POD_RED(
        "pod_red", R.string.pod_red, R.style.PodRed, 0xFF12153A.toInt(), 0xFFFF3B47.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF20252C.toInt(), 0xFF11151A.toInt()),
            wheelTop = 0xFF454952.toInt(), wheelBottom = 0xFF2E323B.toInt(), symbol = 0xFFF4F4F4.toInt(),
            buttonTop = 0xFF171C22.toInt(), buttonBottom = 0xFF11161B.toInt(),
            quiet = 0xFFDC3040.toInt(), dim = 0xFF401238.toInt(), progress = 0xFFFF3B47.toInt(),
            body = Pod.Body.SOLID, hasGrain = true, rims = listOf(Pod.Rim(1f, 1.4f, 0x24FFFFFF)), sides = 0x8C000000.toInt(),
            display = Pod.Display.TERMINAL, cover = intArrayOf(0xFF12153A.toInt(), 0xFFA02238.toInt(), 0xFFFF5A60.toInt()),
        ),
    ),
    /** Blue metal with a white wheel. It rains on its screen. */
    POD_BLUE(
        "pod_blue", R.string.pod_blue, R.style.PodRain, 0xFF0D2A5A.toInt(), 0xFFF2F7FF.toInt(), 1f,
        pod = Pod(
            colours = intArrayOf(0xFF134C8A.toInt(), 0xFF0F4D92.toInt(), 0xFF1B66B2.toInt(), 0xFF2479C8.toInt()),
            wheelTop = 0xFFDEDAD0.toInt(), wheelBottom = 0xFFD8D5CA.toInt(), symbol = 0xFF96948C.toInt(),
            buttonTop = 0xFF1C5CB4.toInt(), buttonBottom = 0xFF2163BA.toInt(),
            quiet = 0xFFA9CDF2.toInt(), dim = 0xAA2F86DC.toInt(), progress = 0xFF2FB4E0.toInt(),
            body = Pod.Body.SOLID, rims = listOf(Pod.Rim(1f, 1.4f, 0x4796CDFF)), sides = 0x8C03143C.toInt(),
            frame = 0xFF04091C.toInt(), button = 0.36f, hasLightWheel = true,
            display = Pod.Display.RAIN, cover = intArrayOf(0xFF0A1838.toInt(), 0xFF4F8FD8.toInt(), 0xFFEAF5FF.toInt()),
            accent = 0xFFFF6257.toInt(),
        ),
    ),
    WALKMAN_SILVER(
        "walkman_silver", R.string.walkman_silver, R.style.WalkmanSilver, 0xFF0D0D13.toInt(), 0xFFEEEFF4.toInt(), 0.9f,
        walkman = Walkman.SILVER,
    ),
    WALKMAN_BLACK(
        "walkman_black", R.string.colour_black, R.style.WalkmanBlack, 0xFF1D1D22.toInt(), 0xFFEFF0F3.toInt(), 0.9f,
        walkman = Walkman.BLACK,
    );

    /** White on black: empty, with stars or with snow. The theme menu shows these three as one. */
    val isNight get() = this == DARK || this == SPACE || this == SNOW

    /** The home screen is an old music player. */
    val isPlayer get() = pod != null || walkman != null
}

/** The colours of Cassette and Radio besides the background and the text. [accent] is for filled labels. */
class Shades(val soft: Int, val middle: Int, val accent: Int, val sun: Int) {
    /** Only black and white: areas in between are drawn as every other dot. */
    val isTwoColour get() = middle == accent && (soft == Color.BLACK || soft == Color.WHITE)
}

class MenuItem(val label: String, val enabled: Boolean = true, val action: () -> Unit)

/** Builds every piece of the interface, so that one font and two colours are used throughout. */
class Ui(private val activity: Activity, val look: Look, private val isSettings: Boolean = false) {
    private val isHandheld = look.shades != null

    /** The Walkman has the plain letters of its time, so they are smooth. Everything else has letters made of dots. */
    private val isSmooth = look.walkman != null
    private val font = if (isSmooth) {
        Pen.FONT
    } else {
        activity.resources.getFont(
            if (look.pod != null) R.font.pixelify_sans else if (isHandheld) R.font.press_start_2p else R.font.dotgothic16,
        )
    }
    val isTerminal = look == Look.TERMINAL || look == Look.CRT

    /** The home screen and the app list are bent like the glass of an old monitor. */
    val isCurved = look == Look.CRT

    private val narrowFont by lazy { activity.resources.getFont(R.font.pixelify_sans) }

    /** Only headings keep the wide font in settings. The iPod uses the narrow one everywhere. */
    private fun isNarrow(size: Int) = look.pod != null || (isHandheld && isSettings && size != TITLE)

    fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).roundToInt()

    /** What every screen is drawn on. Stars and snow are made of dots as large as those of the smallest text. */
    fun backdrop(): Drawable {
        val dot = (pixels(BODY) / 16).toInt()
        return when (look) {
            Look.SPACE -> SkyDrawable(dot)
            Look.SNOW -> SnowDrawable(dot)
            else -> ColorDrawable(look.background)
        }
    }

    /** What is drawn over every screen and menu, if anything. */
    fun overlay(): Drawable? = when {
        isTerminal -> ScanLines(dp(1), dp(4))
        look.shades != null -> PixelGrid(look.shades.soft, dp(4))
        else -> null
    }

    /** Text on a filled background, like the date in the handheld themes. */
    fun <T : TextView> label(view: T, shades: Shades): T = view.apply {
        setTextColor(look.background)
        setBackgroundColor(shades.accent)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(6), dp(10), dp(6))
    }

    private fun pixels(size: Int): Float {
        val wanted = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size * look.textScale, activity.resources.displayMetrics)
        if (isSmooth) return wanted
        return AppLogic.snapToPixelGrid(
            wanted * if (isHandheld && !isNarrow(size)) 0.68f else 1f, // The letters of Press Start 2P are twice as wide.
            dots = if (isNarrow(size)) 11 else if (isHandheld) 8 else 16,
        )
    }

    /** The largest sharp text size at which a clock with five characters is at most [width] pixels wide. */
    fun clockSize(width: Float): Float = if (isHandheld) (width / 5 / 8).toInt() * 8f else (width / 2.5f / 16).toInt() * 16f

    /** Applies the pixel font at a sharp size, without the grey edges that smoothing would add. */
    fun <T : TextView> style(view: T, size: Int): T = view.apply {
        typeface = if (isNarrow(size)) narrowFont else font
        setTextSize(TypedValue.COMPLEX_UNIT_PX, pixels(size))
        setTextColor(look.foreground)
        if (isHandheld) {
            // Press Start 2P has no space of its own between lines, and a lot of it below them, which would lift the text.
            if (!isNarrow(size)) setLineSpacing(pixels(size) / 2, 1f)
            includeFontPadding = false
        }
        if (isTerminal) {
            // The glow needs soft edges.
            setShadowLayer(dp(6).toFloat(), 0f, 0f, look.foreground)
        } else if (!isSmooth) {
            paintFlags = paintFlags and Paint.ANTI_ALIAS_FLAG.inv()
        }
    }

    fun resize(view: TextView, size: Int) = view.setTextSize(TypedValue.COMPLEX_UNIT_PX, pixels(size))

    fun text(value: CharSequence, size: Int = BODY): TextView = style(TextView(activity), size).apply { text = value }

    /** One line that can be tapped. Black and white swap while it is pressed or focused. */
    fun row(value: CharSequence = "", size: Int = ROW): TextView = text(value, size).apply {
        minHeight = dp(48)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(4))
        maxLines = 2
        setTextColor(
            ColorStateList(
                ACTIVE_STATES.map { intArrayOf(it) }.toTypedArray() + intArrayOf(),
                IntArray(ACTIVE_STATES.size) { look.background } + look.foreground,
            ),
        )
        background = StateListDrawable().apply {
            ACTIVE_STATES.forEach { addState(intArrayOf(it), ColorDrawable(look.foreground)) }
        }
    }

    /** A row for the name of an app. Terminal shows these larger and in capitals. */
    fun appRow(name: CharSequence = "", size: Int = ROW): TextView =
        if (isTerminal) row(name, size * 3 / 2).apply { isAllCaps = true } else row(name, size)

    fun button(value: CharSequence, enabled: Boolean = true, action: () -> Unit): TextView = row(value).apply {
        isEnabled = enabled
        if (enabled) setOnClickListener { action() } else paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
    }

    fun input(hintText: CharSequence): EditText = style(EditText(activity), ROW).apply {
        hint = hintText
        setHintTextColor(look.foreground)
        background = null
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        typeface = font
        setPadding(dp(8), dp(8), dp(8), dp(8))
        textCursorDrawable = GradientDrawable().apply {
            setColor(look.foreground)
            setSize(dp(8), 0)
        }
    }

    /** A row with a name on the left and a value on the right. */
    fun pair(name: CharSequence, value: CharSequence): LinearLayout = LinearLayout(activity).apply {
        // The two texts follow the state of the whole row, so that both swap colours when it is pressed.
        val left = row(name).apply { isDuplicateParentStateEnabled = true }
        val right = row(value).apply { isDuplicateParentStateEnabled = true }
        addView(left, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        addView(right, LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT))
    }

    /** A solid bar between a label and a value. [share] is the part of the available width to fill, from 0 to 1. */
    fun bar(label: CharSequence, share: Float, value: CharSequence): LinearLayout = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(32)
        setPadding(dp(8), 0, dp(8), 0)
        val widest = text("").paint
        addView(text(label).apply { minWidth = widest.measureText("$label ").roundToInt() })
        val track = LinearLayout(activity).apply {
            addView(View(activity).apply { setBackgroundColor(look.foreground) }, LinearLayout.LayoutParams(0, dp(12), share))
            addView(Space(activity), LinearLayout.LayoutParams(0, dp(12), 1f - share))
        }
        addView(track, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(text(value).apply {
            gravity = Gravity.END
            minWidth = widest.measureText(" ${activity.getString(R.string.hours_minutes, 10, 10)}").roundToInt()
        })
    }

    /** Such as "1 h 24 min". Seconds are left out. */
    fun duration(milliseconds: Long): String {
        val minutes = (milliseconds / 60_000).toInt()
        return when {
            minutes == 0 && milliseconds > 0 -> activity.getString(R.string.under_a_minute)
            minutes < 60 -> activity.getString(R.string.minutes, minutes)
            else -> activity.getString(R.string.hours_minutes, minutes / 60, minutes % 60)
        }
    }

    fun line(): View = View(activity).apply {
        setBackgroundColor(look.foreground)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(2))
    }

    fun column(vararg children: View): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        children.forEach { addView(it) }
    }

    fun menu(
        title: CharSequence,
        items: List<MenuItem>,
        body: CharSequence? = null,
        close: Int = R.string.cancel,
    ) {
        val dialog = Popup()
        val content = listOfNotNull(body?.let(::paragraph))
        val rows = items.map { item ->
            closingButton(dialog, item.label, item.enabled, item.action)
        }
        show(dialog, title, content + rows + closingButton(dialog, activity.getString(close)))
    }

    fun message(title: CharSequence, body: CharSequence? = null) {
        val dialog = Popup()
        val content = body?.let(::paragraph)
        show(dialog, title, listOfNotNull(content, closingButton(dialog, activity.getString(R.string.close))))
    }

    fun prompt(title: CharSequence, value: String, hint: String, onSave: (String) -> Unit) {
        val dialog = Popup()
        val input = input(hint).apply {
            setText(value)
            setSelection(value.length)
        }
        input.setOnEditorActionListener { _, _, _ ->
            dialog.dismiss()
            onSave(input.text.toString())
            true
        }
        show(
            dialog,
            title,
            listOf(
                input,
                line(),
                closingButton(dialog, activity.getString(R.string.save)) { onSave(input.text.toString()) },
                closingButton(dialog, activity.getString(R.string.cancel)),
            ),
        )
        input.requestFocus()
        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
    }

    private fun paragraph(value: CharSequence) = text(value).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }

    /** Closes [dialog], but only after the swapped colours have been visible for a moment. */
    private fun closingButton(
        dialog: Popup,
        label: CharSequence,
        enabled: Boolean = true,
        action: () -> Unit = {},
    ): TextView {
        lateinit var row: TextView
        row = button(label, enabled) {
            // A second tap while the first one is still shown does nothing.
            if (dialog.closing) return@button
            dialog.closing = true
            row.isSelected = true
            row.postDelayed({
                // Not attached any more if the menu was closed in the meantime.
                if (row.isAttachedToWindow) {
                    dialog.dismiss()
                    action()
                }
            }, FLASH)
        }
        return row
    }

    private inner class Popup : Dialog(activity) {
        var closing = false

        init {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
        }

        /** Closes the keyboard first. Otherwise it stays open over the screen behind. */
        override fun dismiss() {
            currentFocus?.let {
                activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
            }
            super.dismiss()
        }
    }

    private fun show(dialog: Dialog, title: CharSequence, content: List<View>) {
        val heading = text(title, ROW).apply { setPadding(dp(8), dp(8), dp(8), dp(12)) }
        val body = column(heading, line(), *content.toTypedArray()).apply { setPadding(dp(12), dp(12), dp(12), dp(12)) }
        dialog.setContentView(ScrollView(activity).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            background = GradientDrawable().apply {
                setColor(look.background)
                setStroke(dp(2), look.foreground)
            }
            foreground = overlay()
            setPadding(dp(2), dp(2), dp(2), dp(2))
            addView(body)
        })
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // As wide as the app list and the settings, which have 24 on either side.
            setLayout(activity.resources.displayMetrics.widthPixels - 2 * dp(24), WRAP_CONTENT)
            setWindowAnimations(0)
            // Dimming the screen behind would turn white into grey.
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        // A menu is a window of its own, so the status bar would come back while it is open.
        dialog.window?.hideStatusBar()
        dialog.show()
    }

    companion object {
        const val CLOCK = 58
        const val TITLE = 28
        const val ROW = 22
        const val BODY = 16
        private const val FLASH = 100L
        val ACTIVE_STATES =
            listOf(android.R.attr.state_pressed, android.R.attr.state_focused, android.R.attr.state_selected)
    }
}
