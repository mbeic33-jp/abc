package com.example.ui.screens.workspace

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.core.model.CandleColor
import com.example.core.model.CollisionTarget
import com.example.core.model.LayerVisibility
import com.example.core.model.PointType
import com.example.core.model.SelectedMarker
import com.example.core.model.Vec2
import com.example.core.model.WickSide
import com.example.core.model.WorkspacePanelTab
import com.example.core.model.WorkspaceTool
import com.example.ui.chart.ChartCanvas
import com.example.ui.theme.MtzBackground
import com.example.ui.theme.MtzBlue
import com.example.ui.theme.MtzBlueSoft
import com.example.ui.theme.MtzBorder
import com.example.ui.theme.MtzGreen
import com.example.ui.theme.MtzGreenSoft
import com.example.ui.theme.MtzOrange
import com.example.ui.theme.MtzOrangeSoft
import com.example.ui.theme.MtzPanel
import com.example.ui.theme.MtzPurple
import com.example.ui.theme.MtzPurpleSoft
import com.example.ui.theme.MtzRed
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.theme.NumericTextStyle
import com.example.ui.viewmodel.WorkspaceUiState
import com.example.ui.viewmodel.WorkspaceViewModel
import java.io.File
import java.util.Locale

@Composable
fun WorkspaceScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showLayersDialog by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Zero-permission Android Photo Picker for gallery image import
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importImage(it) }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            viewModel.importImage(uri)
        }
        pendingCameraFile = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = viewModel.createCameraCaptureFile()
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraCaptureLauncher.launch(uri)
        } else {
            viewModel.clearToast()
        }
    }

    fun launchCameraFlow() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val file = viewModel.createCameraCaptureFile()
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraCaptureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Trigger Android share sheet when a high-res PNG export completes
    LaunchedEffect(uiState.lastExportUri) {
        uiState.lastExportUri?.let { uri ->
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری گزارش MTZ Analyzer"))
            }
            viewModel.clearExportUri()
        }
    }

    val project = uiState.project

    Scaffold(
        containerColor = MtzBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (uiState.isLoading || project == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MtzBlue)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top compact TradingView-inspired toolbar (hidden in FullScreen)
            if (!uiState.isFullScreen) {
                WorkspaceTopBar(
                    projectName = project.name,
                    isLocked = project.calibration.isLocked,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    onBack = onBack,
                    onToggleLock = viewModel::toggleCalibrationLock,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onLayersClick = { showLayersDialog = true },
                    onExportClick = { viewModel.exportReport(project.layerVisibility.showCoordinateLabels) },
                    onFullScreenToggle = viewModel::toggleFullScreen
                )
                HorizontalDivider(color = MtzBorder, thickness = 1.dp)
            }

            // MAIN CHART WORKSPACE (Highest Visual Priority!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                ChartCanvas(
                    project = project,
                    displayBitmap = uiState.displayBitmap,
                    viewport = uiState.viewport,
                    activeTool = uiState.activeTool,
                    selectedMarker = uiState.selectedMarker,
                    snapThresholdWorld = uiState.settings.snapThresholdWorld,
                    onViewportChange = viewModel::updateViewport,
                    onCanvasTapWorld = viewModel::handleCanvasTapWorld,
                    onImageDrag = viewModel::handleImageDrag,
                    onPointDragStart = viewModel::onPointDragStart,
                    onPointDrag = { id, pos -> viewModel.updatePointPosition(id, pos, recordHistory = false) },
                    onPointDragEnd = viewModel::onPointDragEnd,
                    onSelectMarker = viewModel::selectMarker,
                    onHoverWorld = viewModel::setHoverWorld
                )

                // Top floating status overlay: coordinate readout + zoom + Reset View
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MtzPanel.copy(alpha = 0.92f),
                        modifier = Modifier.border(1.dp, MtzBorder, RoundedCornerShape(10.dp))
                    ) {
                        val hover = uiState.hoverWorld
                        val coordText = if (hover != null) {
                            String.format(Locale.US, "X: %.2f  Y: %.2f  •  %.0f%%", hover.x, hover.y, uiState.viewport.zoom * 100f)
                        } else {
                            String.format(Locale.US, "(0,0)  •  %.0f%%", uiState.viewport.zoom * 100f)
                        }
                        Text(
                            text = coordText,
                            style = NumericTextStyle,
                            color = MtzText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (uiState.isFullScreen) {
                            Surface(
                                onClick = viewModel::toggleFullScreen,
                                shape = CircleShape,
                                color = MtzBackground.copy(alpha = 0.94f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(1.dp, MtzBorder, CircleShape)
                            ) {
                                Icon(
                                    Icons.Rounded.FullscreenExit,
                                    contentDescription = "خروج از تمام‌صفحه",
                                    tint = MtzText,
                                    modifier = Modifier.padding(10.dp).size(20.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = viewModel::resetViewport,
                            shape = RoundedCornerShape(10.dp),
                            color = MtzBackground.copy(alpha = 0.94f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .border(1.dp, MtzBorder, RoundedCornerShape(10.dp))
                                .testTag("reset_view_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = "بازگشت به نمای اولیه", tint = MtzBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("بازنشانی نما", style = MaterialTheme.typography.labelSmall, color = MtzBlue)
                            }
                        }
                    }
                }

                // Floating primary action pills: تشخیص اتوماتیک + محاسبات نهایی
                if (!uiState.isFullScreen && !uiState.isPanelOpen) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = viewModel::runAutoImageAnalysis,
                            enabled = project.calibration.hasImage,
                            shape = RoundedCornerShape(16.dp),
                            color = if (project.calibration.hasImage) MtzPurple else MtzPanel.copy(alpha = 0.94f),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (project.calibration.hasImage) MtzPurple else MtzBorder,
                                    RoundedCornerShape(16.dp)
                                )
                                .testTag("auto_analyze_floating_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = if (project.calibration.hasImage) Color.White else MtzTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "تشخیص اتوماتیک",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (project.calibration.hasImage) Color.White else MtzTextSecondary
                                )
                            }
                        }

                        Surface(
                            onClick = viewModel::runFinalCalculations,
                            shape = RoundedCornerShape(16.dp),
                            color = MtzBlue,
                            modifier = Modifier
                                .border(1.dp, MtzBlue, RoundedCornerShape(16.dp))
                                .testTag("final_calculations_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Calculate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "محاسبات نهایی",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Selected marker detail floating card
                uiState.selectedMarker?.let { marker ->
                    SelectedMarkerCard(
                        marker = marker,
                        onDismiss = { viewModel.selectMarker(null) },
                        onDeletePoint = { id -> viewModel.deletePoint(id) },
                        onDeleteContact = { id -> viewModel.deleteManualContact(id) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 62.dp)
                    )
                }

                // Analysis progress overlay
                if (uiState.analysisProgress.isRunning) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MtzBackground.copy(alpha = 0.97f),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .border(1.dp, MtzPurple.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = MtzPurple)
                            Text(
                                text = uiState.analysisProgress.stageLabel,
                                style = MaterialTheme.typography.titleMedium
                            )
                            LinearProgressIndicator(
                                progress = {
                                    (uiState.analysisProgress.stepIndex.toFloat() /
                                        uiState.analysisProgress.totalSteps.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                color = MtzPurple,
                                trackColor = MtzBorder,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                            )
                            TextButton(onClick = viewModel::cancelAutoAnalysis) {
                                Text("لغو تحلیل", color = MtzRed)
                            }
                        }
                    }
                }
            }

            // Sliding Docked Info & Settings Panel
            AnimatedVisibility(
                visible = uiState.isPanelOpen && !uiState.isFullScreen,
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                Surface(
                    color = MtzBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 360.dp)
                        .border(1.dp, MtzBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MtzPanel)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScrollableTabRow(
                                selectedTabIndex = uiState.activePanelTab.ordinal,
                                containerColor = MtzPanel,
                                edgePadding = 4.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                listOf(
                                    WorkspacePanelTab.CALIBRATION to "کالیبراسیون",
                                    WorkspacePanelTab.GEOMETRY to "هندسه",
                                    WorkspacePanelTab.POINTS to "نقاط (${project.points.size})",
                                    WorkspacePanelTab.CANDLES to "کندل و سایه",
                                    WorkspacePanelTab.RESULTS to "نتایج"
                                ).forEach { (tab, label) ->
                                    Tab(
                                        selected = uiState.activePanelTab == tab,
                                        onClick = { viewModel.openPanel(tab) },
                                        text = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (uiState.activePanelTab == tab) MtzBlue else MtzTextSecondary
                                            )
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = viewModel::closePanel,
                                modifier = Modifier.testTag("close_panel_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "بستن پنل", tint = MtzTextSecondary)
                            }
                        }

                        when (uiState.activePanelTab) {
                            WorkspacePanelTab.CALIBRATION -> CalibrationPanel(
                                calibration = project.calibration,
                                issues = uiState.validationIssues,
                                activeTool = uiState.activeTool,
                                onPickGallery = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onCaptureCamera = ::launchCameraFlow,
                                onSelectMoveImage = { viewModel.setActiveTool(WorkspaceTool.MOVE_IMAGE) },
                                onSelectTapOrigin = { viewModel.setActiveTool(WorkspaceTool.CALIBRATE_ORIGIN) },
                                onSnapCenterToOrigin = viewModel::alignImageCenterToOrigin,
                                onUpdateScale = { sx, sy -> viewModel.updateCalibrationScale(sx, sy) },
                                onToggleSnap = viewModel::toggleSnapToOrigin,
                                onOpacityChange = viewModel::updateImageOpacity,
                                axesOpacity = project.layerVisibility.axesOpacity,
                                onAxesOpacityChange = viewModel::updateAxesOpacity,
                                onToggleLock = viewModel::toggleCalibrationLock,
                                onRunAutoAnalyze = viewModel::runAutoImageAnalysis
                            )
                            WorkspacePanelTab.GEOMETRY -> GeometryPanel(
                                geometry = project.geometry,
                                issues = uiState.validationIssues,
                                onUpdateGeometry = viewModel::updateGeometry
                            )
                            WorkspacePanelTab.POINTS -> PointsPanel(
                                points = project.points,
                                pendingReview = project.pendingReview,
                                onAddPoint = { t, p -> viewModel.addPoint(t, p) },
                                onEditPoint = { id, p -> viewModel.updatePointPosition(id, p, recordHistory = true) },
                                onDeletePoint = viewModel::deletePoint,
                                onDeleteAllPoints = viewModel::deleteAllPoints,
                                onApprovePending = viewModel::approvePendingReview,
                                onRejectPending = viewModel::rejectPendingReview,
                                onRemoveCandidate = viewModel::removePendingCandidate
                            )
                            WorkspacePanelTab.CANDLES -> CandlesPanel(
                                candles = project.candles,
                                onToggleWickApproval = viewModel::toggleWickApproval
                            )
                            WorkspacePanelTab.RESULTS -> ResultsPanel(
                                ellipseCollisions = project.ellipseCollisions,
                                circleCollisions = project.circleCollisions,
                                manualContacts = project.manualContacts,
                                prediction = project.prediction,
                                finalReport = project.finalReport,
                                showExportLabels = project.layerVisibility.showCoordinateLabels,
                                isExporting = uiState.isExporting,
                                onDeleteManualContact = viewModel::deleteManualContact,
                                onRunFinalCalculations = viewModel::runFinalCalculations,
                                onToggleExportLabels = { show ->
                                    viewModel.updateLayers(project.layerVisibility.copy(showCoordinateLabels = show))
                                },
                                onExportPng = {
                                    viewModel.exportReport(project.layerVisibility.showCoordinateLabels)
                                }
                            )
                        }
                    }
                }
            }

            // Always-accessible quick opacity bar for Axes & Image
            if (!uiState.isFullScreen) {
                HorizontalDivider(color = MtzBorder, thickness = 0.8.dp)
                QuickOpacityStrip(
                    axesOpacity = project.layerVisibility.axesOpacity,
                    imageOpacity = project.calibration.imageOpacity,
                    hasImage = project.calibration.hasImage,
                    onAxesOpacityChange = viewModel::updateAxesOpacity,
                    onImageOpacityChange = viewModel::updateImageOpacity
                )
            }

            // Combined Bottom Toolbar
            if (!uiState.isFullScreen) {
                HorizontalDivider(color = MtzBorder, thickness = 1.dp)
                WorkspaceBottomToolbar(
                    activeTool = uiState.activeTool,
                    isPanelOpen = uiState.isPanelOpen,
                    activeTab = uiState.activePanelTab,
                    isLocked = project.calibration.isLocked,
                    onToolSelected = viewModel::setActiveTool,
                    onTabClick = { tab ->
                        if (uiState.isPanelOpen && uiState.activePanelTab == tab) {
                            viewModel.closePanel()
                        } else {
                            viewModel.openPanel(tab)
                        }
                    }
                )
            }
        }
    }

    if (showLayersDialog && project != null) {
        LayersDialog(
            layers = project.layerVisibility,
            onDismiss = { showLayersDialog = false },
            onUpdate = viewModel::updateLayers
        )
    }
}

