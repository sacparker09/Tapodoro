package com.sparkinn.tapodoro

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.app.Service
import android.os.Build
import android.os.Parcelable

fun hasUsageStatsPermission(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        android.os.Process.myUid(),
        context.packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

/**
 * Android 16+ lets the user stop an app being launched by tag scans
 * (Special app access → Launch via NFC). When blocked, scans outside Tapodoro do nothing.
 */
fun isNfcLaunchBlocked(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
    val adapter = NfcAdapter.getDefaultAdapter(context) ?: return false
    return try {
        adapter.isTagIntentAppPreferenceSupported && !adapter.isTagIntentAllowed
    } catch (e: Exception) {
        // Some OEM NFC stacks throw instead of reporting unsupported
        false
    }
}

/** Opens the "Launch via NFC" screen, falling back to general NFC settings. */
fun openNfcLaunchSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) throw ActivityNotFoundException()
        context.startActivity(Intent(NfcAdapter.ACTION_CHANGE_TAG_INTENT_PREFERENCE))
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_NFC_SETTINGS))
        } catch (_: ActivityNotFoundException) { }
    }
}

fun isServiceRunning(@Suppress("UNUSED_PARAMETER") context: Context, serviceClass: Class<out Service>): Boolean {
    return serviceClass == AppMonitoringService::class.java && AppMonitoringService.isRunning
}

/**
 * True when a session should be running. The service's in-memory flag is false for a
 * moment after the OS kills the process mid-session (before the restart alarm or
 * START_STICKY brings it back), so the persisted monitoring_active flag fills that gap.
 */
fun isSessionActive(context: Context): Boolean =
    AppMonitoringService.isRunning ||
        (AppSettings.prefs(context).getBoolean(AppSettings.KEY_MONITORING_ACTIVE, false) &&
            !isSessionExpired(context))

/** Epoch millis when the current timed session ends, or 0 for an untimed session. */
fun sessionEndAt(context: Context): Long =
    AppSettings.prefs(context).getLong(AppSettings.KEY_SESSION_END_AT, 0L)

fun isSessionExpired(context: Context): Boolean {
    val endAt = sessionEndAt(context)
    return endAt > 0 && System.currentTimeMillis() >= endAt
}

/**
 * Starts a session that ends on its own after [minutes]. Starting during a break (early, or
 * when the break runs out) continues the focus cycle; starting fresh begins a new one.
 */
fun startTimedSession(
    context: Context,
    minutes: Int,
    continueCycle: Boolean = FocusRestart.restartAt(context) > 0
) {
    if (!continueCycle) FocusCycle.reset(context)
    // Starting any session replaces a pending break restart
    FocusRestart.cancel(context)
    val now = System.currentTimeMillis()
    AppSettings.prefs(context).edit()
        .putLong(AppSettings.KEY_SESSION_STARTED_AT, now)
        .putLong(AppSettings.KEY_SESSION_END_AT, now + minutes * 60_000L)
        .putInt(AppSettings.KEY_LAST_SESSION_MINUTES, minutes)
        // The round keeps the label picked when it started
        .putString(AppSettings.KEY_SESSION_LABEL, RoundLabels.selected(context))
        .apply()
    resetSessionCounters(context)
    startMonitoringService(context)
    SessionSurfaces.refresh(context)
}

/** Starts a session with no time limit (schedules and automation set their own end). */
fun startUntimedSession(context: Context) {
    FocusRestart.cancel(context)
    AppSettings.prefs(context).edit()
        .putLong(AppSettings.KEY_SESSION_STARTED_AT, System.currentTimeMillis())
        .putLong(AppSettings.KEY_SESSION_END_AT, 0L)
        // Scheduled and automation sessions aren't focus rounds
        .remove(AppSettings.KEY_SESSION_LABEL)
        .apply()
    resetSessionCounters(context)
    startMonitoringService(context)
    SessionSurfaces.refresh(context)
}

