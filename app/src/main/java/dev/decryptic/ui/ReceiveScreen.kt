package dev.decryptic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import dev.decryptic.R
import dev.decryptic.server.UploadServer

/** Shows the address (and a QR code) that a phone on the same network opens to send a picture. */
@Composable
fun ReceiveScreen(state: ReceiveState?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(screenPadding())) {
        TopBar(stringResource(R.string.receive_title), onBack)
        val url = state?.urls?.firstOrNull()
        BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
            val wide = maxWidth > maxHeight
            val qrSize = minOf(if (wide) maxHeight - 32.dp else maxWidth * 0.8f, 340.dp)
            val info: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        state == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                            Text(stringResource(R.string.receive_starting), Modifier.padding(start = 12.dp))
                        }
                        url == null -> Text(stringResource(R.string.receive_no_network), style = MaterialTheme.typography.titleMedium)
                        else -> {
                            Text(stringResource(R.string.receive_step1), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.receive_step2), style = MaterialTheme.typography.titleMedium)
                            Text(
                                url,
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(stringResource(R.string.receive_step3), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.receive_key_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.receive_waiting), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                            if (state.lastEvent == ReceiveEvent.KEY_SAVED) {
                                Text(stringResource(R.string.receive_key_saved), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                            }
                            state.visit?.let { v ->
                                val (text, ok) = when (v.kind) {
                                    UploadServer.Visit.Kind.PAGE_OPENED -> stringResource(R.string.receive_visit_ok, v.address) to true
                                    UploadServer.Visit.Kind.HTTPS_ATTEMPT -> stringResource(R.string.receive_visit_https, v.address) to false
                                    UploadServer.Visit.Kind.WRONG_ADDRESS -> stringResource(R.string.receive_visit_wrong, v.address) to false
                                }
                                Text(
                                    text,
                                    color = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (state.visit?.kind != UploadServer.Visit.Kind.PAGE_OPENED) {
                                Text(
                                    stringResource(R.string.receive_trouble),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (url != null) QrCode(url, qrSize)
                    Box(Modifier.weight(1f)) { info() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (url != null) QrCode(url, qrSize)
                    Box(Modifier.fillMaxWidth()) { info() }
                }
            }
        }
    }
}

@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val matrix: BitMatrix = remember(text) {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
    }
    Box(modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = this.size.width / matrix.width
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
