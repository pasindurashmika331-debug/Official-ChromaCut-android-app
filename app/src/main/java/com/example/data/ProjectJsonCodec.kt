package com.example.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Android org.json serializer/deserializer for non-destructive project states
 * plus an SRT subtitle importer/parser.
 */
object ProjectJsonCodec {

    // --- PhotoEditState ---

    fun encodePhotoState(state: PhotoEditState): String {
        val adj = state.adjustments
        return JSONObject().apply {
            put("sourcePath", state.sourcePath)
            put("sourceResId", state.sourceResId)
            put("cropLeft", state.cropLeft.toDouble())
            put("cropTop", state.cropTop.toDouble())
            put("cropRight", state.cropRight.toDouble())
            put("cropBottom", state.cropBottom.toDouble())
            put("aspectPreset", state.aspectPreset.name)
            put("rotation90Steps", state.rotation90Steps)
            put("straightenDeg", state.straightenDeg.toDouble())
            put("flipH", state.flipH)
            put("flipV", state.flipV)
            put("perspectiveH", state.perspectiveH.toDouble())
            put("perspectiveV", state.perspectiveV.toDouble())
            put("borderWidthDp", state.borderWidthDp.toDouble())
            put("borderColorArgb", state.borderColorArgb)
            put("cornerRadiusFraction", state.cornerRadiusFraction.toDouble())
            put("canvasBgColorArgb", state.canvasBgColorArgb)
            put("imageScale", state.imageScale.toDouble())
            put("imageOffsetX", state.imageOffsetX.toDouble())
            put("imageOffsetY", state.imageOffsetY.toDouble())
            put("filterPreset", state.filterPreset.name)
            put("filterIntensity", state.filterIntensity.toDouble())
            put("blurMode", state.blurMode.name)
            put("blurIntensity", state.blurIntensity.toDouble())
            put("bokehFocusRadius", state.bokehFocusRadius.toDouble())
            put("glowIntensity", state.glowIntensity.toDouble())
            put("artisticMode", state.artisticMode.name)
            put("backgroundMode", state.backgroundMode.name)
            put("keyColorArgb", state.keyColorArgb)
            put("keyTolerance", state.keyTolerance.toDouble())
            put("bgSolidColorArgb", state.bgSolidColorArgb)
            put("bgGradientStartArgb", state.bgGradientStartArgb)
            put("bgGradientEndArgb", state.bgGradientEndArgb)
            put("bgImagePath", state.bgImagePath)
            put("targetWidth", state.targetWidth)
            put("targetHeight", state.targetHeight)
            put("adjustments", JSONObject().apply {
                put("brightness", adj.brightness.toDouble())
                put("contrast", adj.contrast.toDouble())
                put("exposure", adj.exposure.toDouble())
                put("saturation", adj.saturation.toDouble())
                put("vibrance", adj.vibrance.toDouble())
                put("temperature", adj.temperature.toDouble())
                put("tint", adj.tint.toDouble())
                put("highlights", adj.highlights.toDouble())
                put("shadows", adj.shadows.toDouble())
                put("whites", adj.whites.toDouble())
                put("blacks", adj.blacks.toDouble())
                put("sharpness", adj.sharpness.toDouble())
                put("clarity", adj.clarity.toDouble())
                put("fade", adj.fade.toDouble())
                put("vignette", adj.vignette.toDouble())
                put("grain", adj.grain.toDouble())
                put("gamma", adj.gamma.toDouble())
                put("hue", adj.hue.toDouble())
                put("redBalance", adj.redBalance.toDouble())
                put("greenBalance", adj.greenBalance.toDouble())
                put("blueBalance", adj.blueBalance.toDouble())
            })
            put("textLayers", JSONArray().apply {
                state.textLayers.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("text", t.text)
                        put("font", t.font.name)
                        put("sizeSp", t.sizeSp.toDouble())
                        put("colorArgb", t.colorArgb)
                        put("isBold", t.isBold)
                        put("isItalic", t.isItalic)
                        put("align", t.align.name)
                        put("hasShadow", t.hasShadow)
                        put("hasOutline", t.hasOutline)
                        put("outlineColorArgb", t.outlineColorArgb)
                        put("bgColorArgb", t.bgColorArgb)
                        put("bgOpacity", t.bgOpacity.toDouble())
                        put("xFraction", t.xFraction.toDouble())
                        put("yFraction", t.yFraction.toDouble())
                        put("rotationDeg", t.rotationDeg.toDouble())
                        put("opacity", t.opacity.toDouble())
                    })
                }
            })
            put("stickerLayers", JSONArray().apply {
                state.stickerLayers.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("kind", s.kind)
                        put("emoji", s.emoji)
                        put("shapeType", s.shapeType.name)
                        put("imagePath", s.imagePath)
                        put("colorArgb", s.colorArgb)
                        put("xFraction", s.xFraction.toDouble())
                        put("yFraction", s.yFraction.toDouble())
                        put("scale", s.scale.toDouble())
                        put("rotationDeg", s.rotationDeg.toDouble())
                        put("opacity", s.opacity.toDouble())
                    })
                }
            })
            put("drawStrokes", JSONArray().apply {
                state.drawStrokes.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("mode", d.mode.name)
                        put("colorArgb", d.colorArgb)
                        put("sizeFraction", d.sizeFraction.toDouble())
                        put("opacity", d.opacity.toDouble())
                        put("points", JSONArray().apply {
                            d.points.forEach { pt ->
                                put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()))
                            }
                        })
                    })
                }
            })
        }.toString()
    }

    fun decodePhotoState(jsonStr: String): PhotoEditState = runCatching {
        val j = JSONObject(jsonStr)
        val a = j.optJSONObject("adjustments")
        val adj = if (a != null) {
            PhotoAdjustments(
                brightness = a.optDouble("brightness", 0.0).toFloat(),
                contrast = a.optDouble("contrast", 0.0).toFloat(),
                exposure = a.optDouble("exposure", 0.0).toFloat(),
                saturation = a.optDouble("saturation", 0.0).toFloat(),
                vibrance = a.optDouble("vibrance", 0.0).toFloat(),
                temperature = a.optDouble("temperature", 0.0).toFloat(),
                tint = a.optDouble("tint", 0.0).toFloat(),
                highlights = a.optDouble("highlights", 0.0).toFloat(),
                shadows = a.optDouble("shadows", 0.0).toFloat(),
                whites = a.optDouble("whites", 0.0).toFloat(),
                blacks = a.optDouble("blacks", 0.0).toFloat(),
                sharpness = a.optDouble("sharpness", 0.0).toFloat(),
                clarity = a.optDouble("clarity", 0.0).toFloat(),
                fade = a.optDouble("fade", 0.0).toFloat(),
                vignette = a.optDouble("vignette", 0.0).toFloat(),
                grain = a.optDouble("grain", 0.0).toFloat(),
                gamma = a.optDouble("gamma", 0.0).toFloat(),
                hue = a.optDouble("hue", 0.0).toFloat(),
                redBalance = a.optDouble("redBalance", 0.0).toFloat(),
                greenBalance = a.optDouble("greenBalance", 0.0).toFloat(),
                blueBalance = a.optDouble("blueBalance", 0.0).toFloat(),
            )
        } else PhotoAdjustments()

        val textArr = j.optJSONArray("textLayers")
        val textLayers = buildList {
            if (textArr != null) {
                for (i in 0 until textArr.length()) {
                    val t = textArr.getJSONObject(i)
                    add(
                        TextOverlayLayer(
                            id = t.optString("id"),
                            text = t.optString("text", "Text"),
                            font = enumOrDefault(t.optString("font"), TextFontOption.SPACE_GROTESK),
                            sizeSp = t.optDouble("sizeSp", 30.0).toFloat(),
                            colorArgb = t.optLong("colorArgb", 0xFFFFFFFF),
                            isBold = t.optBoolean("isBold", true),
                            isItalic = t.optBoolean("isItalic", false),
                            align = enumOrDefault(t.optString("align"), TextAlignMode.CENTER),
                            hasShadow = t.optBoolean("hasShadow", true),
                            hasOutline = t.optBoolean("hasOutline", false),
                            outlineColorArgb = t.optLong("outlineColorArgb", 0xFF000000),
                            bgColorArgb = t.optLong("bgColorArgb", 0x00000000),
                            bgOpacity = t.optDouble("bgOpacity", 0.0).toFloat(),
                            xFraction = t.optDouble("xFraction", 0.5).toFloat(),
                            yFraction = t.optDouble("yFraction", 0.5).toFloat(),
                            rotationDeg = t.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = t.optDouble("opacity", 1.0).toFloat(),
                        )
                    )
                }
            }
        }

        val stickerArr = j.optJSONArray("stickerLayers")
        val stickerLayers = buildList {
            if (stickerArr != null) {
                for (i in 0 until stickerArr.length()) {
                    val s = stickerArr.getJSONObject(i)
                    add(
                        StickerOverlayLayer(
                            id = s.optString("id"),
                            kind = s.optString("kind", "EMOJI"),
                            emoji = s.optString("emoji", "✨"),
                            shapeType = enumOrDefault(s.optString("shapeType"), StickerShapeType.STAR),
                            imagePath = s.optString("imagePath", ""),
                            colorArgb = s.optLong("colorArgb", 0xFFFF8F42),
                            xFraction = s.optDouble("xFraction", 0.5).toFloat(),
                            yFraction = s.optDouble("yFraction", 0.5).toFloat(),
                            scale = s.optDouble("scale", 1.0).toFloat(),
                            rotationDeg = s.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = s.optDouble("opacity", 1.0).toFloat(),
                        )
                    )
                }
            }
        }

        val strokesArr = j.optJSONArray("drawStrokes")
        val drawStrokes = buildList {
            if (strokesArr != null) {
                for (i in 0 until strokesArr.length()) {
                    val d = strokesArr.getJSONObject(i)
                    val ptsArr = d.optJSONArray("points")
                    val pts = buildList {
                        if (ptsArr != null) {
                            for (p in 0 until ptsArr.length()) {
                                val pair = ptsArr.getJSONArray(p)
                                add(StrokePoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat()))
                            }
                        }
                    }
                    add(
                        DrawStroke(
                            id = d.optString("id"),
                            mode = enumOrDefault(d.optString("mode"), BrushMode.BRUSH),
                            colorArgb = d.optLong("colorArgb", 0xFFFF8F42),
                            sizeFraction = d.optDouble("sizeFraction", 0.018).toFloat(),
                            opacity = d.optDouble("opacity", 1.0).toFloat(),
                            points = pts,
                        )
                    )
                }
            }
        }

        PhotoEditState(
            sourcePath = j.optString("sourcePath", ""),
            sourceResId = j.optInt("sourceResId", 0),
            cropLeft = j.optDouble("cropLeft", 0.0).toFloat(),
            cropTop = j.optDouble("cropTop", 0.0).toFloat(),
            cropRight = j.optDouble("cropRight", 1.0).toFloat(),
            cropBottom = j.optDouble("cropBottom", 1.0).toFloat(),
            aspectPreset = enumOrDefault(j.optString("aspectPreset"), AspectRatioPreset.FREE),
            rotation90Steps = j.optInt("rotation90Steps", 0),
            straightenDeg = j.optDouble("straightenDeg", 0.0).toFloat(),
            flipH = j.optBoolean("flipH", false),
            flipV = j.optBoolean("flipV", false),
            perspectiveH = j.optDouble("perspectiveH", 0.0).toFloat(),
            perspectiveV = j.optDouble("perspectiveV", 0.0).toFloat(),
            borderWidthDp = j.optDouble("borderWidthDp", 0.0).toFloat(),
            borderColorArgb = j.optLong("borderColorArgb", 0xFFFFFFFF),
            cornerRadiusFraction = j.optDouble("cornerRadiusFraction", 0.0).toFloat(),
            canvasBgColorArgb = j.optLong("canvasBgColorArgb", 0xFF0A0B0E),
            imageScale = j.optDouble("imageScale", 1.0).toFloat(),
            imageOffsetX = j.optDouble("imageOffsetX", 0.0).toFloat(),
            imageOffsetY = j.optDouble("imageOffsetY", 0.0).toFloat(),
            adjustments = adj,
            filterPreset = enumOrDefault(j.optString("filterPreset"), PhotoFilterPreset.ORIGINAL),
            filterIntensity = j.optDouble("filterIntensity", 100.0).toFloat(),
            blurMode = enumOrDefault(j.optString("blurMode"), BlurMode.NONE),
            blurIntensity = j.optDouble("blurIntensity", 0.0).toFloat(),
            bokehFocusRadius = j.optDouble("bokehFocusRadius", 0.35).toFloat(),
            glowIntensity = j.optDouble("glowIntensity", 0.0).toFloat(),
            artisticMode = enumOrDefault(j.optString("artisticMode"), ArtisticMode.NONE),
            backgroundMode = enumOrDefault(j.optString("backgroundMode"), BackgroundMode.ORIGINAL),
            keyColorArgb = j.optLong("keyColorArgb", 0xFF1A202C),
            keyTolerance = j.optDouble("keyTolerance", 0.0).toFloat(),
            bgSolidColorArgb = j.optLong("bgSolidColorArgb", 0xFF131824),
            bgGradientStartArgb = j.optLong("bgGradientStartArgb", 0xFFFF8F42),
            bgGradientEndArgb = j.optLong("bgGradientEndArgb", 0xFF13151B),
            bgImagePath = j.optString("bgImagePath", ""),
            textLayers = textLayers,
            stickerLayers = stickerLayers,
            drawStrokes = drawStrokes,
            targetWidth = j.optInt("targetWidth", 0),
            targetHeight = j.optInt("targetHeight", 0),
        )
    }.getOrDefault(PhotoEditState())

    // --- VideoEditState ---

    fun encodeVideoState(state: VideoEditState): String = JSONObject().apply {
        put("aspectRatio", state.aspectRatio.name)
        put("canvasStyle", state.canvasStyle.name)
        put("canvasColorArgb", state.canvasColorArgb)
        put("canvasGradientStartArgb", state.canvasGradientStartArgb)
        put("canvasGradientEndArgb", state.canvasGradientEndArgb)
        put("muteOriginalAudio", state.muteOriginalAudio)
        put("stabilizationPreview", state.stabilizationPreview)
        put("snapEnabled", state.snapEnabled)
        put("videoTrackVisible", state.videoTrackVisible)
        put("videoTrackLocked", state.videoTrackLocked)
        put("overlayTrackVisible", state.overlayTrackVisible)
        put("overlayTrackLocked", state.overlayTrackLocked)
        put("textTrackVisible", state.textTrackVisible)
        put("textTrackLocked", state.textTrackLocked)
        put("captionTrackVisible", state.captionTrackVisible)
        put("captionTrackLocked", state.captionTrackLocked)
        put("audioTrackMuted", state.audioTrackMuted)
        put("audioTrackLocked", state.audioTrackLocked)
        put("favoriteFilters", JSONArray().apply { state.favoriteFilters.forEach { put(it) } })
        put("quickEditMode", state.quickEditMode)
        put("beforeAfterCompare", state.beforeAfterCompare)
        put("clips", JSONArray().apply {
            state.clips.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("path", c.path)
                    put("title", c.title)
                    put("sourceDurationMs", c.sourceDurationMs)
                    put("trimStartMs", c.trimStartMs)
                    put("trimEndMs", c.trimEndMs)
                    put("speed", c.speed.toDouble())
                    put("speedCurvePreset", c.speedCurvePreset.name)
                    put("speedCurvePoints", JSONArray().apply { c.speedCurvePoints.forEach { put(it.toDouble()) } })
                    put("volume", c.volume.toDouble())
                    put("isMuted", c.isMuted)
                    put("fadeInMs", c.fadeInMs)
                    put("fadeOutMs", c.fadeOutMs)
                    put("isReversed", c.isReversed)
                    put("isFreezeFrame", c.isFreezeFrame)
                    put("rotationDeg", c.rotationDeg)
                    put("flipH", c.flipH)
                    put("flipV", c.flipV)
                    put("fitMode", c.fitMode.name)
                    put("posX", c.posX.toDouble())
                    put("posY", c.posY.toDouble())
                    put("zoomScale", c.zoomScale.toDouble())
                    put("cropMarginH", c.cropMarginH.toDouble())
                    put("cropMarginV", c.cropMarginV.toDouble())
                    put("cropPreset", c.cropPreset.name)
                    put("transitionAfter", c.transitionAfter.name)
                    put("transitionDurationMs", c.transitionDurationMs)
                    put("effect", c.effect.name)
                    put("effectIntensity", c.effectIntensity.toDouble())
                    put("effectStartFraction", c.effectStartFraction.toDouble())
                    put("effectEndFraction", c.effectEndFraction.toDouble())
                    put("filterPreset", c.filterPreset.name)
                    put("filterIntensity", c.filterIntensity.toDouble())
                    put("brightness", c.brightness.toDouble())
                    put("contrast", c.contrast.toDouble())
                    put("saturation", c.saturation.toDouble())
                    put("exposure", c.exposure.toDouble())
                    put("temperature", c.temperature.toDouble())
                    put("tint", c.tint.toDouble())
                    put("highlights", c.highlights.toDouble())
                    put("shadows", c.shadows.toDouble())
                    put("whites", c.whites.toDouble())
                    put("blacks", c.blacks.toDouble())
                    put("sharpness", c.sharpness.toDouble())
                    put("clarity", c.clarity.toDouble())
                    put("vibrance", c.vibrance.toDouble())
                    put("hue", c.hue.toDouble())
                    put("gamma", c.gamma.toDouble())
                    put("fade", c.fade.toDouble())
                    put("vignette", c.vignette.toDouble())
                    put("grain", c.grain.toDouble())
                    put("opacity", c.opacity.toDouble())
                    put("blendMode", c.blendMode.name)
                    put("mask", JSONObject().apply {
                        put("type", c.mask.type.name)
                        put("centerX", c.mask.centerX.toDouble())
                        put("centerY", c.mask.centerY.toDouble())
                        put("width", c.mask.width.toDouble())
                        put("height", c.mask.height.toDouble())
                        put("rotationDeg", c.mask.rotationDeg.toDouble())
                        put("feather", c.mask.feather.toDouble())
                        put("opacity", c.mask.opacity.toDouble())
                        put("inverted", c.mask.inverted)
                    })
                    put("chromaKey", JSONObject().apply {
                        put("enabled", c.chromaKey.enabled)
                        put("keyColorArgb", c.chromaKey.keyColorArgb)
                        put("intensity", c.chromaKey.intensity.toDouble())
                        put("edgeFeather", c.chromaKey.edgeFeather.toDouble())
                        put("replacementColorArgb", c.chromaKey.replacementColorArgb)
                    })
                    put("keyframes", JSONArray().apply {
                        c.keyframes.forEach { k ->
                            put(JSONObject().apply {
                                put("id", k.id)
                                put("timeFraction", k.timeFraction.toDouble())
                                put("posX", k.posX.toDouble())
                                put("posY", k.posY.toDouble())
                                put("scale", k.scale.toDouble())
                                put("rotation", k.rotation.toDouble())
                                put("opacity", k.opacity.toDouble())
                                put("volume", k.volume.toDouble())
                                put("brightness", k.brightness.toDouble())
                                put("easing", k.easing.name)
                            })
                        }
                    })
                    put("width", c.width)
                    put("height", c.height)
                })
            }
        })
        put("textLayers", JSONArray().apply {
            state.textLayers.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("text", t.text)
                    put("startMs", t.startMs)
                    put("endMs", t.endMs)
                    put("font", t.font.name)
                    put("sizeSp", t.sizeSp.toDouble())
                    put("colorArgb", t.colorArgb)
                    put("bgColorArgb", t.bgColorArgb)
                    put("bgOpacity", t.bgOpacity.toDouble())
                    put("outlineColorArgb", t.outlineColorArgb)
                    put("hasOutline", t.hasOutline)
                    put("hasShadow", t.hasShadow)
                    put("isBold", t.isBold)
                    put("isItalic", t.isItalic)
                    put("isUnderline", t.isUnderline)
                    put("align", t.align.name)
                    put("letterSpacing", t.letterSpacing.toDouble())
                    put("rotationDeg", t.rotationDeg.toDouble())
                    put("opacity", t.opacity.toDouble())
                    put("xFraction", t.xFraction.toDouble())
                    put("yFraction", t.yFraction.toDouble())
                    put("animation", t.animation.name)
                })
            }
        })
        put("subtitles", JSONArray().apply {
            state.subtitles.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("text", s.text)
                    put("startMs", s.startMs)
                    put("endMs", s.endMs)
                    put("font", s.font.name)
                    put("sizeSp", s.sizeSp.toDouble())
                    put("colorArgb", s.colorArgb)
                    put("bgColorArgb", s.bgColorArgb)
                    put("outlineColorArgb", s.outlineColorArgb)
                    put("hasOutline", s.hasOutline)
                    put("hasShadow", s.hasShadow)
                    put("yFraction", s.yFraction.toDouble())
                    put("xFraction", s.xFraction.toDouble())
                    put("animation", s.animation.name)
                })
            }
        })
        put("overlays", JSONArray().apply {
            state.overlays.forEach { o ->
                put(JSONObject().apply {
                    put("id", o.id)
                    put("kind", o.kind)
                    put("emoji", o.emoji)
                    put("shapeType", o.shapeType.name)
                    put("colorArgb", o.colorArgb)
                    put("mediaPath", o.mediaPath)
                    put("startMs", o.startMs)
                    put("endMs", o.endMs)
                    put("xFraction", o.xFraction.toDouble())
                    put("yFraction", o.yFraction.toDouble())
                    put("scale", o.scale.toDouble())
                    put("rotationDeg", o.rotationDeg.toDouble())
                    put("opacity", o.opacity.toDouble())
                    put("blendMode", o.blendMode.name)
                    put("animation", o.animation.name)
                })
            }
        })
        put("audioTracks", JSONArray().apply {
            state.audioTracks.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("title", a.title)
                    put("path", a.path)
                    put("startOffsetMs", a.startOffsetMs)
                    put("trimStartMs", a.trimStartMs)
                    put("trimEndMs", a.trimEndMs)
                    put("volume", a.volume.toDouble())
                    put("speed", a.speed.toDouble())
                    put("fadeInMs", a.fadeInMs)
                    put("fadeOutMs", a.fadeOutMs)
                    put("isMuted", a.isMuted)
                    put("isVoiceOver", a.isVoiceOver)
                    put("voiceEnhance", a.voiceEnhance)
                    put("waveform", JSONArray().apply { a.waveform.forEach { put(it.toDouble()) } })
                })
            }
        })
    }.toString()

    fun decodeVideoState(jsonStr: String): VideoEditState = runCatching {
        val j = JSONObject(jsonStr)
        val clipsArr = j.optJSONArray("clips")
        val clips = buildList {
            if (clipsArr != null) {
                for (i in 0 until clipsArr.length()) {
                    val c = clipsArr.getJSONObject(i)
                    val curveArr = c.optJSONArray("speedCurvePoints")
                    val curvePts = if (curveArr != null && curveArr.length() > 0) {
                        List(curveArr.length()) { idx -> curveArr.optDouble(idx, 1.0).toFloat() }
                    } else listOf(1f, 1f, 1f, 1f, 1f)
                    val mObj = c.optJSONObject("mask")
                    val mask = if (mObj != null) {
                        VideoMaskConfig(
                            type = enumOrDefault(mObj.optString("type"), VideoMaskType.NONE),
                            centerX = mObj.optDouble("centerX", 0.5).toFloat(),
                            centerY = mObj.optDouble("centerY", 0.5).toFloat(),
                            width = mObj.optDouble("width", 0.7).toFloat(),
                            height = mObj.optDouble("height", 0.7).toFloat(),
                            rotationDeg = mObj.optDouble("rotationDeg", 0.0).toFloat(),
                            feather = mObj.optDouble("feather", 0.08).toFloat(),
                            opacity = mObj.optDouble("opacity", 1.0).toFloat(),
                            inverted = mObj.optBoolean("inverted", false),
                        )
                    } else VideoMaskConfig()
                    val ckObj = c.optJSONObject("chromaKey")
                    val chromaKey = if (ckObj != null) {
                        ChromaKeyConfig(
                            enabled = ckObj.optBoolean("enabled", false),
                            keyColorArgb = ckObj.optLong("keyColorArgb", 0xFF00C853),
                            intensity = ckObj.optDouble("intensity", 38.0).toFloat(),
                            edgeFeather = ckObj.optDouble("edgeFeather", 18.0).toFloat(),
                            replacementColorArgb = ckObj.optLong("replacementColorArgb", 0xFF0A0B0E),
                        )
                    } else ChromaKeyConfig()
                    val kfArr = c.optJSONArray("keyframes")
                    val kfs = buildList {
                        if (kfArr != null) {
                            for (ki in 0 until kfArr.length()) {
                                val k = kfArr.getJSONObject(ki)
                                add(
                                    VideoKeyframe(
                                        id = k.optString("id"),
                                        timeFraction = k.optDouble("timeFraction", 0.0).toFloat(),
                                        posX = k.optDouble("posX", 0.0).toFloat(),
                                        posY = k.optDouble("posY", 0.0).toFloat(),
                                        scale = k.optDouble("scale", 1.0).toFloat(),
                                        rotation = k.optDouble("rotation", 0.0).toFloat(),
                                        opacity = k.optDouble("opacity", 1.0).toFloat(),
                                        volume = k.optDouble("volume", 1.0).toFloat(),
                                        brightness = k.optDouble("brightness", 0.0).toFloat(),
                                        easing = enumOrDefault(k.optString("easing"), KeyframeEasing.EASE_IN_OUT),
                                    )
                                )
                            }
                        }
                    }
                    add(
                        VideoClipItem(
                            id = c.optString("id"),
                            path = c.optString("path"),
                            title = c.optString("title", "Clip"),
                            sourceDurationMs = c.optLong("sourceDurationMs", 5000L),
                            trimStartMs = c.optLong("trimStartMs", 0L),
                            trimEndMs = c.optLong("trimEndMs", 5000L),
                            speed = c.optDouble("speed", 1.0).toFloat(),
                            speedCurvePreset = enumOrDefault(c.optString("speedCurvePreset"), SpeedCurvePreset.NORMAL),
                            speedCurvePoints = curvePts,
                            volume = c.optDouble("volume", 1.0).toFloat(),
                            isMuted = c.optBoolean("isMuted", false),
                            fadeInMs = c.optLong("fadeInMs", 0L),
                            fadeOutMs = c.optLong("fadeOutMs", 0L),
                            isReversed = c.optBoolean("isReversed", false),
                            isFreezeFrame = c.optBoolean("isFreezeFrame", false),
                            rotationDeg = c.optInt("rotationDeg", 0),
                            flipH = c.optBoolean("flipH", false),
                            flipV = c.optBoolean("flipV", false),
                            fitMode = enumOrDefault(c.optString("fitMode"), VideoFitMode.FIT),
                            posX = c.optDouble("posX", 0.0).toFloat(),
                            posY = c.optDouble("posY", 0.0).toFloat(),
                            zoomScale = c.optDouble("zoomScale", 1.0).toFloat(),
                            cropMarginH = c.optDouble("cropMarginH", 0.0).toFloat(),
                            cropMarginV = c.optDouble("cropMarginV", 0.0).toFloat(),
                            cropPreset = enumOrDefault(c.optString("cropPreset"), AspectRatioPreset.LANDSCAPE_16_9),
                            transitionAfter = enumOrDefault(c.optString("transitionAfter"), TransitionType.NONE),
                            transitionDurationMs = c.optLong("transitionDurationMs", 600L),
                            effect = enumOrDefault(c.optString("effect"), VideoEffectType.NONE),
                            effectIntensity = c.optDouble("effectIntensity", 75.0).toFloat(),
                            effectStartFraction = c.optDouble("effectStartFraction", 0.0).toFloat(),
                            effectEndFraction = c.optDouble("effectEndFraction", 1.0).toFloat(),
                            filterPreset = enumOrDefault(c.optString("filterPreset"), PhotoFilterPreset.ORIGINAL),
                            filterIntensity = c.optDouble("filterIntensity", 100.0).toFloat(),
                            brightness = c.optDouble("brightness", 0.0).toFloat(),
                            contrast = c.optDouble("contrast", 0.0).toFloat(),
                            saturation = c.optDouble("saturation", 0.0).toFloat(),
                            exposure = c.optDouble("exposure", 0.0).toFloat(),
                            temperature = c.optDouble("temperature", 0.0).toFloat(),
                            tint = c.optDouble("tint", 0.0).toFloat(),
                            highlights = c.optDouble("highlights", 0.0).toFloat(),
                            shadows = c.optDouble("shadows", 0.0).toFloat(),
                            whites = c.optDouble("whites", 0.0).toFloat(),
                            blacks = c.optDouble("blacks", 0.0).toFloat(),
                            sharpness = c.optDouble("sharpness", 0.0).toFloat(),
                            clarity = c.optDouble("clarity", 0.0).toFloat(),
                            vibrance = c.optDouble("vibrance", 0.0).toFloat(),
                            hue = c.optDouble("hue", 0.0).toFloat(),
                            gamma = c.optDouble("gamma", 0.0).toFloat(),
                            fade = c.optDouble("fade", 0.0).toFloat(),
                            vignette = c.optDouble("vignette", 0.0).toFloat(),
                            grain = c.optDouble("grain", 0.0).toFloat(),
                            opacity = c.optDouble("opacity", 1.0).toFloat(),
                            blendMode = enumOrDefault(c.optString("blendMode"), VideoBlendMode.NORMAL),
                            mask = mask,
                            chromaKey = chromaKey,
                            keyframes = kfs,
                            width = c.optInt("width", 1280),
                            height = c.optInt("height", 720),
                        )
                    )
                }
            }
        }
        val textArr = j.optJSONArray("textLayers")
        val textLayers = buildList {
            if (textArr != null) {
                for (i in 0 until textArr.length()) {
                    val t = textArr.getJSONObject(i)
                    add(
                        VideoTextLayer(
                            id = t.optString("id"),
                            text = t.optString("text", "Title"),
                            startMs = t.optLong("startMs", 0L),
                            endMs = t.optLong("endMs", 3500L),
                            font = enumOrDefault(t.optString("font"), TextFontOption.SPACE_GROTESK),
                            sizeSp = t.optDouble("sizeSp", 30.0).toFloat(),
                            colorArgb = t.optLong("colorArgb", 0xFFFFFFFF),
                            bgColorArgb = t.optLong("bgColorArgb", 0x00000000),
                            bgOpacity = t.optDouble("bgOpacity", 0.0).toFloat(),
                            outlineColorArgb = t.optLong("outlineColorArgb", 0xFF000000),
                            hasOutline = t.optBoolean("hasOutline", false),
                            hasShadow = t.optBoolean("hasShadow", true),
                            isBold = t.optBoolean("isBold", true),
                            isItalic = t.optBoolean("isItalic", false),
                            isUnderline = t.optBoolean("isUnderline", false),
                            align = enumOrDefault(t.optString("align"), TextAlignMode.CENTER),
                            letterSpacing = t.optDouble("letterSpacing", 0.0).toFloat(),
                            rotationDeg = t.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = t.optDouble("opacity", 1.0).toFloat(),
                            xFraction = t.optDouble("xFraction", 0.5).toFloat(),
                            yFraction = t.optDouble("yFraction", 0.45).toFloat(),
                            animation = enumOrDefault(t.optString("animation"), SubtitleAnimation.POP),
                        )
                    )
                }
            }
        }
        val subsArr = j.optJSONArray("subtitles")
        val subs = buildList {
            if (subsArr != null) {
                for (i in 0 until subsArr.length()) {
                    val s = subsArr.getJSONObject(i)
                    add(
                        SubtitleItem(
                            id = s.optString("id"),
                            text = s.optString("text"),
                            startMs = s.optLong("startMs", 0L),
                            endMs = s.optLong("endMs", 3000L),
                            font = enumOrDefault(s.optString("font"), TextFontOption.SPACE_GROTESK),
                            sizeSp = s.optDouble("sizeSp", 22.0).toFloat(),
                            colorArgb = s.optLong("colorArgb", 0xFFFFFFFF),
                            bgColorArgb = s.optLong("bgColorArgb", 0x99000000),
                            outlineColorArgb = s.optLong("outlineColorArgb", 0xFF000000),
                            hasOutline = s.optBoolean("hasOutline", true),
                            hasShadow = s.optBoolean("hasShadow", true),
                            yFraction = s.optDouble("yFraction", 0.82).toFloat(),
                            xFraction = s.optDouble("xFraction", 0.5).toFloat(),
                            animation = enumOrDefault(s.optString("animation"), SubtitleAnimation.FADE),
                        )
                    )
                }
            }
        }
        val ovArr = j.optJSONArray("overlays")
        val overlays = buildList {
            if (ovArr != null) {
                for (i in 0 until ovArr.length()) {
                    val o = ovArr.getJSONObject(i)
                    add(
                        VideoOverlaySticker(
                            id = o.optString("id"),
                            kind = o.optString("kind", "EMOJI"),
                            emoji = o.optString("emoji", "🎬"),
                            shapeType = enumOrDefault(o.optString("shapeType"), StickerShapeType.STAR),
                            colorArgb = o.optLong("colorArgb", 0xFFFF8F42),
                            mediaPath = o.optString("mediaPath", ""),
                            startMs = o.optLong("startMs", 0L),
                            endMs = o.optLong("endMs", 4000L),
                            xFraction = o.optDouble("xFraction", 0.78).toFloat(),
                            yFraction = o.optDouble("yFraction", 0.24).toFloat(),
                            scale = o.optDouble("scale", 1.0).toFloat(),
                            rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
                            opacity = o.optDouble("opacity", 1.0).toFloat(),
                            blendMode = enumOrDefault(o.optString("blendMode"), VideoBlendMode.NORMAL),
                            animation = enumOrDefault(o.optString("animation"), SubtitleAnimation.NONE),
                        )
                    )
                }
            }
        }
        val audioArr = j.optJSONArray("audioTracks")
        val audios = buildList {
            if (audioArr != null) {
                for (i in 0 until audioArr.length()) {
                    val a = audioArr.getJSONObject(i)
                    val wfArr = a.optJSONArray("waveform")
                    val wf = buildList {
                        if (wfArr != null) {
                            for (wi in 0 until wfArr.length()) add(wfArr.optDouble(wi, 0.2).toFloat())
                        }
                    }
                    add(
                        VideoAudioBed(
                            id = a.optString("id"),
                            title = a.optString("title", "Audio"),
                            path = a.optString("path"),
                            startOffsetMs = a.optLong("startOffsetMs", 0L),
                            trimStartMs = a.optLong("trimStartMs", 0L),
                            trimEndMs = a.optLong("trimEndMs", 10000L),
                            volume = a.optDouble("volume", 0.8).toFloat(),
                            speed = a.optDouble("speed", 1.0).toFloat(),
                            fadeInMs = a.optLong("fadeInMs", 500L),
                            fadeOutMs = a.optLong("fadeOutMs", 500L),
                            isMuted = a.optBoolean("isMuted", false),
                            isVoiceOver = a.optBoolean("isVoiceOver", false),
                            voiceEnhance = a.optBoolean("voiceEnhance", false),
                            waveform = wf,
                        )
                    )
                }
            }
        }
        val favArr = j.optJSONArray("favoriteFilters")
        val favs = buildList {
            if (favArr != null) {
                for (fi in 0 until favArr.length()) add(favArr.optString(fi))
            }
        }
        VideoEditState(
            aspectRatio = enumOrDefault(j.optString("aspectRatio"), AspectRatioPreset.LANDSCAPE_16_9),
            canvasStyle = enumOrDefault(j.optString("canvasStyle"), VideoCanvasStyle.SOLID),
            canvasColorArgb = j.optLong("canvasColorArgb", 0xFF0A0B0E),
            canvasGradientStartArgb = j.optLong("canvasGradientStartArgb", 0xFF1A1D26),
            canvasGradientEndArgb = j.optLong("canvasGradientEndArgb", 0xFF0A0B0E),
            clips = clips,
            textLayers = textLayers,
            subtitles = subs,
            overlays = overlays,
            audioTracks = audios,
            muteOriginalAudio = j.optBoolean("muteOriginalAudio", false),
            stabilizationPreview = j.optBoolean("stabilizationPreview", false),
            snapEnabled = j.optBoolean("snapEnabled", true),
            videoTrackVisible = j.optBoolean("videoTrackVisible", true),
            videoTrackLocked = j.optBoolean("videoTrackLocked", false),
            overlayTrackVisible = j.optBoolean("overlayTrackVisible", true),
            overlayTrackLocked = j.optBoolean("overlayTrackLocked", false),
            textTrackVisible = j.optBoolean("textTrackVisible", true),
            textTrackLocked = j.optBoolean("textTrackLocked", false),
            captionTrackVisible = j.optBoolean("captionTrackVisible", true),
            captionTrackLocked = j.optBoolean("captionTrackLocked", false),
            audioTrackMuted = j.optBoolean("audioTrackMuted", false),
            audioTrackLocked = j.optBoolean("audioTrackLocked", false),
            favoriteFilters = favs,
            quickEditMode = j.optBoolean("quickEditMode", false),
            beforeAfterCompare = j.optBoolean("beforeAfterCompare", false),
        )
    }.getOrDefault(VideoEditState())

    // --- AudioEditState ---

    fun encodeAudioState(state: AudioEditState): String = JSONObject().apply {
        put("masterVolume", state.masterVolume.toDouble())
        put("tracks", JSONArray().apply {
            state.tracks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("path", t.path)
                    put("sourceDurationMs", t.sourceDurationMs)
                    put("trimStartMs", t.trimStartMs)
                    put("trimEndMs", t.trimEndMs)
                    put("delayMs", t.delayMs)
                    put("volume", t.volume.toDouble())
                    put("speed", t.speed.toDouble())
                    put("fadeInMs", t.fadeInMs)
                    put("fadeOutMs", t.fadeOutMs)
                    put("isMuted", t.isMuted)
                    put("isSolo", t.isSolo)
                    put("colorArgb", t.colorArgb)
                    put("isVoiceOver", t.isVoiceOver)
                    put("waveform", JSONArray().apply {
                        t.waveform.forEach { put(it.toDouble()) }
                    })
                })
            }
        })
    }.toString()

    fun decodeAudioState(jsonStr: String): AudioEditState = runCatching {
        val j = JSONObject(jsonStr)
        val arr = j.optJSONArray("tracks")
        val tracks = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    val wfArr = t.optJSONArray("waveform")
                    val wf = buildList {
                        if (wfArr != null) {
                            for (w in 0 until wfArr.length()) {
                                add(wfArr.getDouble(w).toFloat())
                            }
                        }
                    }
                    add(
                        AudioTrackItem(
                            id = t.optString("id"),
                            title = t.optString("title", "Track"),
                            path = t.optString("path"),
                            sourceDurationMs = t.optLong("sourceDurationMs", 0L),
                            trimStartMs = t.optLong("trimStartMs", 0L),
                            trimEndMs = t.optLong("trimEndMs", 0L),
                            delayMs = t.optLong("delayMs", 0L),
                            volume = t.optDouble("volume", 1.0).toFloat(),
                            speed = t.optDouble("speed", 1.0).toFloat(),
                            fadeInMs = t.optLong("fadeInMs", 0L),
                            fadeOutMs = t.optLong("fadeOutMs", 0L),
                            isMuted = t.optBoolean("isMuted", false),
                            isSolo = t.optBoolean("isSolo", false),
                            colorArgb = t.optLong("colorArgb", 0xFF2CE5B5),
                            isVoiceOver = t.optBoolean("isVoiceOver", false),
                            waveform = wf,
                        )
                    )
                }
            }
        }
        AudioEditState(
            tracks = tracks,
            masterVolume = j.optDouble("masterVolume", 1.0).toFloat(),
        )
    }.getOrDefault(AudioEditState())

    // --- Real SRT Subtitle Parser & Exporter ---

    fun parseSrt(content: String): List<SubtitleItem> {
        val results = mutableListOf<SubtitleItem>()
        val blocks = content.replace("\r\n", "\n").trim().split(Regex("\n\\s*\n"))
        val timeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val g = match.groupValues
            val startMs = g[1].toLong() * 3600_000L + g[2].toLong() * 60_000L + g[3].toLong() * 1000L + g[4].toLong()
            val endMs = g[5].toLong() * 3600_000L + g[6].toLong() * 60_000L + g[7].toLong() * 1000L + g[8].toLong()
            val text = lines.drop(timeLineIndex + 1).joinToString("\n").replace(Regex("<[^>]+>"), "")
            if (text.isNotBlank() && endMs > startMs) {
                results.add(SubtitleItem(text = text, startMs = startMs, endMs = endMs))
            }
        }
        return results
    }

    fun exportSrt(subtitles: List<SubtitleItem>): String {
        val sorted = subtitles.sortedBy { it.startMs }
        return buildString {
            sorted.forEachIndexed { idx, sub ->
                append(idx + 1).append('\n')
                append(formatSrtTime(sub.startMs)).append(" --> ").append(formatSrtTime(sub.endMs)).append('\n')
                append(sub.text.trim()).append("\n\n")
            }
        }
    }

    private fun formatSrtTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3600_000L
        val mins = (clamped % 3600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1000L
        val millis = clamped % 1000L
        return "%02d:%02d:%02d,%03d".format(hours, mins, secs, millis)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