@Composable
private fun WorkspaceTopBar(
    projectName: String,
    isLocked: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onLayersClick: () -> Unit,
    onExportClick: () -> Unit,
    onFullScreenToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MtzBackground)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("workspace_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = MtzText)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = projectName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isLocked) "کالیبراسیون قفل است" else "حالت ویرایش آزاد",
                style = MaterialTheme.typography.labelSmall,
                color = if (isLocked) MtzGreen else MtzOrange
            )
        }
        IconButton(onClick = onToggleLock, modifier = Modifier.testTag("topbar_lock_button")) {
            Icon(
                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = if (isLocked) "باز کردن قفل" else "قفل کالیبراسیون",
                tint = if (isLocked) MtzGreen else MtzOrange
            )
        }
        IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("undo_button")) {
            Icon(
                Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "واگرد",
                tint = if (canUndo) MtzText else MtzBorder
            )
        }
        IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("redo_button")) {
            Icon(
                Icons.AutoMirrored.Rounded.Redo,
                contentDescription = "ازنو",
                tint = if (canRedo) MtzText else MtzBorder
            )
        }
        IconButton(onClick = onLayersClick, modifier = Modifier.testTag("layers_button")) {
            Icon(Icons.Rounded.Layers, contentDescription = "مدیریت لایه‌ها", tint = MtzText)
        }
        IconButton(onClick = onExportClick, modifier = Modifier.testTag("topbar_export_button")) {
            Icon(Icons.Rounded.Share, contentDescription = "خروجی تصویر", tint = MtzBlue)
        }
        IconButton(onClick = onFullScreenToggle, modifier = Modifier.testTag("fullscreen_button")) {
            Icon(Icons.Rounded.Fullscreen, contentDescription = "تمام‌صفحه", tint = MtzText)
        }
    }
}

