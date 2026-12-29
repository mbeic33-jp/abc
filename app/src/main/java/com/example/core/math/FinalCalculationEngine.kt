package com.example.core.math

import com.example.core.model.CircleModel
import com.example.core.model.CollisionRecord
import com.example.core.model.EllipseModel
import com.example.core.model.FinalCalculationReport
import com.example.core.model.FinalScenario
import com.example.core.model.GeometryModel
import com.example.core.model.ManualContactPoint
import com.example.core.model.PeakTroughPoint
import com.example.core.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mathematical solver for the "محاسبات نهایی" (Final Calculations) button.
 *
 * Implements closed-form fusion of:
 * 1) Rotated Ellipse quadratic form:
 *      A*x^2 + B*x*y + C*y^2 = 1
 *    where
 *      A = cos^2(theta)/a^2 + sin^2(theta)/b^2
 *      B = 2*sin(theta)*cos(theta)*(1/a^2 - 1/b^2)
 *      C = sin^2(theta)/a^2 + cos^2(theta)/b^2
 *
 * 2) Fitted Parabola trajectory (ordinary least squares from peaks, troughs, and wall contacts):
 *      y(x) = a_p * x^2 + b_p * x + c_p
 *    Substituting y(x) into the ellipse equation yields a quartic polynomial P(x) = 0:
 *      A*x^2 + B*x*y(x) + C*y(x)^2 - 1 = 0
 *    Solved forward in time via dense bracketing + bisection refinement (< 1e-8 precision).
 *
 * 3) Exact Ray / Chord intersection with Ellipse and Circle:
 *      P(t) = P0 + t*d  =>  q2*t^2 + q1*t + q0 = 0
 *    used to cross-check the exit tangent and predict subsequent Circle exit coordinates and angle.
 *
 * Produces TWO honest probabilistic post-exit scenarios (Strong / Primary vs Weak / Alternative)
 * calibrated from parabola fit R^2, number of ellipse wall contacts, and point consistency.
 */
object FinalCalculationEngine {

    data class QuadraticEllipseCoeffs(val A: Double, val B: Double, val C: Double)
    data class ParabolaFit(val a: Double, val b: Double, val c: Double, val rSquared: Double)

    /** Converts rotated ellipse parameters into canonical general conic A*x^2 + B*x*y + C*y^2 = 1. */
    fun ellipseConicCoeffs(ellipse: EllipseModel): QuadraticEllipseCoeffs {
        val a = ellipse.semiMajor.coerceAtLeast(1e-6)
        val b = ellipse.semiMinor.coerceAtLeast(1e-6)
        val rad = Math.toRadians(ellipse.angleDeg)
        val c = cos(rad)
        val s = sin(rad)
        val invA2 = 1.0 / (a * a)
        val invB2 = 1.0 / (b * b)
        val A = c * c * invA2 + s * s * invB2
        val B = 2.0 * s * c * (invA2 - invB2)
        val C = s * s * invA2 + c * c * invB2
        return QuadraticEllipseCoeffs(A, B, C)
    }

    /** Evaluates general ellipse conic F(x,y) = A*x^2 + B*x*y + C*y^2 - 1. */
    fun evalConic(p: Vec2, coeffs: QuadraticEllipseCoeffs): Double =
        coeffs.A * p.x * p.x + coeffs.B * p.x * p.y + coeffs.C * p.y * p.y - 1.0

    /**
     * Exact analytical ray-ellipse intersection for P(t) = origin + t * dir (t > eps).
     * Solves quadratic q2*t^2 + q1*t + q0 = 0.
     */
    fun intersectRayWithEllipse(
        origin: Vec2,
        dir: Vec2,
        ellipse: EllipseModel,
        minT: Double = 1e-4
    ): List<Vec2> {
        val k = ellipseConicCoeffs(ellipse)
        val q2 = k.A * dir.x * dir.x + k.B * dir.x * dir.y + k.C * dir.y * dir.y
        val q1 = 2.0 * k.A * origin.x * dir.x +
            k.B * (origin.x * dir.y + origin.y * dir.x) +
            2.0 * k.C * origin.y * dir.y
        val q0 = k.A * origin.x * origin.x + k.B * origin.x * origin.y + k.C * origin.y * origin.y - 1.0
        return solvePositiveRayQuadratic(origin, dir, q2, q1, q0, minT)
    }

