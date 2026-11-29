package io.github.sacparker09.tapodoro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

/**
 * A one-time tip for phone brands known to put apps to sleep to save battery (Samsung,
 * Xiaomi, OnePlus…), which can stop blocking mid-round or delay a break's end. It points to
 * the app's battery setting; nothing is changed without the user.
 */
object BatteryTip {

    private const val KEY_DISMISSED = "battery_tip_dismissed"

    private val SLEEPY_BRANDS = setOf(
        "samsung", "xiaomi", "redmi", "poco", "oneplus", "oppo", "realme", "vivo",
        "huawei", "honor", "meizu", "asus", "tecno", "infinix"
    )

    internal fun brandPutsAppsToSleep(manufacturer: String): Boolean =
        manufacturer.trim().lowercase() in SLEEPY_BRANDS

    fun shouldShow(context: Context): Boolean {
        if (AppSettings.prefs(context).getBoolean(KEY_DISMISSED, false)) return false
        if (!brandPutsAppsToSleep(Build.MANUFACTURER)) return false
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return !power.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun dismiss(context: Context) {
        AppSettings.prefs(context).edit { putBoolean(KEY_DISMISSED, true) }
    }

    /** App info for Tapodoro, where the Battery setting lives on these phones. */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** "Samsung", "Xiaomi"… for the tip's wording. */
    fun brandName(): String = Build.MANUFACTURER.trim().replaceFirstChar { it.titlecase() }
}

@Composable
fun BatteryTipCard(onDone: () -> Unit) {
    val context = LocalContext.current
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.battery_tip_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.battery_tip_text, BatteryTip.brandName()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    runCatching { context.startActivity(BatteryTip.settingsIntent(context)) }
                    BatteryTip.dismiss(context)
                    onDone()
                }) { Text(stringResource(R.string.battery_tip_open)) }
                TextButton(onClick = { BatteryTip.dismiss(context); onDone() }) {
                    Text(stringResource(R.string.battery_tip_dismiss))
                }
            }
        }
    }
}
