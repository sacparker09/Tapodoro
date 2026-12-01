package io.github.sacparker09.tapodoro

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Break between focus sessions: after a timed session ends, a break runs (picked by the
 * user, or set by the focus cycle). When it runs out the next round doesn't start by itself:
 * the phone and any watch buzz every [REMINDER_INTERVAL_MS] and the countdown runs on below
 * zero until the user starts the next round (or ends the cycle).
 */
object FocusRestart {

    val BREAK_OPTIONS = listOf(5, 10, 15, 30, 45, 60)

    private const val TAG = "FocusRestart"
    private const val REQUEST_CODE = 2001
    private const val NOTIFICATION_ID = 4
    private const val NUDGE_REQUEST_CODE = 2002
    private const val START_SOON_REQUEST_CODE = 2004 // 2003 is the round alert's button
    private const val BREAK_SCREEN_REQUEST_CODE = 2005
    // How long before a break ends the nudge fires
    const val NUDGE_LEAD_MS = 60_000L
    // How often an ended break buzzes until the next round is started
    const val REMINDER_INTERVAL_MS = 30_000L

    /** Epoch millis when the pending break ends (or ended), or 0 when no break is pending. */
    fun restartAt(context: Context): Long =
        AppSettings.prefs(context).getLong(AppSettings.KEY_RESTART_AT, 0L)

    /** The break has run out and is waiting for the next round to be started. */
    fun isBreakOver(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        restartAt(context).let { it in 1..now }

    /** Whether the pending break is the long break at the end of a focus cycle. */
    fun isLongBreak(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_RESTART_LONG_BREAK, false)

    // "rest" or "meal" while the pending break is a work-shift break (see WorkShift), and its length
    const val KEY_SHIFT_BREAK = "restart_shift_break"
    const val KEY_SHIFT_BREAK_MINUTES = "restart_shift_break_minutes"

    /** How long the pending work-shift break is, in minutes. */
    fun shiftBreakMinutes(context: Context): Int =
        AppSettings.prefs(context).getInt(KEY_SHIFT_BREAK_MINUTES, 0)

    /**
     * Whether the break waiting now can have its length changed on the break screen: a focus
     * cycle break, not a work-shift rest or meal (those keep their length).
     */
    fun canChangeBreak(context: Context): Boolean =
        restartAt(context) > 0 && FocusCycle.isEnabled(context) && shiftBreak(context) == null

    /** The work-shift rest or meal the pending break is, if it's one. */
    fun shiftBreak(context: Context): WorkShift.Kind? =
        AppSettings.prefs(context).getString(KEY_SHIFT_BREAK, null)
            ?.let { name -> WorkShift.Kind.entries.firstOrNull { it.name == name } }

    /** "Rest break", "Meal break", "Short break", "Long break", or plain "Break" when the focus cycle is off. */
    fun breakTitle(context: Context): String = context.getString(
        when {
            shiftBreak(context) == WorkShift.Kind.MEAL -> R.string.break_meal
            shiftBreak(context) == WorkShift.Kind.REST -> R.string.break_rest
            !FocusCycle.isEnabled(context) -> R.string.break_plain
            isLongBreak(context) -> R.string.break_long
            else -> R.string.break_short
        }
    )

    /**
     * The break after a focus-cycle round: the cycle's short or long one, or a work-shift rest
     * or meal when one is due (never shorter than the cycle's own break).
     */
    fun scheduleAfterRound(context: Context) {
        val normal = FocusCycle.nextBreakMinutes(context)
        val longBreak = FocusCycle.isLongBreakDue(context)
        val nextRound = AppSettings.prefs(context)
            .getInt(AppSettings.KEY_LAST_SESSION_MINUTES, AppSettings.DEFAULT_SESSION_MINUTES)
        val shift = WorkShift.dueAfterRound(context, nextRound, normal)
        if (shift == null) {
            schedule(context, normal, longBreak)
        } else {
            val minutes = maxOf(normal, WorkShift.minutesOf(context, shift))
            WorkShift.record(context, shift)
            schedule(context, minutes, longBreak, shiftBreak = shift)
        }
    }

    fun schedule(
        context: Context,
        breakMinutes: Int,
        longBreak: Boolean = isLongBreak(context),
        shiftBreak: WorkShift.Kind? = null
    ) {
        val at = System.currentTimeMillis() + breakMinutes * 60_000L
        AppSettings.prefs(context).edit()
            .putLong(AppSettings.KEY_RESTART_AT, at)
            .putBoolean(AppSettings.KEY_RESTART_LONG_BREAK, longBreak)
            .apply {
                if (shiftBreak != null) {
                    putString(KEY_SHIFT_BREAK, shiftBreak.name)
                    putInt(KEY_SHIFT_BREAK_MINUTES, breakMinutes)
                } else {
                    remove(KEY_SHIFT_BREAK)
                    remove(KEY_SHIFT_BREAK_MINUTES)
                }
            }
            .apply()
        setAlarm(context, at)
        setNudge(context, at)
        showBreakNotification(context, at)
        SessionSurfaces.refresh(context)
    }

    /** Re-arms a pending restart after reboot (alarms don't survive one). */
    fun restoreAfterBoot(context: Context) {
        val at = restartAt(context)
        when {
            at == 0L -> return
            at <= System.currentTimeMillis() -> breakOver(context)
            else -> {
                setAlarm(context, at)
                setNudge(context, at)
                showBreakNotification(context, at)
            }
        }
    }

    fun cancel(context: Context) {
        AppSettings.prefs(context).edit()
            .remove(AppSettings.KEY_RESTART_AT)
            .remove(AppSettings.KEY_RESTART_LONG_BREAK)
            .remove(KEY_SHIFT_BREAK)
            .remove(KEY_SHIFT_BREAK_MINUTES)
            .apply()
        alarmManager(context).cancel(alarmIntent(context))
        alarmManager(context).cancel(nudgeIntent(context))
        notificationManager(context).cancel(NOTIFICATION_ID)
        // A "round over" or "break almost over" alert no longer applies
        RoundAlerts.clear(context)
    }

    /** Stops the cycle: no next focus, and the round count starts over next time. */
    fun endCycle(context: Context) {
        cancel(context)
        FocusCycle.reset(context)
        SessionSurfaces.refresh(context)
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

    private fun nudgeIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, NUDGE_REQUEST_CODE,
        Intent(context, FocusRestartReceiver::class.java).setAction(FocusRestartReceiver.ACTION_NUDGE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun isNudgeEnabled(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_BREAK_NUDGE, true)

    /** Arms the "back to focus in 1 min" nudge, unless it's off or the break is too short. */
    private fun setNudge(context: Context, restartAt: Long) {
        val am = alarmManager(context)
        am.cancel(nudgeIntent(context))
        val at = restartAt - NUDGE_LEAD_MS
        if (!isNudgeEnabled(context) || at <= System.currentTimeMillis() + 5_000) return
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, nudgeIntent(context))
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, nudgeIntent(context))
        }
    }

