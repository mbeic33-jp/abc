package com.example.core.math

import com.example.core.model.CandleWick
import com.example.core.model.CircleModel
import com.example.core.model.CollisionKind
import com.example.core.model.CollisionRecord
import com.example.core.model.CollisionSource
import com.example.core.model.CollisionTarget
import com.example.core.model.EllipseModel
import com.example.core.model.GeometryModel
import com.example.core.model.Vec2
import com.example.core.model.WickSide
import kotlin.math.abs

/**
 * Exact geometric Collision Engine.
 *
 * CRITICAL ANALYTICAL RULE:
 * - Evaluates the ENTIRE extracted curve path (not just peaks/troughs).
 * - Candle collisions accept ONLY [CandleWick] objects (upper/lower shadows independently).
 *   Candle bodies are structurally excluded from the API.
 * - Uses sign-change detection + 32-iteration bisection root refinement down to < 1e-6 accuracy.
 * - Keeps Circle and Ellipse collision records strictly separated.
 */
object CollisionEngine {

    data class CollisionReport(
        val ellipseCollisions: List<CollisionRecord>,
        val circleCollisions: List<CollisionRecord>
    )

    /**
     * Calculates all geometric intersections/contacts for:
     * 1) Full curve polyline
     * 2) Approved candle wicks ONLY (never candle bodies)
     */
    fun analyzeAll(
        curve: List<Vec2>,
        wicks: List<CandleWick>,
        geometry: GeometryModel,
        tangentTolerance: Double = 0.12
    ): CollisionReport {
        val ellipseRecords = mutableListOf<CollisionRecord>()
        val circleRecords = mutableListOf<CollisionRecord>()

        if (geometry.ellipse.enabled) {
            if (curve.size >= 2) {
                ellipseRecords.addAll(
                    findPolylineCollisions(
                        polyline = curve,
                        target = CollisionTarget.ELLIPSE,
                        source = CollisionSource.CURVE,
                        referenceId = "curve",
                        isUncertain = false,
                        tolerance = tangentTolerance,
                        signedDist = { GeometryEngine.ellipseSignedDistance(it, geometry.ellipse) },
                        implicitFn = { GeometryEngine.ellipseImplicit(it, geometry.ellipse) }
                    )
                )
            }
            for (wick in wicks.filter { it.isApproved }) {
                val source = if (wick.side == WickSide.UPPER) {
                    CollisionSource.UPPER_WICK
                } else {
                    CollisionSource.LOWER_WICK
                }
                ellipseRecords.addAll(
                    findPolylineCollisions(
                        polyline = listOf(wick.start, wick.end),
                        target = CollisionTarget.ELLIPSE,
                        source = source,
                        referenceId = wick.id,
                        isUncertain = wick.isUncertain,
                        tolerance = tangentTolerance,
                        signedDist = { GeometryEngine.ellipseSignedDistance(it, geometry.ellipse) },
                        implicitFn = { GeometryEngine.ellipseImplicit(it, geometry.ellipse) }
                    )
                )
            }
        }

        if (geometry.circle.enabled) {
            if (curve.size >= 2) {
                circleRecords.addAll(
                    findPolylineCollisions(
                        polyline = curve,
                        target = CollisionTarget.CIRCLE,
                        source = CollisionSource.CURVE,
                        referenceId = "curve",
                        isUncertain = false,
                        tolerance = tangentTolerance,
                        signedDist = { GeometryEngine.circleSignedDistance(it, geometry.circle) },
                        implicitFn = { GeometryEngine.circleImplicit(it, geometry.circle) }
                    )
                )
            }
            for (wick in wicks.filter { it.isApproved }) {
                val source = if (wick.side == WickSide.UPPER) {
                    CollisionSource.UPPER_WICK
                } else {
                    CollisionSource.LOWER_WICK
                }
                circleRecords.addAll(
                    findPolylineCollisions(
                        polyline = listOf(wick.start, wick.end),
                        target = CollisionTarget.CIRCLE,
                        source = source,
                        referenceId = wick.id,
                        isUncertain = wick.isUncertain,
                        tolerance = tangentTolerance,
                        signedDist = { GeometryEngine.circleSignedDistance(it, geometry.circle) },
                        implicitFn = { GeometryEngine.circleImplicit(it, geometry.circle) }
                    )
                )
            }
        }

        return CollisionReport(
            ellipseCollisions = deduplicateAndOrder(ellipseRecords),
            circleCollisions = deduplicateAndOrder(circleRecords)
        )
    }

