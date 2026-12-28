package com.vni.app.ui.home.v2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.focus.onFocusChanged
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.vni.app.data.model.LearnItem
import com.vni.app.data.model.LinkItem
import com.vni.app.data.model.NoteCategory
import com.vni.app.data.model.NoteTopic
import com.vni.app.data.model.RepeatItem
import com.vni.app.ui.security.PatternUnlockDialog
import com.vni.app.ui.security.HiddenPatternUnlockDialog
import com.vni.app.ui.security.HiddenNotesManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

data class NoteSearchResult(
    val categoryId: Long,
    val topicId: Long?,
    val title: String,
    val subtitle: String
)

/**
 * Notes Section V2 matching Images 1, 2, 3, 4:
 * 1. Image 1: First page with [NOTES] [GENERAL] [PRIMARY] [PRIVATE] tabs,
 *    glowing violet cards (e.g. MOTIVE, QUOTES), bottom search pill.
 * 2. Image 2: Category content page with breadcrumb [NOTES] [GENERAL] > MOTIVE,
 *    glowing violet sub-topic cards (e.g. GOOD WORDS, PHYLOSOPIC).
 * 3. Image 3: Note Editor page with breadcrumb [NOTES] [GENERAL] > MOTIVE > GOOD WORDS,
 *    big glowing purple container, toolbar formatting pills [• Points] [1. Number] [Normal],
 *    and free text editing with auto-bulleting/numbering on Enter.
 * 4. Image 4: Add Input Bar triggered by scrolling up from the bottom (or pull up),
 *    with placeholder "enter the new category" and vibrant purple circular [ > ] submit button.
 * 5. Private section pattern protection: Tapping [PRIVATE] requires the 9-dot pattern unlock.
 * 6. Global note search across all categories, topics, and contents.
 */
