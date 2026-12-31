package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DeviceVideoCapabilities
import com.example.data.ExportProgressState
import com.example.data.PhotoExportFormat
import com.example.data.ProjectType
import com.example.data.StudioPreferences
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSlider
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.TimecodeTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    exportType: ProjectType,
    preferences: StudioPreferences,
    capabilities: DeviceVideoCapabilities,
    exportState: ExportProgressState,
    videoDurationMs: Long = 0L,
    onExportPhoto: (PhotoExportFormat, Int, Int, Boolean) -> Unit,
    onExportVideo: (com.example.data.VideoResolutionOption, Int, Int) -> Unit,
    onExportAudio: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var photoFormat by remember { mutableStateOf(preferences.defaultPhotoFormat) }
    var photoQuality by remember { mutableIntStateOf(preferences.defaultPhotoQuality) }
    var photoMaxDim by remember { mutableIntStateOf(2048) }
    var preserveAlpha by remember { mutableStateOf(true) }

    val allowedRes = capabilities.supportedResolutions
    var videoRes by remember {
        mutableStateOf(
            if (preferences.defaultVideoResolution in allowedRes) preferences.defaultVideoResolution
            else allowedRes.last()
        )
    }
    var videoFps by remember { mutableIntStateOf(preferences.defaultVideoFps.coerceIn(24, capabilities.supportedFrameRates.maxOrNull() ?: 30)) }
    var videoBitrate by remember { mutableIntStateOf(8) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Export ${exportType.label}",
                style = MaterialTheme.typography.headlineMedium,
            )

            // Active progress / result view
            when {
                exportState.isExporting -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(exportState.statusMessage.ifBlank { "Processing..." }, style = MaterialTheme.typography.titleSmall)
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                            )
                            Text("${(exportState.progress * 100).toInt()}%", style = TimecodeTextStyle, color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text("Cancel Export")
                            }
                        }
                    }
                }
                exportState.errorMessage != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioCoral.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioCoral),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioCoral)
                            Text(exportState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Close") }
                }
                exportState.outputUriString != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PrecisionCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PrecisionCyan),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PrecisionCyan)
                                Text("Saved Successfully!", style = MaterialTheme.typography.titleMedium, color = PrecisionCyan)
                            }
                            Text(exportState.statusMessage, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val uri = Uri.parse(exportState.outputUriString)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = exportState.outputMimeType.ifBlank { "*/*" }
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, "Share Export"))
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Done")
                        }
                    }
                }
                else -> {
                    when (exportType) {
                        ProjectType.PHOTO -> {
                            Text("Format", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PhotoExportFormat.entries.forEach { fmt ->
                                    StudioChip(fmt.label, photoFormat == fmt, { photoFormat = fmt })
                                }
                            }
                            Text("Max Resolution", style = MaterialTheme.typography.titleSmall)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(720 to "720px", 1080 to "1080px", 2048 to "2048px", 3840 to "4K Max").forEach { (dim, lbl) ->
                                    StudioChip(lbl, photoMaxDim == dim, { photoMaxDim = dim })
                                }
                            }
                            if (photoFormat != PhotoExportFormat.PNG) {
                                StudioSlider(
                                    label = "Quality",
                                    value = photoQuality.toFloat(),
                                    valueRange = 15f..100f,
                                    defaultValue = 92f,
                                    suffix = "%",
                                    onValueChange = { photoQuality = it.toInt() },
                                )
                            } else {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Preserve Transparency", style = MaterialTheme.typography.titleSmall)
                                    Switch(checked = preserveAlpha, onCheckedChange = { preserveAlpha = it })
                                }
                            }
                            Button(
                                onClick = { onExportPhoto(photoFormat, photoQuality, photoMaxDim, preserveAlpha) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_export_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save ${photoFormat.label} to Gallery", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        ProjectType.VIDEO -> {
                            Text("Resolution (Hardware Supported)", style = MaterialTheme.typography.titleSmall)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                allowedRes.forEach { res ->
                                    StudioChip(res.label, videoRes == res, { videoRes = res })
                                }
                            }
                            Text("Frame Rate", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                capabilities.supportedFrameRates.forEach { f ->
                                    StudioChip("$f fps", videoFps == f, { videoFps = f })
                                }
                            }
                            Text("Bitrate Quality", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(4 to "Compact 4M", 8 to "Balanced 8M", 14 to "High 14M").forEach { (b, lbl) ->
                                    StudioChip(lbl, videoBitrate == b, { videoBitrate = b })
                                }
                            }
                            val estBytes = remember(videoDurationMs, videoBitrate) {
                                com.example.engine.VideoExporter.estimateExportBytes(videoDurationMs, videoBitrate)
                            }
                            Text(
                                "Estimated size: ~${com.example.viewmodel.formatBytes(estBytes)} • Encodes H.264 MP4 on-device and saves to Movies/ChromaCut. (Multi-clip/effect transcodes render video frames; lossless single-clip trims preserve original audio.)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { onExportVideo(videoRes, videoFps, videoBitrate) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_export_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Export MP4 (${videoRes.label} • ${videoFps}fps)", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        ProjectType.AUDIO -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Format: Uncompressed WAV (16-bit PCM)", style = MaterialTheme.typography.titleSmall)
                                    Text("Sample Rate: 22.05 kHz Mono Mixdown", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Destination: Music/ChromaCut", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Button(
                                onClick = onExportAudio,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_export_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Mix & Save WAV", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
