package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQApp
import com.garmin.android.connectiq.IQDevice

/**
 * Talks to the Tapodoro app on a Garmin watch through Garmin Connect (Connect IQ).
 *
 * Phone to watch: the same status the tile and widget show ([SessionSurfaces.status]), sent
 * whenever it changes, plus the number of blocked openings this round. The watch counts down
 * on its own from the end time, so nothing is sent each second.
 *
 * Watch to phone: "next" starts the next round during a break; "resume" ends a pause early;
 * "sync" asks for the
 * status (the watch app sends it when it opens). Messages are heard only while this app's
 * process is running: the library's binder mode, where Garmin Connect starts the app to deliver
 * a message, never received anything in testing (Garmin Connect never bound to it).
 *
 * Does nothing when Garmin Connect isn't installed.
 */
object GarminLink {

    private const val TAG = "GarminLink"
    private const val GARMIN_CONNECT = "com.garmin.android.apps.connectmobile"

    /** The watch app's id, from garmin/manifest.xml. */
    const val WATCH_APP_ID = "d31d6e75-6830-428f-98d9-c2432f9966d2"

    // Message keys, shared with garmin/source/Protocol.mc
    private const val KEY_VERSION = "v"
    private const val KEY_KIND = "k"
    private const val KEY_TITLE = "t"
    private const val KEY_UNTIL = "u"
    private const val KEY_BLOCKED = "b"
    private const val KEY_CAN_START_NEXT = "n"
    private const val KEY_CAN_RESUME = "r"
    // A timed round's start and end (epoch seconds), for the watch's progress ring
    private const val KEY_ROUND_START = "s"
    private const val KEY_ROUND_END = "e"
    private const val KEY_ACTION = "a"
    private const val ACTION_NEXT = "next"
    private const val ACTION_SYNC = "sync"
    private const val ACTION_RESUME = "resume"

    private val main = Handler(Looper.getMainLooper())
    private val watchApp = IQApp(WATCH_APP_ID)

    private var connectIQ: ConnectIQ? = null
    private var ready = false
    private var lastSent: Map<String, Any>? = null
    private lateinit var appContext: Context

    private val appListener = ConnectIQ.IQApplicationEventListener { device, _, messages, status ->
        Log.i(TAG, "From ${device.friendlyName}: $messages ($status)")
        if (status == ConnectIQ.IQMessageStatus.SUCCESS) messages.forEach(::onMessage)
    }

    private val deviceListener = ConnectIQ.IQDeviceEventListener { device, status ->
        Log.i(TAG, "Watch ${device.friendlyName}: $status")
        if (status == IQDevice.IQDeviceStatus.CONNECTED) main.post { push(appContext, force = true) }
    }

