package com.sparkinn.tapodoro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sparkinn.tapodoro.ui.theme.SugoPot
import com.sparkinn.tapodoro.ui.theme.TapodoroTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * First-run setup: what Tapodoro does, the two permissions it can't work without (and why),
 * the apps to block, and an optional NFC tag or QR code. Shown once, before the main screen.
 */
class OnboardingActivity : ComponentActivity() {

    companion object {
        private const val KEY_ONBOARDED = "onboarding_done"

        /**
         * True when setup should show. People who already granted the permissions (upgrading
         * from an older version) have effectively done it, so they're marked done instead.
         */
        fun isNeeded(context: Context): Boolean {
            val prefs = AppSettings.prefs(context)
            if (prefs.getBoolean(KEY_ONBOARDED, false)) return false
            if (hasUsageStatsPermission(context) && Settings.canDrawOverlays(context)) {
                markDone(context)
                return false
            }
            return true
        }

        fun markDone(context: Context) =
            AppSettings.prefs(context).edit { putBoolean(KEY_ONBOARDED, true) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OnboardingScreen(onFinish = {
                        markDone(this)
                        finish()
                    })
                }
            }
        }
    }
}

private const val PAGES = 4

@Composable
private fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()

    // Re-checked whenever the user comes back from system settings or another screen
    var resumes by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasUsage = remember(resumes) { hasUsageStatsPermission(context) }
    val hasOverlay = remember(resumes) { Settings.canDrawOverlays(context) }
    var hasNotifications by remember(resumes) { mutableStateOf(notificationsAllowed(context)) }
    val hasAlarms = remember(resumes) { ExactAlarms.allowed(context) }
    val allowedCount = remember(resumes) { AllowedApps.chosen(context).size }

    fun next() = scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HorizontalPager(
            state = pager,
            // Moving on is by button, so the permissions step can't be swiped past
            userScrollEnabled = false,
            modifier = Modifier.weight(1f)
        ) { page ->
            when (page) {
                0 -> WelcomePage()
                1 -> PermissionsPage(hasUsage, hasOverlay, hasNotifications, hasAlarms, onNotifications = { hasNotifications = it })
                2 -> AllowedAppsPage(allowedCount)
                else -> KeyPage()
            }
        }

        // Footer: progress dots, back, and the step's main button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (pager.currentPage > 0) {
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                        Text(stringResource(R.string.onboarding_back))
                    }
                }
            }
            val stepDescription = stringResource(R.string.onboarding_step, pager.currentPage + 1, PAGES)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics { contentDescription = stepDescription }
            ) {
                repeat(PAGES) { i ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (i == pager.currentPage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape
                            )
                    )
                }
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                when (pager.currentPage) {
                    0 -> Button(onClick = { next() }) { Text(stringResource(R.string.onboarding_get_started)) }
                    // Tapodoro can't block anything without these two
                    1 -> Button(onClick = { next() }, enabled = hasUsage && hasOverlay) { Text(stringResource(R.string.onboarding_continue)) }
                    2 -> Button(onClick = { next() }) {
                        Text(stringResource(R.string.onboarding_continue))
                    }
                    else -> Button(onClick = onFinish) { Text(stringResource(R.string.onboarding_finish)) }
                }
            }
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun WelcomePage() = Page {
    Spacer(Modifier.height(24.dp))
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        SugoPot(filled = 2, total = 4, outline = MaterialTheme.colorScheme.onSurface, size = 140.dp)
    }
    Text(stringResource(R.string.onboarding_welcome_to_tapodoro),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        stringResource(R.string.onboarding_welcome_text),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    Bullet(stringResource(R.string.onboarding_bullet_rounds))
    Bullet(stringResource(R.string.onboarding_bullet_sugo))
    Bullet(stringResource(R.string.onboarding_bullet_key))
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(8.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
        )
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PermissionsPage(
    hasUsage: Boolean,
    hasOverlay: Boolean,
    hasNotifications: Boolean,
    hasAlarms: Boolean,
    onNotifications: (Boolean) -> Unit
) = Page {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onNotifications(it)
    }
    Text(stringResource(R.string.onboarding_two_permissions), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.onboarding_tapodoro_needs_these_to_block),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    PermissionCard(
        title = stringResource(R.string.onboarding_usage_access),
        why = stringResource(R.string.onboarding_usage_why),
        granted = hasUsage,
        onAllow = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    )
    PermissionCard(
        title = stringResource(R.string.onboarding_display_over_other_apps),
        why = stringResource(R.string.onboarding_lets_tapodoro_show_the_block),
        granted = hasOverlay,
        onAllow = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
        }
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionCard(
            title = stringResource(R.string.onboarding_notifications_recommended),
            why = stringResource(R.string.onboarding_shows_the_countdown_while_you),
            granted = hasNotifications,
            onAllow = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        )
    }
    // Off by default for new installs on Android 14+; without it the next round can't start
    // on its own when a break ends (see ExactAlarms)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PermissionCard(
            title = stringResource(R.string.onboarding_alarms_recommended),
            why = stringResource(R.string.onboarding_alarms_why),
            granted = hasAlarms,
            onAllow = { runCatching { context.startActivity(ExactAlarms.settingsIntent(context)) } }
        )
    }
}

@Composable
private fun PermissionCard(title: String, why: String, granted: Boolean, onAllow: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (granted) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.onboarding_allowed),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            } else {
                Button(onClick = onAllow) { Text(stringResource(R.string.onboarding_allow)) }
            }
        }
    }
}

@Composable
private fun AllowedAppsPage(allowedCount: Int) = Page {
    val context = LocalContext.current
    Text(stringResource(R.string.onboarding_apps_to_allow), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(R.string.onboarding_apps_text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Button(
        onClick = { context.startActivity(Intent(context, AppSelectionActivity::class.java)) },
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) { Text(stringResource(if (allowedCount == 0) R.string.onboarding_choose_apps else R.string.onboarding_change_apps)) }
    Text(
        if (allowedCount == 0) stringResource(R.string.onboarding_no_apps_yet)
        else pluralStringResource(R.plurals.onboarding_apps_allowed, allowedCount, allowedCount),
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun KeyPage() = Page {
    val context = LocalContext.current
    val hasNfc = remember { NfcAdapter.getDefaultAdapter(context) != null }
    Text(stringResource(R.string.onboarding_your_key_optional), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(R.string.onboarding_key_text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (hasNfc) {
        Button(
            onClick = { context.startActivity(Intent(context, NfcWriteActivity::class.java)) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(stringResource(R.string.onboarding_write_an_nfc_tag)) }
        Text(stringResource(R.string.onboarding_any_ntag213_215_or_216),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    OutlinedButton(
        onClick = { context.startActivity(Intent(context, QrCodeActivity::class.java)) },
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) { Text(stringResource(R.string.onboarding_create_a_qr_code)) }
    Text(stringResource(R.string.onboarding_print_it_or_save_it),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.width(1.dp))
    Text(
        stringResource(R.string.onboarding_no_key),
        style = MaterialTheme.typography.bodyMedium
    )
}

private fun notificationsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
