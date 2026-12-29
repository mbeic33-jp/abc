package com.example.core.cv

import com.example.core.math.CollisionEngine
import com.example.core.model.AnalysisProgress
import com.example.core.model.AutoAnalysisReview
import com.example.core.model.GeometryModel
import com.example.core.model.ImageCalibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Orchestrates the automatic image analysis pipeline on [Dispatchers.Default].
 * Immediately extracts:
 * - Peaks (small green circles)
 * - Troughs (small red circles)
 * - Curve trajectory path
 * - Candles & independent upper/lower wicks
 * - Candidate Circle & Ellipse entry, exit, and internal wall contacts (hollow orange circles)
 */
object AutoImageAnalyzer {

    suspend fun analyze(
        buffer: PixelBuffer,
        calibration: ImageCalibration,
        geometry: GeometryModel,
        onProgress: (AnalysisProgress) -> Unit = {}
    ): AutoAnalysisReview = withContext(Dispatchers.Default) {
        require(calibration.hasImage) {
            "ابتدا تصویر نمودار را آپلود کنید."
        }

        onProgress(AnalysisProgress(true, 1, 10, "بررسی کیفیت و روشنایی تصویر..."))
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 2, 10, "تشخیص و جداسازی کندل‌های سبز و قرمز..."))
        val candleBodies = CandleDetector.detectBodies(buffer)
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 3, 10, "استخراج مستقل سایه‌های بالا و پایین کندل‌ها..."))
        val candles = CandleWickDetector.attachWicksAndCalibrate(buffer, candleBodies, calibration)
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 4, 10, "حذف خطوط شبکه و جداسازی منحنی اصلی..."))
        val curveWorld = CurveDetectionEngine.extractCurve(buffer, candleBodies, calibration)
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 5, 10, "تشخیص خودکار قله‌ها (سبز) و کف‌ها/دره‌ها (قرمز)..."))
        val candidatePoints = PeakTroughDetector.detect(curveWorld)
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 6, 10, "مرتب‌سازی زمانی و تعیین جهت حرکت..."))
        val orderedPoints = candidatePoints.sortedBy { it.position.x }
            .mapIndexed { idx, p -> p.copy(orderIndex = idx) }
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 7, 10, "محاسبه تقاطع‌ها، ورود و خروج از بیضی و دایره..."))
        val allWicks = candles.flatMap { listOfNotNull(it.upperWick, it.lowerWick) }
        val previewCollisions = CollisionEngine.analyzeAll(
            curve = curveWorld,
            wicks = allWicks,
            geometry = geometry
        )
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 8, 10, "بررسی نقاط برخورد و عدم قطعیت..."))
        val uncertainCount = orderedPoints.count { it.isUncertain } +
            allWicks.count { it.isUncertain }
        coroutineContext.ensureActive()

        onProgress(AnalysisProgress(true, 9, 10, "نمایش فوری نقاط و تقاطع‌ها روی نمودار..."))
        val summary = buildString {
            append("${orderedPoints.size} قله و کف، ")
            append("${candles.size} کندل (${allWicks.size} سایه) ")
            val totalCandContacts = previewCollisions.ellipseCollisions.size + previewCollisions.circleCollisions.size
            if (totalCandContacts > 0) {
                append("و $totalCandContacts نقطه برخورد/ورود/خروج (نارنجی توخالی) تشخیص داده شد.")
            } else if (!geometry.ellipse.enabled && !geometry.circle.enabled) {
                append("استخراج شد. برای تشخیص خودکار نقاط تقاطع جداره‌ها، دایره یا بیضی را در پنل هندسه فعال کنید.")
            } else {
                append("استخراج شد.")
            }
            if (!calibration.isLocked) {
                append(" (توصیه: برای دقت بالاتر، کالیبراسیون را قفل کنید)")
            }
        }

        onProgress(AnalysisProgress(false, 10, 10, "تشخیص اتوماتیک تکمیل شد."))

        AutoAnalysisReview(
            hasPendingReview = true,
            candidatePoints = orderedPoints,
            candidateCurve = curveWorld,
            candidateCandles = candles,
            summaryMessage = summary,
            uncertainCount = uncertainCount
        )
    }
}
