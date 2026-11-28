package io.github.sacparker09.tapodoro

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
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
import io.github.sacparker09.tapodoro.ui.theme.TapodoroChip
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme

/**
 * Writes a Tapodoro tag. Any phone with Tapodoro accepts it; the optional settings chosen
 * here (focus length, breaks, label) run the cycles the tag starts on every phone.
 */
class NfcWriteActivity : ComponentActivity() {

    private var nfcAdapter: NfcAdapter? = null

    // What goes on the tag; null = the phone's own setting
    private var focus by mutableStateOf<Int?>(null)
    private var shortBreak by mutableStateOf<Int?>(null)
    private var longBreak by mutableStateOf<Int?>(null)
    private var every by mutableStateOf<Int?>(null)
    private var label by mutableStateOf<String?>(null)

    private fun settings() = TagSettings(focus, shortBreak, longBreak, every, label)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            Toast.makeText(this, "NFC is not available on this device.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val labels = RoundLabels.all(this)

        setContent {
            TapodoroTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    WriteTagScreen(
                        focus = focus, onFocus = { focus = it },
                        shortBreak = shortBreak, onShortBreak = { shortBreak = it },
                        longBreak = longBreak, onLongBreak = { longBreak = it },
                        every = every, onEvery = { every = it },
                        labels = labels, label = label, onLabel = { label = it }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Enable foreground dispatch to give this activity priority for NFC intents
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_MUTABLE)
        nfcAdapter?.enableForegroundDispatch(this, pendingIntent, null, null)
    }

    override fun onPause() {
        super.onPause()
        // Disable foreground dispatch when the activity is not in the foreground
        nfcAdapter?.disableForegroundDispatch(this)
    }

    // This method is called when an NFC tag is detected while the activity is in the foreground
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tag: Tag? = intent.getParcelableExtraCompat<Tag>(NfcAdapter.EXTRA_TAG)
        // Built now, so it carries whatever settings are chosen at the moment of the tap
        val message = NfcTags.buildMessage(this, settings())
        // Only leave the screen on success, so a failed write can be retried
        if (tag != null && writeNdefMessageToTag(message, tag)) {
            finish()
        }
    }

    /** Returns true when the tag now holds [message]; shows a toast explaining any failure. */
    private fun writeNdefMessageToTag(message: NdefMessage, tag: Tag): Boolean {
        Ndef.get(tag)?.let { return writeToNdefTag(it, message) }
        // New blank tags usually aren't NDEF-formatted yet, so Ndef.get() returns null
        // for them; format them and write in one step
        NdefFormatable.get(tag)?.let { return formatAndWrite(it, message) }

        Log.w("NfcWriteActivity", "Tag supports neither Ndef nor NdefFormatable: ${tag.techList.joinToString()}")
        showToast("This tag type isn't supported. Use an NTAG213/215/216 tag.")
        return false
    }

    private fun writeToNdefTag(ndef: Ndef, message: NdefMessage): Boolean = try {
        ndef.use {
            it.connect()
            when {
                !it.isWritable -> { showToast("Tag is read-only!"); false }
                it.maxSize < message.toByteArray().size -> { showToast("Tag is too small!"); false }
                else -> {
                    it.writeNdefMessage(message)
                    showToast("Tag written successfully!")
                    true
                }
            }
        }
    } catch (e: Exception) {
        // IOException (incl. TagLostException when the tag moves away), FormatException,
        // or SecurityException if the tag object went stale
        Log.e("NfcWriteActivity", "Error writing NFC tag", e)
        showToast("Failed to write tag. Hold it still against the phone and try again.")
        false
    }

    private fun formatAndWrite(formatable: NdefFormatable, message: NdefMessage): Boolean = try {
        formatable.use {
            it.connect()
            it.format(message)
            showToast("Tag written successfully!")
            true
        }
    } catch (e: Exception) {
        Log.e("NfcWriteActivity", "Error formatting NFC tag", e)
        showToast("Failed to format tag. Hold it still against the phone and try again.")
        false
    }

    private fun showToast(text: String) =
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}

@Composable
private fun WriteTagScreen(
    focus: Int?, onFocus: (Int?) -> Unit,
    shortBreak: Int?, onShortBreak: (Int?) -> Unit,
    longBreak: Int?, onLongBreak: (Int?) -> Unit,
    every: Int?, onEvery: (Int?) -> Unit,
    labels: List<String>, label: String?, onLabel: (String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Waiting for a tag: writing happens as soon as one touches the phone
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
                    Text("Ready to write", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Hold your NFC tag against the back of the phone. Every phone with Tapodoro can use it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
            }
        }

        Text("Tag settings (optional)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Saved on the tag and used for the cycle it starts, on any phone. " +
                "\"Phone's\" leaves that setting to each phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OptionRow("Focus length", AppSettings.SESSION_LENGTH_OPTIONS, focus, onFocus) { "$it min" }
        OptionRow("Short break", FocusCycle.SHORT_BREAK_OPTIONS, shortBreak, onShortBreak) { "$it min" }
        OptionRow("Long break", FocusCycle.LONG_BREAK_OPTIONS, longBreak, onLongBreak) { "$it min" }
        OptionRow("Long break after every", FocusCycle.LONG_BREAK_EVERY_OPTIONS, every, onEvery) { "$it rounds" }
        OptionRow("Label", labels, label, onLabel, noneText = "Phone's") { it }
    }
}

/** A titled row of chips: "Phone's" (null) plus each option. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> OptionRow(
    title: String,
    options: List<T>,
    selected: T?,
    onSelect: (T?) -> Unit,
    noneText: String = "Phone's",
    text: (T) -> String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TapodoroChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(noneText) })
            options.forEach { option ->
                TapodoroChip(selected = selected == option, onClick = { onSelect(option) }, label = { Text(text(option)) })
            }
        }
    }
}