/**
 * Per-session counters (pauses left, blocked attempts) reset only when a new session starts.
 * Not on every service start: Android restarting a killed service mid-session must not
 * clear the attempt count or hand out fresh pauses.
 */
private fun resetSessionCounters(context: Context) {
    val prefs = AppSettings.prefs(context)
    prefs.edit()
        .putInt(AppSettings.KEY_BREAKS_REMAINING, prefs.getInt(AppSettings.KEY_BREAKS_ALLOWED, AppSettings.DEFAULT_BREAKS_ALLOWED))
        .apply()
    DistractionLog.startRound(context)
}

/** "1:15 PM" or "13:15", following the phone's 12/24-hour setting. */
fun formatClockTime(context: Context, epochMillis: Long): String =
    android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(epochMillis))

/** Remaining time as "m:ss" (sessions are at most 60 minutes, so no hours). */
fun formatCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis.coerceAtLeast(0) + 999) / 1000
    return String.format(java.util.Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

/**
 * A break's countdown: "4:59", then "−0:12" once it has run out, since an ended break waits for
 * the next round to be started by hand.
 */
fun formatBreakCountdown(remainingMillis: Long): String =
    if (remainingMillis >= 0) formatCountdown(remainingMillis)
    else "−" + formatCountdown(-remainingMillis - 999) // whole seconds over, counting up from 0:00

/** Screen-reader text for a break's countdown: "4 minutes left", then "30 seconds over". */
fun spokenBreakCountdown(context: Context, remainingMillis: Long): String =
    if (remainingMillis >= 0) spokenCountdown(context, remainingMillis)
    else context.getString(R.string.spoken_over, spokenTime(context, -remainingMillis - 999))

/** Screen-reader text for a countdown: "24 minutes 5 seconds left" instead of "24 colon 05". */
fun spokenCountdown(context: Context, remainingMillis: Long): String =
    context.getString(R.string.spoken_left, spokenTime(context, remainingMillis))

/** "24 minutes 50 seconds", for screen readers */
fun spokenTime(context: Context, millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0) + 999) / 1000
    val m = (totalSeconds / 60).toInt()
    val s = (totalSeconds % 60).toInt()
    val res = context.resources
    val minutes = res.getQuantityString(R.plurals.spoken_minutes, m, m)
    val seconds = res.getQuantityString(R.plurals.spoken_seconds, s, s)
    return when {
        m > 0 && s > 0 -> context.getString(R.string.label_and_time, minutes, seconds)
        m > 0 -> minutes
        else -> seconds
    }
}

/** Three strong pulses when a round starts by itself (alarm usage: felt on silent too). */
fun vibrateSessionEnded(context: Context) = vibratePattern(context, Alerts.Buzz.FIRM.pattern)

/** Changes a running timed session's length, measured from when it started. */
fun setSessionLength(context: Context, minutes: Int) {
    val prefs = AppSettings.prefs(context)
    val startedAt = prefs.getLong(AppSettings.KEY_SESSION_STARTED_AT, System.currentTimeMillis())
    prefs.edit()
        .putLong(AppSettings.KEY_SESSION_END_AT, startedAt + minutes * 60_000L)
        .putInt(AppSettings.KEY_LAST_SESSION_MINUTES, minutes)
        .apply()
    SessionSurfaces.refresh(context)
}

/**
 * Notification.EXTRA_REQUEST_PROMOTED_ONGOING (API 36): asks Android to show an ongoing
 * countdown notification as a Live Update (status-bar pill, lock screen, always-on display).
 * A literal so it compiles against the compat library.
 */
const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

