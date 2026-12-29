package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.cv.AutoImageAnalyzer
import com.example.core.history.HistoryManager
import com.example.core.math.CollisionEngine
import com.example.core.math.CoordinateEngine
import com.example.core.math.FinalCalculationEngine
import com.example.core.math.GeometryEngine
import com.example.core.math.PredictionEngine
import com.example.core.math.TrajectoryEngine
import com.example.core.math.ValidationEngine
import com.example.core.model.AnalysisProgress
import com.example.core.model.AppSettings
import com.example.core.model.AutoAnalysisReview
import com.example.core.model.CollisionKind
import com.example.core.model.CollisionTarget
import com.example.core.model.CurvePath
import com.example.core.model.GeometryModel
import com.example.core.model.LayerVisibility
import com.example.core.model.ManualContactPoint
import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.ProjectData
import com.example.core.model.SelectedMarker
import com.example.core.model.ValidationIssue
import com.example.core.model.Vec2
import com.example.core.model.ViewportState
import com.example.core.model.WickSide
import com.example.core.model.WorkspacePanelTab
import com.example.core.model.WorkspaceTool
import com.example.data.ExportManager
import com.example.data.ImageManager
import com.example.data.ProjectRepository
import com.example.data.SettingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WorkspaceUiState(
    val isLoading: Boolean = true,
    val project: ProjectData? = null,
    val displayBitmap: Bitmap? = null,
    val viewport: ViewportState = ViewportState(),
    val settings: AppSettings = AppSettings(),
    val activeTool: WorkspaceTool = WorkspaceTool.PAN_SELECT,
    val activePanelTab: WorkspacePanelTab = WorkspacePanelTab.CALIBRATION,
    val isPanelOpen: Boolean = false,
    val isFullScreen: Boolean = false,
    val selectedMarker: SelectedMarker? = null,
    val hoverWorld: Vec2? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoLabel: String? = null,
    val redoLabel: String? = null,
    val validationIssues: List<ValidationIssue> = emptyList(),
    val analysisProgress: AnalysisProgress = AnalysisProgress(),
    val isExporting: Boolean = false,
    val lastExportUri: Uri? = null,
    val toastMessage: String? = null
)

