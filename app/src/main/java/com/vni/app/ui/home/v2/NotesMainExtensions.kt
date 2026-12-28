package com.vni.app.ui.home.v2

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vni.app.data.model.LearnItem
import com.vni.app.data.model.LinkItem
import com.vni.app.data.model.RepeatItem
import com.vni.app.data.model.RepeatSubItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Daily Repeat Checklist View (Requirements 4 & 13):
 * - 1-layer items: double-tap to tick/complete for today.
 * - 2-layer items: clicking heading smoothly expands an inline box directly below it containing
 *   its sub-items (exceeding its normal height based on elements inside), and clicking again collapses it back.
 * - Always freely scrollable even with sparse/empty content.
 */
@Composable
fun RepeatChecklistSectionView(
    repeatItems: List<RepeatItem>,
    selectedParentId: Long?,
    onSelectParent: (Long?) -> Unit,
    onToggleRepeatToday: (Long) -> Unit,
    onUpdateRepeatName: (Long, String) -> Unit,
    onDeleteRepeat: (Long) -> Unit,
    onAddSubItem: (Long, String) -> Unit = { _, _ -> },
    onToggleSubToday: (Long, Long) -> Unit,
    onUpdateSubTitle: (Long, Long, String) -> Unit,
    onDeleteSub: (Long, Long) -> Unit
) {
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) }

    var actionItem by remember { mutableStateOf<Any?>(null) } // RepeatItem or Pair<Long, RepeatSubItem>
    var editTarget by remember { mutableStateOf<Any?>(null) }
    var editText by remember { mutableStateOf("") }
    var addingSubForParentId by remember { mutableStateOf<Long?>(null) }
    var inlineSubInput by remember { mutableStateOf("") }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
        if (repeatItems.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(minFiller),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No repeat habits yet.\nTap + New below and choose 1 Layer or 2 Layer.",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                item { Spacer(Modifier.height(maxHeight * 0.45f)) }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(repeatItems, key = { it.id }) { item ->
                    val currentItem by rememberUpdatedState(item)
                    val isDone = !item.isTwoLayer && (todayKey in item.completedDates)
                    val doneSubs = item.subItems.count { todayKey in it.completedDates }
                    val allSubsDone = item.isTwoLayer && item.subItems.isNotEmpty() && doneSubs == item.subItems.size
                    val isExpanded = item.isTwoLayer && (selectedParentId == item.id)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isDone || allSubsDone) Brush.verticalGradient(listOf(Color(0xFF2D115B), Color(0xFF3E187A)))
                                else Brush.verticalGradient(listOf(Color(0xFF14082D), Color(0xFF0E0521)))
                            )
                            .border(
                                width = if (isExpanded || isDone || allSubsDone) 1.6.dp else 1.2.dp,
                                color = if (isExpanded || isDone || allSubsDone) Color(0xFFE879F9) else Color(0xFF7C3AED),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f)
                            )
                    ) {
                        RepeatRowHeaderContent(
                            title = item.name,
                            isFolder = item.isTwoLayer,
                            isExpanded = isExpanded,
                            isCompleted = isDone || allSubsDone,
                            subtitle = if (item.isTwoLayer) {
                                "2 Layer • $doneSubs/${item.subItems.size} ticked today"
                            } else {
                                if (isDone) "Completed today" else "Double tap to tick today"
                            },
                            onSingleTap = {
                                if (currentItem.isTwoLayer) {
                                    onSelectParent(if (selectedParentId == currentItem.id) null else currentItem.id)
                                    addingSubForParentId = null
                                }
                            },
                            onDoubleTap = {
                                if (!currentItem.isTwoLayer) {
                                    onToggleRepeatToday(currentItem.id)
                                } else {
                                    onSelectParent(if (selectedParentId == currentItem.id) null else currentItem.id)
                                    addingSubForParentId = null
                                }
                            },
                            onLongPress = { actionItem = currentItem }
                        )

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(animationSpec = tween(240)) + fadeIn(),
                            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color(0xFF7C3AED).copy(alpha = 0.45f))
                                )

                                if (item.subItems.isEmpty()) {
                                    Text(
                                        text = "No sub-headings yet. Tap + Add below.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                                    )
                                } else {
                                    item.subItems.forEach { sub ->
                                        val curSub by rememberUpdatedState(sub)
                                        val subDone = todayKey in sub.completedDates
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (subDone) Color(0xFF3B176E) else Color(0xFF0A0418))
                                                .border(
                                                    1.dp,
                                                    if (subDone) Color(0xFFE879F9) else Color(0xFF5B21B6),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .pointerInput(item.id, sub.id) {
                                                    detectTapGestures(
                                                        onTap = { onToggleSubToday(currentItem.id, curSub.id) },
                                                        onDoubleTap = { onToggleSubToday(currentItem.id, curSub.id) },
                                                        onLongPress = { actionItem = currentItem.id to curSub }
                                                    )
                                                }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = sub.title,
                                                color = if (subDone) Color(0xFFF5D0FE) else Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(if (subDone) Color(0xFFA855F7) else Color(0xFF1F103F))
                                                    .border(1.dp, if (subDone) Color.White else Color(0xFF6B21A8), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (subDone) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Checked",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (addingSubForParentId == item.id) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF0A0418))
                                            .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BasicTextField(
                                            value = inlineSubInput,
                                            onValueChange = { inlineSubInput = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                                            modifier = Modifier.weight(1f),
                                            decorationBox = { inner ->
                                                if (inlineSubInput.isEmpty()) Text("Sub-item name...", color = Color(0xFF64748B), fontSize = 13.sp)
                                                inner()
                                            }
                                        )
                                        Text(
                                            text = "Add",
                                            color = Color(0xFFE879F9),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    val clean = inlineSubInput.trim()
                                                    if (clean.isNotEmpty()) {
                                                        onAddSubItem(currentItem.id, clean)
                                                    }
                                                    inlineSubInput = ""
                                                    addingSubForParentId = null
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF1E0E3E))
                                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(10.dp))
                                            .clickable {
                                                inlineSubInput = ""
                                                addingSubForParentId = item.id
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "+ Add sub-item",
                                            color = Color(0xFFC084FC),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    val spacerH = if (repeatItems.size <= 5) minFiller * 0.78f else 90.dp
                    Spacer(Modifier.height(spacerH))
                }
            }
        }
    }

    actionItem?.let { target ->
        val label = when (target) {
            is RepeatItem -> target.name
            is Pair<*, *> -> (target.second as? RepeatSubItem)?.title ?: ""
            else -> ""
        }
        AlertDialog(
            onDismissRequest = { actionItem = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Manage \"$label\"", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Edit or delete this repeat item.", color = Color(0xFFCBD5E1), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    editTarget = target
                    editText = label
                    actionItem = null
                }) {
                    Text("Edit", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        when (target) {
                            is RepeatItem -> {
                                onDeleteRepeat(target.id)
                                if (selectedParentId == target.id) onSelectParent(null)
                            }
                            is Pair<*, *> -> {
                                val pid = target.first as? Long
                                val sub = target.second as? RepeatSubItem
                                if (pid != null && sub != null) onDeleteSub(pid, sub.id)
                            }
                        }
                        actionItem = null
                    }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { actionItem = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }

    editTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { editTarget = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Rename Repeat Item", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0418))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    BasicTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = editText.trim()
                    if (clean.isNotEmpty()) {
                        when (target) {
                            is RepeatItem -> onUpdateRepeatName(target.id, clean)
                            is Pair<*, *> -> {
                                val pid = target.first as? Long
                                val sub = target.second as? RepeatSubItem
                                if (pid != null && sub != null) onUpdateSubTitle(pid, sub.id, clean)
                            }
                        }
                    }
                    editTarget = null
                }) {
                    Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
private fun RepeatRowHeaderContent(
    title: String,
    isFolder: Boolean,
    isExpanded: Boolean,
    isCompleted: Boolean,
    subtitle: String,
    onSingleTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val curSingle by rememberUpdatedState(onSingleTap)
    val curDouble by rememberUpdatedState(onDoubleTap)
    val curLong by rememberUpdatedState(onLongPress)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(title, isFolder) {
                detectTapGestures(
                    onTap = { curSingle() },
                    onDoubleTap = { curDouble() },
                    onLongPress = { curLong() }
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = if (isCompleted) Color(0xFFF0ABFC) else Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (isFolder) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = "2 Layer",
                    tint = Color(0xFFC084FC),
                    modifier = Modifier.size(18.dp)
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = if (isExpanded) Color(0xFFE879F9) else Color(0xFFCBD5E1),
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (isCompleted) Color(0xFFA855F7) else Color(0xFF1F103F))
                    .border(1.2.dp, if (isCompleted) Color.White else Color(0xFF6B21A8), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Checked",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Learn Section beside Check in Notes (Requirement 7):
 * - Sections: PRIMARY, SECONDARY, NORMAL + user can add new or delete sections.
 * - Inside each section: add headings; double-clicking any heading turns it grey and moves it to the bottom.
 */
@Composable
fun LearnSectionView(
    learnSections: List<String>,
    selectedSection: String,
    learnItems: List<LearnItem>,
    onSelectSection: (String) -> Unit,
    onAddSection: (String) -> Unit,
    onDeleteSection: (String) -> Unit,
    onToggleCompleted: (Long) -> Unit,
    onUpdateItemTitle: (Long, String) -> Unit,
    onDeleteItem: (Long) -> Unit
) {
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var newSectionText by remember { mutableStateOf("") }
    var sectionToDelete by remember { mutableStateOf<String?>(null) }

    var actionLearnTarget by remember { mutableStateOf<LearnItem?>(null) }
    var editLearnTarget by remember { mutableStateOf<LearnItem?>(null) }
    var editLearnTitle by remember { mutableStateOf("") }

    val sectionItems = remember(learnItems, selectedSection) {
        val matching = learnItems.filter { it.section.equals(selectedSection, ignoreCase = true) }
        // Active headings first, completed (grey) headings at the bottom (Requirement 7)
        matching.filter { !it.isCompleted } + matching.filter { it.isCompleted }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Horizontal Sections Strip: PRIMARY | SECONDARY | NORMAL | ... | [+]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            learnSections.forEach { sec ->
                val isSel = sec.equals(selectedSection, ignoreCase = true)
                val curSec by rememberUpdatedState(sec)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSel) Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFA855F7)))
                            else SolidColor(Color(0xFF14082D))
                        )
                        .border(
                            1.dp,
                            if (isSel) Color(0xFFE879F9) else Color(0xFF4C1D95),
                            RoundedCornerShape(12.dp)
                        )
                        .pointerInput(sec) {
                            detectTapGestures(
                                onTap = { onSelectSection(curSec) },
                                onLongPress = { sectionToDelete = curSec }
                            )
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sec.uppercase(),
                        color = if (isSel) Color.White else Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold
                    )
                }
            }

            // [ + ] Add custom Learn section
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E0E3E))
                    .border(1.2.dp, Color(0xFFA855F7), CircleShape)
                    .clickable {
                        newSectionText = ""
                        showAddSectionDialog = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Section",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
            if (sectionItems.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(minFiller),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No headings in $selectedSection.\nTap + New below to add one.",
                                color = Color(0xFF94A3B8),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    item { Spacer(Modifier.height(maxHeight * 0.45f)) }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(sectionItems, key = { it.id }) { item ->
                        val currentItem by rememberUpdatedState(item)
                        val done = item.isCompleted
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (done) SolidColor(Color(0xFF1F2937))
                                    else Brush.verticalGradient(listOf(Color(0xFF220E49), Color(0xFF14072C)))
                                )
                                .border(
                                    width = 1.6.dp,
                                    color = if (done) Color(0xFF4B5563) else Color(0xFFA855F7),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .then(
                                    if (!done) Modifier.shadow(10.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
                                    else Modifier
                                )
                                .pointerInput(item.id) {
                                    detectTapGestures(
                                        onDoubleTap = { onToggleCompleted(currentItem.id) },
                                        onLongPress = { actionLearnTarget = currentItem }
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    color = if (done) Color(0xFF9CA3AF) else Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = if (done) FontWeight.Medium else FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (done) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Done",
                                        tint = Color(0xFF9CA3AF),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val rowCount = (sectionItems.size + 1) / 2
                        val fillerH = if (rowCount <= 5) minFiller * 0.85f else 110.dp
                        Spacer(Modifier.height(fillerH))
                    }
                }
            }
        }
    }

    if (showAddSectionDialog) {
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            containerColor = Color(0xFF14082D),
            title = { Text("Add Learn Section", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0418))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    BasicTextField(
                        value = newSectionText,
                        onValueChange = { newSectionText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (newSectionText.isEmpty()) Text("Section name...", color = Color(0xFF64748B), fontSize = 13.5.sp)
                            inner()
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newSectionText.trim().uppercase()
                    if (clean.isNotEmpty()) {
                        onAddSection(clean)
                        onSelectSection(clean)
                    }
                    showAddSectionDialog = false
                }) {
                    Text("Add", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSectionDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    sectionToDelete?.let { sec ->
        AlertDialog(
            onDismissRequest = { sectionToDelete = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Delete Section \"$sec\"?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("This deletes \"$sec\" and all headings inside it.", color = Color(0xFFCBD5E1), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSection(sec)
                    sectionToDelete = null
                }) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { sectionToDelete = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    actionLearnTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { actionLearnTarget = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Manage \"${target.title}\"", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Double-click card anytime to mark completed/grey.", color = Color(0xFFCBD5E1), fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    editLearnTarget = target
                    editLearnTitle = target.title
                    actionLearnTarget = null
                }) {
                    Text("Edit", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteItem(target.id)
                        actionLearnTarget = null
                    }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { actionLearnTarget = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }

    editLearnTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { editLearnTarget = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Edit Heading", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0418))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    BasicTextField(
                        value = editLearnTitle,
                        onValueChange = { editLearnTitle = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = editLearnTitle.trim()
                    if (clean.isNotEmpty()) onUpdateItemTitle(target.id, clean)
                    editLearnTarget = null
                }) {
                    Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editLearnTarget = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

/**
 * Links Section beside Learn in Notes (Requirements 10 & 13):
 * - Same section strip as Learn: PRIMARY, SECONDARY, NORMAL + custom sections ([+] to add, 1s hold to delete).
 * - Paste or add links inside each section; tapping a link opens it externally (YouTube/browser/app).
 * - Long-press 1s to Edit (title + URL) or Delete.
 * - Freely scrollable even when items do not fill the viewport.
 */
@Composable
fun LinksSectionView(
    linkSections: List<String>,
    selectedSection: String,
    linkItems: List<LinkItem>,
    onSelectSection: (String) -> Unit,
    onAddSection: (String) -> Unit,
    onDeleteSection: (String) -> Unit,
    onUpdateLink: (id: Long, newTitle: String, newUrl: String) -> Unit,
    onDeleteLink: (Long) -> Unit
) {
    val context = LocalContext.current
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var newSectionText by remember { mutableStateOf("") }
    var sectionToDelete by remember { mutableStateOf<String?>(null) }

    var actionLinkTarget by remember { mutableStateOf<LinkItem?>(null) }
    var editLinkTarget by remember { mutableStateOf<LinkItem?>(null) }
    var editTitleInput by remember { mutableStateOf("") }
    var editUrlInput by remember { mutableStateOf("") }

    val sectionLinks = remember(linkItems, selectedSection) {
        linkItems.filter { it.section.equals(selectedSection, ignoreCase = true) }
    }

    fun openExternalUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return
        val normalized = if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.contains("://")
        ) "https://$trimmed" else trimmed
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            linkSections.forEach { sec ->
                val isSel = sec.equals(selectedSection, ignoreCase = true)
                val curSec by rememberUpdatedState(sec)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSel) Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFA855F7)))
                            else SolidColor(Color(0xFF14082D))
                        )
                        .border(
                            1.dp,
                            if (isSel) Color(0xFFE879F9) else Color(0xFF4C1D95),
                            RoundedCornerShape(12.dp)
                        )
                        .pointerInput(sec) {
                            detectTapGestures(
                                onTap = { onSelectSection(curSec) },
                                onLongPress = { sectionToDelete = curSec }
                            )
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sec.uppercase(),
                        color = if (isSel) Color.White else Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E0E3E))
                    .border(1.2.dp, Color(0xFFA855F7), CircleShape)
                    .clickable {
                        newSectionText = ""
                        showAddSectionDialog = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Section",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
            if (sectionLinks.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(minFiller),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No links in $selectedSection.\nTap + New below to paste a link.",
                                color = Color(0xFF94A3B8),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    item { Spacer(Modifier.height(maxHeight * 0.45f)) }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(sectionLinks, key = { it.id }) { link ->
                        val curLink by rememberUpdatedState(link)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF1B0A3B), Color(0xFF12062B))))
                                .border(1.3.dp, Color(0xFFA855F7), RoundedCornerShape(16.dp))
                                .shadow(6.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
                                .pointerInput(link.id) {
                                    detectTapGestures(
                                        onTap = { openExternalUrl(curLink.url) },
                                        onLongPress = { actionLinkTarget = curLink }
                                    )
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = link.title.ifBlank { link.url },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = link.url,
                                        color = Color(0xFFC084FC),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = "Open link",
                                    tint = Color(0xFFE879F9),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    item {
                        val fillerH = if (sectionLinks.size <= 5) minFiller * 0.8f else 90.dp
                        Spacer(Modifier.height(fillerH))
                    }
                }
            }
        }
    }

    if (showAddSectionDialog) {
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            containerColor = Color(0xFF14082D),
            title = { Text("Add Links Section", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0418))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    BasicTextField(
                        value = newSectionText,
                        onValueChange = { newSectionText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (newSectionText.isEmpty()) Text("Section name...", color = Color(0xFF64748B), fontSize = 13.5.sp)
                            inner()
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newSectionText.trim().uppercase()
                    if (clean.isNotEmpty()) {
                        onAddSection(clean)
                        onSelectSection(clean)
                    }
                    showAddSectionDialog = false
                }) {
                    Text("Add", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSectionDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    sectionToDelete?.let { sec ->
        AlertDialog(
            onDismissRequest = { sectionToDelete = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Delete Section \"$sec\"?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("This deletes \"$sec\" and all links inside it.", color = Color(0xFFCBD5E1), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSection(sec)
                    sectionToDelete = null
                }) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { sectionToDelete = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    actionLinkTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { actionLinkTarget = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Manage Link", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text(target.title.ifBlank { target.url }, color = Color(0xFFCBD5E1), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    editLinkTarget = target
                    editTitleInput = target.title
                    editUrlInput = target.url
                    actionLinkTarget = null
                }) {
                    Text("Edit", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteLink(target.id)
                        actionLinkTarget = null
                    }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { actionLinkTarget = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }

    editLinkTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { editLinkTarget = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Edit Link", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A0418))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        BasicTextField(
                            value = editTitleInput,
                            onValueChange = { editTitleInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (editTitleInput.isEmpty()) Text("Title / Label", color = Color(0xFF64748B), fontSize = 13.5.sp)
                                inner()
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A0418))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        BasicTextField(
                            value = editUrlInput,
                            onValueChange = { editUrlInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color(0xFFC084FC), fontSize = 13.5.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (editUrlInput.isEmpty()) Text("https://...", color = Color(0xFF64748B), fontSize = 13.5.sp)
                                inner()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanUrl = editUrlInput.trim()
                    if (cleanUrl.isNotEmpty()) {
                        onUpdateLink(target.id, editTitleInput.trim().ifBlank { cleanUrl }, cleanUrl)
                    }
                    editLinkTarget = null
                }) {
                    Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editLinkTarget = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
