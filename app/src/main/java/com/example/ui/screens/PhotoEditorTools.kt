package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.ArtisticMode
import com.example.data.AspectRatioPreset
import com.example.data.BackgroundMode
import com.example.data.BlurMode
import com.example.data.BrushMode
import com.example.data.PhotoAdjustments
import com.example.data.PhotoEditState
import com.example.data.PhotoFilterPreset
import com.example.data.StickerOverlayLayer
import com.example.data.StickerShapeType
import com.example.data.TextAlignMode
import com.example.data.TextFontOption
import com.example.data.TextOverlayLayer
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioColorSwatchRow
import com.example.ui.components.StudioSlider

enum class PhotoToolTab(val label: String) {
    ADJUST("Adjust"),
    FILTERS("Filters"),
    CROP("Crop & Geo"),
    EFFECTS("Effects"),
    TEXT("Text"),
    STICKERS("Stickers"),
    DRAW("Draw"),
    BACKGROUND("Cutout"),
    LAYERS("Layers"),
}

@Composable
fun PhotoAdjustPanel(
    state: PhotoEditState,
    onUpdate: (recordUndo: Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    var group by remember { mutableStateOf("Light") }
    val groups = listOf("Light", "Color", "Detail", "Balance")
    val adj = state.adjustments

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { g ->
                StudioChip(label = g, selected = group == g, onClick = { group = g })
            }
        }
        Spacer(Modifier.height(4.dp))
        when (group) {
            "Light" -> {
                StudioSlider("Brightness", adj.brightness, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(brightness = v)) } })
                StudioSlider("Contrast", adj.contrast, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(contrast = v)) } })
                StudioSlider("Exposure", adj.exposure, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(exposure = v)) } })
                StudioSlider("Highlights", adj.highlights, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(highlights = v)) } })
                StudioSlider("Shadows", adj.shadows, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(shadows = v)) } })
                StudioSlider("Whites", adj.whites, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(whites = v)) } })
                StudioSlider("Blacks", adj.blacks, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(blacks = v)) } })
                StudioSlider("Gamma", adj.gamma, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(gamma = v)) } })
            }
            "Color" -> {
                StudioSlider("Saturation", adj.saturation, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(saturation = v)) } })
                StudioSlider("Vibrance", adj.vibrance, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(vibrance = v)) } })
                StudioSlider("Temperature", adj.temperature, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(temperature = v)) } })
                StudioSlider("Tint", adj.tint, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(tint = v)) } })
                StudioSlider("Hue", adj.hue, -180f..180f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(hue = v)) } }, suffix = "°")
            }
            "Detail" -> {
                StudioSlider("Sharpness", adj.sharpness, 0f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(sharpness = v)) } })
                StudioSlider("Clarity", adj.clarity, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(clarity = v)) } })
                StudioSlider("Fade", adj.fade, 0f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(fade = v)) } })
                StudioSlider("Vignette", adj.vignette, 0f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(vignette = v)) } })
                StudioSlider("Film Grain", adj.grain, 0f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(grain = v)) } })
            }
            "Balance" -> {
                StudioSlider("Red Balance", adj.redBalance, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(redBalance = v)) } })
                StudioSlider("Green Balance", adj.greenBalance, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(greenBalance = v)) } })
                StudioSlider("Blue Balance", adj.blueBalance, -100f..100f, { v -> onUpdate(false) { it.copy(adjustments = it.adjustments.copy(blueBalance = v)) } })
                OutlinedButton(
                    onClick = { onUpdate(true) { it.copy(adjustments = PhotoAdjustments()) } },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Reset Adjustments")
                }
            }
        }
    }
}

