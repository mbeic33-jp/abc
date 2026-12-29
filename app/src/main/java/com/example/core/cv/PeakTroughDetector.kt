package com.example.core.cv

import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.Vec2
import kotlin.math.abs

/**
 * Extracts candidate Peaks and Troughs from an extracted curve polyline,
 * scoring confidence via prominence and flagging uncertain detections for user review.
 */
object PeakTroughDetector {

    fun detect(
        curve: List<Vec2>,
        minProminenceFraction: Double = 0.08,
        minSeparationFraction: Double = 0.04
    ): List<PeakTroughPoint> {
        if (curve.size < 5) return emptyList()

        val minY = curve.minOf { it.y }
        val maxY = curve.maxOf { it.y }
        val spanY = (maxY - minY).coerceAtLeast(1e-4)
        val minX = curve.first().x
        val maxX = curve.last().x
        val spanX = (maxX - minX).coerceAtLeast(1e-4)

        val minProm = spanY * minProminenceFraction
        val minSepX = spanX * minSeparationFraction

        val raw = mutableListOf<PeakTroughPoint>()
        val window = 2

        for (i in window until curve.size - window) {
            val curr = curve[i]
            val isPeak = (i - window..i + window).all { it == i || curr.y >= curve[it].y } &&
                (curr.y > curve[i - 1].y || curr.y > curve[i + 1].y)
            val isTrough = (i - window..i + window).all { it == i || curr.y <= curve[it].y } &&
                (curr.y < curve[i - 1].y || curr.y < curve[i + 1].y)

            if (!isPeak && !isTrough) continue

            val type = if (isPeak) PointType.PEAK else PointType.TROUGH
            val prominence = estimateProminence(curve, i, isPeak)
            if (prominence < minProm * 0.65) continue

            val conf = (0.45 + 0.50 * (prominence / (spanY * 0.45)).coerceIn(0.0, 1.0)).toFloat()
                .coerceIn(0.42f, 0.95f)
            val isUncertain = prominence < minProm * 1.25 || conf < 0.68f

            raw.add(
                PeakTroughPoint(
                    type = type,
                    position = curr,
                    confidence = conf,
                    isUncertain = isUncertain,
                    isApproved = !isUncertain,
                    source = "auto",
                    note = if (isUncertain) "تشخیص خودکار با برجستگی کم — نیازمند بررسی دستی" else "تشخیص خودکار منحنی"
                )
            )
        }

        // Enforce minimum horizontal separation and alternating Peak -> Trough -> Peak order
        val filtered = mutableListOf<PeakTroughPoint>()
        for (cand in raw.sortedBy { it.position.x }) {
            val prev = filtered.lastOrNull()
            if (prev == null) {
                filtered.add(cand)
                continue
            }
            if (abs(cand.position.x - prev.position.x) < minSepX) {
                // Keep stronger candidate
                if (cand.confidence > prev.confidence) {
                    filtered[filtered.lastIndex] = cand
                }
            } else if (cand.type == prev.type) {
                // Keep more extreme peak or deeper trough
                val replace = if (cand.type == PointType.PEAK) {
                    cand.position.y > prev.position.y
                } else {
                    cand.position.y < prev.position.y
                }
                if (replace) {
                    filtered[filtered.lastIndex] = cand
                }
            } else {
                filtered.add(cand)
            }
        }

        return filtered.mapIndexed { index, pt -> pt.copy(orderIndex = index) }
    }

    private fun estimateProminence(curve: List<Vec2>, index: Int, isPeak: Boolean): Double {
        val y = curve[index].y
        val reach = minOf(18, curve.size / 3).coerceAtLeast(3)
        val leftSlice = curve.subList(maxOf(0, index - reach), index)
        val rightSlice = curve.subList(index + 1, minOf(curve.size, index + reach + 1))

        return if (isPeak) {
            val leftMin = leftSlice.minOfOrNull { it.y } ?: y
            val rightMin = rightSlice.minOfOrNull { it.y } ?: y
            minOf(y - leftMin, y - rightMin).coerceAtLeast(0.0)
        } else {
            val leftMax = leftSlice.maxOfOrNull { it.y } ?: y
            val rightMax = rightSlice.maxOfOrNull { it.y } ?: y
            minOf(leftMax - y, rightMax - y).coerceAtLeast(0.0)
        }
    }
}
