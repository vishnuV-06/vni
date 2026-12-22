package com.vni.app.ui.joint

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

data class JointDisplayedSentence(
    val categoryName: String,
    val ownerTag: String,
    val headline: String,
    val subtitle: String
)

class JointSentenceTickerState(
    initialItems: List<JointDisplayedSentence>
) {
    private var pool: List<JointDisplayedSentence> by mutableStateOf(initialItems)
    var current by mutableStateOf(
        initialItems.firstOrNull() ?: JointDisplayedSentence(
            categoryName = "Newr",
            ownerTag = "v",
            headline = "90 day",
            subtitle = "challenge remember"
        )
    )
        private set
    private var previousOneStep: JointDisplayedSentence? = null
    var tickNonce by mutableIntStateOf(0)
        private set

    fun updatePool(newItems: List<JointDisplayedSentence>) {
        if (newItems.isEmpty()) return
        pool = newItems
        if (current !in newItems) {
            current = newItems.first()
        }
    }

    private fun pickRandomDifferent(): JointDisplayedSentence {
        if (pool.isEmpty()) return current
        if (pool.size == 1) return pool.first()
        val candidates = pool.filter { it != current }
        return if (candidates.isNotEmpty()) candidates.random() else pool.random()
    }

    /** Right click / tap / 7s timer: saves current for 1-step back and picks random. */
    fun nextRandom() {
        previousOneStep = current
        current = pickRandomDifferent()
        tickNonce++
    }

    /**
     * Left click: first tap returns to the past sentence (one time),
     * subsequent left taps show random sentences across categories.
     */
    fun leftAction() {
        val back = previousOneStep
        if (back != null) {
            previousOneStep = null
            current = back
        } else {
            current = pickRandomDifferent()
        }
        tickNonce++
    }
}

@Composable
fun rememberJointSentenceTicker(
    jointAccount: JointAccount?,
    sentenceCategories: List<JointSentenceCategory>
): JointSentenceTickerState {
    val allItems = remember(jointAccount, sentenceCategories) {
        val list = mutableListOf<JointDisplayedSentence>()
        sentenceCategories.forEach { cat ->
            val ownerTag = jointAccount?.getOwnerShortTag(cat.ownerUserId) ?: "v"
            cat.sentences.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty()) {
                    val parts = when {
                        clean.contains(":") -> clean.split(":", limit = 2).map { it.trim() }
                        clean.contains("\n") -> clean.split("\n", limit = 2).map { it.trim() }
                        clean.contains("-") -> clean.split("-", limit = 2).map { it.trim() }
                        else -> listOf(clean, "Consistency builds destiny")
                    }
                    list.add(
                        JointDisplayedSentence(
                            categoryName = formatDisplayCategoryName(cat.name),
                            ownerTag = ownerTag,
                            headline = parts.getOrNull(0)?.ifBlank { "Stay Strong" } ?: "Stay Strong",
                            subtitle = parts.getOrNull(1)?.ifBlank { "Keep going" } ?: "Keep going"
                        )
                    )
                }
            }
        }
        if (list.isEmpty()) {
            list.add(
                JointDisplayedSentence(
                    categoryName = "Newr",
                    ownerTag = jointAccount?.getOwnerShortTag(jointAccount.user1Id) ?: "v",
                    headline = "90 day",
                    subtitle = "challenge remember"
                )
            )
            list.add(
                JointDisplayedSentence(
                    categoryName = "Motive",
                    ownerTag = jointAccount?.getOwnerShortTag(jointAccount.user2Id) ?: "b v",
                    headline = "Push your limits",
                    subtitle = "Growth happens right outside your comfort zone"
                )
            )
        }
        list
    }

    val state = remember { JointSentenceTickerState(allItems) }
    LaunchedEffect(allItems) {
        state.updatePool(allItems)
    }
    LaunchedEffect(state.tickNonce, allItems) {
        delay(7000L)
        state.nextRandom()
    }
    return state
}

private fun formatDisplayCategoryName(raw: String): String {
    val t = raw.trim().lowercase()
    return t.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }.ifBlank { "Motive" }
}

