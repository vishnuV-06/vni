package com.vni.app.ui.home.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vni.app.data.model.LearnItem
import com.vni.app.data.model.RepeatItem
import com.vni.app.data.model.RepeatSubItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Daily Repeat Checklist View (Requirement 4):
 * - Replaces "discipline" for Main Account as "repeat".
 * - Items can be 1-layer (double-tap directly to tick/complete for today) or 2-layer (tap to open sub-headings that can be marked individually).
 * - Tracks completions per day ("yyyy-MM-dd") and feeds Calendar completed/total breakdown.
 */
@Composable
fun RepeatChecklistSectionView(
    repeatItems: List<RepeatItem>,
    selectedParentId: Long?,
    onSelectParent: (Long?) -> Unit,
    onToggleRepeatToday: (Long) -> Unit,
    onUpdateRepeatName: (Long, String) -> Unit,
    onDeleteRepeat: (Long) -> Unit,
    onToggleSubToday: (Long, Long) -> Unit,
    onUpdateSubTitle: (Long, Long, String) -> Unit,
    onDeleteSub: (Long, Long) -> Unit
) {
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) }
    val selectedParent = remember(repeatItems, selectedParentId) {
        repeatItems.firstOrNull { it.id == selectedParentId }
    }

    var actionItem by remember { mutableStateOf<Any?>(null) } // RepeatItem or RepeatSubItem
    var editTarget by remember { mutableStateOf<Any?>(null) }
    var editText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedParent != null) {
            // Layer 2 Sub-Headings inside a 2-layer Repeat Item
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E0E3E))
                        .border(1.dp, Color(0xFF7C3AED), CircleShape)
                        .clickable { onSelectParent(null) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = selectedParent.name,
                    color = Color(0xFFC084FC),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
            }

            if (selectedParent.subItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No sub-headings yet.\nTap + New below to add one.",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    items(selectedParent.subItems, key = { it.id }) { sub ->
                        val currentSub by rememberUpdatedState(sub)
                        val isDone = todayKey in sub.completedDates
                        RepeatRowCard(
                            title = sub.title,
                            isFolder = false,
                            isCompleted = isDone,
                            subtitle = if (isDone) "Completed today" else "Double tap or tap check",
                            onSingleTap = { onToggleSubToday(selectedParent.id, currentSub.id) },
                            onDoubleTap = { onToggleSubToday(selectedParent.id, currentSub.id) },
                            onLongPress = { actionItem = currentSub }
                        )
                    }
                }
            }
        } else {
            // Root Repeat List
            if (repeatItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No repeat habits yet.\nTap + New below and choose 1 Layer or 2 Layer.",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    items(repeatItems, key = { it.id }) { item ->
                        val currentItem by rememberUpdatedState(item)
                        val isDone = !item.isTwoLayer && (todayKey in item.completedDates)
                        val doneSubs = item.subItems.count { todayKey in it.completedDates }
                        val allSubsDone = item.isTwoLayer && item.subItems.isNotEmpty() && doneSubs == item.subItems.size
                        RepeatRowCard(
                            title = item.name,
                            isFolder = item.isTwoLayer,
                            isCompleted = isDone || allSubsDone,
                            subtitle = if (item.isTwoLayer) {
                                "2 Layer • $doneSubs/${item.subItems.size} ticked today"
                            } else {
                                if (isDone) "Completed today" else "Double tap to tick today"
                            },
                            onSingleTap = {
                                if (currentItem.isTwoLayer) {
                                    onSelectParent(currentItem.id)
                                }
                            },
                            onDoubleTap = {
                                if (!currentItem.isTwoLayer) {
                                    onToggleRepeatToday(currentItem.id)
                                } else {
                                    onSelectParent(currentItem.id)
                                }
                            },
                            onLongPress = { actionItem = currentItem }
                        )
                    }
                }
            }
        }
    }

    actionItem?.let { target ->
        val label = when (target) {
            is RepeatItem -> target.name
            is RepeatSubItem -> target.title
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
                            is RepeatSubItem -> selectedParent?.let { onDeleteSub(it.id, target.id) }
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
                            is RepeatSubItem -> selectedParent?.let { onUpdateSubTitle(it.id, target.id, clean) }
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
private fun RepeatRowCard(
    title: String,
    isFolder: Boolean,
    isCompleted: Boolean,
    subtitle: String,
    onSingleTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val curSingle by rememberUpdatedState(onSingleTap)
    val curDouble by rememberUpdatedState(onDoubleTap)
    val curLong by rememberUpdatedState(onLongPress)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCompleted) Brush.horizontalGradient(listOf(Color(0xFF2D115B), Color(0xFF4C1D95)))
                else Brush.horizontalGradient(listOf(Color(0xFF14082D), Color(0xFF0E0521)))
            )
            .border(
                width = if (isCompleted) 1.6.dp else 1.2.dp,
                color = if (isCompleted) Color(0xFFE879F9) else Color(0xFF7C3AED),
                shape = RoundedCornerShape(16.dp)
            )
            .pointerInput(title, isFolder) {
                detectTapGestures(
                    onTap = { curSingle() },
                    onDoubleTap = { curDouble() },
                    onLongPress = { curLong() }
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color(0xFFCBD5E1),
                        modifier = Modifier.size(18.dp)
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

        if (sectionItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No headings in $selectedSection.\nTap + New below to add one.",
                    color = Color(0xFF94A3B8),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                items(sectionItems, key = { it.id }) { item ->
                    val currentItem by rememberUpdatedState(item)
                    val done = item.isCompleted
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (done) SolidColor(Color(0xFF1F2937))
                                else Brush.horizontalGradient(listOf(Color(0xFF1B0A3B), Color(0xFF12062B)))
                            )
                            .border(
                                width = 1.3.dp,
                                color = if (done) Color(0xFF4B5563) else Color(0xFFA855F7),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .then(
                                if (!done) Modifier.shadow(6.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
                                else Modifier
                            )
                            .pointerInput(item.id) {
                                detectTapGestures(
                                    onDoubleTap = { onToggleCompleted(currentItem.id) },
                                    onLongPress = { actionLearnTarget = currentItem }
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.title,
                                color = if (done) Color(0xFF9CA3AF) else Color.White,
                                fontSize = 15.sp,
                                fontWeight = if (done) FontWeight.Normal else FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            if (done) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Done",
                                    tint = Color(0xFF9CA3AF),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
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