@Composable
fun PhotoFiltersPanel(
    state: PhotoEditState,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhotoFilterPreset.entries.forEach { preset ->
                StudioChip(
                    label = preset.displayName,
                    selected = state.filterPreset == preset,
                    onClick = { onUpdate(true) { it.copy(filterPreset = preset) } },
                )
            }
        }
        if (state.filterPreset != PhotoFilterPreset.ORIGINAL) {
            StudioSlider(
                label = "Filter Intensity",
                value = state.filterIntensity,
                valueRange = 0f..100f,
                defaultValue = 100f,
                suffix = "%",
                onValueChange = { v -> onUpdate(false) { it.copy(filterIntensity = v) } },
            )
        }
    }
}

@Composable
fun PhotoCropGeometryPanel(
    state: PhotoEditState,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Aspect Ratio", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectRatioPreset.entries.forEach { preset ->
                StudioChip(
                    label = preset.label,
                    selected = state.aspectPreset == preset,
                    onClick = {
                        onUpdate(true) { cur ->
                            if (preset.ratio == null) {
                                cur.copy(aspectPreset = preset, cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
                            } else {
                                val r = preset.ratio
                                val crop = if (r >= 1f) {
                                    val h = (1f / r).coerceIn(0.35f, 1f)
                                    val m = (1f - h) / 2f
                                    cur.copy(aspectPreset = preset, cropLeft = 0f, cropRight = 1f, cropTop = m, cropBottom = 1f - m)
                                } else {
                                    val w = r.coerceIn(0.35f, 1f)
                                    val m = (1f - w) / 2f
                                    cur.copy(aspectPreset = preset, cropLeft = m, cropRight = 1f - m, cropTop = 0f, cropBottom = 1f)
                                }
                                crop
                            }
                        }
                    },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StudioChip(
                label = "Rotate -90°",
                selected = false,
                icon = Icons.AutoMirrored.Rounded.RotateLeft,
                onClick = { onUpdate(true) { it.copy(rotation90Steps = (it.rotation90Steps + 3) % 4) } },
            )
            StudioChip(
                label = "Rotate +90°",
                selected = false,
                icon = Icons.AutoMirrored.Rounded.RotateRight,
                onClick = { onUpdate(true) { it.copy(rotation90Steps = (it.rotation90Steps + 1) % 4) } },
            )
            StudioChip(
                label = "Flip H",
                selected = state.flipH,
                icon = Icons.Rounded.Flip,
                onClick = { onUpdate(true) { it.copy(flipH = !it.flipH) } },
            )
            StudioChip(
                label = "Flip V",
                selected = state.flipV,
                icon = Icons.Rounded.Flip,
                onClick = { onUpdate(true) { it.copy(flipV = !it.flipV) } },
            )
        }
        StudioSlider("Straighten", state.straightenDeg, -45f..45f, { v -> onUpdate(false) { it.copy(straightenDeg = v) } }, suffix = "°")
        StudioSlider("Crop Margin H", state.cropLeft * 100f, 0f..35f, { v ->
            val f = v / 100f
            onUpdate(false) { it.copy(cropLeft = f, cropRight = 1f - f) }
        }, suffix = "%")
        StudioSlider("Crop Margin V", state.cropTop * 100f, 0f..35f, { v ->
            val f = v / 100f
            onUpdate(false) { it.copy(cropTop = f, cropBottom = 1f - f) }
        }, suffix = "%")
        StudioSlider("Perspective H", state.perspectiveH * 100f, -35f..35f, { v -> onUpdate(false) { it.copy(perspectiveH = v / 100f) } })
        StudioSlider("Perspective V", state.perspectiveV * 100f, -35f..35f, { v -> onUpdate(false) { it.copy(perspectiveV = v / 100f) } })
        StudioSlider("Border Width", state.borderWidthDp, 0f..32f, { v -> onUpdate(false) { it.copy(borderWidthDp = v) } }, suffix = "dp")
        if (state.borderWidthDp > 0f) {
            StudioColorSwatchRow(
                selectedColorArgb = state.borderColorArgb,
                onSelect = { c -> onUpdate(true) { it.copy(borderColorArgb = c) } },
            )
        }
        StudioSlider("Corner Radius", state.cornerRadiusFraction * 100f, 0f..25f, { v -> onUpdate(false) { it.copy(cornerRadiusFraction = v / 100f) } }, suffix = "%")
    }
}

