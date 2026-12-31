package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.AspectRatioPreset
import com.example.data.ChromaKeyConfig
import com.example.data.PhotoFilterPreset
import com.example.data.StickerShapeType
import com.example.data.SubtitleAnimation
import com.example.data.SubtitleItem
import com.example.data.TextAlignMode
import com.example.data.TextFontOption
import com.example.data.VideoAudioBed
import com.example.data.VideoBlendMode
import com.example.data.VideoCanvasStyle
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoMaskType
import com.example.data.VideoOverlaySticker
import com.example.data.VideoTextLayer
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSlider
import com.example.ui.theme.LuminousAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TimecodeTextStyle
import java.io.File
import java.util.UUID

private val studioColorSwatches = listOf(
    0xFFFFFFFF, 0xFF0A0B0E, 0xFFFF8F42, 0xFF2CE5B5, 0xFFFF5C6C,
    0xFF9B7BFF, 0xFF2F6FED, 0xFFFFD166, 0xFF00C853, 0xFF1A1D26,
)

@Composable
fun MaskAndChromaPanel(
    clip: VideoClipItem,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Shape Mask", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoMaskType.entries.forEach { t ->
                StudioChip(t.label, clip.mask.type == t, { onUpdateClip { it.copy(mask = it.mask.copy(type = t)) } })
            }
        }
        if (clip.mask.type != VideoMaskType.NONE) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Invert Mask", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = clip.mask.inverted, onCheckedChange = { inv -> onUpdateClip { it.copy(mask = it.mask.copy(inverted = inv)) } })
            }
            VideoSlider("Size W", clip.mask.width, 0.1f, 1.2f, 0.7f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(width = v)) } }
            VideoSlider("Size H", clip.mask.height, 0.1f, 1.2f, 0.7f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(height = v)) } }
            VideoSlider("Center X", clip.mask.centerX, 0f, 1f, 0.5f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(centerX = v)) } }
            VideoSlider("Center Y", clip.mask.centerY, 0f, 1f, 0.5f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(centerY = v)) } }
            VideoSlider("Rotation", clip.mask.rotationDeg, -180f, 180f, 0f, "°") { v -> onUpdateClip { it.copy(mask = it.mask.copy(rotationDeg = v)) } }
            VideoSlider("Feather", clip.mask.feather, 0f, 0.4f, 0.08f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(feather = v)) } }
            VideoSlider("Opacity", clip.mask.opacity, 0.1f, 1f, 1f, precision = 2) { v -> onUpdateClip { it.copy(mask = it.mask.copy(opacity = v)) } }
        }

        // Chroma Key (Green Screen)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Chroma Key (Green Screen)", style = MaterialTheme.typography.titleSmall)
            Switch(checked = clip.chromaKey.enabled, onCheckedChange = { en -> onUpdateClip { it.copy(chromaKey = it.chromaKey.copy(enabled = en)) } })
        }
        if (clip.chromaKey.enabled) {
            Text("Key Color to Remove", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0xFF00C853L to "Green", 0xFF00B0FFL to "Blue", 0xFF0A0B0EL to "Black", 0xFFFFFFFFL to "White").forEach { (hex, lbl) ->
                    val sel = clip.chromaKey.keyColorArgb == hex
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(hex),
                        border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) LuminousAmber else Color.Gray),
                        modifier = Modifier.height(34.dp).clickable { onUpdateClip { it.copy(chromaKey = it.chromaKey.copy(keyColorArgb = hex)) } },
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (hex == 0xFFFFFFFFL || hex == 0xFF00C853L) ObsidianBg else Color.White)
                        }
                    }
                }
            }
            VideoSlider("Intensity", clip.chromaKey.intensity, 5f, 95f, 38f, "%") { v -> onUpdateClip { it.copy(chromaKey = it.chromaKey.copy(intensity = v)) } }
            VideoSlider("Edge Feather", clip.chromaKey.edgeFeather, 0f, 100f, 18f, "%") { v -> onUpdateClip { it.copy(chromaKey = it.chromaKey.copy(edgeFeather = v)) } }
            Text("Replacement Backdrop", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ColorSwatchRow(clip.chromaKey.replacementColorArgb) { c -> onUpdateClip { it.copy(chromaKey = it.chromaKey.copy(replacementColorArgb = c)) } }
        }
    }
}

