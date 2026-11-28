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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import kotlinx.coroutines.delay

/**
 * Quick length picker shown after a session starts without Tapodoro's main screen
 * (NFC tag or home-screen shortcut). Blocking is already on with the default length;
 * the picker closes itself after [PICK_SECONDS], keeping that default.
 */
class SessionLengthActivity : ComponentActivity() {

    // The length the round started with (the phone's default focus length)
    private val defaultMinutes by lazy { AppSettings.defaultFocusMinutes(this) }

    companion object {
        private const val PICK_SECONDS = 10
    }

    private var chosen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                var secondsLeft by remember { mutableIntStateOf(PICK_SECONDS) }

                LaunchedEffect(Unit) {
                    while (secondsLeft > 0) {
                        delay(1_000)
                        secondsLeft--
                    }
                    choose(defaultMinutes)
                }

                AlertDialog(
                    onDismissRequest = { choose(defaultMinutes) },
                    title = { Text(stringResource(R.string.main_focus_length)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(R.string.length_picker_text, secondsLeft, defaultMinutes)
                            )
                            LinearProgressIndicator(
                                progress = { secondsLeft / PICK_SECONDS.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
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
                    },
                    confirmButton = {
                        TextButton(onClick = { choose(defaultMinutes) }) {
                            Text(stringResource(R.string.length_keep, defaultMinutes))
                        }
                    }
                )
            }
        }
    }

    private fun choose(minutes: Int) {
        if (chosen) return
        chosen = true
        // Only adjust a session that is still running and timed
        if (isSessionActive(this) && sessionEndAt(this) > 0) {
            setSessionLength(this, minutes)
            Toast.makeText(
                this, getString(R.string.toast_focus_until, formatClockTime(this, sessionEndAt(this))), Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }
}