@Composable
fun PhotoEffectsPanel(
    state: PhotoEditState,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Blur Mode", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BlurMode.entries.forEach { mode ->
                StudioChip(
                    label = mode.label,
                    selected = state.blurMode == mode,
                    onClick = {
                        onUpdate(true) {
                            it.copy(
                                blurMode = mode,
                                blurIntensity = if (mode != BlurMode.NONE && it.blurIntensity < 10f) 40f else it.blurIntensity,
                            )
                        }
                    },
                )
            }
        }
        if (state.blurMode != BlurMode.NONE) {
            StudioSlider("Blur Strength", state.blurIntensity, 0f..100f, { v -> onUpdate(false) { it.copy(blurIntensity = v) } })
            if (state.blurMode == BlurMode.BACKGROUND_BOKEH) {
                StudioSlider("Focus Area", state.bokehFocusRadius * 100f, 20f..68f, { v -> onUpdate(false) { it.copy(bokehFocusRadius = v / 100f) } }, defaultValue = 35f, suffix = "%")
            }
        }
        StudioSlider("Glow Bloom", state.glowIntensity, 0f..100f, { v -> onUpdate(false) { it.copy(glowIntensity = v) } })
        Text("Artistic Look", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArtisticMode.entries.forEach { m ->
                StudioChip(
                    label = m.label,
                    selected = state.artisticMode == m,
                    onClick = { onUpdate(true) { it.copy(artisticMode = m) } },
                )
            }
        }
    }
}