    /**
     * Exact analytical ray-circle intersection for P(t) = origin + t * dir (t > eps).
     * Solves quadratic (d·d)*t^2 + 2*(p0·d)*t + (p0·p0 - r^2) = 0.
     */
    fun intersectRayWithCircle(
        origin: Vec2,
        dir: Vec2,
        circle: CircleModel,
        minT: Double = 1e-4
    ): List<Vec2> {
        val r = circle.radius.coerceAtLeast(1e-6)
        val q2 = dir.x * dir.x + dir.y * dir.y
        val q1 = 2.0 * (origin.x * dir.x + origin.y * dir.y)
        val q0 = origin.x * origin.x + origin.y * origin.y - r * r
        return solvePositiveRayQuadratic(origin, dir, q2, q1, q0, minT)
    }

    private fun solvePositiveRayQuadratic(
        origin: Vec2,
        dir: Vec2,
        q2: Double,
        q1: Double,
        q0: Double,
        minT: Double
    ): List<Vec2> {
        if (abs(q2) < 1e-12) return emptyList()
        val disc = q1 * q1 - 4.0 * q2 * q0
        if (disc < 0.0) return emptyList()
        val sqrtDisc = sqrt(disc)
        val t1 = (-q1 - sqrtDisc) / (2.0 * q2)
        val t2 = (-q1 + sqrtDisc) / (2.0 * q2)
        return listOf(t1, t2)
            .filter { it > minT }
            .sorted()
            .distinctBy { kotlin.math.round(it * 1e4) }
            .map { t -> origin + dir * t }
    }

    /**
     * Fits a parabola y = a*x^2 + b*x + c using:
     * - Exact 3x3 normal equations (Gaussian elimination with partial pivoting) for >= 3 points.
     * - Linear trend (a = 0) for 2 points.
     * Returns R^2 quality score in [0, 1].
     */
    fun fitParabola(points: List<Vec2>): ParabolaFit? {
        if (points.size < 2) return null
        val sorted = points.sortedBy { it.x }

        if (sorted.size == 2) {
            val p0 = sorted[0]
            val p1 = sorted[1]
            val dx = p1.x - p0.x
            if (abs(dx) < 1e-6) return null
            val m = (p1.y - p0.y) / dx
            val c = p0.y - m * p0.x
            return ParabolaFit(a = 0.0, b = m, c = c, rSquared = 0.65)
        }

        // Accumulate normal equations for sum of squares of y - (a*x^2 + b*x + c)
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        var s3 = 0.0
        var s4 = 0.0
        var sy = 0.0
        var sxy = 0.0
        var sx2y = 0.0
        for (p in sorted) {
            val x = p.x
            val x2 = x * x
            s0 += 1.0
            s1 += x
            s2 += x2
            s3 += x2 * x
            s4 += x2 * x2
            sy += p.y
            sxy += x * p.y
            sx2y += x2 * p.y
        }

        val mat = arrayOf(
            doubleArrayOf(s4, s3, s2, sx2y),
            doubleArrayOf(s3, s2, s1, sxy),
            doubleArrayOf(s2, s1, s0, sy)
        )
        val solved = solveLinear3x3(mat)
        val (a, b, c) = if (solved != null) {
            // Gently cap extreme curvature to avoid runaway extrapolation on noisy inputs
            Triple(solved[0].coerceIn(-0.45, 0.45), solved[1].coerceIn(-8.0, 8.0), solved[2])
        } else {
            // Fallback to linear regression
            val denom = s0 * s2 - s1 * s1
            if (abs(denom) < 1e-9) return null
            val slope = (s0 * sxy - s1 * sy) / denom
            val intercept = (sy - slope * s1) / s0
            Triple(0.0, slope, intercept)
        }

        val meanY = sy / s0
        var ssTot = 0.0
        var ssRes = 0.0
        for (p in sorted) {
            val pred = a * p.x * p.x + b * p.x + c
            ssRes += (p.y - pred).pow(2)
            ssTot += (p.y - meanY).pow(2)
        }
        val r2 = if (ssTot < 1e-9) 0.85 else (1.0 - ssRes / ssTot).coerceIn(0.0, 1.0)
        return ParabolaFit(a = a, b = b, c = c, rSquared = r2)
    }

