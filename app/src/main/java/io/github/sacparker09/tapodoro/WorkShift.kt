package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import java.util.Locale

/**
 * Optional work-shift breaks, set up to match the user's job: short rests every so many
 * hours (taken near the middle of each stretch) and up to two main breaks, such as a meal,
 * that must start by a given hour. Presets give common rules (California, the UK, Germany…)
 * as a starting point; any value can be changed.
 *
 * Tapodoro only reminds and arranges: when a round ends during a shift and a rest or main
 * break falls due, that break becomes it. It isn't a compliance tool; providing the breaks is
 * the employer's job, and real rules have exemptions it doesn't know about.
 */
object WorkShift {

    const val KEY_ENABLED = "shift_breaks_enabled"
    const val KEY_STARTED_AT = "shift_started_at"
    const val KEY_RESTS = "shift_rests_taken"
    const val KEY_MEALS = "shift_meals_taken"
    private const val KEY_PRESET = "shift_preset"
    private const val KEY_REST_MINUTES = "shift_rest_minutes"
    private const val KEY_REST_EVERY = "shift_rest_every"
    private const val KEY_MEAL1_MINUTES = "shift_meal1_minutes"
    private const val KEY_MEAL1_BY = "shift_meal1_by"
    private const val KEY_MEAL2_MINUTES = "shift_meal2_minutes"
    private const val KEY_MEAL2_BY = "shift_meal2_by"

    enum class Kind { REST, MEAL }

    // Choices offered in Settings (minutes)
    val REST_LENGTH_OPTIONS = listOf(0, 10, 15)
    val REST_EVERY_OPTIONS = listOf(120, 180, 240)
    val MEAL1_LENGTH_OPTIONS = listOf(0, 15, 20, 30, 45, 60)
    val MEAL1_BY_OPTIONS = listOf(240, 300, 360)
    val MEAL2_LENGTH_OPTIONS = listOf(0, 15, 30)
    val MEAL2_BY_OPTIONS = listOf(480, 540, 600)

    /**
     * Common rules as starting points, not legal advice: lengths and "start by" times only,
     * without each place's exceptions. [nameRes] is shown in Settings.
     */
    enum class Preset(val nameRes: Int, val rules: ShiftRules?) {
        CALIFORNIA(R.string.shift_preset_california, ShiftRules(10, 240, listOf(MealRule(30, 300), MealRule(30, 600)))),
        WASHINGTON(R.string.shift_preset_washington, ShiftRules(10, 240, listOf(MealRule(30, 300)))),
        OREGON(R.string.shift_preset_oregon, ShiftRules(10, 240, listOf(MealRule(30, 360)))),
        UK(R.string.shift_preset_uk, ShiftRules(0, 240, listOf(MealRule(20, 360)))),
        GERMANY(R.string.shift_preset_germany, ShiftRules(0, 240, listOf(MealRule(30, 360), MealRule(15, 540)))),
        SPAIN(R.string.shift_preset_spain, ShiftRules(0, 240, listOf(MealRule(15, 360)))),
        CUSTOM(R.string.shift_preset_custom, null)
    }

    /** The preset to start from, by the phone's region. */
    fun regionalPreset(country: String = Locale.getDefault().country): Preset = when (country.uppercase()) {
        "GB" -> Preset.UK
        "DE", "AT" -> Preset.GERMANY
        "ES" -> Preset.SPAIN
        else -> Preset.CALIFORNIA
    }

    fun preset(context: Context): Preset =
        AppSettings.prefs(context).getString(KEY_PRESET, null)
            ?.let { name -> Preset.entries.firstOrNull { it.name == name } }
            ?: regionalPreset()

    /** The rules in force: the preset's, or the user's own values for Custom. */
    fun rules(context: Context): ShiftRules {
        val p = preset(context)
        p.rules?.let { return it }
        val prefs = AppSettings.prefs(context)
        val base = regionalPreset().rules!!
        fun int(key: String, default: Int) = prefs.getInt(key, default)
        return ShiftRules(
            restMinutes = int(KEY_REST_MINUTES, base.restMinutes),
            restEvery = int(KEY_REST_EVERY, base.restEvery),
            meals = listOf(
                MealRule(int(KEY_MEAL1_MINUTES, base.meals.getOrNull(0)?.minutes ?: 0), int(KEY_MEAL1_BY, base.meals.getOrNull(0)?.startBy ?: 300)),
                MealRule(int(KEY_MEAL2_MINUTES, base.meals.getOrNull(1)?.minutes ?: 0), int(KEY_MEAL2_BY, base.meals.getOrNull(1)?.startBy ?: 600))
            ).filter { it.minutes > 0 }.sortedBy { it.startBy }
        )
    }

