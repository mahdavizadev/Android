package com.studytracker.residency.data

import android.content.Context
import android.util.Log
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.plantext.ParseOutcome
import com.studytracker.residency.plantext.PlanText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Manual dependency container, created once in ResidencyApp.
 *
 * Exposes:
 *  - [repo]: the repository all screens use,
 *  - [today]: the current date (injectable for tests),
 *  - [appContext]: the application context (reminder worker, share/copy actions),
 *  - [resetToDefaultPlan]: re-seeds config AND log from assets/default_plan.txt.
 *
 * On first launch (empty database) the default plan is seeded in the background; until that
 * finishes, `repo.config` simply has not emitted yet.
 */
class AppContainer(
    context: Context,
    val today: () -> LocalDate = { LocalDate.now() }
) {
    val appContext: Context = context.applicationContext

    private val database: PlanDatabase = PlanDatabase.create(appContext)
    private val store = RoomPlanRepository(database)

    val repo: PlanRepository = store

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seedLock = Mutex()

    init {
        scope.launch { seedIfEmpty() }
    }

    /**
     * Replaces the whole config and the whole log with the default plan.
     * Exam ticks and scores are cleared too. Throws only if even the built-in defaults fail to store.
     */
    suspend fun resetToDefaultPlan() {
        seedLock.withLock {
            val (config, log) = loadDefaultPlan()
            store.replaceEverything(config, log)
        }
    }

    private suspend fun seedIfEmpty() {
        seedLock.withLock {
            if (store.hasPlan()) return
            try {
                val (config, log) = loadDefaultPlan()
                store.applyPlan(config, LogMode.REPLACE_ALL, log)
            } catch (e: Exception) {
                Log.e(TAG, "Seeding the default plan failed", e)
            }
        }
    }

    /** assets/default_plan.txt through PlanText.parse; the built-in defaults if that fails. */
    private suspend fun loadDefaultPlan(): Pair<PlanConfig, List<DayLog>> = withContext(Dispatchers.IO) {
        val fallback = DefaultPlan.config()
        val parsed: ParseOutcome? = try {
            val text = appContext.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .removePrefix("\uFEFF")
            PlanText.parse(text, fallback)
        } catch (e: Exception) {
            Log.w(TAG, "Could not use $ASSET_NAME: ${e.message}")
            null
        }
        val config = parsed?.config
        if (parsed != null && config != null && parsed.errors.isEmpty()) {
            config to parsed.log
        } else {
            if (parsed != null) Log.w(TAG, "$ASSET_NAME has errors; using built-in defaults")
            fallback to emptyList()
        }
    }

    private companion object {
        const val TAG = "AppContainer"
        const val ASSET_NAME = "default_plan.txt"
    }
}
