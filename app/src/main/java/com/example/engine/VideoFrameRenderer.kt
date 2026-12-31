package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withSave
import com.example.R
import com.example.data.ChromaKeyConfig
import com.example.data.KeyframeEasing
import com.example.data.PhotoFilterPreset
import com.example.data.StickerShapeType
import com.example.data.SubtitleAnimation
import com.example.data.TextAlignMode
import com.example.data.TextFontOption
import com.example.data.TransitionType
import com.example.data.VideoBlendMode
import com.example.data.VideoCanvasStyle
import com.example.data.VideoClipItem
import com.example.data.VideoEditState
import com.example.data.VideoEffectType
import com.example.data.VideoFitMode
import com.example.data.VideoKeyframe
import com.example.data.VideoMaskConfig
import com.example.data.VideoMaskType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

import com.example.data.SpeedCurvePreset
import java.util.Collections

/**
 * Pure geometry rect (JVM-unit-testable without android.graphics.RectF stubs).
 */
data class ContentRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val aspectRatio: Float get() = if (height > 0.0001f) width / height else 1f
}

/**
 * Single Source of Truth video frame evaluation & rendering pipeline.
 * Drives BOTH the real-time live preview AND the MP4 VideoExporter so edits
 * match identically between preview and export.
 */
object VideoFrameRenderer {

    @Volatile
    var overlayVideoFrames: Map<String, Bitmap> = emptyMap()
    private val imageOverlayCache: MutableMap<String, Bitmap> = Collections.synchronizedMap(mutableMapOf())

    /**
     * Normalizes raw container video dimensions using container rotation metadata.
     * Android phones commonly store portrait video as 1920x1080 with rotation 90 or 270.
     */
    fun normalizeDisplayDimensions(rawWidth: Int, rawHeight: Int, rotationDeg: Int): Pair<Int, Int> {
        val safeW = rawWidth.coerceAtLeast(1)
        val safeH = rawHeight.coerceAtLeast(1)
        val normalizedRot = ((rotationDeg % 360) + 360) % 360
        return if (normalizedRot == 90 || normalizedRot == 270) safeH to safeW else safeW to safeH
    }

    /**
     * Resolves the effective project canvas aspect ratio.
     * When AspectRatioPreset.FREE ("Original") is selected, dynamically follows the first
     * clip's actual natural display aspect ratio (never forces 16:9).
     */
    fun resolveCanvasAspectRatio(state: VideoEditState): Float {
        state.aspectRatio.ratio?.let { return it.coerceIn(0.35f, 3.0f) }
        val first = state.clips.firstOrNull()
        if (first != null && first.width > 0 && first.height > 0) {
            return (first.width.toFloat() / first.height.toFloat()).coerceIn(0.35f, 3.0f)
        }
        return 16f / 9f
    }

    /**
     * Computes the destination content rectangle inside (viewW x viewH) for a source video
     * of display size (srcW x srcH), honoring Fit (contain), Fill (cover), Original, and
     * crop margins WITHOUT EVER stretching or distorting the natural aspect ratio.
     */
    fun computeContentRect(
        viewW: Float,
        viewH: Float,
        srcW: Float,
        srcH: Float,
        fitMode: VideoFitMode,
        cropMarginH: Float = 0f,
        cropMarginV: Float = 0f,
    ): ContentRect {
        val safeViewW = viewW.coerceAtLeast(1f)
        val safeViewH = viewH.coerceAtLeast(1f)
        val cropFactorW = (1f - 2f * cropMarginH.coerceIn(0f, 0.35f)).coerceAtLeast(0.2f)
        val cropFactorH = (1f - 2f * cropMarginV.coerceIn(0f, 0.35f)).coerceAtLeast(0.2f)
        val effSrcW = (srcW.coerceAtLeast(1f) * cropFactorW)
        val effSrcH = (srcH.coerceAtLeast(1f) * cropFactorH)

        val scale = when (fitMode) {
            VideoFitMode.FILL -> max(safeViewW / effSrcW, safeViewH / effSrcH)
            VideoFitMode.FIT, VideoFitMode.ORIGINAL -> min(safeViewW / effSrcW, safeViewH / effSrcH)
        }
        val targetW = effSrcW * scale
        val targetH = effSrcH * scale
        val left = (safeViewW - targetW) / 2f
        val top = (safeViewH - targetH) / 2f
        return ContentRect(left, top, left + targetW, top + targetH)
    }

    /**
     * Computes the Android TextureView transform matrix that cancels TextureView's default
     * stretch-to-fill behavior so the video always preserves its exact natural aspect ratio
     * in FIT (contain), FILL (cover), and ORIGINAL modes, including crop margins.
     */
    fun computeTextureTransformMatrix(
        viewW: Float,
        viewH: Float,
        videoW: Float,
        videoH: Float,
        fitMode: VideoFitMode,
        cropMarginH: Float = 0f,
        cropMarginV: Float = 0f,
    ): Matrix {
        val safeViewW = viewW.coerceAtLeast(1f)
        val safeViewH = viewH.coerceAtLeast(1f)
        val safeVideoW = videoW.coerceAtLeast(1f)
        val safeVideoH = videoH.coerceAtLeast(1f)
        val cropFactorW = (1f - 2f * cropMarginH.coerceIn(0f, 0.35f)).coerceAtLeast(0.2f)
        val cropFactorH = (1f - 2f * cropMarginV.coerceIn(0f, 0.35f)).coerceAtLeast(0.2f)

        val content = computeContentRect(
            viewW = safeViewW,
            viewH = safeViewH,
            srcW = safeVideoW,
            srcH = safeVideoH,
            fitMode = fitMode,
            cropMarginH = cropMarginH,
            cropMarginV = cropMarginV,
        )
        // Full uncropped buffer dimensions so the cropped inner region equals content.width x content.height
        val fullBufferW = content.width / cropFactorW
        val fullBufferH = content.height / cropFactorH
        val sx = fullBufferW / safeViewW
        val sy = fullBufferH / safeViewH
        return Matrix().apply {
            setScale(sx, sy, safeViewW / 2f, safeViewH / 2f)
        }
    }

