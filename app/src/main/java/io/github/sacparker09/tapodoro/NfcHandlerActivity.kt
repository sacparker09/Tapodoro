package io.github.sacparker09.tapodoro

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class NfcHandlerActivity : ComponentActivity() {

    companion object {
        private const val STRICT_NOTIFICATION_ID = 2
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("NfcHandlerActivity", "Activity launched by NFC intent.")
        handleNfcIntent()
    }

    private fun handleNfcIntent() {
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action) {
            val messages = intent.getParcelableArrayExtraCompat<NdefMessage>(NfcAdapter.EXTRA_NDEF_MESSAGES)
            if (!messages.isNullOrEmpty()) {
                val tag = NfcTags.read(messages[0] as NdefMessage)
                if (tag == null) {
                    Log.w("NfcHandlerActivity", "Ignoring NFC tag that isn't a Tapodoro tag.")
                    finish()
                    return
                }

                Log.d("NfcHandlerActivity", "Valid Tapodoro NFC tag detected: $tag")
                handleValidTag(tag)
            }
        }
        // Finish the activity immediately since it has no UI
        finish()
    }

    private fun handleValidTag(tag: TagSettings) {
        // During a break between rounds the tag (like the QR code or the slow hold) is the way
        // to end the cycle; the break screen has no one-tap end
        if (!isSessionActive(this) && FocusRestart.restartAt(this) > 0) {
            val strict = AppSettings.prefs(this).getBoolean(AppSettings.KEY_STRICT_MODE, false)
            if (!strict || AppForeground.isMainVisible()) {
                FocusRestart.endCycle(this)
                Toast.makeText(this, R.string.toast_cycle_ended, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, R.string.nfc_handler_strict_open_to_end_cycle, Toast.LENGTH_LONG).show()
            }
            return
        }
        // A session the OS killed mid-way still counts as active, so the scan stops it
        // instead of starting a new one (which also reset breaks and attempt counts)
        if (!isSessionActive(this)) {
            val tagSetLength = NfcTags.startRound(this, tag)
            if (tagSetLength) {
                // The tag chose the length, so there's nothing to pick
                Toast.makeText(this, getString(R.string.main_focus_started_minutes, tag.focusMinutes), Toast.LENGTH_SHORT).show()
            } else {
                // "A 25-minute focus is about to start", with a link to change the length
                startActivity(Intent(this, SessionLengthActivity::class.java))
            }
            return
        }
        val serviceAlive = isServiceRunning(this, AppMonitoringService::class.java)

        val strictMode = AppSettings.prefs(this).getBoolean(AppSettings.KEY_STRICT_MODE, false)
        val blockedPackage = AppForeground.blockedPackage
        when {
            !strictMode -> stopSession()
            // Scanning on a block screen grants a timed unlock for that app only
            AppForeground.isBlockingVisible() && blockedPackage != null -> {
                if (!serviceAlive) startMonitoringService(this)
                grantTemporaryUnlock(blockedPackage)
            }
            // Stopping the whole session requires Tapodoro itself to be open
            AppForeground.isMainVisible() -> stopSession()
            else -> {
                // The session stays on, so bring a killed service back now
                if (!serviceAlive) startMonitoringService(this)
                Toast.makeText(this, R.string.nfc_handler_strict_mode_open_tapodoro_then, Toast.LENGTH_LONG).show()
                showStrictModeNotification()
            }
        }
    }

    private fun stopSession() {
        stopMonitoringSession(this)
        Toast.makeText(this, R.string.main_focus_stopped, Toast.LENGTH_SHORT).show()
    }

    private fun grantTemporaryUnlock(blockedPackage: String) {
        val minutes = AppSettings.prefs(this)
            .getInt(AppSettings.KEY_UNLOCK_MINUTES, AppSettings.DEFAULT_UNLOCK_MINUTES)
        val unlockIntent = Intent(this, AppMonitoringService::class.java).apply {
            action = AppMonitoringService.ACTION_UNLOCK_APP
            putExtra(AppMonitoringService.EXTRA_UNLOCK_PACKAGE, blockedPackage)
        }
        startService(unlockIntent)
        Toast.makeText(this, resources.getQuantityString(R.plurals.toast_unlocked_for, minutes, minutes), Toast.LENGTH_SHORT).show()
        // Bring the unblocked app forward; the block screen closes itself once hidden
        packageManager.getLaunchIntentForPackage(blockedPackage)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        }
    }

    // NotificationManagerCompat.notify silently drops the notification when
    // POST_NOTIFICATIONS isn't granted; the toast above still explains what to do
    @SuppressLint("MissingPermission")
    private fun showStrictModeNotification() {
        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, AppMonitoringService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tapodoro)
            .setContentTitle(getString(R.string.notif_strict_title))
            .setContentText(getString(R.string.notif_strict_text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) {
            manager.notify(STRICT_NOTIFICATION_ID, notification)
        }
    }
}
