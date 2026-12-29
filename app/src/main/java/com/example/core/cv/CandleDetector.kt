package com.example.core.cv

import com.example.core.model.CandleColor
import kotlin.math.abs

/**
 * Pixel-space candle body region detected before wick analysis.
 * Strictly separated from [CandleWickDetector] so bodies never leak into collisions.
 */
data class DetectedCandleBody(
    val id: String,
    val color: CandleColor,
    val leftPx: Int,
    val rightPx: Int,
    val topPx: Int,
    val bottomPx: Int,
    val confidence: Float
) {
    val centerPxX: Double get() = (leftPx + rightPx) * 0.5
    val widthPx: Int get() = (rightPx - leftPx + 1).coerceAtLeast(1)
    val heightPx: Int get() = (bottomPx - topPx + 1).coerceAtLeast(1)
}

/**
 * Detects green (bullish) and red (bearish) candlestick bodies using HSV color segmentation,
 * column run-length analysis, and adjacent column grouping.
 */
object CandleDetector {

    fun classifyCandleColor(hsv: Hsv): CandleColor {
        if (hsv.saturation < 0.26f || hsv.value < 0.20f) return CandleColor.NEUTRAL
        return when {
            hsv.hue in 85f..175f -> CandleColor.GREEN
            hsv.hue <= 28f || hsv.hue >= 332f -> CandleColor.RED
            else -> CandleColor.NEUTRAL
        }
    }

    fun detectBodies(buffer: PixelBuffer): List<DetectedCandleBody> {
        val w = buffer.width
        val h = buffer.height
        val minRunHeight = maxOf(4, (h * 0.012f).toInt())
        val maxBodyWidth = maxOf(14, (w * 0.06f).toInt())
        val minBodyWidth = maxOf(2, (w * 0.004f).toInt())

        data class ColumnRun(val x: Int, val color: CandleColor, val top: Int, val bottom: Int)

        val columnRuns = mutableListOf<ColumnRun>()
        for (x in 0 until w) {
            var y = 0
            while (y < h) {
                val color = classifyCandleColor(buffer.hsv(x, y))
                if (color != CandleColor.NEUTRAL) {
                    val startY = y
                    while (y < h && classifyCandleColor(buffer.hsv(x, y)) == color) {
                        y++
                    }
                    val runLen = y - startY
                    if (runLen >= minRunHeight && runLen < (h * 0.65f).toInt()) {
                        columnRuns.add(ColumnRun(x, color, startY, y - 1))
                    }
                } else {
                    y++
                }
            }
        }

        if (columnRuns.isEmpty()) return emptyList()

        // Group adjacent columns with matching color and overlapping Y range into solid bodies
        val sorted = columnRuns.sortedWith(compareBy({ it.color.ordinal }, { it.x }, { it.top }))
        val bodies = mutableListOf<DetectedCandleBody>()
        val used = BooleanArray(sorted.size)
        var counter = 1

        for (i in sorted.indices) {
            if (used[i]) continue
            used[i] = true
            val seed = sorted[i]
            var left = seed.x
            var right = seed.x
            var topSum = seed.top
            var botSum = seed.bottom
            var topMin = seed.top
            var botMax = seed.bottom
            var count = 1

            for (j in i + 1 until sorted.size) {
                if (used[j]) continue
                val cand = sorted[j]
                if (cand.color != seed.color) break
                if (cand.x > right + 1) break
                val overlap = minOf(botMax, cand.bottom) - maxOf(topMin, cand.top)
                val minH = minOf(botMax - topMin + 1, cand.bottom - cand.top + 1)
                if (overlap >= minH * 0.45 && cand.x - left <= maxBodyWidth) {
                    used[j] = true
                    right = maxOf(right, cand.x)
                    topMin = minOf(topMin, cand.top)
                    botMax = maxOf(botMax, cand.bottom)
                    topSum += cand.top
                    botSum += cand.bottom
                    count++
                }
            }

            val width = right - left + 1
            val avgTop = topSum / count
            val avgBot = botSum / count
            val height = avgBot - avgTop + 1
            val isReasonableBody = width in minBodyWidth..maxBodyWidth && height >= minRunHeight
            // Reject very wide flat horizontal bars (e.g. colored axis lines or banners)
            val isNotHorizontalLine = height >= 4 && width.toFloat() / height.toFloat() < 3.5f

            if (isReasonableBody && isNotHorizontalLine) {
                val fillUniformity = (count.toFloat() / width.toFloat()).coerceIn(0f, 1f)
                val conf = (0.55f + fillUniformity * 0.35f + if (abs(height - width) > 2) 0.05f else 0f)
                    .coerceIn(0.45f, 0.96f)
                bodies.add(
                    DetectedCandleBody(
                        id = "candle_${counter++}",
                        color = seed.color,
                        leftPx = left,
                        rightPx = right,
                        topPx = avgTop,
                        bottomPx = avgBot,
                        confidence = conf
                    )
                )
            }
        }

        return bodies.sortedBy { it.centerPxX }
    }
}
