package com.example.core.model

import java.util.UUID

/** 2D mathematical vector/point in calibrated world coordinates or image pixel coordinates. */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(other: Vec2): Vec2 = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2): Vec2 = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Double): Vec2 = Vec2(x * scalar, y * scalar)
    fun length(): Double = kotlin.math.hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-12) Vec2(x / len, y / len) else Vec2(0.0, 0.0)
    }
    fun dot(other: Vec2): Double = x * other.x + y * other.y
}

/**
 * Mathematical calibration linking imported image pixels to the world coordinate system.
 * Completely independent from [ViewportState] so pan/zoom after locking never alters math coordinates.
 */
data class ImageCalibration(
    val imagePath: String? = null,
    val imageWidthPx: Int = 0,
    val imageHeightPx: Int = 0,
    /** Pixel X on the image that maps to world X = 0 (e.g., center of the ellipse). */
    val originPxX: Double = 0.0,
    /** Pixel Y on the image that maps to world Y = 0. */
    val originPxY: Double = 0.0,
    /** Number of image pixels per 1 mathematical X unit. Must be > 0. */
    val pixelsPerUnitX: Double = 25.0,
    /** Number of image pixels per 1 mathematical Y unit. Must be > 0. */
    val pixelsPerUnitY: Double = 25.0,
    val isScaleCalibratedX: Boolean = false,
    val isScaleCalibratedY: Boolean = false,
    val isOriginAligned: Boolean = false,
    val isLocked: Boolean = false,
    val snapToOriginEnabled: Boolean = true,
    val imageOpacity: Float = 0.85f
) {
    val hasImage: Boolean get() = !imagePath.isNullOrBlank() && imageWidthPx > 0 && imageHeightPx > 0
    val isFullyCalibrated: Boolean
        get() = hasImage && isOriginAligned && isScaleCalibratedX && isScaleCalibratedY &&
            pixelsPerUnitX > 0.0 && pixelsPerUnitY > 0.0
    val canAutoAnalyze: Boolean get() = isFullyCalibrated && isLocked
}

/**
 * Pure viewing transformation state. Changing pan/zoom never modifies [ImageCalibration]
 * or any underlying world coordinate.
 */
data class ViewportState(
    val centerWorldX: Double = 0.0,
    val centerWorldY: Double = 0.0,
    val zoom: Float = 1.0f,
    val initialHalfRange: Double = 20.0
)

/** Circle centered at (0,0) sharing origin with the inner ellipse. */
data class CircleModel(
    val enabled: Boolean = false,
    val radius: Double = 10.0
)

/**
 * Ellipse centered at (0,0) strictly inside the circle.
 * When linked, major semi-axis [semiMajor] equals circle radius.
 */
data class EllipseModel(
    val enabled: Boolean = false,
    val semiMajor: Double = 10.0,
    val semiMinor: Double = 6.0,
    val angleDeg: Double = 0.0,
    val linkMajorToCircle: Boolean = true
)

/** Standard parabola y = curvature * (x - vertexX)^2 + vertexY. */
data class ParabolaModel(
    val enabled: Boolean = false,
    val curvature: Double = 0.08,
    val vertexX: Double = 0.0,
    val vertexY: Double = 0.0,
    val minX: Double = -20.0,
    val maxX: Double = 20.0
)

enum class WaveInitialDirection { RISING, FALLING }

/** Continuous sinusoidal wave trajectory parameters with forward-time progression. */
data class SineWaveModel(
    val enabled: Boolean = false,
    val amplitude: Double = 4.0,
    val wavelength: Double = 8.0,
    val phaseDeg: Double = 0.0,
    val yOffset: Double = 0.0,
    val startX: Double = -16.0,
    val endX: Double = 16.0,
    val initialDirection: WaveInitialDirection = WaveInitialDirection.RISING,
    val reflectOnEllipse: Boolean = true,
    val reflectOnCircle: Boolean = false
)

/** Combined geometric configuration. Starts disabled by default on new projects. */
data class GeometryModel(
    val circle: CircleModel = CircleModel(),
    val ellipse: EllipseModel = EllipseModel(),
    val parabola: ParabolaModel = ParabolaModel(),
    val sineWave: SineWaveModel = SineWaveModel()
)

