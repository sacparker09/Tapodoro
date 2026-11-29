package io.github.sacparker09.tapodoro

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.core.content.edit

/**
 * Optional Do Not Disturb during focus rounds (priority only, so alarms and the user's
 * priority contacts still come through). Turned off again for breaks and when the round ends.
 *
 * It only ever undoes its own change: if Do Not Disturb was already on, Tapodoro leaves it
 * alone, and if the user changes it during a round, their choice stays.
 */
object FocusDnd {

    // The filter that was on before Tapodoro turned DND on; present only while it's ours
    const val KEY_PREVIOUS_FILTER = "dnd_previous_filter"

    fun isEnabled(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_DND_DURING_ROUNDS, false)

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    /** Called whenever a round, pause or break changes (from [SessionSurfaces.refresh]). */
    fun sync(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) return
        val prefs = AppSettings.prefs(context)
        val want = isEnabled(context) && isSessionActive(context) && breakEndAt(context) == 0L
        val ours = prefs.contains(KEY_PREVIOUS_FILTER)
        try {
            if (want && !ours) {
                val current = nm.currentInterruptionFilter
                // Already on (the user's own DND, or a bedtime mode): not ours to manage
                if (current != NotificationManager.INTERRUPTION_FILTER_ALL) return
                prefs.edit(commit = true) { putInt(KEY_PREVIOUS_FILTER, current) }
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else if (!want && ours) {
                val previous = prefs.getInt(KEY_PREVIOUS_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
                prefs.edit(commit = true) { remove(KEY_PREVIOUS_FILTER) }
                if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                    nm.setInterruptionFilter(previous)
                }
            }
        } catch (e: SecurityException) {
            Log.w("FocusDnd", "Do Not Disturb access was withdrawn", e)
        }
    }
}