@Composable
private fun WorkspaceBottomToolbar(
    activeTool: WorkspaceTool,
    isPanelOpen: Boolean,
    activeTab: WorkspacePanelTab,
    isLocked: Boolean,
    onToolSelected: (WorkspaceTool) -> Unit,
    onTabClick: (WorkspacePanelTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MtzPanel)
            .navigationBarsPadding()
    ) {
        // Row 1: Direct Canvas Interaction Tools
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ToolButton("نما", Icons.Rounded.PanTool, activeTool == WorkspaceTool.PAN_SELECT, MtzBlue) {
                onToolSelected(WorkspaceTool.PAN_SELECT)
            }
            ToolButton("عکس", Icons.Rounded.OpenWith, activeTool == WorkspaceTool.MOVE_IMAGE, if (isLocked) MtzTextSecondary else MtzOrange) {
                onToolSelected(WorkspaceTool.MOVE_IMAGE)
            }
            ToolButton("قله", Icons.Rounded.AddCircle, activeTool == WorkspaceTool.ADD_PEAK, MtzGreen) {
                onToolSelected(WorkspaceTool.ADD_PEAK)
            }
            ToolButton("دره", Icons.Rounded.RemoveCircle, activeTool == WorkspaceTool.ADD_TROUGH, MtzRed) {
                onToolSelected(WorkspaceTool.ADD_TROUGH)
            }
            ToolButton("برخورد", Icons.Rounded.RadioButtonUnchecked, activeTool == WorkspaceTool.ADD_CONTACT, MtzOrange) {
                onToolSelected(WorkspaceTool.ADD_CONTACT)
            }
            ToolButton("جابه‌جا", Icons.Rounded.DragIndicator, activeTool == WorkspaceTool.EDIT_POINT, MtzPurple) {
                onToolSelected(WorkspaceTool.EDIT_POINT)
            }
        }
        HorizontalDivider(color = MtzBorder, thickness = 0.8.dp)
        // Row 2: Analytical Sliding Panels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            PanelTabButton("تراز", Icons.Rounded.Tune, isPanelOpen && activeTab == WorkspacePanelTab.CALIBRATION) {
                onTabClick(WorkspacePanelTab.CALIBRATION)
            }
            PanelTabButton("هندسه", Icons.Rounded.Category, isPanelOpen && activeTab == WorkspacePanelTab.GEOMETRY) {
                onTabClick(WorkspacePanelTab.GEOMETRY)
            }
            PanelTabButton("نقاط", Icons.Rounded.DragIndicator, isPanelOpen && activeTab == WorkspacePanelTab.POINTS) {
                onTabClick(WorkspacePanelTab.POINTS)
            }
            PanelTabButton("کندل", Icons.Rounded.CandlestickChart, isPanelOpen && activeTab == WorkspacePanelTab.CANDLES) {
                onTabClick(WorkspacePanelTab.CANDLES)
            }
            PanelTabButton("گزارش", Icons.Rounded.Assessment, isPanelOpen && activeTab == WorkspacePanelTab.RESULTS) {
                onTabClick(WorkspacePanelTab.RESULTS)
            }
        }
    }
}

