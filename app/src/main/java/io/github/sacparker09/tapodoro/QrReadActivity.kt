package io.github.sacparker09.tapodoro

import androidx.compose.ui.res.stringResource

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme

/**
 * Read QR Code: scans a code and shows what it holds and whether this phone accepts it.
 * Adding another phone's code here is how a household shares one code; it's refused while a
 * session runs, since it would add a way to stop it.
 */
class QrReadActivity : ComponentActivity() {

    private sealed interface State {
        data object Waiting : State
        data object NotTapodoro : State
        data class Read(val code: HouseholdCode) : State
    }

    private var state by mutableStateOf<State>(State.Waiting)
    // Bumped after adding a code so the screen re-reads whether it's trusted
    private var revision by mutableStateOf(0)

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents ?: run {
            // Cancelled before anything was read: nothing to show
            if (state == State.Waiting) finish()
            return@registerForActivityResult
        }
        state = HouseholdCode.parse(contents)?.let { State.Read(it) } ?: State.NotTapodoro
    }

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scan() else {
            Toast.makeText(this, R.string.qr_read_reading_a_qr_code_needs, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun scan() = scanner.launch(
        ScanOptions().setOrientationLocked(true).setPrompt(getString(R.string.qr_read_prompt)).setBeepEnabled(false)
    )

    private fun startScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scan()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) startScan()
        setContent {
            TapodoroTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.qr_read_read_qr_code)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                                }
                            }
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .padding(padding)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Content(state, revision)
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Content(state: State, revision: Int) {
        val sessionActive = isSessionActive(this)
        when (state) {
            State.Waiting -> Text(stringResource(R.string.qr_read_opening_the_camera), style = MaterialTheme.typography.bodyLarge)
            State.NotTapodoro -> {
                Header(stringResource(R.string.qr_read_not_tapodoro), stringResource(R.string.qr_read_not_tapodoro_help))
                OutlinedButton(onClick = ::startScan, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.qr_read_scan_another)) }
            }
            is State.Read -> {
                val code = state.code
                // revision is read so adding re-checks the trust
                val trust = revision.let { QrCodes.trust(this, code.key) }
                Header(
                    when (trust) {
                        QrCodes.Trust.OWN -> stringResource(R.string.qr_read_own)
                        QrCodes.Trust.JOINED -> stringResource(R.string.qr_read_joined)
                        QrCodes.Trust.UNKNOWN -> stringResource(R.string.qr_read_other)
                    },
                    when (trust) {
                        QrCodes.Trust.UNKNOWN -> stringResource(R.string.qr_read_other_help)
                        else -> stringResource(R.string.qr_read_accepted_help)
                    }
                )
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        NfcTags.describe(this@QrReadActivity, code.settings).forEachIndexed { i, (name, value) ->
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
                if (trust == QrCodes.Trust.UNKNOWN) {
                    Button(
                        onClick = {
                            if (QrCodes.join(this, code)) {
                                Toast.makeText(this, R.string.qr_read_code_added_scan_it_to, Toast.LENGTH_SHORT).show()
                                this.revision++
                            }
                        },
                        enabled = !sessionActive,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text(stringResource(R.string.qr_read_add_this_code_to_this)) }
                }
                if (!code.settings.isEmpty) {
                    OutlinedButton(
                        onClick = {
                            NfcTags.applyToPhone(this, code.settings)
                            Toast.makeText(this, R.string.nfc_read_saved_as_this_phone_s, Toast.LENGTH_SHORT).show()
                        },
                        enabled = !sessionActive,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text(stringResource(R.string.qr_read_use_its_settings_as_this)) }
                }
                if (sessionActive) {
                    Text(stringResource(R.string.qr_read_codes_and_settings_can_t),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedButton(onClick = ::startScan, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.qr_read_scan_another)) }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Header(title: String, text: String) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
