@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.sacparker09.tapodoro

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.HorizontalDivider
import io.github.sacparker09.tapodoro.ui.theme.ChipScrollRow
import io.github.sacparker09.tapodoro.ui.theme.TapodoroSwitch
import io.github.sacparker09.tapodoro.ui.theme.LabelColors
import io.github.sacparker09.tapodoro.ui.theme.LabelDot
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.border
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import java.util.Locale

object AppSettings {
    const val PREFS_NAME = "app_prefs"

    const val KEY_OVERRIDE_SECONDS = "override_seconds"
    const val KEY_BREAKS_ALLOWED = "breaks_allowed"
    const val KEY_BREAK_MINUTES = "break_minutes"
    // Per-session counters, reset when a session starts
    const val KEY_BREAKS_REMAINING = "breaks_remaining"
    const val KEY_BLOCKED_ATTEMPTS = "blocked_app_attempts"
    const val KEY_STRICT_MODE = "strict_mode_enabled"
    const val KEY_MONITORING_ACTIVE = "monitoring_active"
    const val KEY_UNLOCK_MINUTES = "strict_unlock_minutes"
    const val KEY_QR_TOKEN = "qr_token"
    const val KEY_EXTERNAL_AUTOMATION = "external_automation_enabled"
    const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
    const val KEY_SCHEDULE_START_MINUTES = "schedule_start_minutes"
    const val KEY_SCHEDULE_STOP_ENABLED = "schedule_stop_enabled"
    const val KEY_SCHEDULE_STOP_MINUTES = "schedule_stop_minutes"
    // Bit 0 = Monday … bit 6 = Sunday
    const val KEY_SCHEDULE_DAYS = "schedule_days"
    const val KEY_OVERLAY_ENABLED = "overlay_enabled"
    const val KEY_OVERLAY_APPS = "overlay_apps"

    // Epoch millis; 0 = untimed (scheduled or automation sessions)
    const val KEY_SESSION_STARTED_AT = "session_started_at"
    const val KEY_SESSION_END_AT = "session_end_at"
    // Length of the last timed session, reused when a break restarts focus
    const val KEY_LAST_SESSION_MINUTES = "last_session_minutes"
    // Epoch millis: when a between-sessions break ends, and when an in-session break ends
    const val KEY_RESTART_AT = "focus_restart_at"
    const val KEY_BREAK_END_AT = "break_end_at"
    // Whether the pending between-sessions break is a long one
    const val KEY_RESTART_LONG_BREAK = "focus_restart_long_break"
    // Vibrate a minute before a between-rounds break ends
    const val KEY_BREAK_NUDGE = "break_nudge"
    // Round labels (see RoundLabels): saved list, the pick for the next round, the running round's
    const val KEY_LABELS = "round_labels"
    const val KEY_SELECTED_LABEL = "round_label_selected"
    const val KEY_SESSION_LABEL = "round_label_current"
    val SESSION_LENGTH_OPTIONS = listOf(15, 25, 30, 45, 60)
    const val DEFAULT_SESSION_MINUTES = 25
    // Focus length used by plain NFC tags, the shortcut and the main screen's first pick
    const val KEY_DEFAULT_FOCUS = "default_focus_minutes"
    // Rounds per week to aim for; 0 = no goal
    const val KEY_WEEKLY_GOAL = "weekly_goal_rounds"
    val WEEKLY_GOAL_OPTIONS = listOf(5, 10, 15, 20, 30)

    fun weeklyGoal(context: Context): Int = prefs(context).getInt(KEY_WEEKLY_GOAL, 0)

