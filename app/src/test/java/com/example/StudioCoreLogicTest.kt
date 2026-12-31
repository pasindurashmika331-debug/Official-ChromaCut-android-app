package com.example

import com.example.data.AudioEditState
import com.example.data.AudioTrackItem
import com.example.data.BrushMode
import com.example.data.DrawStroke
import com.example.data.PhotoAdjustments
import com.example.data.PhotoEditState
import com.example.data.PhotoFilterPreset
import com.example.data.ProjectJsonCodec
import com.example.data.StickerOverlayLayer
import com.example.data.StrokePoint
import com.example.data.TextOverlayLayer
import com.example.data.TransitionType
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StudioCoreLogicTest {

    @Test
    fun photoStateRoundTripPreservesEditsAndLayers() {
        val original = PhotoEditState(
            sourcePath = "/tmp/sample.jpg",
            rotation90Steps = 2,
            flipH = true,
            filterPreset = PhotoFilterPreset.TEAL_ORANGE,
            filterIntensity = 78f,
            adjustments = PhotoAdjustments(brightness = 15f, contrast = -10f, grain = 25f, hue = 30f),
            textLayers = listOf(TextOverlayLayer(text = "Sunset", sizeSp = 36f, isBold = true)),
            stickerLayers = listOf(StickerOverlayLayer(kind = "EMOJI", emoji = "🔥", scale = 1.4f)),
            drawStrokes = listOf(DrawStroke(mode = BrushMode.MOSAIC, points = listOf(StrokePoint(0.1f, 0.2f), StrokePoint(0.3f, 0.4f)))),
        )
        val json = ProjectJsonCodec.encodePhotoState(original)
        val decoded = ProjectJsonCodec.decodePhotoState(json)

        assertEquals(original.sourcePath, decoded.sourcePath)
        assertEquals(2, decoded.rotation90Steps)
        assertTrue(decoded.flipH)
        assertEquals(PhotoFilterPreset.TEAL_ORANGE, decoded.filterPreset)
        assertEquals(15f, decoded.adjustments.brightness, 0.01f)
        assertEquals(25f, decoded.adjustments.grain, 0.01f)
        assertEquals("Sunset", decoded.textLayers.single().text)
        assertEquals("🔥", decoded.stickerLayers.single().emoji)
        assertEquals(BrushMode.MOSAIC, decoded.drawStrokes.single().mode)
        assertEquals(2, decoded.drawStrokes.single().points.size)
    }

    @Test
    fun videoStateRoundTripPreservesTimeline() {
        val original = VideoEditState(
            clips = listOf(
                VideoClipItem(
                    path = "/tmp/a.mp4",
                    title = "Intro",
                    sourceDurationMs = 8000L,
                    trimStartMs = 1000L,
                    trimEndMs = 5000L,
                    speed = 2f,
                    transitionAfter = TransitionType.FADE,
                    effect = VideoEffectType.CINEMATIC,
                )
            ),
            muteOriginalAudio = true,
        )
        val decoded = ProjectJsonCodec.decodeVideoState(ProjectJsonCodec.encodeVideoState(original))
        assertEquals(1, decoded.clips.size)
        assertTrue(decoded.muteOriginalAudio)
        assertEquals(2000L, decoded.totalDurationMs) // (5000-1000)/2
        assertEquals(TransitionType.FADE, decoded.clips.first().transitionAfter)
        assertEquals(VideoEffectType.CINEMATIC, decoded.clips.first().effect)
    }

    @Test
    fun audioStateRoundTripPreservesTracksAndWaveforms() {
        val original = AudioEditState(
            masterVolume = 0.85f,
            tracks = listOf(
                AudioTrackItem(
                    title = "Voice",
                    path = "/tmp/voice.m4a",
                    sourceDurationMs = 6000L,
                    trimStartMs = 500L,
                    trimEndMs = 4500L,
                    speed = 1f,
                    fadeInMs = 300L,
                    isVoiceOver = true,
                    waveform = listOf(0.2f, 0.8f, 0.5f),
                )
            ),
        )
        val decoded = ProjectJsonCodec.decodeAudioState(ProjectJsonCodec.encodeAudioState(original))
        assertEquals(0.85f, decoded.masterVolume, 0.01f)
        assertEquals(1, decoded.tracks.size)
        assertTrue(decoded.tracks.first().isVoiceOver)
        assertEquals(3, decoded.tracks.first().waveform.size)
        assertEquals(4000L, decoded.totalDurationMs)
    }

    @Test
    fun srtParserExtractsTimedSubtitlesAccurately() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,250
            Welcome to ChromaCut

            2
            00:00:05,000 --> 00:00:07,000
            <i>Edit locally</i> on device
        """.trimIndent()
        val parsed = ProjectJsonCodec.parseSrt(srt)
        assertEquals(2, parsed.size)
        assertEquals(1500L, parsed[0].startMs)
        assertEquals(4250L, parsed[0].endMs)
        assertEquals("Welcome to ChromaCut", parsed[0].text)
        assertEquals("Edit locally on device", parsed[1].text)
    }

    @Test
    fun upgradedVideoFeaturesRoundTripAndSrtExportWork() {
        val original = VideoEditState(
            canvasStyle = com.example.data.VideoCanvasStyle.BLUR_BG,
            quickEditMode = true,
            favoriteFilters = listOf("TEAL_ORANGE", "NOIR"),
            clips = listOf(
                VideoClipItem(
                    path = "/tmp/pro.mp4",
                    title = "Hero",
                    sourceDurationMs = 10000L,
                    trimStartMs = 0L,
                    trimEndMs = 8000L,
                    speedCurvePreset = com.example.data.SpeedCurvePreset.HERO,
                    speedCurvePoints = listOf(1f, 2f, 0.5f, 2f, 1f),
                    whites = 15f,
                    blacks = -10f,
                    clarity = 22f,
                    vibrance = 18f,
                    fade = 12f,
                    vignette = 30f,
                    grain = 14f,
                    mask = com.example.data.VideoMaskConfig(
                        type = com.example.data.VideoMaskType.CIRCLE,
                        feather = 0.15f,
                        inverted = true,
                    ),
                    chromaKey = com.example.data.ChromaKeyConfig(
                        enabled = true,
                        intensity = 45f,
                        edgeFeather = 22f,
                    ),
                    keyframes = listOf(
                        com.example.data.VideoKeyframe(timeFraction = 0f, scale = 1f, opacity = 0f, easing = com.example.data.KeyframeEasing.LINEAR),
                        com.example.data.VideoKeyframe(timeFraction = 1f, scale = 2f, opacity = 1f, easing = com.example.data.KeyframeEasing.LINEAR),
                    ),
                    transitionAfter = TransitionType.GLITCH,
                    effect = VideoEffectType.RGB_SPLIT,
                )
            ),
            textLayers = listOf(
                com.example.data.VideoTextLayer(text = "ChromaCut Pro", isUnderline = true, letterSpacing = 0.1f)
            ),
            subtitles = listOf(
                com.example.data.SubtitleItem(text = "Line One", startMs = 500L, endMs = 2500L),
                com.example.data.SubtitleItem(text = "Line Two", startMs = 3000L, endMs = 5200L),
            ),
        )

        val decoded = ProjectJsonCodec.decodeVideoState(ProjectJsonCodec.encodeVideoState(original))
        assertEquals(com.example.data.VideoCanvasStyle.BLUR_BG, decoded.canvasStyle)
        assertTrue(decoded.quickEditMode)
        assertEquals(listOf("TEAL_ORANGE", "NOIR"), decoded.favoriteFilters)
        val c = decoded.clips.single()
        assertEquals(com.example.data.SpeedCurvePreset.HERO, c.speedCurvePreset)
        assertEquals(com.example.data.VideoMaskType.CIRCLE, c.mask.type)
        assertTrue(c.mask.inverted)
        assertTrue(c.chromaKey.enabled)
        assertEquals(45f, c.chromaKey.intensity, 0.01f)
        assertEquals(22f, c.clarity, 0.01f)
        assertEquals(30f, c.vignette, 0.01f)
        assertEquals(2, c.keyframes.size)
        assertEquals("ChromaCut Pro", decoded.textLayers.single().text)
        assertTrue(decoded.textLayers.single().isUnderline)

        // Verify Keyframe interpolation midpoint
        val mid = com.example.engine.VideoFrameRenderer.evaluateKeyframes(c, 0.5f)
        assertEquals(1.5f, mid.scale, 0.01f)
        assertEquals(0.5f, mid.opacity, 0.01f)

        // Verify SRT Export -> Parse round-trip
        val exportedSrt = ProjectJsonCodec.exportSrt(original.subtitles)
        val reParsed = ProjectJsonCodec.parseSrt(exportedSrt)
        assertEquals(2, reParsed.size)
        assertEquals("Line One", reParsed[0].text)
        assertEquals(500L, reParsed[0].startMs)
        assertEquals(5200L, reParsed[1].endMs)

        // Verify honest export file size estimator
        val est = com.example.engine.VideoExporter.estimateExportBytes(durationMs = 10_000L, bitrateMbps = 8)
        assertTrue(est > 9_000_000L && est < 12_000_000L)
    }

    @Test
    fun rotatedVideoMetadataNormalizesDisplayDimensions() {
        assertEquals(1080 to 1920, com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(1920, 1080, 90))
        assertEquals(1080 to 1920, com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(1920, 1080, 270))
        assertEquals(1920 to 1080, com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(1920, 1080, 0))
        assertEquals(1920 to 1080, com.example.engine.VideoFrameRenderer.normalizeDisplayDimensions(1920, 1080, 180))
    }

    @Test
    fun originalCanvasMatchesImportedVideoOrientationAndCustomRatios() {
        val portraitState = VideoEditState(
            aspectRatio = com.example.data.AspectRatioPreset.FREE,
            clips = listOf(VideoClipItem(width = 1080, height = 1920)),
        )
        assertEquals(9f / 16f, com.example.engine.VideoFrameRenderer.resolveCanvasAspectRatio(portraitState), 0.005f)

        val landscapeState = VideoEditState(
            aspectRatio = com.example.data.AspectRatioPreset.FREE,
            clips = listOf(VideoClipItem(width = 1920, height = 1080)),
        )
        assertEquals(16f / 9f, com.example.engine.VideoFrameRenderer.resolveCanvasAspectRatio(landscapeState), 0.005f)

        val squareState = VideoEditState(
            aspectRatio = com.example.data.AspectRatioPreset.FREE,
            clips = listOf(VideoClipItem(width = 1080, height = 1080)),
        )
        assertEquals(1f, com.example.engine.VideoFrameRenderer.resolveCanvasAspectRatio(squareState), 0.005f)

        val cinemaState = VideoEditState(
            aspectRatio = com.example.data.AspectRatioPreset.FREE,
            clips = listOf(VideoClipItem(width = 2560, height = 1080)),
        )
        assertEquals(2560f / 1080f, com.example.engine.VideoFrameRenderer.resolveCanvasAspectRatio(cinemaState), 0.005f)

        // Export output dims must preserve Original portrait orientation and stay even numbers
        val (pw, ph) = com.example.engine.VideoExporter.computeOutputDimensions(portraitState, 1080)
        assertEquals(1080, pw)
        assertEquals(1920, ph)
        assertEquals(0, pw % 2)
        assertEquals(0, ph % 2)
    }

    @Test
    fun contentRectPreservesNaturalAspectRatioWithoutStretchingAcrossAllModes() {
        val cases = listOf(
            // (viewW, viewH, srcW, srcH)
            listOf(900f, 1600f, 1920f, 1080f), // 16:9 inside 9:16
            listOf(1600f, 900f, 1080f, 1920f), // 9:16 inside 16:9
            listOf(1080f, 1080f, 1920f, 1080f), // 16:9 inside 1:1
            listOf(1280f, 720f, 1024f, 768f),   // 4:3 inside 16:9
            listOf(1080f, 1920f, 2390f, 1000f), // 2.39:1 inside 9:16
        )
        for ((vw, vh, sw, sh) in cases) {
            val expectedRatio = sw / sh
            // FIT (contain) must fit wholly inside view and keep exact source ratio
            val fit = com.example.engine.VideoFrameRenderer.computeContentRect(vw, vh, sw, sh, com.example.data.VideoFitMode.FIT)
            assertEquals(expectedRatio, fit.aspectRatio, 0.01f)
            assertTrue(fit.width <= vw + 0.5f && fit.height <= vh + 0.5f)
            // ORIGINAL must also keep exact source ratio with zero distortion
            val orig = com.example.engine.VideoFrameRenderer.computeContentRect(vw, vh, sw, sh, com.example.data.VideoFitMode.ORIGINAL)
            assertEquals(expectedRatio, orig.aspectRatio, 0.01f)
            // FILL (cover) must cover full view and keep exact source ratio (proportional crop, never stretch)
            val fill = com.example.engine.VideoFrameRenderer.computeContentRect(vw, vh, sw, sh, com.example.data.VideoFitMode.FILL)
            assertEquals(expectedRatio, fill.aspectRatio, 0.01f)
            assertTrue(fill.width >= vw - 0.5f && fill.height >= vh - 0.5f)
        }
        // Cropped 16:9 source with 0.1 side margins keeps exact cropped aspect ratio
        val cropped = com.example.engine.VideoFrameRenderer.computeContentRect(
            1000f, 1000f, 1920f, 1080f, com.example.data.VideoFitMode.FIT, cropMarginH = 0.1f, cropMarginV = 0f
        )
        val expectedCroppedRatio = (1920f * 0.8f) / 1080f
        assertEquals(expectedCroppedRatio, cropped.aspectRatio, 0.01f)
    }

    @Test
    fun speedCurveProgressIsMonotonicAndBounded() {
        val clip = VideoClipItem(
            speedCurvePreset = com.example.data.SpeedCurvePreset.HERO,
            speedCurvePoints = com.example.data.SpeedCurvePreset.HERO.points,
        )
        assertEquals(0f, com.example.engine.VideoFrameRenderer.mapSpeedCurveProgress(clip, 0f), 0.001f)
        assertEquals(1f, com.example.engine.VideoFrameRenderer.mapSpeedCurveProgress(clip, 1f), 0.001f)
        var prev = -0.01f
        for (i in 0..20) {
            val p = i / 20f
            val mapped = com.example.engine.VideoFrameRenderer.mapSpeedCurveProgress(clip, p)
            assertTrue("Expected monotonic >= $prev, got $mapped", mapped >= prev)
            assertTrue(mapped in 0f..1f)
            prev = mapped
        }
        // Normal curve is exact identity
        val normal = VideoClipItem()
        assertEquals(0.42f, com.example.engine.VideoFrameRenderer.mapSpeedCurveProgress(normal, 0.42f), 0.001f)
    }
}
