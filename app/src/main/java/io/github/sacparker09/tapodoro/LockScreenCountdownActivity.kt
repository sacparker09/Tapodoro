package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import io.github.sacparker09.tapodoro.ui.theme.BrandNavy
import io.github.sacparker09.tapodoro.ui.theme.BrandOrangeLight
import io.github.sacparker09.tapodoro.ui.theme.CenteredScrollColumn
import io.github.sacparker09.tapodoro.ui.theme.fixedTextSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/**
 * Session countdown shown over Android's lock screen. AppMonitoringService starts it when
 * the screen turns off during a session, so it's waiting when the phone is next woken.
 * It never unlocks anything: Unlock asks Android for the PIN/biometric, and the screen
 * closes once the phone is unlocked or the session ends.
 */
class LockScreenCountdownActivity : ComponentActivity() {

    private val unlockedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        registerReceiver(unlockedReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))

        setContent {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var endAt by remember { mutableLongStateOf(sessionEndAt(this)) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = System.currentTimeMillis()
                    endAt = sessionEndAt(this@LockScreenCountdownActivity)
                    if (!isSessionActive(this@LockScreenCountdownActivity)) finish()
                    delay(1_000)
                }
            }
            LockCountdownScreen(endAt = endAt, now = now, onUnlock = ::requestUnlock)
        }
    }

    override fun onResume() {
        super.onResume()
        // Started at screen-off; if the phone woke without locking (lock delay), get out of the way
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked != true || !isSessionActive(this)) finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(unlockedReceiver) }
    }

    private fun requestUnlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            finish()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = finish()
        })
    }
}

@androidx.compose.runtime.Composable
private fun LockCountdownScreen(endAt: Long, now: Long, onUnlock: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appIcon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
    }
    val muted = Color(0xFFB9C3D1)

    // Scrolls at large font sizes so Unlock stays reachable
    CenteredScrollColumn(modifier = Modifier.background(BrandNavy)) {
        Image(
            painter = rememberAsyncImagePainter(model = appIcon),
            contentDescription = null,
            modifier = Modifier.size(88.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lock_screen_countdown_blocking),
            color = BrandOrangeLight,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        if (endAt > 0) {
            Text(
                formatCountdown(sessionTimeLeft(context, now)),
                color = Color.White,
                // Fixed size: already huge, and would overflow the width if font-scaled
                fontSize = 120.dp.fixedTextSize(),
                lineHeight = 132.dp.fixedTextSize(),
                fontWeight = FontWeight.Light,
                maxLines = 1,
                modifier = Modifier.semantics { contentDescription = spokenCountdown(context, sessionTimeLeft(context, now)) }
            )
            Text(stringResource(R.string.status_ends_at_time, formatClockTime(context, endAt)), color = muted, fontSize = 16.sp)
        } else {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.lock_screen_countdown_focusing), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
        }
        Spacer(Modifier.height(48.dp))
        Button(
            onClick = onUnlock,
            colors = ButtonDefaults.buttonColors(containerColor = BrandOrangeLight, contentColor = Color(0xFF2A0C02)),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(stringResource(R.string.lock_screen_countdown_unlock), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.lock_screen_countdown_unlocking_doesn_t_end_the),
            color = muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}
