package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AudioEditState
import com.example.data.AudioTrackItem
import com.example.engine.AudioEngine
import com.example.ui.components.EmptyStudioCard
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSlider
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.TimecodeTextStyle
import com.example.viewmodel.formatDuration
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

@Composable
fun AudioEditorScreen(
    title: String,
    audioState: AudioEditState,
    canUndo: Boolean,
    canRedo: Boolean,
    onUpdateState: (Boolean, (AudioEditState) -> AudioEditState) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportAudio: () -> Unit,
    onExtractFromVideo: () -> Unit,
    onVoiceOverRecorded: (File) -> Unit,
    onExport: () -> Unit,
    onMessage: (String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    var selectedTrackId by remember(audioState.tracks) {
        mutableStateOf(audioState.tracks.firstOrNull()?.id)
    }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }

    // Real MediaRecorder voice-over state
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeRecordFile by remember { mutableStateOf<File?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordElapsedMs by remember { mutableLongStateOf(0L) }

    fun beginRecording() {
        runCatching {
            val (rec, file) = AudioEngine.startVoiceRecorder(context)
            activeRecorder = rec
            activeRecordFile = file
            isRecording = true
            recordElapsedMs = 0L
        }.onFailure {
            onMessage("Could not start microphone recording: ${it.message}")
        }
    }

    fun stopRecording() {
        val rec = activeRecorder
        val file = activeRecordFile
        isRecording = false
        activeRecorder = null
        activeRecordFile = null
        runCatching {
            rec?.stop()
            rec?.release()
            if (file != null && file.exists() && file.length() > 500L) {
                onVoiceOverRecorded(file)
            }
        }.onFailure {
            runCatching { rec?.release() }
            onMessage("Recording was too short or interrupted")
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginRecording() else onMessage("Microphone permission is required for voice-over recording.")
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(100L)
            recordElapsedMs += 100L
        }
    }

    // Real multi-track MediaPlayer pool
    val players = remember { mutableMapOf<String, MediaPlayer>() }

    fun stopAllPlayers() {
        players.values.forEach { runCatching { it.stop(); it.release() } }
        players.clear()
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAllPlayers()
            if (isRecording) runCatching { activeRecorder?.stop(); activeRecorder?.release() }
        }
    }

    val totalDurationMs = audioState.totalDurationMs.coerceAtLeast(1000L)

    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            players.values.forEach { runCatching { if (it.isPlaying) it.pause() } }
            return@LaunchedEffect
        }
        val anySolo = audioState.tracks.any { it.isSolo }
        audioState.tracks.forEach { t ->
            if (t.path.isBlank() || !File(t.path).exists()) return@forEach
            val audible = if (anySolo) t.isSolo else !t.isMuted
            if (!audible) return@forEach
            val mp = players.getOrPut(t.id) {
                MediaPlayer().apply {
                    setDataSource(t.path)
                    prepare()
                }
            }
            val trackLocal = ((playheadMs - t.delayMs) * t.speed).toLong()
            if (trackLocal in 0L..(t.trimEndMs - t.trimStartMs)) {
                runCatching {
                    val seekTarget = (t.trimStartMs + trackLocal).toInt()
                    mp.seekTo(seekTarget)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        mp.playbackParams = PlaybackParams().setSpeed(t.speed.coerceIn(0.5f, 2f))
                    }
                    val v = (t.volume * audioState.masterVolume).coerceIn(0f, 1f)
                    mp.setVolume(v, v)
                    mp.start()
                }
            }
        }
        while (isPlaying) {
            delay(50L)
            val next = playheadMs + 50L
            // Apply fade-in / fade-out automation dynamically
            audioState.tracks.forEach { t ->
                val mp = players[t.id] ?: return@forEach
                val elapsedInTrack = next - t.delayMs
                val effDur = t.effectiveDurationMs
                if (elapsedInTrack in 0L..effDur) {
                    var gain = t.volume * audioState.masterVolume
                    if (t.fadeInMs > 0L && elapsedInTrack < t.fadeInMs) {
                        gain *= elapsedInTrack.toFloat() / t.fadeInMs
                    }
                    if (t.fadeOutMs > 0L && elapsedInTrack > effDur - t.fadeOutMs) {
                        gain *= ((effDur - elapsedInTrack).toFloat() / t.fadeOutMs).coerceAtLeast(0f)
                    }
                    val clamped = gain.coerceIn(0f, 1f)
                    runCatching { mp.setVolume(clamped, clamped) }
                    if (!mp.isPlaying) {
                        runCatching {
                            mp.seekTo((t.trimStartMs + (elapsedInTrack * t.speed).toLong()).toInt())
                            mp.start()
                        }
                    }
                } else if (mp.isPlaying) {
                    runCatching { mp.pause() }
                }
            }
            if (next >= totalDurationMs) {
                playheadMs = 0L
                stopAllPlayers()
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
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(start = 8.dp).size(22.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                IconButton(onClick = onUndo, enabled = canUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = onRedo, enabled = canRedo) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = onSave) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save Audio Project")
                }
                Button(
                    onClick = onExport,
                    enabled = audioState.tracks.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(40.dp).testTag("audio_export_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WAV")
                }
            }
        }

        // Source Import & Voice-Over Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onImportAudio,
                modifier = Modifier.weight(1f).height(48.dp).testTag("audio_import_button"),
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import", maxLines = 1)
            }
            OutlinedButton(
                onClick = onExtractFromVideo,
                modifier = Modifier.weight(1f).height(48.dp).testTag("audio_extract_button"),
            ) {
                Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("From Video", maxLines = 1)
            }
            Button(
                onClick = {
                    if (isRecording) {
                        stopRecording()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) beginRecording() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecording) StudioCoral else MaterialTheme.colorScheme.secondary,
                    contentColor = Color(0xFF0A0B0E),
                ),
                modifier = Modifier.weight(1f).height(48.dp).testTag("audio_record_button"),
            ) {
                Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isRecording) formatDuration(recordElapsedMs) else "Record", maxLines = 1)
            }
        }

        if (audioState.tracks.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStudioCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Multi-Track Audio Studio",
                    subtitle = "Import MP3/WAV/AAC files, extract audio directly from videos, or record a voice-over. Trim, split, adjust fades, speed, delay, and export a mixed WAV.",
                    actionLabel = "Import Audio File",
                    onAction = onImportAudio,
                    actionTestTag = "audio_empty_import_button",
                )
            }
            return@Column
        }

        // Transport & Master Volume Row
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("audio_play_pause_button"),
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFF0A0B0E),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${formatDuration(playheadMs)} / ${formatDuration(totalDurationMs)}",
                            style = TimecodeTextStyle,
                        )
                    }
                    Text("Master ${(audioState.masterVolume * 100).toInt()}%", style = TimecodeTextStyle, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = playheadMs.toFloat(),
                    onValueChange = { playheadMs = it.toLong() },
                    valueRange = 0f..totalDurationMs.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                )
                StudioSlider(
                    label = "Master Gain",
                    value = audioState.masterVolume * 100f,
                    valueRange = 0f..150f,
                    defaultValue = 100f,
                    suffix = "%",
                    onValueChange = { v -> onUpdateState(false) { it.copy(masterVolume = v / 100f) } },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Multi-Track List with Real Waveform Canvas
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(audioState.tracks, key = { it.id }) { track ->
                val isSelected = track.id == selectedTrackId
                val trackColor = Color(track.colorArgb)
                fun patchTrack(rec: Boolean = false, fn: (AudioTrackItem) -> AudioTrackItem) {
                    onUpdateState(rec) { st ->
                        st.copy(tracks = st.tracks.map { if (it.id == track.id) fn(it) else it })
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) trackColor else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().clickable { selectedTrackId = track.id },
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatDuration(track.effectiveDurationMs)} • Delay ${formatDuration(track.delayMs)} • ${"%.1f".format(track.speed)}x",
                                    style = TimecodeTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StudioChip("Solo", track.isSolo, { patchTrack(true) { it.copy(isSolo = !it.isSolo) } })
                                IconButton(onClick = { patchTrack(true) { it.copy(isMuted = !it.isMuted) } }) {
                                    Icon(
                                        if (track.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                        contentDescription = "Mute track",
                                        tint = if (track.isMuted) StudioCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    val splitPoint = ((playheadMs - track.delayMs) * track.speed).toLong() + track.trimStartMs
                                    if (splitPoint > track.trimStartMs + 250L && splitPoint < track.trimEndMs - 250L) {
                                        val first = track.copy(trimEndMs = splitPoint)
                                        val second = track.copy(
                                            id = UUID.randomUUID().toString(),
                                            title = "${track.title} B",
                                            trimStartMs = splitPoint,
                                            delayMs = playheadMs,
                                        )
                                        onUpdateState(true) { st ->
                                            val list = st.tracks.toMutableList()
                                            val idx = list.indexOfFirst { it.id == track.id }
                                            if (idx >= 0) {
                                                list[idx] = first
                                                list.add(idx + 1, second)
                                            }
                                            st.copy(tracks = list)
                                        }
                                    } else {
                                        onMessage("Move playhead inside this track to split")
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = "Split track", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = {
                                    stopAllPlayers()
                                    onUpdateState(true) { st -> st.copy(tracks = st.tracks.filterNot { it.id == track.id }) }
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete track", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Waveform Canvas with Playhead Progress
                        val progress = ((playheadMs - track.delayMs).toFloat() / track.effectiveDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A0B0E)),
                        ) {
                            val bars = track.waveform.ifEmpty { List(48) { 0.4f } }
                            val gap = 2.dp.toPx()
                            val barW = ((size.width - gap * bars.size) / bars.size).coerceAtLeast(2f)
                            bars.forEachIndexed { i, amp ->
                                val x = i * (barW + gap)
                                val h = (amp * size.height * 0.85f).coerceAtLeast(4f)
                                val y = (size.height - h) / 2f
                                val active = (i.toFloat() / bars.size) <= progress
                                drawRoundRect(
                                    color = if (active) trackColor else trackColor.copy(alpha = 0.3f),
                                    topLeft = Offset(x, y),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                            }
                            if (progress in 0.01f..0.99f) {
                                val px = progress * size.width
                                drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
                            }
                        }

                        if (isSelected) {
                            StudioSlider("Volume", track.volume * 100f, 0f..180f, { v -> patchTrack { it.copy(volume = v / 100f) } }, defaultValue = 100f, suffix = "%")
                            StudioSlider("Speed", track.speed, 0.5f..2.0f, { sp -> patchTrack { it.copy(speed = sp) } }, defaultValue = 1f, suffix = "x", precision = 2)
                            StudioSlider("Start Delay", track.delayMs / 1000f, 0f..15f, { d -> patchTrack { it.copy(delayMs = (d * 1000f).toLong()) } }, suffix = "s", precision = 1)
                            StudioSlider("Trim Start", track.trimStartMs / 1000f, 0f..((track.trimEndMs - 300L).coerceAtLeast(100L) / 1000f), { s -> patchTrack { it.copy(trimStartMs = (s * 1000f).toLong()) } }, suffix = "s", precision = 1)
                            StudioSlider("Trim End", track.trimEndMs / 1000f, ((track.trimStartMs + 300L) / 1000f)..(track.sourceDurationMs.coerceAtLeast(500L) / 1000f), { s -> patchTrack { it.copy(trimEndMs = (s * 1000f).toLong()) } }, defaultValue = track.sourceDurationMs / 1000f, suffix = "s", precision = 1)
                            StudioSlider("Fade In", track.fadeInMs / 1000f, 0f..4f, { f -> patchTrack { it.copy(fadeInMs = (f * 1000f).toLong()) } }, suffix = "s", precision = 1)
                            StudioSlider("Fade Out", track.fadeOutMs / 1000f, 0f..4f, { f -> patchTrack { it.copy(fadeOutMs = (f * 1000f).toLong()) } }, suffix = "s", precision = 1)
                        }
                    }
                }
            }
        }
    }
}
