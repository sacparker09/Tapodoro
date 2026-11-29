package io.github.sacparker09.tapodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // An app update stops the service just like a reboot does, so resume after both
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Alarms don't survive a reboot; a work shift's break reminder is set again
            ShiftReminders.schedule(context)
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("monitoring_active", false)) {
                Log.d("BootCompletedReceiver", "Boot completed, resuming monitoring service.")
                // Since Android 15 this broadcast also arrives when a force-stopped app is
                // opened again, and starting the service from it can be refused. Opening
                // Tapodoro restarts the service anyway, so don't crash over it
                try {
                    startMonitoringService(context)
                } catch (e: IllegalStateException) {
                    Log.w("BootCompletedReceiver", "Couldn't resume monitoring from this broadcast", e)
                }
                // Alarms don't survive reboot; recompute them
                ScheduleManager.reschedule(context)
            } else {
                Log.d("BootCompletedReceiver", "Boot completed, monitoring was not active — skipping auto-start.")
                // Recompute alarms, and start blocking if we're inside a scheduled window
                // whose start alarm was missed while the phone was off
                ScheduleManager.reschedule(context, startIfInWindow = true)
                // A break between focus sessions was pending when the phone went off
                FocusRestart.restoreAfterBoot(context)
            }
        }
    }
}