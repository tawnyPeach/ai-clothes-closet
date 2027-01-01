package com.aicloset.app

import android.app.Application
import com.aicloset.app.data.worker.MorningWidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClosetApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            runCatching {
                val settings = container.settingsDataStore.getCurrentSettings()
                MorningWidgetScheduler.syncSchedule(this@ClosetApplication, settings)
            }
        }
    }
}