class WorkspaceViewModel(
    private val projectId: String,
    private val repository: ProjectRepository,
    private val imageManager: ImageManager,
    private val exportManager: ExportManager,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()

    private val history = HistoryManager<ProjectData>(maxDepth = 80)
    private var saveJob: Job? = null
    private var analyzeJob: Job? = null
    private var dragSnapshotTaken: Boolean = false

    init {
        loadProject()
    }

    private fun loadProject() {
        viewModelScope.launch {
            val settings = settingsDataStore.settingsFlow.first()
            val loaded = repository.loadProject(projectId) ?: repository.createProject("تحلیل جدید")
            val bitmap = loaded.calibration.imagePath?.let { path ->
                imageManager.loadDisplayBitmap(path)
            }
            val initialViewport = ViewportState(initialHalfRange = settings.defaultHalfRange)
            _state.value = WorkspaceUiState(
                isLoading = false,
                project = loaded,
                displayBitmap = bitmap,
                viewport = initialViewport,
                settings = settings,
                validationIssues = collectIssues(loaded)
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        analyzeJob?.cancel()
        saveJob?.cancel()
        // Save immediately on exit to prevent any lost work
        _state.value.project?.let { p ->
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                runCatching { repository.saveProject(p) }
            }
        }
    }

    // ---- Viewport navigation (strictly independent from calibration!) ----

    fun updateViewport(viewport: ViewportState) {
        _state.update { it.copy(viewport = viewport) }
    }

    fun resetViewport() {
        val halfRange = _state.value.settings.defaultHalfRange
        _state.update {
            it.copy(
                viewport = ViewportState(
                    centerWorldX = 0.0,
                    centerWorldY = 0.0,
                    zoom = 1.0f,
                    initialHalfRange = halfRange
                ),
                toastMessage = "نمای نمودار به محدوده اولیه بازگشت."
            )
        }
    }

    fun setHoverWorld(pos: Vec2?) {
        _state.update { it.copy(hoverWorld = pos) }
    }

    // ---- UI Tools / Panels ----

    fun setActiveTool(tool: WorkspaceTool) {
        val current = _state.value.project
        if (tool == WorkspaceTool.MOVE_IMAGE && current?.calibration?.isLocked == true) {
            _state.update { it.copy(toastMessage = "تصویر قفل است. برای جابه‌جایی تصویر ابتدا قفل را باز کنید.") }
            return
        }
        _state.update { it.copy(activeTool = tool) }
    }

    fun openPanel(tab: WorkspacePanelTab) {
        _state.update {
            it.copy(
                activePanelTab = tab,
                isPanelOpen = true,
                isFullScreen = false
            )
        }
    }

    fun closePanel() {
        _state.update { it.copy(isPanelOpen = false) }
    }

    fun toggleFullScreen() {
        _state.update {
            it.copy(
                isFullScreen = !it.isFullScreen,
                isPanelOpen = if (!it.isFullScreen) false else it.isPanelOpen
            )
        }
    }

    fun selectMarker(marker: SelectedMarker?) {
        _state.update { it.copy(selectedMarker = marker) }
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun clearExportUri() {
        _state.update { it.copy(lastExportUri = null) }
    }

    // ---- Image Import & Calibration ----

    fun importImage(uri: Uri) {
        val current = _state.value.project ?: return
        viewModelScope.launch {
            runCatching {
                _state.update { it.copy(toastMessage = "در حال بارگذاری تصویر...") }
                val imported = imageManager.importImageForProject(current.id, uri)
                val displayBmp = imageManager.loadDisplayBitmap(imported.filePath)
                val basePpu = (maxOf(imported.widthPx, imported.heightPx) / 28.0).coerceAtLeast(10.0)
                val newCalibration = current.calibration.copy(
                    imagePath = imported.filePath,
                    imageWidthPx = imported.widthPx,
                    imageHeightPx = imported.heightPx,
                    originPxX = imported.widthPx * 0.5,
                    originPxY = imported.heightPx * 0.5,
                    pixelsPerUnitX = basePpu,
                    pixelsPerUnitY = basePpu,
                    isOriginAligned = false,
                    isScaleCalibratedX = false,
                    isScaleCalibratedY = false,
                    isLocked = false
                )
                mutateProject(
                    label = "ورود تصویر نمودار",
                    recompute = false,
                    thumbnailPath = imported.thumbnailPath
                ) { p ->
                    p.copy(
                        calibration = newCalibration,
                        layerVisibility = p.layerVisibility.copy(showImage = true)
                    ).appendHistory("تصویر وارد شد (${imported.widthPx}×${imported.heightPx})")
                }
                _state.update {
                    it.copy(
                        displayBitmap = displayBmp,
                        activeTool = WorkspaceTool.MOVE_IMAGE,
                        activePanelTab = WorkspacePanelTab.CALIBRATION,
                        isPanelOpen = true,
                        toastMessage = "تصویر وارد شد. مرکز بیضی را روی (0,0) تنظیم و مقیاس محورها را کالیبره کنید."
                    )
                }
            }.onFailure { err ->
                Log.e("WorkspaceVM", "Image import failed", err)
                _state.update { it.copy(toastMessage = "خطا در ورود تصویر: ${err.localizedMessage}") }
            }
        }
    }

    fun createCameraCaptureFile(): File = imageManager.createCameraCaptureFile()

    fun handleImageDrag(
        dxScreen: Float,
        dyScreen: Float,
        zoomFactor: Float,
        canvasW: Float,
        canvasH: Float
    ) {
        val current = _state.value.project ?: return
        if (!current.calibration.hasImage || current.calibration.isLocked) return

        val vp = _state.value.viewport
        val screenPpu = CoordinateEngine.effectivePixelsPerUnit(canvasW, canvasH, vp).toDouble()
        val cal = current.calibration

        val dWorldX = dxScreen / screenPpu
        val dWorldY = -dyScreen / screenPpu
        val newOriginPxX = (cal.originPxX - dWorldX * cal.pixelsPerUnitX)
        val newOriginPxY = (cal.originPxY + dWorldY * cal.pixelsPerUnitY)

        // Apply pinch scaling proportionally to both axes when dragging image freely
        val safeZoom = zoomFactor.toDouble().coerceIn(0.85, 1.18)
        val newPpuX = (cal.pixelsPerUnitX / safeZoom).coerceIn(1.0, 800.0)
        val newPpuY = (cal.pixelsPerUnitY / safeZoom).coerceIn(1.0, 800.0)

        // Check magnetic snap against image center
        val imgCenterWorld = CoordinateEngine.imagePixelToWorld(
            Vec2(cal.imageWidthPx * 0.5, cal.imageHeightPx * 0.5),
            cal.copy(originPxX = newOriginPxX, originPxY = newOriginPxY, pixelsPerUnitX = newPpuX, pixelsPerUnitY = newPpuY)
        )
        val (_, snapped) = CoordinateEngine.snapToOrigin(
            imgCenterWorld,
            _state.value.settings.snapThresholdWorld,
            cal.snapToOriginEnabled
        )

        val finalOriginX = if (snapped) cal.imageWidthPx * 0.5 else newOriginPxX
        val finalOriginY = if (snapped) cal.imageHeightPx * 0.5 else newOriginPxY

        val updated = current.copy(
            calibration = cal.copy(
                originPxX = finalOriginX,
                originPxY = finalOriginY,
                pixelsPerUnitX = newPpuX,
                pixelsPerUnitY = newPpuY,
                isOriginAligned = snapped || cal.isOriginAligned
            )
        )
        _state.update { it.copy(project = updated, validationIssues = collectIssues(updated)) }
        scheduleSave(updated)
    }

    fun setOriginByTapWorld(worldTap: Vec2) {
        val current = _state.value.project ?: return
        if (current.calibration.isLocked) {
            _state.update { it.copy(toastMessage = "برای تغییر مبدأ ابتدا قفل کالیبراسیون را باز کنید.") }
            return
        }
        val tappedPx = CoordinateEngine.worldToImagePixel(worldTap, current.calibration)
        mutateProject("تراز مبدأ (0,0)", recompute = false) { p ->
            p.copy(
                calibration = p.calibration.copy(
                    originPxX = tappedPx.x,
                    originPxY = tappedPx.y,
                    isOriginAligned = true
                )
            ).appendHistory("مرکز مختصات روی تصویر تراز شد.")
        }
        _state.update {
            it.copy(
                activeTool = WorkspaceTool.PAN_SELECT,
                toastMessage = "مبدأ (0,0) روی نقطه انتخاب‌شده تراز شد. اکنون مقیاس محورهای X و Y را تأیید کنید."
            )
        }
    }

    fun alignImageCenterToOrigin() {
        val current = _state.value.project ?: return
        if (!current.calibration.hasImage || current.calibration.isLocked) return
        mutateProject("اسنپ مرکز تصویر به (0,0)", recompute = false) { p ->
            p.copy(
                calibration = p.calibration.copy(
                    originPxX = p.calibration.imageWidthPx * 0.5,
                    originPxY = p.calibration.imageHeightPx * 0.5,
                    isOriginAligned = true
                )
            ).appendHistory("مرکز تصویر با اسنپ مغناطیسی روی مبدأ (0,0) قرار گرفت.")
        }
        _state.update { it.copy(toastMessage = "مرکز تصویر روی مبدأ (0,0) تراز شد.") }
    }

    fun updateCalibrationScale(
        pixelsPerUnitX: Double,
        pixelsPerUnitY: Double,
        markCalibratedX: Boolean = true,
        markCalibratedY: Boolean = true
    ) {
        if (pixelsPerUnitX <= 0.0 || pixelsPerUnitY <= 0.0) return
        mutateProject("کالیبراسیون مقیاس محورها", recompute = false) { p ->
            p.copy(
                calibration = p.calibration.copy(
                    pixelsPerUnitX = pixelsPerUnitX.coerceIn(1.0, 800.0),
                    pixelsPerUnitY = pixelsPerUnitY.coerceIn(1.0, 800.0),
                    isScaleCalibratedX = markCalibratedX,
                    isScaleCalibratedY = markCalibratedY
                )
            ).appendHistory("مقیاس کالیبره شد: X=${fmt1(pixelsPerUnitX)} / Y=${fmt1(pixelsPerUnitY)}")
        }
    }

    fun confirmOriginAligned(aligned: Boolean) {
        mutateProject("تأیید تراز مبدأ", recompute = false) { p ->
            p.copy(calibration = p.calibration.copy(isOriginAligned = aligned))
        }
    }

    fun toggleSnapToOrigin(enabled: Boolean) {
        mutateProject("تغییر اسنپ مغناطیسی", recompute = false) { p ->
            p.copy(calibration = p.calibration.copy(snapToOriginEnabled = enabled))
        }
    }

    fun updateImageOpacity(opacity: Float) {
        val current = _state.value.project ?: return
        val updated = current.copy(calibration = current.calibration.copy(imageOpacity = opacity.coerceIn(0.1f, 1.0f)))
        _state.update { it.copy(project = updated) }
        scheduleSave(updated)
    }

    fun updateAxesOpacity(opacity: Float) {
        val current = _state.value.project ?: return
        val updated = current.copy(
            layerVisibility = current.layerVisibility.copy(axesOpacity = opacity.coerceIn(0.05f, 1.0f))
        )
        _state.update { it.copy(project = updated) }
        scheduleSave(updated)
    }

    fun toggleCalibrationLock() {
        val current = _state.value.project ?: return
        val targetLocked = !current.calibration.isLocked
        mutateProject(if (targetLocked) "قفل کالیبراسیون" else "باز کردن قفل کالیبراسیون", recompute = false) { p ->
            p.copy(
                calibration = p.calibration.copy(isLocked = targetLocked)
            ).appendHistory(if (targetLocked) "کالیبراسیون قفل شد." else "قفل کالیبراسیون باز شد.")
        }
        _state.update {
            it.copy(
                activeTool = if (targetLocked && it.activeTool == WorkspaceTool.MOVE_IMAGE) {
                    WorkspaceTool.PAN_SELECT
                } else {
                    it.activeTool
                },
                toastMessage = if (targetLocked) {
                    "کالیبراسیون قفل شد. اکنون می‌توانید با یک انگشت جابه‌جا و با دو انگشت زوم کنید."
                } else {
                    "قفل باز شد. امکان ویرایش موقعیت و مقیاس تصویر فعال است."
                }
            )
        }
    }

    // ---- Geometry Engine ----

    fun updateGeometry(geometry: GeometryModel, label: String = "تغییر پارامترهای هندسه") {
        val normalized = GeometryEngine.normalize(geometry)
        mutateProject(label, recompute = true) { p ->
            p.copy(geometry = normalized)
        }
    }

    // ---- Peak & Trough Points ----

    fun handleCanvasTapWorld(world: Vec2) {
        when (_state.value.activeTool) {
            WorkspaceTool.ADD_PEAK -> addPoint(PointType.PEAK, world)
            WorkspaceTool.ADD_TROUGH -> addPoint(PointType.TROUGH, world)
            WorkspaceTool.ADD_CONTACT -> addManualContact(world)
            WorkspaceTool.CALIBRATE_ORIGIN -> setOriginByTapWorld(world)
            else -> Unit
        }
    }

    fun addManualContact(
        world: Vec2,
        target: CollisionTarget = CollisionTarget.ELLIPSE,
        kind: CollisionKind = CollisionKind.ENTRY,
        note: String = ""
    ) {
        val (snapped, _) = CoordinateEngine.snapToOrigin(
            world,
            _state.value.settings.snapThresholdWorld * 0.3,
            false
        )
        // Auto-infer whether tap is closer to circle or ellipse when both are enabled
        val geom = _state.value.project?.geometry
        val inferredTarget = if (geom != null && geom.circle.enabled && geom.ellipse.enabled) {
            val dEllipse = kotlin.math.abs(GeometryEngine.ellipseSignedDistance(snapped, geom.ellipse))
            val dCircle = kotlin.math.abs(GeometryEngine.circleSignedDistance(snapped, geom.circle))
            if (dCircle < dEllipse) CollisionTarget.CIRCLE else CollisionTarget.ELLIPSE
        } else target

        val autoNote = note.ifBlank {
            val tLabel = if (inferredTarget == CollisionTarget.CIRCLE) "دایره" else "بیضی"
            val kLabel = when (kind) {
                CollisionKind.ENTRY -> "ورود به"
                CollisionKind.EXIT -> "خروج از"
                CollisionKind.TANGENT -> "برخورد با"
            }
            "$kLabel جداره $tLabel"
        }

        val contact = ManualContactPoint(
            position = snapped,
            target = inferredTarget,
            kind = kind,
            note = autoNote
        )
        mutateProject("افزودن نقطه برخورد نارنجی", recompute = true) { p ->
            val ordered = (p.manualContacts + contact)
                .sortedBy { it.position.x }
                .mapIndexed { i, c -> c.copy(orderIndex = i) }
            p.copy(manualContacts = ordered)
        }
    }

    fun deleteManualContact(contactId: String) {
        mutateProject("حذف نقطه برخورد", recompute = true) { p ->
            val remaining = p.manualContacts.filterNot { it.id == contactId }
                .mapIndexed { i, c -> c.copy(orderIndex = i) }
            p.copy(manualContacts = remaining)
        }
        if ((_state.value.selectedMarker as? SelectedMarker.Contact)?.contact?.id == contactId) {
            _state.update { it.copy(selectedMarker = null) }
        }
    }

    fun runFinalCalculations() {
        val current = _state.value.project ?: return
        val normGeom = GeometryEngine.normalize(current.geometry)
        val report = FinalCalculationEngine.calculate(
            points = current.points,
            manualContacts = current.manualContacts,
            ellipseCollisions = current.ellipseCollisions,
            circleCollisions = current.circleCollisions,
            curve = current.approvedCurve.points,
            geometry = normGeom
        )
        mutateProject("محاسبات نهایی خروج از بیضی و دایره", recompute = false) { p ->
            p.copy(finalReport = report)
                .appendHistory(if (report.hasResult) report.summary else "محاسبات نهایی: داده کافی نبود.")
        }
        _state.update {
            it.copy(
                activePanelTab = WorkspacePanelTab.RESULTS,
                isPanelOpen = true,
                toastMessage = if (report.hasResult) {
                    "محاسبات نهایی و پیش‌بینی خروج از بیضی و دایره انجام شد."
                } else {
                    report.summary
                }
            )
        }
    }

    fun addPoint(type: PointType, world: Vec2, note: String = "") {
        val (snapped, _) = CoordinateEngine.snapToOrigin(
            world,
            _state.value.settings.snapThresholdWorld * 0.45,
            _state.value.project?.calibration?.snapToOriginEnabled == true
        )
        val point = PeakTroughPoint(
            type = type,
            position = snapped,
            confidence = 1.0f,
            isUncertain = false,
            isApproved = true,
            source = "manual",
            note = note
        )
        val label = if (type == PointType.PEAK) "افزودن قله" else "افزودن دره"
        mutateProject(label, recompute = true) { p ->
            val ordered = TrajectoryEngine.orderAlternatingPeaksAndTroughs(p.points + point)
            p.copy(points = ordered)
        }
    }

    fun updatePointPosition(pointId: String, newPos: Vec2, recordHistory: Boolean = true) {
        if (recordHistory) {
            mutateProject("ویرایش مختصات نقطه", recompute = true) { p ->
                val updatedList = p.points.map {
                    if (it.id == pointId) it.copy(position = newPos, isUncertain = false, isApproved = true) else it
                }
                p.copy(points = TrajectoryEngine.orderAlternatingPeaksAndTroughs(updatedList))
            }
        } else {
            val current = _state.value.project ?: return
            val updatedList = current.points.map {
                if (it.id == pointId) it.copy(position = newPos, isUncertain = false, isApproved = true) else it
            }
            val recomputed = recomputeDerived(current.copy(points = updatedList))
            _state.update { it.copy(project = recomputed, validationIssues = collectIssues(recomputed)) }
        }
    }

    fun onPointDragStart(point: PeakTroughPoint) {
        val current = _state.value.project ?: return
        if (!dragSnapshotTaken) {
            history.push(current, "جابه‌جایی نقطه")
            dragSnapshotTaken = true
            syncHistoryFlags()
        }
    }

    fun onPointDragEnd() {
        dragSnapshotTaken = false
        _state.value.project?.let { p ->
            val ordered = p.copy(points = TrajectoryEngine.orderAlternatingPeaksAndTroughs(p.points))
            val recomputed = recomputeDerived(ordered)
            _state.update { it.copy(project = recomputed, validationIssues = collectIssues(recomputed)) }
            scheduleSave(recomputed)
        }
    }

    fun deletePoint(pointId: String) {
        mutateProject("حذف نقطه", recompute = true) { p ->
            val remaining = p.points.filterNot { it.id == pointId }
            p.copy(points = TrajectoryEngine.orderAlternatingPeaksAndTroughs(remaining))
        }
        if ((_state.value.selectedMarker as? SelectedMarker.Point)?.point?.id == pointId) {
            _state.update { it.copy(selectedMarker = null) }
        }
    }

    /** Deletes ONLY Peak/Trough & manual contact points while preserving image, axes, and calibration. */
    fun deleteAllPoints() {
        mutateProject("حذف تمام نقاط", recompute = true) { p ->
            p.copy(
                points = emptyList(),
                manualContacts = emptyList(),
                approvedCurve = CurvePath()
            ).appendHistory("تمام نقاط قله، دره و برخورد حذف شدند (تصویر و کالیبراسیون حفظ شد).")
        }
        _state.update { it.copy(selectedMarker = null, toastMessage = "تمام نقاط حذف شدند؛ تصویر و کالیبراسیون حفظ شد.") }
    }

    // ---- Automatic Image Analysis & Review Approval ----

    fun runAutoImageAnalysis() {
        val current = _state.value.project ?: return
        val imagePath = current.calibration.imagePath
        if (!current.calibration.hasImage || imagePath.isNullOrBlank()) {
            _state.update {
                it.copy(toastMessage = "ابتدا تصویر نمودار را از گالری یا دوربین آپلود کنید.")
            }
            return
        }

        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            try {
                _state.update {
                    it.copy(
                        analysisProgress = AnalysisProgress(true, 0, 10, "آماده‌سازی تصویر برای تشخیص اتوماتیک...")
                    )
                }
                val buffer = imageManager.loadAnalysisBuffer(imagePath, maxDim = 900)
                    ?: error("باز کردن تصویر برای پردازش ناموفق بود.")
                val review = AutoImageAnalyzer.analyze(
                    buffer = buffer,
                    calibration = current.calibration,
                    geometry = GeometryEngine.normalize(current.geometry),
                    onProgress = { prog ->
                        _state.update { it.copy(analysisProgress = prog) }
                    }
                )
                // Immediately display detected peaks (green), troughs (red), curve, candles/wicks
                // and exact circle/ellipse entry/exit/contact points (hollow orange circles)!
                mutateProject("تشخیص اتوماتیک تصویر", recompute = true) { p ->
                    val orderedPts = TrajectoryEngine.orderAlternatingPeaksAndTroughs(
                        review.candidatePoints.map { it.copy(isApproved = true) }
                    )
                    p.copy(
                        points = orderedPts,
                        approvedCurve = CurvePath(points = review.candidateCurve, source = "auto_approved"),
                        candles = review.candidateCandles,
                        pendingReview = review
                    ).appendHistory(review.summaryMessage)
                }
                _state.update {
                    it.copy(
                        analysisProgress = AnalysisProgress(false, 10, 10, ""),
                        toastMessage = review.summaryMessage
                    )
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        analysisProgress = AnalysisProgress(false),
                        toastMessage = "تحلیل خودکار لغو شد."
                    )
                }
            } catch (e: Exception) {
                Log.e("WorkspaceVM", "Auto analysis failed", e)
                _state.update {
                    it.copy(
                        analysisProgress = AnalysisProgress(false),
                        toastMessage = "خطا در تحلیل تصویر: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun cancelAutoAnalysis() {
        analyzeJob?.cancel()
    }

    fun approvePendingReview() {
        val current = _state.value.project ?: return
        val review = current.pendingReview
        if (!review.hasPendingReview) return

        mutateProject("تأیید نتایج تحلیل خودکار", recompute = true) { p ->
            val approvedPts = review.candidatePoints.map {
                it.copy(isApproved = true)
            }.let { TrajectoryEngine.orderAlternatingPeaksAndTroughs(it) }
            p.copy(
                points = approvedPts,
                approvedCurve = CurvePath(points = review.candidateCurve, source = "auto_approved"),
                candles = review.candidateCandles,
                pendingReview = AutoAnalysisReview()
            ).appendHistory("نتایج تحلیل خودکار تأیید و وارد موتور برخورد و پیش‌بینی شد.")
        }
        _state.update {
            it.copy(
                activePanelTab = WorkspacePanelTab.RESULTS,
                toastMessage = "نتایج تأیید و محاسبات برخورد و پیش‌بینی به‌روزرسانی شد."
            )
        }
    }

    fun rejectPendingReview() {
        mutateProject("رد نتایج تحلیل خودکار", recompute = false) { p ->
            p.copy(pendingReview = AutoAnalysisReview())
                .appendHistory("پیشنهادهای تحلیل خودکار رد شدند.")
        }
        _state.update { it.copy(toastMessage = "نتایج موقت حذف شدند.") }
    }

    fun removePendingCandidate(pointId: String) {
        val current = _state.value.project ?: return
        val filtered = current.pendingReview.candidatePoints.filterNot { it.id == pointId }
        val updated = current.copy(
            pendingReview = current.pendingReview.copy(candidatePoints = filtered)
        )
        _state.update { it.copy(project = updated) }
        scheduleSave(updated)
    }

    fun toggleWickApproval(candleId: String, side: WickSide) {
        mutateProject("تغییر وضعیت سایه کندل", recompute = true) { p ->
            val updatedCandles = p.candles.map { c ->
                if (c.id != candleId) c
                else if (side == WickSide.UPPER) {
                    c.copy(upperWick = c.upperWick?.let { it.copy(isApproved = !it.isApproved) })
                } else {
                    c.copy(lowerWick = c.lowerWick?.let { it.copy(isApproved = !it.isApproved) })
                }
            }
            p.copy(candles = updatedCandles)
        }
    }

    // ---- Layer Visibility ----

    fun updateLayers(layers: LayerVisibility) {
        val current = _state.value.project ?: return
        val updated = current.copy(layerVisibility = layers)
        _state.update { it.copy(project = updated) }
        scheduleSave(updated)
    }

    // ---- Undo / Redo ----

    fun undo() {
        val current = _state.value.project ?: return
        val entry = history.undo(current) ?: return
        val restored = recomputeDerived(entry.state)
        _state.update {
            it.copy(
                project = restored,
                validationIssues = collectIssues(restored),
                toastMessage = "واگرد: ${entry.label}"
            )
        }
        syncHistoryFlags()
        scheduleSave(restored)
    }

    fun redo() {
        val current = _state.value.project ?: return
        val entry = history.redo(current) ?: return
        val restored = recomputeDerived(entry.state)
        _state.update {
            it.copy(
                project = restored,
                validationIssues = collectIssues(restored),
                toastMessage = "ازنو: ${entry.label}"
            )
        }
        syncHistoryFlags()
        scheduleSave(restored)
    }

    // ---- High-Resolution Export ----

    fun exportReport(showCoordinateLabels: Boolean) {
        val current = _state.value.project ?: return
        val settings = _state.value.settings
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true) }
            runCatching {
                exportManager.exportHighResPng(
                    project = current,
                    viewport = _state.value.viewport,
                    widthPx = settings.exportWidthPx,
                    heightPx = settings.exportHeightPx,
                    showCoordinateLabels = showCoordinateLabels
                )
            }.onSuccess { output ->
                _state.update {
                    it.copy(
                        isExporting = false,
                        lastExportUri = output.shareUri,
                        toastMessage = if (output.savedToGallery) {
                            "گزارش با کیفیت بالا در گالری ذخیره و آماده اشتراک‌گذاری است."
                        } else {
                            "گزارش با کیفیت بالا آماده اشتراک‌گذاری است."
                        }
                    )
                }
            }.onFailure { err ->
                Log.e("WorkspaceVM", "Export failed", err)
                _state.update {
                    it.copy(
                        isExporting = false,
                        toastMessage = "خطا در خروجی تصویر: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    // ---- Internal mutation & recomputation ----

    private fun mutateProject(
        label: String,
        recompute: Boolean,
        thumbnailPath: String? = null,
        transform: (ProjectData) -> ProjectData
    ) {
        val current = _state.value.project ?: return
        history.push(current, label)
        val mutated = transform(current)
        val finalProject = if (recompute) recomputeDerived(mutated) else mutated
        _state.update {
            it.copy(
                project = finalProject,
                validationIssues = collectIssues(finalProject)
            )
        }
        syncHistoryFlags()
        scheduleSave(finalProject, thumbnailPath)
    }

    private fun recomputeDerived(project: ProjectData): ProjectData {
        val normGeom = GeometryEngine.normalize(project.geometry)
        // Re-interpolate curve from manual points if user has points (preserving exact coordinates!)
        val curvePoints = if (project.points.size >= 2) {
            TrajectoryEngine.interpolatePeaksAndTroughs(project.points)
        } else if (project.approvedCurve.source == "auto_approved") {
            project.approvedCurve.points
        } else if (normGeom.sineWave.enabled) {
            TrajectoryEngine.generateSineWave(normGeom.sineWave, normGeom).points
        } else {
            emptyList()
        }

        // Strict analytical rule: ONLY wicks are passed to CollisionEngine, NEVER candle bodies!
        val approvedWicks = project.candles.flatMap { listOfNotNull(it.upperWick, it.lowerWick) }
        val report = CollisionEngine.analyzeAll(
            curve = curvePoints,
            wicks = approvedWicks,
            geometry = normGeom,
            tangentTolerance = _state.value.settings.collisionTolerance
        )

        val prediction = PredictionEngine.predict(
            approvedPoints = project.points,
            approvedCurve = curvePoints,
            geometry = normGeom,
            previousEllipseCollisions = report.ellipseCollisions,
            previousCircleCollisions = report.circleCollisions
        )

        val finalReport = if (project.finalReport.hasResult) {
            FinalCalculationEngine.calculate(
                points = project.points,
                manualContacts = project.manualContacts,
                ellipseCollisions = report.ellipseCollisions,
                circleCollisions = report.circleCollisions,
                curve = curvePoints,
                geometry = normGeom
            )
        } else {
            project.finalReport
        }

        return project.copy(
            geometry = normGeom,
            approvedCurve = CurvePath(points = curvePoints, source = project.approvedCurve.source.ifBlank { "spline" }),
            ellipseCollisions = report.ellipseCollisions,
            circleCollisions = report.circleCollisions,
            prediction = prediction,
            finalReport = finalReport
        )
    }

    private fun collectIssues(project: ProjectData): List<ValidationIssue> =
        ValidationEngine.validateCalibration(project.calibration) +
            ValidationEngine.validateGeometry(project.geometry) +
            ValidationEngine.validatePoints(project.points)

    private fun syncHistoryFlags() {
        _state.update {
            it.copy(
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                undoLabel = history.undoLabel,
                redoLabel = history.redoLabel
            )
        }
    }

    private fun scheduleSave(project: ProjectData, thumbnailPath: String? = null) {
        if (!_state.value.settings.autoSaveEnabled && thumbnailPath == null) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(280)
            withContext(Dispatchers.IO) {
                runCatching { repository.saveProject(project, thumbnailPath) }
            }
        }
    }

    private fun ProjectData.appendHistory(entry: String): ProjectData {
        val ts = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        return copy(analysisHistory = (listOf("[$ts] $entry") + analysisHistory).take(40))
    }

    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)

    class Factory(
        private val projectId: String,
        private val repository: ProjectRepository,
        private val imageManager: ImageManager,
        private val exportManager: ExportManager,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkspaceViewModel(projectId, repository, imageManager, exportManager, settingsDataStore) as T
        }
    }
}
