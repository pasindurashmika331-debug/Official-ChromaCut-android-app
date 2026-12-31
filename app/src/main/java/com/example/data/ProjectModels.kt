package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class StudioDestination {
    HOME,
    PHOTO,
    VIDEO,
    AUDIO,
    PROJECTS,
    SETTINGS,
}

enum class ProjectType(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    AUDIO("Audio"),
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: String, // ProjectType.name
    val mediaPath: String = "",
    val thumbnailPath: String = "",
    val stateJson: String = "{}",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val projectType: ProjectType
        get() = runCatching { ProjectType.valueOf(type) }.getOrDefault(ProjectType.PHOTO)
}

// ---------------------------------------------------------------------------
// PHOTO EDITOR STATE MODELS
// ---------------------------------------------------------------------------

enum class PhotoFilterPreset(val displayName: String, val category: String) {
    ORIGINAL("Original", "Basic"),
    TEAL_ORANGE("Teal & Orange", "Cinematic"),
    KODAK_PORTRA("Portra 400", "Film"),
    FUJI_VELVIA("Velvia 50", "Film"),
    NOIR("Noir", "B&W"),
    CLASSIC_BW("Classic B&W", "B&W"),
    VINTAGE_70S("Vintage '70s", "Vintage"),
    CYBERPUNK("Neon Night", "Cinematic"),
    WARM_GOLD("Warm Gold", "Warm/Cool"),
    NORDIC_COOL("Nordic Cool", "Warm/Cool"),
    MATTE_FILM("Matte Film", "Retro"),
    DRAMATIC_HDR("Dramatic", "Portrait"),
    PORTRAIT_SOFT("Soft Skin", "Portrait"),
}

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    LANDSCAPE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f),
    CLASSIC_4_3("4:3", 4f / 3f),
    PHOTO_3_2("3:2", 3f / 2f),
}

enum class BlurMode(val label: String) {
    NONE("Off"),
    GAUSSIAN("Gaussian"),
    MOTION("Motion"),
    BACKGROUND_BOKEH("Bokeh"),
}

enum class ArtisticMode(val label: String) {
    NONE("Off"),
    POSTERIZE("Posterize"),
    SKETCH("Sketch"),
    SOLARIZE("Solarize"),
}

enum class BackgroundMode(val label: String) {
    ORIGINAL("Original"),
    SOLID_COLOR("Solid"),
    GRADIENT("Gradient"),
    IMAGE("Image"),
}

enum class TextFontOption(val label: String) {
    SPACE_GROTESK("Display"),
    PLUS_JAKARTA("Clean"),
    JETBRAINS_MONO("Mono"),
    SERIF("Serif"),
    CURSIVE("Script"),
}

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class StickerShapeType(val label: String) {
    CIRCLE("Circle"),
    ROUNDED_RECT("Card"),
    STAR("Star"),
    HEART("Heart"),
    TRIANGLE("Triangle"),
    ARROW("Arrow"),
    LINE("Line"),
    BADGE("Badge"),
}

enum class BrushMode(val label: String) {
    BRUSH("Brush"),
    ERASER("Eraser"),
    BLUR("Blur Brush"),
    MOSAIC("Mosaic"),
}

data class StrokePoint(val x: Float, val y: Float)

data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val mode: BrushMode = BrushMode.BRUSH,
    val colorArgb: Long = 0xFFFF8F42,
    val sizeFraction: Float = 0.018f, // relative to min(width, height)
    val opacity: Float = 1f,
    val points: List<StrokePoint> = emptyList(),
)

data class TextOverlayLayer(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "ChromaCut",
    val font: TextFontOption = TextFontOption.SPACE_GROTESK,
    val sizeSp: Float = 30f,
    val colorArgb: Long = 0xFFFFFFFF,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val align: TextAlignMode = TextAlignMode.CENTER,
    val hasShadow: Boolean = true,
    val hasOutline: Boolean = false,
    val outlineColorArgb: Long = 0xFF000000,
    val bgColorArgb: Long = 0x00000000,
    val bgOpacity: Float = 0f,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
)

data class StickerOverlayLayer(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = "EMOJI", // EMOJI, SHAPE, IMAGE
    val emoji: String = "✨",
    val shapeType: StickerShapeType = StickerShapeType.STAR,
    val imagePath: String = "",
    val colorArgb: Long = 0xFFFF8F42,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
)

