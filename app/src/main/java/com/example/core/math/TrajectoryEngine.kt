package com.example.core.math

import com.example.core.model.GeometryModel
import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.SineWaveModel
import com.example.core.model.Vec2
import com.example.core.model.WaveInitialDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Curve and Trajectory Engine implementing:
 * 1) Continuous sinusoidal trajectories with strictly non-decreasing forward time X.
 * 2) Phase-continuous boundary reflection model:
 *    At reflection point x_hit with local phase alpha = omega * x_hit + phi:
 *      phi' = PI - alpha - omega * x_hit
 *    Because sin(PI - alpha) == sin(alpha), position continuity is exact,
 *    while cos(PI - alpha) == -cos(alpha) reverses vertical propagation direction
 *    preserving amplitude A and wavelength lambda without discontinuous jumps.
 * 3) Constrained Cubic Hermite Spline (C1 extrema-preserving interpolation)
 *    for Peak 1 -> Trough 1 -> Peak 2 -> Trough 2..., guaranteeing:
 *    - Exact pass-through at EVERY user-specified Peak/Trough coordinate.
 *    - C0 positional continuity and C1 slope continuity (zero derivative at extrema).
 *    - No overshoot beyond user coordinates.
 */
object TrajectoryEngine {

    /** Generates a continuous sinusoidal wave with optional phase-continuous boundary reflections. */
    fun generateSineWave(
        model: SineWaveModel,
        geometry: GeometryModel? = null,
        stepX: Double = 0.08,
        maxReflections: Int = 8
    ): SineTrajectoryResult {
        if (!model.enabled || model.wavelength <= 1e-4 || model.endX <= model.startX) {
            return SineTrajectoryResult(emptyList(), emptyList())
        }

        val omega = (2.0 * PI) / model.wavelength
        val amp = abs(model.amplitude)
        val basePhase = Math.toRadians(model.phaseDeg)
        var currentPhase = if (model.initialDirection == WaveInitialDirection.FALLING) {
            PI - basePhase
        } else {
            basePhase
        }
        // Shift phase so phase = basePhase directly applies at startX
        currentPhase -= omega * model.startX

        val dx = stepX.coerceAtLeast(0.02)
        val points = mutableListOf<Vec2>()
        val reflections = mutableListOf<Vec2>()

        var x = model.startX
        var reflectionCount = 0
        var prevDistEllipse = Double.NaN
        var prevDistCircle = Double.NaN
        var cooldownSteps = 0

        val useEllipseReflect = model.reflectOnEllipse && geometry?.ellipse?.enabled == true
        val useCircleReflect = model.reflectOnCircle && geometry?.circle?.enabled == true

        while (x <= model.endX + 1e-9) {
            val clampedX = x.coerceAtMost(model.endX)
            val y = model.yOffset + amp * sin(omega * clampedX + currentPhase)
            val pt = Vec2(clampedX, y)
            points.add(pt)

            if (cooldownSteps > 0) cooldownSteps--

            var reflectedHere = false
            if (cooldownSteps == 0 && reflectionCount < maxReflections) {
                if (useEllipseReflect && geometry != null) {
                    val d = GeometryEngine.ellipseImplicit(pt, geometry.ellipse)
                    if (!prevDistEllipse.isNaN() && prevDistEllipse < 0.0 && d >= 0.0) {
                        // Phase-continuous reflection preserving position, amplitude, and wavelength
                        val alpha = omega * clampedX + currentPhase
                        currentPhase = (PI - alpha) - omega * clampedX
                        reflections.add(pt)
                        reflectionCount++
                        cooldownSteps = 4
                        reflectedHere = true
                    }
                    prevDistEllipse = d
                }
                if (!reflectedHere && useCircleReflect && geometry != null) {
                    val d = GeometryEngine.circleImplicit(pt, geometry.circle)
                    if (!prevDistCircle.isNaN() && prevDistCircle < 0.0 && d >= 0.0) {
                        val alpha = omega * clampedX + currentPhase
                        currentPhase = (PI - alpha) - omega * clampedX
                        reflections.add(pt)
                        reflectionCount++
                        cooldownSteps = 4
                    }
                    prevDistCircle = d
                }
            } else {
                if (useEllipseReflect && geometry != null) {
                    prevDistEllipse = GeometryEngine.ellipseImplicit(pt, geometry.ellipse)
                }
                if (useCircleReflect && geometry != null) {
                    prevDistCircle = GeometryEngine.circleImplicit(pt, geometry.circle)
                }
            }

            if (clampedX >= model.endX) break
            x += dx
        }

        return SineTrajectoryResult(points, reflections)
    }

