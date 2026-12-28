package com.vni.app.data

import android.content.Context
import android.os.Environment
import org.json.JSONObject
import java.io.File

/**
 * Manages persistent local data backup outside the app's sandboxed storage.
 * When the app is uninstalled, files stored in Documents/VniBackup/ are preserved by Android.
 * When the app is re-installed, this manager automatically detects and restores all user data.
 */
object PersistentStorageManager {

    private const val BACKUP_DIR_NAME = "VniBackup"
    private const val BACKUP_FILE_NAME = "vni_data_backup.json"
    private const val PREFS_MAIN = "vni_app_prefs_v2"
    private const val PREFS_SECURITY = "vni_security_prefs"
    private const val PREFS_HIDDEN_SECURITY = "vni_hidden_security_prefs"
    private const val PREFS_HIDDEN_NOTES = "vni_hidden_notes_prefs"
    private const val PREFS_CHECK_RULES = "vni_local_check_rules"
    private const val PREFS_GOOGLE_AUTH = "vni_google_auth"
    private const val PREFS_JOINT_PRIVACY = "vni_joint_privacy_per_user"

    private val protectedPrefsMap = listOf(
        "main_prefs" to PREFS_MAIN,
        "security_prefs" to PREFS_SECURITY,
        "hidden_security_prefs" to PREFS_HIDDEN_SECURITY,
        "hidden_notes_prefs" to PREFS_HIDDEN_NOTES,
        "check_rules_prefs" to PREFS_CHECK_RULES,
        "google_auth_prefs" to PREFS_GOOGLE_AUTH,
        "joint_privacy_prefs" to PREFS_JOINT_PRIVACY
    )

    private fun getBackupFiles(): List<File> {
        val files = mutableListOf<File>()
        try {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val vniDir = File(docsDir, BACKUP_DIR_NAME)
            if (!vniDir.exists()) vniDir.mkdirs()
            files.add(File(vniDir, BACKUP_FILE_NAME))
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val vniDir = File(downloadsDir, BACKUP_DIR_NAME)
            if (!vniDir.exists()) vniDir.mkdirs()
            files.add(File(vniDir, BACKUP_FILE_NAME))
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            // App-independent internal mirror inside Documents or Downloads isn't always accessible on scoped storage without perms;
            // keep externalFilesDir fallback too.
        } catch (_: Exception) { }

        return files
    }

    /**
     * Backs up all SharedPreferences data (including all hidden notes & patterns for individual accounts).
     * Never overwrites existing non-empty hidden data with empty values.
     */
    fun backupData(context: Context) {
        try {
            val root = JSONObject()
            protectedPrefsMap.forEach { (jsonKey, prefsName) ->
                val sp = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val obj = JSONObject()
                for ((key, value) in sp.all) {
                    if (value != null) obj.put(key, value)
                }
                root.put(jsonKey, obj)
            }

            root.put("backup_timestamp", System.currentTimeMillis())

            val jsonStr = root.toString(2)
            for (file in getBackupFiles()) {
                try {
                    file.parentFile?.mkdirs()
                    file.writeText(jsonStr)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Restores persisted data cleanly without ever erasing existing hidden notes or patterns.
     */
    fun restoreDataIfNeeded(context: Context): Boolean {
        try {
            for (file in getBackupFiles()) {
                if (file.exists() && file.length() > 0) {
                    val content = file.readText()
                    if (content.isBlank()) continue

                    val root = JSONObject(content)
                    var restoredAny = false
                    protectedPrefsMap.forEach { (jsonKey, prefsName) ->
                        if (root.has(jsonKey)) {
                            val obj = root.getJSONObject(jsonKey)
                            val targetPrefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                            val editor = targetPrefs.edit()
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                val existingStr = targetPrefs.all[key] as? String
                                val isHiddenKey = prefsName == PREFS_HIDDEN_NOTES || prefsName == PREFS_HIDDEN_SECURITY
                                when (val v = obj.get(key)) {
                                    is String -> {
                                        // Never clobber non-empty hidden data with empty string
                                        if (!(isHiddenKey && !existingStr.isNullOrBlank() && v.isBlank())) {
                                            editor.putString(key, v)
                                        }
                                    }
                                    is Boolean -> editor.putBoolean(key, v)
                                    is Int -> editor.putInt(key, v)
                                    is Long -> editor.putLong(key, v)
                                    is Float -> editor.putFloat(key, v)
                                    is Double -> editor.putFloat(key, v.toFloat())
                                    else -> editor.putString(key, v.toString())
                                }
                            }
                            editor.apply()
                            restoredAny = true
                        }
                    }

                    if (restoredAny) return true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }

    /**
     * Deprecated unsafe clear — kept as no-op so user data and hidden notes are NEVER wiped across updates.
     */
    fun deleteOldDummyBackup(context: Context) {
        // Intentionally preserved: never delete user backups or hidden notes.
    }
}
