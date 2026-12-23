package app.minimal

import android.content.Context
import java.time.LocalDate

/** The one-tap answers on the pause screen. */
enum class Reason(val id: String, val label: Int) {
    REPLY("reply", R.string.reason_reply),
    LOOK_UP("look_up", R.string.reason_look_up),
    BORED("bored", R.string.reason_bored),
    HABIT("habit", R.string.reason_habit),
}

/** Counts openings from the pause screen by day, app and reason. Kept for [DAYS] days, only on this phone. */
class OpenLog(context: Context) {
    private val store = context.getSharedPreferences("openings", Context.MODE_PRIVATE)

    fun add(packageName: String, reason: Reason) {
        val today = today()
        val key = "$today/${reason.id}/$packageName"
        val edit = store.edit()
        store.all.keys.filter { it.substringBefore('/').toLong() <= today - DAYS }.forEach(edit::remove)
        edit.putInt(key, store.getInt(key, 0) + 1).apply()
    }

    fun today(packageName: String): Int = Reason.entries.sumOf { store.getInt("${today()}/${it.id}/$packageName", 0) }

    /** How often each reason was chosen in the last [DAYS] days, most common first. */
    fun reasons(packageName: String): List<Pair<Reason, Int>> {
        val days = today() - DAYS + 1..today()
        return Reason.entries
            .map { reason -> reason to days.sumOf { store.getInt("$it/${reason.id}/$packageName", 0) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
    }

    private fun today() = LocalDate.now().toEpochDay()

    companion object {
        const val DAYS = 7
    }
}
