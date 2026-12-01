@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import coil.compose.rememberAsyncImagePainter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import io.github.sacparker09.tapodoro.ui.theme.ChipScrollRow
import io.github.sacparker09.tapodoro.ui.theme.LabelColors
import io.github.sacparker09.tapodoro.ui.theme.LabelDot
import androidx.compose.ui.text.withStyle
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.unit.sp
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import io.github.sacparker09.tapodoro.ui.theme.PastaPlate

import io.github.sacparker09.tapodoro.ui.theme.SugoPot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer

class MainActivity : ComponentActivity() {

    companion object {
        /** Opens with the running round's label picker showing (the cover's "Change label"). */
        const val EXTRA_CHANGE_LABEL = "io.github.sacparker09.tapodoro.CHANGE_LABEL"
    }

    // Bumped for each request to show the label picker, so a repeat request shows it again
    private val labelRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // First run: setup goes on top, and finishing it lands here
        if (savedInstanceState == null && OnboardingActivity.isNeeded(this)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
        if (savedInstanceState == null) takeLabelRequest(intent)
        setContent {
            TapodoroTheme {
                MainScreen(labelRequest = labelRequests.intValue)
            }
        }
    }

    // Already open underneath: the cover's "Change label" arrives here
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeLabelRequest(intent)
    }

    private fun takeLabelRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_CHANGE_LABEL, false) == true) {
            labelRequests.intValue++
            intent.removeExtra(EXTRA_CHANGE_LABEL)
        }
    }
}

