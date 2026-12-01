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
    // Upgrades from the first version (English only) merge their labels with these
    private val STARTERS = listOf("Work", "Study", "Homework", "Chores")
    // The first version's suggestions; swapped for the current ones once
    private val OLD_STARTERS = setOf("Work", "Study", "Writing")
    private const val KEY_STARTERS_V2 = "round_labels_starters_v2"

    /** Saved labels in the order they were added. Starts with a few suggestions. */
    fun all(context: Context): List<String> {
        val prefs = AppSettings.prefs(context)
        val raw = prefs.getString(AppSettings.KEY_LABELS, null) ?: return starters(context)
        val saved = raw.split('\n').filter { it.isNotBlank() }
        if (prefs.getBoolean(KEY_STARTERS_V2, false)) return saved
        val merged = mergeStarters(saved)
        prefs.edit {
            putString(AppSettings.KEY_LABELS, merged.joinToString("\n"))
            putBoolean(KEY_STARTERS_V2, true)
        }
        return merged
    }

    /** The suggestions a new install starts with, in the phone's language (saved once changed). */
    private fun starters(context: Context): List<String> =
        context.resources.getStringArray(R.array.starter_labels).toList()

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

    /**
     * Moves the label at [from] to [to] (the main screen's chips follow this order). Each
     * label's colour is saved first, so none changes because its position did.
     */
    fun move(context: Context, from: Int, to: Int) {
        val labels = all(context)
        if (from !in labels.indices || to !in labels.indices || from == to) return
        saveColors(context, colors(context))
        save(context, moved(labels, from, to))
    }

    /** [list] with the item at [from] moved to [to]. */
    internal fun <T> moved(list: List<T>, from: Int, to: Int): List<T> =
        list.toMutableList().apply { add(to, removeAt(from)) }

    fun remove(context: Context, label: String) {
        save(context, all(context).filterNot { it == label })
        if (selected(context) == label) select(context, null)
        saveColors(context, storedColors(context) - label)
    }

    /**
     * Renames a label everywhere: the list (same place), the selection, the running round,
     * its colour and its focus history. Returns the new name, or null when [input] is empty
     * or another label already has it.
     */
    fun rename(context: Context, label: String, input: String): String? {
        val name = normalize(input)
        if (name.isEmpty()) return null
        if (name == label) return name
        val labels = all(context)
        if (labels.any { it != label && it.equals(name, ignoreCase = true) }) return null
        save(context, labels.map { if (it == label) name else it })
        if (selected(context) == label) select(context, name)
        val prefs = AppSettings.prefs(context)
        if (prefs.getString(AppSettings.KEY_SESSION_LABEL, null) == label) {
            prefs.edit { putString(AppSettings.KEY_SESSION_LABEL, name) }
        }
        val colors = storedColors(context)
        colors[label]?.let { saveColors(context, colors - label + (name to it)) }
        FocusStats.renameLabel(context, label, name)
        return name
    }

    // Colours: a slot in the label palette (ui/theme/LabelColors) per label, "label\tslot" lines
    private const val KEY_COLORS = "round_label_colors"
    const val COLOR_SLOTS = 8

    private fun storedColors(context: Context): Map<String, Int> =
        AppSettings.prefs(context).getString(KEY_COLORS, null).orEmpty().lineSequence()
            .mapNotNull { line ->
                val slot = line.substringAfterLast('\t', "").toIntOrNull()
                val name = line.substringBeforeLast('\t', "")
                if (name.isNotEmpty() && slot != null && slot in 0 until COLOR_SLOTS) name to slot else null
            }.toMap()

    private fun saveColors(context: Context, colors: Map<String, Int>) {
        AppSettings.prefs(context).edit {
            putString(KEY_COLORS, colors.entries.joinToString("\n") { "${it.key}\t${it.value}" })
        }
    }

    /** Colour slot for every label; labels without a chosen colour get the first unused one. */
    fun colors(context: Context): Map<String, Int> = assignSlots(all(context), storedColors(context))

    /** [colors] plus slots for labels in history that are no longer (or never were) in the list. */
    fun colorsIncluding(context: Context, extra: Collection<String>): Map<String, Int> {
        val labels = all(context)
        return assignSlots(labels + extra.filter { it !in labels }.sorted(), storedColors(context))
    }

    fun setColor(context: Context, label: String, slot: Int) {
        saveColors(context, storedColors(context) + (label to slot.coerceIn(0, COLOR_SLOTS - 1)))
    }

    internal fun assignSlots(labels: List<String>, stored: Map<String, Int>): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        labels.forEach { label -> stored[label]?.let { result[label] = it } }
        labels.filter { it !in result }.forEach { label ->
            val used = result.values.toSet()
            result[label] = (0 until COLOR_SLOTS).firstOrNull { it !in used } ?: (result.size % COLOR_SLOTS)
        }
        return result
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
        ).joinToString(context.getString(R.string.list_separator)).ifEmpty { null }

    /** The label of the round running now (or the one that just ended), or null. */
    /**
     * Relabels the round that's running (null = no label). Its minutes go into Reports when it
     * ends, so the whole round counts under the new label. It also becomes the pick for the
     * rounds after it, like choosing one before starting.
     */
    fun setCurrentRound(context: Context, label: String?) {
        AppSettings.prefs(context).edit {
            if (label == null) remove(AppSettings.KEY_SESSION_LABEL)
            else putString(AppSettings.KEY_SESSION_LABEL, label)
        }
        select(context, label)
        // Tile, widget and watch; the round's notification follows within a second
        SessionSurfaces.refresh(context)
    }

    fun ofCurrentRound(context: Context): String? =
        AppSettings.prefs(context).getString(AppSettings.KEY_SESSION_LABEL, null)
}
