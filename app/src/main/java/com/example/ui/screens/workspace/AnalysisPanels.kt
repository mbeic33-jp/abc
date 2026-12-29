package com.example.ui.screens.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Calculate
import com.example.core.model.AutoAnalysisReview
import com.example.core.model.Candle
import com.example.core.model.CandleColor
import com.example.core.model.CollisionKind
import com.example.core.model.CollisionRecord
import com.example.core.model.CollisionSource
import com.example.core.model.CollisionTarget
import com.example.core.model.FinalCalculationReport
import com.example.core.model.FinalScenario
import com.example.core.model.ManualContactPoint
import com.example.core.model.PeakTroughPoint
import com.example.core.model.PointType
import com.example.core.model.PredictionResult
import com.example.core.model.Vec2
import com.example.core.model.WickSide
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
import com.example.ui.theme.MtzRedSoft
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.theme.MtzYellow
import com.example.ui.theme.MtzYellowSoft
import com.example.ui.theme.NumericTextStyle
import java.util.Locale

@Composable
fun PointsPanel(
    points: List<PeakTroughPoint>,
    pendingReview: AutoAnalysisReview,
    onAddPoint: (PointType, Vec2) -> Unit,
    onEditPoint: (String, Vec2) -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteAllPoints: () -> Unit,
    onApprovePending: () -> Unit,
    onRejectPending: () -> Unit,
    onRemoveCandidate: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<PeakTroughPoint?>(null) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pending automatic analysis review banner
        if (pendingReview.hasPendingReview) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MtzOrangeSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MtzOrange.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "نتایج تحلیل خودکار آماده بازبینی است",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzText
                    )
                    Text(pendingReview.summaryMessage, style = MaterialTheme.typography.bodySmall)
                    pendingReview.candidatePoints.take(8).forEach { cand ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                cand.isUncertain -> MtzOrange
                                                cand.type == PointType.PEAK -> MtzGreen
                                                else -> MtzRed
                                            }
                                        )
                                )
                                Text(
                                    text = "${if (cand.type == PointType.PEAK) "قله" else "دره"} ${fmt(cand.position)} • اطمینان ${(cand.confidence * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { onRemoveCandidate(cand.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "حذف کاندید", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onApprovePending,
                            colors = ButtonDefaults.buttonColors(containerColor = MtzGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("approve_auto_analysis_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("تأیید و اعمال")
                        }
                        OutlinedButton(
                            onClick = onRejectPending,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("reject_auto_analysis_button")
                        ) {
                            Text("رد نتایج", color = MtzRed)
                        }
                    }
                }
            }
        }

        // Actions header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("manual_add_point_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ورود دستی قله/دره")
            }
            if (points.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showDeleteAllConfirm = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("delete_all_points_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MtzRed)
                    Spacer(Modifier.width(4.dp))
                    Text("حذف همه", color = MtzRed)
                }
            }
        }

        if (points.isEmpty()) {
            Text(
                "ترتیب اتصال: قله ۱ ← دره ۱ ← قله ۲ ← دره ۲ ... با منحنی پیوسته و هموار.",
                style = MaterialTheme.typography.bodySmall,
                color = MtzTextSecondary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            points.forEachIndexed { idx, pt ->
                val color = when {
                    pt.isUncertain -> MtzOrange
                    pt.type == PointType.PEAK -> MtzGreen
                    else -> MtzRed
                }
                val title = if (pt.type == PointType.PEAK) "قله ${idx + 1}" else "دره ${idx + 1}"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MtzBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MtzBorder, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, color = color)
                            Text(fmt(pt.position), style = NumericTextStyle)
                        }
                        IconButton(onClick = { editTarget = pt }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "ویرایش نقطه", tint = MtzBlue)
                        }
                        IconButton(onClick = { onDeletePoint(pt.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف نقطه", tint = MtzRed)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showAddDialog) {
        PointCoordinateDialog(
            title = "افزودن نقطه دستی",
            initialType = if (points.lastOrNull()?.type == PointType.PEAK) PointType.TROUGH else PointType.PEAK,
            initialPos = Vec2(0.0, 0.0),
            allowTypeSelect = true,
            onDismiss = { showAddDialog = false },
            onSave = { type, pos ->
                onAddPoint(type, pos)
                showAddDialog = false
            }
        )
    }

    editTarget?.let { pt ->
        PointCoordinateDialog(
            title = "ویرایش مختصات نقطه",
            initialType = pt.type,
            initialPos = pt.position,
            allowTypeSelect = false,
            onDismiss = { editTarget = null },
            onSave = { _, pos ->
                onEditPoint(pt.id, pos)
                editTarget = null
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            containerColor = MtzBackground,
            title = { Text("تأیید حذف تمام نقاط") },
            text = {
                Text("آیا می‌خواهید تمام قله‌ها و دره‌ها حذف شوند؟ تصویر واردشده، محورها و کالیبراسیون بدون تغییر باقی می‌مانند.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAllPoints()
                        showDeleteAllConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MtzRed)
                ) { Text("حذف تمام نقاط") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
fun CandlesPanel(
    candles: List<Candle>,
    onToggleWickApproval: (candleId: String, side: WickSide) -> Unit
) {
    val greenCount = candles.count { it.color == CandleColor.GREEN }
    val redCount = candles.count { it.color == CandleColor.RED }
    val upperCount = candles.count { it.upperWick != null }
    val lowerCount = candles.count { it.lowerWick != null }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MtzPurpleSoft,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MtzPurple.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
        ) {
            Text(
                text = "قانون کلیدی: محاسبه برخوردها منحصراً روی سایه (شدو) بالایی و پایینی کندل‌ها انجام می‌شود و بدنه کندل‌ها هرگز به‌عنوان نقطه برخورد ثبت نمی‌گردد.",
                style = MaterialTheme.typography.bodySmall,
                color = MtzText,
                modifier = Modifier.padding(12.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatChip("سبز: $greenCount", MtzGreen, MtzGreenSoft, Modifier.weight(1f))
            StatChip("قرمز: $redCount", MtzRed, MtzRedSoft, Modifier.weight(1f))
            StatChip("سایه بالا: $upperCount", MtzPurple, MtzPurpleSoft, Modifier.weight(1f))
            StatChip("سایه پایین: $lowerCount", MtzBlue, MtzBlueSoft, Modifier.weight(1f))
        }

        if (candles.isEmpty()) {
            Text(
                "کندلی استخراج نشده است. پس از کالیبراسیون و قفل تصویر، «تحلیل خودکار تصویر» را اجرا کنید.",
                style = MaterialTheme.typography.bodyMedium,
                color = MtzTextSecondary,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            candles.forEach { candle ->
                val cColor = if (candle.color == CandleColor.GREEN) MtzGreen else MtzRed
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MtzBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MtzBorder, RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "کندل ${if (candle.color == CandleColor.GREEN) "سبز" else "قرمز"} در X=${String.format(Locale.US, "%.2f", candle.centerX)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = cColor
                        )
                        candle.upperWick?.let { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "سایه بالایی: ${fmt(w.start)} → ${fmt(w.end)}",
                                    style = NumericTextStyle
                                )
                                Switch(
                                    checked = w.isApproved,
                                    onCheckedChange = { onToggleWickApproval(candle.id, WickSide.UPPER) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = MtzPurple)
                                )
                            }
                        }
                        candle.lowerWick?.let { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "سایه پایینی: ${fmt(w.start)} → ${fmt(w.end)}",
                                    style = NumericTextStyle
                                )
                                Switch(
                                    checked = w.isApproved,
                                    onCheckedChange = { onToggleWickApproval(candle.id, WickSide.LOWER) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = MtzBlue)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun ResultsPanel(
    ellipseCollisions: List<CollisionRecord>,
    circleCollisions: List<CollisionRecord>,
    manualContacts: List<ManualContactPoint>,
    prediction: PredictionResult,
    finalReport: FinalCalculationReport,
    showExportLabels: Boolean,
    isExporting: Boolean,
    onDeleteManualContact: (String) -> Unit,
    onRunFinalCalculations: () -> Unit,
    onToggleExportLabels: (Boolean) -> Unit,
    onExportPng: () -> Unit
) {
    var sourceFilter by remember { mutableStateOf<CollisionSource?>(null) }
    var showFormulas by remember { mutableStateOf(false) }

    val filteredEllipse = if (sourceFilter == null) ellipseCollisions else ellipseCollisions.filter { it.source == sourceFilter }
    val filteredCircle = if (sourceFilter == null) circleCollisions else circleCollisions.filter { it.source == sourceFilter }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Prominent "محاسبات نهایی" (Final Calculations) button + fused report card
        Button(
            onClick = onRunFinalCalculations,
            colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("panel_final_calculations_button")
        ) {
            Icon(Icons.Rounded.Calculate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("محاسبات نهایی (خروج بیضی و دایره)")
        }

        if (finalReport.hasResult) {
            FinalCalculationReportCard(
                report = finalReport,
                showFormulas = showFormulas,
                onToggleFormulas = { showFormulas = !showFormulas }
            )
        }

        // Prediction section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MtzPanel,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MtzPurple.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MtzPurple)
                    Text("پیش‌بینی مسیر آینده", style = MaterialTheme.typography.titleMedium, color = MtzPurple)
                }
                if (prediction.hasEnoughData) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("جهت تخمینی: ${prediction.trendDirection}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "اطمینان ${(prediction.confidence * 100).toInt()}%",
                            style = NumericTextStyle,
                            color = MtzPurple
                        )
                    }
                    LinearProgressIndicator(
                        progress = { prediction.confidence },
                        color = MtzPurple,
                        trackColor = MtzBorder,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatChip(
                            text = "خروج بیضی: ${prediction.estimatedEllipseExit?.let(::fmt) ?: "—"}",
                            fg = MtzPurple,
                            bg = MtzPurpleSoft,
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            text = "خروج دایره: ${prediction.estimatedCircleExit?.let(::fmt) ?: "—"}",
                            fg = MtzBlue,
                            bg = MtzBlueSoft,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(prediction.message, style = MaterialTheme.typography.bodySmall, color = MtzTextSecondary)
                } else {
                    Text(prediction.message, style = MaterialTheme.typography.bodySmall, color = MtzTextSecondary)
                }
            }
        }

        // Source filter chips separating trajectory vs wick collisions
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = sourceFilter == null,
                onClick = { sourceFilter = null },
                label = { Text("همه") }
            )
            FilterChip(
                selected = sourceFilter == CollisionSource.CURVE,
                onClick = { sourceFilter = CollisionSource.CURVE },
                label = { Text("منحنی") }
            )
            FilterChip(
                selected = sourceFilter == CollisionSource.UPPER_WICK,
                onClick = { sourceFilter = CollisionSource.UPPER_WICK },
                label = { Text("سایه بالا") }
            )
            FilterChip(
                selected = sourceFilter == CollisionSource.LOWER_WICK,
                onClick = { sourceFilter = CollisionSource.LOWER_WICK },
                label = { Text("سایه پایین") }
            )
        }

        CollisionSection("برخوردهای مرز بیضی (${filteredEllipse.size})", filteredEllipse, MtzOrange)
        CollisionSection("برخوردهای مرز دایره (${filteredCircle.size})", filteredCircle, MtzOrange)

        if (manualContacts.isNotEmpty()) {
            ManualContactsSection(
                contacts = manualContacts,
                onDelete = onDeleteManualContact
            )
        }

        // Export action card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MtzBackground,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MtzBorder, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("نمایش برچسب مختصات در خروجی", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = showExportLabels,
                        onCheckedChange = onToggleExportLabels,
                        colors = SwitchDefaults.colors(checkedTrackColor = MtzBlue)
                    )
                }
                Button(
                    onClick = onExportPng,
                    enabled = !isExporting,
                    colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_png_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExporting) "در حال تولید تصویر باکیفیت..." else "خروجی تصویر باکیفیت و اشتراک‌گذاری")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun CollisionSection(title: String, records: List<CollisionRecord>, accent: Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MtzBackground,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = accent)
            if (records.isEmpty()) {
                Text("برخورد تأییدشده‌ای ثبت نشده است.", style = MaterialTheme.typography.bodySmall)
            } else {
                records.forEach { rec ->
                    val kindLabel = when (rec.kind) {
                        CollisionKind.ENTRY -> "ورود"
                        CollisionKind.EXIT -> "خروج"
                        CollisionKind.TANGENT -> "مماس"
                    }
                    val badgeColor = MtzOrange
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MtzOrangeSoft, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .border(2.5.dp, badgeColor, CircleShape)
                            )
                            Column {
                                Text(
                                    "#${rec.orderIndex} • $kindLabel • ${rec.note}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MtzText
                                )
                                Text(fmt(rec.point), style = NumericTextStyle)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinalCalculationReportCard(
    report: FinalCalculationReport,
    showFormulas: Boolean,
    onToggleFormulas: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MtzBlueSoft,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("گزارش محاسبات نهایی", style = MaterialTheme.typography.titleMedium, color = MtzBlue)
            Text(report.summary, style = MaterialTheme.typography.bodySmall, color = MtzText)

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatChip(
                    text = "ورود: ${report.ellipseEntryPoint?.let(::fmt) ?: "—"}",
                    fg = MtzOrange,
                    bg = MtzOrangeSoft,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    text = "R² = ${String.format(Locale.US, "%.2f", report.fitRSquared)}",
                    fg = MtzBlue,
                    bg = MtzBackground,
                    modifier = Modifier.weight(0.75f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatChip(
                    text = "خروج بیضی: ${report.ellipseExitPoint?.let(::fmt) ?: "—"} (${String.format(Locale.US, "%.1f°", report.ellipseExitAngleDeg)})",
                    fg = MtzPurple,
                    bg = MtzPurpleSoft,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatChip(
                    text = "خروج دایره: ${report.circleExitPoint?.let(::fmt) ?: "—"} ${report.circleExitAngleDeg?.let { String.format(Locale.US, "(%.1f°)", it) } ?: ""}",
                    fg = MtzOrange,
                    bg = MtzOrangeSoft,
                    modifier = Modifier.weight(1f)
                )
            }

            report.strongScenario?.let { ScenarioBarRow(it, MtzPurple) }
            report.weakScenario?.let { ScenarioBarRow(it, MtzOrange) }

            TextButton(onClick = onToggleFormulas) {
                Text(if (showFormulas) "بستن فرمول‌های محاسباتی" else "مشاهده فرمول‌های ریاضی استفاده‌شده", color = MtzBlue)
            }
            if (showFormulas && report.formulaExplanation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MtzBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MtzBorder, RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = report.formulaExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MtzTextSecondary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScenarioBarRow(scenario: FinalScenario, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${scenario.label} • زاویه ${String.format(Locale.US, "%.1f°", scenario.angleDeg)}",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${(scenario.probability * 100).toInt()}% • ${fmt(scenario.targetPoint)}",
                style = NumericTextStyle,
                color = MtzText
            )
        }
        LinearProgressIndicator(
            progress = { scenario.probability.coerceIn(0f, 1f) },
            color = accent,
            trackColor = MtzBackground,
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun ManualContactsSection(
    contacts: List<ManualContactPoint>,
    onDelete: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MtzBackground,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzOrange.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("نقاط برخورد دستی (${contacts.size})", style = MaterialTheme.typography.titleMedium, color = MtzOrange)
            contacts.forEachIndexed { idx, c ->
                val targetName = if (c.target == CollisionTarget.ELLIPSE) "بیضی" else "دایره"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MtzOrangeSoft, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .border(2.5.dp, MtzOrange, CircleShape)
                        )
                        Column {
                            Text("C${idx + 1} • $targetName ${c.note}", style = MaterialTheme.typography.labelSmall, color = MtzText)
                            Text(fmt(c.position), style = NumericTextStyle)
                        }
                    }
                    IconButton(onClick = { onDelete(c.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف نقطه برخورد", tint = MtzRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(text: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PointCoordinateDialog(
    title: String,
    initialType: PointType,
    initialPos: Vec2,
    allowTypeSelect: Boolean,
    onDismiss: () -> Unit,
    onSave: (PointType, Vec2) -> Unit
) {
    var selectedType by remember { mutableStateOf(initialType) }
    var xText by remember { mutableStateOf(String.format(Locale.US, "%.2f", initialPos.x)) }
    var yText by remember { mutableStateOf(String.format(Locale.US, "%.2f", initialPos.y)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MtzBackground,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (allowTypeSelect) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedType == PointType.PEAK,
                            onClick = { selectedType = PointType.PEAK },
                            label = { Text("قله (سبز)") }
                        )
                        FilterChip(
                            selected = selectedType == PointType.TROUGH,
                            onClick = { selectedType = PointType.TROUGH },
                            label = { Text("دره (قرمز)") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = xText,
                        onValueChange = { xText = it },
                        label = { Text("X") },
                        textStyle = NumericTextStyle,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("dialog_point_x_input")
                    )
                    OutlinedTextField(
                        value = yText,
                        onValueChange = { yText = it },
                        label = { Text("Y") },
                        textStyle = NumericTextStyle,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("dialog_point_y_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val x = xText.replace(',', '.').toDoubleOrNull() ?: initialPos.x
                    val y = yText.replace(',', '.').toDoubleOrNull() ?: initialPos.y
                    onSave(selectedType, Vec2(x, y))
                },
                colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                modifier = Modifier.testTag("dialog_point_save_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

private fun fmt(v: Vec2): String =
    String.format(Locale.US, "(%.2f, %.2f)", v.x, v.y)