data class PhotoAdjustments(
    val brightness: Float = 0f,    // -100..100
    val contrast: Float = 0f,      // -100..100
    val exposure: Float = 0f,      // -100..100
    val saturation: Float = 0f,    // -100..100
    val vibrance: Float = 0f,      // -100..100
    val temperature: Float = 0f,   // -100..100
    val tint: Float = 0f,          // -100..100
    val highlights: Float = 0f,    // -100..100
    val shadows: Float = 0f,       // -100..100
    val whites: Float = 0f,        // -100..100
    val blacks: Float = 0f,        // -100..100
    val sharpness: Float = 0f,     // 0..100
    val clarity: Float = 0f,       // -100..100
    val fade: Float = 0f,          // 0..100
    val vignette: Float = 0f,      // 0..100
    val grain: Float = 0f,         // 0..100
    val gamma: Float = 0f,         // -100..100
    val hue: Float = 0f,           // -180..180
    val redBalance: Float = 0f,    // -100..100
    val greenBalance: Float = 0f,  // -100..100
    val blueBalance: Float = 0f,   // -100..100
) {
    fun isDefault(): Boolean =
        brightness == 0f && contrast == 0f && exposure == 0f && saturation == 0f &&
            vibrance == 0f && temperature == 0f && tint == 0f && highlights == 0f &&
            shadows == 0f && whites == 0f && blacks == 0f && sharpness == 0f &&
            clarity == 0f && fade == 0f && vignette == 0f && grain == 0f &&
            gamma == 0f && hue == 0f && redBalance == 0f && greenBalance == 0f &&
            blueBalance == 0f
}

data class PhotoEditState(
    val sourcePath: String = "",
    val sourceResId: Int = 0, // optional bundled sample drawable
    // Crop & Geometry
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val aspectPreset: AspectRatioPreset = AspectRatioPreset.FREE,
    val rotation90Steps: Int = 0, // 0, 1, 2, 3
    val straightenDeg: Float = 0f, // -45..45
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val perspectiveH: Float = 0f, // -0.35..0.35
    val perspectiveV: Float = 0f, // -0.35..0.35
    val borderWidthDp: Float = 0f, // 0..32
    val borderColorArgb: Long = 0xFFFFFFFF,
    val cornerRadiusFraction: Float = 0f, // 0..0.25
    val canvasBgColorArgb: Long = 0xFF0A0B0E,
    val imageScale: Float = 1f,
    val imageOffsetX: Float = 0f,
    val imageOffsetY: Float = 0f,
    // Adjustments & Effects
    val adjustments: PhotoAdjustments = PhotoAdjustments(),
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val filterIntensity: Float = 100f, // 0..100
    val blurMode: BlurMode = BlurMode.NONE,
    val blurIntensity: Float = 0f, // 0..100
    val bokehFocusRadius: Float = 0.35f,
    val glowIntensity: Float = 0f, // 0..100
    val artisticMode: ArtisticMode = ArtisticMode.NONE,
    // Background Cutout / Replacement
    val backgroundMode: BackgroundMode = BackgroundMode.ORIGINAL,
    val keyColorArgb: Long = 0xFF1A202C,
    val keyTolerance: Float = 0f, // 0..100 (0 = disabled)
    val bgSolidColorArgb: Long = 0xFF131824,
    val bgGradientStartArgb: Long = 0xFFFF8F42,
    val bgGradientEndArgb: Long = 0xFF13151B,
    val bgImagePath: String = "",
    // Layers & Drawing
    val textLayers: List<TextOverlayLayer> = emptyList(),
    val stickerLayers: List<StickerOverlayLayer> = emptyList(),
    val drawStrokes: List<DrawStroke> = emptyList(),
    // Resize target (0 = original)
    val targetWidth: Int = 0,
    val targetHeight: Int = 0,
)

// ---------------------------------------------------------------------------
// VIDEO EDITOR STATE MODELS (PROFESSIONAL UPGRADE)
// ---------------------------------------------------------------------------

