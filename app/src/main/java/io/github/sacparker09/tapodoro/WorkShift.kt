package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.Intent
import androidx.core.content.edit

/**
 * Optional work-shift breaks, in the California style: a paid 10-minute rest for every
 * 4 hours worked (taken near the middle of each 4-hour stretch) and a 30-minute meal break
 * that starts before the end of the 5th hour (a second one before the end of the 10th).
 *
 * Tapodoro only reminds and arranges: when a round ends during a shift and a rest or meal
 * falls due, that break becomes the rest or meal. It isn't a compliance tool; providing the
 * breaks is the employer's job, and the rules have exemptions it doesn't know about.
 */
object WorkShift {

    const val KEY_ENABLED = "shift_breaks_enabled"
    const val KEY_STARTED_AT = "shift_started_at"
    const val KEY_RESTS = "shift_rests_taken"
    const val KEY_MEALS = "shift_meals_taken"

    enum class Kind(val minutes: Int) { REST(ShiftMath.REST_MINUTES), MEAL(ShiftMath.MEAL_MINUTES) }

    /** The Settings switch: shows the shift controls on the main screen. */
    fun isEnabled(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(KEY_ENABLED, false)

    fun startedAt(context: Context): Long = AppSettings.prefs(context).getLong(KEY_STARTED_AT, 0L)

    fun isActive(context: Context): Boolean = isEnabled(context) && startedAt(context) > 0

    private fun rests(context: Context) = AppSettings.prefs(context).getInt(KEY_RESTS, 0)
    private fun meals(context: Context) = AppSettings.prefs(context).getInt(KEY_MEALS, 0)

    fun elapsedMinutes(context: Context, now: Long = System.currentTimeMillis()): Int =
        ((now - startedAt(context)) / 60_000L).toInt().coerceAtLeast(0)

    /** Starts a shift. Its breaks fall between rounds, so the focus cycle is turned on. */
    fun start(context: Context) {
        AppSettings.prefs(context).edit {
            putLong(KEY_STARTED_AT, System.currentTimeMillis())
            putInt(KEY_RESTS, 0)
            putInt(KEY_MEALS, 0)
            putBoolean(AppSettings.KEY_CYCLE_ENABLED, true)
        }
    }

    fun end(context: Context) {
        AppSettings.prefs(context).edit {
            remove(KEY_STARTED_AT)
            remove(KEY_RESTS)
            remove(KEY_MEALS)
        }
    }

    /** The rest or meal the break after the round that just ended should be, if any. */
    fun dueAfterRound(context: Context, nextRoundMinutes: Int, normalBreakMinutes: Int): Kind? {
        if (!isActive(context)) return null
        return ShiftMath.dueAfterRound(elapsedMinutes(context), rests(context), meals(context), nextRoundMinutes, normalBreakMinutes)
    }

    /** A rest or meal that would come too late if the running round were finished first. */
    fun dueDuringRound(context: Context, roundMinutesLeft: Int, now: Long = System.currentTimeMillis()): Kind? {
        if (!isActive(context)) return null
        return ShiftMath.dueDuringRound(elapsedMinutes(context, now), rests(context), meals(context), roundMinutesLeft)
    }

    fun record(context: Context, kind: Kind) {
        val key = if (kind == Kind.MEAL) KEY_MEALS else KEY_RESTS
        AppSettings.prefs(context).edit { putInt(key, AppSettings.prefs(context).getInt(key, 0) + 1) }
    }

    /** When the next rest is best taken and when the next meal must start by, as epoch millis (null when none is left). */
    fun nextRestAround(context: Context): Long? =
        ShiftMath.restMidpoint(rests(context)).takeIf { rests(context) < ShiftMath.MAX_RESTS }
            ?.let { startedAt(context) + it * 60_000L }

    fun nextMealBy(context: Context): Long? =
        ShiftMath.MEAL_DEADLINES.getOrNull(meals(context))?.let { startedAt(context) + it * 60_000L }

    /**
     * Ends the running round early and starts the due rest or meal. Allowed only while
     * [dueDuringRound] says so: these breaks shouldn't need the emergency override.
     */
    fun takeBreakNow(context: Context, kind: Kind) {
        stopMonitoringSession(context)
        record(context, kind)
        FocusRestart.schedule(context, kind.minutes, longBreak = false, shiftBreak = kind)
        context.startActivity(
            Intent(context, SessionEndActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** The shift-break timing, kept free of Android so it can be unit-tested. Minutes since the shift started. */
object ShiftMath {
    const val REST_MINUTES = 10
    const val MEAL_MINUTES = 30
    /** A rest for every 4 hours: ideally at 2 h, 6 h, 10 h, 14 h. */
    private const val REST_PERIOD = 240
    const val MAX_RESTS = 4
    /** Meals must start by the end of the 5th and 10th hours… */
    val MEAL_DEADLINES = listOf(300, 600)
    /** …and aren't arranged before 3 h and 8 h, so they don't come absurdly early. */
    private val MEAL_EARLIEST = listOf(180, 480)

    fun restMidpoint(restsTaken: Int): Int = REST_PERIOD / 2 + REST_PERIOD * restsTaken

    /**
     * After a round ends at [elapsed] minutes: a meal if waiting another round (and its break)
     * would start it after its deadline; otherwise a rest once this is the round end nearest
     * the middle of the current 4-hour stretch. A meal comes first when both are due; the
     * rest then follows at the next round end.
     */
    fun dueAfterRound(elapsed: Int, restsTaken: Int, mealsTaken: Int, nextRound: Int, normalBreak: Int): WorkShift.Kind? {
        val cycle = nextRound + normalBreak
        val mealBy = MEAL_DEADLINES.getOrNull(mealsTaken)
        if (mealBy != null && elapsed >= MEAL_EARLIEST[mealsTaken] && elapsed + cycle > mealBy) return WorkShift.Kind.MEAL
        if (restsTaken < MAX_RESTS && elapsed + cycle / 2 >= restMidpoint(restsTaken)) return WorkShift.Kind.REST
        return null
    }

    /** During a round: a meal or rest that finishing the round would push past its deadline. */
    fun dueDuringRound(elapsed: Int, restsTaken: Int, mealsTaken: Int, roundLeft: Int): WorkShift.Kind? {
        val mealBy = MEAL_DEADLINES.getOrNull(mealsTaken)
        if (mealBy != null && elapsed >= MEAL_EARLIEST[mealsTaken] && elapsed + roundLeft > mealBy) return WorkShift.Kind.MEAL
        // A rest belongs inside its own 4-hour stretch
        if (restsTaken < MAX_RESTS && elapsed + roundLeft > REST_PERIOD * (restsTaken + 1)) return WorkShift.Kind.REST
        return null
    }
}
