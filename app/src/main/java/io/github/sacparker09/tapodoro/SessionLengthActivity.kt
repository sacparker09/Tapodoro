package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.unit.dp
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import kotlinx.coroutines.delay

/**
 * Shown when a session starts without Tapodoro's main screen (NFC tag or home-screen
 * shortcut): "A 25-minute focus is about to start", with a "Change length" link that opens
 * the length choices. Blocking is already on; the round's clock starts when this closes,
 * on its own after [START_SECONDS] with the default length. Opening the choices stops
 * that countdown so there's time to pick.
 */
class SessionLengthActivity : ComponentActivity() {

    // The length the round started with (the phone's default focus length)
    private val defaultMinutes by lazy { AppSettings.defaultFocusMinutes(this) }

    companion object {
        private const val START_SECONDS = 10
    }

    private var chosen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                var secondsLeft by remember { mutableIntStateOf(START_SECONDS) }
                var changing by remember { mutableStateOf(false) }

                LaunchedEffect(changing) {
                    if (changing) return@LaunchedEffect
                    while (secondsLeft > 0) {
                        delay(1_000)
                        secondsLeft--
                    }
                    choose(defaultMinutes)
                }

                AlertDialog(
                    onDismissRequest = { choose(defaultMinutes) },
                    title = { Text(stringResource(R.string.length_about_to_start_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.length_about_to_start, defaultMinutes))
                            if (!changing) {
                                Text(
                                    stringResource(R.string.length_starts_in, secondsLeft),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                // Fills up like the app's other bars, gliding between the seconds
                                val filled by animateFloatAsState(
                                    targetValue = (START_SECONDS - secondsLeft) / START_SECONDS.toFloat(),
                                    animationSpec = tween(1_000, easing = LinearEasing),
                                    label = "startCountdown"
                                )
                                LinearProgressIndicator(
                                    progress = { filled },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                // Two per row: five chips don't fit across a dialog
                                AppSettings.SESSION_LENGTH_OPTIONS.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { minutes ->
                                            TapodoroChip(
                                                selected = minutes == defaultMinutes,
                                                onClick = { choose(minutes) },
                                                label = {
                                                    Text(
                                                        minutesText(minutes),
                                                        modifier = Modifier.fillMaxWidth(),
                                                        textAlign = TextAlign.Center,
                                                        style = MaterialTheme.typography.titleMedium
                                                    )
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        // Odd one out keeps the same width as the others
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            // One row: "Change length" on the left, a bold "Start now" on the right
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!changing) {
                                    TextButton(onClick = { changing = true }) {
                                        Text(stringResource(R.string.length_change))
                                    }
                                } else Spacer(Modifier.width(1.dp))
                                Button(onClick = { choose(defaultMinutes) }) {
                                    Text(stringResource(R.string.length_start_now), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    },
                    // The buttons are in the row above
                    confirmButton = {}
                )
            }
        }
    }

    // Leaving the dialog (Home, another app) starts the round as it is
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) choose(defaultMinutes)
    }

    private fun choose(minutes: Int) {
        if (chosen) return
        chosen = true
        // Only adjust a session that is still running and timed
        if (isSessionActive(this) && sessionEndAt(this) > 0) {
            // The round counts from now, not from the scan
            AppSettings.prefs(this).edit()
                .putLong(AppSettings.KEY_SESSION_STARTED_AT, System.currentTimeMillis())
                .apply()
            setSessionLength(this, minutes)
            Toast.makeText(
                this, getString(R.string.toast_focus_until, formatClockTime(this, sessionEndAt(this))), Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }
}