enum class TransitionType(val label: String) {
    NONE("None"),
    FADE("Fade"),
    DISSOLVE("Dissolve"),
    CROSSFADE("Crossfade"),
    SLIDE("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    ZOOM("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    ROTATE("Rotate"),
    SPIN("Spin"),
    WIPE("Wipe"),
    BLUR("Blur"),
    FLASH("Flash"),
    GLITCH("Glitch"),
    PUSH("Push"),
    PULL("Pull"),
}

enum class VideoEffectType(val label: String, val category: String) {
    NONE("None", "Basic"),
    BLUR("Soft Blur", "Blur"),
    GAUSSIAN_BLUR("Gaussian Blur", "Blur"),
    MOTION_BLUR("Motion Blur", "Blur"),
    GLOW("Glow", "Light"),
    GLITCH("Glitch", "Distort"),
    RGB_SPLIT("RGB Split", "Distort"),
    CHROMATIC_ABERRATION("Chromatic", "Distort"),
    VHS("VHS Retro", "Retro"),
    FILM("Film Grain", "Retro"),
    NOISE("Noise", "Retro"),
    PIXELATE("Pixelate", "Stylize"),
    MOSAIC("Mosaic", "Stylize"),
    SHAKE("Shake", "Motion"),
    ZOOM_PULSE("Zoom Pulse", "Motion"),
    FLASH("Flash", "Light"),
    FADE_IN_OUT("Fade In/Out", "Light"),
    LIGHT_LEAK("Light Leak", "Light"),
    VIGNETTE("Vignette", "Light"),
    RETRO_FILM("Retro Film", "Retro"),
    COLOR_DISTORTION("Color Shift", "Distort"),
    MIRROR("Mirror", "Stylize"),
    KALEIDOSCOPE("Kaleidoscope", "Stylize"),
    EDGE_DETECT("Edge Glow", "Stylize"),
    CINEMATIC("Letterbox", "Basic"),
    VINTAGE("Vintage", "Retro"),
    BW("B&W", "Basic"),
}

enum class VideoFitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ORIGINAL("Original"),
}

enum class VideoBlendMode(val label: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    LIGHTEN("Lighten"),
    DARKEN("Darken"),
    ADD("Add"),
}

enum class VideoCanvasStyle(val label: String) {
    SOLID("Solid"),
    GRADIENT("Gradient"),
    BLUR_BG("Blur Video"),
}

enum class SpeedCurvePreset(val label: String, val points: List<Float>) {
    NORMAL("Normal", listOf(1f, 1f, 1f, 1f, 1f)),
    MONTAGE("Montage", listOf(0.8f, 2.2f, 0.6f, 2.0f, 1.0f)),
    HERO("Hero", listOf(1.2f, 2.4f, 0.4f, 2.0f, 1.0f)),
    BULLET("Bullet", listOf(2.5f, 1.8f, 0.35f, 1.6f, 2.2f)),
    JUMP_CUT("Jump Cut", listOf(0.5f, 3.0f, 0.5f, 3.0f, 0.5f)),
    FLASH_IN("Flash In", listOf(3.0f, 2.2f, 1.4f, 1.0f, 1.0f)),
    FLASH_OUT("Flash Out", listOf(1.0f, 1.0f, 1.4f, 2.2f, 3.0f)),
    CUSTOM("Custom", listOf(1f, 1.5f, 0.7f, 1.5f, 1f)),
}

enum class KeyframeEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In/Out"),
    SMOOTH("Smooth"),
}

data class VideoKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeFraction: Float = 0f, // 0..1 within clip
    val posX: Float = 0f,         // -0.5..0.5 fraction
    val posY: Float = 0f,         // -0.5..0.5 fraction
    val scale: Float = 1f,        // 0.3..3.0
    val rotation: Float = 0f,     // -360..360 deg
    val opacity: Float = 1f,      // 0..1
    val volume: Float = 1f,       // 0..2
    val brightness: Float = 0f,   // -100..100
    val easing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT,
)

enum class VideoMaskType(val label: String) {
    NONE("None"),
    RECTANGLE("Rectangle"),
    CIRCLE("Circle"),
    LINEAR("Linear"),
    MIRROR_SPLIT("Split"),
}

data class VideoMaskConfig(
    val type: VideoMaskType = VideoMaskType.NONE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.7f,
    val height: Float = 0.7f,
    val rotationDeg: Float = 0f,
    val feather: Float = 0.08f, // 0..0.4
    val opacity: Float = 1f,
    val inverted: Boolean = false,
)

