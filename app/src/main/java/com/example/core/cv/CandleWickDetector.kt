package com.example.core.cv

import com.example.core.math.CoordinateEngine
import com.example.core.model.Candle
import com.example.core.model.CandleColor
import com.example.core.model.CandleWick
import com.example.core.model.ImageCalibration
import com.example.core.model.Vec2
import com.example.core.model.WickSide

/**
 * Extracts UPPER and LOWER candle wicks (shadows) independently for each detected candle body.
 *
 * CRITICAL GUARANTEE:
 * - Upper wick starts strictly at bodyTopPx and extends upward to highest thin wick pixel.
 * - Lower wick starts strictly at bodyBottomPx and extends downward to lowest thin wick pixel.
 * - Candle body pixels are NEVER included in wick collision segments.
 */
object CandleWickDetector {

    fun attachWicksAndCalibrate(
        buffer: PixelBuffer,
        bodies: List<DetectedCandleBody>,
        calibration: ImageCalibration
    ): List<Candle> {
        val bgLum = PixelBuffer.estimateBackgroundLuminance(buffer)
        val maxWickLengthPx = maxOf(12, (buffer.height * 0.25f).toInt())
        val minWickLengthPx = 2

        return bodies.map { body ->
            val cx = body.centerPxX.toInt().coerceIn(0, buffer.width - 1)
            val upperTipPx = scanWickTip(
                buffer = buffer,
                centerX = cx,
                startY = body.topPx - 1,
                stepY = -1,
                maxLen = maxWickLengthPx,
                expectedColor = body.color,
                bgLum = bgLum
            )
            val lowerTipPx = scanWickTip(
                buffer = buffer,
                centerX = cx,
                startY = body.bottomPx + 1,
                stepY = +1,
                maxLen = maxWickLengthPx,
                expectedColor = body.color,
                bgLum = bgLum
            )

            val scaleX = buffer.scaleToOriginalX
            val scaleY = buffer.scaleToOriginalY

            val worldTop = CoordinateEngine.imagePixelToWorld(
                Vec2(body.centerPxX * scaleX, body.topPx * scaleY),
                calibration
            )
            val worldBottom = CoordinateEngine.imagePixelToWorld(
                Vec2(body.centerPxX * scaleX, body.bottomPx * scaleY),
                calibration
            )
            val worldLeft = CoordinateEngine.imagePixelToWorld(
                Vec2(body.leftPx * scaleX, body.topPx * scaleY),
                calibration
            )
            val worldRight = CoordinateEngine.imagePixelToWorld(
                Vec2(body.rightPx * scaleX, body.topPx * scaleY),
                calibration
            )

            val upperWick = if (upperTipPx != null && body.topPx - upperTipPx >= minWickLengthPx) {
                val worldTip = CoordinateEngine.imagePixelToWorld(
                    Vec2(body.centerPxX * scaleX, upperTipPx * scaleY),
                    calibration
                )
                val lenPx = body.topPx - upperTipPx
                val conf = (body.confidence * if (lenPx >= 4) 0.96f else 0.72f).coerceIn(0.4f, 0.95f)
                CandleWick(
                    candleId = body.id,
                    side = WickSide.UPPER,
                    start = worldTop,
                    end = worldTip,
                    confidence = conf,
                    isUncertain = conf < 0.65f,
                    isApproved = true
                )
            } else null

            val lowerWick = if (lowerTipPx != null && lowerTipPx - body.bottomPx >= minWickLengthPx) {
                val worldTip = CoordinateEngine.imagePixelToWorld(
                    Vec2(body.centerPxX * scaleX, lowerTipPx * scaleY),
                    calibration
                )
                val lenPx = lowerTipPx - body.bottomPx
                val conf = (body.confidence * if (lenPx >= 4) 0.96f else 0.72f).coerceIn(0.4f, 0.95f)
                CandleWick(
                    candleId = body.id,
                    side = WickSide.LOWER,
                    start = worldBottom,
                    end = worldTip,
                    confidence = conf,
                    isUncertain = conf < 0.65f,
                    isApproved = true
                )
            } else null

            Candle(
                id = body.id,
                color = body.color,
                centerX = worldTop.x,
                bodyTopY = maxOf(worldTop.y, worldBottom.y),
                bodyBottomY = minOf(worldTop.y, worldBottom.y),
                bodyWidth = kotlin.math.abs(worldRight.x - worldLeft.x).coerceAtLeast(0.05),
                upperWick = upperWick,
                lowerWick = lowerWick,
                confidence = body.confidence
            )
        }
    }

    private fun scanWickTip(
        buffer: PixelBuffer,
        centerX: Int,
        startY: Int,
        stepY: Int,
        maxLen: Int,
        expectedColor: CandleColor,
        bgLum: Float
    ): Int? {
        var y = startY
        var lastHit: Int? = null
        var gapCount = 0
        var steps = 0

        while (y in 0 until buffer.height && steps < maxLen) {
            var hit = false
            // Check 3px horizontal window around candle center to handle anti-aliasing
            for (dx in -1..1) {
                val x = (centerX + dx).coerceIn(0, buffer.width - 1)
                val hsv = buffer.hsv(x, y)
                val lum = buffer.luminance(x, y)
                val colorMatch = CandleDetector.classifyCandleColor(hsv) == expectedColor
                val darkThinWick = PixelBuffer.isForegroundPixel(hsv, bgLum, lum) &&
                    (hsv.saturation < 0.30f || (hsv.value < 0.48f && hsv.saturation < 0.52f))
                if (colorMatch || darkThinWick) {
                    // Reject wide horizontal grid lines passing through the candle wick column
                    if (!isWideHorizontalStroke(buffer, x, y, bgLum)) {
                        hit = true
                        break
                    }
                }
            }
            if (hit) {
                lastHit = y
                gapCount = 0
            } else {
                gapCount++
                if (gapCount > 2) break
            }
            y += stepY
            steps++
        }
        return lastHit
    }

    private fun isWideHorizontalStroke(buffer: PixelBuffer, x: Int, y: Int, bgLum: Float): Boolean {
        var fgRun = 0
        val checkSpan = 6
        for (ox in -checkSpan..checkSpan) {
            val sx = (x + ox).coerceIn(0, buffer.width - 1)
            val hsv = buffer.hsv(sx, y)
            val lum = buffer.luminance(sx, y)
            if (PixelBuffer.isForegroundPixel(hsv, bgLum, lum) && hsv.saturation < 0.25f) {
                fgRun++
            }
        }
        return fgRun >= 9
    }
}
