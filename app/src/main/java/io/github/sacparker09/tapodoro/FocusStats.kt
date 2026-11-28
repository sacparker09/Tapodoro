package io.github.sacparker09.tapodoro

import android.content.Context
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Local history of finished focus rounds: rounds and minutes per day, for the daily tally,
 * the week of Sugo pots and the streak. Stored on the device only.
 */
object FocusStats {

    private const val PREFS = "focus_stats"
    private const val KEEP_DAYS = 120

    data class Day(
        val key: String,
        val label: String,
        val longLabel: String,
        val rounds: Int,
        val minutes: Int,
        val blocked: Int = 0,
        val dateLabel: String = longLabel
    )

    /** Totals over the last few days, for the Reports page. */
    data class Report(
        val days: List<Day>,
        val byLabel: List<Pair<String, Int>>,
        val blockedByApp: List<Pair<String, Int>>,
        /** Focus minutes per label for each day, keyed by [Day.key]. */
        val byDayAndLabel: Map<String, Map<String, Int>> = emptyMap()
    ) {
        val rounds get() = days.sumOf { it.rounds }
        val minutes get() = days.sumOf { it.minutes }
        val blocked get() = days.sumOf { it.blocked }
        val activeDays get() = days.count { it.rounds > 0 }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dayKey(cal: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

    /** Counts a focus round that ran to the end, under its [label] when it had one. */
    fun recordRound(context: Context, minutes: Int, label: String? = null) {
        val key = dayKey(Calendar.getInstance())
        val p = prefs(context)
        p.edit {
            putInt("r_$key", p.getInt("r_$key", 0) + 1)
            putInt("m_$key", p.getInt("m_$key", 0) + minutes)
            if (label != null) putInt("l_${key}_$label", p.getInt("l_${key}_$label", 0) + minutes)
        }
        prune(context)
    }

    /** Moves a label's focus minutes to its new name, adding to any already there. */
    fun renameLabel(context: Context, old: String, new: String) {
        val p = prefs(context)
        val moves = p.all.mapNotNull { (k, v) ->
            if (k.startsWith("l_") && k.length > 13 && k[12] == '_' && k.substring(13) == old) {
                Triple(k, "l_${k.substring(2, 12)}_$new", v as? Int ?: 0)
            } else null
        }
        if (moves.isEmpty()) return
        p.edit {
            moves.forEach { (from, to, minutes) ->
                putInt(to, p.getInt(to, 0) + minutes)
                remove(from)
            }
        }
    }

    /** Rounds finished since the start of this week (the phone's first day of the week). */
    fun thisWeekRounds(context: Context): Int {
        val cal = Calendar.getInstance()
        val days = daysSinceWeekStart(cal.get(Calendar.DAY_OF_WEEK), cal.firstDayOfWeek) + 1
        return lastDays(context, days).sumOf { it.rounds }
    }

    /** 0 on the first day of the week … 6 on the last; days as Calendar.DAY_OF_WEEK. */
    internal fun daysSinceWeekStart(dayOfWeek: Int, firstDayOfWeek: Int): Int =
        (dayOfWeek - firstDayOfWeek + 7) % 7

    /** Adds a finished round's blocked openings (per app) to today's totals. */
    fun recordBlocked(context: Context, byApp: Map<String, Int>) {
        val count = byApp.values.sum()
        if (count <= 0) return
        val day = dayKey(Calendar.getInstance())
        val p = prefs(context)
        p.edit {
            putInt("b_$day", p.getInt("b_$day", 0) + count)
            byApp.forEach { (pkg, n) -> putInt("a_${day}_$pkg", p.getInt("a_${day}_$pkg", 0) + n) }
        }
    }

    /** The last [count] days with per-label focus minutes and blocked openings per app. */
    fun report(context: Context, count: Int): Report {
        val days = lastDays(context, count)
        val keys = days.map { it.key }.toSet()
        val labels = mutableMapOf<String, Int>()
        val apps = mutableMapOf<String, Int>()
        val dayLabels = mutableMapOf<String, MutableMap<String, Int>>()
        prefs(context).all.forEach { (k, v) ->
            val n = v as? Int ?: return@forEach
            // "l_<date>_<label>" and "a_<date>_<package>"; dates are 10 characters
            if (k.length < 14 || k[12] != '_' || k.substring(2, 12) !in keys) return@forEach
            when (k.take(2)) {
                "l_" -> {
                    labels.merge(k.substring(13), n, Int::plus)
                    dayLabels.getOrPut(k.substring(2, 12)) { mutableMapOf() }[k.substring(13)] = n
                }
                "a_" -> apps.merge(k.substring(13), n, Int::plus)
            }
        }
        return Report(
            days = days,
            byLabel = labels.toList().sortedByDescending { it.second },
            blockedByApp = apps.toList().sortedByDescending { it.second },
            byDayAndLabel = dayLabels
        )
    }

    /** Blocked apps opened during today's finished rounds. */
    fun blockedToday(context: Context): Int =
        prefs(context).getInt("b_" + dayKey(Calendar.getInstance()), 0)

    /** Today's focus minutes per label, most first. Rounds without a label aren't listed. */
    fun todayByLabel(context: Context): List<Pair<String, Int>> {
        val prefix = "l_${dayKey(Calendar.getInstance())}_"
        return prefs(context).all
            .filterKeys { it.startsWith(prefix) }
            .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix(prefix) to it } }
            .sortedByDescending { it.second }
    }

