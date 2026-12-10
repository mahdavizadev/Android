package com.studytracker.residency.data

import android.content.Context
import com.studytracker.residency.work.StudyPlanSurfaceUpdater
import androidx.room.withTransaction
import com.studytracker.residency.domain.BookPageLimits
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.plantext.PlanText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Room-backed repository.
 *
 * Consistency: every write runs in one transaction and bumps a revision row at the end
 * (REV_CONFIG and/or REV_LOG). The public flows observe only the revision row and then read all
 * tables inside one read transaction, so collectors never see a half-written config.
 *
 * Segments: only manual overrides are stored. When nothing is stored, the effective segments are
 * rebuilt with PaceEngine.buildSegments on every read, so they follow every config change.
 */
class RoomPlanRepository(private val db: PlanDatabase, private val appContext: Context? = null) : PlanRepository {

    private val dao: PlanDao = db.dao()

    override val config: Flow<PlanConfig> = dao.observeRevision(REV_CONFIG)
        .distinctUntilChanged()
        .map { readConfig() }
        .filterNotNull()
        .distinctUntilChanged()

    override val log: Flow<List<DayLog>> = dao.observeRevision(REV_LOG)
        .distinctUntilChanged()
        .map { readLog() }
        .distinctUntilChanged()

    /** True once a plan has been stored (used for first-launch seeding). */
    suspend fun hasPlan(): Boolean = dao.getSettings() != null

    /** Validate persisted config and log before the UI chooses onboarding. */
    suspend fun verifyReadable() = db.withTransaction {
        if (loadConfig() == null) throw IllegalStateException("The saved plan is incomplete or unreadable.")
        loadLog()
    }

    // ---- PlanRepository --------------------------------------------------

    override suspend fun applyPlan(c: PlanConfig, mode: LogMode, log: List<DayLog>) {
        write(touchConfig = true, touchLog = mode != LogMode.KEEP) {
            val previousConfig = loadConfig()
            val previousLog = loadLog()
            val nextLog = when (mode) {
                LogMode.KEEP -> previousLog
                LogMode.MERGE_BY_DAY -> mergeByDate(previousLog, log)
                LogMode.REPLACE_ALL -> mergeByDate(emptyList(), log)
            }
            BookPageLimits.requireNoNewViolations(previousConfig, previousLog, c, nextLog)
            val previousExams = dao.getExams().associateBy { it.id }
            val merged = c.copy(
                mockDayExclusions = c.mockDates.associateWith { date ->
                    c.mockDayExclusions[date] ?: previousConfig?.mockDayExclusions?.get(date) ?: 1.0
                },
                exams = c.exams.map { e ->
                    val old = previousExams[e.id]
                    if (old == null) e else e.copy(done = old.done, score = old.score)
                }
            )
            replaceConfigRows(merged.toRows(segmentsToStore(merged, null)))
            when (mode) {
                LogMode.KEEP -> Unit
                LogMode.MERGE_BY_DAY -> mergeLogDays(log)
                LogMode.REPLACE_ALL -> replaceLogRows(log.toLogRows())
            }
        }
    }

    override suspend fun updateSettings(s: Settings) {
        write(touchConfig = true, touchLog = false) {
            dao.putSettings(s.toEntity())
        }
    }

    override suspend fun updateConfig(c: PlanConfig) {
        write(touchConfig = true, touchLog = false) {
            val previous = loadConfig()
            val currentLog = loadLog()
            BookPageLimits.requireNoNewViolations(previous, currentLog, c, currentLog)
            replaceConfigRows(c.toRows(segmentsToStore(c, previous)))
        }
    }

    override suspend fun upsertDay(d: DayLog) = upsertDays(listOf(d))

    /** Validates the complete result and writes every report date in one transaction. */
    override suspend fun upsertDays(days: List<DayLog>) {
        if (days.isEmpty()) return
        write(touchConfig = false, touchLog = true) {
            val currentConfig = loadConfig()
                ?: throw IllegalStateException("No study plan is loaded.")
            val currentLog = loadLog()
            val nextLog = mergeByDate(currentLog, days)
            BookPageLimits.requireNoNewViolations(currentConfig, currentLog, currentConfig, nextLog)
            mergeLogDays(days)
        }
    }

    override suspend fun deleteDay(date: LocalDate) {
        write(touchConfig = false, touchLog = true) {
            val iso = date.toString()
            dao.deleteLogEntries(iso)
            dao.deleteLogDay(iso)
        }
    }

    override suspend fun setExamDone(id: Int, done: Boolean) {
        write(touchConfig = true, touchLog = false) {
            dao.setExamDone(id, done)
        }
    }

    override suspend fun setExamScore(id: Int, score: String?) {
        val clean = score?.trim()?.ifEmpty { null }
        write(touchConfig = true, touchLog = false) {
            dao.setExamScore(id, clean)
        }
    }

    override suspend fun exportPlanText(): String {
        val (c, l) = snapshot()
        return PlanText.write(c, l)
    }

    override suspend fun exportBackupJson(): String {
        val (c, l) = snapshot()
        return BackupCodec.encode(c, l, segmentsToStore(c, null))
    }

