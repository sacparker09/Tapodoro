@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.sacparker09.tapodoro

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
import androidx.compose.foundation.gestures.detectTapGestures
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
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import io.github.sacparker09.tapodoro.ui.theme.PastaPlate

import io.github.sacparker09.tapodoro.ui.theme.SugoPot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // First run: setup goes on top, and finishing it lands here
        if (savedInstanceState == null && OnboardingActivity.isNeeded(this)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
        setContent {
            TapodoroTheme {
                MainScreen()
            }
        }
    }
}

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsagePermission by remember { mutableStateOf(hasUsageStatsPermission(context)) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isServiceRunning by remember { mutableStateOf(isServiceRunning(context, AppMonitoringService::class.java)) }
    var blockedAppAttempts by remember { mutableStateOf(0) }
    var nfcLaunchBlocked by remember { mutableStateOf(isNfcLaunchBlocked(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(ExactAlarms.allowed(context)) }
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
    var endAt by remember { mutableStateOf(sessionEndAt(context)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    // Between-sessions break (next session starts at restartAt) and in-session break end
    var restartAt by remember { mutableStateOf(FocusRestart.restartAt(context)) }
    var breakEnd by remember { mutableStateOf(breakEndAt(context)) }

    var holdProgress by remember { mutableStateOf(0f) }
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
                Toast.makeText(context, "Focus stopped.", Toast.LENGTH_SHORT).show()
                isServiceRunning = false
            }
            is QrCodes.ScanResult.Started -> {
                val minutes = outcome.code.settings.focusMinutes ?: sessionMinutes
                Toast.makeText(context, "Focus started: $minutes min.", Toast.LENGTH_SHORT).show()
                refreshAfterStart()
            }
            is QrCodes.ScanResult.NotAdded ->
                if (outcome.sessionActive) {
                    Toast.makeText(
                        context,
                        "This QR code isn't added to this phone. Codes can't be added during a session.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    codeToAdd = outcome.code
                }
            QrCodes.ScanResult.OldSharedCode -> Toast.makeText(
                context,
                "That QR code is from an older version of the app. Make a new one from Settings → Create QR Code.",
                Toast.LENGTH_LONG
            ).show()
            QrCodes.ScanResult.NotTapodoro ->
                Toast.makeText(context, "That isn't a Tapodoro QR code.", Toast.LENGTH_SHORT).show()
        }
    }

    codeToAdd?.let { code ->
        AlertDialog(
            onDismissRequest = { codeToAdd = null },
            title = { Text("Add this QR code?") },
            text = {
                Text(
                    "It's another phone's Tapodoro code. Once added, scanning it starts or stops a " +
                        "focus on this phone too." +
                        NfcTags.describe(code.settings)
                            .filterNot { it.second.startsWith("Phone") }
                            .joinToString("") { "\n• ${it.first}: ${it.second}" }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    codeToAdd = null
                    if (QrCodes.join(context, code)) {
                        NfcTags.startRound(context, code.settings, sessionMinutes)
                        Toast.makeText(context, "Code added. Focus started.", Toast.LENGTH_SHORT).show()
                        refreshAfterStart()
                    }
                }) { Text("Add and start") }
            },
            dismissButton = {
                TextButton(onClick = { codeToAdd = null }) { Text("Cancel") }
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
                // A timed session whose end passed while the service was dead is over
                if (!isServiceRunning && prefs.getBoolean("monitoring_active", false) &&
                    isSessionExpired(context)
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

    LaunchedEffect(isHolding) {
        if (isHolding) {
            val startTime = System.currentTimeMillis()
            val duration = overrideSeconds * 1000L
            while (isHolding && System.currentTimeMillis() - startTime < duration) {
                holdProgress = (System.currentTimeMillis() - startTime) / duration.toFloat()
                delay(50)
            }
            if (isHolding) {
                holdProgress = 1f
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
            holdProgress = 0f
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
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Tapodoro",
                            style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.weight(1f)
                        )
                        // "Break m:ss" pill during an in-session break or between sessions
                        val pillEnd = if (isServiceRunning) breakEnd else restartAt
                        if (pillEnd > now) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = (if (isServiceRunning) "Paused " else "Break ") + formatCountdown(pillEnd - now),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Focus rounds with real-world friction",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Status card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    color = if (isServiceRunning) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isServiceRunning) {
                                // The app icon marks blocking mode
                                val appIcon = remember {
                                    runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
                                }
                                Image(
                                    painter = rememberAsyncImagePainter(model = appIcon),
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val onBreakBetween = !isServiceRunning && restartAt > now
                        val cycleOn = FocusCycle.isEnabled(context)
                        // Scheduled and automation sessions are untimed and not part of a cycle
                        val inCycle = cycleOn && ((isServiceRunning && endAt > 0) || onBreakBetween)
                        val cycleLabel = if (inCycle) " · ${FocusCycle.progressLabel(context)}" else ""
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when {
                                    isServiceRunning && breakEnd > now -> "Paused$cycleLabel"
                                    // The round's label replaces "Focusing": "Writing · Round 2 of 4"
                                    isServiceRunning -> (if (endAt > 0) RoundLabels.ofCurrentRound(context) else null)
                                        .let { it ?: "Focusing" } + cycleLabel
                                    onBreakBetween -> FocusRestart.breakTitle(context)
                                    else -> "Ready to focus"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (onBreakBetween) {
                                Text(
                                    text = "Focus starts again at ${formatClockTime(context, restartAt)}" +
                                        (RoundLabels.describeNextRound(context)?.let { "\nNext: $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else Text(
                                text = run {
                                    val timeLeft = if (isServiceRunning && endAt > 0) {
                                        // breakEnd/endAt keep this recomposing each second
                                        val left = if (breakEnd > now) endAt - breakEnd else endAt - now
                                        val mins = (left.coerceAtLeast(0) + 59_999) / 60_000
                                        if (breakEnd > now) {
                                            // The focus clock is paused for the break
                                            "$mins min of focus left after the pause"
                                        } else {
                                            "Ends at ${formatClockTime(context, endAt)} · $mins min left"
                                        }
                                    } else null
                                    val attempts = if (isServiceRunning && blockedAppAttempts > 0) {
                                        "$blockedAppAttempts blocked attempt${if (blockedAppAttempts != 1) "s" else ""}"
                                    } else null
                                    when {
                                        timeLeft != null && attempts != null -> "$timeLeft\n$attempts"
                                        timeLeft != null -> timeLeft
                                        attempts != null -> "$attempts this focus"
                                        isServiceRunning -> "Focus in progress"
                                        else -> if (cycleOn) "Pick a length and start a round" else "Pick a length and start a focus"
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Sugo pot: one level of sauce per finished round in this cycle
                        val potOutline = MaterialTheme.colorScheme.onSurfaceVariant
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
                }

                // Today's tally, streak and a week of Sugo pots. `now` changes on resume and
                // every second during a round or break, so this re-reads the stats then.
                FocusStatsCard(refresh = now)

                // Tag scans outside the app are silently dropped while this is off
                if (nfcLaunchBlocked) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "NFC tags can't open Tapodoro",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Scanning your tag outside Tapodoro won't work until you allow " +
                                        "\"Launch via NFC\" for Tapodoro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { openNfcLaunchSettings(context) }) {
                                Text("Open Settings")
                            }
                        }
                    }
                }

                // Without exact alarms, breaks and scheduled sessions can end minutes late
                if (!exactAlarmsAllowed) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Allow alarms & reminders",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "So breaks end and scheduled sessions start on time. Without it, " +
                                        "Android may run them a few minutes late.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = {
                                runCatching { context.startActivity(ExactAlarms.settingsIntent(context)) }
                            }) {
                                Text("Open Settings")
                            }
                        }
                    }
                }

                // Primary action button — only shown when not monitoring
                if (!isServiceRunning) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Focus length",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipScrollRow {
                            AppSettings.SESSION_LENGTH_OPTIONS.forEach { minutes ->
                                TapodoroChip(
                                    selected = sessionMinutes == minutes,
                                    onClick = { sessionMinutes = minutes },
                                    label = { Text("$minutes min") }
                                )
                            }
                        }
                        Text(
                            text = "Label",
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
                                label = { Text("None") }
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
                            if (labels.size < RoundLabels.MAX_LABELS) {
                                TapodoroChip(
                                    selected = false,
                                    showCheck = false,
                                    onClick = { showAddLabel = true },
                                    label = { Text("+ Add") },
                                    modifier = Modifier.semantics { contentDescription = "Add a label" }
                                )
                            }
                        }
                        Text(
                            text = "Names the round and adds its time up in Reports.",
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
                            text = if (restartAt > now) "Start the next round now" else "Start Focus",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                // Secondary actions card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        // Blocked apps, NFC tags and the QR code live in Settings
                        ActionRow(
                            icon = Icons.Default.BarChart,
                            label = "Reports",
                            onClick = { context.startActivity(Intent(context, ReportsActivity::class.java)) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ActionRow(
                            icon = Icons.Default.QrCodeScanner,
                            label = "Scan QR Code",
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
                            label = "Settings",
                            subtitle = "Blocked apps, NFC tags, QR code, focus cycle",
                            onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                        )
                    }
                }

                // Emergency stop during a session; during a break between sessions the same
                // slow hold is the only way to cancel the restart (no one-tap cancel)
                val breakPending = !isServiceRunning && restartAt > now
                if (isServiceRunning || breakPending) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (breakPending) "End the cycle" else "Emergency Override",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            isHolding = true
                                            tryAwaitRelease()
                                            isHolding = false
                                        }
                                    )
                                }
                        ) {
                            LinearProgressIndicator(
                                progress = { holdProgress },
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.error,
                                trackColor = MaterialTheme.colorScheme.errorContainer
                            )
                            val overrideLabel = if (overrideSeconds % 60 == 0) "${overrideSeconds / 60}m" else "${overrideSeconds}s"
                            Text(
                                text = if (breakPending) "HOLD $overrideLabel TO END THE CYCLE"
                                       else "HOLD $overrideLabel TO FORCE STOP",
                                modifier = Modifier.align(Alignment.Center),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (holdProgress > 0.5f) MaterialTheme.colorScheme.onError
                                        else MaterialTheme.colorScheme.error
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
                Text(
                    text = "Permissions Required",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tapodoro needs a few permissions to monitor and block apps.",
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
                        Text("Grant Usage Access")
                    }
                }
                if (!canDrawOverlays) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { settingsLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                    ) {
                        Text("Grant Overlay Permission")
                    }
                }
            }
        }
    }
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
                    Text("Today", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (today.rounds == 0) "No rounds yet"
                               else "${today.rounds} round${if (today.rounds != 1) "s" else ""} · " +
                                    "${FocusStats.formatMinutes(today.minutes)} focused" +
                                    if (blocked > 0) " · $blocked blocked" else "",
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
                                        "$label ${FocusStats.formatMinutes(minutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (streak > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "$streak",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "day${if (streak != 1) "s" else ""} in a row",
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
                            contentDescription = "${if (isToday) "Today" else day.longLabel}: " +
                                "${day.rounds} round${if (day.rounds != 1) "s" else ""}"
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
                if (reached) "Weekly goal reached!" else "This week",
                style = MaterialTheme.typography.labelLarge,
                color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                "$rounds of $goal rounds",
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
@Composable
private fun AddLabelDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val canAdd = RoundLabels.normalize(text).isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New label") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= RoundLabels.MAX_LENGTH) text = it },
                label = { Text("Label") },
                placeholder = { Text("e.g. Reading") },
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
            TextButton(onClick = { onAdd(text) }, enabled = canAdd) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
