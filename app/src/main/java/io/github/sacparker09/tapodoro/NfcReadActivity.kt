package io.github.sacparker09.tapodoro

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme

/**
 * Shows what's on a tag: whether it's a Tapodoro tag and which settings it carries, and can
 * copy those settings to this phone.
 */
class NfcReadActivity : ComponentActivity() {

    private sealed interface Result {
        data object Waiting : Result
        data object NotTapodoro : Result
        data class Read(val settings: TagSettings) : Result
    }

    private var nfcAdapter: NfcAdapter? = null
    private var result by mutableStateOf<Result>(Result.Waiting)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            Toast.makeText(this, "NFC is not available on this device.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        setContent {
            TapodoroTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ReadTagScreen(
                        result = result,
                        // Settings are locked during a session so they can't be loosened
                        canApply = !isSessionActive(this),
                        onApply = ::applyToPhone
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Every tag comes here while the screen is open, Tapodoro or not
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_MUTABLE)
        nfcAdapter?.enableForegroundDispatch(this, pendingIntent, null, null)
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val message = intent.getParcelableArrayExtraCompat<NdefMessage>(NfcAdapter.EXTRA_NDEF_MESSAGES)
            ?.firstOrNull() as? NdefMessage
            ?: intent.getParcelableExtraCompat<Tag>(NfcAdapter.EXTRA_TAG)
                ?.let { Ndef.get(it)?.cachedNdefMessage }
        result = NfcTags.read(message)?.let { Result.Read(it) } ?: Result.NotTapodoro
    }

    /** Makes the tag's settings this phone's own (focus length becomes the default). */
    private fun applyToPhone(tag: TagSettings) {
        AppSettings.prefs(this).edit {
            tag.focusMinutes?.let { putInt(AppSettings.KEY_DEFAULT_FOCUS, it) }
            tag.shortBreak?.let { putInt(AppSettings.KEY_SHORT_BREAK_MINUTES, it) }
            tag.longBreak?.let { putInt(AppSettings.KEY_LONG_BREAK_MINUTES, it) }
            tag.longBreakEvery?.let { putInt(AppSettings.KEY_LONG_BREAK_EVERY, it) }
        }
        tag.label?.let { RoundLabels.select(this, RoundLabels.add(this, it) ?: it) }
        Toast.makeText(this, "Saved as this phone's settings.", Toast.LENGTH_SHORT).show()
        finish()
    }

    @Composable
    private fun ReadTagScreen(result: Result, canApply: Boolean, onApply: (TagSettings) -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when (result) {
                                Result.Waiting -> "Ready to read"
                                Result.NotTapodoro -> "Not a Tapodoro tag"
                                is Result.Read -> "Tapodoro tag"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            when (result) {
                                Result.Waiting -> "Hold an NFC tag against the back of the phone."
                                Result.NotTapodoro -> "This tag won't start Tapodoro. Write it from \"Write NFC Tag\" to use it."
                                is Result.Read ->
                                    if (result.settings.isEmpty) "Works on every phone with Tapodoro, using each phone's own settings."
                                    else "Works on every phone with Tapodoro. Its settings run the cycles it starts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (result == Result.Waiting) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    }
                }
            }

            if (result is Result.Read) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        NfcTags.describe(result.settings).forEachIndexed { i, (name, value) ->
                            if (i > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(
                                    value,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (value.startsWith("Phone")) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                if (!result.settings.isEmpty) {
                    Button(
                        onClick = { onApply(result.settings) },
                        enabled = canApply,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Use these settings on this phone") }
                    Text(
                        if (canApply) "Makes them this phone's own settings for every round, not just ones the tag starts."
                        else "Settings are locked while a session is active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "Hold another tag to read it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
