package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyframeEasing
import com.example.data.PhotoFilterPreset
import com.example.data.SpeedCurvePreset
import com.example.data.TransitionType
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoFitMode
import com.example.data.VideoKeyframe
import com.example.engine.PhotoProcessor
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSlider
import com.example.ui.theme.LuminousAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class VideoToolCategory(val label: String) {
    EDIT("Edit"),
    AUDIO("Audio"),
    TEXT("Text"),
    STICKERS("Stickers"),
    EFFECTS("Effects"),
    TRANSITIONS("Transit"),
    FILTERS("Filters"),
    ADJUST("Adjust"),
    SPEED("Speed"),
    ANIMATION("Keyframe"),
    OVERLAY("Overlay"),
    MASK("Mask"),
    CANVAS("Canvas"),
    CAPTIONS("Captions"),
    CHROMA("Chroma"),
}

@Composable
fun EditClipPanel(
    clip: VideoClipItem,
    canPaste: Boolean,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDelete: () -> Unit,
    onReplace: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onFreezeFrame: () -> Unit,
    onExtractAudio: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Horizontal quick action strip
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PanelActionBtn(Icons.Rounded.ContentCut, "Split", onSplit)
            PanelActionBtn(Icons.Rounded.ContentCopy, "Duplicate", onDuplicate)
            PanelActionBtn(Icons.Rounded.ContentCopy, "Copy", onCopy)
            if (canPaste) PanelActionBtn(Icons.Rounded.ContentPaste, "Paste", onPaste)
            PanelActionBtn(Icons.Rounded.FindReplace, "Replace", onReplace)
            PanelActionBtn(Icons.Rounded.GraphicEq, "Extract", onExtractAudio)
            PanelActionBtn(Icons.Rounded.AcUnit, "Freeze", onFreezeFrame)
            PanelActionBtn(Icons.Rounded.Rotate90DegreesCw, "Rotate", onClick = {
                onUpdateClip { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) }
            })
            PanelActionBtn(Icons.Rounded.Flip, "Flip H", onClick = { onUpdateClip { it.copy(flipH = !it.flipH) } })
            PanelActionBtn(Icons.Rounded.Flip, "Flip V", onClick = { onUpdateClip { it.copy(flipV = !it.flipV) } })
            PanelActionBtn(Icons.Rounded.FastRewind, if (clip.isReversed) "Un-Rev" else "Reverse", onClick = {
                onUpdateClip { it.copy(isReversed = !it.isReversed) }
            })
            PanelActionBtn(if (clip.isMuted) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, if (clip.isMuted) "Unmute" else "Mute", onClick = {
                onUpdateClip { it.copy(isMuted = !it.isMuted) }
            })
            PanelActionBtn(Icons.Rounded.ArrowBack, "Left", onMoveLeft)
            PanelActionBtn(Icons.Rounded.ArrowForward, "Right", onMoveRight)
            PanelActionBtn(Icons.Rounded.Delete, "Delete", onDelete, tint = StudioCoral)
        }

        // Fit / Fill / Original framing
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Frame", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VideoFitMode.entries.forEach { m ->
                StudioChip(m.label, clip.fitMode == m, { onUpdateClip { it.copy(fitMode = m) } })
            }
        }

        // Trim In / Trim Out
        val maxDur = clip.sourceDurationMs.coerceAtLeast(1000L).toFloat()
        VideoSlider("Trim In", clip.trimStartMs.toFloat(), 0f, (clip.trimEndMs - 200L).coerceAtLeast(100L).toFloat(), 0f, "ms") { v ->
            onUpdateClip { it.copy(trimStartMs = v.toLong()) }
        }
        VideoSlider("Trim Out", clip.trimEndMs.toFloat(), (clip.trimStartMs + 200L).coerceAtLeast(100L).toFloat(), maxDur, maxDur, "ms") { v ->
            onUpdateClip { it.copy(trimEndMs = v.toLong()) }
        }

        // Transform & Crop
        VideoSlider("Zoom", clip.zoomScale, 0.5f, 3.0f, 1.0f, "x", precision = 2) { v -> onUpdateClip { it.copy(zoomScale = v) } }
        VideoSlider("Position X", clip.posX, -0.5f, 0.5f, 0f, precision = 2) { v -> onUpdateClip { it.copy(posX = v) } }
        VideoSlider("Position Y", clip.posY, -0.5f, 0.5f, 0f, precision = 2) { v -> onUpdateClip { it.copy(posY = v) } }
        VideoSlider("Crop Sides", clip.cropMarginH, 0f, 0.32f, 0f, precision = 2) { v -> onUpdateClip { it.copy(cropMarginH = v) } }
        VideoSlider("Crop Top/Btm", clip.cropMarginV, 0f, 0.32f, 0f, precision = 2) { v -> onUpdateClip { it.copy(cropMarginV = v) } }

        // Volume & Fade
        VideoSlider("Volume", clip.volume, 0f, 2f, 1f, "x", precision = 2) { v -> onUpdateClip { it.copy(volume = v) } }
        VideoSlider("Fade In", clip.fadeInMs.toFloat(), 0f, 2000f, 0f, "ms") { v -> onUpdateClip { it.copy(fadeInMs = v.toLong()) } }
        VideoSlider("Fade Out", clip.fadeOutMs.toFloat(), 0f, 2000f, 0f, "ms") { v -> onUpdateClip { it.copy(fadeOutMs = v.toLong()) } }
    }
}