    /**
     * Integrates a clip's speed curve points to map linear timeline progress (0..1)
     * to source-media progress (0..1) consistently across preview, split, and export.
     */
    fun mapSpeedCurveProgress(clip: VideoClipItem, localProgress: Float): Float {
        val p = localProgress.coerceIn(0f, 1f)
        if (clip.speedCurvePreset == SpeedCurvePreset.NORMAL || clip.speedCurvePoints.size < 2) {
            return p
        }
        val pts = clip.speedCurvePoints.map { it.coerceIn(0.2f, 4f) }
        val segs = pts.size - 1
        val samples = 64
        val cdf = FloatArray(samples + 1)
        for (i in 1..samples) {
            val u = (i - 0.5f) / samples
            val f = u * segs
            val idx = f.toInt().coerceIn(0, segs - 1)
            val frac = f - idx
            val speed = pts[idx] + (pts[idx + 1] - pts[idx]) * frac
            cdf[i] = cdf[i - 1] + speed
        }
        val total = cdf[samples].coerceAtLeast(0.0001f)
        val exact = p * samples
        val i0 = exact.toInt().coerceIn(0, samples - 1)
        val i1 = (i0 + 1).coerceAtMost(samples)
        val alpha = exact - i0
        val v = cdf[i0] + (cdf[i1] - cdf[i0]) * alpha
        return (v / total).coerceIn(0f, 1f)
    }

    data class InterpolatedTransform(
        val posX: Float,
        val posY: Float,
        val scale: Float,
        val rotation: Float,
        val opacity: Float,
        val volume: Float,
        val brightnessOffset: Float,
    )

    fun evaluateKeyframes(clip: VideoClipItem, localProgress: Float): InterpolatedTransform {
        val t = localProgress.coerceIn(0f, 1f)
        val sorted = clip.keyframes.sortedBy { it.timeFraction }
        if (sorted.isEmpty()) {
            return InterpolatedTransform(
                posX = clip.posX,
                posY = clip.posY,
                scale = clip.zoomScale,
                rotation = clip.rotationDeg.toFloat(),
                opacity = clip.opacity,
                volume = clip.volume,
                brightnessOffset = 0f,
            )
        }
        if (sorted.size == 1 || t <= sorted.first().timeFraction) {
            val k = sorted.first()
            return InterpolatedTransform(k.posX, k.posY, k.scale, k.rotation, k.opacity, k.volume, k.brightness)
        }
        if (t >= sorted.last().timeFraction) {
            val k = sorted.last()
            return InterpolatedTransform(k.posX, k.posY, k.scale, k.rotation, k.opacity, k.volume, k.brightness)
        }
        val idx = sorted.indexOfLast { it.timeFraction <= t }.coerceIn(0, sorted.lastIndex - 1)
        val a = sorted[idx]
        val b = sorted[idx + 1]
        val span = (b.timeFraction - a.timeFraction).coerceAtLeast(0.0001f)
        val raw = ((t - a.timeFraction) / span).coerceIn(0f, 1f)
        val e = applyEasing(raw, b.easing)
        return InterpolatedTransform(
            posX = lerp(a.posX, b.posX, e),
            posY = lerp(a.posY, b.posY, e),
            scale = lerp(a.scale, b.scale, e),
            rotation = lerp(a.rotation, b.rotation, e),
            opacity = lerp(a.opacity, b.opacity, e),
            volume = lerp(a.volume, b.volume, e),
            brightnessOffset = lerp(a.brightness, b.brightness, e),
        )
    }

    private fun applyEasing(t: Float, easing: KeyframeEasing): Float = when (easing) {
        KeyframeEasing.LINEAR -> t
        KeyframeEasing.EASE_IN -> t * t
        KeyframeEasing.EASE_OUT -> 1f - (1f - t) * (1f - t)
        KeyframeEasing.EASE_IN_OUT -> if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2f) / 2f
        KeyframeEasing.SMOOTH -> t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    /**
     * Unified ColorMatrix incorporating ALL 19 adjustments (approximated smoothly in GPU matrix
     * where real-time 60fps matters) + Filter Preset + intensity + effect color shifts.
     */
    fun buildClipColorMatrix(
        clip: VideoClipItem,
        extraBrightness: Float = 0f,
    ): ColorMatrix {
        val toneBrightness = clip.brightness +
            extraBrightness +
            clip.shadows * 0.28f +
            clip.highlights * 0.18f +
            clip.whites * 0.22f +
            clip.blacks * 0.22f +
            clip.gamma * 0.35f +
            clip.fade * 0.24f

        val toneContrast = clip.contrast +
            clip.clarity * 0.45f +
            clip.sharpness * 0.22f -
            clip.fade * 0.28f +
            (clip.highlights - clip.shadows) * 0.12f

        val toneSaturation = clip.saturation + clip.vibrance * 0.65f

        val cm = PhotoProcessor.buildCombinedColorMatrix(
            brightness = toneBrightness,
            contrast = toneContrast,
            exposure = clip.exposure,
            saturation = toneSaturation,
            temperature = clip.temperature,
            tint = clip.tint,
            hue = clip.hue,
            preset = clip.filterPreset,
            presetIntensity = clip.filterIntensity / 100f,
        )

        // Blend in color-oriented effects directly into the matrix so live TextureView shows them too!
        val fxStrength = (clip.effectIntensity / 100f).coerceIn(0f, 1f)
        when (clip.effect) {
            VideoEffectType.BW -> {
                cm.postConcat(PhotoProcessor.buildFilterColorMatrix(PhotoFilterPreset.CLASSIC_BW, fxStrength))
            }
            VideoEffectType.VINTAGE, VideoEffectType.RETRO_FILM -> {
                cm.postConcat(PhotoProcessor.buildFilterColorMatrix(PhotoFilterPreset.VINTAGE_70S, fxStrength))
            }
            VideoEffectType.COLOR_DISTORTION -> {
                cm.postConcat(PhotoProcessor.buildCombinedColorMatrix(hue = 95f * fxStrength, saturation = 45f * fxStrength))
            }
            VideoEffectType.VHS -> {
                cm.postConcat(PhotoProcessor.buildCombinedColorMatrix(brightness = 5f * fxStrength, contrast = 14f * fxStrength, saturation = 22f * fxStrength))
            }
            else -> Unit
        }
        return cm
    }

