package com.example.video

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.roundToInt

enum class CaptionPlacement(val label: String) {
    TOP("Top"), MIDDLE("Middle"), BOTTOM("Bottom")
}

enum class CaptionTypeSize(val label: String, val scale: Float) {
    SMALL("Small", 0.8f), MEDIUM("Medium", 1f), LARGE("Large", 1.25f)
}

data class CaptionStyle(
    val placement: CaptionPlacement = CaptionPlacement.BOTTOM,
    val typeSize: CaptionTypeSize = CaptionTypeSize.MEDIUM
) {
    fun save(context: Context) {
        prefs(context).edit().putString("placement", placement.name)
            .putString("type_size", typeSize.name).apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("video_caption_style", Context.MODE_PRIVATE)

        fun load(context: Context): CaptionStyle {
            val prefs = prefs(context)
            return CaptionStyle(
                CaptionPlacement.entries.find { it.name == prefs.getString("placement", null) } ?: CaptionPlacement.BOTTOM,
                CaptionTypeSize.entries.find { it.name == prefs.getString("type_size", null) } ?: CaptionTypeSize.MEDIUM
            )
        }
    }
}

/** The same measurement and line breaking are used for review and the rendered video. */
internal class CaptionLayout private constructor(
    private val layout: StaticLayout,
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val placement: CaptionPlacement
) {
    fun reviewText(): String = (0 until layout.lineCount).joinToString("\n") { line ->
        layout.text.subSequence(layout.getLineStart(line), layout.getLineEnd(line)).trimEnd()
    }

    fun draw(canvas: Canvas, background: Paint) {
        val x = (frameWidth - layout.width) / 2f
        val gutter = frameHeight * 0.18f
        val y = when (placement) {
            CaptionPlacement.TOP -> gutter
            CaptionPlacement.MIDDLE -> (frameHeight - layout.height) / 2f
            CaptionPlacement.BOTTOM -> frameHeight - gutter - layout.height
        }
        val pad = frameHeight * 0.012f
        val maxLineWidth = (0 until layout.lineCount).maxOf { layout.getLineWidth(it) }
        val bannerHalfWidth = maxLineWidth / 2f + pad
        canvas.drawRect(frameWidth / 2f - bannerHalfWidth, y - pad,
            frameWidth / 2f + bannerHalfWidth, y + layout.height + pad, background)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    companion object {
        fun create(text: String, width: Int, height: Int, style: CaptionStyle): CaptionLayout {
            val safeWidth = (width * 0.80f - height * 0.024f).toInt().coerceAtLeast(1)
            val safeHeight = height * 0.60f
            val requested = (height * 0.042f).coerceIn(16f, 68f) * style.typeSize.scale
            fun at(size: Float): StaticLayout {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = size
                    isFakeBoldText = true
                }
                return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setIncludePad(true)
                    .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                    .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                    .build()
            }
            fun fits(layout: StaticLayout, maxLines: Int): Boolean =
                layout.lineCount <= maxLines && layout.height <= safeHeight &&
                    (0 until layout.lineCount).all { layout.getLineWidth(it) <= safeWidth }

            fun fitBetween(initial: StaticLayout, min: Float, max: Float, maxLines: Int): StaticLayout {
                var best = initial
                var low = min
                var high = max
                repeat(8) {
                    val middle = (low + high) / 2f
                    val attempt = at(middle)
                    if (fits(attempt, maxLines)) {
                        best = attempt
                        low = middle
                    } else high = middle
                }
                return best
            }

            val preferred = at(requested)
            val fitted = if (fits(preferred, 2)) preferred else {
                val minimumForTwoLines = maxOf(8f, requested * 0.48f).coerceAtMost(requested)
                val smaller = at(minimumForTwoLines)
                when {
                    fits(smaller, 2) -> fitBetween(smaller, minimumForTwoLines, requested, 2)
                    // Keep the full cue readable when fitting it into two lines would make it too small.
                    fits(smaller, 3) -> fitBetween(smaller, minimumForTwoLines, requested, 3)
                    fits(preferred, Int.MAX_VALUE) -> preferred
                    else -> fitBetween(at(0.25f), 0.25f, requested, Int.MAX_VALUE)
                }
            }
            return CaptionLayout(fitted, width, height, style.placement)
        }
    }
}

/** Shared with caption review; this preserves the exporter's existing resolution rules. */
internal fun videoOutputDimensions(
    sourceWidth: Int,
    sourceHeight: Int,
    preset: VideoResolutionPreset,
    customWidth: Int,
    customHeight: Int,
    rotation: VideoRotation,
    aspect: VideoAspectRatio
): Pair<Int, Int> {
    // A picture keeps its own shape. The width and the height used to be clamped one by one, so a
    // 4K recording (3840 by 2160) came out 1920 by 1920, stretched into a square. The long side is
    // brought to 1920 at most and the other side follows it by the same factor.
    val sourceScale = if (preset == VideoResolutionPreset.ORIGINAL) {
        val longSide = maxOf(sourceWidth, sourceHeight)
        if (longSide > 1920) 1920.0 / longSide.toDouble() else 1.0
    } else {
        1.0
    }
    var w = when (preset) {
        VideoResolutionPreset.ORIGINAL -> (sourceWidth * sourceScale).roundToInt().coerceIn(320, 1920)
        VideoResolutionPreset.CUSTOM -> customWidth.coerceIn(320, 1920)
        else -> preset.targetWidth
    }
    var h = when (preset) {
        VideoResolutionPreset.ORIGINAL -> (sourceHeight * sourceScale).roundToInt().coerceIn(240, 1920)
        VideoResolutionPreset.CUSTOM -> customHeight.coerceIn(240, 1920)
        else -> preset.targetHeight
    }
    if (rotation == VideoRotation.DEG_90 || rotation == VideoRotation.DEG_270) {
        val previousW = w
        w = h
        h = previousW
    }
    when (aspect) {
        VideoAspectRatio.LANDSCAPE_16_9 -> h = (w * 9f / 16f).roundToInt()
        VideoAspectRatio.VERTICAL_9_16 -> w = (h * 9f / 16f).roundToInt()
        VideoAspectRatio.SQUARE_1_1 -> {
            val side = minOf(w, h)
            w = side
            h = side
        }
        VideoAspectRatio.ORIGINAL -> Unit
    }
    return ((w.coerceIn(320, 1920) + 15) / 16) * 16 to ((h.coerceIn(240, 1920) + 15) / 16) * 16
}
