package com.example.core.math

import com.example.core.model.CircleModel
import com.example.core.model.EllipseModel
import com.example.core.model.GeometryModel
import com.example.core.model.ParabolaModel
import com.example.core.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analytical geometry engine for origin-centered circles, rotated ellipses inside circles,
 * and parabolas. Preserves mathematical consistency under positive/negative slope rotation.
 */
object GeometryEngine {

    /**
     * Enforces geometric consistency rules:
     * - Circle and ellipse share origin (0,0)
     * - When linked, ellipse major semi-axis equals circle radius
     * - Ellipse stays inside circle (semiMinor <= semiMajor)
     */
    fun normalize(geometry: GeometryModel): GeometryModel {
        val safeRadius = geometry.circle.radius.coerceAtLeast(0.5)
        val circle = geometry.circle.copy(radius = safeRadius)
        val ellipseMajor = if (geometry.ellipse.linkMajorToCircle && circle.enabled) {
            safeRadius
        } else {
            geometry.ellipse.semiMajor.coerceAtLeast(0.5)
        }
        val ellipseMinor = geometry.ellipse.semiMinor.coerceIn(0.25, ellipseMajor)
        val normalizedAngle = normalizeAngleDeg(geometry.ellipse.angleDeg)
        val ellipse = geometry.ellipse.copy(
            semiMajor = ellipseMajor,
            semiMinor = ellipseMinor,
            angleDeg = normalizedAngle
        )
        return geometry.copy(circle = circle, ellipse = ellipse)
    }

    /** Normalizes any degree angle into (-90, +90] because ellipse major axis is symmetric. */
    fun normalizeAngleDeg(angleDeg: Double): Double {
        var a = angleDeg % 180.0
        if (a > 90.0) a -= 180.0
        if (a <= -90.0) a += 180.0
        return a
    }

    /** Returns the slope (dy/dx) of the ellipse major axis, or null for vertical (+90°/-90°). */
    fun majorAxisSlope(ellipse: EllipseModel): Double? {
        val rad = Math.toRadians(ellipse.angleDeg)
        val c = cos(rad)
        return if (abs(c) < 1e-6) null else sin(rad) / c
    }

    /** Implicit function F_circle(x, y) = x^2 + y^2 - r^2. Zero on boundary, < 0 inside, > 0 outside. */
    fun circleImplicit(point: Vec2, circle: CircleModel): Double {
        val r = circle.radius
        return point.x * point.x + point.y * point.y - r * r
    }

    /** Signed radial distance to circle boundary (< 0 inside, > 0 outside). */
    fun circleSignedDistance(point: Vec2, circle: CircleModel): Double {
        return hypot(point.x, point.y) - circle.radius
    }

    /** Outward unit normal vector at [point] on circle boundary. */
    fun circleNormal(point: Vec2): Vec2 = point.normalized()

    /** Transforms world point into the ellipse's axis-aligned local frame (rotated by -angleDeg). */
    fun toEllipseLocal(point: Vec2, ellipse: EllipseModel): Vec2 {
        val rad = Math.toRadians(ellipse.angleDeg)
        val c = cos(rad)
        val s = sin(rad)
        return Vec2(
            x = point.x * c + point.y * s,
            y = -point.x * s + point.y * c
        )
    }

    /** Transforms local ellipse frame point back to world coordinates (rotated by +angleDeg). */
    fun fromEllipseLocal(local: Vec2, ellipse: EllipseModel): Vec2 {
        val rad = Math.toRadians(ellipse.angleDeg)
        val c = cos(rad)
        val s = sin(rad)
        return Vec2(
            x = local.x * c - local.y * s,
            y = local.x * s + local.y * c
        )
    }

    /** Implicit function F_ellipse(x, y) = (u/a)^2 + (v/b)^2 - 1. Zero on boundary, < 0 inside. */
    fun ellipseImplicit(point: Vec2, ellipse: EllipseModel): Double {
        val a = ellipse.semiMajor.coerceAtLeast(1e-6)
        val b = ellipse.semiMinor.coerceAtLeast(1e-6)
        val local = toEllipseLocal(point, ellipse)
        return (local.x * local.x) / (a * a) + (local.y * local.y) / (b * b) - 1.0
    }

    /**
     * Approximate Euclidean signed distance from [point] to rotated ellipse boundary
     * using first-order gradient normalization F / ||∇F||. Accurate near the boundary.
     */
    fun ellipseSignedDistance(point: Vec2, ellipse: EllipseModel): Double {
        val a = ellipse.semiMajor.coerceAtLeast(1e-6)
        val b = ellipse.semiMinor.coerceAtLeast(1e-6)
        val local = toEllipseLocal(point, ellipse)
        val f = (local.x * local.x) / (a * a) + (local.y * local.y) / (b * b) - 1.0
        val gx = 2.0 * local.x / (a * a)
        val gy = 2.0 * local.y / (b * b)
        val gNorm = hypot(gx, gy)
        return if (gNorm < 1e-9) -minOf(a, b) else f / gNorm
    }

