package com.cj.tapblok

import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.cj.tapblok.ui.theme.BrandNavy
import com.cj.tapblok.ui.theme.BrandOrangeLight
import com.cj.tapblok.ui.theme.CenteredScrollColumn

/**
 * Shown when a timed session runs out: pick a break, after which a new session of the
 * same length starts, or don't restart. Also shows over the lock screen.
 */
class SessionEndActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        val sessionMinutes = AppSettings.prefs(this)
            .getInt(AppSettings.KEY_LAST_SESSION_MINUTES, AppSettings.DEFAULT_SESSION_MINUTES)

        setContent {
            SessionEndScreen(
                sessionMinutes = sessionMinutes,
                onBreak = ::chooseBreak,
                onNoRestart = ::finishWithoutRestart
            )
        }
    }

    private fun chooseBreak(minutes: Int) {
        FocusRestart.schedule(this, minutes)
        clearEndedNotification()
        Toast.makeText(
            this, "Lock starts again at ${formatClockTime(this, FocusRestart.restartAt(this))}.",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    private fun finishWithoutRestart() {
        FocusRestart.cancel(this)
        clearEndedNotification()
        finish()
    }

    // The "session ended" notification is redundant once the user has answered here
    private fun clearEndedNotification() {
        getSystemService(NotificationManager::class.java)?.cancel(AppMonitoringService.SESSION_ENDED_NOTIFICATION_ID)
    }
}

@Composable
private fun SessionEndScreen(sessionMinutes: Int, onBreak: (Int) -> Unit, onNoRestart: () -> Unit) {
    val context = LocalContext.current
    val appIcon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
    }
    val muted = Color(0xFFB9C3D1)

    // Scrolls at large font sizes so the break options stay reachable
    CenteredScrollColumn(modifier = Modifier.background(BrandNavy)) {
        Image(
            painter = rememberAsyncImagePainter(model = appIcon),
            contentDescription = null,
            modifier = Modifier.size(88.dp)
        )
        Spacer(Modifier.height(20.dp))
        Text("Focus time is over", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Your blocked apps are available again.",
            color = muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(40.dp))
        Text("Start lock again in", color = BrandOrangeLight, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(12.dp))
        FocusRestart.BREAK_OPTIONS.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { minutes ->
                    OutlinedButton(
                        onClick = { onBreak(minutes) },
                        border = BorderStroke(1.dp, BrandOrangeLight),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        // Rounded square rather than a pill
                        shape = RoundedCornerShape(14.dp),
                        // Narrow side padding so "min" stays on the same line for longer
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                        // Min height, not fixed: at large font sizes "min" wraps to a second line
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                    ) {
                        Text(
                            "$minutes min",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            // Centred on both lines when the label wraps
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Then a new $sessionMinutes-minute session starts, with the same three vibrations.",
            color = muted, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onNoRestart) {
            Text("Don't restart", color = BrandOrangeLight, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