    /** Convenience method for finding exact intersections between a segment and an ellipse. */
    fun intersectSegmentWithEllipse(
        p0: Vec2,
        p1: Vec2,
        ellipse: EllipseModel,
        tolerance: Double = 0.08
    ): List<Vec2> {
        return findPolylineCollisions(
            polyline = listOf(p0, p1),
            target = CollisionTarget.ELLIPSE,
            source = CollisionSource.CURVE,
            referenceId = "seg",
            isUncertain = false,
            tolerance = tolerance,
            signedDist = { GeometryEngine.ellipseSignedDistance(it, ellipse) },
            implicitFn = { GeometryEngine.ellipseImplicit(it, ellipse) }
        ).map { it.point }
    }

    /** Convenience method for finding exact intersections between a segment and a circle. */
    fun intersectSegmentWithCircle(
        p0: Vec2,
        p1: Vec2,
        circle: CircleModel,
        tolerance: Double = 0.08
    ): List<Vec2> {
        return findPolylineCollisions(
            polyline = listOf(p0, p1),
            target = CollisionTarget.CIRCLE,
            source = CollisionSource.CURVE,
            referenceId = "seg",
            isUncertain = false,
            tolerance = tolerance,
            signedDist = { GeometryEngine.circleSignedDistance(it, circle) },
            implicitFn = { GeometryEngine.circleImplicit(it, circle) }
        ).map { it.point }
    }

    private fun findPolylineCollisions(
        polyline: List<Vec2>,
        target: CollisionTarget,
        source: CollisionSource,
        referenceId: String,
        isUncertain: Boolean,
        tolerance: Double,
        signedDist: (Vec2) -> Double,
        implicitFn: (Vec2) -> Double
    ): List<CollisionRecord> {
        val found = mutableListOf<CollisionRecord>()
        if (polyline.size < 2) return found

        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val segDir = (b - a).normalized()
            val fa = implicitFn(a)
            val fb = implicitFn(b)
            val da = signedDist(a)
            val db = signedDist(b)

            // Exact sign-change crossing: guaranteed true geometric intersection!
            if ((fa < 0.0 && fb > 0.0) || (fa > 0.0 && fb < 0.0)) {
                val root = bisectRoot(a, b, implicitFn)
                val kind = if (fa > 0.0 && fb < 0.0) CollisionKind.ENTRY else CollisionKind.EXIT
                found.add(
                    CollisionRecord(
                        target = target,
                        source = source,
                        kind = kind,
                        point = root,
                        direction = segDir,
                        orderIndex = found.size,
                        isConfirmed = !isUncertain,
                        isUncertain = isUncertain,
                        referenceId = referenceId,
                        note = buildNote(target, source, kind, isUncertain)
                    )
                )
            } else {
                // Check for exact endpoint contact or grazing tangency along segment
                if (abs(da) <= 1e-4) {
                    val kind = when {
                        db < -1e-4 -> CollisionKind.ENTRY
                        db > 1e-4 -> CollisionKind.EXIT
                        else -> CollisionKind.TANGENT
                    }
                    found.add(
                        CollisionRecord(
                            target = target,
                            source = source,
                            kind = kind,
                            point = a,
                            direction = segDir,
                            orderIndex = found.size,
                            isConfirmed = !isUncertain,
                            isUncertain = isUncertain,
                            referenceId = referenceId,
                            note = buildNote(target, source, kind, isUncertain)
                        )
                    )
                } else {
                    // Minimize |signedDist| along the segment via ternary search to catch true tangency
                    val closestPt = minimizeAbsDist(a, b, signedDist)
                    val closestDist = abs(signedDist(closestPt))
                    // Must actually touch boundary within strict geometric tolerance, NOT just visually close
                    val strictTangentTol = (tolerance * 0.25).coerceAtMost(0.03)
                    if (closestDist <= strictTangentTol && closestDist < abs(da) && closestDist < abs(db)) {
                        found.add(
                            CollisionRecord(
                                target = target,
                                source = source,
                                kind = CollisionKind.TANGENT,
                                point = closestPt,
                                direction = segDir,
                                orderIndex = found.size,
                                isConfirmed = !isUncertain,
                                isUncertain = isUncertain,
                                referenceId = referenceId,
                                note = buildNote(target, source, CollisionKind.TANGENT, isUncertain)
                            )
                        )
                    }
                }
            }
        }