@Composable
fun MainScreen(labelRequest: Int = 0) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsagePermission by remember { mutableStateOf(hasUsageStatsPermission(context)) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isServiceRunning by remember { mutableStateOf(isServiceRunning(context, AppMonitoringService::class.java)) }
    var blockedAppAttempts by remember { mutableStateOf(0) }
    var nfcLaunchBlocked by remember { mutableStateOf(isNfcLaunchBlocked(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(ExactAlarms.allowed(context)) }
    var showBatteryTip by remember { mutableStateOf(BatteryTip.shouldShow(context)) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val appPrefs = remember { AppSettings.prefs(context) }
    var overrideSeconds by remember { mutableStateOf(AppSettings.overrideSeconds(context)) }

    var sessionMinutes by rememberSaveable { mutableStateOf(AppSettings.defaultFocusMinutes(context)) }
    var labels by remember { mutableStateOf(RoundLabels.all(context)) }
    var selectedLabel by remember { mutableStateOf(RoundLabels.selected(context)) }
    var showAddLabel by remember { mutableStateOf(false) }
    // Relabelling the round that's running, from the round card
    var showRoundLabel by remember { mutableStateOf(false) }
    var showAddRoundLabel by remember { mutableStateOf(false) }
    // Opened from the cover's "Change label": only while a timed round runs
    LaunchedEffect(labelRequest) {
        if (labelRequest > 0 && isSessionActive(context) && sessionEndAt(context) > 0) showRoundLabel = true
    }
    // Length and label choices under the Start button, hidden behind "Update"
    var editingStart by rememberSaveable { mutableStateOf(false) }
    var endAt by remember { mutableStateOf(sessionEndAt(context)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    // Between-sessions break (next session starts at restartAt) and in-session break end
    var restartAt by remember { mutableStateOf(FocusRestart.restartAt(context)) }
    var breakEnd by remember { mutableStateOf(breakEndAt(context)) }

    val holdAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    val holdProgress = holdAnim.value
    var isHolding by remember { mutableStateOf(false) }

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasUsagePermission = hasUsageStatsPermission(context)
        canDrawOverlays = Settings.canDrawOverlays(context)
        isServiceRunning = isServiceRunning(context, AppMonitoringService::class.java)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted -> hasCameraPermission = isGranted }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    // Without POST_NOTIFICATIONS on Android 13+ the persistent "Tapodoro is Active"
    // notification never shows, leaving users with no visible running indicator
    // (First-run setup asks itself, with an explanation, so not while it's showing)
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !OnboardingActivity.isNeeded(context) &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // A household code this phone hasn't added yet, offered for adding
    var codeToAdd by remember { mutableStateOf<HouseholdCode?>(null) }

    fun refreshAfterStart() {
        isServiceRunning = true
        endAt = sessionEndAt(context)
        labels = RoundLabels.all(context)
        selectedLabel = RoundLabels.selected(context)
        restartAt = FocusRestart.restartAt(context)
        now = System.currentTimeMillis()
    }

    val qrCodeScannerLauncher = rememberLauncherForActivityResult(
        contract = ScanContract()
    ) { result ->
        when (val outcome = QrCodes.handleScan(context, result.contents, sessionMinutes)) {
            null -> Unit
            QrCodes.ScanResult.Stopped -> {
                Toast.makeText(context, R.string.main_focus_stopped, Toast.LENGTH_SHORT).show()
                isServiceRunning = false
            }
            QrCodes.ScanResult.CycleEnded -> {
                Toast.makeText(context, R.string.toast_cycle_ended, Toast.LENGTH_SHORT).show()
                restartAt = 0L
            }
            is QrCodes.ScanResult.Started -> {
                val minutes = outcome.code.settings.focusMinutes ?: sessionMinutes
                Toast.makeText(context, context.getString(R.string.main_focus_started_minutes, minutes), Toast.LENGTH_SHORT).show()
                refreshAfterStart()
            }
            is QrCodes.ScanResult.NotAdded ->
                if (outcome.sessionActive) {
                    Toast.makeText(
                        context, R.string.main_this_qr_code_isn_t,
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    codeToAdd = outcome.code
                }
            QrCodes.ScanResult.OldSharedCode -> Toast.makeText(
                context, R.string.blocking_that_qr_code_is_from,
                Toast.LENGTH_LONG
            ).show()
            QrCodes.ScanResult.NotTapodoro ->
                Toast.makeText(context, R.string.blocking_that_isn_t_a_tapodoro, Toast.LENGTH_SHORT).show()
        }
    }

    codeToAdd?.let { code ->
        AlertDialog(
            onDismissRequest = { codeToAdd = null },
            title = { Text(stringResource(R.string.main_add_this_qr_code)) },
            text = {
                Text(
                    stringResource(R.string.main_add_code_explanation) +
                        NfcTags.describe(context, code.settings)
                            .filter { it.second != null }
                            .joinToString("") { "\n• ${it.first}: ${it.second}" }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    codeToAdd = null
                    if (QrCodes.join(context, code)) {
                        NfcTags.startRound(context, code.settings, sessionMinutes)
                        Toast.makeText(context, R.string.main_code_added_focus_started, Toast.LENGTH_SHORT).show()
                        refreshAfterStart()
                    }
                }) { Text(stringResource(R.string.main_add_and_start)) }
            },
            dismissButton = {
                TextButton(onClick = { codeToAdd = null }) { Text(stringResource(R.string.main_cancel)) }
            }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsagePermission = hasUsageStatsPermission(context)
                canDrawOverlays = Settings.canDrawOverlays(context)
                isServiceRunning = isServiceRunning(context, AppMonitoringService::class.java)
                val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                // A timed session whose end passed while the service was dead is over. The
                // service ends it properly (counts the round, starts the break) when it's
                // restarted below; only without the permissions does it end here, uncounted
                if (!isServiceRunning && prefs.getBoolean("monitoring_active", false) &&
                    isSessionExpired(context) && !(hasUsagePermission && canDrawOverlays)
                ) {
                    stopMonitoringSession(context)
                }
                // If the OS killed the service mid-session (task swiped away, OEM task
                // killer), monitoring_active is still true — resume the session silently
                if (!isServiceRunning && prefs.getBoolean("monitoring_active", false) &&
                    hasUsagePermission && canDrawOverlays
                ) {
                    startMonitoringService(context)
                    isServiceRunning = true
                }
                blockedAppAttempts = prefs.getInt(AppSettings.KEY_BLOCKED_ATTEMPTS, 0)
                endAt = sessionEndAt(context)
                now = System.currentTimeMillis()
                restartAt = FocusRestart.restartAt(context)
                breakEnd = breakEndAt(context)
                nfcLaunchBlocked = isNfcLaunchBlocked(context)
                exactAlarmsAllowed = ExactAlarms.allowed(context)
                showBatteryTip = BatteryTip.shouldShow(context)
                // Labels can be removed in Settings
                labels = RoundLabels.all(context)
                selectedLabel = RoundLabels.selected(context)
                overrideSeconds = AppSettings.overrideSeconds(context)
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep the remaining time current, and notice when the service ends the session itself
    // or a break restarts it
    LaunchedEffect(isServiceRunning, restartAt > 0) {
        while (isServiceRunning || restartAt > 0) {
            delay(1_000)
            now = System.currentTimeMillis()
            endAt = sessionEndAt(context)
            breakEnd = breakEndAt(context)
            restartAt = FocusRestart.restartAt(context)
            blockedAppAttempts = appPrefs.getInt(AppSettings.KEY_BLOCKED_ATTEMPTS, 0)
            isServiceRunning = isServiceRunning(context, AppMonitoringService::class.java)
        }
    }

    // The hold fills smoothly over the override time; letting go cancels this and drains it back
    val holdView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(isHolding) {
        if (isHolding) {
            val duration = overrideSeconds * 1000L
            // A light tick each second, firmer for the last three: felt without looking
            val ticks = launch {
                while (true) {
                    delay(1_000)
                    val secondsLeft = ((1f - holdAnim.value) * overrideSeconds).roundToInt()
                    holdView.performHapticFeedback(
                        if (secondsLeft <= 3) android.view.HapticFeedbackConstants.VIRTUAL_KEY
                        else android.view.HapticFeedbackConstants.CLOCK_TICK
                    )
                }
            }
            // Continues from wherever an interrupted hold had drained back to
            val remaining = ((1f - holdAnim.value) * duration).toInt().coerceAtLeast(1)
            holdAnim.animateTo(1f, androidx.compose.animation.core.tween(remaining, easing = androidx.compose.animation.core.LinearEasing))
            ticks.cancel()
            if (isHolding) {
                holdView.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) android.view.HapticFeedbackConstants.CONFIRM
                    else android.view.HapticFeedbackConstants.LONG_PRESS
                )
                if (isServiceRunning) {
                    stopMonitoringSession(context)
                    isServiceRunning = false
                } else if (restartAt > 0) {
                    // Between sessions the same hold cancels the scheduled restart
                    FocusRestart.endCycle(context)
                    restartAt = 0L
                }
                isHolding = false
            }
        } else {
            holdAnim.animateTo(0f, androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }

    val allPermissionsGranted = hasUsagePermission && canDrawOverlays

    Surface(modifier = Modifier.fillMaxSize()) {
        if (allPermissionsGranted) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Scrolled content stops at the status bar instead of sliding under the clock
                    .statusBarsPadding()
                    // Keeps the last control clear of the gesture bar / navigation buttons
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 32.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: the app icon and the two-tone wordmark
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val headerIcon = remember {
                            runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
                        }
                        Image(
                            painter = rememberAsyncImagePainter(model = headerIcon),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp)
                        )
                        Wordmark(modifier = Modifier.weight(1f))
                        // "Break m:ss" pill during an in-session break or between sessions
                        val pillEnd = if (isServiceRunning) breakEnd else restartAt
                        // An ended break keeps its pill, counting on below zero until the next round
                        if (pillEnd > now || (!isServiceRunning && restartAt > 0)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isServiceRunning) R.string.main_pill_paused else R.string.main_pill_break,
                                        formatBreakCountdown(pillEnd - now)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Status card: tomato-coloured and raised while a round runs, plain otherwise
                val roundCard = isServiceRunning
                val cardMuted = if (roundCard) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (roundCard) CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) else CardDefaults.elevatedCardColors(),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (roundCard) 6.dp else 1.dp)
                ) {
                  Column {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val onBreakBetween = !isServiceRunning && restartAt > 0
                        val cycleOn = FocusCycle.isEnabled(context)
                        // Scheduled and automation sessions are untimed and not part of a cycle
                        val inCycle = cycleOn && ((isServiceRunning && endAt > 0) || onBreakBetween)
                        // "Study · Round 2 of 4"; without the cycle just the first part
                        fun withRound(title: String) =
                            if (inCycle) context.getString(R.string.title_with_detail, title, FocusCycle.progressLabel(context)) else title
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when {
                                    isServiceRunning && breakEnd > now -> withRound(stringResource(R.string.status_paused))
                                    // The round's label replaces "Focusing": "Writing · Round 2 of 4"
                                    isServiceRunning -> withRound(
                                        (if (endAt > 0) RoundLabels.ofCurrentRound(context) else null)
                                            ?: stringResource(R.string.status_focusing)
                                    )
                                    onBreakBetween && restartAt <= now -> stringResource(R.string.break_over)
                                    onBreakBetween -> FocusRestart.breakTitle(context)
                                    else -> stringResource(R.string.status_ready)
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (onBreakBetween) {
                                Text(
                                    text = (if (restartAt <= now) stringResource(R.string.notif_break_over)
                                        else stringResource(R.string.status_focus_starts_again, formatClockTime(context, restartAt))) +
                                        (RoundLabels.describeNextRound(context)
                                            ?.let { "\n" + context.getString(R.string.status_next, it) } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cardMuted
                                )
                                // Back to the break screen, where its length can be changed
                                if (FocusRestart.canChangeBreak(context)) {
                                    Text(
                                        text = stringResource(R.string.main_change_break),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable(role = Role.Button) {
                                                context.startActivity(Intent(context, SessionEndActivity::class.java))
                                            }
                                            .padding(vertical = 4.dp)
                                    )
                                }
                            } else Text(
                                text = run {
                                    val timeLeft = if (isServiceRunning && endAt > 0) {
                                        // breakEnd/endAt keep this recomposing each second
                                        val left = if (breakEnd > now) endAt - breakEnd else endAt - now
                                        val mins = (left.coerceAtLeast(0) + 59_999) / 60_000
                                        if (breakEnd > now) {
                                            // The focus clock is paused for the break
                                            context.getString(R.string.status_left_after_pause, mins.toInt())
                                        } else {
                                            context.getString(R.string.status_ends_at, formatClockTime(context, endAt), mins.toInt())
                                        }
                                    } else null
                                    val attempts = if (isServiceRunning && blockedAppAttempts > 0) {
                                        context.resources.getQuantityString(
                                            R.plurals.status_blocked_attempts, blockedAppAttempts, blockedAppAttempts
                                        )
                                    } else null
                                    when {
                                        timeLeft != null && attempts != null -> "$timeLeft\n$attempts"
                                        timeLeft != null -> timeLeft
                                        attempts != null -> context.getString(R.string.status_attempts_this_focus, attempts)
                                        isServiceRunning -> context.getString(R.string.status_in_progress)
                                        else -> context.getString(
                                            if (cycleOn) R.string.status_pick_round else R.string.status_pick_focus
                                        )
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cardMuted
                            )
                            // A label never loosens blocking, so a running round can be relabelled
                            if (roundCard && endAt > 0) {
                                Text(
                                    text = stringResource(R.string.main_change_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable(role = Role.Button) { showRoundLabel = true }
                                        .padding(vertical = 4.dp)
                                )
                            }
                            if (showRoundLabel) {
                                RoundLabelDialog(
                                    current = RoundLabels.ofCurrentRound(context),
                                    labels = labels,
                                    onPick = { label ->
                                        RoundLabels.setCurrentRound(context, label)
                                        selectedLabel = label
                                        showRoundLabel = false
                                        now = System.currentTimeMillis()
                                    },
                                    onAdd = {
                                        showRoundLabel = false
                                        showAddRoundLabel = true
                                    },
                                    onDismiss = { showRoundLabel = false }
                                )
                            }
                            if (showAddRoundLabel) {
                                AddLabelDialog(
                                    onDismiss = { showAddRoundLabel = false },
                                    onAdd = { text ->
                                        RoundLabels.add(context, text)?.let { added ->
                                            labels = RoundLabels.all(context)
                                            RoundLabels.setCurrentRound(context, added)
                                            selectedLabel = added
                                            now = System.currentTimeMillis()
                                        }
                                        showAddRoundLabel = false
                                    }
                                )
                            }
                        }
                        // Sugo pot: one level of sauce per finished round in this cycle
                        val potOutline = cardMuted
                        when {
                            // The long break: dinner
                            onBreakBetween && inCycle && FocusRestart.isLongBreak(context) ->
                                PastaPlate(outline = potOutline, size = 60.dp)
                            // Rounds and short breaks: the sugo pot, one level per finished round
                            inCycle -> SugoPot(
                                filled = FocusCycle.potLevel(context),
                                total = FocusCycle.longBreakEvery(context),
                                outline = potOutline,
                                size = 52.dp
                            )
                        }
                    }
                    // How much of a timed round has gone, filling along the card's bottom edge.
                    // Holds still during a pause, like the round's clock.
                    if (roundCard && endAt > 0) {
                        val startedAt = appPrefs.getLong(AppSettings.KEY_SESSION_STARTED_AT, 0L)
                        val total = (endAt - startedAt).coerceAtLeast(1L)
                        val left = if (breakEnd > now) endAt - breakEnd else endAt - now
                        LinearProgressIndicator(
                            progress = { (1f - left.toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
                            drawStopIndicator = {},
                            gapSize = 0.dp
                        )
                    }
                  }
                }

                // Under the round card: take a pause (as on the cover and block screen), or end
                // one early. Ending early only makes blocking stricter, so it's a plain tap;
                // planned breaks between rounds keep their length.
                if (isServiceRunning && breakEnd > now) {
                    OutlinedButton(
                        onClick = {
                            context.startService(
                                Intent(context, AppMonitoringService::class.java)
                                    .setAction(AppMonitoringService.ACTION_END_BREAK)
                            )
                            breakEnd = 0L
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(stringResource(R.string.pause_end_now), style = MaterialTheme.typography.labelLarge)
                    }
                } else if (isServiceRunning && pausesLeft(context) > 0) {
                    // `now` ticks each second, so the count re-reads after a pause elsewhere
                    val pauseMinutes = appPrefs.getInt(AppSettings.KEY_BREAK_MINUTES, AppSettings.DEFAULT_BREAK_MINUTES)
                    OutlinedButton(
                        onClick = {
                            if (takePause(context)) {
                                // The service sets the pause's end a moment later
                                breakEnd = System.currentTimeMillis() + pauseMinutes * 60_000L
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(
                            stringResource(R.string.blocking_pause_for, pauseMinutes, pausesLeft(context)),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                // Today's tally, streak and a week of Sugo pots. `now` changes on resume and
                // every second during a round or break, so this re-reads the stats then.
                FocusStatsCard(refresh = now)

                // Work shift: rests and meal breaks between rounds (Settings → Work shift breaks)
                if (WorkShift.isEnabled(context)) {
                    WorkShiftCard(now = now, roundRunning = isServiceRunning) {
                        isServiceRunning = isServiceRunning(context, AppMonitoringService::class.java) &&
                            FocusRestart.restartAt(context) <= System.currentTimeMillis() // a break just taken: stopping
                        restartAt = FocusRestart.restartAt(context)
                        now = System.currentTimeMillis()
                    }
                }

                // Tag scans outside the app are silently dropped while this is off
                if (nfcLaunchBlocked) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = stringResource(R.string.main_nfc_tags_can_t_open),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.main_nfc_launch_blocked),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { openNfcLaunchSettings(context) }) {
                                Text(stringResource(R.string.main_open_settings))
                            }
                        }
                    }
                }

                // Phones that put apps to sleep can stop blocking mid-round: a one-time tip
                if (showBatteryTip) BatteryTipCard { showBatteryTip = false }

                // Without exact alarms, breaks and scheduled sessions can end minutes late
                if (!exactAlarmsAllowed) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = stringResource(R.string.main_allow_alarms_reminders),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.main_alarms_explanation),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = {
                                runCatching { context.startActivity(ExactAlarms.settingsIntent(context)) }
                            }) {
                                Text(stringResource(R.string.main_open_settings))
                            }
                        }
                    }
                }

                // Primary action button — only shown when not monitoring
                if (!isServiceRunning) {
                    Button(
                        onClick = {
                            startTimedSession(context, sessionMinutes)
                            isServiceRunning = true
                            endAt = sessionEndAt(context)
                            now = System.currentTimeMillis()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(if (restartAt > 0) R.string.main_start_next_round_now else R.string.main_start_focus),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    // What the button will start, as a sentence; "Update" opens the choices
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val summarySlot = remember(selectedLabel, labels, now) {
                            selectedLabel?.let { RoundLabels.colors(context)[it] }
                        }
                        val summaryDot = summarySlot?.let { LabelColors.of(it) }
                        StartSummary(
                            minutes = sessionMinutes,
                            label = selectedLabel,
                            dotColor = summaryDot,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { editingStart = !editingStart }) {
                            Text(stringResource(if (editingStart) R.string.main_update_done else R.string.main_update))
                        }
                    }
                    if (editingStart) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = stringResource(R.string.main_focus_length),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipScrollRow {
                            AppSettings.SESSION_LENGTH_OPTIONS.forEach { minutes ->
                                TapodoroChip(
                                    selected = sessionMinutes == minutes,
                                    onClick = { sessionMinutes = minutes },
                                    label = { Text(minutesText(minutes)) }
                                )
                            }
                        }
                        Text(text = stringResource(R.string.main_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        // Optional tag for the round; it sticks for later rounds
                        ChipScrollRow {
                            fun pick(label: String?) {
                                selectedLabel = label
                                RoundLabels.select(context, label)
                            }
                            TapodoroChip(
                                selected = selectedLabel == null,
                                onClick = { pick(null) },
                                label = { Text(stringResource(R.string.main_none)) }
                            )
                            // Re-read with the labels (colours can change in Settings)
                            val labelColors = remember(labels, now) { RoundLabels.colors(context) }
                            labels.forEach { label ->
                                TapodoroChip(
                                    selected = selectedLabel == label,
                                    onClick = { pick(label) },
                                    label = { Text(label) },
                                    dotColor = labelColors[label]?.let { LabelColors.of(it) }
                                )
                            }
                            val addLabelDescription = stringResource(R.string.main_add_a_label)
                            if (labels.size < RoundLabels.MAX_LABELS) {
                                TapodoroChip(
                                    selected = false,
                                    showCheck = false,
                                    onClick = { showAddLabel = true },
                                    label = { Text(stringResource(R.string.main_add)) },
                                    modifier = Modifier.semantics { contentDescription = addLabelDescription }
                                )
                            }
                        }
                        Text(text = stringResource(R.string.main_names_the_round_and_adds),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showAddLabel) {
                        AddLabelDialog(
                            onDismiss = { showAddLabel = false },
                            onAdd = { text ->
                                RoundLabels.add(context, text)?.let { added ->
                                    labels = RoundLabels.all(context)
                                    selectedLabel = added
                                    RoundLabels.select(context, added)
                                }
                                showAddLabel = false
                            }
                        )
                    }
                }

                // Secondary actions card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        // Blocked apps, NFC tags and the QR code live in Settings
                        ActionRow(
                            icon = Icons.Default.BarChart,
                            label = stringResource(R.string.main_reports),
                            onClick = { context.startActivity(Intent(context, ReportsActivity::class.java)) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ActionRow(
                            icon = Icons.Default.QrCodeScanner,
                            label = stringResource(R.string.main_scan_qr_code),
                            onClick = {
                                if (hasCameraPermission) {
                                    qrCodeScannerLauncher.launch(ScanOptions().setOrientationLocked(true))
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ActionRow(
                            icon = Icons.Default.Tune,
                            label = stringResource(R.string.title_activity_settings),
                            subtitle = stringResource(R.string.main_allowed_apps_nfc_tags_qr),
                            onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                        )
                    }
                }


                // Emergency stop during a session; during a break between sessions the same
                // slow hold is the only way to cancel the restart (no one-tap cancel)
                val breakPending = !isServiceRunning && restartAt > 0
                if (isServiceRunning || breakPending) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(if (breakPending) R.string.main_end_the_cycle else R.string.main_emergency_override),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            // Read as part of the hold button below
                            modifier = Modifier.clearAndSetSemantics { }
                        )
                        val holdSpoken = Texts.spokenDuration(context, overrideSeconds)
                        val holdDescription = stringResource(
                            if (breakPending) R.string.main_hold_a11y_end_cycle else R.string.main_hold_a11y_force_stop, holdSpoken
                        )
                        val holdStartLabel = stringResource(R.string.main_hold_a11y_start, holdSpoken)
                        val holdCancelLabel = stringResource(R.string.main_hold_a11y_cancel)
                        val holdingState = stringResource(R.string.main_hold_a11y_holding)
                        // Sinks a little while pressed, like a physical button, and springs back
                        val pressScale by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (isHolding) 0.98f else 1f,
                            animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
                            label = "holdPress"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                // Screen readers (TalkBack's double-tap-and-hold doesn't reach a raw touch
                                // handler) and Voice Access: activating starts the same timed hold, and
                                // activating again cancels it. Touch still needs a finger held down throughout.
                                .clearAndSetSemantics {
                                    role = Role.Button
                                    contentDescription = holdDescription
                                    if (isHolding) stateDescription = holdingState
                                    onClick(label = if (isHolding) holdCancelLabel else holdStartLabel) {
                                        isHolding = !isHolding
                                        true
                                    }
                                }
                                .pointerInput(Unit) {
                                    // Held for as long as a finger stays down, wherever it slides: a tap
                                    // gesture would cancel on the slightest movement. Moves are consumed so
                                    // the page doesn't scroll out from under the finger.
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false).consume()
                                        isHolding = true
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                event.changes.forEach { it.consume() }
                                                if (event.changes.none { it.pressed }) break
                                            }
                                        } finally {
                                            isHolding = false
                                        }
                                    }
                                }
                        ) {
                            // One solid tomato background, with the orange fill sliding over it from
                            // the left; the button's rounded clip shapes both, so nothing else moves
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(holdProgress)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            val overrideLabel = shortDuration(overrideSeconds)
                            Text(
                                text = if (isHolding) {
                                    // Counts down while held: "KEEP HOLDING · 0:12"
                                    stringResource(
                                        R.string.main_hold_keep_holding,
                                        formatCountdown(((1f - holdProgress) * overrideSeconds * 1000).toLong())
                                    )
                                } else stringResource(
                                    if (breakPending) R.string.main_hold_to_end_cycle else R.string.main_hold_to_force_stop,
                                    overrideLabel
                                ),
                                modifier = Modifier.align(Alignment.Center),
                                style = MaterialTheme.typography.labelMedium,
                                // Light on the tomato track; dark once the orange fill passes under it
                                color = if (holdProgress > 0.5f) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        } else {
            // Permissions screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(text = stringResource(R.string.main_permissions_required),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = stringResource(R.string.main_tapodoro_needs_a_few_permissions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(32.dp))
                if (!hasUsagePermission) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { settingsLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    ) {
                        Text(stringResource(R.string.main_grant_usage_access))
                    }
                }
                if (!canDrawOverlays) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { settingsLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                    ) {
                        Text(stringResource(R.string.main_grant_overlay_permission))
                    }
                }
            }
        }
    }
}

/** DM Serif Display (SIL Open Font License; see NOTICE), for the wordmark only. */
private val WordmarkFont = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(R.font.dm_serif_display)
)

