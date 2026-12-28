package com.vni.app.ui.joint

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.vni.app.data.model.NoteCategory
import com.vni.app.data.model.NoteTopic
import com.vni.app.ui.security.CryptoUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Strictly per-user Joint privacy storage.
 * Ensures each account keeps its own privacy key and pattern without ever sharing
 * or leaking credentials from the owner account ("vishnu v") or another user.
 */
object JointPrivacyManager {
    private const val PREFS_NAME = "vni_joint_privacy_per_user"

    fun getPrivacyKey(context: Context, userId: String): String {
        if (userId.isBlank()) return ""
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("key_$userId", "") ?: ""
    }

    fun savePrivacyKey(context: Context, userId: String, key: String) {
        if (userId.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("key_$userId", key.trim()).apply()
    }

    fun isPatternSet(context: Context, userId: String): Boolean {
        if (userId.isBlank()) return false
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("pattern_$userId", "") ?: ""
        return saved.isNotBlank()
    }

    fun savePattern(context: Context, userId: String, pattern: List<Int>, privacyKey: String) {
        if (userId.isBlank()) return
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (pattern.size >= 2) {
            editor.putString("pattern_$userId", pattern.joinToString(","))
        }
        if (privacyKey.isNotBlank()) {
            editor.putString("key_$userId", privacyKey.trim())
        }
        editor.apply()
    }

    fun getPatternList(context: Context, userId: String): List<Int> {
        if (userId.isBlank()) return emptyList()
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("pattern_$userId", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun verifyPattern(context: Context, userId: String, attempt: List<Int>): Boolean {
        val saved = getPatternList(context, userId)
        return saved.isNotEmpty() && saved == attempt
    }

    fun verifyPrivacyKey(context: Context, userId: String, attemptKey: String): Boolean {
        val saved = getPrivacyKey(context, userId)
        return saved.isNotBlank() && saved.equals(attemptKey.trim(), ignoreCase = false)
    }
}

object JointRepository {

    private const val PREFS_NAME = "vni_joint_auth_prefs"
    private const val KEY_LOGGED_IN = "is_logged_in"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_USERNAME = "username"
    private const val KEY_IS_OWNER = "is_owner"

    private val db: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val rootRef get() = db.getReference("joint_app")

    fun currentAuthUid(): String? = auth.currentUser?.uid
    fun isFirebaseAuthSignedIn(): Boolean = auth.currentUser != null

    fun getSavedSession(context: Context): AuthSession {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loggedIn = prefs.getBoolean(KEY_LOGGED_IN, false)
        if (!loggedIn) return AuthSession()
        val uid = prefs.getString(KEY_USER_ID, "") ?: ""
        val uname = prefs.getString(KEY_USERNAME, "") ?: ""
        val owner = prefs.getBoolean(KEY_IS_OWNER, false)
        return if (uid.isNotBlank() && uname.isNotBlank()) {
            AuthSession(isLoggedIn = true, userId = uid, username = uname, isOwner = owner)
        } else {
            AuthSession()
        }
    }

    fun saveSession(context: Context, session: AuthSession) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, session.isLoggedIn)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_USERNAME, session.username)
            .putBoolean(KEY_IS_OWNER, session.isOwner)
            .apply()
    }

    fun clearSession(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        try { auth.signOut() } catch (_: Exception) { }
    }

    private fun isOwnerCredentials(username: String, password: String): Boolean {
        val normalized = username.trim().lowercase()
        val passHash = JointCrypto.sha256(password.trim())
        return normalized == JointCrypto.OWNER_USERNAME && passHash == JointCrypto.OWNER_PASS_SHA256
    }

    private fun stampUserAndSyncLegacy(
        userId: String,
        username: String,
        passHash: String,
        authUid: String,
        isOwner: Boolean
    ) {
        val now = System.currentTimeMillis()
        rootRef.child("user_directory").child(userId).updateChildren(
            mapOf(
                "userId" to userId,
                "username" to username,
                "authUid" to authUid,
                "isOwner" to isOwner,
                "createdAt" to now
            )
        )
        rootRef.child("users").child(userId).updateChildren(
            mapOf(
                "userId" to userId,
                "username" to username,
                "passwordHash" to passHash,
                "authUid" to authUid,
                "isOwner" to isOwner,
                "createdAt" to now
            )
        )
        syncLegacyJointMemberships(userId, authUid)
    }

    private fun syncLegacyJointMemberships(myUserId: String, myAuthUid: String) {
        rootRef.child("user_directory").get().addOnSuccessListener { dirSnap ->
            for (uChild in dirSnap.children) {
                val otherId = uChild.child("userId").getValue(String::class.java) ?: uChild.key ?: continue
                if (otherId == myUserId) continue
                val pair = listOf(myUserId, otherId).sorted()
                val candidateJointId = "joint_${pair[0]}__${pair[1]}"
                val jRef = rootRef.child("joint_accounts").child(candidateJointId)
                jRef.get().addOnSuccessListener { jSnap ->
                    if (jSnap.exists()) {
                        val u1 = jSnap.child("user1Id").getValue(String::class.java) ?: ""
                        val u2 = jSnap.child("user2Id").getValue(String::class.java) ?: ""
                        if (u1 == myUserId) {
                            jRef.child("user1AuthUid").setValue(myAuthUid)
                            rootRef.child("user_joint_index").child(myUserId).child(candidateJointId).setValue(true)
                        } else if (u2 == myUserId) {
                            jRef.child("user2AuthUid").setValue(myAuthUid)
                            rootRef.child("user_joint_index").child(myUserId).child(candidateJointId).setValue(true)
                        }
                    }
                }
            }
        }
    }

    fun authenticateUser(
        context: Context,
        usernameInput: String,
        passwordInput: String,
        isCreateMode: Boolean,
        onResult: (success: Boolean, session: AuthSession?, errorMessage: String?) -> Unit
    ) {
        val cleanUsername = usernameInput.trim()
        val cleanPassword = passwordInput.trim()

        if (cleanUsername.isBlank() || cleanPassword.isBlank()) {
            onResult(false, null, "Please enter both username and password.")
            return
        }

        val isOwnerAttempt = cleanUsername.equals(JointCrypto.OWNER_USERNAME, ignoreCase = true)
        if (isOwnerAttempt && !isOwnerCredentials(cleanUsername, cleanPassword)) {
            onResult(false, null, "Invalid owner password.")
            return
        }

        val userId = if (isOwnerAttempt) JointCrypto.OWNER_USER_ID else JointCrypto.sanitizeUserId(cleanUsername)
        val canonicalUsername = if (isOwnerAttempt) JointCrypto.OWNER_USERNAME else cleanUsername
        val passHash = if (isOwnerAttempt) JointCrypto.OWNER_PASS_SHA256 else JointCrypto.sha256(cleanPassword)
        val fbEmail = JointCrypto.firebaseAuthEmailFor(userId)
        val fbPass = JointCrypto.deriveFirebaseAuthPassword(userId, cleanPassword)

        if (isOwnerAttempt) {
            auth.signInWithEmailAndPassword(fbEmail, fbPass)
                .addOnSuccessListener { res ->
                    val uid = res.user?.uid
                    if (uid.isNullOrBlank()) {
                        onResult(false, null, "Authentication failed.")
                        return@addOnSuccessListener
                    }
                    stampUserAndSyncLegacy(userId, canonicalUsername, passHash, uid, isOwner = true)
                    val ownerSession = AuthSession(isLoggedIn = true, userId = userId, username = canonicalUsername, isOwner = true)
                    saveSession(context, ownerSession)
                    onResult(true, ownerSession, null)
                }
                .addOnFailureListener {
                    // First login after enabling FirebaseAuth: create Owner in FirebaseAuth
                    auth.createUserWithEmailAndPassword(fbEmail, fbPass)
                        .addOnSuccessListener { res ->
                            val uid = res.user?.uid ?: return@addOnSuccessListener
                            stampUserAndSyncLegacy(userId, canonicalUsername, passHash, uid, isOwner = true)
                            val ownerSession = AuthSession(isLoggedIn = true, userId = userId, username = canonicalUsername, isOwner = true)
                            saveSession(context, ownerSession)
                            onResult(true, ownerSession, null)
                        }
                        .addOnFailureListener { e ->
                            val msg = if (e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                                "Please enable Email/Password sign-in in Firebase Console -> Authentication."
                            } else {
                                "Firebase Auth error: ${e.localizedMessage ?: "Check connection"}"
                            }
                            onResult(false, null, msg)
                        }
                }
            return
        }

        if (isCreateMode) {
            auth.createUserWithEmailAndPassword(fbEmail, fbPass)
                .addOnSuccessListener { res ->
                    val uid = res.user?.uid
                    if (uid.isNullOrBlank()) {
                        onResult(false, null, "Failed to obtain auth ID.")
                        return@addOnSuccessListener
                    }
                    val userRef = rootRef.child("users").child(userId)
                    userRef.get().addOnSuccessListener { snapshot ->
                        if (snapshot.exists()) {
                            val existingHash = snapshot.child("passwordHash").getValue(String::class.java) ?: ""
                            val existingUid = snapshot.child("authUid").getValue(String::class.java) ?: ""
                            if (existingUid.isNotBlank() && existingUid != uid) {
                                res.user?.delete()
                                onResult(false, null, "Username \"$cleanUsername\" already exists. Switch to Log In.")
                                return@addOnSuccessListener
                            }
                            if (existingHash.isNotBlank() && existingHash != passHash) {
                                res.user?.delete()
                                onResult(false, null, "Account \"$cleanUsername\" exists with a different password. Switch to Log In.")
                                return@addOnSuccessListener
                            }
                        }
                        val storedName = snapshot.child("username").getValue(String::class.java)?.ifBlank { canonicalUsername } ?: canonicalUsername
                        stampUserAndSyncLegacy(userId, storedName, passHash, uid, isOwner = false)
                        val session = AuthSession(isLoggedIn = true, userId = userId, username = storedName, isOwner = false)
                        saveSession(context, session)
                        onResult(true, session, null)
                    }.addOnFailureListener { e ->
                        res.user?.delete()
                        onResult(false, null, e.localizedMessage ?: "Failed to create account.")
                    }
                }
                .addOnFailureListener { e ->
                    val msg = when {
                        e is FirebaseAuthUserCollisionException -> "Username \"$cleanUsername\" already exists. Switch to Log In."
                        e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
                            "Please enable Email/Password sign-in in Firebase Console -> Authentication."
                        else -> e.localizedMessage ?: "Failed to create account."
                    }
                    onResult(false, null, msg)
                }
        } else {
            auth.signInWithEmailAndPassword(fbEmail, fbPass)
                .addOnSuccessListener { res ->
                    val uid = res.user?.uid
                    if (uid.isNullOrBlank()) {
                        onResult(false, null, "Authentication failed.")
                        return@addOnSuccessListener
                    }
                    rootRef.child("users").child(userId).get().addOnSuccessListener { snapshot ->
                        val storedName = snapshot.child("username").getValue(String::class.java)?.ifBlank { canonicalUsername } ?: canonicalUsername
                        stampUserAndSyncLegacy(userId, storedName, passHash, uid, isOwner = false)
                        val session = AuthSession(isLoggedIn = true, userId = userId, username = storedName, isOwner = false)
                        saveSession(context, session)
                        onResult(true, session, null)
                    }.addOnFailureListener { e ->
                        onResult(false, null, e.localizedMessage ?: "Failed to load profile.")
                    }
                }
                .addOnFailureListener { e ->
                    val msg = if (e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                        "Please enable Email/Password sign-in in Firebase Console -> Authentication."
                    } else {
                        "Invalid credentials. If this account was created before the security update, tap Create once with the same username & password."
                    }
                    onResult(false, null, msg)
                }
        }
    }

