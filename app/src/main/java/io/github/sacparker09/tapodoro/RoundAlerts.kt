package io.github.sacparker09.tapodoro

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Short alerts at the moments that matter: a round is over, a break is almost over, focus has
 * started again. The countdown notifications are ongoing, and watches don't show ongoing
 * notifications, so these are separate, dismissible ones that a connected watch mirrors and
 * buzzes for. Their actions show as buttons on the watch too.
 *
 * All share one id, so each replaces the last; the round-end screen clears it once answered.
 */
object RoundAlerts {

    const val CHANNEL_ID = "round_alerts"
    private const val NOTIFICATION_ID = AppMonitoringService.SESSION_ENDED_NOTIFICATION_ID
    private const val START_NOW_REQUEST_CODE = 2003

    // Short and firm, so it's felt on a wrist; the phone also runs its own alarm-strength buzz
    private val VIBRATION = longArrayOf(0, 300, 200, 300)

    // How long the "focus started" alert stays before clearing itself
    private const val STARTED_TIMEOUT_MS = 5 * 60_000L

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alerts_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.alerts_channel_description)
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = VIBRATION
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** The round just ended: says when focus starts again, or that apps are available. */
    fun roundOver(context: Context) {
        val restartAt = FocusRestart.restartAt(context)
        val builder = builder(context).setContentTitle(context.getString(R.string.end_focus_over))
        if (restartAt > System.currentTimeMillis()) {
            builder.setContentText(
                context.getString(
                    R.string.title_with_detail,
                    FocusRestart.breakTitle(context),
                    context.getString(R.string.notif_focus_starts_again, formatClockTime(context, restartAt))
                )
            )
                .addAction(startNowAction(context))
                .setTimeoutAfter(restartAt - System.currentTimeMillis())
        } else {
            builder.setContentText(context.getString(R.string.end_apps_available))
        }
        post(context, builder)
    }

    /** A minute of break left. */
    fun breakEnding(context: Context) {
        val restartAt = FocusRestart.restartAt(context)
        if (restartAt <= System.currentTimeMillis()) return
        post(
            context,
            builder(context)
                .setContentTitle(FocusRestart.breakTitle(context))
                .setContentText(context.getString(R.string.notif_back_in_a_minute))
                .addAction(startNowAction(context))
                .setTimeoutAfter(restartAt - System.currentTimeMillis())
        )
    }

    /** The break ran out and the next round has started on its own. */
    fun focusStarted(context: Context) {
        val endAt = sessionEndAt(context)
        val title = RoundLabels.ofCurrentRound(context) ?: context.getString(R.string.status_focusing)
        post(
            context,
            builder(context)
                .setContentTitle(
                    if (FocusCycle.isEnabled(context))
                        context.getString(R.string.title_with_detail, title, FocusCycle.progressLabel(context))
                    else title
                )
                .apply {
                    if (endAt > 0) setContentText(context.getString(R.string.status_ends_at_time, formatClockTime(context, endAt)))
                }
                .setTimeoutAfter(STARTED_TIMEOUT_MS)
        )
    }

    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    private fun builder(context: Context): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Before Android 8, where there are no channels
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVibrate(VIBRATION)
    }

    private fun startNowAction(context: Context): NotificationCompat.Action {
        val intent = PendingIntent.getBroadcast(
            context, START_NOW_REQUEST_CODE,
            Intent(context, FocusRestartReceiver::class.java).setAction(FocusRestartReceiver.ACTION_START_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(
            R.drawable.ic_stat_tapodoro,
            context.getString(R.string.main_start_next_round_now),
            intent
        ).build()
    }

    private fun post(context: Context, builder: NotificationCompat.Builder) {
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }
}
