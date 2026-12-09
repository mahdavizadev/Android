package com.studytracker.residency.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class StudyPlanSurfaceRefreshWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        StudyPlanSurfaceUpdater.refreshNow(applicationContext)
        Result.success()
    } catch (error: Exception) {
        Result.retry()
    }
}