@Composable
fun AdjustPanel(
    clip: VideoClipItem,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Color & Tone (19 Pro Controls)", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = {
                    onUpdateClip {
                        it.copy(
                            brightness = 0f, contrast = 0f, saturation = 0f, exposure = 0f,
                            temperature = 0f, tint = 0f, highlights = 0f, shadows = 0f,
                            whites = 0f, blacks = 0f, sharpness = 0f, clarity = 0f,
                            vibrance = 0f, hue = 0f, gamma = 0f, fade = 0f,
                            vignette = 0f, grain = 0f, opacity = 1f,
                        )
                    }
                },
                modifier = Modifier.height(36.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", style = MaterialTheme.typography.labelSmall)
            }
        }
        VideoSlider("Brightness", clip.brightness, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(brightness = v) } }
        VideoSlider("Contrast", clip.contrast, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(contrast = v) } }
        VideoSlider("Saturation", clip.saturation, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(saturation = v) } }
        VideoSlider("Exposure", clip.exposure, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(exposure = v) } }
        VideoSlider("Temperature", clip.temperature, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(temperature = v) } }
        VideoSlider("Tint", clip.tint, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(tint = v) } }
        VideoSlider("Highlights", clip.highlights, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(highlights = v) } }
        VideoSlider("Shadows", clip.shadows, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(shadows = v) } }
        VideoSlider("Whites", clip.whites, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(whites = v) } }
        VideoSlider("Blacks", clip.blacks, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(blacks = v) } }
        VideoSlider("Sharpness", clip.sharpness, 0f, 100f, 0f) { v -> onUpdateClip { it.copy(sharpness = v) } }
        VideoSlider("Clarity", clip.clarity, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(clarity = v) } }
        VideoSlider("Vibrance", clip.vibrance, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(vibrance = v) } }
        VideoSlider("Hue", clip.hue, -180f, 180f, 0f, "°") { v -> onUpdateClip { it.copy(hue = v) } }
        VideoSlider("Gamma", clip.gamma, -100f, 100f, 0f) { v -> onUpdateClip { it.copy(gamma = v) } }
        VideoSlider("Fade", clip.fade, 0f, 100f, 0f) { v -> onUpdateClip { it.copy(fade = v) } }
        VideoSlider("Vignette", clip.vignette, 0f, 100f, 0f) { v -> onUpdateClip { it.copy(vignette = v) } }
        VideoSlider("Grain", clip.grain, 0f, 100f, 0f) { v -> onUpdateClip { it.copy(grain = v) } }
        VideoSlider("Opacity", clip.opacity, 0.1f, 1f, 1f, precision = 2) { v -> onUpdateClip { it.copy(opacity = v) } }
    }
}