data class ChromaKeyConfig(
    val enabled: Boolean = false,
    val keyColorArgb: Long = 0xFF00C853, // classic green screen
    val intensity: Float = 38f,          // 0..100 tolerance
    val edgeFeather: Float = 18f,        // 0..100
    val replacementColorArgb: Long = 0xFF0A0B0E,
)

enum class SubtitleAnimation(val label: String) {
    NONE("None"),
    FADE("Fade"),
    POP("Pop"),
    SLIDE_UP("Slide Up"),
    BOUNCE("Bounce"),
    TYPEWRITER("Typewriter"),
}

data class VideoClipItem(
    val id: String = UUID.randomUUID().toString(),
    val path: String = "",
    val title: String = "Clip",
    val sourceDurationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val speed: Float = 1f, // 0.25..4.0
    val speedCurvePreset: SpeedCurvePreset = SpeedCurvePreset.NORMAL,
    val speedCurvePoints: List<Float> = listOf(1f, 1f, 1f, 1f, 1f),
    val volume: Float = 1f, // 0..2
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val isReversed: Boolean = false,
    val isFreezeFrame: Boolean = false,
    val rotationDeg: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val fitMode: VideoFitMode = VideoFitMode.FIT,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val zoomScale: Float = 1f,
    val cropMarginH: Float = 0f, // 0..0.35
    val cropMarginV: Float = 0f, // 0..0.35
    val cropPreset: AspectRatioPreset = AspectRatioPreset.LANDSCAPE_16_9,
    val transitionAfter: TransitionType = TransitionType.NONE,
    val transitionDurationMs: Long = 600L,
    val effect: VideoEffectType = VideoEffectType.NONE,
    val effectIntensity: Float = 75f,     // 0..100
    val effectStartFraction: Float = 0f,  // 0..1
    val effectEndFraction: Float = 1f,    // 0..1
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val filterIntensity: Float = 100f,    // 0..100
    // Full 19 video color/tone adjustments
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val exposure: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val sharpness: Float = 0f,
    val clarity: Float = 0f,
    val vibrance: Float = 0f,
    val hue: Float = 0f,
    val gamma: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val opacity: Float = 1f,
    val blendMode: VideoBlendMode = VideoBlendMode.NORMAL,
    val mask: VideoMaskConfig = VideoMaskConfig(),
    val chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
    val keyframes: List<VideoKeyframe> = emptyList(),
    val width: Int = 1280,
    val height: Int = 720,
) {
    val effectiveDurationMs: Long
        get() {
            val avgCurve = if (speedCurvePreset == SpeedCurvePreset.NORMAL) 1f
            else speedCurvePoints.average().toFloat().coerceIn(0.25f, 4f)
            val totalSpeed = (speed * avgCurve).coerceIn(0.2f, 4.5f)
            return ((trimEndMs - trimStartMs).coerceAtLeast(100L) / totalSpeed).toLong()
        }
}

data class VideoTextLayer(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "Title",
    val startMs: Long = 0L,
    val endMs: Long = 3500L,
    val font: TextFontOption = TextFontOption.SPACE_GROTESK,
    val sizeSp: Float = 30f,
    val colorArgb: Long = 0xFFFFFFFF,
    val bgColorArgb: Long = 0x00000000,
    val bgOpacity: Float = 0f,
    val outlineColorArgb: Long = 0xFF000000,
    val hasOutline: Boolean = false,
    val hasShadow: Boolean = true,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val align: TextAlignMode = TextAlignMode.CENTER,
    val letterSpacing: Float = 0f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.45f,
    val animation: SubtitleAnimation = SubtitleAnimation.POP,
)

data class SubtitleItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "Subtitle",
    val startMs: Long = 0L,
    val endMs: Long = 3000L,
    val font: TextFontOption = TextFontOption.SPACE_GROTESK,
    val sizeSp: Float = 22f,
    val colorArgb: Long = 0xFFFFFFFF,
    val bgColorArgb: Long = 0x99000000,
    val outlineColorArgb: Long = 0xFF000000,
    val hasOutline: Boolean = true,
    val hasShadow: Boolean = true,
    val yFraction: Float = 0.84f,
    val xFraction: Float = 0.5f,
    val animation: SubtitleAnimation = SubtitleAnimation.FADE,
)

