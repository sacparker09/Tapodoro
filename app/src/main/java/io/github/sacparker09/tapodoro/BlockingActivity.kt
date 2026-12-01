package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import coil.compose.rememberAsyncImagePainter
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import io.github.sacparker09.tapodoro.ui.theme.CenteredScrollColumn
import io.github.sacparker09.tapodoro.ui.theme.fixedTextSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class BlockingActivity : ComponentActivity() {

    private var blockedPackage: String? = null
    private var awaitingScanResult = false

    private val qrScanLauncher = registerForActivityResult(ScanContract()) { result ->
        awaitingScanResult = false
        val contents = result.contents ?: return@registerForActivityResult // scan cancelled
        val code = HouseholdCode.parse(contents)
        when {
            // This phone's code or one it added; adding new ones waits for the session to end
            code != null && QrCodes.trust(this, code.key) != QrCodes.Trust.UNKNOWN -> unlockAndReturn()
            code != null -> Toast.makeText(
                this, R.string.blocking_this_qr_code_isn_t, Toast.LENGTH_SHORT
            ).show()
            contents == QrCodes.OLD_SHARED_CODE ->
                Toast.makeText(
                    this, R.string.blocking_that_qr_code_is_from,
                    Toast.LENGTH_LONG
                ).show()
            else -> Toast.makeText(this, R.string.blocking_that_isn_t_a_tapodoro, Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchScanner()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        blockedPackage = intent.getStringExtra("BLOCKED_APP_PACKAGE_NAME")
        val packageName = blockedPackage ?: getString(R.string.blocking_an_app)
        val prefs = AppSettings.prefs(this)
        val strictMode = prefs.getBoolean(AppSettings.KEY_STRICT_MODE, false)
        val unlockMinutes = prefs.getInt(AppSettings.KEY_UNLOCK_MINUTES, AppSettings.DEFAULT_UNLOCK_MINUTES)

        val goHome: () -> Unit = {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (isSessionActive(this)) {
                // The cover goes up first, then the home screen opens beneath it. Opening home
                // straight away showed it for a moment before the cover caught up.
                runCatching {
                    startService(Intent(this, AppMonitoringService::class.java)
                        .setAction(AppMonitoringService.ACTION_SHOW_COVER))
                }
                window.decorView.postDelayed({
                    startActivity(home)
                    finishAndRemoveTask()
                }, 200)
            } else {
                startActivity(home)
                finishAndRemoveTask()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goHome() }
        })

        setContent {
            TapodoroTheme {
                BlockingScreen(
                    packageName = packageName,
                    strictMode = strictMode,
                    unlockMinutes = unlockMinutes,
                    onGoHomeClick = goHome,
                    onBlockingOver = { closeIfBlockingOver() },
                    onTakeBreakClick = {
                        val breakIntent = Intent(this, AppMonitoringService::class.java).apply {
                            action = AppMonitoringService.ACTION_START_BREAK
                        }
                        startService(breakIntent)
                        finishAndRemoveTask()
                    },
                    onOpenTapodoroClick = {
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                        )
                        finishAndRemoveTask()
                    },
                    onScanToUnlockClick = {
                        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            launchScanner()
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (closeIfBlockingOver()) return
        AppForeground.onBlockingResumed(blockedPackage)
    }

    /**
     * Closes the block screen once focus time is over or a pause has begun, so the app
     * underneath opens instead of staying stuck behind a stale block screen.
     * Returns true if it closed.
     */
    private fun closeIfBlockingOver(): Boolean {
        if (isFinishing) return true
        if (isBlockingInEffect(this)) return false
        finishAndRemoveTask()
        return true
    }

    override fun onPause() {
        super.onPause()
        AppForeground.onBlockingPaused()
    }

    // The block screen is a gate, not a destination — close it whenever it leaves the
    // screen so it doesn't linger after an unlock or app switch. Its recent-apps card goes
    // too: tapping a leftover card would reopen the block screen after focus time is over.
    // Skipped while the QR scanner is up, since that covers this activity too.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing && !awaitingScanResult) {
            finishAndRemoveTask()
        }
    }

    private fun launchScanner() {
        awaitingScanResult = true
        qrScanLauncher.launch(ScanOptions().setOrientationLocked(true))
    }

    private fun unlockAndReturn() {
        val pkg = blockedPackage ?: return
        val minutes = AppSettings.prefs(this)
            .getInt(AppSettings.KEY_UNLOCK_MINUTES, AppSettings.DEFAULT_UNLOCK_MINUTES)
        val unlockIntent = Intent(this, AppMonitoringService::class.java).apply {
            action = AppMonitoringService.ACTION_UNLOCK_APP
            putExtra(AppMonitoringService.EXTRA_UNLOCK_PACKAGE, pkg)
        }
        startService(unlockIntent)
        Toast.makeText(this, resources.getQuantityString(R.plurals.toast_unlocked_for, minutes, minutes), Toast.LENGTH_SHORT).show()
        packageManager.getLaunchIntentForPackage(pkg)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        }
        finishAndRemoveTask()
    }
}

/** True while a session is blocking apps: running, not past its end, and not paused. */
fun isBlockingInEffect(context: Context): Boolean =
    isSessionActive(context) && !isSessionExpired(context) && breakEndAt(context) == 0L

@Composable
fun BlockingScreen(
    packageName: String,
    strictMode: Boolean,
    unlockMinutes: Int,
    onGoHomeClick: () -> Unit,
    onBlockingOver: () -> Unit,
    onTakeBreakClick: () -> Unit,
    onScanToUnlockClick: () -> Unit,
    onOpenTapodoroClick: () -> Unit
) {
    val context = LocalContext.current

    var appName by remember { mutableStateOf(packageName) }
    var appIcon by remember { mutableStateOf<Drawable?>(null) }
    var breaksRemaining by rememberSaveable { mutableStateOf(0) }
    var endAt by remember { mutableStateOf(sessionEndAt(context)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            endAt = sessionEndAt(context)
            if (!isBlockingInEffect(context)) onBlockingOver()
            kotlinx.coroutines.delay(1_000)
        }
    }

    LaunchedEffect(key1 = Unit) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        breaksRemaining = prefs.getInt(AppSettings.KEY_BREAKS_REMAINING, 0)

        val pm = context.packageManager
        try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            appName = pm.getApplicationLabel(appInfo).toString()
            appIcon = pm.getApplicationIcon(appInfo)
        } catch (_: PackageManager.NameNotFoundException) {
            appName = packageName
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        // Scrolls at large font sizes so the buttons stay reachable
        CenteredScrollColumn {
            // App icon with lock badge
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(model = appIcon),
                        contentDescription = null, // the app's name is read just below
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(text = stringResource(R.string.blocking_blocked),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 2.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = appName,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )

            if (endAt > 0) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(text = stringResource(R.string.blocking_unlocks_in),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // The countdown below reads "Unlocks in 24 minutes 50 seconds, at 6:52 PM" as one item
                    modifier = Modifier.clearAndSetSemantics { }
                )
                Text(
                    text = formatCountdown(sessionTimeLeft(context, now)),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 88.dp.fixedTextSize(),
                        lineHeight = 96.dp.fixedTextSize(),
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    modifier = Modifier.semantics {
                        contentDescription = context.getString(
                            R.string.blocking_unlocks_at_spoken,
                            spokenTime(context, sessionTimeLeft(context, now)),
                            formatClockTime(context, endAt)
                        )
                    }
                    )
                    Text(
                        text = stringResource(R.string.blocking_at_time, formatClockTime(context, endAt)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (strictMode) {
                    pluralStringResource(R.plurals.blocking_strict_unlock, unlockMinutes, appName, unlockMinutes)
                    } else {
                    stringResource(R.string.blocking_unlock)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(48.dp))

            Button(
                onClick = onGoHomeClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.blocking_go_home))
            }

            // Straight to Tapodoro: change the label, take a pause there, scan, or hold to stop
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onOpenTapodoroClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.cover_open_tapodoro))
            }

            if (strictMode) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onScanToUnlockClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.blocking_scan_qr_to_unlock))
                }
            }

            if (breaksRemaining > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                        prefs.edit { putInt(AppSettings.KEY_BREAKS_REMAINING, breaksRemaining - 1) }
                        onTakeBreakClick()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val breakMinutes = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                        .getInt(AppSettings.KEY_BREAK_MINUTES, AppSettings.DEFAULT_BREAK_MINUTES)
                    Text(stringResource(R.string.blocking_pause_for, breakMinutes, breaksRemaining))
                }
            }
        }
    }
}
