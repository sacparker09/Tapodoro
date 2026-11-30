package io.github.sacparker09.tapodoro

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import io.github.sacparker09.tapodoro.ui.theme.sugoPotBitmap

/**
 * Home-screen widget: the cycle's sugo pot, what's happening now with a countdown that ticks
 * on its own (a Chronometer), today's rounds, and Start when nothing is running. Tapodoro
 * pushes an update whenever a round, pause or break changes ([SessionSurfaces.refresh]).
 */
class TapodoroWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
    }

    companion object {
        fun updateAll(context: Context) {
            if (!SessionSurfaces.hasWidgets(context)) return
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TapodoroWidget::class.java))
            manager.updateAppWidget(ids, views(context))
        }

        private fun views(context: Context): RemoteViews {
            val status = SessionSurfaces.status(context)
            val now = System.currentTimeMillis()
            val views = RemoteViews(context.packageName, R.layout.widget_tapodoro)

            // The pot follows the cycle; with the cycle off it shows today's rounds instead
            val every = FocusCycle.longBreakEvery(context)
            val filled = if (FocusCycle.isEnabled(context)) FocusCycle.potLevel(context)
                         else minOf(FocusStats.today(context).rounds, every)
            val px = (64 * context.resources.displayMetrics.density).toInt()
            views.setImageViewBitmap(R.id.widget_pot, sugoPotBitmap(px, filled, every, Color.White))
            views.setContentDescription(R.id.widget_pot, context.getString(R.string.sugo_description_partial, filled, every))

            views.setTextViewText(R.id.widget_title, status.title)

            if (status.until > 0) {
                // Chronometer counts down to `base` on the elapsed-time clock, then on below zero
                // for an ended break
                val base = SystemClock.elapsedRealtime() + (status.until - now)
                views.setChronometer(R.id.widget_countdown, base, null, true)
                views.setChronometerCountDown(R.id.widget_countdown, true)
                views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_countdown, View.GONE)
            }

            val today = FocusStats.today(context)
            views.setTextViewText(
                R.id.widget_today,
                if (today.rounds == 0) context.getString(R.string.widget_no_rounds_today)
                else context.getString(
                    R.string.widget_today, Texts.rounds(context, today.rounds), FocusStats.formatMinutes(context, today.minutes)
                )
            )

            // Starting is one tap; stopping still needs the app (and the tag or code)
            val idle = status.kind == SessionSurfaces.Kind.IDLE
            views.setViewVisibility(R.id.widget_start, if (idle) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.widget_start, SessionSurfaces.startIntent(context))
            views.setOnClickPendingIntent(R.id.widget_root, SessionSurfaces.openAppIntent(context))
            return views
        }
    }
}