@Composable
fun NotesV2Screen(
    noteCategories: List<NoteCategory>,
    onAddCategory: (section: String, name: String) -> Unit,
    onDeleteCategory: (categoryId: Long) -> Unit,
    onAddTopic: (categoryId: Long, title: String) -> Unit,
    onDeleteTopic: (categoryId: Long, topicId: Long) -> Unit,
    onUpdateTopic: (categoryId: Long, topicId: Long, content: String, formatType: String) -> Unit,
    onDismiss: () -> Unit,
    onUpdateCategory: ((categoryId: Long, newName: String) -> Unit)? = null,
    onUpdateTopicTitle: ((categoryId: Long, topicId: Long, newTitle: String) -> Unit)? = null,
    onNavigationStateChanged: ((level: Int) -> Unit)? = null,
    onRegisterBackAction: ((() -> Boolean) -> Unit)? = null,
    isEmbeddedInPager: Boolean = false,
    scopedJointUserId: String? = null,
    jointDisciplineRules: List<com.vni.app.ui.joint.JointDisciplineRule> = emptyList(),
    onAddDisciplineRule: ((String) -> Unit)? = null,
    onUpdateDisciplineRule: ((ruleId: String, newTitle: String) -> Unit)? = null,
    onDeleteDisciplineRule: ((ruleId: String) -> Unit)? = null,
    onAddDisciplineComment: ((ruleId: String, commentText: String) -> Unit)? = null,
    onMarkDisciplineRuleRead: ((com.vni.app.ui.joint.JointDisciplineRule) -> Unit)? = null,
    jointCheckRules: List<com.vni.app.ui.joint.JointCheckRule> = emptyList(),
    onAddCheckRule: ((String) -> Unit)? = null,
    onUpdateCheckRule: ((ruleId: String, newTitle: String) -> Unit)? = null,
    onUpdateCheckRuleNotes: ((ruleId: String, newNotes: String) -> Unit)? = null,
    onDeleteCheckRule: ((ruleId: String) -> Unit)? = null,
    forcedTabTrigger: Pair<Int, String>? = null,
    onAddCategoryTree: ((section: String, name: String, parentId: Long?, isFolder: Boolean) -> Unit)? = null,
    repeatItems: List<RepeatItem> = emptyList(),
    onAddRepeatItem: ((name: String, isTwoLayer: Boolean) -> Unit)? = null,
    onUpdateRepeatItemName: ((id: Long, newName: String) -> Unit)? = null,
    onDeleteRepeatItem: ((id: Long) -> Unit)? = null,
    onToggleRepeatToday: ((id: Long) -> Unit)? = null,
    onAddRepeatSubItem: ((repeatId: Long, title: String) -> Unit)? = null,
    onUpdateRepeatSubTitle: ((repeatId: Long, subId: Long, newTitle: String) -> Unit)? = null,
    onDeleteRepeatSub: ((repeatId: Long, subId: Long) -> Unit)? = null,
    onToggleRepeatSubToday: ((repeatId: Long, subId: Long) -> Unit)? = null,
    learnSections: List<String> = listOf("PRIMARY", "SECONDARY", "NORMAL"),
    learnItems: List<LearnItem> = emptyList(),
    onAddLearnSection: ((String) -> Unit)? = null,
    onDeleteLearnSection: ((String) -> Unit)? = null,
    onAddLearnItem: ((section: String, title: String) -> Unit)? = null,
    onUpdateLearnItemTitle: ((id: Long, newTitle: String) -> Unit)? = null,
    onDeleteLearnItem: ((id: Long) -> Unit)? = null,
    onToggleLearnCompleted: ((id: Long) -> Unit)? = null,
    linkSections: List<String> = listOf("PRIMARY", "SECONDARY", "NORMAL"),
    linkItems: List<LinkItem> = emptyList(),
    onAddLinkSection: ((String) -> Unit)? = null,
    onDeleteLinkSection: ((String) -> Unit)? = null,
    onAddLinkItem: ((section: String, title: String, url: String) -> Unit)? = null,
    onUpdateLinkItem: ((id: Long, newTitle: String, newUrl: String) -> Unit)? = null,
    onDeleteLinkItem: ((id: Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isMainAccount = (scopedJointUserId == null)
    val hiddenAccountKey = scopedJointUserId ?: "owner_self"
    // Current Active Tab: "DISCIPLINE" (Repeat in main), "GENERAL" (NOTES in main), "CHECK", "LEARN", "LINKS"
    var activeSectionTab by remember { mutableStateOf("GENERAL") }
    var localCheckRules by remember { mutableStateOf(LocalCheckRulesStore.loadRules(context)) }
    val effectiveCheckRules = if (onAddCheckRule != null) jointCheckRules else localCheckRules

    // Navigation Stack:
    // - folderPathIds: nested 2-layer tree folders inside NOTES / SECRET NOTES
    // - selectedCategoryId: leaf 1-layer note open in NoteEditorView (or legacy multi-topic container)
    // - selectedLegacyTopicId: selected topic inside a preserved legacy multi-topic hidden category
    var folderPathIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedLegacyTopicId by remember { mutableStateOf<Long?>(null) }

    // Repeat 2-layer navigation
    var selectedRepeatParentId by remember { mutableStateOf<Long?>(null) }

    // Learn active sub-section
    var selectedLearnSection by remember(learnSections) {
        mutableStateOf(learnSections.firstOrNull() ?: "PRIMARY")
    }
    LaunchedEffect(learnSections) {
        if (learnSections.none { it.equals(selectedLearnSection, ignoreCase = true) }) {
            selectedLearnSection = learnSections.firstOrNull() ?: "PRIMARY"
        }
    }

    // Links active sub-section
    var selectedLinkSection by remember(linkSections) {
        mutableStateOf(linkSections.firstOrNull() ?: "PRIMARY")
    }
    LaunchedEffect(linkSections) {
        if (linkSections.none { it.equals(selectedLinkSection, ignoreCase = true) }) {
            selectedLinkSection = linkSections.firstOrNull() ?: "PRIMARY"
        }
    }

    LaunchedEffect(forcedTabTrigger) {
        val trig = forcedTabTrigger
        if (trig != null && trig.first > 0) {
            activeSectionTab = trig.second
            folderPathIds = emptyList()
            selectedCategoryId = null
            selectedLegacyTopicId = null
            selectedRepeatParentId = null
        }
    }

    // Pattern Lock state for PRIVATE section
    var isPrivateUnlocked by remember { mutableStateOf(false) }
    var showPrivateUnlockDialog by remember { mutableStateOf(false) }

    // Ultra-Private hidden section state (triggered by 2-second silent hold on NOTES/GENERAL tab)
    var isUltraPrivateMode by remember { mutableStateOf(false) }
    var hiddenCategories by remember { mutableStateOf<List<NoteCategory>>(emptyList()) }
    var showHiddenUnlockDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isUltraPrivateMode, hiddenAccountKey) {
        if (isUltraPrivateMode) {
            hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
        }
    }

    // Search state
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }

    // Add Mode ("CATEGORY" or "TOPIC") + 1 Layer / 2 Layer selector
    var isAddModeActive by remember { mutableStateOf(false) }
    var addTargetType by remember { mutableStateOf("CATEGORY") }
    var addInputText by remember { mutableStateOf("") }
    var addIsTwoLayer by remember { mutableStateOf(false) }

    val currentLevel = if (selectedCategoryId != null) 3 else 1
    LaunchedEffect(currentLevel) {
        onNavigationStateChanged?.invoke(currentLevel)
    }

    var isFullScreenEditor by remember { mutableStateOf(false) }

    // Long press 1s Action Dialog state
    var showActionDialog by remember { mutableStateOf(false) }
    var actionItemType by remember { mutableStateOf("CATEGORY") }
    var actionItemId by remember { mutableStateOf(0L) }
    var actionItemParentId by remember { mutableStateOf(0L) }
    var actionItemCurrentName by remember { mutableStateOf("") }

    // Rename dialog
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val addInputFocusRequester = remember { FocusRequester() }

    // Single-step back action (steps back 1 level cleanly through recursive tree / editor / repeat sub-items)
    val handleNotesBack: () -> Boolean = {
        when {
            isAddModeActive -> {
                isAddModeActive = false
                addInputText = ""
                true
            }
            isSearchActive && searchQuery.isNotEmpty() -> {
                searchQuery = ""
                isSearchActive = false
                true
            }
            selectedLegacyTopicId != null -> {
                selectedLegacyTopicId = null
                isFullScreenEditor = false
                true
            }
            selectedCategoryId != null -> {
                selectedCategoryId = null
                isFullScreenEditor = false
                true
            }
            folderPathIds.isNotEmpty() -> {
                folderPathIds = folderPathIds.dropLast(1)
                true
            }
            selectedRepeatParentId != null -> {
                selectedRepeatParentId = null
                true
            }
            isUltraPrivateMode -> {
                isUltraPrivateMode = false
                activeSectionTab = "GENERAL"
                true
            }
            else -> false // Root Layer 1: Let Home handle back
        }
    }

    LaunchedEffect(handleNotesBack) {
        onRegisterBackAction?.invoke(handleNotesBack)
    }

    val canPopInternal = isAddModeActive || (isSearchActive && searchQuery.isNotEmpty()) ||
        selectedLegacyTopicId != null || selectedCategoryId != null || folderPathIds.isNotEmpty() || selectedRepeatParentId != null || isUltraPrivateMode
    BackHandler(enabled = !isEmbeddedInPager || canPopInternal) {
        if (!handleNotesBack()) {
            onDismiss()
        }
    }

    // Active Book / Note Leaf & Nested Folder Chain
    val effectiveCategories = if (isUltraPrivateMode) hiddenCategories else noteCategories
    val currentFolderId = folderPathIds.lastOrNull()
    val folderBreadcrumbs = remember(effectiveCategories, folderPathIds) {
        folderPathIds.mapNotNull { fid ->
            effectiveCategories.firstOrNull { it.id == fid }?.let { fid to it.name }
        }
    }
    val currentCategory = remember(effectiveCategories, selectedCategoryId) {
        effectiveCategories.firstOrNull { it.id == selectedCategoryId }
    }
    val currentTopic = remember(currentCategory, selectedLegacyTopicId) {
        val tid = selectedLegacyTopicId
        if (tid != null) currentCategory?.topics?.firstOrNull { it.id == tid } ?: currentCategory?.topics?.firstOrNull()
        else currentCategory?.topics?.firstOrNull()
    }
    LaunchedEffect(currentCategory?.id, currentTopic?.id, isUltraPrivateMode) {
        val cat = currentCategory
        if (cat != null && !cat.isFolder && cat.topics.isEmpty()) {
            if (isUltraPrivateMode) {
                HiddenNotesManager.addTopic(context, cat.id, cat.name, hiddenAccountKey)
                hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
            } else {
                onAddTopic(cat.id, cat.name)
            }
        }
    }

    // Filtered categories for active folder / tab
    val categoriesForActiveTab = remember(effectiveCategories, activeSectionTab, isUltraPrivateMode, currentFolderId) {
        if (isUltraPrivateMode) {
            hiddenCategories.filter { it.parentId == currentFolderId }
        } else {
            effectiveCategories.filter {
                it.section.equals(activeSectionTab, ignoreCase = true) && it.parentId == currentFolderId
            }
        }
    }

    // Global Search Matches
    val searchResults = remember(noteCategories, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else {
            val q = searchQuery.trim().lowercase()
            val list = mutableListOf<NoteSearchResult>()
            noteCategories.forEach { cat ->
                if (!cat.section.equals("GENERAL", ignoreCase = true) && !cat.section.equals("PRIMARY", ignoreCase = true)) {
                    return@forEach
                }
                // If category name matches
                if (cat.name.lowercase().contains(q)) {
                    list.add(
                        NoteSearchResult(
                            categoryId = cat.id,
                            topicId = null,
                            title = cat.name,
                            subtitle = "BOOK"
                        )
                    )
                }
                // Check content inside boxes/topics
                cat.topics.forEach { top ->
                    val readable = extractReadableNoteText(top.content)
                    if (top.title.lowercase().contains(q) || readable.lowercase().contains(q)) {
                        list.add(
                            NoteSearchResult(
                                categoryId = cat.id,
                                topicId = top.id,
                                title = cat.name,
                                subtitle = "GENERAL > ${cat.name}"
                            )
                        )
                    }
                }
            }
            list.distinctBy { "${it.categoryId}-${it.title}" }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isEmbeddedInPager) Modifier
                else Modifier
                    .background(Color(0xFF070314))
                    .zIndex(65f)
                    .statusBarsPadding()
            )
    ) {
        if (!isEmbeddedInPager) {
            // Subtle ambient neon purple glow when shown standalone
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7C3AED).copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.45f),
                        radius = w * 0.8f
                    ),
                    radius = w * 0.8f,
                    center = Offset(w * 0.5f, h * 0.45f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (selectedCategoryId == null) 128.dp else 10.dp)
                .then(if (selectedCategoryId != null) Modifier.imePadding() else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isFullScreenEditor || selectedCategoryId == null) {
                if (!isEmbeddedInPager) {
                    TopMotiveQuoteHeader()
                    Spacer(Modifier.height(10.dp))
                } else {
                    Spacer(Modifier.height(6.dp))
                }
            }

            // ── 2. Breadcrumb / Tabs Row: [ repeat ] [ NOTES ] [ CHECK ] [ LEARN ] [ LINKS ] (Main) ──
            NotesBreadcrumbTabRow(
                activeTab = activeSectionTab,
                isMainAccount = isMainAccount,
                isUltraPrivateMode = isUltraPrivateMode,
                folderBreadcrumbs = folderBreadcrumbs,
                categoryName = currentCategory?.name,
                topicName = if (isUltraPrivateMode && selectedLegacyTopicId != null) currentTopic?.title else null,
                onSelectTab = { tab ->
                    activeSectionTab = tab
                    folderPathIds = emptyList()
                    selectedCategoryId = null
                    selectedLegacyTopicId = null
                    selectedRepeatParentId = null
                    isAddModeActive = false
                },
                onHoldNotes2s = {
                    showHiddenUnlockDialog = true
                },
                onNavigateToRoot = {
                    activeSectionTab = "DISCIPLINE"
                    folderPathIds = emptyList()
                    selectedCategoryId = null
                    selectedLegacyTopicId = null
                    selectedRepeatParentId = null
                    isAddModeActive = false
                },
                onNavigateToCategoryList = {
                    folderPathIds = emptyList()
                    selectedCategoryId = null
                    selectedLegacyTopicId = null
                    isAddModeActive = false
                },
                onNavigateToFolder = { targetFolderId ->
                    val idx = folderPathIds.indexOf(targetFolderId)
                    folderPathIds = if (idx >= 0) folderPathIds.take(idx + 1) else emptyList()
                    selectedCategoryId = null
                    selectedLegacyTopicId = null
                    isAddModeActive = false
                }
            )

            Spacer(Modifier.height(8.dp))

            // Thin hairline purple divider matching uploaded Notes UI
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF7C3AED).copy(alpha = 0.7f),
                                Color(0xFF7C3AED).copy(alpha = 0.7f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(Modifier.height(16.dp))

            // ── 3. Main Content Area ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                when {
                    // ── Search Results Active ──
                    searchQuery.isNotBlank() -> {
                        SearchResultsGrid(
                            results = searchResults,
                            onSelectResult = { res ->
                                val clicked = effectiveCategories.firstOrNull { it.id == res.categoryId }
                                if (clicked?.isFolder == true) {
                                    // Reconstruct folder path cleanly
                                    val chain = mutableListOf<Long>()
                                    var cur: NoteCategory? = clicked
                                    while (cur != null) {
                                        chain.add(0, cur.id)
                                        val pid = cur.parentId
                                        cur = if (pid != null) effectiveCategories.firstOrNull { it.id == pid } else null
                                    }
                                    folderPathIds = chain
                                    selectedCategoryId = null
                                    selectedLegacyTopicId = null
                                } else {
                                    val chain = mutableListOf<Long>()
                                    var pid = clicked?.parentId
                                    while (pid != null) {
                                        chain.add(0, pid)
                                        pid = effectiveCategories.firstOrNull { it.id == pid }?.parentId
                                    }
                                    folderPathIds = chain
                                    selectedCategoryId = res.categoryId
                                    selectedLegacyTopicId = res.topicId
                                }
                                searchQuery = ""
                                isSearchActive = false
                            }
                        )
                    }

                    // ── Preserved Legacy Multi-Topic Container in Hidden Notes ──
                    currentCategory != null && isUltraPrivateMode && !currentCategory.isFolder && currentCategory.topics.size > 1 && selectedLegacyTopicId == null -> {
                        TopicsGridView(
                            topics = currentCategory.topics,
                            onSelectTopic = { t -> selectedLegacyTopicId = t.id },
                            onDeleteTopic = { tid ->
                                HiddenNotesManager.deleteTopic(context, currentCategory.id, tid, hiddenAccountKey)
                                hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                            },
                            onLongClickTopic = { t ->
                                actionItemType = "TOPIC"
                                actionItemId = t.id
                                actionItemParentId = currentCategory.id
                                actionItemCurrentName = t.title
                                showActionDialog = true
                            }
                        )
                    }

                    // ── Leaf Note File: Opening Note opens Note Editor Directly ──
                    currentCategory != null -> {
                        val editorTopic = currentTopic ?: NoteTopic(id = currentCategory.id, title = currentCategory.name)
                        NoteEditorView(
                            category = currentCategory,
                            topic = editorTopic,
                            isFullScreen = isFullScreenEditor,
                            onToggleFullScreen = { isFullScreenEditor = !isFullScreenEditor },
                            onUpdateContent = { text, format ->
                                val targetTopic = currentTopic
                                if (targetTopic == null) {
                                    if (isUltraPrivateMode) {
                                        HiddenNotesManager.addTopic(context, currentCategory.id, currentCategory.name, hiddenAccountKey)
                                        hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                    } else {
                                        onAddTopic(currentCategory.id, currentCategory.name)
                                    }
                                } else if (isUltraPrivateMode) {
                                    HiddenNotesManager.updateTopic(context, currentCategory.id, targetTopic.id, text, format, hiddenAccountKey)
                                    hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                } else {
                                    onUpdateTopic(currentCategory.id, targetTopic.id, text, format)
                                }
                            }
                        )
                    }

                    // ── Repeat Tab (Main Account) vs Discipline Tab (Joint Mode) ──
                    activeSectionTab == "DISCIPLINE" -> {
                        if (isMainAccount) {
                            RepeatChecklistSectionView(
                                repeatItems = repeatItems,
                                selectedParentId = selectedRepeatParentId,
                                onSelectParent = { selectedRepeatParentId = it },
                                onToggleRepeatToday = { id -> onToggleRepeatToday?.invoke(id) },
                                onUpdateRepeatName = { id, name -> onUpdateRepeatItemName?.invoke(id, name) },
                                onDeleteRepeat = { id -> onDeleteRepeatItem?.invoke(id) },
                                onAddSubItem = { pid, title -> onAddRepeatSubItem?.invoke(pid, title) },
                                onToggleSubToday = { pid, sid -> onToggleRepeatSubToday?.invoke(pid, sid) },
                                onUpdateSubTitle = { pid, sid, title -> onUpdateRepeatSubTitle?.invoke(pid, sid, title) },
                                onDeleteSub = { pid, sid -> onDeleteRepeatSub?.invoke(pid, sid) }
                            )
                        } else {
                            DisciplineRulesSectionView(
                                rules = jointDisciplineRules,
                                viewerUserId = scopedJointUserId ?: "owner_self",
                                onAddComment = { ruleId, text -> onAddDisciplineComment?.invoke(ruleId, text) },
                                onMarkRead = { rule -> onMarkDisciplineRuleRead?.invoke(rule) },
                                onUpdateRule = { ruleId, newTitle -> onUpdateDisciplineRule?.invoke(ruleId, newTitle) },
                                onDeleteRule = { ruleId -> onDeleteDisciplineRule?.invoke(ruleId) }
                            )
                        }
                    }

                    // ── Check Tab: Headings + Click Inline Expandable Notes + 1s Hold Edit/Delete ──
                    activeSectionTab == "CHECK" -> {
                        CheckRulesSectionView(
                            rules = effectiveCheckRules,
                            onUpdateRule = { ruleId, newTitle ->
                                if (onUpdateCheckRule != null) {
                                    onUpdateCheckRule.invoke(ruleId, newTitle)
                                } else {
                                    localCheckRules = LocalCheckRulesStore.updateRule(context, ruleId, newTitle)
                                }
                            },
                            onUpdateRuleNotes = { ruleId, newNotes ->
                                if (onUpdateCheckRuleNotes != null) {
                                    onUpdateCheckRuleNotes.invoke(ruleId, newNotes)
                                } else {
                                    localCheckRules = LocalCheckRulesStore.updateRuleNotes(context, ruleId, newNotes)
                                }
                            },
                            onDeleteRule = { ruleId ->
                                if (onDeleteCheckRule != null) {
                                    onDeleteCheckRule.invoke(ruleId)
                                } else {
                                    localCheckRules = LocalCheckRulesStore.deleteRule(context, ruleId)
                                }
                            }
                        )
                    }

                    // ── Learn Tab beside Check: 2-column half-width cards + sections ──
                    activeSectionTab == "LEARN" -> {
                        LearnSectionView(
                            learnSections = learnSections,
                            selectedSection = selectedLearnSection,
                            learnItems = learnItems,
                            onSelectSection = { selectedLearnSection = it },
                            onAddSection = { onAddLearnSection?.invoke(it) },
                            onDeleteSection = { onDeleteLearnSection?.invoke(it) },
                            onToggleCompleted = { onToggleLearnCompleted?.invoke(it) },
                            onUpdateItemTitle = { id, title -> onUpdateLearnItemTitle?.invoke(id, title) },
                            onDeleteItem = { onDeleteItem -> onDeleteLearnItem?.invoke(onDeleteItem) }
                        )
                    }

                    // ── Links Tab beside Learn: Sections + pasted links opening externally ──
                    activeSectionTab == "LINKS" -> {
                        LinksSectionView(
                            linkSections = linkSections,
                            selectedSection = selectedLinkSection,
                            linkItems = linkItems,
                            onSelectSection = { selectedLinkSection = it },
                            onAddSection = { onAddLinkSection?.invoke(it) },
                            onDeleteSection = { onDeleteLinkSection?.invoke(it) },
                            onUpdateLink = { id, title, url -> onUpdateLinkItem?.invoke(id, title, url) },
                            onDeleteLink = { id -> onDeleteLinkItem?.invoke(id) }
                        )
                    }

                    // ── Level 1 / Recursive Tree Folder Grid for Active Tab ──
                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = when {
                                    isUltraPrivateMode -> if (currentFolderId != null) folderBreadcrumbs.lastOrNull()?.second ?: "SECRET FOLDER" else "SECRET NOTES"
                                    currentFolderId != null -> folderBreadcrumbs.lastOrNull()?.second ?: "FOLDER"
                                    isMainAccount -> "NOTES"
                                    else -> "BOOK"
                                },
                                color = Color(0xFFC084FC),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.6.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            )
                            CategoriesGridView(
                                categories = categoriesForActiveTab,
                                onSelectCategory = { cat ->
                                    if (cat.isFolder) {
                                        folderPathIds = folderPathIds + cat.id
                                    } else {
                                        if (cat.topics.isEmpty()) {
                                            if (isUltraPrivateMode) {
                                                HiddenNotesManager.addTopic(context, cat.id, cat.name, hiddenAccountKey)
                                                hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                            } else {
                                                onAddTopic(cat.id, cat.name)
                                            }
                                        }
                                        selectedLegacyTopicId = null
                                        selectedCategoryId = cat.id
                                    }
                                },
                                onDeleteCategory = { catId ->
                                    if (isUltraPrivateMode) {
                                        HiddenNotesManager.deleteCategory(context, catId, hiddenAccountKey)
                                        hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                    } else {
                                        onDeleteCategory(catId)
                                    }
                                },
                                onLongClickCategory = { cat ->
                                    actionItemType = "CATEGORY"
                                    actionItemId = cat.id
                                    actionItemParentId = 0L
                                    actionItemCurrentName = cat.name
                                    showActionDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // ── 4. Bottom Area: [+ New] + Search Pill or Add Input Bar ──
        val inLegacyMultiTopicGrid = isUltraPrivateMode && currentCategory != null && !currentCategory.isFolder && currentCategory.topics.size > 1 && selectedLegacyTopicId == null
        if (selectedCategoryId == null || inLegacyMultiTopicGrid) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isAddModeActive) {
                    LaunchedEffect(isAddModeActive) {
                        addInputFocusRequester.requestFocus()
                        keyboardController?.show()
                    }

                    val showLayerToggle = (isUltraPrivateMode && currentCategory == null) ||
                        (isMainAccount && !isUltraPrivateMode && (
                            (activeSectionTab == "DISCIPLINE" && selectedRepeatParentId == null) ||
                            activeSectionTab == "GENERAL"
                        ))

                    val submitCurrentInput = {
                        val clean = addInputText.trim()
                        if (clean.isNotBlank()) {
                            if (isUltraPrivateMode) {
                                if (currentCategory != null) {
                                    HiddenNotesManager.addTopic(context, currentCategory.id, clean, hiddenAccountKey)
                                } else {
                                    HiddenNotesManager.addCategoryTree(context, clean, currentFolderId, addIsTwoLayer, hiddenAccountKey)
                                    selectedCategoryId = null
                                }
                                hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                            } else if (activeSectionTab == "DISCIPLINE") {
                                if (isMainAccount && onAddRepeatItem != null) {
                                    val pid = selectedRepeatParentId
                                    if (pid != null) {
                                        onAddRepeatSubItem?.invoke(pid, clean)
                                    } else {
                                        onAddRepeatItem.invoke(clean, addIsTwoLayer)
                                    }
                                } else {
                                    onAddDisciplineRule?.invoke(clean)
                                }
                            } else if (activeSectionTab == "CHECK") {
                                if (onAddCheckRule != null) {
                                    onAddCheckRule.invoke(clean)
                                } else {
                                    localCheckRules = LocalCheckRulesStore.addRule(context, clean)
                                }
                            } else if (activeSectionTab == "LEARN") {
                                onAddLearnItem?.invoke(selectedLearnSection, clean)
                            } else if (activeSectionTab == "LINKS") {
                                val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
                                val detectedUrl = parts.lastOrNull {
                                    it.contains("http://", ignoreCase = true) ||
                                        it.contains("https://", ignoreCase = true) ||
                                        it.contains(".")
                                } ?: clean
                                val customTitle = if (parts.size > 1 && detectedUrl != clean) {
                                    clean.removeSuffix(detectedUrl).trim()
                                } else ""
                                val autoTitle = customTitle.ifBlank {
                                    detectedUrl
                                        .removePrefix("https://")
                                        .removePrefix("http://")
                                        .removePrefix("www.")
                                        .substringBefore("/")
                                        .ifBlank { detectedUrl }
                                }
                                onAddLinkItem?.invoke(selectedLinkSection, autoTitle, detectedUrl)
                            } else {
                                if (isMainAccount && onAddCategoryTree != null) {
                                    onAddCategoryTree.invoke("GENERAL", clean, currentFolderId, addIsTwoLayer)
                                } else {
                                    onAddCategory(activeSectionTab, clean)
                                }
                                selectedCategoryId = null
                            }
                        }
                        addInputText = ""
                        isAddModeActive = false
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }

                    if (showLayerToggle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(false to "1 Layer", true to "2 Layer").forEach { (twoL, lbl) ->
                                val active = (addIsTwoLayer == twoL)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (active) Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF7C3AED)))
                                            else SolidColor(Color(0xFF160932))
                                        )
                                        .border(
                                            width = if (active) 1.5.dp else 1.dp,
                                            color = if (active) Color(0xFFE879F9) else Color(0xFF4C1D95),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { addIsTwoLayer = twoL },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Black else FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(27.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF1E0E3E), Color(0xFF120728))
                                )
                            )
                            .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(27.dp))
                            .shadow(elevation = 16.dp, shape = RoundedCornerShape(27.dp), spotColor = Color(0xFFA855F7))
                            .padding(start = 18.dp, end = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = addInputText,
                                onValueChange = { addInputText = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(addInputFocusRequester),
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                singleLine = true,
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitCurrentInput() }),
                                decorationBox = { innerTextField ->
                                    if (addInputText.isEmpty()) {
                                        Text(
                                            text = if (activeSectionTab == "LINKS") "paste link (e.g. https://...)" else "enter the name",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 14.5.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )

                            Spacer(Modifier.width(8.dp))

                            // Cancel [✕] small icon
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        addInputText = ""
                                        isAddModeActive = false
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            // "Okay" Confirm Pill Button
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(Color(0xFFA855F7), Color(0xFF7C3AED))
                                        )
                                    )
                                    .border(1.dp, Color(0xFFE879F9), RoundedCornerShape(20.dp))
                                    .clickable { submitCurrentInput() }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Okay",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    // Glowing (+ New) Capsule Button matching the uploaded image
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF2D1259), Color(0xFF1A0938))
                                )
                            )
                            .border(1.3.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                            .shadow(elevation = 14.dp, shape = RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                            .clickable {
                                addTargetType = if (selectedCategoryId != null) "TOPIC" else "CATEGORY"
                                addInputText = ""
                                isAddModeActive = true
                            }
                            .padding(horizontal = 24.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "New",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "New",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Bottom Search Pill Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(Color(0xFF0F0724).copy(alpha = 0.95f))
                            .border(1.3.dp, Color(0xFFA855F7), RoundedCornerShape(25.dp))
                            .shadow(elevation = 12.dp, shape = RoundedCornerShape(25.dp), spotColor = Color(0xFFA855F7))
                            .clickable {
                                isSearchActive = true
                            }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(20.dp)
                            )

                            Spacer(Modifier.width(12.dp))

                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.weight(1f),
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                singleLine = true,
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                decorationBox = { innerTextField ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "search",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 15.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )

                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = Color(0xFFC084FC),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Long-Press 1-Second Action Dialog (Update or Delete) (Requirement 3a)
        if (showActionDialog) {
            AlertDialog(
                onDismissRequest = { showActionDialog = false },
                containerColor = Color(0xFF14082D),
                title = {
                    Text(
                        text = "Manage $actionItemType: \"$actionItemCurrentName\"",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "Choose to rename or delete this $actionItemType.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showActionDialog = false
                            renameInputText = actionItemCurrentName
                            showRenameDialog = true
                        }
                    ) {
                        Text("Update (Rename)", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                showActionDialog = false
                                if (isUltraPrivateMode) {
                                    if (actionItemType == "CATEGORY") {
                                        HiddenNotesManager.deleteCategory(context, actionItemId, hiddenAccountKey)
                                    } else {
                                        HiddenNotesManager.deleteTopic(context, actionItemParentId, actionItemId, hiddenAccountKey)
                                    }
                                    hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                } else {
                                    if (actionItemType == "CATEGORY") {
                                        onDeleteCategory(actionItemId)
                                    } else {
                                        onDeleteTopic(actionItemParentId, actionItemId)
                                    }
                                }
                            }
                        ) {
                            Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = { showActionDialog = false }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                    }
                }
            )
        }

        // Rename Dialog
        if (showRenameDialog) {
            val renameFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                renameFocus.requestFocus()
            }
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = Color(0xFF14082D),
                title = {
                    Text(
                        text = "Rename $actionItemType",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        BasicTextField(
                            value = renameInputText,
                            onValueChange = { renameInputText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0F0724))
                                .border(1.2.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                                .focusRequester(renameFocus),
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            singleLine = true,
                            cursorBrush = SolidColor(Color(0xFFA855F7))
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val clean = renameInputText.trim().uppercase()
                            if (clean.isNotEmpty()) {
                                if (isUltraPrivateMode) {
                                    if (actionItemType == "CATEGORY") {
                                        HiddenNotesManager.updateCategory(context, actionItemId, clean, hiddenAccountKey)
                                    } else {
                                        HiddenNotesManager.updateTopicTitle(context, actionItemParentId, actionItemId, clean, hiddenAccountKey)
                                    }
                                    hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                                } else {
                                    if (actionItemType == "CATEGORY") {
                                        onUpdateCategory?.invoke(actionItemId, clean)
                                    } else {
                                        onUpdateTopicTitle?.invoke(actionItemParentId, actionItemId, clean)
                                    }
                                }
                            }
                            showRenameDialog = false
                        }
                    ) {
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

        // ── 5. Pattern Unlock Dialog for PRIVATE section ──
        if (showPrivateUnlockDialog) {
            if (scopedJointUserId != null) {
                com.vni.app.ui.joint.JointPrivacyUnlockDialog(
                    userId = scopedJointUserId,
                    title = "Private Notes Locked",
                    onSuccess = {
                        isPrivateUnlocked = true
                        showPrivateUnlockDialog = false
                        activeSectionTab = "PRIVATE"
                        selectedCategoryId = null
                    },
                    onDismiss = {
                        showPrivateUnlockDialog = false
                    }
                )
            } else {
                PatternUnlockDialog(
                    title = "Private Notes Locked",
                    onSuccess = {
                        isPrivateUnlocked = true
                        showPrivateUnlockDialog = false
                        activeSectionTab = "PRIVATE"
                        selectedCategoryId = null
                    },
                    onOpenSettings = {
                        showPrivateUnlockDialog = false
                    },
                    onDismiss = {
                        showPrivateUnlockDialog = false
                    }
                )
            }
        }

        // ── 6. Hidden Pattern Unlock Dialog for Ultra-Private Secret Files ──
        if (showHiddenUnlockDialog) {
            HiddenPatternUnlockDialog(
                accountKey = hiddenAccountKey,
                onSuccess = {
                    showHiddenUnlockDialog = false
                    isUltraPrivateMode = true
                    activeSectionTab = "HIDDEN"
                    folderPathIds = emptyList()
                    selectedLegacyTopicId = null
                    hiddenCategories = HiddenNotesManager.loadCategories(context, hiddenAccountKey)
                    selectedCategoryId = null
                    Toast.makeText(context, "Ultra-Private workspace unlocked", Toast.LENGTH_SHORT).show()
                },
                onDismiss = {
                    showHiddenUnlockDialog = false
                }
            )
        }
    }
}

private fun submitAddAction(
    text: String,
    categoryId: Long?,
    activeSection: String,
    onAddCategory: (String, String) -> Unit,
    onAddTopic: (Long, String) -> Unit
) {
    val clean = text.trim()
    if (clean.isBlank()) return
    if (categoryId != null) {
        onAddTopic(categoryId, clean)
    } else {
        onAddCategory(activeSection, clean)
    }
}

/**
 * Top Quote Header matching Images 1, 2, 3:
 * "Nobody comes \n , You either change or being struck"
 * With glowing purple on "comes" and [ ◀ Motive ▶ ] tag pill.
 */
@Composable
private fun TopMotiveQuoteHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Nobody ",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp
            )
            Text(
                text = "comes",
                color = Color(0xFFC084FC),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp
            )
        }

        Spacer(Modifier.height(3.dp))

        Text(
            text = ", You either change or being struck",
            color = Color(0xFFCBD5E1),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(4.dp))

        // Right-aligned [ ◀ Motive ▶ ] category badge (matching Images 1, 2, 3)
        Box(
            modifier = Modifier
                .align(Alignment.End)
                .padding(end = 6.dp)
        ) {
            Text(
                text = "◀ Motive ▶",
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
        }
    }
}