    fun today(context: Context): Day = day(context, Calendar.getInstance())

    private fun day(context: Context, cal: Calendar): Day {
        val key = dayKey(cal)
        val p = prefs(context)
        return Day(
            key = key,
            label = SimpleDateFormat("EEEEE", Locale.getDefault()).format(cal.time),
            longLabel = SimpleDateFormat("EEEE", Locale.getDefault()).format(cal.time),
            rounds = p.getInt("r_$key", 0),
            minutes = p.getInt("m_$key", 0),
            blocked = p.getInt("b_$key", 0),
            dateLabel = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
        )
    }

    /** The last [count] days, oldest first, ending today. */
    fun lastDays(context: Context, count: Int = 7): List<Day> {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(count - 1)) }
        return List(count) {
            day(context, cal).also { cal.add(Calendar.DAY_OF_YEAR, 1) }
        }
    }

    /**
     * Days in a row with at least one finished round. Today without a round yet doesn't break
     * the streak; it's still counted up to yesterday.
     */
    fun streak(context: Context): Int {
        val cal = Calendar.getInstance()
        // Read lazily, newest first, only as far back as the streak goes
        val rounds = generateSequence { day(context, cal).rounds.also { cal.add(Calendar.DAY_OF_YEAR, -1) } }
        return streakOf(rounds.take(KEEP_DAYS + 1))
    }

    /**
     * Days in a row with rounds, from rounds per day newest first (today first). A today
     * without rounds yet doesn't break the streak.
     */
    internal fun streakOf(roundsNewestFirst: Sequence<Int>): Int {
        var count = 0
        roundsNewestFirst.forEachIndexed { i, rounds ->
            when {
                rounds > 0 -> count++
                i == 0 -> Unit // today, still to come
                else -> return count
            }
        }
        return count
    }

    /** "1 h 15 min", "25 min" */
    fun formatMinutes(context: Context, minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> context.getString(R.string.duration_hours_minutes, h, m)
            h > 0 -> context.getString(R.string.duration_hours, h)
            else -> context.getString(R.string.duration_minutes, m)
        }
    }

    // Drops days older than the streak can reach, so the file stays small
    private fun prune(context: Context) {
        val cutoff = dayKey(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -KEEP_DAYS) })
        val p = prefs(context)
        val old = p.all.keys.filter { it.length > 2 && it.substring(2) < cutoff }
        if (old.isNotEmpty()) p.edit { old.forEach { remove(it) } }
    }
}