    fun setPreset(context: Context, preset: Preset) {
        AppSettings.prefs(context).edit { putString(KEY_PRESET, preset.name) }
        ShiftReminders.schedule(context)
    }

    /** Changes one value; the rules become Custom, starting from whatever was in force. */
    fun setCustom(context: Context, change: (ShiftRules) -> ShiftRules) {
        val r = change(rules(context))
        val m1 = r.meals.getOrNull(0)
        val m2 = r.meals.getOrNull(1)
        AppSettings.prefs(context).edit {
            putString(KEY_PRESET, Preset.CUSTOM.name)
            putInt(KEY_REST_MINUTES, r.restMinutes)
            putInt(KEY_REST_EVERY, r.restEvery)
            putInt(KEY_MEAL1_MINUTES, m1?.minutes ?: 0)
            putInt(KEY_MEAL1_BY, m1?.startBy ?: MEAL1_BY_OPTIONS[1])
            putInt(KEY_MEAL2_MINUTES, m2?.minutes ?: 0)
            putInt(KEY_MEAL2_BY, m2?.startBy ?: MEAL2_BY_OPTIONS[2])
            }
            ShiftReminders.schedule(context)
            }

    /** The Settings switch: shows the shift controls on the main screen. */
    fun isEnabled(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(KEY_ENABLED, false)

    fun startedAt(context: Context): Long = AppSettings.prefs(context).getLong(KEY_STARTED_AT, 0L)

    /** A shift left running this long was forgotten: it no longer counts, and isn't recorded. */
    private const val FORGOTTEN_AFTER_MS = 18 * 60 * 60_000L

    fun isActive(context: Context): Boolean {
        val started = startedAt(context)
        return isEnabled(context) && started > 0 && System.currentTimeMillis() - started < FORGOTTEN_AFTER_MS
    }

    private fun rests(context: Context) = AppSettings.prefs(context).getInt(KEY_RESTS, 0)
    private fun meals(context: Context) = AppSettings.prefs(context).getInt(KEY_MEALS, 0)

    /** How many rests or main breaks this shift has had. */
    fun taken(context: Context, kind: Kind): Int = if (kind == Kind.REST) rests(context) else meals(context)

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
            ShiftReminders.schedule(context)
            }

            /** Ends the shift, adding its length to today's shift time (a forgotten one isn't counted). */
            fun end(context: Context) {
                if (isActive(context)) FocusStats.recordShift(context, elapsedMinutes(context))
                AppSettings.prefs(context).edit {
                    remove(KEY_STARTED_AT)
                    remove(KEY_RESTS)
                    remove(KEY_MEALS)
                }
                ShiftReminders.schedule(context)
            }

    /** The rest or main break the break after the round that just ended should be, if any. */
    fun dueAfterRound(context: Context, nextRoundMinutes: Int, normalBreakMinutes: Int): Kind? {
        if (!isActive(context)) return null
        return ShiftMath.dueAfterRound(rules(context), elapsedMinutes(context), rests(context), meals(context), nextRoundMinutes, normalBreakMinutes)
    }

    /** A rest or main break that would come too late if the running round were finished first. */
    fun dueDuringRound(context: Context, roundMinutesLeft: Int, now: Long = System.currentTimeMillis()): Kind? {
        if (!isActive(context)) return null
        return ShiftMath.dueDuringRound(rules(context), elapsedMinutes(context, now), rests(context), meals(context), roundMinutesLeft)
    }

    /** How long the next break of [kind] lasts. */
    fun minutesOf(context: Context, kind: Kind): Int = rules(context).minutesOf(kind, meals(context))

    fun record(context: Context, kind: Kind) {
        val key = if (kind == Kind.MEAL) KEY_MEALS else KEY_RESTS
        AppSettings.prefs(context).edit { putInt(key, AppSettings.prefs(context).getInt(key, 0) + 1) }
        FocusStats.recordShiftBreak(context, kind)
        ShiftReminders.schedule(context)
    }

