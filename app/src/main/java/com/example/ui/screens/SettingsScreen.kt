package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DeviceVideoCapabilities
import com.example.data.PhotoExportFormat
import com.example.data.StudioPreferences
import com.example.data.VideoResolutionOption
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSlider
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TimecodeTextStyle
import com.example.viewmodel.formatBytes

@Composable
fun SettingsScreen(
    preferences: StudioPreferences,
    capabilities: DeviceVideoCapabilities,
    storageBytes: Long,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetAutoSave: (Boolean) -> Unit,
    onSetSnapToGrid: (Boolean) -> Unit,
    onSetDefaultPhotoFormat: (PhotoExportFormat) -> Unit,
    onSetDefaultPhotoQuality: (Int) -> Unit,
    onSetDefaultVideoResolution: (VideoResolutionOption) -> Unit,
    onSetDefaultVideoFps: (Int) -> Unit,
    onClearCache: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Customize workspace theme, export defaults, and inspect hardware encoding support.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Appearance & Workspace
        item {
            SettingsCard(title = "Appearance & Workflow", icon = Icons.Rounded.DarkMode) {
                ToggleRow(
                    title = "Dark Studio Theme",
                    subtitle = "Recommended obsidian palette for accurate color grading",
                    checked = preferences.isDarkTheme,
                    onCheckedChange = onSetDarkTheme,
                    testTag = "settings_dark_theme_switch",
                )
                ToggleRow(
                    title = "Automatic Project Saving",
                    subtitle = "Save edits locally to Room storage while working",
                    checked = preferences.autoSaveEnabled,
                    onCheckedChange = onSetAutoSave,
                )
                ToggleRow(
                    title = "Timeline Snap-to-Grid",
                    subtitle = "Align trims, subtitles, and playhead snaps",
                    checked = preferences.snapToGrid,
                    onCheckedChange = onSetSnapToGrid,
                )
            }
        }

        // Export Defaults
        item {
            SettingsCard(title = "Default Export Presets", icon = Icons.Rounded.Save) {
                Text("Default Photo Format", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoExportFormat.entries.forEach { fmt ->
                        StudioChip(fmt.label, preferences.defaultPhotoFormat == fmt, { onSetDefaultPhotoFormat(fmt) })
                    }
                }
                StudioSlider(
                    label = "Photo Quality",
                    value = preferences.defaultPhotoQuality.toFloat(),
                    valueRange = 20f..100f,
                    defaultValue = 92f,
                    suffix = "%",
                    onValueChange = { onSetDefaultPhotoQuality(it.toInt()) },
                )
                Text("Default Video Resolution", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    capabilities.supportedResolutions.forEach { res ->
                        StudioChip(res.label, preferences.defaultVideoResolution == res, { onSetDefaultVideoResolution(res) })
                    }
                }
                Text("Default Frame Rate", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    capabilities.supportedFrameRates.forEach { fps ->
                        StudioChip("$fps fps", preferences.defaultVideoFps == fps, { onSetDefaultVideoFps(fps) })
                    }
                }
            }
        }

        // Real Hardware Codec Inspector
        item {
            SettingsCard(title = "Device Video Capabilities", icon = Icons.Rounded.Memory) {
                InfoKV("H.264 (MP4) Encoder", if (capabilities.supportsH264) "Supported" else "Unavailable")
                InfoKV("Max Encoder Size", "${capabilities.maxSupportedWidth} × ${capabilities.maxSupportedHeight}")
                InfoKV("Available Exports", capabilities.supportedResolutions.joinToString(", ") { it.label })
                InfoKV("HEVC / H.265", if (capabilities.supportsHevc) "Supported" else "Not on this device")
                InfoKV("VP8 / WebM", if (capabilities.supportsVp8Webm) "Supported" else "Not on this device")
                Text(
                    "Export sheets automatically hide resolutions your device encoder cannot process.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Storage Manager
        item {
            SettingsCard(title = "Local Storage", icon = Icons.Rounded.Storage) {
                InfoKV("App Media & Cache", formatBytes(storageBytes))
                OutlinedButton(
                    onClick = onClearCache,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_clear_cache_button"),
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Temp Exports & Cache")
                }
            }
        }

        // Privacy
        item {
            SettingsCard(title = "Privacy & Security", icon = Icons.Rounded.Lock) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = PrecisionCyan, modifier = Modifier.size(18.dp))
                    Text("100% On-Device Processing", style = MaterialTheme.typography.titleSmall, color = PrecisionCyan)
                }
                Text(
                    "ChromaCut processes photos, videos, and audio strictly on your device using Android graphics, MediaCodec, MediaMuxer, and MediaRecorder APIs. No subscriptions, no cloud uploads, and zero broad storage permissions required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun InfoKV(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TimecodeTextStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}