@Composable
private fun ToolButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) accent else MtzTextSecondary, modifier = Modifier.size(19.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else MtzTextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun PanelTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    ToolButton(label, icon, selected, MtzBlue, onClick)
}

@Composable
private fun QuickOpacityStrip(
    axesOpacity: Float,
    imageOpacity: Float,
    hasImage: Boolean,
    onAxesOpacityChange: (Float) -> Unit,
    onImageOpacityChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MtzBackground.copy(alpha = 0.96f))
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "محور ${(axesOpacity * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MtzBlue,
                maxLines = 1
            )
            Slider(
                value = axesOpacity,
                onValueChange = onAxesOpacityChange,
                valueRange = 0.08f..1.0f,
                colors = SliderDefaults.colors(thumbColor = MtzBlue, activeTrackColor = MtzBlue),
                modifier = Modifier.weight(1f).testTag("quick_axes_opacity_slider")
            )
        }
        if (hasImage) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "تصویر ${(imageOpacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MtzGreen,
                    maxLines = 1
                )
                Slider(
                    value = imageOpacity,
                    onValueChange = onImageOpacityChange,
                    valueRange = 0.15f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = MtzGreen, activeTrackColor = MtzGreen),
                    modifier = Modifier.weight(1f).testTag("quick_image_opacity_slider")
                )
            }
        }
    }
}

