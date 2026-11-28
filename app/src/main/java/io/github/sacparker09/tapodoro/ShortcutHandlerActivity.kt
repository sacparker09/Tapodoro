package io.github.sacparker09.tapodoro

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity

class ShortcutHandlerActivity : ComponentActivity() {

    companion object {
        const val ACTION_START_MONITORING = "io.github.sacparker09.tapodoro.START_MONITORING"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == ACTION_START_MONITORING) {
            if (!isSessionActive(this)) {
                startTimedSession(this, AppSettings.defaultFocusMinutes(this))
                Toast.makeText(this, "Focus started.", Toast.LENGTH_SHORT).show()
                startActivity(android.content.Intent(this, SessionLengthActivity::class.java))
            } else {
                Toast.makeText(this, "A focus is already running.", Toast.LENGTH_SHORT).show()
            }
        }

        // Finish the activity immediately as it has no UI
        finish()
    }
}

