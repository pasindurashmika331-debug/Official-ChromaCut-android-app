package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.AspectRatioPreset
import com.example.data.PhotoFilterPreset
import com.example.data.SubtitleAnimation
import com.example.data.SubtitleItem
import com.example.data.TransitionType
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoOverlaySticker
import com.example.engine.PhotoProcessor
import com.example.ui.components.EmptyStudioCard
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioColorSwatchRow
import com.example.ui.components.StudioSlider
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.TrackAudioColor
import com.example.ui.theme.TrackOverlayColor
import com.example.ui.theme.TrackTextColor
import com.example.ui.theme.TrackVideoColor
import com.example.viewmodel.formatDuration
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class VideoToolTab(val label: String) {
    CLIP("Clip"),
    COLOR("Color"),
    EFFECTS("Effects"),
    TRANSITIONS("Transitions"),
    SUBTITLES("Text / SRT"),
    OVERLAYS("Overlays"),
    AUDIO("Audio"),
}

@Composable
fun VideoEditorScreen(
    title: String,
    videoState: VideoEditState,
    clipThumbnails: Map<String, List<Bitmap>>,
    canUndo: Boolean,
    canRedo: Boolean,
    onUpdateState: (Boolean, (VideoEditState) -> VideoEditState) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportVideo: () -> Unit,
    onImportAudioBed: () -> Unit,
    onImportSrt: () -> Unit,
    onCaptureFreezeFrame: (VideoClipItem, Long) -> Unit,
    onExtractAudioToStudio: (VideoClipItem) -> Unit,
    onExport: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    var activeTab by remember { mutableStateOf(VideoToolTab.CLIP) }
    var selectedClipId by remember(videoState.clips) {
        mutableStateOf(videoState.clips.firstOrNull()?.id)
    }
    var selectedSubId by remember { mutableStateOf<String?>(null) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var timelineZoomDpPerSec by remember { mutableFloatStateOf(48f) }

    val totalDurationMs = videoState.totalDurationMs.coerceAtLeast(1000L)
    val selectedClip = videoState.clips.firstOrNull { it.id == selectedClipId } ?: videoState.clips.firstOrNull()

    // Determine which clip sits under playheadMs
    val activeClipInfo = remember(videoState.clips, playheadMs) {
        var acc = 0L
        for (c in videoState.clips) {
            val end = acc + c.effectiveDurationMs
            if (playheadMs in acc until end) {
                val localOffset = ((playheadMs - acc) * c.speed).toLong()
                val sourcePos = (c.trimStartMs + localOffset).coerceIn(c.trimStartMs, c.trimEndMs)
                return@remember Triple(c, sourcePos, (playheadMs - acc).toFloat() / c.effectiveDurationMs.coerceAtLeast(1L))
            }
            acc = end
        }
        videoState.clips.firstOrNull()?.let { Triple(it, it.trimStartMs, 0f) }
    }

    // Playhead driver loop
    LaunchedEffect(isPlaying, totalDurationMs) {
        while (isPlaying) {
            delay(50L)
            val next = playheadMs + 50L
            if (next >= totalDurationMs) {
                playheadMs = 0L
                isPlaying = false
            } else {
                playheadMs = next
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
    ) {
        // Top Header Bar
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onImportVideo, modifier = Modifier.testTag("video_import_button")) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = "Add Video Clip")
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                IconButton(onClick = onUndo, enabled = canUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = onRedo, enabled = canRedo) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = onSave) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save Video Project")
                }
                Button(
                    onClick = onExport,
                    enabled = videoState.clips.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(40.dp).testTag("video_export_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export")
                }
            }
        }

        if (videoState.clips.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStudioCard(
                    icon = Icons.Rounded.MovieCreation,
                    title = "Start Your Video Edit",
                    subtitle = "Import one or more videos from your device to unlock the multi-track timeline, trimming, transitions, color grading, SRT subtitles, and MP4 export.",
                    actionLabel = "Import Video Clip",
                    onAction = onImportVideo,
                    actionTestTag = "video_empty_import_button",
                )
            }
            return@Column
        }

        // Scrollable workspace body with fixed preview + timeline + inspector
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Live Preview Stage
            val aspect = videoState.aspectRatio.ratio ?: (16f / 9f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .background(Color(0xFF050608))
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                activeClipInfo?.let { (clip, sourcePosMs, localProg) ->
                    val cm = remember(clip.filterPreset, clip.brightness, clip.contrast, clip.saturation, clip.exposure, clip.temperature, clip.tint) {
                        PhotoProcessor.buildCombinedColorMatrix(
                            brightness = clip.brightness,
                            contrast = clip.contrast,
                            exposure = clip.exposure,
                            saturation = clip.saturation,
                            temperature = clip.temperature,
                            tint = clip.tint,
                            preset = clip.filterPreset,
                        )
                    }
                    val shakeOffset = if (clip.effect == VideoEffectType.SHAKE && isPlaying) {
                        Offset(sin(localProg * 40f) * 8f, sin(localProg * 56f) * 6f)
                    } else Offset.Zero
                    val zoomFx = if (clip.effect == VideoEffectType.ZOOM_PULSE) 1f + sin(localProg * Math.PI.toFloat()) * 0.12f else 1f

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(aspect.coerceIn(0.55f, 2.2f))
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black),
                    ) {
                        val contentMod = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = clip.rotationDeg.toFloat()
                                scaleX = (if (clip.flipH) -1f else 1f) * clip.zoomScale * zoomFx
                                scaleY = (if (clip.flipV) -1f else 1f) * clip.zoomScale * zoomFx
                                translationX = shakeOffset.x
                                translationY = shakeOffset.y
                            }

                        if (clip.isFreezeFrame) {
                            AsyncImage(
                                model = File(clip.path),
                                contentDescription = "Freeze frame preview",
                                contentScale = ContentScale.Crop,
                                colorFilter = ColorFilter.colorMatrix(ColorMatrix(cm.array)),
                                modifier = contentMod,
                            )
                        } else {
                            VideoClipPreviewPlayer(
                                clip = clip,
                                seekMs = sourcePosMs,
                                isPlaying = isPlaying,
                                muteAll = videoState.muteOriginalAudio,
                                modifier = contentMod,
                            )
                        }

                        // Subtle tint/effect overlay preview
                        when (clip.effect) {
                            VideoEffectType.CINEMATIC -> {
                                Box(Modifier.fillMaxWidth().height(20.dp).background(Color.Black).align(Alignment.TopCenter))
                                Box(Modifier.fillMaxWidth().height(20.dp).background(Color.Black).align(Alignment.BottomCenter))
                            }
                            VideoEffectType.VINTAGE -> Box(Modifier.fillMaxSize().background(Color(0x33B4783C)))
                            VideoEffectType.BW -> Box(Modifier.fillMaxSize().background(Color(0x44808080)))
                            VideoEffectType.GLITCH -> Box(Modifier.fillMaxWidth().height(6.dp).offset(y = (localProg * 140).dp).background(PrecisionCyan.copy(alpha = 0.45f)))
                            VideoEffectType.FADE_IN_OUT -> {
                                val a = when {
                                    localProg < 0.12f -> 1f - localProg / 0.12f
                                    localProg > 0.88f -> (localProg - 0.88f) / 0.12f
                                    else -> 0f
                                }
                                if (a > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = a)))
                            }
                            else -> Unit
                        }

                        // Active timed subtitles
                        videoState.subtitles.filter { playheadMs in it.startMs..it.endMs }.forEach { sub ->
                            val subAge = (playheadMs - sub.startMs).coerceAtLeast(0L)
                            val shownText = if (sub.animation == SubtitleAnimation.TYPEWRITER) {
                                val span = (sub.endMs - sub.startMs).coerceAtLeast(400L)
                                val count = ((subAge.toFloat() / span) * sub.text.length * 1.4f).toInt().coerceIn(1, sub.text.length)
                                sub.text.take(count)
                            } else sub.text

                            val animAlpha = if (sub.animation == SubtitleAnimation.FADE && subAge < 300L) {
                                (subAge / 300f).coerceIn(0f, 1f)
                            } else 1f

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp, start = 12.dp, end = 12.dp)
                                    .background(Color(sub.bgColorArgb).copy(alpha = animAlpha * 0.78f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = shownText,
                                    color = Color(sub.colorArgb).copy(alpha = animAlpha),
                                    fontSize = (sub.sizeSp * 0.6f).coerceIn(11f, 20f).sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Active overlay stickers
                        videoState.overlays.filter { playheadMs in it.startMs..it.endMs }.forEach { ov ->
                            Text(
                                text = ov.emoji,
                                fontSize = (22f * ov.scale).sp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                            )
                        }
                    }
                }
            }

            // Transport & Quick Actions Bar
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier.testTag("video_play_pause_button"),
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "${formatDuration(playheadMs)} / ${formatDuration(totalDurationMs)}",
                            style = TimecodeTextStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { timelineZoomDpPerSec = (timelineZoomDpPerSec - 12f).coerceAtLeast(24f) }) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom Out Timeline", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { timelineZoomDpPerSec = (timelineZoomDpPerSec + 12f).coerceAtMost(120f) }) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom In Timeline", modifier = Modifier.size(18.dp))
                        }
                        // Split at playhead
                        IconButton(
                            onClick = {
                                splitClipAtPlayhead(videoState, playheadMs, onUpdateState)
                            },
                            modifier = Modifier.testTag("video_split_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = "Split Clip at Playhead", modifier = Modifier.size(18.dp))
                        }
                        // Duplicate selected clip
                        IconButton(
                            onClick = {
                                val sel = selectedClip ?: return@IconButton
                                onUpdateState(true) { st ->
                                    val idx = st.clips.indexOfFirst { it.id == sel.id }
                                    val copy = sel.copy(id = UUID.randomUUID().toString(), title = "${sel.title} 2")
                                    val list = st.clips.toMutableList()
                                    if (idx >= 0) list.add(idx + 1, copy) else list.add(copy)
                                    st.copy(clips = list)
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate Clip", modifier = Modifier.size(18.dp))
                        }
                        // Delete selected clip
                        IconButton(
                            onClick = {
                                val sel = selectedClip ?: return@IconButton
                                onUpdateState(true) { st ->
                                    st.copy(clips = st.clips.filterNot { it.id == sel.id })
                                }
                                selectedClipId = null
                            },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete Clip", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Multi-Track Timeline
            MultiTrackTimeline(
                videoState = videoState,
                clipThumbnails = clipThumbnails,
                selectedClipId = selectedClip?.id,
                playheadMs = playheadMs,
                pxPerSec = timelineZoomDpPerSec,
                onSeek = { playheadMs = it.coerceIn(0L, totalDurationMs) },
                onSelectClip = { selectedClipId = it },
            )

            // Inspector Tabs + Controls
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoToolTab.entries.forEach { t ->
                            StudioChip(t.label, activeTab == t, { activeTab = t })
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (activeTab) {
                            VideoToolTab.CLIP -> {
                                val c = selectedClip
                                if (c != null) {
                                    fun patchClip(rec: Boolean = false, fn: (VideoClipItem) -> VideoClipItem) {
                                        onUpdateState(rec) { st ->
                                            st.copy(clips = st.clips.map { if (it.id == c.id) fn(it) else it })
                                        }
                                    }
                                    Text("Project Aspect Ratio", style = MaterialTheme.typography.titleSmall)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(AspectRatioPreset.LANDSCAPE_16_9, AspectRatioPreset.STORY_9_16, AspectRatioPreset.SQUARE, AspectRatioPreset.PORTRAIT_4_5, AspectRatioPreset.CLASSIC_4_3).forEach { ar ->
                                            StudioChip(ar.label, videoState.aspectRatio == ar, { onUpdateState(true) { it.copy(aspectRatio = ar) } })
                                        }
                                    }
                                    StudioSlider("Trim Start", c.trimStartMs / 1000f, 0f..((c.trimEndMs - 200L).coerceAtLeast(100L) / 1000f), { s ->
                                        patchClip(false) { it.copy(trimStartMs = (s * 1000f).toLong()) }
                                    }, suffix = "s", precision = 1)
                                    StudioSlider("Trim End", c.trimEndMs / 1000f, ((c.trimStartMs + 200L) / 1000f)..(c.sourceDurationMs.coerceAtLeast(500L) / 1000f), { s ->
                                        patchClip(false) { it.copy(trimEndMs = (s * 1000f).toLong()) }
                                    }, defaultValue = c.sourceDurationMs / 1000f, suffix = "s", precision = 1)
                                    StudioSlider("Speed", c.speed, 0.25f..4.0f, { sp -> patchClip(false) { it.copy(speed = sp) } }, defaultValue = 1f, suffix = "x", precision = 2)
                                    StudioSlider("Clip Volume", c.volume * 100f, 0f..200f, { v -> patchClip(false) { it.copy(volume = v / 100f) } }, defaultValue = 100f, suffix = "%")
                                    StudioSlider("Zoom / Crop", c.zoomScale * 100f, 100f..250f, { z -> patchClip(false) { it.copy(zoomScale = z / 100f) } }, defaultValue = 100f, suffix = "%")
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StudioChip("Rotate 90°", false, { patchClip(true) { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) } })
                                        StudioChip("Flip H", c.flipH, { patchClip(true) { it.copy(flipH = !it.flipH) } })
                                        StudioChip("Flip V", c.flipV, { patchClip(true) { it.copy(flipV = !it.flipV) } })
                                        StudioChip("Reverse", c.isReversed, { patchClip(true) { it.copy(isReversed = !it.isReversed) } })
                                        StudioChip("Move Left", false, {
                                            onUpdateState(true) { st ->
                                                val idx = st.clips.indexOfFirst { it.id == c.id }
                                                if (idx > 0) {
                                                    val m = st.clips.toMutableList()
                                                    m.add(idx - 1, m.removeAt(idx))
                                                    st.copy(clips = m)
                                                } else st
                                            }
                                        }, Icons.AutoMirrored.Rounded.ArrowBack)
                                        StudioChip("Move Right", false, {
                                            onUpdateState(true) { st ->
                                                val idx = st.clips.indexOfFirst { it.id == c.id }
                                                if (idx >= 0 && idx < st.clips.lastIndex) {
                                                    val m = st.clips.toMutableList()
                                                    m.add(idx + 1, m.removeAt(idx))
                                                    st.copy(clips = m)
                                                } else st
                                            }
                                        }, Icons.AutoMirrored.Rounded.ArrowForward)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onCaptureFreezeFrame(c, activeClipInfo?.second ?: c.trimStartMs) },
                                            enabled = !c.isFreezeFrame,
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) { Text("Freeze Frame") }
                                        OutlinedButton(
                                            onClick = { onExtractAudioToStudio(c) },
                                            enabled = !c.isFreezeFrame,
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) { Text("Extract Audio") }
                                    }
                                }
                            }
                            VideoToolTab.COLOR -> {
                                val c = selectedClip
                                if (c != null) {
                                    fun patchClip(rec: Boolean = false, fn: (VideoClipItem) -> VideoClipItem) {
                                        onUpdateState(rec) { st ->
                                            st.copy(clips = st.clips.map { if (it.id == c.id) fn(it) else it })
                                        }
                                    }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PhotoFilterPreset.entries.forEach { preset ->
                                            StudioChip(preset.displayName, c.filterPreset == preset, { patchClip(true) { it.copy(filterPreset = preset) } })
                                        }
                                    }
                                    StudioSlider("Brightness", c.brightness, -100f..100f, { v -> patchClip { it.copy(brightness = v) } })
                                    StudioSlider("Contrast", c.contrast, -100f..100f, { v -> patchClip { it.copy(contrast = v) } })
                                    StudioSlider("Saturation", c.saturation, -100f..100f, { v -> patchClip { it.copy(saturation = v) } })
                                    StudioSlider("Exposure", c.exposure, -100f..100f, { v -> patchClip { it.copy(exposure = v) } })
                                    StudioSlider("Temperature", c.temperature, -100f..100f, { v -> patchClip { it.copy(temperature = v) } })
                                    StudioSlider("Tint", c.tint, -100f..100f, { v -> patchClip { it.copy(tint = v) } })
                                    StudioSlider("Highlights", c.highlights, -100f..100f, { v -> patchClip { it.copy(highlights = v) } })
                                    StudioSlider("Shadows", c.shadows, -100f..100f, { v -> patchClip { it.copy(shadows = v) } })
                                    StudioSlider("Gamma", c.gamma, -100f..100f, { v -> patchClip { it.copy(gamma = v) } })
                                }
                            }
                            VideoToolTab.EFFECTS -> {
                                val c = selectedClip
                                if (c != null) {
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        VideoEffectType.entries.forEach { fx ->
                                            StudioChip(fx.label, c.effect == fx, {
                                                onUpdateState(true) { st -> st.copy(clips = st.clips.map { if (it.id == c.id) it.copy(effect = fx) else it }) }
                                            })
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Stabilization Margin Preview", style = MaterialTheme.typography.titleSmall)
                                            Text("Applies subtle edge-crop lock to reduce handheld jitter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = videoState.stabilizationPreview,
                                            onCheckedChange = { on -> onUpdateState(true) { it.copy(stabilizationPreview = on) } },
                                        )
                                    }
                                }
                            }
                            VideoToolTab.TRANSITIONS -> {
                                val c = selectedClip
                                if (c != null) {
                                    Text("Transition Out From Selected Clip", style = MaterialTheme.typography.titleSmall)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TransitionType.entries.forEach { tr ->
                                            StudioChip(tr.label, c.transitionAfter == tr, {
                                                onUpdateState(true) { st -> st.copy(clips = st.clips.map { if (it.id == c.id) it.copy(transitionAfter = tr) else it }) }
                                            })
                                        }
                                    }
                                    StudioSlider("Duration", c.transitionDurationMs / 1000f, 0.2f..2.0f, { d ->
                                        onUpdateState(false) { st -> st.copy(clips = st.clips.map { if (it.id == c.id) it.copy(transitionDurationMs = (d * 1000f).toLong()) else it }) }
                                    }, defaultValue = 0.6f, suffix = "s", precision = 1)
                                }
                            }
                            VideoToolTab.SUBTITLES -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            val item = SubtitleItem(
                                                text = "Your caption",
                                                startMs = playheadMs,
                                                endMs = (playheadMs + 3000L).coerceAtMost(totalDurationMs.coerceAtLeast(3000L)),
                                            )
                                            onUpdateState(true) { it.copy(subtitles = it.subtitles + item) }
                                            selectedSubId = item.id
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Subtitle")
                                    }
                                    OutlinedButton(onClick = onImportSrt, modifier = Modifier.weight(1f).height(48.dp)) {
                                        Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Import SRT")
                                    }
                                }
                                val activeSub = videoState.subtitles.firstOrNull { it.id == selectedSubId } ?: videoState.subtitles.lastOrNull()
                                if (activeSub != null) {
                                    fun patchSub(rec: Boolean = false, fn: (SubtitleItem) -> SubtitleItem) {
                                        onUpdateState(rec) { st ->
                                            st.copy(subtitles = st.subtitles.map { if (it.id == activeSub.id) fn(it) else it })
                                        }
                                    }
                                    OutlinedTextField(
                                        value = activeSub.text,
                                        onValueChange = { txt -> patchSub { it.copy(text = txt) } },
                                        label = { Text("Subtitle Text") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SubtitleAnimation.entries.forEach { a ->
                                            StudioChip(a.label, activeSub.animation == a, { patchSub(true) { it.copy(animation = a) } })
                                        }
                                    }
                                    StudioColorSwatchRow(activeSub.colorArgb, { col -> patchSub(true) { it.copy(colorArgb = col) } })
                                    StudioSlider("Start Time", activeSub.startMs / 1000f, 0f..(totalDurationMs / 1000f).coerceAtLeast(1f), { v ->
                                        patchSub { it.copy(startMs = (v * 1000f).toLong()) }
                                    }, suffix = "s", precision = 1)
                                    StudioSlider("End Time", activeSub.endMs / 1000f, 0.2f..(totalDurationMs / 1000f).coerceAtLeast(1f), { v ->
                                        patchSub { it.copy(endMs = (v * 1000f).toLong().coerceAtLeast(it.startMs + 200L)) }
                                    }, suffix = "s", precision = 1)
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateState(true) { it.copy(subtitles = it.subtitles.filterNot { x -> x.id == activeSub.id }) }
                                            selectedSubId = null
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) { Text("Delete Subtitle") }
                                }
                            }
                            VideoToolTab.OVERLAYS -> {
                                val emojis = listOf("🎬", "🔥", "✨", "⭐", "❤️", "📍", "🎵", "⚡")
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    emojis.forEach { em ->
                                        Surface(
                                            onClick = {
                                                onUpdateState(true) {
                                                    it.copy(
                                                        overlays = it.overlays + VideoOverlaySticker(
                                                            emoji = em,
                                                            startMs = playheadMs,
                                                            endMs = (playheadMs + 3500L).coerceAtMost(totalDurationMs.coerceAtLeast(3500L)),
                                                        )
                                                    )
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) { Text(em, fontSize = 22.sp) }
                                        }
                                    }
                                }
                                videoState.overlays.forEach { ov ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${ov.emoji}  ${formatDuration(ov.startMs)} → ${formatDuration(ov.endMs)}", style = TimecodeTextStyle)
                                            IconButton(onClick = { onUpdateState(true) { it.copy(overlays = it.overlays.filterNot { x -> x.id == ov.id }) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Remove overlay", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            VideoToolTab.AUDIO -> {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Mute Original Video Audio", style = MaterialTheme.typography.titleSmall)
                                    Switch(
                                        checked = videoState.muteOriginalAudio,
                                        onCheckedChange = { m -> onUpdateState(true) { it.copy(muteOriginalAudio = m) } },
                                    )
                                }
                                Button(onClick = onImportAudioBed, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add Background Music")
                                }
                                videoState.audioTracks.forEach { bed ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(bed.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                                                IconButton(onClick = { onUpdateState(true) { it.copy(audioTracks = it.audioTracks.filterNot { x -> x.id == bed.id }) } }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove music", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            StudioSlider("Volume", bed.volume * 100f, 0f..150f, { v ->
                                                onUpdateState(false) { st ->
                                                    st.copy(audioTracks = st.audioTracks.map { if (it.id == bed.id) it.copy(volume = v / 100f) else it })
                                                }
                                            }, defaultValue = 80f, suffix = "%")
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoClipPreviewPlayer(
    clip: VideoClipItem,
    seekMs: Long,
    isPlaying: Boolean,
    muteAll: Boolean,
    modifier: Modifier = Modifier,
) {
    var mpRef by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(clip.path) {
        onDispose { mpRef = null }
    }

    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setOnPreparedListener { mp ->
                    mpRef = mp
                    mp.isLooping = false
                    val vol = if (muteAll || clip.isMuted) 0f else clip.volume.coerceIn(0f, 1f)
                    mp.setVolume(vol, vol)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        runCatching { mp.playbackParams = PlaybackParams().setSpeed(clip.speed.coerceIn(0.25f, 3.0f)) }
                    }
                    mp.seekTo(seekMs.toInt())
                    if (isPlaying) start()
                }
            }
        },
        update = { view ->
            val currentTag = view.tag as? String
            if (currentTag != clip.path) {
                view.tag = clip.path
                runCatching { view.setVideoPath(clip.path) }
            }
            mpRef?.let { mp ->
                runCatching {
                    val vol = if (muteAll || clip.isMuted) 0f else clip.volume.coerceIn(0f, 1f)
                    mp.setVolume(vol, vol)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        mp.playbackParams = PlaybackParams().setSpeed(clip.speed.coerceIn(0.25f, 3.0f))
                    }
                }
            }
            if (isPlaying && !view.isPlaying) {
                runCatching { view.seekTo(seekMs.toInt()); view.start() }
            } else if (!isPlaying && view.isPlaying) {
                runCatching { view.pause() }
            } else if (!isPlaying) {
                val delta = kotlin.math.abs(view.currentPosition - seekMs.toInt())
                if (delta > 250) runCatching { view.seekTo(seekMs.toInt()) }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun MultiTrackTimeline(
    videoState: VideoEditState,
    clipThumbnails: Map<String, List<Bitmap>>,
    selectedClipId: String?,
    playheadMs: Long,
    pxPerSec: Float,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
) {
    val totalMs = videoState.totalDurationMs.coerceAtLeast(3000L)
    val totalWidthDp = ((totalMs / 1000f) * pxPerSec).coerceAtLeast(320f).dp
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1015))
            .padding(vertical = 6.dp),
    ) {
        // Scrubbable Seek Slider synced to playhead
        Slider(
            value = playheadMs.toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..totalMs.toFloat(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(26.dp),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 12.dp),
        ) {
            Column(
                modifier = Modifier.width(totalWidthDp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Ruler Timecodes
                Row(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    val secs = (totalMs / 1000L).toInt() + 1
                    for (s in 0..secs step 2) {
                        Text(
                            text = "${s}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF7B8294),
                            modifier = Modifier.width((pxPerSec * 2f).dp),
                        )
                    }
                }

                // Video Track
                Row(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    videoState.clips.forEach { clip ->
                        val wDp = ((clip.effectiveDurationMs / 1000f) * pxPerSec).coerceAtLeast(52f).dp
                        val isSel = clip.id == selectedClipId
                        val thumbs = clipThumbnails[clip.id].orEmpty()
                        Box(
                            modifier = Modifier
                                .width(wDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TrackVideoColor.copy(alpha = 0.25f))
                                .border(
                                    width = if (isSel) 2.dp else 1.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else TrackVideoColor,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable { onSelectClip(clip.id) },
                        ) {
                            if (thumbs.isNotEmpty()) {
                                Row(Modifier.fillMaxSize()) {
                                    thumbs.forEach { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                        )
                                    }
                                }
                            } else if (clip.isFreezeFrame) {
                                AsyncImage(
                                    model = File(clip.path),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Text(
                                text = clip.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .background(Color.Black.copy(0.65f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp),
                            )
                        }
                    }
                }

                // Subtitle / Text Track
                if (videoState.subtitles.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                        videoState.subtitles.forEach { sub ->
                            val startDp = ((sub.startMs / 1000f) * pxPerSec).dp
                            val wDp = (((sub.endMs - sub.startMs).coerceAtLeast(300L) / 1000f) * pxPerSec).coerceAtLeast(36f).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = startDp)
                                    .width(wDp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TrackTextColor.copy(alpha = 0.85f))
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(sub.text, style = MaterialTheme.typography.labelSmall, color = Color.Black, maxLines = 1)
                            }
                        }
                    }
                }

                // Audio Track Bed
                if (videoState.audioTracks.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        videoState.audioTracks.forEach { bed ->
                            val wDp = (((bed.trimEndMs - bed.trimStartMs).coerceAtLeast(500L) / 1000f) * pxPerSec).coerceAtLeast(60f).dp
                            Box(
                                modifier = Modifier
                                    .width(wDp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TrackAudioColor.copy(alpha = 0.35f))
                                    .border(1.dp, TrackAudioColor, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(bed.title, style = MaterialTheme.typography.labelSmall, color = TrackAudioColor, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Vertical Playhead Indicator
            val playheadX = ((playheadMs / 1000f) * pxPerSec).dp
            Box(
                modifier = Modifier
                    .offset(x = playheadX)
                    .width(2.dp)
                    .height(if (videoState.subtitles.isNotEmpty() || videoState.audioTracks.isNotEmpty()) 112.dp else 72.dp)
                    .background(Color(0xFFFF5C6C)),
            )
        }
    }
}

private fun splitClipAtPlayhead(
    state: VideoEditState,
    playheadMs: Long,
    onUpdate: (Boolean, (VideoEditState) -> VideoEditState) -> Unit,
) {
    var acc = 0L
    for ((idx, c) in state.clips.withIndex()) {
        val end = acc + c.effectiveDurationMs
        if (playheadMs > acc + 250L && playheadMs < end - 250L) {
            val splitSrcMs = c.trimStartMs + ((playheadMs - acc) * c.speed).toLong()
            val first = c.copy(trimEndMs = splitSrcMs)
            val second = c.copy(
                id = UUID.randomUUID().toString(),
                title = "${c.title} B",
                trimStartMs = splitSrcMs,
            )
            onUpdate(true) { st ->
                val list = st.clips.toMutableList()
                list[idx] = first
                list.add(idx + 1, second)
                st.copy(clips = list)
            }
            return
        }
        acc = end
    }
}