@Composable
fun FiltersPanel(
    state: VideoEditState,
    clip: VideoClipItem,
    baseThumb: Bitmap?,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleCompare: () -> Unit,
) {
    val categories = remember {
        listOf("All", "Favs") + PhotoFilterPreset.entries.map { it.category }.distinct()
    }
    var selectedCat by remember { mutableStateOf("All") }
    val shown = remember(selectedCat, state.favoriteFilters) {
        when (selectedCat) {
            "All" -> PhotoFilterPreset.entries
            "Favs" -> PhotoFilterPreset.entries.filter { it.name in state.favoriteFilters }
            else -> PhotoFilterPreset.entries.filter { it.category == selectedCat }
        }
    }

    // Generate REAL bitmap preview thumbnails from actual video clip frame!
    var filterThumbs by remember(baseThumb) { mutableStateOf<Map<PhotoFilterPreset, Bitmap>>(emptyMap()) }
    LaunchedEffect(baseThumb) {
        if (baseThumb == null || baseThumb.isRecycled) return@LaunchedEffect
        val map = withContext(Dispatchers.Default) {
            val tiny = Bitmap.createScaledBitmap(baseThumb, 120, 84, true)
            buildMap {
                PhotoFilterPreset.entries.forEach { preset ->
                    val out = Bitmap.createBitmap(tiny.width, tiny.height, Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(out)
                    val cm = PhotoProcessor.buildFilterColorMatrix(preset, 1f)
                    c.drawBitmap(tiny, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
                    put(preset, out)
                }
            }
        }
        filterThumbs = map
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { cat ->
                    StudioChip(cat, selectedCat == cat, { selectedCat = cat })
                }
            }
            IconButton(onClick = onToggleCompare) {
                Icon(
                    Icons.Rounded.Compare,
                    contentDescription = "Compare before and after",
                    tint = if (state.beforeAfterCompare) LuminousAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (shown.isEmpty()) {
            Text("No favorite filters yet. Tap the heart on any filter to save it here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { preset ->
                    val sel = clip.filterPreset == preset
                    val isFav = preset.name in state.favoriteFilters
                    val bmp = filterThumbs[preset]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) LuminousAmber else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .width(74.dp)
                            .clickable { onUpdateClip { it.copy(filterPreset = preset) } },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(50.dp).background(ObsidianBg)) {
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(bmp.asImageBitmap(), contentDescription = preset.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable { onToggleFavorite(preset.name) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite filter",
                                        tint = if (isFav) StudioCoral else Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                            Text(
                                preset.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (sel) LuminousAmber else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        VideoSlider("Filter Intensity", clip.filterIntensity, 0f, 100f, 100f, "%") { v ->
            onUpdateClip { it.copy(filterIntensity = v) }
        }
    }
}

@Composable
fun EffectsPanel(
    clip: VideoClipItem,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
) {
    val cats = remember { listOf("All") + VideoEffectType.entries.map { it.category }.distinct() }
    var selectedCat by remember { mutableStateOf("All") }
    val items = remember(selectedCat) {
        if (selectedCat == "All") VideoEffectType.entries
        else VideoEffectType.entries.filter { it.category == selectedCat }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c -> StudioChip(c, selectedCat == c, { selectedCat = c }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { fx ->
                StudioChip(fx.label, clip.effect == fx, { onUpdateClip { it.copy(effect = fx) } })
            }
        }
        if (clip.effect != VideoEffectType.NONE) {
            VideoSlider("Effect Intensity", clip.effectIntensity, 0f, 100f, 75f, "%") { v ->
                onUpdateClip { it.copy(effectIntensity = v) }
            }
            VideoSlider("Start Window", clip.effectStartFraction, 0f, (clip.effectEndFraction - 0.05f).coerceAtLeast(0.05f), 0f, precision = 2) { v ->
                onUpdateClip { it.copy(effectStartFraction = v) }
            }
            VideoSlider("End Window", clip.effectEndFraction, (clip.effectStartFraction + 0.05f).coerceAtMost(0.95f), 1f, 1f, precision = 2) { v ->
                onUpdateClip { it.copy(effectEndFraction = v) }
            }
        }
    }
}

@Composable
fun TransitionsPanel(
    clip: VideoClipItem,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onApplyToAll: (TransitionType, Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Transition Out (17 Studio Styles)", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TransitionType.entries.forEach { tr ->
                StudioChip(tr.label, clip.transitionAfter == tr, { onUpdateClip { it.copy(transitionAfter = tr) } })
            }
        }
        VideoSlider("Duration", clip.transitionDurationMs.toFloat(), 150f, 2000f, 600f, "ms") { v ->
            onUpdateClip { it.copy(transitionDurationMs = v.toLong()) }
        }
        OutlinedButton(
            onClick = { onApplyToAll(clip.transitionAfter, clip.transitionDurationMs) },
            modifier = Modifier.fillMaxWidth().height(42.dp),
        ) {
            Text("Apply Transition to All Clips")
        }
    }
}

@Composable
fun SpeedPanel(
    clip: VideoClipItem,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onFreezeFrame: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Speed Presets", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f).forEach { sp ->
                StudioChip("${sp}×", kotlin.math.abs(clip.speed - sp) < 0.01f, {
                    onUpdateClip { it.copy(speed = sp, speedCurvePreset = SpeedCurvePreset.NORMAL) }
                })
            }
        }
        VideoSlider("Custom Speed", clip.speed, 0.25f, 4f, 1f, "x", precision = 2) { v ->
            onUpdateClip { it.copy(speed = v) }
        }

        // Visual Speed Curve Editor!
        Text("Speed Curve Ramp", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedCurvePreset.entries.forEach { preset ->
                StudioChip(preset.label, clip.speedCurvePreset == preset, {
                    onUpdateClip { it.copy(speedCurvePreset = preset, speedCurvePoints = preset.points) }
                })
            }
        }
        SpeedCurveCanvas(
            points = clip.speedCurvePoints,
            onPointChange = { idx, newSpeed ->
                val updated = clip.speedCurvePoints.toMutableList()
                if (idx in updated.indices) {
                    updated[idx] = newSpeed.coerceIn(0.25f, 3.5f)
                    onUpdateClip { it.copy(speedCurvePreset = SpeedCurvePreset.CUSTOM, speedCurvePoints = updated) }
                }
            },
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onUpdateClip { it.copy(isReversed = !it.isReversed) } }, modifier = Modifier.weight(1f).height(44.dp)) {
                Text(if (clip.isReversed) "Reversed ON" else "Reverse Clip")
            }
            OutlinedButton(onClick = onFreezeFrame, modifier = Modifier.weight(1f).height(44.dp)) {
                Text("Freeze Frame")
            }
        }
    }
}

