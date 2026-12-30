package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BrushMode
import com.example.data.DrawStroke
import com.example.data.PhotoEditState
import com.example.data.StickerShapeType
import com.example.data.StrokePoint
import com.example.data.TextFontOption
import com.example.ui.components.StudioChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PhotoEditorScreen(
    title: String,
    photoState: PhotoEditState,
    sourceBitmap: Bitmap?,
    previewBitmap: Bitmap?,
    isRendering: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUpdateState: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
    onRename: (String) -> Unit,
    onImportPhoto: () -> Unit,
    onPickCustomPng: () -> Unit,
    onPickBgImage: () -> Unit,
    onExport: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    var activeTab by remember { mutableStateOf(PhotoToolTab.ADJUST) }
    var compareSplitMode by remember { mutableStateOf(false) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }

    // Drawing brush state
    var brushMode by remember { mutableStateOf(BrushMode.BRUSH) }
    var brushColor by remember { mutableStateOf(0xFFFF8F42) }
    var brushSize by remember { mutableFloatStateOf(0.02f) }
    var brushOpacity by remember { mutableFloatStateOf(1f) }
    var liveStroke by remember { mutableStateOf<DrawStroke?>(null) }

    if (showRenameDialog) {
        var draft by remember(title) { mutableStateOf(title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Photo Project") },
            text = {
                OutlinedTextField(value = draft, onValueChange = { draft = it }, singleLine = true, label = { Text("Project Name") })
            },
            confirmButton = {
                Button(onClick = { onRename(draft); showRenameDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
    ) {
        // Top Editor Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onImportPhoto, modifier = Modifier.testTag("photo_import_button")) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Import Photo")
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showRenameDialog = true }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("photo_undo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("photo_redo_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = { compareSplitMode = !compareSplitMode }, modifier = Modifier.testTag("photo_compare_button")) {
                    Icon(
                        Icons.Rounded.Compare,
                        contentDescription = "Before and After",
                        tint = if (compareSplitMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onSave, modifier = Modifier.testTag("photo_save_button")) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save Project")
                }
                Button(
                    onClick = onExport,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.height(40.dp).testTag("photo_export_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Responsive Split Workspace (Expanded tablet/desktop vs Compact phone)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 680.dp

            val canvasBlock: @Composable (Modifier) -> Unit = { mod ->
                Box(
                    modifier = mod
                        .background(Color(0xFF060709))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null || sourceBitmap != null) {
                        InteractivePhotoCanvas(
                            sourceBitmap = sourceBitmap,
                            previewBitmap = previewBitmap ?: sourceBitmap!!,
                            state = photoState,
                            compareSplitMode = compareSplitMode,
                            splitFraction = splitFraction,
                            onSplitChange = { splitFraction = it },
                            drawModeActive = activeTab == PhotoToolTab.DRAW,
                            brushMode = brushMode,
                            brushColor = brushColor,
                            brushSize = brushSize,
                            brushOpacity = brushOpacity,
                            liveStroke = liveStroke,
                            onLiveStrokeChange = { liveStroke = it },
                            onStrokeCommit = { stroke ->
                                onUpdateState(true) { it.copy(drawStrokes = it.drawStrokes + stroke) }
                                liveStroke = null
                            },
                            selectedTextId = selectedTextId,
                            selectedStickerId = selectedStickerId,
                            onDragLayer = { kind, id, dx, dy ->
                                onUpdateState(false) { st ->
                                    if (kind == "TEXT") {
                                        st.copy(textLayers = st.textLayers.map {
                                            if (it.id == id) it.copy(
                                                xFraction = (it.xFraction + dx).coerceIn(0.05f, 0.95f),
                                                yFraction = (it.yFraction + dy).coerceIn(0.05f, 0.95f),
                                            ) else it
                                        })
                                    } else {
                                        st.copy(stickerLayers = st.stickerLayers.map {
                                            if (it.id == id) it.copy(
                                                xFraction = (it.xFraction + dx).coerceIn(0.05f, 0.95f),
                                                yFraction = (it.yFraction + dy).coerceIn(0.05f, 0.95f),
                                            ) else it
                                        })
                                    }
                                }
                            },
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                    if (isRendering) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = CircleShape,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.padding(8.dp).size(16.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            val toolsBlock: @Composable (Modifier) -> Unit = { mod ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = if (isWide) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = mod,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Tool Tab Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhotoToolTab.entries.forEach { tab ->
                                StudioChip(
                                    label = tab.label,
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    testTag = "photo_tab_${tab.name.lowercase()}",
                                )
                            }
                            StudioChip(
                                label = "Reset",
                                selected = false,
                                icon = Icons.Rounded.Refresh,
                                onClick = onReset,
                            )
                        }

                        // Active Tool Controls
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            when (activeTab) {
                                PhotoToolTab.ADJUST -> PhotoAdjustPanel(photoState, onUpdateState)
                                PhotoToolTab.FILTERS -> PhotoFiltersPanel(photoState, onUpdateState)
                                PhotoToolTab.CROP -> PhotoCropGeometryPanel(photoState, onUpdateState)
                                PhotoToolTab.EFFECTS -> PhotoEffectsPanel(photoState, onUpdateState)
                                PhotoToolTab.TEXT -> PhotoTextPanel(photoState, selectedTextId, { selectedTextId = it }, onUpdateState)
                                PhotoToolTab.STICKERS -> PhotoStickersPanel(photoState, selectedStickerId, { selectedStickerId = it }, onPickCustomPng, onUpdateState)
                                PhotoToolTab.DRAW -> PhotoDrawPanel(
                                    brushMode = brushMode,
                                    brushColor = brushColor,
                                    brushSize = brushSize,
                                    brushOpacity = brushOpacity,
                                    strokeCount = photoState.drawStrokes.size,
                                    onModeChange = { brushMode = it },
                                    onColorChange = { brushColor = it },
                                    onSizeChange = { brushSize = it },
                                    onOpacityChange = { brushOpacity = it },
                                    onUndoStroke = {
                                        onUpdateState(true) {
                                            if (it.drawStrokes.isEmpty()) it else it.copy(drawStrokes = it.drawStrokes.dropLast(1))
                                        }
                                    },
                                    onClearStrokes = { onUpdateState(true) { it.copy(drawStrokes = emptyList()) } },
                                )
                                PhotoToolTab.BACKGROUND -> PhotoBackgroundPanel(photoState, onPickBgImage, onUpdateState)
                                PhotoToolTab.LAYERS -> PhotoLayersPanel(
                                    state = photoState,
                                    onSelectText = { selectedTextId = it; activeTab = PhotoToolTab.TEXT },
                                    onSelectSticker = { selectedStickerId = it; activeTab = PhotoToolTab.STICKERS },
                                    onUpdate = onUpdateState,
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    canvasBlock(Modifier.weight(1.25f).fillMaxHeight())
                    toolsBlock(Modifier.weight(0.95f).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    canvasBlock(Modifier.weight(1.1f).fillMaxWidth())
                    toolsBlock(Modifier.weight(0.9f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun InteractivePhotoCanvas(
    sourceBitmap: Bitmap?,
    previewBitmap: Bitmap,
    state: PhotoEditState,
    compareSplitMode: Boolean,
    splitFraction: Float,
    onSplitChange: (Float) -> Unit,
    drawModeActive: Boolean,
    brushMode: BrushMode,
    brushColor: Long,
    brushSize: Float,
    brushOpacity: Float,
    liveStroke: DrawStroke?,
    onLiveStrokeChange: (DrawStroke?) -> Unit,
    onStrokeCommit: (DrawStroke) -> Unit,
    selectedTextId: String?,
    selectedStickerId: String?,
    onDragLayer: (kind: String, id: String, dx: Float, dy: Float) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val ratio = previewBitmap.width.toFloat() / previewBitmap.height.coerceAtLeast(1)
        val containerRatio = maxWidth.value / maxHeight.value.coerceAtLeast(0.1f)
        val targetW = if (ratio > containerRatio) maxWidth else maxHeight * ratio
        val targetH = if (ratio > containerRatio) maxWidth / ratio else maxHeight

        val dragModifier = when {
            compareSplitMode -> Modifier.pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onSplitChange((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f))
                }
            }
            drawModeActive -> Modifier.pointerInput(brushMode, brushColor, brushSize, brushOpacity) {
                detectDragGestures(
                    onDragStart = { start ->
                        onLiveStrokeChange(
                            DrawStroke(
                                mode = brushMode,
                                colorArgb = brushColor,
                                sizeFraction = brushSize,
                                opacity = brushOpacity,
                                points = listOf(StrokePoint(start.x / size.width, start.y / size.height)),
                            )
                        )
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val cur = liveStroke ?: return@detectDragGestures
                        onLiveStrokeChange(
                            cur.copy(
                                points = cur.points + StrokePoint(
                                    (change.position.x / size.width).coerceIn(0f, 1f),
                                    (change.position.y / size.height).coerceIn(0f, 1f),
                                )
                            )
                        )
                    },
                    onDragEnd = {
                        liveStroke?.let { if (it.points.isNotEmpty()) onStrokeCommit(it) }
                    },
                )
            }
            else -> Modifier.pointerInput(selectedTextId, selectedStickerId) {
                detectDragGestures { change, dragAmount ->
                    val dx = dragAmount.x / size.width.coerceAtLeast(1)
                    val dy = dragAmount.y / size.height.coerceAtLeast(1)
                    when {
                        selectedTextId != null -> { change.consume(); onDragLayer("TEXT", selectedTextId, dx, dy) }
                        selectedStickerId != null -> { change.consume(); onDragLayer("STICKER", selectedStickerId, dx, dy) }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .width(targetW)
                .height(targetH)
                .clip(RoundedCornerShape(8.dp))
                .then(dragModifier),
        ) {
            // Edited preview bitmap
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Edited photo preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            // Before / After split overlay
            if (compareSplitMode && sourceBitmap != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val splitX = size.width * splitFraction
                    clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                        drawImage(
                            image = sourceBitmap.asImageBitmap(),
                            dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        )
                    }
                    drawLine(
                        color = Color.White,
                        start = Offset(splitX, 0f),
                        end = Offset(splitX, size.height),
                        strokeWidth = 3.dp.toPx(),
                    )
                    drawCircle(
                        color = Color(0xFFFF8F42),
                        radius = 12.dp.toPx(),
                        center = Offset(splitX, size.height / 2f),
                    )
                }
                Text(
                    "BEFORE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    "AFTER",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            // Live freehand draw strokes overlay
            val allStrokes = if (liveStroke != null) state.drawStrokes + liveStroke else state.drawStrokes
            if (allStrokes.isNotEmpty() && !compareSplitMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minDim = min(size.width, size.height)
                    allStrokes.forEach { st ->
                        if (st.points.isEmpty()) return@forEach
                        val p = Path().apply {
                            moveTo(st.points.first().x * size.width, st.points.first().y * size.height)
                            st.points.drop(1).forEach { pt -> lineTo(pt.x * size.width, pt.y * size.height) }
                        }
                        val col = when (st.mode) {
                            BrushMode.BRUSH -> Color(st.colorArgb).copy(alpha = st.opacity)
                            BrushMode.ERASER -> Color.Black.copy(alpha = 0.25f)
                            BrushMode.BLUR -> Color(0xFF2CE5B5).copy(alpha = 0.35f)
                            BrushMode.MOSAIC -> Color(0xFFFF8F42).copy(alpha = 0.35f)
                        }
                        drawPath(
                            path = p,
                            color = col,
                            style = Stroke(width = (st.sizeFraction * minDim).coerceAtLeast(4f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }

            // Live shape sticker previews
            if (!compareSplitMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minDim = min(size.width, size.height)
                    state.stickerLayers.filter { it.kind == "SHAPE" }.forEach { s ->
                        val cx = s.xFraction * size.width
                        val cy = s.yFraction * size.height
                        val sz = minDim * 0.16f * s.scale
                        val col = Color(s.colorArgb).copy(alpha = s.opacity)
                        translate(cx, cy) {
                            rotate(s.rotationDeg, pivot = Offset.Zero) {
                                when (s.shapeType) {
                                    StickerShapeType.CIRCLE -> drawCircle(col, sz / 2f)
                                    StickerShapeType.ROUNDED_RECT -> drawRoundRect(col, Offset(-sz * 0.6f, -sz * 0.38f), Size(sz * 1.2f, sz * 0.76f), CornerRadius(sz * 0.14f))
                                    StickerShapeType.LINE -> drawLine(col, Offset(-sz * 0.65f, 0f), Offset(sz * 0.65f, 0f), strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                                    StickerShapeType.ARROW -> {
                                        val sw = 5.dp.toPx()
                                        drawLine(col, Offset(-sz * 0.5f, 0f), Offset(sz * 0.4f, 0f), sw, StrokeCap.Round)
                                        drawLine(col, Offset(sz * 0.1f, -sz * 0.28f), Offset(sz * 0.42f, 0f), sw, StrokeCap.Round)
                                        drawLine(col, Offset(sz * 0.1f, sz * 0.28f), Offset(sz * 0.42f, 0f), sw, StrokeCap.Round)
                                    }
                                    else -> {
                                        val star = Path()
                                        val pts = if (s.shapeType == StickerShapeType.TRIANGLE) 3 else 5
                                        for (i in 0 until pts * 2) {
                                            val ang = -Math.PI / 2 + Math.PI * i / pts
                                            val r = if (i % 2 == 0) sz * 0.5f else sz * 0.24f
                                            val px = (cos(ang) * r).toFloat()
                                            val py = (sin(ang) * r).toFloat()
                                            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                                        }
                                        star.close()
                                        drawPath(star, col)
                                    }
                                }
                            }
                        }
                    }
                }

                // Emoji sticker previews
                state.stickerLayers.filter { it.kind == "EMOJI" }.forEach { s ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(
                                start = (targetW * s.xFraction - 22.dp).coerceAtLeast(0.dp),
                                top = (targetH * s.yFraction - 22.dp).coerceAtLeast(0.dp),
                            ),
                    ) {
                        Text(
                            text = s.emoji,
                            fontSize = (28f * s.scale).coerceIn(14f, 72f).sp,
                            modifier = Modifier,
                        )
                    }
                }

                // Text overlay previews
                state.textLayers.forEach { t ->
                    val ff = when (t.font) {
                        TextFontOption.SPACE_GROTESK -> SpaceGroteskFontFamily
                        TextFontOption.PLUS_JAKARTA -> PlusJakartaSansFontFamily
                        TextFontOption.JETBRAINS_MONO -> JetBrainsMonoFontFamily
                        TextFontOption.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
                        TextFontOption.CURSIVE -> androidx.compose.ui.text.font.FontFamily.Cursive
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(
                                start = (targetW * t.xFraction - 60.dp).coerceAtLeast(0.dp),
                                top = (targetH * t.yFraction - 18.dp).coerceAtLeast(0.dp),
                            )
                            .background(
                                Color(t.bgColorArgb).copy(alpha = t.bgOpacity * t.opacity),
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = t.text,
                            fontFamily = ff,
                            fontSize = (t.sizeSp * 0.65f).coerceIn(11f, 44f).sp,
                            fontWeight = if (t.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (t.isItalic) FontStyle.Italic else FontStyle.Normal,
                            color = Color(t.colorArgb).copy(alpha = t.opacity),
                        )
                    }
                }
            }
        }
    }
}