    /** Connects to Garmin Connect, if it's installed. Call once, from the Application. */
    fun start(context: Context) {
        appContext = context.applicationContext
        if (!isGarminConnectInstalled(appContext)) return
        val ciq = ConnectIQ.getInstance(appContext, ConnectIQ.IQConnectType.WIRELESS)
        connectIQ = ciq
        try {
            ciq.initialize(appContext, false, object : ConnectIQ.ConnectIQListener {
                override fun onSdkReady() {
                    ready = true
                    Log.i(TAG, "Connect IQ ready")
                    // While this app runs, messages come per watch; a watch that reconnects gets the status
                    val watches = runCatching { ciq.knownDevices }.getOrElse {
                        Log.w(TAG, "Couldn't list watches", it)
                        emptyList()
                    }
                    watches.forEach { device ->
                        Log.i(TAG, "Watch ${device.friendlyName}: ${device.status}")
                        runCatching { ciq.registerForEvents(device, deviceListener, watchApp, appListener) }
                            .onFailure { Log.w(TAG, "Couldn't listen to ${device.friendlyName}", it) }
                    }
                    push(appContext, force = true)
                }

                override fun onInitializeError(status: ConnectIQ.IQSdkErrorStatus) {
                    Log.w(TAG, "Connect IQ unavailable: $status")
                    ready = false
                }

                override fun onSdkShutDown() {
                    ready = false
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start Connect IQ", e)
        }
    }

    /** Sends the current status to connected watches, if it changed since last time. Any thread. */
    fun push(context: Context, force: Boolean = false) {
        if (connectIQ == null) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { push(context, force) }
            return
        }
        val ciq = connectIQ ?: return
        if (!ready) return
        val message = statusMessage(context)
        if (!force && message == lastSent) return
        lastSent = message
        val devices = runCatching { ciq.connectedDevices }.getOrElse {
            Log.w(TAG, "Couldn't list watches", it)
            return
        }
        Log.i(TAG, "Status ${message[KEY_KIND]} to ${devices.map { it.friendlyName }}")
        devices.forEach { device -> send(ciq, device, message) }
    }

    private fun send(ciq: ConnectIQ, device: IQDevice, message: Map<String, Any>) {
        runCatching {
            ciq.sendMessage(device, watchApp, message) { _, _, status ->
                // Not installed on that watch, or out of range: nothing to do
                Log.i(TAG, "Sent to ${device.friendlyName}: $status")
            }
        }.onFailure { Log.w(TAG, "Couldn't send to ${device.friendlyName}", it) }
    }

    private fun statusMessage(context: Context): Map<String, Any> {
        val status = SessionSurfaces.status(context)
        val kind = when (status.kind) {
            SessionSurfaces.Kind.IDLE -> "idle"
            SessionSurfaces.Kind.FOCUS -> "focus"
            SessionSurfaces.Kind.PAUSE -> "pause"
            SessionSurfaces.Kind.BREAK -> "break"
            SessionSurfaces.Kind.UNTIMED -> "untimed"
        }
        // A timed round (running or paused): how far through it is shows as a ring on the watch.
        // Older watch apps ignore keys they don't know.
        val ring = if (status.kind == SessionSurfaces.Kind.FOCUS || status.kind == SessionSurfaces.Kind.PAUSE) {
            val endAt = sessionEndAt(context)
            val startedAt = AppSettings.prefs(context).getLong(AppSettings.KEY_SESSION_STARTED_AT, 0L)
            if (endAt > 0 && startedAt in 1 until endAt) {
                mapOf(KEY_ROUND_START to (startedAt / 1000).toInt(), KEY_ROUND_END to (endAt / 1000).toInt())
            } else emptyMap()
        } else emptyMap()
        return ring + mapOf(
            KEY_VERSION to 1,
            KEY_KIND to kind,
            KEY_TITLE to status.title,
            // Seconds, which fit Monkey C's 32-bit Number until 2038
            KEY_UNTIL to (status.until / 1000).toInt(),
            KEY_BLOCKED to AppSettings.prefs(context).getInt(AppSettings.KEY_BLOCKED_ATTEMPTS, 0),
            KEY_CAN_START_NEXT to (status.kind == SessionSurfaces.Kind.BREAK),
            // A pause mid-round can end early ("Back to focus")
            KEY_CAN_RESUME to (status.kind == SessionSurfaces.Kind.PAUSE)
        )
    }

    private fun onMessage(message: Any?) {
        val action = (message as? Map<*, *>)?.get(KEY_ACTION) as? String ?: return
        main.post {
            when (action) {
                // Same rule as the alert's button: only while a break is waiting
                ACTION_NEXT -> if (FocusRestart.restartAt(appContext) > 0) FocusRestart.startNextRoundSoon(appContext)
                ACTION_SYNC -> push(appContext, force = true)
                // Ends a pause early; the round's foreground service is running, so it may be started
                ACTION_RESUME -> if (breakEndAt(appContext) > 0) runCatching {
                    appContext.startService(
                        android.content.Intent(appContext, AppMonitoringService::class.java)
                            .setAction(AppMonitoringService.ACTION_END_BREAK)
                    )
                }.onFailure { Log.w(TAG, "Couldn't end the pause", it) }
            }
        }
    }

    private fun isGarminConnectInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(GARMIN_CONNECT, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
