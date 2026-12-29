package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.ProjectSummary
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
import com.example.ui.theme.MtzText
import com.example.ui.theme.MtzTextSecondary
import com.example.ui.viewmodel.HomeUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSearchChange: (String) -> Unit,
    onCreateProject: (name: String, description: String) -> Unit,
    onOpenProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissMessage: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            onDismissMessage()
        }
    }

    Scaffold(
        containerColor = MtzBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MtzBackground),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MtzBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "MTZ Analyzer",
                                style = MaterialTheme.typography.titleLarge,
                                color = MtzText
                            )
                            Text(
                                text = "تحلیلگر هندسی و نمودار",
                                style = MaterialTheme.typography.labelSmall,
                                color = MtzTextSecondary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "تنظیمات",
                            tint = MtzText
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MtzBlue,
                contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("پروژه جدید") },
                modifier = Modifier.testTag("new_project_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HeroBannerCard(onCreateClick = { showCreateDialog = true })
                }

                if (uiState.projects.isNotEmpty()) {
                    item {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_projects_input"),
                            placeholder = { Text("جستجو در پروژه‌های تحلیلی...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MtzBorder,
                                focusedBorderColor = MtzBlue,
                                unfocusedContainerColor = MtzPanel,
                                focusedContainerColor = MtzBackground
                            )
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "پروژه‌های ذخیره‌شده",
                                style = MaterialTheme.typography.titleMedium,
                                color = MtzText
                            )
                            Text(
                                text = "${uiState.filteredProjects.size} مورد",
                                style = MaterialTheme.typography.bodySmall,
                                color = MtzTextSecondary
                            )
                        }
                    }

                    items(uiState.filteredProjects, key = { it.id }) { item ->
                        ProjectSummaryCard(
                            summary = item,
                            onOpen = { onOpenProject(item.id) },
                            onDuplicate = { onDuplicateProject(item.id) },
                            onDelete = { deleteTarget = item }
                        )
                    }

                    item { Spacer(Modifier.height(76.dp)) }
                } else if (!uiState.isLoading) {
                    item {
                        EmptyProjectsCard(onCreateClick = { showCreateDialog = true })
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc ->
                showCreateDialog = false
                onCreateProject(name, desc)
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MtzBackground,
            title = { Text("حذف پروژه", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "آیا از حذف کامل پروژه «${target.name}» و تصویر ذخیره‌شده آن اطمینان دارید؟",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MtzRed)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun HeroBannerCard(onCreateClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = MtzPanel
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.hero_chart_analysis_1798478335428),
                    contentDescription = "نمای تحلیلی نمودار و هندسه MTZ Analyzer",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, MtzPanel.copy(alpha = 0.92f)),
                                startY = 80f
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureBadge("دایره و بیضی", MtzBlue, MtzBlueSoft)
                    FeatureBadge("سایه کندل", MtzPurple, Color(0xFFF1ECFA))
                    FeatureBadge("پیش‌بینی مسیر", MtzGreen, MtzGreenSoft)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "فضای تحلیل دقیق نمودار",
                        style = MaterialTheme.typography.titleMedium,
                        color = MtzText
                    )
                    Text(
                        text = "کالیبراسیون مستقل محورها، تشخیص خودکار منحنی و برخورد هندسی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MtzTextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onCreateClick,
                    colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("hero_new_project_button")
                ) {
                    Text("شروع")
                }
            }
        }
    }
}

@Composable
private fun FeatureBadge(text: String, textColor: Color, bgColor: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        modifier = Modifier.border(1.dp, textColor.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ProjectSummaryCard(
    summary: ProjectSummary,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumb by produceState<android.graphics.Bitmap?>(initialValue = null, summary.thumbnailPath) {
        value = summary.thumbnailPath?.let { path ->
            withContext(Dispatchers.IO) {
                if (File(path).exists()) BitmapFactory.decodeFile(path) else null
            }
        }
    }

    val dateStr = remember(summary.updatedAtMs) {
        SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.US).format(Date(summary.updatedAtMs))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${summary.id}"),
        color = MtzBackground,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MtzPanel)
                    .border(1.dp, MtzBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = "پیش‌نمایش پروژه ${summary.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.ShowChart,
                        contentDescription = null,
                        tint = MtzBlue,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = summary.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (summary.isLocked) MtzGreenSoft else MtzOrangeSoft
                    ) {
                        Icon(
                            imageVector = if (summary.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (summary.isLocked) "قفل‌شده" else "باز",
                            tint = if (summary.isLocked) MtzGreen else MtzOrange,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(13.dp)
                        )
                    }
                }
                if (summary.description.isNotBlank()) {
                    Text(
                        text = summary.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${summary.pointCount} نقطه",
                        style = MaterialTheme.typography.labelSmall,
                        color = MtzBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${summary.collisionCount} برخورد",
                        style = MaterialTheme.typography.labelSmall,
                        color = MtzPurple,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MtzTextSecondary
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "گزینه‌های پروژه", tint = MtzTextSecondary)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = MtzBackground
                ) {
                    DropdownMenuItem(
                        text = { Text("کپی پروژه") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("حذف", color = MtzRed) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MtzRed) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyProjectsCard(onCreateClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MtzBorder, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = MtzBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MtzBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timeline,
                    contentDescription = null,
                    tint = MtzBlue,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "هنوز پروژه‌ای ثبت نشده است",
                style = MaterialTheme.typography.titleMedium,
                color = MtzText
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "با ساخت پروژه جدید، صفحه مختصات پاک (-۲۰ تا +۲۰) آماده ورود تصویر، کالیبراسیون، تحلیل سایه کندل‌ها و پیش‌بینی مسیر می‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MtzTextSecondary
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onCreateClick,
                colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_create_project_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ساخت اولین پروژه")
            }
        }
    }
}

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MtzBackground,
        title = { Text("پروژه تحلیلی جدید", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("نام پروژه") },
                    placeholder = { Text("مثلاً: تحلیل نمودار طلا") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("توضیحات (اختیاری)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.ifBlank { "تحلیل جدید" }, desc) },
                colors = ButtonDefaults.buttonColors(containerColor = MtzBlue),
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("ایجاد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}