@Composable
private fun SelectedMarkerCard(
    marker: SelectedMarker,
    onDismiss: () -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteContact: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MtzBackground.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (marker) {
                is SelectedMarker.Point -> {
                    val p = marker.point
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (p.type == PointType.PEAK) "قله" else "دره"} ${p.orderIndex + 1}" +
                                if (p.isUncertain) " (نامطمئن)" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (p.isUncertain) MtzOrange else if (p.type == PointType.PEAK) MtzGreen else MtzRed
                        )
                        Text(
                            String.format(Locale.US, "X = %.3f , Y = %.3f", p.position.x, p.position.y),
                            style = NumericTextStyle
                        )
                    }
                    TextButton(onClick = { onDeletePoint(p.id) }) {
                        Text("حذف", color = MtzRed)
                    }
                }
                is SelectedMarker.Collision -> {
                    val r = marker.record
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.note, style = MaterialTheme.typography.titleMedium, color = MtzOrange)
                        Text(
                            String.format(Locale.US, "#%d  •  (%.3f , %.3f)", r.orderIndex, r.point.x, r.point.y),
                            style = NumericTextStyle
                        )
                    }
                }
                is SelectedMarker.Contact -> {
                    val c = marker.contact
                    val targetName = if (c.target == CollisionTarget.ELLIPSE) "بیضی" else "دایره"
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "نقطه برخورد دستی C${c.orderIndex + 1} ($targetName)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MtzOrange
                        )
                        Text(
                            String.format(Locale.US, "X = %.3f , Y = %.3f", c.position.x, c.position.y),
                            style = NumericTextStyle
                        )
                    }
                    TextButton(onClick = { onDeleteContact(c.id) }) {
                        Text("حذف", color = MtzRed)
                    }
                }
                is SelectedMarker.Wick -> {
                    val w = marker.wick
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "سایه ${if (w.side == WickSide.UPPER) "بالایی" else "پایینی"} کندل ${if (marker.candleColor == CandleColor.GREEN) "سبز" else "قرمز"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MtzPurple
                        )
                        Text(
                            String.format(Locale.US, "(%.2f,%.2f) → (%.2f,%.2f)", w.start.x, w.start.y, w.end.x, w.end.y),
                            style = NumericTextStyle
                        )
                    }
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "بستن جزئیات")
            }
        }
    }
}

