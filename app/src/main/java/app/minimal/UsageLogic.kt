package app.minimal

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/** Something the phone noted about app use. [PAUSED] only matters for the screen of the app that was resumed last. */
data class UsageEvent(val time: Long, val kind: Kind, val packageName: String = "", val screen: String? = null) {
    enum class Kind { RESUMED, PAUSED, SCREEN_OFF, STARTED_UP }
}

/** An unbroken stretch of time with one app in front. */
data class Session(val packageName: String, val start: Long, val end: Long)

/** The rules for screen time and the pause, kept free of Android classes so they can be tested on a computer. */
object UsageLogic {
    const val PAUSE_STEP = 5
    const val PAUSE_LIMIT = 30

    /** Coming back this soon, for example after picking a photo in another app, is not a new opening. */
    const val SAME_OPENING = 60_000L

    /** The wait grows with every opening today. */
    fun pauseSeconds(opensToday: Int): Int = min(PAUSE_STEP * (opensToday + 1), PAUSE_LIMIT)

    /** Midnight at the start of each of the last [days] days, oldest first, and then the midnight that ends today. */
    fun midnights(days: Int, now: Long, zone: ZoneId): List<Long> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return (1 - days..1).map { today.plusDays(it.toLong()).atStartOfDay(zone).toInstant().toEpochMilli() }
    }

    /** Turns [events], oldest first, into sessions. Only one app counts at a time, so totals never exceed real time. */
    fun sessions(events: List<UsageEvent>, now: Long): List<Session> {
        val sessions = mutableListOf<Session>()
        var current: UsageEvent? = null
        var start = 0L
        var last = 0L

        fun close(end: Long) {
            current?.let { if (end > start) sessions += Session(it.packageName, start, end) }
            current = null
        }

        for (event in events) {
            when (event.kind) {
                UsageEvent.Kind.RESUMED -> {
                    if (current?.packageName != event.packageName) {
                        close(event.time)
                        start = event.time
                    }
                    current = event
                }
                UsageEvent.Kind.PAUSED ->
                    if (current?.packageName == event.packageName && current?.screen == event.screen) close(event.time)
                UsageEvent.Kind.SCREEN_OFF -> close(event.time)
                // The phone went off without saying so. The time until it came back doesn't count.
                UsageEvent.Kind.STARTED_UP -> close(last)
            }
            last = event.time
        }
        close(now)
        return sessions
    }

    /** Milliseconds per app for each day between [midnights]. A session across midnight is split between both days. */
    fun perDay(sessions: List<Session>, midnights: List<Long>): List<Map<String, Long>> =
        midnights.zipWithNext { from, to ->
            val totals = mutableMapOf<String, Long>()
            for (session in sessions) {
                val time = min(session.end, to) - max(session.start, from)
                if (time > 0) totals.merge(session.packageName, time, Long::plus)
            }
            totals
        }

    /** Screen time for one day. Only [apps] count, which leaves out the launcher, the lock screen and the like. */
    fun total(day: Map<String, Long>, apps: Set<String>): Long = day.filterKeys { it in apps }.values.sum()

    /** How often an app was opened since [from], leaving out quick returns. */
    fun opens(sessions: List<Session>, packageName: String, from: Long): Int {
        var count = 0
        var lastEnd: Long? = null
        for (session in sessions) {
            if (session.packageName != packageName) continue
            val isNew = lastEnd.let { it == null || session.start - it > SAME_OPENING }
            if (isNew && session.start >= from) count++
            lastEnd = session.end
        }
        return count
    }
}
