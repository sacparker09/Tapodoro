package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Picks the apps that stay usable from the lock screen during a session. */
class OverlayAppsActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TapodoroTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.overlay_apps_allowed_apps)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                                }
                            }
                        )
                    }
                ) { padding ->
                    OverlayAppsScreen(modifier = Modifier.padding(padding))
                }
            }
        }
    }
}

@Composable
private fun OverlayAppsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { AppSettings.prefs(context) }
    val editable = remember { !isServiceRunning(context, AppMonitoringService::class.java) }
    var selected by remember {
        mutableStateOf(prefs.getStringSet(AppSettings.KEY_OVERLAY_APPS, emptySet()).orEmpty().toSet())
    }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }

    fun save(newSelection: Set<String>) {
        selected = newSelection
        prefs.edit { putStringSet(AppSettings.KEY_OVERLAY_APPS, HashSet(newSelection)) }
    }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { loadAllowedApps(context) }
        apps = loaded
        // Drop picks that are no longer allowed, or were uninstalled
        val stillValid = selected intersect loaded.map { it.packageName }.toSet()
        if (editable && stillValid != selected) save(stillValid)
    }

    Column(modifier = modifier.padding(8.dp)) {
        Text(
            text = if (editable) {
                stringResource(R.string.overlay_apps_help, AppSettings.OVERLAY_MAX_APPS, selected.size)
            } else {
                stringResource(R.string.overlay_locked)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (editable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        )

        val list = apps
        if (list == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn {
                items(list, key = { it.packageName }) { app ->
                    val isSelected = app.packageName in selected
                    AppListItem(
                        app = app.copy(isSelected = isSelected),
                        onCheckedChange = { checked ->
                            save(if (checked) selected + app.packageName else selected - app.packageName)
                        },
                        isEnabled = editable && (isSelected || selected.size < AppSettings.OVERLAY_MAX_APPS)
                    )
                }
            }
        }
    }
}

/** Launchable apps that aren't on the block list (always-allowed apps like the dialer included). */
private suspend fun loadAllowedApps(context: Context): List<AppInfo> {
    // Only apps usable during focus: the allowed ones, and calls, texts, the camera and clocks
    val chosen = AllowedApps.chosen(context)
    val usable = { pkg: String -> pkg in chosen || pkg in SessionCover.ALWAYS_ALLOWED || pkg in NeverBlocked.CLOCK_APPS }
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName || !usable(pkg)) return@mapNotNull null
            runCatching { AppInfo(appName = info.loadLabel(pm).toString(), packageName = pkg) }.getOrNull()
        }
        .distinctBy { it.packageName }
        .sortedBy { it.appName.lowercase() }
}