@Composable
fun CanvasPanel(
    state: VideoEditState,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Aspect Ratio (Chroma AutoFit)", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AspectRatioPreset.entries.forEach { preset ->
                val lbl = if (preset == AspectRatioPreset.FREE) "Original" else preset.label
                StudioChip(lbl, state.aspectRatio == preset, { onUpdateState { it.copy(aspectRatio = preset) } })
            }
        }
        Text("Canvas Backdrop Style", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoCanvasStyle.entries.forEach { st ->
                StudioChip(st.label, state.canvasStyle == st, { onUpdateState { it.copy(canvasStyle = st) } })
            }
        }
        when (state.canvasStyle) {
            VideoCanvasStyle.SOLID -> ColorSwatchRow(state.canvasColorArgb) { c -> onUpdateState { it.copy(canvasColorArgb = c) } }
            VideoCanvasStyle.GRADIENT -> {
                Text("Gradient Start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorSwatchRow(state.canvasGradientStartArgb) { c -> onUpdateState { it.copy(canvasGradientStartArgb = c) } }
                Text("Gradient End", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorSwatchRow(state.canvasGradientEndArgb) { c -> onUpdateState { it.copy(canvasGradientEndArgb = c) } }
            }
            VideoCanvasStyle.BLUR_BG -> Text("Automatically blurs your active video frame behind Fit-mode clips.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun TextLayersPanel(
    state: VideoEditState,
    selectedTextId: String?,
    playheadMs: Long,
    onSelectText: (String?) -> Unit,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
) {
    val active = state.textLayers.firstOrNull { it.id == selectedTextId }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Titles & Text (${state.textLayers.size})", style = MaterialTheme.typography.titleSmall)
            Button(
                onClick = {
                    val t = VideoTextLayer(
                        text = "Your Title",
                        startMs = playheadMs,
                        endMs = (playheadMs + 3500L).coerceAtMost(state.totalDurationMs.coerceAtLeast(3500L)),
                    )
                    onUpdateState { it.copy(textLayers = it.textLayers + t) }
                    onSelectText(t.id)
                },
                modifier = Modifier.height(38.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Title", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (state.textLayers.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.textLayers.forEach { tl ->
                    StudioChip(tl.text.take(12), tl.id == selectedTextId, { onSelectText(tl.id) })
                }
            }
        }
        active?.let { tl ->
            fun patch(fn: (VideoTextLayer) -> VideoTextLayer) {
                onUpdateState { st -> st.copy(textLayers = st.textLayers.map { if (it.id == tl.id) fn(it) else it }) }
            }
            OutlinedTextField(
                value = tl.text,
                onValueChange = { txt -> patch { it.copy(text = txt) } },
                label = { Text("Text Content") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextFontOption.entries.forEach { f -> StudioChip(f.label, tl.font == f, { patch { it.copy(font = f) } }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioChip("B", tl.isBold, { patch { it.copy(isBold = !it.isBold) } })
                StudioChip("I", tl.isItalic, { patch { it.copy(isItalic = !it.isItalic) } })
                StudioChip("U", tl.isUnderline, { patch { it.copy(isUnderline = !it.isUnderline) } })
                StudioChip("Outline", tl.hasOutline, { patch { it.copy(hasOutline = !it.hasOutline) } })
                StudioChip("Shadow", tl.hasShadow, { patch { it.copy(hasShadow = !it.hasShadow) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAlignMode.entries.forEach { al -> StudioChip(al.label, tl.align == al, { patch { it.copy(align = al) } }) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SubtitleAnimation.entries.forEach { a -> StudioChip(a.label, tl.animation == a, { patch { it.copy(animation = a) } }) }
            }
            ColorSwatchRow(tl.colorArgb) { c -> patch { it.copy(colorArgb = c) } }
            VideoSlider("Size", tl.sizeSp, 14f, 64f, 30f, "sp") { v -> patch { it.copy(sizeSp = v) } }
            VideoSlider("Background", tl.bgOpacity, 0f, 1f, 0f, precision = 2) { v -> patch { it.copy(bgOpacity = v, bgColorArgb = if (it.bgColorArgb == 0L) 0xFF0A0B0EL else it.bgColorArgb) } }
            VideoSlider("Rotation", tl.rotationDeg, -180f, 180f, 0f, "°") { v -> patch { it.copy(rotationDeg = v) } }
            VideoSlider("Opacity", tl.opacity, 0.1f, 1f, 1f, precision = 2) { v -> patch { it.copy(opacity = v) } }
            VideoSlider("Start", tl.startMs.toFloat(), 0f, state.totalDurationMs.coerceAtLeast(1000L).toFloat(), 0f, "ms") { v -> patch { it.copy(startMs = v.toLong()) } }
            VideoSlider("End", tl.endMs.toFloat(), (tl.startMs + 300L).toFloat(), state.totalDurationMs.coerceAtLeast(1500L).toFloat(), 3500f, "ms") { v -> patch { it.copy(endMs = v.toLong()) } }
            OutlinedButton(
                onClick = {
                    onUpdateState { st -> st.copy(textLayers = st.textLayers.filterNot { it.id == tl.id }) }
                    onSelectText(null)
                },
                modifier = Modifier.fillMaxWidth().height(40.dp),
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = StudioCoral, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remove Title", color = StudioCoral)
            }
        }
    }
}

@Composable
fun CaptionsPanel(
    state: VideoEditState,
    selectedSubtitleId: String?,
    playheadMs: Long,
    onSelectSubtitle: (String?) -> Unit,
    onImportSrt: () -> Unit,
    onExportSrt: () -> Unit,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
) {
    val active = state.subtitles.firstOrNull { it.id == selectedSubtitleId }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val s = SubtitleItem(
                        text = "New caption",
                        startMs = playheadMs,
                        endMs = (playheadMs + 3000L).coerceAtMost(state.totalDurationMs.coerceAtLeast(3000L)),
                    )
                    onUpdateState { it.copy(subtitles = it.subtitles + s) }
                    onSelectSubtitle(s.id)
                },
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Cue")
            }
            OutlinedButton(onClick = onImportSrt, modifier = Modifier.height(42.dp)) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("SRT")
            }
            OutlinedButton(
                onClick = onExportSrt,
                enabled = state.subtitles.isNotEmpty(),
                modifier = Modifier.height(42.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export")
            }
        }
        if (state.subtitles.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.subtitles.forEachIndexed { idx, sub ->
                    StudioChip("#${idx + 1}: ${sub.text.take(10)}", sub.id == selectedSubtitleId, { onSelectSubtitle(sub.id) })
                }
            }
        } else {
            Text("Add manual subtitles with exact timing, or import/export standard .SRT caption files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        active?.let { sub ->
            fun patch(fn: (SubtitleItem) -> SubtitleItem) {
                onUpdateState { st -> st.copy(subtitles = st.subtitles.map { if (it.id == sub.id) fn(it) else it }) }
            }
            OutlinedTextField(
                value = sub.text,
                onValueChange = { txt -> patch { it.copy(text = txt) } },
                label = { Text("Caption Text") },
                modifier = Modifier.fillMaxWidth(),
            )
            ColorSwatchRow(sub.colorArgb) { c -> patch { it.copy(colorArgb = c) } }
            VideoSlider("Size", sub.sizeSp, 14f, 44f, 22f, "sp") { v -> patch { it.copy(sizeSp = v) } }
            VideoSlider("Start", sub.startMs.toFloat(), 0f, state.totalDurationMs.coerceAtLeast(1000L).toFloat(), 0f, "ms") { v -> patch { it.copy(startMs = v.toLong()) } }
            VideoSlider("End", sub.endMs.toFloat(), (sub.startMs + 250L).toFloat(), state.totalDurationMs.coerceAtLeast(1500L).toFloat(), 3000f, "ms") { v -> patch { it.copy(endMs = v.toLong()) } }
            OutlinedButton(
                onClick = {
                    onUpdateState { st -> st.copy(subtitles = st.subtitles.filterNot { it.id == sub.id }) }
                    onSelectSubtitle(null)
                },
                modifier = Modifier.fillMaxWidth().height(40.dp),
            ) {
                Text("Delete Caption", color = StudioCoral)
            }
        }
    }
}

@Composable
fun StickersAndOverlayPanel(
    state: VideoEditState,
    selectedOverlayId: String?,
    playheadMs: Long,
    showPipFocus: Boolean,
    onSelectOverlay: (String?) -> Unit,
    onImportImageOverlay: () -> Unit,
    onImportVideoOverlay: () -> Unit,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
) {
    val active = state.overlays.firstOrNull { it.id == selectedOverlayId }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImportImageOverlay, modifier = Modifier.weight(1f).height(42.dp)) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showPipFocus) "Image Overlay" else "PNG Sticker", maxLines = 1)
            }
            OutlinedButton(onClick = onImportVideoOverlay, modifier = Modifier.weight(1f).height(42.dp)) {
                Icon(Icons.Rounded.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Video PiP", maxLines = 1)
            }
        }

        if (!showPipFocus) {
            Text("Emojis", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("🎬", "✨", "🔥", "❤️", "⭐", "🚀", "🎧", "⚡", "💥", "🎉", "👑", "📍").forEach { em ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSurfaceHighest,
                        modifier = Modifier.size(44.dp).clickable {
                            val ov = VideoOverlaySticker(kind = "EMOJI", emoji = em, startMs = playheadMs, endMs = playheadMs + 4000L)
                            onUpdateState { it.copy(overlays = it.overlays + ov) }
                            onSelectOverlay(ov.id)
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(em, fontSize = 22.sp) }
                    }
                }
            }
            Text("Shapes & Arrows", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(StickerShapeType.CIRCLE, StickerShapeType.ROUNDED_RECT, StickerShapeType.TRIANGLE, StickerShapeType.ARROW, StickerShapeType.LINE).forEach { sh ->
                    StudioChip(sh.label, false, {
                        val ov = VideoOverlaySticker(kind = "SHAPE", shapeType = sh, startMs = playheadMs, endMs = playheadMs + 4000L)
                        onUpdateState { it.copy(overlays = it.overlays + ov) }
                        onSelectOverlay(ov.id)
                    })
                }
            }
        }

        if (state.overlays.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.overlays.forEach { ov ->
                    val lbl = when (ov.kind) { "VIDEO" -> "PiP Video"; "IMAGE" -> "Image"; "SHAPE" -> ov.shapeType.label; else -> ov.emoji }
                    StudioChip(lbl, ov.id == selectedOverlayId, { onSelectOverlay(ov.id) })
                }
            }
        }

        active?.let { ov ->
            fun patch(fn: (VideoOverlaySticker) -> VideoOverlaySticker) {
                onUpdateState { st -> st.copy(overlays = st.overlays.map { if (it.id == ov.id) fn(it) else it }) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VideoBlendMode.entries.forEach { bm -> StudioChip(bm.label, ov.blendMode == bm, { patch { it.copy(blendMode = bm) } }) }
            }
            if (ov.kind == "SHAPE") ColorSwatchRow(ov.colorArgb) { c -> patch { it.copy(colorArgb = c) } }
            VideoSlider("Scale", ov.scale, 0.3f, 2.5f, 1f, "x", precision = 2) { v -> patch { it.copy(scale = v) } }
            VideoSlider("Rotation", ov.rotationDeg, -180f, 180f, 0f, "°") { v -> patch { it.copy(rotationDeg = v) } }
            VideoSlider("Opacity", ov.opacity, 0.1f, 1f, 1f, precision = 2) { v -> patch { it.copy(opacity = v) } }
            VideoSlider("Start", ov.startMs.toFloat(), 0f, state.totalDurationMs.coerceAtLeast(1000L).toFloat(), 0f, "ms") { v -> patch { it.copy(startMs = v.toLong()) } }
            VideoSlider("End", ov.endMs.toFloat(), (ov.startMs + 300L).toFloat(), state.totalDurationMs.coerceAtLeast(1500L).toFloat(), 4000f, "ms") { v -> patch { it.copy(endMs = v.toLong()) } }
            OutlinedButton(
                onClick = {
                    onUpdateState { st -> st.copy(overlays = st.overlays.filterNot { it.id == ov.id }) }
                    onSelectOverlay(null)
                },
                modifier = Modifier.fillMaxWidth().height(40.dp),
            ) { Text("Remove Overlay", color = StudioCoral) }
        }
    }
}