/**
 * Breadcrumb and Tab Row matching Images 1, 2, 3:
 * - At root: [ NOTES ] [ GENERAL ] [ PRIMARY ] [ PRIVATE ]
 * - Inside category: [ NOTES ] [ GENERAL ] > MOTIVE
 * - Inside note editor: [ NOTES ] [ GENERAL ] > MOTIVE > GOOD WORDS
 */
@Composable
private fun NotesBreadcrumbTabRow(
    activeTab: String,
    isMainAccount: Boolean,
    isUltraPrivateMode: Boolean,
    folderBreadcrumbs: List<Pair<Long, String>>,
    categoryName: String?,
    topicName: String?,
    onSelectTab: (String) -> Unit,
    onHoldNotes2s: () -> Unit,
    onNavigateToRoot: () -> Unit,
    onNavigateToCategoryList: () -> Unit,
    onNavigateToFolder: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // [ repeat ] (Main) or [ discipline ] (Joint) pill button
        val isDiscActive = (!isUltraPrivateMode && categoryName == null && folderBreadcrumbs.isEmpty() && activeTab.equals("DISCIPLINE", ignoreCase = true))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (isDiscActive) Color(0xFF281354) else Color(0xFF14082D))
                .border(
                    width = if (isDiscActive) 1.5.dp else 1.2.dp,
                    color = if (isDiscActive) Color(0xFFA855F7) else Color(0xFF6B21A8),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable { onNavigateToRoot() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isMainAccount) "repeat" else "discipline",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            )
        }

        if (categoryName == null && folderBreadcrumbs.isEmpty()) {
            // Level 1 Tabs:
            // Main: [ NOTES ] [ CHECK ] [ LEARN ] [ LINKS ] (holding NOTES/GENERAL for 2s opens hidden password prompt silently)
            // Joint: [ GENERAL ] [ CHECK ]
            val tabItems = if (isMainAccount) {
                listOf("GENERAL" to "NOTES", "CHECK" to "CHECK", "LEARN" to "LEARN", "LINKS" to "LINKS")
            } else {
                listOf("GENERAL" to "GENERAL", "CHECK" to "CHECK")
            }
            tabItems.forEach { (tabKey, displayLabel) ->
                val isSelected = (!isUltraPrivateMode && activeTab.equals(tabKey, ignoreCase = true))
                val bgBrush = if (isSelected) {
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFF7C3AED), Color(0xFFA855F7))
                    )
                } else {
                    SolidColor(Color.Transparent)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgBrush)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .border(1.dp, Color(0xFFE879F9), RoundedCornerShape(12.dp))
                                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(12.dp), spotColor = Color(0xFFA855F7))
                            } else Modifier
                        )
                        .then(
                            if (tabKey == "GENERAL") {
                                Modifier.pointerInput(tabKey) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        val up = withTimeoutOrNull(2000L) {
                                            waitForUpOrCancellation()
                                        }
                                        if (up == null) {
                                            onHoldNotes2s()
                                        } else {
                                            onSelectTab(tabKey)
                                        }
                                    }
                                }
                            } else {
                                Modifier.clickable { onSelectTab(tabKey) }
                            }
                        )
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayLabel,
                        color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        } else {
            // Recursive Breadcrumb Trail: [ NOTES ] > FOLDER1 > FOLDER2 > LEAF NOTE
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF7C3AED))
                    .border(1.dp, Color(0xFFE879F9), RoundedCornerShape(12.dp))
                    .clickable { onNavigateToCategoryList() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = when {
                        isUltraPrivateMode -> "SECRET"
                        isMainAccount && activeTab.equals("GENERAL", ignoreCase = true) -> "NOTES"
                        else -> activeTab.uppercase()
                    },
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            folderBreadcrumbs.forEach { (fid, fName) ->
                Text(
                    text = "> $fName",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onNavigateToFolder(fid) }
                )
            }

            if (categoryName != null) {
                Text(
                    text = "> $categoryName",
                    color = Color(0xFFC084FC),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (topicName != null) {
                Text(
                    text = "> $topicName",
                    color = Color(0xFFE879F9),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Level 1: Categories 2-Column Grid (Freely scrollable whether sparse or full)
 */
@Composable
private fun CategoriesGridView(
    categories: List<NoteCategory>,
    onSelectCategory: (NoteCategory) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onLongClickCategory: (NoteCategory) -> Unit = {}
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
        if (categories.isEmpty()) {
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
                            text = "Tap + New below to add note or folder",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp
                        )
                    }
                }
                item { Spacer(Modifier.height(maxHeight * 0.45f)) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(categories, key = { it.id }) { cat ->
                    GlowingNoteCard(
                        title = cat.name,
                        isFolder = cat.isFolder,
                        onClick = { onSelectCategory(cat) },
                        onLongClick = { onLongClickCategory(cat) }
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val rows = (categories.size + 1) / 2
                    val fillerH = if (rows <= 5) minFiller * 0.85f else 110.dp
                    Spacer(Modifier.height(fillerH))
                }
            }
        }
    }
}

/**
 * Level 2: Inside Category - Topics 2-Column Grid (Freely scrollable)
 */
@Composable
private fun TopicsGridView(
    topics: List<NoteTopic>,
    onSelectTopic: (NoteTopic) -> Unit,
    onDeleteTopic: (Long) -> Unit,
    onLongClickTopic: (NoteTopic) -> Unit = {}
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
        if (topics.isEmpty()) {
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
                            text = "Tap + New below to add topic",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp
                        )
                    }
                }
                item { Spacer(Modifier.height(maxHeight * 0.45f)) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(topics, key = { it.id }) { topic ->
                    GlowingNoteCard(
                        title = topic.title,
                        onClick = { onSelectTopic(topic) },
                        onLongClick = { onLongClickTopic(topic) }
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val rows = (topics.size + 1) / 2
                    val fillerH = if (rows <= 5) minFiller * 0.85f else 110.dp
                    Spacer(Modifier.height(fillerH))
                }
            }
        }
    }
}

