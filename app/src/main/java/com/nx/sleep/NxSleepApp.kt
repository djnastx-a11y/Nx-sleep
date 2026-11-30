package com.nx.sleep

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.nx.sleep.data.NightRepository
import com.nx.sleep.data.NxDatabase
import com.nx.sleep.settings.SettingsRepository

class NxSleepApp : Application() {
    lateinit var db: NxDatabase; private set
    lateinit var repository: NightRepository; private set
    lateinit var settings: SettingsRepository; private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = NxDatabase.create(this)
        repository = NightRepository(this, db)
        settings = SettingsRepository(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_NIGHT, "Enregistrement nocturne", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Notification permanente pendant la surveillance de la nuit"; setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "Réveil", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Réveil intelligent NX Sleep"; setSound(null, null)
        })
        nm.createNotificationChannel(NotificationChannel(CH_INFO, "Informations", NotificationManager.IMPORTANCE_DEFAULT))
    }

    companion object {
        const val CH_NIGHT = "night"
        const val CH_ALARM = "alarm"
        const val CH_INFO = "info"
        lateinit var instance: NxSleepApp; private set
    }
}
