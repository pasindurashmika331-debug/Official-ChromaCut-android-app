package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import com.example.data.DeviceVideoCapabilities
import com.example.data.VideoResolutionOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID

data class VideoFileMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDeg: Int,
    val hasAudio: Boolean,
)

object VideoEngine {

    /**
     * Queries the actual device MediaCodecList so export UI only offers
     * resolutions and formats genuinely supported on this device.
     */
    fun inspectDeviceCapabilities(): DeviceVideoCapabilities {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var maxW = 1280
        var maxH = 720
        var hasH264 = false
        var hasHevc = false
        var hasVp8 = false

        for (info in list.codecInfos) {
            if (!info.isEncoder) continue
            for (type in info.supportedTypes) {
                when {
                    type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) -> {
                        hasH264 = true
                        runCatching {
                            val caps = info.getCapabilitiesForType(type).videoCapabilities
                            if (caps != null) {
                                maxW = maxOf(maxW, caps.supportedWidths.upper)
                                maxH = maxOf(maxH, caps.supportedHeights.upper)
                            }
                        }
                    }
                    type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) -> hasHevc = true
                    type.equals(MediaFormat.MIMETYPE_VIDEO_VP8, ignoreCase = true) -> hasVp8 = true
                }
            }
        }

        val resolutions = buildList {
            add(VideoResolutionOption.R480P)
            if (maxH >= 720 || maxW >= 1280) add(VideoResolutionOption.R720P)
            if (maxH >= 1080 || maxW >= 1920) add(VideoResolutionOption.R1080P)
            if (maxH >= 1440 || maxW >= 2560) add(VideoResolutionOption.R1440P)
            if (maxH >= 2160 && maxW >= 3840) add(VideoResolutionOption.R4K)
        }

        val fpsOptions = if (maxH >= 1080) listOf(24, 30, 60) else listOf(24, 30)

        return DeviceVideoCapabilities(
            supportsH264 = hasH264,
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            supportedResolutions = resolutions,
            supportedFrameRates = fpsOptions,
            supportsHevc = hasHevc,
            supportsVp8Webm = hasVp8,
        )
    }

    suspend fun extractMetadata(path: String): VideoFileMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            VideoFileMetadata(duration, w, h, rot, hasAudio)
        } catch (_: Exception) {
            VideoFileMetadata(5000L, 1280, 720, 0, false)
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractThumbnailStrip(
        path: String,
        frameCount: Int = 8,
        thumbHeightPx: Int = 112,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(path)
            val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L) * 1000L
            val safeCount = frameCount.coerceAtLeast(1)
            val step = if (safeCount == 1) durationUs else (durationUs / safeCount).coerceAtLeast(80_000L)
            for (i in 0 until safeCount) {
                val timeUs = (i * step).coerceAtMost((durationUs - 50_000L).coerceAtLeast(0L))
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    val ratio = frame.width.toFloat() / frame.height.coerceAtLeast(1)
                    val targetW = (thumbHeightPx * ratio).toInt().coerceIn(48, 220)
                    val scaled = Bitmap.createScaledBitmap(frame, targetW, thumbHeightPx, true)
                    if (scaled !== frame) frame.recycle()
                    frames.add(scaled)
                }
            }
            if (frames.isEmpty()) {
                val fallback = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (fallback != null) {
                    val ratio = fallback.width.toFloat() / fallback.height.coerceAtLeast(1)
                    val targetW = (thumbHeightPx * ratio).toInt().coerceIn(48, 220)
                    val scaled = Bitmap.createScaledBitmap(fallback, targetW, thumbHeightPx, true)
                    if (scaled !== fallback) fallback.recycle()
                    frames.add(scaled)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("VideoEngine", "Thumbnail strip failed for $path: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    suspend fun extractFrameAt(path: String, timeMs: Long, maxSide: Int = 960): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val largest = maxOf(frame.width, frame.height)
            if (largest > maxSide) {
                val scale = maxSide.toFloat() / largest
                val scaled = Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                frame.recycle()
                scaled
            } else frame
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun captureFreezeFrameToFile(context: Context, videoPath: String, timeMs: Long): File? =
        withContext(Dispatchers.IO) {
            val bmp = extractFrameAt(videoPath, timeMs, 1280) ?: return@withContext null
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val out = File(dir, "freeze_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(out).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
            bmp.recycle()
            out
        }

    /**
     * Losslessly extracts the audio track from a video container into an .m4a file.
     */
    suspend fun extractAudioFromVideo(context: Context, videoPath: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val extractor = MediaExtractor()
                extractor.setDataSource(videoPath)
                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = fmt
                        break
                    }
                }
                require(audioTrackIndex >= 0 && audioFormat != null) {
                    "This video does not contain an audio track."
                }
                extractor.selectTrack(audioTrackIndex)
                val outDir = File(context.filesDir, "audio").apply { mkdirs() }
                val outFile = File(outDir, "extracted_${UUID.randomUUID().toString().take(8)}.m4a")
                val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val muxTrack = muxer.addTrack(audioFormat)
                muxer.start()

                val buffer = ByteBuffer.allocate(256 * 1024)
                val info = android.media.MediaCodec.BufferInfo()
                try {
                    while (true) {
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break
                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = extractor.sampleTime
                        info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0
                        muxer.writeSampleData(muxTrack, buffer, info)
                        extractor.advance()
                    }
                } finally {
                    runCatching { muxer.stop() }
                    runCatching { muxer.release() }
                    extractor.release()
                }
                outFile
            }
        }
}
