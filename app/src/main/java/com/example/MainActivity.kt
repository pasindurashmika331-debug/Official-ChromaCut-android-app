package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ProjectType
import com.example.data.StudioDestination
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.ExportBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.ChromaCutTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: StudioViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            ChromaCutTheme(darkTheme = prefs.isDarkTheme) {
                ChromaCutApp(vm)
            }
        }
    }
}

private data class NavTab(
    val dest: StudioDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val phoneNavTabs = listOf(
    NavTab(StudioDestination.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(StudioDestination.PHOTO, "Photo", Icons.Rounded.Palette, Icons.Outlined.Palette),
    NavTab(StudioDestination.VIDEO, "Video", Icons.Rounded.MovieCreation, Icons.Outlined.MovieCreation),
    NavTab(StudioDestination.AUDIO, "Audio", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavTab(StudioDestination.PROJECTS, "Projects", Icons.Rounded.Folder, Icons.Outlined.Folder),
)

private val railNavTabs = phoneNavTabs + NavTab(
    StudioDestination.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings,
)

@Composable
fun ChromaCutApp(vm: StudioViewModel) {
    val destination by vm.currentDestination.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val storageBytes by vm.storageBytes.collectAsStateWithLifecycle()

    val photoTitle by vm.activePhotoTitle.collectAsStateWithLifecycle()
    val photoState by vm.photoState.collectAsStateWithLifecycle()
    val photoSrc by vm.photoSourceBitmap.collectAsStateWithLifecycle()
    val photoPreview by vm.photoPreviewBitmap.collectAsStateWithLifecycle()
    val isRenderingPhoto by vm.isRenderingPhoto.collectAsStateWithLifecycle()
    val photoCanUndo by vm.photoCanUndo.collectAsStateWithLifecycle()
    val photoCanRedo by vm.photoCanRedo.collectAsStateWithLifecycle()

    val videoTitle by vm.activeVideoTitle.collectAsStateWithLifecycle()
    val videoState by vm.videoState.collectAsStateWithLifecycle()
    val clipThumbs by vm.clipThumbnails.collectAsStateWithLifecycle()
    val videoCanUndo by vm.videoCanUndo.collectAsStateWithLifecycle()
    val videoCanRedo by vm.videoCanRedo.collectAsStateWithLifecycle()
    val copiedVideoClip by vm.copiedVideoClip.collectAsStateWithLifecycle()

    val audioTitle by vm.activeAudioTitle.collectAsStateWithLifecycle()
    val audioState by vm.audioState.collectAsStateWithLifecycle()
    val audioCanUndo by vm.audioCanUndo.collectAsStateWithLifecycle()
    val audioCanRedo by vm.audioCanRedo.collectAsStateWithLifecycle()

    val showExportSheet by vm.showExportSheet.collectAsStateWithLifecycle()
    val exportState by vm.exportState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    // Back handling from secondary destinations back to Home
    BackHandler(enabled = destination != StudioDestination.HOME) {
        vm.navigate(StudioDestination.HOME)
    }

    // Zero-Permission Android Photo Picker & SAF Launchers (Google Play Policy Compliant)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importPhotoUri(it) }
    }
    val customStickerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importCustomPngSticker(it) }
    }
    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importPhotoBackgroundUri(it) }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importVideoUri(it) }
    }
    val videoExtractAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.extractAudioFromVideoUri(it) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importAudioUri(it) }
    }
    val videoAudioBedPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importVideoAudioUri(it) }
    }
    val srtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importSrtUri(it) }
    }
    val srtExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
        uri?.let { vm.exportSrtToUri(it) }
    }
    val pendingReplaceClipId = remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val replaceClipPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val cid = pendingReplaceClipId.value
        if (uri != null && cid != null) vm.replaceVideoClipUri(cid, uri)
        pendingReplaceClipId.value = null
    }
    val imageOverlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importVideoImageOverlayUri(it) }
    }
    val videoOverlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.importVideoPipOverlayUri(it) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        phoneNavTabs.forEach { tab ->
                            val selected = destination == tab.dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.navigate(tab.dest) },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("nav_${tab.dest.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        railNavTabs.forEach { tab ->
                            val selected = destination == tab.dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.navigate(tab.dest) },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.dest.name.lowercase()}"),
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = destination,
                    animationSpec = tween(220),
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    label = "studio_destination",
                ) { dest ->
                    val contentPad = innerPadding
                    when (dest) {
                        StudioDestination.HOME -> HomeScreen(
                            recentProjects = projects,
                            onImportPhoto = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onImportVideo = {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            onImportAudio = {
                                audioPicker.launch(arrayOf("audio/*"))
                            },
                            onOpenSamplePhoto = { resId, t -> vm.openSamplePhoto(resId, t) },
                            onOpenProject = { vm.openProject(it) },
                            onNavigate = { vm.navigate(it) },
                            contentPadding = contentPad,
                        )
                        StudioDestination.PHOTO -> PhotoEditorScreen(
                            title = photoTitle,
                            photoState = photoState,
                            sourceBitmap = photoSrc,
                            previewBitmap = photoPreview,
                            isRendering = isRenderingPhoto,
                            canUndo = photoCanUndo,
                            canRedo = photoCanRedo,
                            onUpdateState = { rec, fn -> vm.updatePhotoState(rec, fn) },
                            onUndo = { vm.undoPhoto() },
                            onRedo = { vm.redoPhoto() },
                            onReset = { vm.resetPhotoEdits() },
                            onSave = { vm.savePhotoProjectNow() },
                            onRename = { vm.renameActiveTitle(ProjectType.PHOTO, it) },
                            onImportPhoto = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickCustomPng = {
                                customStickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickBgImage = {
                                bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onExport = { vm.openExportSheet(ProjectType.PHOTO) },
                            contentPadding = contentPad,
                        )
                        StudioDestination.VIDEO -> VideoEditorScreen(
                            title = videoTitle,
                            videoState = videoState,
                            clipThumbnails = clipThumbs,
                            canUndo = videoCanUndo,
                            canRedo = videoCanRedo,
                            canPasteClip = copiedVideoClip != null,
                            onUpdateState = { rec, fn -> vm.updateVideoState(rec, fn) },
                            onUndo = { vm.undoVideo() },
                            onRedo = { vm.redoVideo() },
                            onSave = { vm.saveVideoProjectNow() },
                            onImportVideo = {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            onReplaceClip = { clipId ->
                                pendingReplaceClipId.value = clipId
                                replaceClipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            onCopyClip = { vm.copyVideoClip(it) },
                            onPasteClip = { vm.pasteVideoClip() },
                            onCopyClipThumbnails = { src, dst -> vm.copyClipThumbnails(src, dst) },
                            onImportImageOverlay = {
                                imageOverlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onImportVideoOverlay = {
                                videoOverlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            onImportAudioBed = { videoAudioBedPicker.launch(arrayOf("audio/*")) },
                            onAddVoiceOver = { file -> vm.addVideoVoiceOver(file) },
                            onImportSrt = { srtPicker.launch(arrayOf("*/*")) },
                            onExportSrt = { srtExportLauncher.launch("${videoTitle.ifBlank { "captions" }}.srt") },
                            onCaptureFreezeFrame = { clip, timeMs -> vm.captureFreezeFrame(clip, timeMs) },
                            onSaveFrameSnapshot = { clip, timeMs -> vm.saveVideoFrameSnapshot(clip, timeMs) },
                            onExtractAudioToStudio = { clip -> vm.extractAudioFromClipToAudioStudio(clip) },
                            onExport = { vm.openExportSheet(ProjectType.VIDEO) },
                            onMessage = { vm.postMessage(it) },
                            contentPadding = contentPad,
                        )
                        StudioDestination.AUDIO -> AudioEditorScreen(
                            title = audioTitle,
                            audioState = audioState,
                            canUndo = audioCanUndo,
                            canRedo = audioCanRedo,
                            onUpdateState = { rec, fn -> vm.updateAudioState(rec, fn) },
                            onUndo = { vm.undoAudio() },
                            onRedo = { vm.redoAudio() },
                            onSave = { vm.saveAudioProjectNow() },
                            onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                            onExtractFromVideo = {
                                videoExtractAudioPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            onVoiceOverRecorded = { file -> vm.addRecordedVoiceOver(file) },
                            onExport = { vm.openExportSheet(ProjectType.AUDIO) },
                            onMessage = { vm.postMessage(it) },
                            contentPadding = contentPad,
                        )
                        StudioDestination.PROJECTS -> ProjectsScreen(
                            projects = projects,
                            onOpenProject = { vm.openProject(it) },
                            onRenameProject = { p, name -> vm.renameProject(p, name) },
                            onDuplicateProject = { vm.duplicateProject(it) },
                            onDeleteProject = { vm.deleteProject(it) },
                            onStartPhoto = { vm.navigate(StudioDestination.PHOTO) },
                            contentPadding = contentPad,
                        )
                        StudioDestination.SETTINGS -> SettingsScreen(
                            preferences = prefs,
                            capabilities = vm.videoCapabilities,
                            storageBytes = storageBytes,
                            onSetDarkTheme = { vm.setDarkTheme(it) },
                            onSetAutoSave = { vm.setAutoSave(it) },
                            onSetSnapToGrid = { vm.setSnapToGrid(it) },
                            onSetDefaultPhotoFormat = { vm.setDefaultPhotoFormat(it) },
                            onSetDefaultPhotoQuality = { vm.setDefaultPhotoQuality(it) },
                            onSetDefaultVideoResolution = { vm.setDefaultVideoResolution(it) },
                            onSetDefaultVideoFps = { vm.setDefaultVideoFps(it) },
                            onClearCache = { vm.clearCache() },
                            contentPadding = contentPad,
                        )
                    }
                }
            }
        }
    }

    showExportSheet?.let { type ->
        ExportBottomSheet(
            exportType = type,
            preferences = prefs,
            capabilities = vm.videoCapabilities,
            exportState = exportState,
            videoDurationMs = videoState.totalDurationMs,
            onExportPhoto = { fmt, q, dim, alpha -> vm.startPhotoExport(fmt, q, dim, alpha) },
            onExportVideo = { res, fps, br -> vm.startVideoExport(res, fps, br) },
            onExportAudio = { vm.startAudioExport() },
            onCancel = { vm.cancelExport() },
            onDismiss = { vm.dismissExportSheet() },
        )
    }
}
