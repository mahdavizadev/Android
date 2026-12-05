package com.studytracker.residency.plantext

import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.JDate
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.Subject
import com.studytracker.residency.domain.ThemeMode
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Msg(val line: Int?, val text: String)

data class ParseOutcome(
    val config: PlanConfig?,
    val log: List<DayLog>,
    val changes: List<String>,
    val warnings: List<Msg>,
    val errors: List<Msg>
)

internal object PlanTextUtil {
    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when (ch) {
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    '\u060C' -> ','
                    '\u066B' -> '.'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private val dateRe = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")

    fun parseDate(raw: String): LocalDate? {
        val m = dateRe.matchEntire(normalize(raw).trim()) ?: return null
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val d = m.groupValues[3].toInt()
        if (mo !in 1..12 || d < 1) return null
        return if (y < 1700) {
            if (d > Jalali.monthLength(y, mo)) null else Jalali.toGregorian(JDate(y, mo, d))
        } else {
            try {
                LocalDate.of(y, mo, d)
            } catch (e: DateTimeException) {
                null
            }
        }
    }

    fun iso(d: LocalDate): String {
        val j = Jalali.toJalali(d)
        return String.format(Locale.ROOT, "%04d-%02d-%02d", j.y, j.m, j.d)
    }

    fun clean(s: String): String =
        s.replace('|', '/').replace('\r', ' ').replace('\n', ' ').trim()

    fun parseGroup(s: String): GroupId? =
        GroupId.entries.firstOrNull { it.name.equals(s.trim(), ignoreCase = true) }
}

object PlanText {
    private class Line(val no: Int, val text: String)

    private val sectionRe = Regex("""^\[\s*([^\]]*?)\s*\]$""")
    private val headerRe = Regex("""^PLAN\s+v1$""", RegexOption.IGNORE_CASE)
    private val timeRe = Regex("""^(\d{1,2}):(\d{2})$""")
    private val known = setOf(
        "SETTINGS", "ROUNDS", "GROUPS", "SUBJECTS", "MOCKS", "EXAMS", "LOG", "SEGMENTS", "ALIASES"
    )

    private fun split(t: String): List<String> = t.split('|').map { it.trim() }

