package com.example.ui.chart

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.core.math.CoordinateEngine
import com.example.core.math.GeometryEngine
import com.example.core.math.TrajectoryEngine
import com.example.core.model.CandleColor
import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.ProjectData
import com.example.core.model.SelectedMarker
import com.example.core.model.Vec2
import com.example.core.model.ViewportState
import com.example.core.model.WorkspaceTool
import com.example.ui.theme.MtzBackground
import com.example.ui.theme.MtzBlue
import com.example.ui.theme.MtzGreen
import com.example.ui.theme.MtzGridLine
import com.example.ui.theme.MtzGridMajor
import com.example.ui.theme.MtzOrange
import com.example.ui.theme.MtzPurple
import com.example.ui.theme.MtzRed
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.theme.MtzYellow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.round

/**
 * High-performance 6-layer Chart Canvas built strictly separating rendering from math:
 * Layer 1: Imported image (aligned via ImageCalibration, locked in lockstep with axes)
 * Layer 2: Coordinate grid, axes, and origin (0,0) with adaptive step ticks
 * Layer 3: Detected/approved curves, sine trajectories, pending review curve, prediction + band
 * Layer 4: Geometry (Circle, rotated Ellipse inside Circle, Parabola)
 * Layer 5: Analysis markers (Green peaks, Red troughs, Hollow Yellow contacts, Orange uncertain, Candle wicks)
 * Layer 6: Interactive tools (Origin magnetic snap ring, active drag highlight, selection halo)
 */