@Composable
private fun SpeedCurveCanvas(
    points: List<Float>,
    onPointChange: (Int, Float) -> Unit,
) {
    val safePts = if (points.size >= 5) points else listOf(1f, 1f, 1f, 1f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .pointerInput(safePts) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val xFrac = (change.position.x / size.width).coerceIn(0f, 1f)
                    val idx = (xFrac * (safePts.size - 1)).roundToInt().coerceIn(0, safePts.lastIndex)
                    val yFrac = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                    val speedVal = 0.25f + yFrac * 3.25f
                    onPointChange(idx, speedVal)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width; val h = size.height
            // 1x baseline
            val baseY = h * (1f - (1f - 0.25f) / 3.25f)
            drawLine(Color(0xFF2B3040), Offset(0f, baseY), Offset(w, baseY), strokeWidth = 2f)

            val coords = safePts.mapIndexed { i, sp ->
                val x = (i.toFloat() / (safePts.size - 1)) * w
                val y = h * (1f - ((sp - 0.25f) / 3.25f).coerceIn(0f, 1f))
                Offset(x, y)
            }
            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]; val cur = coords[i]
                    cubicTo((prev.x + cur.x) / 2f, prev.y, (prev.x + cur.x) / 2f, cur.y, cur.x, cur.y)
                }
            }
            drawPath(path, LuminousAmber, style = Stroke(width = 4f))
            coords.forEach { pt ->
                drawCircle(LuminousAmber, radius = 8f, center = pt)
                drawCircle(ObsidianBg, radius = 3.5f, center = pt)
            }
        }
        Text(
            "Drag curve points to shape ramp",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        )
    }
}