data class VideoOverlaySticker(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = "EMOJI", // EMOJI, SHAPE, IMAGE, VIDEO
    val emoji: String = "🎬",
    val shapeType: StickerShapeType = StickerShapeType.STAR,
    val colorArgb: Long = 0xFFFF8F42,
    val mediaPath: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val xFraction: Float = 0.78f,
    val yFraction: Float = 0.24f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val blendMode: VideoBlendMode = VideoBlendMode.NORMAL,
    val animation: SubtitleAnimation = SubtitleAnimation.NONE,
)

data class VideoAudioBed(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Music",
    val path: String = "",
    val startOffsetMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 10000L,
    val volume: Float = 0.8f,
    val speed: Float = 1f,
    val fadeInMs: Long = 500L,
    val fadeOutMs: Long = 500L,
    val isMuted: Boolean = false,
    val isVoiceOver: Boolean = false,
    val voiceEnhance: Boolean = false,
    val waveform: List<Float> = emptyList(),
)

data class VideoEditState(
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.LANDSCAPE_16_9,
    val canvasStyle: VideoCanvasStyle = VideoCanvasStyle.SOLID,
    val canvasColorArgb: Long = 0xFF0A0B0E,
    val canvasGradientStartArgb: Long = 0xFF1A1D26,
    val canvasGradientEndArgb: Long = 0xFF0A0B0E,
    val clips: List<VideoClipItem> = emptyList(),
    val textLayers: List<VideoTextLayer> = emptyList(),
    val subtitles: List<SubtitleItem> = emptyList(),
    val overlays: List<VideoOverlaySticker> = emptyList(),
    val audioTracks: List<VideoAudioBed> = emptyList(),
    val muteOriginalAudio: Boolean = false,
    val stabilizationPreview: Boolean = false,
    val snapEnabled: Boolean = true,
    // Track controls
    val videoTrackVisible: Boolean = true,
    val videoTrackLocked: Boolean = false,
    val overlayTrackVisible: Boolean = true,
    val overlayTrackLocked: Boolean = false,
    val textTrackVisible: Boolean = true,
    val textTrackLocked: Boolean = false,
    val captionTrackVisible: Boolean = true,
    val captionTrackLocked: Boolean = false,
    val audioTrackMuted: Boolean = false,
    val audioTrackLocked: Boolean = false,
    // ChromaCut exclusive preferences
    val favoriteFilters: List<String> = emptyList(),
    val quickEditMode: Boolean = false,
    val beforeAfterCompare: Boolean = false,
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }
}

// ---------------------------------------------------------------------------
// AUDIO EDITOR STATE MODELS
// ---------------------------------------------------------------------------

data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Track",
    val path: String = "",
    val sourceDurationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val delayMs: Long = 0L,
    val volume: Float = 1f,     // 0..2
    val speed: Float = 1f,      // 0.5..2.0
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val colorArgb: Long = 0xFF2CE5B5,
    val isVoiceOver: Boolean = false,
    val waveform: List<Float> = emptyList(),
) {
    val effectiveDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(100L) / speed.coerceAtLeast(0.5f)).toLong()
}

data class AudioEditState(
    val tracks: List<AudioTrackItem> = emptyList(),
    val masterVolume: Float = 1f,
) {
    val totalDurationMs: Long
        get() = tracks.maxOfOrNull { it.delayMs + it.effectiveDurationMs } ?: 0L
}

// ---------------------------------------------------------------------------
// EXPORT OPTIONS
// ---------------------------------------------------------------------------

enum class PhotoExportFormat(val label: String, val mimeType: String, val extension: String) {
    JPEG("JPEG", "image/jpeg", "jpg"),
    PNG("PNG", "image/png", "png"),
    WEBP("WebP", "image/webp", "webp"),
}

enum class VideoResolutionOption(val label: String, val heightPx: Int) {
    R480P("480p", 480),
    R720P("720p", 720),
    R1080P("1080p", 1080),
    R1440P("1440p", 1440),
    R4K("4K", 2160),
}

data class DeviceVideoCapabilities(
    val supportsH264: Boolean,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val supportedResolutions: List<VideoResolutionOption>,
    val supportedFrameRates: List<Int>,
    val supportsHevc: Boolean,
    val supportsVp8Webm: Boolean,
)

data class ExportProgressState(
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val outputPath: String? = null,
    val outputUriString: String? = null,
    val outputMimeType: String = "",
    val errorMessage: String? = null,
)