    fun observeUsers(onUpdate: (List<JointUser>) -> Unit): ValueEventListener {
        val ref = rootRef.child("user_directory")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointUser>()
                for (child in snapshot.children) {
                    val userId = child.child("userId").getValue(String::class.java) ?: child.key ?: continue
                    val username = child.child("username").getValue(String::class.java) ?: userId
                    val authUid = child.child("authUid").getValue(String::class.java) ?: ""
                    val isOwner = child.child("isOwner").getValue(Boolean::class.java) ?: false
                    val createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                    list.add(JointUser(userId = userId, username = username, authUid = authUid, isOwner = isOwner, createdAt = createdAt))
                }
                list.sortWith(compareByDescending<JointUser> { it.isOwner }.thenBy { it.username.lowercase() })
                onUpdate(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeUsersObserver(listener: ValueEventListener) {
        rootRef.child("user_directory").removeEventListener(listener)
    }

    fun observeIncomingRequests(myUserId: String, onUpdate: (List<JointRequest>) -> Unit): ValueEventListener {
        val ref = rootRef.child("requests").child(myUserId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointRequest>()
                for (child in snapshot.children) {
                    val status = child.child("status").getValue(String::class.java) ?: "PENDING"
                    if (status == "PENDING") {
                        list.add(
                            JointRequest(
                                requestId = child.child("requestId").getValue(String::class.java) ?: child.key ?: "",
                                fromUserId = child.child("fromUserId").getValue(String::class.java) ?: "",
                                fromUsername = child.child("fromUsername").getValue(String::class.java) ?: "",
                                toUserId = child.child("toUserId").getValue(String::class.java) ?: myUserId,
                                toUsername = child.child("toUsername").getValue(String::class.java) ?: "",
                                status = status,
                                createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                            )
                        )
                    }
                }
                list.sortByDescending { it.createdAt }
                onUpdate(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeIncomingRequestsObserver(myUserId: String, listener: ValueEventListener) {
        rootRef.child("requests").child(myUserId).removeEventListener(listener)
    }

    class JointAccountsHandle(
        val userId: String,
        val indexListener: ValueEventListener,
        val accountListeners: MutableMap<String, ValueEventListener> = mutableMapOf()
    )

    fun observeSentRequests(myUserId: String, onUpdate: (Set<String>) -> Unit): ValueEventListener {
        val ref = rootRef.child("sent_requests").child(myUserId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val pendingTargets = mutableSetOf<String>()
                for (child in snapshot.children) {
                    val toId = child.key ?: continue
                    val status = child.child("status").getValue(String::class.java) ?: "PENDING"
                    if (status == "PENDING") {
                        pendingTargets.add(toId)
                    }
                }
                onUpdate(pendingTargets)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeSentRequestsObserver(myUserId: String, listener: ValueEventListener) {
        rootRef.child("sent_requests").child(myUserId).removeEventListener(listener)
    }

    fun sendConnectionRequest(
        fromUserId: String,
        fromUsername: String,
        toUser: JointUser,
        onComplete: (Boolean, String) -> Unit
    ) {
        if (fromUserId == toUser.userId) {
            onComplete(false, "You cannot connect to yourself.")
            return
        }
        val reqId = "${fromUserId}_to_${toUser.userId}"
        val now = System.currentTimeMillis()
        val reqMap = mapOf(
            "requestId" to reqId,
            "fromUserId" to fromUserId,
            "fromUsername" to fromUsername,
            "toUserId" to toUser.userId,
            "toUsername" to toUser.username,
            "status" to "PENDING",
            "createdAt" to now
        )
        rootRef.child("sent_requests").child(fromUserId).child(toUser.userId).setValue(
            mapOf("toUserId" to toUser.userId, "status" to "PENDING", "createdAt" to now)
        )
        rootRef.child("requests").child(toUser.userId).child(reqId).setValue(reqMap)
            .addOnSuccessListener { onComplete(true, "Request sent to ${toUser.username}") }
            .addOnFailureListener { e -> onComplete(false, e.localizedMessage ?: "Failed to send request") }
    }

    /**
     * Accepts a connection request, permanently locking both fixed names and Auth UIDs for this Joint Account.
     */
    fun acceptConnectionRequest(
        request: JointRequest,
        myFixedNameInput: String,
        friendFixedNameInput: String,
        onComplete: (Boolean, JointAccount?) -> Unit
    ) {
        val pair = listOf(request.fromUserId, request.toUserId).sorted()
        val jointId = "joint_${pair[0]}__${pair[1]}"

        val myFixed = myFixedNameInput.trim().ifBlank { request.toUsername }
        val friendFixed = friendFixedNameInput.trim().ifBlank { request.fromUsername }

        val user1Id = pair[0]
        val user2Id = pair[1]
        val user1Name = if (user1Id == request.toUserId) myFixed else friendFixed
        val user2Name = if (user2Id == request.toUserId) myFixed else friendFixed

        val t1 = rootRef.child("user_directory").child(user1Id).child("authUid").get()
        val t2 = rootRef.child("user_directory").child(user2Id).child("authUid").get()

        Tasks.whenAllComplete(t1, t2).addOnCompleteListener {
            val u1AuthUid = (t1.result?.getValue(String::class.java) ?: "").ifBlank {
                if (user1Id == request.toUserId) (currentAuthUid() ?: "") else ""
            }
            val u2AuthUid = (t2.result?.getValue(String::class.java) ?: "").ifBlank {
                if (user2Id == request.toUserId) (currentAuthUid() ?: "") else ""
            }
            val now = System.currentTimeMillis()
            val jointMap = mutableMapOf<String, Any>(
                "jointId" to jointId,
                "user1Id" to user1Id,
                "user1FixedName" to user1Name,
                "user2Id" to user2Id,
                "user2FixedName" to user2Name,
                "isLockedNames" to true,
                "createdAt" to now
            )
            if (u1AuthUid.isNotBlank()) jointMap["user1AuthUid"] = u1AuthUid
            if (u2AuthUid.isNotBlank()) jointMap["user2AuthUid"] = u2AuthUid

            val accountObj = JointAccount(
                jointId = jointId,
                user1Id = user1Id,
                user1FixedName = user1Name,
                user1AuthUid = u1AuthUid,
                user2Id = user2Id,
                user2FixedName = user2Name,
                user2AuthUid = u2AuthUid,
                isLockedNames = true,
                createdAt = now
            )

            val jointRef = rootRef.child("joint_accounts").child(jointId)
            jointRef.updateChildren(jointMap).addOnSuccessListener {
                rootRef.child("user_joint_index").child(user1Id).child(jointId).setValue(true)
                rootRef.child("user_joint_index").child(user2Id).child(jointId).setValue(true)
                rootRef.child("requests").child(request.toUserId).child(request.requestId)
                    .child("status").setValue("ACCEPTED")
                rootRef.child("sent_requests").child(request.fromUserId).child(request.toUserId).removeValue()
                onComplete(true, accountObj)
            }.addOnFailureListener {
                onComplete(false, null)
            }
        }
    }

    fun rejectConnectionRequest(request: JointRequest, onComplete: (Boolean) -> Unit = {}) {
        rootRef.child("sent_requests").child(request.fromUserId).child(request.toUserId).removeValue()
        rootRef.child("requests").child(request.toUserId).child(request.requestId)
            .child("status").setValue("REJECTED")
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener { onComplete(false) }
    }

    /**
     * Disjoints a paired Joint Account cleanly for both users:
     * removes both users' user_joint_index entries + local offline caches.
     */
    fun disjointJointAccount(
        context: Context,
        currentUserId: String,
        account: JointAccount,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val jId = account.jointId
        if (jId.isBlank()) {
            onComplete(false, "Invalid joint account")
            return
        }
        val t1 = rootRef.child("user_joint_index").child(account.user1Id).child(jId).removeValue()
        val t2 = rootRef.child("user_joint_index").child(account.user2Id).child(jId).removeValue()
        val t3 = rootRef.child("sent_requests").child(account.user1Id).child(account.user2Id).removeValue()
        val t4 = rootRef.child("sent_requests").child(account.user2Id).child(account.user1Id).removeValue()
        Tasks.whenAllComplete(t1, t2, t3, t4)
            .addOnSuccessListener {
                val remaining = loadCachedJointAccounts(context, currentUserId).filterNot { it.jointId == jId }
                saveCachedJointAccounts(context, currentUserId, remaining)
                context.getSharedPreferences("vni_joint_offline_cache_$currentUserId", Context.MODE_PRIVATE)
                    .edit().remove("cache_$jId").apply()
                onComplete(true, "Disjointed from ${account.getPartnerFixedName(currentUserId)}")
            }
            .addOnFailureListener { e ->
                onComplete(false, e.localizedMessage ?: "Failed to disjoint")
            }
    }

    fun observeMyJointAccounts(myUserId: String, onUpdate: (List<JointAccount>) -> Unit): JointAccountsHandle {
        val accountsMap = mutableMapOf<String, JointAccount>()
        val handle = JointAccountsHandle(
            userId = myUserId,
            indexListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {}
                override fun onCancelled(error: DatabaseError) {}
            }
        )

        val idxRef = rootRef.child("user_joint_index").child(myUserId)
        val idxListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val activeIds = snapshot.children.mapNotNull { it.key }.toSet()
                // Detach stale joint listeners
                val removedIds = handle.accountListeners.keys.filter { it !in activeIds }
                removedIds.forEach { oldId ->
                    handle.accountListeners.remove(oldId)?.let { l ->
                        rootRef.child("joint_accounts").child(oldId).removeEventListener(l)
                    }
                    accountsMap.remove(oldId)
                }
                if (activeIds.isEmpty()) {
                    onUpdate(emptyList())
                }
                // Attach listeners for new jointIds
                activeIds.forEach { jId ->
                    if (!handle.accountListeners.containsKey(jId)) {
                        val accRef = rootRef.child("joint_accounts").child(jId)
                        val accListener = object : ValueEventListener {
                            override fun onDataChange(accSnap: DataSnapshot) {
                                val u1 = accSnap.child("user1Id").getValue(String::class.java) ?: ""
                                val u2 = accSnap.child("user2Id").getValue(String::class.java) ?: ""
                                if (u1 == myUserId || u2 == myUserId) {
                                    val u1Uid = accSnap.child("user1AuthUid").getValue(String::class.java) ?: ""
                                    val u2Uid = accSnap.child("user2AuthUid").getValue(String::class.java) ?: ""
                                    val myAuthUid = currentAuthUid()
                                    if (!myAuthUid.isNullOrBlank()) {
                                        if (u1 == myUserId && u1Uid != myAuthUid) {
                                            accRef.child("user1AuthUid").setValue(myAuthUid)
                                        } else if (u2 == myUserId && u2Uid != myAuthUid) {
                                            accRef.child("user2AuthUid").setValue(myAuthUid)
                                        }
                                    }
                                    accountsMap[jId] = JointAccount(
                                        jointId = accSnap.child("jointId").getValue(String::class.java) ?: jId,
                                        user1Id = u1,
                                        user1FixedName = accSnap.child("user1FixedName").getValue(String::class.java) ?: u1,
                                        user1AuthUid = u1Uid,
                                        user2Id = u2,
                                        user2FixedName = accSnap.child("user2FixedName").getValue(String::class.java) ?: u2,
                                        user2AuthUid = u2Uid,
                                        isLockedNames = accSnap.child("isLockedNames").getValue(Boolean::class.java) ?: true,
                                        createdAt = accSnap.child("createdAt").getValue(Long::class.java) ?: 0L,
                                        sharedGoogleEmail = accSnap.child("sharedGoogleEmail").getValue(String::class.java) ?: "",
                                        securityKeyHash = accSnap.child("securityKeyHash").getValue(String::class.java) ?: "",
                                        lastSyncedAt = accSnap.child("lastSyncedAt").getValue(Long::class.java) ?: 0L
                                    )
                                    onUpdate(accountsMap.values.sortedByDescending { it.createdAt })
                                }
                            }

                            override fun onCancelled(error: DatabaseError) {}
                        }
                        handle.accountListeners[jId] = accListener
                        accRef.addValueEventListener(accListener)
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }

        val finalHandle = JointAccountsHandle(myUserId, idxListener, handle.accountListeners)
        idxRef.addValueEventListener(idxListener)
        return finalHandle
    }

    fun removeJointAccountsObserver(handle: JointAccountsHandle) {
        rootRef.child("user_joint_index").child(handle.userId).removeEventListener(handle.indexListener)
        handle.accountListeners.forEach { (jId, listener) ->
            rootRef.child("joint_accounts").child(jId).removeEventListener(listener)
        }
        handle.accountListeners.clear()
    }

    fun observeJointTasks(jointId: String, onUpdate: (List<JointTask>) -> Unit): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("tasks")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointTask>()
                for (child in snapshot.children) {
                    val taskId = child.child("taskId").getValue(String::class.java) ?: child.key ?: continue
                    val target = child.child("targetMinutes").getValue(Long::class.java)?.toInt() ?: 30
                    val spent = child.child("spentMinutes").getValue(Long::class.java)?.toInt() ?: 0
                    val rawPct = child.child("progressPct").getValue(Long::class.java)?.toInt()
                    val pct = rawPct?.coerceIn(0, 100) ?: if (target > 0) ((spent.toFloat() / target) * 100f).toInt().coerceIn(0, 100) else 0
                    list.add(
                        JointTask(
                            taskId = taskId,
                            dateKey = child.child("dateKey").getValue(String::class.java) ?: JointCrypto.todayDateKey(),
                            assignedUserId = child.child("assignedUserId").getValue(String::class.java) ?: "",
                            title = child.child("title").getValue(String::class.java) ?: "",
                            targetMinutes = target,
                            spentMinutes = spent,
                            progressPct = pct,
                            createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                        )
                    )
                }
                list.sortBy { it.createdAt }
                onUpdate(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointTasksObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("tasks").removeEventListener(listener)
    }

    fun addJointTask(
        jointId: String,
        assignedUserId: String,
        title: String,
        targetMinutes: Int,
        dateKey: String = JointCrypto.todayDateKey(),
        onComplete: (Boolean) -> Unit = {}
    ) {
        val ref = rootRef.child("joint_accounts").child(jointId).child("tasks").push()
        val taskId = ref.key ?: System.currentTimeMillis().toString()
        val map = mapOf(
            "taskId" to taskId,
            "dateKey" to dateKey,
            "assignedUserId" to assignedUserId,
            "title" to title.trim(),
            "targetMinutes" to targetMinutes.coerceAtLeast(0),
            "spentMinutes" to 0,
            "progressPct" to 0,
            "createdAt" to System.currentTimeMillis()
        )
        ref.setValue(map)
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener { onComplete(false) }
    }

    fun updateJointTaskProgressAndMinutes(jointId: String, taskId: String, spentMinutes: Int, progressPct: Int) {
        val taskRef = rootRef.child("joint_accounts").child(jointId).child("tasks").child(taskId)
        taskRef.updateChildren(
            mapOf(
                "spentMinutes" to spentMinutes.coerceAtLeast(0),
                "progressPct" to progressPct.coerceIn(0, 100)
            )
        )
    }

    fun deleteJointTask(jointId: String, taskId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("tasks").child(taskId).removeValue()

    fun keepJointAccountSynced(jointId: String) {
        if (jointId.isBlank()) return
        try {
            rootRef.child("joint_accounts").child(jointId).keepSynced(true)
        } catch (_: Exception) { }
    }

    // ── Joint Notices ───────────────────────────────────────────────────────────────

    fun observeJointNotices(jointId: String, onUpdate: (List<JointNotice>) -> Unit): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("notices")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointNotice>()
                for (child in snapshot.children) {
                    val id = child.child("noticeId").getValue(String::class.java) ?: child.key ?: continue
                    list.add(
                        JointNotice(
                            noticeId = id,
                            title = child.child("title").getValue(String::class.java) ?: "",
                            dateText = child.child("dateText").getValue(String::class.java) ?: "",
                            createdByUserId = child.child("createdByUserId").getValue(String::class.java) ?: "",
                            assignedUserId = child.child("assignedUserId").getValue(String::class.java) ?: "",
                            createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                        )
                    )
                }
                list.sortByDescending { it.createdAt }
                onUpdate(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointNoticesObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("notices").removeEventListener(listener)
    }

    fun addJointNotice(
        jointId: String,
        createdByUserId: String,
        title: String,
        dateText: String = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
    ) {
        val ref = rootRef.child("joint_accounts").child(jointId).child("notices").push()
        val id = ref.key ?: System.currentTimeMillis().toString()
        val map = mapOf(
            "noticeId" to id,
            "title" to title.trim(),
            "dateText" to dateText,
            "createdByUserId" to createdByUserId,
            "createdAt" to System.currentTimeMillis()
        )
        ref.setValue(map)
    }

    fun deleteJointNotice(jointId: String, noticeId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("notices").child(noticeId).removeValue()

    fun observeJointCompletedNotices(jointId: String, onUpdate: (List<JointCompletedNotice>) -> Unit): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("completed_notices")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointCompletedNotice>()
                for (child in snapshot.children) {
                    val id = child.child("noticeId").getValue(String::class.java) ?: child.key ?: continue
                    val title = child.child("title").getValue(String::class.java) ?: ""
                    if (title.isBlank()) continue
                    list.add(
                        JointCompletedNotice(
                            noticeId = id,
                            title = title,
                            dateKey = child.child("dateKey").getValue(String::class.java) ?: JointCrypto.todayDateKey(),
                            completedByUserId = child.child("completedByUserId").getValue(String::class.java) ?: "",
                            assignedUserId = child.child("assignedUserId").getValue(String::class.java) ?: "",
                            createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                        )
                    )
                }
                list.sortBy { it.createdAt }
                onUpdate(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointCompletedNoticesObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("completed_notices").removeEventListener(listener)
    }

    fun writeJointCompletedNoticeDirect(jointId: String, item: JointCompletedNotice): Task<Void> {
        val id = item.noticeId.ifBlank { "cn_${System.currentTimeMillis()}" }
        return rootRef.child("joint_accounts").child(jointId).child("completed_notices").child(id).setValue(
            mapOf(
                "noticeId" to id,
                "title" to item.title.trim(),
                "dateKey" to item.dateKey.ifBlank { JointCrypto.todayDateKey() },
                "completedByUserId" to item.completedByUserId,
                "assignedUserId" to item.assignedUserId,
                "createdAt" to if (item.createdAt > 0L) item.createdAt else System.currentTimeMillis()
            )
        )
    }

    // ── Joint Chat (3 layers: Category -> Topic -> Conversation, Live Unread Dots) ───

    fun observeJointChatCategories(
        jointId: String,
        onUpdate: (List<JointChatCategory>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("chats")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val categories = mutableListOf<JointChatCategory>()
                for (catChild in snapshot.children) {
                    val catId = catChild.child("categoryId").getValue(String::class.java) ?: catChild.key ?: continue
                    val catName = catChild.child("name").getValue(String::class.java) ?: "CHAT"
                    val isPrivate = catChild.child("isPrivate").getValue(Boolean::class.java) ?: false
                    val createdBy = catChild.child("createdByUserId").getValue(String::class.java) ?: ""
                    val createdAt = catChild.child("createdAt").getValue(Long::class.java) ?: 0L

                    val topics = mutableListOf<JointChatTopic>()
                    val topicsSnap = catChild.child("topics")
                    for (tChild in topicsSnap.children) {
                        val tId = tChild.child("topicId").getValue(String::class.java) ?: tChild.key ?: continue
                        val tTitle = tChild.child("title").getValue(String::class.java) ?: "GENERAL"
                        val tCreated = tChild.child("createdAt").getValue(Long::class.java) ?: 0L

                        val messages = mutableListOf<JointChatMessage>()
                        val msgSnap = tChild.child("messages")
                        for (mChild in msgSnap.children) {
                            val mId = mChild.child("messageId").getValue(String::class.java) ?: mChild.key ?: continue
                            messages.add(
                                JointChatMessage(
                                    messageId = mId,
                                    senderUserId = mChild.child("senderUserId").getValue(String::class.java) ?: "",
                                    senderName = mChild.child("senderName").getValue(String::class.java) ?: "",
                                    text = mChild.child("text").getValue(String::class.java) ?: "",
                                    timestamp = mChild.child("timestamp").getValue(Long::class.java) ?: 0L,
                                    isReadByPartner = mChild.child("isReadByPartner").getValue(Boolean::class.java) ?: false
                                )
                            )
                        }
                        messages.sortBy { it.timestamp }
                        topics.add(
                            JointChatTopic(
                                topicId = tId,
                                title = tTitle,
                                createdAt = tCreated,
                                messages = messages
                            )
                        )
                    }
                    topics.sortBy { it.createdAt }
                    categories.add(
                        JointChatCategory(
                            categoryId = catId,
                            name = catName,
                            isPrivate = isPrivate,
                            createdByUserId = createdBy,
                            createdAt = createdAt,
                            topics = topics
                        )
                    )
                }
                categories.sortBy { it.createdAt }
                onUpdate(categories)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointChatObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("chats").removeEventListener(listener)
    }

    fun addJointChatCategory(
        jointId: String,
        createdByUserId: String,
        name: String,
        isPrivate: Boolean
    ) {
        val catRef = rootRef.child("joint_accounts").child(jointId).child("chats").push()
        val catId = catRef.key ?: System.currentTimeMillis().toString()
        val cleanName = name.trim().uppercase()
        val defaultTopicRef = catRef.child("topics").push()
        val defaultTopicId = defaultTopicRef.key ?: (System.currentTimeMillis() + 1).toString()
        val now = System.currentTimeMillis()

        val catMap = mapOf(
            "categoryId" to catId,
            "name" to cleanName,
            "isPrivate" to isPrivate,
            "createdByUserId" to createdByUserId,
            "createdAt" to now,
            "topics" to mapOf(
                defaultTopicId to mapOf(
                    "topicId" to defaultTopicId,
                    "title" to cleanName,
                    "createdAt" to now
                )
            )
        )
        catRef.setValue(catMap)
    }

    fun updateJointChatCategoryName(jointId: String, categoryId: String, newName: String) {
        rootRef.child("joint_accounts").child(jointId).child("chats").child(categoryId)
            .child("name").setValue(newName.trim().uppercase())
    }

    fun deleteJointChatCategory(jointId: String, categoryId: String) {
        rootRef.child("joint_accounts").child(jointId).child("chats").child(categoryId).removeValue()
    }

    fun addJointChatTopic(jointId: String, categoryId: String, title: String) {
        val topicRef = rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").push()
        val tId = topicRef.key ?: System.currentTimeMillis().toString()
        topicRef.setValue(
            mapOf(
                "topicId" to tId,
                "title" to title.trim().uppercase(),
                "createdAt" to System.currentTimeMillis()
            )
        )
    }

    fun updateJointChatTopicTitle(jointId: String, categoryId: String, topicId: String, newTitle: String) {
        rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").child(topicId)
            .child("title").setValue(newTitle.trim().uppercase())
    }

    fun deleteJointChatTopic(jointId: String, categoryId: String, topicId: String) {
        rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").child(topicId).removeValue()
    }

    fun sendJointChatMessage(
        jointId: String,
        categoryId: String,
        topicId: String,
        senderUserId: String,
        senderName: String,
        text: String
    ) {
        val msgRef = rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").child(topicId).child("messages").push()
        val msgId = msgRef.key ?: System.currentTimeMillis().toString()
        msgRef.setValue(
            mapOf(
                "messageId" to msgId,
                "senderUserId" to senderUserId,
                "senderName" to senderName,
                "text" to text.trim(),
                "timestamp" to System.currentTimeMillis(),
                "isReadByPartner" to false
            )
        )
    }

    fun deleteJointChatMessage(jointId: String, categoryId: String, topicId: String, messageId: String) {
        rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").child(topicId)
            .child("messages").child(messageId).removeValue()
    }

    fun markTopicMessagesAsRead(
        jointId: String,
        categoryId: String,
        topic: JointChatTopic,
        viewerUserId: String
    ) {
        val msgBase = rootRef.child("joint_accounts").child(jointId).child("chats")
            .child(categoryId).child("topics").child(topic.topicId).child("messages")
        topic.messages.forEach { msg ->
            if (msg.senderUserId != viewerUserId && !msg.isReadByPartner) {
                msgBase.child(msg.messageId).child("isReadByPartner").setValue(true)
            }
        }
    }

    // ── Per-User Notes Persistence in Joint Experience ─────────────────────────────

    fun loadUserNotes(context: Context, userId: String): List<NoteCategory> {
        val prefs = context.getSharedPreferences("vni_joint_user_notes_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("notes_json_$userId", null)
        if (raw.isNullOrBlank()) {
            return listOf(
                NoteCategory(id = 1001L, section = "GENERAL", name = "NOTES", topics = listOf(NoteTopic(id = 2001L, title = "IDEAS", content = ""))),
                NoteCategory(id = 1002L, section = "PRIMARY", name = "GOALS", topics = emptyList())
            )
        }
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<NoteCategory>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val topicsArr = obj.optJSONArray("topics") ?: JSONArray()
                val topics = mutableListOf<NoteTopic>()
                for (j in 0 until topicsArr.length()) {
                    val tObj = topicsArr.getJSONObject(j)
                    topics.add(
                        NoteTopic(
                            id = tObj.optLong("id", System.currentTimeMillis() + j),
                            title = tObj.optString("title", ""),
                            content = tObj.optString("content", ""),
                            formatType = tObj.optString("formatType", "POINTS"),
                            timestamp = tObj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
                result.add(
                    NoteCategory(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        section = obj.optString("section", "GENERAL"),
                        name = obj.optString("name", ""),
                        topics = topics
                    )
                )
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveUserNotes(context: Context, userId: String, categories: List<NoteCategory>) {
        val prefs = context.getSharedPreferences("vni_joint_user_notes_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray()
        categories.forEach { cat ->
            val obj = JSONObject()
            obj.put("id", cat.id)
            obj.put("section", cat.section)
            obj.put("name", cat.name)
            val tArr = JSONArray()
            cat.topics.forEach { top ->
                val tObj = JSONObject()
                tObj.put("id", top.id)
                tObj.put("title", top.title)
                tObj.put("content", top.content)
                tObj.put("formatType", top.formatType)
                tObj.put("timestamp", top.timestamp)
                tArr.put(tObj)
            }
            obj.put("topics", tArr)
            arr.put(obj)
        }
        prefs.edit().putString("notes_json_$userId", arr.toString()).apply()
    }

    // ── Joint Calendar Targets (Target tab: deadlines & events) ─────────────────────

    fun observeJointTargets(jointId: String, onUpdate: (Map<String, JointTarget>) -> Unit): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("targets")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, JointTarget>()
                for (child in snapshot.children) {
                    val key = child.child("dateKey").getValue(String::class.java) ?: child.key ?: continue
                    val title = child.child("title").getValue(String::class.java) ?: ""
                    if (title.isNotBlank()) {
                        map[key] = JointTarget(
                            dateKey = key,
                            title = title,
                            createdByUserId = child.child("createdByUserId").getValue(String::class.java) ?: "",
                            updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                        )
                    }
                }
                onUpdate(map)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointTargetsObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("targets").removeEventListener(listener)
    }

    fun saveJointTarget(jointId: String, dateKey: String, title: String, userId: String): Task<Void> {
        val ref = rootRef.child("joint_accounts").child(jointId).child("targets").child(dateKey)
        val clean = title.trim()
        return if (clean.isBlank()) {
            ref.removeValue()
        } else {
            ref.setValue(
                mapOf(
                    "dateKey" to dateKey,
                    "title" to clean,
                    "createdByUserId" to userId,
                    "updatedAt" to System.currentTimeMillis()
                )
            )
        }
    }

    // ── Joint Calendar Day Notes (CNS Notes + ALL Timeline) ───────────────────────

    fun observeJointDayNotes(jointId: String, onUpdate: (Map<String, JointDayNote>) -> Unit): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("day_notes")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, JointDayNote>()
                for (child in snapshot.children) {
                    val key = child.child("dateKey").getValue(String::class.java) ?: child.key ?: continue
                    val note = child.child("note").getValue(String::class.java) ?: ""
                    if (note.isNotBlank()) {
                        map[key] = JointDayNote(
                            dateKey = key,
                            note = note,
                            updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                        )
                    }
                }
                onUpdate(map)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointDayNotesObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("day_notes").removeEventListener(listener)
    }

    fun saveJointDayNote(jointId: String, dateKey: String, note: String): Task<Void> {
        val ref = rootRef.child("joint_accounts").child(jointId).child("day_notes").child(dateKey)
        val clean = note.trim()
        return if (clean.isBlank()) {
            ref.removeValue()
        } else {
            ref.setValue(
                mapOf(
                    "dateKey" to dateKey,
                    "note" to clean,
                    "updatedAt" to System.currentTimeMillis()
                )
            )
        }
    }

    // ── Joint Plan Catalog (Categories & Declared Tasks for Image 4 & Image 5) ───

    private val defaultPlanCategories = listOf("Primary", "Secondary", "Eventually")
    private val defaultPlanTasks = listOf(
        JointPlanTaskItem("def_1", "Primary", "App Development", 60),
        JointPlanTaskItem("def_2", "Primary", "Problems solving", 60),
        JointPlanTaskItem("def_3", "Primary", "Dsa", 45),
        JointPlanTaskItem("def_4", "Primary", "study", 45),
        JointPlanTaskItem("def_5", "Secondary", "exam preparation", 45),
        JointPlanTaskItem("def_6", "Secondary", "writing", 30),
        JointPlanTaskItem("def_7", "Eventually", "piano", 30)
    )

    fun observeJointPlanCatalog(
        jointId: String,
        onUpdate: (categories: List<String>, tasks: List<JointPlanTaskItem>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("plan_catalog")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    // Seed default starter categories and tasks
                    val catMap = defaultPlanCategories.associateWith { true }
                    val taskMap = defaultPlanTasks.associate { t ->
                        t.id to mapOf(
                            "id" to t.id,
                            "categoryName" to t.categoryName,
                            "name" to t.name,
                            "defaultMinutes" to t.defaultMinutes
                        )
                    }
                    ref.setValue(mapOf("categories" to catMap, "tasks" to taskMap))
                    onUpdate(defaultPlanCategories, defaultPlanTasks)
                    return
                }
                val cats = mutableListOf<String>()
                snapshot.child("categories").children.forEach { c ->
                    c.key?.let { cats.add(it) }
                }
                val finalCats = if (cats.isEmpty()) defaultPlanCategories else cats

                val tasks = mutableListOf<JointPlanTaskItem>()
                snapshot.child("tasks").children.forEach { t ->
                    val id = t.child("id").getValue(String::class.java) ?: t.key ?: return@forEach
                    val name = t.child("name").getValue(String::class.java) ?: return@forEach
                    val catName = t.child("categoryName").getValue(String::class.java) ?: finalCats.first()
                    val defMins = t.child("defaultMinutes").getValue(Long::class.java)?.toInt() ?: 45
                    tasks.add(JointPlanTaskItem(id, catName, name, defMins))
                }
                onUpdate(finalCats, tasks)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointPlanCatalogObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("plan_catalog").removeEventListener(listener)
    }

    fun addJointPlanCategory(jointId: String, categoryName: String): Task<Void>? {
        val clean = categoryName.trim().replace(".", "_")
        if (clean.isNotBlank()) {
            return rootRef.child("joint_accounts").child(jointId).child("plan_catalog")
                .child("categories").child(clean).setValue(true)
        }
        return null
    }

    fun addJointPlanTask(jointId: String, categoryName: String, taskName: String, defaultMinutes: Int = 45) {
        val ref = rootRef.child("joint_accounts").child(jointId).child("plan_catalog").child("tasks").push()
        val id = ref.key ?: System.currentTimeMillis().toString()
        ref.setValue(
            mapOf(
                "id" to id,
                "categoryName" to categoryName,
                "name" to taskName.trim(),
                "defaultMinutes" to defaultMinutes.coerceAtLeast(5)
            )
        )
    }

    // ── Direct Batch / Staged Write Helpers (Used by Send & 23:00 Auto-Sync) ──────

    fun writeJointTaskDirect(jointId: String, task: JointTask): Task<Void> {
        val id = task.taskId.ifBlank { System.currentTimeMillis().toString() }
        return rootRef.child("joint_accounts").child(jointId).child("tasks").child(id).setValue(
            mapOf(
                "taskId" to id,
                "dateKey" to task.dateKey,
                "assignedUserId" to task.assignedUserId,
                "title" to task.title.trim(),
                "targetMinutes" to task.targetMinutes.coerceAtLeast(0),
                "spentMinutes" to task.spentMinutes.coerceAtLeast(0),
                "progressPct" to task.progressPct.coerceIn(0, 100),
                "createdAt" to if (task.createdAt > 0L) task.createdAt else System.currentTimeMillis()
            )
        )
    }

    fun writeJointNoticeDirect(jointId: String, notice: JointNotice): Task<Void> {
        val id = notice.noticeId.ifBlank { System.currentTimeMillis().toString() }
        return rootRef.child("joint_accounts").child(jointId).child("notices").child(id).setValue(
            mapOf(
                "noticeId" to id,
                "title" to notice.title.trim(),
                "dateText" to notice.dateText,
                "createdByUserId" to notice.createdByUserId,
                "assignedUserId" to notice.assignedUserId,
                "createdAt" to if (notice.createdAt > 0L) notice.createdAt else System.currentTimeMillis()
            )
        )
    }

    fun renameJointPlanCategory(jointId: String, oldName: String, newName: String): Task<Void>? {
        val cleanOld = oldName.trim().replace(".", "_")
        val cleanNew = newName.trim().replace(".", "_")
        if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld == cleanNew) return null
        val planRef = rootRef.child("joint_accounts").child(jointId).child("plan_catalog")
        planRef.child("categories").child(cleanOld).removeValue()
        val catTask = planRef.child("categories").child(cleanNew).setValue(true)
        planRef.child("tasks").get().addOnSuccessListener { snap ->
            snap.children.forEach { t ->
                val cat = t.child("categoryName").getValue(String::class.java) ?: ""
                if (cat.equals(oldName, ignoreCase = true)) {
                    t.ref.child("categoryName").setValue(cleanNew)
                }
            }
        }
        return catTask
    }

    fun deleteJointPlanCategory(jointId: String, categoryName: String): Task<Void> {
        val clean = categoryName.trim().replace(".", "_")
        val planRef = rootRef.child("joint_accounts").child(jointId).child("plan_catalog")
        val catTask = planRef.child("categories").child(clean).removeValue()
        planRef.child("tasks").get().addOnSuccessListener { snap ->
            snap.children.forEach { t ->
                val cat = t.child("categoryName").getValue(String::class.java) ?: ""
                if (cat.equals(categoryName, ignoreCase = true)) {
                    t.ref.removeValue()
                }
            }
        }
        return catTask
    }

    fun deleteJointPlanTask(jointId: String, taskId: String): Task<Void>? {
        if (taskId.isBlank()) return null
        return rootRef.child("joint_accounts").child(jointId).child("plan_catalog").child("tasks").child(taskId).removeValue()
    }

    // ── Joint Discipline Rules & Inline Perspective Comments (Notes Tab) ────────

    fun observeJointDisciplineRules(
        jointId: String,
        onUpdate: (List<JointDisciplineRule>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("discipline_rules")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val rules = mutableListOf<JointDisciplineRule>()
                for (rChild in snapshot.children) {
                    val rId = rChild.child("ruleId").getValue(String::class.java) ?: rChild.key ?: continue
                    val title = rChild.child("title").getValue(String::class.java) ?: ""
                    if (title.isBlank()) continue
                    val createdBy = rChild.child("createdByUserId").getValue(String::class.java) ?: ""
                    val createdAt = rChild.child("createdAt").getValue(Long::class.java) ?: 0L
                    val comments = mutableListOf<JointDisciplineComment>()
                    rChild.child("comments").children.forEach { cChild ->
                        val cId = cChild.child("commentId").getValue(String::class.java) ?: cChild.key ?: return@forEach
                        comments.add(
                            JointDisciplineComment(
                                commentId = cId,
                                senderUserId = cChild.child("senderUserId").getValue(String::class.java) ?: "",
                                senderName = cChild.child("senderName").getValue(String::class.java) ?: "",
                                text = cChild.child("text").getValue(String::class.java) ?: "",
                                dateLabel = cChild.child("dateLabel").getValue(String::class.java) ?: "",
                                timestamp = cChild.child("timestamp").getValue(Long::class.java) ?: 0L,
                                isReadByPartner = cChild.child("isReadByPartner").getValue(Boolean::class.java) ?: false
                            )
                        )
                    }
                    comments.sortBy { it.timestamp }
                    rules.add(JointDisciplineRule(rId, title, createdBy, createdAt, comments))
                }
                rules.sortBy { it.createdAt }
                onUpdate(rules)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointDisciplineObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("discipline_rules").removeEventListener(listener)
    }

    fun writeJointDisciplineRuleDirect(jointId: String, rule: JointDisciplineRule): Task<Void> {
        val id = rule.ruleId.ifBlank { "dr_${System.currentTimeMillis()}" }
        val ref = rootRef.child("joint_accounts").child(jointId).child("discipline_rules").child(id)
        return ref.updateChildren(
            mapOf(
                "ruleId" to id,
                "title" to rule.title.trim(),
                "createdByUserId" to rule.createdByUserId,
                "createdAt" to if (rule.createdAt > 0L) rule.createdAt else System.currentTimeMillis()
            )
        )
    }

    fun deleteJointDisciplineRule(jointId: String, ruleId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("discipline_rules").child(ruleId).removeValue()

    fun addJointDisciplineComment(
        jointId: String,
        ruleId: String,
        senderUserId: String,
        senderName: String,
        text: String
    ) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val baseRef = rootRef.child("joint_accounts").child(jointId).child("discipline_rules").child(ruleId).child("comments").push()
        val cId = baseRef.key ?: System.currentTimeMillis().toString()
        val dateLbl = SimpleDateFormat("MMM d", Locale.ENGLISH).format(Date()).lowercase(Locale.ENGLISH)
        baseRef.setValue(
            mapOf(
                "commentId" to cId,
                "senderUserId" to senderUserId,
                "senderName" to senderName,
                "text" to clean,
                "dateLabel" to dateLbl,
                "timestamp" to System.currentTimeMillis(),
                "isReadByPartner" to false
            )
        )
    }

    fun markDisciplineCommentsRead(jointId: String, rule: JointDisciplineRule, viewerUserId: String) {
        val baseRef = rootRef.child("joint_accounts").child(jointId).child("discipline_rules").child(rule.ruleId).child("comments")
        rule.comments.forEach { c ->
            if (c.senderUserId != viewerUserId && !c.isReadByPartner) {
                baseRef.child(c.commentId).child("isReadByPartner").setValue(true)
            }
        }
    }

    // ── Joint Check Rules (Checklist sentences without comments) ─────────────────

    fun observeJointCheckRules(
        jointId: String,
        onUpdate: (List<JointCheckRule>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("check_rules")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val rules = mutableListOf<JointCheckRule>()
                for (rChild in snapshot.children) {
                    val rId = rChild.child("ruleId").getValue(String::class.java) ?: rChild.key ?: continue
                    val title = rChild.child("title").getValue(String::class.java) ?: ""
                    if (title.isBlank()) continue
                    val createdBy = rChild.child("createdByUserId").getValue(String::class.java) ?: ""
                    val createdAt = rChild.child("createdAt").getValue(Long::class.java) ?: 0L
                    val notes = rChild.child("notes").getValue(String::class.java) ?: ""
                    rules.add(JointCheckRule(rId, title, createdBy, createdAt, notes))
                }
                rules.sortBy { it.createdAt }
                onUpdate(rules)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointCheckObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("check_rules").removeEventListener(listener)
    }

    fun writeJointCheckRuleDirect(jointId: String, rule: JointCheckRule): Task<Void> {
        val id = rule.ruleId.ifBlank { "chk_${System.currentTimeMillis()}" }
        return rootRef.child("joint_accounts").child(jointId).child("check_rules").child(id).updateChildren(
            mapOf(
                "ruleId" to id,
                "title" to rule.title.trim(),
                "createdByUserId" to rule.createdByUserId,
                "createdAt" to if (rule.createdAt > 0L) rule.createdAt else System.currentTimeMillis(),
                "notes" to rule.notes
            )
        )
    }

    fun deleteJointCheckRule(jointId: String, ruleId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("check_rules").child(ruleId).removeValue()

    // ── Shared Joint Notes (Book Categories + Note Content / Boxes) ─────────────

    fun observeJointNotes(
        jointId: String,
        onUpdate: (notes: List<NoteCategory>, remoteExists: Boolean, latestUpdaterId: String, latestUpdatedAt: Long) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("notes")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val remoteExists = snapshot.exists()
                val list = mutableListOf<NoteCategory>()
                var latestUpdater = ""
                var latestTs = 0L
                for (child in snapshot.children) {
                    val catId = child.child("id").getValue(Long::class.java)
                        ?: child.key?.toLongOrNull()
                        ?: continue
                    val name = child.child("name").getValue(String::class.java) ?: continue
                    val section = child.child("section").getValue(String::class.java) ?: "GENERAL"
                    val updBy = child.child("updatedByUserId").getValue(String::class.java) ?: ""
                    val updAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                    if (updAt > latestTs) {
                        latestTs = updAt
                        latestUpdater = updBy
                    }
                    val topics = mutableListOf<NoteTopic>()
                    child.child("topics").children.forEach { tChild ->
                        val tId = tChild.child("id").getValue(Long::class.java)
                            ?: tChild.key?.toLongOrNull()
                            ?: System.currentTimeMillis()
                        topics.add(
                            NoteTopic(
                                id = tId,
                                title = tChild.child("title").getValue(String::class.java) ?: "",
                                content = tChild.child("content").getValue(String::class.java) ?: "",
                                formatType = tChild.child("formatType").getValue(String::class.java) ?: "POINTS",
                                timestamp = tChild.child("timestamp").getValue(Long::class.java) ?: 0L
                            )
                        )
                    }
                    topics.sortBy { it.id }
                    list.add(
                        NoteCategory(
                            id = catId,
                            section = section,
                            name = name,
                            topics = topics
                        )
                    )
                }
                list.sortBy { it.id }
                onUpdate(list, remoteExists, latestUpdater, latestTs)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointNotesObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("notes").removeEventListener(listener)
    }

    fun writeJointNoteCategoryDirect(
        jointId: String,
        category: NoteCategory,
        updatedByUserId: String = ""
    ): Task<Void> {
        val catId = if (category.id != 0L) category.id else System.currentTimeMillis()
        val topicsMap = linkedMapOf<String, Any>()
        category.topics.forEach { topic ->
            val tId = if (topic.id != 0L) topic.id else System.currentTimeMillis()
            topicsMap[tId.toString()] = mapOf(
                "id" to tId,
                "title" to topic.title,
                "content" to topic.content,
                "formatType" to topic.formatType,
                "timestamp" to if (topic.timestamp > 0L) topic.timestamp else System.currentTimeMillis()
            )
        }
        return rootRef.child("joint_accounts").child(jointId).child("notes").child(catId.toString()).setValue(
            mapOf(
                "id" to catId,
                "section" to category.section.ifBlank { "GENERAL" },
                "name" to category.name.trim().uppercase(),
                "topics" to topicsMap,
                "updatedByUserId" to updatedByUserId,
                "updatedAt" to System.currentTimeMillis()
            )
        )
    }

    fun deleteJointNoteCategoryDirect(jointId: String, categoryId: Long): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("notes").child(categoryId.toString()).removeValue()

    // ── Joint Sleep Logs (Wake Up & Sleep Timings per User per Day) ─────────────

    fun observeJointSleepLogs(
        jointId: String,
        onUpdate: (Map<String, JointSleepLog>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointId).child("sleep_logs")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, JointSleepLog>()
                for (child in snapshot.children) {
                    val dKey = child.child("dateKey").getValue(String::class.java) ?: continue
                    val uId = child.child("userId").getValue(String::class.java) ?: continue
                    val log = JointSleepLog(
                        dateKey = dKey,
                        userId = uId,
                        wakeUpTime = child.child("wakeUpTime").getValue(String::class.java) ?: "",
                        sleepTime = child.child("sleepTime").getValue(String::class.java) ?: "",
                        updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                    )
                    map[log.key()] = log
                }
                onUpdate(map)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeJointSleepLogsObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("sleep_logs").removeEventListener(listener)
    }

    fun writeJointSleepLogDirect(jointId: String, log: JointSleepLog): Task<Void>? {
        if (log.dateKey.isBlank() || log.userId.isBlank()) return null
        return rootRef.child("joint_accounts").child(jointId).child("sleep_logs").child(log.key()).setValue(
            mapOf(
                "dateKey" to log.dateKey,
                "userId" to log.userId,
                "wakeUpTime" to log.wakeUpTime.trim(),
                "sleepTime" to log.sleepTime.trim(),
                "updatedAt" to if (log.updatedAt > 0L) log.updatedAt else System.currentTimeMillis()
            )
        )
    }

    fun writeJointPlanTaskDirect(jointId: String, item: JointPlanTaskItem): Task<Void> {
        val id = item.id.ifBlank { System.currentTimeMillis().toString() }
        return rootRef.child("joint_accounts").child(jointId).child("plan_catalog").child("tasks").child(id).setValue(
            mapOf(
                "id" to id,
                "categoryName" to item.categoryName,
                "name" to item.name.trim(),
                "defaultMinutes" to item.defaultMinutes.coerceAtLeast(5)
            )
        )
    }

    fun markJointSyncedNow(jointId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("lastSyncedAt").setValue(System.currentTimeMillis())

    // ── Joint Sentence Categories (Per-User Tabs V & B V + Top Ticker) ────────────

    fun observeJointSentences(
        jointAccount: JointAccount,
        onUpdate: (List<JointSentenceCategory>) -> Unit
    ): ValueEventListener {
        val ref = rootRef.child("joint_accounts").child(jointAccount.jointId).child("sentences")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<JointSentenceCategory>()
                for (child in snapshot.children) {
                    val catId = child.child("categoryId").getValue(String::class.java) ?: child.key ?: continue
                    val ownerUid = child.child("ownerUserId").getValue(String::class.java) ?: jointAccount.user1Id
                    val name = child.child("name").getValue(String::class.java) ?: continue
                    val sList = mutableListOf<String>()
                    child.child("sentences").children.forEach { sSnap ->
                        sSnap.getValue(String::class.java)?.let { if (it.isNotBlank()) sList.add(it) }
                    }
                    list.add(
                        JointSentenceCategory(
                            categoryId = catId,
                            ownerUserId = ownerUid,
                            name = name,
                            sentences = sList,
                            updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                        )
                    )
                }
                if (list.isEmpty()) {
                    val starter = defaultJointSentences(jointAccount)
                    starter.forEach { writeJointSentenceCategoryDirect(jointAccount.jointId, it) }
                    onUpdate(starter)
                } else {
                    list.sortBy { it.name.lowercase() }
                    onUpdate(list)
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return listener
    }

    private fun defaultJointSentences(jointAccount: JointAccount): List<JointSentenceCategory> = listOf(
        JointSentenceCategory(
            categoryId = "def_motive_${jointAccount.user1Id}",
            ownerUserId = jointAccount.user1Id,
            name = "MOTIVE",
            sentences = listOf(
                "90 day : challenge remember",
                "Push your limits : Growth happens right outside your comfort zone"
            ),
            updatedAt = 1L
        ),
        JointSentenceCategory(
            categoryId = "def_good_${jointAccount.user1Id}",
            ownerUserId = jointAccount.user1Id,
            name = "GOOD WORDS",
            sentences = listOf(
                "Consistency wins : Stay locked in every single day",
                "Nobody comes : You either change or being stuck"
            ),
            updatedAt = 2L
        ),
        JointSentenceCategory(
            categoryId = "def_newr_${jointAccount.user1Id}",
            ownerUserId = jointAccount.user1Id,
            name = "NEWR",
            sentences = listOf(
                "90 day : challenge remember",
                "Small daily steps : Lead to massive results"
            ),
            updatedAt = 3L
        ),
        JointSentenceCategory(
            categoryId = "def_motive_${jointAccount.user2Id}",
            ownerUserId = jointAccount.user2Id,
            name = "MOTIVE",
            sentences = listOf(
                "Stay focused : Build momentum together",
                "Win today : Make your partner proud"
            ),
            updatedAt = 4L
        )
    )

    fun removeJointSentencesObserver(jointId: String, listener: ValueEventListener) {
        rootRef.child("joint_accounts").child(jointId).child("sentences").removeEventListener(listener)
    }

    fun writeJointSentenceCategoryDirect(jointId: String, category: JointSentenceCategory): Task<Void> {
        val id = category.categoryId.ifBlank { System.currentTimeMillis().toString() }
        return rootRef.child("joint_accounts").child(jointId).child("sentences").child(id).setValue(
            mapOf(
                "categoryId" to id,
                "ownerUserId" to category.ownerUserId,
                "name" to category.name.trim(),
                "sentences" to category.sentences,
                "updatedAt" to System.currentTimeMillis()
            )
        )
    }

    fun deleteJointSentenceCategoryDirect(jointId: String, categoryId: String): Task<Void> =
        rootRef.child("joint_accounts").child(jointId).child("sentences").child(categoryId).removeValue()

    // ── Joint Settings: Per-User Privacy Key & Single Shared Google Cloud Backup ─

    fun saveJointSettingsMeta(
        jointId: String,
        userId: String,
        sharedGoogleEmail: String,
        privacyKey: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val updates = mapOf<String, Any>(
            "sharedGoogleEmail" to sharedGoogleEmail.trim().lowercase(Locale.ENGLISH)
        )
        // Store privacyKeyHash ONLY under this user's own node, never shared on the joint account
        if (privacyKey.isNotBlank() && userId.isNotBlank()) {
            rootRef.child("users").child(userId).child("privacyKeyHash")
                .setValue(JointCrypto.sha256(privacyKey.trim()))
        }
        rootRef.child("joint_accounts").child(jointId).updateChildren(updates)
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener { onComplete(false) }
    }

    fun uploadJointCloudSnapshot(
        jointAccount: JointAccount,
        userId: String,
        googleEmail: String,
        privacyKey: String,
        personalNotes: List<NoteCategory>,
        tasks: List<JointTask>,
        notices: List<JointNotice>,
        planCategories: List<String>,
        planTasks: List<JointPlanTaskItem>,
        targets: Map<String, JointTarget>,
        dayNotes: Map<String, JointDayNote>,
        sentenceCategories: List<JointSentenceCategory>,
        disciplineRules: List<JointDisciplineRule> = emptyList(),
        sleepLogs: Map<String, JointSleepLog> = emptyMap(),
        completedNotices: List<JointCompletedNotice> = emptyList(),
        onComplete: (Boolean, String) -> Unit
    ) {
        val cleanEmail = googleEmail.trim().lowercase(Locale.ENGLISH).ifBlank { jointAccount.sharedGoogleEmail.trim().lowercase(Locale.ENGLISH) }
        if (cleanEmail.isBlank()) {
            onComplete(false, "Please enter a shared Google Gmail in Settings first.")
            return
        }
        val now = System.currentTimeMillis()
        val dateFormatted = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(now))
        val rootJson = JSONObject().apply {
            put("jointId", jointAccount.jointId)
            put("timestamp", now)
            put("savedByUserId", userId)

            val tasksArr = JSONArray()
            tasks.forEach { t ->
                tasksArr.put(JSONObject().apply {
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
            put("tasks", tasksArr)

            val noticesArr = JSONArray()
            notices.forEach { n ->
                noticesArr.put(JSONObject().apply {
                    put("noticeId", n.noticeId)
                    put("title", n.title)
                    put("dateText", n.dateText)
                    put("createdByUserId", n.createdByUserId)
                    put("assignedUserId", n.assignedUserId)
                    put("createdAt", n.createdAt)
                })
            }
            put("notices", noticesArr)

            val catsArr = JSONArray()
            planCategories.forEach { catsArr.put(it) }
            put("planCategories", catsArr)

            val planTasksArr = JSONArray()
            planTasks.forEach { pt ->
                planTasksArr.put(JSONObject().apply {
                    put("id", pt.id)
                    put("categoryName", pt.categoryName)
                    put("name", pt.name)
                    put("defaultMinutes", pt.defaultMinutes)
                })
            }
            put("planTasks", planTasksArr)

            val targetsArr = JSONArray()
            targets.values.forEach { tg ->
                targetsArr.put(JSONObject().apply {
                    put("dateKey", tg.dateKey)
                    put("title", tg.title)
                    put("createdByUserId", tg.createdByUserId)
                    put("updatedAt", tg.updatedAt)
                })
            }
            put("targets", targetsArr)

            val dayNotesArr = JSONArray()
            dayNotes.values.forEach { dn ->
                dayNotesArr.put(JSONObject().apply {
                    put("dateKey", dn.dateKey)
                    put("note", dn.note)
                    put("updatedAt", dn.updatedAt)
                })
            }
            put("dayNotes", dayNotesArr)

            val sentArr = JSONArray()
            sentenceCategories.forEach { sc ->
                sentArr.put(JSONObject().apply {
                    put("categoryId", sc.categoryId)
                    put("ownerUserId", sc.ownerUserId)
                    put("name", sc.name)
                    put("sentences", JSONArray(sc.sentences))
                    put("updatedAt", sc.updatedAt)
                })
            }
            put("sentences", sentArr)

            val discArr = JSONArray()
            disciplineRules.forEach { dr ->
                discArr.put(JSONObject().apply {
                    put("ruleId", dr.ruleId)
                    put("title", dr.title)
                    put("createdByUserId", dr.createdByUserId)
                    put("createdAt", dr.createdAt)
                    val cArr = JSONArray()
                    dr.comments.forEach { c ->
                        cArr.put(JSONObject().apply {
                            put("commentId", c.commentId)
                            put("senderUserId", c.senderUserId)
                            put("senderName", c.senderName)
                            put("text", c.text)
                            put("dateLabel", c.dateLabel)
                            put("timestamp", c.timestamp)
                            put("isReadByPartner", c.isReadByPartner)
                        })
                    }
                    put("comments", cArr)
                })
            }
            put("disciplineRules", discArr)

            val sleepArr = JSONArray()
            sleepLogs.values.forEach { sl ->
                sleepArr.put(JSONObject().apply {
                    put("dateKey", sl.dateKey)
                    put("userId", sl.userId)
                    put("wakeUpTime", sl.wakeUpTime)
                    put("sleepTime", sl.sleepTime)
                    put("updatedAt", sl.updatedAt)
                })
            }
            put("sleepLogs", sleepArr)

            val compNotArr = JSONArray()
            completedNotices.forEach { cn ->
                compNotArr.put(JSONObject().apply {
                    put("noticeId", cn.noticeId)
                    put("title", cn.title)
                    put("dateKey", cn.dateKey)
                    put("completedByUserId", cn.completedByUserId)
                    put("assignedUserId", cn.assignedUserId)
                    put("createdAt", cn.createdAt)
                })
            }
            put("completedNotices", compNotArr)

            val notesArr = JSONArray()
            personalNotes.forEach { nc ->
                notesArr.put(JSONObject().apply {
                    put("id", nc.id)
                    put("section", nc.section)
                    put("name", nc.name)
                    val topArr = JSONArray()
                    nc.topics.forEach { top ->
                        topArr.put(JSONObject().apply {
                            put("id", top.id)
                            put("title", top.title)
                            put("content", top.content)
                            put("formatType", top.formatType)
                            put("timestamp", top.timestamp)
                        })
                    }
                    put("topics", topArr)
                })
            }
            put("personalNotes_$userId", notesArr)
            put("jointNotes", notesArr)
        }

        val encKey = privacyKey.trim().ifBlank { "vni_joint_${jointAccount.jointId}" }
        val encrypted = CryptoUtils.encrypt(rootJson.toString(), encKey)
        val emailKey = JointCrypto.sanitizeUserId(cleanEmail)
        val backupId = "jb_$now"
        val map = mapOf(
            "backupId" to backupId,
            "jointId" to jointAccount.jointId,
            "ownerUserId" to userId,
            "allowedUserIds" to listOf(jointAccount.user1Id, jointAccount.user2Id),
            "googleEmail" to cleanEmail,
            "timestamp" to now,
            "dateFormatted" to dateFormatted,
            "payload" to encrypted
        )

        rootRef.child("user_account_backups").child(userId).child(backupId).setValue(map)
        rootRef.child("cloud_backups").child(emailKey).child(jointAccount.jointId).child(backupId)
            .setValue(map)
            .addOnSuccessListener { onComplete(true, "Cloud backup saved ($dateFormatted)") }
            .addOnFailureListener { e -> onComplete(false, e.localizedMessage ?: "Cloud upload failed") }
    }

    /**
     * Fetches ONLY backups belonging to this user's own account or active joint account (Requirement 10).
     */
    fun fetchJointCloudBackups(
        jointAccount: JointAccount,
        userId: String,
        googleEmail: String,
        onResult: (List<JointCloudBackupItem>) -> Unit
    ) {
        if (userId != jointAccount.user1Id && userId != jointAccount.user2Id) {
            onResult(emptyList())
            return
        }
        val cleanEmail = googleEmail.trim().lowercase(Locale.ENGLISH)
        val emailKey = if (cleanEmail.isNotBlank()) JointCrypto.sanitizeUserId(cleanEmail) else ""
        val resultMap = linkedMapOf<String, JointCloudBackupItem>()

        fun parseSnap(snap: DataSnapshot, requireMembershipCheck: Boolean) {
            for (child in snap.children) {
                val payload = child.child("payload").getValue(String::class.java) ?: continue
                val ts = child.child("timestamp").getValue(Long::class.java) ?: 0L
                val bJointId = child.child("jointId").getValue(String::class.java) ?: jointAccount.jointId
                val ownerUid = child.child("ownerUserId").getValue(String::class.java) ?: ""
                val allowed = child.child("allowedUserIds").children.mapNotNull { it.getValue(String::class.java) }

                val isAllowed = !requireMembershipCheck ||
                    ownerUid == userId ||
                    (userId in allowed) ||
                    (bJointId == jointAccount.jointId && allowed.isEmpty() && ownerUid.isEmpty())
                if (!isAllowed || bJointId != jointAccount.jointId) continue

                val bId = child.child("backupId").getValue(String::class.java) ?: child.key ?: ""
                if (bId.isNotBlank()) {
                    resultMap[bId] = JointCloudBackupItem(
                        backupId = bId,
                        jointId = bJointId,
                        googleEmail = child.child("googleEmail").getValue(String::class.java) ?: cleanEmail,
                        timestamp = ts,
                        dateFormatted = child.child("dateFormatted").getValue(String::class.java)
                            ?: SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(ts)),
                        payload = payload
                    )
                }
            }
        }

        // First read user-scoped backups, then shared email joint backups authorized for this user
        rootRef.child("user_account_backups").child(userId).get()
            .addOnSuccessListener { userSnap ->
                parseSnap(userSnap, requireMembershipCheck = false)
                if (emailKey.isBlank()) {
                    onResult(resultMap.values.sortedByDescending { it.timestamp })
                } else {
                    rootRef.child("cloud_backups").child(emailKey).child(jointAccount.jointId).get()
                        .addOnSuccessListener { cloudSnap ->
                            parseSnap(cloudSnap, requireMembershipCheck = true)
                            onResult(resultMap.values.sortedByDescending { it.timestamp })
                        }
                        .addOnFailureListener {
                            onResult(resultMap.values.sortedByDescending { it.timestamp })
                        }
                }
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun restoreJointCloudSnapshot(
        context: Context,
        userId: String,
        jointId: String,
        backup: JointCloudBackupItem,
        privacyKeyInput: String,
        onComplete: (Boolean, String, List<NoteCategory>?) -> Unit
    ) {
        val candidates = listOfNotNull(
            privacyKeyInput.trim().takeIf { it.isNotEmpty() },
            JointPrivacyManager.getPrivacyKey(context, userId).trim().takeIf { it.isNotEmpty() },
            "vni_joint_$jointId"
        )
        var parsedJson: JSONObject? = null
        var rawDecrypted = ""
        for (key in candidates) {
            val raw = CryptoUtils.decrypt(backup.payload, key)
            try {
                val obj = JSONObject(raw)
                if (obj.has("jointId")) {
                    parsedJson = obj
                    rawDecrypted = raw
                    break
                }
            } catch (_: Exception) { }
        }
        if (parsedJson == null || parsedJson.optString("jointId") != jointId) {
            onComplete(false, "Invalid Privacy Key or unauthorized backup.", null)
            return
        }

        // Save full downloaded snapshot offline on device so it remains available offline!
        saveOfflineJointCache(context, userId, jointId, rawDecrypted)

        try {
            val tasksArr = parsedJson.optJSONArray("tasks") ?: JSONArray()
            for (i in 0 until tasksArr.length()) {
                val o = tasksArr.getJSONObject(i)
                writeJointTaskDirect(
                    jointId,
                    JointTask(
                        taskId = o.optString("taskId"),
                        dateKey = o.optString("dateKey"),
                        assignedUserId = o.optString("assignedUserId"),
                        title = o.optString("title"),
                        targetMinutes = o.optInt("targetMinutes", 30),
                        spentMinutes = o.optInt("spentMinutes", 0),
                        progressPct = o.optInt("progressPct", 0),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val noticesArr = parsedJson.optJSONArray("notices") ?: JSONArray()
            for (i in 0 until noticesArr.length()) {
                val o = noticesArr.getJSONObject(i)
                writeJointNoticeDirect(
                    jointId,
                    JointNotice(
                        noticeId = o.optString("noticeId"),
                        title = o.optString("title"),
                        dateText = o.optString("dateText"),
                        createdByUserId = o.optString("createdByUserId"),
                        assignedUserId = o.optString("assignedUserId"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val catsArr = parsedJson.optJSONArray("planCategories") ?: JSONArray()
            for (i in 0 until catsArr.length()) {
                addJointPlanCategory(jointId, catsArr.getString(i))
            }

            val ptArr = parsedJson.optJSONArray("planTasks") ?: JSONArray()
            for (i in 0 until ptArr.length()) {
                val o = ptArr.getJSONObject(i)
                writeJointPlanTaskDirect(
                    jointId,
                    JointPlanTaskItem(
                        id = o.optString("id"),
                        categoryName = o.optString("categoryName"),
                        name = o.optString("name"),
                        defaultMinutes = o.optInt("defaultMinutes", 45)
                    )
                )
            }

            val tgArr = parsedJson.optJSONArray("targets") ?: JSONArray()
            for (i in 0 until tgArr.length()) {
                val o = tgArr.getJSONObject(i)
                saveJointTarget(jointId, o.optString("dateKey"), o.optString("title"), o.optString("createdByUserId"))
            }

            val dnArr = parsedJson.optJSONArray("dayNotes") ?: JSONArray()
            for (i in 0 until dnArr.length()) {
                val o = dnArr.getJSONObject(i)
                saveJointDayNote(jointId, o.optString("dateKey"), o.optString("note"))
            }

            val sentArr = parsedJson.optJSONArray("sentences") ?: JSONArray()
            for (i in 0 until sentArr.length()) {
                val o = sentArr.getJSONObject(i)
                val sArr = o.optJSONArray("sentences") ?: JSONArray()
                val sList = (0 until sArr.length()).map { idx -> sArr.optString(idx) }
                writeJointSentenceCategoryDirect(
                    jointId,
                    JointSentenceCategory(
                        categoryId = o.optString("categoryId"),
                        ownerUserId = o.optString("ownerUserId"),
                        name = o.optString("name"),
                        sentences = sList,
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val discArr = parsedJson.optJSONArray("disciplineRules") ?: JSONArray()
            for (i in 0 until discArr.length()) {
                val o = discArr.getJSONObject(i)
                val rId = o.optString("ruleId")
                writeJointDisciplineRuleDirect(
                    jointId,
                    JointDisciplineRule(
                        ruleId = rId,
                        title = o.optString("title"),
                        createdByUserId = o.optString("createdByUserId"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val sleepArr = parsedJson.optJSONArray("sleepLogs") ?: JSONArray()
            for (i in 0 until sleepArr.length()) {
                val o = sleepArr.getJSONObject(i)
                writeJointSleepLogDirect(
                    jointId,
                    JointSleepLog(
                        dateKey = o.optString("dateKey"),
                        userId = o.optString("userId"),
                        wakeUpTime = o.optString("wakeUpTime"),
                        sleepTime = o.optString("sleepTime"),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val compNotArr = parsedJson.optJSONArray("completedNotices") ?: JSONArray()
            for (i in 0 until compNotArr.length()) {
                val o = compNotArr.getJSONObject(i)
                writeJointCompletedNoticeDirect(
                    jointId,
                    JointCompletedNotice(
                        noticeId = o.optString("noticeId"),
                        title = o.optString("title"),
                        dateKey = o.optString("dateKey"),
                        completedByUserId = o.optString("completedByUserId"),
                        assignedUserId = o.optString("assignedUserId"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }

            val pNotesArr = parsedJson.optJSONArray("jointNotes") ?: parsedJson.optJSONArray("personalNotes_$userId")
            val restoredNotes = if (pNotesArr != null) {
                val list = mutableListOf<NoteCategory>()
                for (i in 0 until pNotesArr.length()) {
                    val obj = pNotesArr.getJSONObject(i)
                    val topicsArr = obj.optJSONArray("topics") ?: JSONArray()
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
                    val cat = NoteCategory(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        section = obj.optString("section", "GENERAL"),
                        name = obj.optString("name", ""),
                        topics = topics
                    )
                    list.add(cat)
                    writeJointNoteCategoryDirect(jointId, cat, userId)
                }
                saveUserNotes(context, userId, list)
                list
            } else null

            onComplete(true, "Saved offline & restored (${backup.dateFormatted})!", restoredNotes)
        } catch (e: Exception) {
            onComplete(false, e.localizedMessage ?: "Restore failed", null)
        }
    }

    // ── Offline Local Cache After Cloud Download & Paired Account Offline Work ──

    fun saveCachedJointAccounts(context: Context, userId: String, accounts: List<JointAccount>) {
        if (userId.isBlank()) return
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(JSONObject().apply {
                put("jointId", acc.jointId)
                put("user1Id", acc.user1Id)
                put("user1FixedName", acc.user1FixedName)
                put("user1AuthUid", acc.user1AuthUid)
                put("user2Id", acc.user2Id)
                put("user2FixedName", acc.user2FixedName)
                put("user2AuthUid", acc.user2AuthUid)
                put("isLockedNames", acc.isLockedNames)
                put("createdAt", acc.createdAt)
                put("sharedGoogleEmail", acc.sharedGoogleEmail)
                put("lastSyncedAt", acc.lastSyncedAt)
            })
        }
        context.getSharedPreferences("vni_joint_offline_cache_$userId", Context.MODE_PRIVATE)
            .edit().putString("cached_accounts", arr.toString()).apply()
    }

    fun loadCachedJointAccounts(context: Context, userId: String): List<JointAccount> {
        if (userId.isBlank()) return emptyList()
        val raw = context.getSharedPreferences("vni_joint_offline_cache_$userId", Context.MODE_PRIVATE)
            .getString("cached_accounts", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val jId = o.optString("jointId")
                if (jId.isBlank()) null
                else JointAccount(
                    jointId = jId,
                    user1Id = o.optString("user1Id"),
                    user1FixedName = o.optString("user1FixedName"),
                    user1AuthUid = o.optString("user1AuthUid"),
                    user2Id = o.optString("user2Id"),
                    user2FixedName = o.optString("user2FixedName"),
                    user2AuthUid = o.optString("user2AuthUid"),
                    isLockedNames = o.optBoolean("isLockedNames", true),
                    createdAt = o.optLong("createdAt", 0L),
                    sharedGoogleEmail = o.optString("sharedGoogleEmail"),
                    lastSyncedAt = o.optLong("lastSyncedAt", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveOfflineLiveSnapshot(
        context: Context,
        userId: String,
        jointId: String,
        tasks: List<JointTask>,
        notices: List<JointNotice>,
        completedNotices: List<JointCompletedNotice>,
        planCategories: List<String>,
        planTasks: List<JointPlanTaskItem>,
        targets: Map<String, JointTarget>,
        dayNotes: Map<String, JointDayNote>,
        sentenceCategories: List<JointSentenceCategory>,
        disciplineRules: List<JointDisciplineRule>,
        checkRules: List<JointCheckRule>,
        sleepLogs: Map<String, JointSleepLog>,
        sharedNotes: List<NoteCategory> = emptyList()
    ) {
        if (userId.isBlank() || jointId.isBlank()) return
        val root = JSONObject().apply {
            put("jointId", jointId)
            put("tasks", JSONArray().apply {
                tasks.forEach { t ->
                    put(JSONObject().apply {
                        put("taskId", t.taskId); put("dateKey", t.dateKey); put("assignedUserId", t.assignedUserId)
                        put("title", t.title); put("targetMinutes", t.targetMinutes); put("spentMinutes", t.spentMinutes)
                        put("progressPct", t.progressPct); put("createdAt", t.createdAt)
                    })
                }
            })
            put("notices", JSONArray().apply {
                notices.forEach { n ->
                    put(JSONObject().apply {
                        put("noticeId", n.noticeId); put("title", n.title); put("dateText", n.dateText)
                        put("createdByUserId", n.createdByUserId); put("assignedUserId", n.assignedUserId)
                        put("createdAt", n.createdAt)
                    })
                }
            })
            put("completedNotices", JSONArray().apply {
                completedNotices.forEach { cn ->
                    put(JSONObject().apply {
                        put("noticeId", cn.noticeId); put("title", cn.title); put("dateKey", cn.dateKey)
                        put("completedByUserId", cn.completedByUserId); put("assignedUserId", cn.assignedUserId)
                        put("createdAt", cn.createdAt)
                    })
                }
            })
            put("planCategories", JSONArray(planCategories))
            put("planTasks", JSONArray().apply {
                planTasks.forEach { pt ->
                    put(JSONObject().apply {
                        put("id", pt.id); put("categoryName", pt.categoryName); put("name", pt.name)
                        put("defaultMinutes", pt.defaultMinutes)
                    })
                }
            })
            put("targets", JSONArray().apply {
                targets.values.forEach { tg ->
                    put(JSONObject().apply {
                        put("dateKey", tg.dateKey); put("title", tg.title)
                        put("createdByUserId", tg.createdByUserId); put("updatedAt", tg.updatedAt)
                    })
                }
            })
            put("dayNotes", JSONArray().apply {
                dayNotes.values.forEach { dn ->
                    put(JSONObject().apply {
                        put("dateKey", dn.dateKey); put("note", dn.note); put("updatedAt", dn.updatedAt)
                    })
                }
            })
            put("sentences", JSONArray().apply {
                sentenceCategories.forEach { sc ->
                    put(JSONObject().apply {
                        put("categoryId", sc.categoryId); put("ownerUserId", sc.ownerUserId)
                        put("name", sc.name); put("sentences", JSONArray(sc.sentences)); put("updatedAt", sc.updatedAt)
                    })
                }
            })
            put("disciplineRules", JSONArray().apply {
                disciplineRules.forEach { dr ->
                    put(JSONObject().apply {
                        put("ruleId", dr.ruleId); put("title", dr.title)
                        put("createdByUserId", dr.createdByUserId); put("createdAt", dr.createdAt)
                    })
                }
            })
            put("checkRules", JSONArray().apply {
                checkRules.forEach { cr ->
                    put(JSONObject().apply {
                        put("ruleId", cr.ruleId); put("title", cr.title)
                        put("createdByUserId", cr.createdByUserId); put("createdAt", cr.createdAt)
                        put("notes", cr.notes)
                    })
                }
            })
            put("sleepLogs", JSONArray().apply {
                sleepLogs.values.forEach { sl ->
                    put(JSONObject().apply {
                        put("dateKey", sl.dateKey); put("userId", sl.userId)
                        put("wakeUpTime", sl.wakeUpTime); put("sleepTime", sl.sleepTime); put("updatedAt", sl.updatedAt)
                    })
                }
            })
            put("notes", JSONArray().apply {
                sharedNotes.forEach { nc ->
                    put(JSONObject().apply {
                        put("id", nc.id)
                        put("section", nc.section)
                        put("name", nc.name)
                        put("topics", JSONArray().apply {
                            nc.topics.forEach { top ->
                                put(JSONObject().apply {
                                    put("id", top.id)
                                    put("title", top.title)
                                    put("content", top.content)
                                    put("formatType", top.formatType)
                                    put("timestamp", top.timestamp)
                                })
                            }
                        })
                    })
                }
            })
        }
        saveOfflineJointCache(context, userId, jointId, root.toString())
    }

    fun saveOfflineJointCache(context: Context, userId: String, jointId: String, rawJson: String) {
        if (userId.isBlank() || jointId.isBlank() || rawJson.isBlank()) return
        context.getSharedPreferences("vni_joint_offline_cache_$userId", Context.MODE_PRIVATE)
            .edit().putString("cache_$jointId", rawJson).apply()
    }

    fun loadOfflineJointCacheJson(context: Context, userId: String, jointId: String): JSONObject? {
        if (userId.isBlank() || jointId.isBlank()) return null
        val raw = context.getSharedPreferences("vni_joint_offline_cache_$userId", Context.MODE_PRIVATE)
            .getString("cache_$jointId", null) ?: return null
        return try { JSONObject(raw) } catch (_: Exception) { null }
    }
}