/**
 * Glowing Violet Card matching Images 1 & 2:
 * Rounded rectangular / square card with glowing purple border and gradient fill.
 */
@Composable
private fun GlowingNoteCard(
    title: String,
    isFolder: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF220E49), Color(0xFF14072C))
                )
            )
            .border(1.6.dp, if (isFolder) Color(0xFFC084FC) else Color(0xFFA855F7), RoundedCornerShape(16.dp))
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
            .pointerInput(title, isFolder) {
                detectTapGestures(
                    onTap = { currentOnClick() },
                    onLongPress = { currentOnLongClick() }
                )
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isFolder) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = "Folder",
                    tint = Color(0xFFE879F9),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                letterSpacing = 0.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class NoteBoxItem(
    val id: String,
    val content: String = "",
    val isArchived: Boolean = false
)

private const val VNI_BOXES_PREFIX = "VNI_BOXES_V1:"

private fun parseNoteBoxes(rawContent: String, topicId: Long): List<NoteBoxItem> {
    if (rawContent.startsWith(VNI_BOXES_PREFIX)) {
        return try {
            val arr = JSONArray(rawContent.removePrefix(VNI_BOXES_PREFIX))
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                NoteBoxItem(
                    id = o.optString("id", "box_${i}_$topicId"),
                    content = o.optString("content", ""),
                    isArchived = o.optBoolean("isArchived", false)
                )
            }
            list.filter { !it.isArchived } + list.filter { it.isArchived }
        } catch (_: Exception) {
            listOf(NoteBoxItem(id = "box_init_$topicId", content = "", isArchived = false))
        }
    }
    return listOf(NoteBoxItem(id = "box_init_$topicId", content = rawContent, isArchived = false))
}

