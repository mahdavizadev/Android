package com.mcqbooks.study.data.plan

import kotlinx.serialization.json.*

/** Persian dates from 1403 on, as days since 1970. */
private const val DAY_1403 = 19802L
private val MONTHS = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")

private fun leap(y: Int) = y % 33 in setOf(1, 5, 9, 13, 17, 22, 26, 30)
private fun monthDays(y: Int, m: Int) = if (m <= 6) 31 else if (m <= 11 || leap(y)) 30 else 29

/** Null when there is no such date. */
fun jalaliDay(y: Int, m: Int, d: Int): Long? {
    if (y !in 1403..1450 || m !in 1..12 || d !in 1..monthDays(y, m)) return null
    var day = DAY_1403
    for (year in 1403 until y) day += if (leap(year)) 366 else 365
    for (month in 1 until m) day += monthDays(y, month)
    return day + d - 1
}

fun jalaliOf(day: Long): Triple<Int, Int, Int> {
    var left = (day - DAY_1403).coerceAtLeast(0).toInt()
    var y = 1403
    while (left >= (if (leap(y)) 366 else 365)) left -= if (leap(y++)) 366 else 365
    var m = 1
    while (left >= monthDays(y, m)) left -= monthDays(y, m++)
    return Triple(y, m, left + 1)
}

fun jalaliText(day: Long): String = jalaliOf(day).let { (y, m, d) -> "$d ${MONTHS[m - 1]} $y" }

enum class EntryKind { ROUND, EXAM, MAIN }

data class Entry(val kind: EntryKind, val name: String, val start: Long, val end: Long = start, val done: Boolean = false)

fun sortEntries(list: List<Entry>) = list.sortedWith(compareBy({ it.start }, { it.kind.ordinal }))

/** The next exam that is not done, today included. */
fun nextExam(list: List<Entry>, today: Long): Entry? =
    sortEntries(list).firstOrNull { it.kind != EntryKind.ROUND && !it.done && it.start >= today }

private fun at(y: Int, m: Int, d: Int) = jalaliDay(y, m, d)!!
private fun round(name: String, from: Long, to: Long) = Entry(EntryKind.ROUND, name, from, to)
private fun exam(name: String, day: Long) = Entry(EntryKind.EXAM, name, day)

private fun oldRounds() = listOf(
    round("دور ۱", at(1405, 9, 9), at(1405, 11, 1)),
    round("دور ۲", at(1405, 11, 2), at(1405, 12, 9)),
    round("دور ۳", at(1405, 12, 10), at(1406, 1, 8)),
    round("دور ۴", at(1406, 1, 9), at(1406, 2, 1)),
)

private fun newRounds() = listOf(
    round("دور ۱", at(1405, 10, 12), at(1405, 12, 3)),
    round("دور ۲", at(1405, 12, 4), at(1406, 1, 5)),
    round("دور ۳", at(1406, 1, 6), at(1406, 2, 1)),
    round("مرور سریع", at(1406, 2, 2), at(1406, 2, 8)),
)

/** A saved calendar that still has an old default round gets the three new rounds. Exams are kept. */
fun upgradeRounds(list: List<Entry>): List<Entry> {
    val old = oldRounds()
    if (list.none { entry -> old.any { it == entry.copy(done = false) } }) return list
    return sortEntries(list.filter { it.kind != EntryKind.ROUND } + newRounds())
}

fun defaultCalendar(): List<Entry> = sortEntries(newRounds() + listOf(
    exam("میان‌دورهٔ ماژور (۲۰۰) · کامران احمدی", at(1405, 11, 1)),
    exam("ماژور (۲۰۰) · کامران احمدی", at(1405, 12, 7)),
    exam("ماینور (۲۰۰) · کامران احمدی", at(1405, 12, 26)),
    exam("ماژور (۱۱۳) · مدمشاور", at(1406, 1, 7)),
    exam("ماینور (۸۷) · مدمشاور", at(1406, 1, 13)),
    exam("جامع ۱ (۲۰۰) · کامران احمدی", at(1406, 1, 16)),
    exam("جامع ۲۰۰ سؤالی اول · مدمشاور", at(1406, 1, 22)),
    exam("جامع ۲۰۰ سؤالی دوم · مدمشاور", at(1406, 1, 28)),
    exam("جامع ۲۰۰ سؤالی سوم · مدمشاور", at(1406, 2, 3)),
    exam("جامع ۲ (۲۰۰) · کامران احمدی", at(1406, 2, 6)),
    Entry(EntryKind.MAIN, "آزمون دستیاری", at(1406, 2, 9)),
))

fun encodeCalendar(list: List<Entry>): String = JsonArray(list.map {
    buildJsonObject {
        put("kind", it.kind.name); put("name", it.name); put("start", it.start); put("end", it.end); put("done", it.done)
    }
}).toString()

/** Nothing saved, or text that cannot be read, gives the default calendar. */
fun decodeCalendar(text: String?): List<Entry> = text?.let {
    runCatching {
        Json.parseToJsonElement(it).jsonArray.map { element ->
            val o = element.jsonObject
            fun value(key: String) = o.getValue(key).jsonPrimitive
            Entry(EntryKind.valueOf(value("kind").content), value("name").content, value("start").long,
                value("end").long, value("done").boolean)
        }
    }.getOrNull()?.let(::upgradeRounds)
} ?: defaultCalendar()
