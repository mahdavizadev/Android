package com.studytracker.residency

import android.app.Application
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.work.StudyPlanSurfaceScheduler
import com.studytracker.residency.work.StudyPlanSurfaceUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application class. Owns the manual dependency container (no Hilt).
 * Anything that needs the container outside the UI (workers, receivers) can use
 * `(context.applicationContext as ResidencyApp).container`.
 */
class ResidencyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        StudyPlanSurfaceScheduler.ensureScheduled(this)
        StudyPlanSurfaceUpdater.refresh(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { container.createDailyBackupIfNeeded() }
        }
    }
}