    fun parse(text: String, current: PlanConfig): ParseOutcome {
        val errors = mutableListOf<Msg>()
        val warnings = mutableListOf<Msg>()
        val lines = PlanTextUtil.normalize(text.removePrefix("\uFEFF")).lines()

        var headerSeen = false
        var skipping = false
        var active: MutableList<Line>? = null
        val sections = LinkedHashMap<String, MutableList<Line>>()
        for ((i, raw) in lines.withIndex()) {
            val t = raw.trim()
            if (t.isEmpty() || t.startsWith("#")) continue
            val no = i + 1
            if (!headerSeen) {
                headerSeen = true
                if (!headerRe.matches(t)) {
                    errors += Msg(no, "The first line must be 'PLAN v1'")
                    return ParseOutcome(null, emptyList(), emptyList(), warnings, errors)
                }
                continue
            }
            val sm = sectionRe.matchEntire(t)
            if (sm != null) {
                val name = sm.groupValues[1].uppercase(Locale.ROOT)
                if (name in known) {
                    active = sections.getOrPut(name) { mutableListOf() }
                    skipping = false
                } else {
                    errors += Msg(no, "Unknown section [${sm.groupValues[1]}]")
                    active = null
                    skipping = true
                }
                continue
            }
            if (skipping) continue
            val a = active
            if (a == null) {
                errors += Msg(no, "This line is outside any [SECTION]")
                continue
            }
            a += Line(no, t)
        }
        if (!headerSeen) {
            errors += Msg(null, "The text is empty; it must start with 'PLAN v1'")
            return ParseOutcome(null, emptyList(), emptyList(), warnings, errors)
        }

        fun date(v: String, no: Int): LocalDate? =
            PlanTextUtil.parseDate(v) ?: run {
                errors += Msg(no, "Bad date '$v'")
                null
            }

        fun int(v: String, no: Int, what: String): Int? =
            v.trim().toIntOrNull()?.takeIf { it >= 0 } ?: run {
                errors += Msg(no, "Not a valid number for $what: '$v'")
                null
            }

        // SETTINGS
        var s = current.settings
        for (l in sections["SETTINGS"].orEmpty()) {
            val idx = l.text.indexOf(':')
            if (idx < 0) {
                errors += Msg(l.no, "Expected 'key: value'")
                continue
            }
            val key = l.text.substring(0, idx).trim().lowercase(Locale.ROOT).replace(' ', '_')
            val v = l.text.substring(idx + 1).trim()
            when (key) {
                "start" -> date(v, l.no)?.let { s = s.copy(anchor = it) }
                "exam" -> date(v, l.no)?.let { s = s.copy(exam = it) }
                "hours_per_day" -> {
                    val x = v.replace(',', '.').toDoubleOrNull()
                    if (x == null || x.isNaN() || x.isInfinite() || x <= 0.0) {
                        errors += Msg(l.no, "Not a valid number for hours_per_day: '$v'")
                    } else s = s.copy(hoursPerDay = x)
                }
                "block_minutes" -> {
                    val x = v.toIntOrNull()
                    if (x == null || x <= 0) {
                        errors += Msg(l.no, "Not a valid number for block_minutes: '$v'")
                    } else s = s.copy(blockMinutes = x)
                }
                "group_order" -> {
                    val ids = v.split(',').mapNotNull { PlanTextUtil.parseGroup(it) }
                    if (ids.size == 3 && ids.distinct().size == 3 && v.split(',').size == 3) {
                        s = s.copy(groupOrder = ids)
                    } else errors += Msg(l.no, "group_order must list A, B and C once each")
                }
                "pace_mode" -> {
                    val mode = PaceMode.entries.firstOrNull { it.name.equals(v, ignoreCase = true) }
                    if (mode == null) errors += Msg(l.no, "pace_mode must be unified or groups")
                    else s = s.copy(paceMode = mode)
                }
                "placeholder_segments" -> when (v.lowercase(Locale.ROOT)) {
                    "yes", "true", "1" -> s = s.copy(placeholderSegments = true)
                    "no", "false", "0" -> s = s.copy(placeholderSegments = false)
                    else -> errors += Msg(l.no, "placeholder_segments must be yes or no")
                }
                "reminder" -> {
                    if (v == "-" || v.isEmpty()) {
                        s = s.copy(reminder = null)
                    } else {
                        val tm = timeRe.matchEntire(v)
                        val h = tm?.groupValues?.get(1)?.toInt()
                        val mi = tm?.groupValues?.get(2)?.toInt()
                        if (h == null || mi == null || h !in 0..23 || mi !in 0..59) {
                            errors += Msg(l.no, "Bad reminder time '$v' (use HH:mm or -)")
                        } else s = s.copy(reminder = LocalTime.of(h, mi))
                    }
                }
                "theme" -> {
                    val th = ThemeMode.entries.firstOrNull { it.name.equals(v, ignoreCase = true) }
                    if (th == null) errors += Msg(l.no, "theme must be system, light or dark")
                    else s = s.copy(theme = th)
                }
                else -> warnings += Msg(l.no, "Unknown key '$key' ignored")
            }
        }

        // ROUNDS
        var rounds = current.rounds
        var paceId = s.paceRoundId
        sections["ROUNDS"]?.let { ls ->
            val list = mutableListOf<Round>()
            var pace: Int? = null
            for (l in ls) {
                val f = split(l.text)
                if (f.size < 4) {
                    errors += Msg(l.no, "Round line needs: id | name | start | end [| pace]")
                    continue
                }
                val id = int(f[0], l.no, "round id")
                val st = date(f[2], l.no)
                val en = date(f[3], l.no)
                if (id == null || st == null || en == null) continue
                if (en.isBefore(st)) {
                    errors += Msg(l.no, "Round ends before it starts")
                    continue
                }
                if (list.any { it.id == id }) {
                    errors += Msg(l.no, "Duplicate round id $id")
                    continue
                }
                list += Round(id, f[1], st, en)
                if (f.size > 4 && f[4].equals("pace", ignoreCase = true) && pace == null) pace = id
            }
            rounds = list
            if (list.isEmpty()) warnings += Msg(null, "The [ROUNDS] section has no rounds")
            else paceId = pace ?: list.first().id
        }
        s = s.copy(paceRoundId = paceId)

        // GROUPS
        val gm = current.groups.associateBy { it.id }.toMutableMap()
        for (l in sections["GROUPS"].orEmpty()) {
            val f = split(l.text)
            if (f.size < 3) {
                errors += Msg(l.no, "Group line needs: A | total | baseline")
                continue
            }
            val g = PlanTextUtil.parseGroup(f[0])
            if (g == null) {
                errors += Msg(l.no, "Unknown group '${f[0]}'")
                continue
            }
            val total = int(f[1], l.no, "group total")
            val base = int(f[2], l.no, "baseline pace")
            if (total != null && base != null) gm[g] = GroupCfg(g, total, base)
        }
        val groups = GroupId.entries.mapNotNull { gm[it] }

        // SUBJECTS
        var subjects = current.subjects
        sections["SUBJECTS"]?.let { ls ->
            val list = mutableListOf<Subject>()
            for (l in ls) {
                val f = split(l.text)
                if (f.size < 3) {
                    errors += Msg(l.no, "Subject line needs: name | group | pages-or-dash")
                    continue
                }
                val g = PlanTextUtil.parseGroup(f[1])
                if (g == null || f[0].isEmpty()) {
                    errors += Msg(l.no, "Bad subject line (name or group '${f[1]}')")
                    continue
                }
                if (f[2] == "-") {
                    list += Subject(f[0], g, null)
                } else {
                    val p = int(f[2], l.no, "subject pages") ?: continue
                    list += Subject(f[0], g, p)
                }
            }
            subjects = list
        }

        // MOCKS
        var mocks = current.mockDates
        sections["MOCKS"]?.let { ls ->
            val set = sortedSetOf<LocalDate>()
            for (l in ls) {
                for (tok in l.text.split(',')) {
                    val tk = tok.trim()
                    if (tk.isEmpty() || tk == "-") continue
                    date(tk, l.no)?.let { set += it }
                }
            }
            mocks = set.toList()
        }

        // EXAMS
        var exams = current.exams
        sections["EXAMS"]?.let { ls ->
            val prev = current.exams.associateBy { it.id }
            val list = mutableListOf<Exam>()
            for (l in ls) {
                val f = split(l.text)
                if (f.size < 6) {
                    errors += Msg(l.no, "Exam line needs: id | round | date | institute | subjects | questions | note")
                    continue
                }
                val id = int(f[0], l.no, "exam id")
                val rid = int(f[1], l.no, "exam round")
                val dt = date(f[2], l.no)
                val inst = when (f[3].lowercase(Locale.ROOT)) {
                    "kamran" -> Institute.KAMRAN
                    "medmoshaver" -> Institute.MEDMOSHAVER
                    else -> null
                }
                if (inst == null) errors += Msg(l.no, "Institute must be Kamran or Medmoshaver, not '${f[3]}'")
                val q = if (f[5] == "-") 0 else int(f[5], l.no, "question count")
                if (id == null || rid == null || dt == null || inst == null || q == null) continue
                if (list.any { it.id == id }) {
                    errors += Msg(l.no, "Duplicate exam id $id")
                    continue
                }
                if (rounds.none { it.id == rid }) {
                    errors += Msg(l.no, "Exam refers to unknown round $rid")
                    continue
                }
                if (rounds.none { !dt.isBefore(it.start) && !dt.isAfter(it.end) }) {
                    errors += Msg(l.no, "Exam date ${Jalali.format(dt)} is outside every round")
                    continue
                }
                val note = f.drop(6).joinToString(" | ").let { if (it == "-") "" else it }
                val old = prev[id]
                list += Exam(
                    id, rid, dt, inst, if (f[4] == "-") "" else f[4], q, note,
                    old?.done ?: false, old?.score
                )
            }
            exams = list
        }

        // SEGMENTS
        var manualSegments: List<Segment>? = null
        sections["SEGMENTS"]?.let { ls ->
            val list = mutableListOf<Segment>()
            fun dayRef(v: String, no: Int): Int? {
                if (v.contains('-') || v.contains('/')) {
                    val d = date(v, no) ?: return null
                    return ChronoUnit.DAYS.between(s.anchor, d).toInt() + 1
                }
                return int(v, no, "segment day")
            }
            for (l in ls) {
                val f = split(l.text)
                if (f.size < 3) {
                    errors += Msg(l.no, "Segment line needs: A | fromDay | toDay")
                    continue
                }
                val g = PlanTextUtil.parseGroup(f[0])
                if (g == null) {
                    errors += Msg(l.no, "Unknown group '${f[0]}'")
                    continue
                }
                val a = dayRef(f[1], l.no)
                val b = dayRef(f[2], l.no)
                if (a == null || b == null) continue
                if (a < 1 || b < a) {
                    errors += Msg(l.no, "Segment days must satisfy 1 <= from <= to")
                    continue
                }
                list += Segment(g, a, b)
            }
            manualSegments = list
        }

        // ALIASES
        var aliases = current.aliases
        sections["ALIASES"]?.let { ls ->
            val map = LinkedHashMap<String, String>()
            for (l in ls) {
                val f = split(l.text)
                if (f.size < 2 || f[0].isEmpty() || f[1].isEmpty()) {
                    errors += Msg(l.no, "Alias line needs: alias | Canonical")
                    continue
                }
                if (subjects.none { it.name.equals(f[1], ignoreCase = true) }) {
                    warnings += Msg(l.no, "Alias target '${f[1]}' is not in the subject list")
                }
                map[f[0].lowercase(Locale.ROOT)] = f[1]
            }
            aliases = map
        }

        for (g in groups) {
            val own = subjects.filter { it.group == g.id }
            if (own.isNotEmpty() && own.all { it.pages != null }) {
                val sum = own.sumOf { it.pages ?: 0 }
                if (sum != g.total) {
                    warnings += Msg(null, "Group ${g.id.name} total ${g.total} differs from the sum of subject pages $sum")
                }
            }
        }

        val base = PlanConfig(s, groups, rounds, mocks, emptyList(), subjects, exams, aliases)
        val segments = manualSegments ?: PaceEngine.buildSegments(base)
        val cfg = base.copy(segments = segments)

        // LOG
        val logMap = LinkedHashMap<LocalDate, DayLog>()
        for (l in sections["LOG"].orEmpty()) {
            when (val r = DayLineParser.parse(l.text, cfg)) {
                is LineResult.Fail -> errors += Msg(l.no, r.reason)
                is LineResult.Ok -> {
                    r.warnings.forEach { warnings += Msg(l.no, it) }
                    if (logMap.containsKey(r.day.date)) {
                        warnings += Msg(l.no, "Day ${Jalali.formatShort(r.day.date)} appears twice; the later line wins")
                    }
                    logMap[r.day.date] = r.day
                }
            }
        }
        val log = logMap.values.sortedBy { it.date }

        if (s.exam.isBefore(s.anchor)) warnings += Msg(null, "The exam date is before Day 1")
        PaceEngine.paceRound(cfg)?.let {
            if (it.start != s.anchor) {
                warnings += Msg(
                    null,
                    "Pace round '${it.name}' starts ${Jalali.format(it.start)} but Day 1 is ${Jalali.format(s.anchor)}"
                )
            }
        }
        val integ = PaceEngine.integrity(cfg)
        if (!integ.ok) integ.messages.forEach { warnings += Msg(null, it) }

        if (errors.isNotEmpty()) {
            return ParseOutcome(null, emptyList(), emptyList(), warnings, errors)
        }
        return ParseOutcome(cfg, log, describe(current, cfg), warnings, errors)
    }