@Composable
fun KeyframeAnimationPanel(
    clip: VideoClipItem,
    localProgress: Float,
    onUpdateClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
) {
    var selectedKfId by remember(clip.id) { mutableStateOf(clip.keyframes.firstOrNull()?.id) }
    val activeKf = clip.keyframes.firstOrNull { it.id == selectedKfId }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Keyframes (${clip.keyframes.size})", style = MaterialTheme.typography.titleSmall)
            Button(
                onClick = {
                    val newKf = VideoKeyframe(
                        timeFraction = localProgress.coerceIn(0f, 1f),
                        posX = clip.posX,
                        posY = clip.posY,
                        scale = clip.zoomScale,
                        rotation = clip.rotationDeg.toFloat(),
                        opacity = clip.opacity,
                        volume = clip.volume,
                    )
                    selectedKfId = newKf.id
                    onUpdateClip { it.copy(keyframes = (it.keyframes + newKf).sortedBy { k -> k.timeFraction }) }
                },
                modifier = Modifier.height(38.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add ◆ at Playhead", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (clip.keyframes.isEmpty()) {
            Text("Add keyframes at different times on this clip to animate position, scale, rotation, opacity, volume, or brightness smoothly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                clip.keyframes.forEachIndexed { idx, kf ->
                    StudioChip("◆ ${idx + 1} (${(kf.timeFraction * 100).roundToInt()}%)", kf.id == selectedKfId, { selectedKfId = kf.id })
                }
            }
            activeKf?.let { kf ->
                fun patch(fn: (VideoKeyframe) -> VideoKeyframe) {
                    onUpdateClip { c -> c.copy(keyframes = c.keyframes.map { if (it.id == kf.id) fn(it) else it }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyframeEasing.entries.forEach { e ->
                        StudioChip(e.label, kf.easing == e, { patch { it.copy(easing = e) } })
                    }
                }
                VideoSlider("Time %", kf.timeFraction * 100f, 0f, 100f, 50f, "%") { v -> patch { it.copy(timeFraction = v / 100f) } }
                VideoSlider("Scale", kf.scale, 0.3f, 3f, 1f, "x", precision = 2) { v -> patch { it.copy(scale = v) } }
                VideoSlider("Pos X", kf.posX, -0.5f, 0.5f, 0f, precision = 2) { v -> patch { it.copy(posX = v) } }
                VideoSlider("Pos Y", kf.posY, -0.5f, 0.5f, 0f, precision = 2) { v -> patch { it.copy(posY = v) } }
                VideoSlider("Rotation", kf.rotation, -180f, 180f, 0f, "°") { v -> patch { it.copy(rotation = v) } }
                VideoSlider("Opacity", kf.opacity, 0f, 1f, 1f, precision = 2) { v -> patch { it.copy(opacity = v) } }
                VideoSlider("Volume", kf.volume, 0f, 2f, 1f, "x", precision = 2) { v -> patch { it.copy(volume = v) } }
                VideoSlider("Brightness", kf.brightness, -100f, 100f, 0f) { v -> patch { it.copy(brightness = v) } }
                OutlinedButton(
                    onClick = {
                        onUpdateClip { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == kf.id }) }
                        selectedKfId = null
                    },
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = StudioCoral, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Keyframe", color = StudioCoral)
                }
            }
        }
    }
}

@Composable
internal fun VideoSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    defaultValue: Float,
    suffix: String = "",
    precision: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    val safeMax = max.coerceAtLeast(min + 0.01f)
    StudioSlider(
        label = label,
        value = value.coerceIn(min, safeMax),
        valueRange = min..safeMax,
        onValueChange = onValueChange,
        defaultValue = defaultValue,
        suffix = suffix,
        precision = precision,
    )
}

@Composable
internal fun PanelActionBtn(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = StudioSurfaceHighest,
        modifier = Modifier.width(62.dp).height(52.dp).clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = tint, maxLines = 1)
        }
    }
}
