package io.github.sacparker09.tapodoro

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Exact alarms end breaks and start scheduled sessions on time. On Android 13+ Tapodoro holds
 * USE_EXACT_ALARM as a timer app; if that's ever unavailable (Play declines it, or a phone
 * vendor restricts it), SCHEDULE_EXACT_ALARM covers it once the user allows "Alarms &
 * reminders". Until then alarms fall back to inexact ones and the main screen asks.
 */
object ExactAlarms {

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Opens the "Alarms & reminders" switch for Tapodoro. */
    fun settingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }

    /** Alarms set while exact ones weren't allowed were inexact; set them again exactly. */
    fun rearm(context: Context) {
        ScheduleManager.reschedule(context)
        FocusRestart.restoreAfterBoot(context)
        ShiftReminders.schedule(context)
    }
}

/** Android tells apps when the user allows "Alarms & reminders". */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED &&
            ExactAlarms.allowed(context)
        ) {
            ExactAlarms.rearm(context)
        }
    }
}