/**
 * Joint Sentence Categories Screen (Image 2):
 * - Reuses the top hero sentence + `◄ Category . ownerTag ►` bar
 * - Two user tabs (user1FixedName vs user2FixedName) showing that user's sentence categories
 * - 2-column glowing purple category cards (`MOTIVE`, `GOOD WORDS`, `TOMMOROW`, `NEWR`, ...)
 * - Tapping a category opens its sentence editor (add/edit/delete sentences)
 * - Long-pressing a category opens Rename / Delete
 * - `+ New` oval button and bottom `search` bar matching Image 2
 */
@Composable
fun JointSentencesOverlayScreen(
    session: AuthSession,
    jointAccount: JointAccount,
    sentenceCategories: List<JointSentenceCategory>,
    tickerState: JointSentenceTickerState,
    notificationsEnabled: Boolean,
    pendingSyncCount: Int,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onOpenUsers: () -> Unit,
    onSendSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpsertCategory: (JointSentenceCategory) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onRegisterBackStep: ((() -> Unit)?) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTabUserId by remember(jointAccount, session.userId) {
        mutableStateOf(
            if (session.userId == jointAccount.user1Id || session.userId == jointAccount.user2Id) session.userId
            else jointAccount.user1Id
        )
    }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var actionTargetCategory by remember { mutableStateOf<JointSentenceCategory?>(null) }
    var renameCategoryTarget by remember { mutableStateOf<JointSentenceCategory?>(null) }
    var renameCategoryText by remember { mutableStateOf("") }

    // Inside a category: sentence editing
    var newSentenceText by remember { mutableStateOf("") }
    var editingSentenceIndex by remember { mutableStateOf<Int?>(null) }
    var editingSentenceText by remember { mutableStateOf("") }

    val selectedCategory = remember(sentenceCategories, selectedCategoryId) {
        sentenceCategories.firstOrNull { it.categoryId == selectedCategoryId }
    }

    val handleBackStep: () -> Unit = {
        when {
            selectedCategoryId != null -> selectedCategoryId = null
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onRegisterBackStep(handleBackStep)
        onDispose { onRegisterBackStep(null) }
    }

    BackHandler { handleBackStep() }

    val visibleCategories = remember(sentenceCategories, selectedTabUserId, searchQuery) {
        val byUser = sentenceCategories.filter { it.ownerUserId == selectedTabUserId }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byUser
        else byUser.filter { cat ->
            cat.name.lowercase().contains(q) || cat.sentences.any { it.lowercase().contains(q) }
        }
    }

    val displayed = tickerState.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(97f)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar (Logo + Users + Send + Bell + Settings)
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
                        .clickable { handleBackStep() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(30.dp)) {
                        val w = size.width
                        val h = size.height
                        val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val p1 = Path().apply { moveTo(w * 0.15f, h * 0.40f); lineTo(w * 0.50f, h * 0.15f); lineTo(w * 0.85f, h * 0.40f) }
                        val p2 = Path().apply { moveTo(w * 0.15f, h * 0.62f); lineTo(w * 0.50f, h * 0.37f); lineTo(w * 0.85f, h * 0.62f) }
                        val p3 = Path().apply { moveTo(w * 0.15f, h * 0.84f); lineTo(w * 0.50f, h * 0.59f); lineTo(w * 0.85f, h * 0.84f) }
                        drawPath(p3, color = Color(0xFF581C87), style = stroke)
                        drawPath(p2, color = Color(0xFF9333EA), style = stroke)
                        drawPath(p1, color = Color(0xFFF1F5F9), style = stroke)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Users icon
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF281354))
                            .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .clickable { onOpenUsers() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Group, contentDescription = "Users", tint = Color(0xFFFEF08A), modifier = Modifier.size(19.dp))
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

                    // Send Sync icon
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (pendingSyncCount > 0) Color(0xFF34146B) else Color(0xFF130A2A))
                            .border(
                                width = if (pendingSyncCount > 0) 1.5.dp else 1.dp,
                                color = if (pendingSyncCount > 0) Color(0xFFE879F9) else Color(0xFF381B6D),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSendSync() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Updates",
                            tint = if (pendingSyncCount > 0) Color(0xFFE879F9) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        if (pendingSyncCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 4.dp, end = 4.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEC4899))
                            )
                        }
                    }

                    // Bell icon
                    Box(
                        modifier = Modifier
                            .size(40.dp)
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
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Settings icon
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF130A2A))
                            .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                            .clickable { onOpenSettings() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Hero Sentence + Horizon Arc
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { tickerState.nextRandom() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val centerX = w * 0.5f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF8B5CF6).copy(alpha = 0.25f), Color.Transparent),
                            center = Offset(centerX, h * 0.55f),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(centerX, h * 0.55f)
                    )
                    val arcRadius = w * 0.28f
                    drawArc(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFE879F9), Color(0xFF7C3AED))),
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcRadius, h * 0.50f),
                        size = Size(arcRadius * 2f, arcRadius * 0.9f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    val words = displayed.headline.split(" ")
                    val firstWord = words.firstOrNull() ?: ""
                    val restWords = words.drop(1).joinToString(" ")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "$firstWord ", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                        if (restWords.isNotEmpty()) {
                            Text(text = restWords, color = Color(0xFFA855F7), fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = displayed.subtitle,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }

            // Right-aligned selector pill: ◀ Newr . v ▶
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF130928))
                        .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "◀",
                            color = Color(0xFFC084FC),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clickable { tickerState.leftAction() }
                                .padding(horizontal = 4.dp)
                        )
                        Text(
                            text = "${displayed.categoryName} . ${displayed.ownerTag}",
                            color = Color(0xFFF1F5F9),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "▶",
                            color = Color(0xFFC084FC),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clickable { tickerState.nextRandom() }
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (selectedCategory == null) {
                // ── User Selector Pills [ V ]  [ B V ] matching Image 2 ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    listOf(
                        jointAccount.user1Id to jointAccount.user1FixedName,
                        jointAccount.user2Id to jointAccount.user2FixedName
                    ).forEach { (uid, fixedName) ->
                        val active = (selectedTabUserId == uid)
                        Box(
                            modifier = Modifier
                                .weight(0.38f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF7C3AED)))
                                    else Brush.horizontalGradient(listOf(Color(0xFF120729), Color(0xFF120729)))
                                )
                                .border(
                                    width = if (active) 1.5.dp else 1.2.dp,
                                    color = if (active) Color(0xFFE9D5FF) else Color(0xFF6B21A8),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { selectedTabUserId = uid },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fixedName.uppercase(),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                    Spacer(Modifier.weight(0.24f))
                }

                Spacer(Modifier.height(16.dp))

                // ── 2-Column Sentence Categories Grid matching Image 2 ──
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                ) {
                    if (visibleCategories.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No sentence categories yet.\nTap + New below to add one.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleCategories, key = { it.categoryId }) { cat ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                        .shadow(12.dp, RoundedCornerShape(18.dp), spotColor = Color(0xFF9333EA))
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.verticalGradient(listOf(Color(0xFF280D56), Color(0xFF170636)))
                                        )
                                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(18.dp))
                                        .pointerInput(cat) {
                                            detectTapGestures(
                                                onTap = { selectedCategoryId = cat.categoryId },
                                                onLongPress = { actionTargetCategory = cat }
                                            )
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat.name.uppercase(),
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom (+ New) oval button + search bar matching Image 2
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF13082B))
                            .border(1.3.dp, Color(0xFF8B5CF6), RoundedCornerShape(22.dp))
                            .clickable {
                                newCategoryName = ""
                                showAddCategoryDialog = true
                            }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("New", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(Color(0xFF0E0622))
                            .border(1.3.dp, Color(0xFF6D28D9), RoundedCornerShape(25.dp))
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(19.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                                    cursorBrush = SolidColor(Color(0xFFA855F7)),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) Text("search", color = Color(0xFF64748B), fontSize = 14.5.sp)
                                        inner()
                                    }
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(18.dp).clickable { searchQuery = "" }
                                )
                            }
                        }
                    }
                }
            } else {
                // ── Level 2: Inside Selected Category (View, Add, Edit, Delete Sentences) ──
                val ownerLabel = if (selectedCategory.ownerUserId == jointAccount.user1Id) {
                    jointAccount.user1FixedName
                } else {
                    jointAccount.user2FixedName
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable { selectedCategoryId = null }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFC084FC), modifier = Modifier.size(20.dp))
                            Text(
                                text = "${selectedCategory.name.uppercase()} • $ownerLabel",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = "${selectedCategory.sentences.size} items",
                            color = Color(0xFFA78BFA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Add new sentence input bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14082D))
                            .border(1.3.dp, Color(0xFF7C3AED), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            BasicTextField(
                                value = newSentenceText,
                                onValueChange = { newSentenceText = it },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    val clean = newSentenceText.trim()
                                    if (clean.isNotBlank()) {
                                        onUpsertCategory(selectedCategory.copy(sentences = selectedCategory.sentences + clean))
                                        newSentenceText = ""
                                    }
                                }),
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (newSentenceText.isEmpty()) {
                                        Text(
                                            text = "Enter sentence (Title : Subtitle)",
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF8B5CF6))
                                .clickable {
                                    val clean = newSentenceText.trim()
                                    if (clean.isNotBlank()) {
                                        onUpsertCategory(selectedCategory.copy(sentences = selectedCategory.sentences + clean))
                                        newSentenceText = ""
                                    } else {
                                        Toast.makeText(context, "Enter a sentence", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Add", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Sentences list
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        itemsIndexed(selectedCategory.sentences) { idx, line ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF100626))
                                    .border(1.2.dp, Color(0xFF6D28D9), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${idx + 1}. $line",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit",
                                            tint = Color(0xFFC084FC),
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clickable {
                                                    editingSentenceIndex = idx
                                                    editingSentenceText = line
                                                }
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = Color(0xFFF43F5E),
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clickable {
                                                    val updatedList = selectedCategory.sentences.toMutableList().apply {
                                                        removeAt(idx)
                                                    }
                                                    onUpsertCategory(selectedCategory.copy(sentences = updatedList))
                                                }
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

    // ── Add New Sentence Category Dialog ──
    if (showAddCategoryDialog) {
        Dialog(onDismissRequest = { showAddCategoryDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val tabName = if (selectedTabUserId == jointAccount.user1Id) jointAccount.user1FixedName else jointAccount.user2FixedName
                    Text("New Sentence Category ($tabName)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (newCategoryName.isEmpty()) Text("enter the name", color = Color(0xFF64748B), fontSize = 13.5.sp)
                                inner()
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddCategoryDialog = false }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                val clean = newCategoryName.trim()
                                if (clean.isNotBlank()) {
                                    onUpsertCategory(
                                        JointSentenceCategory(
                                            categoryId = "sc_${System.currentTimeMillis()}",
                                            ownerUserId = selectedTabUserId,
                                            name = clean.uppercase(),
                                            sentences = emptyList(),
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                    showAddCategoryDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                        ) {
                            Text("Okay", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // ── Long-Press Category Rename / Delete Action Dialog ──
    if (actionTargetCategory != null) {
        val target = actionTargetCategory!!
        Dialog(onDismissRequest = { actionTargetCategory = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(target.name.uppercase(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                renameCategoryTarget = target
                                renameCategoryText = target.name
                                actionTargetCategory = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Rename", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                onDeleteCategory(target.categoryId)
                                actionTargetCategory = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9F1239)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // ── Rename Category Dialog ──
    if (renameCategoryTarget != null) {
        val target = renameCategoryTarget!!
        Dialog(onDismissRequest = { renameCategoryTarget = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Rename Category", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                            value = renameCategoryText,
                            onValueChange = { renameCategoryText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { renameCategoryTarget = null }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                val clean = renameCategoryText.trim()
                                if (clean.isNotBlank()) {
                                    onUpsertCategory(target.copy(name = clean.uppercase()))
                                    renameCategoryTarget = null
                                }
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

    // ── Edit Single Sentence Dialog ──
    if (editingSentenceIndex != null && selectedCategory != null) {
        val idx = editingSentenceIndex!!
        Dialog(onDismissRequest = { editingSentenceIndex = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Edit Sentence", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                            value = editingSentenceText,
                            onValueChange = { editingSentenceText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editingSentenceIndex = null }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                val clean = editingSentenceText.trim()
                                if (clean.isNotBlank() && idx in selectedCategory.sentences.indices) {
                                    val updated = selectedCategory.sentences.toMutableList().apply { set(idx, clean) }
                                    onUpsertCategory(selectedCategory.copy(sentences = updated))
                                    editingSentenceIndex = null
                                }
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
