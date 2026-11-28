package io.github.sacparker09.tapodoro

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme

class NfcWriteActivity : ComponentActivity() {

    companion object {
        const val NFC_MIME_TYPE = "application/vnd.io.github.sacparker09.tapodoro"
    }

    private var nfcAdapter: NfcAdapter? = null
    private var ndefMessage: NdefMessage? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            Toast.makeText(this, "NFC is not available on this device.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        ndefMessage = createNdefMessage("work")

        setContent {
            TapodoroTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(120.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Nfc,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                        Text(
                            text = "Ready to Write",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Hold your NFC tag against the back of your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(32.dp))
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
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
        val message = ndefMessage
        // Only leave the screen on success, so a failed write can be retried
        if (tag != null && message != null && writeNdefMessageToTag(message, tag)) {
            finish()
        }
    }

    private fun createNdefMessage(payload: String): NdefMessage {
        val mimeType = NFC_MIME_TYPE
        val mimeRecord = NdefRecord.createMime(mimeType, payload.toByteArray(Charsets.UTF_8))
        // Android Application Record: makes Android route the tag to Tapodoro even if another
        // app claims the MIME type. It must stay after the MIME record, which drives
        // NDEF_DISCOVERED dispatch and is what NfcHandlerActivity checks (records[0])
        val appRecord = NdefRecord.createApplicationRecord(packageName)
        return NdefMessage(arrayOf(mimeRecord, appRecord))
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