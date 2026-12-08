package com.studytracker.residency.data

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Settings
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

enum class LogMode { KEEP, MERGE_BY_DAY, REPLACE_ALL }

interface PlanRepository {
    val config: Flow<PlanConfig>
    val log: Flow<List<DayLog>>
    suspend fun applyPlan(c: PlanConfig, mode: LogMode, log: List<DayLog>)
    suspend fun updateSettings(s: Settings)
    suspend fun updateConfig(c: PlanConfig)       // rounds, mocks, groups, segments, subjects
    suspend fun upsertDay(d: DayLog)
    suspend fun upsertDays(days: List<DayLog>) // validate and save a multi-day report atomically
    suspend fun deleteDay(date: LocalDate)
    suspend fun setExamDone(id: Int, done: Boolean)
    suspend fun setExamScore(id: Int, score: String?)
    suspend fun exportPlanText(): String
    suspend fun exportBackupJson(): String
    suspend fun importBackupJson(json: String)
}
