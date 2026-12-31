package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TransitionType
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.ui.theme.LuminousAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.TrackAudioColor
import com.example.ui.theme.TrackOverlayColor
import com.example.ui.theme.TrackTextColor
import com.example.ui.theme.TrackVideoColor
import com.example.viewmodel.formatDuration
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun VideoEditorTimeline(
    state: VideoEditState,
    clipThumbnails: Map<String, List<Bitmap>>,
    playheadMs: Long,
    zoomPxPerSec: Float,
    selectedClipId: String?,
    selectedTextId: String?,
    selectedSubtitleId: String?,
    selectedOverlayId: String?,
    selectedAudioId: String?,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectTransition: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onSelectSubtitle: (String) -> Unit,
    onSelectOverlay: (String) -> Unit,
    onSelectAudio: (String) -> Unit,
    onAddClip: () -> Unit,
    onToggleVideoVisible: () -> Unit,
    onToggleVideoLocked: () -> Unit,
    onToggleOverlayVisible: () -> Unit,
    onToggleTextVisible: () -> Unit,
    onToggleCaptionVisible: () -> Unit,
    onToggleAudioMuted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val totalMs = state.totalDurationMs.coerceAtLeast(5000L)
    val dpPerSec = zoomPxPerSec.coerceIn(24f, 140f)
    val timelineWidthDp: Dp = ((totalMs / 1000f) * dpPerSec + 96f).dp
    val playheadOffsetDp: Dp = ((playheadMs.coerceIn(0L, totalMs) / 1000f) * dpPerSec).dp

    val snapPointsMs = remember(state.clips) {
        buildList {
            var c = 0L
            add(0L)
            state.clips.forEach {
                c += it.effectiveDurationMs
                add(c)
            }
        }
    }

    fun applySnap(rawMs: Long): Long {
        if (!state.snapEnabled) return rawMs.coerceIn(0L, totalMs)
        val nearest = snapPointsMs.minByOrNull { kotlin.math.abs(it - rawMs) }
        return if (nearest != null && kotlin.math.abs(nearest - rawMs) <= 180L) nearest
        else rawMs.coerceIn(0L, totalMs)
    }

    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Sticky left Track Control Column
            Column(
                modifier = Modifier
                    .width(50.dp)
                    .background(ObsidianBg.copy(alpha = 0.7f))
                    .padding(horizontal = 3.dp),
            ) {
                // Ruler spacer
                Box(modifier = Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                    Text("TRK", style = TimecodeTextStyle.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Video track header
                TrackHeaderRow(
                    icon = Icons.Rounded.Movie,
                    accent = TrackVideoColor,
                    height = 54.dp,
                    primaryOn = state.videoTrackVisible,
                    primaryIconOn = Icons.Rounded.Visibility,
                    primaryIconOff = Icons.Rounded.VisibilityOff,
                    onPrimary = onToggleVideoVisible,
                    secondaryOn = state.videoTrackLocked,
                    onSecondary = onToggleVideoLocked,
                )
                if (state.overlays.isNotEmpty()) {
                    TrackHeaderSimple(
                        icon = Icons.Rounded.Layers,
                        accent = TrackOverlayColor,
                        isOn = state.overlayTrackVisible,
                        onToggle = onToggleOverlayVisible,
                    )
                }
                if (state.textLayers.isNotEmpty()) {
                    TrackHeaderSimple(
                        icon = Icons.Rounded.Title,
                        accent = TrackTextColor,
                        isOn = state.textTrackVisible,
                        onToggle = onToggleTextVisible,
                    )
                }
                if (state.subtitles.isNotEmpty()) {
                    TrackHeaderSimple(
                        icon = Icons.Rounded.ClosedCaption,
                        accent = PrecisionCyan,
                        isOn = state.captionTrackVisible,
                        onToggle = onToggleCaptionVisible,
                    )
                }
                if (state.audioTracks.isNotEmpty()) {
                    TrackHeaderSimple(
                        icon = Icons.Rounded.GraphicEq,
                        accent = TrackAudioColor,
                        isOn = !state.audioTrackMuted,
                        onToggle = onToggleAudioMuted,
                        iconOn = Icons.Rounded.VolumeUp,
                        iconOff = Icons.Rounded.VolumeOff,
                    )
                }
            }

            // Scrollable Multi-Track Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
            ) {
                Column(modifier = Modifier.width(timelineWidthDp)) {
                    // 1. Timecode Ruler (tap anywhere to scrub playhead)
                    val secCount = ceil(totalMs / 1000f).toInt().coerceAtLeast(5)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(ObsidianBg.copy(alpha = 0.55f))
                            .pointerInput(totalMs, dpPerSec, state.snapEnabled) {
                                detectTapGestures { pos ->
                                    val dpClicked = with(density) { pos.x.toDp().value }
                                    val targetMs = ((dpClicked / dpPerSec) * 1000f).toLong()
                                    onSeek(applySnap(targetMs))
                                }
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pxPerSec = with(density) { dpPerSec.dp.toPx() }
                            for (s in 0..secCount) {
                                val x = s * pxPerSec
                                drawLine(
                                    color = Color(0xFF4F5666),
                                    start = Offset(x, size.height - 9.dp.toPx()),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.5f,
                                )
                                val halfX = x + pxPerSec * 0.5f
                                if (dpPerSec >= 38f) {
                                    drawLine(
                                        color = Color(0xFF2B3040),
                                        start = Offset(halfX, size.height - 5.dp.toPx()),
                                        end = Offset(halfX, size.height),
                                        strokeWidth = 1f,
                                    )
                                }
                            }
                        }
                        for (s in 0..secCount) {
                            val step = if (dpPerSec < 42f) 2 else 1
                            if (s % step == 0) {
                                Text(
                                    text = "%d:%02d".format(s / 60, s % 60),
                                    style = TimecodeTextStyle.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.offset(x = (s * dpPerSec + 2f).dp, y = 2.dp),
                                )
                            }
                        }
                    }

                    // 2. Main Video Clips Track + Transition Junction Badges + Keyframe Diamonds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        state.clips.forEachIndexed { idx, clip ->
                            val clipW = ((clip.effectiveDurationMs / 1000f) * dpPerSec).coerceAtLeast(48f).dp
                            val isSelected = clip.id == selectedClipId
                            val thumbs = clipThumbnails[clip.id].orEmpty()

                            Box(
                                modifier = Modifier
                                    .width(clipW)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrackVideoColor.copy(alpha = if (state.videoTrackVisible) 0.28f else 0.1f))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) LuminousAmber else TrackVideoColor.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .clickable { onSelectClip(clip.id) }
                                    .testTag("timeline_clip_${idx}"),
                            ) {
                                // Real Thumbnail Filmstrip
                                if (thumbs.isNotEmpty() && state.videoTrackVisible) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        val count = (clipW.value / 38f).roundToInt().coerceIn(1, 14)
                                        for (ti in 0 until count) {
                                            val bmp = thumbs[(ti * thumbs.size) / count]
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                alpha = if (clip.isMuted) 0.78f else 0.92f,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                            )
                                        }
                                    }
                                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
                                } else if (state.videoTrackVisible) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.32f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                // Top clip label + duration
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        clip.title,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Text(
                                        formatDuration(clip.effectiveDurationMs),
                                        style = TimecodeTextStyle.copy(fontSize = 8.sp),
                                        color = LuminousAmber,
                                    )
                                }

                                // Bottom micro-badges (Speed / Reverse / Freeze / FX / Filter)
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (clip.speed != 1f) MiniTag("${"%.1f".format(clip.speed)}×", LuminousAmber)
                                    if (clip.isReversed) MiniTag("REV", StudioCoral)
                                    if (clip.isFreezeFrame) MiniTag("FRZ", PrecisionCyan)
                                    if (clip.effect != VideoEffectType.NONE) MiniTag("FX", TrackOverlayColor)
                                }

                                // Keyframe Diamond Markers ◆
                                if (clip.keyframes.isNotEmpty()) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        clip.keyframes.forEach { kf ->
                                            val x = kf.timeFraction.coerceIn(0.03f, 0.97f) * size.width
                                            val y = size.height * 0.55f
                                            val r = 4.5.dp.toPx()
                                            val diamond = Path().apply {
                                                moveTo(x, y - r)
                                                lineTo(x + r, y)
                                                lineTo(x, y + r)
                                                lineTo(x - r, y)
                                                close()
                                            }
                                            drawPath(diamond, color = LuminousAmber)
                                        }
                                    }
                                }
                            }

                            // Clickable Transition Junction Badge between clips
                            if (idx < state.clips.lastIndex) {
                                val hasTr = clip.transitionAfter != TransitionType.NONE
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .fillMaxHeight()
                                        .clickable { onSelectTransition(clip.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = if (hasTr) LuminousAmber else StudioSurfaceHighest,
                                        border = BorderStroke(1.dp, if (hasTr) Color.White else MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.size(18.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.SwapHoriz,
                                                contentDescription = "Clip transition",
                                                tint = if (hasTr) ObsidianBg else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Inline Add Clip Button (+)
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioSurfaceElevated,
                            border = BorderStroke(1.dp, LuminousAmber.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .size(width = 40.dp, height = 46.dp)
                                .clickable { onAddClip() }
                                .testTag("timeline_add_clip_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add video clip", tint = LuminousAmber, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // 3. Overlay / PiP Track
                    if (state.overlays.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(26.dp).padding(vertical = 2.dp)) {
                            state.overlays.forEach { ov ->
                                val startDp = ((ov.startMs / 1000f) * dpPerSec).dp
                                val wDp = (((ov.endMs - ov.startMs).coerceAtLeast(300L) / 1000f) * dpPerSec).coerceAtLeast(36f).dp
                                val sel = ov.id == selectedOverlayId
                                TimelineBarChip(
                                    label = if (ov.kind == "VIDEO") "PiP" else if (ov.kind == "IMAGE") "IMG" else ov.emoji,
                                    color = TrackOverlayColor,
                                    selected = sel,
                                    visible = state.overlayTrackVisible,
                                    modifier = Modifier.offset(x = startDp).width(wDp).fillMaxHeight(),
                                    onClick = { onSelectOverlay(ov.id) },
                                )
                            }
                        }
                    }

                    // 4. Text / Titles Track
                    if (state.textLayers.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(26.dp).padding(vertical = 2.dp)) {
                            state.textLayers.forEach { tl ->
                                val startDp = ((tl.startMs / 1000f) * dpPerSec).dp
                                val wDp = (((tl.endMs - tl.startMs).coerceAtLeast(300L) / 1000f) * dpPerSec).coerceAtLeast(42f).dp
                                TimelineBarChip(
                                    label = tl.text,
                                    color = TrackTextColor,
                                    selected = tl.id == selectedTextId,
                                    visible = state.textTrackVisible,
                                    modifier = Modifier.offset(x = startDp).width(wDp).fillMaxHeight(),
                                    onClick = { onSelectText(tl.id) },
                                )
                            }
                        }
                    }

                    // 5. Subtitles / Captions Track
                    if (state.subtitles.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(26.dp).padding(vertical = 2.dp)) {
                            state.subtitles.forEach { sub ->
                                val startDp = ((sub.startMs / 1000f) * dpPerSec).dp
                                val wDp = (((sub.endMs - sub.startMs).coerceAtLeast(300L) / 1000f) * dpPerSec).coerceAtLeast(42f).dp
                                TimelineBarChip(
                                    label = sub.text,
                                    color = PrecisionCyan,
                                    selected = sub.id == selectedSubtitleId,
                                    visible = state.captionTrackVisible,
                                    modifier = Modifier.offset(x = startDp).width(wDp).fillMaxHeight(),
                                    onClick = { onSelectSubtitle(sub.id) },
                                )
                            }
                        }
                    }

                    // 6. Audio Track (Real Waveform Visualization)
                    if (state.audioTracks.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(32.dp).padding(vertical = 2.dp)) {
                            state.audioTracks.forEach { bed ->
                                val dur = (bed.trimEndMs - bed.trimStartMs).coerceAtLeast(400L)
                                val startDp = ((bed.startOffsetMs / 1000f) * dpPerSec).dp
                                val wDp = ((dur / 1000f) * dpPerSec).coerceAtLeast(48f).dp
                                val accent = if (bed.isVoiceOver) StudioCoral else TrackAudioColor
                                val sel = bed.id == selectedAudioId
                                Box(
                                    modifier = Modifier
                                        .offset(x = startDp)
                                        .width(wDp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accent.copy(alpha = if (bed.isMuted || state.audioTrackMuted) 0.12f else 0.28f))
                                        .border(
                                            if (sel) 1.5.dp else 1.dp,
                                            if (sel) LuminousAmber else accent.copy(alpha = 0.75f),
                                            RoundedCornerShape(6.dp),
                                        )
                                        .clickable { onSelectAudio(bed.id) },
                                ) {
                                    // Waveform bars
                                    if (bed.waveform.isNotEmpty()) {
                                        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
                                            val bars = bed.waveform.size
                                            val step = size.width / bars.coerceAtLeast(1)
                                            bed.waveform.forEachIndexed { bi, amp ->
                                                val bh = (amp.coerceIn(0.08f, 1f) * size.height)
                                                drawRoundRect(
                                                    color = accent.copy(alpha = if (bed.isMuted) 0.3f else 0.85f),
                                                    topLeft = Offset(bi * step, (size.height - bh) / 2f),
                                                    size = Size((step * 0.6f).coerceAtLeast(1.5f), bh),
                                                    cornerRadius = CornerRadius(2f, 2f),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        bed.title,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Vertical Amber Playhead Line spanning all tracks
                Box(
                    modifier = Modifier
                        .offset(x = playheadOffsetDp)
                        .width(2.dp)
                        .matchParentSize()
                        .background(LuminousAmber),
                )
                Box(
                    modifier = Modifier
                        .offset(x = playheadOffsetDp - 5.dp, y = 0.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(LuminousAmber)
                        .border(1.5.dp, ObsidianBg, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun TimelineBarChip(
    label: String,
    color: Color,
    selected: Boolean,
    visible: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = if (visible) 0.32f else 0.1f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) LuminousAmber else color.copy(alpha = 0.7f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 5.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (visible) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = Color.Black.copy(alpha = 0.7f),
        border = BorderStroke(0.5.dp, color),
    ) {
        Text(
            text,
            style = TimecodeTextStyle.copy(fontSize = 7.sp),
            color = color,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun TrackHeaderRow(
    icon: ImageVector,
    accent: Color,
    height: Dp,
    primaryOn: Boolean,
    primaryIconOn: ImageVector,
    primaryIconOff: ImageVector,
    onPrimary: () -> Unit,
    secondaryOn: Boolean,
    onSecondary: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().height(height).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(accent.copy(alpha = if (primaryOn) 0.2f else 0.08f))
                .clickable(onClick = onPrimary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (primaryOn) primaryIconOn else primaryIconOff,
                contentDescription = "Toggle video track visibility",
                tint = if (primaryOn) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (secondaryOn) LuminousAmber.copy(alpha = 0.24f) else Color.Transparent)
                .clickable(onClick = onSecondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (secondaryOn) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = "Toggle video track lock",
                tint = if (secondaryOn) LuminousAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun TrackHeaderSimple(
    icon: ImageVector,
    accent: Color,
    isOn: Boolean,
    onToggle: () -> Unit,
    iconOn: ImageVector? = null,
    iconOff: ImageVector? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (iconOn != null && iconOff != null) (if (isOn) iconOn else iconOff) else icon,
            contentDescription = "Toggle track",
            tint = if (isOn) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(15.dp),
        )
    }
}
