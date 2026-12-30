package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withSave
import com.example.R
import com.example.data.ArtisticMode
import com.example.data.BackgroundMode
import com.example.data.BlurMode
import com.example.data.BrushMode
import com.example.data.PhotoAdjustments
import com.example.data.PhotoEditState
import com.example.data.PhotoExportFormat
import com.example.data.PhotoFilterPreset
import com.example.data.StickerOverlayLayer
import com.example.data.StickerShapeType
import com.example.data.TextAlignMode
import com.example.data.TextFontOption
import com.example.data.TextOverlayLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object PhotoProcessor {

    /** Decode a bitmap safely constrained to maxDimension to avoid OOM. */
    fun loadSourceBitmap(
        context: Context,
        path: String,
        resId: Int,
        maxDimension: Int = 1280,
    ): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (path.isNotBlank() && File(path).exists()) {
            BitmapFactory.decodeFile(path, bounds)
        } else if (resId != 0) {
            BitmapFactory.decodeResource(context.resources, resId, bounds)
        } else {
            return null
        }
        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val raw = if (path.isNotBlank() && File(path).exists()) {
            BitmapFactory.decodeFile(path, opts)
        } else {
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }
        raw?.copy(Bitmap.Config.ARGB_8888, true)?.also {
            if (it !== raw) raw.recycle()
        }
    }.getOrNull()

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = max(width, height)
        if (largest <= 0 || maxDim <= 0) return 1
        while (largest / sample > maxDim * 1.4f) sample *= 2
        return sample
    }

    /** Full non-destructive render pipeline for preview or export. */
    suspend fun render(
        context: Context,
        source: Bitmap,
        state: PhotoEditState,
        maxOutputDim: Int = 1280,
        includeOverlays: Boolean = true,
        preserveAlphaForPng: Boolean = false,
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Crop normalized rect
        val cx = (state.cropLeft.coerceIn(0f, 0.95f) * source.width).roundToInt()
        val cy = (state.cropTop.coerceIn(0f, 0.95f) * source.height).roundToInt()
        val cw = ((state.cropRight.coerceIn(state.cropLeft + 0.05f, 1f) - state.cropLeft) * source.width)
            .roundToInt().coerceAtLeast(16)
        val ch = ((state.cropBottom.coerceIn(state.cropTop + 0.05f, 1f) - state.cropTop) * source.height)
            .roundToInt().coerceAtLeast(16)
        val safeW = min(cw, source.width - cx).coerceAtLeast(1)
        val safeH = min(ch, source.height - cy).coerceAtLeast(1)
        var work = Bitmap.createBitmap(source, cx, cy, safeW, safeH)

        // 2. Scale down if exceeding maxOutputDim
        val largest = max(work.width, work.height)
        if (largest > maxOutputDim) {
            val s = maxOutputDim.toFloat() / largest
            val next = Bitmap.createScaledBitmap(
                work,
                (work.width * s).roundToInt().coerceAtLeast(1),
                (work.height * s).roundToInt().coerceAtLeast(1),
                true,
            )
            if (next !== work && work !== source) work.recycle()
            work = next
        }

        // 3. Rotate 90° steps, flip, straighten, and perspective keystone
        work = applyGeometryTransform(work, state, source)

        // 4. Optional local Color-Key background cutout + replacement
        if (state.backgroundMode != BackgroundMode.ORIGINAL && state.keyTolerance > 0f) {
            work = applyColorKeyCutout(context, work, state)
        }

        // 5. ColorMatrix adjustments + Filter Preset
        work = applyColorAdjustmentsAndFilter(work, state)

        // 6. Pixel-level adjustments (gamma, highlights/shadows/whites/blacks, vibrance, clarity, fade)
        val adj = state.adjustments
        if (needsPixelTonePass(adj) || state.artisticMode != ArtisticMode.NONE) {
            work = applyPixelToneAndArtistic(work, adj, state.artisticMode)
        }

        // 7. Blur / Bokeh / Glow / Sharpness
        if (state.blurMode != BlurMode.NONE && state.blurIntensity > 1f) {
            work = applyBlurEffect(work, state.blurMode, state.blurIntensity, state.bokehFocusRadius)
        }
        if (adj.sharpness > 1f) {
            work = applySharpen(work, adj.sharpness / 100f)
        }
        if (state.glowIntensity > 1f) {
            work = applyGlow(work, state.glowIntensity / 100f)
        }

        // 8. Vignette + Grain
        if (adj.vignette > 1f || adj.grain > 1f) {
            work = applyVignetteAndGrain(work, adj.vignette / 100f, adj.grain / 100f)
        }

        // 9. Rounded corners, border, background color (or transparent for PNG)
        work = applyFrameAndBorder(work, state, preserveAlphaForPng)

        // 10. Overlays: freehand draw/mosaic/blur brush, stickers, text
        if (includeOverlays && (state.drawStrokes.isNotEmpty() || state.stickerLayers.isNotEmpty() || state.textLayers.isNotEmpty())) {
            work = applyOverlays(context, work, state)
        }

        // 11. Final explicit resize if targetWidth/Height set during export
        if (state.targetWidth > 0 && state.targetHeight > 0 && (state.targetWidth != work.width || state.targetHeight != work.height)) {
            val resized = Bitmap.createScaledBitmap(work, state.targetWidth, state.targetHeight, true)
            if (resized !== work) work.recycle()
            work = resized
        }

        work
    }

    private fun applyGeometryTransform(input: Bitmap, state: PhotoEditState, originalRef: Bitmap): Bitmap {
        val rot = (state.rotation90Steps * 90f) + state.straightenDeg
        val needMatrix = rot != 0f || state.flipH || state.flipV || state.perspectiveH != 0f || state.perspectiveV != 0f
        if (!needMatrix) return input

        val w = input.width.toFloat()
        val h = input.height.toFloat()
        val matrix = Matrix()
        matrix.postTranslate(-w / 2f, -h / 2f)
        matrix.postScale(if (state.flipH) -1f else 1f, if (state.flipV) -1f else 1f)
        if (rot != 0f) matrix.postRotate(rot)

        val mappedBounds = RectF(0f, 0f, w, h)
        matrix.postTranslate(w / 2f, h / 2f)
        matrix.mapRect(mappedBounds, RectF(0f, 0f, w, h))

        val outW = mappedBounds.width().roundToInt().coerceIn(16, 4096)
        val outH = mappedBounds.height().roundToInt().coerceIn(16, 4096)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (state.backgroundMode == BackgroundMode.ORIGINAL) {
            canvas.drawColor(state.canvasBgColorArgb.toInt())
        }

        val finalMatrix = Matrix(matrix)
        finalMatrix.postTranslate(-mappedBounds.left, -mappedBounds.top)

        if (state.perspectiveH != 0f || state.perspectiveV != 0f) {
            val pm = Matrix()
            val sx = w * state.perspectiveH * 0.45f
            val sy = h * state.perspectiveV * 0.45f
            val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dst = floatArrayOf(
                max(0f, sx), max(0f, sy),
                w - max(0f, sx), max(0f, -sy),
                w - max(0f, -sx), h - max(0f, -sy),
                max(0f, -sx), h - max(0f, sy),
            )
            pm.setPolyToPoly(src, 0, dst, 0, 4)
            finalMatrix.preConcat(pm)
        }

        canvas.drawBitmap(input, finalMatrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (input !== originalRef) input.recycle()
        return out
    }

    private fun applyColorKeyCutout(context: Context, input: Bitmap, state: PhotoEditState): Bitmap {
        val w = input.width
        val h = input.height
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)

        val keyColor = state.keyColorArgb.toInt()
        val kr = Color.red(keyColor)
        val kg = Color.green(keyColor)
        val kb = Color.blue(keyColor)
        val tol = (state.keyTolerance / 100f) * 260f
        val feather = tol * 0.25f + 8f

        for (i in pixels.indices) {
            val c = pixels[i]
            val dr = Color.red(c) - kr
            val dg = Color.green(c) - kg
            val db = Color.blue(c) - kb
            val dist = sqrt((dr * dr + dg * dg + db * db).toFloat())
            val alpha = when {
                dist < tol - feather -> 0
                dist < tol + feather -> (((dist - (tol - feather)) / (2f * feather)) * 255f).roundToInt().coerceIn(0, 255)
                else -> Color.alpha(c)
            }
            pixels[i] = (alpha shl 24) or (c and 0x00FFFFFF)
        }

        val fg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        fg.setPixels(pixels, 0, w, 0, 0, w, h)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        when (state.backgroundMode) {
            BackgroundMode.SOLID_COLOR -> canvas.drawColor(state.bgSolidColorArgb.toInt())
            BackgroundMode.GRADIENT -> {
                val p = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        state.bgGradientStartArgb.toInt(),
                        state.bgGradientEndArgb.toInt(),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            BackgroundMode.IMAGE -> {
                val bgBmp = if (state.bgImagePath.isNotBlank()) {
                    loadSourceBitmap(context, state.bgImagePath, 0, max(w, h))
                } else null
                if (bgBmp != null) {
                    val dst = Rect(0, 0, w, h)
                    canvas.drawBitmap(bgBmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                    bgBmp.recycle()
                } else {
                    canvas.drawColor(state.bgSolidColorArgb.toInt())
                }
            }
            BackgroundMode.ORIGINAL -> Unit
        }

        val scale = state.imageScale.coerceIn(0.4f, 2.5f)
        canvas.withSave {
            translate(w / 2f + state.imageOffsetX * w, h / 2f + state.imageOffsetY * h)
            scale(scale, scale)
            drawBitmap(fg, -w / 2f, -h / 2f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        fg.recycle()
        input.recycle()
        return out
    }

    fun buildFilterColorMatrix(preset: PhotoFilterPreset, intensity: Float = 1f): ColorMatrix {
        val m = ColorMatrix()
        when (preset) {
            PhotoFilterPreset.ORIGINAL -> Unit
            PhotoFilterPreset.TEAL_ORANGE -> {
                m.set(floatArrayOf(
                    1.18f, 0.04f, -0.06f, 0f, 12f,
                    -0.04f, 1.02f, 0.06f, 0f, 0f,
                    -0.08f, 0.14f, 1.16f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.KODAK_PORTRA -> {
                m.set(floatArrayOf(
                    1.08f, 0.05f, 0f, 0f, 14f,
                    0.02f, 1.03f, 0.02f, 0f, 6f,
                    -0.02f, 0.02f, 0.94f, 0f, 2f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.FUJI_VELVIA -> {
                val sat = ColorMatrix().apply { setSaturation(1.38f) }
                m.postConcat(sat)
                val c = 1.16f
                val t = (-0.5f * c + 0.5f) * 255f
                m.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c * 1.04f, 0f, 0f, t,
                    0f, 0f, c * 1.05f, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )))
            }
            PhotoFilterPreset.NOIR -> {
                val bw = ColorMatrix().apply { setSaturation(0f) }
                m.postConcat(bw)
                val c = 1.45f
                val t = (-0.5f * c + 0.5f) * 255f - 10f
                m.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )))
            }
            PhotoFilterPreset.CLASSIC_BW -> {
                m.setSaturation(0f)
                m.postConcat(ColorMatrix(floatArrayOf(
                    1.12f, 0f, 0f, 0f, -12f,
                    0f, 1.12f, 0f, 0f, -12f,
                    0f, 0f, 1.12f, 0f, -12f,
                    0f, 0f, 0f, 1f, 0f,
                )))
            }
            PhotoFilterPreset.VINTAGE_70S -> {
                m.set(floatArrayOf(
                    0.95f, 0.25f, 0.10f, 0f, 18f,
                    0.12f, 0.88f, 0.08f, 0f, 12f,
                    0.05f, 0.12f, 0.72f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.CYBERPUNK -> {
                m.set(floatArrayOf(
                    1.18f, 0f, 0.18f, 0f, -8f,
                    -0.06f, 0.92f, 0.18f, 0f, 0f,
                    0.14f, 0.10f, 1.32f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.WARM_GOLD -> {
                m.set(floatArrayOf(
                    1.14f, 0.04f, 0f, 0f, 18f,
                    0.02f, 1.05f, 0f, 0f, 8f,
                    0f, 0f, 0.86f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.NORDIC_COOL -> {
                m.set(floatArrayOf(
                    0.88f, 0f, 0.06f, 0f, -6f,
                    0f, 0.98f, 0.06f, 0f, 2f,
                    0.04f, 0.08f, 1.18f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.MATTE_FILM -> {
                m.set(floatArrayOf(
                    0.88f, 0.06f, 0.04f, 0f, 24f,
                    0.03f, 0.89f, 0.04f, 0f, 24f,
                    0.02f, 0.05f, 0.90f, 0f, 28f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
            PhotoFilterPreset.DRAMATIC_HDR -> {
                val c = 1.28f
                val t = (-0.5f * c + 0.5f) * 255f
                m.set(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                ))
                m.postConcat(ColorMatrix().apply { setSaturation(1.14f) })
            }
            PhotoFilterPreset.PORTRAIT_SOFT -> {
                m.set(floatArrayOf(
                    1.05f, 0.04f, 0.02f, 0f, 10f,
                    0.02f, 1.02f, 0.02f, 0f, 8f,
                    0.02f, 0.02f, 0.99f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f,
                ))
            }
        }
        val t = intensity.coerceIn(0f, 1f)
        if (t < 0.999f) {
            val identity = FloatArray(20).apply { this[0] = 1f; this[6] = 1f; this[12] = 1f; this[18] = 1f }
            val arr = m.array
            for (i in arr.indices) arr[i] = identity[i] + (arr[i] - identity[i]) * t
        }
        return m
    }

    fun buildCombinedColorMatrix(
        brightness: Float = 0f,
        contrast: Float = 0f,
        exposure: Float = 0f,
        saturation: Float = 0f,
        temperature: Float = 0f,
        tint: Float = 0f,
        hue: Float = 0f,
        redBal: Float = 0f,
        greenBal: Float = 0f,
        blueBal: Float = 0f,
        preset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
        presetIntensity: Float = 1f,
    ): ColorMatrix {
        val matrix = ColorMatrix()

        // Exposure multiplier
        if (exposure != 0f) {
            val exp = 2f.pow(exposure / 60f)
            matrix.postConcat(ColorMatrix(floatArrayOf(
                exp, 0f, 0f, 0f, 0f,
                0f, exp, 0f, 0f, 0f,
                0f, 0f, exp, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )))
        }

        // Brightness shift
        if (brightness != 0f) {
            val b = brightness * 1.4f
            matrix.postConcat(ColorMatrix(floatArrayOf(
                1f, 0f, 0f, 0f, b,
                0f, 1f, 0f, 0f, b,
                0f, 0f, 1f, 0f, b,
                0f, 0f, 0f, 1f, 0f,
            )))
        }

        // Contrast
        if (contrast != 0f) {
            val c = (1f + contrast / 100f).coerceIn(0.25f, 2.5f)
            val t = (-0.5f * c + 0.5f) * 255f
            matrix.postConcat(ColorMatrix(floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )))
        }

        // Saturation
        if (saturation != 0f) {
            matrix.postConcat(ColorMatrix().apply {
                setSaturation((1f + saturation / 100f).coerceIn(0f, 2.6f))
            })
        }

        // Temperature, Tint & RGB Color Balance
        if (temperature != 0f || tint != 0f || redBal != 0f || greenBal != 0f || blueBal != 0f) {
            val rShift = temperature * 0.48f + redBal * 0.65f
            val gShift = -tint * 0.35f + greenBal * 0.65f
            val bShift = -temperature * 0.48f + tint * 0.25f + blueBal * 0.65f
            matrix.postConcat(ColorMatrix(floatArrayOf(
                1f, 0f, 0f, 0f, rShift,
                0f, 1f, 0f, 0f, gShift,
                0f, 0f, 1f, 0f, bShift,
                0f, 0f, 0f, 1f, 0f,
            )))
        }

        // Hue rotation
        if (hue != 0f) {
            val angle = hue * Math.PI.toFloat() / 180f
            val cosA = cos(angle)
            val sinA = sin(angle)
            val lumR = 0.213f; val lumG = 0.715f; val lumB = 0.072f
            matrix.postConcat(ColorMatrix(floatArrayOf(
                lumR + cosA * (1 - lumR) + sinA * (-lumR),
                lumG + cosA * (-lumG) + sinA * (-lumG),
                lumB + cosA * (-lumB) + sinA * (1 - lumB), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * 0.143f,
                lumG + cosA * (1 - lumG) + sinA * 0.140f,
                lumB + cosA * (-lumB) + sinA * (-0.283f), 0f, 0f,
                lumR + cosA * (-lumR) + sinA * (-(1 - lumR)),
                lumG + cosA * (-lumG) + sinA * lumG,
                lumB + cosA * (1 - lumB) + sinA * lumB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )))
        }

        // Filter preset
        if (preset != PhotoFilterPreset.ORIGINAL) {
            matrix.postConcat(buildFilterColorMatrix(preset, presetIntensity))
        }
        return matrix
    }

    private fun applyColorAdjustmentsAndFilter(input: Bitmap, state: PhotoEditState): Bitmap {
        val adj = state.adjustments
        val matrix = buildCombinedColorMatrix(
            brightness = adj.brightness,
            contrast = adj.contrast,
            exposure = adj.exposure,
            saturation = adj.saturation,
            temperature = adj.temperature,
            tint = adj.tint,
            hue = adj.hue,
            redBal = adj.redBalance,
            greenBal = adj.greenBalance,
            blueBal = adj.blueBalance,
            preset = state.filterPreset,
            presetIntensity = state.filterIntensity / 100f,
        )
        val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
        canvas.drawBitmap(input, 0f, 0f, paint)
        input.recycle()
        return out
    }

    private fun needsPixelTonePass(adj: PhotoAdjustments): Boolean =
        adj.highlights != 0f || adj.shadows != 0f || adj.whites != 0f || adj.blacks != 0f ||
            adj.gamma != 0f || adj.vibrance != 0f || adj.clarity != 0f || adj.fade != 0f

    private fun applyPixelToneAndArtistic(
        input: Bitmap,
        adj: PhotoAdjustments,
        artistic: ArtisticMode,
    ): Bitmap {
        val w = input.width
        val h = input.height
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)

        val gammaExp = (1f - adj.gamma / 160f).coerceIn(0.35f, 2.5f)
        val fadeLift = (adj.fade / 100f) * 48f
        val hi = adj.highlights / 100f
        val sh = adj.shadows / 100f
        val wh = adj.whites / 100f
        val bl = adj.blacks / 100f
        val cl = adj.clarity / 100f
        val vib = adj.vibrance / 100f

        // Precompute luminance LUT for speed
        val lut = IntArray(256) { i ->
            val n = i / 255f
            var v = n.pow(gammaExp)
            // Highlights & shadows smooth masks
            val highlightMask = (v * v).coerceIn(0f, 1f)
            val shadowMask = ((1f - v) * (1f - v)).coerceIn(0f, 1f)
            val midMask = (1f - abs(v - 0.5f) * 2f).coerceIn(0f, 1f)
            v += hi * highlightMask * 0.25f
            v += sh * shadowMask * 0.28f
            v += wh * (v.pow(3f)) * 0.22f
            v += bl * ((1f - v).pow(3f)) * 0.22f
            v += cl * midMask * (v - 0.5f) * 0.45f
            val res = (v * 255f).coerceIn(0f, 255f)
            (fadeLift + res * (1f - fadeLift / 255f)).roundToInt().coerceIn(0, 255)
        }

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            var r = lut[(c shr 16) and 0xFF]
            var g = lut[(c shr 8) and 0xFF]
            var b = lut[c and 0xFF]

            // Vibrance boosts muted colors more than already-saturated ones
            if (vib != 0f) {
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC
                val boost = 1f + vib * (1f - sat) * 0.9f
                val avg = (r + g + b) / 3f
                r = (avg + (r - avg) * boost).roundToInt().coerceIn(0, 255)
                g = (avg + (g - avg) * boost).roundToInt().coerceIn(0, 255)
                b = (avg + (b - avg) * boost).roundToInt().coerceIn(0, 255)
            }

            when (artistic) {
                ArtisticMode.POSTERIZE -> {
                    val step = 51
                    r = (r / step) * step
                    g = (g / step) * step
                    b = (b / step) * step
                }
                ArtisticMode.SOLARIZE -> {
                    if (r > 128) r = 255 - r
                    if (g > 128) g = 255 - g
                    if (b > 128) b = 255 - b
                }
                ArtisticMode.SKETCH -> {
                    val lum = (r * 0.299f + g * 0.587f + b * 0.114f).roundToInt()
                    val v = if (lum > 140) 248 else if (lum > 95) 168 else 32
                    r = v; g = v; b = v
                }
                ArtisticMode.NONE -> Unit
            }

            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        input.recycle()
        return out
    }

    private fun applyBlurEffect(input: Bitmap, mode: BlurMode, intensity: Float, focusRadius: Float): Bitmap {
        val radius = ((intensity / 100f) * 18f).roundToInt().coerceIn(1, 20)
        return when (mode) {
            BlurMode.NONE -> input
            BlurMode.GAUSSIAN -> {
                val blurred = fastDownscaleBlur(input, radius)
                input.recycle()
                blurred
            }
            BlurMode.MOTION -> {
                val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val taps = 6
                val spread = radius * 1.8f
                val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (255f / (taps + 1)).roundToInt() }
                canvas.drawBitmap(input, 0f, 0f, null)
                for (i in 1..taps) {
                    val dx = (i.toFloat() / taps) * spread
                    canvas.drawBitmap(input, dx, 0f, paint)
                    canvas.drawBitmap(input, -dx, 0f, paint)
                }
                input.recycle()
                out
            }
            BlurMode.BACKGROUND_BOKEH -> {
                val blurred = fastDownscaleBlur(input, radius)
                val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                canvas.drawBitmap(blurred, 0f, 0f, null)

                val sharpLayer = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
                val sc = Canvas(sharpLayer)
                sc.drawBitmap(input, 0f, 0f, null)
                val r = max(input.width, input.height) * focusRadius.coerceIn(0.18f, 0.7f)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = RadialGradient(
                        input.width / 2f, input.height / 2f, r,
                        intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                sc.drawRect(0f, 0f, input.width.toFloat(), input.height.toFloat(), maskPaint)
                canvas.drawBitmap(sharpLayer, 0f, 0f, null)
                sharpLayer.recycle()
                blurred.recycle()
                input.recycle()
                out
            }
        }
    }

    private fun fastDownscaleBlur(src: Bitmap, radius: Int): Bitmap {
        val factor = (1f + radius * 0.65f).coerceIn(1.5f, 14f)
        val dw = (src.width / factor).roundToInt().coerceAtLeast(16)
        val dh = (src.height / factor).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(src, dw, dh, true)
        val up = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        if (small !== up) small.recycle()
        return up
    }

    private fun applySharpen(input: Bitmap, strength: Float): Bitmap {
        val blurred = fastDownscaleBlur(input, 2)
        val w = input.width
        val h = input.height
        val srcPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        input.getPixels(srcPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
        blurred.recycle()
        val k = strength * 1.4f
        for (i in srcPx.indices) {
            val s = srcPx[i]; val bl = blurPx[i]
            val a = (s ushr 24) and 0xFF
            val sr = (s shr 16) and 0xFF; val sg = (s shr 8) and 0xFF; val sb = s and 0xFF
            val br = (bl shr 16) and 0xFF; val bg = (bl shr 8) and 0xFF; val bb = bl and 0xFF
            val r = (sr + (sr - br) * k).roundToInt().coerceIn(0, 255)
            val g = (sg + (sg - bg) * k).roundToInt().coerceIn(0, 255)
            val b = (sb + (sb - bb) * k).roundToInt().coerceIn(0, 255)
            srcPx[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPx, 0, w, 0, 0, w, h)
        input.recycle()
        return out
    }

    private fun applyGlow(input: Bitmap, strength: Float): Bitmap {
        val blurred = fastDownscaleBlur(input, 10)
        val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(input, 0f, 0f, null)
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (strength * 145f).roundToInt().coerceIn(0, 180)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        canvas.drawBitmap(blurred, 0f, 0f, p)
        blurred.recycle()
        input.recycle()
        return out
    }

    private fun applyVignetteAndGrain(input: Bitmap, vignette: Float, grain: Float): Bitmap {
        val out = input.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()

        if (vignette > 0.01f) {
            val r = max(w, h) * 0.78f
            val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f, h / 2f, r,
                    intArrayOf(Color.TRANSPARENT, Color.argb((vignette * 195).roundToInt().coerceIn(0, 220), 0, 0, 0)),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w, h, vp)
        }

        if (grain > 0.01f) {
            val pixels = IntArray(out.width * out.height)
            out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
            val rng = Random(42)
            val amp = (grain * 42f).roundToInt()
            for (i in pixels.indices) {
                val c = pixels[i]
                val n = rng.nextInt(-amp, amp + 1)
                val a = (c ushr 24) and 0xFF
                val r = (((c shr 16) and 0xFF) + n).coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) + n).coerceIn(0, 255)
                val b = ((c and 0xFF) + n).coerceIn(0, 255)
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        }

        input.recycle()
        return out
    }

    private fun applyFrameAndBorder(input: Bitmap, state: PhotoEditState, preserveAlpha: Boolean): Bitmap {
        val borderPx = ((state.borderWidthDp / 360f) * min(input.width, input.height)).roundToInt()
        val cornerPx = state.cornerRadiusFraction * min(input.width, input.height)
        if (borderPx <= 0 && cornerPx <= 0.5f) return input

        val outW = input.width + borderPx * 2
        val outH = input.height + borderPx * 2
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (!preserveAlpha) {
            canvas.drawColor(state.borderColorArgb.toInt())
        } else if (borderPx > 0) {
            canvas.drawRoundRect(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                cornerPx + borderPx, cornerPx + borderPx,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = state.borderColorArgb.toInt() },
            )
        }

        val clipPath = Path().apply {
            addRoundRect(
                RectF(borderPx.toFloat(), borderPx.toFloat(), (outW - borderPx).toFloat(), (outH - borderPx).toFloat()),
                cornerPx, cornerPx, Path.Direction.CW,
            )
        }
        canvas.withSave {
            clipPath(clipPath)
            drawBitmap(input, borderPx.toFloat(), borderPx.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        input.recycle()
        return out
    }

    private fun applyOverlays(context: Context, input: Bitmap, state: PhotoEditState): Bitmap {
        val out = input.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = min(w, h)
        val canvas = Canvas(out)

        // 1. Freehand draw strokes (brush/eraser on dedicated layer + blur/mosaic direct stamp)
        if (state.drawStrokes.isNotEmpty()) {
            val drawLayer = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            val dc = Canvas(drawLayer)
            val blurredCache by lazy { fastDownscaleBlur(input, 12) }
            val mosaicCache by lazy {
                val mw = (out.width / 22).coerceAtLeast(8)
                val mh = (out.height / 22).coerceAtLeast(8)
                val tiny = Bitmap.createScaledBitmap(input, mw, mh, false)
                Bitmap.createScaledBitmap(tiny, out.width, out.height, false).also { tiny.recycle() }
            }

            state.drawStrokes.forEach { stroke ->
                if (stroke.points.isEmpty()) return@forEach
                val pxSize = (stroke.sizeFraction * minDim).coerceAtLeast(4f)
                val path = Path().apply {
                    moveTo(stroke.points.first().x * w, stroke.points.first().y * h)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        lineTo(pt.x * w, pt.y * h)
                    }
                }
                when (stroke.mode) {
                    BrushMode.BRUSH -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = stroke.colorArgb.toInt()
                            alpha = (stroke.opacity * 255).roundToInt().coerceIn(0, 255)
                            style = Paint.Style.STROKE
                            strokeWidth = pxSize
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                        dc.drawPath(path, p)
                    }
                    BrushMode.ERASER -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = pxSize
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                        }
                        dc.drawPath(path, p)
                    }
                    BrushMode.BLUR, BrushMode.MOSAIC -> {
                        val stamp = if (stroke.mode == BrushMode.BLUR) blurredCache else mosaicCache
                        val mask = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
                        val mc = Canvas(mask)
                        val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = pxSize * 1.4f
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            color = Color.WHITE
                        }
                        mc.drawPath(path, mp)
                        val patch = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
                        val pc = Canvas(patch)
                        pc.drawBitmap(stamp, 0f, 0f, null)
                        pc.drawBitmap(mask, 0f, 0f, Paint().apply {
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                        })
                        canvas.drawBitmap(patch, 0f, 0f, null)
                        mask.recycle()
                        patch.recycle()
                    }
                }
            }
            canvas.drawBitmap(drawLayer, 0f, 0f, null)
            drawLayer.recycle()
            if (state.drawStrokes.any { it.mode == BrushMode.BLUR }) blurredCache.recycle()
            if (state.drawStrokes.any { it.mode == BrushMode.MOSAIC }) mosaicCache.recycle()
        }

        // 2. Sticker / Shape / Custom PNG Layers
        state.stickerLayers.forEach { layer ->
            drawStickerLayer(context, canvas, layer, w, h, minDim)
        }

        // 3. Text Overlay Layers
        state.textLayers.forEach { layer ->
            drawTextLayer(context, canvas, layer, w, h, minDim)
        }

        input.recycle()
        return out
    }

    private fun drawStickerLayer(
        context: Context,
        canvas: Canvas,
        layer: StickerOverlayLayer,
        w: Float,
        h: Float,
        minDim: Float,
    ) {
        val cx = layer.xFraction * w
        val cy = layer.yFraction * h
        val baseSize = minDim * 0.16f * layer.scale.coerceIn(0.2f, 4f)
        canvas.withSave {
            translate(cx, cy)
            rotate(layer.rotationDeg)
            val alphaInt = (layer.opacity * 255).roundToInt().coerceIn(0, 255)
            when (layer.kind) {
                "EMOJI" -> {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = baseSize
                        textAlign = Paint.Align.CENTER
                        alpha = alphaInt
                    }
                    val fm = tp.fontMetrics
                    drawText(layer.emoji, 0f, -(fm.ascent + fm.descent) / 2f, tp)
                }
                "IMAGE" -> {
                    val bmp = if (layer.imagePath.isNotBlank()) {
                        loadSourceBitmap(context, layer.imagePath, 0, 512)
                    } else null
                    if (bmp != null) {
                        val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                        val rw = baseSize * 1.4f
                        val rh = rw / ratio
                        val rect = RectF(-rw / 2f, -rh / 2f, rw / 2f, rh / 2f)
                        drawBitmap(bmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt })
                        bmp.recycle()
                    }
                }
                else -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = layer.colorArgb.toInt()
                        alpha = alphaInt
                        style = Paint.Style.FILL
                        strokeWidth = (baseSize * 0.12f).coerceAtLeast(4f)
                        strokeCap = Paint.Cap.ROUND
                    }
                    val half = baseSize / 2f
                    when (layer.shapeType) {
                        StickerShapeType.CIRCLE -> drawCircle(0f, 0f, half, p)
                        StickerShapeType.ROUNDED_RECT -> drawRoundRect(RectF(-half * 1.2f, -half * 0.75f, half * 1.2f, half * 0.75f), half * 0.28f, half * 0.28f, p)
                        StickerShapeType.TRIANGLE -> {
                            val path = Path().apply {
                                moveTo(0f, -half); lineTo(half, half); lineTo(-half, half); close()
                            }
                            drawPath(path, p)
                        }
                        StickerShapeType.STAR -> drawPath(buildStarPath(half, half * 0.45f, 5), p)
                        StickerShapeType.HEART -> {
                            val path = Path().apply {
                                moveTo(0f, half * 0.8f)
                                cubicTo(-half * 1.2f, half * 0.1f, -half * 1.1f, -half * 0.9f, 0f, -half * 0.35f)
                                cubicTo(half * 1.1f, -half * 0.9f, half * 1.2f, half * 0.1f, 0f, half * 0.8f)
                                close()
                            }
                            drawPath(path, p)
                        }
                        StickerShapeType.ARROW -> {
                            p.style = Paint.Style.STROKE
                            drawLine(-half, 0f, half * 0.8f, 0f, p)
                            drawLine(half * 0.2f, -half * 0.55f, half * 0.85f, 0f, p)
                            drawLine(half * 0.2f, half * 0.55f, half * 0.85f, 0f, p)
                        }
                        StickerShapeType.LINE -> {
                            p.style = Paint.Style.STROKE
                            drawLine(-half * 1.3f, 0f, half * 1.3f, 0f, p)
                        }
                        StickerShapeType.BADGE -> {
                            drawPath(buildStarPath(half, half * 0.8f, 10), p)
                        }
                    }
                }
            }
        }
    }

    private fun buildStarPath(outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val total = points * 2
        for (i in 0 until total) {
            val angle = -Math.PI / 2 + (Math.PI * i / points)
            val r = if (i % 2 == 0) outerR else innerR
            val x = (cos(angle) * r).toFloat()
            val y = (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun resolveTypeface(context: Context, font: TextFontOption, bold: Boolean, italic: Boolean): Typeface {
        val base = when (font) {
            TextFontOption.SPACE_GROTESK -> ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.SANS_SERIF
            TextFontOption.PLUS_JAKARTA -> ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
            TextFontOption.JETBRAINS_MONO -> ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
            TextFontOption.SERIF -> Typeface.SERIF
            TextFontOption.CURSIVE -> Typeface.create("cursive", Typeface.NORMAL)
        }
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, style)
    }

    private fun drawTextLayer(
        context: Context,
        canvas: Canvas,
        layer: TextOverlayLayer,
        w: Float,
        h: Float,
        minDim: Float,
    ) {
        val cx = layer.xFraction * w
        val cy = layer.yFraction * h
        val textPx = (layer.sizeSp / 360f) * minDim * 1.15f
        val alphaInt = (layer.opacity * 255).roundToInt().coerceIn(0, 255)
        val typeface = resolveTypeface(context, layer.font, layer.isBold, layer.isItalic)
        val lines = layer.text.split("\n")
        val align = when (layer.align) {
            TextAlignMode.LEFT -> Paint.Align.LEFT
            TextAlignMode.CENTER -> Paint.Align.CENTER
            TextAlignMode.RIGHT -> Paint.Align.RIGHT
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = textPx
            color = layer.colorArgb.toInt()
            alpha = alphaInt
            textAlign = align
            if (layer.hasShadow) {
                setShadowLayer(textPx * 0.22f, 0f, textPx * 0.08f, Color.argb((alphaInt * 0.72f).roundToInt(), 0, 0, 0))
            }
        }

        val maxLineW = lines.maxOfOrNull { fillPaint.measureText(it) } ?: 0f
        val lineHeight = textPx * 1.24f
        val totalH = lines.size * lineHeight

        canvas.withSave {
            translate(cx, cy)
            rotate(layer.rotationDeg)

            if (layer.bgOpacity > 0.02f) {
                val padX = textPx * 0.42f
                val padY = textPx * 0.22f
                val left = when (layer.align) {
                    TextAlignMode.LEFT -> -padX
                    TextAlignMode.CENTER -> -maxLineW / 2f - padX
                    TextAlignMode.RIGHT -> -maxLineW - padX
                }
                val bgRect = RectF(left, -totalH / 2f - padY, left + maxLineW + padX * 2f, totalH / 2f + padY)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = layer.bgColorArgb.toInt()
                    alpha = (layer.bgOpacity * layer.opacity * 255).roundToInt().coerceIn(0, 255)
                }
                drawRoundRect(bgRect, textPx * 0.28f, textPx * 0.28f, bgPaint)
            }

            val startY = -totalH / 2f + lineHeight * 0.78f
            lines.forEachIndexed { idx, line ->
                val y = startY + idx * lineHeight
                if (layer.hasOutline) {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.typeface = typeface
                        textSize = textPx
                        color = layer.outlineColorArgb.toInt()
                        alpha = alphaInt
                        textAlign = align
                        style = Paint.Style.STROKE
                        strokeWidth = (textPx * 0.12f).coerceAtLeast(2f)
                        strokeJoin = Paint.Join.ROUND
                    }
                    drawText(line, 0f, y, strokePaint)
                }
                drawText(line, 0f, y, fillPaint)
            }
        }
    }

    /** Export rendered Bitmap directly to MediaStore Pictures/ChromaCut AND internal share cache. */
    suspend fun exportToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: PhotoExportFormat,
        quality: Int,
    ): Result<Pair<String, Uri>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ChromaCut_${System.currentTimeMillis()}" }
            val fullName = "${safeName}_${System.currentTimeMillis() % 100000}.${format.extension}"

            val compressFmt = when (format) {
                PhotoExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                PhotoExportFormat.PNG -> Bitmap.CompressFormat.PNG
                PhotoExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (quality >= 99) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }

            val outBitmap = if (format == PhotoExportFormat.JPEG) {
                // Ensure no black alpha artifacts when saving JPEG
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { flat ->
                    val c = Canvas(flat)
                    c.drawColor(Color.WHITE)
                    c.drawBitmap(bitmap, 0f, 0f, null)
                }
            } else bitmap

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fullName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ChromaCut")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore entry.")

            context.contentResolver.openOutputStream(uri)?.use { os ->
                outBitmap.compress(compressFmt, quality.coerceIn(10, 100), os)
            } ?: error("Could not write image file.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            }

            // Also save a copy in internal exports for quick preview
            val exportFile = File(context.filesDir, "exports/$fullName").apply { parentFile?.mkdirs() }
            FileOutputStream(exportFile).use { fos ->
                outBitmap.compress(compressFmt, quality.coerceIn(10, 100), fos)
            }

            if (outBitmap !== bitmap) outBitmap.recycle()
            exportFile.absolutePath to uri
        }
    }
}
