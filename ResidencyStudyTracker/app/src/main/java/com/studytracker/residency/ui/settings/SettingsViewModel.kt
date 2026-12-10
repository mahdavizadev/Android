package com.studytracker.residency.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Integrity
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.PlanSetup
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.domain.ThemePalette
import com.studytracker.residency.domain.moveSubjectWithinGroup
import com.studytracker.residency.work.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil

data class SegmentEditor(val draft: List<Segment>, val integrity: Integrity)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val appContext = container.appContext

    val config: StateFlow<PlanConfig?> =
        repo.config.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private val _draft = MutableStateFlow<List<Segment>?>(null)
    val segmentEditor: StateFlow<SegmentEditor?> = combine(repo.config, _draft) { c, d ->
        d?.let {
            val integrity = try {
                PaceEngine.integrity(c.copy(segments = it))
            } catch (e: Exception) {
                Integrity(false, listOf("The segments could not be checked"), 0, 0)
            }
            SegmentEditor(it, integrity)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun consumeMessage() {
        _message.value = null
    }

    fun postMessage(text: String) {
        _message.value = text
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.message ?: "Something went wrong"
            }
        }
    }

    private suspend fun cfg(): PlanConfig = repo.config.first()

    private fun editSettings(f: (Settings) -> Settings) = act { repo.updateSettings(f(cfg().settings)) }

    private fun editConfig(f: (PlanConfig) -> PlanConfig) = act { repo.updateConfig(f(cfg())) }

    // Plan
    fun setAnchor(d: LocalDate) = editSettings { it.copy(anchor = d) }
    fun setExamDate(d: LocalDate) = editSettings { it.copy(exam = d) }
    fun setHours(h: Double) {
        if (h.isNaN() || h < 0.5 || h > 24.0) _message.value = "Hours per day must be between 0.5 and 24"
        else editSettings { it.copy(hoursPerDay = h) }
    }

    fun setBlockMinutes(m: Int) {
        if (m < 5 || m > 240) _message.value = "Block length must be between 5 and 240 minutes"
        else editSettings { it.copy(blockMinutes = m) }
    }

    fun setTheme(mode: ThemeMode) = editSettings { it.copy(theme = mode) }
    fun setThemePalette(palette: ThemePalette) = editSettings { it.copy(themePalette = palette) }

    fun setPaceRound(id: Int) = editSettings { it.copy(paceRoundId = id) }
    fun setPaceMode(mode: PaceMode) = editSettings { it.copy(paceMode = mode) }

    // Rounds
    fun addRound() = act {
        val c = cfg()
        val id = (c.rounds.maxOfOrNull { it.id } ?: 0) + 1
        val start = c.rounds.maxOfOrNull { it.end }?.plusDays(1) ?: c.settings.anchor
        repo.updateConfig(c.copy(rounds = c.rounds + Round(id, "Round $id", start, start.plusDays(29))))
    }

    fun removeRound(id: Int) = act {
        val c = cfg()
        if (c.rounds.size <= 1) {
            _message.value = "At least one round is needed"
            return@act
        }
        if (c.exams.any { it.roundId == id }) {
            _message.value = "This round still has exams. Move them with a plan text first."
            return@act
        }
        val rest = c.rounds.filter { it.id != id }
        val s = if (c.settings.paceRoundId == id) c.settings.copy(paceRoundId = rest.first().id) else c.settings
        if (s != c.settings) repo.updateSettings(s)
        repo.updateConfig(c.copy(settings = s, rounds = rest))
    }

    fun updateRound(id: Int, name: String, start: LocalDate, end: LocalDate) = act {
        if (name.isBlank()) {
            _message.value = "A round needs a name"
            return@act
        }
        if (end.isBefore(start)) {
            _message.value = "A round cannot end before it starts"
            return@act
        }
        val c = cfg()
        repo.updateConfig(c.copy(rounds = c.rounds.map { if (it.id == id) Round(id, name.trim(), start, end) else it }))
    }

    fun recalculateFutureSchedule() = act {
        val c = cfg()
        val review = c.rounds.lastOrNull {
            it.name.contains("review", ignoreCase = true) ||
                it.name.contains("quick", ignoreCase = true)
        }
        val reviewDays = review?.let {
            java.time.temporal.ChronoUnit.DAYS.between(it.start, it.end).toInt() + 1
        } ?: 0
        val updated = PlanSetup.recalculateFutureRounds(
            existing = c.rounds,
            today = container.today(),
            exam = c.settings.exam,
            rapidReviewDays = reviewDays
        )
        val paceRoundId = if (updated.any { it.id == c.settings.paceRoundId }) {
            c.settings.paceRoundId
        } else {
            updated.first().id
        }
        repo.updateConfig(c.copy(
            settings = c.settings.copy(paceRoundId = paceRoundId),
            rounds = updated
        ))
        _message.value = "Future schedule updated. Completed round dates and all study logs were preserved."
    }

    // Mocks
    fun addMock(d: LocalDate) = editConfig { c ->
        if (d in c.mockDates) c else c.copy(mockDates = (c.mockDates + d).sorted())
    }

    fun setMockExclusion(d: LocalDate, excludedDays: Double) = editConfig { c ->
        val weights = c.mockDayExclusions.toMutableMap()
        weights[d] = if (excludedDays < 0.75) 0.5 else 1.0
        c.copy(mockDayExclusions = weights)
    }

    fun removeMock(d: LocalDate) = editConfig { c ->
        c.copy(mockDates = c.mockDates.filter { it != d }, mockDayExclusions = c.mockDayExclusions - d)
    }

    // Groups
    fun setGroupTotal(g: GroupId, total: Int) {
        if (total < 0) _message.value = "The total cannot be negative"
        else editConfig { c -> c.copy(groups = c.groups.map { if (it.id == g) it.copy(total = total) else it }) }
    }

    fun setBaseline(g: GroupId, pace: Int) {
        if (pace < 1) _message.value = "The baseline pace must be at least 1 page per day"
        else editConfig { c -> c.copy(groups = c.groups.map { if (it.id == g) it.copy(baselinePace = pace) else it }) }
    }

    fun moveGroup(g: GroupId, delta: Int) = act {
        val c = cfg()
        val order = c.settings.groupOrder.toMutableList()
        val i = order.indexOf(g)
        val j = i + delta
        if (i < 0 || j !in order.indices) return@act
        order[i] = order[j].also { order[j] = order[i] }
        repo.updateSettings(c.settings.copy(groupOrder = order))
    }

    fun rebuildSegments() = act {
        val c = cfg()
        val s = c.settings.copy(placeholderSegments = true)
        repo.updateSettings(s)
        val withSettings = c.copy(settings = s)
        repo.updateConfig(withSettings.copy(segments = PaceEngine.buildSegments(withSettings)))
        _draft.value = null
        _message.value = "Segments rebuilt from the baselines"
    }

    /**
     * Rebalances only the remaining Group B/Group C reading days around their shared
     * boundary. This works while Group A or B is current, provided Group C is still
     * ahead. The current day and every earlier assignment remain fixed.
     */
    fun adjustRemainingGroupPace(group: GroupId, targetPagesPerDay: Int) = act {
        if (group != GroupId.B && group != GroupId.C) {
            _message.value = "Only Group B or Group C can be adjusted here."
            return@act
        }
        if (targetPagesPerDay < 1) {
            _message.value = "Enter a pace of at least 1 page per day."
            return@act
        }
        val c = cfg()
        val round = PaceEngine.paceRound(c)
        val range = PaceEngine.roundDayRange(c)
        if (round == null || range == null) {
            _message.value = "Select a valid pace round first."
            return@act
        }
        val todayDate = container.today()
        val today = c.dayOf(todayDate)
        val bSegment = c.segments.firstOrNull { it.group == GroupId.B }
        val cSegment = c.segments.firstOrNull { it.group == GroupId.C }
        if (bSegment == null || cSegment == null ||
            bSegment.toDay != cSegment.fromDay - 1 ||
            today >= cSegment.fromDay ||
            today >= cSegment.toDay ||
            today < range.first || today > range.last
        ) {
            _message.value = "Adjustments are available while Group A or B is current and before Group C starts."
            return@act
        }
        // The settings field initially displays total pages / all scheduled reading days.
        // If the user confirms that exact displayed pace, preserve the existing boundary:
        // recalculating it from only future days would otherwise apply a second adjustment.
        val currentScheduledDays = PaceEngine.readingDays(c, group).size
        val currentScheduledPace = if (currentScheduledDays > 0) {
            (PaceEngine.effectiveGroupTotal(c, group).toDouble() / currentScheduledDays)
                .toInt().coerceAtLeast(1)
        } else 1
        if (targetPagesPerDay == currentScheduledPace) {
            _message.value = "Group ${group.name} is already scheduled at $currentScheduledPace pages/day. No schedule change was needed."
            return@act
        }

        val logs = repo.log.first()
        fun loggedPages(g: GroupId): Int = logs.asSequence()
            .filter { it.date >= round.start && !it.date.isAfter(todayDate) }
            .sumOf { dayLog ->
                dayLog.entries.filter { PaceEngine.groupOfSubject(c, it.subject) == g }
                    .sumOf { it.pages.coerceAtLeast(0) }
            }
        val remainingB = (PaceEngine.effectiveGroupTotal(c, GroupId.B) - loggedPages(GroupId.B)).coerceAtLeast(0)
        val remainingC = (PaceEngine.effectiveGroupTotal(c, GroupId.C) - loggedPages(GroupId.C)).coerceAtLeast(0)
        if (remainingB == 0 || remainingC == 0) {
            _message.value = "Both groups need remaining pages for this adjustment."
            return@act
        }
        val mockDays = c.mockDates.map { c.dayOf(it) }.toSet()
        val futureDays = (maxOf(today + 1, bSegment.fromDay)..cSegment.toDay)
            .filter { it !in mockDays }
        if (futureDays.size < 2) {
            _message.value = "There are not enough future reading days for both groups."
            return@act
        }
        val requiredDays = ceil(
            (if (group == GroupId.B) remainingB else remainingC).toDouble() / targetPagesPerDay
        ).toInt()
        val allocatedDays = requiredDays.coerceIn(1, futureDays.size - 1)
        val newBoundary: Int
        if (group == GroupId.B) {
            newBoundary = futureDays[allocatedDays - 1]
        } else {
            newBoundary = futureDays[futureDays.size - allocatedDays] - 1
        }
        if (newBoundary <= today || newBoundary >= cSegment.toDay) {
            _message.value = "That pace cannot fit while keeping at least one future reading day for each group."
            return@act
        }
        val updatedSegments = c.segments.map { segment ->
            when (segment.group) {
                GroupId.B -> segment.copy(toDay = newBoundary)
                GroupId.C -> segment.copy(fromDay = newBoundary + 1)
                else -> segment
            }
        }
        val updatedSettings = c.settings.copy(placeholderSegments = false)
        repo.updateConfig(c.copy(settings = updatedSettings, segments = updatedSegments))
        val bFutureDays = futureDays.count { it <= newBoundary }
        val cFutureDays = futureDays.size - bFutureDays
        val effectivePace = if (group == GroupId.B) {
            remainingB.toDouble() / bFutureDays.coerceAtLeast(1)
        } else {
            remainingC.toDouble() / cFutureDays.coerceAtLeast(1)
        }
        _message.value = "Updated Group B and C. Group ${group.name} is now scheduled at about ${"%.1f".format(effectivePace)} pages/day; the other group's pace was recalculated automatically. Group A, today's assignment and logs were preserved."
    }

    // Manual segments
    fun startSegmentEdit() = act { _draft.value = cfg().segments }
    fun cancelSegmentEdit() {
        _draft.value = null
    }

    private fun editDraft(f: (List<Segment>) -> List<Segment>) {
        _draft.value = _draft.value?.let(f)
    }

    fun setSegmentGroup(i: Int, g: GroupId) = editDraft { d -> d.mapIndexed { k, s -> if (k == i) s.copy(group = g) else s } }
    fun setSegmentFrom(i: Int, v: Int) = editDraft { d -> d.mapIndexed { k, s -> if (k == i) s.copy(fromDay = v) else s } }
    fun setSegmentTo(i: Int, v: Int) = editDraft { d -> d.mapIndexed { k, s -> if (k == i) s.copy(toDay = v) else s } }
    fun removeSegment(i: Int) = editDraft { d -> d.filterIndexed { k, _ -> k != i } }
    fun addSegment() = editDraft { d ->
        val next = (d.maxOfOrNull { it.toDay } ?: 0) + 1
        d + Segment(GroupId.A, next, next)
    }

    fun saveSegments() = act {
        val d = _draft.value ?: return@act
        if (d.any { it.fromDay < 1 || it.toDay < it.fromDay }) {
            _message.value = "Each segment needs 1 <= from <= to"
            return@act
        }
        val c = cfg()
        val s = c.settings.copy(placeholderSegments = false)
        repo.updateSettings(s)
        repo.updateConfig(c.copy(settings = s, segments = d))
        _draft.value = null
        _message.value = "Segments saved"
    }

    // Subjects
    fun setSubjectPages(name: String, pages: Int?) {
        if (pages != null && pages < 0) {
            _message.value = "Pages cannot be negative"
            return
        }
        editConfig { c -> c.copy(subjects = c.subjects.map { if (it.name == name) it.copy(pages = pages) else it }) }
    }

    fun setSubjectGroup(name: String, group: GroupId) = editConfig { c ->
        c.copy(subjects = c.subjects.map { if (it.name == name) it.copy(group = group) else it })
    }

    /** Move a book earlier/later within its assigned group without changing other groups. */
    fun moveSubject(name: String, delta: Int) = act {
        val c = cfg()
        val reordered = moveSubjectWithinGroup(c.subjects, name, delta)
        if (reordered != c.subjects) repo.updateConfig(c.copy(subjects = reordered))
    }

    fun addSubject(rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) {
            _message.value = "Enter a subject name"
            return
        }
        act {
            val c = cfg()
            if (c.subjects.any { it.name.equals(name, ignoreCase = true) }) {
                _message.value = "That subject already exists"
                return@act
            }
            repo.updateConfig(c.copy(subjects = c.subjects + com.studytracker.residency.domain.Subject(name, GroupId.B, null)))
            _message.value = "Subject added to Group B. You can change its group below."
        }
    }

    /** Commit the complete Groups section as one authoritative config update. */
    fun saveGroups(groups: List<com.studytracker.residency.domain.GroupCfg>, groupOrder: List<GroupId>) = act {
        val current = cfg()
        require(groups.map { it.id }.toSet() == GroupId.entries.toSet()) { "All three groups must be present." }
        require(groupOrder.toSet() == GroupId.entries.toSet()) { "Group order must include A, B and C exactly once." }
        val settings = current.settings.copy(groupOrder = groupOrder, placeholderSegments = true)
        val candidate = current.copy(settings = settings, groups = groups)
        val rebuilt = candidate.copy(segments = PaceEngine.buildSegments(candidate.copy(segments = emptyList())))
        repo.updateConfig(rebuilt)
        _message.value = "Group settings confirmed. The central study schedule has been recalculated."
    }

    /** Commit all book edits together and rebuild automatic group segments from the new memberships. */
    fun saveSubjects(subjects: List<com.studytracker.residency.domain.Subject>) = act {
        val current = cfg()
        require(subjects.map { it.name.lowercase() }.toSet().size == subjects.size) { "Book names must be unique." }
        val candidate = current.copy(settings = current.settings.copy(placeholderSegments = true), subjects = subjects)
        val rebuilt = candidate.copy(segments = PaceEngine.buildSegments(candidate.copy(segments = emptyList())))
        repo.updateConfig(rebuilt)
        _message.value = "Book changes confirmed. Group totals, pace and future schedule now use the updated book list."
    }

    // Reminder
    fun setReminder(t: LocalTime?) = act {
        repo.updateSettings(cfg().settings.copy(reminder = t))
        if (t == null) ReminderScheduler.cancel(appContext) else ReminderScheduler.schedule(appContext, t)
    }

    private suspend fun syncReminder() {
        val t = cfg().settings.reminder
        if (t == null) ReminderScheduler.cancel(appContext) else ReminderScheduler.schedule(appContext, t)
    }

    // Backup
    fun exportBackup(uri: Uri) = act {
        val json = repo.exportBackupJson()
        withContext(Dispatchers.IO) {
            val out = appContext.contentResolver.openOutputStream(uri) ?: throw IOException("Cannot open the file")
            out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }
        _message.value = "Backup saved"
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the file")
                    input.use { String(it.readBytes(), Charsets.UTF_8) }
                }
                repo.importBackupJson(text)
                syncReminder()
                _message.value = "Backup imported"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Import failed: ${e.message ?: "the file is not a valid backup"}"
            }
        }
    }

    fun resetToDefault() = act {
        container.resetToDefaultPlan()
        syncReminder()
        _draft.value = null
        _message.value = "Default plan restored"
    }
}