    private fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

    private fun describe(a: PlanConfig, b: PlanConfig): List<String> {
        val ch = mutableListOf<String>()
        fun <T> diff(label: String, x: T, y: T, f: (T) -> String) {
            if (x != y) ch += "$label: ${f(x)} -> ${f(y)}"
        }
        diff("Day 1", a.settings.anchor, b.settings.anchor) { Jalali.format(it) }
        diff("Exam date", a.settings.exam, b.settings.exam) { Jalali.format(it) }
        diff("Hours per day", a.settings.hoursPerDay, b.settings.hoursPerDay) { it.toString() }
        diff("Block minutes", a.settings.blockMinutes, b.settings.blockMinutes) { it.toString() }
        diff("Group order", a.settings.groupOrder, b.settings.groupOrder) { l -> l.joinToString(",") { it.name } }
        diff("Placeholder segments", a.settings.placeholderSegments, b.settings.placeholderSegments) { if (it) "yes" else "no" }
        diff("Pace round", a.settings.paceRoundId, b.settings.paceRoundId) { it.toString() }
        diff("Pace mode", a.settings.paceMode, b.settings.paceMode) { it.name.lowercase(Locale.ROOT) }
        diff("Reminder", a.settings.reminder, b.settings.reminder) { it?.toString() ?: "off" }
        diff("Theme", a.settings.theme, b.settings.theme) { it.name.lowercase(Locale.ROOT) }
        for (g in GroupId.entries) {
            val x = a.groups.firstOrNull { it.id == g }
            val y = b.groups.firstOrNull { it.id == g }
            if (x != y) {
                ch += "Group ${g.name}: ${x?.let { "${it.total} pages, ${it.baselinePace}/day" } ?: "none"} -> " +
                    (y?.let { "${it.total} pages, ${it.baselinePace}/day" } ?: "none")
            }
        }
        if (a.rounds != b.rounds) ch += plural(b.rounds.size, "round", "rounds")
        if (a.mockDates != b.mockDates) ch += plural(b.mockDates.size, "mock day", "mock days")
        if (a.subjects != b.subjects) ch += plural(b.subjects.size, "subject", "subjects")
        if (a.exams != b.exams) ch += plural(b.exams.size, "exam", "exams")
        if (a.segments != b.segments) {
            ch += "Segments: " + b.segments.joinToString(", ") { "${it.group.name} ${it.fromDay}-${it.toDay}" }
        }
        if (a.aliases != b.aliases) ch += plural(b.aliases.size, "alias", "aliases")
        return ch
    }

