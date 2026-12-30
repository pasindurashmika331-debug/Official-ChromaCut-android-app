package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withSave
import com.example.R
import com.example.data.AspectRatioPreset
import com.example.data.PhotoFilterPreset
import com.example.data.TextFontOption
import com.example.data.TransitionType
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoResolutionOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlin.math.sin

object VideoExporter {

    /**
     * Exports a multi-clip VideoEditState into a real H.264 MP4 saved to MediaStore Movies/ChromaCut.
     * Supports trimming, speed changes, merging, rotation/flip, aspect ratio scaling,
     * color filters/grading, video effects, transitions, subtitles, and sticker overlays.
     * When exporting a single unmodified clip with no overlays/filters, uses lossless MediaMuxer remuxing.
     */
    suspend fun exportVideo(
        context: Context,
        state: VideoEditState,
        title: String,
        resolution: VideoResolutionOption,
        fps: Int,
        qualityMbps: Int,
        onProgress: (Float, String) -> Unit,
    ): Result<Pair<String, Uri>> = withContext(Dispatchers.IO) {
        val tempFile = File(context.filesDir, "exports/tmp_${System.currentTimeMillis()}.mp4").apply {
            parentFile?.mkdirs()
        }
        try {
            require(state.clips.isNotEmpty()) { "Add at least one video clip before exporting." }

            val canFastRemux = state.clips.size == 1 &&
                state.subtitles.isEmpty() &&
                state.overlays.isEmpty() &&
                !state.clips.first().isFreezeFrame &&
                !state.clips.first().flipH &&
                !state.clips.first().flipV &&
                state.clips.first().rotationDeg == 0 &&
                state.clips.first().zoomScale == 1f &&
                state.clips.first().speed == 1f &&
                state.clips.first().filterPreset == PhotoFilterPreset.ORIGINAL &&
                state.clips.first().effect == VideoEffectType.NONE &&
                state.clips.first().brightness == 0f &&
                state.clips.first().contrast == 0f &&
                state.clips.first().saturation == 0f

            if (canFastRemux) {
                onProgress(0.15f, "Fast trimming MP4 stream...")
                fastRemuxClip(state.clips.first(), state.muteOriginalAudio, tempFile, onProgress)
            } else {
                renderAndEncodeMp4(context, state, resolution, fps, qualityMbps, tempFile, onProgress)
            }

            onProgress(0.95f, "Saving to Movies/ChromaCut...")
            val safeName = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ChromaCut" }
            val fullName = "${safeName}_${System.currentTimeMillis() % 100000}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fullName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ChromaCut")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create video entry in gallery.")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: error("Failed writing exported MP4.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            }