enum class PointType { PEAK, TROUGH }

/** User-authored or approved Peak/Trough point in world coordinates. */
data class PeakTroughPoint(
    val id: String = UUID.randomUUID().toString(),
    val type: PointType,
    val position: Vec2,
    val orderIndex: Int = 0,
    val confidence: Float = 1.0f,
    val isUncertain: Boolean = false,
    val isApproved: Boolean = true,
    val source: String = "manual",
    val note: String = ""
)

/** Continuous extracted or interpolated curve path in world coordinates. */
data class CurvePath(
    val points: List<Vec2> = emptyList(),
    val source: String = "spline",
    val confidence: Float = 1.0f
)

enum class CandleColor { GREEN, RED, NEUTRAL }

enum class WickSide { UPPER, LOWER }

/** Independent candle wick segment. Strictly separate from candle body. */
data class CandleWick(
    val id: String = UUID.randomUUID().toString(),
    val candleId: String,
    val side: WickSide,
    val start: Vec2,
    val end: Vec2,
    val confidence: Float = 0.8f,
    val isUncertain: Boolean = false,
    val isApproved: Boolean = true
)

/** Detected candlestick. CollisionEngine MUST NOT use bodyTop/bodyBottom. */
data class Candle(
    val id: String = UUID.randomUUID().toString(),
    val color: CandleColor,
    val centerX: Double,
    val bodyTopY: Double,
    val bodyBottomY: Double,
    val bodyWidth: Double,
    val upperWick: CandleWick? = null,
    val lowerWick: CandleWick? = null,
    val confidence: Float = 0.8f
)

enum class CollisionTarget { CIRCLE, ELLIPSE }

enum class CollisionKind { ENTRY, EXIT, TANGENT }

enum class CollisionSource { CURVE, UPPER_WICK, LOWER_WICK }

/** Exact geometric boundary contact record. */
data class CollisionRecord(
    val id: String = UUID.randomUUID().toString(),
    val target: CollisionTarget,
    val source: CollisionSource,
    val kind: CollisionKind,
    val point: Vec2,
    val direction: Vec2,
    val orderIndex: Int,
    val isConfirmed: Boolean = true,
    val isUncertain: Boolean = false,
    val referenceId: String = "",
    val note: String = ""
)

/** Future trajectory estimate with honest uncertainty reporting. */
data class PredictionResult(
    val hasEnoughData: Boolean = false,
    val message: String = "برای پیش‌بینی معتبر، داده‌های تأییدشده کافی نیست.",
    val predictedCurve: List<Vec2> = emptyList(),
    val upperBand: List<Vec2> = emptyList(),
    val lowerBand: List<Vec2> = emptyList(),
    val estimatedEllipseExit: Vec2? = null,
    val estimatedCircleExit: Vec2? = null,
    val confidence: Float = 0.0f,
    val trendDirection: String = "نامشخص",
    val averageAmplitude: Double = 0.0,
    val averageHalfWavelength: Double = 0.0,
    val generatedAtMs: Long = 0L
)

/** Candidate item awaiting explicit user review after automatic analysis. */
data class AutoAnalysisReview(
    val hasPendingReview: Boolean = false,
    val candidatePoints: List<PeakTroughPoint> = emptyList(),
    val candidateCurve: List<Vec2> = emptyList(),
    val candidateCandles: List<Candle> = emptyList(),
    val summaryMessage: String = "",
    val uncertainCount: Int = 0
)

enum class ValidationSeverity { ERROR, WARNING, INFO }

data class ValidationIssue(
    val code: String,
    val message: String,
    val severity: ValidationSeverity
)

/** Manual boundary contact / intersection point marked as a hollow orange circle. */
data class ManualContactPoint(
    val id: String = UUID.randomUUID().toString(),
    val position: Vec2,
    val target: CollisionTarget = CollisionTarget.ELLIPSE,
    val kind: CollisionKind = CollisionKind.ENTRY,
    val orderIndex: Int = 0,
    val note: String = ""
)

/** One probabilistic post-exit trajectory branch produced by FinalCalculationEngine. */
data class FinalScenario(
    val label: String,
    val probability: Float,
    val angleDeg: Double,
    val targetPoint: Vec2,
    val path: List<Vec2> = emptyList(),
    val isStrong: Boolean = true
)