private fun serializeNoteBoxes(boxes: List<NoteBoxItem>): String {
    val arr = JSONArray()
    boxes.forEach { b ->
        arr.put(JSONObject().apply {
            put("id", b.id)
            put("content", b.content)
            put("isArchived", b.isArchived)
        })
    }
    return VNI_BOXES_PREFIX + arr.toString()
}

private fun extractReadableNoteText(rawContent: String): String {
    if (!rawContent.startsWith(VNI_BOXES_PREFIX)) return rawContent
    return try {
        val arr = JSONArray(rawContent.removePrefix(VNI_BOXES_PREFIX))
        (0 until arr.length()).joinToString("\n") { i ->
            arr.getJSONObject(i).optString("content", "")
        }
    } catch (_: Exception) {
        rawContent
    }
}

private fun nextTopNumberBefore(textBefore: String): Int {
    val lines = textBefore.split("\n")
    for (i in lines.indices.reversed()) {
        val m = Regex("^(\\d+)\\.(\\s|$)").find(lines[i])
        if (m != null) {
            return (m.groupValues[1].toIntOrNull() ?: 0) + 1
        }
    }
    return 1
}

/**
 * Layer 2 Note Editor matching Requirements 1, 5, 7 & Image 1:
 * - Drag bar handle ━━━ (drag up full screen, drag down restore)
 * - Simultaneous toggleable [ • Points ] + [ 1. Number ] + [ box + ] button
 *   - Number + Points BOTH ON => indented bullets ("    • ") under numbered items
 *   - Toggle Points OFF (Number ON) => resumes "N. " (2., 3., ...)
 *   - Both OFF => normal plain newlines
 * - Modular Box cards with Trash Delete & Archive (moves to bottom + changes color)
 * - Free vertical scrolling cleanly above the soft keyboard
 */
