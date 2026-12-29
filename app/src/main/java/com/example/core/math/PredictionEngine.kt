package com.example.core.math

import com.example.core.model.CollisionKind
import com.example.core.model.CollisionRecord
import com.example.core.model.GeometryModel
import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.PredictionResult
import com.example.core.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Predictive trajectory engine estimating future path evolution and potential
 * exit points from the ellipse and circle using approved extrema, curve trend,
 * and geometry. Always reports honest uncertainty and never claims certainty.
 */
object PredictionEngine {

    fun predict(
        approvedPoints: List<PeakTroughPoint>,
        approvedCurve: List<Vec2>,
        geometry: GeometryModel,
        previousEllipseCollisions: List<CollisionRecord>,
        previousCircleCollisions: List<CollisionRecord>,
        horizonUnits: Double = 14.0,
        stepX: Double = 0.2
    ): PredictionResult {
        val validPoints = approvedPoints
            .filter { it.isApproved }
            .sortedBy { it.position.x }

        if (validPoints.size < 2 && approvedCurve.size < 6) {
            return PredictionResult(
                hasEnoughData = false,
                message = "داده کافی برای پیش‌بینی وجود ندارد. حداقل ۲ قله/دره تأییدشده یا یک منحنی تأییدشده لازم است.",
                generatedAtMs = System.currentTimeMillis()
            )
        }

        // Extract amplitude, half-wavelength, and drift statistics from approved extrema
        val sourceNodes = if (validPoints.size >= 2) validPoints else deriveExtremaFromCurve(approvedCurve)
        if (sourceNodes.size < 2) {
            return PredictionResult(
                hasEnoughData = false,
                message = "تعداد نقاط اکسترمم (قله/دره) برای تخمین فرکانس و دامنه کافی نیست.",
                generatedAtMs = System.currentTimeMillis()
            )
        }

        val dxList = mutableListOf<Double>()
        val ampList = mutableListOf<Double>()
        val midYList = mutableListOf<Double>()
        for (i in 0 until sourceNodes.lastIndex) {
            val dx = sourceNodes[i + 1].position.x - sourceNodes[i].position.x
            if (dx > 0.1) dxList.add(dx)
            val dy = abs(sourceNodes[i + 1].position.y - sourceNodes[i].position.y) * 0.5
            if (dy > 0.05) ampList.add(dy)
            midYList.add((sourceNodes[i].position.y + sourceNodes[i + 1].position.y) * 0.5)
        }

        val avgHalfWave = if (dxList.isNotEmpty()) median(dxList).coerceIn(0.8, 25.0) else 4.0
        val avgAmp = if (ampList.isNotEmpty()) median(ampList).coerceIn(0.3, 18.0) else 3.0
        val wavelength = avgHalfWave * 2.0
        val omega = (2.0 * PI) / wavelength

        // Linear drift estimate across midlines
        val slope = if (midYList.size >= 2 && sourceNodes.size >= 3) {
            val firstMidX = (sourceNodes[0].position.x + sourceNodes[1].position.x) * 0.5
            val lastMidX = (sourceNodes[sourceNodes.lastIndex - 1].position.x + sourceNodes.last().position.x) * 0.5
            val spanX = lastMidX - firstMidX
            if (abs(spanX) > 0.5) ((midYList.last() - midYList.first()) / spanX).coerceIn(-0.45, 0.45) else 0.0
        } else 0.0

        val lastNode = sourceNodes.last()
        val startPoint = if (approvedCurve.isNotEmpty() && approvedCurve.last().x >= lastNode.position.x) {
            approvedCurve.last()
        } else {
            lastNode.position
        }

        // Phase aligned to continue smoothly from the last peak (+PI/2) or trough (-PI/2)
        val startPhase = if (lastNode.type == PointType.PEAK) PI / 2.0 else -PI / 2.0
        val baselineY0 = if (lastNode.type == PointType.PEAK) {
            lastNode.position.y - avgAmp
        } else {
            lastNode.position.y + avgAmp
        }

        val predicted = mutableListOf<Vec2>()
        val upperBand = mutableListOf<Vec2>()
        val lowerBand = mutableListOf<Vec2>()

        val uncertaintyFactor = computeUncertaintyFactor(validPoints, dxList, ampList)
        val maxHorizon = horizonUnits.coerceIn(4.0, 24.0)
        var x = startPoint.x
        val endX = (startPoint.x + maxHorizon).coerceAtMost(28.0)
        val dx = stepX.coerceAtLeast(0.1)

        // Ensure first predicted point equals last approved point for exact continuity
        predicted.add(startPoint)
        upperBand.add(startPoint)
        lowerBand.add(startPoint)
        x += dx

        while (x <= endX + 1e-6) {
            val dt = x - startPoint.x
            // Mild damping toward trend so long-range forecasts reflect growing uncertainty
            val damping = 1.0 / (1.0 + 0.015 * dt)
            val centerY = baselineY0 + slope * dt
            val y = centerY + (avgAmp * damping) * sin(omega * dt + startPhase)
            val spread = (0.35 + uncertaintyFactor * 0.28 * dt).coerceAtMost(avgAmp * 1.4 + 2.0)

            predicted.add(Vec2(x, y))
            upperBand.add(Vec2(x, y + spread))
            lowerBand.add(Vec2(x, y - spread))
            x += dx
        }

        // Estimate potential future exits from Ellipse and Circle using CollisionEngine
        val futureReport = CollisionEngine.analyzeAll(
            curve = predicted,
            wicks = emptyList(),
            geometry = geometry,
            tangentTolerance = 0.12
        )

        val ellipseExit = futureReport.ellipseCollisions
            .firstOrNull { it.kind == CollisionKind.EXIT }?.point
            ?: futureReport.ellipseCollisions.firstOrNull()?.point
        val circleExit = futureReport.circleCollisions
            .firstOrNull { it.kind == CollisionKind.EXIT }?.point
            ?: futureReport.circleCollisions.firstOrNull()?.point

        // Honest confidence score: strictly bounded in [0.18, 0.86]
        val confidence = computeConfidence(
            nodeCount = sourceNodes.size,
            uncertainCount = validPoints.count { it.isUncertain },
            dxList = dxList,
            ampList = ampList,
            hasGeometry = geometry.ellipse.enabled || geometry.circle.enabled,
            prevContacts = previousEllipseCollisions.size + previousCircleCollisions.size
        )

        val trendLabel = when {
            slope > 0.06 -> "صعودی با نوسان سینوسی"
            slope < -0.06 -> "نزولی با نوسان سینوسی"
            else -> "نوسانی خنثی حول محور مرکزی"
        }

        val detailMsg = buildString {
            append("پیش‌بینی احتمالی بر اساس ${sourceNodes.size} نقطه تأییدشده محاسبه شد. ")
            if (ellipseExit != null) {
                append("خروج احتمالی از بیضی در (${format2(ellipseExit.x)}, ${format2(ellipseExit.y)}) ")
            }
            if (circleExit != null) {
                append("و خروج احتمالی از دایره در (${format2(circleExit.x)}, ${format2(circleExit.y)}). ")
            }
            append("این خروجی یک برآورد تحلیلی همراه با عدم قطعیت است، نه نتیجه قطعی.")
        }

        return PredictionResult(
            hasEnoughData = true,
            message = detailMsg.trim(),
            predictedCurve = predicted,
            upperBand = upperBand,
            lowerBand = lowerBand,
            estimatedEllipseExit = ellipseExit,
            estimatedCircleExit = circleExit,
            confidence = confidence,
            trendDirection = trendLabel,
            averageAmplitude = avgAmp,
            averageHalfWavelength = avgHalfWave,
            generatedAtMs = System.currentTimeMillis()
        )
    }

