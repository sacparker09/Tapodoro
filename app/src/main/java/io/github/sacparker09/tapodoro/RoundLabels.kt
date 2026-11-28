package io.github.sacparker09.tapodoro

import android.content.Context
import androidx.core.content.edit

/**
 * Optional labels for focus rounds ("Homework", "Chores"). The selected label applies to the
 * next round started by hand, NFC, shortcut or the focus cycle, and is copied to the round
 * when it starts so changing the selection during a break only affects later rounds.
 */
object RoundLabels {

    const val MAX_LABELS = 8
    const val MAX_LENGTH = 20
    private val STARTERS = listOf("Work", "Study", "Homework", "Chores")
    // The first version's suggestions; swapped for the current ones once
    private val OLD_STARTERS = setOf("Work", "Study", "Writing")
    private const val KEY_STARTERS_V2 = "round_labels_starters_v2"

    /** Saved labels in the order they were added. Starts with a few suggestions. */
    fun all(context: Context): List<String> {
        val prefs = AppSettings.prefs(context)
        val raw = prefs.getString(AppSettings.KEY_LABELS, null) ?: return STARTERS
        val saved = raw.split('\n').filter { it.isNotBlank() }
        if (prefs.getBoolean(KEY_STARTERS_V2, false)) return saved
        val merged = mergeStarters(saved)
        prefs.edit {
            putString(AppSettings.KEY_LABELS, merged.joinToString("\n"))
            putBoolean(KEY_STARTERS_V2, true)
        }
        return merged
    }

    /** Old suggestions give way to the new ones; labels the user added stay. */
    internal fun mergeStarters(saved: List<String>): List<String> =
        (STARTERS + saved.filter { it !in OLD_STARTERS })
            .distinctBy { it.lowercase() }.take(MAX_LABELS)

    private fun save(context: Context, labels: List<String>) {
        AppSettings.prefs(context).edit {
            putString(AppSettings.KEY_LABELS, labels.joinToString("\n"))
            putBoolean(KEY_STARTERS_V2, true)
        }
    }

    /** Cleans up user input: one line, trimmed, at most [MAX_LENGTH] characters. */
    fun normalize(input: String): String =
        input.replace(Regex("\\s+"), " ").trim().take(MAX_LENGTH)

    /**
     * Adds a label (or finds an existing one, ignoring case) and returns it, or null when the
     * text is empty or the list is full.
     */
    fun add(context: Context, input: String): String? {
        val label = normalize(input)
        if (label.isEmpty()) return null
        val labels = all(context)
        labels.firstOrNull { it.equals(label, ignoreCase = true) }?.let { return it }
        if (labels.size >= MAX_LABELS) return null
        save(context, labels + label)
        return label
    }

    fun remove(context: Context, label: String) {
        save(context, all(context).filterNot { it == label })
        if (selected(context) == label) select(context, null)
    }

    /** The label for the next round, or null for none. */
    fun selected(context: Context): String? =
        AppSettings.prefs(context).getString(AppSettings.KEY_SELECTED_LABEL, null)

    fun select(context: Context, label: String?) {
        AppSettings.prefs(context).edit {
            if (label == null) remove(AppSettings.KEY_SELECTED_LABEL)
            else putString(AppSettings.KEY_SELECTED_LABEL, label)
        }
    }

    /**
     * What comes after a break: "Writing · Round 2 of 4", "Round 2 of 4" or "Writing" (focus
     * cycle off), or null when there's nothing to say.
     */
    fun describeNextRound(context: Context): String? =
        listOfNotNull(
            selected(context),
            if (FocusCycle.isEnabled(context)) FocusCycle.progressLabel(context) else null
        ).joinToString(" · ").ifEmpty { null }

    /** The label of the round running now (or the one that just ended), or null. */
    fun ofCurrentRound(context: Context): String? =
        AppSettings.prefs(context).getString(AppSettings.KEY_SESSION_LABEL, null)
}