/** Output report for the "محاسبات نهایی" (Final Calculations) mathematical solver. */
data class FinalCalculationReport(
    val hasResult: Boolean = false,
    val summary: String = "",
    val formulaExplanation: String = "",
    val parabolaA: Double = 0.0,
    val parabolaB: Double = 0.0,
    val parabolaC: Double = 0.0,
    val fitRSquared: Double = 0.0,
    val ellipseEntryPoint: Vec2? = null,
    val ellipseExitPoint: Vec2? = null,
    val ellipseExitAngleDeg: Double = 0.0,
    val circleExitPoint: Vec2? = null,
    val circleExitAngleDeg: Double? = null,
    val strongScenario: FinalScenario? = null,
    val weakScenario: FinalScenario? = null,
    val generatedAtMs: Long = 0L
)

/** Visibility and opacity controls for the 6 independent chart rendering layers. */
data class LayerVisibility(
    val showImage: Boolean = true,
    val showGridAndAxes: Boolean = true,
    val axesOpacity: Float = 1.0f,
    val showCurves: Boolean = true,
    val showGeometry: Boolean = true,
    val showMarkers: Boolean = true,
    val showCandlesAndWicks: Boolean = true,
    val showPrediction: Boolean = true,
    val showCoordinateLabels: Boolean = true
)

/** Complete workspace snapshot stored in Room and tracked by Undo/Redo. */
data class ProjectData(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "پروژه بدون نام",
    val description: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val calibration: ImageCalibration = ImageCalibration(),
    val geometry: GeometryModel = GeometryModel(),
    val points: List<PeakTroughPoint> = emptyList(),
    val manualContacts: List<ManualContactPoint> = emptyList(),
    val approvedCurve: CurvePath = CurvePath(),
    val candles: List<Candle> = emptyList(),
    val ellipseCollisions: List<CollisionRecord> = emptyList(),
    val circleCollisions: List<CollisionRecord> = emptyList(),
    val prediction: PredictionResult = PredictionResult(),
    val finalReport: FinalCalculationReport = FinalCalculationReport(),
    val pendingReview: AutoAnalysisReview = AutoAnalysisReview(),
    val analysisHistory: List<String> = emptyList(),
    val layerVisibility: LayerVisibility = LayerVisibility()
)

/** Lightweight summary row for the Home project management screen. */
data class ProjectSummary(
    val id: String,
    val name: String,
    val description: String,
    val thumbnailPath: String?,
    val updatedAtMs: Long,
    val isLocked: Boolean,
    val pointCount: Int,
    val collisionCount: Int,
    val hasPrediction: Boolean
)

/** Persisted app-level settings. */
data class AppSettings(
    val defaultHalfRange: Double = 20.0,
    val snapThresholdWorld: Double = 0.85,
    val collisionTolerance: Double = 0.12,
    val showCoordinateLabels: Boolean = true,
    val showGridByDefault: Boolean = true,
    val exportWidthPx: Int = 2400,
    val exportHeightPx: Int = 1600,
    val autoSaveEnabled: Boolean = true
)

/** Active tool selected in the main chart workspace. */
enum class WorkspaceTool {
    PAN_SELECT,
    MOVE_IMAGE,
    ADD_PEAK,
    ADD_TROUGH,
    ADD_CONTACT,
    EDIT_POINT,
    CALIBRATE_ORIGIN
}

/** Sliding panel tabs inside the chart workspace. */
enum class WorkspacePanelTab {
    CALIBRATION,
    GEOMETRY,
    POINTS,
    CANDLES,
    RESULTS
}

/** Selection payload for showing the marker details bar/card. */
sealed class SelectedMarker {
    data class Point(val point: PeakTroughPoint) : SelectedMarker()
    data class Contact(val contact: ManualContactPoint) : SelectedMarker()
    data class Collision(val record: CollisionRecord) : SelectedMarker()
    data class Wick(val wick: CandleWick, val candleColor: CandleColor) : SelectedMarker()
}

/** Progress reporting for asynchronous image analysis. */
data class AnalysisProgress(
    val isRunning: Boolean = false,
    val stepIndex: Int = 0,
    val totalSteps: Int = 10,
    val stageLabel: String = ""
)
