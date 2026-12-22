package com.vni.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.vni.app.notifications.NotificationHelper
import com.vni.app.ui.home.HomeScreen
import com.vni.app.ui.joint.JointAuthScreen
import com.vni.app.ui.joint.JointModeRootScreen
import com.vni.app.ui.joint.JointRepository
import com.vni.app.ui.theme.VniTheme

class MainActivity : ComponentActivity() {
    private val viewModel: SimpleHomeViewModel by viewModels()

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                // Notifications enabled
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Create notification channels
        NotificationHelper.createNotificationChannels(this)

        // Request notification permission on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Initialize and log Firebase Analytics on launch
        try {
            val analytics = com.google.firebase.analytics.FirebaseAnalytics.getInstance(this)
            val bundle = android.os.Bundle().apply {
                putString(com.google.firebase.analytics.FirebaseAnalytics.Param.ITEM_NAME, "app_launch")
            }
            analytics.logEvent(com.google.firebase.analytics.FirebaseAnalytics.Event.APP_OPEN, bundle)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        setContent {
            VniTheme {
                val context = LocalContext.current
                val uiState by viewModel.uiState.collectAsState()
                var authSession by remember { mutableStateOf(JointRepository.getSavedSession(context)) }
                LaunchedEffect(Unit) {
                    if (authSession.isLoggedIn && !JointRepository.isFirebaseAuthSignedIn()) {
                        JointRepository.clearSession(context)
                        authSession = JointRepository.getSavedSession(context)
                    }
                }
                val modePrefs = remember(context) {
                    context.getSharedPreferences("vni_joint_auth_prefs", MODE_PRIVATE)
                }
                var ownerInJointMode by remember {
                    mutableStateOf(modePrefs.getBoolean("owner_joint_mode_on", false))
                }
                val setOwnerJointMode: (Boolean) -> Unit = { enabled ->
                    ownerInJointMode = enabled
                    modePrefs.edit().putBoolean("owner_joint_mode_on", enabled).apply()
                }

                val appPrefs = remember(context) {
                    context.getSharedPreferences("vni_app_prefs_v2", MODE_PRIVATE)
                }
                var notificationsEnabled by remember {
                    mutableStateOf(appPrefs.getBoolean("notifications_enabled", true))
                }
                val onToggleNotifications: () -> Unit = {
                    val next = !notificationsEnabled
                    notificationsEnabled = next
                    appPrefs.edit().putBoolean("notifications_enabled", next).apply()
                }

                when {
                    !authSession.isLoggedIn -> {
                        JointAuthScreen(
                            onAuthenticated = { newSession ->
                                authSession = newSession
                                setOwnerJointMode(false)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    authSession.isOwner && !ownerInJointMode -> {
                        HomeScreen(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxSize(),
                            onOpenJointMode = { setOwnerJointMode(true) },
                            onSwitchAuthAccount = {
                                JointRepository.clearSession(context)
                                setOwnerJointMode(false)
                                authSession = JointRepository.getSavedSession(context)
                            }
                        )
                    }

                    else -> {
                        JointModeRootScreen(
                            session = authSession,
                            motiveHeadings = uiState.motiveHeadings,
                            notificationsEnabled = notificationsEnabled,
                            onToggleNotifications = onToggleNotifications,
                            onBackToPastAppForOwner = if (authSession.isOwner) {
                                { setOwnerJointMode(false) }
                            } else null,
                            onLogout = {
                                JointRepository.clearSession(context)
                                setOwnerJointMode(false)
                                authSession = JointRepository.getSavedSession(context)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}