@Composable
private fun LayersDialog(
    layers: LayerVisibility,
    onDismiss: () -> Unit,
    onUpdate: (LayerVisibility) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MtzBackground,
        title = { Text("لایه‌های نمودار", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LayerRow("تصویر واردشده", layers.showImage) { onUpdate(layers.copy(showImage = it)) }
                LayerRow("محورها و خطوط شبکه", layers.showGridAndAxes) { onUpdate(layers.copy(showGridAndAxes = it)) }
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        "وضوح محور مختصات وسط: ${(layers.axesOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MtzTextSecondary
                    )
                    Slider(
                        value = layers.axesOpacity,
                        onValueChange = { onUpdate(layers.copy(axesOpacity = it)) },
                        valueRange = 0.08f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = MtzBlue, activeTrackColor = MtzBlue)
                    )
                }
                LayerRow("منحنی اصلی و مسیرها", layers.showCurves) { onUpdate(layers.copy(showCurves = it)) }
                LayerRow("دایره، بیضی، سهمی و موج", layers.showGeometry) { onUpdate(layers.copy(showGeometry = it)) }
                LayerRow("کندل‌ها و سایه‌ها", layers.showCandlesAndWicks) { onUpdate(layers.copy(showCandlesAndWicks = it)) }
                LayerRow("نشانگر قله، دره و برخوردها", layers.showMarkers) { onUpdate(layers.copy(showMarkers = it)) }
                LayerRow("مسیر پیش‌بینی آینده", layers.showPrediction) { onUpdate(layers.copy(showPrediction = it)) }
                LayerRow("برچسب مختصات عددی", layers.showCoordinateLabels) { onUpdate(layers.copy(showCoordinateLabels = it)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        }
    )
}

@Composable
private fun LayerRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MtzBlue)
        )
    }
}
