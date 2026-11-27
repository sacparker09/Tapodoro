package com.cj.tapblok

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Break between focus sessions: after a timed session ends, the user can pick a break
 * length; when it runs out the phone vibrates and a new session of the same length starts.
 */
object FocusRestart {

    val BREAK_OPTIONS = listOf(5, 10, 15, 30, 45, 60)

    private const val TAG = "FocusRestart"
    private const val REQUEST_CODE = 2001
    private const val NOTIFICATION_ID = 4

    /** Epoch millis when the next session starts, or 0 when no break is pending. */
    fun restartAt(context: Context): Long =
        AppSettings.prefs(context).getLong(AppSettings.KEY_RESTART_AT, 0L)

    fun schedule(context: Context, breakMinutes: Int) {
        val at = System.currentTimeMillis() + breakMinutes * 60_000L
        AppSettings.prefs(context).edit().putLong(AppSettings.KEY_RESTART_AT, at).apply()
        setAlarm(context, at)
        showBreakNotification(context, at)
    }

    /** Re-arms a pending restart after reboot (alarms don't survive one). */
    fun restoreAfterBoot(context: Context) {
        val at = restartAt(context)
        when {
            at == 0L -> return
            at <= System.currentTimeMillis() -> FocusRestartReceiver.startNextSession(context)
            else -> {
                setAlarm(context, at)
                showBreakNotification(context, at)
            }
        }
    }

    fun cancel(context: Context) {
        AppSettings.prefs(context).edit().remove(AppSettings.KEY_RESTART_AT).apply()
        alarmManager(context).cancel(alarmIntent(context))
        notificationManager(context).cancel(NOTIFICATION_ID)
    }

    private fun alarmManager(context: Context) =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun notificationManager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, FocusRestartReceiver::class.java).setAction(FocusRestartReceiver.ACTION_RESTART),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun setAlarm(context: Context, at: Long) {
        val am = alarmManager(context)
        try {
            // Same as scheduled blocking: exact even in Doze, and lets the receiver start
            // the foreground service from the background
            val show = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), alarmIntent(context))
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm not permitted, falling back to inexact.", e)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
        }
    }

    private fun showBreakNotification(context: Context, at: Long) {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val cancel = PendingIntent.getBroadcast(
            context, REQUEST_CODE + 1,
            Intent(context, FocusRestartReceiver::class.java).setAction(FocusRestartReceiver.ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, AppMonitoringService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapout)
            .setContentTitle("Break")
            .setContentText("Lock starts again at ${formatClockTime(context, at)}.")
            .setWhen(at)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOnlyAlertOnce(true)
            // Ongoing so it can be promoted to a Live Update: the "Break" countdown pill
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Cancel", cancel)
            .also { requestLiveUpdate(it) }
            .build()
        try {
            notificationManager(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted; the main screen still shows the break
        }
    }
}

/** Fires when a break ends (starts the next session) or when the user cancels it. */
class FocusRestartReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_RESTART = "com.cj.tapblok.FOCUS_RESTART"
        const val ACTION_CANCEL = "com.cj.tapblok.FOCUS_RESTART_CANCEL"

        fun startNextSession(context: Context) {
            FocusRestart.cancel(context)
            if (isSessionActive(context)) return
            val minutes = AppSettings.prefs(context)
                .getInt(AppSettings.KEY_LAST_SESSION_MINUTES, AppSettings.DEFAULT_SESSION_MINUTES)
            startTimedSession(context, minutes)
            vibrateSessionEnded(context)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RESTART -> startNextSession(context)
            ACTION_CANCEL -> FocusRestart.cancel(context)
        }
    }
}
