package app.minimal

import android.content.Context

/** Everything the launcher remembers. Stored only on this phone. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var look: Look
        get() {
            val id = store.getString(LOOK, null)
            // E-ink was removed once Day looked the same.
            return if (id == "e_ink") Look.LIGHT else Look.entries.find { it.id == id } ?: Look.CRT
        }
        set(value) = store.edit().putString(LOOK, value.id).apply()

    /** Null until the first favourites have been chosen. */
    var favourites: List<String>?
        get() = store.getString(FAVOURITES, null)?.split('\n')?.filter { it.isNotEmpty() }
        set(value) = store.edit().putString(FAVOURITES, value?.joinToString("\n")).apply()

    var hidden: Set<String>
        get() = store.getStringSet(HIDDEN, null)?.toSet() ?: emptySet()
        set(value) = store.edit().putStringSet(HIDDEN, value).apply()

    /** Packages that show the pause screen first. Not keys: an update can change those, and the pause would be lost. */
    var paused: Set<String>
        get() = store.getStringSet(PAUSED, null)?.toSet() ?: emptySet()
        set(value) = store.edit().putStringSet(PAUSED, value).apply()

    var showScreenTime: Boolean
        get() = store.getBoolean(SCREEN_TIME, true)
        set(value) = store.edit().putBoolean(SCREEN_TIME, value).apply()

    /** Features that need the accessibility permission and that the user turned on. No version has them at the moment. */
    var controls: Set<Control>
        get() = store.getStringSet(CONTROLS, null).orEmpty()
            .mapNotNull { id -> Control.entries.find { BuildConfig.HAS_CONTROLS && it.id == id } }.toSet()
        set(value) = store.edit().putStringSet(CONTROLS, value.map { it.id }.toSet()).apply()

    /** Which of the two themes with a music player is meant. Their colour is the [look]. */
    var musicStyle: MusicStyle
        get() = MusicStyle.entries.find { it.id == store.getString(MUSIC, null) } ?: MusicStyle.CASSETTE
        set(value) = store.edit().putString(MUSIC, value.id).apply()

    var showMusic: Boolean
        get() = store.getBoolean(SHOW_MUSIC, true)
        set(value) = store.edit().putBoolean(SHOW_MUSIC, value).apply()

    /** Remembered so that the home screen can say when the phone takes usage access away. */
    var usesScreenTime: Boolean
        get() = store.getBoolean(USAGE, false)
        set(value) = store.edit().putBoolean(USAGE, value).apply()

    /** True from the first launch until the tutorial has been finished or skipped. */
    var needsTutorial: Boolean
        get() = store.getBoolean(TUTORIAL, false)
        set(value) = store.edit().putBoolean(TUTORIAL, value).apply()

    /** True once the page about the wheel has been shown. */
    var knowsPod: Boolean
        get() = store.getBoolean(KNOWS_POD, false)
        set(value) = store.edit().putBoolean(KNOWS_POD, value).apply()

    /** True once the page about the buttons of the Walkman has been shown. */
    var knowsWalkman: Boolean
        get() = store.getBoolean(KNOWS_WALKMAN, false)
        set(value) = store.edit().putBoolean(KNOWS_WALKMAN, value).apply()

    /** Call before anything is saved. Someone who already used the app before the tutorial existed doesn't get it. */
    fun noticeFirstLaunch() {
        if (!store.contains(TUTORIAL)) needsTutorial = store.all.isEmpty()
    }

    fun customName(key: String): String? = store.getString(NAME + key, null)

    /** A blank name brings back the app's own name. */
    fun rename(key: String, name: String) =
        store.edit().putString(NAME + key, name.trim().ifEmpty { null }).apply()

    private companion object {
        const val LOOK = "look"
        const val FAVOURITES = "favourites"
        const val HIDDEN = "hidden"
        const val PAUSED = "paused"
        const val SCREEN_TIME = "screen_time"
        const val MUSIC = "music"
        const val SHOW_MUSIC = "show_music"
        const val CONTROLS = "controls"
        const val USAGE = "uses_screen_time"
        const val TUTORIAL = "needs_tutorial"
        const val KNOWS_POD = "knows_pod"
        const val KNOWS_WALKMAN = "knows_walkman"
        const val NAME = "name/"
    }
}
