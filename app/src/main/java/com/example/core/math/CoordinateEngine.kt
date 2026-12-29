package com.example.core.math

import com.example.core.model.ImageCalibration
import com.example.core.model.Vec2
import com.example.core.model.ViewportState
import kotlin.math.min

/**
 * Pure mathematical coordinate transformer separating:
 * 1) Image pixel coordinates <-> Calibrated world coordinates (x, y)
 * 2) World coordinates <-> Screen/Canvas pixels (via [ViewportState])
 *
 * Panning and zooming modify only [ViewportState] and NEVER mutate [ImageCalibration].
 */
object CoordinateEngine {

    /** Converts a pixel position on the original imported image to calibrated world coordinates. */
    fun imagePixelToWorld(px: Vec2, calibration: ImageCalibration): Vec2 {
        val sx = calibration.pixelsPerUnitX.coerceAtLeast(1e-6)
        val sy = calibration.pixelsPerUnitY.coerceAtLeast(1e-6)
        val wx = (px.x - calibration.originPxX) / sx
        val wy = -(px.y - calibration.originPxY) / sy
        return Vec2(wx, wy)
    }

    /** Converts calibrated world coordinates back to pixel position on the original image. */
    fun worldToImagePixel(world: Vec2, calibration: ImageCalibration): Vec2 {
        val sx = calibration.pixelsPerUnitX.coerceAtLeast(1e-6)
        val sy = calibration.pixelsPerUnitY.coerceAtLeast(1e-6)
        val px = calibration.originPxX + world.x * sx
        val py = calibration.originPxY - world.y * sy
        return Vec2(px, py)
    }

    /** Computes base screen pixels per world unit so the initial [-halfRange, +halfRange] fits the canvas. */
    fun basePixelsPerUnit(canvasWidth: Float, canvasHeight: Float, halfRange: Double): Float {
        val minDim = min(canvasWidth, canvasHeight).coerceAtLeast(1f)
        val span = (halfRange * 2.0).coerceAtLeast(1.0)
        return (minDim / span).toFloat()
    }

    /** Effective pixels per world unit at the current viewport zoom. */
    fun effectivePixelsPerUnit(
        canvasWidth: Float,
        canvasHeight: Float,
        viewport: ViewportState
    ): Float = basePixelsPerUnit(canvasWidth, canvasHeight, viewport.initialHalfRange) * viewport.zoom

    /** Converts world coordinates (x, y) into Canvas screen pixel coordinates. */
    fun worldToScreen(
        world: Vec2,
        canvasWidth: Float,
        canvasHeight: Float,
        viewport: ViewportState
    ): Vec2 {
        val ppu = effectivePixelsPerUnit(canvasWidth, canvasHeight, viewport).toDouble()
        val sx = canvasWidth * 0.5 + (world.x - viewport.centerWorldX) * ppu
        val sy = canvasHeight * 0.5 - (world.y - viewport.centerWorldY) * ppu
        return Vec2(sx, sy)
    }

    /** Converts Canvas screen pixel coordinates into world coordinates (x, y). */
    fun screenToWorld(
        screen: Vec2,
        canvasWidth: Float,
        canvasHeight: Float,
        viewport: ViewportState
    ): Vec2 {
        val ppu = effectivePixelsPerUnit(canvasWidth, canvasHeight, viewport).toDouble().coerceAtLeast(1e-6)
        val wx = viewport.centerWorldX + (screen.x - canvasWidth * 0.5) / ppu
        val wy = viewport.centerWorldY - (screen.y - canvasHeight * 0.5) / ppu
        return Vec2(wx, wy)
    }

    /**
     * Returns the visible world bounding box (minX, minY, maxX, maxY) for culling and adaptive grid ticks.
     */
    fun visibleWorldBounds(
        canvasWidth: Float,
        canvasHeight: Float,
        viewport: ViewportState
    ): WorldBounds {
        val topLeft = screenToWorld(Vec2(0.0, 0.0), canvasWidth, canvasHeight, viewport)
        val bottomRight = screenToWorld(
            Vec2(canvasWidth.toDouble(), canvasHeight.toDouble()),
            canvasWidth,
            canvasHeight,
            viewport
        )
        return WorldBounds(
            minX = topLeft.x,
            maxX = bottomRight.x,
            minY = bottomRight.y,
            maxY = topLeft.y
        )
    }

    /**
     * Applies a pinch-zoom gesture anchored at [centroidScreen] so the world coordinate
     * under the user's fingers remains visually pinned while zooming.
     */
    fun applyPinchAndPan(
        viewport: ViewportState,
        canvasWidth: Float,
        canvasHeight: Float,
        centroidScreen: Vec2,
        panDeltaScreen: Vec2,
        zoomFactor: Float,
        minZoom: Float = 0.2f,
        maxZoom: Float = 20.0f
    ): ViewportState {
        val newZoom = (viewport.zoom * zoomFactor).coerceIn(minZoom, maxZoom)
        val worldAtCentroidBefore = screenToWorld(centroidScreen, canvasWidth, canvasHeight, viewport)
        val newPpu = basePixelsPerUnit(canvasWidth, canvasHeight, viewport.initialHalfRange) * newZoom

        val shiftedCentroidX = centroidScreen.x + panDeltaScreen.x
        val shiftedCentroidY = centroidScreen.y + panDeltaScreen.y

        val newCenterX = worldAtCentroidBefore.x - (shiftedCentroidX - canvasWidth * 0.5) / newPpu
        val newCenterY = worldAtCentroidBefore.y + (shiftedCentroidY - canvasHeight * 0.5) / newPpu

        return viewport.copy(
            centerWorldX = newCenterX,
            centerWorldY = newCenterY,
            zoom = newZoom
        )
    }

    /** Snaps [point] to origin (0,0) when within [thresholdWorld] units. */
    fun snapToOrigin(point: Vec2, thresholdWorld: Double, enabled: Boolean): Pair<Vec2, Boolean> {
        if (!enabled) return point to false
        return if (point.length() <= thresholdWorld) Vec2(0.0, 0.0) to true else point to false
    }

    /** Calculates independent X/Y calibration scale from a known world span and pixel span. */
    fun calibrateScaleFromReference(pixelDistance: Double, worldDistance: Double): Double? {
        val absPx = kotlin.math.abs(pixelDistance)
        val absWorld = kotlin.math.abs(worldDistance)
        if (absPx < 1.0 || absWorld < 1e-6) return null
        return absPx / absWorld
    }

    /** Computes a clean grid step (1, 2, 5, 10, ...) for readable spacing at any zoom level. */
    fun adaptiveGridStep(pixelsPerUnit: Float, targetPxSpacing: Float = 56f): Double {
        if (pixelsPerUnit <= 1e-5f) return 5.0
        val rawUnits = targetPxSpacing / pixelsPerUnit
        val magnitude = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(rawUnits.toDouble())))
        val residual = rawUnits / magnitude
        return when {
            residual <= 1.2 -> magnitude
            residual <= 2.5 -> 2.0 * magnitude
            residual <= 5.5 -> 5.0 * magnitude
            else -> 10.0 * magnitude
        }
    }
}

data class WorldBounds(
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double
)
