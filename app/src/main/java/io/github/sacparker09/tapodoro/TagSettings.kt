package io.github.sacparker09.tapodoro

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Optional settings carried on a Tapodoro NFC tag, so one tag can set the rhythm for every
 * phone in the house. A null field means "use the phone's own setting". The settings run
 * only the cycle the tag starts; the phone's settings stay as they are.
 *
 * Stored as the MIME record's payload: `v1;f=50;s=10;l=20;e=4;n=Homework` (label URL-encoded).
 * Tags written before this existed hold `work`, which decodes to no settings.
 */
data class TagSettings(
    val focusMinutes: Int? = null,
    val shortBreak: Int? = null,
    val longBreak: Int? = null,
    val longBreakEvery: Int? = null,
    val label: String? = null
) {
    val isEmpty: Boolean
        get() = focusMinutes == null && shortBreak == null && longBreak == null &&
            longBreakEvery == null && label == null

    fun encode(): String = buildList {
        add(VERSION)
        focusMinutes?.let { add("f=$it") }
        shortBreak?.let { add("s=$it") }
        longBreak?.let { add("l=$it") }
        longBreakEvery?.let { add("e=$it") }
        label?.let { add("n=" + URLEncoder.encode(it, "UTF-8")) }
    }.joinToString(";")

    companion object {
        private const val VERSION = "v1"
        const val MAX_LABEL_LENGTH = 20

        // Accepted ranges; anything outside is ignored rather than trusted from a tag
        private val FOCUS_RANGE = 1..180
        private val BREAK_RANGE = 1..120
        private val EVERY_RANGE = 2..10

        /** Reads a tag payload. Unknown versions, fields or bad values are ignored. */
        fun decode(payload: String): TagSettings {
            val parts = payload.trim().split(';')
            if (parts.firstOrNull() != VERSION) return TagSettings()
            val fields = parts.drop(1).mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
            }.toMap()
            fun int(key: String, range: IntRange) = fields[key]?.toIntOrNull()?.takeIf { it in range }
            val label = fields["n"]
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                ?.let(::normalizeLabel)
                ?.ifEmpty { null }
            return TagSettings(
                focusMinutes = int("f", FOCUS_RANGE),
                shortBreak = int("s", BREAK_RANGE),
                longBreak = int("l", BREAK_RANGE),
                longBreakEvery = int("e", EVERY_RANGE),
                label = label
            )
        }

        /** One line, trimmed, at most [MAX_LABEL_LENGTH] characters (same as RoundLabels). */
        fun normalizeLabel(input: String): String =
            input.replace(Regex("\\s+"), " ").trim().take(MAX_LABEL_LENGTH)
    }
}
