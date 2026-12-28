package com.vni.app.ui.joint

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.vni.app.ui.security.HiddenPatternSetupDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.vni.app.data.model.NoteCategory
import com.vni.app.ui.security.PatternLockView

/**
 * Joint Settings Screen (Requirement 5 & 6):
 * - For non-owner users: Displays ONE clean unified section containing:
 *   1) Privacy Key (+ 9-dot pattern lock for Private Notes / Chats)
 *   2) Single Shared Google Account (used by both users so either can restore all joint data even if app is deleted)
 *   3) Upload to Cloud / Download from Cloud actions
 * - Keeps user credentials minimal (ID + password in Firebase) and hides all legacy VNI features from non-owners.
 * - For the Owner ("vishnu v"): also includes quick Switch back to Past VNI App & Updates.
 */
@Composable
fun JointSettingsUnifiedScreen(
    session: AuthSession,
    activeJointAccount: JointAccount?,
    personalNotes: List<NoteCategory>,
    effectiveTasks: List<JointTask>,
    effectiveNotices: List<JointNotice>,
    effectivePlanCategories: List<String>,
    effectivePlanTasks: List<JointPlanTaskItem>,
    effectiveTargets: Map<String, JointTarget>,
    effectiveDayNotes: Map<String, JointDayNote>,
    effectiveSentenceCategories: List<JointSentenceCategory>,
    effectiveDisciplineRules: List<JointDisciplineRule> = emptyList(),
    effectiveSleepLogs: Map<String, JointSleepLog> = emptyMap(),
    effectiveCompletedNotices: List<JointCompletedNotice> = emptyList(),
    onPersonalNotesRestored: (List<NoteCategory>) -> Unit,
    onOpenUpdates: () -> Unit,
    onBackToPastApp: (() -> Unit)?,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    // Per-account isolated privacy key & pattern (never reads Owner's or another user's key!)
    var privacyKeyText by remember(session.userId) {
        mutableStateOf(JointPrivacyManager.getPrivacyKey(context, session.userId))
    }
    var sharedGoogleEmail by remember(activeJointAccount?.sharedGoogleEmail) {
        mutableStateOf(activeJointAccount?.sharedGoogleEmail ?: "")
    }
    val scope = rememberCoroutineScope()
    var showPatternDialog by remember { mutableStateOf(false) }
    var showHiddenPatternSetup by remember { mutableStateOf(false) }
    var isPatternSet by remember(session.userId) {
        mutableStateOf(JointPrivacyManager.isPatternSet(context, session.userId))
    }
    var isUploading by remember { mutableStateOf(false) }
    var isFetchingBackups by remember { mutableStateOf(false) }
    var fetchedBackups by remember { mutableStateOf<List<JointCloudBackupItem>>(emptyList()) }
    var showRestorePicker by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070314))
            .zIndex(99f)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Row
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
                    Text("Settings", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF3F0D24))
                        .border(1.dp, Color(0xFFF43F5E), RoundedCornerShape(10.dp))
                        .clickable { onLogout() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                        Text("Log Out", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // User & Pair Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ID: ${session.username}",
                    color = Color(0xFFC084FC),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (activeJointAccount != null) {
                    Text(
                        text = "${activeJointAccount.user1FixedName} & ${activeJointAccount.user2FixedName}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // ── SINGLE UNIFIED SECTION: Privacy Key & Shared Google Account ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFFA855F7))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFF7C3AED), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFE879F9), modifier = Modifier.size(20.dp))
                        Text(
                            text = "Privacy Key & Google Cloud Backup",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Both partners share one Google Gmail and Privacy Key so all daily progress (auto-saved at 23:00 or on Send) can be restored anytime.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )

                    // Privacy Key Field
                    Text("Privacy Security Key", color = Color(0xFFC084FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = privacyKeyText,
                            onValueChange = { privacyKeyText = it },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (privacyKeyText.isEmpty()) Text("enter a key", color = Color(0xFF64748B), fontSize = 12.5.sp)
                                inner()
                            }
                        )
                    }

                    // 9-Dot Pattern setup button (tap for privacy pattern, silent 3s hold for hidden pattern)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF211047))
                            .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                            .pointerInput(session.userId) {
                                detectTapGestures(
                                    onTap = { showPatternDialog = true },
                                    onPress = {
                                        val holdJob = scope.launch {
                                            delay(3000L)
                                            showHiddenPatternSetup = true
                                        }
                                        tryAwaitRelease()
                                        holdJob.cancel()
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPatternSet) "Update Privacy Pattern (Active)" else "Set 9-Dot Privacy Pattern",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Single Google Account Field (Shared for Both Users)
                    Text("Single Google Account (For Both Users)", color = Color(0xFFC084FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .border(1.dp, Color(0xFF6D28D9), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = sharedGoogleEmail,
                            onValueChange = { sharedGoogleEmail = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (sharedGoogleEmail.isEmpty()) Text("example@gmail.com", color = Color(0xFF64748B), fontSize = 13.sp)
                                inner()
                            }
                        )
                    }

                    // Save Key & Google Account Button
                    Button(
                        onClick = {
                            val cleanKey = privacyKeyText.trim()
                            val cleanEmail = sharedGoogleEmail.trim().lowercase()
                            JointPrivacyManager.savePrivacyKey(context, session.userId, cleanKey)
                            isPatternSet = JointPrivacyManager.isPatternSet(context, session.userId)
                            if (activeJointAccount != null) {
                                JointRepository.saveJointSettingsMeta(
                                    jointId = activeJointAccount.jointId,
                                    userId = session.userId,
                                    sharedGoogleEmail = cleanEmail,
                                    privacyKey = cleanKey
                                ) { ok ->
                                    Toast.makeText(
                                        context,
                                        if (ok) "Privacy Key & Google Account saved" else "Saved locally (offline)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } else {
                                Toast.makeText(context, "Privacy Key saved for this account", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Text("Save Privacy Key & Google Account", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }

                    // Cloud Upload / Download Buttons
                    if (activeJointAccount != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFF6D28D9))))
                                    .border(1.dp, Color(0xFFC084FC), RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isUploading) {
                                        val cleanEmail = sharedGoogleEmail.trim()
                                        if (cleanEmail.isBlank()) {
                                            Toast.makeText(context, "Enter shared Gmail above first", Toast.LENGTH_SHORT).show()
                                            return@clickable
                                        }
                                        isUploading = true
                                        JointPrivacyManager.savePrivacyKey(context, session.userId, privacyKeyText)
                                        JointRepository.saveJointSettingsMeta(
                                            jointId = activeJointAccount.jointId,
                                            userId = session.userId,
                                            sharedGoogleEmail = cleanEmail,
                                            privacyKey = privacyKeyText
                                        )
                                        JointRepository.uploadJointCloudSnapshot(
                                            jointAccount = activeJointAccount,
                                            userId = session.userId,
                                            googleEmail = cleanEmail,
                                            privacyKey = privacyKeyText,
                                            personalNotes = personalNotes,
                                            tasks = effectiveTasks,
                                            notices = effectiveNotices,
                                            planCategories = effectivePlanCategories,
                                            planTasks = effectivePlanTasks,
                                            targets = effectiveTargets,
                                            dayNotes = effectiveDayNotes,
                                            sentenceCategories = effectiveSentenceCategories,
                                            disciplineRules = effectiveDisciplineRules,
                                            sleepLogs = effectiveSleepLogs,
                                            completedNotices = effectiveCompletedNotices
                                        ) { _, msg ->
                                            isUploading = false
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isUploading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text("Upload", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFF6D28D9))))
                                    .border(1.dp, Color(0xFFC084FC), RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isFetchingBackups) {
                                        val cleanEmail = sharedGoogleEmail.trim()
                                        isFetchingBackups = true
                                        JointRepository.fetchJointCloudBackups(
                                            jointAccount = activeJointAccount,
                                            userId = session.userId,
                                            googleEmail = cleanEmail
                                        ) { list ->
                                            isFetchingBackups = false
                                            if (list.isEmpty()) {
                                                Toast.makeText(context, "No cloud backups found for your account", Toast.LENGTH_SHORT).show()
                                            } else {
                                                fetchedBackups = list.take(5)
                                                showRestorePicker = true
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isFetchingBackups) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text("Download", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Owner-Only Quick Actions (Hidden completely from non-owner users!)
            if (session.isOwner && onBackToPastApp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1F0E45))
                        .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onBackToPastApp()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Return to Past VNI App", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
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
            }
        }
    }

    // ── Pattern Lock Configuration Dialog ──
    if (showPatternDialog) {
        var drawnPattern by remember { mutableStateOf(emptyList<Int>()) }
        Dialog(onDismissRequest = { showPatternDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Draw Privacy Pattern (2-4 dots)", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    PatternLockView(
                        modifier = Modifier.size(220.dp),
                        pattern = drawnPattern,
                        onPatternChange = { drawnPattern = it }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showPatternDialog = false }) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                if (drawnPattern.size >= 2) {
                                    JointPrivacyManager.savePattern(
                                        context,
                                        session.userId,
                                        drawnPattern,
                                        privacyKeyText.trim()
                                    )
                                    isPatternSet = true
                                    showPatternDialog = false
                                    Toast.makeText(context, "Privacy Pattern Updated", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Connect at least 2 dots", Toast.LENGTH_SHORT).show()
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

    // ── Pick Cloud Backup Date & Restore Dialog ──
    if (showRestorePicker && activeJointAccount != null) {
        Dialog(onDismissRequest = { showRestorePicker = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0F0724))
                    .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select Backup to Restore", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    fetchedBackups.forEach { bk ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A0B38))
                                .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                                .clickable {
                                    JointRepository.restoreJointCloudSnapshot(
                                        context = context,
                                        userId = session.userId,
                                        jointId = activeJointAccount.jointId,
                                        backup = bk,
                                        privacyKeyInput = privacyKeyText
                                    ) { ok, msg, restoredNotes ->
                                        if (ok && restoredNotes != null) {
                                            onPersonalNotesRestored(restoredNotes)
                                        }
                                        showRestorePicker = false
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(bk.dateFormatted, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showRestorePicker = false }) {
                            Text("Close", color = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }
    }

    // ── Silent 3-Second Hold Hidden Pattern Setup (Per-Account Scoped) ──
    if (showHiddenPatternSetup) {
        HiddenPatternSetupDialog(
            accountKey = session.userId,
            onDismiss = { showHiddenPatternSetup = false }
        )
    }
}

/**
 * Shared per-user Privacy Key / 9-Dot Pattern Unlock Dialog.
 * Verifies ONLY against this user's own JointPrivacyManager credentials (never global/owner keys).
 */
@Composable
fun JointPrivacyUnlockDialog(
    userId: String,
    title: String,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasPattern = JointPrivacyManager.isPatternSet(context, userId)
    val hasKey = JointPrivacyManager.getPrivacyKey(context, userId).isNotBlank()

    if (!hasPattern && !hasKey) {
        LaunchedEffect(userId) { onSuccess() }
        return
    }

    var unlockKeyInput by remember { mutableStateOf("") }
    var unlockPatternAttempt by remember { mutableStateOf(emptyList<Int>()) }
    var unlockError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F0724))
                .border(1.5.dp, Color(0xFFA855F7), RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (hasPattern) {
                    PatternLockView(
                        modifier = Modifier.size(200.dp),
                        pattern = unlockPatternAttempt,
                        onPatternChange = { attempt ->
                            unlockPatternAttempt = attempt
                            if (JointPrivacyManager.verifyPattern(context, userId, attempt)) {
                                onSuccess()
                            }
                        }
                    )
                }
                if (hasKey) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0B38))
                            .border(1.dp, Color(0xFF7C3AED), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = unlockKeyInput,
                            onValueChange = {
                                unlockKeyInput = it
                                unlockError = null
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (unlockKeyInput.isEmpty()) Text("enter a key", color = Color(0xFF64748B), fontSize = 12.5.sp)
                                inner()
                            }
                        )
                    }
                }
                if (unlockError != null) {
                    Text(unlockError!!, color = Color(0xFFF43F5E), fontSize = 12.sp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                    if (hasKey) {
                        TextButton(onClick = {
                            if (JointPrivacyManager.verifyPrivacyKey(context, userId, unlockKeyInput)) {
                                onSuccess()
                            } else {
                                unlockError = "Incorrect privacy key"
                            }
                        }) {
                            Text("Unlock", color = Color(0xFFC084FC), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
