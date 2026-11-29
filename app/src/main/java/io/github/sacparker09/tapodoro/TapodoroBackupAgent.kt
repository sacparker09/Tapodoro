package io.github.sacparker09.tapodoro

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor
import android.util.Log

/**
 * Android's own backup (Google account or phone-to-phone transfer) keeps settings, labels, QR
 * codes, blocked apps and history; see res/xml/data_extraction_rules.xml. Restoring a session
 * that was running on the old phone would make no sense, so this clears that state afterwards.
 *
 * With android:fullBackupOnly, Android still uses its automatic full backup; this agent only
 * adds the clean-up step. The key-value methods are never called.
 */
class TapodoroBackupAgent : BackupAgent() {

    companion object {
        /** State of a round, break or cycle in progress: dropped after a restore. */
        internal val SESSION_KEYS = setOf(
            AppSettings.KEY_MONITORING_ACTIVE,
            FocusDnd.KEY_PREVIOUS_FILTER,
            FocusRestart.KEY_SHIFT_BREAK,
            FocusRestart.KEY_SHIFT_BREAK_MINUTES,
            WorkShift.KEY_STARTED_AT,
            WorkShift.KEY_RESTS,
            WorkShift.KEY_MEALS,
            AppSettings.KEY_SESSION_STARTED_AT,
            AppSettings.KEY_SESSION_END_AT,
            AppSettings.KEY_RESTART_AT,
            AppSettings.KEY_BREAK_END_AT,
            AppSettings.KEY_RESTART_LONG_BREAK,
            AppSettings.KEY_SESSION_LABEL,
            AppSettings.KEY_ROUNDS_DONE,
            AppSettings.KEY_TAG_SHORT_BREAK,
            AppSettings.KEY_TAG_LONG_BREAK,
            AppSettings.KEY_TAG_LONG_BREAK_EVERY,
            AppSettings.KEY_BREAKS_REMAINING,
            AppSettings.KEY_BLOCKED_ATTEMPTS,
            "round_blocked_apps",
            "last_round_blocked_apps",
            // The new phone needs the permissions granted again, so setup runs again
            "onboarding_done"
        )
    }

    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        val prefs = AppSettings.prefs(this)
        prefs.edit().apply { SESSION_KEYS.forEach { remove(it) } }.commit()
        // Alarms don't come with the backup; set scheduled blocking up again
        runCatching { ScheduleManager.reschedule(applicationContext) }
            .onFailure { Log.w("TapodoroBackupAgent", "Couldn't reschedule after restore", it) }
    }
}
