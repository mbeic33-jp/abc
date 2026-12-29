package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.math.CoordinateEngine
import com.example.core.math.GeometryEngine
import com.example.core.math.TrajectoryEngine
import com.example.core.model.CandleColor
import com.example.core.model.PointType
import com.example.core.model.ProjectData
import com.example.core.model.Vec2
import com.example.core.model.ViewportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Renders high-resolution annotated chart PNG reports containing:
 * - Original calibrated image
 * - Coordinate grid, axes, and origin (0,0)
 * - Circle, rotated ellipse, parabola, sine wave
 * - Approved curve trajectory & peaks/troughs
 * - Candle wicks (distinct from bodies)
 * - Collision markers (hollow yellow confirmed, orange uncertain)
 * - Predicted trajectory & exit markers
 * - Optional coordinate labels toggle
 */
class ExportManager(
    private val context: Context,
    private val imageManager: ImageManager
) {
    data class ExportOutput(
        val shareUri: Uri,
        val savedToGallery: Boolean
    )

    suspend fun exportHighResPng(
        project: ProjectData,
        viewport: ViewportState,
        widthPx: Int = 2400,
        heightPx: Int = 1600,
        showCoordinateLabels: Boolean = project.layerVisibility.showCoordinateLabels
    ): ExportOutput = withContext(Dispatchers.IO) {
        val w = widthPx.coerceIn(1000, 3600)
        val h = heightPx.coerceIn(800, 2800)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val cw = w.toFloat()
        val ch = h.toFloat()

        fun toScreen(world: Vec2): Vec2 = CoordinateEngine.worldToScreen(world, cw, ch, viewport)

        // 1. Original image aligned strictly by calibration
        val imgPath = project.calibration.imagePath
        if (project.layerVisibility.showImage && !imgPath.isNullOrBlank()) {
            val bmp = imageManager.loadDisplayBitmap(imgPath, maxDim = 2048)
            if (bmp != null) {
                val topLeftWorld = CoordinateEngine.imagePixelToWorld(Vec2(0.0, 0.0), project.calibration)
                val bottomRightWorld = CoordinateEngine.imagePixelToWorld(
                    Vec2(project.calibration.imageWidthPx.toDouble(), project.calibration.imageHeightPx.toDouble()),
                    project.calibration
                )
                val sTL = toScreen(topLeftWorld)
                val sBR = toScreen(bottomRightWorld)
                val dst = RectF(sTL.x.toFloat(), sTL.y.toFloat(), sBR.x.toFloat(), sBR.y.toFloat())
                val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (project.calibration.imageOpacity * 255).toInt().coerceIn(30, 255)
                }
                canvas.drawBitmap(bmp, null, dst, imgPaint)
                bmp.recycle()
            }
        }

        // 2. Grid and Axes
        if (project.layerVisibility.showGridAndAxes) {
            drawGridAndAxes(
                canvas,
                cw,
                ch,
                viewport,
                showCoordinateLabels,
                project.layerVisibility.axesOpacity
            )
        }

        // 3. Geometry (Circle, Ellipse, Parabola, Sine wave)
        if (project.layerVisibility.showGeometry) {
            val geom = GeometryEngine.normalize(project.geometry)
            if (geom.circle.enabled) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1769AA")
                    strokeWidth = 4f
                    style = Paint.Style.STROKE
                }
                drawPolyline(canvas, GeometryEngine.sampleCircle(geom.circle), ::toScreen, p)
            }
            if (geom.ellipse.enabled) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#805AD5")
                    strokeWidth = 4.5f
                    style = Paint.Style.STROKE
                }
                drawPolyline(canvas, GeometryEngine.sampleEllipse(geom.ellipse), ::toScreen, p)

                val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#805AD5")
                    alpha = 140
                    strokeWidth = 2.5f
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
                val (a1, a2) = GeometryEngine.ellipseMajorAxisEndpoints(geom.ellipse)
                val sa1 = toScreen(a1)
                val sa2 = toScreen(a2)
                canvas.drawLine(sa1.x.toFloat(), sa1.y.toFloat(), sa2.x.toFloat(), sa2.y.toFloat(), axisPaint)
            }
            if (geom.parabola.enabled) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#805AD5")
                    strokeWidth = 3.5f
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
                }
                drawPolyline(canvas, GeometryEngine.sampleParabola(geom.parabola), ::toScreen, p)
            }
            if (geom.sineWave.enabled) {
                val wave = TrajectoryEngine.generateSineWave(geom.sineWave, geom).points
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#159B72")
                    alpha = 200
                    strokeWidth = 3.5f
                    style = Paint.Style.STROKE
                }
                drawPolyline(canvas, wave, ::toScreen, p)
            }
        }

        // 4. Candles & Wicks (highlighting wicks distinctly)
        if (project.layerVisibility.showCandlesAndWicks && project.candles.isNotEmpty()) {
            val wickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#805AD5")
                strokeWidth = 3f
            }
            for (c in project.candles) {
                val bodyColor = when (c.color) {
                    CandleColor.GREEN -> Color.argb(90, 21, 155, 114)
                    CandleColor.RED -> Color.argb(90, 224, 82, 82)
                    CandleColor.NEUTRAL -> Color.argb(80, 120, 130, 145)
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = bodyColor
                    style = Paint.Style.FILL
                }
                val tl = toScreen(Vec2(c.centerX - c.bodyWidth * 0.5, c.bodyTopY))
                val br = toScreen(Vec2(c.centerX + c.bodyWidth * 0.5, c.bodyBottomY))
                canvas.drawRect(tl.x.toFloat(), tl.y.toFloat(), br.x.toFloat(), br.y.toFloat(), bodyPaint)

                listOfNotNull(c.upperWick, c.lowerWick).forEach { wick ->
                    val s = toScreen(wick.start)
                    val e = toScreen(wick.end)
                    canvas.drawLine(s.x.toFloat(), s.y.toFloat(), e.x.toFloat(), e.y.toFloat(), wickPaint)
                }
            }
        }

        // 5. Curve path
        if (project.layerVisibility.showCurves && project.approvedCurve.points.size >= 2) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1769AA")
                strokeWidth = 5f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            drawPolyline(canvas, project.approvedCurve.points, ::toScreen, p)
        }

        // 6. Prediction curve & exit points
        if (project.layerVisibility.showPrediction && project.prediction.hasEnoughData) {
            val predPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#805AD5")
                strokeWidth = 4.5f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(18f, 10f), 0f)
            }
            drawPolyline(canvas, project.prediction.predictedCurve, ::toScreen, predPaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#27364B")
                textSize = 26f
                isFakeBoldText = true
            }
            project.prediction.estimatedEllipseExit?.let { exitPt ->
                val s = toScreen(exitPt)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#805AD5")
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), 15f, ring)
                if (showCoordinateLabels) {
                    canvas.drawText("E-Exit ${fmt(exitPt)}", s.x.toFloat() + 18f, s.y.toFloat() - 10f, labelPaint)
                }
            }
            project.prediction.estimatedCircleExit?.let { exitPt ->
                val s = toScreen(exitPt)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1769AA")
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), 15f, ring)
                if (showCoordinateLabels) {
                    canvas.drawText("C-Exit ${fmt(exitPt)}", s.x.toFloat() + 18f, s.y.toFloat() + 26f, labelPaint)
                }
            }
        }

        // 6B. Final Calculation Strong & Weak Post-Exit Scenarios
        if (project.finalReport.hasResult) {
            project.finalReport.weakScenario?.let { weak ->
                if (weak.path.size >= 2) {
                    val weakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#E6A23C")
                        alpha = 185
                        strokeWidth = 4f
                        style = Paint.Style.STROKE
                        pathEffect = DashPathEffect(floatArrayOf(14f, 12f), 0f)
                    }
                    drawPolyline(canvas, weak.path, ::toScreen, weakPaint)
                }
            }
            project.finalReport.strongScenario?.let { strong ->
                if (strong.path.size >= 2) {
                    val strongPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#805AD5")
                        strokeWidth = 5.5f
                        style = Paint.Style.STROKE
                    }
                    drawPolyline(canvas, strong.path, ::toScreen, strongPaint)
                }
            }
        }

        // 7. Markers: Peaks (green), Troughs (red), Boundary contacts & manual points (hollow orange)
        if (project.layerVisibility.showMarkers) {
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#27364B")
                textSize = 24f
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4.8f
                color = Color.parseColor("#E6A23C")
            }

            for (pt in project.points) {
                val s = toScreen(pt.position)
                fillPaint.color = when {
                    pt.isUncertain -> Color.parseColor("#E6A23C")
                    pt.type == PointType.PEAK -> Color.parseColor("#159B72")
                    else -> Color.parseColor("#E05252")
                }
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), 10f, fillPaint)
                if (showCoordinateLabels) {
                    val tag = if (pt.type == PointType.PEAK) "P" else "T"
                    canvas.drawText("$tag${pt.orderIndex + 1} ${fmt(pt.position)}", s.x.toFloat() + 14f, s.y.toFloat() - 8f, labelPaint)
                }
            }

            val allCollisions = project.ellipseCollisions + project.circleCollisions
            for (c in allCollisions) {
                val s = toScreen(c.point)
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), 13f, strokePaint)
                if (showCoordinateLabels) {
                    canvas.drawText(fmt(c.point), s.x.toFloat() + 16f, s.y.toFloat() + 18f, labelPaint)
                }
            }

            for (mc in project.manualContacts) {
                val s = toScreen(mc.position)
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), 13.5f, strokePaint)
                if (showCoordinateLabels) {
                    canvas.drawText("C${mc.orderIndex + 1} ${fmt(mc.position)}", s.x.toFloat() + 16f, s.y.toFloat() + 18f, labelPaint)
                }
            }
        }

        // Report header watermark bar
        val headerBg = Paint().apply { color = Color.argb(225, 241, 244, 248) }
        canvas.drawRect(0f, 0f, cw, 64f, headerBg)
        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#27364B")
            textSize = 28f
            isFakeBoldText = true
        }
        canvas.drawText(
            "MTZ Analyzer  |  ${project.name}  |  نقاط: ${project.points.size}  |  برخورد بیضی: ${project.ellipseCollisions.size}  |  برخورد دایره: ${project.circleCollisions.size}",
            28f,
            42f,
            headerText
        )

        // Save to cache for sharing
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9\u0600-\u06FF_-]"), "_").take(30)
        val fileName = "MTZ_${safeName}_${System.currentTimeMillis()}.png"
        val cacheFile = File(exportDir, fileName)
        FileOutputStream(cacheFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        // Also save to MediaStore Pictures/MTZ Analyzer (zero-permission on Android 10+)
        val savedToGallery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MTZ Analyzer")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    true
                } else false
            }.getOrDefault(false)
        } else {
            false
        }

        bitmap.recycle()
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )
        ExportOutput(shareUri = shareUri, savedToGallery = savedToGallery)
    }

    private fun drawGridAndAxes(
        canvas: Canvas,
        cw: Float,
        ch: Float,
        viewport: ViewportState,
        showLabels: Boolean,
        axesOpacity: Float
    ) {
        val alphaInt = (axesOpacity.coerceIn(0.05f, 1.0f) * 255).toInt().coerceIn(12, 255)
        val bounds = CoordinateEngine.visibleWorldBounds(cw, ch, viewport)
        val ppu = CoordinateEngine.effectivePixelsPerUnit(cw, ch, viewport)
        val step = CoordinateEngine.adaptiveGridStep(ppu, targetPxSpacing = 120f)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3E8EF")
            alpha = alphaInt
            strokeWidth = 1.6f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#27364B")
            alpha = alphaInt
            strokeWidth = 3f
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6B80")
            alpha = alphaInt
            textSize = 22f
        }

        val startX = floor(bounds.minX / step) * step
        val endX = ceil(bounds.maxX / step) * step
        var gx = startX
        while (gx <= endX) {
            val sx = CoordinateEngine.worldToScreen(Vec2(gx, 0.0), cw, ch, viewport).x.toFloat()
            canvas.drawLine(sx, 64f, sx, ch, gridPaint)
            if (showLabels && kotlin.math.abs(gx) > 1e-4) {
                val originY = CoordinateEngine.worldToScreen(Vec2(0.0, 0.0), cw, ch, viewport).y.toFloat()
                    .coerceIn(92f, ch - 18f)
                canvas.drawText(formatTick(gx), sx + 6f, originY + 24f, tickPaint)
            }
            gx += step
        }

        val startY = floor(bounds.minY / step) * step
        val endY = ceil(bounds.maxY / step) * step
        var gy = startY
        while (gy <= endY) {
            val sy = CoordinateEngine.worldToScreen(Vec2(0.0, gy), cw, ch, viewport).y.toFloat()
            canvas.drawLine(0f, sy, cw, sy, gridPaint)
            if (showLabels && kotlin.math.abs(gy) > 1e-4) {
                val originX = CoordinateEngine.worldToScreen(Vec2(0.0, 0.0), cw, ch, viewport).x.toFloat()
                    .coerceIn(16f, cw - 72f)
                canvas.drawText(formatTick(gy), originX + 8f, sy - 6f, tickPaint)
            }
            gy += step
        }

        val origin = CoordinateEngine.worldToScreen(Vec2(0.0, 0.0), cw, ch, viewport)
        canvas.drawLine(0f, origin.y.toFloat(), cw, origin.y.toFloat(), axisPaint)
        canvas.drawLine(origin.x.toFloat(), 64f, origin.x.toFloat(), ch, axisPaint)
        if (showLabels) {
            canvas.drawText("(0,0)", origin.x.toFloat() + 10f, origin.y.toFloat() - 10f, tickPaint)
        }
    }

    private fun drawPolyline(
        canvas: Canvas,
        points: List<Vec2>,
        toScreen: (Vec2) -> Vec2,
        paint: Paint
    ) {
        if (points.size < 2) return
        val path = Path()
        val first = toScreen(points.first())
        path.moveTo(first.x.toFloat(), first.y.toFloat())
        for (i in 1 until points.size) {
            val s = toScreen(points[i])
            path.lineTo(s.x.toFloat(), s.y.toFloat())
        }
        canvas.drawPath(path, paint)
    }

    private fun formatTick(v: Double): String {
        return if (kotlin.math.abs(v - kotlin.math.round(v)) < 1e-4) {
            kotlin.math.round(v).toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", v)
        }
    }

    private fun fmt(v: Vec2): String =
        String.format(Locale.US, "(%.1f, %.1f)", v.x, v.y)
}
