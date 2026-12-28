package com.vni.app.ui.joint

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.mutableIntStateOf
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.vni.app.data.model.NoteCategory
import com.vni.app.data.model.NoteTopic
import com.vni.app.notifications.NotificationHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class PendingJointMutations(
    val upsertedTasks: MutableMap<String, JointTask> = linkedMapOf(),
    val deletedTaskIds: MutableSet<String> = linkedSetOf(),
    val upsertedNotices: MutableMap<String, JointNotice> = linkedMapOf(),
    val deletedNoticeIds: MutableSet<String> = linkedSetOf(),
    val upsertedCompletedNotices: MutableMap<String, JointCompletedNotice> = linkedMapOf(),
    val addedPlanCategories: MutableSet<String> = linkedSetOf(),
    val renamedPlanCategories: MutableMap<String, String> = linkedMapOf(),
    val deletedPlanCategories: MutableSet<String> = linkedSetOf(),
    val upsertedPlanTasks: MutableMap<String, JointPlanTaskItem> = linkedMapOf(),
    val deletedPlanTaskIds: MutableSet<String> = linkedSetOf(),
    val upsertedTargets: MutableMap<String, JointTarget> = linkedMapOf(),
    val upsertedDayNotes: MutableMap<String, JointDayNote> = linkedMapOf(),
    val upsertedSentenceCategories: MutableMap<String, JointSentenceCategory> = linkedMapOf(),
    val deletedSentenceCatIds: MutableSet<String> = linkedSetOf(),
    val upsertedDisciplineRules: MutableMap<String, JointDisciplineRule> = linkedMapOf(),
    val deletedDisciplineRuleIds: MutableSet<String> = linkedSetOf(),
    val upsertedCheckRules: MutableMap<String, JointCheckRule> = linkedMapOf(),
    val deletedCheckRuleIds: MutableSet<String> = linkedSetOf(),
    val upsertedSleepLogs: MutableMap<String, JointSleepLog> = linkedMapOf(),
    val upsertedNoteCategories: MutableMap<String, NoteCategory> = linkedMapOf(),
    val deletedNoteCategoryIds: MutableSet<String> = linkedSetOf()
) {
    fun count(): Int =
        upsertedTasks.size + deletedTaskIds.size +
            upsertedNotices.size + deletedNoticeIds.size + upsertedCompletedNotices.size +
            addedPlanCategories.size + renamedPlanCategories.size + deletedPlanCategories.size +
            upsertedPlanTasks.size + deletedPlanTaskIds.size +
            upsertedTargets.size + upsertedDayNotes.size +
            upsertedSentenceCategories.size + deletedSentenceCatIds.size +
            upsertedDisciplineRules.size + deletedDisciplineRuleIds.size +
            upsertedCheckRules.size + deletedCheckRuleIds.size +
            upsertedSleepLogs.size +
            upsertedNoteCategories.size + deletedNoteCategoryIds.size

    fun isEmpty(): Boolean = count() == 0
}

/**
 * Staged local sync queue for Joint Mode:
 * - Edits to tasks, task progress, notices, plan catalog, calendar targets/notes,
 *   and sentences stay local immediately (visible to the current user) until the user
 *   clicks the top Send button OR the daily 23:00 (11:00 PM) auto-sync triggers.
 * - Chat messages bypass this queue and send immediately as required.
 */
object JointSyncManager {
    private const val PREFS_NAME = "vni_joint_pending_sync"
    private const val KEY_ACTIVE_JOINT_PREFIX = "queue_"
    private const val KEY_LAST_AUTO_SYNC_DATE = "last_auto_sync_date"
    private const val KEY_LAST_KNOWN_JOINT_EMAIL_PREFIX = "email_"
    private const val AUTO_SYNC_REQUEST_CODE = 782300

    val revisionState = mutableIntStateOf(0)

    private fun queueKey(userId: String, jointId: String): String = "${KEY_ACTIVE_JOINT_PREFIX}${userId}__${jointId}"

    fun saveLastKnownJointMeta(context: Context, userId: String, jointId: String, sharedGoogleEmail: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("${KEY_LAST_KNOWN_JOINT_EMAIL_PREFIX}${userId}__${jointId}", sharedGoogleEmail)
            .putString("last_active_user_id", userId)
            .putString("last_active_joint_id", jointId)
            .apply()
    }

    fun getLastAutoSyncDate(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_AUTO_SYNC_DATE, "") ?: ""

