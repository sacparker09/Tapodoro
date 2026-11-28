package io.github.sacparker09.tapodoro

import android.content.Context
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import androidx.core.content.edit

/**
 * Tapodoro NFC tags. Every tag holds the same MIME record, so one tag works on every phone
 * with Tapodoro installed; its payload can also carry [TagSettings].
 */
object NfcTags {

    const val MIME_TYPE = "application/vnd.io.github.sacparker09.tapodoro"

    /** The records written to a tag. */
    fun buildMessage(context: Context, settings: TagSettings): NdefMessage {
        val mimeRecord = NdefRecord.createMime(MIME_TYPE, settings.encode().toByteArray(Charsets.UTF_8))
        // Android Application Record: makes Android route the tag to Tapodoro even if another
        // app claims the MIME type. It must stay after the MIME record, which drives
        // NDEF_DISCOVERED dispatch and is what the scan handler checks (records[0])
        val appRecord = NdefRecord.createApplicationRecord(context.packageName)
        return NdefMessage(arrayOf(mimeRecord, appRecord))
    }

    /** The tag's settings, or null when [message] isn't a Tapodoro tag. */
    fun read(message: NdefMessage?): TagSettings? {
        val record = message?.records?.firstOrNull() ?: return null
        if (record.tnf != NdefRecord.TNF_MIME_MEDIA || String(record.type, Charsets.UTF_8) != MIME_TYPE) return null
        return TagSettings.decode(String(record.payload, Charsets.UTF_8))
    }

    /**
     * Starts a round from a tag or QR code. Its focus length (or [fallbackMinutes]) sets the
     * round, its label is picked for this and later rounds, and its break settings run this
     * cycle. Returns true when it set the length, so the length picker can be skipped.
     */
    fun startRound(
        context: Context,
        tag: TagSettings,
        fallbackMinutes: Int = AppSettings.defaultFocusMinutes(context)
    ): Boolean {
        tag.label?.let { label ->
            // Added to the phone's labels; still used for the round if that list is full
            RoundLabels.select(context, RoundLabels.add(context, label) ?: label)
        }
        startTimedSession(context, tag.focusMinutes ?: fallbackMinutes)
        // After starting: a fresh start resets the cycle, which clears earlier tag settings
        FocusCycle.applyTag(context, tag)
        return tag.focusMinutes != null
    }

    /**
     * Makes a tag's or code's settings this phone's own: its focus length becomes the default
     * and its breaks and label replace the phone's. Callers keep this out of sessions.
     */
    fun applyToPhone(context: Context, tag: TagSettings) {
        AppSettings.prefs(context).edit {
            tag.focusMinutes?.let { putInt(AppSettings.KEY_DEFAULT_FOCUS, it) }
            tag.shortBreak?.let { putInt(AppSettings.KEY_SHORT_BREAK_MINUTES, it) }
            tag.longBreak?.let { putInt(AppSettings.KEY_LONG_BREAK_MINUTES, it) }
            tag.longBreakEvery?.let { putInt(AppSettings.KEY_LONG_BREAK_EVERY, it) }
        }
        tag.label?.let { RoundLabels.select(context, RoundLabels.add(context, it) ?: it) }
    }

    /** "50-min focus · 10-min short breaks · …" for the read screen and toasts. */
    /** Setting names with their values; a null value means "left to each phone". */
    fun describe(context: Context, tag: TagSettings): List<Pair<String, String?>> = listOf(
        context.getString(R.string.tag_focus_length) to tag.focusMinutes?.let { Texts.minutes(context, it) },
        context.getString(R.string.tag_short_break) to tag.shortBreak?.let { Texts.minutes(context, it) },
        context.getString(R.string.tag_long_break) to tag.longBreak?.let { Texts.minutes(context, it) },
        context.getString(R.string.tag_long_break_every) to tag.longBreakEvery?.let { Texts.rounds(context, it) },
        context.getString(R.string.tag_label) to tag.label
    )
}
