package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AudioEditState
import com.example.data.AudioTrackItem
import com.example.data.DeviceVideoCapabilities
import com.example.data.ExportProgressState
import com.example.data.PhotoEditState
import com.example.data.PhotoExportFormat
import com.example.data.PreferencesManager
import com.example.data.ProjectEntity
import com.example.data.ProjectJsonCodec
import com.example.data.ProjectRepository
import com.example.data.ProjectType
import com.example.data.StudioDestination
import com.example.data.StudioPreferences
import com.example.data.SubtitleItem
import com.example.data.VideoAudioBed
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoResolutionOption
import com.example.engine.AudioEngine
import com.example.engine.PhotoProcessor
import com.example.engine.VideoEngine
import com.example.engine.VideoExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = AppDatabase.getInstance(context)
    val repository = ProjectRepository(context, db.projectDao())
    private val prefsManager = PreferencesManager(context)

    val preferences: StateFlow<StudioPreferences> = prefsManager.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioPreferences())

    val projects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentDestination = MutableStateFlow(StudioDestination.HOME)
    val currentDestination: StateFlow<StudioDestination> = _currentDestination.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    val videoCapabilities: DeviceVideoCapabilities = VideoEngine.inspectDeviceCapabilities()

    // Active project metadata
    private val _activePhotoProjectId = MutableStateFlow<String?>(null)
    val activePhotoProjectId: StateFlow<String?> = _activePhotoProjectId.asStateFlow()
    private val _activePhotoTitle = MutableStateFlow("Untitled Photo")
    val activePhotoTitle: StateFlow<String> = _activePhotoTitle.asStateFlow()

    private val _activeVideoProjectId = MutableStateFlow<String?>(null)
    val activeVideoProjectId: StateFlow<String?> = _activeVideoProjectId.asStateFlow()
    private val _activeVideoTitle = MutableStateFlow("Untitled Video")
    val activeVideoTitle: StateFlow<String> = _activeVideoTitle.asStateFlow()

    private val _activeAudioProjectId = MutableStateFlow<String?>(null)
    val activeAudioProjectId: StateFlow<String?> = _activeAudioProjectId.asStateFlow()
    private val _activeAudioTitle = MutableStateFlow("Untitled Audio")
    val activeAudioTitle: StateFlow<String> = _activeAudioTitle.asStateFlow()

    // --- Photo Editor State + Undo/Redo ---
    private val _photoState = MutableStateFlow(
        PhotoEditState(sourceResId = R.drawable.img_sample_photo_1798635678222)
    )
    val photoState: StateFlow<PhotoEditState> = _photoState.asStateFlow()
    private val photoUndo = ArrayDeque<PhotoEditState>()
    private val photoRedo = ArrayDeque<PhotoEditState>()
    private val _photoCanUndo = MutableStateFlow(false)
    val photoCanUndo: StateFlow<Boolean> = _photoCanUndo.asStateFlow()
    private val _photoCanRedo = MutableStateFlow(false)
    val photoCanRedo: StateFlow<Boolean> = _photoCanRedo.asStateFlow()

    private val _photoSourceBitmap = MutableStateFlow<Bitmap?>(null)
    val photoSourceBitmap: StateFlow<Bitmap?> = _photoSourceBitmap.asStateFlow()
    private val _photoPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val photoPreviewBitmap: StateFlow<Bitmap?> = _photoPreviewBitmap.asStateFlow()
    private val _isRenderingPhoto = MutableStateFlow(false)
    val isRenderingPhoto: StateFlow<Boolean> = _isRenderingPhoto.asStateFlow()
    private var photoRenderJob: Job? = null
    private var photoAutoSaveJob: Job? = null

    // --- Video Editor State + Undo/Redo ---
    private val _videoState = MutableStateFlow(VideoEditState())
    val videoState: StateFlow<VideoEditState> = _videoState.asStateFlow()
    private val videoUndo = ArrayDeque<VideoEditState>()
    private val videoRedo = ArrayDeque<VideoEditState>()
    private val _videoCanUndo = MutableStateFlow(false)
    val videoCanUndo: StateFlow<Boolean> = _videoCanUndo.asStateFlow()
    private val _videoCanRedo = MutableStateFlow(false)
    val videoCanRedo: StateFlow<Boolean> = _videoCanRedo.asStateFlow()
    private val _clipThumbnails = MutableStateFlow<Map<String, List<Bitmap>>>(emptyMap())
    val clipThumbnails: StateFlow<Map<String, List<Bitmap>>> = _clipThumbnails.asStateFlow()
    private val _copiedVideoClip = MutableStateFlow<VideoClipItem?>(null)
    val copiedVideoClip: StateFlow<VideoClipItem?> = _copiedVideoClip.asStateFlow()
    private var videoAutoSaveJob: Job? = null

    // --- Audio Editor State + Undo/Redo ---
    private val _audioState = MutableStateFlow(AudioEditState())
    val audioState: StateFlow<AudioEditState> = _audioState.asStateFlow()
    private val audioUndo = ArrayDeque<AudioEditState>()
    private val audioRedo = ArrayDeque<AudioEditState>()
    private val _audioCanUndo = MutableStateFlow(false)
    val audioCanUndo: StateFlow<Boolean> = _audioCanUndo.asStateFlow()
    private val _audioCanRedo = MutableStateFlow(false)
    val audioCanRedo: StateFlow<Boolean> = _audioCanRedo.asStateFlow()
    private var audioAutoSaveJob: Job? = null

    // --- Export State ---
    private val _showExportSheet = MutableStateFlow<ProjectType?>(null)
    val showExportSheet: StateFlow<ProjectType?> = _showExportSheet.asStateFlow()
    private val _exportState = MutableStateFlow(ExportProgressState())
    val exportState: StateFlow<ExportProgressState> = _exportState.asStateFlow()
    private var exportJob: Job? = null

    // --- Storage stats ---
    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    init {
        loadPhotoSource(_photoState.value.sourcePath, _photoState.value.sourceResId)
        refreshStorageUsage()
    }

    fun navigate(dest: StudioDestination) {
        _currentDestination.value = dest
        if (dest == StudioDestination.SETTINGS) refreshStorageUsage()
    }

    fun postMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun refreshStorageUsage() {
        viewModelScope.launch {
            _storageBytes.value = repository.calculateStorageBytes()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val cleared = repository.clearTempExportsAndCache()
            refreshStorageUsage()
            postMessage("Cleared ${formatBytes(cleared)} of temporary cache")
        }
    }

    // --- Preferences ---
    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { prefsManager.setDarkTheme(enabled) }
    fun setAutoSave(enabled: Boolean) = viewModelScope.launch { prefsManager.setAutoSave(enabled) }
    fun setSnapToGrid(enabled: Boolean) = viewModelScope.launch { prefsManager.setSnapToGrid(enabled) }
    fun setDefaultPhotoFormat(f: PhotoExportFormat) = viewModelScope.launch { prefsManager.setDefaultPhotoFormat(f) }
    fun setDefaultPhotoQuality(q: Int) = viewModelScope.launch { prefsManager.setDefaultPhotoQuality(q) }
    fun setDefaultVideoResolution(r: VideoResolutionOption) = viewModelScope.launch { prefsManager.setDefaultVideoResolution(r) }
    fun setDefaultVideoFps(fps: Int) = viewModelScope.launch { prefsManager.setDefaultVideoFps(fps) }

    // -------------------------------------------------------------------------
    // PHOTO EDITOR ACTIONS
    // -------------------------------------------------------------------------

    fun openSamplePhoto(resId: Int, title: String) {
        photoUndo.clear(); photoRedo.clear(); syncPhotoUndoFlags()
        val id = UUID.randomUUID().toString()
        _activePhotoProjectId.value = id
        _activePhotoTitle.value = title
        val next = PhotoEditState(sourceResId = resId)
        _photoState.value = next
        loadPhotoSource("", resId)
        navigate(StudioDestination.PHOTO)
        schedulePhotoAutoSave(immediate = true)
    }

    fun importPhotoUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.mediaDir, "jpg")
                photoUndo.clear(); photoRedo.clear(); syncPhotoUndoFlags()
                _activePhotoProjectId.value = UUID.randomUUID().toString()
                _activePhotoTitle.value = name.ifBlank { "Imported Photo" }
                val next = PhotoEditState(sourcePath = file.absolutePath, sourceResId = 0)
                _photoState.value = next
                loadPhotoSource(file.absolutePath, 0)
                navigate(StudioDestination.PHOTO)
                schedulePhotoAutoSave(immediate = true)
                postMessage("Imported ${name.ifBlank { "photo" }} (original preserved)")
            }.onFailure {
                postMessage("Could not import photo: ${it.message}")
            }
        }
    }

    fun importCustomPngSticker(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, _) = repository.copyUriToInternal(uri, repository.mediaDir, "png")
                updatePhotoState {
                    it.copy(
                        stickerLayers = it.stickerLayers + com.example.data.StickerOverlayLayer(
                            kind = "IMAGE",
                            imagePath = file.absolutePath,
                            scale = 1.15f,
                        )
                    )
                }
                postMessage("PNG sticker added")
            }.onFailure {
                postMessage("Failed to load sticker image")
            }
        }
    }

    fun importPhotoBackgroundUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, _) = repository.copyUriToInternal(uri, repository.mediaDir, "jpg")
                updatePhotoState {
                    it.copy(
                        backgroundMode = com.example.data.BackgroundMode.IMAGE,
                        bgImagePath = file.absolutePath,
                        keyTolerance = if (it.keyTolerance <= 0f) 32f else it.keyTolerance,
                    )
                }
                postMessage("Custom background set")
            }.onFailure {
                postMessage("Failed to load background image")
            }
        }
    }

    private fun loadPhotoSource(path: String, resId: Int) {
        viewModelScope.launch {
            val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PhotoProcessor.loadSourceBitmap(context, path, resId, 1080)
            }
            if (bmp == null) {
                postMessage("Unable to decode image file")
                return@launch
            }
            _photoSourceBitmap.value = bmp
            triggerPhotoRender()
        }
    }

    fun updatePhotoState(recordUndo: Boolean = true, transform: (PhotoEditState) -> PhotoEditState) {
        val prev = _photoState.value
        val next = transform(prev)
        if (next == prev) return
        if (recordUndo) {
            photoUndo.addLast(prev)
            if (photoUndo.size > 30) photoUndo.removeFirst()
            photoRedo.clear()
            syncPhotoUndoFlags()
        }
        _photoState.value = next
        triggerPhotoRender()
        schedulePhotoAutoSave()
    }

    fun undoPhoto() {
        val prev = photoUndo.removeLastOrNull() ?: return
        photoRedo.addLast(_photoState.value)
        _photoState.value = prev
        syncPhotoUndoFlags()
        triggerPhotoRender()
        schedulePhotoAutoSave()
    }

    fun redoPhoto() {
        val next = photoRedo.removeLastOrNull() ?: return
        photoUndo.addLast(_photoState.value)
        _photoState.value = next
        syncPhotoUndoFlags()
        triggerPhotoRender()
        schedulePhotoAutoSave()
    }

    fun resetPhotoEdits() {
        val cur = _photoState.value
        updatePhotoState {
            PhotoEditState(sourcePath = cur.sourcePath, sourceResId = cur.sourceResId)
        }
        postMessage("Reset all adjustments")
    }

    private fun syncPhotoUndoFlags() {
        _photoCanUndo.value = photoUndo.isNotEmpty()
        _photoCanRedo.value = photoRedo.isNotEmpty()
    }

    private fun triggerPhotoRender() {
        val src = _photoSourceBitmap.value ?: return
        val snapshot = _photoState.value
        photoRenderJob?.cancel()
        photoRenderJob = viewModelScope.launch {
            _isRenderingPhoto.value = true
            delay(28L) // Slight debounce keeps sliders buttery smooth
            val rendered = runCatching {
                PhotoProcessor.render(context, src, snapshot, maxOutputDim = 1024, includeOverlays = false)
            }.getOrNull()
            if (rendered != null) {
                _photoPreviewBitmap.value = rendered
            }
            _isRenderingPhoto.value = false
        }
    }

    fun savePhotoProjectNow() = schedulePhotoAutoSave(immediate = true, notify = true)

    private fun schedulePhotoAutoSave(immediate: Boolean = false, notify: Boolean = false) {
        if (!immediate && !preferences.value.autoSaveEnabled) return
        photoAutoSaveJob?.cancel()
        photoAutoSaveJob = viewModelScope.launch {
            if (!immediate) delay(900L)
            val id = _activePhotoProjectId.value ?: UUID.randomUUID().toString().also {
                _activePhotoProjectId.value = it
            }
            val state = _photoState.value
            val preview = _photoPreviewBitmap.value ?: _photoSourceBitmap.value
            val thumb = if (preview != null) repository.saveThumbnail(id, preview) else ""
            repository.saveProject(
                ProjectEntity(
                    id = id,
                    title = _activePhotoTitle.value,
                    type = ProjectType.PHOTO.name,
                    mediaPath = state.sourcePath,
                    thumbnailPath = thumb,
                    stateJson = ProjectJsonCodec.encodePhotoState(state),
                    width = preview?.width ?: 0,
                    height = preview?.height ?: 0,
                )
            )
            if (notify) postMessage("Project saved")
        }
    }

    // -------------------------------------------------------------------------
    // VIDEO EDITOR ACTIONS
    // -------------------------------------------------------------------------

    fun startNewVideoProject() {
        videoUndo.clear(); videoRedo.clear(); syncVideoUndoFlags()
        _activeVideoProjectId.value = UUID.randomUUID().toString()
        _activeVideoTitle.value = "Video Project"
        _videoState.value = VideoEditState()
        _clipThumbnails.value = emptyMap()
        navigate(StudioDestination.VIDEO)
    }

    fun importVideoUri(uri: Uri, openEditor: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.mediaDir, "mp4")
                val meta = VideoEngine.extractMetadata(file.absolutePath)
                val (dispW, dispH) = com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(
                    meta.width, meta.height, meta.rotationDeg
                )
                val clip = VideoClipItem(
                    path = file.absolutePath,
                    title = name.ifBlank { "Clip" },
                    sourceDurationMs = meta.durationMs.coerceAtLeast(500L),
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs.coerceAtLeast(500L),
                    width = dispW,
                    height = dispH,
                )
                if (_activeVideoProjectId.value == null) {
                    _activeVideoProjectId.value = UUID.randomUUID().toString()
                    _activeVideoTitle.value = name.ifBlank { "Video Edit" }
                }
                val isFirstClip = _videoState.value.clips.isEmpty()
                updateVideoState { st ->
                    st.copy(
                        // Match the imported video's real orientation automatically on the first clip
                        aspectRatio = if (isFirstClip) com.example.data.AspectRatioPreset.FREE else st.aspectRatio,
                        clips = st.clips + clip,
                    )
                }
                if (openEditor) navigate(StudioDestination.VIDEO)
                loadThumbnailsForClip(clip)
                postMessage("Added ${clip.title} (${dispW}×${dispH} • ${formatDuration(meta.durationMs)})")
            }.onFailure {
                postMessage("Could not import video: ${it.message}")
            }
        }
    }

    fun copyClipThumbnails(sourceClipId: String, newClipId: String) {
        val existing = _clipThumbnails.value[sourceClipId]
        if (!existing.isNullOrEmpty()) {
            _clipThumbnails.value = _clipThumbnails.value + (newClipId to existing)
        }
    }

    private fun loadThumbnailsForClip(clip: VideoClipItem) {
        viewModelScope.launch {
            val frames = if (clip.isFreezeFrame) {
                val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    PhotoProcessor.loadSourceBitmap(context, clip.path, 0, 220)
                }
                if (bmp != null) listOf(bmp) else emptyList()
            } else {
                VideoEngine.extractThumbnailStrip(clip.path, frameCount = 8)
            }
            if (frames.isNotEmpty()) {
                _clipThumbnails.value = _clipThumbnails.value + (clip.id to frames)
            }
        }
    }

    fun captureFreezeFrame(clip: VideoClipItem, timeMs: Long) {
        viewModelScope.launch {
            val file = VideoEngine.captureFreezeFrameToFile(context, clip.path, timeMs)
            if (file == null) {
                postMessage("Unable to capture freeze frame")
                return@launch
            }
            val freezeClip = VideoClipItem(
                path = file.absolutePath,
                title = "Freeze Frame",
                sourceDurationMs = 2000L,
                trimStartMs = 0L,
                trimEndMs = 2000L,
                isFreezeFrame = true,
                width = clip.width,
                height = clip.height,
            )
            updateVideoState { st ->
                val idx = st.clips.indexOfFirst { it.id == clip.id }
                val list = st.clips.toMutableList()
                if (idx >= 0) list.add(idx + 1, freezeClip) else list.add(freezeClip)
                st.copy(clips = list)
            }
            loadThumbnailsForClip(freezeClip)
            postMessage("Inserted 2s freeze frame")
        }
    }

    fun copyVideoClip(clip: VideoClipItem) {
        _copiedVideoClip.value = clip
        postMessage("Copied ${clip.title}")
    }

    fun pasteVideoClip() {
        val clip = _copiedVideoClip.value ?: return
        val pasted = clip.copy(id = UUID.randomUUID().toString())
        updateVideoState { it.copy(clips = it.clips + pasted) }
        copyClipThumbnails(clip.id, pasted.id)
        if (_clipThumbnails.value[pasted.id].isNullOrEmpty()) {
            loadThumbnailsForClip(pasted)
        }
        postMessage("Pasted ${pasted.title}")
    }

    fun replaceVideoClipUri(clipId: String, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.mediaDir, "mp4")
                val meta = VideoEngine.extractMetadata(file.absolutePath)
                val (dispW, dispH) = com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(
                    meta.width, meta.height, meta.rotationDeg
                )
                var updatedClip: VideoClipItem? = null
                updateVideoState { st ->
                    st.copy(clips = st.clips.map { c ->
                        if (c.id == clipId) {
                            c.copy(
                                path = file.absolutePath,
                                title = name.ifBlank { "Clip" },
                                sourceDurationMs = meta.durationMs.coerceAtLeast(500L),
                                trimStartMs = 0L,
                                trimEndMs = meta.durationMs.coerceAtLeast(500L),
                                isFreezeFrame = false,
                                width = dispW,
                                height = dispH,
                            ).also { updatedClip = it }
                        } else c
                    })
                }
                updatedClip?.let { loadThumbnailsForClip(it) }
                postMessage("Replaced clip with ${name.ifBlank { "video" }} (${dispW}×${dispH})")
            }.onFailure { postMessage("Failed to replace clip: ${it.message}") }
        }
    }

    fun importVideoImageOverlayUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, _) = repository.copyUriToInternal(uri, repository.mediaDir, "png")
                updateVideoState { st ->
                    st.copy(
                        overlays = st.overlays + com.example.data.VideoOverlaySticker(
                            kind = "IMAGE",
                            mediaPath = file.absolutePath,
                            startMs = 0L,
                            endMs = st.totalDurationMs.coerceAtLeast(4000L),
                            xFraction = 0.5f,
                            yFraction = 0.35f,
                            scale = 1.2f,
                        )
                    )
                }
                postMessage("Image overlay added")
            }.onFailure { postMessage("Failed to import overlay image") }
        }
    }

    fun importVideoPipOverlayUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.mediaDir, "mp4")
                val meta = VideoEngine.extractMetadata(file.absolutePath)
                updateVideoState { st ->
                    st.copy(
                        overlays = st.overlays + com.example.data.VideoOverlaySticker(
                            kind = "VIDEO",
                            mediaPath = file.absolutePath,
                            startMs = 0L,
                            endMs = meta.durationMs.coerceAtLeast(1000L).coerceAtMost(st.totalDurationMs.coerceAtLeast(4000L)),
                            xFraction = 0.72f,
                            yFraction = 0.28f,
                            scale = 1f,
                        )
                    )
                }
                postMessage("PiP video overlay added: ${name.ifBlank { "Clip" }}")
            }.onFailure { postMessage("Failed to import PiP video") }
        }
    }

    fun saveVideoFrameSnapshot(clip: VideoClipItem, timeMs: Long) {
        viewModelScope.launch {
            val bmp = VideoEngine.extractFrameAt(clip.path, timeMs, 1920)
            if (bmp == null) {
                postMessage("Unable to capture video frame")
                return@launch
            }
            val res = PhotoProcessor.exportToGallery(context, bmp, "${clip.title}_frame", PhotoExportFormat.PNG, 100)
            bmp.recycle()
            res.onSuccess { postMessage("Snapshot saved to Pictures/ChromaCut") }
                .onFailure { postMessage("Failed saving snapshot: ${it.message}") }
        }
    }

    fun addVideoVoiceOver(file: File) {
        viewModelScope.launch {
            val dur = AudioEngine.getDurationMs(file.absolutePath).coerceAtLeast(500L)
            val wf = AudioEngine.generateWaveform(file.absolutePath, barCount = 56)
            updateVideoState {
                it.copy(
                    audioTracks = it.audioTracks + VideoAudioBed(
                        title = "Voice-Over",
                        path = file.absolutePath,
                        trimStartMs = 0L,
                        trimEndMs = dur,
                        isVoiceOver = true,
                        waveform = wf,
                    )
                )
            }
            postMessage("Voice-over added to video timeline")
        }
    }

    fun importVideoAudioUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.audioDir, "mp3")
                val dur = AudioEngine.getDurationMs(file.absolutePath)
                val wf = AudioEngine.generateWaveform(file.absolutePath, barCount = 56)
                updateVideoState {
                    it.copy(
                        audioTracks = it.audioTracks + VideoAudioBed(
                            title = name.ifBlank { "Music" },
                            path = file.absolutePath,
                            trimStartMs = 0L,
                            trimEndMs = dur.coerceAtLeast(1000L),
                            waveform = wf,
                        )
                    )
                }
                postMessage("Added audio bed: $name")
            }.onFailure {
                postMessage("Unable to import audio: ${it.message}")
            }
        }
    }

    fun importSrtUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read SRT file")
                }
                val parsed = ProjectJsonCodec.parseSrt(text)
                if (parsed.isEmpty()) {
                    postMessage("No valid SRT subtitle cues found")
                } else {
                    updateVideoState { it.copy(subtitles = it.subtitles + parsed) }
                    postMessage("Imported ${parsed.size} subtitles from SRT")
                }
            }.onFailure {
                postMessage("Failed reading SRT: ${it.message}")
            }
        }
    }

    fun exportSrtToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val srt = ProjectJsonCodec.exportSrt(_videoState.value.subtitles)
                require(srt.isNotBlank()) { "No captions to export" }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(srt) }
                        ?: error("Unable to open output file")
                }
                postMessage("Exported ${_videoState.value.subtitles.size} captions to SRT")
            }.onFailure {
                postMessage("SRT export failed: ${it.message}")
            }
        }
    }

    fun extractAudioFromClipToAudioStudio(clip: VideoClipItem) {
        viewModelScope.launch {
            VideoEngine.extractAudioFromVideo(context, clip.path)
                .onSuccess { audioFile ->
                    val dur = AudioEngine.getDurationMs(audioFile.absolutePath)
                    val wf = AudioEngine.generateWaveform(audioFile.absolutePath)
                    updateAudioState {
                        it.copy(
                            tracks = it.tracks + AudioTrackItem(
                                title = "${clip.title} Audio",
                                path = audioFile.absolutePath,
                                sourceDurationMs = dur,
                                trimStartMs = 0L,
                                trimEndMs = dur,
                                waveform = wf,
                                colorArgb = 0xFFFF8F42,
                            )
                        )
                    }
                    postMessage("Audio extracted to Audio Studio")
                }
                .onFailure {
                    postMessage(it.message ?: "No audio track found in video")
                }
        }
    }

    fun updateVideoState(recordUndo: Boolean = true, transform: (VideoEditState) -> VideoEditState) {
        val prev = _videoState.value
        val next = transform(prev)
        if (next == prev) return
        if (recordUndo) {
            videoUndo.addLast(prev)
            if (videoUndo.size > 30) videoUndo.removeFirst()
            videoRedo.clear()
            syncVideoUndoFlags()
        }
        _videoState.value = next
        scheduleVideoAutoSave()
    }

    fun undoVideo() {
        val prev = videoUndo.removeLastOrNull() ?: return
        videoRedo.addLast(_videoState.value)
        _videoState.value = prev
        syncVideoUndoFlags()
        scheduleVideoAutoSave()
    }

    fun redoVideo() {
        val next = videoRedo.removeLastOrNull() ?: return
        videoUndo.addLast(_videoState.value)
        _videoState.value = next
        syncVideoUndoFlags()
        scheduleVideoAutoSave()
    }

    private fun syncVideoUndoFlags() {
        _videoCanUndo.value = videoUndo.isNotEmpty()
        _videoCanRedo.value = videoRedo.isNotEmpty()
    }

    fun saveVideoProjectNow() = scheduleVideoAutoSave(immediate = true, notify = true)

    private fun scheduleVideoAutoSave(immediate: Boolean = false, notify: Boolean = false) {
        if (!immediate && !preferences.value.autoSaveEnabled) return
        videoAutoSaveJob?.cancel()
        videoAutoSaveJob = viewModelScope.launch {
            if (!immediate) delay(900L)
            val id = _activeVideoProjectId.value ?: UUID.randomUUID().toString().also {
                _activeVideoProjectId.value = it
            }
            val state = _videoState.value
            val firstClip = state.clips.firstOrNull()
            var thumb = ""
            if (firstClip != null && firstClip.path.isNotBlank()) {
                val frame = if (firstClip.isFreezeFrame) {
                    PhotoProcessor.loadSourceBitmap(context, firstClip.path, 0, 480)
                } else {
                    VideoEngine.extractFrameAt(firstClip.path, firstClip.trimStartMs, 480)
                }
                if (frame != null) {
                    thumb = repository.saveThumbnail(id, frame)
                    frame.recycle()
                }
            }
            repository.saveProject(
                ProjectEntity(
                    id = id,
                    title = _activeVideoTitle.value,
                    type = ProjectType.VIDEO.name,
                    mediaPath = firstClip?.path.orEmpty(),
                    thumbnailPath = thumb,
                    stateJson = ProjectJsonCodec.encodeVideoState(state),
                    durationMs = state.totalDurationMs,
                    width = firstClip?.width ?: 1280,
                    height = firstClip?.height ?: 720,
                )
            )
            if (notify) postMessage("Video project saved")
        }
    }

    // -------------------------------------------------------------------------
    // AUDIO EDITOR ACTIONS
    // -------------------------------------------------------------------------

    fun importAudioUri(uri: Uri, openEditor: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                val (file, name) = repository.copyUriToInternal(uri, repository.audioDir, "mp3")
                addAudioFileTrack(file, name.ifBlank { "Audio Track" }, isVoiceOver = false)
                if (openEditor) navigate(StudioDestination.AUDIO)
            }.onFailure {
                postMessage("Could not import audio: ${it.message}")
            }
        }
    }

    fun extractAudioFromVideoUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (videoFile, name) = repository.copyUriToInternal(uri, repository.mediaDir, "mp4")
                VideoEngine.extractAudioFromVideo(context, videoFile.absolutePath)
                    .onSuccess { audioFile ->
                        addAudioFileTrack(audioFile, "${name.ifBlank { "Video" }} Audio", isVoiceOver = false)
                        postMessage("Extracted audio track")
                    }
                    .onFailure { postMessage(it.message ?: "No audio track found") }
            }.onFailure {
                postMessage("Failed reading video: ${it.message}")
            }
        }
    }

    fun addRecordedVoiceOver(file: File) {
        viewModelScope.launch {
            addAudioFileTrack(file, "Voice-Over", isVoiceOver = true)
            postMessage("Voice-over added to timeline")
        }
    }

    private suspend fun addAudioFileTrack(file: File, title: String, isVoiceOver: Boolean) {
        val dur = AudioEngine.getDurationMs(file.absolutePath).coerceAtLeast(500L)
        val wf = AudioEngine.generateWaveform(file.absolutePath, barCount = 68)
        val colors = listOf(0xFF2CE5B5, 0xFFFF8F42, 0xFF9B7BFF, 0xFF2F6FED, 0xFFFF5C6C)
        val color = if (isVoiceOver) 0xFFFF5C6C else colors[_audioState.value.tracks.size % colors.size]
        if (_activeAudioProjectId.value == null) {
            _activeAudioProjectId.value = UUID.randomUUID().toString()
            _activeAudioTitle.value = title
        }
        updateAudioState {
            it.copy(
                tracks = it.tracks + AudioTrackItem(
                    title = title,
                    path = file.absolutePath,
                    sourceDurationMs = dur,
                    trimStartMs = 0L,
                    trimEndMs = dur,
                    waveform = wf,
                    colorArgb = color,
                    isVoiceOver = isVoiceOver,
                )
            )
        }
    }

    fun updateAudioState(recordUndo: Boolean = true, transform: (AudioEditState) -> AudioEditState) {
        val prev = _audioState.value
        val next = transform(prev)
        if (next == prev) return
        if (recordUndo) {
            audioUndo.addLast(prev)
            if (audioUndo.size > 30) audioUndo.removeFirst()
            audioRedo.clear()
            syncAudioUndoFlags()
        }
        _audioState.value = next
        scheduleAudioAutoSave()
    }

    fun undoAudio() {
        val prev = audioUndo.removeLastOrNull() ?: return
        audioRedo.addLast(_audioState.value)
        _audioState.value = prev
        syncAudioUndoFlags()
        scheduleAudioAutoSave()
    }

    fun redoAudio() {
        val next = audioRedo.removeLastOrNull() ?: return
        audioUndo.addLast(_audioState.value)
        _audioState.value = next
        syncAudioUndoFlags()
        scheduleAudioAutoSave()
    }

    private fun syncAudioUndoFlags() {
        _audioCanUndo.value = audioUndo.isNotEmpty()
        _audioCanRedo.value = audioRedo.isNotEmpty()
    }

    fun saveAudioProjectNow() = scheduleAudioAutoSave(immediate = true, notify = true)

    private fun scheduleAudioAutoSave(immediate: Boolean = false, notify: Boolean = false) {
        if (!immediate && !preferences.value.autoSaveEnabled) return
        audioAutoSaveJob?.cancel()
        audioAutoSaveJob = viewModelScope.launch {
            if (!immediate) delay(900L)
            val id = _activeAudioProjectId.value ?: UUID.randomUUID().toString().also {
                _activeAudioProjectId.value = it
            }
            val state = _audioState.value
            repository.saveProject(
                ProjectEntity(
                    id = id,
                    title = _activeAudioTitle.value,
                    type = ProjectType.AUDIO.name,
                    durationMs = state.totalDurationMs,
                    stateJson = ProjectJsonCodec.encodeAudioState(state),
                )
            )
            if (notify) postMessage("Audio project saved")
        }
    }

    // -------------------------------------------------------------------------
    // PROJECT MANAGEMENT
    // -------------------------------------------------------------------------

    fun openProject(project: ProjectEntity) {
        when (project.projectType) {
            ProjectType.PHOTO -> {
                photoUndo.clear(); photoRedo.clear(); syncPhotoUndoFlags()
                _activePhotoProjectId.value = project.id
                _activePhotoTitle.value = project.title
                val decoded = ProjectJsonCodec.decodePhotoState(project.stateJson)
                _photoState.value = decoded
                loadPhotoSource(decoded.sourcePath, decoded.sourceResId)
                navigate(StudioDestination.PHOTO)
            }
            ProjectType.VIDEO -> {
                videoUndo.clear(); videoRedo.clear(); syncVideoUndoFlags()
                _activeVideoProjectId.value = project.id
                _activeVideoTitle.value = project.title
                val decoded = ProjectJsonCodec.decodeVideoState(project.stateJson)
                _videoState.value = decoded
                _clipThumbnails.value = emptyMap()
                decoded.clips.forEach { loadThumbnailsForClip(it) }
                navigate(StudioDestination.VIDEO)
            }
            ProjectType.AUDIO -> {
                audioUndo.clear(); audioRedo.clear(); syncAudioUndoFlags()
                _activeAudioProjectId.value = project.id
                _activeAudioTitle.value = project.title
                _audioState.value = ProjectJsonCodec.decodeAudioState(project.stateJson)
                navigate(StudioDestination.AUDIO)
            }
        }
    }

    fun renameProject(project: ProjectEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameProject(project.id, newTitle)
            if (_activePhotoProjectId.value == project.id) _activePhotoTitle.value = newTitle
            if (_activeVideoProjectId.value == project.id) _activeVideoTitle.value = newTitle
            if (_activeAudioProjectId.value == project.id) _activeAudioTitle.value = newTitle
            postMessage("Renamed to $newTitle")
        }
    }

    fun duplicateProject(project: ProjectEntity) {
        viewModelScope.launch {
            repository.duplicateProject(project)
            postMessage("Project duplicated")
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            repository.deleteProject(project)
            postMessage("Project deleted")
        }
    }

    fun renameActiveTitle(type: ProjectType, title: String) {
        val clean = title.trim().ifEmpty { "Untitled" }
        when (type) {
            ProjectType.PHOTO -> {
                _activePhotoTitle.value = clean
                schedulePhotoAutoSave(immediate = true)
            }
            ProjectType.VIDEO -> {
                _activeVideoTitle.value = clean
                scheduleVideoAutoSave(immediate = true)
            }
            ProjectType.AUDIO -> {
                _activeAudioTitle.value = clean
                scheduleAudioAutoSave(immediate = true)
            }
        }
    }

    // -------------------------------------------------------------------------
    // EXPORT PIPELINE (PHOTO / VIDEO / AUDIO)
    // -------------------------------------------------------------------------

    fun openExportSheet(type: ProjectType) {
        _exportState.value = ExportProgressState()
        _showExportSheet.value = type
    }

    fun dismissExportSheet() {
        if (!_exportState.value.isExporting) {
            _showExportSheet.value = null
            _exportState.value = ExportProgressState()
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _exportState.value = ExportProgressState(isExporting = false, statusMessage = "Export cancelled")
    }

    fun startPhotoExport(
        format: PhotoExportFormat,
        quality: Int,
        maxDimension: Int,
        preserveAlpha: Boolean,
    ) {
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportProgressState(isExporting = true, progress = 0.1f, statusMessage = "Decoding full-resolution photo...")
            val st = _photoState.value
            val fullSrc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PhotoProcessor.loadSourceBitmap(context, st.sourcePath, st.sourceResId, maxDimension.coerceAtLeast(512))
            }
            if (fullSrc == null) {
                _exportState.value = ExportProgressState(errorMessage = "Could not load original photo.")
                return@launch
            }
            _exportState.value = _exportState.value.copy(progress = 0.45f, statusMessage = "Applying edits, filters & layers...")
            val rendered = PhotoProcessor.render(
                context = context,
                source = fullSrc,
                state = st,
                maxOutputDim = maxDimension,
                includeOverlays = true,
                preserveAlphaForPng = preserveAlpha && format == PhotoExportFormat.PNG,
            )
            fullSrc.recycle()
            _exportState.value = _exportState.value.copy(progress = 0.8f, statusMessage = "Encoding ${format.label}...")
            val res = PhotoProcessor.exportToGallery(context, rendered, _activePhotoTitle.value, format, quality)
            rendered.recycle()
            res.onSuccess { (path, uri) ->
                _exportState.value = ExportProgressState(
                    isExporting = false,
                    progress = 1f,
                    statusMessage = "Saved to Pictures/ChromaCut",
                    outputPath = path,
                    outputUriString = uri.toString(),
                    outputMimeType = format.mimeType,
                )
                refreshStorageUsage()
            }.onFailure { err ->
                _exportState.value = ExportProgressState(errorMessage = err.message ?: "Photo export failed.")
            }
        }
    }

    fun startVideoExport(
        resolution: VideoResolutionOption,
        fps: Int,
        bitrateMbps: Int,
    ) {
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportProgressState(isExporting = true, progress = 0.05f, statusMessage = "Preparing video encoder...")
            try {
                val res = VideoExporter.exportVideo(
                    context = context,
                    state = _videoState.value,
                    title = _activeVideoTitle.value,
                    resolution = resolution,
                    fps = fps,
                    qualityMbps = bitrateMbps,
                ) { prog, msg ->
                    _exportState.value = _exportState.value.copy(isExporting = true, progress = prog, statusMessage = msg)
                }
                res.onSuccess { (path, uri) ->
                    _exportState.value = ExportProgressState(
                        isExporting = false,
                        progress = 1f,
                        statusMessage = "Saved to Movies/ChromaCut",
                        outputPath = path,
                        outputUriString = uri.toString(),
                        outputMimeType = "video/mp4",
                    )
                    refreshStorageUsage()
                }.onFailure { err ->
                    _exportState.value = ExportProgressState(errorMessage = err.message ?: "Video export failed.")
                }
            } catch (_: CancellationException) {
                _exportState.value = ExportProgressState(statusMessage = "Export cancelled")
            }
        }
    }

    fun startAudioExport() {
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportProgressState(isExporting = true, progress = 0.08f, statusMessage = "Mixing audio tracks...")
            val res = AudioEngine.mixAndExportWav(context, _audioState.value, _activeAudioTitle.value) { prog, msg ->
                _exportState.value = _exportState.value.copy(isExporting = true, progress = prog, statusMessage = msg)
            }
            res.onSuccess { (path, uri) ->
                _exportState.value = ExportProgressState(
                    isExporting = false,
                    progress = 1f,
                    statusMessage = "Saved to Music/ChromaCut",
                    outputPath = path,
                    outputUriString = uri.toString(),
                    outputMimeType = "audio/wav",
                )
                refreshStorageUsage()
            }.onFailure { err ->
                _exportState.value = ExportProgressState(errorMessage = err.message ?: "Audio export failed.")
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (ms % 1000L) / 100L
    return "%02d:%02d.%d".format(mins, secs, tenths)
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