    fun markAutoSyncDoneToday(context: Context, dateKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_AUTO_SYNC_DATE, dateKey).apply()
    }

    fun loadMutations(context: Context, userId: String, jointId: String): PendingJointMutations {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(queueKey(userId, jointId), null) ?: return PendingJointMutations()
        return parseMutations(raw)
    }

    private fun saveMutations(context: Context, userId: String, jointId: String, mut: PendingJointMutations) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(queueKey(userId, jointId), serializeMutations(mut))
            .putString("last_active_user_id", userId)
            .putString("last_active_joint_id", jointId)
            .apply()
        revisionState.intValue++
    }

    fun pendingCount(context: Context, userId: String, jointId: String): Int {
        if (userId.isBlank() || jointId.isBlank()) return 0
        return loadMutations(context, userId, jointId).count()
    }

    fun pendingCountForActiveUser(context: Context, userId: String): Int {
        if (userId.isBlank()) return 0
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "${KEY_ACTIVE_JOINT_PREFIX}${userId}__"
        var total = 0
        prefs.all.forEach { (k, v) ->
            if (k.startsWith(prefix) && v is String) {
                total += parseMutations(v).count()
            }
        }
        return total
    }

    // ── Staging Methods ──────────────────────────────────────────────────────────

    fun stageTaskUpsert(context: Context, userId: String, jointId: String, task: JointTask) {
        val mut = loadMutations(context, userId, jointId)
        val id = task.taskId.ifBlank { "loc_t_${System.currentTimeMillis()}_${(100..999).random()}" }
        val finalTask = task.copy(
            taskId = id,
            createdAt = if (task.createdAt > 0L) task.createdAt else System.currentTimeMillis()
        )
        mut.deletedTaskIds.remove(id)
        mut.upsertedTasks[id] = finalTask
        saveMutations(context, userId, jointId, mut)
    }

    fun stageTaskProgressUpdate(
        context: Context,
        userId: String,
        jointId: String,
        currentTask: JointTask,
        spentMinutes: Int,
        progressPct: Int
    ) {
        val updated = currentTask.copy(
            spentMinutes = spentMinutes.coerceAtLeast(0),
            progressPct = progressPct.coerceIn(0, 100)
        )
        stageTaskUpsert(context, userId, jointId, updated)
    }

    fun stageTaskDelete(
        context: Context,
        userId: String,
        jointId: String,
        taskId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedTasks.remove(taskId)
        if (existsRemotely) {
            mut.deletedTaskIds.add(taskId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageNoticeUpsert(context: Context, userId: String, jointId: String, notice: JointNotice) {
        val mut = loadMutations(context, userId, jointId)
        val id = notice.noticeId.ifBlank { "loc_n_${System.currentTimeMillis()}_${(100..999).random()}" }
        val finalNotice = notice.copy(
            noticeId = id,
            createdAt = if (notice.createdAt > 0L) notice.createdAt else System.currentTimeMillis()
        )
        mut.deletedNoticeIds.remove(id)
        mut.upsertedNotices[id] = finalNotice
        saveMutations(context, userId, jointId, mut)
    }

    fun stageNoticeDelete(
        context: Context,
        userId: String,
        jointId: String,
        noticeId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedNotices.remove(noticeId)
        if (existsRemotely) {
            mut.deletedNoticeIds.add(noticeId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageNoticeComplete(
        context: Context,
        userId: String,
        jointId: String,
        notice: JointNotice,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedNotices.remove(notice.noticeId)
        if (existsRemotely) {
            mut.deletedNoticeIds.add(notice.noticeId)
        }
        val completedId = "cn_${notice.noticeId.ifBlank { System.currentTimeMillis().toString() }}"
        mut.upsertedCompletedNotices[completedId] = JointCompletedNotice(
            noticeId = completedId,
            title = notice.title.trim(),
            dateKey = JointCrypto.todayDateKey(),
            completedByUserId = userId,
            assignedUserId = notice.assignedUserId,
            createdAt = System.currentTimeMillis()
        )
        saveMutations(context, userId, jointId, mut)
    }

    fun stagePlanCategory(context: Context, userId: String, jointId: String, categoryName: String) {
        val clean = categoryName.trim().replace(".", "_")
        if (clean.isBlank()) return
        val mut = loadMutations(context, userId, jointId)
        mut.deletedPlanCategories.remove(clean)
        mut.addedPlanCategories.add(clean)
        saveMutations(context, userId, jointId, mut)
    }

    fun stagePlanCategoryRename(context: Context, userId: String, jointId: String, oldName: String, newName: String) {
        val cleanOld = oldName.trim().replace(".", "_")
        val cleanNew = newName.trim().replace(".", "_")
        if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld == cleanNew) return
        val mut = loadMutations(context, userId, jointId)
        if (mut.addedPlanCategories.remove(cleanOld)) {
            mut.addedPlanCategories.add(cleanNew)
        }
        mut.renamedPlanCategories[cleanOld] = cleanNew
        mut.upsertedPlanTasks.values.filter { it.categoryName.equals(oldName, ignoreCase = true) }.forEach {
            mut.upsertedPlanTasks[it.id] = it.copy(categoryName = cleanNew)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stagePlanCategoryDelete(context: Context, userId: String, jointId: String, categoryName: String) {
        val clean = categoryName.trim().replace(".", "_")
        val mut = loadMutations(context, userId, jointId)
        mut.addedPlanCategories.remove(clean)
        mut.renamedPlanCategories.remove(clean)
        mut.deletedPlanCategories.add(clean)
        mut.upsertedPlanTasks.entries.removeAll { it.value.categoryName.equals(categoryName, ignoreCase = true) }
        saveMutations(context, userId, jointId, mut)
    }

    fun stagePlanTask(context: Context, userId: String, jointId: String, item: JointPlanTaskItem) {
        val mut = loadMutations(context, userId, jointId)
        val id = item.id.ifBlank { "loc_pt_${System.currentTimeMillis()}_${(100..999).random()}" }
        mut.deletedPlanTaskIds.remove(id)
        mut.upsertedPlanTasks[id] = item.copy(id = id)
        saveMutations(context, userId, jointId, mut)
    }

    fun stagePlanTaskDelete(
        context: Context,
        userId: String,
        jointId: String,
        taskId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedPlanTasks.remove(taskId)
        if (existsRemotely) {
            mut.deletedPlanTaskIds.add(taskId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageDisciplineRuleUpsert(context: Context, userId: String, jointId: String, rule: JointDisciplineRule) {
        val mut = loadMutations(context, userId, jointId)
        val id = rule.ruleId.ifBlank { "loc_dr_${System.currentTimeMillis()}_${(100..999).random()}" }
        mut.deletedDisciplineRuleIds.remove(id)
        mut.upsertedDisciplineRules[id] = rule.copy(
            ruleId = id,
            createdAt = if (rule.createdAt > 0L) rule.createdAt else System.currentTimeMillis()
        )
        saveMutations(context, userId, jointId, mut)
    }

    fun stageDisciplineRuleDelete(
        context: Context,
        userId: String,
        jointId: String,
        ruleId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedDisciplineRules.remove(ruleId)
        if (existsRemotely) {
            mut.deletedDisciplineRuleIds.add(ruleId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageCheckRuleUpsert(context: Context, userId: String, jointId: String, rule: JointCheckRule) {
        val mut = loadMutations(context, userId, jointId)
        val id = rule.ruleId.ifBlank { "loc_chk_${System.currentTimeMillis()}_${(100..999).random()}" }
        mut.deletedCheckRuleIds.remove(id)
        mut.upsertedCheckRules[id] = rule.copy(
            ruleId = id,
            createdAt = if (rule.createdAt > 0L) rule.createdAt else System.currentTimeMillis()
        )
        saveMutations(context, userId, jointId, mut)
    }

    fun stageCheckRuleDelete(
        context: Context,
        userId: String,
        jointId: String,
        ruleId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedCheckRules.remove(ruleId)
        if (existsRemotely) {
            mut.deletedCheckRuleIds.add(ruleId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageNoteCategoryUpsert(context: Context, userId: String, jointId: String, category: NoteCategory) {
        val mut = loadMutations(context, userId, jointId)
        val id = if (category.id != 0L) category.id else System.currentTimeMillis()
        val key = id.toString()
        mut.deletedNoteCategoryIds.remove(key)
        mut.upsertedNoteCategories[key] = category.copy(id = id)
        saveMutations(context, userId, jointId, mut)
    }

    fun stageNoteCategoryDelete(
        context: Context,
        userId: String,
        jointId: String,
        categoryId: Long,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        val key = categoryId.toString()
        mut.upsertedNoteCategories.remove(key)
        if (existsRemotely) {
            mut.deletedNoteCategoryIds.add(key)
        }
        saveMutations(context, userId, jointId, mut)
    }

    fun stageSleepLog(context: Context, userId: String, jointId: String, log: JointSleepLog) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedSleepLogs[log.key()] = log.copy(updatedAt = System.currentTimeMillis())
        saveMutations(context, userId, jointId, mut)
    }

    fun stageTarget(context: Context, userId: String, jointId: String, target: JointTarget) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedTargets[target.dateKey] = target.copy(updatedAt = System.currentTimeMillis())
        saveMutations(context, userId, jointId, mut)
    }

    fun stageDayNote(context: Context, userId: String, jointId: String, dayNote: JointDayNote) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedDayNotes[dayNote.dateKey] = dayNote.copy(updatedAt = System.currentTimeMillis())
        saveMutations(context, userId, jointId, mut)
    }

    fun stageSentenceCategoryUpsert(
        context: Context,
        userId: String,
        jointId: String,
        category: JointSentenceCategory
    ) {
        val mut = loadMutations(context, userId, jointId)
        val id = category.categoryId.ifBlank { "loc_sc_${System.currentTimeMillis()}_${(100..999).random()}" }
        mut.deletedSentenceCatIds.remove(id)
        mut.upsertedSentenceCategories[id] = category.copy(
            categoryId = id,
            updatedAt = System.currentTimeMillis()
        )
        saveMutations(context, userId, jointId, mut)
    }

    fun stageSentenceCategoryDelete(
        context: Context,
        userId: String,
        jointId: String,
        categoryId: String,
        existsRemotely: Boolean = true
    ) {
        val mut = loadMutations(context, userId, jointId)
        mut.upsertedSentenceCategories.remove(categoryId)
        if (existsRemotely) {
            mut.deletedSentenceCatIds.add(categoryId)
        }
        saveMutations(context, userId, jointId, mut)
    }

    // ── Overlay Helpers (Remote Firebase + Staged Local) ─────────────────────────

    fun overlayTasks(remote: List<JointTask>, mut: PendingJointMutations): List<JointTask> {
        val map = linkedMapOf<String, JointTask>()
        remote.forEach { t ->
            if (t.taskId !in mut.deletedTaskIds) {
                map[t.taskId] = t
            }
        }
        mut.upsertedTasks.forEach { (id, t) ->
            map[id] = t
        }
        return map.values.sortedBy { it.createdAt }
    }

    fun overlayNotices(remote: List<JointNotice>, mut: PendingJointMutations): List<JointNotice> {
        val map = linkedMapOf<String, JointNotice>()
        remote.forEach { n ->
            if (n.noticeId !in mut.deletedNoticeIds) {
                map[n.noticeId] = n
            }
        }
        mut.upsertedNotices.forEach { (id, n) ->
            map[id] = n
        }
        return map.values.sortedByDescending { it.createdAt }
    }

    fun overlayCompletedNotices(
        remote: List<JointCompletedNotice>,
        mut: PendingJointMutations
    ): List<JointCompletedNotice> {
        val map = linkedMapOf<String, JointCompletedNotice>()
        remote.forEach { cn -> map[cn.noticeId] = cn }
        mut.upsertedCompletedNotices.forEach { (id, cn) -> map[id] = cn }
        return map.values.sortedBy { it.createdAt }
    }

    fun overlayPlanCategories(remote: List<String>, mut: PendingJointMutations): List<String> =
        remote
            .filter { it !in mut.deletedPlanCategories }
            .map { mut.renamedPlanCategories[it] ?: it }
            .plus(mut.addedPlanCategories)
            .distinct()

    fun overlayPlanTasks(remote: List<JointPlanTaskItem>, mut: PendingJointMutations): List<JointPlanTaskItem> {
        val map = linkedMapOf<String, JointPlanTaskItem>()
        remote.forEach { pt ->
            if (pt.id !in mut.deletedPlanTaskIds && pt.categoryName !in mut.deletedPlanCategories) {
                val mappedCat = mut.renamedPlanCategories[pt.categoryName] ?: pt.categoryName
                map[pt.id] = pt.copy(categoryName = mappedCat)
            }
        }
        mut.upsertedPlanTasks.forEach { (id, item) -> map[id] = item }
        return map.values.toList()
    }

    fun overlayDisciplineRules(
        remote: List<JointDisciplineRule>,
        mut: PendingJointMutations
    ): List<JointDisciplineRule> {
        val map = linkedMapOf<String, JointDisciplineRule>()
        remote.forEach { dr ->
            if (dr.ruleId !in mut.deletedDisciplineRuleIds) map[dr.ruleId] = dr
        }
        mut.upsertedDisciplineRules.forEach { (id, dr) ->
            val existingComments = map[id]?.comments ?: emptyList()
            map[id] = if (dr.comments.isEmpty() && existingComments.isNotEmpty()) {
                dr.copy(comments = existingComments)
            } else dr
        }
        return map.values.sortedBy { it.createdAt }
    }

    fun overlayCheckRules(
        remote: List<JointCheckRule>,
        mut: PendingJointMutations
    ): List<JointCheckRule> {
        val map = linkedMapOf<String, JointCheckRule>()
        remote.forEach { cr ->
            if (cr.ruleId !in mut.deletedCheckRuleIds) map[cr.ruleId] = cr
        }
        mut.upsertedCheckRules.forEach { (id, cr) -> map[id] = cr }
        return map.values.sortedBy { it.createdAt }
    }

    fun overlayNoteCategories(
        remote: List<NoteCategory>,
        mut: PendingJointMutations
    ): List<NoteCategory> {
        val map = linkedMapOf<Long, NoteCategory>()
        remote.forEach { nc ->
            if (nc.id.toString() !in mut.deletedNoteCategoryIds) map[nc.id] = nc
        }
        mut.upsertedNoteCategories.forEach { (_, nc) -> map[nc.id] = nc }
        return map.values.sortedBy { it.id }
    }

    fun overlaySleepLogs(remote: Map<String, JointSleepLog>, mut: PendingJointMutations): Map<String, JointSleepLog> {
        val map = remote.toMutableMap()
        mut.upsertedSleepLogs.forEach { (k, v) -> map[k] = v }
        return map
    }

    fun overlayTargets(remote: Map<String, JointTarget>, mut: PendingJointMutations): Map<String, JointTarget> {
        val map = remote.toMutableMap()
        mut.upsertedTargets.forEach { (key, target) ->
            if (target.title.isBlank()) map.remove(key) else map[key] = target
        }
        return map
    }

    fun overlayDayNotes(remote: Map<String, JointDayNote>, mut: PendingJointMutations): Map<String, JointDayNote> {
        val map = remote.toMutableMap()
        mut.upsertedDayNotes.forEach { (key, dn) ->
            if (dn.note.isBlank()) map.remove(key) else map[key] = dn
        }
        return map
    }

    fun overlaySentenceCategories(
        remote: List<JointSentenceCategory>,
        mut: PendingJointMutations
    ): List<JointSentenceCategory> {
        val map = linkedMapOf<String, JointSentenceCategory>()
        remote.forEach { sc ->
            if (sc.categoryId !in mut.deletedSentenceCatIds) {
                map[sc.categoryId] = sc
            }
        }
        mut.upsertedSentenceCategories.forEach { (id, sc) ->
            map[id] = sc
        }
        return map.values.sortedBy { it.name.lowercase() }
    }

    // ── Flush Staged Changes to Firebase RTDB + Cloud Backup ─────────────────────

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: SecurityException) {
            true
        } catch (_: Exception) {
            true
        }
    }

    fun flushPendingToFirebase(
        context: Context,
        userId: String,
        jointAccount: JointAccount,
        effectiveTasks: List<JointTask>? = null,
        effectiveNotices: List<JointNotice>? = null,
        effectivePlanCategories: List<String>? = null,
        effectivePlanTasks: List<JointPlanTaskItem>? = null,
        effectiveTargets: Map<String, JointTarget>? = null,
        effectiveDayNotes: Map<String, JointDayNote>? = null,
        effectiveSentences: List<JointSentenceCategory>? = null,
        effectiveDisciplineRules: List<JointDisciplineRule>? = null,
        effectiveSleepLogs: Map<String, JointSleepLog>? = null,
        effectiveCompletedNotices: List<JointCompletedNotice>? = null,
        personalNotes: List<NoteCategory>? = null,
        onComplete: (Boolean, Int, String) -> Unit = { _, _, _ -> }
    ) {
        val jointId = jointAccount.jointId
        val mut = loadMutations(context, userId, jointId)
        val flushedCount = mut.count()

        if (!isNetworkAvailable(context)) {
            onComplete(false, 0, "No internet connection — saved locally & will upload automatically when online")
            return
        }

        val fbTasks = mutableListOf<Task<*>>()

        mut.upsertedTasks.values.forEach { fbTasks.add(JointRepository.writeJointTaskDirect(jointId, it)) }
        mut.deletedTaskIds.forEach { fbTasks.add(JointRepository.deleteJointTask(jointId, it)) }

        mut.upsertedNotices.values.forEach { fbTasks.add(JointRepository.writeJointNoticeDirect(jointId, it)) }
        mut.deletedNoticeIds.forEach { fbTasks.add(JointRepository.deleteJointNotice(jointId, it)) }
        mut.upsertedCompletedNotices.values.forEach { fbTasks.add(JointRepository.writeJointCompletedNoticeDirect(jointId, it)) }

        mut.addedPlanCategories.forEach { JointRepository.addJointPlanCategory(jointId, it)?.let { t -> fbTasks.add(t) } }
        mut.renamedPlanCategories.forEach { (oldName, newName) ->
            JointRepository.renameJointPlanCategory(jointId, oldName, newName)?.let { t -> fbTasks.add(t) }
        }
        mut.deletedPlanCategories.forEach { fbTasks.add(JointRepository.deleteJointPlanCategory(jointId, it)) }
        mut.upsertedPlanTasks.values.forEach { fbTasks.add(JointRepository.writeJointPlanTaskDirect(jointId, it)) }
        mut.deletedPlanTaskIds.forEach { JointRepository.deleteJointPlanTask(jointId, it)?.let { t -> fbTasks.add(t) } }

        mut.upsertedTargets.values.forEach {
            fbTasks.add(JointRepository.saveJointTarget(jointId, it.dateKey, it.title, it.createdByUserId.ifBlank { userId }))
        }
        mut.upsertedDayNotes.values.forEach {
            fbTasks.add(JointRepository.saveJointDayNote(jointId, it.dateKey, it.note))
        }

        mut.upsertedSentenceCategories.values.forEach {
            fbTasks.add(JointRepository.writeJointSentenceCategoryDirect(jointId, it))
        }
        mut.deletedSentenceCatIds.forEach {
            fbTasks.add(JointRepository.deleteJointSentenceCategoryDirect(jointId, it))
        }

        mut.upsertedDisciplineRules.values.forEach {
            fbTasks.add(JointRepository.writeJointDisciplineRuleDirect(jointId, it))
        }
        mut.deletedDisciplineRuleIds.forEach {
            fbTasks.add(JointRepository.deleteJointDisciplineRule(jointId, it))
        }

        mut.upsertedCheckRules.values.forEach {
            fbTasks.add(JointRepository.writeJointCheckRuleDirect(jointId, it))
        }
        mut.deletedCheckRuleIds.forEach {
            fbTasks.add(JointRepository.deleteJointCheckRule(jointId, it))
        }

        mut.upsertedSleepLogs.values.forEach {
            JointRepository.writeJointSleepLogDirect(jointId, it)?.let { t -> fbTasks.add(t) }
        }

        mut.upsertedNoteCategories.values.forEach {
            fbTasks.add(JointRepository.writeJointNoteCategoryDirect(jointId, it, userId))
        }
        mut.deletedNoteCategoryIds.forEach { key ->
            key.toLongOrNull()?.let { catId ->
                fbTasks.add(JointRepository.deleteJointNoteCategoryDirect(jointId, catId))
            }
        }

        fbTasks.add(JointRepository.markJointSyncedNow(jointId))

        // Clear local staged queue only once Firebase confirms commit so deleted/edited items never flicker back
        Tasks.whenAllComplete(fbTasks).addOnCompleteListener {
            saveMutations(context, userId, jointId, PendingJointMutations())
            val email = jointAccount.sharedGoogleEmail.trim()
            if (email.isNotBlank() && effectiveTasks != null) {
                val privacyKey = JointPrivacyManager.getPrivacyKey(context, userId)
                JointRepository.uploadJointCloudSnapshot(
                    jointAccount = jointAccount,
                    userId = userId,
                    googleEmail = email,
                    privacyKey = privacyKey,
                    personalNotes = personalNotes ?: JointRepository.loadUserNotes(context, userId),
                    tasks = effectiveTasks,
                    notices = effectiveNotices ?: emptyList(),
                    planCategories = effectivePlanCategories ?: listOf("Primary", "Secondary", "Eventually"),
                    planTasks = effectivePlanTasks ?: emptyList(),
                    targets = effectiveTargets ?: emptyMap(),
                    dayNotes = effectiveDayNotes ?: emptyMap(),
                    sentenceCategories = effectiveSentences ?: emptyList(),
                    disciplineRules = effectiveDisciplineRules ?: emptyList(),
                    sleepLogs = effectiveSleepLogs ?: emptyMap(),
                    completedNotices = effectiveCompletedNotices ?: emptyList()
                ) { _, _ -> }
            }

            val msg = if (flushedCount > 0) {
                "Sent $flushedCount update(s) to ${jointAccount.getPartnerFixedName(userId)}!"
            } else {
                "Synced with ${jointAccount.getPartnerFixedName(userId)}!"
            }
            onComplete(true, flushedCount, msg)
        }
    }

    /**
     * Flushes all saved pending queues across joint accounts for a user (used by 23:00 auto-sync,
     * connectivity regain auto-sync, and Owner's main VNI bar Send icon).
     */
    fun flushAllQueuesForUser(context: Context, userId: String, onComplete: (Int) -> Unit = {}) {
        if (!isNetworkAvailable(context)) {
            onComplete(0)
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "${KEY_ACTIVE_JOINT_PREFIX}${userId}__"
        var totalFlushed = 0
        val allTasks = mutableListOf<Task<*>>()
        val flushedJointIds = mutableListOf<String>()

        prefs.all.forEach { (key, value) ->
            if (key.startsWith(prefix) && value is String) {
                val jointId = key.removePrefix(prefix)
                val mut = parseMutations(value)
                if (!mut.isEmpty() && jointId.isNotBlank()) {
                    totalFlushed += mut.count()
                    flushedJointIds.add(jointId)
                    mut.upsertedTasks.values.forEach { allTasks.add(JointRepository.writeJointTaskDirect(jointId, it)) }
                    mut.deletedTaskIds.forEach { allTasks.add(JointRepository.deleteJointTask(jointId, it)) }
                    mut.upsertedNotices.values.forEach { allTasks.add(JointRepository.writeJointNoticeDirect(jointId, it)) }
                    mut.deletedNoticeIds.forEach { allTasks.add(JointRepository.deleteJointNotice(jointId, it)) }
                    mut.upsertedCompletedNotices.values.forEach { allTasks.add(JointRepository.writeJointCompletedNoticeDirect(jointId, it)) }
                    mut.addedPlanCategories.forEach { JointRepository.addJointPlanCategory(jointId, it)?.let { t -> allTasks.add(t) } }
                    mut.renamedPlanCategories.forEach { (o, n) -> JointRepository.renameJointPlanCategory(jointId, o, n)?.let { t -> allTasks.add(t) } }
                    mut.deletedPlanCategories.forEach { allTasks.add(JointRepository.deleteJointPlanCategory(jointId, it)) }
                    mut.upsertedPlanTasks.values.forEach { allTasks.add(JointRepository.writeJointPlanTaskDirect(jointId, it)) }
                    mut.deletedPlanTaskIds.forEach { JointRepository.deleteJointPlanTask(jointId, it)?.let { t -> allTasks.add(t) } }
                    mut.upsertedTargets.values.forEach {
                        allTasks.add(JointRepository.saveJointTarget(jointId, it.dateKey, it.title, it.createdByUserId.ifBlank { userId }))
                    }
                    mut.upsertedDayNotes.values.forEach {
                        allTasks.add(JointRepository.saveJointDayNote(jointId, it.dateKey, it.note))
                    }
                    mut.upsertedSentenceCategories.values.forEach {
                        allTasks.add(JointRepository.writeJointSentenceCategoryDirect(jointId, it))
                    }
                    mut.deletedSentenceCatIds.forEach {
                        allTasks.add(JointRepository.deleteJointSentenceCategoryDirect(jointId, it))
                    }
                    mut.upsertedDisciplineRules.values.forEach {
                        allTasks.add(JointRepository.writeJointDisciplineRuleDirect(jointId, it))
                    }
                    mut.deletedDisciplineRuleIds.forEach {
                        allTasks.add(JointRepository.deleteJointDisciplineRule(jointId, it))
                    }
                    mut.upsertedCheckRules.values.forEach {
                        allTasks.add(JointRepository.writeJointCheckRuleDirect(jointId, it))
                    }
                    mut.deletedCheckRuleIds.forEach {
                        allTasks.add(JointRepository.deleteJointCheckRule(jointId, it))
                    }
                    mut.upsertedSleepLogs.values.forEach {
                        JointRepository.writeJointSleepLogDirect(jointId, it)?.let { t -> allTasks.add(t) }
                    }
                    mut.upsertedNoteCategories.values.forEach {
                        allTasks.add(JointRepository.writeJointNoteCategoryDirect(jointId, it, userId))
                    }
                    mut.deletedNoteCategoryIds.forEach { key ->
                        key.toLongOrNull()?.let { catId ->
                            allTasks.add(JointRepository.deleteJointNoteCategoryDirect(jointId, catId))
                        }
                    }
                    allTasks.add(JointRepository.markJointSyncedNow(jointId))
                }
            }
        }

        if (allTasks.isEmpty()) {
            onComplete(0)
            return
        }
        Tasks.whenAllComplete(allTasks).addOnCompleteListener {
            flushedJointIds.forEach { jId -> saveMutations(context, userId, jId, PendingJointMutations()) }
            onComplete(totalFlushed)
        }
    }

    // ── Daily 23:00 (11:00 PM) Auto-Sync Scheduler ───────────────────────────────

    fun scheduleDaily2300Sync(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, JointAutoSyncReceiver::class.java).apply {
            action = JointAutoSyncReceiver.ACTION_DAILY_AUTO_SYNC
        }
        val pi = PendingIntent.getBroadcast(
            context,
            AUTO_SYNC_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    // ── JSON Serialization ───────────────────────────────────────────────────────

    private fun serializeMutations(mut: PendingJointMutations): String {
        val root = JSONObject()

        val tArr = JSONArray()
        mut.upsertedTasks.values.forEach { t ->
            tArr.put(JSONObject().apply {
                put("taskId", t.taskId)
                put("dateKey", t.dateKey)
                put("assignedUserId", t.assignedUserId)
                put("title", t.title)
                put("targetMinutes", t.targetMinutes)
                put("spentMinutes", t.spentMinutes)
                put("progressPct", t.progressPct)
                put("createdAt", t.createdAt)
            })
        }
        root.put("upsertedTasks", tArr)
        root.put("deletedTaskIds", JSONArray(mut.deletedTaskIds.toList()))

        val nArr = JSONArray()
        mut.upsertedNotices.values.forEach { n ->
            nArr.put(JSONObject().apply {
                put("noticeId", n.noticeId)
                put("title", n.title)
                put("dateText", n.dateText)
                put("createdByUserId", n.createdByUserId)
                put("assignedUserId", n.assignedUserId)
                put("createdAt", n.createdAt)
            })
        }
        root.put("upsertedNotices", nArr)
        root.put("deletedNoticeIds", JSONArray(mut.deletedNoticeIds.toList()))

        val cnArr = JSONArray()
        mut.upsertedCompletedNotices.values.forEach { cn ->
            cnArr.put(JSONObject().apply {
                put("noticeId", cn.noticeId)
                put("title", cn.title)
                put("dateKey", cn.dateKey)
                put("completedByUserId", cn.completedByUserId)
                put("assignedUserId", cn.assignedUserId)
                put("createdAt", cn.createdAt)
            })
        }
        root.put("upsertedCompletedNotices", cnArr)

        root.put("addedPlanCategories", JSONArray(mut.addedPlanCategories.toList()))
        val renObj = JSONObject()
        mut.renamedPlanCategories.forEach { (k, v) -> renObj.put(k, v) }
        root.put("renamedPlanCategories", renObj)
        root.put("deletedPlanCategories", JSONArray(mut.deletedPlanCategories.toList()))
        root.put("deletedPlanTaskIds", JSONArray(mut.deletedPlanTaskIds.toList()))

        val ptArr = JSONArray()
        mut.upsertedPlanTasks.values.forEach { pt ->
            ptArr.put(JSONObject().apply {
                put("id", pt.id)
                put("categoryName", pt.categoryName)
                put("name", pt.name)
                put("defaultMinutes", pt.defaultMinutes)
            })
        }
        root.put("upsertedPlanTasks", ptArr)

        val tgArr = JSONArray()
        mut.upsertedTargets.values.forEach { tg ->
            tgArr.put(JSONObject().apply {
                put("dateKey", tg.dateKey)
                put("title", tg.title)
                put("createdByUserId", tg.createdByUserId)
                put("updatedAt", tg.updatedAt)
            })
        }
        root.put("upsertedTargets", tgArr)

        val dnArr = JSONArray()
        mut.upsertedDayNotes.values.forEach { dn ->
            dnArr.put(JSONObject().apply {
                put("dateKey", dn.dateKey)
                put("note", dn.note)
                put("updatedAt", dn.updatedAt)
            })
        }
        root.put("upsertedDayNotes", dnArr)

        val scArr = JSONArray()
        mut.upsertedSentenceCategories.values.forEach { sc ->
            scArr.put(JSONObject().apply {
                put("categoryId", sc.categoryId)
                put("ownerUserId", sc.ownerUserId)
                put("name", sc.name)
                put("sentences", JSONArray(sc.sentences))
                put("updatedAt", sc.updatedAt)
            })
        }
        root.put("upsertedSentenceCategories", scArr)
        root.put("deletedSentenceCatIds", JSONArray(mut.deletedSentenceCatIds.toList()))

        val drArr = JSONArray()
        mut.upsertedDisciplineRules.values.forEach { dr ->
            drArr.put(JSONObject().apply {
                put("ruleId", dr.ruleId)
                put("title", dr.title)
                put("createdByUserId", dr.createdByUserId)
                put("createdAt", dr.createdAt)
            })
        }
        root.put("upsertedDisciplineRules", drArr)
        root.put("deletedDisciplineRuleIds", JSONArray(mut.deletedDisciplineRuleIds.toList()))

        val crArr = JSONArray()
        mut.upsertedCheckRules.values.forEach { cr ->
            crArr.put(JSONObject().apply {
                put("ruleId", cr.ruleId)
                put("title", cr.title)
                put("createdByUserId", cr.createdByUserId)
                put("createdAt", cr.createdAt)
                put("notes", cr.notes)
            })
        }
        root.put("upsertedCheckRules", crArr)
        root.put("deletedCheckRuleIds", JSONArray(mut.deletedCheckRuleIds.toList()))

        val slArr = JSONArray()
        mut.upsertedSleepLogs.values.forEach { sl ->
            slArr.put(JSONObject().apply {
                put("dateKey", sl.dateKey)
                put("userId", sl.userId)
                put("wakeUpTime", sl.wakeUpTime)
                put("sleepTime", sl.sleepTime)
                put("updatedAt", sl.updatedAt)
            })
        }
        root.put("upsertedSleepLogs", slArr)

        val ncArr = JSONArray()
        mut.upsertedNoteCategories.values.forEach { nc ->
            ncArr.put(JSONObject().apply {
                put("id", nc.id)
                put("section", nc.section)
                put("name", nc.name)
                val tArrNotes = JSONArray()
                nc.topics.forEach { top ->
                    tArrNotes.put(JSONObject().apply {
                        put("id", top.id)
                        put("title", top.title)
                        put("content", top.content)
                        put("formatType", top.formatType)
                        put("timestamp", top.timestamp)
                    })
                }
                put("topics", tArrNotes)
            })
        }
        root.put("upsertedNoteCategories", ncArr)
        root.put("deletedNoteCategoryIds", JSONArray(mut.deletedNoteCategoryIds.toList()))

        return root.toString()
    }

    private fun parseMutations(raw: String): PendingJointMutations {
        val mut = PendingJointMutations()
        return try {
            val root = JSONObject(raw)

            root.optJSONArray("upsertedTasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val task = JointTask(
                        taskId = o.optString("taskId"),
                        dateKey = o.optString("dateKey"),
                        assignedUserId = o.optString("assignedUserId"),
                        title = o.optString("title"),
                        targetMinutes = o.optInt("targetMinutes", 30),
                        spentMinutes = o.optInt("spentMinutes", 0),
                        progressPct = o.optInt("progressPct", 0),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                    if (task.taskId.isNotBlank()) mut.upsertedTasks[task.taskId] = task
                }
            }
            root.optJSONArray("deletedTaskIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedTaskIds.add(arr.optString(i))
            }

            root.optJSONArray("upsertedNotices")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val n = JointNotice(
                        noticeId = o.optString("noticeId"),
                        title = o.optString("title"),
                        dateText = o.optString("dateText"),
                        createdByUserId = o.optString("createdByUserId"),
                        assignedUserId = o.optString("assignedUserId"),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                    if (n.noticeId.isNotBlank()) mut.upsertedNotices[n.noticeId] = n
                }
            }
            root.optJSONArray("deletedNoticeIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedNoticeIds.add(arr.optString(i))
            }
            root.optJSONArray("upsertedCompletedNotices")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cn = JointCompletedNotice(
                        noticeId = o.optString("noticeId"),
                        title = o.optString("title"),
                        dateKey = o.optString("dateKey"),
                        completedByUserId = o.optString("completedByUserId"),
                        assignedUserId = o.optString("assignedUserId"),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                    if (cn.noticeId.isNotBlank()) mut.upsertedCompletedNotices[cn.noticeId] = cn
                }
            }

            root.optJSONArray("addedPlanCategories")?.let { arr ->
                for (i in 0 until arr.length()) mut.addedPlanCategories.add(arr.optString(i))
            }
            root.optJSONObject("renamedPlanCategories")?.let { ren ->
                ren.keys().forEach { k -> mut.renamedPlanCategories[k] = ren.optString(k) }
            }
            root.optJSONArray("deletedPlanCategories")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedPlanCategories.add(arr.optString(i))
            }
            root.optJSONArray("deletedPlanTaskIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedPlanTaskIds.add(arr.optString(i))
            }

            root.optJSONArray("upsertedPlanTasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pt = JointPlanTaskItem(
                        id = o.optString("id"),
                        categoryName = o.optString("categoryName"),
                        name = o.optString("name"),
                        defaultMinutes = o.optInt("defaultMinutes", 45)
                    )
                    if (pt.id.isNotBlank()) mut.upsertedPlanTasks[pt.id] = pt
                }
            }

            root.optJSONArray("upsertedTargets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val tg = JointTarget(
                        dateKey = o.optString("dateKey"),
                        title = o.optString("title"),
                        createdByUserId = o.optString("createdByUserId"),
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                    if (tg.dateKey.isNotBlank()) mut.upsertedTargets[tg.dateKey] = tg
                }
            }

            root.optJSONArray("upsertedDayNotes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val dn = JointDayNote(
                        dateKey = o.optString("dateKey"),
                        note = o.optString("note"),
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                    if (dn.dateKey.isNotBlank()) mut.upsertedDayNotes[dn.dateKey] = dn
                }
            }

            root.optJSONArray("upsertedSentenceCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val sArr = o.optJSONArray("sentences") ?: JSONArray()
                    val sList = (0 until sArr.length()).map { idx -> sArr.optString(idx) }
                    val sc = JointSentenceCategory(
                        categoryId = o.optString("categoryId"),
                        ownerUserId = o.optString("ownerUserId"),
                        name = o.optString("name"),
                        sentences = sList,
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                    if (sc.categoryId.isNotBlank()) mut.upsertedSentenceCategories[sc.categoryId] = sc
                }
            }
            root.optJSONArray("deletedSentenceCatIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedSentenceCatIds.add(arr.optString(i))
            }

            root.optJSONArray("upsertedDisciplineRules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val dr = JointDisciplineRule(
                        ruleId = o.optString("ruleId"),
                        title = o.optString("title"),
                        createdByUserId = o.optString("createdByUserId"),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                    if (dr.ruleId.isNotBlank()) mut.upsertedDisciplineRules[dr.ruleId] = dr
                }
            }
            root.optJSONArray("deletedDisciplineRuleIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedDisciplineRuleIds.add(arr.optString(i))
            }
            root.optJSONArray("upsertedCheckRules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cr = JointCheckRule(
                        ruleId = o.optString("ruleId"),
                        title = o.optString("title"),
                        createdByUserId = o.optString("createdByUserId"),
                        createdAt = o.optLong("createdAt", 0L),
                        notes = o.optString("notes", "")
                    )
                    if (cr.ruleId.isNotBlank()) mut.upsertedCheckRules[cr.ruleId] = cr
                }
            }
            root.optJSONArray("deletedCheckRuleIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedCheckRuleIds.add(arr.optString(i))
            }
            root.optJSONArray("upsertedSleepLogs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val sl = JointSleepLog(
                        dateKey = o.optString("dateKey"),
                        userId = o.optString("userId"),
                        wakeUpTime = o.optString("wakeUpTime"),
                        sleepTime = o.optString("sleepTime"),
                        updatedAt = o.optLong("updatedAt", 0L)
                    )
                    if (sl.dateKey.isNotBlank() && sl.userId.isNotBlank()) {
                        mut.upsertedSleepLogs[sl.key()] = sl
                    }
                }
            }

            root.optJSONArray("upsertedNoteCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optLong("id", 0L)
                    if (id != 0L) {
                        val topicsArr = o.optJSONArray("topics") ?: JSONArray()
                        val topics = (0 until topicsArr.length()).map { j ->
                            val tObj = topicsArr.getJSONObject(j)
                            NoteTopic(
                                id = tObj.optLong("id", System.currentTimeMillis() + j),
                                title = tObj.optString("title", ""),
                                content = tObj.optString("content", ""),
                                formatType = tObj.optString("formatType", "POINTS"),
                                timestamp = tObj.optLong("timestamp", System.currentTimeMillis())
                            )
                        }
                        mut.upsertedNoteCategories[id.toString()] = NoteCategory(
                            id = id,
                            section = o.optString("section", "GENERAL"),
                            name = o.optString("name", ""),
                            topics = topics
                        )
                    }
                }
            }
            root.optJSONArray("deletedNoteCategoryIds")?.let { arr ->
                for (i in 0 until arr.length()) mut.deletedNoteCategoryIds.add(arr.optString(i))
            }

            mut
        } catch (_: Exception) {
            mut
        }
    }
}

class JointAutoSyncReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DAILY_AUTO_SYNC = "com.vni.app.action.JOINT_DAILY_AUTO_SYNC_2300"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            JointSyncManager.scheduleDaily2300Sync(context)
            return
        }
        val session = JointRepository.getSavedSession(context)
        val isOwnerOrMain = !session.isLoggedIn || session.isOwner || session.userId == JointCrypto.OWNER_USER_ID
        val pendingResult = goAsync()
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        fun finishSafe() {
            if (finished.compareAndSet(false, true)) {
                try { pendingResult.finish() } catch (_: Exception) {}
            }
        }
        val todayKey = JointCrypto.todayDateKey()
        if (session.isLoggedIn) {
            JointSyncManager.flushAllQueuesForUser(context, session.userId) { flushed ->
                JointSyncManager.markAutoSyncDoneToday(context, todayKey)
                if (isOwnerOrMain) {
                    com.vni.app.SimpleHomeViewModel.uploadMainAccountToFirebaseFromContext(context) { mainOk, _ ->
                        val msg = buildString {
                            append(if (flushed > 0) "Synced $flushed Joint update(s). " else "Joint progress synced. ")
                            append(if (mainOk) "Main account uploaded to Firebase." else "Main account saved locally.")
                        }
                        NotificationHelper.sendNotification(
                            context = context,
                            title = "Daily 11:00 PM Progress Saved",
                            message = msg,
                            notificationId = 78231,
                            channelId = NotificationHelper.CHANNEL_REMINDERS_ID
                        )
                        finishSafe()
                    }
                } else {
                    NotificationHelper.sendNotification(
                        context = context,
                        title = "Daily 11:00 PM Progress Saved",
                        message = if (flushed > 0) "Automatically synced $flushed pending update(s) with your partner." else "Today's Joint Consistency progress is backed up.",
                        notificationId = 78231,
                        channelId = NotificationHelper.CHANNEL_REMINDERS_ID
                    )
                    finishSafe()
                }
            }
        } else {
            com.vni.app.SimpleHomeViewModel.uploadMainAccountToFirebaseFromContext(context) { mainOk, _ ->
                JointSyncManager.markAutoSyncDoneToday(context, todayKey)
                NotificationHelper.sendNotification(
                    context = context,
                    title = "Daily 11:00 PM Backup",
                    message = if (mainOk) "All app changes automatically uploaded to Firebase." else "No internet — backup queued for auto upload.",
                    notificationId = 78231,
                    channelId = NotificationHelper.CHANNEL_REMINDERS_ID
                )
                finishSafe()
            }
        }
        JointSyncManager.scheduleDaily2300Sync(context)
    }
}

