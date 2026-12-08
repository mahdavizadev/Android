package com.studytracker.residency.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.BookPageLimits
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.plantext.PlanTextUtil
import com.studytracker.residency.plantext.ReportOutcome
import com.studytracker.residency.plantext.ReportParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

data class EntryDraft(val id: Int, val subject: String = "", val pages: String = "")

data class QuickLogState(
    val date: LocalDate,
    val loaded: Boolean = false,
    val existing: Boolean = false,
    val dayLabel: String = "",
    val dayNumber: Int? = null,
    val catalog: List<String> = emptyList(),
    val entries: List<EntryDraft> = listOf(EntryDraft(0)),
    val sheet: String = "",
    val anki: String = "",
    val mock: Boolean = false,
    val mockN: String = "",
    val mockScore: String = "",
    val note: String = "",
    val tab: Int = 0,
    val reportText: String = "",
    val report: ReportOutcome? = null,
    val showErrors: Boolean = false,
    val message: String? = null,
    val saving: Boolean = false,
    val done: Boolean = false
)

private fun norm(s: String) = PlanTextUtil.normalize(s).trim()

internal fun quickLogErrors(
    s: QuickLogState,
    config: PlanConfig? = null,
    existingLog: List<DayLog> = emptyList()
): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (e in s.entries) {
        val subject = e.subject.trim()
        val pages = norm(e.pages)
        if (subject.isEmpty() && pages.isEmpty()) continue
        if (subject.isEmpty()) out["s${e.id}"] = "Choose a subject"
        if (pages.toIntOrNull()?.let { it >= 0 } != true) out["p${e.id}"] = "Enter whole pages"
    }
    if (config != null) {
        val validRows = s.entries.mapNotNull { entry ->
            val name = entry.subject.trim()
            val pages = norm(entry.pages).toIntOrNull()?.takeIf { it >= 0 }
            if (name.isBlank() || pages == null) null
            else Triple(entry, BookPageLimits.canonicalName(config, name), pages)
        }
        validRows.groupBy { it.second.lowercase() }.values.forEach { rows ->
            val subject = config.subjects.firstOrNull {
                it.name.equals(rows.first().second, ignoreCase = true)
            } ?: return@forEach
            val limit = subject.pages?.coerceAtLeast(0) ?: return@forEach
            val alreadyLogged = BookPageLimits.pagesLogged(config, existingLog, subject.name, s.date)
            val oldDatePages = BookPageLimits.pagesLogged(
                config, existingLog.filter { it.date == s.date }, subject.name
            )
            val remaining = (limit - alreadyLogged).coerceAtLeast(0)
            val draftPages = rows.sumOf { it.third }
            val totalBeforeEdit = alreadyLogged + oldDatePages
            val totalAfterEdit = alreadyLogged + draftPages
            if (totalAfterEdit > limit &&
                (totalBeforeEdit <= limit || totalAfterEdit > totalBeforeEdit)
            ) {
                val error = if (totalBeforeEdit > limit) {
                    "This book is already over its $limit-page limit. Reduce the logged pages before adding more."
                } else {
                    "Only $remaining pages remain for ${subject.name} across all logged days (total: $limit)."
                }
                rows.forEach { (entry, _, _) -> out["p${entry.id}"] = error }
            }
        }
    }
    if (s.mock && norm(s.mockN).toIntOrNull()?.let { it >= 1 } != true) out["mockN"] = "Enter the mock number"
    return out
}

class QuickLogViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val _state = MutableStateFlow(QuickLogState(container.today()))
    val state: StateFlow<QuickLogState> = _state

    private var cfg: PlanConfig? = null
    private var logList: List<DayLog> = emptyList()
    private var loadedDate: LocalDate? = null
    private var nextId = 1
    private var pendingSubject: String? = null
    private var pendingPages: Int? = null

    init {
        viewModelScope.launch {
            combine(repo.config, repo.log) { c, l -> c to l }.collect { (c, l) ->
                cfg = c
                logList = l
                _state.update { it.copy(catalog = c.subjects.map { s -> s.name }.distinct()) }
                if (loadedDate != _state.value.date) applyDate(_state.value.date) else refreshReport()
            }
        }
    }

    fun reset(date: LocalDate, initialSubject: String? = null, initialPages: Int? = null) {
        loadedDate = null
        pendingSubject = initialSubject
        pendingPages = initialPages
        _state.value = QuickLogState(date = date, catalog = cfg?.subjects?.map { it.name }?.distinct() ?: emptyList())
        applyDate(date)
    }

    fun setDate(date: LocalDate) {
        _state.update { it.copy(date = date, loaded = false) }
        applyDate(date)
    }

    fun setToday() = setDate(container.today())
    fun setYesterday() = setDate(container.today().minusDays(1))

    private fun applyDate(d: LocalDate) {
        val c = cfg ?: return
        loadedDate = d
        val ex = logList.firstOrNull { it.date == d }
        _state.update { s ->
            val base = s.copy(
                date = d, loaded = true, dayLabel = Jalali.format(d), dayNumber = c.dayOf(d),
                showErrors = false, message = null
            )
            if (ex != null) {
                val existingEntries = ex.entries.map { EntryDraft(nextId++, it.subject, it.pages.toString()) }
                val prefill = pendingSubject?.let { EntryDraft(nextId++, it, pendingPages?.toString() ?: "") }
                pendingSubject = null
                pendingPages = null
                base.copy(
                    existing = true,
                    entries = (existingEntries + listOfNotNull(prefill)).ifEmpty { listOf(EntryDraft(nextId++)) },
                    sheet = ex.sheet ?: "",
                    anki = ex.anki?.toString() ?: "",
                    mock = ex.mock != null,
                    mockN = ex.mock?.n?.toString() ?: "",
                    mockScore = ex.mock?.score ?: "",
                    note = ex.note
                )
            } else {
                val idx = c.mockDates.sorted().indexOf(d)
                val defaultSubject = pendingSubject ?: if (d == container.today()) plannedFirstSubject(c, d) else null
                val prefill = EntryDraft(nextId++, defaultSubject ?: "", pendingPages?.toString() ?: "")
                pendingSubject = null
                pendingPages = null
                base.copy(
                    existing = false,
                    entries = listOf(prefill),
                    sheet = "", anki = "", mock = idx >= 0,
                    mockN = if (idx >= 0) (idx + 1).toString() else "",
                    mockScore = "", note = ""
                )
            }
        }
        refreshReport()
    }

    /**
     * Uses the same live target and book-order rules as the Today screen.
     * When today's target spans multiple books, the first unfinished book in
     * configured group/book order is selected for quick logging.
     */
    private fun plannedFirstSubject(c: PlanConfig, date: LocalDate): String? {
        val day = c.dayOf(date)
        val range = PaceEngine.roundDayRange(c) ?: return null
        if (day !in range) return null
        val target = PaceEngine.dayTarget(c, logList, day) as? DayTarget.Reading ?: return null
        val order = c.settings.groupOrder
        val activeIndex = order.indexOf(target.group).let { if (it < 0) order.size else it }
        val orderedGroups = order.take(activeIndex + 1)
        val roundLogs = logList.filter { c.dayOf(it.date) in range.first..day }
        var remaining = (target.pages - PaceEngine.pagesOnDay(logList, c, day)).roundToInt().coerceAtLeast(0)
        for (group in orderedGroups) {
            for (book in c.subjects.filter { it.group == group }) {
                if (remaining <= 0) return null
                val total = book.pages ?: return null
                val completed = roundLogs.sumOf { dayLog ->
                    dayLog.entries.sumOf { entry ->
                        val resolved = PaceEngine.resolveSubject(c, entry.subject)
                        if (resolved?.name?.trim()?.equals(book.name.trim(), ignoreCase = true) == true) {
                            entry.pages.coerceAtLeast(0)
                        } else 0
                    }
                }
                val left = (total - completed).coerceAtLeast(0)
                if (left <= 0) continue
                return book.name
            }
        }
        return null
    }

    private fun refreshReport() {
        val c = cfg ?: return
        _state.update { s ->
            if (s.reportText.isBlank()) s.copy(report = null)
            else s.copy(report = ReportParser.parse(s.reportText, c, logList))
        }
    }

    fun setTab(tab: Int) = _state.update { it.copy(tab = tab, message = null) }
    fun setReportText(t: String) {
        _state.update { it.copy(reportText = t, message = null) }
        refreshReport()
    }

    fun setEntrySubject(id: Int, v: String) = updateEntry(id) { it.copy(subject = v) }
    fun setEntryPages(id: Int, v: String) = updateEntry(id) { it.copy(pages = v) }
    private fun updateEntry(id: Int, f: (EntryDraft) -> EntryDraft) =
        _state.update { s -> s.copy(entries = s.entries.map { if (it.id == id) f(it) else it }) }

    fun addEntry() = _state.update { it.copy(entries = it.entries + EntryDraft(nextId++)) }

    fun addSubject(name: String) = _state.update { s ->
        val blank = s.entries.firstOrNull { it.subject.isBlank() && it.pages.isBlank() }
        if (blank != null) s.copy(entries = s.entries.map { if (it.id == blank.id) it.copy(subject = name) else it })
        else s.copy(entries = s.entries + EntryDraft(nextId++, name))
    }

    fun removeEntry(id: Int) = _state.update { s ->
        val rest = s.entries.filter { it.id != id }
        s.copy(entries = rest.ifEmpty { listOf(EntryDraft(nextId++)) })
    }

    fun setSheet(v: String) = _state.update { it.copy(sheet = v) }
    fun setAnki(v: String) = _state.update { it.copy(anki = v) }
    fun setMock(v: Boolean) = _state.update { it.copy(mock = v) }
    fun setMockN(v: String) = _state.update { it.copy(mockN = v) }
    fun setMockScore(v: String) = _state.update { it.copy(mockScore = v) }
    fun setNote(v: String) = _state.update { it.copy(note = v) }

    private fun buildDay(s: QuickLogState, c: PlanConfig): DayLog? {
        val entries = s.entries.filter { it.subject.isNotBlank() }.map {
            val typed = it.subject.trim()
            Entry(PaceEngine.resolveSubject(c, typed)?.name ?: typed, norm(it.pages).toInt())
        }
        val sheet = s.sheet.trim().ifEmpty { null }
        val anki = norm(s.anki).toIntOrNull()
        val mock = if (s.mock) Mock(norm(s.mockN).toInt(), s.mockScore.trim().ifEmpty { null }) else null
        val note = s.note.trim()
        if (entries.isEmpty() && sheet == null && anki == null && mock == null && note.isEmpty()) return null
        return DayLog(s.date, entries, sheet, anki, mock, note)
    }

    fun validationErrors(): Map<String, String> =
        quickLogErrors(_state.value, cfg, logList)

    fun save() {
        val s = _state.value
        val c = cfg ?: return
        if (s.saving) return
        if (quickLogErrors(s, c, logList).isNotEmpty()) {
            _state.update { it.copy(showErrors = true, message = "Fix the highlighted fields.") }
            return
        }
        val day = buildDay(s, c)
        if (day == null) {
            _state.update {
                it.copy(showErrors = true, message = "Nothing to save. Add pages, a sheet, Anki cards, a mock or a note.")
            }
            return
        }
        run { repo.upsertDay(day) }
    }

    fun saveReport() {
        val out = _state.value.report ?: return
        if (out.question != null || out.days.isEmpty() || _state.value.saving) return
        run { repo.upsertDays(out.days) }
    }

    fun delete() {
        val d = _state.value.date
        run { repo.deleteDay(d) }
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(saving = true, message = null) }
            try {
                block()
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, message = "Could not save: ${e.message ?: "unknown error"}") }
            }
        }
    }
}
