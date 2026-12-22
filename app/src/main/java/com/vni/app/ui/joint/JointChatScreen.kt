package com.vni.app.ui.joint

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vni.app.data.model.MotiveHeading
import com.vni.app.ui.security.PatternUnlockDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Joint 2-Person Real-Time Chat Screen matching Images 4 & 5:
 * - Level 1: Categories Grid with unread magenta dots on any category having unread partner messages.
 * - Level 2: Topics inside selected category with unread magenta dots.
 * - Level 3: Live perspective conversation where YOUR messages align RIGHT and PARTNER messages align LEFT.
 *   Opening Level 3 marks partner messages as read so the unread dot & Notice badge count disappear.
 */
@Composable
fun JointChatOverlayScreen(
    session: AuthSession,
    jointAccount: JointAccount,
    chatCategories: List<JointChatCategory>,
    motiveHeadings: List<MotiveHeading>,
    notificationsEnabled: Boolean,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenSettings: () -> Unit,
    onRegisterBackStep: ((() -> Unit)?) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedTopicId by remember { mutableStateOf<String?>(null) }
    var isFullScreen by remember { mutableStateOf(false) }

    // Add mode state
    var isAddModeActive by remember { mutableStateOf(false) }
    var addInputText by remember { mutableStateOf("") }
    var categoryPrivacyType by remember { mutableStateOf("NORMAL") }

    // Pattern protection for PRIVATE chat categories
    var pendingPrivateCat by remember { mutableStateOf<JointChatCategory?>(null) }
    var showPatternUnlock by remember { mutableStateOf(false) }

    // Long-press 1s rename/delete action dialog
    var showActionDialog by remember { mutableStateOf(false) }
    var actionType by remember { mutableStateOf("CATEGORY") } // CATEGORY or TOPIC
    var actionTargetCatId by remember { mutableStateOf("") }
    var actionTargetTopicId by remember { mutableStateOf("") }
    var actionCurrentName by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    var messageToDelete by remember { mutableStateOf<JointChatMessage?>(null) }

    val currentCategory = remember(chatCategories, selectedCategoryId) {
        chatCategories.firstOrNull { it.categoryId == selectedCategoryId }
    }
    // Single-Layer Chat (Requirement 3): Category opens directly into real chat without intermediate Topics grid
    val currentTopic = remember(currentCategory) {
        currentCategory?.topics?.firstOrNull()
            ?: if (currentCategory != null) JointChatTopic(topicId = "default_main", title = currentCategory.name) else null
    }

    val handleStepBack: () -> Unit = {
        when {
            isAddModeActive -> {
                isAddModeActive = false
                addInputText = ""
            }
            selectedCategoryId != null -> {
                selectedCategoryId = null
                selectedTopicId = null
            }
            else -> onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onRegisterBackStep(handleStepBack)
        onDispose { onRegisterBackStep(null) }
    }

    BackHandler { handleStepBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(96f)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Row (VNI logo + Users + Bell + Settings)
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
                        .clickable { handleStepBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(32.dp)) {
                        val w = size.width
                        val h = size.height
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

            // Motive sentences shown on Level 1/Level 2 when not full screen (matching Image 4)
            if (!isFullScreen && currentTopic == null) {
                ChatListMotiveQuote(motiveHeadings = motiveHeadings)
            }

            // White Drag Handle Bar ━━━ (Image 4 & Image 5)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .pointerInput(Unit) {
                        var drag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = { drag = 0f }
                        ) { change, amount ->
                            drag += amount
                            if (drag < -22f) {
                                change.consume()
                                isFullScreen = true
                            } else if (drag > 22f) {
                                change.consume()
                                isFullScreen = false
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(62.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                        .clickable { isFullScreen = !isFullScreen }
                )
            }

            // Content Switcher: Level 3 Conversation vs Level 1/2 Grids
            if (currentCategory != null && currentTopic != null) {
                // Mark partner messages read immediately on opening conversation
                LaunchedEffect(currentTopic.topicId, currentTopic.messages.size) {
                    JointRepository.markTopicMessagesAsRead(
                        jointId = jointAccount.jointId,
                        categoryId = currentCategory.categoryId,
                        topic = currentTopic,
                        viewerUserId = session.userId
                    )
                }

                JointChatConversationView(
                    session = session,
                    category = currentCategory,
                    topic = currentTopic,
                    onBackToCategories = {
                        selectedTopicId = null
                        selectedCategoryId = null
                    },
                    onBackToTopics = {
                        selectedTopicId = null
                        selectedCategoryId = null
                    },
                    onDeleteTopic = {
                        JointRepository.deleteJointChatCategory(
                            jointId = jointAccount.jointId,
                            categoryId = currentCategory.categoryId
                        )
                        selectedTopicId = null
                        selectedCategoryId = null
                    },
                    onSendMessage = { msgText ->
                        JointRepository.sendJointChatMessage(
                            jointId = jointAccount.jointId,
                            categoryId = currentCategory.categoryId,
                            topicId = currentTopic.topicId,
                            senderUserId = session.userId,
                            senderName = jointAccount.getMyFixedName(session.userId),
                            text = msgText
                        )
                    },
                    onRequestDeleteMessage = { msg ->
                        if (msg.senderUserId == session.userId) {
                            messageToDelete = msg
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Header Row: [ CHAT ] (or breadcrumb) + [ + New ] matching Image 4
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF9333EA))
                                .clickable { selectedCategoryId = null }
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text("CHAT", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }

                        if (currentCategory != null) {
                            Text(
                                text = "> ${currentCategory.name}",
                                color = Color(0xFFC084FC),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF9333EA))
                            .clickable {
                                addInputText = ""
                                categoryPrivacyType = "NORMAL"
                                isAddModeActive = true
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text("New", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Grid Content (Level 1 Categories or Level 2 Topics)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    if (currentCategory == null) {
                        // Level 1: Categories Grid matching Image 4
                        if (chatCategories.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "No chat categories yet.\nTap + New to create one.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(chatCategories, key = { it.categoryId }) { cat ->
                                    val unread = cat.unreadCountFor(session.userId)
                                    JointChatGridCard(
                                        itemKey = cat.categoryId,
                                        title = cat.name,
                                        isPrivate = cat.isPrivate,
                                        hasUnreadDot = unread > 0,
                                        onClick = {
                                            if (cat.isPrivate) {
                                                pendingPrivateCat = cat
                                                showPatternUnlock = true
                                            } else {
                                                selectedCategoryId = cat.categoryId
                                            }
                                        },
                                        onLongPress = {
                                            actionType = "CATEGORY"
                                            actionTargetCatId = cat.categoryId
                                            actionCurrentName = cat.name
                                            showActionDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        // Level 2: Topics Grid inside category
                        if (currentCategory.topics.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "No chats inside ${currentCategory.name}.\nTap + New to create one.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(currentCategory.topics, key = { it.topicId }) { topic ->
                                    val unread = topic.unreadCountFor(session.userId)
                                    JointChatGridCard(
                                        title = topic.title,
                                        isPrivate = false,
                                        hasUnreadDot = unread > 0,
                                        onClick = { selectedTopicId = topic.topicId },
                                        onLongPress = {
                                            actionType = "TOPIC"
                                            actionTargetCatId = currentCategory.categoryId
                                            actionTargetTopicId = topic.topicId
                                            actionCurrentName = topic.title
                                            showActionDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Add Input Bar (Category with Normal/Private or Topic)
        AnimatedVisibility(
            visible = isAddModeActive && currentTopic == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp)
        ) {
            val focusReq = remember { FocusRequester() }
            LaunchedEffect(Unit) { focusReq.requestFocus() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF14082D))
                    .border(1.4.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (currentCategory == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isNorm = categoryPrivacyType == "NORMAL"
                            val isPriv = categoryPrivacyType == "PRIVATE"
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isNorm) Color(0xFF7C3AED) else Color(0xFF1E0E3E))
                                    .border(1.dp, if (isNorm) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                    .clickable { categoryPrivacyType = "NORMAL" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Normal", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isPriv) Color(0xFF7C3AED) else Color(0xFF1E0E3E))
                                    .border(1.dp, if (isPriv) Color(0xFFE879F9) else Color(0xFF4C1D95), RoundedCornerShape(10.dp))
                                    .clickable { categoryPrivacyType = "PRIVATE" },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    Text("Private", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0A0418))
                                .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = addInputText,
                                onValueChange = { addInputText = it },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusReq),
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                decorationBox = { inner ->
                                    if (addInputText.isEmpty()) {
                                        Text(
                                            text = if (currentCategory == null) "Enter category name" else "Enter chat topic",
                                            color = Color(0xFF64748B),
                                            fontSize = 13.sp
                                        )
                                    }
                                    inner()
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF9333EA))
                                .clickable {
                                    val clean = addInputText.trim()
                                    if (clean.isNotEmpty()) {
                                        if (currentCategory == null) {
                                            JointRepository.addJointChatCategory(
                                                jointId = jointAccount.jointId,
                                                createdByUserId = session.userId,
                                                name = clean,
                                                isPrivate = (categoryPrivacyType == "PRIVATE")
                                            )
                                        } else {
                                            JointRepository.addJointChatTopic(
                                                jointId = jointAccount.jointId,
                                                categoryId = currentCategory.categoryId,
                                                title = clean
                                            )
                                        }
                                        addInputText = ""
                                        isAddModeActive = false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Save", tint = Color.White, modifier = Modifier.size(18.dp))
                        }

                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { isAddModeActive = false }
                        )
                    }
                }
            }
        }

        // Long-press Rename / Delete Dialog
        if (showActionDialog) {
            AlertDialog(
                onDismissRequest = { showActionDialog = false },
                containerColor = Color(0xFF14082D),
                title = { Text("Manage: $actionCurrentName", color = Color.White, fontWeight = FontWeight.Bold) },
                text = { Text("Update name or delete this $actionType?", color = Color(0xFFCBD5E1)) },
                confirmButton = {
                    TextButton(onClick = {
                        showActionDialog = false
                        renameText = actionCurrentName
                        showRenameDialog = true
                    }) {
                        Text("Update", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            showActionDialog = false
                            if (actionType == "CATEGORY") {
                                JointRepository.deleteJointChatCategory(jointAccount.jointId, actionTargetCatId)
                            } else {
                                JointRepository.deleteJointChatTopic(jointAccount.jointId, actionTargetCatId, actionTargetTopicId)
                            }
                        }) {
                            Text("Delete", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { showActionDialog = false }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                    }
                }
            )
        }

        if (showRenameDialog) {
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = Color(0xFF14082D),
                title = { Text("Rename $actionType", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A0418))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = renameText.trim()
                        if (clean.isNotEmpty()) {
                            if (actionType == "CATEGORY") {
                                JointRepository.updateJointChatCategoryName(jointAccount.jointId, actionTargetCatId, clean)
                            } else {
                                JointRepository.updateJointChatTopicTitle(jointAccount.jointId, actionTargetCatId, actionTargetTopicId, clean)
                            }
                        }
                        showRenameDialog = false
                    }) {
                        Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            )
        }

        // Delete own message confirm
        if (messageToDelete != null && currentCategory != null && currentTopic != null) {
            val target = messageToDelete!!
            AlertDialog(
                onDismissRequest = { messageToDelete = null },
                containerColor = Color(0xFF14082D),
                title = { Text("Delete Message?", color = Color.White, fontWeight = FontWeight.Bold) },
                text = { Text("Remove \"${target.text}\"?", color = Color(0xFFCBD5E1)) },
                confirmButton = {
                    TextButton(onClick = {
                        JointRepository.deleteJointChatMessage(
                            jointId = jointAccount.jointId,
                            categoryId = currentCategory.categoryId,
                            topicId = currentTopic.topicId,
                            messageId = target.messageId
                        )
                        messageToDelete = null
                    }) {
                        Text("Delete", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { messageToDelete = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            )
        }

        if (showPatternUnlock && pendingPrivateCat != null) {
            JointPrivacyUnlockDialog(
                userId = session.userId,
                title = "Private Chat Locked",
                onSuccess = {
                    selectedCategoryId = pendingPrivateCat?.categoryId
                    showPatternUnlock = false
                    pendingPrivateCat = null
                },
                onDismiss = {
                    showPatternUnlock = false
                    pendingPrivateCat = null
                }
            )
        }
    }
}

@Composable
private fun JointChatGridCard(
    itemKey: String = "",
    title: String,
    isPrivate: Boolean,
    hasUnreadDot: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(12.dp, RoundedCornerShape(18.dp), spotColor = Color(0xFF7C3AED))
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1E0C42), Color(0xFF12062A)))
            )
            .border(1.4.dp, Color(0xFF9333EA), RoundedCornerShape(18.dp))
            .pointerInput(itemKey.ifBlank { title }, title, isPrivate) {
                detectTapGestures(
                    onTap = { currentOnClick() },
                    onLongPress = { currentOnLongPress() }
                )
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isPrivate) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Bright magenta/purple unread dot in top-right corner matching Image 4!
        if (hasUnreadDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .size(14.dp)
                    .shadow(8.dp, CircleShape, spotColor = Color(0xFFE879F9))
                    .clip(CircleShape)
                    .background(Color(0xFFD946EF))
            )
        }
    }
}

@Composable
private fun JointChatConversationView(
    session: AuthSession,
    category: JointChatCategory,
    topic: JointChatTopic,
    onBackToCategories: () -> Unit,
    onBackToTopics: () -> Unit,
    onDeleteTopic: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRequestDeleteMessage: (JointChatMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(topic.messages.size) {
        if (topic.messages.isNotEmpty()) {
            listState.animateScrollToItem(topic.messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Breadcrumbs row (Single-Layer): [ CHAT ] > [ CATEGORY ]   > DELETE CHAT
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF14082D))
                    .border(1.2.dp, Color(0xFF6B21A8), RoundedCornerShape(14.dp))
                    .clickable { onBackToCategories() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("CHAT", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF7C3AED))
                    .clickable { onBackToTopics() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(category.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = "> DELETE CHAT",
                color = Color(0xFFF43F5E),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDeleteTopic() }
                    .padding(4.dp)
            )
        }

        // Messages stream
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp)
        ) {
            if (topic.messages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No messages yet.\nSend a message to start chatting!",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(topic.messages, key = { _, m -> m.messageId }) { idx, msg ->
                        val isLastOfDay = if (idx == topic.messages.lastIndex) true else {
                            val c1 = Calendar.getInstance().apply { timeInMillis = msg.timestamp }
                            val c2 = Calendar.getInstance().apply { timeInMillis = topic.messages[idx + 1].timestamp }
                            c1.get(Calendar.YEAR) != c2.get(Calendar.YEAR) || c1.get(Calendar.DAY_OF_YEAR) != c2.get(Calendar.DAY_OF_YEAR)
                        }
                        val dateLabel = SimpleDateFormat("MMM d", Locale.ENGLISH).format(Date(msg.timestamp)).lowercase()
                        val isMine = (msg.senderUserId == session.userId)

                        JointPerspectiveBubble(
                            text = msg.text,
                            isRight = isMine,
                            isLastOfDay = isLastOfDay,
                            dateLabel = dateLabel,
                            onLongPress = { onRequestDeleteMessage(msg) }
                        )
                    }
                }
            }
        }

        // Bottom Capsule Input Bar matching Image 5: ( 💬 chat )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp)
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .shadow(12.dp, RoundedCornerShape(26.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.6.dp, Color(0xFFA855F7), RoundedCornerShape(26.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Chat",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val clean = inputText.trim()
                                if (clean.isNotEmpty()) {
                                    onSendMessage(clean)
                                    inputText = ""
                                    coroutineScope.launch {
                                        delay(100)
                                        if (topic.messages.isNotEmpty()) listState.animateScrollToItem(topic.messages.size)
                                    }
                                    keyboardController?.hide()
                                }
                            }
                        ),
                        decorationBox = { inner ->
                            if (inputText.isEmpty()) Text("chat", color = Color(0xFF64748B), fontSize = 15.sp)
                            inner()
                        }
                    )
                    if (inputText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF7C3AED))
                                .clickable {
                                    val clean = inputText.trim()
                                    if (clean.isNotEmpty()) {
                                        onSendMessage(clean)
                                        inputText = ""
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JointPerspectiveBubble(
    text: String,
    isRight: Boolean,
    isLastOfDay: Boolean,
    dateLabel: String,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isRight) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (isRight && isLastOfDay) {
            Text(
                text = dateLabel,
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                modifier = Modifier.padding(end = 8.dp, bottom = 4.dp)
            )
        }

        Box(
            modifier = Modifier
                .widthIn(max = 285.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFF9333EA), RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = { onLongPress() })
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 14.5.sp,
                lineHeight = 20.sp
            )
        }

        if (!isRight && isLastOfDay) {
            Text(
                text = dateLabel,
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
            )
        }
    }
}

@Composable
private fun ChatListMotiveQuote(motiveHeadings: List<MotiveHeading>) {
    val quotes = remember(motiveHeadings) {
        val base = mutableListOf(
            "Nobody comes" to "You either change or being stuck",
            "Discipline wins" to "Stay consistent together every day"
        )
        motiveHeadings.flatMap { it.sentences }.forEach { s ->
            val parts = if (s.contains(":")) s.split(":", limit = 2) else listOf(s, "Keep going")
            base.add(parts[0].trim() to (parts.getOrNull(1)?.trim() ?: "Keep going"))
        }
        base
    }
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(idx, quotes.size) {
        delay(7000L)
        idx = (idx + 1) % quotes.size.coerceAtLeast(1)
    }
    val item = quotes[idx % quotes.size]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { idx = (idx + 1) % quotes.size }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val words = item.first.split(" ")
        val firstW = words.firstOrNull() ?: ""
        val restW = words.drop(1).joinToString(" ")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$firstW ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            if (restW.isNotEmpty()) {
                Text(restW, color = Color(0xFFA855F7), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(item.second, color = Color(0xFFCBD5E1), fontSize = 12.5.sp, textAlign = TextAlign.Center)
    }
}
