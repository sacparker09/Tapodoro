package io.github.sacparker09.tapodoro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * The work shift on the main screen (when "Work shift breaks" is on in Settings): start or
 * end it, how long it's run, when the next rest and meal are due, and a way to take one
 * straight away when finishing the round would make it late. [now] ticks every second.
 */
@Composable
fun WorkShiftCard(now: Long, roundRunning: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    if (!WorkShift.isActive(context)) {
        OutlinedButton(onClick = { WorkShift.start(context); onChanged() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.shift_start))
        }
        return
    }
    // Re-arms the break reminder in case Android dropped the alarm (force stop, app data)
    androidx.compose.runtime.LaunchedEffect(Unit) { ShiftReminders.schedule(context) }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.shift_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                Text(
                    FocusStats.formatMinutes(context, WorkShift.elapsedMinutes(context, now)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            // The next rest and meal, soonest first
            listOfNotNull(
                WorkShift.nextRestAround(context)?.let { it to R.string.shift_next_rest },
                WorkShift.nextMealBy(context)?.let { it to R.string.shift_next_meal }
            ).sortedBy { it.first }.forEach { (at, text) ->
                Text(stringResource(text, formatClockTime(context, at)), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            // Only when finishing this round would make the break late: no general way out
            val roundLeft = ((sessionTimeLeft(context, now) + 59_999) / 60_000).toInt()
            val dueNow = if (roundRunning && sessionEndAt(context) > 0) WorkShift.dueDuringRound(context, roundLeft, now) else null
            if (dueNow != null) {
                Button(onClick = { WorkShift.takeBreakNow(context, dueNow); onChanged() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (dueNow == WorkShift.Kind.MEAL) R.string.shift_take_meal_now else R.string.shift_take_rest_now))
                }
            }
            // Caption and End shift share a row, so the card doesn't end in a tall empty band
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.shift_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { WorkShift.end(context); onChanged() }) {
                    Text(stringResource(R.string.shift_end))
                }
            }
        }
    }
}