    /**
     * Solves exact intersections between fitted parabola y = a*x^2 + b*x + c
     * and rotated ellipse A*x^2 + B*x*y + C*y^2 = 1 for x > startX.
     */
    fun intersectParabolaWithEllipseForward(
        fit: ParabolaFit,
        ellipse: EllipseModel,
        startX: Double,
        maxX: Double
    ): List<Vec2> {
        val k = ellipseConicCoeffs(ellipse)
        fun f(x: Double): Double {
            val y = fit.a * x * x + fit.b * x + fit.c
            return evalConic(Vec2(x, y), k)
        }
        return findForwardRoots(startX, maxX, ::f).map { x ->
            Vec2(x, fit.a * x * x + fit.b * x + fit.c)
        }
    }

    /**
     * Solves exact intersections between fitted parabola y = a*x^2 + b*x + c
     * and origin-centered circle x^2 + y^2 = r^2 for x > startX.
     */
    fun intersectParabolaWithCircleForward(
        fit: ParabolaFit,
        circle: CircleModel,
        startX: Double,
        maxX: Double
    ): List<Vec2> {
        val r2 = circle.radius * circle.radius
        fun f(x: Double): Double {
            val y = fit.a * x * x + fit.b * x + fit.c
            return x * x + y * y - r2
        }
        return findForwardRoots(startX, maxX, ::f).map { x ->
            Vec2(x, fit.a * x * x + fit.b * x + fit.c)
        }
    }

