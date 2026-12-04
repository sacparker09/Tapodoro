package com.sparkinn.tapodoro

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CountDownTimer
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppMonitoringService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO)
    private lateinit var prefs: android.content.SharedPreferences
    @Volatile private var isBreakActive = false
    private var isMonitoring = false
    private var breakTimer: CountDownTimer? = null
    private var lastEventTimestamp = 0L
    private var currentForegroundApp: String? = null
    // While locked, and just after unlocking, nothing is launched over the lock screen
    private var lockedOrJustUnlockedUntil = 0L
    // Signalled when the screen turns on, to cut the screen-off wait short
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    // Strict mode: apps granted a timed unlock, package -> expiry epoch millis
    private val temporarilyUnlockedApps = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private lateinit var overlay: SessionCover
    @Volatile private var notifiedEndAt = 0L
    // Minutes left as last shown in the notification (0 = under a minute)
    @Volatile private var notifiedMinutes = -1
    // The round label the notification shows; it can be changed mid-round from the main screen
    @Volatile private var notifiedLabel: String? = null

    companion object {
        const val NOTIFICATION_ID = 1
        // 2 is NfcHandlerActivity's strict-mode notification
        // 4 is FocusRestart's between-sessions break notification
        const val SESSION_ENDED_NOTIFICATION_ID = 3
        const val CHANNEL_ID = "app_monitoring_channel"
        const val ACTION_START_BREAK = "com.sparkinn.tapodoro.ACTION_START_BREAK"
        // Ends a pause early: blocking resumes and the unused minutes come off the round
        const val ACTION_END_BREAK = "com.sparkinn.tapodoro.ACTION_END_BREAK"
        const val ACTION_UNLOCK_APP = "com.sparkinn.tapodoro.ACTION_UNLOCK_APP"
        const val ACTION_SHOW_COVER = "com.sparkinn.tapodoro.ACTION_SHOW_COVER"
        const val EXTRA_UNLOCK_PACKAGE = "com.sparkinn.tapodoro.extra.UNLOCK_PACKAGE"
        private const val INITIAL_EVENT_LOOKBACK_MS = 60 * 60 * 1000L
        private const val EVENT_OVERLAP_MS = 5_000L
        private const val UNLOCK_SETTLE_MS = 1_500L
        private const val SCREEN_OFF_POLL_MS = 15_000L
        private const val DREAM_ACTIVITY = "android.service.dreams.DreamActivity"
        // Shared with cancelPendingServiceRestart so a stop can cancel a pending restart
        const val RESTART_REQUEST_CODE = 1
        @Volatile var isRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        overlay = SessionCover(this)
        // Foreground straight away: a session stopped right after starting (a quick double scan)
        // can stop the service before onStartCommand runs, and Android kills the app if a
        // service started with startForegroundService() ends without having gone foreground
        notifiedEndAt = sessionEndAt(this)
        startForeground(NOTIFICATION_ID, buildNotification(notifiedEndAt))
        ExactAlarms.clearTapToStart(this)
        // Screen-on is only delivered to runtime-registered receivers
        registerReceiver(wakeReceiver, android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        isRunning = true
    }

    // Waking up ends the slow screen-off wait, so blocking is checked right away. (Nothing is
    // opened over the lock screen any more: a screen there that closed itself while the phone
    // was unlocking left Android's lock screen black. The notification shows the countdown.)
    private val wakeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            wake.trySend(Unit)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START_BREAK) {
            startBreak()
            // The last onStartCommand return value governs restart-after-kill behaviour,
            // so a break must not downgrade the service to non-sticky
            return START_STICKY
        }

        if (intent?.action == ACTION_END_BREAK) {
            endBreakEarly()
            return START_STICKY
        }

        // The block screen's "Go home": the cover goes up before the home screen opens
        if (intent?.action == ACTION_SHOW_COVER) {
            if (isRunning) overlay.showNow()
            return START_STICKY
        }

        if (intent?.action == ACTION_UNLOCK_APP) {
            intent.getStringExtra(EXTRA_UNLOCK_PACKAGE)?.let { unlockPackage ->
                val minutes = prefs.getInt(AppSettings.KEY_UNLOCK_MINUTES, AppSettings.DEFAULT_UNLOCK_MINUTES)
                temporarilyUnlockedApps[unlockPackage] = System.currentTimeMillis() + minutes * 60_000L
                Log.d("AppMonitoringService", "Temporarily unlocked $unlockPackage for $minutes minutes.")
            }
            return START_STICKY
        }

        Log.d("AppMonitoringService", "Service has started.")

        // Pauses left and blocked attempts are reset by startTimedSession/startUntimedSession,
        // not here, so a restart after the process is killed keeps them
        prefs.edit { putBoolean("monitoring_active", true) }
        SessionSurfaces.refresh(this)

        notifiedEndAt = sessionEndAt(this)
        startForeground(NOTIFICATION_ID, buildNotification(notifiedEndAt))
        overlay.start()

        // Restarted mid-break (process killed): carry on with the rest of that break
        val breakEnd = breakEndAt(this)
        if (breakEnd > 0 && !isBreakActive) runBreakTimer(breakEnd - System.currentTimeMillis())

        if (isMonitoring) return START_STICKY
        isMonitoring = true

        serviceScope.launch {
            val localContext = this@AppMonitoringService

            while (isActive) {
                if (!hasUsageStatsPermission(localContext) || !Settings.canDrawOverlays(localContext)) {
                    Log.e("AppMonitoringService", "Permissions revoked. Stopping service.")
                    stopSelf()
                    break
                }

                // Timed sessions end on their own; also catches a restart after the end passed
                if (isSessionExpired(localContext)) {
                    Log.d("AppMonitoringService", "Session time is up. Stopping.")
                    stopMonitoringSession(localContext)
                    // Keep this round's blocked openings for the break screen
                    DistractionLog.finishRound(localContext)
                    // Into today's tally and streak
                    FocusStats.recordRound(
                        localContext,
                        prefs.getInt(AppSettings.KEY_LAST_SESSION_MINUTES, AppSettings.DEFAULT_SESSION_MINUTES),
                        RoundLabels.ofCurrentRound(localContext)
                    )
                    if (FocusCycle.isEnabled(localContext)) {
                        // The round counts, and its break starts right away; the break
                        // notification replaces the "session ended" one
                        FocusCycle.completeOne(localContext)
                        // The cycle's break, or a work-shift rest or meal when one is due
                        FocusRestart.scheduleAfterRound(localContext)
                    }
                    // Dismissible, so it also reaches a connected watch
                    RoundAlerts.roundOver(localContext)
                    // Vibrate, tone, both or neither (Settings → Alert sound and vibration)
                    Alerts.fire(localContext, Alerts.Kind.ROUND_OVER)
                    // Show the break (focus cycle), or ask whether to take one and lock again
                    try {
                        startActivity(
                            Intent(localContext, SessionEndActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        Log.w("AppMonitoringService", "Could not show session end screen", e)
                    }
                    break
                }

                // The quick picker can change the length just after the session starts
                val endAt = sessionEndAt(localContext)
                // Not once the service is shutting down: onDestroy clears the end time, and
                // posting then would leave a stale "Tapodoro is Active" behind
                if ((endAt != notifiedEndAt || minutesLeftShown(localContext) != notifiedMinutes ||
                        RoundLabels.ofCurrentRound(localContext) != notifiedLabel) && isRunning) {
                    notifiedEndAt = endAt
                    notificationManager().notify(NOTIFICATION_ID, buildNotification(endAt))
                }

                // Screen off: nothing can be opened, so check far less often to save battery.
                // Waking the screen ends the wait early; a timed round's end is still caught on time
                if (!isScreenOn()) {
                    deviceUnlockedAndSettled() // marks the phone as locked for the unlock grace period
                    val untilEnd = sessionEndAt(localContext).let { if (it > 0) it - System.currentTimeMillis() else Long.MAX_VALUE }
                        // and wake when the minutes shown in the notification change
                        .coerceAtMost(sessionTimeLeft(localContext).let { if (it > 0) it % 60_000L + 1 else Long.MAX_VALUE })
                    kotlinx.coroutines.withTimeoutOrNull(untilEnd.coerceIn(1_000L, SCREEN_OFF_POLL_MS)) { wake.receive() }
                    continue
                }
                wake.tryReceive() // drop a wake signal left over from before

                // Tracked even during breaks so the cover knows what's in front
                val foregroundApp = getForegroundApp()
                if (BuildConfig.DEBUG) Log.d("AppMonitoringService", "Current App: $foregroundApp")
                overlay.onForeground(
                    foregroundApp,
                    lift = isBreakActive || (foregroundApp != null && isTemporarilyUnlocked(foregroundApp))
                )

                // Launching the block screen while the phone is locked (or as the lock screen is going
                // away) leaves Android's lock screen stuck on black, so wait until it's fully unlocked
                val settled = deviceUnlockedAndSettled()
                if (!isBreakActive && settled) {
                // Anything with a home-screen icon that isn't allowed (AllowedApps)
                if (foregroundApp != null && AllowedApps.isBlocked(localContext, foregroundApp) &&
                    !isTemporarilyUnlocked(foregroundApp)
                    ) {
                        val blockIntent = Intent(localContext, BlockingActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra("BLOCKED_APP_PACKAGE_NAME", foregroundApp)
                        }
                        startActivity(blockIntent)
                        if (BuildConfig.DEBUG) Log.d("AppMonitoringService", "Blocked app detected: $foregroundApp")

                        DistractionLog.record(localContext, foregroundApp)
                    }
                }
                delay(1000)
            }
        }

        return START_STICKY
    }

    /** Whole minutes of focus left, rounded up as the notification shows them; 0 under a minute. */
    private fun minutesLeftShown(context: Context): Int {
        val left = sessionTimeLeft(context)
        return if (left < 60_000L) 0 else ((left + 59_999L) / 60_000L).toInt()
    }

    /** "Back to focus" on the notification during a pause. */
    private fun endBreakAction(): NotificationCompat.Action {
        val intent = PendingIntent.getService(
            this, 12,
            Intent(this, AppMonitoringService::class.java).setAction(ACTION_END_BREAK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_tapodoro, getString(R.string.pause_end_now), intent).build()
    }

    private fun notificationManager() =
        getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

    private fun buildNotification(endAt: Long): android.app.Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_active))
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        notifiedMinutes = minutesLeftShown(this)
        notifiedLabel = RoundLabels.ofCurrentRound(this)
        val breakEnd = breakEndAt(this)
        // "Study · Round 2 of 4"; just the title without the cycle
        fun withRound(title: String) =
            if (FocusCycle.isEnabled(this) && endAt > 0) getString(R.string.title_with_detail, title, FocusCycle.progressLabel(this)) else title
        if (breakEnd > 0) {
            // During a pause the pill counts down to when blocking resumes
            builder.setContentTitle(withRound(getString(R.string.status_paused)))
                .setContentText(getString(R.string.notif_focus_resumes, formatClockTime(this, breakEnd)))
                .setWhen(breakEnd)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .addAction(endBreakAction())
            requestLiveUpdate(builder)
        } else if (endAt > 0) {
            // One line, updated each minute: "Writing · Round 2 of 4 · 12 min", then
            // "Less than 1 minute" for the last minute. The round's label replaces "Focusing"
            val minutes = notifiedMinutes
            val title = if (minutes == 0) getString(R.string.notif_less_than_a_minute)
                else getString(R.string.title_with_detail,
                    withRound(RoundLabels.ofCurrentRound(this) ?: getString(R.string.status_focusing)),
                    getString(R.string.duration_minutes, minutes))
            builder.setContentTitle(title)
                .setShowWhen(false)
            // The status-bar chip: "12 min", "<1 min"
            if (Build.VERSION.SDK_INT >= 36) {
                builder.addExtras(android.os.Bundle().apply {
                    putCharSequence("android.shortCriticalText",
                        if (minutes == 0) getString(R.string.notif_chip_under_a_minute) else getString(R.string.duration_minutes, minutes))
                })
            }
            // Android 16+ Live Update: asks the system to promote this countdown to the
            // status-bar chip, lock screen and always-on display. The system (and the user,
            // per app) decides; if refused it stays a normal ongoing notification.
            requestLiveUpdate(builder)
        } else {
            builder.setContentText(getString(R.string.notif_blocking_on))
        }
        return builder.build()
    }

    private fun isTemporarilyUnlocked(packageName: String): Boolean {
        val expiry = temporarilyUnlockedApps[packageName] ?: return false
        if (expiry <= System.currentTimeMillis()) {
            temporarilyUnlockedApps.remove(packageName)
            return false
        }
        return true
    }

    private fun startBreak() {
        if (breakEndAt(this) > 0) return // already on a break
        Log.d("AppMonitoringService", "Break started.")

        val breakMillis = prefs.getInt(AppSettings.KEY_BREAK_MINUTES, AppSettings.DEFAULT_BREAK_MINUTES) * 60_000L
        val sessionEnd = sessionEndAt(this)
        prefs.edit {
            putLong(AppSettings.KEY_BREAK_END_AT, System.currentTimeMillis() + breakMillis)
            // A break pauses the focus clock: push the session end back by the break length
            // so the full focus time is still served afterwards
            if (sessionEnd > 0) putLong(AppSettings.KEY_SESSION_END_AT, sessionEnd + breakMillis)
        }
        runBreakTimer(breakMillis)
        SessionSurfaces.refresh(this)
    }

    /**
     * Ends the pause now. Its full length was added to the round when it began, so the
     * unused part comes off again: the round ends as if the pause had been this long.
     */
    private fun endBreakEarly() {
        val now = System.currentTimeMillis()
        val breakEnd = prefs.getLong(AppSettings.KEY_BREAK_END_AT, 0L)
        if (breakEnd <= now) return
        val unused = breakEnd - now
        val sessionEnd = sessionEndAt(this)
        breakTimer?.cancel()
        isBreakActive = false
        prefs.edit {
            remove(AppSettings.KEY_BREAK_END_AT)
            if (sessionEnd > 0) putLong(AppSettings.KEY_SESSION_END_AT, sessionEnd - unused)
        }
        Log.d("AppMonitoringService", "Break ended early.")
        refreshNotification()
        SessionSurfaces.refresh(this)
        // Block whatever is open now, without waiting for the next check
        wake.trySend(Unit)
    }

    /**
     * Unblocks for [millis]. Also used to resume a break after the service was restarted
     * mid-break; the session end was already pushed back when the break began.
     */
    private fun runBreakTimer(millis: Long) {
        breakTimer?.cancel()
        isBreakActive = true
        refreshNotification()
        breakTimer = object : CountDownTimer(millis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
            }

            override fun onFinish() {
                isBreakActive = false
                prefs.edit { remove(AppSettings.KEY_BREAK_END_AT) }
                refreshNotification()
                SessionSurfaces.refresh(this@AppMonitoringService)
                Log.d("AppMonitoringService", "Break finished.")
            }
        }.start()
    }

    private fun refreshNotification() {
    if (!isRunning) return
    try {
            notificationManager().notify(NOTIFICATION_ID, buildNotification(sessionEndAt(this)))
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        prefs.edit {
            putBoolean("monitoring_active", false)
            putLong(AppSettings.KEY_SESSION_END_AT, 0L)
            remove(AppSettings.KEY_BREAK_END_AT)
        }
        serviceScope.cancel()
        breakTimer?.cancel()
        overlay.stop()
        // Backstop for a loop pass already under way on the IO thread: clear its notification
        // once it's done, unless a new session has started meanwhile and owns the id again
        val nm = notificationManager()
        android.os.Handler(mainLooper).postDelayed({ if (!isRunning) nm.cancel(NOTIFICATION_ID) }, 1_500)
        runCatching { unregisterReceiver(wakeReceiver) }
        SessionSurfaces.refresh(this)
        Log.d("AppMonitoringService", "Service has been destroyed.")
    }

    // Some launchers kill the process when the app's task is swiped away; schedule a
    // restart so an active session survives "clear all apps"
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (prefs.getBoolean("monitoring_active", false)) {
            val restartIntent = Intent(applicationContext, AppMonitoringService::class.java)
            val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(this, RESTART_REQUEST_CODE, restartIntent, flags)
            } else {
                PendingIntent.getService(this, RESTART_REQUEST_CODE, restartIntent, flags)
            }
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 1000, pendingIntent)
            Log.d("AppMonitoringService", "Task removed — scheduled service restart.")
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent): IBinder? {
        return null
    }

    // Usage events are the reliable way to track the foreground app. queryUsageStats over a
    // short window misses apps that were already in the foreground before the session began
    // (no new stats update = invisible), which let blocked apps slip through.
    private fun isScreenOn(): Boolean =
        getSystemService(android.os.PowerManager::class.java)?.isInteractive != false

    private fun deviceUnlockedAndSettled(): Boolean {
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        val power = getSystemService(android.os.PowerManager::class.java)
        val now = android.os.SystemClock.elapsedRealtime()
        if (keyguard?.isKeyguardLocked == true || power?.isInteractive == false) {
            lockedOrJustUnlockedUntil = now + UNLOCK_SETTLE_MS
            return false
        }
        return now >= lockedOrJustUnlockedUntil
    }

    @Suppress("DEPRECATION") // MOVE_TO_FOREGROUND == ACTIVITY_RESUMED; the old name also covers pre-API-29 devices
    private fun getForegroundApp(): String? {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        // Re-read the last few seconds each time, not only events newer than the last one seen:
        // Android sometimes records an app switch a moment late, with an earlier time than events
        // already read, and skipping it left the previous app "in front" (the cover stayed up
        // over an allowed app). Events come in time order, so the newest switch still wins.
        val begin = if (lastEventTimestamp == 0L) now - INITIAL_EVENT_LOOKBACK_MS
            else lastEventTimestamp - EVENT_OVERLAP_MS
        val events = usageStatsManager.queryEvents(begin, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            // A system dialog (permission prompt, share sheet) belongs to the app behind
            // it, so a blocked app asking for a permission as it opens is still blocked
            // A screensaver (the Clock's, while charging) isn't the app being opened
            // A screen from an app with no home-screen icon (Google sign-in, a photo picker) also
            // belongs to the app that opened it, so an allowed app isn't covered while using it
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND &&
                event.packageName !in SessionCover.SYSTEM_DIALOGS &&
                event.className != DREAM_ACTIVITY &&
                AllowedApps.isOwnApp(this, event.packageName)
            ) {
                currentForegroundApp = event.packageName
            }
            if (event.timeStamp > lastEventTimestamp) {
                lastEventTimestamp = event.timeStamp
            }
        }
        return currentForegroundApp
    }
}

