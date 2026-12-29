package com.example

import com.example.core.cv.AutoImageAnalyzer
import com.example.core.cv.CandleDetector
import com.example.core.cv.CandleWickDetector
import com.example.core.cv.CurveDetectionEngine
import com.example.core.cv.PeakTroughDetector
import com.example.core.cv.PixelBuffer
import com.example.core.model.CandleColor
import com.example.core.model.CircleModel
import com.example.core.model.EllipseModel
import com.example.core.model.GeometryModel
import com.example.core.model.ImageCalibration
import com.example.core.model.PointType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MtzCvDetectionTest {

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun createSyntheticChart(): PixelBuffer {
        val w = 240
        val h = 160
        val white = rgb(255, 255, 255)
        val grid = rgb(210, 215, 222)
        val green = rgb(21, 155, 114)
        val red = rgb(224, 82, 82)
        val darkWick = rgb(45, 55, 70)
        val blueCurve = rgb(23, 105, 170)

        val px = IntArray(w * h) { white }

        fun setPx(x: Int, y: Int, color: Int) {
            if (x in 0 until w && y in 0 until h) px[y * w + x] = color
        }

        // Draw subtle horizontal grid lines
        for (gy in listOf(40, 80, 120)) {
            for (x in 0 until w) setPx(x, gy, grid)
        }

        // Draw green candle body (x=42..50, y=68..96) with upper wick (y=50..67) and lower wick (y=97..114)
        for (y in 68..96) for (x in 42..50) setPx(x, y, green)
        for (y in 50..67) setPx(46, y, darkWick)
        for (y in 97..114) setPx(46, y, darkWick)

        // Draw red candle body (x=180..188, y=58..88) with upper wick (y=42..57) and lower wick (y=89..106)
        for (y in 58..88) for (x in 180..188) setPx(x, y, red)
        for (y in 42..57) setPx(184, y, darkWick)
        for (y in 89..106) setPx(184, y, darkWick)

        // Draw smooth blue sinusoidal wave across chart (2 full half-cycles -> peaks & troughs)
        for (x in 10..230) {
            val y = (80.0 - 42.0 * sin(2.0 * PI * (x - 10) / 110.0)).toInt()
            for (dy in -1..1) setPx(x, y + dy, blueCurve)
        }

        return PixelBuffer(w, h, px)
    }

    @Test
    fun `candle and wick detectors identify green red candles and separate wicks from bodies`() {
        val buffer = createSyntheticChart()
        val cal = ImageCalibration(
            imagePath = "synthetic.png",
            imageWidthPx = buffer.width,
            imageHeightPx = buffer.height,
            originPxX = buffer.width * 0.5,
            originPxY = buffer.height * 0.5,
            pixelsPerUnitX = 10.0,
            pixelsPerUnitY = 10.0,
            isOriginAligned = true,
            isScaleCalibratedX = true,
            isScaleCalibratedY = true,
            isLocked = true
        )

        val bodies = CandleDetector.detectBodies(buffer)
        assertEquals("Should detect exactly 2 candles (green and red)", 2, bodies.size)
        assertEquals(CandleColor.GREEN, bodies[0].color)
        assertEquals(CandleColor.RED, bodies[1].color)

        val candles = CandleWickDetector.attachWicksAndCalibrate(buffer, bodies, cal)
        assertEquals(2, candles.size)
        candles.forEach { candle ->
            assertNotNull("Expected upper wick on ${candle.id}", candle.upperWick)
            assertNotNull("Expected lower wick on ${candle.id}", candle.lowerWick)
            // Upper wick MUST sit strictly above or at bodyTopY
            assertTrue(candle.upperWick!!.end.y > candle.bodyTopY)
            // Lower wick MUST sit strictly below or at bodyBottomY
            assertTrue(candle.lowerWick!!.end.y < candle.bodyBottomY)
        }
    }

    @Test
    fun `curve and peak trough detectors extract sinusoidal wave ignoring grid and candles`() {
        val buffer = createSyntheticChart()
        val cal = ImageCalibration(
            imagePath = "synthetic.png",
            imageWidthPx = buffer.width,
            imageHeightPx = buffer.height,
            originPxX = buffer.width * 0.5,
            originPxY = buffer.height * 0.5,
            pixelsPerUnitX = 10.0,
            pixelsPerUnitY = 10.0,
            isOriginAligned = true,
            isScaleCalibratedX = true,
            isScaleCalibratedY = true,
            isLocked = true
        )

        val bodies = CandleDetector.detectBodies(buffer)
        val curve = CurveDetectionEngine.extractCurve(buffer, bodies, cal)
        assertTrue("Expected continuous curve trace with >= 40 points, got ${curve.size}", curve.size >= 40)

        val extrema = PeakTroughDetector.detect(curve)
        assertTrue("Expected at least 2 peaks/troughs, got ${extrema.size}", extrema.size >= 2)
        assertTrue(extrema.any { it.type == PointType.PEAK })
        assertTrue(extrema.any { it.type == PointType.TROUGH })
    }

    @Test
    fun `auto image analyzer runs immediately without requiring lock`() = runTest {
        val buffer = createSyntheticChart()
        val unlockedCal = ImageCalibration(
            imagePath = "synthetic.png",
            imageWidthPx = buffer.width,
            imageHeightPx = buffer.height,
            originPxX = buffer.width * 0.5,
            originPxY = buffer.height * 0.5,
            pixelsPerUnitX = 10.0,
            pixelsPerUnitY = 10.0,
            isOriginAligned = false,
            isScaleCalibratedX = false,
            isScaleCalibratedY = false,
            isLocked = false
        )
        val geom = GeometryModel(
            circle = CircleModel(enabled = true, radius = 8.0),
            ellipse = EllipseModel(enabled = true, semiMajor = 8.0, semiMinor = 3.5, angleDeg = 0.0)
        )

        val review = AutoImageAnalyzer.analyze(buffer, unlockedCal, geom)
        assertTrue(review.hasPendingReview)
        assertTrue(review.candidateCurve.size >= 40)
        assertTrue(review.candidatePoints.size >= 2)
        assertTrue(review.summaryMessage.isNotBlank())
    }
}
