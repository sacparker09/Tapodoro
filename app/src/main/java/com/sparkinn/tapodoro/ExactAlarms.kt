package com.sparkinn.tapodoro

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat

/**
 * Exact alarms end breaks and start scheduled sessions on time. Tapodoro uses
 * SCHEDULE_EXACT_ALARM, which the user grants as "Alarms & reminders" (off by default for new
 * installs on Android 14+). Until then alarms fall back to inexact ones, the main screen asks,
 * and a session an inexact alarm starts begins blocking when Tapodoro is next opened: a
 * notification asks the user to tap.
 */
object ExactAlarms {

    private const val TAP_TO_START_NOTIFICATION_ID = 7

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

    /**
     * Android wouldn't let an inexact alarm start blocking from the background. Opening
     * Tapodoro starts it (MainActivity resumes the saved session), so ask for one tap.
     */
    fun notifyTapToStart(context: Context) {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, RoundAlerts.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentTitle(context.getString(R.string.notif_tap_to_start_title))
            .setContentText(context.getString(R.string.notif_tap_to_start_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_tap_to_start_text)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(TAP_TO_START_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Notifications not allowed; the main screen still shows the session when opened
        }
    }

    /** Blocking started, so the tap-to-start notification is done. */
    fun clearTapToStart(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(TAP_TO_START_NOTIFICATION_ID)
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
