package com.example

import com.example.core.history.HistoryManager
import com.example.core.math.CollisionEngine
import com.example.core.math.CoordinateEngine
import com.example.core.math.FinalCalculationEngine
import com.example.core.math.GeometryEngine
import com.example.core.math.PredictionEngine
import com.example.core.math.TrajectoryEngine
import com.example.core.math.ValidationEngine
import com.example.core.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class MtzMathEnginesTest {

    @Test
    fun `coordinate engine roundtrip with independent XY calibration`() {
        val cal = ImageCalibration(
            imagePath = "test.png",
            imageWidthPx = 1200,
            imageHeightPx = 800,
            originPxX = 600.0,
            originPxY = 400.0,
            pixelsPerUnitX = 32.5,
            pixelsPerUnitY = 18.0,
            isOriginAligned = true,
            isScaleCalibratedX = true,
            isScaleCalibratedY = true,
            isLocked = true
        )
        val original = Vec2(7.4, -5.2)
        val px = CoordinateEngine.worldToImagePixel(original, cal)
        val back = CoordinateEngine.imagePixelToWorld(px, cal)
        assertEquals(original.x, back.x, 1e-9)
        assertEquals(original.y, back.y, 1e-9)
    }

    @Test
    fun `pan and zoom after lock never alter mathematical calibration`() {
        val cal = ImageCalibration(
            imagePath = "chart.png",
            imageWidthPx = 1000,
            imageHeightPx = 1000,
            originPxX = 500.0,
            originPxY = 500.0,
            pixelsPerUnitX = 25.0,
            pixelsPerUnitY = 25.0,
            isOriginAligned = true,
            isScaleCalibratedX = true,
            isScaleCalibratedY = true,
            isLocked = true
        )
        val anchorWorld = Vec2(4.0, 6.0)
        val vpInitial = ViewportState(centerWorldX = 0.0, centerWorldY = 0.0, zoom = 1.0f)
        val vpPanned = CoordinateEngine.applyPinchAndPan(
            viewport = vpInitial,
            canvasWidth = 1080f,
            canvasHeight = 1400f,
            centroidScreen = Vec2(540.0, 700.0),
            panDeltaScreen = Vec2(120.0, -85.0),
            zoomFactor = 2.4f
        )

        // Screen mapping changes, but underlying calibration & pixel->world stay identical
        val imgPx = CoordinateEngine.worldToImagePixel(anchorWorld, cal)
        val recoveredAfterZoom = CoordinateEngine.imagePixelToWorld(imgPx, cal)
        assertEquals(anchorWorld.x, recoveredAfterZoom.x, 1e-9)
        assertEquals(anchorWorld.y, recoveredAfterZoom.y, 1e-9)

        // Both image point and world point project to the EXACT same screen coordinate
        val imgScreen = CoordinateEngine.worldToScreen(recoveredAfterZoom, 1080f, 1400f, vpPanned)
        val worldScreen = CoordinateEngine.worldToScreen(anchorWorld, 1080f, 1400f, vpPanned)
        assertEquals(imgScreen.x, worldScreen.x, 1e-9)
        assertEquals(imgScreen.y, worldScreen.y, 1e-9)
    }

    @Test
    fun `origin magnetic snap works within threshold`() {
        val (snapped, didSnap) = CoordinateEngine.snapToOrigin(Vec2(0.4, -0.3), thresholdWorld = 0.8, enabled = true)
        assertTrue(didSnap)
        assertEquals(0.0, snapped.x, 1e-9)
        assertEquals(0.0, snapped.y, 1e-9)

        val (untouched, didNotSnap) = CoordinateEngine.snapToOrigin(Vec2(1.5, 0.2), thresholdWorld = 0.8, enabled = true)
        assertFalse(didNotSnap)
        assertEquals(1.5, untouched.x, 1e-9)
    }

    @Test
    fun `geometry engine links ellipse major axis to circle radius and handles slopes`() {
        val raw = GeometryModel(
            circle = CircleModel(enabled = true, radius = 10.0),
            ellipse = EllipseModel(enabled = true, semiMajor = 14.0, semiMinor = 12.0, angleDeg = 35.0, linkMajorToCircle = true)
        )
        val norm = GeometryEngine.normalize(raw)
        assertEquals(10.0, norm.ellipse.semiMajor, 1e-9)
        assertTrue(norm.ellipse.semiMinor <= norm.ellipse.semiMajor)
        assertTrue((GeometryEngine.majorAxisSlope(norm.ellipse) ?: 0.0) > 0.0)

        val negEllipse = norm.ellipse.copy(angleDeg = -30.0)
        assertTrue((GeometryEngine.majorAxisSlope(negEllipse) ?: 0.0) < 0.0)

        // Rotated ellipse endpoints must lie exactly on the ellipse boundary (implicit == 0)
        val (p1, p2) = GeometryEngine.ellipseMajorAxisEndpoints(norm.ellipse)
        assertEquals(0.0, GeometryEngine.ellipseImplicit(p1, norm.ellipse), 1e-9)
        assertEquals(0.0, GeometryEngine.ellipseImplicit(p2, norm.ellipse), 1e-9)
    }

    @Test
    fun `sine wave time progression never decreases X and reflection preserves continuity`() {
        val geom = GeometryEngine.normalize(
            GeometryModel(
                circle = CircleModel(enabled = true, radius = 10.0),
                ellipse = EllipseModel(enabled = true, semiMajor = 10.0, semiMinor = 5.0, angleDeg = 0.0),
                sineWave = SineWaveModel(
                    enabled = true,
                    amplitude = 7.0,
                    wavelength = 10.0,
                    startX = -5.0,
                    endX = 12.0,
                    reflectOnEllipse = true
                )
            )
        )
        val result = TrajectoryEngine.generateSineWave(geom.sineWave, geom, stepX = 0.05)
        assertTrue(result.points.size > 50)
        assertTrue("Expected at least one boundary reflection", result.reflectionPoints.isNotEmpty())

        // Strictly non-decreasing X & no discontinuous jump in Y
        for (i in 0 until result.points.lastIndex) {
            assertTrue(result.points[i + 1].x >= result.points[i].x)
            val dy = abs(result.points[i + 1].y - result.points[i].y)
            assertTrue("Detected discontinuous jump dy=$dy at i=$i", dy < 0.6)
        }
    }

    @Test
    fun `peak trough spline passes through exact user coordinates without overshoot`() {
        val pts = listOf(
            PeakTroughPoint(type = PointType.PEAK, position = Vec2(-6.0, 5.0), orderIndex = 0),
            PeakTroughPoint(type = PointType.TROUGH, position = Vec2(-2.0, -3.0), orderIndex = 1),
            PeakTroughPoint(type = PointType.PEAK, position = Vec2(2.0, 7.0), orderIndex = 2),
            PeakTroughPoint(type = PointType.TROUGH, position = Vec2(6.0, -1.0), orderIndex = 3)
        )
        val spline = TrajectoryEngine.interpolatePeaksAndTroughs(pts, samplesPerSegment = 24)
        assertTrue(spline.size > 60)

        // Every user node must appear verbatim in the interpolated curve
        for (node in pts) {
            val minDist = spline.minOf { (it - node.position).length() }
            assertEquals("Spline missed user node ${node.position}", 0.0, minDist, 1e-6)
        }

        // Strict no-overshoot guarantee: curve Y must remain inside [-3.0, +7.0]
        assertTrue(spline.maxOf { it.y } <= 7.0 + 1e-6)
        assertTrue(spline.minOf { it.y } >= -3.0 - 1e-6)
    }

    @Test
    fun `collision engine calculates exact circle and ellipse intersections and excludes candle bodies`() {
        val geom = GeometryEngine.normalize(
            GeometryModel(
                circle = CircleModel(enabled = true, radius = 10.0),
                ellipse = EllipseModel(enabled = true, semiMajor = 10.0, semiMinor = 5.0, angleDeg = 0.0)
            )
        )
        // Curve passing vertically from (0, -8) to (0, 8) crosses ellipse at (0, -5) and (0, +5), NOT circle!
        val curve = listOf(Vec2(0.0, -8.0), Vec2(0.0, 0.0), Vec2(0.0, 8.0))
        // Upper wick crosses circle at (0, 10)
        val upperWick = CandleWick(
            candleId = "c1",
            side = WickSide.UPPER,
            start = Vec2(0.0, 7.0),
            end = Vec2(0.0, 12.0),
            isApproved = true
        )
        // Lower wick stays strictly inside both boundaries -> ZERO collisions
        val lowerWick = CandleWick(
            candleId = "c1",
            side = WickSide.LOWER,
            start = Vec2(0.0, 1.0),
            end = Vec2(0.0, 3.0),
            isApproved = true
        )

        val report = CollisionEngine.analyzeAll(
            curve = curve,
            wicks = listOf(upperWick, lowerWick),
            geometry = geom
        )

        // Ellipse: curve ENTRY at (0,-5), curve EXIT at (0,5)
        assertTrue(report.ellipseCollisions.size >= 2)
        assertTrue(report.ellipseCollisions.any { abs(it.point.y - (-5.0)) < 1e-3 && it.source == CollisionSource.CURVE })
        assertTrue(report.ellipseCollisions.any { abs(it.point.y - 5.0) < 1e-3 && it.source == CollisionSource.CURVE })

        // Circle: ONLY upper wick exits at (0, 10)
        assertEquals(1, report.circleCollisions.size)
        val circleHit = report.circleCollisions.first()
        assertEquals(CollisionSource.UPPER_WICK, circleHit.source)
        assertEquals(CollisionKind.EXIT, circleHit.kind)
        assertEquals(10.0, circleHit.point.y, 1e-4)
        assertEquals(0.0, circleHit.point.x, 1e-4)
    }

    @Test
    fun `prediction engine reports insufficient data honestly and computes bounded confidence`() {
        val geom = GeometryModel(
            circle = CircleModel(enabled = true, radius = 12.0),
            ellipse = EllipseModel(enabled = true, semiMajor = 12.0, semiMinor = 6.0)
        )
        val insufficient = PredictionEngine.predict(
            approvedPoints = listOf(PeakTroughPoint(type = PointType.PEAK, position = Vec2(0.0, 4.0))),
            approvedCurve = emptyList(),
            geometry = geom,
            previousEllipseCollisions = emptyList(),
            previousCircleCollisions = emptyList()
        )
        assertFalse(insufficient.hasEnoughData)

        val sufficient = PredictionEngine.predict(
            approvedPoints = listOf(
                PeakTroughPoint(type = PointType.PEAK, position = Vec2(-8.0, 4.0), orderIndex = 0),
                PeakTroughPoint(type = PointType.TROUGH, position = Vec2(-4.0, -3.5), orderIndex = 1),
                PeakTroughPoint(type = PointType.PEAK, position = Vec2(0.0, 4.5), orderIndex = 2),
                PeakTroughPoint(type = PointType.TROUGH, position = Vec2(4.0, -3.0), orderIndex = 3)
            ),
            approvedCurve = emptyList(),
            geometry = geom,
            previousEllipseCollisions = emptyList(),
            previousCircleCollisions = emptyList()
        )
        assertTrue(sufficient.hasEnoughData)
        assertTrue(sufficient.confidence in 0.15f..0.90f)
        assertTrue(sufficient.predictedCurve.size > 10)
    }

    @Test
    fun `history manager supports multi-level undo redo and clears redo branch on edit`() {
        val history = HistoryManager<Int>(maxDepth = 5)
        var value = 0

        history.push(value, "step1"); value = 1
        history.push(value, "step2"); value = 2
        history.push(value, "step3"); value = 3

        val u1 = history.undo(value)!!; value = u1.state
        assertEquals(2, value)
        assertTrue(history.canRedo)

        // New edit after undo clears redo branch
        history.push(value, "branch"); value = 99
        assertFalse(history.canRedo)

        val u2 = history.undo(value)!!; value = u2.state
        assertEquals(2, value)
        val r1 = history.redo(value)!!; value = r1.state
        assertEquals(99, value)
    }

    @Test
    fun `validation engine flags incomplete calibration and invalid ellipse`() {
        val cal = ImageCalibration(imagePath = "a.png", imageWidthPx = 800, imageHeightPx = 600, isOriginAligned = false)
        assertTrue(ValidationEngine.validateCalibration(cal).isNotEmpty())
        assertFalse(cal.canAutoAnalyze)

        val geom = GeometryModel(
            circle = CircleModel(enabled = true, radius = 8.0),
            ellipse = EllipseModel(enabled = true, semiMajor = 12.0, semiMinor = 5.0, linkMajorToCircle = false)
        )
        assertTrue(ValidationEngine.validateGeometry(geom).any { it.severity == ValidationSeverity.ERROR })
    }

    @Test
    fun `final calculation engine conic and ray intersections are exact`() {
        val ellipse = EllipseModel(enabled = true, semiMajor = 10.0, semiMinor = 5.0, angleDeg = 30.0)
        val coeffs = FinalCalculationEngine.ellipseConicCoeffs(ellipse)
        val (p1, p2) = GeometryEngine.ellipseMajorAxisEndpoints(ellipse)
        assertEquals(0.0, FinalCalculationEngine.evalConic(p1, coeffs), 1e-9)
        assertEquals(0.0, FinalCalculationEngine.evalConic(p2, coeffs), 1e-9)

        val circle = CircleModel(enabled = true, radius = 10.0)
        val circleHits = FinalCalculationEngine.intersectRayWithCircle(
            origin = Vec2(0.0, 0.0),
            dir = Vec2(1.0, 0.0),
            circle = circle
        )
        assertEquals(1, circleHits.size)
        assertEquals(10.0, circleHits.first().x, 1e-6)
        assertEquals(0.0, circleHits.first().y, 1e-6)

        val axisAligned = EllipseModel(enabled = true, semiMajor = 10.0, semiMinor = 5.0, angleDeg = 0.0)
        val ellipseHits = FinalCalculationEngine.intersectRayWithEllipse(
            origin = Vec2(0.0, 0.0),
            dir = Vec2(0.0, 1.0),
            ellipse = axisAligned
        )
        assertEquals(1, ellipseHits.size)
        assertEquals(0.0, ellipseHits.first().x, 1e-6)
        assertEquals(5.0, ellipseHits.first().y, 1e-6)
    }

    @Test
    fun `final calculation engine fits parabola and emits honest strong and weak exit scenarios`() {
        val geom = GeometryEngine.normalize(
            GeometryModel(
                circle = CircleModel(enabled = true, radius = 12.0),
                ellipse = EllipseModel(enabled = true, semiMajor = 12.0, semiMinor = 6.0, angleDeg = 0.0)
            )
        )
        // Exact parabola y = -0.1*x^2 + 0.2*x + 2.0 sampled across peaks, trough & manual contact
        val fitPts = listOf(-6.0, -2.0, 2.0, 5.0).map { x ->
            Vec2(x, -0.1 * x * x + 0.2 * x + 2.0)
        }
        val fit = FinalCalculationEngine.fitParabola(fitPts)
        assertNotNull(fit)
        assertEquals(-0.1, fit!!.a, 1e-6)
        assertEquals(0.2, fit.b, 1e-6)
        assertEquals(2.0, fit.c, 1e-6)
        assertEquals(1.0, fit.rSquared, 1e-6)

        val report = FinalCalculationEngine.calculate(
            points = listOf(
                PeakTroughPoint(type = PointType.TROUGH, position = fitPts[0], orderIndex = 0),
                PeakTroughPoint(type = PointType.PEAK, position = fitPts[1], orderIndex = 1),
                PeakTroughPoint(type = PointType.PEAK, position = fitPts[2], orderIndex = 2)
            ),
            manualContacts = listOf(
                ManualContactPoint(position = fitPts[3], target = CollisionTarget.ELLIPSE, kind = CollisionKind.ENTRY, orderIndex = 0)
            ),
            ellipseCollisions = emptyList(),
            circleCollisions = emptyList(),
            curve = emptyList(),
            geometry = geom
        )
        assertTrue(report.hasResult)
        assertNotNull(report.ellipseExitPoint)
        assertNotNull(report.strongScenario)
        assertNotNull(report.weakScenario)
        assertTrue(report.strongScenario!!.probability in 0.52f..0.86f)
        assertTrue(report.weakScenario!!.probability in 0.14f..0.48f)
        assertEquals(1.0f, report.strongScenario!!.probability + report.weakScenario!!.probability, 1e-3f)
        assertTrue(report.formulaExplanation.isNotBlank())

        // Verify insufficient data honesty
        val emptyReport = FinalCalculationEngine.calculate(
            points = emptyList(),
            manualContacts = emptyList(),
            ellipseCollisions = emptyList(),
            circleCollisions = emptyList(),
            curve = emptyList(),
            geometry = geom
        )
        assertFalse(emptyReport.hasResult)
    }
}
