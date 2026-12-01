package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import io.github.sacparker09.tapodoro.ui.theme.BrandNavy
import io.github.sacparker09.tapodoro.ui.theme.BrandOrangeLight
import io.github.sacparker09.tapodoro.ui.theme.CenteredScrollColumn
import io.github.sacparker09.tapodoro.ui.theme.PastaPlate
import io.github.sacparker09.tapodoro.ui.theme.SugoPot
import io.github.sacparker09.tapodoro.ui.theme.fixedTextSize
import kotlinx.coroutines.delay

/**
 * Shown when a timed session runs out. With the focus cycle on, the break has already
 * started: this shows it and lets the user change its length (ending the cycle takes the
 * tag, the QR code or the slow hold in the app). Otherwise
 * the user picks a break (after which the next session of the same length waits to be started)
 * or doesn't restart. Also shows over the lock screen.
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
        val cycle = FocusCycle.isEnabled(this) && FocusRestart.restartAt(this) > 0

        setContent {
            if (cycle) {
                CycleBreakScreen(
                    sessionMinutes = sessionMinutes,
                    onChangeBreak = { FocusRestart.schedule(this, it) },
                    onDone = ::finish,
                    onStartNow = ::startNextRoundNow
                )
            } else {
                SessionEndScreen(
                    sessionMinutes = sessionMinutes,
                    onBreak = ::chooseBreak,
                    onNoRestart = ::endCycle
                )
            }
        }
    }

    private fun chooseBreak(minutes: Int) {
        FocusRestart.schedule(this, minutes, longBreak = false)
        clearEndedNotification()
        Toast.makeText(
            this, getString(R.string.toast_focus_starts_again, formatClockTime(this, FocusRestart.restartAt(this))),
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    // Cutting the break short only makes blocking stricter, so it's a plain tap
    private fun startNextRoundNow() {
        FocusRestartReceiver.startNextSession(this, vibrate = false)
        Toast.makeText(
            this, getString(R.string.toast_focus_until, formatClockTime(this, sessionEndAt(this))), Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    private fun endCycle() {
        FocusRestart.endCycle(this)
        clearEndedNotification()
        finish()
    }

    // The "session ended" notification is redundant once the user has answered here
    private fun clearEndedNotification() {
        getSystemService(NotificationManager::class.java)?.cancel(AppMonitoringService.SESSION_ENDED_NOTIFICATION_ID)
    }
}

private val Muted = Color(0xFFB9C3D1)

@Composable
private fun AppIconHeader() {
    val context = LocalContext.current
    val appIcon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
    }
    Image(
        painter = rememberAsyncImagePainter(model = appIcon),
        contentDescription = null,
        modifier = Modifier.size(88.dp)
    )
    Spacer(Modifier.height(20.dp))
}

/** Rounded-square minute buttons, three to a row. */
@Composable
private fun MinuteGrid(options: List<Int>, selected: Int?, onPick: (Int) -> Unit) {
    options.chunked(3).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            row.forEach { minutes ->
                val isSelected = minutes == selected
                // "5 minutes" in full; the selected state is reported to screen readers separately
                val spokenMinutes = pluralStringResource(R.plurals.spoken_minutes, minutes, minutes)
                OutlinedButton(
                    onClick = { onPick(minutes) },
                    border = BorderStroke(if (isSelected) 3.dp else 1.dp, BrandOrangeLight),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSelected) BrandOrangeLight.copy(alpha = 0.18f) else Color.Transparent,
                        contentColor = Color.White
                    ),
                    // Rounded square rather than a pill
                    shape = RoundedCornerShape(14.dp),
                    // Narrow side padding so "min" stays on the same line for longer
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                    // Min height, not fixed: at large font sizes "min" wraps to a second line
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .semantics { contentDescription = spokenMinutes; this.selected = isSelected }
                ) {
                    Text(
                        minutesText(minutes),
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
}

@Composable
private fun CycleBreakScreen(
    sessionMinutes: Int,
    onChangeBreak: (Int) -> Unit,
    onDone: () -> Unit,
    onStartNow: () -> Unit
) {
    val context = LocalContext.current
    var restartAt by remember { mutableLongStateOf(FocusRestart.restartAt(context)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chosenMinutes by remember { mutableStateOf(FocusCycle.nextBreakMinutes(context)) }
    val longBreak = remember { FocusRestart.isLongBreak(context) }
    // A work-shift rest or meal: says so, and isn't cut short from here
    val shift = remember { FocusRestart.shiftBreak(context) }
    val every = remember { FocusCycle.longBreakEvery(context) }
    val potLevel = remember { FocusCycle.potLevel(context) }
    val distractions = remember { DistractionLog.summary(context, DistractionLog.lastRound(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            // The next round started, or the cycle ended, elsewhere. A break that ran out stays
            // here, counting on below zero until the user starts the next round. Checked before
            // it's shown: drawing a cleared (0) end time while the screen closes flashed a huge
            // negative countdown.
            val latest = FocusRestart.restartAt(context)
            if (latest == 0L) { onDone(); break }
            now = System.currentTimeMillis()
            restartAt = latest
            delay(1000)
        }
    }

    CenteredScrollColumn(modifier = Modifier.background(BrandNavy)) {
        if (longBreak) {
            // The cycle's done: the sugo goes onto the pasta
            PastaPlate(outline = Color.White, size = 128.dp, serve = true)
        } else {
            // The round that just ended pours into the pot
            SugoPot(
                filled = potLevel,
                total = every,
                outline = Color.White,
                size = 112.dp,
                fillFrom = potLevel - 1
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
        when (shift) {
            WorkShift.Kind.MEAL -> stringResource(R.string.shift_meal_title)
            WorkShift.Kind.REST -> stringResource(R.string.shift_rest_title)
            null -> stringResource(if (longBreak) R.string.end_dinner_served else R.string.end_round_complete)
        },
            color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                shift != null -> stringResource(R.string.shift_break_text, FocusRestart.shiftBreakMinutes(context))
                longBreak -> stringResource(R.string.end_long_break_text, every)
                else -> stringResource(R.string.end_short_break_text, potLevel, every)
            },
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        // A rest or meal taken mid-round has no finished round to report on
        if (shift == null) Text(distractions, color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        Text(
            (if (restartAt <= now) stringResource(R.string.break_over) else FocusRestart.breakTitle(context)).uppercase(),
            color = BrandOrangeLight, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
        )
        Text(
            formatBreakCountdown(restartAt - now),
            color = Color.White,
            // Fixed size so the digits stay on one line at any font scale
            fontSize = 72.dp.fixedTextSize(),
            fontWeight = FontWeight.Light,
            modifier = Modifier.semantics {
                contentDescription = context.getString(R.string.end_break_spoken, spokenBreakCountdown(context, restartAt - now))
            }
        )
        Text(
            if (restartAt <= now) stringResource(R.string.notif_break_over)
            else stringResource(R.string.status_focus_starts_again, formatClockTime(context, restartAt)),
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Text(
            stringResource(
                R.string.status_next,
                listOfNotNull(RoundLabels.describeNextRound(context), minutesText(sessionMinutes))
                    .joinToString(stringResource(R.string.list_separator))
            ),
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = BrandOrangeLight, contentColor = BrandNavy),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.session_end_enjoy_the_break), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        if (shift == null) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onStartNow,
                border = BorderStroke(1.dp, BrandOrangeLight),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.session_end_start_the_next_round_now), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(28.dp))
            Text(stringResource(R.string.session_end_change_break_length), color = BrandOrangeLight, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            MinuteGrid(
                options = (FocusCycle.SHORT_BREAK_OPTIONS + FocusCycle.LONG_BREAK_OPTIONS).distinct().sorted(),
                selected = chosenMinutes
            ) {
                chosenMinutes = it
                onChangeBreak(it)
                restartAt = FocusRestart.restartAt(context)
            }
            Text(stringResource(R.string.session_end_counts_from_now),
                color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(20.dp))
        // No one-tap end during a break: the tag, the QR code or the slow hold in the app
        Text(
            stringResource(R.string.session_end_how_to_end_cycle),
            color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SessionEndScreen(sessionMinutes: Int, onBreak: (Int) -> Unit, onNoRestart: () -> Unit) {
    // Scrolls at large font sizes so the break options stay reachable
    CenteredScrollColumn(modifier = Modifier.background(BrandNavy)) {
        AppIconHeader()
        Text(stringResource(R.string.session_end_focus_time_is_over), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.session_end_your_blocked_apps_are_available),
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        val context = LocalContext.current
        Text(
            remember { DistractionLog.summary(context, DistractionLog.lastRound(context)) },
            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(40.dp))
        Text(stringResource(R.string.session_end_take_a_break_then_focus), color = BrandOrangeLight, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(12.dp))
        MinuteGrid(options = FocusRestart.BREAK_OPTIONS, selected = null, onPick = onBreak)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.end_then_new_focus, sessionMinutes),
            color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onNoRestart) {
            Text(stringResource(R.string.session_end_don_t_restart), color = BrandOrangeLight, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