    /** When the next rest is best taken, as epoch millis (null when the rules have none). */
    fun nextRestAround(context: Context): Long? =
        rules(context).takeIf { it.restMinutes > 0 }
            ?.let { startedAt(context) + it.restMidpoint(rests(context)) * 60_000L }

    /** When the next main break must start by, as epoch millis (null when none is left). */
    fun nextMealBy(context: Context): Long? =
        rules(context).meals.getOrNull(meals(context))?.let { startedAt(context) + it.startBy * 60_000L }

    /**
     * Ends the running round early and starts the due break. Allowed only while
     * [dueDuringRound] says so: these breaks shouldn't need the emergency override.
     */
    fun takeBreakNow(context: Context, kind: Kind) {
        val minutes = minutesOf(context, kind)
        stopMonitoringSession(context)
        record(context, kind)
        FocusRestart.schedule(context, minutes, longBreak = false, shiftBreak = kind)
        context.startActivity(
            Intent(context, SessionEndActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** A main break of [minutes] that must start by [startBy] minutes into the shift. */
data class MealRule(val minutes: Int, val startBy: Int)

/** Rests of [restMinutes] (0 = none) every [restEvery] minutes, plus main breaks, soonest first. */
data class ShiftRules(val restMinutes: Int, val restEvery: Int, val meals: List<MealRule>) {
    /** Rests sit in the middle of each stretch: 2 h, 6 h, 10 h… for every 4 hours. */
    fun restMidpoint(restsTaken: Int): Int = restEvery / 2 + restEvery * restsTaken

    fun minutesOf(kind: WorkShift.Kind, mealsTaken: Int): Int =
        if (kind == WorkShift.Kind.REST) restMinutes else meals.getOrNull(mealsTaken)?.minutes ?: 0
}

/** The shift-break timing, kept free of Android so it can be unit-tested. Minutes since the shift started. */
object ShiftMath {
    /** No rests are arranged past this point in a shift. */
    private const val LAST_REST = 16 * 60
    /** A main break isn't arranged more than this long before its "start by" time. */
    private const val MEAL_WINDOW = 120
    /** Where a main break is aimed: this long before its "start by" time (lunch near hour 4 when due by hour 5). */
    const val MEAL_AIM_BEFORE = 60

    /**
     * After a round ends at [elapsed] minutes: a main break once this is the round end nearest
     * an hour before its "start by" time, or at the latest when waiting another round (and its
     * break) would start it late; otherwise a rest once this is the round end nearest the
     * middle of the current stretch. A main break comes first when both are due; the rest
     * then follows at the next round end.
     */
    fun dueAfterRound(rules: ShiftRules, elapsed: Int, restsTaken: Int, mealsTaken: Int, nextRound: Int, normalBreak: Int): WorkShift.Kind? {
        val cycle = nextRound + normalBreak
        val meal = rules.meals.getOrNull(mealsTaken)
        if (meal != null && elapsed >= meal.startBy - MEAL_WINDOW &&
            (elapsed + cycle / 2 >= meal.startBy - MEAL_AIM_BEFORE || elapsed + cycle > meal.startBy)
        ) return WorkShift.Kind.MEAL
        if (restDue(rules, restsTaken) && elapsed + cycle / 2 >= rules.restMidpoint(restsTaken)) return WorkShift.Kind.REST
        return null
    }

    /** During a round: a main break or rest that finishing the round would push past its time. */
    fun dueDuringRound(rules: ShiftRules, elapsed: Int, restsTaken: Int, mealsTaken: Int, roundLeft: Int): WorkShift.Kind? {
        val meal = rules.meals.getOrNull(mealsTaken)
        if (meal != null && elapsed >= meal.startBy - MEAL_WINDOW && elapsed + roundLeft > meal.startBy) return WorkShift.Kind.MEAL
        // A rest belongs inside its own stretch
        if (restDue(rules, restsTaken) && elapsed + roundLeft > rules.restEvery * (restsTaken + 1)) return WorkShift.Kind.REST
        return null
    }

    private fun restDue(rules: ShiftRules, restsTaken: Int) =
        rules.restMinutes > 0 && rules.restMidpoint(restsTaken) <= LAST_REST
}