    /**
     * Orders points in strict alternating sequence when possible:
     * Peak 1 -> Trough 1 -> Peak 2 -> Trough 2 -> Peak 3 -> Trough 3...
     * Preserves left-to-right time order within each category.
     */
    fun orderAlternatingPeaksAndTroughs(points: List<PeakTroughPoint>): List<PeakTroughPoint> {
        if (points.size <= 1) return points.mapIndexed { idx, p -> p.copy(orderIndex = idx) }
        val sortedPeaks = points.filter { it.type == PointType.PEAK }.sortedBy { it.position.x }
        val sortedTroughs = points.filter { it.type == PointType.TROUGH }.sortedBy { it.position.x }
        val result = mutableListOf<PeakTroughPoint>()
        val maxPairs = maxOf(sortedPeaks.size, sortedTroughs.size)
        var order = 0
        for (i in 0 until maxPairs) {
            if (i < sortedPeaks.size) {
                result.add(sortedPeaks[i].copy(orderIndex = order++))
            }
            if (i < sortedTroughs.size) {
                result.add(sortedTroughs[i].copy(orderIndex = order++))
            }
        }
        return result
    }

    /**
     * Interpolates Peak/Trough points using a C1 Constrained Cubic Hermite Spline:
     * - Tangent slope m_i = 0.0 at every peak and trough node.
     * - Strictly passes through every specified coordinate without modifying it.
     * - Guarantees no artificial overshoot above peaks or below troughs.
     *
     * Formula on normalized u in [0, 1] with h_00(u) = 2u^3 - 3u^2 + 1, h_01(u) = -2u^3 + 3u^2:
     *   P(u) = (1 - s(u)) * P_i + s(u) * P_{i+1},  where s(u) = 3u^2 - 2u^3
     *   x(u) = x_i + u * (x_{i+1} - x_i)  (strictly monotonic when x_{i+1} > x_i)
     *
     * Note: Using cosine-matched smooth Hermite easing gives C1 slope=0 at every extremum
     * and resembles true sinusoidal wave half-cycles!
     */
    fun interpolatePeaksAndTroughs(
        points: List<PeakTroughPoint>,
        samplesPerSegment: Int = 36
    ): List<Vec2> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return listOf(points.first().position)

        // Sort strictly by forward time order (X), preserving exact specified coordinates
        val ordered = points.sortedWith(compareBy({ it.position.x }, { it.orderIndex }))
        val out = mutableListOf<Vec2>()
        val steps = samplesPerSegment.coerceAtLeast(8)

        for (i in 0 until ordered.lastIndex) {
            val p0 = ordered[i].position
            val p1 = ordered[i + 1].position
            for (s in 0 until steps) {
                val u = s.toDouble() / steps
                // Smooth Hermite basis with zero tangent at both endpoints (no overshoot!)
                val h = u * u * (3.0 - 2.0 * u)
                val x = p0.x + u * (p1.x - p0.x)
                val y = p0.y + h * (p1.y - p0.y)
                out.add(Vec2(x, y))
            }
        }
        // Append final node verbatim so endpoint matches user's exact coordinate
        out.add(ordered.last().position)
        return out
    }
}

data class SineTrajectoryResult(
    val points: List<Vec2>,
    val reflectionPoints: List<Vec2>
)