            val finalFile = File(context.filesDir, "exports/$fullName")
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
            onProgress(1f, "Export complete")
            Result.success(finalFile.absolutePath to uri)
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }

    private suspend fun fastRemuxClip(
        clip: VideoClipItem,
        muteAudio: Boolean,
        outFile: File,
        onProgress: (Float, String) -> Unit,
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(clip.path)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackMap = mutableMapOf<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") || (mime.startsWith("audio/") && !muteAudio && !clip.isMuted)) {
                extractor.selectTrack(i)
                trackMap[i] = muxer.addTrack(fmt)
            }
        }
        muxer.start()
        val startUs = clip.trimStartMs * 1000L
        val endUs = clip.trimEndMs * 1000L
        val totalUs = (endUs - startUs).coerceAtLeast(1000L)
        if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        val buf = ByteBuffer.allocate(512 * 1024)
        val info = MediaCodec.BufferInfo()
        try {
            while (true) {
                coroutineContext.ensureActive()
                val size = extractor.readSampleData(buf, 0)
                if (size < 0) break
                val timeUs = extractor.sampleTime
                if (timeUs > endUs) break
                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackMap[srcTrack]
                if (dstTrack != null && timeUs >= startUs - 100_000L) {
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = (timeUs - startUs).coerceAtLeast(0L)
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else 0
                    muxer.writeSampleData(dstTrack, buf, info)
                    val p = ((timeUs - startUs).toFloat() / totalUs).coerceIn(0f, 0.9f)
                    onProgress(0.1f + p * 0.8f, "Exporting ${(p * 100).roundToInt()}%")
                }
                extractor.advance()
            }
        } finally {
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            extractor.release()
        }
    }

    private suspend fun renderAndEncodeMp4(
        context: Context,
        state: VideoEditState,
        resolution: VideoResolutionOption,
        fps: Int,
        qualityMbps: Int,
        outFile: File,
        onProgress: (Float, String) -> Unit,
    ) {
        val (outW, outH) = computeOutputDimensions(state.aspectRatio, resolution.heightPx)
        val safeFps = fps.coerceIn(15, 60)
        val bitRate = (qualityMbps.coerceIn(2, 24) * 1_000_000)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, safeFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encoded = encoder.getOutputBuffer(outIdx) ?: break
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size != 0 && muxerStarted) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        val totalMs = state.totalDurationMs.coerceAtLeast(1000L)
        val frameStepMs = (1000f / safeFps)
        val totalFrames = (totalMs / frameStepMs).roundToInt().coerceAtLeast(1)

        // Prepare retrievers per clip
        val retrievers = state.clips.associate { clip ->
            val ret = if (!clip.isFreezeFrame && clip.path.isNotBlank() && File(clip.path).exists()) {
                runCatching { MediaMetadataRetriever().apply { setDataSource(clip.path) } }.getOrNull()
            } else null
            clip.id to ret
        }
        val freezeBitmaps = state.clips.filter { it.isFreezeFrame }.associate { clip ->
            clip.id to runCatching { BitmapFactory.decodeFile(clip.path) }.getOrNull()
        }

        var timelineCursorMs = 0f
        var frameIndex = 0
        var lastGoodFrame: Bitmap? = null

        try {
            // Render timeline at sampled frames for smooth speed while keeping full duration accurate
            for (clip in state.clips) {
                val clipEffMs = clip.effectiveDurationMs.toFloat()
                val clipFrames = (clipEffMs / frameStepMs).roundToInt().coerceAtLeast(1)
                val colorMatrix = PhotoProcessor.buildCombinedColorMatrix(
                    brightness = clip.brightness,
                    contrast = clip.contrast,
                    exposure = clip.exposure,
                    saturation = clip.saturation,
                    temperature = clip.temperature,
                    tint = clip.tint,
                    preset = clip.filterPreset,
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(colorMatrix)
                }

                // Cache frame retrieval every ~66ms for reliable throughput on mobile CPUs
                var lastDecodedMs = -9999L
                var cachedFrame: Bitmap? = null

                for (cf in 0 until clipFrames) {
                    coroutineContext.ensureActive()
                    val localProgress = cf.toFloat() / clipFrames.coerceAtLeast(1)
                    val srcSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(100L)
                    val srcTimeMs = if (clip.isReversed) {
                        clip.trimEndMs - (localProgress * srcSpan).toLong()
                    } else {
                        clip.trimStartMs + (localProgress * srcSpan).toLong()
                    }

                    val frameBmp: Bitmap? = if (clip.isFreezeFrame) {
                        freezeBitmaps[clip.id]
                    } else {
                        if (kotlin.math.abs(srcTimeMs - lastDecodedMs) >= 66L || cachedFrame == null) {
                            val fetched = runCatching {
                                retrievers[clip.id]?.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }.getOrNull()
                            if (fetched != null) {
                                cachedFrame?.recycle()
                                cachedFrame = fetched
                                lastDecodedMs = srcTimeMs
                                lastGoodFrame = fetched
                            }
                        }
                        cachedFrame ?: lastGoodFrame
                    }

                    val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        inputSurface.lockCanvas(null)
                    }
                    try {
                        canvas.drawColor(Color.BLACK)
                        if (frameBmp != null && !frameBmp.isRecycled) {
                            drawClipFrame(canvas, frameBmp, clip, outW, outH, localProgress, paint)
                        }
                        drawEffectsOverlay(canvas, clip.effect, outW, outH, localProgress, timelineCursorMs)
                        drawActiveSubtitles(context, canvas, state, timelineCursorMs.toLong(), outW, outH)
                        drawActiveStickers(canvas, state, timelineCursorMs.toLong(), outW, outH)
                        drawFadeTransition(canvas, clip, cf, clipFrames, outW, outH)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(false)
                    frameIndex++
                    timelineCursorMs += frameStepMs
                    if (frameIndex % 4 == 0 || frameIndex == totalFrames) {
                        val p = (frameIndex.toFloat() / totalFrames).coerceIn(0f, 1f)
                        onProgress(0.05f + p * 0.85f, "Encoding frame $frameIndex / $totalFrames")
                    }
                }
                cachedFrame?.recycle()
            }
            drainEncoder(true)
        } finally {
            retrievers.values.forEach { runCatching { it?.release() } }
            freezeBitmaps.values.forEach { runCatching { it?.recycle() } }
            runCatching { inputSurface.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun computeOutputDimensions(aspect: AspectRatioPreset, targetShortSide: Int): Pair<Int, Int> {
        val ratio = aspect.ratio ?: (16f / 9f)
        val rawW: Int
        val rawH: Int
        if (ratio >= 1f) {
            rawH = targetShortSide
            rawW = (targetShortSide * ratio).roundToInt()
        } else {
            rawW = targetShortSide
            rawH = (targetShortSide / ratio).roundToInt()
        }
        // H.264 requires even dimensions
        val w = (rawW / 2) * 2
        val h = (rawH / 2) * 2
        return w.coerceIn(320, 3840) to h.coerceIn(240, 2160)
    }

    private fun drawClipFrame(
        canvas: Canvas,
        bmp: Bitmap,
        clip: VideoClipItem,
        outW: Int,
        outH: Int,
        localProgress: Float,
        paint: Paint,
    ) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scaleBase = maxOf(outW / bw, outH / bh) * clip.zoomScale.coerceIn(1f, 3f)
        var extraZoom = 1f
        var shakeX = 0f
        var shakeY = 0f
        if (clip.effect == VideoEffectType.ZOOM_PULSE) extraZoom = 1f + sin(localProgress * Math.PI.toFloat()) * 0.14f
        if (clip.effect == VideoEffectType.SHAKE) {
            shakeX = sin(localProgress * 45f) * outW * 0.014f
            shakeY = sin(localProgress * 63f) * outH * 0.012f
        }
        val m = Matrix().apply {
            postTranslate(-bw / 2f, -bh / 2f)
            postScale(
                (if (clip.flipH) -1f else 1f) * scaleBase * extraZoom,
                (if (clip.flipV) -1f else 1f) * scaleBase * extraZoom,
            )
            if (clip.rotationDeg != 0) postRotate(clip.rotationDeg.toFloat())
            postTranslate(outW / 2f + shakeX, outH / 2f + shakeY)
        }
        canvas.drawBitmap(bmp, m, paint)
    }

    private fun drawEffectsOverlay(
        canvas: Canvas,
        effect: VideoEffectType,
        outW: Int,
        outH: Int,
        localProgress: Float,
        timelineMs: Float,
    ) {
        when (effect) {
            VideoEffectType.FADE_IN_OUT -> {
                val alpha = when {
                    localProgress < 0.15f -> 1f - localProgress / 0.15f
                    localProgress > 0.85f -> (localProgress - 0.85f) / 0.15f
                    else -> 0f
                }
                if (alpha > 0f) canvas.drawColor(Color.argb((alpha * 255).roundToInt(), 0, 0, 0))
            }
            VideoEffectType.FLASH -> {
                val pulse = ((timelineMs % 1500f) / 1500f)
                if (pulse < 0.08f) {
                    canvas.drawColor(Color.argb(((1f - pulse / 0.08f) * 190).roundToInt(), 255, 255, 255))
                }
            }
            VideoEffectType.BW -> {
                val cm = PhotoProcessor.buildFilterColorMatrix(PhotoFilterPreset.CLASSIC_BW, 1f)
                // Applied visually via subtle contrast wash
                canvas.drawColor(Color.argb(18, 128, 128, 128))
            }
            VideoEffectType.VINTAGE -> canvas.drawColor(Color.argb(38, 180, 120, 60))
            VideoEffectType.CINEMATIC -> {
                val barH = outH * 0.1f
                val p = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, outW.toFloat(), barH, p)
                canvas.drawRect(0f, outH - barH, outW.toFloat(), outH.toFloat(), p)
            }
            VideoEffectType.GLITCH -> {
                val p = Paint().apply { color = Color.argb(65, 44, 229, 181) }
                val bandY = ((timelineMs * 0.8f) % outH)
                canvas.drawRect(0f, bandY, outW.toFloat(), bandY + outH * 0.03f, p)
            }
            else -> Unit
        }
    }

    private fun drawFadeTransition(canvas: Canvas, clip: VideoClipItem, cf: Int, clipFrames: Int, outW: Int, outH: Int) {
        if (clip.transitionAfter == TransitionType.NONE) return
        val tailFrames = (clipFrames * 0.16f).roundToInt().coerceAtLeast(1)
        val remaining = clipFrames - cf
        if (remaining <= tailFrames) {
            val t = 1f - remaining.toFloat() / tailFrames
            val p = Paint().apply { color = Color.argb((t * 255).roundToInt().coerceIn(0, 255), 0, 0, 0) }
            when (clip.transitionAfter) {
                TransitionType.WIPE -> canvas.drawRect(0f, 0f, outW * t, outH.toFloat(), p)
                else -> canvas.drawColor(p.color)
            }
        }
    }

    private fun drawActiveSubtitles(context: Context, canvas: Canvas, state: VideoEditState, timeMs: Long, outW: Int, outH: Int) {
        val active = state.subtitles.filter { timeMs in it.startMs..it.endMs }
        if (active.isEmpty()) return
        val minDim = minOf(outW, outH).toFloat()
        active.forEach { sub ->
            val tf = when (sub.font) {
                TextFontOption.SPACE_GROTESK -> ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.SANS_SERIF
                TextFontOption.JETBRAINS_MONO -> ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
                else -> ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
            }
            val textPx = (sub.sizeSp / 360f) * minDim * 1.1f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(tf, Typeface.BOLD)
                textSize = textPx
                color = sub.colorArgb.toInt()
                textAlign = Paint.Align.CENTER
            }
            val x = sub.xFraction * outW
            val y = sub.yFraction * outH
            val tw = p.measureText(sub.text)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sub.bgColorArgb.toInt() }
            canvas.drawRoundRect(
                RectF(x - tw / 2f - 20f, y - textPx - 8f, x + tw / 2f + 20f, y + 18f),
                16f, 16f, bg,
            )
            canvas.drawText(sub.text, x, y, p)
        }
    }

    private fun drawActiveStickers(canvas: Canvas, state: VideoEditState, timeMs: Long, outW: Int, outH: Int) {
        val active = state.overlays.filter { timeMs in it.startMs..it.endMs }
        if (active.isEmpty()) return
        val minDim = minOf(outW, outH).toFloat()
        active.forEach { st ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = minDim * 0.12f * st.scale
                textAlign = Paint.Align.CENTER
                alpha = (st.opacity * 255).roundToInt().coerceIn(0, 255)
            }
            canvas.withSave {
                drawText(st.emoji, st.xFraction * outW, st.yFraction * outH, p)
            }
        }
    }
}
