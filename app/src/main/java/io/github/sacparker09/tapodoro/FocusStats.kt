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
    // A little over a year, for the 12-month report and export
    private const val KEEP_DAYS = 400

    data class Day(
        val key: String,
        val label: String,
        val longLabel: String,
        val rounds: Int,
        val minutes: Int,
        val blocked: Int = 0,
        val dateLabel: String = longLabel,
        /** Work-shift time, and rests and main breaks taken (see WorkShift). */
        val shiftMinutes: Int = 0,
        val rests: Int = 0,
        val meals: Int = 0
        )

    /** Totals over the last few days, for the Reports page. */
    data class Report(
        val days: List<Day>,
        val byLabel: List<Pair<String, Int>>,
        val blockedByApp: List<Pair<String, Int>>,
        /** Focus minutes per label for each day, keyed by [Day.key]. */
        val byDayAndLabel: Map<String, Map<String, Int>> = emptyMap(),
        /** True when each entry in [days] is a month rather than a day. */
        val monthly: Boolean = false,
        /** Calendar days the report covers, for the daily average. */
        val periodDays: Int = days.size
        ) {
        val rounds get() = days.sumOf { it.rounds }
        val minutes get() = days.sumOf { it.minutes }
        val blocked get() = days.sumOf { it.blocked }
        val shiftMinutes get() = days.sumOf { it.shiftMinutes }
        val rests get() = days.sumOf { it.rests }
        val meals get() = days.sumOf { it.meals }
        val activeDays get() = days.count { it.rounds > 0 }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** A date format in the phone's own order and wording ("Saturday, Nov 28", "11月28日土曜日"). */
    private fun localPattern(skeleton: String) = Locale.getDefault().let {
        SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(it, skeleton), it)
    }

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

    /** Adds a finished work shift's length to today ("s_" day entries). */
    fun recordShift(context: Context, minutes: Int) {
        if (minutes <= 0) return
        add(context, "s_" + dayKey(Calendar.getInstance()), minutes)
    }

    /** Counts a work-shift rest ("t_") or main break ("e_") taken today. */
    fun recordShiftBreak(context: Context, kind: WorkShift.Kind) {
        val prefix = if (kind == WorkShift.Kind.REST) "t_" else "e_"
        add(context, prefix + dayKey(Calendar.getInstance()), 1)
    }

    private fun add(context: Context, key: String, n: Int) {
        val p = prefs(context)
        p.edit { putInt(key, p.getInt(key, 0) + n) }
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

    /**
     * The last [count] months (oldest first, ending with this one) as report entries: each
     * [Day] is a month, keyed "yyyy-MM", with totals added up from the days kept.
     */
    fun monthReport(context: Context, count: Int = 12): Report {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -(count - 1))
        }
        val start = cal.clone() as Calendar
        val monthCals = List(count) { (cal.clone() as Calendar).also { cal.add(Calendar.MONTH, 1) } }
        val keys = monthCals.map { SimpleDateFormat("yyyy-MM", Locale.US).format(it.time) }
        val totals = monthTotals(prefs(context).all, keys.toSet())
        val months = monthCals.mapIndexed { i, c ->
            val t = totals.months[keys[i]]
            Day(
                key = keys[i],
                label = SimpleDateFormat("LLLLL", Locale.getDefault()).format(c.time),
                longLabel = SimpleDateFormat("LLLL", Locale.getDefault()).format(c.time),
                rounds = t?.get("r") ?: 0,
                minutes = t?.get("m") ?: 0,
                blocked = t?.get("b") ?: 0,
                dateLabel = localPattern("LLLLyyyy").format(c.time),
                shiftMinutes = t?.get("s") ?: 0,
                rests = t?.get("t") ?: 0,
                meals = t?.get("e") ?: 0
            )
        }
        // From the first recorded day if that's later, so a new history isn't averaged over a whole year
        val firstKept = prefs(context).all.keys.filter { it.startsWith("r_") }.minOrNull()?.substring(2)
        val from = firstKept?.let { runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(it)?.time }.getOrNull() }
            ?.coerceAtLeast(start.timeInMillis) ?: start.timeInMillis
        val periodDays = ((System.currentTimeMillis() - from) / 86_400_000L).toInt() + 1
        return Report(
            days = months,
            byLabel = totals.labels.toList().sortedByDescending { it.second },
            blockedByApp = totals.apps.toList().sortedByDescending { it.second },
            byDayAndLabel = totals.monthLabels,
            monthly = true,
            periodDays = periodDays
        )
    }

    internal class MonthTotals(
        /** "yyyy-MM" to "r"/"m"/"b" (rounds, minutes, blocked) totals */
        val months: Map<String, Map<String, Int>>,
        val labels: Map<String, Int>,
        val apps: Map<String, Int>,
        val monthLabels: Map<String, Map<String, Int>>
    )

    /** Adds the stored day entries up by month, for the months in [monthKeys]. */
    internal fun monthTotals(all: Map<String, *>, monthKeys: Set<String>): MonthTotals {
        val months = mutableMapOf<String, MutableMap<String, Int>>()
        val labels = mutableMapOf<String, Int>()
        val apps = mutableMapOf<String, Int>()
        val monthLabels = mutableMapOf<String, MutableMap<String, Int>>()
        all.forEach { (k, v) ->
            val n = v as? Int ?: return@forEach
            // "r_<yyyy-MM-dd>" and friends; "l_" and "a_" carry "_<name>" after the date
            if (k.length < 12 || k[1] != '_') return@forEach
            val month = k.substring(2, 9)
            if (month !in monthKeys) return@forEach
            val kind = k.take(1)
            when (kind) {
                "r", "m", "b", "s", "t", "e" -> if (k.length == 12) months.getOrPut(month) { mutableMapOf() }.merge(kind, n, Int::plus)
                "l" -> if (k.length > 13 && k[12] == '_') {
                    labels.merge(k.substring(13), n, Int::plus)
                    monthLabels.getOrPut(month) { mutableMapOf() }.merge(k.substring(13), n, Int::plus)
                }
                "a" -> if (k.length > 13 && k[12] == '_') apps.merge(k.substring(13), n, Int::plus)
            }
        }
        return MonthTotals(months, labels, apps, monthLabels)
    }

    /** Column names for [csvOf], in the phone's language. */
    internal class CsvHeaders(
        val date: String,
        val rounds: String,
        val minutes: String,
        val blocked: String,
        val shiftMinutes: String = "Shift minutes",
        val rests: String = "Rest breaks",
        val meals: String = "Main breaks",
        val labelMinutes: (String) -> String
        )

    /** Every day kept, as CSV: one row per day with rounds, minutes, blocked openings and minutes per label. */
    fun exportCsv(context: Context): String = csvOf(
        prefs(context).all,
        CsvHeaders(
            date = context.getString(R.string.csv_date),
            rounds = context.getString(R.string.csv_rounds),
            minutes = context.getString(R.string.csv_focus_minutes),
            blocked = context.getString(R.string.csv_blocked),
            shiftMinutes = context.getString(R.string.csv_shift_minutes),
            rests = context.getString(R.string.csv_rests),
            meals = context.getString(R.string.csv_meals),
            labelMinutes = { context.getString(R.string.csv_label_minutes, it) }
        )
    )

    /** True when there's at least one finished round to export. */
    fun hasHistory(context: Context): Boolean =
        prefs(context).all.keys.any { it.startsWith("r_") }

    internal fun csvOf(all: Map<String, *>, headers: CsvHeaders): String {
        val dates = sortedSetOf<String>()
        val labelTotals = mutableMapOf<String, Int>()
        all.forEach { (k, v) ->
            if (v !is Int || k.length < 12 || k[1] != '_') return@forEach
            val date = k.substring(2, 12)
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(date)) return@forEach
            dates += date
            if (k.startsWith("l_") && k.length > 13) labelTotals.merge(k.substring(13), v, Int::plus)
        }
        // Labels with the most time first, as in Reports
        val labels = labelTotals.entries.sortedByDescending { it.value }.map { it.key }
        // Shift columns only for people who use work shifts
        val shifts = all.keys.any { it.startsWith("s_") || it.startsWith("t_") || it.startsWith("e_") }
        val shiftHeaders = if (shifts) listOf(headers.shiftMinutes, headers.rests, headers.meals) else emptyList()
        fun cell(text: String) =
            if (text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + text.replace("\"", "\"\"") + "\"" else text
        fun int(key: String) = (all[key] as? Int) ?: 0
        return buildString {
            append((listOf(headers.date, headers.rounds, headers.minutes, headers.blocked) + shiftHeaders + labels.map(headers.labelMinutes))
                .joinToString(",") { cell(it) })
            append("\r\n")
            dates.forEach { d ->
                val shiftCells = if (shifts) listOf("${int("s_$d")}", "${int("t_$d")}", "${int("e_$d")}") else emptyList()
                append((listOf(d, "${int("r_$d")}", "${int("m_$d")}", "${int("b_$d")}") + shiftCells + labels.map { "${int("l_${d}_$it")}" })
                    .joinToString(",") { cell(it) })
                append("\r\n")
            }
        }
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
            dateLabel = localPattern("EEEEMMMd").format(cal.time),
            shiftMinutes = p.getInt("s_$key", 0),
            rests = p.getInt("t_$key", 0),
            meals = p.getInt("e_$key", 0)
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
