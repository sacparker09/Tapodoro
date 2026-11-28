package io.github.sacparker09.tapodoro

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.sacparker09.tapodoro.ui.theme.TapodoroTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Create QR Code: this phone's household code, optionally carrying settings like a tag.
 * Other phones accept it once they've added it from Settings → Read QR Code. The code can be
 * shared as a picture to print or send.
 */
class QrCodeActivity : ComponentActivity() {

    // What goes in the code; null = each phone's own setting
    private var focus by mutableStateOf<Int?>(null)
    private var shortBreak by mutableStateOf<Int?>(null)
    private var longBreak by mutableStateOf<Int?>(null)
    private var every by mutableStateOf<Int?>(null)
    private var label by mutableStateOf<String?>(null)

    private fun code() = QrCodes.create(this, TagSettings(focus, shortBreak, longBreak, every, label))

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val labels = RoundLabels.all(this)
        setContent {
            TapodoroTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Create QR Code") },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        )
                    }
                ) { padding ->
                    val code = code()
                    Column(
                        modifier = Modifier
                            .padding(padding)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QrImage(code.encode())
                        Text(
                            "Scan it with Scan QR Code to start or stop a focus. Other phones in the " +
                                "house can add it from Settings → Read QR Code, then it works there too.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { share(code) },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Share or print")
                        }

                        Text("Code settings (optional)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Used for the cycle the code starts, on any phone that has added it. " +
                                "\"Phone's\" leaves that setting to each phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OptionRow("Focus length", AppSettings.SESSION_LENGTH_OPTIONS, focus, { focus = it }) { "$it min" }
                        OptionRow("Short break", FocusCycle.SHORT_BREAK_OPTIONS, shortBreak, { shortBreak = it }) { "$it min" }
                        OptionRow("Long break", FocusCycle.LONG_BREAK_OPTIONS, longBreak, { longBreak = it }) { "$it min" }
                        OptionRow("Long break after every", FocusCycle.LONG_BREAK_EVERY_OPTIONS, every, { every = it }) { "$it rounds" }
                        OptionRow("Label", labels, label, { label = it }) { it }
                    }
                }
            }
        }
    }

    /** Shares the code as a picture with a caption, ready to print or send. */
    private fun share(code: HouseholdCode) {
        val caption = listOfNotNull(
            "Tapodoro",
            code.settings.label,
            code.settings.focusMinutes?.let { "$it min" }
        ).joinToString(" · ")
        val bitmap = printableQr(code.encode(), caption) ?: run {
            Toast.makeText(this, "Couldn't make the picture.", Toast.LENGTH_SHORT).show()
            return
        }
        val file = File(cacheDir, "qr").apply { mkdirs() }.let { File(it, "tapodoro-qr.png") }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Tapodoro QR code. To use it on your phone: Tapodoro → Settings → Read QR Code."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share QR code"))
    }
}

@Composable
private fun QrImage(content: String) {
    val bitmap by produceState<Bitmap?>(initialValue = null, content) {
        value = withContext(Dispatchers.Default) { generateQrCode(content) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Tapodoro QR code",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

private fun generateQrCode(content: String, size: Int = 512): Bitmap? = try {
    val hints = mapOf(EncodeHintType.MARGIN to 1)
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    val width = bitMatrix.width
    val height = bitMatrix.height
    val bmp = createBitmap(width, height, Bitmap.Config.RGB_565)
    val pixels = IntArray(width * height) { i ->
        if (bitMatrix[i % width, i / width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    bmp.setPixels(pixels, 0, width, 0, 0, width, height)
    bmp
} catch (e: Exception) {
    Log.e("QrCodeActivity", "Failed to generate QR code", e)
    null
}

/** The code on a white card with [caption] underneath, for printing. */
private fun printableQr(content: String, caption: String): Bitmap? {
    val qr = generateQrCode(content, 900) ?: return null
    val pad = 60
    val textSize = 56f
    val out = createBitmap(qr.width + pad * 2, qr.height + pad * 3 + textSize.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(qr, pad.toFloat(), pad.toFloat(), null)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(caption, out.width / 2f, (qr.height + pad * 2 + textSize * 0.8f), paint)
    return out
}
