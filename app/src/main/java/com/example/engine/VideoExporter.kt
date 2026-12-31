package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
import com.example.data.AspectRatioPreset
import com.example.data.PhotoFilterPreset
import com.example.data.SpeedCurvePreset
import com.example.data.TransitionType
import com.example.data.VideoCanvasStyle
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoMaskType
import com.example.data.VideoResolutionOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt

object VideoExporter {

    /**
     * Honest estimated MP4 output size based on timeline duration and bitrate (bytes).
     */
    fun estimateExportBytes(durationMs: Long, bitrateMbps: Int): Long {
        val seconds = (durationMs.coerceAtLeast(500L) / 1000.0)
        val videoBytesPerSec = (bitrateMbps.coerceIn(2, 24) * 1_000_000.0) / 8.0
        val overhead = 1.06
        return (seconds * videoBytesPerSec * overhead).toLong()
    }

    /**
     * Exports a multi-clip VideoEditState into a real H.264 MP4 saved to MediaStore Movies/ChromaCut
     * using VideoFrameRenderer as the single source of truth for preview-to-export parity.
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

            val first = state.clips.first()
            val srcRatio = if (first.width > 0 && first.height > 0) first.width.toFloat() / first.height.toFloat() else 16f / 9f
            val targetRatio = VideoFrameRenderer.resolveCanvasAspectRatio(state)
            val aspectMatches = abs(srcRatio - targetRatio) < 0.03f
            val canFastRemux = state.clips.size == 1 &&
                aspectMatches &&
                state.videoTrackVisible &&
                state.textLayers.isEmpty() &&
                state.subtitles.isEmpty() &&
                state.overlays.isEmpty() &&
                state.audioTracks.isEmpty() &&
                state.canvasStyle == VideoCanvasStyle.SOLID &&
                !first.isFreezeFrame &&
                !first.isReversed &&
                !first.flipH &&
                !first.flipV &&
                first.rotationDeg == 0 &&
                first.posX == 0f &&
                first.posY == 0f &&
                first.zoomScale == 1f &&
                first.cropMarginH == 0f &&
                first.cropMarginV == 0f &&
                first.speed == 1f &&
                first.speedCurvePreset == SpeedCurvePreset.NORMAL &&
                first.opacity == 1f &&
                first.transitionAfter == TransitionType.NONE &&
                first.filterPreset == PhotoFilterPreset.ORIGINAL &&
                first.effect == VideoEffectType.NONE &&
                first.mask.type == VideoMaskType.NONE &&
                !first.chromaKey.enabled &&
                first.keyframes.isEmpty() &&
                first.brightness == 0f &&
                first.contrast == 0f &&
                first.saturation == 0f &&
                first.exposure == 0f &&
                first.temperature == 0f &&
                first.tint == 0f &&
                first.highlights == 0f &&
                first.shadows == 0f &&
                first.whites == 0f &&
                first.blacks == 0f &&
                first.sharpness == 0f &&
                first.clarity == 0f &&
                first.vibrance == 0f &&
                first.hue == 0f &&
                first.gamma == 0f &&
                first.fade == 0f &&
                first.vignette == 0f &&
                first.grain == 0f

            if (canFastRemux) {
                onProgress(0.15f, "Lossless fast trimming MP4 stream...")
                fastRemuxClip(first, state.muteOriginalAudio, tempFile, onProgress)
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
        val (outW, outH) = computeOutputDimensions(state, resolution.heightPx)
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
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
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
        val frameStepMs = 1000f / safeFps
        val totalFrames = (totalMs / frameStepMs).roundToInt().coerceAtLeast(1)

        val retrievers = state.clips.associate { clip ->
            val ret = if (!clip.isFreezeFrame && clip.path.isNotBlank() && File(clip.path).exists()) {
                runCatching { MediaMetadataRetriever().apply { setDataSource(clip.path) } }.getOrNull()
            } else null
            clip.id to ret
        }
        val pipRetrievers = state.overlays.filter { it.kind == "VIDEO" && it.mediaPath.isNotBlank() }.associate { ov ->
            val ret = if (File(ov.mediaPath).exists()) {
                runCatching { MediaMetadataRetriever().apply { setDataSource(ov.mediaPath) } }.getOrNull()
            } else null
            ov.id to ret
        }
        val freezeBitmaps = state.clips.filter { it.isFreezeFrame }.associate { clip ->
            clip.id to runCatching { BitmapFactory.decodeFile(clip.path) }.getOrNull()
        }

        var timelineCursorMs = 0f
        var frameIndex = 0
        var lastGoodFrame: Bitmap? = null

        try {
            for (clip in state.clips) {
                val clipEffMs = clip.effectiveDurationMs.toFloat()
                val clipFrames = (clipEffMs / frameStepMs).roundToInt().coerceAtLeast(1)
                val needsCpuProcessing = VideoFrameRenderer.needsBitmapProcessing(clip) ||
                    clip.cropMarginH > 0.01f ||
                    clip.cropMarginV > 0.01f

                var lastDecodedMs = -9999L
                var cachedFrame: Bitmap? = null

                for (cf in 0 until clipFrames) {
                    coroutineContext.ensureActive()
                    val localProgress = cf.toFloat() / clipFrames.coerceAtLeast(1)
                    val mappedProgress = VideoFrameRenderer.mapSpeedCurveProgress(clip, localProgress)
                    val srcSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(100L)
                    val srcTimeMs = if (clip.isReversed) {
                        clip.trimEndMs - (mappedProgress * srcSpan).toLong()
                    } else {
                        clip.trimStartMs + (mappedProgress * srcSpan).toLong()
                    }

                    val rawFrame: Bitmap? = if (clip.isFreezeFrame) {
                        freezeBitmaps[clip.id]
                    } else {
                        if (abs(srcTimeMs - lastDecodedMs) >= 66L || cachedFrame == null) {
                            val opt = if (clip.effectiveDurationMs < 4000L || clip.speedCurvePreset != SpeedCurvePreset.NORMAL) {
                                MediaMetadataRetriever.OPTION_CLOSEST
                            } else {
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                            }
                            val fetched = runCatching {
                                retrievers[clip.id]?.getFrameAtTime(srcTimeMs * 1000L, opt)
                                    ?: retrievers[clip.id]?.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }.getOrNull()
                            if (fetched != null) {
                                val prev = cachedFrame
                                cachedFrame = fetched
                                lastDecodedMs = srcTimeMs
                                // Safely replace lastGoodFrame and recycle only unreferenced bitmaps
                                if (prev != null && prev !== fetched && prev !== lastGoodFrame) {
                                    prev.recycle()
                                }
                                val prevGood = lastGoodFrame
                                lastGoodFrame = fetched
                                if (prevGood != null && prevGood !== fetched && prevGood !== cachedFrame) {
                                    prevGood.recycle()
                                }
                            }
                        }
                        cachedFrame ?: lastGoodFrame
                    }

                    // Populate PiP overlay frames if any video overlay is active
                    val pipFrames = mutableMapOf<String, Bitmap>()
                    val tMsLong = timelineCursorMs.toLong()
                    state.overlays.filter { it.kind == "VIDEO" && tMsLong in it.startMs..it.endMs }.forEach { ov ->
                        val localOvMs = (tMsLong - ov.startMs).coerceAtLeast(0L)
                        runCatching {
                            pipRetrievers[ov.id]?.getFrameAtTime(localOvMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }.getOrNull()?.let { pipFrames[ov.id] = it }
                    }
                    VideoFrameRenderer.overlayVideoFrames = pipFrames

                    val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        inputSurface.lockCanvas(null)
                    }
                    var processedTmp: Bitmap? = null
                    try {
                        VideoFrameRenderer.drawCanvasBackground(canvas, state, rawFrame, outW, outH)
                        if (state.videoTrackVisible && rawFrame != null && !rawFrame.isRecycled) {
                            val drawBmp = if (needsCpuProcessing) {
                                VideoFrameRenderer.processFrameBitmap(
                                    source = rawFrame,
                                    clip = clip,
                                    localProgress = localProgress,
                                    applyColorMatrix = true,
                                ).also { processedTmp = it }
                            } else rawFrame

                            val kf = VideoFrameRenderer.evaluateKeyframes(clip, localProgress)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                                if (!needsCpuProcessing) {
                                    colorFilter = ColorMatrixColorFilter(
                                        VideoFrameRenderer.buildClipColorMatrix(clip, kf.brightnessOffset)
                                    )
                                }
                            }
                            VideoFrameRenderer.drawTransformedFrame(canvas, drawBmp, clip, outW, outH, localProgress, paint)
                        }
                        VideoFrameRenderer.drawEffectOverlays(canvas, clip, outW, outH, localProgress, timelineCursorMs)
                        VideoFrameRenderer.drawOverlaysAndText(context, canvas, state, tMsLong, outW, outH)

                        // Clip fade in/out black envelopes
                        if (clip.fadeInMs > 0L) {
                            val elapsedMs = localProgress * clipEffMs
                            if (elapsedMs < clip.fadeInMs) {
                                val a = 1f - (elapsedMs / clip.fadeInMs).coerceIn(0f, 1f)
                                canvas.drawColor(Color.argb((a * 255).roundToInt(), 0, 0, 0))
                            }
                        }
                        if (clip.fadeOutMs > 0L) {
                            val remainingMs = (1f - localProgress) * clipEffMs
                            if (remainingMs < clip.fadeOutMs) {
                                val a = 1f - (remainingMs / clip.fadeOutMs).coerceIn(0f, 1f)
                                canvas.drawColor(Color.argb((a * 255).roundToInt(), 0, 0, 0))
                            }
                        }

                        // Transition out
                        if (clip.transitionAfter != TransitionType.NONE) {
                            val trDur = clip.transitionDurationMs.coerceIn(150L, 2000L).toFloat()
                            val remainingMs = (1f - localProgress) * clipEffMs
                            if (remainingMs <= trDur) {
                                val tp = 1f - (remainingMs / trDur).coerceIn(0f, 1f)
                                VideoFrameRenderer.drawTransitionEffect(canvas, clip.transitionAfter, tp, outW, outH)
                            }
                        }
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                        processedTmp?.recycle()
                        pipFrames.values.forEach { it.recycle() }
                        VideoFrameRenderer.overlayVideoFrames = emptyMap()
                    }

                    drainEncoder(false)
                    frameIndex++
                    timelineCursorMs += frameStepMs
                    if (frameIndex % 4 == 0 || frameIndex == totalFrames) {
                        val p = (frameIndex.toFloat() / totalFrames).coerceIn(0f, 1f)
                        onProgress(0.05f + p * 0.85f, "Encoding frame $frameIndex / $totalFrames")
                    }
                }
                if (cachedFrame != null && cachedFrame !== lastGoodFrame) {
                    cachedFrame.recycle()
                }
            }
            drainEncoder(true)
        } finally {
            VideoFrameRenderer.overlayVideoFrames = emptyMap()
            if (lastGoodFrame != null && !lastGoodFrame.isRecycled) {
                runCatching { lastGoodFrame.recycle() }
            }
            retrievers.values.forEach { runCatching { it?.release() } }
            pipRetrievers.values.forEach { runCatching { it?.release() } }
            freezeBitmaps.values.forEach { runCatching { it?.recycle() } }
            runCatching { inputSurface.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    internal fun computeOutputDimensions(state: VideoEditState, targetShortSide: Int): Pair<Int, Int> {
        val ratio = VideoFrameRenderer.resolveCanvasAspectRatio(state)
        val rawW: Int
        val rawH: Int
        if (ratio >= 1f) {
            rawH = targetShortSide
            rawW = (targetShortSide * ratio).roundToInt()
        } else {
            rawW = targetShortSide
            rawH = (targetShortSide / ratio).roundToInt()
        }
        val w = (rawW / 2) * 2
        val h = (rawH / 2) * 2
        return w.coerceIn(320, 3840) to h.coerceIn(240, 2160)
    }
}
