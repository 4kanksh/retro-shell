package app.minimal

import app.minimal.UsageEvent.Kind.PAUSED
import app.minimal.UsageEvent.Kind.RESUMED
import app.minimal.UsageEvent.Kind.SCREEN_OFF
import app.minimal.UsageEvent.Kind.STARTED_UP
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageLogicTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    private fun resumed(time: Long, app: String, screen: String = "Main") = UsageEvent(time, RESUMED, app, screen)
    private fun paused(time: Long, app: String, screen: String = "Main") = UsageEvent(time, PAUSED, app, screen)

    @Test fun `the pause starts at 5 seconds, grows by 5 and stops at 30`() =
        assertEquals(listOf(5, 10, 15, 20, 25, 30, 30, 30), (0..7).map(UsageLogic::pauseSeconds))

    @Test fun `switching apps ends one session and starts the next`() =
        assertEquals(
            listOf(Session("a", 10, 20), Session("b", 21, 50)),
            UsageLogic.sessions(listOf(resumed(10, "a"), paused(20, "a"), resumed(21, "b")), 50),
        )

    @Test fun `a late pause from the previous screen of the same app does not end the session`() =
        assertEquals(
            listOf(Session("a", 10, 40)),
            UsageLogic.sessions(
                listOf(resumed(10, "a", "List"), resumed(20, "a", "Video"), paused(21, "a", "List"), paused(40, "a", "Video")),
                50,
            ),
        )

    @Test fun `a late pause from another app does not end the session`() =
        assertEquals(
            listOf(Session("a", 10, 20), Session("b", 20, 40)),
            UsageLogic.sessions(listOf(resumed(10, "a"), resumed(20, "b"), paused(21, "a"), paused(40, "b")), 50),
        )

    @Test fun `time with the screen off does not count`() =
        assertEquals(
            listOf(Session("a", 10, 20)),
            UsageLogic.sessions(listOf(resumed(10, "a"), UsageEvent(20, SCREEN_OFF)), 5000),
        )

    @Test fun `time after the battery died does not count`() =
        assertEquals(
            listOf(Session("a", 10, 30)),
            UsageLogic.sessions(listOf(resumed(10, "a"), resumed(30, "a", "Video"), UsageEvent(9000, STARTED_UP)), 9999),
        )

    @Test fun `a session across midnight is split between both days`() =
        assertEquals(
            listOf(mapOf("a" to 40L), mapOf("a" to 25L, "b" to 10L)),
            UsageLogic.perDay(
                listOf(Session("a", 60, 120), Session("b", 120, 130), Session("a", 130, 135)),
                listOf(0, 100, 200),
            ).map { it.toMap() },
        )

    @Test fun `time before the first day is left out`() =
        assertEquals(listOf(mapOf("a" to 5L)), UsageLogic.perDay(listOf(Session("a", 80, 105)), listOf(100, 200)))

    @Test fun `the total leaves out the launcher and system screens`() =
        assertEquals(7L, UsageLogic.total(mapOf("a" to 5L, "b" to 2L, "launcher" to 100L), setOf("a", "b", "c")))

    @Test fun `quick returns are not new openings`() {
        val sessions = listOf(
            Session("a", 0, minute),
            Session("photos", minute, minute + 5000),
            Session("a", minute + 5000, 3 * minute),
            Session("a", 10 * minute, 11 * minute),
        )
        assertEquals(2, UsageLogic.opens(sessions, "a", 0))
        assertEquals(1, UsageLogic.opens(sessions, "a", 5 * minute))
        assertEquals(0, UsageLogic.opens(sessions, "c", 0))
    }

    @Test fun `days follow the local calendar, including the short and long ones`() {
        val zone = ZoneId.of("Europe/Berlin")
        fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        fun lengths(date: LocalDate) = UsageLogic.midnights(1, at(date, 23), zone).zipWithNext { a, b -> (b - a) / hour }
        assertEquals(listOf(24L), lengths(LocalDate.of(2026, 12, 20)))
        assertEquals(listOf(23L), lengths(LocalDate.of(2026, 3, 29)))
        assertEquals(listOf(25L), lengths(LocalDate.of(2026, 10, 25)))

        val week = UsageLogic.midnights(7, at(LocalDate.of(2026, 12, 20), 12), zone)
        assertEquals(8, week.size)
        assertEquals(at(LocalDate.of(2026, 12, 14), 0), week.first())
        assertEquals(at(LocalDate.of(2026, 12, 21), 0), week.last())
    }
}
