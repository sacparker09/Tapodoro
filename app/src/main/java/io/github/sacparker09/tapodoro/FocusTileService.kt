package io.github.sacparker09.tapodoro

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile. With nothing running, a tap starts a round (with the usual length
 * picker). During a round or break it shows what's happening and a tap opens Tapodoro:
 * stopping early still takes the tag, the code or the emergency hold.
 */
class FocusTileService : TileService() {

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            update()
            // Keeps the countdown current while the shade is open
            if (SessionSurfaces.status(this@FocusTileService).until > 0) handler.postDelayed(this, 1_000)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        handler.removeCallbacks(tick)
        tick.run()
    }

    override fun onStopListening() {
        handler.removeCallbacks(tick)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val start = SessionSurfaces.status(this).kind == SessionSurfaces.Kind.IDLE
        // A locked phone asks for the unlock first
        if (isLocked) unlockAndRun { launch(start) } else launch(start)
    }

    /** Starts a round ([start]) or opens Tapodoro, closing the shade. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launch(start: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                if (start) SessionSurfaces.startIntent(this) else SessionSurfaces.openAppIntent(this)
            )
        } else {
            val intent = if (start) {
                Intent(this, ShortcutHandlerActivity::class.java).setAction(ShortcutHandlerActivity.ACTION_START_MONITORING)
            } else {
                Intent(this, MainActivity::class.java)
            }
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun update() {
        val tile = qsTile ?: return
        val status = SessionSurfaces.status(this)
        val left = status.until - System.currentTimeMillis()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_tapodoro)
        when (status.kind) {
            SessionSurfaces.Kind.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.tile_start_focus)
                setSubtitle(tile, Texts.minutes(this, AppSettings.defaultFocusMinutes(this)))
            }
            else -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = status.title
                setSubtitle(
                    tile,
                    when {
                        status.until == 0L -> getString(R.string.tile_tap_to_open)
                        left >= 0 -> getString(R.string.tile_time_left, formatCountdown(left))
                        else -> formatBreakCountdown(left) // an ended break: "−0:12"
                    }
                )
            }
        }
        tile.contentDescription = buildString {
            append(status.title)
            // Already ends with "left" (or "over")
            if (status.until > 0) append(", ").append(spokenBreakCountdown(this@FocusTileService, left))
        }
        tile.updateTile()
    }

    private fun setSubtitle(tile: Tile, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = text
    }
}
