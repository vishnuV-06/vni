package com.vni.app.ui.joint

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private data class JointPlanDay(
    val dayName: String,
    val dayNum: Int,
    val dateKey: String,
    val isPast: Boolean,
    val isToday: Boolean
)

/**
 * Joint Plan Screen matching Images 4 & 5:
 * - Accessed from Sidebar Dock (like past APK's Plan section).
 * - Top card: Date carousel + assigned tasks for the selected date (hold 1s to remove).
 * - Bottom card: Search bar, [✓] confirm button, Category tabs (Primary/Secondary/Eventually/+),
 *   Declared tasks grid, and +New Task option.
 * - Clicking a task opens the Time & Assignee Selector popup (Image 5) with [User1FixedName] & [User2FixedName] buttons.
 */
@Composable
fun JointPlanV2Overlay(
    session: AuthSession,
    jointAccount: JointAccount,
    planCategories: List<String>,
    planTasks: List<JointPlanTaskItem>,
    jointTasks: List<JointTask>,
    notificationsEnabled: Boolean,
    onToggleNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddPlanCategory: (String) -> Unit,
    onRenamePlanCategory: (oldName: String, newName: String) -> Unit = { _, _ -> },
    onDeletePlanCategory: (String) -> Unit = {},
    onAddPlanTask: (categoryName: String, taskName: String, defaultMinutes: Int) -> Unit,
    onUpdatePlanTask: (JointPlanTaskItem) -> Unit = {},
    onDeletePlanTask: (taskId: String) -> Unit = {},
    onAssignTaskToPartner: (dateKey: String, assigneeUserId: String, taskTitle: String, durationMinutes: Int) -> Unit,
    onUpdateAssignedTask: (JointTask) -> Unit = {},
    onDeleteAssignedTask: (taskId: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val todayKey = remember { JointCrypto.todayDateKey() }

    val daysList = remember {
        val list = mutableListOf<JointPlanDay>()
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -2) }
        for (i in 0..16) {
            val yr = cal.get(Calendar.YEAR)
            val mo = cal.get(Calendar.MONTH)
            val d = cal.get(Calendar.DAY_OF_MONTH)
            val key = String.format(Locale.ENGLISH, "%04d-%02d-%02d", yr, mo + 1, d)
            val dName = SimpleDateFormat("EEE", Locale.ENGLISH).format(cal.time)
            list.add(JointPlanDay(dName, d, key, key < todayKey, key == todayKey))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        list
    }

    var selectedDateKey by remember { mutableStateOf(todayKey) }
    val selectedDayItem = remember(selectedDateKey, daysList) {
        daysList.find { it.dateKey == selectedDateKey } ?: daysList.first { it.isToday }
    }
    val isPastDate = selectedDayItem.isPast

    var searchQuery by remember { mutableStateOf("") }
    var activeCategoryName by remember {
        mutableStateOf(planCategories.firstOrNull() ?: "Primary")
    }
    LaunchedEffect(planCategories) {
        if (planCategories.none { it.equals(activeCategoryName, ignoreCase = true) }) {
            activeCategoryName = planCategories.firstOrNull() ?: "Primary"
        }
    }
    var selectedTaskForPopup by remember { mutableStateOf<JointPlanTaskItem?>(null) }
    var showTimeAssigneeDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }

    // 1s long-press management for Category / Declared Task / Assigned Task
    var actionCategoryTarget by remember { mutableStateOf<String?>(null) }
    var renameCategoryTarget by remember { mutableStateOf<String?>(null) }
    var actionTaskTarget by remember { mutableStateOf<JointPlanTaskItem?>(null) }
    var editTaskTarget by remember { mutableStateOf<JointPlanTaskItem?>(null) }
    var actionAssignedTaskTarget by remember { mutableStateOf<JointTask?>(null) }
    var editAssignedTaskTarget by remember { mutableStateOf<JointTask?>(null) }

    val assignedForDay = remember(jointTasks, selectedDateKey) {
        jointTasks.filter { it.dateKey == selectedDateKey }
    }

    val filteredDeclaredTasks = remember(planTasks, activeCategoryName, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            planTasks.filter { it.name.lowercase().contains(q) }
        } else {
            planTasks.filter { it.categoryName.equals(activeCategoryName, ignoreCase = true) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(98f)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Bar (Logo + Bell + Settings matching Image 4)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(32.dp)) {
                        val w = size.width; val h = size.height
                        val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        drawPath(Path().apply { moveTo(w * 0.15f, h * 0.84f); lineTo(w * 0.50f, h * 0.59f); lineTo(w * 0.85f, h * 0.84f) }, Color(0xFF581C87), style = stroke)
                        drawPath(Path().apply { moveTo(w * 0.15f, h * 0.62f); lineTo(w * 0.50f, h * 0.37f); lineTo(w * 0.85f, h * 0.62f) }, Color(0xFF9333EA), style = stroke)
                        drawPath(Path().apply { moveTo(w * 0.15f, h * 0.40f); lineTo(w * 0.50f, h * 0.15f); lineTo(w * 0.85f, h * 0.40f) }, Color(0xFFF1F5F9), style = stroke)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF130A2A))
                            .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                            .clickable { onToggleNotifications() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (notificationsEnabled) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
                            contentDescription = "Notifications",
                            tint = if (notificationsEnabled) Color.White else Color(0xFF71717A),
                            modifier = Modifier.size(20.dp)
                        )
                        if (notificationsEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp, end = 8.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFC084FC))
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF130A2A))
                            .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                            .clickable { onOpenSettings() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // ── TOP PANEL (Image 4): Date Carousel & Assigned Tasks for Selected Day ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.05f)
                    .shadow(16.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Date Carousel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        daysList.forEach { d ->
                            val isSel = (d.dateKey == selectedDateKey)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    selectedDateKey = d.dateKey
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(50.dp)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSel) Color(0xFF2E1065) else Color(0xFF150930))
                                        .border(
                                            width = if (isSel) 1.5.dp else 1.dp,
                                            color = if (isSel) Color(0xFFC084FC) else Color(0xFF381B6D),
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(d.dayName, color = if (isSel) Color(0xFFE2E8F0) else Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        Text("${d.dayNum}", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                if (d.isToday) {
                                    Spacer(Modifier.height(4.dp))
                                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Assigned tasks for selected date (2 per row, shows assignee fixed name + duration)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (assignedForDay.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPastDate) "No tasks were assigned on this past day" else "Tap a task below to assign it for ${selectedDayItem.dayName} ${selectedDayItem.dayNum}",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.5.sp
                                )
                            }
                        } else {
                            assignedForDay.chunked(2).forEach { rowTasks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowTasks.forEach { aTask ->
                                        val isMine = aTask.assignedUserId == session.userId
                                        val assigneeName = if (aTask.assignedUserId == jointAccount.user1Id) jointAccount.user1FixedName else jointAccount.user2FixedName
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isMine) Color(0xFF281154) else Color(0xFF14082C))
                                                .border(
                                                    width = 1.2.dp,
                                                    color = if (isMine) Color(0xFFA855F7) else Color(0xFF4C1D95),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .pointerInput(aTask, isPastDate) {
                                                    detectTapGestures(
                                                        onLongPress = {
                                                            if (!isPastDate) {
                                                                actionAssignedTaskTarget = aTask
                                                            }
                                                        }
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = aTask.title,
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.align(Alignment.CenterStart).padding(end = 36.dp)
                                            )
                                            Column(
                                                modifier = Modifier.align(Alignment.TopEnd),
                                                horizontalAlignment = Alignment.End
                                            ) {
                                                Text(
                                                    text = if (aTask.targetMinutes > 0) "${aTask.targetMinutes}m" else "No Time",
                                                    color = if (aTask.targetMinutes > 0) Color(0xFFE2E8F0) else Color(0xFF94A3B8),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = assigneeName,
                                                    color = if (isMine) Color(0xFFC084FC) else Color(0xFF94A3B8),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                    if (rowTasks.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // ── BOTTOM PANEL (Image 4): Search, Checkmark, Category Tabs, Declared Tasks ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .shadow(16.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Search + [ ✓ ] confirm button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(Color(0xFF14082D))
                                .border(1.2.dp, Color(0xFF6B21A8), RoundedCornerShape(21.dp))
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                    cursorBrush = SolidColor(Color(0xFFA855F7)),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) Text("search", color = Color(0xFF64748B), fontSize = 14.sp)
                                        inner()
                                    }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selectedTaskForPopup != null && !isPastDate) Color(0xFF7C3AED) else Color(0xFF1A0D38))
                                .border(1.2.dp, if (selectedTaskForPopup != null) Color(0xFFC084FC) else Color(0xFF4C1D95), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isPastDate) {
                                        Toast.makeText(context, "Past dates cannot be modified", Toast.LENGTH_SHORT).show()
                                    } else if (selectedTaskForPopup != null) {
                                        showTimeAssigneeDialog = true
                                    } else {
                                        showAddTaskDialog = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Assign", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Category Tabs Row: Primary | Secondary | Eventually | [ + ]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        planCategories.forEach { catName ->
                            val isActive = catName.equals(activeCategoryName, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.pointerInput(catName) {
                                    detectTapGestures(
                                        onTap = { activeCategoryName = catName },
                                        onLongPress = { actionCategoryTarget = catName }
                                    )
                                }
                            ) {
                                Text(
                                    text = catName,
                                    color = if (isActive) Color.White else Color(0xFF94A3B8),
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                )
                                if (isActive) {
                                    Spacer(Modifier.height(3.dp))
                                    Box(modifier = Modifier.width(34.dp).height(2.5.dp).background(Color(0xFFA855F7), RoundedCornerShape(2.dp)))
                                }
                            }
                        }

                        // [ + ] Category Button
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A0B38))
                                .border(1.dp, Color(0xFF6B21A8), RoundedCornerShape(8.dp))
                                .clickable { showAddCategoryDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Category", tint = Color.White, modifier = Modifier.size(16.dp))
                        }

                        // Compact [ + Task ] pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF281354))
                                .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(8.dp))
                                .clickable { showAddTaskDialog = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("+ Task", color = Color(0xFFE879F9), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Declared Tasks 2-Column Grid (Clicking opens Time + Person V / B V dialog directly!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredDeclaredTasks.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { pTask ->
                                    val isSel = selectedTaskForPopup?.id == pTask.id
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSel) Color(0xFF281154) else Color(0xFF14082C))
                                            .border(
                                                width = if (isSel) 1.5.dp else 1.1.dp,
                                                color = if (isSel) Color(0xFFC084FC) else Color(0xFF4C1D95),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .pointerInput(pTask, isPastDate) {
                                                detectTapGestures(
                                                    onTap = {
                                                        if (isPastDate) {
                                                            Toast.makeText(context, "Past dates cannot be modified", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            selectedTaskForPopup = pTask
                                                            showTimeAssigneeDialog = true
                                                        }
                                                    },
                                                    onLongPress = {
                                                        actionTaskTarget = pTask
                                                    }
                                                )
                                            }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = pTask.name,
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // ── Image 5: Time & Person Assignee Selector Popup ──
        if (showTimeAssigneeDialog && selectedTaskForPopup != null) {
            val task = selectedTaskForPopup!!
            JointPlanTimeAndAssigneeDialog(
                taskName = task.name,
                initialMinutes = task.defaultMinutes,
                user1Id = jointAccount.user1Id,
                user1FixedName = jointAccount.user1FixedName,
                user2Id = jointAccount.user2Id,
                user2FixedName = jointAccount.user2FixedName,
                defaultAssigneeId = session.userId,
                onDismiss = { showTimeAssigneeDialog = false },
                onConfirm = { chosenMinutes, chosenUserId ->
                    onAssignTaskToPartner(selectedDateKey, chosenUserId, task.name, chosenMinutes)
                    val assigneeLabel = if (chosenUserId == jointAccount.user1Id) jointAccount.user1FixedName else jointAccount.user2FixedName
                    val timeTag = if (chosenMinutes > 0) " ($chosenMinutes m)" else " (No Time)"
                    Toast.makeText(context, "Assigned \"${task.name}\"$timeTag to $assigneeLabel", Toast.LENGTH_SHORT).show()
                    showTimeAssigneeDialog = false
                    selectedTaskForPopup = null
                }
            )
        }

        // Add Category Dialog
        if (showAddCategoryDialog) {
            JointPlanSimpleInputDialog(
                title = "New Plan Category",
                placeholder = "e.g. Health, Work",
                onDismiss = { showAddCategoryDialog = false },
                onConfirm = { name ->
                    onAddPlanCategory(name)
                    activeCategoryName = name.trim()
                    showAddCategoryDialog = false
                }
            )
        }

        // Add Declared Task Dialog
        if (showAddTaskDialog) {
            JointPlanSimpleInputDialog(
                title = "Add Task to \"$activeCategoryName\"",
                placeholder = "e.g. video editing, animation",
                onDismiss = { showAddTaskDialog = false },
                onConfirm = { name ->
                    onAddPlanTask(activeCategoryName, name, 45)
                    showAddTaskDialog = false
                }
            )
        }

        // Long-Press (1s) Category Action Panel: Update / Delete / Cancel (Requirement 9)
        if (actionCategoryTarget != null) {
            val catTarget = actionCategoryTarget!!
            Dialog(onDismissRequest = { actionCategoryTarget = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Category: $catTarget", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    renameCategoryTarget = catTarget
                                    actionCategoryTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Update", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    onDeletePlanCategory(catTarget)
                                    if (activeCategoryName.equals(catTarget, ignoreCase = true)) {
                                        activeCategoryName = planCategories.firstOrNull { !it.equals(catTarget, ignoreCase = true) } ?: "Primary"
                                    }
                                    actionCategoryTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9F1239)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { actionCategoryTarget = null }) {
                                Text("Cancel", color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }

        if (renameCategoryTarget != null) {
            val oldName = renameCategoryTarget!!
            JointPlanSimpleInputDialog(
                title = "Update Category \"$oldName\"",
                placeholder = "enter new category name",
                initialValue = oldName,
                onDismiss = { renameCategoryTarget = null },
                onConfirm = { newName ->
                    onRenamePlanCategory(oldName, newName)
                    if (activeCategoryName.equals(oldName, ignoreCase = true)) {
                        activeCategoryName = newName.trim()
                    }
                    renameCategoryTarget = null
                }
            )
        }

        // Long-Press (1s) Declared Task Action Panel: Update / Delete / Cancel (Requirement 9)
        if (actionTaskTarget != null) {
            val tTarget = actionTaskTarget!!
            Dialog(onDismissRequest = { actionTaskTarget = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Task: ${tTarget.name}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    editTaskTarget = tTarget
                                    actionTaskTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Update", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    onDeletePlanTask(tTarget.id)
                                    actionTaskTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9F1239)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { actionTaskTarget = null }) {
                                Text("Cancel", color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }

        if (editTaskTarget != null) {
            val oldTask = editTaskTarget!!
            JointPlanSimpleInputDialog(
                title = "Update Task \"${oldTask.name}\"",
                placeholder = "enter new task name",
                initialValue = oldTask.name,
                onDismiss = { editTaskTarget = null },
                onConfirm = { newName ->
                    onUpdatePlanTask(oldTask.copy(name = newName.trim()))
                    editTaskTarget = null
                }
            )
        }

        // Long-Press (1s) Assigned Day Task Panel: Update / Delete / Cancel
        if (actionAssignedTaskTarget != null) {
            val aTarget = actionAssignedTaskTarget!!
            Dialog(onDismissRequest = { actionAssignedTaskTarget = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Assigned: ${aTarget.title}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    editAssignedTaskTarget = aTarget
                                    actionAssignedTaskTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Update", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    onDeleteAssignedTask(aTarget.taskId)
                                    Toast.makeText(context, "Removed \"${aTarget.title}\"", Toast.LENGTH_SHORT).show()
                                    actionAssignedTaskTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9F1239)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { actionAssignedTaskTarget = null }) {
                                Text("Cancel", color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }

        if (editAssignedTaskTarget != null) {
            val aTarget = editAssignedTaskTarget!!
            JointPlanTimeAndAssigneeDialog(
                taskName = aTarget.title,
                initialMinutes = aTarget.targetMinutes,
                initialTrackTime = (aTarget.targetMinutes > 0),
                user1Id = jointAccount.user1Id,
                user1FixedName = jointAccount.user1FixedName,
                user2Id = jointAccount.user2Id,
                user2FixedName = jointAccount.user2FixedName,
                defaultAssigneeId = aTarget.assignedUserId,
                onDismiss = { editAssignedTaskTarget = null },
                onConfirm = { newMins, newAssigneeId ->
                    onUpdateAssignedTask(
                        aTarget.copy(
                            targetMinutes = newMins.coerceAtLeast(0),
                            spentMinutes = if (newMins <= 0) 0 else aTarget.spentMinutes,
                            assignedUserId = newAssigneeId
                        )
                    )
                    editAssignedTaskTarget = null
                }
            )
        }
    }
}

/**
 * Image 5: Time Selector + 2 Fixed Person Assignment Dialog ([ V ] vs [ B V ]).
 */
@Composable
private fun JointPlanTimeAndAssigneeDialog(
    taskName: String,
    initialMinutes: Int,
    initialTrackTime: Boolean = true,
    user1Id: String,
    user1FixedName: String,
    user2Id: String,
    user2FixedName: String,
    defaultAssigneeId: String,
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int, assigneeUserId: String) -> Unit
) {
    var trackTimeEnabled by remember { mutableStateOf(initialTrackTime) }
    var selectedMinutes by remember { mutableIntStateOf(if (initialMinutes > 0) initialMinutes else 45) }
    var selectedAssigneeId by remember { mutableStateOf(defaultAssigneeId) }

    val chipsRow1 = listOf(5 to "5", 10 to "10", 15 to "15", 20 to "20", 30 to "30", 45 to "45", 60 to "60")
    val chipsRow2 = listOf(75 to "1:15", 90 to "1:30", 105 to "1:45", 120 to "2:00")
    val chipsRow3 = listOf(150 to "2:30", 180 to "3:00", 210 to "3:30", 240 to "4:00")

    val formattedTime = remember(selectedMinutes, trackTimeEnabled) {
        if (!trackTimeEnabled) return@remember "Time OFF"
        val h = selectedMinutes / 60
        val m = selectedMinutes % 60
        when {
            h > 0 && m > 0 -> "$h hr ${m}m"
            h > 0 -> "$h hr"
            else -> "$m min"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: 🕒 1 hr Recommended ✨ + [ App Development ] + [ ✓ ]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF26104E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.AccessTime, null, tint = Color(0xFFC084FC), modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text(formattedTime, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (trackTimeEnabled) "Time ON" else "No Time Limit",
                                color = if (trackTimeEnabled) Color(0xFFC084FC) else Color(0xFF94A3B8),
                                fontSize = 10.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = taskName,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .shadow(10.dp, RoundedCornerShape(10.dp), spotColor = Color(0xFFA855F7))
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFA855F7))
                                .clickable { onConfirm(if (trackTimeEnabled) selectedMinutes else 0, selectedAssigneeId) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Assign Task", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Track Time ON / OFF Toggle Row (Requirement 4)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Task Time",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (trackTimeEnabled) Color(0xFF7C3AED) else Color(0xFF170B32))
                                .border(1.dp, if (trackTimeEnabled) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                .clickable { trackTimeEnabled = true }
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Text("ON", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (!trackTimeEnabled) Color(0xFF7C3AED) else Color(0xFF170B32))
                                .border(1.dp, if (!trackTimeEnabled) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                .clickable { trackTimeEnabled = false }
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Text("OFF", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                if (trackTimeEnabled) {
                    // Duration Chip Rows
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chipsRow1.forEach { (mins, label) ->
                                DurationChipBox(label, selectedMinutes == mins, Modifier.weight(1f)) { selectedMinutes = mins }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chipsRow2.forEach { (mins, label) ->
                                DurationChipBox(label, selectedMinutes == mins, Modifier.weight(1f)) { selectedMinutes = mins }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chipsRow3.forEach { (mins, label) ->
                                DurationChipBox(label, selectedMinutes == mins, Modifier.weight(1f)) { selectedMinutes = mins }
                            }
                        }
                    }
                }

                // Bottom 2 Person Selector Buttons matching Image 5 ([ V ] vs [ B V ])
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val isU1 = selectedAssigneeId == user1Id
                    val isU2 = selectedAssigneeId == user2Id

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isU1) Color(0xFFA855F7) else Color(0xFF1D0D3E))
                            .border(1.4.dp, if (isU1) Color.White else Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                            .clickable { selectedAssigneeId = user1Id },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user1FixedName,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isU2) Color(0xFFA855F7) else Color(0xFF1D0D3E))
                            .border(1.4.dp, if (isU2) Color.White else Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                            .clickable { selectedAssigneeId = user2Id },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user2FixedName,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationChipBox(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) Color(0xFFA855F7) else Color(0xFF170B32))
            .border(1.dp, if (isSelected) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun JointPlanSimpleInputDialog(
    title: String,
    placeholder: String,
    initialValue: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember(initialValue) { mutableStateOf(initialValue) }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E1045))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (input.isEmpty()) Text(placeholder, color = Color(0xFF64748B), fontSize = 13.sp)
                            inner()
                        }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFF94A3B8)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { if (input.trim().isNotBlank()) onConfirm(input.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) { Text("Save", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/**
 * Dual-Slider Bottom Sheet Card matching Requirement 5:
 * - Top bar: Time Spent slider (minutes logged independent of progress %).
 * - Bottom bar: Progress Horizontal Bar (0%..100%) which drives Progress Drawer & Calendar CNS progress.
 */
@Composable
fun JointDualSliderBottomCard(
    task: JointTask,
    onConfirm: (spentMinutes: Int, progressPct: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val maxTimeMins = remember(task.targetMinutes) { task.targetMinutes.coerceAtLeast(30) }
    var timeProgress by remember(task.taskId) {
        mutableFloatStateOf((task.spentMinutes.toFloat() / maxTimeMins).coerceIn(0f, 1f))
    }
    var horizontalPct by remember(task.taskId) {
        mutableIntStateOf(task.progressPct.coerceIn(0, 100))
    }

    val currentMins = (timeProgress * maxTimeMins).roundToInt().coerceIn(0, maxTimeMins)
    var timeTrackWidthPx by remember { mutableFloatStateOf(1f) }
    var pctTrackWidthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0C071E))
            .border(
                width = 1.8.dp,
                brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f), Color(0xFFA855F7))),
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(enabled = false) {}
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = task.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
            )

            // 1. TIME SPENT BAR (shown only when Task Time is ON / targetMinutes > 0)
            if (task.targetMinutes > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Time Spent", color = Color(0xFFC084FC), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("$currentMins min / $maxTimeMins min", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .onSizeChanged { timeTrackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    timeProgress = (offset.x / timeTrackWidthPx).coerceIn(0f, 1f)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    timeProgress = (change.position.x / timeTrackWidthPx).coerceIn(0f, 1f)
                                }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF1E103E))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(timeProgress)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFC084FC))))
                            )
                        }
                        val thumbPx = (timeProgress * (timeTrackWidthPx - with(density) { 24.dp.toPx() })).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(thumbPx, 0) }
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(3.dp, Color(0xFFA855F7), CircleShape)
                        )
                    }
                }
            }

            // 2. HORIZONTAL PROGRESS BAR (drives Progress Drawer & Calendar CNS!)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Task Progress", color = Color(0xFFC084FC), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("$horizontalPct%", color = Color(0xFFE879F9), fontSize = 15.sp, fontWeight = FontWeight.Black)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .onSizeChanged { pctTrackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                horizontalPct = ((offset.x / pctTrackWidthPx) * 100f).roundToInt().coerceIn(0, 100)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                horizontalPct = ((change.position.x / pctTrackWidthPx) * 100f).roundToInt().coerceIn(0, 100)
                            }
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((horizontalPct / 100f).coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF3B0764))
                        )
                    }
                    val pctThumbPx = ((horizontalPct / 100f) * (pctTrackWidthPx - with(density) { 24.dp.toPx() })).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(pctThumbPx, 0) }
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE879F9))
                            .border(2.dp, Color.White, CircleShape)
                    )
                }
            }

            // OKAY / CANCEL Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF7C3AED))
                        .border(1.4.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                        .clickable { onConfirm(if (task.targetMinutes > 0) currentMins else 0, horizontalPct) }
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    Text("OKAY", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