@Composable
private fun NoteEditorView(
    category: NoteCategory,
    topic: NoteTopic,
    isFullScreen: Boolean,
    onToggleFullScreen: () -> Unit,
    onUpdateContent: (content: String, formatType: String) -> Unit
) {
    val initialBoxes = remember(topic.id) { parseNoteBoxes(topic.content, topic.id) }
    var boxes by remember(topic.id) { mutableStateOf(initialBoxes) }
    var lastSyncedContent by remember(topic.id) { mutableStateOf(topic.content) }
    val fieldStates = remember(topic.id) {
        mutableStateMapOf<String, TextFieldValue>().apply {
            initialBoxes.forEach { b ->
                put(b.id, TextFieldValue(text = b.content, selection = TextRange(b.content.length)))
            }
        }
    }

    LaunchedEffect(topic.id, topic.content) {
        if (topic.content != lastSyncedContent) {
            lastSyncedContent = topic.content
            val incoming = parseNoteBoxes(topic.content, topic.id)
            boxes = incoming
            val incomingIds = incoming.map { it.id }.toSet()
            fieldStates.keys.toList().forEach { k -> if (k !in incomingIds) fieldStates.remove(k) }
            incoming.forEach { b ->
                val cur = fieldStates[b.id]
                if (cur == null || cur.text != b.content) {
                    fieldStates[b.id] = TextFieldValue(text = b.content, selection = TextRange(b.content.length))
                }
            }
        }
    }

    var isPointsActive by remember(topic.id) { mutableStateOf(false) }
    var isNumberActive by remember(topic.id) { mutableStateOf(false) }
    var activeBoxId by remember(topic.id) {
        mutableStateOf(initialBoxes.firstOrNull { !it.isArchived }?.id ?: initialBoxes.firstOrNull()?.id)
    }

    val editorScrollState = rememberScrollState()
    val editorScope = rememberCoroutineScope()

    fun persistBoxes(updated: List<NoteBoxItem>) {
        val sorted = updated.filter { !it.isArchived } + updated.filter { it.isArchived }
        boxes = sorted
        val serialized = serializeNoteBoxes(sorted)
        lastSyncedContent = serialized
        onUpdateContent(serialized, if (isPointsActive || isNumberActive) "MIXED" else "NORMAL")
    }

    fun applyToggleOnActiveBox(pointsOn: Boolean, numberOn: Boolean) {
        val targetId = activeBoxId ?: boxes.firstOrNull { !it.isArchived }?.id ?: boxes.firstOrNull()?.id ?: return
        val curTfv = fieldStates[targetId] ?: return
        val text = curTfv.text
        val cursor = curTfv.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val currentLine = if (text.isEmpty()) "" else text.substring(lineStart, lineEnd)

        val isEmptyPrefixLine = currentLine.isBlank() ||
            currentLine == "• " ||
            currentLine == "    • " ||
            Regex("^\\d+\\.\\s*$").matches(currentLine)

        if (isEmptyPrefixLine) {
            val prefix = when {
                numberOn && pointsOn -> "    • "
                numberOn -> "${nextTopNumberBefore(text.substring(0, lineStart))}. "
                pointsOn -> "• "
                else -> ""
            }
            val newText = text.substring(0, lineStart) + prefix + text.substring(lineEnd)
            val newCursor = lineStart + prefix.length
            fieldStates[targetId] = TextFieldValue(newText, TextRange(newCursor))
            persistBoxes(boxes.map { if (it.id == targetId) it.copy(content = newText) else it })
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0F0724))
            .border(1.6.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
            .shadow(elevation = 16.dp, shape = RoundedCornerShape(20.dp), spotColor = Color(0xFFA855F7))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Top Toolbar: White Drag Bar + [ • Points ] [ 1. Number ] [ box + ] (Image 1) ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                        .pointerInput(Unit) {
                            var totalDrag = 0f
                            detectVerticalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onDragEnd = { totalDrag = 0f },
                                onDragCancel = { totalDrag = 0f }
                            ) { change, dragAmount ->
                                totalDrag += dragAmount
                                if (totalDrag < -20f) {
                                    change.consume()
                                    if (!isFullScreen) onToggleFullScreen()
                                } else if (totalDrag > 20f) {
                                    change.consume()
                                    if (isFullScreen) onToggleFullScreen()
                                }
                            }
                        }
                        .clickable { onToggleFullScreen() }
                )

                Spacer(Modifier.weight(1f))

                FormatToolbarPill(
                    label = "• Points",
                    isActive = isPointsActive,
                    onClick = {
                        val next = !isPointsActive
                        isPointsActive = next
                        applyToggleOnActiveBox(next, isNumberActive)
                    }
                )

                Spacer(Modifier.width(6.dp))

                FormatToolbarPill(
                    label = "1. Number",
                    isActive = isNumberActive,
                    onClick = {
                        val next = !isNumberActive
                        isNumberActive = next
                        applyToggleOnActiveBox(isPointsActive, next)
                    }
                )

                Spacer(Modifier.width(6.dp))

                FormatToolbarPill(
                    label = "box +",
                    isActive = false,
                    onClick = {
                        val newId = "box_${System.currentTimeMillis()}_${(10..99).random()}"
                        val newBox = NoteBoxItem(id = newId, content = "", isArchived = false)
                        fieldStates[newId] = TextFieldValue("")
                        activeBoxId = newId
                        val activeList = boxes.filter { !it.isArchived } + newBox
                        val archivedList = boxes.filter { it.isArchived }
                        persistBoxes(activeList + archivedList)
                        editorScope.launch {
                            kotlinx.coroutines.delay(90)
                            editorScrollState.animateScrollTo(editorScrollState.maxValue)
                        }
                    }
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── Freely Scrollable Box Cards List Above Keyboard (Requirement 1 & 5) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(editorScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (boxes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tap box + above to add a note box",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    boxes.forEach { boxItem ->
                        val tfv = fieldStates[boxItem.id] ?: TextFieldValue(boxItem.content, TextRange(boxItem.content.length))
                        val isArc = boxItem.isArchived
                        val boxBg = if (isArc) Color(0xFF1D1710) else Color(0xFF0E0522)
                        val boxBorder = if (isArc) Color(0xFFF59E0B).copy(alpha = 0.72f) else Color(0xFF9333EA)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(boxBg)
                                .border(1.4.dp, boxBorder, RoundedCornerShape(18.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Top-right Box controls: [ 🗑️ ] [ archieved ] matching Image 1
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color(0xFF28114F))
                                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(7.dp))
                                            .clickable {
                                                fieldStates.remove(boxItem.id)
                                                persistBoxes(boxes.filterNot { it.id == boxItem.id })
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Box",
                                            tint = Color(0xFFE9D5FF),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isArc) Color(0xFFB45309) else Color(0xFF2E1065))
                                            .border(
                                                1.dp,
                                                if (isArc) Color(0xFFFBBF24) else Color(0xFF7C3AED),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                persistBoxes(
                                                    boxes.map {
                                                        if (it.id == boxItem.id) it.copy(isArchived = !it.isArchived) else it
                                                    }
                                                )
                                            }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isArc) "archived ✓" else "archieved",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))

                                BasicTextField(
                                    value = tfv,
                                    onValueChange = { newValue ->
                                        activeBoxId = boxItem.id
                                        val oldText = tfv.text
                                        val newText = newValue.text

                                        // Check if user hit Enter (inserted '\n')
                                        if (newText.length > oldText.length && newText.contains("\n")) {
                                            val cursor = newValue.selection.start
                                            if (cursor > 0 && newText.getOrNull(cursor - 1) == '\n' &&
                                                (cursor > oldText.length || oldText.getOrNull(cursor - 1) != '\n')
                                            ) {
                                                val textBeforeNewline = newText.substring(0, cursor - 1)
                                                val prefix = when {
                                                    isNumberActive && isPointsActive -> "    • "
                                                    isNumberActive -> "${nextTopNumberBefore(textBeforeNewline)}. "
                                                    isPointsActive -> "• "
                                                    else -> ""
                                                }
                                                if (prefix.isNotEmpty()) {
                                                    val formattedText = newText.substring(0, cursor) + prefix + newText.substring(cursor)
                                                    val newCursor = cursor + prefix.length
                                                    fieldStates[boxItem.id] = TextFieldValue(formattedText, TextRange(newCursor))
                                                    persistBoxes(boxes.map { if (it.id == boxItem.id) it.copy(content = formattedText) else it })
                                                    return@BasicTextField
                                                }
                                            }
                                        }

                                        fieldStates[boxItem.id] = newValue
                                        persistBoxes(boxes.map { if (it.id == boxItem.id) it.copy(content = newText) else it })
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 64.dp)
                                        .onFocusChanged { fs ->
                                            if (fs.isFocused) {
                                                activeBoxId = boxItem.id
                                            }
                                        },
                                    textStyle = TextStyle(
                                        color = if (isArc) Color(0xFFFDE68A).copy(alpha = 0.88f) else Color.White,
                                        fontSize = 14.5.sp,
                                        lineHeight = 22.sp
                                    ),
                                    cursorBrush = SolidColor(Color(0xFFA855F7)),
                                    decorationBox = { inner ->
                                        if (tfv.text.isEmpty()) {
                                            Text(
                                                text = "Write here...",
                                                color = Color(0xFF64748B),
                                                fontSize = 14.sp
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                        }
                    }
                }

                // Generous bottom spacer so notes can scroll freely well above the soft keyboard!
                Spacer(Modifier.height(280.dp))
            }
        }
    }
}

