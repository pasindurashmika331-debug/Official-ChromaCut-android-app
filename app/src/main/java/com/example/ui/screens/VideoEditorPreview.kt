package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.TransitionType
import com.example.data.VideoCanvasStyle
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoFitMode
import com.example.data.VideoMaskType
import com.example.engine.VideoEngine
import com.example.engine.VideoFrameRenderer
import com.example.ui.theme.LuminousAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

data class ActiveClipWindow(
    val clip: VideoClipItem,
    val clipIndex: Int,
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(100L)
}

fun resolveActiveClipWindow(state: VideoEditState, playheadMs: Long): ActiveClipWindow? {
    if (state.clips.isEmpty()) return null
    var cursor = 0L
    state.clips.forEachIndexed { idx, clip ->
        val end = cursor + clip.effectiveDurationMs
        if (playheadMs < end || idx == state.clips.lastIndex) {
            return ActiveClipWindow(clip, idx, cursor, end)
        }
        cursor = end
    }
    return null
}

@Composable
fun VideoEditorPreview(
    state: VideoEditState,
    activeWindow: ActiveClipWindow?,
    playheadMs: Long,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    selectedTextId: String?,
    selectedSubtitleId: String?,
    selectedOverlayId: String?,
    onToggleFullscreen: () -> Unit,
    onToggleCompare: () -> Unit,
    onImportVideo: () -> Unit,
    onDragTextLayer: (String, Float, Float) -> Unit,
    onDragSubtitle: (String, Float, Float) -> Unit,
    onDragOverlay: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val aspect = (state.aspectRatio.ratio ?: (16f / 9f)).coerceIn(0.45f, 2.4f)
    var splitFraction by remember { mutableFloatStateOf(0.5f) }

    // Decode freeze frame / raw preview frame for paused pixel-accurate rendering & Before/After compare
    val activeClip = activeWindow?.clip
    val localProgress = if (activeWindow != null) {
        ((playheadMs - activeWindow.startMs).toFloat() / activeWindow.durationMs).coerceIn(0f, 1f)
    } else 0f
    val sourceTimeMs = remember(activeClip?.id, activeClip?.trimStartMs, activeClip?.trimEndMs, activeClip?.isReversed, playheadMs / 80L) {
        if (activeClip == null) 0L
        else {
            val span = (activeClip.trimEndMs - activeClip.trimStartMs).coerceAtLeast(100L)
            if (activeClip.isReversed) activeClip.trimEndMs - (localProgress * span).toLong()
            else activeClip.trimStartMs + (localProgress * span).toLong()
        }
    }

    val useBitmapProcessor = activeClip != null && (
        activeClip.isFreezeFrame ||
            VideoFrameRenderer.needsBitmapProcessing(activeClip) ||
            state.beforeAfterCompare ||
            (!isPlaying && activeClip.cropMarginH > 0.01f) ||
            (!isPlaying && activeClip.cropMarginV > 0.01f)
        )

    var rawFrameBitmap by remember(activeClip?.id) { mutableStateOf<Bitmap?>(null) }
    var processedFrameBitmap by remember(activeClip?.id) { mutableStateOf<Bitmap?>(null) }
    var pipFramesMap by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }

    // Extract raw frame when needed (freeze frame, chroma key, mask, pixelate, rgb split, mirror, compare, or blur BG)
    LaunchedEffect(
        activeClip?.id,
        activeClip?.path,
        activeClip?.isFreezeFrame,
        sourceTimeMs / 100L,
        useBitmapProcessor,
        state.canvasStyle,
    ) {
        if (activeClip == null || activeClip.path.isBlank()) {
            rawFrameBitmap = null
            return@LaunchedEffect
        }
        val needRaw = useBitmapProcessor || state.canvasStyle == VideoCanvasStyle.BLUR_BG
        if (!needRaw) return@LaunchedEffect

        val bmp = withContext(Dispatchers.IO) {
            if (activeClip.isFreezeFrame) {
                runCatching { BitmapFactory.decodeFile(activeClip.path) }.getOrNull()
            } else {
                VideoEngine.extractFrameAt(activeClip.path, sourceTimeMs, maxSide = 640)
            }
        }
        if (bmp != null) {
            rawFrameBitmap = bmp
        }
    }

    // Reprocess pixel-level effects whenever any edit slider changes
    LaunchedEffect(rawFrameBitmap, activeClip, localProgress, useBitmapProcessor) {
        val raw = rawFrameBitmap
        if (raw == null || activeClip == null || !useBitmapProcessor) {
            processedFrameBitmap = null
            return@LaunchedEffect
        }
        val out = withContext(Dispatchers.Default) {
            VideoFrameRenderer.processFrameBitmap(
                source = raw,
                clip = activeClip,
                localProgress = localProgress,
                applyColorMatrix = true,
            )
        }
        processedFrameBitmap = out
    }

    // Decode PiP video overlay frames
    val activeVideoOverlays = remember(state.overlays, playheadMs / 120L) {
        state.overlays.filter { it.kind == "VIDEO" && playheadMs in it.startMs..it.endMs && it.mediaPath.isNotBlank() }
    }
    LaunchedEffect(activeVideoOverlays.map { it.id }, playheadMs / 150L) {
        if (activeVideoOverlays.isEmpty()) {
            pipFramesMap = emptyMap()
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            buildMap {
                activeVideoOverlays.forEach { ov ->
                    val ovTime = (playheadMs - ov.startMs).coerceAtLeast(0L)
                    VideoEngine.extractFrameAt(ov.mediaPath, ovTime, 320)?.let { put(ov.id, it) }
                }
            }
        }
        pipFramesMap = decoded
    }

    // Sync auxiliary audio beds during playback
    val activeAudioPlayers = remember { mutableMapOf<String, MediaPlayer>() }
    DisposableEffect(Unit) {
        onDispose {
            activeAudioPlayers.values.forEach { runCatching { it.release() } }
            activeAudioPlayers.clear()
        }
    }
    LaunchedEffect(isPlaying, state.audioTracks, state.audioTrackMuted, playheadMs / 400L) {
        if (!isPlaying || state.audioTrackMuted) {
            activeAudioPlayers.values.forEach { runCatching { if (it.isPlaying) it.pause() } }
            return@LaunchedEffect
        }
        val validIds = state.audioTracks.map { it.id }.toSet()
        activeAudioPlayers.keys.filter { it !in validIds }.toList().forEach { id ->
            runCatching { activeAudioPlayers.remove(id)?.release() }
        }
        state.audioTracks.forEach { bed ->
            if (bed.isMuted || bed.path.isBlank() || !File(bed.path).exists()) {
                activeAudioPlayers[bed.id]?.let { runCatching { if (it.isPlaying) it.pause() } }
                return@forEach
            }
            val endMs = bed.startOffsetMs + (bed.trimEndMs - bed.trimStartMs).coerceAtLeast(200L)
            if (playheadMs in bed.startOffsetMs..endMs) {
                val mp = activeAudioPlayers.getOrPut(bed.id) {
                    MediaPlayer().apply {
                        runCatching {
                            setDataSource(bed.path)
                            prepare()
                        }
                    }
                }
                val vol = bed.volume.coerceIn(0f, 1f)
                mp.setVolume(vol, vol)
                val targetPos = (bed.trimStartMs + (playheadMs - bed.startOffsetMs)).toInt()
                if (!mp.isPlaying) {
                    runCatching {
                        mp.seekTo(targetPos)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            mp.playbackParams = mp.playbackParams.setSpeed(bed.speed.coerceIn(0.5f, 2f))
                        }
                        mp.start()
                    }
                } else if (abs(mp.currentPosition - targetPos) > 900) {
                    runCatching { mp.seekTo(targetPos) }
                }
            } else {
                activeAudioPlayers[bed.id]?.let { runCatching { if (it.isPlaying) it.pause() } }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianBg)
            .padding(horizontal = if (isFullscreen) 4.dp else 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (activeClip == null) {
            // Empty Video Editor Canvas CTA
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isFullscreen) 360.dp else 210.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.VideoLibrary,
                                contentDescription = "Import video",
                                tint = LuminousAmber,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Text(
                        "ChromaCut Pro Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        "Import video clips to unlock live GPU color grading, multi-track editing, masks, chroma key & 4K export.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                    Button(
                        onClick = onImportVideo,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("video_empty_import_button"),
                    ) {
                        Text("Import Video Clip", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            return@Box
        }

        // Active preview container adhering to selected aspect ratio
        val kf = remember(activeClip, localProgress) {
            VideoFrameRenderer.evaluateKeyframes(activeClip, localProgress)
        }
        val colorMatrix = remember(activeClip, kf.brightnessOffset) {
            VideoFrameRenderer.buildClipColorMatrix(activeClip, kf.brightnessOffset)
        }
        val fxActive = localProgress in activeClip.effectStartFraction..activeClip.effectEndFraction
        val fxStrength = (activeClip.effectIntensity / 100f).coerceIn(0f, 1f)
        val extraZoom = if (fxActive && activeClip.effect == VideoEffectType.ZOOM_PULSE) {
            1f + sin(localProgress * PI.toFloat()) * 0.16f * fxStrength
        } else 1f
        val shakeX = if (fxActive && activeClip.effect == VideoEffectType.SHAKE) {
            sin(localProgress * 45f) * 16f * fxStrength
        } else 0f
        val shakeY = if (fxActive && activeClip.effect == VideoEffectType.SHAKE) {
            sin(localProgress * 63f) * 12f * fxStrength
        } else 0f
        val stabZoom = if (state.stabilizationPreview) 1.08f else 1f

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val availW = maxWidth
            val availH = maxHeight
            val frameRatio = aspect
            val boxW = if (availW / availH > frameRatio) availH * frameRatio else availW
            val boxH = if (availW / availH > frameRatio) availH else availW / frameRatio

            Box(
                modifier = Modifier
                    .width(boxW)
                    .height(boxH)
                    .clip(RoundedCornerShape(10.dp))
                    .clipToBounds()
                    .background(Color(state.canvasColorArgb)),
            ) {
                // 1. Canvas Background (Solid / Gradient / Blurred Video BG)
                when (state.canvasStyle) {
                    VideoCanvasStyle.SOLID -> Box(
                        Modifier.fillMaxSize().background(Color(state.canvasColorArgb))
                    )
                    VideoCanvasStyle.GRADIENT -> Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(
                                    Color(state.canvasGradientStartArgb),
                                    Color(state.canvasGradientEndArgb),
                                )
                            )
                        )
                    )
                    VideoCanvasStyle.BLUR_BG -> {
                        val bgBmp = rawFrameBitmap
                        if (bgBmp != null && !bgBmp.isRecycled) {
                            Image(
                                bitmap = bgBmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = 0.72f
                                        scaleX = 1.15f
                                        scaleY = 1.15f
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            renderEffect = androidx.compose.ui.graphics.BlurEffect(32f, 32f, androidx.compose.ui.graphics.TileMode.Clamp)
                                        }
                                    },
                            )
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                        } else {
                            Box(Modifier.fillMaxSize().background(Color(state.canvasColorArgb)))
                        }
                    }
                }

                // 2. Main Video Layer (TextureView GPU live grading OR processed bitmap for chroma/mask/pixel FX)
                if (state.videoTrackVisible) {
                    val transformModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val totalScale = kf.scale.coerceIn(0.25f, 4f) * extraZoom * stabZoom
                            scaleX = (if (activeClip.flipH) -1f else 1f) * totalScale
                            scaleY = (if (activeClip.flipV) -1f else 1f) * totalScale
                            rotationZ = kf.rotation
                            translationX = kf.posX * size.width + shakeX
                            translationY = kf.posY * size.height + shakeY
                            alpha = kf.opacity.coerceIn(0f, 1f)
                        }

                    if (!useBitmapProcessor && !activeClip.isFreezeFrame) {
                        LiveTextureVideoPlayer(
                            clip = activeClip,
                            muteAll = state.muteOriginalAudio || state.audioTrackMuted,
                            clipStartMs = activeWindow.startMs,
                            playheadMs = playheadMs,
                            isPlaying = isPlaying,
                            colorMatrix = colorMatrix,
                            blurRadius = if (fxActive && activeClip.effect in setOf(
                                    VideoEffectType.BLUR, VideoEffectType.GAUSSIAN_BLUR, VideoEffectType.MOTION_BLUR
                                )
                            ) (4f + fxStrength * 26f) else 0f,
                            volumeMultiplier = kf.volume,
                            modifier = transformModifier,
                        )
                    } else if (state.beforeAfterCompare && rawFrameBitmap != null && processedFrameBitmap != null) {
                        // Before / After split preview
                        val raw = rawFrameBitmap!!
                        val proc = processedFrameBitmap!!
                        val contentScale = if (activeClip.fitMode == VideoFitMode.FILL) ContentScale.Crop else ContentScale.Fit
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        splitFraction = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                                    }
                                },
                        ) {
                            // Edited right/full
                            Image(
                                bitmap = proc.asImageBitmap(),
                                contentDescription = "Edited frame",
                                contentScale = contentScale,
                                modifier = transformModifier,
                            )
                            // Original left clipped region
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(splitFraction)
                                    .fillMaxHeight()
                                    .clipToBounds(),
                            ) {
                                Image(
                                    bitmap = raw.asImageBitmap(),
                                    contentDescription = "Original frame",
                                    contentScale = contentScale,
                                    modifier = Modifier
                                        .width(boxW)
                                        .height(boxH),
                                )
                            }
                            // Split divider handle
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset((boxW.toPx() * splitFraction).roundToInt() - 1, 0) }
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(LuminousAmber),
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                            ) {
                                Text("BEFORE", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = LuminousAmber,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            ) {
                                Text("AFTER", style = MaterialTheme.typography.labelSmall, color = ObsidianBg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    } else {
                        val displayBmp = processedFrameBitmap ?: rawFrameBitmap
                        if (displayBmp != null && !displayBmp.isRecycled) {
                            Image(
                                bitmap = displayBmp.asImageBitmap(),
                                contentDescription = activeClip.title,
                                contentScale = if (activeClip.fitMode == VideoFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                                modifier = transformModifier,
                            )
                        }
                    }
                }

                // 3. Atmospheric Effect Overlays, Fade Envelopes, Transitions, Titles, Subtitles & Stickers
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        val outW = size.width.toInt().coerceAtLeast(1)
                        val outH = size.height.toInt().coerceAtLeast(1)

                        VideoFrameRenderer.overlayVideoFrames = pipFramesMap
                        VideoFrameRenderer.drawEffectOverlays(
                            canvas = native,
                            clip = activeClip,
                            outW = outW,
                            outH = outH,
                            localProgress = localProgress,
                            timelineMs = playheadMs.toFloat(),
                        )
                        VideoFrameRenderer.drawOverlaysAndText(
                            context = context,
                            canvas = native,
                            state = state,
                            timeMs = playheadMs,
                            outW = outW,
                            outH = outH,
                        )
                        VideoFrameRenderer.overlayVideoFrames = emptyMap()

                        // Fade In / Fade Out clip envelopes
                        val clipEff = activeClip.effectiveDurationMs.toFloat()
                        if (activeClip.fadeInMs > 0L) {
                            val elapsed = localProgress * clipEff
                            if (elapsed < activeClip.fadeInMs) {
                                val a = (1f - elapsed / activeClip.fadeInMs).coerceIn(0f, 1f)
                                native.drawColor(android.graphics.Color.argb((a * 255).roundToInt(), 0, 0, 0))
                            }
                        }
                        if (activeClip.fadeOutMs > 0L) {
                            val rem = (1f - localProgress) * clipEff
                            if (rem < activeClip.fadeOutMs) {
                                val a = (1f - rem / activeClip.fadeOutMs).coerceIn(0f, 1f)
                                native.drawColor(android.graphics.Color.argb((a * 255).roundToInt(), 0, 0, 0))
                            }
                        }

                        // Transition out preview
                        if (activeClip.transitionAfter != TransitionType.NONE) {
                            val trDur = activeClip.transitionDurationMs.coerceIn(150L, 2000L).toFloat()
                            val rem = (1f - localProgress) * clipEff
                            if (rem <= trDur) {
                                val tp = (1f - rem / trDur).coerceIn(0f, 1f)
                                VideoFrameRenderer.drawTransitionEffect(native, activeClip.transitionAfter, tp, outW, outH)
                            }
                        }
                    }
                }

                // 4. Interactive drag handle for selected Text / Subtitle / Overlay layer
                val selText = state.textLayers.firstOrNull { it.id == selectedTextId && playheadMs in it.startMs..it.endMs }
                if (selText != null && state.textTrackVisible) {
                    DraggableLayerHandle(
                        xFraction = selText.xFraction,
                        yFraction = selText.yFraction,
                        label = "Text",
                        boxW = boxW,
                        boxH = boxH,
                        onDrag = { dx, dy -> onDragTextLayer(selText.id, dx, dy) },
                    )
                }
                val selSub = state.subtitles.firstOrNull { it.id == selectedSubtitleId && playheadMs in it.startMs..it.endMs }
                if (selSub != null && state.captionTrackVisible) {
                    DraggableLayerHandle(
                        xFraction = selSub.xFraction,
                        yFraction = selSub.yFraction,
                        label = "Caption",
                        boxW = boxW,
                        boxH = boxH,
                        onDrag = { dx, dy -> onDragSubtitle(selSub.id, dx, dy) },
                    )
                }
                val selOv = state.overlays.firstOrNull { it.id == selectedOverlayId && playheadMs in it.startMs..it.endMs }
                if (selOv != null && state.overlayTrackVisible) {
                    DraggableLayerHandle(
                        xFraction = selOv.xFraction,
                        yFraction = selOv.yFraction,
                        label = if (selOv.kind == "VIDEO") "PiP" else "Overlay",
                        boxW = boxW,
                        boxH = boxH,
                        onDrag = { dx, dy -> onDragOverlay(selOv.id, dx, dy) },
                    )
                }

                // 5. Top-left compact badge showing aspect ratio & active grading mode
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                    ) {
                        Text(
                            state.aspectRatio.label,
                            style = TimecodeTextStyle.copy(fontSize = 10.sp),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (activeClip.chromaKey.enabled) {
                        Surface(shape = RoundedCornerShape(6.dp), color = PrecisionCyan.copy(alpha = 0.85f)) {
                            Text("CHROMA", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = ObsidianBg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                        }
                    }
                    if (activeClip.mask.type != VideoMaskType.NONE) {
                        Surface(shape = RoundedCornerShape(6.dp), color = LuminousAmber.copy(alpha = 0.9f)) {
                            Text("MASK", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = ObsidianBg, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                        }
                    }
                }

                // 6. Top-right quick controls (Before/After Compare + Fullscreen toggle)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                ) {
                    IconButton(
                        onClick = onToggleCompare,
                        modifier = Modifier.testTag("video_compare_toggle"),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.beforeAfterCompare) LuminousAmber else Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Compare,
                                    contentDescription = "Before/After compare",
                                    tint = if (state.beforeAfterCompare) ObsidianBg else Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("video_fullscreen_toggle"),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen preview",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableLayerHandle(
    xFraction: Float,
    yFraction: Float,
    label: String,
    boxW: androidx.compose.ui.unit.Dp,
    boxH: androidx.compose.ui.unit.Dp,
    onDrag: (Float, Float) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (xFraction * wPx).roundToInt() - 42,
                        (yFraction * hPx).roundToInt() - 28,
                    )
                }
                .pointerInput(label) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x / wPx, dragAmount.y / hPx)
                    }
                }
                .border(1.5.dp, LuminousAmber, RoundedCornerShape(8.dp))
                .background(LuminousAmber.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                "✥ $label",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = LuminousAmber,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Hardware-accelerated TextureView + MediaPlayer preview that actually applies
 * ColorMatrixColorFilter grading, GPU RenderEffect blur, transforms, rotations, and volume
 * LIVE in real time (fixing the classic SurfaceView/VideoView punch-through bug!).
 */
@Composable
private fun LiveTextureVideoPlayer(
    clip: VideoClipItem,
    muteAll: Boolean,
    clipStartMs: Long,
    playheadMs: Long,
    isPlaying: Boolean,
    colorMatrix: android.graphics.ColorMatrix,
    blurRadius: Float,
    volumeMultiplier: Float,
    modifier: Modifier = Modifier,
) {
    var mediaPlayer by remember(clip.id, clip.path) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(clip.id, clip.path) { mutableStateOf(false) }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    // Apply LIVE ColorMatrix grading directly to the TextureView hardware layer!
    LaunchedEffect(textureRef, colorMatrix, blurRadius) {
        val tv = textureRef ?: return@LaunchedEffect
        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        tv.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            tv.setRenderEffect(
                if (blurRadius > 0.5f) RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
                else null
            )
        }
        tv.invalidate()
    }

    // Manage playback / seeking / speed / volume
    LaunchedEffect(mediaPlayer, prepared, isPlaying, playheadMs, muteAll, clip.isMuted, clip.volume, clip.speed, volumeMultiplier) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        val vol = if (muteAll || clip.isMuted) 0f else (clip.volume * volumeMultiplier).coerceIn(0f, 1f)
        runCatching { mp.setVolume(vol, vol) }

        val localMs = (playheadMs - clipStartMs).coerceAtLeast(0L)
        val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(100L)
        val targetSrcMs = (
            if (clip.isReversed) clip.trimEndMs - (localMs * clip.speed).toLong()
            else clip.trimStartMs + (localMs * clip.speed).toLong()
            ).coerceIn(0L, clip.sourceDurationMs.coerceAtLeast(100L))

        if (isPlaying) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !clip.isReversed) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(clip.speed.coerceIn(0.25f, 4f)) }
            }
            if (!mp.isPlaying) {
                runCatching {
                    mp.seekTo(targetSrcMs.toInt())
                    mp.start()
                }
            } else if (abs(mp.currentPosition - targetSrcMs) > 650) {
                runCatching { mp.seekTo(targetSrcMs.toInt()) }
            }
        } else {
            if (mp.isPlaying) runCatching { mp.pause() }
            if (abs(mp.currentPosition - targetSrcMs) > 40) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { mp.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST) }
                } else {
                    runCatching { mp.seekTo(targetSrcMs.toInt()) }
                }
            }
        }
    }

    DisposableEffect(clip.id, clip.path) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            prepared = false
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                setLayerType(View.LAYER_TYPE_HARDWARE, paint)
                textureRef = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        if (clip.path.isBlank() || !File(clip.path).exists()) return
                        val surface = Surface(st)
                        val mp = MediaPlayer()
                        mediaPlayer = mp
                        runCatching {
                            mp.setSurface(surface)
                            mp.setDataSource(clip.path)
                            mp.isLooping = false
                            mp.setOnPreparedListener {
                                prepared = true
                                val initial = clip.trimStartMs.coerceIn(0L, clip.sourceDurationMs.coerceAtLeast(100L))
                                runCatching { it.seekTo(initial.toInt()) }
                                if (isPlaying) runCatching { it.start() }
                            }
                            mp.prepareAsync()
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        runCatching { mediaPlayer?.release() }
                        mediaPlayer = null
                        prepared = false
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        update = { tv ->
            textureRef = tv
            paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
            tv.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        },
        modifier = modifier,
    )
}
