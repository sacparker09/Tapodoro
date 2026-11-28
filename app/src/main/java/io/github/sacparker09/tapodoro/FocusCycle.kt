package io.github.sacparker09.tapodoro

import android.content.Context
import androidx.core.content.edit

/**
 * The focus cycle: focus round, short break, focus round, … and a long break after every
 * few rounds. When the cycle is on, a break starts by itself as soon as a round ends and the
 * next round starts when the break runs out (see [FocusRestart]).
 *
 * Progress through a cycle is shown as a pot of sugo filling up, one tomato per round.
 */
object FocusCycle {

    val SHORT_BREAK_OPTIONS = listOf(3, 5, 10)
    val LONG_BREAK_OPTIONS = listOf(15, 20, 30)
    val LONG_BREAK_EVERY_OPTIONS = listOf(3, 4, 5)

    const val DEFAULT_SHORT_BREAK = 5
    const val DEFAULT_LONG_BREAK = 15
    const val DEFAULT_LONG_BREAK_EVERY = 4

    fun isEnabled(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_CYCLE_ENABLED, true)

    fun shortBreak(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_SHORT_BREAK_MINUTES, DEFAULT_SHORT_BREAK)

    fun longBreak(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_LONG_BREAK_MINUTES, DEFAULT_LONG_BREAK)

    fun longBreakEvery(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_LONG_BREAK_EVERY, DEFAULT_LONG_BREAK_EVERY)

    /** Rounds finished since the cycle started. */
    fun completed(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_ROUNDS_DONE, 0)

    /** Position in the cycle (1 … every) of the round running now, or of the next one during a break. */
    fun currentNumber(context: Context): Int = completed(context) % longBreakEvery(context) + 1

    /** "Round 2 of 4" */
    fun progressLabel(context: Context): String =
        "Round ${currentNumber(context)} of ${longBreakEvery(context)}"

    /**
     * Rounds in the sugo pot: those finished in this cycle. Stays full through the long break
     * so the finished pot can be admired, then empties for the next cycle.
     */
    fun potLevel(context: Context): Int {
        val every = longBreakEvery(context)
        val onLongBreak = FocusRestart.restartAt(context) > 0 && FocusRestart.isLongBreak(context)
        return if (onLongBreak) every else completed(context) % every
    }

    /** Counts a round that ran to the end. */
    fun completeOne(context: Context) {
        AppSettings.prefs(context).edit { putInt(AppSettings.KEY_ROUNDS_DONE, completed(context) + 1) }
    }

    /** True right after the last round of a cycle, when the break should be a long one. */
    fun isLongBreakDue(context: Context): Boolean {
        val done = completed(context)
        return done > 0 && done % longBreakEvery(context) == 0
    }

    fun nextBreakMinutes(context: Context): Int =
        if (isLongBreakDue(context)) longBreak(context) else shortBreak(context)

    fun reset(context: Context) {
        AppSettings.prefs(context).edit { remove(AppSettings.KEY_ROUNDS_DONE) }
    }
}
