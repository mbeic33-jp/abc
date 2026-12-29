package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.AppSettings
import com.example.ui.theme.MtzBackground
import com.example.ui.theme.MtzBlue
import com.example.ui.theme.MtzBorder
import com.example.ui.theme.MtzPanel
import com.example.ui.theme.MtzPurple
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.theme.NumericTextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    var halfRange by remember(settings) { mutableDoubleStateOf(settings.defaultHalfRange) }
    var snapThreshold by remember(settings) { mutableDoubleStateOf(settings.snapThresholdWorld) }
    var collisionTol by remember(settings) { mutableDoubleStateOf(settings.collisionTolerance) }
    var showLabels by remember(settings) { mutableStateOf(settings.showCoordinateLabels) }
    var showGrid by remember(settings) { mutableStateOf(settings.showGridByDefault) }
    var autoSave by remember(settings) { mutableStateOf(settings.autoSaveEnabled) }
    var exportW by remember(settings) { mutableIntStateOf(settings.exportWidthPx) }
    var showMathDocs by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MtzBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MtzBackground),
                title = { Text("تنظیمات برنامه", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SettingsSection("دستگاه مختصات و دقت") {
                    SettingSliderRow(
                        label = "محدوده اولیه محورها (±)",
                        valueText = String.format(Locale.US, "±%.0f", halfRange),
                        value = halfRange.toFloat(),
                        range = 10f..40f,
                        onChange = { halfRange = it.toDouble() }
                    )
                    SettingSliderRow(
                        label = "آستانه اسنپ مغناطیسی مبدأ",
                        valueText = String.format(Locale.US, "%.2f", snapThreshold),
                        value = snapThreshold.toFloat(),
                        range = 0.2f..2.5f,
                        onChange = { snapThreshold = it.toDouble() }
                    )
                    SettingSliderRow(
                        label = "تلرانس تماس مماسی برخورد",
                        valueText = String.format(Locale.US, "%.2f", collisionTol),
                        value = collisionTol.toFloat(),
                        range = 0.02f..0.4f,
                        onChange = { collisionTol = it.toDouble() }
                    )
                }

                SettingsSection("نمایش و خروجی") {
                    SettingSwitchRow("نمایش برچسب‌های مختصات", showLabels) { showLabels = it }
                    SettingSwitchRow("نمایش خطوط شبکه به‌صورت پیش‌فرض", showGrid) { showGrid = it }
                    SettingSwitchRow("ذخیره‌سازی خودکار پروژه", autoSave) { autoSave = it }
                    SettingSliderRow(
                        label = "عرض تصویر خروجی باکیفیت (پیکسل)",
                        valueText = "${exportW}px",
                        value = exportW.toFloat(),
                        range = 1600f..3200f,
                        onChange = { exportW = (it / 200f).toInt() * 200 }
                    )
                }

                Surface(
                    onClick = { showMathDocs = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MtzPanel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MtzBorder, RoundedCornerShape(14.dp))
                        .testTag("math_docs_button")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Functions, contentDescription = null, tint = MtzPurple)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("مستندات مدل‌های ریاضی", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "بازتاب فاز-پیوسته سینوسی، اسپلاین هرمیت C1 و قانون سایه کندل",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MtzTextSecondary)
                    }
                }

                Button(
                    onClick = {
                        val exportH = (exportW * 2 / 3).coerceIn(1000, 2400)
                        onSave(
                            settings.copy(
                                defaultHalfRange = halfRange,
                                snapThresholdWorld = snapThreshold,
                                collisionTolerance = collisionTol,
                                showCoordinateLabels = showLabels,
                                showGridByDefault = showGrid,
                                exportWidthPx = exportW,
                                exportHeightPx = exportH,
                                autoSaveEnabled = autoSave
                            )
                        )
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_settings_button")
                ) {
                    Text("ذخیره تنظیمات")
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showMathDocs) {
        AlertDialog(
            onDismissRequest = { showMathDocs = false },
            containerColor = MtzBackground,
            title = { Text("مستندات مهندسی و مدل‌های ریاضی", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "۱. مدل بازتاب فاز-پیوسته موج سینوسی:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzBlue
                    )
                    Text(
                        "در نقطه برخورد x_hit با فاز محلی α = ω·x_hit + φ، فاز جدید برابر φ' = π − α − ω·x_hit قرار داده می‌شود. چون sin(π−α)=sin(α) و cos(π−α)=−cos(α)، پیوستگی موقعیت، دامنه و طول موج حفظ شده و جهت حرکت عمودی بدون پرش معکوس می‌گردد.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "۲. درون‌یابی پیوسته قله‌ها و دره‌ها (C1 Hermite Spline):",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzBlue
                    )
                    Text(
                        "با مشتق صفر در هر گره اکسترمم و تابع پایه s(u) = 3u² − 2u³، منحنی دقیقاً از تمام مختصات واردشده توسط کاربر عبور می‌کند، دارای پیوستگی موقعیت و شیب است و هیچ Overshoot مصنوعی ایجاد نمی‌کند.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "۳. محاسبه برخوردها و قانون سایه کندل:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzPurple
                    )
                    Text(
                        "برخوردها روی کل مسیر منحنی با روش دودویی ۳۲ مرحله‌ای (دقت بهتر از 10⁻⁶) محاسبه می‌شوند. در بخش کندل‌ها، تنها سایه‌های بالا و پایین به موتور برخورد ارسال می‌شوند و بدنه کندل‌ها از نظر ساختاری از تحلیل برخورد خارج هستند.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "۴. موتور بینایی ماشین داخلی:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzText
                    )
                    Text(
                        "پردازش تصویر توسط خط لوله خالص Kotlin (بخش‌بندی HSV، فیلتر خطوط شبکه، ردیابی پیوسته منحنی و تشخیص مستقل سایه‌ها) روی Thread پس‌زمینه اجرا می‌شود و پس از بازبینی دستی کاربر به محاسبات منتقل می‌گردد.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMathDocs = false }) { Text("بستن") }
            }
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MtzBackground,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MtzBlue)
            content()
        }
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(valueText, style = NumericTextStyle, color = MtzBlue)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = MtzBlue, activeTrackColor = MtzBlue)
        )
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MtzBlue)
        )
    }
}