@Composable
fun PhotoTextPanel(
    state: PhotoEditState,
    selectedTextId: String?,
    onSelectText: (String?) -> Unit,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    val active = state.textLayers.firstOrNull { it.id == selectedTextId } ?: state.textLayers.lastOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = {
                val created = TextOverlayLayer(text = "New Title")
                onUpdate(true) { it.copy(textLayers = it.textLayers + created) }
                onSelectText(created.id)
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add Text Layer")
        }

        if (active != null) {
            fun patch(record: Boolean = false, fn: (TextOverlayLayer) -> TextOverlayLayer) {
                onUpdate(record) { st ->
                    st.copy(textLayers = st.textLayers.map { if (it.id == active.id) fn(it) else it })
                }
            }
            OutlinedTextField(
                value = active.text,
                onValueChange = { txt -> patch(false) { it.copy(text = txt) } },
                label = { Text("Text Content") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextFontOption.entries.forEach { f ->
                    StudioChip(f.label, active.font == f, { patch(true) { it.copy(font = f) } })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioChip("Bold", active.isBold, { patch(true) { it.copy(isBold = !it.isBold) } }, Icons.Rounded.FormatBold)
                StudioChip("Italic", active.isItalic, { patch(true) { it.copy(isItalic = !it.isItalic) } }, Icons.Rounded.FormatItalic)
                StudioChip("Shadow", active.hasShadow, { patch(true) { it.copy(hasShadow = !it.hasShadow) } })
                StudioChip("Outline", active.hasOutline, { patch(true) { it.copy(hasOutline = !it.hasOutline) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextAlignMode.entries.forEach { al ->
                    StudioChip(al.label, active.align == al, { patch(true) { it.copy(align = al) } })
                }
            }
            Text("Text Color", style = MaterialTheme.typography.titleSmall)
            StudioColorSwatchRow(active.colorArgb, { c -> patch(true) { it.copy(colorArgb = c) } })
            StudioSlider("Size", active.sizeSp, 12f..86f, { v -> patch(false) { it.copy(sizeSp = v) } }, defaultValue = 30f, suffix = "sp")
            StudioSlider("Rotation", active.rotationDeg, -180f..180f, { v -> patch(false) { it.copy(rotationDeg = v) } }, suffix = "°")
            StudioSlider("Opacity", active.opacity * 100f, 10f..100f, { v -> patch(false) { it.copy(opacity = v / 100f) } }, defaultValue = 100f, suffix = "%")
            StudioSlider("Background Pill", active.bgOpacity * 100f, 0f..100f, { v -> patch(false) { it.copy(bgOpacity = v / 100f, bgColorArgb = if (it.bgColorArgb == 0L) 0xFF0A0B0E else it.bgColorArgb) } }, suffix = "%")
            OutlinedButton(
                onClick = {
                    onUpdate(true) { it.copy(textLayers = it.textLayers.filterNot { l -> l.id == active.id }) }
                    onSelectText(null)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remove Text Layer")
            }
        }
    }
}

@Composable
fun PhotoStickersPanel(
    state: PhotoEditState,
    selectedStickerId: String?,
    onSelectSticker: (String?) -> Unit,
    onPickCustomPng: () -> Unit,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    val emojis = listOf("✨", "🔥", "🎬", "📸", "🌅", "💫", "❤️", "⭐", "🎵", "⚡", "👑", "🌈")
    val active = state.stickerLayers.firstOrNull { it.id == selectedStickerId } ?: state.stickerLayers.lastOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Emoji Stickers", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            emojis.forEach { em ->
                Surface(
                    onClick = {
                        val s = StickerOverlayLayer(kind = "EMOJI", emoji = em)
                        onUpdate(true) { it.copy(stickerLayers = it.stickerLayers + s) }
                        onSelectSticker(s.id)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(48.dp),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(em, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
        Text("Shapes, Arrows & Lines", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StickerShapeType.entries.forEach { shape ->
                StudioChip(shape.label, false, {
                    val s = StickerOverlayLayer(kind = "SHAPE", shapeType = shape)
                    onUpdate(true) { it.copy(stickerLayers = it.stickerLayers + s) }
                    onSelectSticker(s.id)
                })
            }
        }
        OutlinedButton(
            onClick = onPickCustomPng,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Upload Custom PNG Sticker")
        }
        if (active != null) {
            fun patch(record: Boolean = false, fn: (StickerOverlayLayer) -> StickerOverlayLayer) {
                onUpdate(record) { st ->
                    st.copy(stickerLayers = st.stickerLayers.map { if (it.id == active.id) fn(it) else it })
                }
            }
            if (active.kind == "SHAPE") {
                StudioColorSwatchRow(active.colorArgb, { c -> patch(true) { it.copy(colorArgb = c) } })
            }
            StudioSlider("Scale", active.scale * 100f, 30f..320f, { v -> patch(false) { it.copy(scale = v / 100f) } }, defaultValue = 100f, suffix = "%")
            StudioSlider("Rotation", active.rotationDeg, -180f..180f, { v -> patch(false) { it.copy(rotationDeg = v) } }, suffix = "°")
            StudioSlider("Opacity", active.opacity * 100f, 10f..100f, { v -> patch(false) { it.copy(opacity = v / 100f) } }, defaultValue = 100f, suffix = "%")
        }
    }
}

@Composable
fun PhotoDrawPanel(
    brushMode: BrushMode,
    brushColor: Long,
    brushSize: Float,
    brushOpacity: Float,
    strokeCount: Int,
    onModeChange: (BrushMode) -> Unit,
    onColorChange: (Long) -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Drag directly on the photo to paint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BrushMode.entries.forEach { m ->
                StudioChip(m.label, brushMode == m, { onModeChange(m) })
            }
        }
        if (brushMode == BrushMode.BRUSH) {
            StudioColorSwatchRow(brushColor, onColorChange)
        }
        StudioSlider("Brush Size", brushSize * 1000f, 6f..80f, { onSizeChange(it / 1000f) }, defaultValue = 20f)
        if (brushMode == BrushMode.BRUSH) {
            StudioSlider("Opacity", brushOpacity * 100f, 10f..100f, { onOpacityChange(it / 100f) }, defaultValue = 100f, suffix = "%")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onUndoStroke,
                enabled = strokeCount > 0,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Undo Stroke")
            }
            OutlinedButton(
                onClick = onClearStrokes,
                enabled = strokeCount > 0,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("Clear All ($strokeCount)")
            }
        }
    }
}

@Composable
fun PhotoBackgroundPanel(
    state: PhotoEditState,
    onPickBgImage: () -> Unit,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Local color-key cutout replaces matching backdrop tones without cloud uploads.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackgroundMode.entries.forEach { m ->
                StudioChip(m.label, state.backgroundMode == m, {
                    onUpdate(true) {
                        it.copy(
                            backgroundMode = m,
                            keyTolerance = if (m != BackgroundMode.ORIGINAL && it.keyTolerance <= 0f) 32f else it.keyTolerance,
                        )
                    }
                })
            }
        }
        if (state.backgroundMode != BackgroundMode.ORIGINAL) {
            Text("Key Color to Remove", style = MaterialTheme.typography.titleSmall)
            StudioColorSwatchRow(state.keyColorArgb, { c -> onUpdate(true) { it.copy(keyColorArgb = c) } })
            StudioSlider("Cutout Tolerance", state.keyTolerance, 0f..90f, { v -> onUpdate(false) { it.copy(keyTolerance = v) } }, suffix = "%")
            when (state.backgroundMode) {
                BackgroundMode.SOLID_COLOR -> {
                    Text("Replacement Color", style = MaterialTheme.typography.titleSmall)
                    StudioColorSwatchRow(state.bgSolidColorArgb, { c -> onUpdate(true) { it.copy(bgSolidColorArgb = c) } })
                }
                BackgroundMode.GRADIENT -> {
                    Text("Gradient Start", style = MaterialTheme.typography.titleSmall)
                    StudioColorSwatchRow(state.bgGradientStartArgb, { c -> onUpdate(true) { it.copy(bgGradientStartArgb = c) } })
                    Text("Gradient End", style = MaterialTheme.typography.titleSmall)
                    StudioColorSwatchRow(state.bgGradientEndArgb, { c -> onUpdate(true) { it.copy(bgGradientEndArgb = c) } })
                }
                BackgroundMode.IMAGE -> {
                    OutlinedButton(onClick = onPickBgImage, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Background Image")
                    }
                }
                BackgroundMode.ORIGINAL -> Unit
            }
            StudioSlider("Subject Scale", state.imageScale * 100f, 40f..220f, { v -> onUpdate(false) { it.copy(imageScale = v / 100f) } }, defaultValue = 100f, suffix = "%")
        }
    }
}

@Composable
fun PhotoLayersPanel(
    state: PhotoEditState,
    onSelectText: (String) -> Unit,
    onSelectSticker: (String) -> Unit,
    onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.textLayers.isEmpty() && state.stickerLayers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("No overlay layers yet. Add Text or Stickers to manage layers.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        state.textLayers.forEach { t ->
            Surface(
                onClick = { onSelectText(t.id) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Text: ${t.text}", style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onUpdate(true) { it.copy(textLayers = it.textLayers.filterNot { x -> x.id == t.id }) } }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete text layer", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        state.stickerLayers.forEach { s ->
            Surface(
                onClick = { onSelectSticker(s.id) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (s.kind == "EMOJI") "Emoji: ${s.emoji}" else if (s.kind == "IMAGE") "PNG Sticker" else "Shape: ${s.shapeType.label}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onUpdate(true) { it.copy(stickerLayers = it.stickerLayers.filterNot { x -> x.id == s.id }) } }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete sticker layer", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
