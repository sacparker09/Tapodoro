package com.cj.tapblok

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
 * (Special app access → Launch via NFC). When blocked, scans outside TapBlok do nothing.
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
        AppSettings.prefs(context).getBoolean(AppSettings.KEY_MONITORING_ACTIVE, false)

/** Ends a session whether or not the service process is currently alive. */
fun stopMonitoringSession(context: Context) {
    context.stopService(Intent(context, AppMonitoringService::class.java))
    // onDestroy normally clears this, but it never runs if the service is already dead
    AppSettings.prefs(context).edit().putBoolean(AppSettings.KEY_MONITORING_ACTIVE, false).apply()
    cancelPendingServiceRestart(context)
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

fun startMonitoringService(context: Context) {
    val intent = Intent(context, AppMonitoringService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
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