/**
 * "Tap" in the text colour and "odoro" in the brand orange, in the display font. Read by
 * screen readers as the one word "Tapodoro" (a heading).
 */
@Composable
private fun Wordmark(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.app_name)
    val split = if (name.startsWith("Tap")) 3 else 0
    val accent = MaterialTheme.colorScheme.primary
    Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            append(name.substring(0, split))
            withStyle(androidx.compose.ui.text.SpanStyle(color = accent)) { append(name.substring(split)) }
        },
        style = MaterialTheme.typography.headlineLarge.copy(
            fontFamily = WordmarkFont,
            fontWeight = FontWeight.Normal,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            letterSpacing = 0.sp
        ),
        maxLines = 1,
        modifier = modifier.semantics { heading() }
    )
}

/**
 * "**25-minute focus**, labeled ● Writing." under the Start button: the time in bold, and the
 * label's colour dot before its name. Built from the translated sentence, whose %1$s is the
 * time and %2$s the label, so each language keeps its own word order.
 */
@Composable
private fun StartSummary(minutes: Int, label: String?, dotColor: Color?, modifier: Modifier = Modifier) {
    val template = stringResource(if (label != null) R.string.main_start_summary_label else R.string.main_start_summary_no_label)
    val time = stringResource(R.string.main_start_summary_minutes, minutes)
    val text = androidx.compose.ui.text.buildAnnotatedString {
        var at = 0
        Regex("%(\\d)\\\$s").findAll(template).forEach { match ->
            append(template.substring(at, match.range.first))
            when (match.groupValues[1]) {
                "1" -> withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { append(time) }
                "2" -> {
                    if (dotColor != null) {
                        appendInlineContent("dot", "●")
                        append(" ")
                    }
                    append(label.orEmpty())
                }
            }
            at = match.range.last + 1
        }
        append(template.substring(at))
    }
    val dot = dotColor?.let { color ->
        mapOf(
            "dot" to androidx.compose.foundation.text.InlineTextContent(
                androidx.compose.ui.text.Placeholder(
                    width = 10.sp, height = 10.sp,
                    placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.Center
                )
            ) { LabelDot(color = color) }
        )
    }.orEmpty()
    Text(
        text = text,
        inlineContent = dot,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
internal fun ActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary
                   else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) Color.Unspecified
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = if (enabled) 1f else 0.38f
            )
        )
    }
}

