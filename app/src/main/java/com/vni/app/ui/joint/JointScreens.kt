package com.vni.app.ui.joint

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.vni.app.data.model.MotiveHeading
import com.vni.app.data.model.NoteCategory
import com.vni.app.data.model.NoteTopic
import com.vni.app.data.model.Task
import com.vni.app.ui.home.TimeSliderBottomCard
import com.vni.app.ui.home.v2.NotesV2Screen
import com.vni.app.ui.updates.AppUpdatesDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun JointModeRootScreen(
    session: AuthSession,
    motiveHeadings: List<MotiveHeading>,
    notificationsEnabled: Boolean,
    onToggleNotifications: () -> Unit,
    onBackToPastAppForOwner: (() -> Unit)? = null,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var allUsers by remember { mutableStateOf<List<JointUser>>(emptyList()) }
    var incomingRequests by remember { mutableStateOf<List<JointRequest>>(emptyList()) }
    var sentTargetIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var myJointAccounts by remember(session.userId) {
        mutableStateOf(JointRepository.loadCachedJointAccounts(context, session.userId))
    }
    var selectedJointId by remember(session.userId) {
        mutableStateOf(myJointAccounts.firstOrNull()?.jointId)
    }
    var jointTasks by remember { mutableStateOf<List<JointTask>>(emptyList()) }
    var jointNotices by remember { mutableStateOf<List<JointNotice>>(emptyList()) }
    var jointChatCategories by remember { mutableStateOf<List<JointChatCategory>>(emptyList()) }
    var jointTargets by remember { mutableStateOf<Map<String, JointTarget>>(emptyMap()) }
    var jointDayNotes by remember { mutableStateOf<Map<String, JointDayNote>>(emptyMap()) }
    var planCategories by remember { mutableStateOf(listOf("Primary", "Secondary", "Eventually")) }
    var planTasks by remember { mutableStateOf<List<JointPlanTaskItem>>(emptyList()) }
    var remoteSentences by remember { mutableStateOf<List<JointSentenceCategory>>(emptyList()) }
    var remoteDisciplineRules by remember { mutableStateOf<List<JointDisciplineRule>>(emptyList()) }
    var remoteCheckRules by remember { mutableStateOf<List<JointCheckRule>>(emptyList()) }
    var remoteSleepLogs by remember { mutableStateOf<Map<String, JointSleepLog>>(emptyMap()) }
    var jointCompletedNotices by remember { mutableStateOf<List<JointCompletedNotice>>(emptyList()) }
    var remoteJointNotes by remember { mutableStateOf<List<NoteCategory>>(emptyList()) }
    var remoteNotesNodeExists by remember { mutableStateOf(false) }
    var userNotes by remember(session.userId) {
        mutableStateOf(JointRepository.loadUserNotes(context, session.userId))
    }

    var showUsersModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var showUpdatesModal by remember { mutableStateOf(false) }
    var showAddTaskModal by remember { mutableStateOf(false) }
    var showAddNoticeModal by remember { mutableStateOf(false) }
    var showJointCalendar by remember { mutableStateOf(false) }
    var showJointPlanOverlay by remember { mutableStateOf(false) }
    var showChatOverlay by remember { mutableStateOf(false) }
    var showSentencesOverlay by remember { mutableStateOf(false) }
    var isGlobalSidebarOpen by remember { mutableStateOf(false) }
    var returnToHomeTrigger by remember { mutableIntStateOf(0) }
    var activeHomePagerPage by remember { mutableIntStateOf(1) }
    var homePagerStepBack by remember { mutableStateOf<(() -> Unit)?>(null) }
    var calendarStepBack by remember { mutableStateOf<(() -> Unit)?>(null) }
    var chatStepBack by remember { mutableStateOf<(() -> Unit)?>(null) }
    var sentencesStepBack by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Subscribe to users, requests, and joint accounts from Firebase RTDB
    DisposableEffect(session.userId) {
        val usersListener = JointRepository.observeUsers { allUsers = it }
        val reqListener = JointRepository.observeIncomingRequests(session.userId) { incomingRequests = it }
        val sentListener = JointRepository.observeSentRequests(session.userId) { sentTargetIds = it }
        val jointsListener = JointRepository.observeMyJointAccounts(session.userId) { list ->
            if (list.isNotEmpty() || JointSyncManager.isNetworkAvailable(context)) {
                myJointAccounts = list
                if (list.isNotEmpty()) {
                    JointRepository.saveCachedJointAccounts(context, session.userId, list)
                }
                if (selectedJointId == null && list.isNotEmpty()) {
                    selectedJointId = list.first().jointId
                } else if (selectedJointId != null && list.none { it.jointId == selectedJointId }) {
                    selectedJointId = list.firstOrNull()?.jointId
                }
            }
        }
        onDispose {
            JointRepository.removeUsersObserver(usersListener)
            JointRepository.removeIncomingRequestsObserver(session.userId, reqListener)
            JointRepository.removeSentRequestsObserver(session.userId, sentListener)
            JointRepository.removeJointAccountsObserver(jointsListener)
        }
    }

    val activeJointAccount = remember(myJointAccounts, selectedJointId) {
        myJointAccounts.firstOrNull { it.jointId == selectedJointId } ?: myJointAccounts.firstOrNull()
    }

    // Subscribe to tasks, notices, chats, targets, day notes, plan catalog, and sentences for active joint account
    val currentNotifsEnabled by rememberUpdatedState(notificationsEnabled)
    DisposableEffect(activeJointAccount?.jointId) {
        val jointAcc = activeJointAccount
        val jId = jointAcc?.jointId
        if (jointAcc != null && jId != null) {
            // Hydrate offline downloaded cache if present (Requirement 10)
            JointRepository.loadOfflineJointCacheJson(context, session.userId, jId)?.let { cached ->
                val cTasks = mutableListOf<JointTask>()
                cached.optJSONArray("tasks")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        cTasks.add(
                            JointTask(
                                taskId = o.optString("taskId"),
                                dateKey = o.optString("dateKey"),
                                assignedUserId = o.optString("assignedUserId"),
                                title = o.optString("title"),
                                targetMinutes = o.optInt("targetMinutes", 30),
                                spentMinutes = o.optInt("spentMinutes", 0),
                                progressPct = o.optInt("progressPct", 0),
                                createdAt = o.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
                if (cTasks.isNotEmpty() && jointTasks.isEmpty()) jointTasks = cTasks

                val cNotices = mutableListOf<JointNotice>()
                cached.optJSONArray("notices")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        cNotices.add(
                            JointNotice(
                                noticeId = o.optString("noticeId"),
                                title = o.optString("title"),
                                dateText = o.optString("dateText"),
                                createdByUserId = o.optString("createdByUserId"),
                                assignedUserId = o.optString("assignedUserId"),
                                createdAt = o.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
                if (cNotices.isNotEmpty() && jointNotices.isEmpty()) jointNotices = cNotices

                val cCompNotices = mutableListOf<JointCompletedNotice>()
                cached.optJSONArray("completedNotices")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        cCompNotices.add(
                            JointCompletedNotice(
                                noticeId = o.optString("noticeId"),
                                title = o.optString("title"),
                                dateKey = o.optString("dateKey"),
                                completedByUserId = o.optString("completedByUserId"),
                                assignedUserId = o.optString("assignedUserId"),
                                createdAt = o.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
                if (cCompNotices.isNotEmpty() && jointCompletedNotices.isEmpty()) jointCompletedNotices = cCompNotices

                cached.optJSONArray("planCategories")?.let { arr ->
                    val cats = (0 until arr.length()).map { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                    if (cats.isNotEmpty()) planCategories = cats
                }
                cached.optJSONArray("planTasks")?.let { arr ->
                    val pts = (0 until arr.length()).map { idx ->
                        val o = arr.getJSONObject(idx)
                        JointPlanTaskItem(
                            id = o.optString("id"),
                            categoryName = o.optString("categoryName"),
                            name = o.optString("name"),
                            defaultMinutes = o.optInt("defaultMinutes", 45)
                        )
                    }
                    if (pts.isNotEmpty() && planTasks.isEmpty()) planTasks = pts
                }
                cached.optJSONArray("targets")?.let { arr ->
                    val tgMap = mutableMapOf<String, JointTarget>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val k = o.optString("dateKey")
                        if (k.isNotBlank()) tgMap[k] = JointTarget(k, o.optString("title"), o.optString("createdByUserId"), o.optLong("updatedAt", 0L))
                    }
                    if (tgMap.isNotEmpty() && jointTargets.isEmpty()) jointTargets = tgMap
                }
                cached.optJSONArray("dayNotes")?.let { arr ->
                    val dnMap = mutableMapOf<String, JointDayNote>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val k = o.optString("dateKey")
                        if (k.isNotBlank()) dnMap[k] = JointDayNote(k, o.optString("note"), o.optLong("updatedAt", 0L))
                    }
                    if (dnMap.isNotEmpty() && jointDayNotes.isEmpty()) jointDayNotes = dnMap
                }
                cached.optJSONArray("sentences")?.let { arr ->
                    val scs = (0 until arr.length()).map { idx ->
                        val o = arr.getJSONObject(idx)
                        val sArr = o.optJSONArray("sentences") ?: org.json.JSONArray()
                        JointSentenceCategory(
                            categoryId = o.optString("categoryId"),
                            ownerUserId = o.optString("ownerUserId"),
                            name = o.optString("name"),
                            sentences = (0 until sArr.length()).map { j -> sArr.optString(j) },
                            updatedAt = o.optLong("updatedAt", 0L)
                        )
                    }
                    if (scs.isNotEmpty() && remoteSentences.isEmpty()) remoteSentences = scs
                }
                cached.optJSONArray("disciplineRules")?.let { arr ->
                    val drs = (0 until arr.length()).map { idx ->
                        val o = arr.getJSONObject(idx)
                        JointDisciplineRule(
                            ruleId = o.optString("ruleId"),
                            title = o.optString("title"),
                            createdByUserId = o.optString("createdByUserId"),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    }
                    if (drs.isNotEmpty() && remoteDisciplineRules.isEmpty()) remoteDisciplineRules = drs
                }
                cached.optJSONArray("checkRules")?.let { arr ->
                    val crs = (0 until arr.length()).map { idx ->
                        val o = arr.getJSONObject(idx)
                        JointCheckRule(
                            ruleId = o.optString("ruleId"),
                            title = o.optString("title"),
                            createdByUserId = o.optString("createdByUserId"),
                            createdAt = o.optLong("createdAt", 0L),
                            notes = o.optString("notes", "")
                        )
                    }
                    if (crs.isNotEmpty() && remoteCheckRules.isEmpty()) remoteCheckRules = crs
                }

                val cSleep = mutableMapOf<String, JointSleepLog>()
                cached.optJSONArray("sleepLogs")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val sl = JointSleepLog(
                            dateKey = o.optString("dateKey"),
                            userId = o.optString("userId"),
                            wakeUpTime = o.optString("wakeUpTime"),
                            sleepTime = o.optString("sleepTime"),
                            updatedAt = o.optLong("updatedAt", 0L)
                        )
                        if (sl.dateKey.isNotBlank() && sl.userId.isNotBlank()) cSleep[sl.key()] = sl
                    }
                }
                if (cSleep.isNotEmpty() && remoteSleepLogs.isEmpty()) remoteSleepLogs = cSleep

                cached.optJSONArray("notes")?.let { arr ->
                    val cNotesList = (0 until arr.length()).map { idx ->
                        val obj = arr.getJSONObject(idx)
                        val tArr = obj.optJSONArray("topics") ?: org.json.JSONArray()
                        val topics = (0 until tArr.length()).map { j ->
                            val tObj = tArr.getJSONObject(j)
                            NoteTopic(
                                id = tObj.optLong("id", System.currentTimeMillis() + j),
                                title = tObj.optString("title", ""),
                                content = tObj.optString("content", ""),
                                formatType = tObj.optString("formatType", "POINTS"),
                                timestamp = tObj.optLong("timestamp", 0L)
                            )
                        }
                        NoteCategory(
                            id = obj.optLong("id", System.currentTimeMillis() + idx),
                            section = obj.optString("section", "GENERAL"),
                            name = obj.optString("name", ""),
                            topics = topics
                        )
                    }
                    if (cNotesList.isNotEmpty() && remoteJointNotes.isEmpty()) {
                        remoteJointNotes = cNotesList
                        remoteNotesNodeExists = true
                    }
                }
            }
            JointSyncManager.saveLastKnownJointMeta(context, session.userId, jId, jointAcc.sharedGoogleEmail)
            JointRepository.keepJointAccountSynced(jId)
            val taskListener = JointRepository.observeJointTasks(jId) { list ->
                jointTasks = list
                JointPartnerNotifier.checkPartnerTasks(context, jointAcc, session.userId, list, currentNotifsEnabled)
            }
            val noticeListener = JointRepository.observeJointNotices(jId) { list ->
                jointNotices = list
                JointPartnerNotifier.checkPartnerNotices(context, jointAcc, session.userId, list, currentNotifsEnabled)
            }
            val completedNoticeListener = JointRepository.observeJointCompletedNotices(jId) { list ->
                jointCompletedNotices = list
            }
            val chatListener = JointRepository.observeJointChatCategories(jId) { list ->
                jointChatCategories = list
                JointPartnerNotifier.checkPartnerChatMessages(context, jointAcc, session.userId, list, currentNotifsEnabled)
            }
            val targetListener = JointRepository.observeJointTargets(jId) { jointTargets = it }
            val dayNotesListener = JointRepository.observeJointDayNotes(jId) { map ->
                jointDayNotes = map
                JointPartnerNotifier.checkPartnerDayNotes(context, jointAcc, session.userId, map, currentNotifsEnabled)
            }
            val planListener = JointRepository.observeJointPlanCatalog(jId) { cats, items ->
                planCategories = cats
                planTasks = items
            }
            val sentencesListener = JointRepository.observeJointSentences(jointAcc) { list ->
                remoteSentences = list
                JointPartnerNotifier.checkPartnerSentences(context, jointAcc, session.userId, list, currentNotifsEnabled)
            }
            val disciplineListener = JointRepository.observeJointDisciplineRules(jId) { rules ->
                remoteDisciplineRules = rules
                JointPartnerNotifier.checkPartnerDiscipline(context, jointAcc, session.userId, rules, currentNotifsEnabled)
            }
            val checkListener = JointRepository.observeJointCheckRules(jId) { rules ->
                remoteCheckRules = rules
            }
            val sleepListener = JointRepository.observeJointSleepLogs(jId) { logs ->
                remoteSleepLogs = logs
            }
            val notesListener = JointRepository.observeJointNotes(jId) { notesList, remoteExists, updBy, updAt ->
                remoteJointNotes = notesList
                remoteNotesNodeExists = remoteExists
                JointPartnerNotifier.checkPartnerNotes(context, jointAcc, session.userId, notesList, updBy, updAt, currentNotifsEnabled)
                // One-time migration if this user had local custom notes prior to shared notes sync
                if (!remoteExists) {
                    val migPrefs = context.getSharedPreferences("vni_joint_notes_mig", android.content.Context.MODE_PRIVATE)
                    val migKey = "mig_${session.userId}_$jId"
                    if (!migPrefs.getBoolean(migKey, false)) {
                        migPrefs.edit().putBoolean(migKey, true).apply()
                        val localCustom = JointRepository.loadUserNotes(context, session.userId)
                            .filter { it.section.equals("GENERAL", ignoreCase = true) }
                            .filter { it.name != "NOTES" || it.topics.any { t -> t.content.isNotBlank() } }
                        localCustom.forEach { cat ->
                            JointSyncManager.stageNoteCategoryUpsert(context, session.userId, jId, cat)
                        }
                    }
                }
            }
            val connManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val netCallback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    JointSyncManager.flushAllQueuesForUser(context, session.userId)
                }
            }
            try {
                connManager?.registerDefaultNetworkCallback(netCallback)
            } catch (_: Exception) { }
            onDispose {
                try { connManager?.unregisterNetworkCallback(netCallback) } catch (_: Exception) { }
                JointRepository.removeJointTasksObserver(jId, taskListener)
                JointRepository.removeJointNoticesObserver(jId, noticeListener)
                JointRepository.removeJointCompletedNoticesObserver(jId, completedNoticeListener)
                JointRepository.removeJointChatObserver(jId, chatListener)
                JointRepository.removeJointTargetsObserver(jId, targetListener)
                JointRepository.removeJointDayNotesObserver(jId, dayNotesListener)
                JointRepository.removeJointPlanCatalogObserver(jId, planListener)
                JointRepository.removeJointSentencesObserver(jId, sentencesListener)
                JointRepository.removeJointDisciplineObserver(jId, disciplineListener)
                JointRepository.removeJointCheckObserver(jId, checkListener)
                JointRepository.removeJointSleepLogsObserver(jId, sleepListener)
                JointRepository.removeJointNotesObserver(jId, notesListener)
            }
        } else {
            jointTasks = emptyList()
            jointNotices = emptyList()
            jointCompletedNotices = emptyList()
            jointChatCategories = emptyList()
            jointTargets = emptyMap()
            jointDayNotes = emptyMap()
            remoteSentences = emptyList()
            remoteDisciplineRules = emptyList()
            remoteCheckRules = emptyList()
            remoteSleepLogs = emptyMap()
            remoteJointNotes = emptyList()
            remoteNotesNodeExists = false
            onDispose { }
        }
    }

    val syncRevision = JointSyncManager.revisionState.intValue
    val pendingMutations = remember(syncRevision, session.userId, activeJointAccount?.jointId) {
        val jId = activeJointAccount?.jointId
        if (jId != null) JointSyncManager.loadMutations(context, session.userId, jId)
        else PendingJointMutations()
    }
    val pendingSyncCount = pendingMutations.count()

    val effectiveTasks = remember(jointTasks, pendingMutations) {
        JointSyncManager.overlayTasks(jointTasks, pendingMutations)
    }
    val effectiveNotices = remember(jointNotices, pendingMutations) {
        JointSyncManager.overlayNotices(jointNotices, pendingMutations)
    }
    val effectivePlanCategories = remember(planCategories, pendingMutations) {
        JointSyncManager.overlayPlanCategories(planCategories, pendingMutations)
    }
    val effectivePlanTasks = remember(planTasks, pendingMutations) {
        JointSyncManager.overlayPlanTasks(planTasks, pendingMutations)
    }
    val effectiveTargets = remember(jointTargets, pendingMutations) {
        JointSyncManager.overlayTargets(jointTargets, pendingMutations)
    }
    val effectiveDayNotes = remember(jointDayNotes, pendingMutations) {
        JointSyncManager.overlayDayNotes(jointDayNotes, pendingMutations)
    }
    val effectiveSentences = remember(remoteSentences, pendingMutations) {
        JointSyncManager.overlaySentenceCategories(remoteSentences, pendingMutations)
    }
    val effectiveDisciplineRules = remember(remoteDisciplineRules, pendingMutations) {
        JointSyncManager.overlayDisciplineRules(remoteDisciplineRules, pendingMutations)
    }
    val effectiveCheckRules = remember(remoteCheckRules, pendingMutations) {
        JointSyncManager.overlayCheckRules(remoteCheckRules, pendingMutations)
    }
    val effectiveSleepLogs = remember(remoteSleepLogs, pendingMutations) {
        JointSyncManager.overlaySleepLogs(remoteSleepLogs, pendingMutations)
    }
    val effectiveCompletedNotices = remember(jointCompletedNotices, pendingMutations) {
        JointSyncManager.overlayCompletedNotices(jointCompletedNotices, pendingMutations)
    }
    val effectiveSharedNotes = remember(remoteJointNotes, remoteNotesNodeExists, userNotes, pendingMutations) {
        val overlaid = JointSyncManager.overlayNoteCategories(remoteJointNotes, pendingMutations)
        if (overlaid.isNotEmpty() || remoteNotesNodeExists || pendingMutations.deletedNoteCategoryIds.isNotEmpty()) {
            overlaid
        } else {
            userNotes.filter { it.section.equals("GENERAL", ignoreCase = true) }
        }
    }

    // Automatically mirror live paired data to device offline cache so app launches cleanly without internet (Requirement 6)
    LaunchedEffect(
        activeJointAccount?.jointId,
        jointTasks, jointNotices, jointCompletedNotices,
        planCategories, planTasks, jointTargets, jointDayNotes,
        remoteSentences, remoteDisciplineRules, remoteCheckRules, remoteSleepLogs, remoteJointNotes
    ) {
        val jId = activeJointAccount?.jointId ?: return@LaunchedEffect
        JointRepository.saveOfflineLiveSnapshot(
            context = context,
            userId = session.userId,
            jointId = jId,
            tasks = jointTasks,
            notices = jointNotices,
            completedNotices = jointCompletedNotices,
            planCategories = planCategories,
            planTasks = planTasks,
            targets = jointTargets,
            dayNotes = jointDayNotes,
            sentenceCategories = remoteSentences,
            disciplineRules = remoteDisciplineRules,
            checkRules = remoteCheckRules,
            sleepLogs = remoteSleepLogs,
            sharedNotes = remoteJointNotes
        )
    }

    val triggerSendSync: () -> Unit = {
        val acc = activeJointAccount
        if (acc == null) {
            Toast.makeText(context, "Connect with a partner first", Toast.LENGTH_SHORT).show()
        } else {
            JointSyncManager.flushPendingToFirebase(
                context = context,
                userId = session.userId,
                jointAccount = acc,
                effectiveTasks = effectiveTasks,
                effectiveNotices = effectiveNotices,
                effectivePlanCategories = effectivePlanCategories,
                effectivePlanTasks = effectivePlanTasks,
                effectiveTargets = effectiveTargets,
                effectiveDayNotes = effectiveDayNotes,
                effectiveSentences = effectiveSentences,
                effectiveDisciplineRules = effectiveDisciplineRules,
                effectiveSleepLogs = effectiveSleepLogs,
                effectiveCompletedNotices = effectiveCompletedNotices,
                personalNotes = effectiveSharedNotes
            ) { _, _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Automatic 23:00 (11:00 PM) daily self-sync check while app is open
    LaunchedEffect(activeJointAccount?.jointId, pendingSyncCount) {
        val acc = activeJointAccount ?: return@LaunchedEffect
        while (true) {
            val cal = Calendar.getInstance()
            val todayKey = JointCrypto.todayDateKey()
            if (cal.get(Calendar.HOUR_OF_DAY) >= 23 && JointSyncManager.getLastAutoSyncDate(context) != todayKey) {
                JointSyncManager.flushPendingToFirebase(
                    context = context,
                    userId = session.userId,
                    jointAccount = acc,
                    effectiveTasks = effectiveTasks,
                    effectiveNotices = effectiveNotices,
                    effectivePlanCategories = effectivePlanCategories,
                    effectivePlanTasks = effectivePlanTasks,
                    effectiveTargets = effectiveTargets,
                    effectiveDayNotes = effectiveDayNotes,
                    effectiveSentences = effectiveSentences,
                    effectiveDisciplineRules = effectiveDisciplineRules,
                    effectiveSleepLogs = effectiveSleepLogs,
                    effectiveCompletedNotices = effectiveCompletedNotices,
                    personalNotes = effectiveSharedNotes
                )
                JointSyncManager.markAutoSyncDoneToday(context, todayKey)
            }
            delay(60_000L)
        }
    }

    val tickerState = rememberJointSentenceTicker(activeJointAccount, effectiveSentences)

    val totalUnreadMessages = remember(jointChatCategories, session.userId) {
        jointChatCategories.sumOf { it.unreadCountFor(session.userId) }
    }

    if (onBackToPastAppForOwner != null) {
        BackHandler(
            enabled = !showUsersModal && !showSettingsModal && !showAddTaskModal && !showAddNoticeModal &&
                !showJointCalendar && !showJointPlanOverlay && !showChatOverlay && !showSentencesOverlay
        ) {
            onBackToPastAppForOwner()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .statusBarsPadding()
    ) {
        if (activeJointAccount == null) {
            // ── Image 1: Initial Connect with Friend Guidance Screen ──
            ConnectFriendGuideScreen(
                incomingRequestsCount = incomingRequests.size,
                hasPendingOrOwnerBack = onBackToPastAppForOwner != null,
                onBackToPastApp = onBackToPastAppForOwner,
                onOpenUsers = { showUsersModal = true },
                onOpenSettings = { showSettingsModal = true }
            )
        } else {
            // ── Image 3 + Notes (Left) + Notices & Chat (Right): Active Joint Account Workspace ──
            JointWorkspaceScreen(
                session = session,
                jointAccount = activeJointAccount,
                jointTasks = effectiveTasks,
                jointNotices = effectiveNotices,
                disciplineRules = effectiveDisciplineRules,
                checkRules = effectiveCheckRules,
                sleepLogs = effectiveSleepLogs,
                unreadChatCount = totalUnreadMessages,
                userNotes = effectiveSharedNotes,
                tickerState = tickerState,
                pendingSyncCount = pendingSyncCount,
                returnToHomeTrigger = returnToHomeTrigger,
                notificationsEnabled = notificationsEnabled,
                pendingRequestsCount = incomingRequests.size,
                onToggleNotifications = onToggleNotifications,
                onOpenUsers = { showUsersModal = true },
                onSendSync = triggerSendSync,
                onOpenSettings = { showSettingsModal = true },
                onOpenSentences = { showSentencesOverlay = true },
                onOpenAddTask = { showAddTaskModal = true },
                onOpenAddNotice = { showAddNoticeModal = true },
                onSaveSleepLog = { targetDateKey, wake, sleep ->
                    JointSyncManager.stageSleepLog(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        log = JointSleepLog(
                            dateKey = targetDateKey,
                            userId = session.userId,
                            wakeUpTime = wake,
                            sleepTime = sleep
                        )
                    )
                },
                onAddDisciplineRule = { title ->
                    JointSyncManager.stageDisciplineRuleUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        rule = JointDisciplineRule(
                            title = title,
                            createdByUserId = session.userId,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                },
                onUpdateDisciplineRule = { ruleId, newTitle ->
                    val existing = effectiveDisciplineRules.firstOrNull { it.ruleId == ruleId }
                        ?: JointDisciplineRule(ruleId = ruleId, createdByUserId = session.userId)
                    JointSyncManager.stageDisciplineRuleUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        rule = existing.copy(title = newTitle)
                    )
                },
                onDeleteDisciplineRule = { ruleId ->
                    JointSyncManager.stageDisciplineRuleDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        ruleId = ruleId,
                        existsRemotely = remoteDisciplineRules.any { it.ruleId == ruleId }
                    )
                },
                onAddDisciplineComment = { ruleId, commentText ->
                    val targetRule = effectiveDisciplineRules.firstOrNull { it.ruleId == ruleId }
                    if (targetRule != null && ruleId.startsWith("loc_dr_")) {
                        // Ensure local rule exists on RTDB before writing comment
                        JointRepository.writeJointDisciplineRuleDirect(activeJointAccount.jointId, targetRule)
                    }
                    JointRepository.addJointDisciplineComment(
                        jointId = activeJointAccount.jointId,
                        ruleId = ruleId,
                        senderUserId = session.userId,
                        senderName = activeJointAccount.getMyFixedName(session.userId),
                        text = commentText
                    )
                },
                onMarkDisciplineRuleRead = { rule ->
                    JointRepository.markDisciplineCommentsRead(
                        jointId = activeJointAccount.jointId,
                        rule = rule,
                        viewerUserId = session.userId
                    )
                },
                onAddCheckRule = { title ->
                    JointSyncManager.stageCheckRuleUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        rule = JointCheckRule(
                            title = title,
                            createdByUserId = session.userId,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                },
                onUpdateCheckRule = { ruleId, newTitle ->
                    val existing = effectiveCheckRules.firstOrNull { it.ruleId == ruleId }
                        ?: JointCheckRule(ruleId = ruleId, createdByUserId = session.userId)
                    JointSyncManager.stageCheckRuleUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        rule = existing.copy(title = newTitle)
                    )
                },
                onUpdateCheckRuleNotes = { ruleId, newNotes ->
                    val existing = effectiveCheckRules.firstOrNull { it.ruleId == ruleId }
                        ?: JointCheckRule(ruleId = ruleId, createdByUserId = session.userId)
                    JointSyncManager.stageCheckRuleUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        rule = existing.copy(notes = newNotes)
                    )
                },
                onDeleteCheckRule = { ruleId ->
                    JointSyncManager.stageCheckRuleDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        ruleId = ruleId,
                        existsRemotely = remoteCheckRules.any { it.ruleId == ruleId }
                    )
                },
                onStageTaskProgress = { task, newMins, newPct ->
                    JointSyncManager.stageTaskProgressUpdate(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        currentTask = task,
                        spentMinutes = newMins,
                        progressPct = newPct
                    )
                },
                onStageTaskDelete = { task ->
                    JointSyncManager.stageTaskDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        taskId = task.taskId,
                        existsRemotely = jointTasks.any { it.taskId == task.taskId }
                    )
                },
                onCompleteNotice = { notice ->
                    JointSyncManager.stageNoticeComplete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        notice = notice,
                        existsRemotely = jointNotices.any { it.noticeId == notice.noticeId }
                    )
                    Toast.makeText(context, "Notice completed & moved to Calendar", Toast.LENGTH_SHORT).show()
                },
                onUpdateNotice = { updatedNotice ->
                    JointSyncManager.stageNoticeUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        notice = updatedNotice
                    )
                    Toast.makeText(context, "Notice updated", Toast.LENGTH_SHORT).show()
                },
                onDeleteNoticeOnly = { noticeId ->
                    JointSyncManager.stageNoticeDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        noticeId = noticeId,
                        existsRemotely = jointNotices.any { it.noticeId == noticeId }
                    )
                    Toast.makeText(context, "Notice deleted", Toast.LENGTH_SHORT).show()
                },
                onPagerPageChanged = { activeHomePagerPage = it },
                onRegisterHomeBackStep = { homePagerStepBack = it },
                onOpenChat = { showChatOverlay = true },
                onOpenCalendar = { showJointCalendar = true },
                onOpenPlan = { showJointPlanOverlay = true },
                onAddNoteCategory = { section, name ->
                    val newCat = NoteCategory(
                        id = System.currentTimeMillis(),
                        section = section.uppercase(),
                        name = name.trim().uppercase()
                    )
                    val updated = effectiveSharedNotes + newCat
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, newCat)
                },
                onDeleteNoteCategory = { catId ->
                    val updated = effectiveSharedNotes.filterNot { it.id == catId }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    JointSyncManager.stageNoteCategoryDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        categoryId = catId,
                        existsRemotely = remoteJointNotes.any { it.id == catId }
                    )
                },
                onAddNoteTopic = { catId, title ->
                    var changedCat: NoteCategory? = null
                    val updated = effectiveSharedNotes.map { cat ->
                        if (cat.id == catId) {
                            cat.copy(topics = cat.topics + NoteTopic(id = System.currentTimeMillis(), title = title.trim().uppercase()))
                                .also { changedCat = it }
                        } else cat
                    }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    changedCat?.let {
                        JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, it)
                    }
                },
                onDeleteNoteTopic = { catId, topicId ->
                    var changedCat: NoteCategory? = null
                    val updated = effectiveSharedNotes.map { cat ->
                        if (cat.id == catId) {
                            cat.copy(topics = cat.topics.filterNot { it.id == topicId })
                                .also { changedCat = it }
                        } else cat
                    }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    changedCat?.let {
                        JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, it)
                    }
                },
                onUpdateNoteTopic = { catId, topicId, content, formatType ->
                    var changedCat: NoteCategory? = null
                    val updated = effectiveSharedNotes.map { cat ->
                        if (cat.id == catId) {
                            cat.copy(topics = cat.topics.map { top ->
                                if (top.id == topicId) top.copy(content = content, formatType = formatType, timestamp = System.currentTimeMillis()) else top
                            }).also { changedCat = it }
                        } else cat
                    }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    changedCat?.let {
                        JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, it)
                    }
                },
                onUpdateNoteCategory = { catId, newName ->
                    var changedCat: NoteCategory? = null
                    val updated = effectiveSharedNotes.map { cat ->
                        if (cat.id == catId) cat.copy(name = newName.trim().uppercase()).also { changedCat = it } else cat
                    }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    changedCat?.let {
                        JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, it)
                    }
                },
                onUpdateNoteTopicTitle = { catId, topicId, newTitle ->
                    var changedCat: NoteCategory? = null
                    val updated = effectiveSharedNotes.map { cat ->
                        if (cat.id == catId) {
                            cat.copy(topics = cat.topics.map { if (it.id == topicId) it.copy(title = newTitle.trim().uppercase()) else it })
                                .also { changedCat = it }
                        } else cat
                    }
                    userNotes = updated
                    JointRepository.saveUserNotes(context, session.userId, updated)
                    changedCat?.let {
                        JointSyncManager.stageNoteCategoryUpsert(context, session.userId, activeJointAccount.jointId, it)
                    }
                },
                onBackToPastApp = onBackToPastAppForOwner
            )
        }

        // ── Image 2: Users List & Incoming Request Modal ──
        if (showUsersModal) {
            UsersAndRequestsDialog(
                session = session,
                users = allUsers,
                incomingRequests = incomingRequests,
                sentTargetIds = sentTargetIds,
                myJointAccounts = myJointAccounts,
                activeJointId = activeJointAccount?.jointId,
                onSelectJointAccount = { joint ->
                    selectedJointId = joint.jointId
                    showUsersModal = false
                },
                onSendConnectRequest = { targetUser ->
                    JointRepository.sendConnectionRequest(
                        fromUserId = session.userId,
                        fromUsername = session.username,
                        toUser = targetUser
                    ) { _, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                onAcceptRequest = { req, myFixed, friendFixed ->
                    JointRepository.acceptConnectionRequest(req, myFixed, friendFixed) { ok, createdJoint ->
                        if (ok && createdJoint != null) {
                            selectedJointId = createdJoint.jointId
                            showUsersModal = false
                            Toast.makeText(
                                context,
                                "Joint Account Created: ${createdJoint.user1FixedName} & ${createdJoint.user2FixedName}",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(context, "Failed to accept request", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onRejectRequest = { req ->
                    JointRepository.rejectConnectionRequest(req) { ok ->
                        if (ok) {
                            Toast.makeText(context, "Request rejected", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDisjointAccount = { account ->
                    JointRepository.disjointJointAccount(context, session.userId, account) { ok, msg ->
                        if (ok) {
                            myJointAccounts = myJointAccounts.filterNot { it.jointId == account.jointId }
                            if (selectedJointId == account.jointId) {
                                selectedJointId = myJointAccounts.firstOrNull()?.jointId
                            }
                            showUsersModal = false
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showUsersModal = false }
            )
        }

        // ── Add My Task Dialog (Staged locally until Send / 23:00 auto-send) ──
        if (showAddTaskModal && activeJointAccount != null) {
            AddJointTaskDialog(
                myFixedName = activeJointAccount.getMyFixedName(session.userId),
                onAdd = { title, durationMins ->
                    JointSyncManager.stageTaskUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        task = JointTask(
                            dateKey = JointCrypto.todayDateKey(),
                            assignedUserId = session.userId,
                            title = title.trim(),
                            targetMinutes = durationMins.coerceAtLeast(1),
                            spentMinutes = 0,
                            progressPct = 0,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    Toast.makeText(context, "Task added (tap Send at top to share)", Toast.LENGTH_SHORT).show()
                    showAddTaskModal = false
                },
                onDismiss = { showAddTaskModal = false }
            )
        }

        // ── Add Notice Dialog with Two Partner Assignee Buttons (Requirement 2) ──
        if (showAddNoticeModal && activeJointAccount != null) {
            AddJointNoticeDialog(
                jointAccount = activeJointAccount,
                defaultAssignedUserId = activeJointAccount.getPartnerId(session.userId),
                onAdd = { title, assignedUid ->
                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
                    JointSyncManager.stageNoticeUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        notice = JointNotice(
                            title = title.trim(),
                            dateText = dateStr,
                            createdByUserId = session.userId,
                            assignedUserId = assignedUid,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    Toast.makeText(context, "Notice saved (tap Send at top to share)", Toast.LENGTH_SHORT).show()
                    showAddNoticeModal = false
                },
                onDismiss = { showAddNoticeModal = false }
            )
        }

        // ── Images 4 & 5: Joint Chat Categories, Unread Dots & Perspective Messages (Immediate send) ──
        if (showChatOverlay && activeJointAccount != null) {
            JointChatOverlayScreen(
                session = session,
                jointAccount = activeJointAccount,
                chatCategories = jointChatCategories,
                motiveHeadings = motiveHeadings,
                notificationsEnabled = notificationsEnabled,
                pendingRequestsCount = incomingRequests.size,
                onToggleNotifications = onToggleNotifications,
                onOpenUsers = { showUsersModal = true },
                onOpenSettings = { showSettingsModal = true },
                onRegisterBackStep = { chatStepBack = it },
                onDismiss = { showChatOverlay = false }
            )
        }

        // ── Image 2: Joint Sentence Categories (Per-User Tabs V & B V) ──
        if (showSentencesOverlay && activeJointAccount != null) {
            JointSentencesOverlayScreen(
                session = session,
                jointAccount = activeJointAccount,
                sentenceCategories = effectiveSentences,
                tickerState = tickerState,
                notificationsEnabled = notificationsEnabled,
                pendingSyncCount = pendingSyncCount,
                pendingRequestsCount = incomingRequests.size,
                onToggleNotifications = onToggleNotifications,
                onOpenUsers = { showUsersModal = true },
                onSendSync = triggerSendSync,
                onOpenSettings = { showSettingsModal = true },
                onUpsertCategory = { cat ->
                    JointSyncManager.stageSentenceCategoryUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        category = cat
                    )
                },
                onDeleteCategory = { catId ->
                    JointSyncManager.stageSentenceCategoryDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        categoryId = catId,
                        existsRemotely = remoteSentences.any { it.categoryId == catId }
                    )
                },
                onRegisterBackStep = { sentencesStepBack = it },
                onDismiss = { showSentencesOverlay = false }
            )
        }

        // ── Joint Calendar Panel (CNS / Target / Notes / ALL Timeline) ──
        if (showJointCalendar && activeJointAccount != null) {
            JointCalendarV2Overlay(
                session = session,
                jointAccount = activeJointAccount,
                jointTasks = effectiveTasks,
                jointTargets = effectiveTargets,
                jointDayNotes = effectiveDayNotes,
                completedNotices = effectiveCompletedNotices,
                notificationsEnabled = notificationsEnabled,
                pendingRequestsCount = incomingRequests.size,
                onToggleNotifications = onToggleNotifications,
                onOpenUsers = { showUsersModal = true },
                onOpenSettings = { showSettingsModal = true },
                onSaveTarget = { dateKey, title ->
                    JointSyncManager.stageTarget(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        target = JointTarget(dateKey = dateKey, title = title.trim(), createdByUserId = session.userId)
                    )
                },
                onSaveDayNote = { dateKey, note ->
                    JointSyncManager.stageDayNote(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        dayNote = JointDayNote(dateKey = dateKey, note = note.trim())
                    )
                },
                onRegisterBackStep = { calendarStepBack = it },
                onDismiss = { showJointCalendar = false }
            )
        }

        // ── Joint Plan Assignment Screen (Images 4 & 5) ──
        if (showJointPlanOverlay && activeJointAccount != null) {
            JointPlanV2Overlay(
                session = session,
                jointAccount = activeJointAccount,
                planCategories = effectivePlanCategories,
                planTasks = effectivePlanTasks,
                jointTasks = effectiveTasks,
                notificationsEnabled = notificationsEnabled,
                onToggleNotifications = onToggleNotifications,
                onOpenSettings = { showSettingsModal = true },
                onAddPlanCategory = { catName ->
                    JointSyncManager.stagePlanCategory(context, session.userId, activeJointAccount.jointId, catName)
                },
                onRenamePlanCategory = { oldName, newName ->
                    JointSyncManager.stagePlanCategoryRename(context, session.userId, activeJointAccount.jointId, oldName, newName)
                },
                onDeletePlanCategory = { catName ->
                    JointSyncManager.stagePlanCategoryDelete(context, session.userId, activeJointAccount.jointId, catName)
                },
                onAddPlanTask = { catName, tName, defMins ->
                    JointSyncManager.stagePlanTask(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        item = JointPlanTaskItem(
                            categoryName = catName,
                            name = tName.trim(),
                            defaultMinutes = defMins.coerceAtLeast(5)
                        )
                    )
                },
                onUpdatePlanTask = { updated ->
                    JointSyncManager.stagePlanTask(context, session.userId, activeJointAccount.jointId, updated)
                },
                onDeletePlanTask = { taskId ->
                    JointSyncManager.stagePlanTaskDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        taskId = taskId,
                        existsRemotely = planTasks.any { it.id == taskId }
                    )
                },
                onAssignTaskToPartner = { dKey, assigneeUid, title, durMins ->
                    JointSyncManager.stageTaskUpsert(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        task = JointTask(
                            dateKey = dKey,
                            assignedUserId = assigneeUid,
                            title = title.trim(),
                            targetMinutes = durMins.coerceAtLeast(0),
                            spentMinutes = 0,
                            progressPct = 0,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                },
                onUpdateAssignedTask = { updatedTask ->
                    JointSyncManager.stageTaskUpsert(context, session.userId, activeJointAccount.jointId, updatedTask)
                },
                onDeleteAssignedTask = { taskId ->
                    JointSyncManager.stageTaskDelete(
                        context = context,
                        userId = session.userId,
                        jointId = activeJointAccount.jointId,
                        taskId = taskId,
                        existsRemotely = jointTasks.any { it.taskId == taskId }
                    )
                },
                onDismiss = { showJointPlanOverlay = false }
            )
        }

        // ── Joint Account Unified Settings Screen (Single Privacy Key + Shared Google Cloud Section) ──
        if (showSettingsModal) {
            JointSettingsUnifiedScreen(
                session = session,
                activeJointAccount = activeJointAccount,
                personalNotes = effectiveSharedNotes,
                effectiveTasks = effectiveTasks,
                effectiveNotices = effectiveNotices,
                effectivePlanCategories = effectivePlanCategories,
                effectivePlanTasks = effectivePlanTasks,
                effectiveTargets = effectiveTargets,
                effectiveDayNotes = effectiveDayNotes,
                effectiveSentenceCategories = effectiveSentences,
                effectiveDisciplineRules = effectiveDisciplineRules,
                effectiveSleepLogs = effectiveSleepLogs,
                effectiveCompletedNotices = effectiveCompletedNotices,
                onPersonalNotesRestored = { restored -> userNotes = restored },
                onOpenUpdates = {
                    showSettingsModal = false
                    showUpdatesModal = true
                },
                onBackToPastApp = onBackToPastAppForOwner,
                onLogout = {
                    showSettingsModal = false
                    onLogout()
                },
                onDismiss = { showSettingsModal = false }
            )
        }

        // ── Single Global Context-Aware Sidebar Handle (Home = 2 sections menu; All other pages = Step Back) ──
        if (activeJointAccount != null && !showUsersModal && !showSettingsModal && !showUpdatesModal) {
            val isOnHomeScreen = (activeHomePagerPage == 1) &&
                !showJointCalendar && !showJointPlanOverlay && !showChatOverlay && !showSentencesOverlay

            LaunchedEffect(isOnHomeScreen) {
                if (!isOnHomeScreen) isGlobalSidebarOpen = false
            }

            JointSidebarDock(
                isHomeScreen = isOnHomeScreen,
                isOpen = isGlobalSidebarOpen && isOnHomeScreen,
                isOwner = onBackToPastAppForOwner != null,
                onOpen = { isGlobalSidebarOpen = true },
                onDismiss = { isGlobalSidebarOpen = false },
                onStepBack = {
                    when {
                        showChatOverlay -> chatStepBack?.invoke() ?: run { showChatOverlay = false }
                        showSentencesOverlay -> sentencesStepBack?.invoke() ?: run { showSentencesOverlay = false }
                        showJointCalendar -> calendarStepBack?.invoke() ?: run { showJointCalendar = false }
                        showJointPlanOverlay -> showJointPlanOverlay = false
                        else -> homePagerStepBack?.invoke()
                    }
                },
                onGoHome = {
                    isGlobalSidebarOpen = false
                    showJointCalendar = false
                    showJointPlanOverlay = false
                    showChatOverlay = false
                    showSentencesOverlay = false
                    returnToHomeTrigger++
                },
                onOpenPlan = {
                    isGlobalSidebarOpen = false
                    showJointCalendar = false
                    showChatOverlay = false
                    showSentencesOverlay = false
                    showJointPlanOverlay = true
                },
                onBackToMainApp = {
                    isGlobalSidebarOpen = false
                    onBackToPastAppForOwner?.invoke()
                }
            )
        }

        if (showUpdatesModal && session.isOwner) {
            AppUpdatesDialog(onDismiss = { showUpdatesModal = false })
        }
    }
}

/**
 * Image 1: Guide screen shown when a user hasn't connected with a friend yet.
 * Points straight to the Users button at the top right and shows "Connect with Friend".
 */
@Composable
private fun ConnectFriendGuideScreen(
    incomingRequestsCount: Int,
    hasPendingOrOwnerBack: Boolean,
    onBackToPastApp: (() -> Unit)?,
    onOpenUsers: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "guideBounce")
    val arrowOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrowY"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Top Header Bar matching Image 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                JointChevronsLogo(
                    isGlowing = true,
                    onClick = { onBackToPastApp?.invoke() }
                )
                if (hasPendingOrOwnerBack) {
                    Text(
                        text = "← VNI",
                        color = Color(0xFFC084FC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E0E3D))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(8.dp))
                            .clickable { onBackToPastApp?.invoke() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Highlighted Users Button: For Owner, toggles Joint Mode OFF back to Past App; for others, opens Users
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(14.dp, RoundedCornerShape(12.dp), spotColor = Color(0xFFA855F7))
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF4C1D95))
                        .border(1.8.dp, Color(0xFFE879F9), RoundedCornerShape(12.dp))
                        .pointerInput(onBackToPastApp) {
                            detectTapGestures(
                                onTap = {
                                    if (onBackToPastApp != null) onBackToPastApp() else onOpenUsers()
                                },
                                onLongPress = { onOpenUsers() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = "Users",
                        tint = Color(0xFFFEF08A),
                        modifier = Modifier.size(21.dp)
                    )
                    if (incomingRequestsCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEC4899))
                        )
                    }
                }

                // Send / Requests shortcut button (matching Image 1 middle icon)
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF130A2A))
                        .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                        .clickable { onOpenUsers() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Requests",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Settings button
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF130A2A))
                        .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                        .clickable { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Upward Pointing Double-Triangle Guide aimed directly beneath the Users icon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 96.dp, top = 16.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            Canvas(
                modifier = Modifier
                    .size(width = 110.dp, height = 115.dp)
                    .offset(y = arrowOffset.dp)
            ) {
                val cx = size.width * 0.52f
                val topTri = Path().apply {
                    moveTo(cx, 6f)
                    lineTo(cx + 30f, 64f)
                    quadraticTo(cx, 74f, cx - 30f, 64f)
                    close()
                }
                val bottomTri = Path().apply {
                    moveTo(cx, 78f)
                    lineTo(cx + 58f, 150f)
                    quadraticTo(cx, 166f, cx - 58f, 150f)
                    close()
                }
                drawPath(topTri, color = Color.White)
                drawPath(bottomTri, color = Color.White)
            }
        }

        Spacer(Modifier.height(42.dp))

        // Main Guide Card: "Connect with Friend"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .shadow(20.dp, RoundedCornerShape(26.dp), spotColor = Color(0xFF8B5CF6))
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF280F4D), Color(0xFF1A0935))
                    )
                )
                .border(1.8.dp, Color(0xFF9333EA), RoundedCornerShape(26.dp))
                .clickable { onOpenUsers() }
                .padding(horizontal = 24.dp, vertical = 30.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Connect with Friend",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (incomingRequestsCount > 0)
                        "$incomingRequestsCount incoming request waiting — tap to respond"
                    else
                        "Tap the Users icon above to find a partner and start a Joint Account",
                    color = if (incomingRequestsCount > 0) Color(0xFFF472B6) else Color(0xFFC4B5FD),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/**
 * Image 2: Users Directory & Incoming Joint Account Request Modal.
 * - Live search filter over all user IDs.
 * - Send connection request ("Connect" button).
 * - Incoming request block with "✕" reject button, editable fixed name fields ("Your name", "Your friend name"),
 *   and "Accept" button which locks both names permanently.
 */
@Composable
private fun UsersAndRequestsDialog(
    session: AuthSession,
    users: List<JointUser>,
    incomingRequests: List<JointRequest>,
    sentTargetIds: Set<String>,
    myJointAccounts: List<JointAccount>,
    activeJointId: String?,
    onSelectJointAccount: (JointAccount) -> Unit,
    onSendConnectRequest: (JointUser) -> Unit,
    onAcceptRequest: (JointRequest, String, String) -> Unit,
    onRejectRequest: (JointRequest) -> Unit,
    onDisjointAccount: (JointAccount) -> Unit = {},
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var confirmDisjointTarget by remember { mutableStateOf<JointAccount?>(null) }

    val filteredUsers = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) users else users.filter {
            it.username.lowercase().contains(q) || it.userId.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(24.dp, RoundedCornerShape(28.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF0E0521))
                    .border(1.8.dp, Color(0xFF9333EA), RoundedCornerShape(28.dp))
                    .clickable(enabled = false) {}
                    .padding(18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header: Users + Search Field + Close button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Users",
                            color = Color(0xFFE2E8F0),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF15092F))
                                .border(1.2.dp, Color(0xFF7C3AED), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp),
                                cursorBrush = SolidColor(Color(0xFFA855F7)),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search user ID...",
                                            color = Color(0xFF64748B),
                                            fontSize = 12.5.sp
                                        )
                                    }
                                    inner()
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1D0D3E))
                                .clickable { onDismiss() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Users List
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 230.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filteredUsers.isEmpty()) {
                            item {
                                Text(
                                    text = "No matching users found.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(filteredUsers, key = { it.userId }) { user ->
                                val isMe = user.userId == session.userId
                                val existingJoint = myJointAccounts.firstOrNull {
                                    it.user1Id == user.userId || it.user2Id == user.userId
                                }
                                val isRequested = user.userId in sentTargetIds

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (existingJoint != null) Color(0xFF34D399)
                                                    else Color.White
                                                )
                                        )
                                        Text(
                                            text = user.username,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    when {
                                        isMe -> {
                                            Box(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .height(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF9CA3AF)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "YOU",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                        }

                                        existingJoint != null -> {
                                            val isSelected = existingJoint.jointId == activeJointId
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(72.dp)
                                                        .height(32.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (isSelected) Color(0xFF7C3AED)
                                                            else Color(0xFF059669)
                                                        )
                                                        .clickable { onSelectJointAccount(existingJoint) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (isSelected) "Active" else "Open",
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .height(32.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF7F1D1D))
                                                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(8.dp))
                                                        .clickable { confirmDisjointTarget = existingJoint }
                                                        .padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "Disjoint",
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        isRequested -> {
                                            Box(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .height(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF334155)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Requested",
                                                    color = Color(0xFFCBD5E1),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .height(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF4F6DF5))
                                                    .clickable { onSendConnectRequest(user) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "connect",
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Incoming Request Accepting Card matching Image 2 ──
                    val latestReq = incomingRequests.firstOrNull()
                    if (latestReq != null) {
                        var yourFixedName by remember(latestReq.requestId) { mutableStateOf(session.username) }
                        var friendFixedName by remember(latestReq.requestId) { mutableStateOf(latestReq.fromUsername) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0xFF14082C))
                                .border(1.5.dp, Color(0xFF8B5CF6), RoundedCornerShape(22.dp))
                                .padding(16.dp)
                        ) {
                            // Top-right "✕" Reject button per Requirement 3
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2E104E))
                                    .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.7f), CircleShape)
                                    .clickable { onRejectRequest(latestReq) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Reject Request",
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "You got request from\n\"${latestReq.fromUsername}\"",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )

                                // Two fixed name boxes side-by-side
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Your fixed name
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF9CA3AF))
                                            .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "your name",
                                            color = Color(0xFF1E293B),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        BasicTextField(
                                            value = yourFixedName,
                                            onValueChange = { yourFixedName = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = Color(0xFF0F172A),
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    // Your friend's fixed name
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF9CA3AF))
                                            .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "your frnd name",
                                            color = Color(0xFF1E293B),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        BasicTextField(
                                            value = friendFixedName,
                                            onValueChange = { friendFixedName = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = Color(0xFF0F172A),
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                Text(
                                    text = "Names become permanently fixed once accepted",
                                    color = Color(0xFFA78BFA),
                                    fontSize = 10.5.sp
                                )

                                Box(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF4F6DF5))
                                        .clickable {
                                            onAcceptRequest(latestReq, yourFixedName, friendFixedName)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "accept",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDisjointTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDisjointTarget = null },
            containerColor = Color(0xFF14082D),
            title = {
                Text(
                    text = "Disjoint Shared Account?",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Disjoint from ${target.getPartnerFixedName(session.userId)} (${target.user1FixedName} & ${target.user2FixedName})? Both users will be disconnected from this shared workspace.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDisjointAccount(target)
                    confirmDisjointTarget = null
                }) {
                    Text("Disjoint", color = Color(0xFFEF4444), fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisjointTarget = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

/**
 * Image 3: Connected Joint Account Workspace.
 * - Top bar (VNI logo + Users + Bell + Settings) & Motive Sentences
 * - Date Card (opens Calendar) & Info-Only Task Counter Card
 * - Dual-Column Split:
 *   - Left: Current user's assigned tasks (bright glowing violet cards with progress bar & %)
 *   - Right: Partner's assigned tasks (dark muted purple cards, strictly read-only!)
 * - Bottom Stepped Progress Drawer:
 *   - TODAY pill shows COMBINED progress % across both users
 *   - "Today Done" shows INDIVIDUAL progress % of the current user
 *   - Time shows total (user1 + user2) with current user's work glowing violet!
 */
@Composable
private fun JointWorkspaceScreen(
    session: AuthSession,
    jointAccount: JointAccount,
    jointTasks: List<JointTask>,
    jointNotices: List<JointNotice>,
    disciplineRules: List<JointDisciplineRule>,
    checkRules: List<JointCheckRule>,
    sleepLogs: Map<String, JointSleepLog>,
    unreadChatCount: Int,
    userNotes: List<NoteCategory>,
    tickerState: JointSentenceTickerState,
    pendingSyncCount: Int,
    returnToHomeTrigger: Int,
    notificationsEnabled: Boolean,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onOpenUsers: () -> Unit,
    onSendSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSentences: () -> Unit,
    onOpenAddTask: () -> Unit,
    onOpenAddNotice: () -> Unit,
    onSaveSleepLog: (dateKey: String, wakeUpTime: String, sleepTime: String) -> Unit,
    onAddDisciplineRule: (String) -> Unit,
    onUpdateDisciplineRule: (ruleId: String, newTitle: String) -> Unit,
    onDeleteDisciplineRule: (ruleId: String) -> Unit,
    onAddDisciplineComment: (ruleId: String, commentText: String) -> Unit,
    onMarkDisciplineRuleRead: (JointDisciplineRule) -> Unit,
    onAddCheckRule: (String) -> Unit,
    onUpdateCheckRule: (ruleId: String, newTitle: String) -> Unit,
    onUpdateCheckRuleNotes: (ruleId: String, newNotes: String) -> Unit = { _, _ -> },
    onDeleteCheckRule: (String) -> Unit,
    onStageTaskProgress: (JointTask, Int, Int) -> Unit,
    onStageTaskDelete: (JointTask) -> Unit,
    onCompleteNotice: (JointNotice) -> Unit,
    onUpdateNotice: (JointNotice) -> Unit,
    onDeleteNoticeOnly: (String) -> Unit,
    onPagerPageChanged: (Int) -> Unit = {},
    onRegisterHomeBackStep: (() -> Unit) -> Unit = {},
    onOpenChat: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenPlan: () -> Unit,
    onAddNoteCategory: (section: String, name: String) -> Unit,
    onDeleteNoteCategory: (Long) -> Unit,
    onAddNoteTopic: (Long, String) -> Unit,
    onDeleteNoteTopic: (Long, Long) -> Unit,
    onUpdateNoteTopic: (Long, Long, String, String) -> Unit,
    onUpdateNoteCategory: (Long, String) -> Unit,
    onUpdateNoteTopicTitle: (Long, Long, String) -> Unit,
    onBackToPastApp: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val todayKey = remember { JointCrypto.todayDateKey() }

    val todayTasks = remember(jointTasks, todayKey) {
        jointTasks.filter { it.dateKey == todayKey }
    }
    val myTodayTasks = remember(todayTasks, session.userId) {
        todayTasks.filter { it.assignedUserId == session.userId }
    }
    val partnerTodayTasks = remember(todayTasks, session.userId) {
        todayTasks.filter { it.assignedUserId != session.userId }
    }

    val myFixedName = remember(jointAccount, session.userId) { jointAccount.getMyFixedName(session.userId) }
    val partnerFixedName = remember(jointAccount, session.userId) { jointAccount.getPartnerFixedName(session.userId) }

    // Metrics calculations: Progress % calculated strictly from task horizontal progressPct (Requirement 5)
    val myLoggedToday = myTodayTasks.sumOf { it.spentMinutes }
    val partnerLoggedToday = partnerTodayTasks.sumOf { it.spentMinutes }

    val combinedTodayPct = if (todayTasks.isNotEmpty()) {
        (todayTasks.sumOf { it.progressPct } / todayTasks.size).coerceIn(0, 100)
    } else 0

    val myIndividualTodayPct = if (myTodayTasks.isNotEmpty()) {
        (myTodayTasks.sumOf { it.progressPct } / myTodayTasks.size).coerceIn(0, 100)
    } else 0

    val user1LoggedToday = todayTasks.filter { it.assignedUserId == jointAccount.user1Id }.sumOf { it.spentMinutes }
    val user2LoggedToday = todayTasks.filter { it.assignedUserId == jointAccount.user2Id }.sumOf { it.spentMinutes }

    // Weekly metrics (Mon..Today)
    val weekRangeKeys = remember {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        (0..6).map { idx ->
            val c = Calendar.getInstance().apply {
                timeInMillis = cal.timeInMillis
                add(Calendar.DAY_OF_YEAR, idx)
            }
            fmt.format(c.time)
        }
    }
    val weekTasks = remember(jointTasks, weekRangeKeys) {
        jointTasks.filter { it.dateKey in weekRangeKeys }
    }
    val weekCombinedPct = remember(weekTasks) {
        if (weekTasks.isNotEmpty()) (weekTasks.sumOf { it.progressPct } / weekTasks.size).coerceIn(0, 100) else 0
    }
    val myWeekPct = remember(weekTasks, session.userId) {
        val mine = weekTasks.filter { it.assignedUserId == session.userId }
        if (mine.isNotEmpty()) (mine.sumOf { it.progressPct } / mine.size).coerceIn(0, 100) else 0
    }
    val user1WeekMins = weekTasks.filter { it.assignedUserId == jointAccount.user1Id }.sumOf { it.spentMinutes }
    val user2WeekMins = weekTasks.filter { it.assignedUserId == jointAccount.user2Id }.sumOf { it.spentMinutes }

    // 3-Page Pager: Page 0 = Notes (Scroll L->R), Page 1 = Home Tasks+Progress, Page 2 = Notice+Messages (Scroll R->L)
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    var notesNavLevel by remember { mutableIntStateOf(1) }
    var notesBackAction by remember { mutableStateOf<(() -> Boolean)?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        onPagerPageChanged(pagerState.currentPage)
    }

    LaunchedEffect(Unit) {
        onRegisterHomeBackStep {
            if (pagerState.currentPage == 0) {
                if (notesBackAction?.invoke() != true) {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                }
            } else if (pagerState.currentPage != 1) {
                coroutineScope.launch { pagerState.animateScrollToPage(1) }
            }
        }
    }

    LaunchedEffect(returnToHomeTrigger) {
        if (returnToHomeTrigger > 0 && pagerState.currentPage != 1) {
            pagerState.animateScrollToPage(1)
        }
    }

    var showTaskInfoBanner by remember { mutableStateOf(false) }
    var editingMyTask by remember { mutableStateOf<JointTask?>(null) }
    var deleteTaskConfirm by remember { mutableStateOf<JointTask?>(null) }

    // Track last seen partner notice timestamp so "new notice" speech bubble shows cleanly (Img 1)
    val noticeSeenPrefs = remember(context) {
        context.getSharedPreferences("vni_joint_notice_seen", android.content.Context.MODE_PRIVATE)
    }
    var lastSeenNoticeTs by remember(jointAccount.jointId, session.userId) {
        mutableStateOf(
            noticeSeenPrefs.getLong("seen_${session.userId}_${jointAccount.jointId}", 0L)
        )
    }
    val latestPartnerNoticeTs = remember(jointNotices, session.userId) {
        jointNotices.filter { it.createdByUserId != session.userId }.maxOfOrNull { it.createdAt } ?: 0L
    }
    val hasNewPartnerNotice = latestPartnerNoticeTs > lastSeenNoticeTs

    LaunchedEffect(pagerState.currentPage, jointNotices) {
        if (pagerState.currentPage == 2) {
            val maxTs = jointNotices.maxOfOrNull { it.createdAt } ?: 0L
            if (maxTs > lastSeenNoticeTs) {
                lastSeenNoticeTs = maxTs
                noticeSeenPrefs.edit()
                    .putLong("seen_${session.userId}_${jointAccount.jointId}", maxTs)
                    .apply()
            }
        }
    }

    // Hardware Back inside Notes (Page 0) or Notice (Page 2) returns single-step or back to Home (Page 1)
    BackHandler(enabled = pagerState.currentPage != 1) {
        if (pagerState.currentPage == 0) {
            if (notesBackAction?.invoke() != true) {
                coroutineScope.launch { pagerState.animateScrollToPage(1) }
            }
        } else {
            coroutineScope.launch { pagerState.animateScrollToPage(1) }
        }
    }

    val showMotiveBanner = !(pagerState.currentPage == 0 && notesNavLevel == 3)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Section A: Shared Top Bar + Motive Sentences (banner collapses on Level 3 Note Editor like Image 2) ──
            JointTopMotiveHeader(
                tickerState = tickerState,
                isOwner = onBackToPastApp != null,
                notificationsEnabled = notificationsEnabled,
                pendingSyncCount = pendingSyncCount,
                pendingRequestsCount = pendingRequestsCount,
                showMotiveBanner = showMotiveBanner,
                onToggleNotifications = onToggleNotifications,
                onClickPersons = {
                    if (onBackToPastApp != null) onBackToPastApp() else onOpenUsers()
                },
                onLongClickPersons = onOpenUsers,
                onSendSync = onSendSync,
                onOpenSettings = onOpenSettings,
                onOpenSentences = onOpenSentences
            )

            // ── 3-Page Smooth Pager: Page 0 = Notes | Page 1 = Joint Home | Page 2 = Notices & Messages ──
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                when (page) {
                    0 -> {
                        // ── Page 0 (Scroll Left-to-Right): Notes Section matching Images 1 & 2 ──
                        NotesV2Screen(
                            noteCategories = userNotes,
                            onAddCategory = onAddNoteCategory,
                            onDeleteCategory = onDeleteNoteCategory,
                            onAddTopic = onAddNoteTopic,
                            onDeleteTopic = onDeleteNoteTopic,
                            onUpdateTopic = onUpdateNoteTopic,
                            onUpdateCategory = onUpdateNoteCategory,
                            onUpdateTopicTitle = onUpdateNoteTopicTitle,
                            onNavigationStateChanged = { lvl -> notesNavLevel = lvl },
                            onRegisterBackAction = { notesBackAction = it },
                            onDismiss = {
                                coroutineScope.launch { pagerState.animateScrollToPage(1) }
                            },
                            isEmbeddedInPager = true,
                            scopedJointUserId = session.userId,
                            jointDisciplineRules = disciplineRules,
                            onAddDisciplineRule = onAddDisciplineRule,
                            onUpdateDisciplineRule = onUpdateDisciplineRule,
                            onDeleteDisciplineRule = onDeleteDisciplineRule,
                            onAddDisciplineComment = onAddDisciplineComment,
                            onMarkDisciplineRuleRead = onMarkDisciplineRuleRead,
                            jointCheckRules = checkRules,
                            onAddCheckRule = onAddCheckRule,
                            onUpdateCheckRule = onUpdateCheckRule,
                            onUpdateCheckRuleNotes = onUpdateCheckRuleNotes,
                            onDeleteCheckRule = onDeleteCheckRule
                        )
                    }

                    1 -> {
                        // ── Page 1 (Center): Joint Home Tasks + Combined/Individual Progress ──
                        Column(modifier = Modifier.fillMaxSize()) {
                            JointDateAndTasksBar(
                                totalTasksCount = todayTasks.size,
                                myTasksCount = myTodayTasks.size,
                                partnerTasksCount = partnerTodayTasks.size,
                                onClickDateCard = onOpenCalendar,
                                onClickTaskBadgeOrCounter = {
                                    showTaskInfoBanner = !showTaskInfoBanner
                                }
                            )

                            AnimatedVisibility(visible = showTaskInfoBanner) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF160932))
                                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(14.dp))
                                        .clickable { showTaskInfoBanner = false }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Joint Pair (Fixed): $myFixedName & $partnerFixedName",
                                            color = Color(0xFFC084FC),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Your Tasks (Left): ${myTodayTasks.size} ($myIndividualTodayPct% done) • ${partnerFixedName}'s Tasks (Right): ${partnerTodayTasks.size} (View Only)",
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    // LEFT COLUMN: Current user's assigned tasks (Glowing purple cards)
                                    Column(
                                        modifier = Modifier.weight(0.58f),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (myTodayTasks.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Color(0xFF150932))
                                                    .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(16.dp))
                                                    .padding(horizontal = 14.dp, vertical = 18.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "$myFixedName\nNo tasks today",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else {
                                            myTodayTasks.forEach { task ->
                                                MyGlowingJointTaskCard(
                                                    task = task,
                                                    onClick = { editingMyTask = task },
                                                    onLongPress = { deleteTaskConfirm = task }
                                                )
                                            }
                                        }
                                    }

                                    // RIGHT COLUMN: Partner's assigned tasks (Muted dark cards, read-only)
                                    Column(
                                        modifier = Modifier.weight(0.42f),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (partnerTodayTasks.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Color(0xFF170B30))
                                                    .border(1.dp, Color(0xFF2D1654), RoundedCornerShape(16.dp))
                                                    .padding(horizontal = 12.dp, vertical = 18.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "$partnerFixedName\nNo tasks yet",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 11.5.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else {
                                            partnerTodayTasks.forEach { pTask ->
                                                PartnerReadOnlyTaskCard(
                                                    task = pTask,
                                                    onClick = {
                                                        val detail = if (pTask.targetMinutes > 0) {
                                                            "${pTask.spentMinutes}/${pTask.targetMinutes}m (${pTask.progressPct}%)"
                                                        } else {
                                                            "${pTask.progressPct}%"
                                                        }
                                                        Toast.makeText(
                                                            context,
                                                            "$partnerFixedName's task (Read-only): $detail",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            JointCombinedProgressAndSleepDrawer(
                                jointAccount = jointAccount,
                                currentUserId = session.userId,
                                allTasks = jointTasks,
                                weekTasks = weekTasks,
                                weekRangeKeys = weekRangeKeys,
                                sleepLogs = sleepLogs,
                                combinedTodayPct = combinedTodayPct,
                                myIndividualTodayPct = myIndividualTodayPct,
                                totalTodayMinutes = myLoggedToday + partnerLoggedToday,
                                user1TodayMinutes = user1LoggedToday,
                                user2TodayMinutes = user2LoggedToday,
                                combinedWeekPct = weekCombinedPct,
                                myIndividualWeekPct = myWeekPct,
                                totalWeekMinutes = user1WeekMins + user2WeekMins,
                                user1WeekMinutes = user1WeekMins,
                                user2WeekMinutes = user2WeekMins,
                                myTodayTasks = myTodayTasks,
                                partnerTodayTasks = partnerTodayTasks,
                                onSaveSleepLog = onSaveSleepLog
                            )
                        }
                    }

                    else -> {
                        // ── Page 2 (Scroll Right-to-Left): Notice Panel + Message Button (Image 3) ──
                        Column(modifier = Modifier.fillMaxSize()) {
                            JointDateAndTasksBar(
                                totalTasksCount = todayTasks.size,
                                myTasksCount = myTodayTasks.size,
                                partnerTasksCount = partnerTodayTasks.size,
                                onClickDateCard = onOpenCalendar,
                                onClickTaskBadgeOrCounter = {
                                    showTaskInfoBanner = !showTaskInfoBanner
                                }
                            )

                            JointNoticePanelContent(
                                session = session,
                                jointAccount = jointAccount,
                                notices = jointNotices,
                                unreadChatCount = unreadChatCount,
                                onAddNotice = onOpenAddNotice,
                                onCompleteNotice = onCompleteNotice,
                                onUpdateNotice = onUpdateNotice,
                                onDeleteNoticeOnly = onDeleteNoticeOnly,
                                onOpenMessages = onOpenChat,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Floating White Speech Bubble ("new message" / "new notice") next to Global Sidebar edge handle (Image 1)
        if (pagerState.currentPage == 1 && (unreadChatCount > 0 || hasNewPartnerNotice)) {
                val isMessageAlert = unreadChatCount > 0
                val alertLabel = if (isMessageAlert) "new\nmessage" else "new\nnotice"
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (-30).dp, y = (-20).dp)
                        .zIndex(94f)
                        .clickable {
                            if (isMessageAlert) {
                                onOpenChat()
                            } else {
                                coroutineScope.launch { pagerState.animateScrollToPage(2) }
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .shadow(14.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.4.dp, Color(0xFFA855F7), RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = alertLabel,
                            color = Color(0xFF0F172A),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )
                    }
                    // Right-pointing white pointer triangle
                    Canvas(modifier = Modifier.size(width = 12.dp, height = 22.dp)) {
                        val tri = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width, size.height * 0.5f)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(tri, color = Color.White)
                    }
                }
        }

        // ── Dual Time & Progress Slider Bottom Sheet ONLY for Current User's Own Tasks (Requirement 5) ──
        if (editingMyTask != null) {
            val active = editingMyTask!!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .zIndex(92f)
                    .clickable { editingMyTask = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(modifier = Modifier.padding(16.dp).navigationBarsPadding()) {
                    JointDualSliderBottomCard(
                        task = active,
                        onConfirm = { newMinutes, newProgressPct ->
                            onStageTaskProgress(active, newMinutes, newProgressPct)
                            editingMyTask = null
                        },
                        onDismiss = { editingMyTask = null }
                    )
                }
            }
        }

        // ── Confirm Delete Own Task ──
        if (deleteTaskConfirm != null) {
            val target = deleteTaskConfirm!!
            Dialog(onDismissRequest = { deleteTaskConfirm = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF0F0724))
                        .border(1.4.dp, Color(0xFFA855F7), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Remove Your Task?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Delete \"${target.title}\" from today's list?", color = Color(0xFFCBD5E1), fontSize = 13.5.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { deleteTaskConfirm = null }) {
                                Text("Cancel", color = Color(0xFF94A3B8))
                            }
                            TextButton(onClick = {
                                onStageTaskDelete(target)
                                deleteTaskConfirm = null
                            }) {
                                Text("Delete", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyGlowingJointTaskCard(
    task: JointTask,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val pct = task.progressPct
    val fraction = (pct / 100f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFA855F7))
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFFA855F7), Color(0xFF8B5CF6))
                )
            )
            .border(1.dp, Color(0xFFE9D5FF).copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .pointerInput(task) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = task.title,
                    color = Color.White,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (task.targetMinutes > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${task.targetMinutes}m",
                        color = Color(0xFF1E1B4B).copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Horizontal capsule bar: White track, deep purple fill on left matching Image 3
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White)
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF3B0764))
                        )
                    }
                }

                Text(
                    text = "$pct%",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun PartnerReadOnlyTaskCard(
    task: JointTask,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF280F4D))
            .border(1.dp, Color(0xFF4C1D95).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = task.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (task.targetMinutes > 0) {
                Text(
                    text = "${task.spentMinutes}/${task.targetMinutes}m • ${task.progressPct}%",
                    color = Color(0xFFA78BFA),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            } else if (task.progressPct > 0 || task.spentMinutes > 0) {
                Text(
                    text = "${task.progressPct}%",
                    color = Color(0xFFA78BFA),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Top Bar + Motive Sentences matching Images 1 & 3:
 * Top bar has 3 chevrons logo on left, [Users (Toggle OFF for Owner)], [Send (with pending badge)], [Bell], [Settings] on right.
 * Center has Mountain horizon + purple glow + 7-second rotating motivational quotes.
 * Pill shows `◄ Category . ownerTag ►`: right arrow = random; left arrow = 1-step past sentence then random; tapping text opens Sentence Categories (Image 2).
 */
@Composable
private fun JointTopMotiveHeader(
    tickerState: JointSentenceTickerState,
    isOwner: Boolean,
    notificationsEnabled: Boolean,
    pendingSyncCount: Int,
    pendingRequestsCount: Int,
    onToggleNotifications: () -> Unit,
    onClickPersons: () -> Unit,
    onLongClickPersons: () -> Unit,
    onSendSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSentences: () -> Unit,
    showMotiveBanner: Boolean = true
) {
    val displayed = tickerState.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            JointChevronsLogo(
                isGlowing = isOwner,
                onClick = { tickerState.nextRandom() }
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Two Persons button: Always ON in Joint Mode; for Owner, tapping turns Joint Mode OFF back to Past VNI App (long-press opens Friends/Requests)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isOwner) Color(0xFF4C1D95) else Color(0xFF281354))
                        .border(1.5.dp, if (isOwner) Color(0xFFE879F9) else Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .pointerInput(isOwner) {
                            detectTapGestures(
                                onTap = { onClickPersons() },
                                onLongPress = { onLongClickPersons() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = if (isOwner) "Toggle Joint Mode Off" else "Users",
                        tint = Color(0xFFFEF08A),
                        modifier = Modifier.size(19.dp)
                    )
                    if (pendingRequestsCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEC4899))
                        )
                    }
                }

                // Send button beside Persons & Settings (pushes staged notices/tasks/progress/notes/sentences to partner)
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

                // Notification Bell button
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
                    if (notificationsEnabled) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 7.dp, end = 7.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFC084FC))
                        )
                    }
                }

                // Settings button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF130A2A))
                        .border(1.dp, Color(0xFF381B6D), RoundedCornerShape(12.dp))
                        .clickable { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (showMotiveBanner) {
            Spacer(Modifier.height(10.dp))

            // Motive Center Display -> Tapping opens Sentence Categories Page (Image 2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSentences() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(94.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val centerX = w * 0.5f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF8B5CF6).copy(alpha = 0.25f),
                                Color(0xFF4C1D95).copy(alpha = 0.1f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, h * 0.55f),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(centerX, h * 0.55f)
                    )

                    val arcRadius = w * 0.28f
                    val arcTopY = h * 0.50f
                    drawArc(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF7C3AED), Color(0xFFE879F9), Color(0xFF7C3AED))
                        ),
                        startAngle = 195f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(centerX - arcRadius, arcTopY),
                        size = Size(arcRadius * 2f, arcRadius * 0.9f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val horizonPath = Path().apply {
                        moveTo(0f, h * 0.95f)
                        lineTo(w * 0.18f, h * 0.88f)
                        lineTo(w * 0.35f, h * 0.93f)
                        lineTo(w * 0.52f, h * 0.81f)
                        lineTo(w * 0.72f, h * 0.91f)
                        lineTo(w * 0.86f, h * 0.86f)
                        lineTo(w, h * 0.94f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(path = horizonPath, color = Color(0xFF04010A))
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    val words = displayed.headline.split(" ")
                    val firstWord = words.firstOrNull() ?: ""
                    val restWords = words.drop(1).joinToString(" ")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$firstWord ",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (restWords.isNotEmpty()) {
                            Text(
                                text = restWords,
                                color = Color(0xFFA855F7),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = displayed.subtitle,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Bottom-right Category Pill: ◀ Category . ownerTag ▶
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF130928))
                        .border(1.dp, Color(0xFF4C1D95), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "◀",
                            color = Color(0xFFC084FC),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clickable { tickerState.leftAction() }
                                .padding(horizontal = 3.dp)
                        )
                        Text(
                            text = "${displayed.categoryName} . ${displayed.ownerTag}",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onOpenSentences() }
                        )
                        Text(
                            text = "▶",
                            color = Color(0xFFC084FC),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clickable { tickerState.nextRandom() }
                                .padding(horizontal = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JointDateAndTasksBar(
    totalTasksCount: Int,
    myTasksCount: Int,
    partnerTasksCount: Int,
    onClickDateCard: () -> Unit,
    onClickTaskBadgeOrCounter: () -> Unit
) {
    val cal = remember { Calendar.getInstance() }
    val dayName = remember { SimpleDateFormat("EEEE", Locale.ENGLISH).format(Date()).uppercase() }
    val dayNumber = remember { String.format(Locale.ENGLISH, "%02d", cal.get(Calendar.DAY_OF_MONTH)) }
    val monthShort = remember { SimpleDateFormat("MMM", Locale.ENGLISH).format(Date()).uppercase() }
    val yearStr = remember { cal.get(Calendar.YEAR).toString() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Card: Date (opens Calendar) + Task Button [✓] (info-only!)
        Box(
            modifier = Modifier
                .weight(1.05f)
                .height(78.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F0724))
                .border(1.2.dp, Color(0xFF6B21A8).copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                .clickable { onClickDateCard() }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = dayName,
                        color = Color(0xFFA78BFA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = dayNumber,
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = monthShort,
                                color = Color(0xFFE2E8F0),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 11.sp
                            )
                            Text(
                                text = yearStr,
                                color = Color(0xFF94A3B8),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 11.sp
                            )
                        }
                    }
                }

                // Task [✓] Button -> Info-only per Requirement 3!
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFF241049))
                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(11.dp))
                        .clickable { onClickTaskBadgeOrCounter() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Task Info",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Right Card: Tasks Counter (Info-only when clicked!)
        Box(
            modifier = Modifier
                .weight(0.95f)
                .height(78.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F0724))
                .border(1.2.dp, Color(0xFF6B21A8).copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                .clickable { onClickTaskBadgeOrCounter() }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = String.format(Locale.ENGLISH, "%02d", totalTasksCount),
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Tasks",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1D0D3E))
                            .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format(Locale.ENGLISH, "%02d", myTasksCount),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFA855F7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format(Locale.ENGLISH, "%02d", partnerTasksCount),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Section D: Joint Stepped Progress Drawer matching Image 3 & Requirement 3b.
 */
@Composable
private fun JointProgressDrawer(
    jointAccount: JointAccount,
    currentUserId: String,
    weekTasks: List<JointTask>,
    weekRangeKeys: List<String>,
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
    partnerTodayTasks: List<JointTask>
) {
    var selectedMode by remember { mutableStateOf("TODAY") }
    var isExpanded by remember { mutableStateOf(false) }

    val drawerHeight by animateDpAsState(
        targetValue = if (isExpanded) 380.dp else 235.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "JointDrawerH"
    )

    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val isUser1Viewing = (currentUserId == jointAccount.user1Id)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(drawerHeight)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragOffsetY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                    },
                    onDragEnd = {
                        if (dragOffsetY < -35f) isExpanded = true
                        else if (dragOffsetY > 35f) isExpanded = false
                    }
                )
            }
    ) {
        // Stepped Outline & Dark Fill Background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val tabWidth = (w * 0.56f).coerceAtLeast(210.dp.toPx())
            val tabDrop = 46.dp.toPx()
            val radius = 24.dp.toPx()

            val fillPath = Path().apply {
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

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(Color(0xFF0E0622), Color(0xFF070212)))
            )

            val borderPath = Path().apply {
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
            drawPath(
                path = borderPath,
                brush = Brush.horizontalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top Sliding Toggle Pill: [ ⚡ TODAY 40% ] vs [ 📊 WEEK ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .width(210.dp)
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
                                .background(
                                    if (isToday) Color(0xFF9333EA)
                                    else Color.Transparent
                                )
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
                                .background(
                                    if (!isToday) Color(0xFF9333EA)
                                    else Color.Transparent
                                )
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
            }

            Spacer(Modifier.height(14.dp))

            // Main Content: 7-Day Bar Chart on Left | Combined & Individual Metrics on Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: 7-Day Combined Bar Chart (0..100)
                Box(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0D0621))
                        .border(1.dp, Color(0xFF261448), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    JointWeeklyBarChart(
                        weekTasks = weekTasks,
                        weekRangeKeys = weekRangeKeys,
                        isTodayMode = (selectedMode == "TODAY")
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
                    // Top Metric: Individual Progress (Requirement 3b)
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
                            text = if (selectedMode == "TODAY") "Today Done" else "Week ($myIndividualWeekPct% You)",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Bottom Metric: Combined Time with (user1 +user2) glowing for logged-in user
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
                            withStyle(SpanStyle(color = Color.White, fontSize = 13.sp)) {
                                append(" ")
                            }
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

            // Expanded Details (drag up drawer to see fixed pair names & breakdown)
            if (isExpanded) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 100.dp)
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
    }
}

@Composable
private fun JointWeeklyBarChart(
    weekTasks: List<JointTask>,
    weekRangeKeys: List<String>,
    isTodayMode: Boolean
) {
    val todayKey = remember { JointCrypto.todayDateKey() }
    val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

    val pctByDay = remember(weekTasks, weekRangeKeys) {
        weekRangeKeys.map { key ->
            val dayList = weekTasks.filter { it.dateKey == key }
            if (dayList.isNotEmpty()) (dayList.sumOf { it.progressPct } / dayList.size).coerceIn(0, 100) else 0
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val chartW = size.width
            val chartH = size.height - 18.dp.toPx()
            val barWidth = (chartW / 7f) * 0.5f

            pctByDay.forEachIndexed { idx, pct ->
                val x = (chartW / 7f) * idx + (chartW / 7f - barWidth) / 2f
                val isTodayBar = (weekRangeKeys.getOrNull(idx) == todayKey)
                val barHeight = (chartH * (pct / 100f)).coerceAtLeast(if (pct > 0) 6.dp.toPx() else 0f)

                // Track background bar
                drawRoundRect(
                    color = Color(0xFF1A0F38).copy(alpha = 0.5f),
                    topLeft = Offset(x, 4.dp.toPx()),
                    size = Size(barWidth, chartH - 4.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )

                if (barHeight > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (isTodayBar) listOf(Color(0xFFC084FC), Color(0xFF9333EA))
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
                Text(
                    text = label,
                    color = Color(0xFF94A3B8),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // Bottom day letters row overlaid cleanly at bottom of chart box
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 22.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            dayLetters.forEachIndexed { idx, letter ->
                val isToday = (weekRangeKeys.getOrNull(idx) == todayKey)
                Text(
                    text = letter,
                    color = if (isToday) Color(0xFFC084FC) else Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = if (isToday) FontWeight.Black else FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun JointSidebarDock(
    isHomeScreen: Boolean,
    isOpen: Boolean,
    isOwner: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onStepBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenPlan: () -> Unit,
    onBackToMainApp: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(150f)
    ) {
        if (isOpen && isHomeScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(y = (-20).dp)
        ) {
            AnimatedVisibility(
                visible = isOpen && isHomeScreen,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF0F0724).copy(alpha = 0.95f))
                        .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(24.dp))
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        JointDockIconButton(Icons.Outlined.Home, "Home", onGoHome)
                        JointDockIconButton(Icons.Outlined.TrackChanges, "Plan", onOpenPlan)
                        if (isOwner) {
                            JointDockIconButton(Icons.AutoMirrored.Filled.ArrowBack, "VNI App", onBackToMainApp)
                        }
                    }
                }
            }

            if (!isOpen || !isHomeScreen) {
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFFC084FC), Color(0xFF7C3AED)))
                        )
                        .clickable {
                            if (isHomeScreen) onOpen() else onStepBack()
                        }
                        .pointerInput(isHomeScreen) {
                            detectHorizontalDragGestures { _, dragAmount ->
                                if (dragAmount < -15f) {
                                    if (isHomeScreen) onOpen() else onStepBack()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isHomeScreen) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (isHomeScreen) "Sidebar" else "Back",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun JointDockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1D0D3E))
                .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Text(
            text = label,
            color = Color(0xFFE2E8F0),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AddJointTaskDialog(
    myFixedName: String,
    onAdd: (title: String, durationMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("30") }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add Today's Task ($myFixedName)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                Text("Task Name", color = Color(0xFFA78BFA), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (title.isEmpty()) Text("e.g. video edit, animation", color = Color(0xFF64748B), fontSize = 13.sp)
                            inner()
                        }
                    )
                }

                Text("Target Time (Minutes)", color = Color(0xFFA78BFA), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { c -> c.isDigit() } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val clean = title.trim()
                            val mins = (minutesText.toIntOrNull() ?: 30).coerceIn(1, 600)
                            if (clean.isNotBlank()) onAdd(clean, mins)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) {
                        Text("Add Task", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun JointCalendarOverlay(
    session: AuthSession,
    jointAccount: JointAccount,
    jointTasks: List<JointTask>,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val now = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableIntStateOf(now.get(Calendar.DAY_OF_MONTH)) }
    var selectedMonth by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var selectedYear by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }

    val selectedKey = String.format(Locale.ENGLISH, "%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
    val selectedDayTasks = remember(jointTasks, selectedKey) { jointTasks.filter { it.dateKey == selectedKey } }

    val totalTarget = selectedDayTasks.sumOf { it.targetMinutes }
    val totalSpent = selectedDayTasks.sumOf { it.spentMinutes.coerceAtMost(it.targetMinutes) }
    val dayPct = if (totalTarget > 0) ((totalSpent.toFloat() / totalTarget) * 100f).toInt().coerceIn(0, 100) else 0

    val monthCal = remember(displayYear, displayMonth) {
        Calendar.getInstance().apply { set(displayYear, displayMonth, 1) }
    }
    val firstDayOfWeek = monthCal.get(Calendar.DAY_OF_WEEK) - 1
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val monthHeader = remember(displayYear, displayMonth) {
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(monthCal.time).uppercase()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(98f)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.clickable { onDismiss() }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    Text("Joint Calendar", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "${jointAccount.user1FixedName} & ${jointAccount.user2FixedName}",
                    color = Color(0xFFC084FC),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Month Grid Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.4.dp, Color(0xFF7C3AED), RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "<",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (displayMonth == 0) {
                                    displayMonth = 11; displayYear--
                                } else displayMonth--
                            }.padding(8.dp)
                        )
                        Text(monthHeader, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = ">",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (displayMonth == 11) {
                                    displayMonth = 0; displayYear++
                                } else displayMonth++
                            }.padding(8.dp)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA").forEach { d ->
                            Text(d, color = Color(0xFFA78BFA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    val totalCells = firstDayOfWeek + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            for (c in 0..6) {
                                val cellIdx = r * 7 + c
                                val dayNum = cellIdx - firstDayOfWeek + 1
                                if (dayNum in 1..daysInMonth) {
                                    val isSelected = (dayNum == selectedDay && displayMonth == selectedMonth && displayYear == selectedYear)
                                    val dKey = String.format(Locale.ENGLISH, "%04d-%02d-%02d", displayYear, displayMonth + 1, dayNum)
                                    val hasData = jointTasks.any { it.dateKey == dKey }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    isSelected -> Color(0xFF7C3AED)
                                                    hasData -> Color(0xFF281354)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable {
                                                selectedDay = dayNum
                                                selectedMonth = displayMonth
                                                selectedYear = displayYear
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            color = if (isSelected) Color.White else Color(0xFFE2E8F0),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.size(36.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Day Joint Summary Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.3.dp, Color(0xFF7C3AED), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Date: $selectedKey", color = Color(0xFFC084FC), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Combined: $dayPct%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }

                    if (selectedDayTasks.isEmpty()) {
                        Text("No joint tasks recorded on this date.", color = Color(0xFF94A3B8), fontSize = 12.5.sp)
                    } else {
                        selectedDayTasks.forEach { t ->
                            val ownerLabel = if (t.assignedUserId == jointAccount.user1Id) jointAccount.user1FixedName else jointAccount.user2FixedName
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "• ${t.title} ($ownerLabel)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${t.spentMinutes}m (${t.progressPct}%)",
                                    color = if (t.assignedUserId == session.userId) Color(0xFFC084FC) else Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JointSettingsDialog(
    session: AuthSession,
    activeJointAccount: JointAccount?,
    onOpenUpdates: () -> Unit,
    onBackToPastApp: (() -> Unit)?,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Account Settings", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Signed in as: ${session.username}", color = Color(0xFFC084FC), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)

                if (activeJointAccount != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Fixed Joint Account Pair", color = Color(0xFFA78BFA), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${activeJointAccount.user1FixedName}  &  ${activeJointAccount.user2FixedName}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Check App Updates button (keeps in-app GitHub Release updates working)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF281354))
                        .border(1.dp, Color(0xFF8B5CF6), RoundedCornerShape(12.dp))
                        .clickable { onOpenUpdates() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Text("Check App Updates", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (onBackToPastApp != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1F0E45))
                            .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                            .clickable {
                                onDismiss()
                                onBackToPastApp()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Return to Full VNI App", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF3F0D24))
                        .border(1.dp, Color(0xFFF43F5E), RoundedCornerShape(12.dp))
                        .clickable { onLogout() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(17.dp))
                        Text("Log Out / Switch User", color = Color(0xFFFCA5A5), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color(0xFF94A3B8))
                    }
                }
            }
        }
    }
}

@Composable
private fun JointChevronsLogo(
    isGlowing: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(32.dp)) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

            val topColor = if (isGlowing) Color(0xFFDF7BFF) else Color(0xFFF1F5F9)
            val midColor = if (isGlowing) Color(0xFFC084FC) else Color(0xFF9333EA)
            val botColor = if (isGlowing) Color(0xFFA855F7) else Color(0xFF581C87)

            val path1 = Path().apply { moveTo(w * 0.15f, h * 0.40f); lineTo(w * 0.50f, h * 0.15f); lineTo(w * 0.85f, h * 0.40f) }
            val path2 = Path().apply { moveTo(w * 0.15f, h * 0.62f); lineTo(w * 0.50f, h * 0.37f); lineTo(w * 0.85f, h * 0.62f) }
            val path3 = Path().apply { moveTo(w * 0.15f, h * 0.84f); lineTo(w * 0.50f, h * 0.59f); lineTo(w * 0.85f, h * 0.84f) }

            drawPath(path3, color = botColor, style = stroke)
            drawPath(path2, color = midColor, style = stroke)
            drawPath(path1, color = topColor, style = stroke)
        }
    }
}

/**
 * Page 2 (Scroll Right-to-Left): Notice Panel + Message Icon with Unread Badge matching Image 3.
 */
@Composable
private fun JointNoticePanelContent(
    session: AuthSession,
    jointAccount: JointAccount,
    notices: List<JointNotice>,
    unreadChatCount: Int,
    onAddNotice: () -> Unit,
    onCompleteNotice: (JointNotice) -> Unit,
    onUpdateNotice: (JointNotice) -> Unit,
    onDeleteNoticeOnly: (String) -> Unit,
    onOpenMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    var actionNoticeTarget by remember { mutableStateOf<JointNotice?>(null) }
    var editNoticeTarget by remember { mutableStateOf<JointNotice?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Row: [ ◇ Notice | + ] pill in center/left & [ ✉️ (badge) ] message button on right matching Image 3
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF240E4F), Color(0xFF170836))))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .clickable { onAddNotice() }
                    .padding(horizontal = 22.dp, vertical = 9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = "Notice",
                        tint = Color(0xFFE879F9),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Notice",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(modifier = Modifier.width(1.dp).height(14.dp).background(Color(0xFF6B21A8)))
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Notice",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            // Message icon button with glowing unread count badge (Image 3)
            Box(
                modifier = Modifier
                    .width(90.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF14082D))
                    .border(1.2.dp, Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                    .clickable { onOpenMessages() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Email,
                    contentDescription = "Messages",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )

                if (unreadChatCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 8.dp)
                            .size(20.dp)
                            .shadow(8.dp, CircleShape, spotColor = Color(0xFFC084FC))
                            .clip(CircleShape)
                            .background(Color(0xFFA855F7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadChatCount > 99) "99" else unreadChatCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        // 2-Column Grid of Notice Cards matching Image 3
        if (notices.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No active notices.\nTap Notice + above to add one.",
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val rows = notices.chunked(2)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { notice ->
                            val assigneeLabel = when (notice.assignedUserId) {
                                jointAccount.user1Id -> jointAccount.user1FixedName
                                jointAccount.user2Id -> jointAccount.user2FixedName
                                else -> ""
                            }
                            val isAssignedToMe = (notice.assignedUserId == session.userId)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isAssignedToMe) Color(0xFF1A093E) else Color(0xFF0E0622))
                                    .border(
                                        width = if (isAssignedToMe) 1.5.dp else 1.2.dp,
                                        color = if (isAssignedToMe) Color(0xFFA855F7) else Color(0xFF6B21A8).copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .pointerInput(notice) {
                                        detectTapGestures(
                                            onLongPress = { actionNoticeTarget = notice }
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = notice.title,
                                            color = Color.White,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (assigneeLabel.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF281354))
                                                    .border(1.dp, Color(0xFF8B5CF6), RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "For: $assigneeLabel",
                                                    color = Color(0xFFE879F9),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    // Compact complete/delete "✕" button (no date clutter, moves notice to Calendar Completed)
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4C1D95))
                                            .border(1.dp, Color(0xFFA855F7), CircleShape)
                                            .clickable { onCompleteNotice(notice) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Complete & Delete Notice",
                                            tint = Color(0xFFE879F9),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    // Long-press panel -> Update / Delete (without Calendar Completed) / Cancel (Req 8)
    actionNoticeTarget?.let { target ->
        Dialog(onDismissRequest = { actionNoticeTarget = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = target.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Deleting here removes this notice permanently without moving it to Calendar Completed.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                editNoticeTarget = target
                                actionNoticeTarget = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Update", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                onDeleteNoticeOnly(target.noticeId)
                                actionNoticeTarget = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { actionNoticeTarget = null }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }
    }

    editNoticeTarget?.let { target ->
        AddJointNoticeDialog(
            jointAccount = jointAccount,
            defaultAssignedUserId = target.assignedUserId.ifBlank { session.userId },
            initialTitle = target.title,
            dialogTitle = "Update Notice",
            confirmLabel = "Save",
            onAdd = { newTitle, newAssigneeId ->
                onUpdateNotice(
                    target.copy(
                        title = newTitle,
                        assignedUserId = newAssigneeId
                    )
                )
                editNoticeTarget = null
            },
            onDismiss = { editNoticeTarget = null }
        )
    }
}

@Composable
private fun AddJointNoticeDialog(
    jointAccount: JointAccount,
    defaultAssignedUserId: String,
    initialTitle: String = "",
    dialogTitle: String = "Add Notice",
    confirmLabel: String = "Add Notice",
    onAdd: (title: String, assignedUserId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var selectedAssigneeId by remember(defaultAssignedUserId) { mutableStateOf(defaultAssignedUserId) }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(dialogTitle, color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E1045))
                        .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(Color(0xFFA855F7)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (title.isEmpty()) Text("e.g. eat, check channel, new project", color = Color(0xFF64748B), fontSize = 13.sp)
                            inner()
                        }
                    )
                }

                // Assign To: Two User Name Buttons below Notice text (Requirement 2)
                Text("Assign Notice To:", color = Color(0xFFA78BFA), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        jointAccount.user1Id to jointAccount.user1FixedName,
                        jointAccount.user2Id to jointAccount.user2FixedName
                    ).forEach { (uid, fixedName) ->
                        val active = (selectedAssigneeId == uid)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF7C3AED)))
                                    else Brush.horizontalGradient(listOf(Color(0xFF160932), Color(0xFF160932)))
                                )
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) Color(0xFFE9D5FF) else Color(0xFF581C87),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedAssigneeId = uid },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fixedName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val clean = title.trim()
                            if (clean.isNotBlank()) onAdd(clean, selectedAssigneeId)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) {
                        Text(confirmLabel, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