@Composable
private fun FormatToolbarPill(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) Color(0xFF7C3AED) else Color(0xFF14082D))
            .border(
                width = 1.dp,
                color = if (isActive) Color(0xFFE879F9) else Color(0xFF4C1D95),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) Color.White else Color(0xFFCBD5E1),
            fontSize = 11.5.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Search Results Grid view across all notes
 */
@Composable
private fun SearchResultsGrid(
    results: List<NoteSearchResult>,
    onSelectResult: (NoteSearchResult) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
        if (results.isEmpty()) {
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
                            text = "No matching notes found",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.5.sp
                        )
                    }
                }
                item { Spacer(Modifier.height(maxHeight * 0.45f)) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results, key = { "${it.categoryId}-${it.topicId}-${it.title}" }) { res ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF220E49), Color(0xFF14072C))
                                )
                            )
                            .border(1.6.dp, Color(0xFFA855F7), RoundedCornerShape(16.dp))
                            .shadow(elevation = 10.dp, shape = RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
                            .clickable { onSelectResult(res) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = res.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = res.subtitle,
                                color = Color(0xFFA78BFA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val rows = (results.size + 1) / 2
                    val fillerH = if (rows <= 5) minFiller * 0.85f else 110.dp
                    Spacer(Modifier.height(fillerH))
                }
            }
        }
    }
}

/**
 * Image 3 & Requirement 4: Discipline sentences list inside Notes:
 * - Rounded purple-bordered pills with optional unread badge count circle.
 * - Holding a sentence 1 second displays Edit / Delete / Cancel dialog.
 * - Tapping a sentence toggles an inline Comments bar underneath it with perspective message bubbles + date.
 */