/**
 * Today's finished rounds and focus time, the streak, and the last seven days as small
 * Sugo pots. Hidden until there is a finished round in the last week. A new [refresh]
 * value (the main screen's clock) makes it re-read the stats.
 */
@Composable
private fun FocusStatsCard(refresh: Long) {
    val context = LocalContext.current
    // Re-read when [refresh] changes (Compose skips a call whose parameters are unread)
    val week = remember(refresh) { FocusStats.lastDays(context) }
    val goal = remember(refresh) { AppSettings.weeklyGoal(context) }
    // Shown once there's a round this week, or a goal to work towards
    if (week.none { it.rounds > 0 } && goal == 0) return
    val today = week.last()
    val streak = remember(refresh) { FocusStats.streak(context) }
    val byLabel = remember(refresh) { FocusStats.todayByLabel(context) }
    val labelColors = remember(refresh) { RoundLabels.colors(context) }
    val weekRounds = remember(refresh) { FocusStats.thisWeekRounds(context) }
    val blocked = remember(refresh) { FocusStats.blockedToday(context) }
    val perPot = FocusCycle.longBreakEvery(context)
    val outline = MaterialTheme.colorScheme.onSurfaceVariant

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.main_today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(
                        text = if (today.rounds == 0) stringResource(R.string.today_no_rounds_yet)
                               else listOfNotNull(
                                   roundsText(today.rounds),
                                   stringResource(R.string.today_focused, FocusStats.formatMinutes(context, today.minutes)),
                                   if (blocked > 0) pluralStringResource(R.plurals.today_blocked, blocked, blocked) else null
                               ).joinToString(stringResource(R.string.list_separator)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // Where the time went: "● Homework 50 min  ● Study 25 min"
                    if (byLabel.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            byLabel.forEach { (label, minutes) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Labels from tags or codes that aren't in the list have no colour
                                    labelColors[label]?.let { LabelDot(LabelColors.of(it), size = 8.dp) }
                                    Text(
                                        stringResource(R.string.label_and_time, label, FocusStats.formatMinutes(context, minutes)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (streak > 0) {
                    // "7 days in a row" as one item for screen readers
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.semantics(mergeDescendants = true) { }) {
                        Text(
                            "$streak",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            pluralStringResource(R.plurals.today_days_in_a_row, streak),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (goal > 0) WeeklyGoalRow(weekRounds, goal)
            // One pot per day; a full pot is a full cycle's worth of rounds
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                week.forEach { day ->
                    val isToday = day === today
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = context.getString(
                                R.string.label_and_time,
                                if (isToday) context.getString(R.string.main_today) else day.longLabel,
                                Texts.rounds(context, day.rounds)
                            )
                        }
                    ) {
                        SugoPot(
                            filled = minOf(day.rounds, perPot),
                            total = perPot,
                            outline = if (isToday) MaterialTheme.colorScheme.primary else outline,
                            size = 32.dp,
                            // Seven simmering pots would be too busy
                            animated = false
                        )
                        Text(
                            day.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else outline
                        )
                    }
                }
            }
        }
    }
}

/** "This week: 6 of 10 rounds" with a bar; celebrates once the goal is reached. */
@Composable
internal fun WeeklyGoalRow(rounds: Int, goal: Int) {
    val reached = rounds >= goal
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (reached) R.string.goal_reached else R.string.goal_this_week),
                style = MaterialTheme.typography.labelLarge,
                color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.goal_progress, rounds, goal),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { (rounds.toFloat() / goal).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {}
        )
    }
}