    private fun deriveExtremaFromCurve(curve: List<Vec2>): List<PeakTroughPoint> {
        val out = mutableListOf<PeakTroughPoint>()
        for (i in 1 until curve.lastIndex) {
            val prev = curve[i - 1].y
            val curr = curve[i].y
            val next = curve[i + 1].y
            if (curr > prev && curr >= next) {
                out.add(PeakTroughPoint(type = PointType.PEAK, position = curve[i]))
            } else if (curr < prev && curr <= next) {
                out.add(PeakTroughPoint(type = PointType.TROUGH, position = curve[i]))
            }
        }
        return out
    }

    private fun computeUncertaintyFactor(
        points: List<PeakTroughPoint>,
        dxList: List<Double>,
        ampList: List<Double>
    ): Double {
        val dxCv = coefficientOfVariation(dxList)
        val ampCv = coefficientOfVariation(ampList)
        val uncertainRatio = if (points.isEmpty()) 0.35 else points.count { it.isUncertain }.toDouble() / points.size
        return (0.4 + dxCv + ampCv + uncertainRatio).coerceIn(0.35, 2.2)
    }

    private fun computeConfidence(
        nodeCount: Int,
        uncertainCount: Int,
        dxList: List<Double>,
        ampList: List<Double>,
        hasGeometry: Boolean,
        prevContacts: Int
    ): Float {
        var score = 0.32
        score += ((nodeCount - 2).coerceAtLeast(0) * 0.08).coerceAtMost(0.32)
        if (hasGeometry) score += 0.07
        if (prevContacts > 0) score += 0.06
        val dxCv = coefficientOfVariation(dxList)
        val ampCv = coefficientOfVariation(ampList)
        score -= (dxCv * 0.14 + ampCv * 0.12)
        score -= (uncertainCount * 0.07)
        return score.toFloat().coerceIn(0.18f, 0.86f)
    }

    private fun coefficientOfVariation(values: List<Double>): Double {
        if (values.size < 2) return 0.25
        val mean = values.average()
        if (abs(mean) < 1e-6) return 0.5
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return (sqrt(variance) / abs(mean)).coerceIn(0.0, 2.0)
    }

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 0) (s[m - 1] + s[m]) * 0.5 else s[m]
    }

    private fun format2(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
