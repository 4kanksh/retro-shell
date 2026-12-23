package app.minimal

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import java.time.ZoneId

/** Reads the phone's own record of app use. Nothing is copied or stored by the launcher. */
class UsageRepository(private val context: Context) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)

    fun hasAccess(): Boolean =
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED

    /** Milliseconds per package for each of the last [days] days, oldest first. Slow: call it off the main thread. */
    fun perDay(days: Int): List<Map<String, Long>> {
        val now = System.currentTimeMillis()
        val midnights = midnights(days, now)
        return UsageLogic.perDay(sessions(midnights.first(), now), midnights)
    }

    /** Openings and milliseconds of use today. Slow: call it off the main thread. */
    fun today(packageName: String): Pair<Int, Long> {
        val now = System.currentTimeMillis()
        val midnights = midnights(1, now)
        val sessions = sessions(midnights.first(), now)
        return UsageLogic.opens(sessions, packageName, midnights.first()) to
            (UsageLogic.perDay(sessions, midnights).first()[packageName] ?: 0)
    }

    /** Openings and milliseconds of use today, for all [packages] together. Slow: call it off the main thread. */
    fun today(packages: Set<String>): Pair<Int, Long> {
        val now = System.currentTimeMillis()
        val midnights = midnights(1, now)
        val sessions = sessions(midnights.first(), now)
        return packages.sumOf { UsageLogic.opens(sessions, it, midnights.first()) } to
            UsageLogic.total(UsageLogic.perDay(sessions, midnights).first(), packages)
    }

    private fun midnights(days: Int, now: Long) = UsageLogic.midnights(days, now, ZoneId.systemDefault())

    /** Starts reading a little early, to catch an app that was already open at [from]. */
    private fun sessions(from: Long, now: Long): List<Session> {
        val events = mutableListOf<UsageEvent>()
        val source = stats.queryEvents(from - LEAD_IN, now) ?: return emptyList()
        val event = UsageEvents.Event()
        while (source.getNextEvent(event)) {
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEvent.Kind.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> UsageEvent.Kind.PAUSED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEvent.Kind.SCREEN_OFF
                UsageEvents.Event.DEVICE_STARTUP -> UsageEvent.Kind.STARTED_UP
                else -> continue
            }
            events += UsageEvent(event.timeStamp, kind, event.packageName.orEmpty(), event.className)
        }
        return UsageLogic.sessions(events, now)
    }

    /** Opens the phone's list of apps with usage access, at this app where the phone supports that. */
    fun openAccessSettings(): Boolean {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        val direct = Intent(intent).setData(Uri.fromParts("package", context.packageName, null))
        return attempt { context.startActivity(direct) } || attempt { context.startActivity(intent) }
    }

    private companion object {
        const val LEAD_IN = 6 * 60 * 60 * 1000L
    }
}