    /** Analytical outward unit normal vector on the rotated ellipse at [point]. */
    fun ellipseNormal(point: Vec2, ellipse: EllipseModel): Vec2 {
        val a = ellipse.semiMajor.coerceAtLeast(1e-6)
        val b = ellipse.semiMinor.coerceAtLeast(1e-6)
        val local = toEllipseLocal(point, ellipse)
        val localNormal = Vec2(local.x / (a * a), local.y / (b * b)).normalized()
        val rad = Math.toRadians(ellipse.angleDeg)
        val c = cos(rad)
        val s = sin(rad)
        return Vec2(
            x = localNormal.x * c - localNormal.y * s,
            y = localNormal.x * s + localNormal.y * c
        ).normalized()
    }

    /** Returns true if [point] lies strictly inside the circle. */
    fun isInsideCircle(point: Vec2, circle: CircleModel): Boolean =
        circleImplicit(point, circle) < 0.0

    /** Returns true if [point] lies strictly inside the ellipse. */
    fun isInsideEllipse(point: Vec2, ellipse: EllipseModel): Boolean =
        ellipseImplicit(point, ellipse) < 0.0

    /** Samples closed circle perimeter points for crisp Canvas rendering. */
    fun sampleCircle(circle: CircleModel, segments: Int = 180): List<Vec2> {
        if (!circle.enabled || circle.radius <= 0.0) return emptyList()
        return (0..segments).map { i ->
            val theta = (2.0 * PI * i) / segments
            Vec2(circle.radius * cos(theta), circle.radius * sin(theta))
        }
    }

    /** Samples closed rotated ellipse perimeter points for crisp Canvas rendering. */
    fun sampleEllipse(ellipse: EllipseModel, segments: Int = 180): List<Vec2> {
        if (!ellipse.enabled || ellipse.semiMajor <= 0.0 || ellipse.semiMinor <= 0.0) return emptyList()
        return (0..segments).map { i ->
            val theta = (2.0 * PI * i) / segments
            fromEllipseLocal(Vec2(ellipse.semiMajor * cos(theta), ellipse.semiMinor * sin(theta)), ellipse)
        }
    }

    /** Returns the two endpoints of the ellipse major axis passing through origin (0,0). */
    fun ellipseMajorAxisEndpoints(ellipse: EllipseModel): Pair<Vec2, Vec2> {
        val p1 = fromEllipseLocal(Vec2(-ellipse.semiMajor, 0.0), ellipse)
        val p2 = fromEllipseLocal(Vec2(ellipse.semiMajor, 0.0), ellipse)
        return p1 to p2
    }

    /** Returns the two endpoints of the ellipse minor axis passing through origin (0,0). */
    fun ellipseMinorAxisEndpoints(ellipse: EllipseModel): Pair<Vec2, Vec2> {
        val p1 = fromEllipseLocal(Vec2(0.0, -ellipse.semiMinor), ellipse)
        val p2 = fromEllipseLocal(Vec2(0.0, ellipse.semiMinor), ellipse)
        return p1 to p2
    }

    /** Evaluates standard parabola y = k*(x - h)^2 + v. */
    fun evaluateParabola(x: Double, parabola: ParabolaModel): Double {
        val dx = x - parabola.vertexX
        return parabola.curvature * dx * dx + parabola.vertexY
    }

    /** Samples parabola curve points for rendering. */
    fun sampleParabola(parabola: ParabolaModel, segments: Int = 160): List<Vec2> {
        if (!parabola.enabled || parabola.maxX <= parabola.minX) return emptyList()
        val step = (parabola.maxX - parabola.minX) / segments
        return (0..segments).map { i ->
            val x = parabola.minX + i * step
            Vec2(x, evaluateParabola(x, parabola))
        }
    }

    /** Eccentricity e = sqrt(1 - (b/a)^2) of the ellipse. */
    fun ellipseEccentricity(ellipse: EllipseModel): Double {
        val a = ellipse.semiMajor.coerceAtLeast(1e-6)
        val b = ellipse.semiMinor.coerceIn(0.0, a)
        return sqrt((1.0 - (b * b) / (a * a)).coerceAtLeast(0.0))
    }

    /**
     * Exact tangent-angle check for major axis alignment from two clicked/detected points.
     * Supports positive and negative slopes seamlessly.
     */
    fun angleFromPoints(p1: Vec2, p2: Vec2): Double {
        val deg = Math.toDegrees(kotlin.math.atan2(p2.y - p1.y, p2.x - p1.x))
        return normalizeAngleDeg(deg)
    }
}