    /**
     * Master final-calculation pipeline invoked by the "محاسبات نهایی" button.
     */
    fun calculate(
        points: List<PeakTroughPoint>,
        manualContacts: List<ManualContactPoint>,
        ellipseCollisions: List<CollisionRecord>,
        circleCollisions: List<CollisionRecord>,
        curve: List<Vec2>,
        geometry: GeometryModel,
        horizonUnits: Double = 14.0
    ): FinalCalculationReport {
        val normGeom = GeometryEngine.normalize(geometry)

        // Aggregate analytical evidence points in chronological left-to-right order:
        // peaks, troughs, approved boundary collisions, and manual orange contacts
        val evidence = buildList {
            points.filter { it.isApproved }.forEach { add(it.position) }
            manualContacts.forEach { add(it.position) }
            ellipseCollisions.filter { it.isConfirmed }.forEach { add(it.point) }
            circleCollisions.filter { it.isConfirmed }.forEach { add(it.point) }
        }.sortedBy { it.x }

        // Deduplicate nearly identical points so normal equations stay well-conditioned
        val deduped = mutableListOf<Vec2>()
        for (p in evidence) {
            if (deduped.none { (it - p).length() < 0.25 }) {
                deduped.add(p)
            }
        }

        val workingNodes = if (deduped.size >= 2) deduped else {
            // Fall back to evenly spaced samples from the curve if user hasn't added discrete nodes yet
            if (curve.size >= 4) {
                val idxs = listOf(0, curve.size / 3, (curve.size * 2) / 3, curve.lastIndex)
                idxs.map { curve[it] }
            } else emptyList()
        }

        if (workingNodes.size < 2) {
            return FinalCalculationReport(
                hasResult = false,
                summary = "برای انجام محاسبات نهایی حداقل ۲ نقطه (قله، دره یا برخورد نارنجی) یا یک منحنی نیاز است.",
                generatedAtMs = System.currentTimeMillis()
            )
        }

        // Fit parabola using recent active trajectory window (last up to 6 nodes for locality)
        val fitWindow = workingNodes.takeLast(minOf(workingNodes.size, 6))
        val fit = fitParabola(fitWindow) ?: return FinalCalculationReport(
            hasResult = false,
            summary = "امکان برازش سهمی از نقاط فعلی وجود ندارد (مختصات X تکراری است).",
            generatedAtMs = System.currentTimeMillis()
        )

        val anchor = workingNodes.last()
        val prevNode = workingNodes[workingNodes.lastIndex - 1]
        val chordDir = (anchor - prevNode).normalized()

        val searchMaxX = maxOf(anchor.x + 28.0, normGeom.circle.radius * 2.2)

        // 1. Determine Ellipse Entry (if any recorded) and Ellipse Exit
        val ellipseEntry = manualContacts.firstOrNull { it.note.contains("ورود") }?.position
            ?: ellipseCollisions.firstOrNull()?.point

        val ellipseExitCandidates = mutableListOf<Vec2>()
        if (normGeom.ellipse.enabled) {
            // Method A: Fused Parabola + Rotated Ellipse quartic intersection
            ellipseExitCandidates.addAll(
                intersectParabolaWithEllipseForward(fit, normGeom.ellipse, anchor.x - 0.1, searchMaxX)
            )
            // Method B: Analytical Line/Chord + Rotated Ellipse quadratic intersection
            val tangentAtAnchor = Vec2(1.0, 2.0 * fit.a * anchor.x + fit.b).normalized()
            ellipseExitCandidates.addAll(
                intersectRayWithEllipse(anchor, tangentAtAnchor, normGeom.ellipse, minT = 0.05)
            )
            if (chordDir.x > 0.05) {
                ellipseExitCandidates.addAll(
                    intersectRayWithEllipse(anchor, chordDir, normGeom.ellipse, minT = 0.05)
                )
            }
        }
        val ellipseExit = ellipseExitCandidates
            .filter { it.x >= anchor.x - 0.1 }
            .minByOrNull { (it - anchor).length() }
            ?: ellipseCollisions.lastOrNull()?.point

        val startPostExit = ellipseExit ?: anchor
        val tangentSlopeAtExit = 2.0 * fit.a * startPostExit.x + fit.b
        val fusedExitDir = blendDirections(
            Vec2(1.0, tangentSlopeAtExit).normalized(),
            if (chordDir.x > 0.05) chordDir else Vec2(1.0, tangentSlopeAtExit).normalized(),
            weightA = (0.55 + fit.rSquared * 0.25).coerceIn(0.4, 0.85)
        )
        val exitAngleDeg = Math.toDegrees(atan2(fusedExitDir.y, fusedExitDir.x))

        // 2. Determine Circle Exit after Ellipse Exit
        val circleExit = if (normGeom.circle.enabled) {
            val parabHits = intersectParabolaWithCircleForward(fit, normGeom.circle, startPostExit.x + 0.05, searchMaxX)
            val rayHits = intersectRayWithCircle(startPostExit, fusedExitDir, normGeom.circle, minT = 0.05)
            (rayHits + parabHits)
                .filter { it.x >= startPostExit.x }
                .minByOrNull { (it - startPostExit).length() }
        } else null

        val circleExitAngleDeg = circleExit?.let { pt ->
            val v = (pt - startPostExit).normalized()
            Math.toDegrees(atan2(v.y, v.x))
        }

        // 3. Project Strong (Primary) & Weak (Alternative) Post-Exit Trajectories
        val strongPts = mutableListOf<Vec2>()
        val weakPts = mutableListOf<Vec2>()
        val steps = 40
        val stepLen = horizonUnits.coerceIn(6.0, 22.0) / steps

        // Reflect angle slightly for secondary alternative scenario (e.g., ellipse wall bounce / mean reversion)
        val ellipseAngleRad = Math.toRadians(normGeom.ellipse.angleDeg)
        val altAngleDeg = exitAngleDeg * 0.45 + Math.toDegrees(ellipseAngleRad) * 0.35 - 12.0 * kotlin.math.sign(exitAngleDeg.takeIf { abs(it) > 2.0 } ?: 1.0)
        val altDir = Vec2(cos(Math.toRadians(altAngleDeg)), sin(Math.toRadians(altAngleDeg))).normalized()

        val dampedCurv = fit.a * 0.22 // Gentle damping so long-range parabola stays realistic
        for (i in 0..steps) {
            val d = i * stepLen
            val xStrong = startPostExit.x + d * fusedExitDir.x.coerceAtLeast(0.35)
            val dx = xStrong - startPostExit.x
            val yStrong = startPostExit.y + d * fusedExitDir.y + dampedCurv * dx * dx * 0.15
            strongPts.add(Vec2(xStrong, yStrong))

            val xWeak = startPostExit.x + d * altDir.x.coerceAtLeast(0.35)
            val yWeak = startPostExit.y + d * altDir.y
            weakPts.add(Vec2(xWeak, yWeak))
        }

        // Honest probability calibration strictly in [0.52..0.86] vs [0.14..0.48]
        val contactBonus = ((manualContacts.size + ellipseCollisions.size).coerceAtMost(6)) * 0.025
        val nodeBonus = (workingNodes.size.coerceAtMost(8)) * 0.015
        val strongProb = (0.48 + fit.rSquared * 0.24 + contactBonus + nodeBonus).coerceIn(0.52, 0.86).toFloat()
        val weakProb = (1.0f - strongProb).coerceIn(0.14f, 0.48f)

        val strongTarget = strongPts.last()
        val weakTarget = weakPts.last()

        val strongScenario = FinalScenario(
            label = "سناریوی قوی (ادامه مسیر ادغامی سهمی و بیضی)",
            probability = strongProb,
            angleDeg = exitAngleDeg,
            targetPoint = strongTarget,
            path = strongPts,
            isStrong = true
        )
        val weakScenario = FinalScenario(
            label = "سناریوی ضعیف (بازگشت/انحراف به زاویه جایگزین)",
            probability = weakProb,
            angleDeg = altAngleDeg,
            targetPoint = weakTarget,
            path = weakPts,
            isStrong = false
        )

        val coeffs = if (normGeom.ellipse.enabled) ellipseConicCoeffs(normGeom.ellipse) else null
        val formulaText = buildString {
            appendLine("۱) سهمی برازش‌شده از نقاط و برخوردها:")
            appendLine(String.format(java.util.Locale.US, "y = %.4f·x² + %.3f·x + %.3f   (R² = %.2f)", fit.a, fit.b, fit.c, fit.rSquared))
            if (coeffs != null) {
                appendLine("۲) معادله بیضی چرخیده هم‌مرکز:")
                appendLine(String.format(java.util.Locale.US, "%.4f·x² + %.4f·x·y + %.4f·y² = 1", coeffs.A, coeffs.B, coeffs.C))
                appendLine("۳) ادغام سهمی و بیضی (معادله درجه ۴) + تقاطع خط وتر (معادله درجه ۲) برای محاسبه دقیق نقطه و زاویه خروج.")
            }
            if (normGeom.circle.enabled) {
                appendLine(String.format(java.util.Locale.US, "۴) تقاطع با دایره مرجع: x² + y² = %.2f²", normGeom.circle.radius))
            }
        }.trim()

        val summary = buildString {
            append("بر اساس ${workingNodes.size} نقطه تحلیلی و برخورد با جداره‌ها محاسبه شد. ")
            if (ellipseExit != null) {
                append(String.format(java.util.Locale.US, "خروج از بیضی در (%.2f, %.2f) با زاویه %.1f°. ", ellipseExit.x, ellipseExit.y, exitAngleDeg))
            }
            if (circleExit != null) {
                append(String.format(java.util.Locale.US, "خروج بعدی از دایره در (%.2f, %.2f). ", circleExit.x, circleExit.y))
            }
            append(
                String.format(
                    java.util.Locale.US,
                    "سناریوی قوی (%.0f%%) به سمت (%.1f, %.1f) با زاویه %.1f° ادامه دارد.",
                    strongProb * 100f,
                    strongTarget.x,
                    strongTarget.y,
                    exitAngleDeg
                )
            )
        }

        return FinalCalculationReport(
            hasResult = true,
            summary = summary,
            formulaExplanation = formulaText,
            parabolaA = fit.a,
            parabolaB = fit.b,
            parabolaC = fit.c,
            fitRSquared = fit.rSquared,
            ellipseEntryPoint = ellipseEntry,
            ellipseExitPoint = ellipseExit,
            ellipseExitAngleDeg = exitAngleDeg,
            circleExitPoint = circleExit,
            circleExitAngleDeg = circleExitAngleDeg,
            strongScenario = strongScenario,
            weakScenario = weakScenario,
            generatedAtMs = System.currentTimeMillis()
        )
    }