/** Asks for a new round label; the text is trimmed and capped at RoundLabels.MAX_LENGTH. */
/** Picks the label for the round that's running: None, the saved labels, or a new one. */
@Composable
private fun RoundLabelDialog(
    current: String?,
    labels: List<String>,
    onPick: (String?) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = remember(labels) { RoundLabels.colors(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.main_round_label_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.main_round_label_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TapodoroChip(
                        selected = current == null,
                        onClick = { onPick(null) },
                        label = { Text(stringResource(R.string.main_none)) }
                    )
                    labels.forEach { label ->
                        TapodoroChip(
                            selected = current == label,
                            onClick = { onPick(label) },
                            label = { Text(label) },
                            dotColor = colors[label]?.let { LabelColors.of(it) }
                        )
                    }
                    if (labels.size < RoundLabels.MAX_LABELS) {
                        val addDescription = stringResource(R.string.main_add_a_label)
                        TapodoroChip(
                            selected = false,
                            showCheck = false,
                            onClick = onAdd,
                            label = { Text(stringResource(R.string.main_add)) },
                            modifier = Modifier.semantics { contentDescription = addDescription }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_update_done)) }
        }
    )
}

@Composable
private fun AddLabelDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val canAdd = RoundLabels.normalize(text).isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.main_new_label)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= RoundLabels.MAX_LENGTH) text = it },
                label = { Text(stringResource(R.string.main_label)) },
                placeholder = { Text(stringResource(R.string.main_e_g_reading)) },
                singleLine = true,
                supportingText = { Text("${text.length} / ${RoundLabels.MAX_LENGTH}") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { if (canAdd) onAdd(text) })
            )
        },
        confirmButton = {
            TextButton(onClick = { onAdd(text) }, enabled = canAdd) { Text(stringResource(R.string.main_add_2)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_cancel)) }
        }
    )
}