    // Focus cycle (see FocusCycle)
    const val KEY_CYCLE_ENABLED = "cycle_enabled"
    const val KEY_SHORT_BREAK_MINUTES = "cycle_short_break"
    const val KEY_LONG_BREAK_MINUTES = "cycle_long_break"
    const val KEY_LONG_BREAK_EVERY = "cycle_long_break_every"
    const val KEY_ROUNDS_DONE = "rounds_done"
    // An NFC tag's break settings for the current cycle only (see FocusCycle.applyTag)
    const val KEY_TAG_SHORT_BREAK = "cycle_tag_short_break"
    const val KEY_TAG_LONG_BREAK = "cycle_tag_long_break"
    const val KEY_TAG_LONG_BREAK_EVERY = "cycle_tag_long_break_every"

    const val OVERLAY_MAX_APPS = 6
    const val OVERLAY_REAPPEAR_MS = 30_000L

    const val DEFAULT_OVERRIDE_SECONDS = 30
    // Emergency hold lengths; the override itself can't be turned off
    val OVERRIDE_OPTIONS = listOf(30 to "30s", 60 to "1m", 120 to "2m", 180 to "3m")
    const val DEFAULT_BREAKS_ALLOWED = 3
    const val DEFAULT_BREAK_MINUTES = 5
    const val DEFAULT_UNLOCK_MINUTES = 5
    const val DEFAULT_START_MINUTES = 22 * 60
    const val DEFAULT_STOP_MINUTES = 7 * 60
    const val DEFAULT_DAYS_MASK = 0b1111111

    fun prefs(context: Context): android.content.SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * The emergency hold length, always one of [OVERRIDE_OPTIONS]. Values saved by older
     * versions (90 s, 5 m, 15 m) round up to the next option, capped at the longest.
     */
    fun overrideSeconds(context: Context): Int =
        snapOverride(prefs(context).getInt(KEY_OVERRIDE_SECONDS, DEFAULT_OVERRIDE_SECONDS))

    /** The first hold option at least [saved] long, or the longest (older versions allowed more). */
    internal fun snapOverride(saved: Int): Int {
        val options = OVERRIDE_OPTIONS.map { it.first }
        return options.firstOrNull { it >= saved } ?: options.last()
    }

    /** Focus length for plain NFC tags, the shortcut, and the main screen's first pick. */
    fun defaultFocusMinutes(context: Context): Int =
        prefs(context).getInt(KEY_DEFAULT_FOCUS, DEFAULT_SESSION_MINUTES)

    fun formatMinutesOfDay(minutesOfDay: Int): String =
        String.format(Locale.US, "%02d:%02d", minutesOfDay / 60, minutesOfDay % 60)
}

class SettingsActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Settings") },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        )
                    }
                ) { padding ->
                    SettingsScreen(modifier = Modifier.padding(padding))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { AppSettings.prefs(context) }

    var isServiceActive by remember { mutableStateOf(isServiceRunning(context, AppMonitoringService::class.java)) }

    var strictMode by remember { mutableStateOf(prefs.getBoolean(AppSettings.KEY_STRICT_MODE, false)) }
    var unlockMinutes by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_UNLOCK_MINUTES, AppSettings.DEFAULT_UNLOCK_MINUTES)) }
    var overrideSeconds by remember { mutableStateOf(AppSettings.overrideSeconds(context)) }
    var breaksAllowed by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_BREAKS_ALLOWED, AppSettings.DEFAULT_BREAKS_ALLOWED)) }
    var breakMinutes by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_BREAK_MINUTES, AppSettings.DEFAULT_BREAK_MINUTES)) }
    var cycleEnabled by remember { mutableStateOf(FocusCycle.isEnabled(context)) }
    var breakNudge by remember { mutableStateOf(FocusRestart.isNudgeEnabled(context)) }
    var savedLabels by remember { mutableStateOf(RoundLabels.all(context)) }
    var labelColors by remember { mutableStateOf(RoundLabels.colors(context)) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var colorFor by remember { mutableStateOf<String?>(null) }
    var weeklyGoal by remember { mutableStateOf(AppSettings.weeklyGoal(context)) }
    var shortBreak by remember { mutableStateOf(FocusCycle.phoneShortBreak(context)) }
    var longBreak by remember { mutableStateOf(FocusCycle.phoneLongBreak(context)) }
    var longBreakEvery by remember { mutableStateOf(FocusCycle.phoneLongBreakEvery(context)) }
    var externalAutomation by remember { mutableStateOf(prefs.getBoolean(AppSettings.KEY_EXTERNAL_AUTOMATION, false)) }
    var scheduleEnabled by remember { mutableStateOf(prefs.getBoolean(AppSettings.KEY_SCHEDULE_ENABLED, false)) }
    var startMinutes by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_SCHEDULE_START_MINUTES, AppSettings.DEFAULT_START_MINUTES)) }
    var stopEnabled by remember { mutableStateOf(prefs.getBoolean(AppSettings.KEY_SCHEDULE_STOP_ENABLED, true)) }
    var stopMinutes by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_SCHEDULE_STOP_MINUTES, AppSettings.DEFAULT_STOP_MINUTES)) }
    var daysMask by remember { mutableStateOf(prefs.getInt(AppSettings.KEY_SCHEDULE_DAYS, AppSettings.DEFAULT_DAYS_MASK)) }
    var overlayEnabled by remember { mutableStateOf(prefs.getBoolean(AppSettings.KEY_OVERLAY_ENABLED, true)) }
    var overlayAppCount by remember { mutableStateOf(prefs.getStringSet(AppSettings.KEY_OVERLAY_APPS, emptySet()).orEmpty().size) }
    var joinedCodes by remember { mutableStateOf(QrCodes.joined(context)) }
    var confirmNewCode by remember { mutableStateOf(false) }

    // All inputs lock while a session runs so settings can't be loosened mid-session
    val editable = !isServiceActive

    fun rescheduleAlarms() = ScheduleManager.reschedule(context, startIfInWindow = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isServiceActive) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Settings are locked while a session is active.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Moved here from the main screen. Changing apps, writing a tag or showing the QR
        // code during a session could loosen it, so those wait; reading a tag is always safe
        SettingsSection(title = "Apps, Tags and QR Code", padded = false) {
            Column {
                ActionRow(
                    icon = Icons.Default.Apps,
                    label = "Manage Blocked Apps",
                    enabled = editable,
                    onClick = { context.startActivity(Intent(context, AppSelectionActivity::class.java)) }
                )
                HorizontalDivider()
                ActionRow(
                    icon = Icons.Default.Nfc,
                    label = "Write NFC Tag",
                    enabled = editable,
                    onClick = { context.startActivity(Intent(context, NfcWriteActivity::class.java)) }
                )
                HorizontalDivider()
                ActionRow(
                    icon = Icons.Default.Info,
                    label = "Read NFC Tag",
                    onClick = { context.startActivity(Intent(context, NfcReadActivity::class.java)) }
                )
                HorizontalDivider()
                ActionRow(
                    icon = Icons.Default.QrCode2,
                    label = "Create QR Code",
                    enabled = editable,
                    onClick = { context.startActivity(Intent(context, QrCodeActivity::class.java)) }
                )
                HorizontalDivider()
                // Adding another phone's code waits for the session to end; that's checked there
                ActionRow(
                    icon = Icons.Default.QrCodeScanner,
                    label = "Read QR Code",
                    subtitle = "Add a code from another phone in the house",
                    onClick = { context.startActivity(Intent(context, QrReadActivity::class.java)) }
                )
            }
        }

        // Removing a code or making a new one only tightens, so both work during a session
        SettingsSection(title = "QR Codes This Phone Accepts") {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("This phone's code", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Made with Create QR Code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { confirmNewCode = true }) { Text("Make new") }
            }
            joinedCodes.forEach { (key, name) ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Added from another phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            QrCodes.remove(context, key)
                            joinedCodes = QrCodes.joined(context)
                        },
                        modifier = Modifier.semantics { contentDescription = "Remove $name" }
                    ) { Text("Remove") }
                }
            }
            if (joinedCodes.isEmpty()) {
                Text(
                    "To share codes in the house, add another phone's code with Read QR Code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (confirmNewCode) {
            AlertDialog(
                onDismissRequest = { confirmNewCode = false },
                title = { Text("Make a new code?") },
                text = {
                    Text(
                        "Codes you've printed or shared from this phone stop working here. Phones " +
                            "that added them keep accepting them until they remove them."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        QrCodes.newOwnKey(context)
                        confirmNewCode = false
                        Toast.makeText(context, "New code made. Print it from Create QR Code.", Toast.LENGTH_SHORT).show()
                    }) { Text("Make new") }
                },
                dismissButton = { TextButton(onClick = { confirmNewCode = false }) { Text("Cancel") } }
            )
        }

        SettingsSection(title = "Focus Cycle") {
            SettingsSwitchRow(
                label = "Focus cycle",
                caption = "When a focus ends, a break starts by itself, then the next focus. " +
                        "After every $longBreakEvery rounds the break is a long one.",
                checked = cycleEnabled,
                enabled = editable,
                onCheckedChange = {
                    cycleEnabled = it
                    prefs.edit { putBoolean(AppSettings.KEY_CYCLE_ENABLED, it) }
                }
            )
            SettingsSwitchRow(
                label = "Nudge before a break ends",
                caption = "Two short buzzes a minute before the next round starts.",
                checked = breakNudge,
                // Only changes a reminder, never loosens blocking, so it stays editable
                enabled = true,
                onCheckedChange = {
                    breakNudge = it
                    prefs.edit { putBoolean(AppSettings.KEY_BREAK_NUDGE, it) }
                }
            )
            if (cycleEnabled) {
                SettingsChipRow(
                    title = "Short break",
                    options = FocusCycle.SHORT_BREAK_OPTIONS,
                    selected = shortBreak,
                    enabled = editable,
                    label = { "$it min" }
                ) {
                    shortBreak = it
                    prefs.edit { putInt(AppSettings.KEY_SHORT_BREAK_MINUTES, it) }
                }
                SettingsChipRow(
                    title = "Long break",
                    options = FocusCycle.LONG_BREAK_OPTIONS,
                    selected = longBreak,
                    enabled = editable,
                    label = { "$it min" }
                ) {
                    longBreak = it
                    prefs.edit { putInt(AppSettings.KEY_LONG_BREAK_MINUTES, it) }
                }
                SettingsChipRow(
                    title = "Long break after every",
                    options = FocusCycle.LONG_BREAK_EVERY_OPTIONS,
                    selected = longBreakEvery,
                    enabled = editable,
                    label = { "$it rounds" }
                ) {
                    longBreakEvery = it
                    prefs.edit { putInt(AppSettings.KEY_LONG_BREAK_EVERY, it) }
                }
            }
        }

        // Labels never loosen blocking, so they stay editable during a session
        SettingsSection(title = "Round Labels") {
            if (savedLabels.isEmpty()) {
                Text(
                    text = "No labels. Add them from the main screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            savedLabels.forEach { label ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Swatch: tap to pick the label's colour
                    val slot = labelColors[label] ?: 0
                    IconButton(
                        onClick = { colorFor = label },
                        modifier = Modifier.semantics {
                            contentDescription = "Colour of $label: ${LabelColors.NAMES[slot]}. Change"
                        }
                    ) { LabelDot(LabelColors.of(slot), size = 22.dp) }
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { renaming = label }) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename $label")
                    }
                    IconButton(onClick = {
                        RoundLabels.remove(context, label)
                        savedLabels = RoundLabels.all(context)
                        labelColors = RoundLabels.colors(context)
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove $label")
                    }
                }
            }
            if (savedLabels.isNotEmpty()) {
                Text(
                    text = "Pick a label on the main screen before a round. It names the round in the " +
                        "status and notification, and its focus time adds up on the Today card and in Reports. " +
                        "Renaming keeps its history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        renaming?.let { label ->
            RenameLabelDialog(
                label = label,
                onDismiss = { renaming = null },
                onRename = { input ->
                    if (RoundLabels.rename(context, label, input) != null) {
                        savedLabels = RoundLabels.all(context)
                        labelColors = RoundLabels.colors(context)
                        renaming = null
                    } else {
                        Toast.makeText(context, "Another label already has that name.", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
        colorFor?.let { label ->
            LabelColorDialog(
                label = label,
                current = labelColors[label] ?: 0,
                onDismiss = { colorFor = null },
                onPick = { slot ->
                    RoundLabels.setColor(context, label, slot)
                    labelColors = RoundLabels.colors(context)
                    colorFor = null
                }
            )
        }

        // A goal never loosens blocking, so it stays editable during a session
        SettingsSection(title = "Weekly Goal") {
            Text(
                text = "Rounds to aim for each week. Progress shows on the Today card and in Reports.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChipScrollRow(bleed = 16.dp) {
                TapodoroChip(
                    selected = weeklyGoal == 0,
                    onClick = {
                        weeklyGoal = 0
                        prefs.edit { putInt(AppSettings.KEY_WEEKLY_GOAL, 0) }
                    },
                    label = { Text("Off") }
                )
                AppSettings.WEEKLY_GOAL_OPTIONS.forEach { rounds ->
                    TapodoroChip(
                        selected = weeklyGoal == rounds,
                        onClick = {
                            weeklyGoal = rounds
                            prefs.edit { putInt(AppSettings.KEY_WEEKLY_GOAL, rounds) }
                        },
                        label = { Text("$rounds rounds") }
                    )
                }
            }
        }

        SettingsSection(title = "Strict Mode") {
            SettingsSwitchRow(
                label = "Strict mode",
                caption = "A session can only be stopped by scanning with Tapodoro open. " +
                        "Scanning on a block screen unlocks just that app, temporarily.",
                checked = strictMode,
                enabled = editable,
                onCheckedChange = {
                    strictMode = it
                    prefs.edit { putBoolean(AppSettings.KEY_STRICT_MODE, it) }
                }
            )
            if (strictMode) {
                Text(
                    text = "Temporary unlock duration",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                ChipScrollRow(bleed = 16.dp) {
                    listOf(1 to "1m", 5 to "5m", 10 to "10m", 30 to "30m").forEach { (minutes, label) ->
                        TapodoroChip(
                            selected = unlockMinutes == minutes,
                            enabled = editable,
                            onClick = {
                                unlockMinutes = minutes
                                prefs.edit { putInt(AppSettings.KEY_UNLOCK_MINUTES, minutes) }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Text(
                    text = "For maximum friction, combine with zero breaks and a disabled emergency override.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsSection(title = "Emergency Override") {
            // Always available, so a lost tag never leaves someone locked out
            Text(
                text = "A hold-to-stop button is always shown during a session, in case your tag is lost.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Hold duration",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            ChipScrollRow(bleed = 16.dp) {
                AppSettings.OVERRIDE_OPTIONS.forEach { (seconds, label) ->
                    TapodoroChip(
                        selected = overrideSeconds == seconds,
                        enabled = editable,
                        onClick = {
                            overrideSeconds = seconds
                            prefs.edit { putInt(AppSettings.KEY_OVERRIDE_SECONDS, seconds) }
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        SettingsSection(title = "Pauses During Focus") {
            Text(
                text = "Pauses allowed per focus",
                style = MaterialTheme.typography.bodyMedium
            )
            ChipScrollRow(bleed = 16.dp) {
                listOf(0 to "None", 1 to "1", 3 to "3", 5 to "5").forEach { (count, label) ->
                    TapodoroChip(
                        selected = breaksAllowed == count,
                        enabled = editable,
                        onClick = {
                            breaksAllowed = count
                            prefs.edit { putInt(AppSettings.KEY_BREAKS_ALLOWED, count) }
                        },
                        label = { Text(label) }
                    )
                }
            }
            if (breaksAllowed > 0) {
                Text(
                    text = "Pause length",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                ChipScrollRow(bleed = 16.dp) {
                    listOf(1, 5, 10).forEach { minutes ->
                        TapodoroChip(
                            selected = breakMinutes == minutes,
                            enabled = editable,
                            onClick = {
                                breakMinutes = minutes
                                prefs.edit { putInt(AppSettings.KEY_BREAK_MINUTES, minutes) }
                            },
                            label = { Text("$minutes min") }
                        )
                    }
                }
            }
        }

        SettingsSection(title = "Lock Screen") {
            SettingsSwitchRow(
                label = "Cover the screen during a session",
                caption = "A full-screen countdown covers everything except your allowed apps, " +
                        "Tapodoro, calls and the camera. The – button lifts it for 30 seconds.",
                checked = overlayEnabled,
                enabled = editable,
                onCheckedChange = {
                    overlayEnabled = it
                    prefs.edit { putBoolean(AppSettings.KEY_OVERLAY_ENABLED, it) }
                }
            )
            if (overlayEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = editable) {
                            context.startActivity(Intent(context, OverlayAppsActivity::class.java))
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Allowed apps",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (overlayAppCount == 0) "None chosen"
                               else "$overlayAppCount/${AppSettings.OVERLAY_MAX_APPS}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (editable) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    )
                }
                if (overlayAppCount == 0) {
                    Text(
                        text = "With no allowed apps, only Tapodoro, calls and the camera can be used during a session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        SettingsSection(title = "Scheduled Blocking") {
            SettingsSwitchRow(
                label = "Start sessions on a schedule",
                caption = "Blocking begins automatically, no tag needed",
                checked = scheduleEnabled,
                enabled = editable,
                onCheckedChange = {
                    scheduleEnabled = it
                    prefs.edit { putBoolean(AppSettings.KEY_SCHEDULE_ENABLED, it) }
                    rescheduleAlarms()
                }
            )
            if (scheduleEnabled) {
                TimeRow(
                    label = "Start time",
                    minutesOfDay = startMinutes,
                    enabled = editable,
                    onTimePicked = {
                        startMinutes = it
                        prefs.edit { putInt(AppSettings.KEY_SCHEDULE_START_MINUTES, it) }
                        rescheduleAlarms()
                    }
                )
                SettingsSwitchRow(
                    label = "Auto-stop",
                    caption = "End the session automatically",
                    checked = stopEnabled,
                    enabled = editable,
                    onCheckedChange = {
                        stopEnabled = it
                        prefs.edit { putBoolean(AppSettings.KEY_SCHEDULE_STOP_ENABLED, it) }
                        rescheduleAlarms()
                    }
                )
                if (stopEnabled) {
                    TimeRow(
                        label = "Stop time",
                        minutesOfDay = stopMinutes,
                        enabled = editable,
                        onTimePicked = {
                            stopMinutes = it
                            prefs.edit { putInt(AppSettings.KEY_SCHEDULE_STOP_MINUTES, it) }
                            rescheduleAlarms()
                        }
                    )
                }
                Text(
                    text = "Days",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
                    dayLabels.forEachIndexed { index, label ->
                        val bit = 1 shl index
                        TapodoroChip(
                            selected = daysMask and bit != 0,
                            showCheck = false,
                            enabled = editable,
                            onClick = {
                                daysMask = daysMask xor bit
                                prefs.edit { putInt(AppSettings.KEY_SCHEDULE_DAYS, daysMask) }
                                rescheduleAlarms()
                            },
                            label = { Text(label) }
                        )
                    }
                }
                if (daysMask == 0) {
                    Text(
                        text = "Select at least one day for the schedule to run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        SettingsSection(title = "Automation") {
            SettingsSwitchRow(
                label = "Allow automation apps",
                caption = "Tasker, MacroDroid, Samsung Routines and similar apps can start or stop " +
                        "sessions by broadcasting io.github.sacparker09.tapodoro.SCHEDULE_START or SCHEDULE_STOP",
                checked = externalAutomation,
                enabled = editable,
                onCheckedChange = {
                    externalAutomation = it
                    prefs.edit { putBoolean(AppSettings.KEY_EXTERNAL_AUTOMATION, it) }
                }
            )
        }

        SettingsSection(title = "About") {
            Text(
                text = "Tapodoro ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Privacy: everything stays on this phone. Tapodoro has no internet access and collects no data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    // A browser may be missing or blocked during a session; the policy is also on the website
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://sacparker09.github.io/Tapodoro/privacy.html"))
                        )
                    }
                },
                contentPadding = PaddingValues(0.dp)
            ) { Text("Privacy policy") }
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.fork_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.trademark_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Re-check the lock when returning to the screen (e.g. a scheduled session started)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isServiceActive = isServiceRunning(context, AppMonitoringService::class.java)
                overlayAppCount = prefs.getStringSet(AppSettings.KEY_OVERLAY_APPS, emptySet()).orEmpty().size
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsChipRow(
    title: String,
    options: List<Int>,
    selected: Int,
    enabled: Boolean,
    label: (Int) -> String,
    onSelect: (Int) -> Unit
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 8.dp)
    )
    // Swipes sideways inside the card (its 16 dp padding) instead of wrapping
    ChipScrollRow(bleed = 16.dp) {
        options.forEach { option ->
            TapodoroChip(
                selected = selected == option,
                enabled = enabled,
                onClick = { onSelect(option) },
                label = { Text(label(option)) }
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    // Rows that span the card's width bring their own padding
    padded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 16.dp)
        )
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = if (padded) Modifier.padding(16.dp) else Modifier,
                verticalArrangement = Arrangement.spacedBy(if (padded) 8.dp else 0.dp),
                content = content
            )
        }
    }
}

/** Rename a round label; its focus history moves with it. */
@Composable
private fun RenameLabelDialog(label: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    // The old name starts selected, so typing replaces it
    var field by remember {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(label, androidx.compose.ui.text.TextRange(0, label.length)))
    }
    val text = field.text
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename label") },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it.copy(text = it.text.take(RoundLabels.MAX_LENGTH)) },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.focusRequester(focus)
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(text) }, enabled = RoundLabels.normalize(text).isNotEmpty()) {
                Text("Rename")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Eight swatches; the current one has a ring. Each is named for screen readers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelColorDialog(label: String, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colour for $label") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(RoundLabels.COLOR_SLOTS) { slot ->
                    val ring = if (slot == current) MaterialTheme.colorScheme.onSurface
                               else androidx.compose.ui.graphics.Color.Transparent
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .border(3.dp, ring, CircleShape)
                            .padding(6.dp)
                            .background(LabelColors.of(slot), CircleShape)
                            .clickable(onClickLabel = "Choose ${LabelColors.NAMES[slot]}") { onPick(slot) }
                            .semantics {
                                contentDescription = LabelColors.NAMES[slot] + if (slot == current) ", current" else ""
                            }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    caption: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TapodoroSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun TimeRow(
    label: String,
    minutesOfDay: Int,
    enabled: Boolean,
    onTimePicked: (Int) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) {
                TimePickerDialog(
                    context,
                    { _, hour, minute -> onTimePicked(hour * 60 + minute) },
                    minutesOfDay / 60,
                    minutesOfDay % 60,
                    true
                ).show()
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = AppSettings.formatMinutesOfDay(minutesOfDay),
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
    }
}
