package app.minimal

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.provider.Telephony
import android.telecom.TelecomManager

/** Reads and opens installed apps. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val user = Process.myUserHandle()

    /** Slow on phones with many apps. Call it off the main thread. */
    fun load(): List<AppEntry> =
        launcherApps.getActivityList(null, user)
            .filter { it.componentName.packageName != context.packageName }
            .map {
                AppEntry(
                    key = it.componentName.flattenToString(),
                    packageName = it.componentName.packageName,
                    label = it.label.toString().ifBlank { it.componentName.packageName },
                )
            }

    /** Much faster than [load], because it skips the names. */
    fun packages(): Set<String> = launcherApps.getActivityList(null, user).map { it.componentName.packageName }.toSet()

    /** Phone and messages: what an old phone would start with. */
    fun firstFavourites(apps: List<AppEntry>): List<String> =
        listOfNotNull(
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(context),
        ).mapNotNull { name -> apps.find { it.packageName == name }?.key }.distinct()

    /** The phone app must always open at once, in case of an emergency. */
    fun canPause(app: AppEntry): Boolean =
        app.packageName != context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage

    fun open(app: AppEntry): Boolean = attempt {
        launcherApps.startMainActivity(ComponentName.unflattenFromString(app.key), user, null, null)
    }

    fun openInfo(app: AppEntry): Boolean = attempt {
        launcherApps.startAppDetailsActivity(ComponentName.unflattenFromString(app.key), user, null, null)
    }

    fun watch(callback: LauncherApps.Callback) = launcherApps.registerCallback(callback)

    fun stopWatching(callback: LauncherApps.Callback) = launcherApps.unregisterCallback(callback)
}

/** Opening another app fails if it was just removed, disabled or locked by the phone. */
fun attempt(action: () -> Unit): Boolean = try {
    action()
    true
} catch (_: RuntimeException) {
    false
}
