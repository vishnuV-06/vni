package com.vni.app

import android.app.Application
import com.vni.app.notifications.NotificationHelper
import com.vni.app.ui.joint.JointSyncManager

class VniApplication : Application() {
    companion object {
        lateinit var instance: VniApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        try {
            com.google.firebase.database.FirebaseDatabase.getInstance().setPersistenceEnabled(true)
        } catch (_: Exception) { }
        NotificationHelper.createNotificationChannels(this)
        JointSyncManager.scheduleDaily2300Sync(this)
    }
}
