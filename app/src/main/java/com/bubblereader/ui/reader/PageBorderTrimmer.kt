package com.bubblereader.ui.reader

import android.graphics.Bitmap

/** Normalized content rectangle (0..1) remaining after trimming uniform scan borders. */
data class PageCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
}

/**
 * Detects white/black scan borders around a page so they can be trimmed in the reader.
 * Conservative: only crops when an entire edge strip is near-uniform and close to the
 * corner background colour. Full-bleed artwork is left untouched.
 */
object PageBorderTrimmer {
    private const val SAMPLE_MAX_SIDE = 220
    private const val COLOR_TOLERANCE = 34
    private const val EDGE_MATCH_FRACTION = 0.96f
    private const val MAX_TRIM_FRACTION = 0.22f

    fun compute(bitmap: Bitmap): PageCropRect? {
        if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) return null
        val scale = minOf(1f, SAMPLE_MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val w = (bitmap.width * scale).toInt().coerceAtLeast(16)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(16)
        val small = if (w == bitmap.width && h == bitmap.height) bitmap else {
            runCatching { Bitmap.createScaledBitmap(bitmap, w, h, true) }.getOrNull() ?: return null
        }
        val owns = small !== bitmap
        try {
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            val bg = estimateBackground(pixels, w, h)

            fun isBg(color: Int): Boolean {
                val dr = ((color ushr 16) and 0xFF) - ((bg ushr 16) and 0xFF)
                val dg = ((color ushr 8) and 0xFF) - ((bg ushr 8) and 0xFF)
                val db = (color and 0xFF) - (bg and 0xFF)
                return dr * dr + dg * dg + db * db <= COLOR_TOLERANCE * COLOR_TOLERANCE * 3
            }

            fun rowMatches(y: Int): Boolean {
                var matches = 0
                val offset = y * w
                for (x in 0 until w) if (isBg(pixels[offset + x])) matches++
                return matches.toFloat() / w >= EDGE_MATCH_FRACTION
            }

            fun colMatches(x: Int): Boolean {
                var matches = 0
                for (y in 0 until h) if (isBg(pixels[y * w + x])) matches++
                return matches.toFloat() / h >= EDGE_MATCH_FRACTION
            }

            val maxTrimX = (w * MAX_TRIM_FRACTION).toInt()
            val maxTrimY = (h * MAX_TRIM_FRACTION).toInt()
            var top = 0
            while (top < maxTrimY && rowMatches(top)) top++
            var bottom = h - 1
            while (bottom > h - 1 - maxTrimY && rowMatches(bottom)) bottom--
            var left = 0
            while (left < maxTrimX && colMatches(left)) left++
            var right = w - 1
            while (right > w - 1 - maxTrimX && colMatches(right)) right--

            if (right - left < w * 0.5f || bottom - top < h * 0.5f) return null
            val rect = PageCropRect(
                left = left.toFloat() / w,
                top = top.toFloat() / h,
                right = (right + 1).toFloat() / w,
                bottom = (bottom + 1).toFloat() / h,
            )
            val changed = rect.left > 0.004f || rect.top > 0.004f ||
                rect.right < 0.996f || rect.bottom < 0.996f
            return rect.takeIf { changed }
        } catch (_: Throwable) {
            return null
        } finally {
            if (owns && !small.isRecycled) small.recycle()
        }
    }

    private fun estimateBackground(pixels: IntArray, w: Int, h: Int): Int {
        val samples = intArrayOf(
            pixels[0], pixels[w - 1], pixels[(h - 1) * w], pixels[h * w - 1],
            pixels[(h / 2) * w], pixels[(h / 2) * w + w - 1],
            pixels[(h / 4) * w], pixels[(3 * h / 4) * w + w - 1],
        )
        var r = 0; var g = 0; var b = 0
        for (c in samples) {
            r += (c ushr 16) and 0xFF
            g += (c ushr 8) and 0xFF
            b += c and 0xFF
        }
        val n = samples.size
        return (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
    }
}
