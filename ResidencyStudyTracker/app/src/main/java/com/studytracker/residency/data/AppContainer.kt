package com.studytracker.residency.data

import android.content.Context
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PlanConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manual dependency container, created once in ResidencyApp.
 *
 * A new installation intentionally starts without a plan. The user creates one through
 * onboarding or imports a backup. Existing Room databases are never replaced on update.
 */
class AppContainer(context: Context, val today: () -> java.time.LocalDate = { java.time.LocalDate.now() }) {
    val appContext: Context = context.applicationContext

    private val database: PlanDatabase = PlanDatabase.create(appContext)
    private val store = RoomPlanRepository(database, appContext)
    val repo: PlanRepository = store

    suspend fun hasPlan(): Boolean = withContext(Dispatchers.IO) { store.hasPlan() }

    suspend fun verifyExistingPlan() = withContext(Dispatchers.IO) { store.verifyReadable() }

    /** Save one private daily recovery snapshot; keep the seven most recent files. */
    suspend fun createDailyBackupIfNeeded() = withContext(Dispatchers.IO) {
        if (!store.hasPlan()) return@withContext
        val directory = File(appContext.filesDir, "automatic-backups")
        if (!directory.exists() && !directory.mkdirs()) return@withContext
        val target = File(directory, "rounds-${today()}.json")
        if (!target.exists()) {
            val temp = File(directory, target.name + ".tmp")
            temp.writeText(store.exportBackupJson(), Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                temp.delete()
                throw IllegalStateException("Could not finalize the automatic backup.")
            }
        }
        directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.sortedByDescending { it.name }?.drop(7)?.forEach { it.delete() }
    }

    /** Restore the newest private daily snapshot, if one exists. */
    suspend fun restoreLatestAutomaticBackup() = withContext(Dispatchers.IO) {
        val directory = File(appContext.filesDir, "automatic-backups")
        val latest = directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.maxByOrNull { it.name }
            ?: throw IllegalStateException("No automatic snapshot is available on this device.")
        store.importBackupJson(latest.readText(Charsets.UTF_8))
    }

    /** Restores a clean, generic empty plan; it contains no bundled personal study data. */
    suspend fun resetToDefaultPlan() = withContext(Dispatchers.IO) {
        val (config, log) = loadDefaultPlan()
        store.replaceEverything(config, log)
    }

    private fun loadDefaultPlan(): Pair<PlanConfig, List<DayLog>> {
        val start = today()
        val exam = start.plusDays(180)
        val rounds = listOf(
            com.studytracker.residency.domain.Round(1, "Round 1", start, exam.minusDays(8)),
            com.studytracker.residency.domain.Round(2, "Rapid review", exam.minusDays(7), exam.minusDays(1))
        )
        val config = com.studytracker.residency.domain.PlanConfig(
            settings = com.studytracker.residency.domain.Settings(
                anchor = start,
                exam = exam,
                paceMode = com.studytracker.residency.domain.PaceMode.UNIFIED
            ),
            groups = com.studytracker.residency.domain.GroupId.entries.map {
                com.studytracker.residency.domain.GroupCfg(it, 0, 100)
            },
            rounds = rounds,
            mockDates = emptyList(),
            segments = emptyList(),
            subjects = emptyList(),
            exams = emptyList(),
            aliases = emptyMap()
        )
        return config to emptyList()
    }
}
