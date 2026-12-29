package com.example.ui.screens.workspace

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.math.GeometryEngine
import com.example.core.model.GeometryModel
import com.example.core.model.ImageCalibration
import com.example.core.model.ValidationIssue
import com.example.core.model.ValidationSeverity
import com.example.core.model.WaveInitialDirection
import com.example.core.model.WorkspaceTool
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
import com.example.ui.theme.MtzRed
import com.example.ui.theme.MtzRedSoft
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.theme.NumericTextStyle
import java.util.Locale

@Composable
fun CalibrationPanel(
    calibration: ImageCalibration,
    issues: List<ValidationIssue>,
    activeTool: WorkspaceTool,
    onPickGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onSelectMoveImage: () -> Unit,
    onSelectTapOrigin: () -> Unit,
    onSnapCenterToOrigin: () -> Unit,
    onUpdateScale: (Double, Double) -> Unit,
    onToggleSnap: (Boolean) -> Unit,
    onOpacityChange: (Float) -> Unit,
    axesOpacity: Float,
    onAxesOpacityChange: (Float) -> Unit,
    onToggleLock: () -> Unit,
    onRunAutoAnalyze: () -> Unit
) {
    var scaleXText by remember(calibration.pixelsPerUnitX) {
        mutableStateOf(String.format(Locale.US, "%.1f", calibration.pixelsPerUnitX))
    }
    var scaleYText by remember(calibration.pixelsPerUnitY) {
        mutableStateOf(String.format(Locale.US, "%.1f", calibration.pixelsPerUnitY))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Import actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPickGallery,
                colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_gallery_button")
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("گالری")
            }
            OutlinedButton(
                onClick = onCaptureCamera,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_camera_button")
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MtzBlue)
                Spacer(Modifier.width(6.dp))
                Text("دوربین", color = MtzBlue)
            }
        }

        // Always-available Coordinate Axes Opacity control
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MtzPanel,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MtzBorder, RoundedCornerShape(12.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    "وضوح محور مختصات وسط: ${(axesOpacity * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MtzText
                )
                Slider(
                    value = axesOpacity,
                    onValueChange = onAxesOpacityChange,
                    valueRange = 0.08f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = MtzBlue, activeTrackColor = MtzBlue),
                    modifier = Modifier.testTag("panel_axes_opacity_slider")
                )
                if (calibration.hasImage) {
                    Text(
                        "وضوح تصویر واردشده: ${(calibration.imageOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MtzText
                    )
                    Slider(
                        value = calibration.imageOpacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.15f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = MtzGreen, activeTrackColor = MtzGreen),
                        modifier = Modifier.testTag("panel_image_opacity_slider")
                    )
                }
            }
        }

        if (calibration.hasImage) {
            // Alignment tools
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MtzPanel,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MtzBorder, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "تراز کردن مرکز بیضی و مبدأ (0,0)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "توجه: صرفاً قراردادن مرکز روی (0,0) برای تعیین مقیاس کافی نیست؛ هر دو محور X و Y را جداگانه کالیبره کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MtzTextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = activeTool == WorkspaceTool.MOVE_IMAGE,
                            onClick = onSelectMoveImage,
                            enabled = !calibration.isLocked,
                            label = { Text("جابه‌جایی عکس") },
                            leadingIcon = { Icon(Icons.Rounded.OpenWith, contentDescription = null) }
                        )
                        FilterChip(
                            selected = activeTool == WorkspaceTool.CALIBRATE_ORIGIN,
                            onClick = onSelectTapOrigin,
                            enabled = !calibration.isLocked,
                            label = { Text("انتخاب مبدأ") },
                            leadingIcon = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onSnapCenterToOrigin,
                            enabled = !calibration.isLocked,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("snap_center_origin_button")
                        ) {
                            Text("اسنپ مرکز به (0,0)")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("اسنپ", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = calibration.snapToOriginEnabled,
                                onCheckedChange = onToggleSnap,
                                colors = SwitchDefaults.colors(checkedTrackColor = MtzGreen)
                            )
                        }
                    }

                }
            }

            // Independent X and Y scale calibration
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MtzBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MtzBorder, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("کالیبراسیون مستقل مقیاس محورها (پیکسل/واحد)", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = scaleXText,
                            onValueChange = { scaleXText = it },
                            label = { Text("مقیاس X") },
                            enabled = !calibration.isLocked,
                            singleLine = true,
                            textStyle = NumericTextStyle,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("scale_x_input")
                        )
                        OutlinedTextField(
                            value = scaleYText,
                            onValueChange = { scaleYText = it },
                            label = { Text("مقیاس Y") },
                            enabled = !calibration.isLocked,
                            singleLine = true,
                            textStyle = NumericTextStyle,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("scale_y_input")
                        )
                    }
                    Button(
                        onClick = {
                            val sx = scaleXText.toDoubleOrNull() ?: calibration.pixelsPerUnitX
                            val sy = scaleYText.toDoubleOrNull() ?: calibration.pixelsPerUnitY
                            onUpdateScale(sx, sy)
                        },
                        enabled = !calibration.isLocked,
                        colors = ButtonDefaults.buttonColors(containerColor = MtzGreen),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apply_calibration_scale_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ثبت کالیبراسیون X و Y")
                    }
                }
            }

            // Lock / Unlock & Auto Analyze CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggleLock,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (calibration.isLocked) MtzOrange else MtzBlue
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("panel_lock_toggle_button")
                ) {
                    Icon(
                        if (calibration.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (calibration.isLocked) "باز کردن قفل" else "قفل کالیبراسیون")
                }

                Button(
                    onClick = onRunAutoAnalyze,
                    enabled = calibration.hasImage,
                    colors = ButtonDefaults.buttonColors(containerColor = MtzPurple),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("panel_auto_analyze_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تشخیص اتوماتیک")
                }
            }
        }

        // Validation diagnostics
        issues.forEach { issue ->
            ValidationBanner(issue)
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun GeometryPanel(
    geometry: GeometryModel,
    issues: List<ValidationIssue>,
    onUpdateGeometry: (GeometryModel, String) -> Unit
) {
    val norm = GeometryEngine.normalize(geometry)
    val majorSlope = GeometryEngine.majorAxisSlope(norm.ellipse)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Circle section
        GeometryCard(
            title = "دایره مرجع (مرکز: 0,0)",
            enabled = norm.circle.enabled,
            accent = MtzBlue,
            onToggle = { en ->
                onUpdateGeometry(norm.copy(circle = norm.circle.copy(enabled = en)), "تغییر وضعیت دایره")
            }
        ) {
            ParamSlider(
                label = "شعاع دایره (R)",
                valueText = String.format(Locale.US, "%.1f", norm.circle.radius),
                value = norm.circle.radius.toFloat(),
                range = 2f..20f,
                accent = MtzBlue,
                onChange = { r ->
                    val newR = r.toDouble()
                    val newEllipse = if (norm.ellipse.linkMajorToCircle) {
                        norm.ellipse.copy(semiMajor = newR, semiMinor = norm.ellipse.semiMinor.coerceAtMost(newR))
                    } else norm.ellipse
                    onUpdateGeometry(
                        norm.copy(circle = norm.circle.copy(radius = newR), ellipse = newEllipse),
                        "تغییر شعاع دایره"
                    )
                }
            )
        }

        // Ellipse section (strictly inside circle when linked)
        GeometryCard(
            title = "بیضی داخلی (مرکز: 0,0)",
            enabled = norm.ellipse.enabled,
            accent = MtzPurple,
            onToggle = { en ->
                onUpdateGeometry(norm.copy(ellipse = norm.ellipse.copy(enabled = en)), "تغییر وضعیت بیضی")
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("قفل نیم‌محور بزرگ به شعاع دایره", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = norm.ellipse.linkMajorToCircle,
                    onCheckedChange = { linked ->
                        val major = if (linked && norm.circle.enabled) norm.circle.radius else norm.ellipse.semiMajor
                        onUpdateGeometry(
                            norm.copy(ellipse = norm.ellipse.copy(linkMajorToCircle = linked, semiMajor = major)),
                            "اتصال بیضی به دایره"
                        )
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = MtzPurple)
                )
            }
            if (!norm.ellipse.linkMajorToCircle || !norm.circle.enabled) {
                ParamSlider(
                    label = "نیم‌محور بزرگ (a)",
                    valueText = String.format(Locale.US, "%.1f", norm.ellipse.semiMajor),
                    value = norm.ellipse.semiMajor.toFloat(),
                    range = 2f..20f,
                    accent = MtzPurple,
                    onChange = { a ->
                        onUpdateGeometry(
                            norm.copy(ellipse = norm.ellipse.copy(semiMajor = a.toDouble())),
                            "تغییر نیم‌محور بزرگ"
                        )
                    }
                )
            }
            ParamSlider(
                label = "نیم‌محور کوچک (b ≤ a)",
                valueText = String.format(Locale.US, "%.1f", norm.ellipse.semiMinor),
                value = norm.ellipse.semiMinor.toFloat(),
                range = 0.5f..norm.ellipse.semiMajor.toFloat().coerceAtLeast(1f),
                accent = MtzPurple,
                onChange = { b ->
                    onUpdateGeometry(
                        norm.copy(ellipse = norm.ellipse.copy(semiMinor = b.toDouble())),
                        "تغییر نیم‌محور کوچک"
                    )
                }
            )
            ParamSlider(
                label = "زاویه دوران محور بزرگ (θ)",
                valueText = String.format(Locale.US, "%.0f°  (شیب: %s)", norm.ellipse.angleDeg, majorSlope?.let { String.format(Locale.US, "%.2f", it) } ?: "∞"),
                value = norm.ellipse.angleDeg.toFloat(),
                range = -85f..85f,
                accent = MtzPurple,
                onChange = { deg ->
                    onUpdateGeometry(
                        norm.copy(ellipse = norm.ellipse.copy(angleDeg = deg.toDouble())),
                        "دوران محور بیضی"
                    )
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(-45.0, -30.0, 0.0, 30.0, 45.0).forEach { preset ->
                    FilterChip(
                        selected = kotlin.math.abs(norm.ellipse.angleDeg - preset) < 1.0,
                        onClick = {
                            onUpdateGeometry(
                                norm.copy(ellipse = norm.ellipse.copy(angleDeg = preset)),
                                "تنظیم زاویه ${preset.toInt()}°"
                            )
                        },
                        label = {
                            Text(
                                text = if (preset > 0) "+${preset.toInt()}°" else "${preset.toInt()}°",
                                style = NumericTextStyle
                            )
                        }
                    )
                }
            }
        }

        // Sine Wave trajectory section
        GeometryCard(
            title = "مسیر سینوسی پیوسته (بازتاب‌دار)",
            enabled = norm.sineWave.enabled,
            accent = MtzGreen,
            onToggle = { en ->
                onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(enabled = en)), "تغییر وضعیت موج سینوسی")
            }
        ) {
            ParamSlider(
                label = "دامنه (A)",
                valueText = String.format(Locale.US, "%.1f", norm.sineWave.amplitude),
                value = norm.sineWave.amplitude.toFloat(),
                range = 0.5f..15f,
                accent = MtzGreen,
                onChange = { onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(amplitude = it.toDouble())), "تغییر دامنه موج") }
            )
            ParamSlider(
                label = "طول موج (λ)",
                valueText = String.format(Locale.US, "%.1f", norm.sineWave.wavelength),
                value = norm.sineWave.wavelength.toFloat(),
                range = 1.5f..24f,
                accent = MtzGreen,
                onChange = { onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(wavelength = it.toDouble())), "تغییر طول موج") }
            )
            ParamSlider(
                label = "فاز اولیه (φ)",
                valueText = String.format(Locale.US, "%.0f°", norm.sineWave.phaseDeg),
                value = norm.sineWave.phaseDeg.toFloat(),
                range = -180f..180f,
                accent = MtzGreen,
                onChange = { onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(phaseDeg = it.toDouble())), "تغییر فاز موج") }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = norm.sineWave.initialDirection == WaveInitialDirection.RISING,
                    onClick = {
                        onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(initialDirection = WaveInitialDirection.RISING)), "جهت اولیه صعودی")
                    },
                    label = { Text("شروع صعودی") }
                )
                FilterChip(
                    selected = norm.sineWave.initialDirection == WaveInitialDirection.FALLING,
                    onClick = {
                        onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(initialDirection = WaveInitialDirection.FALLING)), "جهت اولیه نزولی")
                    },
                    label = { Text("شروع نزولی") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("بازتاب فاز-پیوسته روی مرز بیضی", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = norm.sineWave.reflectOnEllipse,
                    onCheckedChange = {
                        onUpdateGeometry(norm.copy(sineWave = norm.sineWave.copy(reflectOnEllipse = it)), "بازتاب روی بیضی")
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = MtzGreen)
                )
            }
        }

        // Parabola section
        GeometryCard(
            title = "سهمی تحلیلی (y = k(x−h)² + v)",
            enabled = norm.parabola.enabled,
            accent = MtzPurple,
            onToggle = { en ->
                onUpdateGeometry(norm.copy(parabola = norm.parabola.copy(enabled = en)), "تغییر وضعیت سهمی")
            }
        ) {
            ParamSlider(
                label = "انحنا (k)",
                valueText = String.format(Locale.US, "%.2f", norm.parabola.curvature),
                value = norm.parabola.curvature.toFloat(),
                range = -0.5f..0.5f,
                accent = MtzPurple,
                onChange = { onUpdateGeometry(norm.copy(parabola = norm.parabola.copy(curvature = it.toDouble())), "تغییر انحنای سهمی") }
            )
            ParamSlider(
                label = "جابه‌جایی عمودی رأس (v)",
                valueText = String.format(Locale.US, "%.1f", norm.parabola.vertexY),
                value = norm.parabola.vertexY.toFloat(),
                range = -15f..15f,
                accent = MtzPurple,
                onChange = { onUpdateGeometry(norm.copy(parabola = norm.parabola.copy(vertexY = it.toDouble())), "تغییر رأس سهمی") }
            )
        }

        issues.forEach { ValidationBanner(it) }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun GeometryCard(
    title: String,
    enabled: Boolean,
    accent: Color,
    onToggle: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MtzBackground,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (enabled) accent.copy(alpha = 0.45f) else MtzBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) accent else MtzText)
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedTrackColor = accent)
                )
            }
            if (enabled) content()
        }
    }
}

@Composable
private fun ParamSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(valueText, style = NumericTextStyle, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}

@Composable
fun ValidationBanner(issue: ValidationIssue) {
    val (bg, fg) = when (issue.severity) {
        ValidationSeverity.ERROR -> MtzRedSoft to MtzRed
        ValidationSeverity.WARNING -> MtzOrangeSoft to MtzOrange
        ValidationSeverity.INFO -> MtzBlueSoft to MtzBlue
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = fg)
            Text(issue.message, style = MaterialTheme.typography.bodySmall, color = MtzText)
        }
    }
}