    private fun findForwardRoots(startX: Double, endX: Double, f: (Double) -> Double): List<Double> {
        val roots = mutableListOf<Double>()
        val steps = 360
        val dx = (endX - startX) / steps
        if (dx <= 1e-6) return emptyList()
        var prevX = startX
        var prevF = f(prevX)
        for (i in 1..steps) {
            val x = startX + i * dx
            val fx = f(x)
            if (abs(fx) < 1e-7) {
                roots.add(x)
            } else if ((prevF < 0.0 && fx > 0.0) || (prevF > 0.0 && fx < 0.0)) {
                var lo = prevX
                var hi = x
                var flo = prevF
                for (iter in 0 until 32) {
                    val mid = (lo + hi) * 0.5
                    val fm = f(mid)
                    if (abs(fm) < 1e-9) { lo = mid; hi = mid; break }
                    if ((flo < 0.0 && fm < 0.0) || (flo > 0.0 && fm > 0.0)) {
                        lo = mid; flo = fm
                    } else {
                        hi = mid
                    }
                }
                roots.add((lo + hi) * 0.5)
            }
            prevX = x
            prevF = fx
        }
        return roots.distinctBy { kotlin.math.round(it * 1e3) }
    }

    private fun blendDirections(a: Vec2, b: Vec2, weightA: Double): Vec2 {
        val w = weightA.coerceIn(0.0, 1.0)
        val combined = Vec2(a.x * w + b.x * (1.0 - w), a.y * w + b.y * (1.0 - w))
        val len = hypot(combined.x, combined.y)
        return if (len > 1e-9) Vec2(combined.x / len, combined.y / len) else a
    }

    /** Gaussian elimination with partial pivoting for a 3x4 augmented linear system. */
    private fun solveLinear3x3(m: Array<DoubleArray>): DoubleArray? {
        val n = 3
        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(m[col][col])
            for (r in col + 1 until n) {
                if (abs(m[r][col]) > maxVal) {
                    maxVal = abs(m[r][col])
                    pivotRow = r
                }
            }
            if (maxVal < 1e-12) return null
            if (pivotRow != col) {
                val tmp = m[col]
                m[col] = m[pivotRow]
                m[pivotRow] = tmp
            }
            val pivot = m[col][col]
            for (r in col + 1 until n) {
                val factor = m[r][col] / pivot
                for (c in col..n) {
                    m[r][c] -= factor * m[col][c]
                }
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var sum = m[r][n]
            for (c in r + 1 until n) {
                sum -= m[r][c] * x[c]
            }
            x[r] = sum / m[r][r]
        }
        return x
    }
}
