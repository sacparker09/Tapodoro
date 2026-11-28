package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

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
            Toast.makeText(this, R.string.nfc_read_nfc_is_not_available_on, Toast.LENGTH_LONG).show()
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
        NfcTags.applyToPhone(this, tag)
        Toast.makeText(this, R.string.nfc_read_saved_as_this_phone_s, Toast.LENGTH_SHORT).show()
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
                                Result.Waiting -> stringResource(R.string.nfc_read_ready)
                                Result.NotTapodoro -> stringResource(R.string.nfc_read_not_tapodoro)
                                is Result.Read -> stringResource(R.string.nfc_read_tapodoro_tag)
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            when (result) {
                                Result.Waiting -> stringResource(R.string.nfc_read_hold_tag)
                                Result.NotTapodoro -> stringResource(R.string.nfc_read_not_tapodoro_help)
                                is Result.Read ->
                                    stringResource(
                                        if (result.settings.isEmpty) R.string.nfc_read_works_phone_settings
                                        else R.string.nfc_read_works_tag_settings
                                    )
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
                        NfcTags.describe(this@NfcReadActivity, result.settings).forEachIndexed { i, (name, value) ->
                            if (i > 0) HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(
                                    value ?: stringResource(R.string.tag_phones_setting),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant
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
                    ) { Text(stringResource(R.string.nfc_read_use_these_settings_on_this)) }
                    Text(
                        stringResource(if (canApply) R.string.nfc_read_apply_help else R.string.settings_settings_are_locked_while_a),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(stringResource(R.string.nfc_read_hold_another_tag_to_read),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