/**
 * Tracks seen partner-originated items from Firebase RTDB and fires real-time Android notifications
 * for newly assigned tasks, added notices, added sentences, added calendar notes, and new messages.
 */
object JointPartnerNotifier {
    private const val PREFS_NAME = "vni_joint_partner_notifs"

    private fun checkAndUpdateSeenSet(
        context: Context,
        key: String,
        currentIds: Set<String>
    ): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val initialized = prefs.getBoolean("${key}_init", false)
        val prev = prefs.getStringSet(key, emptySet()) ?: emptySet()
        prefs.edit()
            .putBoolean("${key}_init", true)
            .putStringSet(key, currentIds)
            .apply()
        return if (!initialized) emptySet() else (currentIds - prev)
    }

    fun checkPartnerTasks(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteTasks: List<JointTask>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val newIds = checkAndUpdateSeenSet(
            context,
            "tasks_${myUserId}_${jointAccount.jointId}",
            remoteTasks.map { it.taskId }.toSet()
        )
        if (!notificationsEnabled || newIds.isEmpty()) return
        remoteTasks.filter { it.taskId in newIds && it.assignedUserId == myUserId }.take(3).forEachIndexed { idx, t ->
            NotificationHelper.sendNotification(
                context = context,
                title = "Assigned Task For You",
                message = "$partnerName assigned task: ${t.title} (${t.targetMinutes}m)",
                notificationId = 79100 + idx,
                channelId = NotificationHelper.CHANNEL_REMINDERS_ID
            )
        }
    }

    fun checkPartnerNotices(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteNotices: List<JointNotice>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val newIds = checkAndUpdateSeenSet(
            context,
            "notices_${myUserId}_${jointAccount.jointId}",
            remoteNotices.map { it.noticeId }.toSet()
        )
        if (!notificationsEnabled || newIds.isEmpty()) return
        remoteNotices.filter { it.noticeId in newIds && it.createdByUserId != myUserId }.take(3).forEachIndexed { idx, n ->
            NotificationHelper.sendNotification(
                context = context,
                title = "New Notice Added",
                message = "$partnerName added notice: ${n.title}",
                notificationId = 79200 + idx,
                channelId = NotificationHelper.CHANNEL_NOTICES_ID
            )
        }
    }

    fun checkPartnerSentences(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteSentences: List<JointSentenceCategory>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val tokens = remoteSentences
            .filter { it.ownerUserId != myUserId }
            .map { "${it.categoryId}_${it.sentences.size}_${it.updatedAt}" }
            .toSet()
        val newTokens = checkAndUpdateSeenSet(
            context,
            "sentences_${myUserId}_${jointAccount.jointId}",
            tokens
        )
        if (!notificationsEnabled || newTokens.isEmpty()) return
        val firstCat = remoteSentences.firstOrNull {
            it.ownerUserId != myUserId && "${it.categoryId}_${it.sentences.size}_${it.updatedAt}" in newTokens
        }
        if (firstCat != null) {
            NotificationHelper.sendNotification(
                context = context,
                title = "Added Sentence",
                message = "$partnerName added sentence in ${firstCat.name}",
                notificationId = 79301,
                channelId = NotificationHelper.CHANNEL_MOTIVES_ID
            )
        }
    }

    fun checkPartnerDayNotes(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteDayNotes: Map<String, JointDayNote>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val tokens = remoteDayNotes.values.map { "${it.dateKey}_${it.updatedAt}" }.toSet()
        val newTokens = checkAndUpdateSeenSet(
            context,
            "daynotes_${myUserId}_${jointAccount.jointId}",
            tokens
        )
        if (!notificationsEnabled || newTokens.isEmpty()) return
        val latest = remoteDayNotes.values.firstOrNull { "${it.dateKey}_${it.updatedAt}" in newTokens }
        if (latest != null && (System.currentTimeMillis() - latest.updatedAt) < 120_000L) {
            NotificationHelper.sendNotification(
                context = context,
                title = "Added Notes",
                message = "$partnerName updated note for ${latest.dateKey}",
                notificationId = 79401,
                channelId = NotificationHelper.CHANNEL_NOTICES_ID
            )
        }
    }

    fun checkPartnerChatMessages(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        chatCategories: List<JointChatCategory>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val allPartnerUnread = chatCategories.flatMap { cat ->
            cat.topics.flatMap { topic ->
                topic.messages.filter { it.senderUserId != myUserId && !it.isReadByPartner }
            }
        }
        val newIds = checkAndUpdateSeenSet(
            context,
            "msgs_${myUserId}_${jointAccount.jointId}",
            allPartnerUnread.map { it.messageId }.toSet()
        )
        if (!notificationsEnabled || newIds.isEmpty()) return
        val latest = allPartnerUnread.lastOrNull { it.messageId in newIds }
        if (latest != null) {
            NotificationHelper.sendNotification(
                context = context,
                title = "$partnerName messaged you",
                message = latest.text,
                notificationId = 79501,
                channelId = NotificationHelper.CHANNEL_NOTICES_ID
            )
        }
    }

    fun checkPartnerDiscipline(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteRules: List<JointDisciplineRule>,
        notificationsEnabled: Boolean
    ) {
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val unreadComments = remoteRules.flatMap { r ->
            r.comments.filter { it.senderUserId != myUserId && !it.isReadByPartner }.map { r.title to it }
        }
        val newIds = checkAndUpdateSeenSet(
            context,
            "disc_comments_${myUserId}_${jointAccount.jointId}",
            unreadComments.map { it.second.commentId }.toSet()
        )
        if (!notificationsEnabled || newIds.isEmpty()) return
        val latest = unreadComments.lastOrNull { it.second.commentId in newIds }
        if (latest != null) {
            NotificationHelper.sendNotification(
                context = context,
                title = "$partnerName commented on Discipline",
                message = "${latest.first}: ${latest.second.text}",
                notificationId = 79601,
                channelId = NotificationHelper.CHANNEL_NOTICES_ID
            )
        }
    }

    fun checkPartnerNotes(
        context: Context,
        jointAccount: JointAccount,
        myUserId: String,
        remoteNotes: List<NoteCategory>,
        latestUpdaterId: String,
        latestUpdatedAt: Long,
        notificationsEnabled: Boolean
    ) {
        if (latestUpdaterId.isBlank() || latestUpdaterId == myUserId || latestUpdatedAt <= 0L) return
        val partnerName = jointAccount.getPartnerFixedName(myUserId)
        val token = "${latestUpdaterId}_$latestUpdatedAt"
        val newTokens = checkAndUpdateSeenSet(
            context,
            "shared_notes_${myUserId}_${jointAccount.jointId}",
            setOf(token)
        )
        if (!notificationsEnabled || newTokens.isEmpty()) return
        if ((System.currentTimeMillis() - latestUpdatedAt) < 120_000L && remoteNotes.isNotEmpty()) {
            NotificationHelper.sendNotification(
                context = context,
                title = "Shared Notes Updated",
                message = "$partnerName updated shared notes",
                notificationId = 79701,
                channelId = NotificationHelper.CHANNEL_NOTICES_ID
            )
        }
    }
}