@Composable
private fun DisciplineRulesSectionView(
    rules: List<com.vni.app.ui.joint.JointDisciplineRule>,
    viewerUserId: String,
    onAddComment: (ruleId: String, commentText: String) -> Unit,
    onMarkRead: (com.vni.app.ui.joint.JointDisciplineRule) -> Unit,
    onUpdateRule: (ruleId: String, newTitle: String) -> Unit,
    onDeleteRule: (ruleId: String) -> Unit
) {
    var expandedRuleId by remember { mutableStateOf<String?>(null) }
    var commentDraft by remember { mutableStateOf("") }
    var actionTargetRule by remember { mutableStateOf<com.vni.app.ui.joint.JointDisciplineRule?>(null) }
    var editTargetRule by remember { mutableStateOf<com.vni.app.ui.joint.JointDisciplineRule?>(null) }
    var editRuleText by remember { mutableStateOf("") }

    if (rules.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No discipline sentences yet.\nTap + New below to add one.",
                color = Color(0xFF94A3B8),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            items(rules, key = { it.ruleId }) { rule ->
                val currentRule by rememberUpdatedState(rule)
                val isExpanded = (expandedRuleId == rule.ruleId)
                val unread = rule.unreadCountFor(viewerUserId)

                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isExpanded) Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF8B5CF6)))
                                else Brush.horizontalGradient(listOf(Color(0xFF14082D), Color(0xFF0E0521)))
                            )
                            .border(
                                width = if (isExpanded) 1.6.dp else 1.3.dp,
                                color = if (isExpanded) Color(0xFFE9D5FF) else Color(0xFF7C3AED),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .pointerInput(rule.ruleId) {
                                detectTapGestures(
                                    onTap = {
                                        val latest = currentRule
                                        if (expandedRuleId == latest.ruleId) {
                                            expandedRuleId = null
                                        } else {
                                            expandedRuleId = latest.ruleId
                                            commentDraft = ""
                                            onMarkRead(latest)
                                        }
                                    },
                                    onLongPress = {
                                        actionTargetRule = currentRule
                                    }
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
                                text = rule.title,
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (unread > 0) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA855F7)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (unread > 99) "99" else unread.toString(),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }

                    // Expanded Inline Perspective Comments Bar (Image 3)
                    AnimatedVisibility(visible = isExpanded) {
                        LaunchedEffect(rule.comments.size) {
                            if (rule.unreadCountFor(viewerUserId) > 0) {
                                onMarkRead(rule)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF15092D))
                                .border(1.2.dp, Color(0xFF4C1D95), RoundedCornerShape(20.dp))
                                .padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (rule.comments.isEmpty()) {
                                    Text(
                                        text = "No comments yet. Write below!",
                                        color = Color(0xFF64748B),
                                        fontSize = 12.5.sp
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rule.comments.forEach { comment ->
                                            val isMine = (comment.senderUserId == viewerUserId)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                                verticalAlignment = Alignment.Bottom
                                            ) {
                                                if (isMine && comment.dateLabel.isNotBlank()) {
                                                    Text(
                                                        text = comment.dateLabel,
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 11.5.sp,
                                                        modifier = Modifier.padding(end = 8.dp, bottom = 4.dp)
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .widthIn(max = 220.dp)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                topStart = 16.dp,
                                                                topEnd = 16.dp,
                                                                bottomStart = if (isMine) 16.dp else 4.dp,
                                                                bottomEnd = if (isMine) 4.dp else 16.dp
                                                            )
                                                        )
                                                        .background(if (isMine) Color(0xFFE5E7EB) else Color(0xFF34186B))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                                ) {
                                                    Text(
                                                        text = comment.text,
                                                        color = if (isMine) Color(0xFF111827) else Color.White,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                if (!isMine && comment.dateLabel.isNotBlank()) {
                                                    Text(
                                                        text = comment.dateLabel,
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 11.5.sp,
                                                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Comment Input Row with oval purple Send button (Image 3)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF0A0418))
                                            .border(1.dp, Color(0xFF6B21A8), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        BasicTextField(
                                            value = commentDraft,
                                            onValueChange = { commentDraft = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                                            modifier = Modifier.fillMaxWidth(),
                                            decorationBox = { inner ->
                                                if (commentDraft.isEmpty()) Text("write comment...", color = Color(0xFF64748B), fontSize = 12.5.sp)
                                                inner()
                                            }
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(19.dp))
                                            .background(Color(0xFF8B5CF6))
                                            .clickable {
                                                val clean = commentDraft.trim()
                                                if (clean.isNotEmpty()) {
                                                    onAddComment(rule.ruleId, clean)
                                                    commentDraft = ""
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send Comment",
                                            tint = Color(0xFF1E1B4B),
                                            modifier = Modifier.size(18.dp)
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

    // 1-Second Long Press Dialog: Edit / Delete / Cancel
    if (actionTargetRule != null) {
        val target = actionTargetRule!!
        AlertDialog(
            onDismissRequest = { actionTargetRule = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Manage Sentence", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("\"${target.title}\"", color = Color(0xFFCBD5E1), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    editTargetRule = target
                    editRuleText = target.title
                    actionTargetRule = null
                }) {
                    Text("Edit", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteRule(target.ruleId)
                        if (expandedRuleId == target.ruleId) expandedRuleId = null
                        actionTargetRule = null
                    }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { actionTargetRule = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }

    if (editTargetRule != null) {
        val target = editTargetRule!!
        AlertDialog(
            onDismissRequest = { editTargetRule = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Edit Sentence", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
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
                        value = editRuleText,
                        onValueChange = { editRuleText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = editRuleText.trim()
                    if (clean.isNotEmpty()) onUpdateRule(target.ruleId, clean)
                    editTargetRule = null
                }) {
                    Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editTargetRule = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

/**
 * Check Sentences Section (Requirements 2 & 3):
 * Identical sentence pills + 1s long press Edit/Delete/Cancel as Discipline,
 * WITHOUT inline comments when tapped.
 */
@Composable
private fun CheckRulesSectionView(
    rules: List<com.vni.app.ui.joint.JointCheckRule>,
    onUpdateRule: (ruleId: String, newTitle: String) -> Unit,
    onUpdateRuleNotes: (ruleId: String, newNotes: String) -> Unit = { _, _ -> },
    onDeleteRule: (ruleId: String) -> Unit
) {
    var actionTargetRule by remember { mutableStateOf<com.vni.app.ui.joint.JointCheckRule?>(null) }
    var editTargetRule by remember { mutableStateOf<com.vni.app.ui.joint.JointCheckRule?>(null) }
    var editRuleText by remember { mutableStateOf("") }
    var expandedRuleIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minFiller = (maxHeight * 0.72f).coerceAtLeast(180.dp)
        if (rules.isEmpty()) {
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
                            text = "No check headings yet.\nTap + New below to add one.",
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(rules, key = { it.ruleId }) { rule ->
                    val currentRule by rememberUpdatedState(rule)
                    val isExpanded = rule.ruleId in expandedRuleIds
                    var noteDraft by remember(rule.ruleId) { mutableStateOf(rule.notes) }
                    LaunchedEffect(rule.notes) {
                        if (rule.notes != noteDraft) noteDraft = rule.notes
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF14082D), Color(0xFF0E0521))))
                            .border(
                                width = if (isExpanded) 1.6.dp else 1.3.dp,
                                color = if (isExpanded) Color(0xFFE879F9) else Color(0xFF7C3AED),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(rule.ruleId) {
                                    detectTapGestures(
                                        onTap = {
                                            expandedRuleIds = if (currentRule.ruleId in expandedRuleIds) {
                                                expandedRuleIds - currentRule.ruleId
                                            } else {
                                                expandedRuleIds + currentRule.ruleId
                                            }
                                        },
                                        onLongPress = { actionTargetRule = currentRule }
                                    )
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.title,
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (!isExpanded && rule.notes.isNotBlank()) {
                                    Text(
                                        text = rule.notes.lines().firstOrNull()?.take(48) ?: "",
                                        color = Color(0xFFA78BFA),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (isExpanded) "▲" else "▼",
                                color = if (isExpanded) Color(0xFFE879F9) else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(animationSpec = tween(220)) + fadeIn(),
                            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut()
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
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 76.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0A0418))
                                        .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    BasicTextField(
                                        value = noteDraft,
                                        onValueChange = { updated ->
                                            noteDraft = updated
                                            onUpdateRuleNotes(currentRule.ruleId, updated)
                                        },
                                        textStyle = TextStyle(
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp
                                        ),
                                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                                        modifier = Modifier.fillMaxWidth(),
                                        decorationBox = { inner ->
                                            if (noteDraft.isEmpty()) {
                                                Text(
                                                    text = "Write notes for this check item...",
                                                    color = Color(0xFF64748B),
                                                    fontSize = 13.5.sp
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    val fillerH = if (rules.size <= 5) minFiller * 0.78f else 90.dp
                    Spacer(Modifier.height(fillerH))
                }
            }
        }
    }

    if (actionTargetRule != null) {
        val target = actionTargetRule!!
        AlertDialog(
            onDismissRequest = { actionTargetRule = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Manage Sentence", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("\"${target.title}\"", color = Color(0xFFCBD5E1), fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    editTargetRule = target
                    editRuleText = target.title
                    actionTargetRule = null
                }) {
                    Text("Edit", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteRule(target.ruleId)
                        actionTargetRule = null
                    }) {
                        Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { actionTargetRule = null }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }

    if (editTargetRule != null) {
        val target = editTargetRule!!
        AlertDialog(
            onDismissRequest = { editTargetRule = null },
            containerColor = Color(0xFF14082D),
            title = { Text("Edit Sentence", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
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
                        value = editRuleText,
                        onValueChange = { editRuleText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = editRuleText.trim()
                    if (clean.isNotEmpty()) onUpdateRule(target.ruleId, clean)
                    editTargetRule = null
                }) {
                    Text("Save", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editTargetRule = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

private object LocalCheckRulesStore {
    private const val PREF_NAME = "vni_local_check_rules"

    fun loadRules(context: android.content.Context): List<com.vni.app.ui.joint.JointCheckRule> {
        val raw = context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .getString("rules_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                com.vni.app.ui.joint.JointCheckRule(
                    ruleId = o.optString("ruleId"),
                    title = o.optString("title"),
                    createdByUserId = o.optString("createdByUserId"),
                    createdAt = o.optLong("createdAt", 0L),
                    notes = o.optString("notes", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save(context: android.content.Context, list: List<com.vni.app.ui.joint.JointCheckRule>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("ruleId", r.ruleId)
                put("title", r.title)
                put("createdByUserId", r.createdByUserId)
                put("createdAt", r.createdAt)
                put("notes", r.notes)
            })
        }
        context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putString("rules_json", arr.toString()).apply()
        com.vni.app.data.PersistentStorageManager.backupData(context)
    }

    fun addRule(context: android.content.Context, title: String): List<com.vni.app.ui.joint.JointCheckRule> {
        val next = loadRules(context) + com.vni.app.ui.joint.JointCheckRule(
            ruleId = "lchk_${System.currentTimeMillis()}",
            title = title,
            createdByUserId = "owner_self",
            createdAt = System.currentTimeMillis()
        )
        save(context, next)
        return next
    }

    fun updateRule(context: android.content.Context, ruleId: String, newTitle: String): List<com.vni.app.ui.joint.JointCheckRule> {
        val next = loadRules(context).map { if (it.ruleId == ruleId) it.copy(title = newTitle) else it }
        save(context, next)
        return next
    }

    fun updateRuleNotes(context: android.content.Context, ruleId: String, newNotes: String): List<com.vni.app.ui.joint.JointCheckRule> {
        val next = loadRules(context).map { if (it.ruleId == ruleId) it.copy(notes = newNotes) else it }
        save(context, next)
        return next
    }

    fun deleteRule(context: android.content.Context, ruleId: String): List<com.vni.app.ui.joint.JointCheckRule> {
        val next = loadRules(context).filterNot { it.ruleId == ruleId }
        save(context, next)
        return next
    }
}