        // Check final endpoint exact hit
        val last = polyline.last()
        if (abs(signedDist(last)) <= 1e-4) {
            val prev = polyline[polyline.lastIndex - 1]
            val segDir = (last - prev).normalized()
            found.add(
                CollisionRecord(
                    target = target,
                    source = source,
                    kind = CollisionKind.TANGENT,
                    point = last,
                    direction = segDir,
                    orderIndex = found.size,
                    isConfirmed = !isUncertain,
                    isUncertain = isUncertain,
                    referenceId = referenceId,
                    note = buildNote(target, source, CollisionKind.TANGENT, isUncertain)
                )
            )
        }

        return found
    }

    /** 32-iteration bisection yielding < 1e-9 parametric accuracy on segment [a, b]. */
    private fun bisectRoot(a: Vec2, b: Vec2, f: (Vec2) -> Double): Vec2 {
        var lo = 0.0
        var hi = 1.0
        var fLo = f(a)
        for (iter in 0 until 32) {
            val mid = (lo + hi) * 0.5
            val pMid = a + (b - a) * mid
            val fMid = f(pMid)
            if (abs(fMid) < 1e-10) return pMid
            if ((fLo < 0.0 && fMid < 0.0) || (fLo > 0.0 && fMid > 0.0)) {
                lo = mid
                fLo = fMid
            } else {
                hi = mid
            }
        }
        return a + (b - a) * ((lo + hi) * 0.5)
    }

    /** Ternary search for minimum |signedDist| on segment [a, b]. */
    private fun minimizeAbsDist(a: Vec2, b: Vec2, signedDist: (Vec2) -> Double): Vec2 {
        var lo = 0.0
        var hi = 1.0
        for (iter in 0 until 24) {
            val m1 = lo + (hi - lo) / 3.0
            val m2 = hi - (hi - lo) / 3.0
            val d1 = abs(signedDist(a + (b - a) * m1))
            val d2 = abs(signedDist(a + (b - a) * m2))
            if (d1 < d2) hi = m2 else lo = m1
        }
        return a + (b - a) * ((lo + hi) * 0.5)
    }

    private fun deduplicateAndOrder(records: List<CollisionRecord>): List<CollisionRecord> {
        val sorted = records.sortedWith(compareBy({ it.point.x }, { it.source.ordinal }, { it.point.y }))
        val deduped = mutableListOf<CollisionRecord>()
        for (r in sorted) {
            val isDuplicate = deduped.any {
                it.source == r.source &&
                    it.referenceId == r.referenceId &&
                    (it.point - r.point).length() < 0.08
            }
            if (!isDuplicate) {
                deduped.add(r.copy(orderIndex = deduped.size + 1))
            }
        }
        return deduped
    }

    private fun buildNote(
        target: CollisionTarget,
        source: CollisionSource,
        kind: CollisionKind,
        uncertain: Boolean
    ): String {
        val tLabel = if (target == CollisionTarget.ELLIPSE) "بیضی" else "دایره"
        val sLabel = when (source) {
            CollisionSource.CURVE -> "منحنی اصلی"
            CollisionSource.UPPER_WICK -> "سایه بالایی کندل"
            CollisionSource.LOWER_WICK -> "سایه پایینی کندل"
        }
        val kLabel = when (kind) {
            CollisionKind.ENTRY -> "ورود به مرز"
            CollisionKind.EXIT -> "خروج از مرز"
            CollisionKind.TANGENT -> "تماس مماسی"
        }
        val prefix = if (uncertain) "نامطمئن: " else ""
        return "$prefix$kLabel $tLabel توسط $sLabel"
    }
}