    /** Returns true if this clip needs CPU bitmap pixel processing for faithful preview. */
    fun needsBitmapProcessing(clip: VideoClipItem): Boolean =
        clip.chromaKey.enabled ||
            clip.mask.type != VideoMaskType.NONE ||
            clip.sharpness > 2f ||
            clip.effect in setOf(
                VideoEffectType.PIXELATE,
                VideoEffectType.MOSAIC,
                VideoEffectType.RGB_SPLIT,
                VideoEffectType.CHROMATIC_ABERRATION,
                VideoEffectType.MIRROR,
                VideoEffectType.KALEIDOSCOPE,
                VideoEffectType.EDGE_DETECT,
                VideoEffectType.GAUSSIAN_BLUR,
                VideoEffectType.MOTION_BLUR,
                VideoEffectType.BLUR,
            )

    /** Applies pixel-level creative effects (Chroma Key, Pixelate, Mirror, Kaleidoscope, Edge, Blur, RGB Split). */
    fun processFrameBitmap(
        source: Bitmap,
        clip: VideoClipItem,
        localProgress: Float,
        applyColorMatrix: Boolean = true,
    ): Bitmap {
        var work = source.copy(Bitmap.Config.ARGB_8888, true)
        val fxActive = localProgress in clip.effectStartFraction..clip.effectEndFraction
        val fxStrength = (clip.effectIntensity / 100f).coerceIn(0f, 1f)

        // Crop normalized margins
        if (clip.cropMarginH > 0.01f || clip.cropMarginV > 0.01f) {
            val mx = (clip.cropMarginH.coerceIn(0f, 0.35f) * work.width).roundToInt()
            val my = (clip.cropMarginV.coerceIn(0f, 0.35f) * work.height).roundToInt()
            val cw = (work.width - mx * 2).coerceAtLeast(16)
            val ch = (work.height - my * 2).coerceAtLeast(16)
            val cropped = Bitmap.createBitmap(work, mx, my, cw, ch)
            work.recycle()
            work = cropped
        }

        // Apply Chroma Key (Green screen / color removal)
        if (clip.chromaKey.enabled && clip.chromaKey.intensity > 0f) {
            work = applyChromaKey(work, clip.chromaKey)
        }

        // Apply Color Matrix if requested (exporter always applies; preview may apply here)
        if (applyColorMatrix) {
            val cm = buildClipColorMatrix(clip, evaluateKeyframes(clip, localProgress).brightnessOffset)
            val colored = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(colored)
            c.drawBitmap(work, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
            work.recycle()
            work = colored
        }

        // Apply pixel/spatial effects
        if (fxActive && fxStrength > 0.02f) {
            when (clip.effect) {
                VideoEffectType.PIXELATE, VideoEffectType.MOSAIC -> {
                    val block = (4 + fxStrength * 26f).roundToInt().coerceAtLeast(4)
                    val sw = (work.width / block).coerceAtLeast(8)
                    val sh = (work.height / block).coerceAtLeast(8)
                    val small = Bitmap.createScaledBitmap(work, sw, sh, false)
                    val up = Bitmap.createScaledBitmap(small, work.width, work.height, false)
                    small.recycle()
                    work.recycle()
                    work = up
                }
                VideoEffectType.BLUR, VideoEffectType.GAUSSIAN_BLUR -> {
                    val div = (2f + fxStrength * 9f).coerceIn(2f, 12f)
                    val small = Bitmap.createScaledBitmap(work, (work.width / div).roundToInt().coerceAtLeast(12), (work.height / div).roundToInt().coerceAtLeast(12), true)
                    val up = Bitmap.createScaledBitmap(small, work.width, work.height, true)
                    small.recycle()
                    work.recycle()
                    work = up
                }
                VideoEffectType.MOTION_BLUR -> {
                    val out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    c.drawBitmap(work, 0f, 0f, null)
                    val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (fxStrength * 75).roundToInt() }
                    val spread = fxStrength * work.width * 0.03f
                    for (i in 1..4) {
                        val dx = (i / 4f) * spread
                        c.drawBitmap(work, dx, 0f, p)
                        c.drawBitmap(work, -dx, 0f, p)
                    }
                    work.recycle()
                    work = out
                }
                VideoEffectType.RGB_SPLIT, VideoEffectType.CHROMATIC_ABERRATION -> {
                    val shift = (fxStrength * work.width * 0.018f).coerceAtLeast(3f)
                    val out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    c.drawColor(Color.BLACK)
                    val rP = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1f,0f,0f,0f,0f, 0f,0f,0f,0f,0f, 0f,0f,0f,0f,0f, 0f,0f,0f,1f,0f)))
                    }
                    val gP = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,0f,0f,0f, 0f,0f,0f,1f,0f)))
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                    }
                    val bP = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0f,0f,0f,0f,0f, 0f,0f,0f,0f,0f, 0f,0f,1f,0f,0f, 0f,0f,0f,1f,0f)))
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                    }
                    c.drawBitmap(work, -shift, 0f, rP)
                    c.drawBitmap(work, 0f, 0f, gP)
                    c.drawBitmap(work, shift, 0f, bP)
                    work.recycle()
                    work = out
                }
                VideoEffectType.MIRROR -> {
                    val out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    val half = work.width / 2
                    val left = Bitmap.createBitmap(work, 0, 0, half, work.height)
                    c.drawBitmap(left, 0f, 0f, null)
                    val m = Matrix().apply { preScale(-1f, 1f); postTranslate(work.width.toFloat(), 0f) }
                    c.drawBitmap(left, m, null)
                    left.recycle()
                    work.recycle()
                    work = out
                }
                VideoEffectType.KALEIDOSCOPE -> {
                    val out = Bitmap.createBitmap(work.width, work.height, Bitmap.Config.ARGB_8888)
                    val c = Canvas(out)
                    val hw = work.width / 2; val hh = work.height / 2
                    val q = Bitmap.createBitmap(work, 0, 0, hw.coerceAtLeast(1), hh.coerceAtLeast(1))
                    c.drawBitmap(q, 0f, 0f, null)
                    c.drawBitmap(q, Matrix().apply { preScale(-1f, 1f); postTranslate(work.width.toFloat(), 0f) }, null)
                    c.drawBitmap(q, Matrix().apply { preScale(1f, -1f); postTranslate(0f, work.height.toFloat()) }, null)
                    c.drawBitmap(q, Matrix().apply { preScale(-1f, -1f); postTranslate(work.width.toFloat(), work.height.toFloat()) }, null)
                    q.recycle()
                    work.recycle()
                    work = out
                }
                VideoEffectType.EDGE_DETECT -> {
                    work = applyEdgeGlow(work)
                }
                else -> Unit
            }
        }

        // Real 3x3 sharpening pass when sharpness slider > 2
        if (clip.sharpness > 2f) {
            work = applySharpen(work, (clip.sharpness / 100f).coerceIn(0f, 1f))
        }

        // Apply Mask
        if (clip.mask.type != VideoMaskType.NONE) {
            work = applyMask(work, clip.mask)
        }
        return work
    }

    private fun applySharpen(input: Bitmap, amount: Float): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 3 || h < 3 || amount <= 0.02f) return input
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        input.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)
        val k = amount * 0.9f
        val centerWeight = 1f + 4f * k
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = src[i]
                val l = src[i - 1]
                val r = src[i + 1]
                val t = src[i - w]
                val b = src[i + w]
                val a = (c ushr 24) and 0xFF
                val rr = (centerWeight * ((c shr 16) and 0xFF) - k * (((l shr 16) and 0xFF) + ((r shr 16) and 0xFF) + ((t shr 16) and 0xFF) + ((b shr 16) and 0xFF))).roundToInt().coerceIn(0, 255)
                val gg = (centerWeight * ((c shr 8) and 0xFF) - k * (((l shr 8) and 0xFF) + ((r shr 8) and 0xFF) + ((t shr 8) and 0xFF) + ((b shr 8) and 0xFF))).roundToInt().coerceIn(0, 255)
                val bb = (centerWeight * (c and 0xFF) - k * ((l and 0xFF) + (r and 0xFF) + (t and 0xFF) + (b and 0xFF))).roundToInt().coerceIn(0, 255)
                dst[i] = (a shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        input.recycle()
        return out
    }

    private fun applyChromaKey(input: Bitmap, ck: ChromaKeyConfig): Bitmap {
        val w = input.width; val h = input.height
        val px = IntArray(w * h)
        input.getPixels(px, 0, w, 0, 0, w, h)
        val kc = ck.keyColorArgb.toInt()
        val kr = Color.red(kc); val kg = Color.green(kc); val kb = Color.blue(kc)
        val tol = (ck.intensity / 100f) * 240f
        val feather = (ck.edgeFeather / 100f) * 90f + 10f
        val rc = ck.replacementColorArgb.toInt()
        val rr = Color.red(rc); val rg = Color.green(rc); val rb = Color.blue(rc)

        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val dr = r - kr; val dg = g - kg; val db = b - kb
            val dist = sqrt((dr * dr + dg * dg + db * db).toFloat())
            when {
                dist < tol - feather * 0.5f -> px[i] = Color.rgb(rr, rg, rb)
                dist < tol + feather * 0.5f -> {
                    val alpha = ((dist - (tol - feather * 0.5f)) / feather).coerceIn(0f, 1f)
                    px[i] = Color.rgb(
                        (rr + (r - rr) * alpha).roundToInt(),
                        (rg + (g - rg) * alpha).roundToInt(),
                        (rb + (b - rb) * alpha).roundToInt(),
                    )
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        input.recycle()
        return out
    }

    private fun applyEdgeGlow(input: Bitmap): Bitmap {
        val w = input.width; val h = input.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        input.getPixels(src, 0, w, 0, 0, w, h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = src[y * w + x]
                val r = src[y * w + x + 1]
                val d = src[(y + 1) * w + x]
                val l1 = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3
                val l2 = (Color.red(r) + Color.green(r) + Color.blue(r)) / 3
                val l3 = (Color.red(d) + Color.green(d) + Color.blue(d)) / 3
                val edge = (abs(l1 - l2) + abs(l1 - l3)).coerceIn(0, 255)
                dst[y * w + x] = Color.rgb(
                    (edge * 1.1f).roundToInt().coerceIn(0, 255),
                    (edge * 0.9f).roundToInt().coerceIn(0, 255),
                    (edge * 1.4f).roundToInt().coerceIn(0, 255),
                )
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        input.recycle()
        return out
    }

    private fun applyMask(input: Bitmap, mask: VideoMaskConfig): Bitmap {
        val w = input.width.toFloat(); val h = input.height.toFloat()
        val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val maskBmp = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val mc = Canvas(maskBmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = (mask.opacity * 255).roundToInt().coerceIn(0, 255)
        }
        mc.withSave {
            translate(mask.centerX * w, mask.centerY * h)
            rotate(mask.rotationDeg)
            val mw = mask.width * w
            val mh = mask.height * h
            when (mask.type) {
                VideoMaskType.RECTANGLE -> drawRoundRect(RectF(-mw / 2f, -mh / 2f, mw / 2f, mh / 2f), 24f, 24f, p)
                VideoMaskType.CIRCLE -> drawOval(RectF(-mw / 2f, -mh / 2f, mw / 2f, mh / 2f), p)
                VideoMaskType.LINEAR -> {
                    val f = (mask.feather * h).coerceAtLeast(8f)
                    p.shader = LinearGradient(0f, -mh / 2f, 0f, -mh / 2f + f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    drawRect(-w, -h, w, h, p)
                }
                VideoMaskType.MIRROR_SPLIT -> {
                    drawRect(-mw / 2f, -h, mw / 2f, h, p)
                }
                VideoMaskType.NONE -> drawRect(-w, -h, w, h, p)
            }
        }
        c.drawBitmap(input, 0f, 0f, null)
        val xfer = if (mask.inverted) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN
        c.drawBitmap(maskBmp, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(xfer) })
        maskBmp.recycle()
        input.recycle()
        return out
    }

    /** Draws canvas backdrop (Solid, Gradient, or Blurred video frame) for Fit/AutoFit mode. */
    fun drawCanvasBackground(
        canvas: Canvas,
        state: VideoEditState,
        bgSource: Bitmap?,
        outW: Int,
        outH: Int,
    ) {
        when (state.canvasStyle) {
            VideoCanvasStyle.SOLID -> canvas.drawColor(state.canvasColorArgb.toInt())
            VideoCanvasStyle.GRADIENT -> {
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, outW.toFloat(), outH.toFloat(),
                        state.canvasGradientStartArgb.toInt(),
                        state.canvasGradientEndArgb.toInt(),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), p)
            }
            VideoCanvasStyle.BLUR_BG -> {
                if (bgSource != null && !bgSource.isRecycled) {
                    val small = Bitmap.createScaledBitmap(bgSource, 28, 28, true)
                    val up = Bitmap.createScaledBitmap(small, outW, outH, true)
                    canvas.drawBitmap(up, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                    canvas.drawColor(Color.argb(95, 0, 0, 0))
                    small.recycle()
                    up.recycle()
                } else {
                    canvas.drawColor(state.canvasColorArgb.toInt())
                }
            }
        }
    }

    /** Draws the video frame honoring Fit/Fill, keyframes, flips, shake, zoom pulse, and opacity. */
    fun drawTransformedFrame(
        canvas: Canvas,
        bmp: Bitmap,
        clip: VideoClipItem,
        outW: Int,
        outH: Int,
        localProgress: Float,
        paint: Paint,
    ) {
        val kf = evaluateKeyframes(clip, localProgress)
        val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
        val baseScale = when (clip.fitMode) {
            VideoFitMode.FILL -> max(outW / bw, outH / bh)
            VideoFitMode.FIT -> min(outW / bw, outH / bh)
            VideoFitMode.ORIGINAL -> min(outW / bw, outH / bh)
        } * kf.scale.coerceIn(0.25f, 4f)

        var extraZoom = 1f
        var sx = 0f; var sy = 0f
        val fxActive = localProgress in clip.effectStartFraction..clip.effectEndFraction
        val fxStrength = (clip.effectIntensity / 100f).coerceIn(0f, 1f)
        if (fxActive && clip.effect == VideoEffectType.ZOOM_PULSE) {
            extraZoom = 1f + sin(localProgress * PI.toFloat()) * 0.18f * fxStrength
        }
        if (fxActive && clip.effect == VideoEffectType.SHAKE) {
            sx = sin(localProgress * 45f) * outW * 0.02f * fxStrength
            sy = sin(localProgress * 63f) * outH * 0.015f * fxStrength
        }

        paint.alpha = (kf.opacity * 255).roundToInt().coerceIn(0, 255)
        val m = Matrix().apply {
            postTranslate(-bw / 2f, -bh / 2f)
            postScale(
                (if (clip.flipH) -1f else 1f) * baseScale * extraZoom,
                (if (clip.flipV) -1f else 1f) * baseScale * extraZoom,
            )
            if (kf.rotation != 0f) postRotate(kf.rotation)
            postTranslate(outW / 2f + kf.posX * outW + sx, outH / 2f + kf.posY * outH + sy)
        }
        canvas.drawBitmap(bmp, m, paint)
    }

    /** Renders atmospheric overlays (Vignette, Grain, VHS, Light Leak, Flash, Glow, Fade, Cinematic). */
    fun drawEffectOverlays(
        canvas: Canvas,
        clip: VideoClipItem,
        outW: Int,
        outH: Int,
        localProgress: Float,
        timelineMs: Float,
    ) {
        val fxActive = localProgress in clip.effectStartFraction..clip.effectEndFraction
        val fx = (clip.effectIntensity / 100f).coerceIn(0f, 1f)

        // Vignette (from Adjust slider or Effect)
        val vig = max(clip.vignette / 100f, if (fxActive && clip.effect == VideoEffectType.VIGNETTE) fx else 0f)
        if (vig > 0.02f) {
            val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    outW / 2f, outH / 2f, max(outW, outH) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((vig * 210).roundToInt().coerceIn(0, 230), 0, 0, 0)),
                    floatArrayOf(0.4f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vp)
        }

        // Grain / Noise
        val grainAmt = max(
            clip.grain / 100f,
            if (fxActive && (clip.effect == VideoEffectType.FILM || clip.effect == VideoEffectType.NOISE)) fx else 0f,
        )
        if (grainAmt > 0.03f) {
            val rng = Random((timelineMs / 60f).toInt())
            val p = Paint()
            val dots = (grainAmt * 220).roundToInt()
            for (i in 0 until dots) {
                val lum = if (rng.nextBoolean()) 255 else 0
                p.color = Color.argb((grainAmt * 65).roundToInt().coerceIn(10, 90), lum, lum, lum)
                val x = rng.nextFloat() * outW
                val y = rng.nextFloat() * outH
                canvas.drawRect(x, y, x + 3f, y + 3f, p)
            }
        }

        if (!fxActive) return
        when (clip.effect) {
            VideoEffectType.CINEMATIC -> {
                val bar = outH * 0.11f * fx.coerceAtLeast(0.5f)
                val bp = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, outW.toFloat(), bar, bp)
                canvas.drawRect(0f, outH - bar, outW.toFloat(), outH.toFloat(), bp)
            }
            VideoEffectType.VHS -> {
                val lp = Paint().apply { color = Color.argb((fx * 60).roundToInt(), 0, 0, 0) }
                var y = 0f
                while (y < outH) {
                    canvas.drawRect(0f, y, outW.toFloat(), y + 2f, lp)
                    y += 8f
                }
                val barY = (timelineMs * 0.2f) % outH
                canvas.drawRect(0f, barY, outW.toFloat(), barY + outH * 0.04f, Paint().apply { color = Color.argb(55, 255, 255, 255) })
            }
            VideoEffectType.GLITCH -> {
                val bandY = ((timelineMs * 0.9f) % outH)
                canvas.drawRect(0f, bandY, outW.toFloat(), bandY + outH * 0.04f, Paint().apply { color = Color.argb((fx * 110).roundToInt(), 44, 229, 181) })
                canvas.drawRect(0f, (bandY + outH * 0.35f) % outH, outW.toFloat(), ((bandY + outH * 0.35f) % outH) + outH * 0.025f, Paint().apply { color = Color.argb((fx * 90).roundToInt(), 255, 92, 108) })
            }
            VideoEffectType.LIGHT_LEAK -> {
                val lp = Paint().apply {
                    shader = RadialGradient(
                        outW * (0.2f + sin(timelineMs / 900f) * 0.15f),
                        outH * 0.3f,
                        outW * 0.65f,
                        intArrayOf(Color.argb((fx * 165).roundToInt(), 255, 130, 50), Color.argb((fx * 80).roundToInt(), 255, 60, 120), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), lp)
            }
            VideoEffectType.GLOW -> {
                val gp = Paint().apply {
                    shader = RadialGradient(
                        outW / 2f, outH / 2f, max(outW, outH) * 0.6f,
                        intArrayOf(Color.argb((fx * 90).roundToInt(), 255, 240, 210), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), gp)
            }
            VideoEffectType.FLASH -> {
                val pulse = (timelineMs % 1400f) / 1400f
                if (pulse < 0.1f) {
                    canvas.drawColor(Color.argb(((1f - pulse / 0.1f) * 200 * fx).roundToInt(), 255, 255, 255))
                }
            }
            VideoEffectType.FADE_IN_OUT -> {
                val a = when {
                    localProgress < 0.15f -> 1f - localProgress / 0.15f
                    localProgress > 0.85f -> (localProgress - 0.85f) / 0.15f
                    else -> 0f
                }
                if (a > 0f) canvas.drawColor(Color.argb((a * 255 * fx).roundToInt(), 0, 0, 0))
            }
            else -> Unit
        }
    }

    /** Renders real-time transition out effect (all 17 distinct transitions). */
    fun drawTransitionEffect(
        canvas: Canvas,
        type: TransitionType,
        progress: Float, // 0..1 across transition window
        outW: Int,
        outH: Int,
    ) {
        val t = progress.coerceIn(0f, 1f)
        if (type == TransitionType.NONE || t <= 0f) return
        val blackColor = Color.argb((t * 255).roundToInt().coerceIn(0, 255), 0, 0, 0)
        val solidBlack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        when (type) {
            TransitionType.FADE, TransitionType.DISSOLVE, TransitionType.CROSSFADE -> canvas.drawColor(blackColor)
            TransitionType.FLASH -> canvas.drawColor(Color.argb((t * 255).roundToInt(), 255, 255, 255))
            TransitionType.WIPE -> canvas.drawRect(0f, 0f, outW * t, outH.toFloat(), solidBlack)
            TransitionType.SLIDE, TransitionType.PUSH -> canvas.drawRect(outW * (1f - t), 0f, outW.toFloat(), outH.toFloat(), solidBlack)
            TransitionType.SLIDE_RIGHT, TransitionType.PULL -> canvas.drawRect(0f, 0f, outW * t, outH.toFloat(), solidBlack)
            TransitionType.SLIDE_UP -> canvas.drawRect(0f, outH * (1f - t), outW.toFloat(), outH.toFloat(), solidBlack)
            TransitionType.SLIDE_DOWN -> canvas.drawRect(0f, 0f, outW.toFloat(), outH * t, solidBlack)
            TransitionType.ZOOM -> {
                val maxR = sqrt((outW * outW + outH * outH).toFloat()) * 0.6f
                val innerR = maxR * (1f - t * 0.92f)
                val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        outW / 2f, outH / 2f, maxR,
                        intArrayOf(Color.TRANSPARENT, Color.argb((t * 245).roundToInt(), 0, 0, 0)),
                        floatArrayOf((innerR / maxR).coerceIn(0f, 0.98f), 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vp)
                if (t > 0.72f) canvas.drawColor(Color.argb((((t - 0.72f) / 0.28f) * 255).roundToInt().coerceIn(0, 255), 0, 0, 0))
            }
            TransitionType.ZOOM_OUT -> {
                val padX = outW * (1f - t) * 0.5f
                val padY = outH * (1f - t) * 0.5f
                val ring = Path().apply {
                    fillType = Path.FillType.EVEN_ODD
                    addRect(0f, 0f, outW.toFloat(), outH.toFloat(), Path.Direction.CW)
                    addRoundRect(RectF(padX * 0.25f, padY * 0.25f, outW - padX * 0.25f, outH - padY * 0.25f), 24f, 24f, Path.Direction.CW)
                }
                canvas.drawPath(ring, solidBlack)
                canvas.drawColor(Color.argb((t * t * 235).roundToInt(), 0, 0, 0))
            }
            TransitionType.ROTATE -> {
                canvas.withSave {
                    translate(outW / 2f, outH / 2f)
                    rotate(t * 90f)
                    val span = max(outW, outH) * 1.6f
                    val wipeH = span * t
                    drawRect(-span, -span, span, -span + wipeH, Paint().apply { color = Color.argb((t * 230).roundToInt(), 0, 0, 0) })
                }
                if (t > 0.65f) canvas.drawColor(Color.argb((((t - 0.65f) / 0.35f) * 255).roundToInt().coerceIn(0, 255), 0, 0, 0))
            }
            TransitionType.SPIN -> {
                canvas.withSave {
                    translate(outW / 2f, outH / 2f)
                    rotate(t * 240f)
                    val sweep = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            0f, 0f, max(outW, outH) * 0.85f,
                            intArrayOf(Color.argb((t * 180).roundToInt(), 255, 143, 66), Color.argb((t * 255).roundToInt(), 0, 0, 0)),
                            floatArrayOf(0f, (1f - t * 0.7f).coerceIn(0.15f, 1f)),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    drawCircle(0f, 0f, max(outW, outH) * 1.2f, sweep)
                }
            }
            TransitionType.BLUR -> {
                val veil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        outW / 2f, outH / 2f, max(outW, outH) * 0.7f,
                        intArrayOf(Color.argb((t * 220).roundToInt(), 230, 232, 238), Color.argb((t * 245).roundToInt(), 10, 11, 14)),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), veil)
            }
            TransitionType.GLITCH -> {
                canvas.drawColor(Color.argb((t * 140).roundToInt(), 44, 229, 181))
                canvas.drawRect(0f, outH * 0.3f, outW.toFloat(), outH * (0.3f + t * 0.4f), Paint().apply { color = Color.argb((t * 200).roundToInt(), 0, 0, 0) })
            }
            TransitionType.NONE -> Unit
        }
    }

    /** Renders all rich VideoTextLayer titles, timed Subtitles, and Stickers/Shapes onto Canvas. */
    fun drawOverlaysAndText(
        context: Context,
        canvas: Canvas,
        state: VideoEditState,
        timeMs: Long,
        outW: Int,
        outH: Int,
    ) {
        val minDim = min(outW, outH).toFloat()

        // 1. Stickers & Shape overlays
        if (state.overlayTrackVisible) {
            state.overlays.filter { timeMs in it.startMs..it.endMs }.forEach { ov ->
                val cx = ov.xFraction * outW
                val cy = ov.yFraction * outH
                val sz = minDim * 0.14f * ov.scale
                canvas.withSave {
                    translate(cx, cy)
                    rotate(ov.rotationDeg)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        alpha = (ov.opacity * 255).roundToInt().coerceIn(0, 255)
                        color = ov.colorArgb.toInt()
                    }
                    when (ov.kind) {
                        "EMOJI" -> {
                            p.textSize = sz
                            p.textAlign = Paint.Align.CENTER
                            drawText(ov.emoji, 0f, sz * 0.35f, p)
                        }
                        "SHAPE" -> {
                            val half = sz / 2f
                            when (ov.shapeType) {
                                StickerShapeType.CIRCLE -> drawCircle(0f, 0f, half, p)
                                StickerShapeType.ROUNDED_RECT -> drawRoundRect(RectF(-half * 1.2f, -half * 0.7f, half * 1.2f, half * 0.7f), 18f, 18f, p)
                                StickerShapeType.ARROW -> {
                                    p.style = Paint.Style.STROKE; p.strokeWidth = (sz * 0.12f).coerceAtLeast(4f)
                                    drawLine(-half, 0f, half, 0f, p)
                                    drawLine(half * 0.3f, -half * 0.5f, half, 0f, p)
                                    drawLine(half * 0.3f, half * 0.5f, half, 0f, p)
                                }
                                StickerShapeType.TRIANGLE -> {
                                    val path = Path().apply {
                                        moveTo(0f, -half)
                                        lineTo(half, half * 0.85f)
                                        lineTo(-half, half * 0.85f)
                                        close()
                                    }
                                    drawPath(path, p)
                                }
                                StickerShapeType.LINE -> {
                                    p.style = Paint.Style.STROKE; p.strokeWidth = (sz * 0.1f).coerceAtLeast(3f)
                                    drawLine(-half * 1.3f, 0f, half * 1.3f, 0f, p)
                                }
                                else -> drawRoundRect(RectF(-half, -half, half, half), 20f, 20f, p)
                            }
                        }
                        "IMAGE" -> {
                            if (ov.mediaPath.isNotBlank()) {
                                val bmp = synchronized(imageOverlayCache) {
                                    imageOverlayCache[ov.mediaPath]
                                        ?: runCatching { android.graphics.BitmapFactory.decodeFile(ov.mediaPath) }.getOrNull()?.also {
                                            if (imageOverlayCache.size > 8) imageOverlayCache.clear()
                                            imageOverlayCache[ov.mediaPath] = it
                                        }
                                }
                                if (bmp != null && !bmp.isRecycled) {
                                    val targetW = sz * 1.6f
                                    val targetH = targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                                    blendModeToAndroid(ov.blendMode)?.let { bm -> p.xfermode = PorterDuffXfermode(bm) }
                                    drawBitmap(bmp, null, RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f), p)
                                }
                            }
                        }
                        "VIDEO" -> {
                            // Rendered from video overlay frame map when provided
                            overlayVideoFrames[ov.id]?.let { bmp ->
                                if (!bmp.isRecycled) {
                                    val targetW = minDim * 0.34f * ov.scale
                                    val targetH = targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                                    blendModeToAndroid(ov.blendMode)?.let { bm -> p.xfermode = PorterDuffXfermode(bm) }
                                    drawBitmap(bmp, null, RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f), p)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Rich Text Title Layers
        if (state.textTrackVisible) {
            state.textLayers.filter { timeMs in it.startMs..it.endMs }.forEach { tl ->
                val tf = resolveFont(context, tl.font, tl.isBold, tl.isItalic)
                val px = (tl.sizeSp / 360f) * minDim * 1.15f
                val age = (timeMs - tl.startMs).coerceAtLeast(0L)
                val alphaMul = if (tl.animation == SubtitleAnimation.FADE && age < 350L) age / 350f else 1f
                val textShown = if (tl.animation == SubtitleAnimation.TYPEWRITER) {
                    val span = (tl.endMs - tl.startMs).coerceAtLeast(400L)
                    tl.text.take(((age.toFloat() / span) * tl.text.length * 1.35f).toInt().coerceIn(1, tl.text.length))
                } else tl.text

                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = tf
                    textSize = px
                    color = tl.colorArgb.toInt()
                    alpha = (tl.opacity * alphaMul * 255).roundToInt().coerceIn(0, 255)
                    textAlign = when (tl.align) {
                        TextAlignMode.LEFT -> Paint.Align.LEFT
                        TextAlignMode.CENTER -> Paint.Align.CENTER
                        TextAlignMode.RIGHT -> Paint.Align.RIGHT
                    }
                    isUnderlineText = tl.isUnderline
                    letterSpacing = tl.letterSpacing
                    if (tl.hasShadow) setShadowLayer(px * 0.2f, 0f, px * 0.08f, Color.argb(185, 0, 0, 0))
                }
                canvas.withSave {
                    translate(tl.xFraction * outW, tl.yFraction * outH)
                    rotate(tl.rotationDeg)
                    val tw = p.measureText(textShown)
                    if (tl.bgOpacity > 0.02f) {
                        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tl.bgColorArgb.toInt()
                            alpha = (tl.bgOpacity * alphaMul * 255).roundToInt().coerceIn(0, 255)
                        }
                        drawRoundRect(RectF(-tw / 2f - 22f, -px - 8f, tw / 2f + 22f, 20f), 16f, 16f, bg)
                    }
                    if (tl.hasOutline) {
                        val st = Paint(p).apply {
                            style = Paint.Style.STROKE
                            color = tl.outlineColorArgb.toInt()
                            strokeWidth = (px * 0.1f).coerceAtLeast(2f)
                        }
                        drawText(textShown, 0f, 0f, st)
                    }
                    drawText(textShown, 0f, 0f, p)
                }
            }
        }

        // 3. Timed Subtitles / Captions
        if (state.captionTrackVisible) {
            state.subtitles.filter { timeMs in it.startMs..it.endMs }.forEach { sub ->
                val tf = resolveFont(context, sub.font, true, false)
                val px = (sub.sizeSp / 360f) * minDim * 1.1f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = tf
                    textSize = px
                    color = sub.colorArgb.toInt()
                    textAlign = Paint.Align.CENTER
                }
                val x = sub.xFraction * outW
                val y = sub.yFraction * outH
                val tw = p.measureText(sub.text)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sub.bgColorArgb.toInt() }
                canvas.drawRoundRect(RectF(x - tw / 2f - 18f, y - px - 6f, x + tw / 2f + 18f, y + 16f), 14f, 14f, bg)
                canvas.drawText(sub.text, x, y, p)
            }
        }
    }

    private fun resolveFont(context: Context, opt: TextFontOption, bold: Boolean, italic: Boolean): Typeface {
        val base = when (opt) {
            TextFontOption.SPACE_GROTESK -> ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.SANS_SERIF
            TextFontOption.PLUS_JAKARTA -> ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
            TextFontOption.JETBRAINS_MONO -> ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
            TextFontOption.SERIF -> Typeface.SERIF
            TextFontOption.CURSIVE -> Typeface.create("cursive", Typeface.NORMAL)
        }
        val st = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, st)
    }

    fun blendModeToAndroid(mode: VideoBlendMode): android.graphics.PorterDuff.Mode? = when (mode) {
        VideoBlendMode.NORMAL -> null
        VideoBlendMode.SCREEN -> PorterDuff.Mode.SCREEN
        VideoBlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
        VideoBlendMode.OVERLAY -> PorterDuff.Mode.OVERLAY
        VideoBlendMode.LIGHTEN -> PorterDuff.Mode.LIGHTEN
        VideoBlendMode.DARKEN -> PorterDuff.Mode.DARKEN
        VideoBlendMode.ADD -> PorterDuff.Mode.ADD
    }
}
