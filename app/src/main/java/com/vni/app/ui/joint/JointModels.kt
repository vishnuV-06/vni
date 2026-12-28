package com.vni.app.ui.joint

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class JointUser(
    val userId: String = "",
    val username: String = "",
    val passwordHash: String = "",
    val authUid: String = "",
    val isOwner: Boolean = false,
    val createdAt: Long = 0L
)

data class JointRequest(
    val requestId: String = "",
    val fromUserId: String = "",
    val fromUsername: String = "",
    val toUserId: String = "",
    val toUsername: String = "",
    val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED
    val createdAt: Long = 0L
)

data class JointAccount(
    val jointId: String = "",
    val user1Id: String = "",
    val user1FixedName: String = "",
    val user1AuthUid: String = "",
    val user2Id: String = "",
    val user2FixedName: String = "",
    val user2AuthUid: String = "",
    val isLockedNames: Boolean = true,
    val createdAt: Long = 0L,
    val sharedGoogleEmail: String = "",
    val securityKeyHash: String = "",
    val lastSyncedAt: Long = 0L
) {
    fun getMyFixedName(currentUserId: String): String =
        if (currentUserId == user1Id) user1FixedName else user2FixedName

    fun getPartnerId(currentUserId: String): String =
        if (currentUserId == user1Id) user2Id else user1Id

    fun getPartnerFixedName(currentUserId: String): String =
        if (currentUserId == user1Id) user2FixedName else user1FixedName

    fun getOwnerShortTag(ownerUserId: String): String {
        val raw = when (ownerUserId) {
            user1Id -> user1FixedName
            user2Id -> user2FixedName
            else -> ownerUserId
        }.trim().lowercase(Locale.ENGLISH)
        return raw.ifBlank { "v" }
    }
}

data class JointTask(
    val taskId: String = "",
    val dateKey: String = "",
    val assignedUserId: String = "",
    val title: String = "",
    val targetMinutes: Int = 30,
    val spentMinutes: Int = 0,
    val progressPct: Int = 0,
    val createdAt: Long = 0L
)

data class JointTarget(
    val dateKey: String = "",
    val title: String = "",
    val createdByUserId: String = "",
    val updatedAt: Long = 0L
)

data class JointDayNote(
    val dateKey: String = "",
    val note: String = "",
    val updatedAt: Long = 0L
)

data class JointPlanTaskItem(
    val id: String = "",
    val categoryName: String = "Primary",
    val name: String = "",
    val defaultMinutes: Int = 45
)

data class JointSentenceCategory(
    val categoryId: String = "",
    val ownerUserId: String = "",
    val name: String = "",
    val sentences: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

data class JointCloudBackupItem(
    val backupId: String = "",
    val jointId: String = "",
    val googleEmail: String = "",
    val timestamp: Long = 0L,
    val dateFormatted: String = "",
    val payload: String = ""
)

data class AuthSession(
    val isLoggedIn: Boolean = false,
    val userId: String = "",
    val username: String = "",
    val isOwner: Boolean = false
)

data class JointNotice(
    val noticeId: String = "",
    val title: String = "",
    val dateText: String = "",
    val createdByUserId: String = "",
    val assignedUserId: String = "",
    val createdAt: Long = 0L
)

data class JointCompletedNotice(
    val noticeId: String = "",
    val title: String = "",
    val dateKey: String = "",
    val completedByUserId: String = "",
    val assignedUserId: String = "",
    val createdAt: Long = 0L
)

data class JointDisciplineComment(
    val commentId: String = "",
    val senderUserId: String = "",
    val senderName: String = "",
    val text: String = "",
    val dateLabel: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isReadByPartner: Boolean = false
)

data class JointDisciplineRule(
    val ruleId: String = "",
    val title: String = "",
    val createdByUserId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val comments: List<JointDisciplineComment> = emptyList()
) {
    fun unreadCountFor(viewerUserId: String): Int =
        comments.count { it.senderUserId != viewerUserId && !it.isReadByPartner }
}

data class JointCheckRule(
    val ruleId: String = "",
    val title: String = "",
    val createdByUserId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val notes: String = ""
)

data class JointSleepLog(
    val dateKey: String = "",
    val userId: String = "",
    val wakeUpTime: String = "",
    val sleepTime: String = "",
    val updatedAt: Long = 0L
) {
    fun key(): String = "${dateKey}__$userId"
}

data class JointChatMessage(
    val messageId: String = "",
    val senderUserId: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isReadByPartner: Boolean = false
)

data class JointChatTopic(
    val topicId: String = "",
    val title: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val messages: List<JointChatMessage> = emptyList()
) {
    fun unreadCountFor(viewerUserId: String): Int =
        messages.count { it.senderUserId != viewerUserId && !it.isReadByPartner }
}

data class JointChatCategory(
    val categoryId: String = "",
    val name: String = "",
    val isPrivate: Boolean = false,
    val createdByUserId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val topics: List<JointChatTopic> = emptyList()
) {
    fun unreadCountFor(viewerUserId: String): Int =
        topics.sumOf { it.unreadCountFor(viewerUserId) }
}

object JointCrypto {
    const val OWNER_USERNAME = "vishnu v"
    const val OWNER_USER_ID = "vishnu_v"
    const val OWNER_PASS_SHA256 = "548831b7e4aec2af721010c520de7fd622a22d96b6d51a26e53614c330ae1c21"

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun sanitizeUserId(username: String): String =
        username.trim().lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "user" }

    fun firebaseAuthEmailFor(userId: String): String = "${userId}@vniapp.com"

    fun deriveFirebaseAuthPassword(userId: String, rawPassword: String): String {
        val passHash = sha256(rawPassword.trim())
        return sha256("vni_fb_${userId}_$passHash").take(32)
    }

    fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())

    /** Parses "7:12" or "07:12" into decimal hours like 7.20f, returning null if blank/invalid. */
    fun parseClockToDecimalHours(clock: String): Float? {
        val clean = clock.trim()
        if (clean.isBlank() || !clean.contains(":")) return null
        val parts = clean.split(":", limit = 2)
        val h = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        if (h < 0 || h > 23 || m < 0 || m > 59) return null
        return h + (m / 60f)
    }

    /** Formats decimal hour float like 6.333f into "6:20". */
    fun formatDecimalHoursToClock(hours: Float): String {
        val clamped = hours.coerceIn(0f, 23.99f)
        val h = clamped.toInt()
        val m = ((clamped - h) * 60f).toInt().coerceIn(0, 59)
        return String.format(Locale.ENGLISH, "%d:%02d", h, m)
    }
}