    /**
     * The "break almost over" alert (two short buzzes by default), and the break notification
     * says the next round is a minute away. Returns how long its tone may play.
     */
    fun nudge(context: Context): Long {
        val at = restartAt(context)
        // Rechecked here: the setting may have been turned off after the alarm was set
        if (at <= System.currentTimeMillis() || !isNudgeEnabled(context)) return 0L
        val playing = Alerts.fire(context, Alerts.Kind.BREAK_ENDING)
        showBreakNotification(context, at, endingSoon = true)
        RoundAlerts.breakEnding(context)
        return playing
    }

    /**
     * The break has run out, or a reminder is due: buzz the phone, alert the watch, show the
     * countdown running below zero, and come back in [REMINDER_INTERVAL_MS] until the next
     * round is started ([cancel] clears the alarm). Returns how long its tone may play.
     */
    fun breakOver(context: Context): Long {
        if (restartAt(context) == 0L) return 0L
        if (isSessionActive(context)) {
            // A round started some other way: the break is done with
            cancel(context)
            return 0L
        }
        val playing = Alerts.fire(context, Alerts.Kind.BREAK_OVER)
        RoundAlerts.breakOver(context)
        showBreakNotification(context, restartAt(context))
        SessionSurfaces.refresh(context)
        setAlarm(context, System.currentTimeMillis() + REMINDER_INTERVAL_MS)
        return playing
    }