    fun write(c: PlanConfig, log: List<DayLog>): String {
        val u = PlanTextUtil
        val sb = StringBuilder()
        sb.append("PLAN v1\n")
        val s = c.settings
        sb.append("[SETTINGS]\n")
        sb.append("start: ").append(u.iso(s.anchor)).append('\n')
        sb.append("exam: ").append(u.iso(s.exam)).append('\n')
        val h = s.hoursPerDay
        sb.append("hours_per_day: ").append(if (h == Math.floor(h)) h.toInt().toString() else h.toString()).append('\n')
        sb.append("block_minutes: ").append(s.blockMinutes).append('\n')
        sb.append("group_order: ").append(s.groupOrder.joinToString(",") { it.name }).append('\n')
        sb.append("placeholder_segments: ").append(if (s.placeholderSegments) "yes" else "no").append('\n')
        sb.append("pace_mode: ").append(s.paceMode.name.lowercase(Locale.ROOT)).append('\n')
        sb.append("reminder: ").append(s.reminder?.let { String.format(Locale.ROOT, "%02d:%02d", it.hour, it.minute) } ?: "-").append('\n')
        sb.append("theme: ").append(s.theme.name.lowercase(Locale.ROOT)).append('\n')

        sb.append("[ROUNDS]\n")
        for (r in c.rounds) {
            sb.append(r.id).append(" | ").append(u.clean(r.name)).append(" | ")
                .append(u.iso(r.start)).append(" | ").append(u.iso(r.end))
            if (r.id == s.paceRoundId) sb.append(" | pace")
            sb.append('\n')
        }

        sb.append("[GROUPS]\n")
        for (g in c.groups.sortedBy { it.id.ordinal }) {
            sb.append(g.id.name).append(" | ").append(g.total).append(" | ").append(g.baselinePace).append('\n')
        }

        sb.append("[SUBJECTS]\n")
        for (sub in c.subjects) {
            sb.append(u.clean(sub.name)).append(" | ").append(sub.group.name).append(" | ")
                .append(sub.pages?.toString() ?: "-").append('\n')
        }

        sb.append("[MOCKS]\n")
        sb.append(if (c.mockDates.isEmpty()) "-" else c.mockDates.sorted().joinToString(", ") { u.iso(it) }).append('\n')

        sb.append("[EXAMS]\n")
        for (e in c.exams) {
            sb.append(e.id).append(" | ").append(e.roundId).append(" | ").append(u.iso(e.date)).append(" | ")
                .append(if (e.institute == Institute.KAMRAN) "Kamran" else "Medmoshaver").append(" | ")
                .append(u.clean(e.subjects).ifEmpty { "-" }).append(" | ")
                .append(e.questions).append(" | ")
                .append(u.clean(e.note).ifEmpty { "-" }).append('\n')
        }

        if (!s.placeholderSegments) {
            sb.append("[SEGMENTS]\n")
            for (seg in c.segments) {
                sb.append(seg.group.name).append(" | ").append(seg.fromDay).append(" | ").append(seg.toDay).append('\n')
            }
        }

        if (c.aliases.isNotEmpty()) {
            sb.append("[ALIASES]\n")
            for ((k, v) in c.aliases.toSortedMap()) {
                sb.append(u.clean(k)).append(" | ").append(u.clean(v)).append('\n')
            }
        }

        sb.append("[LOG]\n")
        for (d in log.sortedBy { it.date }) sb.append(logLine(c, d)).append('\n')
        return sb.toString()
    }

    private fun logLine(c: PlanConfig, d: DayLog): String {
        val u = PlanTextUtil
        val day = c.dayOf(d.date)
        val sb = StringBuilder()
        sb.append(if (day >= 1) "Day $day:" else "${u.iso(d.date)}:")
        if (d.entries.isNotEmpty()) {
            sb.append(' ').append(d.entries.joinToString(", ") { "${u.clean(it.subject).replace(',', ' ')} ${it.pages}" })
        }
        d.sheet?.let { if (u.clean(it).isNotEmpty()) sb.append(" | sheet: ").append(u.clean(it)) }
        d.anki?.let { sb.append(" | anki: ").append(it) }
        if (u.clean(d.note).isNotEmpty()) sb.append(" | note: ").append(u.clean(d.note))
        d.mock?.let { m ->
            sb.append(" | mock: ").append(m.n)
            m.score?.let { if (u.clean(it).isNotEmpty()) sb.append(", score: ").append(u.clean(it)) }
        }
        return sb.toString()
    }
}