@Composable
fun VideoAudioPanel(
    state: VideoEditState,
    activeClip: VideoClipItem?,
    selectedAudioId: String?,
    playheadMs: Long,
    onSelectAudio: (String?) -> Unit,
    onImportAudioBed: () -> Unit,
    onExtractAudio: () -> Unit,
    onVoiceOverRecorded: (File) -> Unit,
    onMessage: (String) -> Unit,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }

    fun stopRec() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        recordFile?.takeIf { it.exists() && it.length() > 512 }?.let(onVoiceOverRecorded)
    }

    fun startRec() {
        val dir = File(context.filesDir, "audio").apply { mkdirs() }
        val file = File(dir, "vo_${UUID.randomUUID().toString().take(8)}.m4a")
        recordFile = file
        runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            isRecording = true
        }.onFailure { onMessage("Unable to start mic: ${it.message}") }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRec() else onMessage("Microphone permission required for voice-over")
    }

    DisposableEffect(Unit) {
        onDispose { if (isRecording) stopRec() }
    }

    val activeBed = state.audioTracks.firstOrNull { it.id == selectedAudioId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onImportAudioBed, modifier = Modifier.weight(1f).height(42.dp)) {
                Text("Music", maxLines = 1)
            }
            if (activeClip != null) {
                OutlinedButton(onClick = onExtractAudio, modifier = Modifier.weight(1f).height(42.dp)) {
                    Text("Extract", maxLines = 1)
                }
            }
            Button(
                onClick = {
                    if (isRecording) stopRec()
                    else {
                        val has = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (has) startRec() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = if (isRecording) StudioCoral else MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isRecording) "Stop" else "Voice", maxLines = 1)
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mute Original Video Audio", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = state.muteOriginalAudio, onCheckedChange = { m -> onUpdateState { it.copy(muteOriginalAudio = m) } })
        }

        if (state.audioTracks.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.audioTracks.forEach { a -> StudioChip(a.title.take(14), a.id == selectedAudioId, { onSelectAudio(a.id) }) }
            }
        }

        activeBed?.let { bed ->
            fun patch(fn: (VideoAudioBed) -> VideoAudioBed) {
                onUpdateState { st -> st.copy(audioTracks = st.audioTracks.map { if (it.id == bed.id) fn(it) else it }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioChip(if (bed.isMuted) "Unmute" else "Mute", bed.isMuted, { patch { it.copy(isMuted = !it.isMuted) } })
                StudioChip("Voice Enhance", bed.voiceEnhance, { patch { it.copy(voiceEnhance = !it.voiceEnhance, volume = if (!it.voiceEnhance) 1.35f else 1f) } })
                StudioChip("Split Here", false, {
                    val bedSpan = (bed.trimEndMs - bed.trimStartMs).coerceAtLeast(100L)
                    val bedEndTimeline = bed.startOffsetMs + bedSpan
                    if (playheadMs <= bed.startOffsetMs + 200L || playheadMs >= bedEndTimeline - 200L) {
                        onMessage("Move playhead inside audio clip to split")
                    } else {
                        val splitSrc = bed.trimStartMs + (playheadMs - bed.startOffsetMs)
                        val left = bed.copy(trimEndMs = splitSrc)
                        val right = bed.copy(id = UUID.randomUUID().toString(), trimStartMs = splitSrc, startOffsetMs = playheadMs)
                        onUpdateState { st ->
                            val list = st.audioTracks.flatMap { if (it.id == bed.id) listOf(left, right) else listOf(it) }
                            st.copy(audioTracks = list)
                        }
                        onSelectAudio(right.id)
                        onMessage("Audio track split")
                    }
                })
            }
            val maxAudioMs = bed.trimEndMs.coerceAtLeast(bed.trimStartMs + 1000L).toFloat()
            VideoSlider("Trim In", bed.trimStartMs.toFloat(), 0f, (bed.trimEndMs - 200L).coerceAtLeast(100L).toFloat(), 0f, "ms") { v -> patch { it.copy(trimStartMs = v.toLong()) } }
            VideoSlider("Trim Out", bed.trimEndMs.toFloat(), (bed.trimStartMs + 200L).coerceAtLeast(100L).toFloat(), (maxAudioMs + 10000f).coerceAtLeast(maxAudioMs), maxAudioMs, "ms") { v -> patch { it.copy(trimEndMs = v.toLong()) } }
            VideoSlider("Volume", bed.volume, 0f, 1.5f, 0.8f, "x", precision = 2) { v -> patch { it.copy(volume = v) } }
            VideoSlider("Speed", bed.speed, 0.5f, 2f, 1f, "x", precision = 2) { v -> patch { it.copy(speed = v) } }
            VideoSlider("Sync Offset", bed.startOffsetMs.toFloat(), 0f, state.totalDurationMs.coerceAtLeast(10000L).toFloat(), 0f, "ms") { v -> patch { it.copy(startOffsetMs = v.toLong()) } }
            VideoSlider("Fade In", bed.fadeInMs.toFloat(), 0f, 3000f, 500f, "ms") { v -> patch { it.copy(fadeInMs = v.toLong()) } }
            VideoSlider("Fade Out", bed.fadeOutMs.toFloat(), 0f, 3000f, 500f, "ms") { v -> patch { it.copy(fadeOutMs = v.toLong()) } }
            OutlinedButton(
                onClick = {
                    onUpdateState { st -> st.copy(audioTracks = st.audioTracks.filterNot { it.id == bed.id }) }
                    onSelectAudio(null)
                },
                modifier = Modifier.fillMaxWidth().height(40.dp),
            ) { Text("Remove Audio Track", color = StudioCoral) }
        }
    }
}

