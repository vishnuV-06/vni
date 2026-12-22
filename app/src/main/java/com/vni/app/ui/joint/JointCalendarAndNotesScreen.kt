package com.vni.app.ui.joint

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Joint Calendar Screen matching Images 1, 2, 3:
 * - Tabs: [ cns ] vs [ Target ]
 * - In cns:
 *   - Day boxes fill bottom-up with violet proportional to that day's progress %.
 *   - 0% on an assigned day shows solid grey. No tasks = normal dark box.
 *   - Shows combined Progress card, Assigned | Completed split list, and expandable Note editor with [ ALL ] button.
 * - In Target:
 *   - Days with saved targets glow fully violet.
 *   - Only shows "enter the target/deadline/event" input + "Days Remaining" countdown panel below.
 */
@Composable
fun JointCalendarV2Overlay(
    session: AuthSession,
    jointAccount: JointAccount,
    jointTasks: List<JointTask>,
    jointTargets: Map<String, JointTarget>,
    jointDayNotes: Map<String, JointDayNote>,
    completedNotices: List<JointCompletedNotice> = emptyList(),
    notificationsEnabled: Boolean,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveTarget: (dateKey: String, title: String) -> Unit,
    onSaveDayNote: (dateKey: String, note: String) -> Unit,
    onRegisterBackStep: ((() -> Unit)?) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var calendarMode by remember { mutableStateOf("CNS") } // "CNS" or "TARGET"
    var isNoteExpanded by remember { mutableStateOf(false) }
    var showAllNotesTimeline by remember { mutableStateOf(false) }

    val actualNow = remember { Calendar.getInstance() }
    val todayYear = actualNow.get(Calendar.YEAR)
    val todayMonth = actualNow.get(Calendar.MONTH)
    val todayDay = actualNow.get(Calendar.DAY_OF_MONTH)
    val todayDateKey = remember {
        String.format(Locale.ENGLISH, "%04d-%02d-%02d", todayYear, todayMonth + 1, todayDay)
    }

    var displayYear by remember { mutableIntStateOf(todayYear) }
    var displayMonth by remember { mutableIntStateOf(todayMonth) }
    var selectedYear by remember { mutableIntStateOf(todayYear) }
    var selectedMonth by remember { mutableIntStateOf(todayMonth) }
    var selectedDay by remember { mutableIntStateOf(todayDay) }

    val selectedDateKey = remember(selectedYear, selectedMonth, selectedDay) {
        String.format(Locale.ENGLISH, "%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
    }

    var dayNoteInput by remember(selectedDateKey, jointDayNotes) {
        mutableStateOf(jointDayNotes[selectedDateKey]?.note ?: "")
    }
    var targetInput by remember(selectedDateKey, jointTargets) {
        mutableStateOf(jointTargets[selectedDateKey]?.title ?: "")
    }

    val stepBackAction: () -> Unit = {
        when {
            showAllNotesTimeline -> showAllNotesTimeline = false
            isNoteExpanded -> isNoteExpanded = false
            else -> onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onRegisterBackStep(stepBackAction)
        onDispose { onRegisterBackStep(null) }
    }

    BackHandler { stepBackAction() }

    if (showAllNotesTimeline) {
        AllCalendarNotesTimelineScreen(
            jointDayNotes = jointDayNotes,
            notificationsEnabled = notificationsEnabled,
            pendingRequestsCount = pendingRequestsCount,
            onToggleNotifications = onToggleNotifications,
            onOpenUsers = onOpenUsers,
            onOpenSettings = onOpenSettings,
            onBack = { showAllNotesTimeline = false }
        )
        return
    }

    val tasksByDate = remember(jointTasks) { jointTasks.groupBy { it.dateKey } }
    val selectedDayTasks = remember(selectedDateKey, tasksByDate) { tasksByDate[selectedDateKey].orEmpty() }

    // Progress strictly computed from task progressPct (Requirement 5!)
    val selectedDayAvgPct = remember(selectedDayTasks) {
        if (selectedDayTasks.isEmpty()) 0
        else (selectedDayTasks.sumOf { it.progressPct } / selectedDayTasks.size).coerceIn(0, 100)
    }
    val completedTasksForDay = remember(selectedDayTasks) {
        selectedDayTasks.filter { it.progressPct >= 100 }
    }
    val completedNoticesForDay = remember(completedNotices, selectedDateKey) {
        completedNotices.filter { it.dateKey == selectedDateKey }
    }
    val selectedTotalTargetMins = selectedDayTasks.sumOf { it.targetMinutes }
    val selectedTotalSpentMins = selectedDayTasks.sumOf { it.spentMinutes }

    val monthCal = remember(displayYear, displayMonth) {
        Calendar.getInstance().apply { set(displayYear, displayMonth, 1) }
    }
    val firstDayOfWeek = monthCal.get(Calendar.DAY_OF_WEEK) - 1
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val monthHeaderStr = remember(displayYear, displayMonth) {
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(monthCal.time).uppercase()
    }
    val prevCal = remember(displayYear, displayMonth) {
        Calendar.getInstance().apply { set(displayYear, displayMonth, 1); add(Calendar.MONTH, -1) }
    }
    val daysInPrevMonth = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val mainScrollState = rememberScrollState()
    val calScope = rememberCoroutineScope()

    LaunchedEffect(isNoteExpanded) {
        if (isNoteExpanded) {
            delay(120)
            mainScrollState.animateScrollTo(mainScrollState.maxValue)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(98f)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(mainScrollState)
                .padding(bottom = 26.dp)
        ) {
            // Top Bar matching Images 1 & 2
            CalendarTopIconRow(
                notificationsEnabled = notificationsEnabled,
                pendingRequestsCount = pendingRequestsCount,
                onLogoClick = onDismiss,
                onOpenUsers = onOpenUsers,
                onToggleNotifications = onToggleNotifications,
                onOpenSettings = onOpenSettings
            )

            // Tabs: [ cns ] | [ Target ] aligned right matching Image 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isCns = (calendarMode == "CNS")
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCns) Color(0xFF7C3AED) else Color(0xFF1A0D38))
                        .clickable {
                            calendarMode = "CNS"
                        }
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "cns",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Spacer(Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!isCns) Color(0xFF7C3AED) else Color(0xFF1A0D38))
                        .clickable {
                            calendarMode = "TARGET"
                            isNoteExpanded = false
                        }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Target",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // ── Calendar Container Grid ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(16.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Month navigation
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A0D38))
                                .clickable {
                                    if (displayMonth == 0) {
                                        displayMonth = 11; displayYear -= 1
                                    } else displayMonth -= 1
                                    selectedYear = displayYear; selectedMonth = displayMonth; selectedDay = 1
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Prev", tint = Color(0xFFC084FC), modifier = Modifier.size(18.dp))
                        }

                        Text(
                            text = monthHeaderStr,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )

                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A0D38))
                                .clickable {
                                    if (displayMonth == 11) {
                                        displayMonth = 0; displayYear += 1
                                    } else displayMonth += 1
                                    selectedYear = displayYear; selectedMonth = displayMonth; selectedDay = 1
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next", tint = Color(0xFFC084FC), modifier = Modifier.size(18.dp))
                        }
                    }

                    // Week day headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA").forEachIndexed { idx, dName ->
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(26.dp)
                                    .then(
                                        if (idx == 0) Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF2E1065))
                                            .border(1.2.dp, Color(0xFFA855F7), RoundedCornerShape(8.dp))
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dName,
                                    color = if (idx == 0) Color.White else Color(0xFFCBD5E1),
                                    fontSize = 11.5.sp,
                                    fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    val leadingSlots = firstDayOfWeek
                    val rowCount = if (leadingSlots + daysInMonth > 35) 6 else 5
                    var dayCounter = 1

                    for (row in 0 until rowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (col in 0 until 7) {
                                val cellIdx = row * 7 + col
                                when {
                                    cellIdx < leadingSlots -> {
                                        val prevNum = daysInPrevMonth - (leadingSlots - 1 - cellIdx)
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF13092A).copy(alpha = 0.5f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$prevNum", color = Color(0xFF475569), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    dayCounter <= daysInMonth -> {
                                        val thisDay = dayCounter
                                        val dKey = String.format(Locale.ENGLISH, "%04d-%02d-%02d", displayYear, displayMonth + 1, thisDay)
                                        val isSelected = (displayYear == selectedYear && displayMonth == selectedMonth && thisDay == selectedDay)

                                        if (calendarMode == "CNS") {
                                            val dayList = tasksByDate[dKey].orEmpty()
                                            val hasTasks = dayList.isNotEmpty()
                                            val dayPct = if (hasTasks) (dayList.sumOf { it.progressPct } / dayList.size).coerceIn(0, 100) else -1

                                            CnsCalendarDayCell(
                                                dayNum = thisDay,
                                                progressPct = dayPct,
                                                isSelected = isSelected,
                                                onClick = {
                                                    selectedYear = displayYear
                                                    selectedMonth = displayMonth
                                                    selectedDay = thisDay
                                                }
                                            )
                                        } else {
                                            val hasTarget = jointTargets.containsKey(dKey)
                                            TargetCalendarDayCell(
                                                dayNum = thisDay,
                                                hasTarget = hasTarget,
                                                isSelected = isSelected,
                                                onClick = {
                                                    selectedYear = displayYear
                                                    selectedMonth = displayMonth
                                                    selectedDay = thisDay
                                                }
                                            )
                                        }
                                        dayCounter++
                                    }

                                    else -> {
                                        Spacer(Modifier.size(38.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (calendarMode == "CNS") {
                // ── CNS Mode Lower Panels (Image 1 vs Expanded Note Image 2) ──
                CnsProgressCard(
                    completedCount = completedTasksForDay.size,
                    totalCount = selectedDayTasks.size,
                    spentMins = selectedTotalSpentMins,
                    targetMins = selectedTotalTargetMins,
                    progressPct = selectedDayAvgPct
                )

                if (!isNoteExpanded) {
                    Spacer(Modifier.height(10.dp))

                    // Assigned | Completed Card matching Image 1
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F0724))
                            .border(1.3.dp, Color(0xFF7C3AED), RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 105.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Left: Assigned Tasks
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Assigned",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                                if (selectedDayTasks.isEmpty()) {
                                    Text("• None", color = Color(0xFF64748B), fontSize = 12.sp)
                                } else {
                                    selectedDayTasks.forEach { t ->
                                        Text(
                                            text = "• ${t.title}",
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Vertical divider line matching Image 1
                            Box(
                                modifier = Modifier
                                    .width(1.2.dp)
                                    .height(100.dp)
                                    .background(Color(0xFF7C3AED))
                            )

                            // Right: Completed Tasks & Completed Notices
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Completed",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                                if (completedTasksForDay.isEmpty() && completedNoticesForDay.isEmpty()) {
                                    Text("• None", color = Color(0xFF64748B), fontSize = 12.sp)
                                } else {
                                    completedTasksForDay.forEach { t ->
                                        Text(
                                            text = "• ${t.title}",
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    completedNoticesForDay.forEach { cn ->
                                        Text(
                                            text = "• ${cn.title} (Notice)",
                                            color = Color(0xFFC084FC),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Bottom Collapsed Note Bar matching Image 1 (clicking expands to Image 2!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .shadow(12.dp, RoundedCornerShape(20.dp), spotColor = Color(0xFFA855F7))
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F0724))
                            .border(1.3.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                            .clickable { isNoteExpanded = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF220E49))
                                    .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Note", tint = Color(0xFFE879F9), modifier = Modifier.size(17.dp))
                            }
                            Text(
                                text = dayNoteInput.ifBlank { "Tap to write day note..." },
                                color = if (dayNoteInput.isBlank()) Color(0xFF64748B) else Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    // ── Image 2: Expanded Day Note Box with [ ALL ] Button ──
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .heightIn(min = 185.dp)
                            .shadow(14.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF0F0724))
                            .border(1.4.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF220E49))
                                        .border(1.2.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                                        .clickable { isNoteExpanded = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Collapse Note", tint = Color(0xFFE879F9), modifier = Modifier.size(20.dp))
                                }

                                // [ ALL ] Button matching Image 2 -> Opens Image 3!
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1A0B38))
                                        .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(10.dp))
                                        .clickable { showAllNotesTimeline = true }
                                        .padding(horizontal = 18.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "ALL",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            BasicTextField(
                                value = dayNoteInput,
                                onValueChange = { txt ->
                                    dayNoteInput = txt
                                    onSaveDayNote(selectedDateKey, txt)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
                                            calScope.launch {
                                                delay(180)
                                                mainScrollState.animateScrollTo(mainScrollState.maxValue)
                                            }
                                        }
                                    },
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp
                                ),
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                decorationBox = { inner ->
                                    if (dayNoteInput.isEmpty()) {
                                        Text(
                                            text = "| write a note",
                                            color = Color(0xFF64748B),
                                            fontSize = 15.sp
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                    }
                }
            } else {
                // ── TARGET Mode Lower Panels (Requirement 1): Empty Target Input + Days Remaining Panel ──
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .shadow(14.dp, RoundedCornerShape(20.dp), spotColor = Color(0xFFA855F7))
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.4.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Target Date: $selectedDateKey",
                            color = Color(0xFFC084FC),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A0B38))
                                .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = targetInput,
                                onValueChange = { targetInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                decorationBox = { inner ->
                                    if (targetInput.isEmpty()) {
                                        Text(
                                            text = "enter the target/deadline/event",
                                            color = Color(0xFF64748B),
                                            fontSize = 13.5.sp
                                        )
                                    }
                                    inner()
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (jointTargets.containsKey(selectedDateKey)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF3F0D24))
                                        .border(1.dp, Color(0xFFF43F5E), RoundedCornerShape(10.dp))
                                        .clickable {
                                            targetInput = ""
                                            onSaveTarget(selectedDateKey, "")
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("Clear", color = Color(0xFFFCA5A5), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(10.dp))
                            }

                            Button(
                                onClick = { onSaveTarget(selectedDateKey, targetInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Save Target", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Panel below telling how many days still remaining!
                val selectedRemainingText = remember(selectedYear, selectedMonth, selectedDay) {
                    computeDaysRemainingText(selectedYear, selectedMonth, selectedDay)
                }
                val sortedTargets = remember(jointTargets) {
                    jointTargets.values.sortedBy { it.dateKey }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.3.dp, Color(0xFF7C3AED), RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Days Remaining",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF281354))
                                    .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = selectedRemainingText,
                                    color = Color(0xFFE879F9),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        if (sortedTargets.isEmpty()) {
                            Text(
                                text = "No targets or deadlines set yet. Tap any calendar date above to assign one.",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        } else {
                            sortedTargets.forEach { t ->
                                val parts = t.dateKey.split("-")
                                val rem = if (parts.size == 3) {
                                    computeDaysRemainingText(
                                        parts[0].toIntOrNull() ?: todayYear,
                                        (parts[1].toIntOrNull() ?: 1) - 1,
                                        parts[2].toIntOrNull() ?: 1
                                    )
                                } else ""
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF170B32))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(t.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(t.dateKey, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                    Text(
                                        text = rem,
                                        color = Color(0xFFC084FC),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CnsCalendarDayCell(
    dayNum: Int,
    progressPct: Int, // -1 if no tasks assigned; 0..100 otherwise
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    progressPct < 0 -> Color(0xFF150A2E) // No tasks: normal
                    progressPct == 0 -> Color(0xFF4B5563) // 0% done: grey matching day 8
                    else -> Color(0xFF150A2E)
                }
            )
            .then(
                if (isSelected) Modifier
                    .border(2.dp, Color(0xFFC084FC), RoundedCornerShape(10.dp))
                    .shadow(10.dp, RoundedCornerShape(10.dp), spotColor = Color(0xFFA855F7))
                else Modifier
            )
            .clickable { onClick() }
    ) {
        if (progressPct > 0) {
            val frac = (progressPct / 100f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(frac)
                    .align(Alignment.BottomCenter)
                    .background(Color(0xFF7C3AED))
            )
        }
        Text(
            text = "$dayNum",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun TargetCalendarDayCell(
    dayNum: Int,
    hasTarget: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .then(
                if (hasTarget) Modifier.shadow(14.dp, RoundedCornerShape(10.dp), spotColor = Color(0xFFD946EF))
                else Modifier
            )
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (hasTarget) Color(0xFF9333EA) else Color(0xFF150A2E)
            )
            .then(
                if (isSelected) Modifier.border(2.dp, Color.White, RoundedCornerShape(10.dp))
                else if (hasTarget) Modifier.border(1.2.dp, Color(0xFFE879F9), RoundedCornerShape(10.dp))
                else Modifier
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$dayNum",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (hasTarget || isSelected) FontWeight.Black else FontWeight.Bold
        )
    }
}

@Composable
private fun CnsProgressCard(
    completedCount: Int,
    totalCount: Int,
    spentMins: Int,
    targetMins: Int,
    progressPct: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0F0724))
            .border(1.3.dp, Color(0xFF7C3AED), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Circular Ring + 00 / 01 + 32m / 60m
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Canvas(modifier = Modifier.size(44.dp)) {
                    drawCircle(
                        color = Color(0xFF281354),
                        style = Stroke(width = 5.dp.toPx())
                    )
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color(0xFFA855F7), Color(0xFFE879F9))),
                        startAngle = -90f,
                        sweepAngle = 360f * (progressPct / 100f),
                        useCenter = false,
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Column {
                    Text(
                        text = String.format(Locale.ENGLISH, "%02d / %02d", completedCount, totalCount),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "${spentMins}m",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.5.sp
                    )
                }
            }

            // Right: 53% DONE + Horizontal Progress Bar
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "$progressPct%",
                        color = Color(0xFFE879F9),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "DONE",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1F103F))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((progressPct / 100f).coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFFE879F9))))
                    )
                }
            }
        }
    }
}

/**
 * Image 3: ALL Notes Vertical White Timeline Screen.
 * Shows every calendar day note along a solid white vertical timeline bar on the left.
 */
@Composable
private fun AllCalendarNotesTimelineScreen(
    jointDayNotes: Map<String, JointDayNote>,
    notificationsEnabled: Boolean,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val sortedNotes = remember(jointDayNotes) {
        jointDayNotes.values.filter { it.note.isNotBlank() }.sortedBy { it.dateKey }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(99f)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CalendarTopIconRow(
                notificationsEnabled = notificationsEnabled,
                pendingRequestsCount = pendingRequestsCount,
                onLogoClick = onBack,
                onOpenUsers = onOpenUsers,
                onToggleNotifications = onToggleNotifications,
                onOpenSettings = onOpenSettings
            )

            Text(
                text = "Note",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
            )

            if (sortedNotes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No calendar notes written yet.",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    // Solid Crisp Vertical White Bar running top-to-bottom on left (Image 3)
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White)
                            .align(Alignment.TopStart)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        sortedNotes.forEach { entry ->
                            val dayNumText = entry.dateKey.split("-").lastOrNull()?.toIntOrNull()?.toString() ?: entry.dateKey
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = dayNumText,
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.width(34.dp)
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xFF13072C))
                                        .border(1.4.dp, Color(0xFF7C3AED), RoundedCornerShape(20.dp))
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = entry.note,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTopIconRow(
    notificationsEnabled: Boolean,
    pendingRequestsCount: Int,
    onLogoClick: () -> Unit,
    onOpenUsers: () -> Unit,
    onToggleNotifications: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onLogoClick() },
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

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF281354))
                    .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                    .clickable { onOpenUsers() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Group, contentDescription = "Users", tint = Color(0xFFFEF08A), modifier = Modifier.size(20.dp))
                if (pendingRequestsCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEC4899))
                    )
                }
            }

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
}

private fun computeDaysRemainingText(year: Int, monthZeroIndexed: Int, day: Int): String {
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val target = Calendar.getInstance().apply {
        set(year, monthZeroIndexed, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffDays = TimeUnit.MILLISECONDS.toDays(target.timeInMillis - today.timeInMillis)
    return when {
        diffDays > 1L -> "$diffDays days remaining"
        diffDays == 1L -> "1 day remaining (Tomorrow)"
        diffDays == 0L -> "Today"
        diffDays == -1L -> "1 day ago"
        else -> "${-diffDays} days ago"
    }
}