fun requestLiveUpdate(builder: androidx.core.app.NotificationCompat.Builder) {
    if (Build.VERSION.SDK_INT >= 36) {
        builder.addExtras(android.os.Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
    }
}

/**
 * Focus time left in a timed session. The clock is paused during a break: the session end
 * was pushed back by the break length, so while on a break the remaining focus time is
 * measured from the break's end and stays frozen.
 */
fun sessionTimeLeft(context: Context, now: Long = System.currentTimeMillis()): Long {
    val end = sessionEndAt(context)
    if (end <= 0) return 0L
    val breakEnd = breakEndAt(context)
    return (end - if (breakEnd > now) breakEnd else now).coerceAtLeast(0)
}

/** Epoch millis when the in-session break ends, or 0 when no break is running. */
fun breakEndAt(context: Context): Long {
    val end = AppSettings.prefs(context).getLong(AppSettings.KEY_BREAK_END_AT, 0L)
    return if (end > System.currentTimeMillis()) end else 0L
}

/** Pauses the round has left to take ("Pause for 5 min (2 left)"). */
fun pausesLeft(context: Context): Int =
    AppSettings.prefs(context).getInt(AppSettings.KEY_BREAKS_REMAINING, 0)

/**
 * Takes one of the round's pauses, from the main screen or the cover (the block screen does the
 * same). False when none are left or one is already running.
 */
fun takePause(context: Context): Boolean {
    val left = pausesLeft(context)
    if (left <= 0 || breakEndAt(context) > 0) return false
    AppSettings.prefs(context).edit().putInt(AppSettings.KEY_BREAKS_REMAINING, left - 1).apply()
    context.startService(
        Intent(context, AppMonitoringService::class.java).setAction(AppMonitoringService.ACTION_START_BREAK)
    )
    return true
}

/** Ends a session whether or not the service process is currently alive. */
fun stopMonitoringSession(context: Context) {
    context.stopService(Intent(context, AppMonitoringService::class.java))
    // onDestroy normally clears this, but it never runs if the service is already dead
    AppSettings.prefs(context).edit()
        .putBoolean(AppSettings.KEY_MONITORING_ACTIVE, false)
        .putLong(AppSettings.KEY_SESSION_END_AT, 0L)
        .remove(AppSettings.KEY_BREAK_END_AT)
        .apply()
    cancelPendingServiceRestart(context)
    ExactAlarms.clearTapToStart(context)
    SessionSurfaces.refresh(context)
}

/** Cancels the restart alarm AppMonitoringService.onTaskRemoved schedules, if pending. */
fun cancelPendingServiceRestart(context: Context) {
    val restartIntent = Intent(context.applicationContext, AppMonitoringService::class.java)
    val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    val pending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        PendingIntent.getForegroundService(context, AppMonitoringService.RESTART_REQUEST_CODE, restartIntent, flags)
    } else {
        PendingIntent.getService(context, AppMonitoringService.RESTART_REQUEST_CODE, restartIntent, flags)
    } ?: return
    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
    pending.cancel()
}

/** Starts or resumes the service without touching the session's end time. */
fun startMonitoringService(context: Context) {
    val intent = Intent(context, AppMonitoringService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
            context.startForegroundService(intent)
        } catch (e: IllegalStateException) {
            // Android 12+ refuses a background start unless an exact alarm (or the user) triggered
            // it. Without "Alarms & reminders" the alarm was inexact: mark the session active so
            // MainActivity starts blocking when Tapodoro is next opened, and ask the user to tap.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is android.app.ForegroundServiceStartNotAllowedException
            ) {
                android.util.Log.w("ServiceUtils", "Background service start not allowed.", e)
                AppSettings.prefs(context).edit()
                    .putBoolean(AppSettings.KEY_MONITORING_ACTIVE, true)
                    .apply()
                ExactAlarms.notifyTapToStart(context)
            } else {
                throw e
            }
        }
    } else {
        context.startService(intent)
    }
}

@Suppress("DEPRECATION")
inline fun <reified T : Parcelable> Intent.getParcelableExtraCompat(key: String): T? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(key, T::class.java)
    } else {
        getParcelableExtra(key) as? T
    }

@Suppress("DEPRECATION")
inline fun <reified T : Parcelable> Intent.getParcelableArrayExtraCompat(key: String): Array<out Parcelable>? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableArrayExtra(key, T::class.java)
    } else {
        getParcelableArrayExtra(key)
    }