@Composable
fun ChromaExclusivePanel(
    state: VideoEditState,
    clip: VideoClipItem?,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onUpdateState: ((VideoEditState) -> VideoEditState) -> Unit,
    onSaveSnapshot: () -> Unit,
    onStepBack: () -> Unit,
    onStepForward: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("ChromaCut Exclusive Studio", style = MaterialTheme.typography.titleSmall, color = LuminousAmber)

        // Chroma Magic (Instant Lighting & Contrast Presets)
        Text("Chroma Magic", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioChip("Auto Balance", false, {
                onUpdateClip { it.copy(brightness = 6f, contrast = 14f, vibrance = 18f, shadows = 12f, clarity = 10f) }
            })
            StudioChip("Cinema Pop", false, {
                onUpdateClip { it.copy(filterPreset = PhotoFilterPreset.TEAL_ORANGE, filterIntensity = 85f, contrast = 18f, vignette = 28f, grain = 14f) }
            })
            StudioChip("Low-Light Boost", false, {
                onUpdateClip { it.copy(exposure = 22f, shadows = 28f, brightness = 10f, whites = 12f) }
            })
            StudioChip("Noir Drama", false, {
                onUpdateClip { it.copy(filterPreset = PhotoFilterPreset.NOIR, filterIntensity = 100f, contrast = 24f, vignette = 40f, grain = 22f) }
            })
        }

        // Chroma Motion
        Text("Chroma Motion", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioChip("Zoom Pulse", clip?.effect == VideoEffectType.ZOOM_PULSE, { onUpdateClip { it.copy(effect = VideoEffectType.ZOOM_PULSE, effectIntensity = 70f) } })
            StudioChip("Impact Shake", clip?.effect == VideoEffectType.SHAKE, { onUpdateClip { it.copy(effect = VideoEffectType.SHAKE, effectIntensity = 65f) } })
            StudioChip("Stabilize Crop", state.stabilizationPreview, { onUpdateState { it.copy(stabilizationPreview = !it.stabilizationPreview) } })
        }

        // Chroma Frame (Precision Frame Stepping & Snapshot)
        Text("Chroma Frame", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onStepBack, modifier = Modifier.weight(1f).height(42.dp)) { Text("-1 Frame") }
            OutlinedButton(onClick = onStepForward, modifier = Modifier.weight(1f).height(42.dp)) { Text("+1 Frame") }
            Button(onClick = onSaveSnapshot, modifier = Modifier.weight(1f).height(42.dp)) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", maxLines = 1)
            }
        }

        // Chroma AutoFit Quick Ratios
        Text("Chroma AutoFit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioChip("Reels 9:16", state.aspectRatio == AspectRatioPreset.STORY_9_16, { onUpdateState { it.copy(aspectRatio = AspectRatioPreset.STORY_9_16, canvasStyle = VideoCanvasStyle.BLUR_BG) } })
            StudioChip("YouTube 16:9", state.aspectRatio == AspectRatioPreset.LANDSCAPE_16_9, { onUpdateState { it.copy(aspectRatio = AspectRatioPreset.LANDSCAPE_16_9) } })
            StudioChip("Square 1:1", state.aspectRatio == AspectRatioPreset.SQUARE, { onUpdateState { it.copy(aspectRatio = AspectRatioPreset.SQUARE, canvasStyle = VideoCanvasStyle.BLUR_BG) } })
        }

        // Chroma Preview & QuickEdit Toggles
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Chroma Preview (Before/After Split)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = state.beforeAfterCompare, onCheckedChange = { v -> onUpdateState { it.copy(beforeAfterCompare = v) } })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Chroma QuickEdit (Beginner Mode)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = state.quickEditMode, onCheckedChange = { v -> onUpdateState { it.copy(quickEditMode = v) } })
        }
    }
}

@Composable
private fun ColorSwatchRow(selectedArgb: Long, onSelect: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        studioColorSwatches.forEach { hex ->
            val sel = selectedArgb == hex
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(if (sel) 2.5.dp else 1.dp, if (sel) LuminousAmber else Color.Gray.copy(alpha = 0.5f), CircleShape)
                    .clickable { onSelect(hex) },
            )
        }
    }
}
