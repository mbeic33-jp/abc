package com.example.core.cv

import com.example.core.math.CoordinateEngine
import com.example.core.model.CandleColor
import com.example.core.model.ImageCalibration
import com.example.core.model.Vec2
import kotlin.math.abs

/**
 * Separates the primary analytical curve from candles, wicks, axes, and grid lines,
 * traces the continuous curve left-to-right, smooths noise, and transforms to world coordinates.
 */
object CurveDetectionEngine {

    /**
     * Extracts candidate curve polyline in calibrated world coordinates.
     * Suppresses:
     * - Detected candle bounding boxes
     * - Long horizontal/vertical straight grid or axis lines
     */
    fun extractCurve(
        buffer: PixelBuffer,
        candleBodies: List<DetectedCandleBody>,
        calibration: ImageCalibration
    ): List<Vec2> {
        val w = buffer.width
        val h = buffer.height
        val bgLum = PixelBuffer.estimateBackgroundLuminance(buffer)

        // Mask out candle body interiors with small padding so curve ignores candles
        val candleMask = BooleanArray(w * h)
        for (body in candleBodies) {
            val pad = 1
            for (y in maxOf(0, body.topPx - pad)..minOf(h - 1, body.bottomPx + pad)) {
                for (x in maxOf(0, body.leftPx - pad)..minOf(w - 1, body.rightPx + pad)) {
                    candleMask[y * w + x] = true
                }
            }
        }

        // Detect long straight grid/axis rows and columns to suppress them
        val gridRows = BooleanArray(h)
        for (y in 0 until h) {
            var count = 0
            for (x in 0 until w step 2) {
                val lum = buffer.luminance(x, y)
                val hsv = buffer.hsv(x, y)
                if (hsv.saturation < 0.22f && PixelBuffer.isForegroundPixel(hsv, bgLum, lum)) {
                    count++
                }
            }
            if (count > w * 0.26f) gridRows[y] = true
        }

        val gridCols = BooleanArray(w)
        for (x in 0 until w) {
            var count = 0
            for (y in 0 until h step 2) {
                val lum = buffer.luminance(x, y)
                val hsv = buffer.hsv(x, y)
                if (hsv.saturation < 0.22f && PixelBuffer.isForegroundPixel(hsv, bgLum, lum)) {
                    count++
                }
            }
            if (count > h * 0.26f) gridCols[x] = true
        }

        // Prefer saturated non-candle curve pixels (e.g. blue/purple/cyan/orange analytical lines),
        // falling back to clean high-contrast dark strokes when the chart curve is monochrome.
        val hasColoredCurve = detectDominantColoredCurve(buffer, candleMask, gridRows, gridCols)

        val tracePx = mutableListOf<Vec2>()
        var lastY: Double? = null
        val maxJumpPerStep = h * 0.22
        val sampleStep = maxOf(1, w / 240)

        var x = 0
        while (x < w) {
            if (!gridCols[x]) {
                val yCandidates = mutableListOf<Double>()
                for (y in 0 until h) {
                    if (gridRows[y] || candleMask[y * w + x]) continue
                    val hsv = buffer.hsv(x, y)
                    val lum = buffer.luminance(x, y)

                    val isTargetPixel = if (hasColoredCurve) {
                        val candleColor = CandleDetector.classifyCandleColor(hsv)
                        hsv.saturation >= 0.30f && candleColor == CandleColor.NEUTRAL && hsv.value > 0.18f
                    } else {
                        hsv.saturation < 0.28f && PixelBuffer.isForegroundPixel(hsv, bgLum, lum) &&
                            abs(lum - bgLum) > 0.28f
                    }

                    if (isTargetPixel) {
                        yCandidates.add(y.toDouble())
                    }
                }

                if (yCandidates.isNotEmpty() && yCandidates.size <= maxOf(12, h / 12)) {
                    // Pick cluster closest to previous traced Y to preserve curve continuity
                    val pickedY = if (lastY != null) {
                        val nearby = yCandidates.filter { abs(it - lastY!!) <= maxJumpPerStep }
                        if (nearby.isNotEmpty()) medianOf(nearby) else null
                    } else {
                        medianOf(yCandidates)
                    }
                    if (pickedY != null) {
                        tracePx.add(Vec2(x.toDouble(), pickedY))
                        lastY = pickedY
                    }
                }
            }
            x += sampleStep
        }

        if (tracePx.size < 4) return emptyList()

        // Smooth noise with a 5-tap weighted kernel while preserving extrema positions
        val smoothedPx = smoothWeighted(tracePx)

        // Convert pixels back to original resolution and then into calibrated world coordinates
        return smoothedPx.map { pt ->
            val origPx = Vec2(pt.x * buffer.scaleToOriginalX, pt.y * buffer.scaleToOriginalY)
            CoordinateEngine.imagePixelToWorld(origPx, calibration)
        }
    }

    private fun detectDominantColoredCurve(
        buffer: PixelBuffer,
        candleMask: BooleanArray,
        gridRows: BooleanArray,
        gridCols: BooleanArray
    ): Boolean {
        var coloredCount = 0
        val w = buffer.width
        val h = buffer.height
        val step = maxOf(1, minOf(w, h) / 140)
        var y = 0
        while (y < h) {
            if (!gridRows[y]) {
                var x = 0
                while (x < w) {
                    if (!gridCols[x] && !candleMask[y * w + x]) {
                        val hsv = buffer.hsv(x, y)
                        if (hsv.saturation >= 0.30f && hsv.value > 0.18f &&
                            CandleDetector.classifyCandleColor(hsv) == CandleColor.NEUTRAL
                        ) {
                            coloredCount++
                            if (coloredCount >= 24) return true
                        }
                    }
                    x += step
                }
            }
            y += step
        }
        return false
    }

    private fun smoothWeighted(points: List<Vec2>): List<Vec2> {
        if (points.size < 5) return points
        val out = mutableListOf<Vec2>()
        out.add(points.first())
        for (i in 1 until points.lastIndex) {
            val wSum = if (i in 2 until points.size - 2) {
                points[i - 2].y * 1.0 + points[i - 1].y * 2.0 + points[i].y * 4.0 +
                    points[i + 1].y * 2.0 + points[i + 2].y * 1.0
            } else {
                points[i - 1].y * 1.0 + points[i].y * 2.0 + points[i + 1].y * 1.0
            }
            val denom = if (i in 2 until points.size - 2) 10.0 else 4.0
            out.add(Vec2(points[i].x, wSum / denom))
        }
        out.add(points.last())
        return out
    }

    private fun medianOf(values: List<Double>): Double {
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 0) (s[m - 1] + s[m]) * 0.5 else s[m]
    }
}