@Composable
fun ChartCanvas(
    project: ProjectData,
    displayBitmap: Bitmap?,
    viewport: ViewportState,
    activeTool: WorkspaceTool,
    selectedMarker: SelectedMarker?,
    snapThresholdWorld: Double,
    modifier: Modifier = Modifier,
    onViewportChange: (ViewportState) -> Unit,
    onCanvasTapWorld: (Vec2) -> Unit,
    onImageDrag: (dxScreen: Float, dyScreen: Float, zoomFactor: Float, canvasW: Float, canvasH: Float) -> Unit,
    onPointDragStart: (PeakTroughPoint) -> Unit,
    onPointDrag: (pointId: String, newWorldPos: Vec2) -> Unit,
    onPointDragEnd: () -> Unit,
    onSelectMarker: (SelectedMarker?) -> Unit,
    onHoverWorld: (Vec2?) -> Unit
) {
    val currentProject by rememberUpdatedState(project)
    val currentViewport by rememberUpdatedState(viewport)
    val currentTool by rememberUpdatedState(activeTool)
    val currentSnap by rememberUpdatedState(snapThresholdWorld)

    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var draggingPointId by remember { mutableStateOf<String?>(null) }
    var originSnapActive by remember { mutableStateOf(false) }

    val imageBitmap = remember(displayBitmap) { displayBitmap?.asImageBitmap() }

    val circlePoints = remember(project.geometry.circle) {
        GeometryEngine.sampleCircle(GeometryEngine.normalize(project.geometry).circle)
    }
    val ellipsePoints = remember(project.geometry.ellipse, project.geometry.circle) {
        GeometryEngine.sampleEllipse(GeometryEngine.normalize(project.geometry).ellipse)
    }
    val ellipseMajorAxis = remember(project.geometry.ellipse, project.geometry.circle) {
        val norm = GeometryEngine.normalize(project.geometry).ellipse
        if (norm.enabled) GeometryEngine.ellipseMajorAxisEndpoints(norm) else null
    }
    val ellipseMinorAxis = remember(project.geometry.ellipse, project.geometry.circle) {
        val norm = GeometryEngine.normalize(project.geometry).ellipse
        if (norm.enabled) GeometryEngine.ellipseMinorAxisEndpoints(norm) else null
    }
    val parabolaPoints = remember(project.geometry.parabola) {
        GeometryEngine.sampleParabola(project.geometry.parabola)
    }
    val sineWaveResult = remember(project.geometry.sineWave, project.geometry.ellipse, project.geometry.circle) {
        TrajectoryEngine.generateSineWave(
            model = project.geometry.sineWave,
            geometry = GeometryEngine.normalize(project.geometry)
        )
    }

    val tickPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#5A6B80")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }
    val originPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1769AA")
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val markerLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#27364B")
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val labelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 255, 255, 255)
        }
    }

    val isMoveImageActive = activeTool == WorkspaceTool.MOVE_IMAGE && !project.calibration.isLocked
    val isPointDragTool = activeTool == WorkspaceTool.EDIT_POINT

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(MtzBackground)
            .testTag("chart_canvas")
            .onSizeChanged { canvasSize = it }
            // Pointer gesture: Tap to add point, calibrate origin, or select marker
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cw = canvasSize.width.toFloat().coerceAtLeast(1f)
                    val ch = canvasSize.height.toFloat().coerceAtLeast(1f)
                    val world = CoordinateEngine.screenToWorld(
                        Vec2(offset.x.toDouble(), offset.y.toDouble()),
                        cw,
                        ch,
                        currentViewport
                    )
                    onHoverWorld(world)

                    when (currentTool) {
                        WorkspaceTool.ADD_PEAK,
                        WorkspaceTool.ADD_TROUGH,
                        WorkspaceTool.ADD_CONTACT,
                        WorkspaceTool.CALIBRATE_ORIGIN -> onCanvasTapWorld(world)
                        else -> {
                            val hit = hitTestMarker(
                                tapScreen = offset,
                                project = currentProject,
                                cw = cw,
                                ch = ch,
                                viewport = currentViewport
                            )
                            onSelectMarker(hit)
                        }
                    }
                }
            }
            // Dedicated 1-finger drag for moving Peaks/Troughs in EDIT_POINT mode
            .pointerInput(isPointDragTool) {
                if (!isPointDragTool) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                        val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
                        if (downEvent.changes.size > 1) continue

                        val cw = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val ch = canvasSize.height.toFloat().coerceAtLeast(1f)
                        val hitPoint = findNearestPoint(
                            screen = down.position,
                            points = currentProject.points,
                            cw = cw,
                            ch = ch,
                            viewport = currentViewport,
                            hitRadiusPx = 56f
                        )
                        if (hitPoint != null) {
                            draggingPointId = hitPoint.id
                            onPointDragStart(hitPoint)
                            down.consume()
                            var active = true
                            while (active) {
                                val moveEvent = awaitPointerEvent(PointerEventPass.Initial)
                                val chg = moveEvent.changes.firstOrNull { it.id == down.id }
                                if (chg == null || !chg.pressed) {
                                    active = false
                                    draggingPointId = null
                                    originSnapActive = false
                                    onPointDragEnd()
                                } else if (chg.positionChange() != Offset.Zero) {
                                    val rawWorld = CoordinateEngine.screenToWorld(
                                        Vec2(chg.position.x.toDouble(), chg.position.y.toDouble()),
                                        cw,
                                        ch,
                                        currentViewport
                                    )
                                    val (snapped, didSnap) = CoordinateEngine.snapToOrigin(
                                        rawWorld,
                                        currentSnap,
                                        currentProject.calibration.snapToOriginEnabled
                                    )
                                    originSnapActive = didSnap
                                    onHoverWorld(snapped)
                                    onPointDrag(hitPoint.id, snapped)
                                    chg.consume()
                                }
                            }
                        }
                    }
                }
            }
            // Transform gesture:
            // - When MOVE_IMAGE && unlocked: move/scale image calibration
            // - Otherwise (including AFTER locking!): smooth 1-finger pan + 2-finger pinch zoom viewport
            .pointerInput(isMoveImageActive) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val cw = canvasSize.width.toFloat().coerceAtLeast(1f)
                    val ch = canvasSize.height.toFloat().coerceAtLeast(1f)
                    if (isMoveImageActive && !currentProject.calibration.isLocked) {
                        onImageDrag(pan.x, pan.y, zoom, cw, ch)
                    } else if (draggingPointId == null) {
                        val updated = CoordinateEngine.applyPinchAndPan(
                            viewport = currentViewport,
                            canvasWidth = cw,
                            canvasHeight = ch,
                            centroidScreen = Vec2(centroid.x.toDouble(), centroid.y.toDouble()),
                            panDeltaScreen = Vec2(pan.x.toDouble(), pan.y.toDouble()),
                            zoomFactor = zoom
                        )
                        onViewportChange(updated)
                        val worldHover = CoordinateEngine.screenToWorld(
                            Vec2(centroid.x.toDouble(), centroid.y.toDouble()),
                            cw,
                            ch,
                            updated
                        )
                        onHoverWorld(worldHover)
                    }
                }
            }
    ) {
        val cw = size.width
        val ch = size.height
        val layers = project.layerVisibility

        fun toScreen(world: Vec2): Offset {
            val s = CoordinateEngine.worldToScreen(world, cw, ch, viewport)
            return Offset(s.x.toFloat(), s.y.toFloat())
        }

        // LAYER 1: Imported Image (strictly beneath axes; moves in lockstep with coordinate system)
        if (layers.showImage && imageBitmap != null && project.calibration.hasImage) {
            val topLeftWorld = CoordinateEngine.imagePixelToWorld(Vec2(0.0, 0.0), project.calibration)
            val bottomRightWorld = CoordinateEngine.imagePixelToWorld(
                Vec2(
                    project.calibration.imageWidthPx.toDouble(),
                    project.calibration.imageHeightPx.toDouble()
                ),
                project.calibration
            )
            val tl = toScreen(topLeftWorld)
            val br = toScreen(bottomRightWorld)
            val dstWidth = (br.x - tl.x).toInt().coerceAtLeast(1)
            val dstHeight = (br.y - tl.y).toInt().coerceAtLeast(1)

            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(tl.x.toInt(), tl.y.toInt()),
                dstSize = IntSize(dstWidth, dstHeight),
                alpha = project.calibration.imageOpacity.coerceIn(0.1f, 1.0f)
            )
        }

        // LAYER 2: Coordinate Grid, Axes & Origin (0,0) with user-controlled axesOpacity
        if (layers.showGridAndAxes) {
            drawGridAndAxes(
                cw = cw,
                ch = ch,
                viewport = viewport,
                showLabels = layers.showCoordinateLabels,
                axesOpacity = layers.axesOpacity,
                tickPaint = tickPaint,
                originPaint = originPaint
            )
        }

        // LAYER 3: Candles (muted body) & Independent Wicks (purple analytical lines)
        if (layers.showCandlesAndWicks && project.candles.isNotEmpty()) {
            for (candle in project.candles) {
                val bodyColor = when (candle.color) {
                    CandleColor.GREEN -> MtzGreen.copy(alpha = 0.22f)
                    CandleColor.RED -> MtzRed.copy(alpha = 0.22f)
                    CandleColor.NEUTRAL -> MtzTextSecondary.copy(alpha = 0.18f)
                }
                val tl = toScreen(Vec2(candle.centerX - candle.bodyWidth * 0.5, candle.bodyTopY))
                val br = toScreen(Vec2(candle.centerX + candle.bodyWidth * 0.5, candle.bodyBottomY))
                drawRect(
                    color = bodyColor,
                    topLeft = tl,
                    size = Size(
                        width = (br.x - tl.x).coerceAtLeast(3f),
                        height = (br.y - tl.y).coerceAtLeast(3f)
                    )
                )
                listOfNotNull(candle.upperWick, candle.lowerWick).forEach { wick ->
                    val s = toScreen(wick.start)
                    val e = toScreen(wick.end)
                    val color = if (wick.isUncertain) MtzOrange else MtzPurple
                    drawLine(
                        color = color,
                        start = s,
                        end = e,
                        strokeWidth = if (selectedMarker is SelectedMarker.Wick && selectedMarker.wick.id == wick.id) 6f else 3.5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // LAYER 4: Geometry (Circle, rotated Ellipse, Parabola, Sine wave) — NONE drawn by default
        if (layers.showGeometry) {
            if (circlePoints.size >= 2) {
                drawPolyline(circlePoints, ::toScreen, MtzBlue, strokeWidth = 3.2f)
            }
            if (ellipsePoints.size >= 2) {
                drawPolyline(ellipsePoints, ::toScreen, MtzPurple, strokeWidth = 3.5f)
            }
            ellipseMajorAxis?.let { (p1, p2) ->
                drawLine(
                    color = MtzPurple.copy(alpha = 0.55f),
                    start = toScreen(p1),
                    end = toScreen(p2),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
            }
            ellipseMinorAxis?.let { (p1, p2) ->
                drawLine(
                    color = MtzPurple.copy(alpha = 0.35f),
                    start = toScreen(p1),
                    end = toScreen(p2),
                    strokeWidth = 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )
            }
            if (parabolaPoints.size >= 2) {
                drawPolyline(
                    parabolaPoints,
                    ::toScreen,
                    MtzPurple.copy(alpha = 0.8f),
                    strokeWidth = 2.8f,
                    dash = floatArrayOf(12f, 8f)
                )
            }
            if (sineWaveResult.points.size >= 2) {
                drawPolyline(sineWaveResult.points, ::toScreen, MtzGreen, strokeWidth = 3f)
                for (refPt in sineWaveResult.reflectionPoints) {
                    val s = toScreen(refPt)
                    drawCircle(color = MtzYellow, radius = 9f, center = s, style = Stroke(width = 3f))
                }
            }
        }

        // LAYER 3B: Pending Auto-Analysis Candidate Curve (dashed orange preview before approval)
        if (project.pendingReview.hasPendingReview && project.pendingReview.candidateCurve.size >= 2) {
            drawPolyline(
                project.pendingReview.candidateCurve,
                ::toScreen,
                MtzOrange.copy(alpha = 0.85f),
                strokeWidth = 3.5f,
                dash = floatArrayOf(14f, 8f)
            )
        }

        // LAYER 3C: Approved Smooth Curve Path (Peak 1 -> Trough 1 -> Peak 2 -> Trough 2...)
        if (layers.showCurves && project.approvedCurve.points.size >= 2) {
            drawPolyline(project.approvedCurve.points, ::toScreen, MtzBlue, strokeWidth = 4.2f)
        }

        // LAYER 3D: Predicted Future Trajectory + Confidence Band
        if (layers.showPrediction && project.prediction.hasEnoughData && project.prediction.predictedCurve.size >= 2) {
            if (project.prediction.upperBand.size == project.prediction.lowerBand.size &&
                project.prediction.upperBand.size >= 2
            ) {
                val bandPath = Path()
                val firstU = toScreen(project.prediction.upperBand.first())
                bandPath.moveTo(firstU.x, firstU.y)
                for (i in 1 until project.prediction.upperBand.size) {
                    val u = toScreen(project.prediction.upperBand[i])
                    bandPath.lineTo(u.x, u.y)
                }
                for (i in project.prediction.lowerBand.lastIndex downTo 0) {
                    val l = toScreen(project.prediction.lowerBand[i])
                    bandPath.lineTo(l.x, l.y)
                }
                bandPath.close()
                drawPath(bandPath, color = MtzPurple.copy(alpha = 0.12f))
            }
            drawPolyline(
                project.prediction.predictedCurve,
                ::toScreen,
                MtzPurple,
                strokeWidth = 3.6f,
                dash = floatArrayOf(16f, 10f)
            )

            project.prediction.estimatedEllipseExit?.let { pt ->
                val s = toScreen(pt)
                drawCircle(color = MtzBackground, radius = 11f, center = s)
                drawCircle(color = MtzPurple, radius = 11f, center = s, style = Stroke(width = 3.5f))
            }
            project.prediction.estimatedCircleExit?.let { pt ->
                val s = toScreen(pt)
                drawCircle(color = MtzBackground, radius = 12f, center = s)
                drawCircle(color = MtzBlue, radius = 12f, center = s, style = Stroke(width = 3.5f))
            }
        }

        // LAYER 3E: Final Calculation Strong & Weak Post-Exit Trajectories
        if (project.finalReport.hasResult) {
            project.finalReport.weakScenario?.let { weak ->
                if (weak.path.size >= 2) {
                    drawPolyline(
                        weak.path,
                        ::toScreen,
                        MtzOrange.copy(alpha = 0.72f),
                        strokeWidth = 3f,
                        dash = floatArrayOf(10f, 10f)
                    )
                }
            }
            project.finalReport.strongScenario?.let { strong ->
                if (strong.path.size >= 2) {
                    drawPolyline(
                        strong.path,
                        ::toScreen,
                        MtzPurple,
                        strokeWidth = 4.4f
                    )
                    val endS = toScreen(strong.targetPoint)
                    drawCircle(color = MtzPurple, radius = 8f, center = endS)
                }
            }
            project.finalReport.ellipseExitPoint?.let { ex ->
                val s = toScreen(ex)
                drawCircle(color = MtzBackground, radius = 13f, center = s)
                drawCircle(color = MtzOrange, radius = 13f, center = s, style = Stroke(width = 4.2f))
                if (layers.showCoordinateLabels) {
                    drawCompactLabel("E-Exit", s.x + 14f, s.y - 10f, markerLabelPaint, labelBgPaint)
                }
            }
            project.finalReport.circleExitPoint?.let { cx ->
                val s = toScreen(cx)
                drawCircle(color = MtzBackground, radius = 13f, center = s)
                drawCircle(color = MtzOrange, radius = 13f, center = s, style = Stroke(width = 4.2f))
                if (layers.showCoordinateLabels) {
                    drawCompactLabel("C-Exit", s.x + 14f, s.y + 22f, markerLabelPaint, labelBgPaint)
                }
            }
        }

        // LAYER 5: Analysis Markers
        if (layers.showMarkers) {
            // Pending review candidate points (uncertain orange or semi-transparent)
            if (project.pendingReview.hasPendingReview) {
                for (pt in project.pendingReview.candidatePoints) {
                    val s = toScreen(pt.position)
                    val color = when {
                        pt.isUncertain -> MtzOrange
                        pt.type == PointType.PEAK -> MtzGreen.copy(alpha = 0.7f)
                        else -> MtzRed.copy(alpha = 0.7f)
                    }
                    drawCircle(color = MtzBackground, radius = 11f, center = s)
                    drawCircle(color = color, radius = 8.5f, center = s, style = Stroke(width = 3f))
                }
            }

            // Confirmed Ellipse & Circle boundary breaks/contacts: HOLLOW ORANGE circles
            val allCollisions = project.ellipseCollisions + project.circleCollisions
            for (c in allCollisions) {
                val s = toScreen(c.point)
                val isSelected = selectedMarker is SelectedMarker.Collision && selectedMarker.record.id == c.id
                if (isSelected) {
                    drawCircle(color = MtzOrange.copy(alpha = 0.25f), radius = 22f, center = s)
                }
                drawCircle(color = MtzOrange, radius = if (isSelected) 13f else 10.5f, center = s, style = Stroke(width = 3.8f))
            }

            // Manual boundary contact points ("برخورد"): HOLLOW ORANGE circles
            for (mc in project.manualContacts) {
                val s = toScreen(mc.position)
                val isSelected = selectedMarker is SelectedMarker.Contact && selectedMarker.contact.id == mc.id
                if (isSelected) {
                    drawCircle(color = MtzOrange.copy(alpha = 0.28f), radius = 24f, center = s)
                }
                drawCircle(color = MtzOrange, radius = if (isSelected) 13.5f else 11f, center = s, style = Stroke(width = 4f))
                if (layers.showCoordinateLabels) {
                    drawCompactLabel("C${mc.orderIndex + 1}", s.x + 14f, s.y + 18f, markerLabelPaint, labelBgPaint)
                }
            }

            // Peaks (small green circles) & Troughs (small red circles) & Uncertain (orange)
            for (pt in project.points) {
                val s = toScreen(pt.position)
                val isDragging = draggingPointId == pt.id
                val isSelected = selectedMarker is SelectedMarker.Point && selectedMarker.point.id == pt.id
                val fill = when {
                    pt.isUncertain -> MtzOrange
                    pt.type == PointType.PEAK -> MtzGreen
                    else -> MtzRed
                }
                if (isSelected || isDragging) {
                    drawCircle(color = fill.copy(alpha = 0.24f), radius = 24f, center = s)
                }
                drawCircle(color = MtzBackground, radius = if (isDragging) 12.5f else 9.5f, center = s)
                drawCircle(color = fill, radius = if (isDragging) 9.5f else 7f, center = s)

                if (layers.showCoordinateLabels) {
                    val tag = if (pt.type == PointType.PEAK) "P" else "T"
                    val label = "$tag${pt.orderIndex + 1}"
                    drawCompactLabel(label, s.x + 12f, s.y - 12f, markerLabelPaint, labelBgPaint)
                }
            }
        }

        // LAYER 6: Interactive origin snap indicator & calibration crosshair
        val originScreen = toScreen(Vec2(0.0, 0.0))
        if (activeTool == WorkspaceTool.CALIBRATE_ORIGIN || activeTool == WorkspaceTool.MOVE_IMAGE || originSnapActive) {
            drawCircle(
                color = if (originSnapActive) MtzGreen else MtzBlue.copy(alpha = 0.55f),
                radius = if (originSnapActive) 20f else 14f,
                center = originScreen,
                style = Stroke(width = 2.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
            )
            drawCircle(color = MtzBlue, radius = 4f, center = originScreen)
        }
    }
}

private fun DrawScope.drawGridAndAxes(
    cw: Float,
    ch: Float,
    viewport: ViewportState,
    showLabels: Boolean,
    axesOpacity: Float,
    tickPaint: Paint,
    originPaint: Paint
) {
    val alpha = axesOpacity.coerceIn(0.05f, 1.0f)
    val intAlpha = (alpha * 255).toInt().coerceIn(12, 255)
    tickPaint.alpha = intAlpha
    originPaint.alpha = intAlpha

    val bounds = CoordinateEngine.visibleWorldBounds(cw, ch, viewport)
    val ppu = CoordinateEngine.effectivePixelsPerUnit(cw, ch, viewport)
    val step = CoordinateEngine.adaptiveGridStep(ppu, targetPxSpacing = 120f)
    val minorStep = step * 0.5

    // Subtle minor grid lines
    val startMinorX = floor(bounds.minX / minorStep) * minorStep
    val endMinorX = ceil(bounds.maxX / minorStep) * minorStep
    var mx = startMinorX
    while (mx <= endMinorX) {
        val sx = CoordinateEngine.worldToScreen(Vec2(mx, 0.0), cw, ch, viewport).x.toFloat()
        drawLine(MtzGridLine.copy(alpha = alpha), Offset(sx, 0f), Offset(sx, ch), strokeWidth = 1f)
        mx += minorStep
    }
    val startMinorY = floor(bounds.minY / minorStep) * minorStep
    val endMinorY = ceil(bounds.maxY / minorStep) * minorStep
    var my = startMinorY
    while (my <= endMinorY) {
        val sy = CoordinateEngine.worldToScreen(Vec2(0.0, my), cw, ch, viewport).y.toFloat()
        drawLine(MtzGridLine.copy(alpha = alpha), Offset(0f, sy), Offset(cw, sy), strokeWidth = 1f)
        my += minorStep
    }

    // Major grid lines and labels
    val origin = CoordinateEngine.worldToScreen(Vec2(0.0, 0.0), cw, ch, viewport)
    val clampedOriginX = origin.x.toFloat().coerceIn(8f, cw - 72f)
    val clampedOriginY = origin.y.toFloat().coerceIn(28f, ch - 12f)

    val startX = floor(bounds.minX / step) * step
    val endX = ceil(bounds.maxX / step) * step
    var gx = startX
    while (gx <= endX) {
        val sx = CoordinateEngine.worldToScreen(Vec2(gx, 0.0), cw, ch, viewport).x.toFloat()
        drawLine(MtzGridMajor.copy(alpha = alpha), Offset(sx, 0f), Offset(sx, ch), strokeWidth = 1.3f)
        if (showLabels && abs(gx) > 1e-4) {
            drawContext.canvas.nativeCanvas.drawText(formatTick(gx), sx + 6f, clampedOriginY + 26f, tickPaint)
        }
        gx += step
    }

    val startY = floor(bounds.minY / step) * step
    val endY = ceil(bounds.maxY / step) * step
    var gy = startY
    while (gy <= endY) {
        val sy = CoordinateEngine.worldToScreen(Vec2(0.0, gy), cw, ch, viewport).y.toFloat()
        drawLine(MtzGridMajor.copy(alpha = alpha), Offset(0f, sy), Offset(cw, sy), strokeWidth = 1.3f)
        if (showLabels && abs(gy) > 1e-4) {
            drawContext.canvas.nativeCanvas.drawText(formatTick(gy), clampedOriginX + 8f, sy - 6f, tickPaint)
        }
        gy += step
    }

    // Centered X and Y coordinate axes
    drawLine(MtzText.copy(alpha = alpha), Offset(0f, origin.y.toFloat()), Offset(cw, origin.y.toFloat()), strokeWidth = 2.4f)
    drawLine(MtzText.copy(alpha = alpha), Offset(origin.x.toFloat(), 0f), Offset(origin.x.toFloat(), ch), strokeWidth = 2.4f)

    // Origin (0,0) dot & label
    drawCircle(MtzBlue.copy(alpha = alpha), radius = 4.5f, center = Offset(origin.x.toFloat(), origin.y.toFloat()))
    if (showLabels) {
        drawContext.canvas.nativeCanvas.drawText("(0,0)", origin.x.toFloat() + 10f, origin.y.toFloat() - 10f, originPaint)
    }
}

private fun DrawScope.drawPolyline(
    points: List<Vec2>,
    toScreen: (Vec2) -> Offset,
    color: Color,
    strokeWidth: Float,
    dash: FloatArray? = null
) {
    if (points.size < 2) return
    val path = Path()
    val first = toScreen(points.first())
    path.moveTo(first.x, first.y)
    for (i in 1 until points.size) {
        val s = toScreen(points[i])
        path.lineTo(s.x, s.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = dash?.let { PathEffect.dashPathEffect(it, 0f) }
        )
    )
}

private fun DrawScope.drawCompactLabel(
    text: String,
    x: Float,
    y: Float,
    textPaint: Paint,
    bgPaint: Paint
) {
    val rect = Rect()
    textPaint.getTextBounds(text, 0, text.length, rect)
    val pad = 5f
    drawContext.canvas.nativeCanvas.drawRoundRect(
        x - pad,
        y + rect.top - pad,
        x + rect.width() + pad,
        y + rect.bottom + pad,
        6f,
        6f,
        bgPaint
    )
    drawContext.canvas.nativeCanvas.drawText(text, x, y, textPaint)
}

private fun findNearestPoint(
    screen: Offset,
    points: List<PeakTroughPoint>,
    cw: Float,
    ch: Float,
    viewport: ViewportState,
    hitRadiusPx: Float
): PeakTroughPoint? {
    var best: PeakTroughPoint? = null
    var bestDist = hitRadiusPx
    for (pt in points) {
        val s = CoordinateEngine.worldToScreen(pt.position, cw, ch, viewport)
        val d = hypot(screen.x - s.x.toFloat(), screen.y - s.y.toFloat())
        if (d < bestDist) {
            bestDist = d
            best = pt
        }
    }
    return best
}

private fun hitTestMarker(
    tapScreen: Offset,
    project: ProjectData,
    cw: Float,
    ch: Float,
    viewport: ViewportState
): SelectedMarker? {
    val hitRadius = 46f
    // 1. Check Peaks / Troughs first
    findNearestPoint(tapScreen, project.points, cw, ch, viewport, hitRadius)?.let {
        return SelectedMarker.Point(it)
    }
    // 2. Check Manual Orange Contact Points
    for (mc in project.manualContacts) {
        val s = CoordinateEngine.worldToScreen(mc.position, cw, ch, viewport)
        if (hypot(tapScreen.x - s.x.toFloat(), tapScreen.y - s.y.toFloat()) < hitRadius) {
            return SelectedMarker.Contact(mc)
        }
    }
    // 3. Check Collisions (Ellipse + Circle)
    var bestColl: SelectedMarker.Collision? = null
    var bestDist = hitRadius
    for (rec in project.ellipseCollisions + project.circleCollisions) {
        val s = CoordinateEngine.worldToScreen(rec.point, cw, ch, viewport)
        val d = hypot(tapScreen.x - s.x.toFloat(), tapScreen.y - s.y.toFloat())
        if (d < bestDist) {
            bestDist = d
            bestColl = SelectedMarker.Collision(rec)
        }
    }
    if (bestColl != null) return bestColl

    // 3. Check Candle Wicks
    for (c in project.candles) {
        listOfNotNull(c.upperWick, c.lowerWick).forEach { w ->
            val mid = Vec2((w.start.x + w.end.x) * 0.5, (w.start.y + w.end.y) * 0.5)
            val s = CoordinateEngine.worldToScreen(mid, cw, ch, viewport)
            if (hypot(tapScreen.x - s.x.toFloat(), tapScreen.y - s.y.toFloat()) < hitRadius) {
                return SelectedMarker.Wick(w, c.color)
            }
        }
    }
    return null
}

private fun formatTick(v: Double): String {
    return if (abs(v - round(v)) < 1e-4) {
        round(v).toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", v)
    }
}