    /**
     * Starts the next round in about a second, for a request that arrives in the background
     * (a watch button). Android won't let a background app start the round's foreground
     * service directly, but an alarm-clock alarm may.
     */
    fun startNextRoundSoon(context: Context) {
        val intent = PendingIntent.getBroadcast(
            context, START_SOON_REQUEST_CODE,
            Intent(context, FocusRestartReceiver::class.java).setAction(FocusRestartReceiver.ACTION_START_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(context, System.currentTimeMillis() + 1_000, intent)
    }

    private fun setAlarm(context: Context, at: Long, operation: PendingIntent = alarmIntent(context)) {
        val am = alarmManager(context)
        try {
            // Same as scheduled blocking: exact even in Doze, and lets the receiver start
            // the foreground service from the background
            val show = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), operation)
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm not permitted, falling back to inexact.", e)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private fun showBreakNotification(context: Context, at: Long, endingSoon: Boolean = false) {
        // A tap opens the break screen, where its length can be changed (as "Change break" on
        // the main screen does); work-shift rests and meals keep their length, so the main screen
        val open = if (canChangeBreak(context)) {
            PendingIntent.getActivity(
                context, BREAK_SCREEN_REQUEST_CODE,
                Intent(context, SessionEndActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val next = RoundLabels.describeNextRound(context)?.let { " " + context.getString(R.string.status_next, it) } ?: ""
        val over = at <= System.currentTimeMillis()
        val notification = NotificationCompat.Builder(context, AppMonitoringService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentTitle(if (over) context.getString(R.string.break_over) else breakTitle(context))
            .setContentText(
                when {
                    over -> context.getString(R.string.notif_break_over) + next
                    endingSoon -> context.getString(R.string.notif_back_in_a_minute) + next
                    else -> context.getString(R.string.notif_focus_starts_again, formatClockTime(context, at)) + next
                }
            )
            .setWhen(at)
            .setShowWhen(true)
            // Counts down to the break's end, then on below zero ("−0:12") while it waits
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .addAction(RoundAlerts.startNowAction(context))
            .setOnlyAlertOnce(true)
            // Ongoing so it can be promoted to a Live Update: the break countdown pill
            .setOngoing(true)
            .setContentIntent(open)
            .also { requestLiveUpdate(it) }
            .build()
        try {
            notificationManager(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted; the main screen still shows the break
        }
    }
}

/**
 * Fires when a break ends (and every [FocusRestart.REMINDER_INTERVAL_MS] after) to remind the
 * user, and when they start the next round from an alert or a watch. There's deliberately no
 * cancel action: ending the cycle takes the slow hold in the app.
 */
class FocusRestartReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_RESTART = "io.github.sacparker09.tapodoro.FOCUS_RESTART"
        const val ACTION_NUDGE = "io.github.sacparker09.tapodoro.BREAK_NUDGE"
        // "Start the next round now" on a round alert, from the phone or a watch
        const val ACTION_START_NOW = "io.github.sacparker09.tapodoro.START_NEXT_ROUND_NOW"

        /** Starts the next round; [vibrate] is false when the user starts it early by hand. */
        fun startNextSession(context: Context, vibrate: Boolean = true) {
            FocusRestart.cancel(context)
            if (isSessionActive(context)) return
            val minutes = AppSettings.prefs(context)
                .getInt(AppSettings.KEY_LAST_SESSION_MINUTES, AppSettings.DEFAULT_SESSION_MINUTES)
            startTimedSession(context, minutes, continueCycle = true)
            if (vibrate) vibrateSessionEnded(context)
        }
    }

    // Between rounds nothing else keeps the app running: without this, Android may end the
    // process as soon as onReceive returns and cut the alert tone off
    private fun keepAliveFor(millis: Long) {
        if (millis <= 0) return
        val pending = goAsync()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ pending.finish() }, millis)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // The break ran out, or the next reminder: the round waits for the user
            ACTION_RESTART -> keepAliveFor(FocusRestart.breakOver(context))
            ACTION_NUDGE -> keepAliveFor(FocusRestart.nudge(context))
            // Only while a break is pending: a stale button mustn't start a round from nothing
            ACTION_START_NOW -> if (FocusRestart.restartAt(context) > 0) startNextSession(context, vibrate = false)
        }
    }
}
