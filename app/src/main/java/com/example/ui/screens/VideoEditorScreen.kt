package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.ui.theme.LuminousAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.viewmodel.formatDuration
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

@Composable
fun VideoEditorScreen(
    title: String,
    videoState: VideoEditState,
    clipThumbnails: Map<String, List<Bitmap>>,
    canUndo: Boolean,
    canRedo: Boolean,
    canPasteClip: Boolean,
    onUpdateState: (Boolean, (VideoEditState) -> VideoEditState) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportVideo: () -> Unit,
    onReplaceClip: (String) -> Unit,
    onCopyClip: (VideoClipItem) -> Unit,
    onPasteClip: () -> Unit,
    onCopyClipThumbnails: (String, String) -> Unit = { _, _ -> },
    onImportImageOverlay: () -> Unit,
    onImportVideoOverlay: () -> Unit,
    onImportAudioBed: () -> Unit,
    onAddVoiceOver: (File) -> Unit,
    onImportSrt: () -> Unit,
    onExportSrt: () -> Unit,
    onCaptureFreezeFrame: (VideoClipItem, Long) -> Unit,
    onSaveFrameSnapshot: (VideoClipItem, Long) -> Unit,
    onExtractAudioToStudio: (VideoClipItem) -> Unit,
    onExport: () -> Unit,
    onMessage: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var timelineZoom by remember { mutableFloatStateOf(52f) }
    var previewMaxSide by remember { mutableStateOf(640) }
    var activeCategory by remember { mutableStateOf(VideoToolCategory.EDIT) }
    var panelExpanded by remember { mutableStateOf(true) }

    var selectedClipId by remember { mutableStateOf<String?>(null) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var selectedSubtitleId by remember { mutableStateOf<String?>(null) }
    var selectedOverlayId by remember { mutableStateOf<String?>(null) }
    var selectedAudioId by remember { mutableStateOf<String?>(null) }

    val totalDurationMs = videoState.totalDurationMs

    // Keep selection valid
    LaunchedEffect(videoState.clips) {
        if (selectedClipId == null || videoState.clips.none { it.id == selectedClipId }) {
            selectedClipId = videoState.clips.firstOrNull()?.id
        }
        if (playheadMs > totalDurationMs && totalDurationMs > 0L) {
            playheadMs = totalDurationMs
        }
    }

    // Master playback clock (smooth ~30fps tick across multi-clip timeline)
    LaunchedEffect(isPlaying, totalDurationMs) {
        if (!isPlaying || totalDurationMs <= 0L) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (isPlaying) {
            delay(33L)
            val now = System.currentTimeMillis()
            val dt = (now - lastTick).coerceIn(10L, 120L)
            lastTick = now
            val next = playheadMs + dt
            if (next >= totalDurationMs) {
                playheadMs = 0L
                isPlaying = false
            } else {
                playheadMs = next
            }
        }
    }

    val activeWindow = remember(videoState, playheadMs) { resolveActiveClipWindow(videoState, playheadMs) }
    val selectedClip = remember(videoState.clips, selectedClipId, activeWindow) {
        videoState.clips.firstOrNull { it.id == selectedClipId } ?: activeWindow?.clip
    }
    val selectedWindow = remember(videoState.clips, selectedClip) {
        if (selectedClip == null) null
        else {
            var cursor = 0L
            var found: ActiveClipWindow? = null
            videoState.clips.forEachIndexed { idx, c ->
                val end = cursor + c.effectiveDurationMs
                if (c.id == selectedClip.id) found = ActiveClipWindow(c, idx, cursor, end)
                cursor = end
            }
            found
        }
    }
    val selectedLocalProgress = if (selectedWindow != null) {
        ((playheadMs - selectedWindow.startMs).toFloat() / selectedWindow.durationMs).coerceIn(0f, 1f)
    } else 0f

    fun updateSelectedClip(fn: (VideoClipItem) -> VideoClipItem) {
        val target = selectedClip ?: return
        if (videoState.videoTrackLocked) {
            onMessage("Video track is locked")
            return
        }
        onUpdateState(true) { st ->
            st.copy(clips = st.clips.map { if (it.id == target.id) fn(it) else it })
        }
    }

    fun splitClipAtPlayhead() {
        val win = activeWindow ?: return
        if (videoState.videoTrackLocked) {
            onMessage("Video track is locked")
            return
        }
        val offset = playheadMs - win.startMs
        if (offset < 250L || win.durationMs - offset < 250L) {
            onMessage("Move playhead away from clip edges to split")
            return
        }
        val progress = (offset.toFloat() / win.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val mapped = com.example.engine.VideoFrameRenderer.mapSpeedCurveProgress(win.clip, progress)
        val srcSpan = (win.clip.trimEndMs - win.clip.trimStartMs).coerceAtLeast(200L)
        val srcSplit = if (win.clip.isReversed) {
            (win.clip.trimEndMs - (mapped * srcSpan).toLong()).coerceIn(win.clip.trimStartMs + 100L, win.clip.trimEndMs - 100L)
        } else {
            (win.clip.trimStartMs + (mapped * srcSpan).toLong()).coerceIn(win.clip.trimStartMs + 100L, win.clip.trimEndMs - 100L)
        }
        val left = win.clip.copy(trimEndMs = srcSplit)
        val right = win.clip.copy(id = UUID.randomUUID().toString(), trimStartMs = srcSplit)
        onUpdateState(true) { st ->
            val list = st.clips.toMutableList()
            list[win.clipIndex] = left
            list.add(win.clipIndex + 1, right)
            st.copy(clips = list)
        }
        onCopyClipThumbnails(win.clip.id, right.id)
        selectedClipId = right.id
        onMessage("Clip split")
    }

    val visibleCategories = remember(videoState.quickEditMode) {
        if (videoState.quickEditMode) {
            listOf(
                VideoToolCategory.EDIT,
                VideoToolCategory.FILTERS,
                VideoToolCategory.ADJUST,
                VideoToolCategory.SPEED,
                VideoToolCategory.TEXT,
                VideoToolCategory.AUDIO,
                VideoToolCategory.CAPTIONS,
                VideoToolCategory.CHROMA,
            )
        } else {
            VideoToolCategory.entries
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(contentPadding),
    ) {
        // 1. Top Studio Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${videoState.clips.size} clip${if (videoState.clips.size == 1) "" else "s"} • ${formatDuration(totalDurationMs)}",
                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("video_undo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("video_redo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", tint = if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                }
                IconButton(onClick = onSave, modifier = Modifier.testTag("video_save_button")) {
                    Icon(Icons.Rounded.BookmarkBorder, contentDescription = "Save project")
                }
                Button(
                    onClick = onExport,
                    enabled = videoState.clips.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LuminousAmber, contentColor = ObsidianBg),
                    modifier = Modifier.height(36.dp).testTag("video_export_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Live GPU Video Preview Area
        VideoEditorPreview(
            state = videoState,
            activeWindow = activeWindow,
            playheadMs = playheadMs,
            isPlaying = isPlaying,
            isFullscreen = isFullscreen,
            previewMaxSide = previewMaxSide,
            selectedTextId = selectedTextId,
            selectedSubtitleId = selectedSubtitleId,
            selectedOverlayId = selectedOverlayId,
            onToggleFullscreen = { isFullscreen = !isFullscreen },
            onToggleCompare = { onUpdateState(false) { it.copy(beforeAfterCompare = !it.beforeAfterCompare) } },
            onImportVideo = onImportVideo,
            onDragTextLayer = { id, dx, dy ->
                onUpdateState(false) { st ->
                    st.copy(textLayers = st.textLayers.map {
                        if (it.id == id) it.copy(xFraction = (it.xFraction + dx).coerceIn(0.05f, 0.95f), yFraction = (it.yFraction + dy).coerceIn(0.05f, 0.95f))
                        else it
                    })
                }
            },
            onDragSubtitle = { id, dx, dy ->
                onUpdateState(false) { st ->
                    st.copy(subtitles = st.subtitles.map {
                        if (it.id == id) it.copy(xFraction = (it.xFraction + dx).coerceIn(0.05f, 0.95f), yFraction = (it.yFraction + dy).coerceIn(0.05f, 0.95f))
                        else it
                    })
                }
            },
            onDragOverlay = { id, dx, dy ->
                onUpdateState(false) { st ->
                    st.copy(overlays = st.overlays.map {
                        if (it.id == id) it.copy(xFraction = (it.xFraction + dx).coerceIn(0.05f, 0.95f), yFraction = (it.yFraction + dy).coerceIn(0.05f, 0.95f))
                        else it
                    })
                }
            },
            onPreviewError = { onMessage(it) },
            modifier = if (isFullscreen) Modifier.weight(1f) else Modifier.weight(0.95f),
        )

        if (!isFullscreen) {
            // 3. Compact Transport & Editing Toolbar
            Surface(
                color = StudioSurfaceElevated,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = LuminousAmber,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable {
                                        if (videoState.clips.isEmpty()) onImportVideo()
                                        else isPlaying = !isPlaying
                                    }
                                    .testTag("video_play_pause_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = ObsidianBg,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${formatDuration(playheadMs)} / ${formatDuration(totalDurationMs)}",
                                style = TimecodeTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isMuted = videoState.muteOriginalAudio && videoState.audioTrackMuted
                            IconButton(
                                onClick = {
                                    val next = !isMuted
                                    onUpdateState(false) { it.copy(muteOriginalAudio = next, audioTrackMuted = next) }
                                },
                                modifier = Modifier.testTag("video_mute_toggle"),
                            ) {
                                Icon(
                                    if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute audio" else "Mute audio",
                                    tint = if (isMuted) com.example.ui.theme.StudioCoral else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ObsidianBg,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clickable {
                                        previewMaxSide = when (previewMaxSide) {
                                            360 -> 640
                                            640 -> 960
                                            else -> 360
                                        }
                                    }
                                    .padding(horizontal = 2.dp),
                            ) {
                                Text(
                                    when (previewMaxSide) { 360 -> "LOW"; 640 -> "MED"; else -> "HD" },
                                    style = TimecodeTextStyle.copy(fontSize = 9.sp),
                                    color = PrecisionCyan,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
                                )
                            }
                            IconButton(onClick = { isPlaying = false; playheadMs = (playheadMs - 33L).coerceAtLeast(0L) }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous frame", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { isPlaying = false; playheadMs = (playheadMs + 33L).coerceAtMost(totalDurationMs) }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next frame", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { splitClipAtPlayhead() }, enabled = videoState.clips.isNotEmpty(), modifier = Modifier.testTag("video_split_button")) {
                                Icon(Icons.Rounded.ContentCut, contentDescription = "Split clip at playhead", modifier = Modifier.size(18.dp), tint = LuminousAmber)
                            }
                            IconButton(onClick = { timelineZoom = (timelineZoom - 14f).coerceAtLeast(24f) }) {
                                Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out timeline", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { timelineZoom = (timelineZoom + 14f).coerceAtMost(140f) }) {
                                Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in timeline", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Precision scrub bar synced with multi-track timeline
                    if (totalDurationMs > 0L) {
                        Slider(
                            value = playheadMs.toFloat().coerceIn(0f, totalDurationMs.toFloat()),
                            onValueChange = { isPlaying = false; playheadMs = it.toLong() },
                            valueRange = 0f..totalDurationMs.toFloat().coerceAtLeast(100f),
                            colors = SliderDefaults.colors(
                                thumbColor = LuminousAmber,
                                activeTrackColor = LuminousAmber,
                                inactiveTrackColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 10.dp),
                        )
                    }
                }
            }

            // 4. Professional Multi-Track Timeline
            VideoEditorTimeline(
                state = videoState,
                clipThumbnails = clipThumbnails,
                playheadMs = playheadMs,
                zoomPxPerSec = timelineZoom,
                selectedClipId = selectedClip?.id,
                selectedTextId = selectedTextId,
                selectedSubtitleId = selectedSubtitleId,
                selectedOverlayId = selectedOverlayId,
                selectedAudioId = selectedAudioId,
                onSeek = { isPlaying = false; playheadMs = it },
                onSelectClip = { id ->
                    selectedClipId = id
                    activeCategory = VideoToolCategory.EDIT
                    panelExpanded = true
                },
                onSelectTransition = { id ->
                    selectedClipId = id
                    activeCategory = VideoToolCategory.TRANSITIONS
                    panelExpanded = true
                },
                onSelectText = { id ->
                    selectedTextId = id
                    activeCategory = VideoToolCategory.TEXT
                    panelExpanded = true
                },
                onSelectSubtitle = { id ->
                    selectedSubtitleId = id
                    activeCategory = VideoToolCategory.CAPTIONS
                    panelExpanded = true
                },
                onSelectOverlay = { id ->
                    selectedOverlayId = id
                    activeCategory = VideoToolCategory.OVERLAY
                    panelExpanded = true
                },
                onSelectAudio = { id ->
                    selectedAudioId = id
                    activeCategory = VideoToolCategory.AUDIO
                    panelExpanded = true
                },
                onAddClip = onImportVideo,
                onToggleVideoVisible = { onUpdateState(false) { it.copy(videoTrackVisible = !it.videoTrackVisible) } },
                onToggleVideoLocked = { onUpdateState(false) { it.copy(videoTrackLocked = !it.videoTrackLocked) } },
                onToggleOverlayVisible = { onUpdateState(false) { it.copy(overlayTrackVisible = !it.overlayTrackVisible) } },
                onToggleTextVisible = { onUpdateState(false) { it.copy(textTrackVisible = !it.textTrackVisible) } },
                onToggleCaptionVisible = { onUpdateState(false) { it.copy(captionTrackVisible = !it.captionTrackVisible) } },
                onToggleAudioMuted = { onUpdateState(false) { it.copy(audioTrackMuted = !it.audioTrackMuted) } },
            )

            // 5. Expandable Contextual Tool Panel
            Surface(
                color = StudioSurface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (panelExpanded) Modifier.weight(0.75f) else Modifier),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Panel header bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { panelExpanded = !panelExpanded }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(activeCategory.label, style = MaterialTheme.typography.titleSmall, color = LuminousAmber, fontWeight = FontWeight.SemiBold)
                            if (videoState.quickEditMode) {
                                Surface(shape = RoundedCornerShape(6.dp), color = PrecisionCyan.copy(alpha = 0.2f)) {
                                    Text("QuickEdit", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = PrecisionCyan, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (videoState.snapEnabled) "Snap ON" else "Snap OFF",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (videoState.snapEnabled) PrecisionCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { onUpdateState(false) { it.copy(snapEnabled = !it.snapEnabled) } },
                            )
                            Icon(
                                if (panelExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = "Toggle tool panel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (panelExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            when (activeCategory) {
                                VideoToolCategory.EDIT -> {
                                    if (selectedClip != null) {
                                        EditClipPanel(
                                            clip = selectedClip,
                                            canPaste = canPasteClip,
                                            onUpdateClip = ::updateSelectedClip,
                                            onSplit = ::splitClipAtPlayhead,
                                            onDuplicate = {
                                                val copy = selectedClip.copy(id = UUID.randomUUID().toString())
                                                onUpdateState(true) { st ->
                                                    val idx = st.clips.indexOfFirst { it.id == selectedClip.id }
                                                    val list = st.clips.toMutableList()
                                                    if (idx >= 0) list.add(idx + 1, copy) else list.add(copy)
                                                    st.copy(clips = list)
                                                }
                                                onCopyClipThumbnails(selectedClip.id, copy.id)
                                                selectedClipId = copy.id
                                            },
                                            onCopy = { onCopyClip(selectedClip) },
                                            onPaste = onPasteClip,
                                            onDelete = {
                                                onUpdateState(true) { st -> st.copy(clips = st.clips.filterNot { it.id == selectedClip.id }) }
                                                selectedClipId = null
                                            },
                                            onReplace = { onReplaceClip(selectedClip.id) },
                                            onMoveLeft = {
                                                onUpdateState(true) { st ->
                                                    val idx = st.clips.indexOfFirst { it.id == selectedClip.id }
                                                    if (idx > 0) {
                                                        val list = st.clips.toMutableList()
                                                        java.util.Collections.swap(list, idx, idx - 1)
                                                        st.copy(clips = list)
                                                    } else st
                                                }
                                            },
                                            onMoveRight = {
                                                onUpdateState(true) { st ->
                                                    val idx = st.clips.indexOfFirst { it.id == selectedClip.id }
                                                    if (idx in 0 until st.clips.lastIndex) {
                                                        val list = st.clips.toMutableList()
                                                        java.util.Collections.swap(list, idx, idx + 1)
                                                        st.copy(clips = list)
                                                    } else st
                                                }
                                            },
                                            onFreezeFrame = {
                                                val srcT = selectedClip.trimStartMs + (selectedLocalProgress * (selectedClip.trimEndMs - selectedClip.trimStartMs)).toLong()
                                                onCaptureFreezeFrame(selectedClip, srcT)
                                            },
                                            onExtractAudio = { onExtractAudioToStudio(selectedClip) },
                                        )
                                    } else NoClipHint(onImportVideo)
                                }
                                VideoToolCategory.ADJUST -> if (selectedClip != null) AdjustPanel(selectedClip, ::updateSelectedClip) else NoClipHint(onImportVideo)
                                VideoToolCategory.FILTERS -> if (selectedClip != null) {
                                    val baseThumb = clipThumbnails[selectedClip.id]?.firstOrNull()
                                    FiltersPanel(
                                        state = videoState,
                                        clip = selectedClip,
                                        baseThumb = baseThumb,
                                        onUpdateClip = ::updateSelectedClip,
                                        onToggleFavorite = { name ->
                                            onUpdateState(false) { st ->
                                                val next = if (name in st.favoriteFilters) st.favoriteFilters - name else st.favoriteFilters + name
                                                st.copy(favoriteFilters = next)
                                            }
                                        },
                                        onToggleCompare = { onUpdateState(false) { it.copy(beforeAfterCompare = !it.beforeAfterCompare) } },
                                    )
                                } else NoClipHint(onImportVideo)
                                VideoToolCategory.EFFECTS -> if (selectedClip != null) EffectsPanel(selectedClip, ::updateSelectedClip) else NoClipHint(onImportVideo)
                                VideoToolCategory.TRANSITIONS -> if (selectedClip != null) {
                                    TransitionsPanel(
                                        clip = selectedClip,
                                        onUpdateClip = ::updateSelectedClip,
                                        onApplyToAll = { type, dur ->
                                            onUpdateState(true) { st ->
                                                st.copy(clips = st.clips.map { it.copy(transitionAfter = type, transitionDurationMs = dur) })
                                            }
                                            onMessage("Applied ${type.label} transition to all clips")
                                        },
                                    )
                                } else NoClipHint(onImportVideo)
                                VideoToolCategory.SPEED -> if (selectedClip != null) {
                                    SpeedPanel(
                                        clip = selectedClip,
                                        onUpdateClip = ::updateSelectedClip,
                                        onFreezeFrame = {
                                            val srcT = selectedClip.trimStartMs + (selectedLocalProgress * (selectedClip.trimEndMs - selectedClip.trimStartMs)).toLong()
                                            onCaptureFreezeFrame(selectedClip, srcT)
                                        },
                                    )
                                } else NoClipHint(onImportVideo)
                                VideoToolCategory.ANIMATION -> if (selectedClip != null) KeyframeAnimationPanel(selectedClip, selectedLocalProgress, ::updateSelectedClip) else NoClipHint(onImportVideo)
                                VideoToolCategory.MASK -> if (selectedClip != null) MaskAndChromaPanel(selectedClip, ::updateSelectedClip) else NoClipHint(onImportVideo)
                                VideoToolCategory.CANVAS -> CanvasPanel(videoState) { fn -> onUpdateState(true, fn) }
                                VideoToolCategory.TEXT -> TextLayersPanel(videoState, selectedTextId, playheadMs, { selectedTextId = it }) { fn -> onUpdateState(true, fn) }
                                VideoToolCategory.CAPTIONS -> CaptionsPanel(videoState, selectedSubtitleId, playheadMs, { selectedSubtitleId = it }, onImportSrt, onExportSrt) { fn -> onUpdateState(true, fn) }
                                VideoToolCategory.STICKERS -> StickersAndOverlayPanel(videoState, selectedOverlayId, playheadMs, showPipFocus = false, { selectedOverlayId = it }, onImportImageOverlay, onImportVideoOverlay) { fn -> onUpdateState(true, fn) }
                                VideoToolCategory.OVERLAY -> StickersAndOverlayPanel(videoState, selectedOverlayId, playheadMs, showPipFocus = true, { selectedOverlayId = it }, onImportImageOverlay, onImportVideoOverlay) { fn -> onUpdateState(true, fn) }
                                VideoToolCategory.AUDIO -> VideoAudioPanel(
                                    state = videoState,
                                    activeClip = selectedClip,
                                    selectedAudioId = selectedAudioId,
                                    playheadMs = playheadMs,
                                    onSelectAudio = { selectedAudioId = it },
                                    onImportAudioBed = onImportAudioBed,
                                    onExtractAudio = { selectedClip?.let(onExtractAudioToStudio) },
                                    onVoiceOverRecorded = onAddVoiceOver,
                                    onMessage = onMessage,
                                    onUpdateState = { fn -> onUpdateState(true, fn) },
                                )
                                VideoToolCategory.CHROMA -> ChromaExclusivePanel(
                                    state = videoState,
                                    clip = selectedClip,
                                    onUpdateClip = ::updateSelectedClip,
                                    onUpdateState = { fn -> onUpdateState(true, fn) },
                                    onSaveSnapshot = {
                                        selectedClip?.let { c ->
                                            val srcT = c.trimStartMs + (selectedLocalProgress * (c.trimEndMs - c.trimStartMs)).toLong()
                                            onSaveFrameSnapshot(c, srcT)
                                        }
                                    },
                                    onStepBack = { isPlaying = false; playheadMs = (playheadMs - 33L).coerceAtLeast(0L) },
                                    onStepForward = { isPlaying = false; playheadMs = (playheadMs + 33L).coerceAtMost(totalDurationMs) },
                                )
                            }
                        }
                    }
                }
            }

            // 6. Bottom Main Editing Category Bar (All 14 categories + Chroma Exclusive Hub)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                visibleCategories.forEach { cat ->
                    val sel = activeCategory == cat
                    val icon = categoryIcon(cat)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) LuminousAmber.copy(alpha = 0.2f) else Color.Transparent,
                        border = if (sel) BorderStroke(1.dp, LuminousAmber) else null,
                        modifier = Modifier
                            .width(62.dp)
                            .height(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                activeCategory = cat
                                panelExpanded = true
                            }
                            .testTag("video_cat_${cat.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(2.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                icon,
                                contentDescription = cat.label,
                                tint = if (sel) LuminousAmber else if (cat == VideoToolCategory.CHROMA) PrecisionCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (sel) LuminousAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoClipHint(onImportVideo: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Import a video clip to edit this property.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onImportVideo, modifier = Modifier.height(40.dp)) { Text("Import") }
    }
}

private fun categoryIcon(cat: VideoToolCategory): ImageVector = when (cat) {
    VideoToolCategory.EDIT -> Icons.Rounded.ContentCut
    VideoToolCategory.AUDIO -> Icons.Rounded.MusicNote
    VideoToolCategory.TEXT -> Icons.Rounded.Title
    VideoToolCategory.STICKERS -> Icons.Rounded.EmojiEmotions
    VideoToolCategory.EFFECTS -> Icons.Rounded.AutoFixHigh
    VideoToolCategory.TRANSITIONS -> Icons.Rounded.SwapHoriz
    VideoToolCategory.FILTERS -> Icons.Rounded.FilterVintage
    VideoToolCategory.ADJUST -> Icons.Rounded.Tune
    VideoToolCategory.SPEED -> Icons.Rounded.Speed
    VideoToolCategory.ANIMATION -> Icons.Rounded.FlashOn
    VideoToolCategory.OVERLAY -> Icons.Rounded.Layers
    VideoToolCategory.MASK -> Icons.Rounded.Crop
    VideoToolCategory.CANVAS -> Icons.Rounded.AspectRatio
    VideoToolCategory.CAPTIONS -> Icons.Rounded.ClosedCaption
    VideoToolCategory.CHROMA -> Icons.Rounded.AutoAwesome
}
