package app.minimal

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

/**
 * Android only says what is playing to an app with notification access, and that takes a service like this one.
 * It reads no notifications: the manifest turns every kind of them off, and it lets go as soon as it is connected.
 */
class MusicAccess : NotificationListenerService() {
    override fun onListenerConnected() = requestUnbind()

    companion object {
        private fun component(context: Context) = ComponentName(context, MusicAccess::class.java)

        /** The sharing build leaves the service out, because Play Protect blocks apps from a file that have it. */
        fun isAvailable(context: Context): Boolean =
            runCatching { context.packageManager.getServiceInfo(component(context), 0) }.isSuccess

        fun isAllowed(context: Context): Boolean = isAvailable(context) &&
            context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(context))

        /** True if the phone could show the song, but the user hasn't allowed it. */
        fun isMissing(context: Context): Boolean = isAvailable(context) && !isAllowed(context)

        /** Opens the page for this app, or the list of all apps if the phone has no such page. */
        fun openPermission(context: Context): Boolean {
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return attempt { context.startActivity(list) }
            val page = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
            return attempt { context.startActivity(page) } || attempt { context.startActivity(list) }
        }

        fun sessions(context: Context) = component(context)
    }
}

/** Follows the music app that is playing. Videos are left out: only Spotify and other audio apps count. */
class MusicSessions(private val context: Context, private val onChange: () -> Unit) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val changes = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private var followed: List<MediaController> = emptyList()
    private var isRunning = false

    private val updates = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = update()
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
    }

    /** Call whenever the home screen appears: access can come and go in the phone's settings. */
    fun refresh() {
        if (!MusicAccess.isAllowed(context)) return stop()
        if (isRunning) return
        // The permission can disappear between the question and the call.
        isRunning = attempt {
            val service = MusicAccess.sessions(context)
            manager.addOnActiveSessionsChangedListener(changes, service)
            follow(manager.getActiveSessions(service))
        }
    }

    /** The player is turned off, or access is gone. */
    fun stop() {
        if (!isRunning) return
        release()
        update()
    }

    /** Only stops listening. A new theme starts the screen again, and that one already shows the song. */
    fun release() {
        if (!isRunning) return
        isRunning = false
        manager.removeOnActiveSessionsChangedListener(changes)
        followed.forEach { it.unregisterCallback(updates) }
        followed = emptyList()
    }

    private fun follow(controllers: List<MediaController>) {
        followed.forEach { it.unregisterCallback(updates) }
        followed = controllers.filter { isMusicApp(it.packageName) }
        followed.forEach { it.registerCallback(updates) }
        update()
    }

    private fun isMusicApp(packageName: String): Boolean {
        if (packageName == NowPlaying.SPOTIFY) return true
        val info = runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.getOrNull() ?: return false
        val name = context.packageManager.getApplicationLabel(info).toString()
        return info.category == ApplicationInfo.CATEGORY_AUDIO || PixelIcon.of(AppEntry("", packageName, name)) == PixelIcon.MUSIC
    }

    /** Whatever plays comes first. After a pause, the most recently used one stays. */
    private fun update() {
        val controller = followed.firstOrNull { it.isPlaying() } ?: followed.firstOrNull { it.metadata != null }
        val music = controller?.let(::read) ?: Music()
        val details = controller?.metadata?.let { metadata ->
            NowPlaying.Details(
                album = metadata.getText(MediaMetadata.METADATA_KEY_ALBUM)?.toString().orEmpty().trim(),
                number = metadata.getLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER).toInt(),
                count = metadata.getLong(MediaMetadata.METADATA_KEY_NUM_TRACKS).toInt(),
                cover = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    .firstNotNullOfOrNull(metadata::getBitmap),
            )
        }
        if (NowPlaying.set(music, controller, details ?: NowPlaying.Details())) onChange()
    }

    private fun MediaController.isPlaying() = when (playbackState?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> true
        else -> false
    }

    private fun read(controller: MediaController): Music? {
        val metadata = controller.metadata ?: return null
        val state = controller.playbackState ?: return null
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { key -> metadata.getText(key)?.toString()?.trim()?.ifEmpty { null } }.orEmpty()
        val title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE).ifEmpty { return null }
        val artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val length = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0)
        // The phone counts from when it was turned on.
        val since = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0)
        return Music(
            Music.Track("$title/$artist", title, artist, length, since = 0),
            Music.Playback(
                controller.isPlaying(),
                state.position.coerceAtLeast(0),
                since,
                speed = state.playbackSpeed.takeIf { it > 0 } ?: 1f,
            ),
        )
    }
}

/** The song on the home screen. Kept while the launcher runs, so that a new theme doesn't lose it. Never stored. */
object NowPlaying {
    const val SPOTIFY = "com.spotify.music"

    /** What only the iPod and the Walkman show. [count] is of the whole album. Empty without notification access. */
    class Details(val album: String = "", val number: Int = 0, val cover: Bitmap? = null, val count: Int = 0) {
        /** The phone hands out a new copy of the same cover every time. */
        fun isSame(other: Details) = album == other.album && number == other.number && count == other.count &&
            (cover === other.cover || (cover != null && other.cover != null && cover.sameAs(other.cover)))
    }

    var details = Details()
        private set

    var music = Music()
        private set
    private var controller: MediaController? = null

    val packageName: String get() = controller?.packageName ?: SPOTIFY

    /** False if nothing changed. */
    fun set(new: Music, from: MediaController?, more: Details = Details()): Boolean {
        val isNewDetail = !more.isSame(details)
        if (isNewDetail) details = more
        val changed = isNewDetail || new != music || from?.packageName != controller?.packageName
        music = new
        controller = from
        return changed
    }

    /** The song, unless it must have ended by now. */
    fun current(now: Long = System.currentTimeMillis()): Music = music.takeIf { it.isKnown(now) } ?: Music()

    fun appName(context: Context): String = runCatching {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(packageName, 0)).toString() }
    }.getOrDefault("")

    /** Goes to the app that plays. Without notification access it works like a button on a headset. */
    fun pressOrSend(context: Context, key: Int) {
        if (press(key)) return
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    /** Presses a button of the app that plays. False if only Spotify's own signal is known, which has no buttons. */
    fun press(key: Int): Boolean {
        val controls = controller?.transportControls ?: return false
        when (key) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> controls.skipToNext()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> controls.skipToPrevious()
            else -> if (music.isPlaying) controls.pause() else controls.play()
        }
        return true
    }
}