    override suspend fun importBackupJson(json: String) {
        // decode() validates everything and throws BackupException before the database is touched.
        val decoded = BackupCodec.decode(json)
        replaceEverything(decoded.config, decoded.log)
    }

    /**
     * Replaces config and log exactly as given, with no merging of exam ticks/scores.
     * Used by backup import and by "reset to default plan".
     */
    suspend fun replaceEverything(c: PlanConfig, log: List<DayLog>) {
        write(touchConfig = true, touchLog = true) {
            val previousConfig = loadConfig()
            val previousLog = loadLog()
            val nextLog = mergeByDate(emptyList(), log)
            BookPageLimits.requireNoNewViolations(previousConfig, previousLog, c, nextLog)
            replaceConfigRows(c.toRows(segmentsToStore(c, null)))
            replaceLogRows(log.toLogRows())
        }
    }

    // ---- reading ---------------------------------------------------------

    private suspend fun readConfig(): PlanConfig? = db.withTransaction { loadConfig() }

    private suspend fun readLog(): List<DayLog> = db.withTransaction { loadLog() }

    private suspend fun snapshot(): Pair<PlanConfig, List<DayLog>> {
        val pair = db.withTransaction { loadConfig() to loadLog() }
        val c = pair.first ?: throw IllegalStateException("No plan is loaded yet.")
        return c to pair.second
    }

    private suspend fun loadConfig(): PlanConfig? {
        val settings = dao.getSettings() ?: return null
        val rows = ConfigRows(
            settings = settings,
            groups = dao.getGroups(),
            rounds = dao.getRounds(),
            mocks = dao.getMocks(),
            segments = dao.getSegments(),
            subjects = dao.getSubjects(),
            aliases = dao.getAliases(),
            exams = dao.getExams()
        )
        val c = rows.toConfig()
        return if (c.segments.isEmpty()) c.copy(segments = autoSegments(c)) else c
    }

    private suspend fun loadLog(): List<DayLog> =
        logFromRows(dao.getLogDays(), dao.getLogEntries())

    // ---- writing ---------------------------------------------------------

    private suspend fun <T> write(touchConfig: Boolean, touchLog: Boolean, block: suspend () -> T): T {
        val result = db.withTransaction {
            val value = block()
            if (touchConfig) bump(REV_CONFIG)
            if (touchLog) bump(REV_LOG)
            value
        }
        // Refresh external surfaces only after the Room transaction has committed.
        appContext?.let { StudyPlanSurfaceUpdater.refresh(it) }
        return result
    }

    private suspend fun bump(id: Int) {
        val next = (dao.getRevision(id)?.stamp ?: 0L) + 1L
        dao.putRevision(RevisionEntity(id, next))
    }

    private suspend fun replaceConfigRows(rows: ConfigRows) {
        dao.clearGroups()
        dao.clearRounds()
        dao.clearMocks()
        dao.clearSegments()
        dao.clearSubjects()
        dao.clearAliases()
        dao.clearExams()
        dao.putSettings(rows.settings)
        dao.putGroups(rows.groups)
        dao.putRounds(rows.rounds)
        dao.putMocks(rows.mocks)
        dao.putSegments(rows.segments)
        dao.putSubjects(rows.subjects)
        dao.putAliases(rows.aliases)
        dao.putExams(rows.exams)
    }

    private suspend fun replaceLogRows(rows: LogRows) {
        dao.clearLogEntries()
        dao.clearLogDays()
        dao.putLogDays(rows.days)
        dao.putLogEntries(rows.entries)
    }

    /** Later entries for a date replace earlier ones, matching the database's date key. */
    private fun mergeByDate(existing: List<DayLog>, updates: List<DayLog>): List<DayLog> {
        val byDate = LinkedHashMap<LocalDate, DayLog>()
        (existing + updates).forEach { byDate[it.date] = it }
        return byDate.values.sortedBy { it.date }
    }

    /** Replaces only the dates present in [days]; other dates stay untouched. */
    private suspend fun mergeLogDays(days: List<DayLog>) {
        for (d in days) {
            val iso = d.date.toString()
            dao.deleteLogEntries(iso)
            dao.deleteLogDay(iso)
        }
        val rows = days.toLogRows()
        dao.putLogDays(rows.days)
        dao.putLogEntries(rows.entries)
    }

    companion object {
        const val REV_CONFIG = 1
        const val REV_LOG = 2

        private fun autoSegments(c: PlanConfig): List<Segment> =
            try {
                PaceEngine.buildSegments(c.copy(segments = emptyList()))
            } catch (e: RuntimeException) {
                emptyList()
            }

        /**
         * Decides what goes into the segments table. Segments that equal the auto-built ones
         * (for the new config, or for the previous config when the caller just carried them over
         * unchanged) are not stored, so they keep following the config.
         */
        internal fun segmentsToStore(c: PlanConfig, previous: PlanConfig?): List<Segment> {
            if (c.segments.isEmpty()) return emptyList()
            if (c.segments == autoSegments(c)) return emptyList()
            if (previous != null && c.segments == autoSegments(previous)) return emptyList()
            return c.segments
        }
    }
}
