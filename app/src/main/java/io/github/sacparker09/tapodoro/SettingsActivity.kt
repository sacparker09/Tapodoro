@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.DragHandle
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
    // Do Not Disturb while a focus round runs (see FocusDnd)
    const val KEY_DND_DURING_ROUNDS = "dnd_during_rounds"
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
    // Hold lengths in seconds; shown as "30s", "1m"… (Texts.shortDuration)
    val OVERRIDE_OPTIONS = listOf(30, 60, 120, 180)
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
        val options = OVERRIDE_OPTIONS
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
                            title = { Text(stringResource(R.string.title_activity_settings)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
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
    var shiftBreaks by remember { mutableStateOf(WorkShift.isEnabled(context)) }
    var shiftPreset by remember { mutableStateOf(WorkShift.preset(context)) }
    var shiftRules by remember { mutableStateOf(WorkShift.rules(context)) }
    var breakNudge by remember { mutableStateOf(FocusRestart.isNudgeEnabled(context)) }
    var savedLabels by remember { mutableStateOf(RoundLabels.all(context)) }
    // Reordering labels by dragging
    var draggingLabel by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var labelRowHeight by remember { mutableIntStateOf(1) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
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
    // Their names under the setting, so they can be seen without opening the picker
    var overlayAppNames by remember { mutableStateOf(overlayAppNames(context)) }
    // On only once Android has given access; the choice itself is saved straight away, so it
    // takes effect even if the user doesn't come back here after allowing access
    var dndEnabled by remember { mutableStateOf(FocusDnd.isEnabled(context) && FocusDnd.hasAccess(context)) }
    fun setDnd(on: Boolean) {
        dndEnabled = on
        prefs.edit { putBoolean(AppSettings.KEY_DND_DURING_ROUNDS, on) }
        FocusDnd.sync(context)
    }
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
                Text(text = stringResource(R.string.settings_settings_are_locked_while_a),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // What can be used during a round. Changing it during a session could loosen it, so it waits
        SettingsSection(title = stringResource(R.string.settings_allowed_apps_section), padded = false) {
            ActionRow(
                icon = Icons.Default.Apps,
                label = stringResource(R.string.settings_manage_allowed_apps),
                enabled = editable,
                onClick = { context.startActivity(Intent(context, AppSelectionActivity::class.java)) }
            )
        }

        SettingsSection(title = stringResource(R.string.settings_cover_screen)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_cover_the_screen_during_a),
                caption = stringResource(R.string.settings_cover_caption),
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
                    Text(text = stringResource(R.string.settings_allowed_apps),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (overlayAppCount == 0) stringResource(R.string.settings_none_chosen)
                               else stringResource(R.string.settings_count_of_max, overlayAppCount, AppSettings.OVERLAY_MAX_APPS),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (editable) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    )
                }
                if (overlayAppCount > 0) {
                    Text(text = overlayAppNames,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (overlayAppCount == 0) {
                    Text(text = stringResource(R.string.settings_with_no_allowed_apps_only),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_pauses_during_focus)) {
            Text(text = stringResource(R.string.settings_pauses_allowed_per_focus),
                style = MaterialTheme.typography.bodyMedium
            )
            ChipScrollRow(bleed = 16.dp) {
                listOf(0, 1, 3, 5).forEach { count ->
                    val label = if (count == 0) stringResource(R.string.common_none) else count.toString()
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
                Text(text = stringResource(R.string.settings_pause_length),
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
                            label = { Text(minutesText(minutes)) }
                        )
                    }
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_focus_cycle)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_focus_cycle_2),
                caption = stringResource(R.string.settings_focus_cycle_caption, longBreakEvery),
                checked = cycleEnabled,
                enabled = editable,
                onCheckedChange = {
                    cycleEnabled = it
                    prefs.edit { putBoolean(AppSettings.KEY_CYCLE_ENABLED, it) }
                }
            )
            SettingsSwitchRow(
            label = stringResource(R.string.settings_nudge_before_a_break_ends),
                caption = stringResource(R.string.settings_two_short_buzzes_a_minute),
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
                    title = stringResource(R.string.settings_short_break),
                    options = FocusCycle.SHORT_BREAK_OPTIONS,
                    selected = shortBreak,
                    enabled = editable,
                    label = { Texts.minutes(context, it) }
                ) {
                    shortBreak = it
                    prefs.edit { putInt(AppSettings.KEY_SHORT_BREAK_MINUTES, it) }
                }
                SettingsChipRow(
                    title = stringResource(R.string.settings_long_break),
                    options = FocusCycle.LONG_BREAK_OPTIONS,
                    selected = longBreak,
                    enabled = editable,
                    label = { Texts.minutes(context, it) }
                ) {
                    longBreak = it
                    prefs.edit { putInt(AppSettings.KEY_LONG_BREAK_MINUTES, it) }
                }
                SettingsChipRow(
                    title = stringResource(R.string.settings_long_break_after_every),
                    options = FocusCycle.LONG_BREAK_EVERY_OPTIONS,
                    selected = longBreakEvery,
                    enabled = editable,
                    label = { Texts.rounds(context, it) }
                ) {
                    longBreakEvery = it
                    prefs.edit { putInt(AppSettings.KEY_LONG_BREAK_EVERY, it) }
                }
            }
        }

        // Labels never loosen blocking, so they stay editable during a session
        SettingsSection(title = stringResource(R.string.settings_round_labels)) {
            if (savedLabels.isEmpty()) {
                Text(text = stringResource(R.string.settings_no_labels_add_them_from),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Hold a row and drag it to reorder; the rows it passes slide aside to show where
            // it will land. Screen readers get Move up / Move down actions instead.
            fun moveLabel(from: Int, to: Int) {
                RoundLabels.move(context, from, to)
                savedLabels = RoundLabels.all(context)
                labelColors = RoundLabels.colors(context)
            }
            val moveUpTemplate = stringResource(R.string.settings_label_move_up)
            val moveDownTemplate = stringResource(R.string.settings_label_move_down)
            savedLabels.forEachIndexed { index, label ->
            val isDragging = draggingLabel == label
            val dragFrom = savedLabels.indexOf(draggingLabel)
            val dragTo = if (dragFrom < 0) -1
                else (dragFrom + (dragOffset / labelRowHeight).roundToInt()).coerceIn(0, savedLabels.lastIndex)
            // Rows between the dragged row's start and its drop spot make room for it
            val shift by animateFloatAsState(
                targetValue = when {
                    dragFrom < 0 || isDragging -> 0f
                    dragFrom < dragTo && index in (dragFrom + 1)..dragTo -> -labelRowHeight.toFloat()
                    dragFrom > dragTo && index in dragTo until dragFrom -> labelRowHeight.toFloat()
                    else -> 0f
                },
                label = "labelShift"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { labelRowHeight = it.height.coerceAtLeast(1) }
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffset else shift
                        shadowElevation = if (isDragging) 12f else 0f
                    }
                    .background(
                        if (isDragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                        MaterialTheme.shapes.small
                    )
                    .pointerInput(label, savedLabels) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingLabel = label
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                // Not past the first or last row
                                dragOffset = (dragOffset + amount.y).coerceIn(
                                    -index * labelRowHeight.toFloat(),
                                    (savedLabels.lastIndex - index) * labelRowHeight.toFloat()
                                )
                            },
                            onDragEnd = {
                                val to = (index + (dragOffset / labelRowHeight).roundToInt()).coerceIn(0, savedLabels.lastIndex)
                                draggingLabel = null
                                dragOffset = 0f
                                if (to != index) moveLabel(index, to)
                            },
                            onDragCancel = { draggingLabel = null; dragOffset = 0f }
                        )
                    }
                    .semantics {
                        customActions = listOfNotNull(
                            if (index > 0) CustomAccessibilityAction(String.format(moveUpTemplate, label)) { moveLabel(index, index - 1); true } else null,
                            if (index < savedLabels.lastIndex) CustomAccessibilityAction(String.format(moveDownTemplate, label)) { moveLabel(index, index + 1); true } else null
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp).size(20.dp)
                )
                    // Swatch: tap to pick the label's colour
                    val slot = labelColors[label] ?: 0
                    val colourDescription = stringResource(
                        R.string.settings_label_colour_description, label, stringResource(LabelColors.NAMES[slot])
                    )
                    IconButton(
                        onClick = { colorFor = label },
                        modifier = Modifier.semantics {
                            contentDescription = colourDescription
                        }
                    ) { LabelDot(LabelColors.of(slot), size = 22.dp) }
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { renaming = label }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_rename_named, label))
                    }
                    IconButton(onClick = {
                        RoundLabels.remove(context, label)
                        savedLabels = RoundLabels.all(context)
                        labelColors = RoundLabels.colors(context)
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.common_remove_named, label))
                    }
                }
            }
            if (savedLabels.size > 1) {
                Text(
                    text = stringResource(R.string.settings_labels_reorder_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (savedLabels.isNotEmpty()) {
            Text(
            text = stringResource(R.string.settings_labels_help),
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
                        Toast.makeText(context, R.string.settings_another_label_already_has_that, Toast.LENGTH_SHORT).show()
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
        SettingsSection(title = stringResource(R.string.settings_weekly_goal)) {
            Text(text = stringResource(R.string.settings_rounds_to_aim_for_each),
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
                    label = { Text(stringResource(R.string.settings_off)) }
                )
                AppSettings.WEEKLY_GOAL_OPTIONS.forEach { rounds ->
                    TapodoroChip(
                        selected = weeklyGoal == rounds,
                        onClick = {
                            weeklyGoal = rounds
                            prefs.edit { putInt(AppSettings.KEY_WEEKLY_GOAL, rounds) }
                        },
                        label = { Text(roundsText(rounds)) }
                    )
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_notifications)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_dnd_label),
                caption = stringResource(R.string.settings_dnd_caption),
                checked = dndEnabled,
                enabled = editable,
                onCheckedChange = { on ->
                    if (on && !FocusDnd.hasAccess(context)) {
                        prefs.edit { putBoolean(AppSettings.KEY_DND_DURING_ROUNDS, true) }
                        Toast.makeText(context, R.string.settings_dnd_access_needed, Toast.LENGTH_LONG).show()
                        runCatching {
                            context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        }
                    } else {
                        setDnd(on)
                    }
                }
            )
        }

        // Only changes how alerts sound, never loosens blocking, so it stays editable
        SettingsSection(title = stringResource(R.string.settings_alerts_section)) {
            AlertSettings()
        }

        // Rests and main breaks for a working day, set to match the user's job
        SettingsSection(title = stringResource(R.string.settings_work_shift)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_shift_breaks),
                caption = stringResource(R.string.settings_shift_breaks_caption),
                checked = shiftBreaks,
                enabled = editable,
                onCheckedChange = {
                    shiftBreaks = it
                    prefs.edit { putBoolean(WorkShift.KEY_ENABLED, it) }
                    if (!it) WorkShift.end(context)
                }
            )
            if (shiftBreaks) {
                // A preset fills in every value below; changing one makes the rules Custom
                Text(stringResource(R.string.shift_rules), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                ChipScrollRow(bleed = 16.dp) {
                    WorkShift.Preset.entries.forEach { p ->
                        TapodoroChip(
                            selected = shiftPreset == p,
                            enabled = editable,
                            onClick = {
                                WorkShift.setPreset(context, p)
                                shiftPreset = p
                                shiftRules = WorkShift.rules(context)
                            },
                            label = { Text(stringResource(p.nameRes)) }
                        )
                    }
                }
                fun change(update: (ShiftRules) -> ShiftRules) {
                    WorkShift.setCustom(context, update)
                    shiftPreset = WorkShift.Preset.CUSTOM
                    shiftRules = WorkShift.rules(context)
                }
                fun lengthLabel(minutes: Int) = if (minutes == 0) context.getString(R.string.settings_off) else Texts.minutes(context, minutes)
                val meal1 = shiftRules.meals.getOrNull(0)
                val meal2 = shiftRules.meals.getOrNull(1)
                SettingsChipRow(
                    title = stringResource(R.string.shift_rest_length),
                    options = WorkShift.REST_LENGTH_OPTIONS,
                    selected = shiftRules.restMinutes,
                    enabled = editable,
                    label = ::lengthLabel
                ) { v -> change { it.copy(restMinutes = v) } }
                if (shiftRules.restMinutes > 0) {
                    SettingsChipRow(
                        title = stringResource(R.string.shift_rest_every),
                        options = WorkShift.REST_EVERY_OPTIONS,
                        selected = shiftRules.restEvery,
                        enabled = editable,
                        // When the rests fall, not the stretch length: "every 4 h" is hours 2, 6, 10
                        label = { every ->
                            val hours = (0..2).map { i -> ShiftRules(1, every, emptyList()).restMidpoint(i) }
                                .joinToString(", ") { formatHours(it) }
                            context.getString(R.string.shift_every_hours, hours)
                        }
                    ) { v -> change { it.copy(restEvery = v) } }
                }
                SettingsChipRow(
                    title = stringResource(R.string.shift_meal1_length),
                    options = WorkShift.MEAL1_LENGTH_OPTIONS,
                    selected = meal1?.minutes ?: 0,
                    enabled = editable,
                    label = ::lengthLabel
                ) { v -> change { r -> r.copy(meals = listOfNotNull(MealRule(v, meal1?.startBy ?: WorkShift.MEAL1_BY_OPTIONS[1]).takeIf { v > 0 }, meal2)) } }
                if (meal1 != null) {
                    SettingsChipRow(
                        title = stringResource(R.string.shift_meal_start_by),
                        options = WorkShift.MEAL1_BY_OPTIONS,
                        selected = meal1.startBy,
                        enabled = editable,
                        label = { context.getString(R.string.shift_by_hour, it / 60) }
                    ) { v -> change { r -> r.copy(meals = listOfNotNull(meal1.copy(startBy = v), meal2)) } }
                    SettingsChipRow(
                        title = stringResource(R.string.shift_meal2_length),
                        options = WorkShift.MEAL2_LENGTH_OPTIONS,
                        selected = meal2?.minutes ?: 0,
                        enabled = editable,
                        label = ::lengthLabel
                    ) { v -> change { r -> r.copy(meals = listOfNotNull(meal1, MealRule(v, meal2?.startBy ?: WorkShift.MEAL2_BY_OPTIONS[2]).takeIf { v > 0 })) } }
                    if (meal2 != null) {
                        SettingsChipRow(
                            title = stringResource(R.string.shift_meal_start_by),
                            options = WorkShift.MEAL2_BY_OPTIONS,
                            selected = meal2.startBy,
                            enabled = editable,
                            label = { context.getString(R.string.shift_by_hour, it / 60) }
                        ) { v -> change { r -> r.copy(meals = listOfNotNull(meal1, meal2.copy(startBy = v))) } }
                    }
                }
                Text(
                    stringResource(R.string.shift_rules_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Writing a tag or showing the QR code during a session could loosen it, so those wait;
        // reading a tag is always safe
        SettingsSection(title = stringResource(R.string.settings_your_key), padded = false) {
            Column {
                ActionRow(
                    icon = Icons.Default.Nfc,
                    label = stringResource(R.string.settings_write_nfc_tag),
                    enabled = editable,
                    onClick = { context.startActivity(Intent(context, NfcWriteActivity::class.java)) }
                )
                HorizontalDivider()
                ActionRow(
                    icon = Icons.Default.Info,
                    label = stringResource(R.string.settings_read_nfc_tag),
                    onClick = { context.startActivity(Intent(context, NfcReadActivity::class.java)) }
                )
                HorizontalDivider()
                ActionRow(
                    icon = Icons.Default.QrCode2,
                    label = stringResource(R.string.title_activity_qr_code),
                    enabled = editable,
                    onClick = { context.startActivity(Intent(context, QrCodeActivity::class.java)) }
                )
                HorizontalDivider()
                // Adding another phone's code waits for the session to end; that's checked there
                ActionRow(
                    icon = Icons.Default.QrCodeScanner,
                    label = stringResource(R.string.qr_read_read_qr_code),
                    subtitle = stringResource(R.string.settings_add_a_code_from_another),
                    onClick = { context.startActivity(Intent(context, QrReadActivity::class.java)) }
                )
            }
        }

        // Removing a code or making a new one only tightens, so both work during a session
        SettingsSection(title = stringResource(R.string.settings_qr_codes_this_phone_accepts)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_this_phone_s_code), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.settings_made_with_create_qr_code),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { confirmNewCode = true }) { Text(stringResource(R.string.settings_make_new)) }
            }
            joinedCodes.forEach { (key, name) ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.settings_added_from_another_phone),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val removeName = stringResource(R.string.common_remove_named, name)
                    TextButton(
                        onClick = {
                            QrCodes.remove(context, key)
                            joinedCodes = QrCodes.joined(context)
                        },
                        modifier = Modifier.semantics { contentDescription = removeName }
                    ) { Text(stringResource(R.string.settings_remove)) }
                }
            }
            if (joinedCodes.isEmpty()) {
                Text(stringResource(R.string.settings_to_share_codes_in_the),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (confirmNewCode) {
            AlertDialog(
                onDismissRequest = { confirmNewCode = false },
                title = { Text(stringResource(R.string.settings_make_a_new_code)) },
                text = {
                    Text(
                        stringResource(R.string.settings_new_code_warning)
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        QrCodes.newOwnKey(context)
                        confirmNewCode = false
                        Toast.makeText(context, R.string.settings_new_code_made_print_it, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.settings_make_new)) }
                },
                dismissButton = { TextButton(onClick = { confirmNewCode = false }) { Text(stringResource(R.string.main_cancel)) } }
            )
        }

        SettingsSection(title = stringResource(R.string.settings_strict_mode)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_strict_mode_2),
                caption = stringResource(R.string.settings_strict_mode_caption),
                checked = strictMode,
                enabled = editable,
                onCheckedChange = {
                    strictMode = it
                    prefs.edit { putBoolean(AppSettings.KEY_STRICT_MODE, it) }
                }
            )
            if (strictMode) {
                Text(text = stringResource(R.string.settings_temporary_unlock_duration),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                ChipScrollRow(bleed = 16.dp) {
                    listOf(1, 5, 10, 30).forEach { minutes ->
                        val label = shortDuration(minutes * 60)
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
                Text(text = stringResource(R.string.settings_for_maximum_friction_combine_with),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsSection(title = stringResource(R.string.settings_emergency_override)) {
            // Always available, so a lost tag never leaves someone locked out
            Text(text = stringResource(R.string.settings_a_hold_to_stop_button),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(text = stringResource(R.string.settings_hold_duration),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            ChipScrollRow(bleed = 16.dp) {
                AppSettings.OVERRIDE_OPTIONS.forEach { seconds ->
                    val label = shortDuration(seconds)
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

        SettingsSection(title = stringResource(R.string.settings_scheduled_blocking)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_start_sessions_on_a_schedule),
                caption = stringResource(R.string.settings_blocking_begins_automatically_no_tag),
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
                    label = stringResource(R.string.settings_start_time),
                    minutesOfDay = startMinutes,
                    enabled = editable,
                    onTimePicked = {
                        startMinutes = it
                        prefs.edit { putInt(AppSettings.KEY_SCHEDULE_START_MINUTES, it) }
                        rescheduleAlarms()
                    }
                )
                SettingsSwitchRow(
                    label = stringResource(R.string.settings_auto_stop),
                    caption = stringResource(R.string.settings_end_the_session_automatically),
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
                        label = stringResource(R.string.settings_stop_time),
                        minutesOfDay = stopMinutes,
                        enabled = editable,
                        onTimePicked = {
                            stopMinutes = it
                            prefs.edit { putInt(AppSettings.KEY_SCHEDULE_STOP_MINUTES, it) }
                            rescheduleAlarms()
                        }
                    )
                }
                Text(text = stringResource(R.string.settings_days),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val dayLabels = remember { Texts.narrowWeekdaysMondayFirst() }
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
                    Text(text = stringResource(R.string.settings_select_at_least_one_day),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_automation)) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_allow_automation_apps),
                caption = stringResource(R.string.settings_automation_caption),
                checked = externalAutomation,
                enabled = editable,
                onCheckedChange = {
                    externalAutomation = it
                    prefs.edit { putBoolean(AppSettings.KEY_EXTERNAL_AUTOMATION, it) }
                }
            )
        }

        SettingsSection(title = stringResource(R.string.settings_about)) {
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(text = stringResource(R.string.settings_privacy_everything_stays_on_this),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    // A browser may be missing or blocked during a session; the policy is also on the website
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.sparkinn.com/privacy"))
                        )
                    }
                },
                contentPadding = PaddingValues(0.dp)
            ) { Text(stringResource(R.string.settings_privacy_policy)) }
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
                overlayAppNames = overlayAppNames(context)
                // Access may have been given (or withdrawn) in Android's settings meanwhile
                dndEnabled = FocusDnd.isEnabled(context) && FocusDnd.hasAccess(context)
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

/**
 * Vibrate, sound, both or silent, with the tone, its volume and the vibration: one setting for
 * all alerts, or (switched on) one each for round over, break almost over and break over.
 */
@Composable
private fun ColumnScope.AlertSettings() {
    val context = LocalContext.current
    var separate by remember { mutableStateOf(Alerts.isSeparate(context)) }
    // Bumped after each change so the editors re-read what's saved
    var version by remember { mutableIntStateOf(0) }
    // Which alert the tone picker is open for (null = all alerts)
    var pickingFor by remember { mutableStateOf<Alerts.Kind?>(null) }
    val tonePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val picked = result.data?.getParcelableExtra<android.net.Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // The default is stored as "no choice", so it follows the phone's default
        Alerts.setTone(context, pickingFor, picked?.takeIf { it != Alerts.defaultTone() })
        version++
    }
    fun pickTone(kind: Alerts.Kind?, current: android.net.Uri?) {
        pickingFor = kind
        val intent = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(
                android.media.RingtoneManager.EXTRA_RINGTONE_TYPE,
                android.media.RingtoneManager.TYPE_NOTIFICATION or android.media.RingtoneManager.TYPE_ALARM
            )
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Alerts.defaultTone())
            // "Silent" is its own choice above, not a tone
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current ?: Alerts.defaultTone())
        runCatching { tonePicker.launch(intent) }
    }

    Text(
        text = stringResource(R.string.settings_alerts_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingsSwitchRow(
        label = stringResource(R.string.settings_alerts_separate),
        caption = stringResource(R.string.settings_alerts_separate_caption),
        checked = separate,
        enabled = true,
        onCheckedChange = {
            separate = it
            Alerts.setSeparate(context, it)
            version++
        }
    )
    if (!separate) {
        AlertEditor(kind = null, version = version, onPickTone = ::pickTone) { version++ }
    } else {
        Alerts.Kind.entries.forEach { kind ->
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            Text(
                text = stringResource(
                    when (kind) {
                        Alerts.Kind.ROUND_OVER -> R.string.alert_round_over
                        Alerts.Kind.BREAK_ENDING -> R.string.alert_break_ending
                        Alerts.Kind.BREAK_OVER -> R.string.alert_break_over
                    }
                ),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() }
            )
            AlertEditor(kind = kind, version = version, onPickTone = ::pickTone) { version++ }
        }
    }
}

/** One alert's (or all alerts') style, tone, volume and vibration, with a Test button. */
@Composable
private fun AlertEditor(
    kind: Alerts.Kind?,
    version: Int,
    onPickTone: (Alerts.Kind?, android.net.Uri?) -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val setting = remember(version, kind) { Alerts.setting(context, kind) }

    Text(
        text = stringResource(R.string.alert_style_title),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 8.dp)
    )
    ChipScrollRow(bleed = 16.dp) {
        Alerts.Style.entries.forEach { style ->
            TapodoroChip(
                selected = setting.style == style,
                onClick = { Alerts.setStyle(context, kind, style); onChanged() },
                label = {
                    Text(stringResource(when (style) {
                        Alerts.Style.VIBRATE -> R.string.alert_style_vibrate
                        Alerts.Style.SOUND -> R.string.alert_style_sound
                        Alerts.Style.BOTH -> R.string.alert_style_both
                        Alerts.Style.SILENT -> R.string.alert_style_silent
                    }))
                }
            )
        }
    }

    if (setting.style.sounds) {
        val toneName = remember(setting.tone) { Alerts.toneName(context, setting.tone) }
        val shownTone = when {
            setting.tone != null && toneName != null -> toneName
            toneName != null -> stringResource(R.string.alert_tone_default, toneName)
            else -> stringResource(R.string.alert_tone_default_plain)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPickTone(kind, setting.tone) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.alert_tone),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(text = shownTone, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        var volume by remember(version, kind) { mutableFloatStateOf(setting.volume) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.alert_volume),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.alert_volume_percent, (volume * 100).roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val volumeLabel = stringResource(R.string.alert_volume)
        Slider(
            value = volume,
            onValueChange = { volume = it },
            // Saved when the finger lifts, not on every step of the drag
            onValueChangeFinished = { Alerts.setVolume(context, kind, volume); onChanged() },
            steps = 9,
            modifier = Modifier.semantics { contentDescription = volumeLabel }
        )
        Text(
            text = stringResource(R.string.alert_volume_caption),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (setting.style.vibrates) {
        Text(
            text = stringResource(R.string.alert_vibration),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        ChipScrollRow(bleed = 16.dp) {
            Alerts.Buzz.entries.forEach { buzz ->
                TapodoroChip(
                    selected = setting.buzz == buzz,
                    onClick = {
                        Alerts.setBuzz(context, kind, buzz)
                        // Felt straight away, so the choice can be judged
                        vibratePattern(context, buzz.pattern)
                        onChanged()
                    },
                    label = {
                        Text(stringResource(when (buzz) {
                            Alerts.Buzz.GENTLE -> R.string.alert_buzz_gentle
                            Alerts.Buzz.FIRM -> R.string.alert_buzz_firm
                            Alerts.Buzz.LONG -> R.string.alert_buzz_long
                        }))
                    }
                )
            }
        }
    }

    if (setting.style != Alerts.Style.SILENT) {
        OutlinedButton(
            onClick = { Alerts.play(context, Alerts.setting(context, kind)) },
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Text(stringResource(R.string.alert_test))
        }
    } else {
        Text(
            text = stringResource(R.string.alert_silent_caption),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
            modifier = Modifier.padding(top = 16.dp).semantics { heading() }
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
        title = { Text(stringResource(R.string.settings_rename_label)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it.copy(text = it.text.take(RoundLabels.MAX_LENGTH)) },
                singleLine = true,
                label = { Text(stringResource(R.string.settings_name)) },
                modifier = Modifier.focusRequester(focus)
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(text) }, enabled = RoundLabels.normalize(text).isNotEmpty()) {
                Text(stringResource(R.string.settings_rename))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) } }
    )
}

/** Eight swatches; the current one has a ring. Each is named for screen readers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelColorDialog(label: String, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_colour_for, label)) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(RoundLabels.COLOR_SLOTS) { slot ->
                    val name = stringResource(LabelColors.NAMES[slot])
                    val choose = stringResource(R.string.settings_choose_colour, name)
                    val described = if (slot == current) stringResource(R.string.settings_colour_current, name) else name
                    val ring = if (slot == current) MaterialTheme.colorScheme.onSurface
                               else androidx.compose.ui.graphics.Color.Transparent
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .border(3.dp, ring, CircleShape)
                            .padding(6.dp)
                            .background(LabelColors.of(slot), CircleShape)
                            .clickable(onClickLabel = choose) { onPick(slot) }
                            .semantics { contentDescription = described }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_done)) } }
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
    // The whole row is the switch: a screen reader reads its label, caption and state together,
    // and a tap anywhere on it toggles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = onCheckedChange
            ),
        verticalAlignment = Alignment.CenterVertically,
        // Keeps a caption that wraps to the switch's edge from touching it
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TapodoroSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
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

/** Minutes into a shift as hours: "2", "1½", "4½". */
private fun formatHours(minutes: Int): String =
    (minutes / 60).toString() + if (minutes % 60 >= 30) "½" else ""

/** The apps listed on the cover, by name: "Google Maps, MapQuest". Uninstalled ones are left out. */
private fun overlayAppNames(context: Context): String {
    val pm = context.packageManager
    return AppSettings.prefs(context).getStringSet(AppSettings.KEY_OVERLAY_APPS, emptySet()).orEmpty()
        .mapNotNull { pkg -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull() }
        .sortedBy { it.lowercase() }
        .joinToString(", ")
}
