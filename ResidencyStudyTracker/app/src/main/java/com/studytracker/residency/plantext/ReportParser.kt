package com.studytracker.residency.plantext

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import java.time.LocalDate
import java.util.Locale

data class ReportOutcome(val days: List<DayLog>, val warnings: List<Msg>, val question: String?)

internal sealed interface LineResult {
    data class Ok(val day: DayLog, val warnings: List<String>) : LineResult
    data class Fail(val reason: String, val question: String) : LineResult
}

internal object DayLineParser {
    private val dayRe = Regex("""^(?:day|\u0631\u0648\u0632)\s*(\d{1,4})\s*(?:\((.*)\))?$""", RegexOption.IGNORE_CASE)
    private val monthDayRe = Regex("""^(\d{1,2})\s+(\p{L}+)(?:\s+(\d{4}))?$""")
    private val mockRe = Regex("""^(?:mock|\u0622\u0632\u0645\u0648\u0646)\s*:?\s*(\d+)?$""", RegexOption.IGNORE_CASE)
    private val scoreRe = Regex("""^score\s*:?\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val entryRe = Regex("""^(.+?)\s*[:=]?\s*(\d+)\s*(?:pages?|pgs?|p|\u0635\u0641\u062D\u0647)?$""", RegexOption.IGNORE_CASE)
    private val keyRe = Regex("""^([A-Za-z ]+?)\s*:\s*(.*)$""")
    private val keyNoColonRe = Regex("""^(sheet review|sheet pass|sheet|anki|note|mock)\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val leadingInt = Regex("""^(\d+)""")

    private val persianMonths = listOf(
        "\u0641\u0631\u0648\u0631\u062F\u06CC\u0646", "\u0627\u0631\u062F\u06CC\u0628\u0647\u0634\u062A",
        "\u062E\u0631\u062F\u0627\u062F", "\u062A\u06CC\u0631", "\u0645\u0631\u062F\u0627\u062F",
        "\u0634\u0647\u0631\u06CC\u0648\u0631", "\u0645\u0647\u0631", "\u0622\u0628\u0627\u0646",
        "\u0622\u0630\u0631", "\u062F\u06CC", "\u0628\u0647\u0645\u0646", "\u0627\u0633\u0641\u0646\u062F"
    )

    private fun fail(reason: String, question: String) = LineResult.Fail(reason, question)

    private fun monthIndex(name: String): Int? {
        for (m in 1..12) if (Jalali.monthName(m).equals(name, ignoreCase = true)) return m
        val p = persianMonths.indexOf(name)
        return if (p >= 0) p + 1 else null
    }

    private class DateRes(val date: LocalDate?, val warning: String?, val question: String?)

    private fun monthDay(d: Int, m: Int, year: Int?, c: PlanConfig, label: String): DateRes {
        val years = if (year != null) listOf(year) else listOf(
            Jalali.toJalali(c.settings.anchor).y, Jalali.toJalali(c.settings.exam).y
        ).distinct()
        val valid = years.filter { d in 1..Jalali.monthLength(it, m) }
        if (valid.isEmpty()) return DateRes(null, null, "'$label' is not a valid date. Which day do you mean?")
        val dates = valid.map { Jalali.toGregorian(com.studytracker.residency.domain.JDate(it, m, d)) }
        val inRange = dates.filter { !it.isBefore(c.settings.anchor) && !it.isAfter(c.settings.exam) }
        return when {
            inRange.size == 1 -> DateRes(inRange[0], null, null)
            inRange.size > 1 -> DateRes(null, null, "'$label' could be two different days. Please add the year or the day number.")
            else -> DateRes(dates[0], "'$label' is outside the plan period", null)
        }
    }

    private fun parseCalendar(h: String, c: PlanConfig): DateRes? {
        PlanTextUtil.parseDate(h)?.let { return DateRes(it, null, null) }
        val m = monthDayRe.matchEntire(h) ?: return null
        val mi = monthIndex(m.groupValues[2]) ?: return null
        val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
        return monthDay(m.groupValues[1].toInt(), mi, y, c, h)
    }

    private fun resolveHeader(header: String, c: PlanConfig): DateRes {
        val h = header.trim()
        val dm = dayRe.matchEntire(h)
        if (dm != null) {
            val n = dm.groupValues[1].toInt()
            if (n < 1) return DateRes(null, null, "Day numbers start at 1. Which day do you mean?")
            val date = c.dateOf(n)
            val paren = dm.groupValues[2].trim()
            if (paren.isNotEmpty()) {
                val p = parseCalendar(paren, c)
                if (p == null) return DateRes(date, "Ignored '($paren)' after Day $n", null)
                if (p.question != null) return p
                if (p.date != date) {
                    return DateRes(
                        null, null,
                        "Day $n is ${Jalali.formatShort(date)}, but the line says $paren. Which one is right?"
                    )
                }
            }
            return DateRes(date, null, null)
        }
        return parseCalendar(h, c)
            ?: DateRes(null, null, "I could not read the day '$h'. Use 'Day 6', '14 Azar' or a date like 1405-09-14.")
    }

    fun parse(line: String, c: PlanConfig): LineResult {
        val t = PlanTextUtil.normalize(line).trim()
        val fields = t.split('|').map { it.trim() }
        val head = fields[0]
        val colon = head.indexOf(':')
        if (colon < 0) {
            return fail("Missing ':' after the day", "Which day is '$head' for? Start the line like 'Day 6: Cardiology 120'.")
        }
        val dr = resolveHeader(head.substring(0, colon), c)
        if (dr.date == null) {
            return fail(dr.question ?: "Unreadable day", dr.question ?: "Which day is this?")
        }
        val date = dr.date
        val label = Jalali.formatShort(date)
        val warnings = mutableListOf<String>()
        dr.warning?.let { warnings += it }

        val entries = mutableListOf<Entry>()
        var mockN: Int? = null
        var mockSeen = false
        var score: String? = null
        var anki: Int? = null
        val sheets = mutableListOf<String>()
        var note = ""

        val rest = head.substring(colon + 1).trim()
        for (raw in rest.split(',')) {
            val item = raw.trim()
            if (item.isEmpty() || item == "-") continue
            val mm = mockRe.matchEntire(item)
            if (mm != null) {
                val g = mm.groupValues[1]
                if (g.isEmpty()) return fail("Mock number missing", "Which mock number was it on $label?")
                mockN = g.toInt(); mockSeen = true
                continue
            }
            val sm = scoreRe.matchEntire(item)
            if (sm != null) {
                score = sm.groupValues[1].trim().takeIf { it != "-" }
                continue
            }
            val em = entryRe.matchEntire(item)
            val pages = em?.groupValues?.get(2)?.toIntOrNull()
            if (em == null || pages == null) {
                return fail("Cannot read '$item'", "How many pages did you read for \"$item\" on $label?")
            }
            val typed = em.groupValues[1].trim()
            val resolved = PaceEngine.resolveSubject(c, typed)
            if (resolved == null) warnings += "Unknown subject '$typed' counted in group B"
            entries += Entry(resolved?.name ?: typed, pages)
        }

        for (f in fields.drop(1)) {
            if (f.isEmpty()) continue
            var key: String
            var v: String
            val km = keyRe.matchEntire(f)
            if (km != null) {
                key = km.groupValues[1]; v = km.groupValues[2].trim()
            } else {
                val nm = keyNoColonRe.matchEntire(f)
                if (nm == null) return fail("Cannot read '$f'", "What does '$f' mean on $label? Use 'sheet: ...', 'anki: n', 'note: ...' or 'mock: n'.")
                key = nm.groupValues[1]; v = nm.groupValues[2].trim()
            }
            key = key.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            when (key) {
                "sheet", "sheet review", "sheet pass" -> if (v.isNotEmpty() && v != "-") sheets += v
                "anki" -> if (v.isNotEmpty() && v != "-") {
                    val n = leadingInt.find(v)?.groupValues?.get(1)?.toIntOrNull()
                        ?: return fail("Anki count is not a number: '$v'", "How many Anki cards on $label? I read '$v'.")
                    anki = n
                }
                "note" -> note = if (v == "-") "" else v
                "score" -> score = v.takeIf { it.isNotEmpty() && it != "-" }
                "mock" -> {
                    val parts = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    for ((i, p) in parts.withIndex()) {
                        if (i == 0 && p.toIntOrNull() != null) {
                            mockN = p.toInt(); mockSeen = true
                        } else {
                            val s2 = scoreRe.matchEntire(p)
                            if (s2 != null) score = s2.groupValues[1].trim().takeIf { it != "-" }
                            else return fail("Cannot read mock '$p'", "Which mock number was it on $label? I read '$v'.")
                        }
                    }
                    if (parts.isEmpty() || !mockSeen) {
                        return fail("Mock number missing", "Which mock number was it on $label?")
                    }
                }
                else -> warnings += "Unknown key '$key' ignored"
            }
        }

        if (score != null && !mockSeen) {
            return fail("A score needs a mock number", "Which mock did the score on $label belong to?")
        }
        val sheet = sheets.joinToString("; ").ifEmpty { null }
        val mock = if (mockSeen) Mock(mockN ?: 0, score) else null
        if (entries.isEmpty() && sheet == null && anki == null && mock == null && note.isEmpty()) {
            return fail("Nothing recorded for $label", "What did you do on $label? The line has no pages, sheet, anki, mock or note.")
        }
        return LineResult.Ok(DayLog(date, entries, sheet, anki, mock, note), warnings)
    }
}

object ReportParser {
    fun parse(text: String, c: PlanConfig, existing: List<DayLog>): ReportOutcome {
        val warnings = mutableListOf<Msg>()
        val lines = text.lines().withIndex()
            .map { (i, l) -> (i + 1) to l.trim() }
            .filter { it.second.isNotEmpty() && !it.second.startsWith("#") }
        if (lines.isEmpty()) {
            return ReportOutcome(
                emptyList(), warnings,
                "Nothing to read. Paste a report like 'Day 6: Cardiology 120 | sheet: yes | anki: 60'."
            )
        }
        val existingDates = existing.map { it.date }.toSet()
        val byDate = LinkedHashMap<LocalDate, DayLog>()
        for ((no, line) in lines) {
            when (val r = DayLineParser.parse(line, c)) {
                is LineResult.Fail -> {
                    val q = if (lines.size > 1) "Line $no: ${r.question}" else r.question
                    return ReportOutcome(emptyList(), warnings, q)
                }
                is LineResult.Ok -> {
                    r.warnings.forEach { warnings += Msg(no, it) }
                    val d = r.day.date
                    if (byDate.containsKey(d)) {
                        warnings += Msg(no, "${Jalali.formatShort(d)} appears twice; the later line wins")
                    } else if (d in existingDates) {
                        warnings += Msg(no, "Replaces the saved entry for ${Jalali.formatShort(d)}")
                    }
                    byDate[d] = r.day
                }
            }
        }
        return ReportOutcome(byDate.values.sortedBy { it.date }, warnings, null)
    }
}
