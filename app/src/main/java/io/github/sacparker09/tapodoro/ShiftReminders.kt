package io.github.sacparker09.tapodoro

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit

/**
 * Reminders for work-shift breaks when rounds won't take care of them: a notification when
 * the next rest is due and 10 minutes before a main break must start. Skipped while a round is
 * running and its end will bring the break in time anyway; each break is reminded once.
 */
object ShiftReminders {

    private const val REQUEST_CODE = 2101
    private const val NOTIFICATION_ID = 6
    private const val MEAL_LEAD_MS = 10 * 60_000L
    // "REST:1": the break last reminded (kind and how many of that kind had been taken)
    private const val KEY_REMINDED = "shift_reminded"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_TAKEN = "taken"

    /** Arms the alarm for the next reminder, or clears it when there's no shift. Safe to call often. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pendingIntent(context, null, 0))
        if (!WorkShift.isActive(context)) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
            AppSettings.prefs(context).edit { remove(KEY_REMINDED) }
            return
        }
        val reminded = AppSettings.prefs(context).getString(KEY_REMINDED, null)
        val now = System.currentTimeMillis()
        val next = listOfNotNull(
            WorkShift.nextRestAround(context)?.let { Triple(WorkShift.Kind.REST, WorkShift.taken(context, WorkShift.Kind.REST), it) },
            WorkShift.nextMealBy(context)?.let { Triple(WorkShift.Kind.MEAL, WorkShift.taken(context, WorkShift.Kind.MEAL), it - MEAL_LEAD_MS) }
        )
            .filter { (kind, taken, _) -> "$kind:$taken" != reminded }
            // One already overdue (the shift was idle) is reminded straight away
            .map { (kind, taken, at) -> Triple(kind, taken, maxOf(at, now + 30_000)) }
            .minByOrNull { it.third } ?: return
        val pi = pendingIntent(context, next.first, next.second)
        try {
            if (ExactAlarms.allowed(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.third, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.third, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.third, pi)
        }
    }

    internal fun onAlarm(context: Context, kind: WorkShift.Kind, takenWhenSet: Int) {
        // Ended, or the break was already taken: just move on to the next one
        if (!WorkShift.isActive(context) || WorkShift.taken(context, kind) != takenWhenSet) {
            schedule(context)
            return
        }
        AppSettings.prefs(context).edit { putString(KEY_REMINDED, "$kind:$takenWhenSet") }
        val inRound = isSessionActive(context) && breakEndAt(context) == 0L && sessionEndAt(context) > 0
        val roundLeft = ((sessionTimeLeft(context) + 59_999) / 60_000).toInt()
        // In a round that ends in time, the break comes at its end; no need to interrupt
        if (!inRound || WorkShift.dueDuringRound(context, roundLeft) != null) notify(context, kind)
        schedule(context)
    }

    private fun notify(context: Context, kind: WorkShift.Kind) {
        val title = when (kind) {
            WorkShift.Kind.MEAL -> context.getString(
                R.string.shift_next_meal, formatClockTime(context, WorkShift.nextMealBy(context) ?: System.currentTimeMillis())
            )
            WorkShift.Kind.REST -> context.getString(R.string.shift_rest_title)
        }
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, AppMonitoringService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.shift_reminder_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.shift_reminder_text)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    private fun pendingIntent(context: Context, kind: WorkShift.Kind?, taken: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, ShiftReminderReceiver::class.java).apply {
                if (kind != null) {
                    putExtra(EXTRA_KIND, kind.name)
                    putExtra(EXTRA_TAKEN, taken)
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    internal fun kindOf(intent: Intent): Pair<WorkShift.Kind, Int>? {
        val kind = intent.getStringExtra(EXTRA_KIND)?.let { n -> WorkShift.Kind.entries.firstOrNull { it.name == n } } ?: return null
        return kind to intent.getIntExtra(EXTRA_TAKEN, 0)
    }
}

class ShiftReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (kind, taken) = ShiftReminders.kindOf(intent) ?: return
        ShiftReminders.onAlarm(context, kind, taken)
    }
}
