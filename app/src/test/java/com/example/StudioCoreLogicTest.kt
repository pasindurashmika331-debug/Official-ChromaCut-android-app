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
}
