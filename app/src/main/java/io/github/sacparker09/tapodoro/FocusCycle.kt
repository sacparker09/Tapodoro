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

    // The phone's own settings, as shown in Settings
    fun phoneShortBreak(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_SHORT_BREAK_MINUTES, DEFAULT_SHORT_BREAK)

    fun phoneLongBreak(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_LONG_BREAK_MINUTES, DEFAULT_LONG_BREAK)

    fun phoneLongBreakEvery(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_LONG_BREAK_EVERY, DEFAULT_LONG_BREAK_EVERY)

    // What this cycle uses: an NFC tag's settings when the cycle was started by one
    fun shortBreak(context: Context): Int =
        override(context, AppSettings.KEY_TAG_SHORT_BREAK) ?: phoneShortBreak(context)

    fun longBreak(context: Context): Int =
        override(context, AppSettings.KEY_TAG_LONG_BREAK) ?: phoneLongBreak(context)

    fun longBreakEvery(context: Context): Int =
        override(context, AppSettings.KEY_TAG_LONG_BREAK_EVERY) ?: phoneLongBreakEvery(context)

    private fun override(context: Context, key: String): Int? =
        AppSettings.prefs(context).getInt(key, 0).takeIf { it > 0 }

    /**
     * Runs this cycle with the tag's break settings. Fields the tag doesn't set keep the
     * phone's. Cleared by [reset], i.e. when the cycle ends or a fresh one starts.
     */
    fun applyTag(context: Context, tag: TagSettings) {
        AppSettings.prefs(context).edit {
            tag.shortBreak?.let { putInt(AppSettings.KEY_TAG_SHORT_BREAK, it) }
            tag.longBreak?.let { putInt(AppSettings.KEY_TAG_LONG_BREAK, it) }
            tag.longBreakEvery?.let { putInt(AppSettings.KEY_TAG_LONG_BREAK_EVERY, it) }
        }
    }

    /** True while the current cycle runs on an NFC tag's settings. */
    fun hasTagSettings(context: Context): Boolean =
        listOf(AppSettings.KEY_TAG_SHORT_BREAK, AppSettings.KEY_TAG_LONG_BREAK, AppSettings.KEY_TAG_LONG_BREAK_EVERY)
            .any { override(context, it) != null }

    /** Rounds finished since the cycle started. */
    fun completed(context: Context): Int =
        AppSettings.prefs(context).getInt(AppSettings.KEY_ROUNDS_DONE, 0)

    /** Position in the cycle (1 … every) of the round running now, or of the next one during a break. */
    fun currentNumber(context: Context): Int = CycleMath.currentNumber(completed(context), longBreakEvery(context))

    /** "Round 2 of 4" */
    fun progressLabel(context: Context): String =
        context.getString(R.string.round_n_of_m, currentNumber(context), longBreakEvery(context))

    /**
     * Rounds in the sugo pot: those finished in this cycle. Stays full through the long break
     * so the finished pot can be admired, then empties for the next cycle.
     */
    fun potLevel(context: Context): Int = CycleMath.potLevel(
        completed(context),
        longBreakEvery(context),
        onLongBreak = FocusRestart.restartAt(context) > 0 && FocusRestart.isLongBreak(context)
    )

    /** Counts a round that ran to the end. */
    fun completeOne(context: Context) {
        AppSettings.prefs(context).edit { putInt(AppSettings.KEY_ROUNDS_DONE, completed(context) + 1) }
    }

    /** True right after the last round of a cycle, when the break should be a long one. */
    fun isLongBreakDue(context: Context): Boolean =
        CycleMath.isLongBreakDue(completed(context), longBreakEvery(context))

    fun nextBreakMinutes(context: Context): Int =
        CycleMath.nextBreakMinutes(completed(context), longBreakEvery(context), shortBreak(context), longBreak(context))

    fun reset(context: Context) {
        AppSettings.prefs(context).edit {
            remove(AppSettings.KEY_ROUNDS_DONE)
            // A new cycle goes back to the phone's own break settings
            remove(AppSettings.KEY_TAG_SHORT_BREAK)
            remove(AppSettings.KEY_TAG_LONG_BREAK)
            remove(AppSettings.KEY_TAG_LONG_BREAK_EVERY)
        }
    }
}

/** The cycle's arithmetic, kept apart from stored settings so it can be unit-tested. */
internal object CycleMath {

    /** 1-based position in the cycle of the running (or next) round. */
    fun currentNumber(completed: Int, every: Int): Int = completed % every + 1

    /** The break after the last round of a cycle is a long one. */
    fun isLongBreakDue(completed: Int, every: Int): Boolean = completed > 0 && completed % every == 0

    /** Rounds in the pot; full through the long break, then empty for the next cycle. */
    fun potLevel(completed: Int, every: Int, onLongBreak: Boolean): Int =
        if (onLongBreak) every else completed % every

    fun nextBreakMinutes(completed: Int, every: Int, shortBreak: Int, longBreak: Int): Int =
        if (isLongBreakDue(completed, every)) longBreak else shortBreak
}
