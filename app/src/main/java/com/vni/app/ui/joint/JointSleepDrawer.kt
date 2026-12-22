package com.vni.app.ui.joint

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.WbSunny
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Combined Joint Progress + Sleep Stepped Drawer (Requirements 5 & 8, matching Images 1 & 2):
 * - Default (Progress Mode): Left notch has `[⚡ TODAY X%]` vs `[📊 WEEK]`. Right side has `(☾ sleep)` pill.
 *   In TODAY mode -> chart shows M..S; in WEEK mode -> chart shows W1, W2, W3, W4 (month weeks).
 * - Sleep Mode (drag up from right/sleep side OR tap `(☾ sleep)`):
 *   Stepped notch flips to the RIGHT showing today's Sun (wake up) & Moon (sleep) inputs (empty until entered).
 *   Left shows dual-line Sleep Schedule curve (user1 violet vs user2 pink) across 5..10 (wake up) or 8..12 (sleep).
 *   Right shows `[week]` / `[month]` (W1..W4) toggle + AVG card (user1 vs user2 average clock).
 */
@Composable
fun JointCombinedProgressAndSleepDrawer(
    jointAccount: JointAccount,
    currentUserId: String,
    allTasks: List<JointTask>,
    weekTasks: List<JointTask>,
    weekRangeKeys: List<String>,
    sleepLogs: Map<String, JointSleepLog>,
    combinedTodayPct: Int,
    myIndividualTodayPct: Int,
    totalTodayMinutes: Int,
    user1TodayMinutes: Int,
    user2TodayMinutes: Int,
    combinedWeekPct: Int,
    myIndividualWeekPct: Int,
    totalWeekMinutes: Int,
    user1WeekMinutes: Int,
    user2WeekMinutes: Int,
    myTodayTasks: List<JointTask>,
    partnerTodayTasks: List<JointTask>,
    onSaveSleepLog: (dateKey: String, wakeUpTime: String, sleepTime: String) -> Unit
) {
    var selectedMode by remember { mutableStateOf("TODAY") } // "TODAY" or "WEEK"
    var isExpanded by remember { mutableStateOf(false) }
    var isSleepMode by remember { mutableStateOf(false) }
    var sleepType by remember { mutableStateOf("WAKE_UP") } // "WAKE_UP" or "SLEEP"
    var sleepRange by remember { mutableStateOf("WEEK") }  // "WEEK" or "MONTH"
    var editingClockField by remember { mutableStateOf<String?>(null) } // "WAKE_UP" or "SLEEP"

    val todayKey = remember { JointCrypto.todayDateKey() }
    val yesterdayKey = remember(todayKey) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(cal.time)
    }
    val myTodayLog = sleepLogs["${todayKey}__$currentUserId"]
    val myYesterdayLog = sleepLogs["${yesterdayKey}__$currentUserId"]
    val myWakeText = myTodayLog?.wakeUpTime.orEmpty()
    // Moon shows Yesterday's (last night's) sleep time assigned from today (Requirement 1)
    val myYesterdaySleepText = myYesterdayLog?.sleepTime.orEmpty()
    val myTodaySleepText = myTodayLog?.sleepTime.orEmpty()
    val mySleepText = myYesterdaySleepText.ifBlank { myTodaySleepText }

    val drawerHeight by animateDpAsState(
        targetValue = when {
            isSleepMode -> 282.dp
            isExpanded -> 368.dp
            else -> 238.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "JointCombinedDrawerH"
    )

    var drawerWidthPx by remember { mutableFloatStateOf(1f) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val isUser1Viewing = (currentUserId == jointAccount.user1Id)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(drawerHeight)
            .onSizeChanged { drawerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(isSleepMode) {
                detectDragGestures(
                    onDragStart = { offset ->
                        dragStartX = offset.x
                        dragOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                    },
                    onDragEnd = {
                        val startedOnRightSide = (dragStartX >= drawerWidthPx * 0.48f)
                        if (isSleepMode) {
                            if (dragOffsetY > 30f) isSleepMode = false
                        } else {
                            if (startedOnRightSide && dragOffsetY < -28f) {
                                isSleepMode = true
                            } else if (dragOffsetY < -35f) {
                                isExpanded = true
                            } else if (dragOffsetY > 35f) {
                                isExpanded = false
                            }
                        }
                    }
                )
            }
    ) {
        // Stepped Outline Canvas (Left notch in Progress mode; Right notch in Sleep mode!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val tabDrop = 46.dp.toPx()
            val radius = 24.dp.toPx()

            val fillPath = Path()
            val borderPath = Path()

            if (!isSleepMode) {
                val tabWidth = (w * 0.56f).coerceAtLeast(208.dp.toPx())
                fillPath.apply {
                    moveTo(0f, radius)
                    quadraticTo(0f, 0f, radius, 0f)
                    lineTo(tabWidth - radius, 0f)
                    quadraticTo(tabWidth, 0f, tabWidth + radius * 0.5f, tabDrop * 0.5f)
                    quadraticTo(tabWidth + radius, tabDrop, tabWidth + radius * 1.8f, tabDrop)
                    lineTo(w - radius, tabDrop)
                    quadraticTo(w, tabDrop, w, tabDrop + radius)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                borderPath.apply {
                    moveTo(0f, h)
                    lineTo(0f, radius)
                    quadraticTo(0f, 0f, radius, 0f)
                    lineTo(tabWidth - radius, 0f)
                    quadraticTo(tabWidth, 0f, tabWidth + radius * 0.5f, tabDrop * 0.5f)
                    quadraticTo(tabWidth + radius, tabDrop, tabWidth + radius * 1.8f, tabDrop)
                    lineTo(w - radius, tabDrop)
                    quadraticTo(w, tabDrop, w, tabDrop + radius)
                    lineTo(w, h)
                }
            } else {
                // High notch on RIGHT side matching Image 2
                val notchLeft = (w * 0.60f).coerceAtMost(w - 148.dp.toPx())
                fillPath.apply {
                    moveTo(0f, h)
                    lineTo(0f, tabDrop + radius)
                    quadraticTo(0f, tabDrop, radius, tabDrop)
                    lineTo(notchLeft - radius * 1.2f, tabDrop)
                    quadraticTo(notchLeft - radius * 0.4f, tabDrop, notchLeft, tabDrop * 0.5f)
                    quadraticTo(notchLeft + radius * 0.4f, 0f, notchLeft + radius * 1.2f, 0f)
                    lineTo(w - radius, 0f)
                    quadraticTo(w, 0f, w, radius)
                    lineTo(w, h)
                    close()
                }
                borderPath.apply {
                    moveTo(0f, h)
                    lineTo(0f, tabDrop + radius)
                    quadraticTo(0f, tabDrop, radius, tabDrop)
                    lineTo(notchLeft - radius * 1.2f, tabDrop)
                    quadraticTo(notchLeft - radius * 0.4f, tabDrop, notchLeft, tabDrop * 0.5f)
                    quadraticTo(notchLeft + radius * 0.4f, 0f, notchLeft + radius * 1.2f, 0f)
                    lineTo(w - radius, 0f)
                    quadraticTo(w, 0f, w, radius)
                    lineTo(w, h)
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(Color(0xFF0E0622), Color(0xFF070212)))
            )
            drawPath(
                path = borderPath,
                brush = Brush.horizontalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        if (!isSleepMode) {
            // ── MODE A: TASK PROGRESS + `(☾ sleep)` PILL (Image 1) ──
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: [⚡ TODAY X%] | [📊 WEEK]
                    Box(
                        modifier = Modifier
                            .width(205.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color(0xFF14092B))
                            .border(1.dp, Color(0xFF3E1C75), RoundedCornerShape(17.dp))
                            .padding(3.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            val isToday = (selectedMode == "TODAY")
                            Box(
                                modifier = Modifier
                                    .weight(1.25f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isToday) Color(0xFF9333EA) else Color.Transparent)
                                    .clickable { selectedMode = "TODAY" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⚡ TODAY $combinedTodayPct%",
                                    color = if (isToday) Color.White else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (!isToday) Color(0xFF9333EA) else Color.Transparent)
                                    .clickable { selectedMode = "WEEK" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "📊 WEEK",
                                    color = if (!isToday) Color.White else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Right: `(☾ sleep)` button matching Image 1!
                    Box(
                        modifier = Modifier
                            .padding(top = 18.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .clickable { isSleepMode = true }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = "Sleep",
                                tint = Color(0xFFE2E8F0),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "sleep",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Bar Chart (7 days in TODAY mode, W1..W4 in WEEK mode per Requirement 8!)
                    Box(
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0D0621))
                            .border(1.dp, Color(0xFF261448), RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        JointProgressBarChart(
                            allTasks = allTasks,
                            weekTasks = weekTasks,
                            weekRangeKeys = weekRangeKeys,
                            isWeekMonthlyMode = (selectedMode == "WEEK")
                        )
                    }

                    // Right: Individual Done % + Combined Time Breakdown (user1 + user2)
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.Start
                    ) {
                        Column {
                            val displayPct = if (selectedMode == "TODAY") myIndividualTodayPct else combinedWeekPct
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.North,
                                    contentDescription = null,
                                    tint = Color(0xFFA855F7),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "$displayPct%",
                                    color = Color(0xFFA855F7),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(
                                text = if (selectedMode == "TODAY") "Today Done" else "Month Avg ($myIndividualWeekPct% You)",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Column {
                            val totalM = if (selectedMode == "TODAY") totalTodayMinutes else totalWeekMinutes
                            val u1M = if (selectedMode == "TODAY") user1TodayMinutes else user1WeekMinutes
                            val u2M = if (selectedMode == "TODAY") user2TodayMinutes else user2WeekMinutes

                            val timeAnnotated = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)) {
                                    append("${totalM}m")
                                }
                                withStyle(SpanStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)) {
                                    append(" ( ")
                                }
                                withStyle(
                                    SpanStyle(
                                        color = if (isUser1Viewing) Color(0xFFC084FC) else Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isUser1Viewing) FontWeight.Black else FontWeight.Medium
                                    )
                                ) {
                                    append("$u1M")
                                }
                                withStyle(SpanStyle(color = Color.White, fontSize = 13.sp)) { append(" ") }
                                withStyle(
                                    SpanStyle(
                                        color = if (!isUser1Viewing) Color(0xFFC084FC) else Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (!isUser1Viewing) FontWeight.Black else FontWeight.Medium
                                    )
                                ) {
                                    append("+$u2M")
                                }
                                withStyle(SpanStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)) {
                                    append(" )")
                                }
                            }

                            Text(text = timeAnnotated, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "🕒 ", fontSize = 10.sp)
                                Text(
                                    text = "Time",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (isExpanded) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 95.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${jointAccount.user1FixedName} vs ${jointAccount.user2FixedName}",
                            color = Color(0xFFA855F7),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${jointAccount.getMyFixedName(currentUserId)} (You): ${myTodayTasks.sumOf { it.spentMinutes }}m • ${jointAccount.getPartnerFixedName(currentUserId)}: ${partnerTodayTasks.sumOf { it.spentMinutes }}m",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        } else {
            // ── MODE B: SLEEP SCHEDULE GRAPH + SUN/MOON TODAY INPUTS (Image 2) ──
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // Top Row: Back arrow on left (optional quick exit) & TODAY Sun/Moon Time Pill on RIGHT notch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "↓ Tasks",
                        color = Color(0xFFA78BFA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(top = 14.dp, start = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF190C36))
                            .clickable { isSleepMode = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1D0D40))
                                .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Sun (Wake up today)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable { editingClockField = "WAKE_UP" }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WbSunny,
                                        contentDescription = "Wake Up",
                                        tint = Color(0xFFFACC15),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = myWakeText.ifBlank { "--:--" },
                                        color = Color(0xFFFDE047),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                // Moon (Sleep today)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable { editingClockField = "SLEEP" }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NightsStay,
                                        contentDescription = "Sleep",
                                        tint = Color(0xFFE2E8F0),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = mySleepText.ifBlank { "--:--" },
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "TODAY • LAST NIGHT",
                            color = Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Lower Content Row: Left Sleep Curve Chart + Right [week / month] & AVG
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Main Chart Card
                    Box(
                        modifier = Modifier
                            .weight(1.7f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0A0419))
                            .border(1.dp, Color(0xFF2E165C), RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        JointSleepDualLineChartCard(
                            jointAccount = jointAccount,
                            sleepLogs = sleepLogs,
                            sleepType = sleepType,
                            sleepRange = sleepRange,
                            onChangeSleepType = { sleepType = it }
                        )
                    }

                    // Right Control + AVG Column matching Image 2
                    Column(
                        modifier = Modifier
                            .weight(0.68f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // [ week ] / [ month ] toggle box
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF14092B))
                                .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(14.dp))
                                .padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf("WEEK" to "week", "MONTH" to "month").forEach { (key, lbl) ->
                                val active = (sleepRange == key)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) Color(0xFF8B5CF6) else Color(0xFF6B7280).copy(alpha = 0.45f))
                                        .clickable { sleepRange = key },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // AVG Sleep Box matching Image 2 (u1 violet / white divider / u2 pink)
                        val avgTimes = remember(sleepLogs, jointAccount, sleepType) {
                            val u1Vals = sleepLogs.values
                                .filter { it.userId == jointAccount.user1Id }
                                .mapNotNull { JointCrypto.parseClockToDecimalHours(if (sleepType == "WAKE_UP") it.wakeUpTime else it.sleepTime) }
                            val u2Vals = sleepLogs.values
                                .filter { it.userId == jointAccount.user2Id }
                                .mapNotNull { JointCrypto.parseClockToDecimalHours(if (sleepType == "WAKE_UP") it.wakeUpTime else it.sleepTime) }
                            val u1Avg = if (u1Vals.isNotEmpty()) JointCrypto.formatDecimalHoursToClock(u1Vals.average().toFloat()) else "--:--"
                            val u2Avg = if (u2Vals.isNotEmpty()) JointCrypto.formatDecimalHoursToClock(u2Vals.average().toFloat()) else "--:--"
                            u1Avg to u2Avg
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0A0419))
                                .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("AVG", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(avgTimes.first, color = Color(0xFF8B5CF6), fontSize = 14.sp, fontWeight = FontWeight.Black)
                                Box(modifier = Modifier.fillMaxWidth().height(1.5.dp).background(Color.White))
                                Text(avgTimes.second, color = Color(0xFFEC4899), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Today's Wake Up / Yesterday's Sleep Time Entry Dialog ──
    if (editingClockField != null) {
        val isWake = (editingClockField == "WAKE_UP")
        // Sleep defaults to Yesterday (last night) since you log sleep time the morning after (Req 1)
        var sleepTargetDay by remember(editingClockField) { mutableStateOf("YESTERDAY") }
        var clockInput by remember(editingClockField, sleepTargetDay) {
            mutableStateOf(
                when {
                    isWake -> myWakeText
                    sleepTargetDay == "YESTERDAY" -> myYesterdaySleepText
                    else -> myTodaySleepText
                }
            )
        }
        val presets = if (isWake) {
            listOf("5:30", "6:00", "6:30", "7:00", "7:30", "8:00", "8:30", "9:00")
        } else {
            listOf("8:30", "9:00", "9:30", "10:00", "10:30", "11:00", "11:30", "12:00")
        }

        Dialog(onDismissRequest = { editingClockField = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = when {
                            isWake -> "Today's Wake Up Time (5–10)"
                            sleepTargetDay == "YESTERDAY" -> "Yesterday's Sleep Time (8–12)"
                            else -> "Today's Sleep Time (8–12)"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (!isWake) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF14082E))
                                .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("YESTERDAY" to "Yesterday Sleep", "TODAY" to "Today Sleep").forEach { (key, lbl) ->
                                val active = (sleepTargetDay == key)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) Color(0xFF7C3AED) else Color.Transparent)
                                        .clickable { sleepTargetDay = key }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (active) Color.White else Color(0xFF94A3B8),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = clockInput,
                            onValueChange = { clockInput = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (clockInput.isEmpty()) Text(if (isWake) "e.g. 7:12" else "e.g. 10:30", color = Color(0xFF64748B), fontSize = 14.sp)
                                inner()
                            }
                        )
                    }

                    // Quick Time Presets Grid
                    presets.chunked(4).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { preset ->
                                val isSel = (clockInput == preset)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) Color(0xFF8B5CF6) else Color(0xFF180A36))
                                        .border(1.dp, if (isSel) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                        .clickable { clockInput = preset },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(preset, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editingClockField = null }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                if (isWake) {
                                    val nextWake = clockInput.trim()
                                    onSaveSleepLog(todayKey, nextWake, myTodaySleepText)
                                } else {
                                    val targetDateKey = if (sleepTargetDay == "YESTERDAY") yesterdayKey else todayKey
                                    val existingWake = if (sleepTargetDay == "YESTERDAY") {
                                        myYesterdayLog?.wakeUpTime.orEmpty()
                                    } else {
                                        myWakeText
                                    }
                                    onSaveSleepLog(targetDateKey, existingWake, clockInput.trim())
                                }
                                editingClockField = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                        ) {
                            Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Progress Drawer Left Bar Chart:
 * - TODAY mode -> 7 days (M T W T F S S)
 * - WEEK mode -> 4 weeks of current month (W1, W2, W3, W4) per Requirement 8!
 */
@Composable
private fun JointProgressBarChart(
    allTasks: List<JointTask>,
    weekTasks: List<JointTask>,
    weekRangeKeys: List<String>,
    isWeekMonthlyMode: Boolean
) {
    val todayKey = remember { JointCrypto.todayDateKey() }

    val barsData: List<Triple<String, Int, Boolean>> = remember(allTasks, weekTasks, weekRangeKeys, isWeekMonthlyMode) {
        if (!isWeekMonthlyMode) {
            val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
            weekRangeKeys.mapIndexed { idx, key ->
                val dayList = weekTasks.filter { it.dateKey == key }
                val pct = if (dayList.isNotEmpty()) (dayList.sumOf { it.progressPct } / dayList.size).coerceIn(0, 100) else 0
                Triple(dayLetters.getOrElse(idx) { "" }, pct, key == todayKey)
            }
        } else {
            val now = Calendar.getInstance()
            val curMonthPrefix = SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(now.time)
            val curDayOfMonth = now.get(Calendar.DAY_OF_MONTH)
            val currentWeekIdx = ((curDayOfMonth - 1) / 7).coerceIn(0, 3)

            (0..3).map { wIdx ->
                val startDay = wIdx * 7 + 1
                val endDay = if (wIdx == 3) 31 else (wIdx + 1) * 7
                val wTasks = allTasks.filter { t ->
                    if (!t.dateKey.startsWith(curMonthPrefix)) false
                    else {
                        val dayPart = t.dateKey.substringAfterLast("-").toIntOrNull() ?: 0
                        dayPart in startDay..endDay
                    }
                }
                val pct = if (wTasks.isNotEmpty()) (wTasks.sumOf { it.progressPct } / wTasks.size).coerceIn(0, 100) else 0
                Triple("W${wIdx + 1}", pct, wIdx == currentWeekIdx)
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val count = barsData.size.coerceAtLeast(1)
            val chartW = size.width
            val chartH = size.height - 18.dp.toPx()
            val barWidth = (chartW / count) * 0.46f

            barsData.forEachIndexed { idx, (_, pct, isCurrent) ->
                val x = (chartW / count) * idx + (chartW / count - barWidth) / 2f
                val barHeight = (chartH * (pct / 100f)).coerceAtLeast(if (pct > 0) 6.dp.toPx() else 0f)

                drawRoundRect(
                    color = Color(0xFF1A0F38).copy(alpha = 0.5f),
                    topLeft = Offset(x, 4.dp.toPx()),
                    size = Size(barWidth, chartH - 4.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )

                if (barHeight > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (isCurrent) listOf(Color(0xFFC084FC), Color(0xFF9333EA))
                            else listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))
                        ),
                        topLeft = Offset(x, chartH - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = 6.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf("100", "75", "50", "25", "0").forEach { label ->
                Text(label, color = Color(0xFF94A3B8), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 22.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            barsData.forEach { (label, _, isCurrent) ->
                Text(
                    text = label,
                    color = if (isCurrent) Color(0xFFC084FC) else Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Dual-Line Glowing Sleep Schedule Chart (Image 2):
 * - `[ wake up ]` | `[ sleep ]` toggle at top right
 * - Y-axis: `10, 9, 8, 7, 6, 5` for wake up; `12, 11, 10, 9, 8` for sleep
 * - X-axis: `S M T W T F S` for `WEEK`, or `W1 W2 W3 W4` for `MONTH`
 * - Legend: `● V` (Violet) vs `● B V` (Pink)
 */
@Composable
private fun JointSleepDualLineChartCard(
    jointAccount: JointAccount,
    sleepLogs: Map<String, JointSleepLog>,
    sleepType: String,
    sleepRange: String,
    onChangeSleepType: (String) -> Unit
) {
    val isWake = (sleepType == "WAKE_UP")
    val minHour = if (isWake) 5f else 8f
    val maxHour = if (isWake) 10f else 12f
    val yLabels = if (isWake) listOf("10", "9", "8", "7", "6", "5") else listOf("12", "11", "10", "9", "8")

    // Compute series points per slot for User 1 & User 2
    val seriesData: Triple<List<String>, List<Float?>, List<Float?>> = remember(
        sleepLogs, jointAccount, sleepType, sleepRange
    ) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
        val now = Calendar.getInstance()
        if (sleepRange == "WEEK") {
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.SUNDAY
                set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
            }
            val labels = listOf("S", "M", "T", "W", "T", "F", "S")
            val keys = (0..6).map { i ->
                val c = Calendar.getInstance().apply {
                    timeInMillis = cal.timeInMillis
                    add(Calendar.DAY_OF_YEAR, i)
                }
                fmt.format(c.time)
            }
            val u1Pts = keys.map { dk ->
                val raw = sleepLogs["${dk}__${jointAccount.user1Id}"]?.let {
                    if (isWake) it.wakeUpTime else it.sleepTime
                }.orEmpty()
                JointCrypto.parseClockToDecimalHours(raw)?.coerceIn(minHour, maxHour)
            }
            val u2Pts = keys.map { dk ->
                val raw = sleepLogs["${dk}__${jointAccount.user2Id}"]?.let {
                    if (isWake) it.wakeUpTime else it.sleepTime
                }.orEmpty()
                JointCrypto.parseClockToDecimalHours(raw)?.coerceIn(minHour, maxHour)
            }
            Triple(labels, u1Pts, u2Pts)
        } else {
            val curMonthPrefix = SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(now.time)
            val labels = listOf("W1", "W2", "W3", "W4")
            fun weekAvgForUser(userId: String, weekIdx: Int): Float? {
                val startD = weekIdx * 7 + 1
                val endD = if (weekIdx == 3) 31 else (weekIdx + 1) * 7
                val vals = sleepLogs.values.filter { log ->
                    log.userId == userId && log.dateKey.startsWith(curMonthPrefix) &&
                        (log.dateKey.substringAfterLast("-").toIntOrNull() ?: 0) in startD..endD
                }.mapNotNull { JointCrypto.parseClockToDecimalHours(if (isWake) it.wakeUpTime else it.sleepTime) }
                return if (vals.isEmpty()) null else vals.average().toFloat().coerceIn(minHour, maxHour)
            }
            val u1Pts = (0..3).map { weekAvgForUser(jointAccount.user1Id, it) }
            val u2Pts = (0..3).map { weekAvgForUser(jointAccount.user2Id, it) }
            Triple(labels, u1Pts, u2Pts)
        }
    }

    val (xLabels, u1Points, u2Points) = seriesData

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        // Header Row: Sleep Schedule + [ wake up | sleep ] toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sleep Schedule", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text(
                    text = if (sleepRange == "WEEK") "Your times this week" else "Your times this month",
                    color = Color(0xFF94A3B8),
                    fontSize = 8.5.sp
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A0D38))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("WAKE_UP" to "wake up", "SLEEP" to "sleep").forEach { (key, lbl) ->
                    val sel = (sleepType == key)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color(0xFF7C3AED) else Color.Transparent)
                            .clickable { onChangeSleepType(key) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = lbl,
                            color = if (sel) Color.White else Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Chart Area with Y labels + 2-Line Smooth Canvas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 6.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                yLabels.forEach { y ->
                    Text(y, color = Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val w = size.width
                    val h = size.height
                    val slots = xLabels.size.coerceAtLeast(2)

                    // Subtle horizontal grid lines
                    yLabels.indices.forEach { i ->
                        val gy = (h / (yLabels.size - 1).coerceAtLeast(1)) * i
                        drawLine(
                            color = Color(0xFF4C1D95).copy(alpha = 0.25f),
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    fun drawSmoothSeries(pts: List<Float?>, lineColor: Color) {
                        val valid = pts.mapIndexedNotNull { idx, v ->
                            if (v == null) null
                            else {
                                val x = (w / (slots - 1).coerceAtLeast(1)) * idx
                                val norm = ((v - minHour) / (maxHour - minHour)).coerceIn(0f, 1f)
                                val y = h - norm * h
                                Offset(x, y)
                            }
                        }
                        if (valid.size >= 2) {
                            val path = Path().apply {
                                moveTo(valid.first().x, valid.first().y)
                                for (i in 1 until valid.size) {
                                    val prev = valid[i - 1]
                                    val curr = valid[i]
                                    val midX = (prev.x + curr.x) / 2f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = lineColor.copy(alpha = 0.28f),
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        valid.forEach { pt ->
                            drawCircle(color = lineColor.copy(alpha = 0.35f), radius = 5.dp.toPx(), center = pt)
                            drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = pt)
                        }
                    }

                    drawSmoothSeries(u1Points, Color(0xFF8B5CF6))
                    drawSmoothSeries(u2Points, Color(0xFFEC4899))
                }

                // X-Axis Labels (S M T W T F S or W1 W2 W3 W4)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    xLabels.forEach { lbl ->
                        Text(lbl, color = Color(0xFFCBD5E1), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Bottom Legend: ● V   ● B V
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF8B5CF6)))
                Text(jointAccount.user1FixedName, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEC4899)))
                Text(jointAccount.user2FixedName, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
