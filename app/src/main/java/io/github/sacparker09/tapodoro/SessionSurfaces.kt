package io.github.sacparker09.tapodoro

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import android.util.Log

/**
 * What Tapodoro is doing right now, for places outside the app: the Quick Settings tile and
 * the home-screen widget. [refresh] is called whenever a round, pause or break starts or ends.
 */
object SessionSurfaces {

    enum class Kind { IDLE, FOCUS, PAUSE, BREAK, UNTIMED }

    /**
     * [title] is "Study · Round 2 of 4", "Paused", "Short break", "Ready to focus"…;
     * [until] is when the shown countdown ends (epoch millis), or 0 for none. It's in the past
     * for a break that has ended and waits for the next round: the countdown goes negative.
     */
    data class Status(val kind: Kind, val title: String, val until: Long)

    fun status(context: Context, now: Long = System.currentTimeMillis()): Status {
        val endAt = sessionEndAt(context)
        val pauseEnd = breakEndAt(context)
        val restartAt = FocusRestart.restartAt(context)
        val cycle = FocusCycle.isEnabled(context)
        // A just-started round counts even before the service has marked itself active
        val running = isSessionActive(context) || endAt > now
        return when {
            running && pauseEnd > now -> Status(Kind.PAUSE, context.getString(R.string.status_paused), pauseEnd)
            running && endAt > now -> {
                val name = RoundLabels.ofCurrentRound(context) ?: context.getString(R.string.status_focusing)
                val title = if (cycle) context.getString(R.string.title_with_detail, name, FocusCycle.progressLabel(context)) else name
                Status(Kind.FOCUS, title, endAt)
            }
            running -> Status(Kind.UNTIMED, context.getString(R.string.status_blocking_apps), 0)
            // An ended break waits for the next round: "Break's over", counting on below zero
            restartAt > now -> Status(Kind.BREAK, FocusRestart.breakTitle(context), restartAt)
            restartAt > 0 -> Status(Kind.BREAK, context.getString(R.string.break_over), restartAt)
            else -> Status(Kind.IDLE, context.getString(R.string.status_ready), 0)
        }
    }

    /** Brings the tile and any widgets up to date. Cheap when neither is in use. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        runCatching {
            TileService.requestListeningState(app, ComponentName(app, FocusTileService::class.java))
        }.onFailure { Log.w("SessionSurfaces", "Tile refresh failed", it) }
        runCatching { TapodoroWidget.updateAll(app) }
            .onFailure { Log.w("SessionSurfaces", "Widget refresh failed", it) }
        // Do Not Disturb follows the same changes: on for rounds, off for breaks and the end
        runCatching { FocusDnd.sync(app) }
            .onFailure { Log.w("SessionSurfaces", "Do Not Disturb sync failed", it) }
        // And a Garmin watch running the Tapodoro watch app
        runCatching { GarminLink.push(app) }
            .onFailure { Log.w("SessionSurfaces", "Garmin update failed", it) }
    }

    /** Starts a round the same way the home-screen shortcut does (with the length picker). */
    fun startIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 10,
        Intent(context, ShortcutHandlerActivity::class.java)
            .setAction(ShortcutHandlerActivity.ACTION_START_MONITORING)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 11,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    internal fun hasWidgets(context: Context): Boolean =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, TapodoroWidget::class.java))
            .isNotEmpty()
}
