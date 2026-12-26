package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayText
import java.util.Locale

/** One bounded item in the chapter reader. Table headings and each table row are separate lazy items. */
internal data class ReaderLine(
    val key: String,
    val tableKey: String = "",
    val page: Int,
    val topic: String,
    val order: Long,
    val fact: FactEntity? = null,
    val tableTitle: String? = null,
    val rowName: String? = null,
    val table: List<FactEntity> = emptyList(),
    val tableColumns: List<String> = emptyList(),
)

/**
 * Builds stable, unique LazyColumn items. Every table row is its own item so
 * a large table cannot force the entire table into one Compose composition.
 * Rows are deliberately allowed to have any number of cells.
 */
internal fun buildFactsReaderLines(chapterRows: List<FactEntity>): List<ReaderLine> {
    if (chapterRows.isEmpty()) return emptyList()

    val ordered = chapterRows.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id }))
    val result = ArrayList<ReaderLine>(ordered.size)
    val tables = LinkedHashMap<Pair<String, String>, MutableList<FactEntity>>()

    ordered.forEach { fact ->
        if (fact.tableName.isBlank()) {
            result += ReaderLine(
                key = "fact-${fact.id}",
                page = fact.page,
                topic = fact.topic,
                order = fact.sortOrder,
                fact = fact,
            )
        } else {
            val tableKey = fact.tableName.trim().lowercase(Locale.ROOT) to fact.topic
            tables.getOrPut(tableKey) { mutableListOf() }.add(fact)
        }
    }

    tables.values.forEach tableLoop@ { cells ->
        val columns = cells.distinctBy { it.colName.trim() }
            .sortedWith(compareBy<FactEntity>({ it.sortOrder }, { it.id }))
            .map { it.colName.trim() }
        val first = cells.minWithOrNull(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })) ?: return@tableLoop
        val tableId = "${first.tableName.trim().lowercase(Locale.ROOT)}|${first.topic}"
        val titleKey = "table-title-${first.id}"
        result += ReaderLine(
            key = titleKey,
            tableKey = tableId,
            page = first.page,
            topic = first.topic,
            order = first.sortOrder,
            tableTitle = first.tableName.trim(),
            table = cells,
            tableColumns = columns,
        )

        cells.groupBy { it.rowName }.values.forEach rowLoop@ { rowCells ->
            val rowFirst = rowCells.minWithOrNull(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })) ?: return@rowLoop
            result += ReaderLine(
                key = "table-row-${rowFirst.id}",
                tableKey = tableId,
                page = rowFirst.page,
                topic = rowFirst.topic,
                order = rowFirst.sortOrder,
                rowName = rowFirst.rowName,
                table = rowCells.sortedWith(compareBy<FactEntity>({ it.sortOrder }, { it.id })),
                tableColumns = columns,
            )
        }
    }

    return result.sortedWith(compareBy<ReaderLine>(
        { it.page },
        { it.order },
        { when { it.tableTitle != null -> 0; it.fact != null -> 1; else -> 2 } },
        { it.key },
    ))
}

/**
 * Builds one logical table across every chapter/topic of a selected book.
 * Table, row and column labels are matched case-insensitively after trimming.
 */
internal fun buildWholeBookTableLines(facts: List<FactEntity>, tableName: String): List<ReaderLine> {
    val normalizedTable = tableName.trim().lowercase(Locale.ROOT)
    val cells = facts.asSequence()
        .filter { it.tableName.trim().lowercase(Locale.ROOT) == normalizedTable }
        .sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id }))
        .toList()
    if (cells.isEmpty()) return emptyList()

    fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)
    fun digits(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            append(when (ch) {
                in '۰'..'۹' -> ('0'.code + (ch - '۰')).toChar()
                in '٠'..'٩' -> ('0'.code + (ch - '٠')).toChar()
                else -> ch
            })
        }
    }
    fun firstNumber(value: String): Long? = Regex("\\d+").find(digits(value))?.value?.toLongOrNull()

    val columns = cells.distinctBy { normalize(it.colName) }
        .map { it.colName.trim() }
    val first = cells.first()
    val tableId = "whole-book-table:$normalizedTable"
    val result = ArrayList<ReaderLine>()
    result += ReaderLine(
        key = "whole-table-title:${first.id}",
        tableKey = tableId,
        page = first.page,
        topic = "",
        order = first.sortOrder,
        tableTitle = first.tableName.trim(),
        table = cells,
        tableColumns = columns,
    )

    val rows = cells.groupBy { normalize(it.rowName) }.values.mapNotNull { rowCells ->
        val ordered = rowCells.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id }))
        ordered.firstOrNull()?.let { it to ordered }
    }
    val weekColumn = columns.firstOrNull { normalize(it) == "week" }
    val sortedRows = if (normalizedTable.startsWith("summary:") && weekColumn != null) {
        rows.sortedWith(compareBy<Pair<FactEntity, List<FactEntity>>>(
            { pair -> pair.second.firstOrNull { normalize(it.colName) == normalize(weekColumn) }?.let { firstNumber(it.displayText()) } ?: Long.MAX_VALUE },
            { it.first.page }, { it.first.sortOrder }, { it.first.id },
        ))
    } else rows.sortedWith(compareBy({ it.first.page }, { it.first.sortOrder }, { it.first.id }))

    sortedRows.forEach { (rowFirst, rowCells) ->
        result += ReaderLine(
            key = "whole-table-row:${normalize(rowFirst.rowName)}:${rowFirst.id}",
            tableKey = tableId,
            page = rowFirst.page,
            topic = "",
            order = rowFirst.sortOrder,
            rowName = rowFirst.rowName,
            table = rowCells,
            tableColumns = columns,
        )
    }
    return result
}

/** Join same-named tables across books; each source book/page remains explicit on its row. */
internal fun buildAllBooksTableLines(facts: List<FactEntity>, tableName: String): List<ReaderLine> {
    val normalizedTable = tableName.trim().lowercase(Locale.ROOT)
    val cells = facts.asSequence()
        .filter { it.tableName.trim().lowercase(Locale.ROOT) == normalizedTable }
        .sortedWith(compareBy<FactEntity>({ it.book.lowercase(Locale.ROOT) }, { it.page }, { it.sortOrder }, { it.id }))
        .toList()
    if (cells.isEmpty()) return emptyList()
    fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)
    val columns = cells.distinctBy { normalize(it.colName) }.map { it.colName.trim() }
    val first = cells.first()
    val key = "all-books-table:$normalizedTable"
    val result = arrayListOf(
        ReaderLine("all-books-title:${first.id}", key, first.page, "", first.sortOrder,
            tableTitle = first.tableName.trim(), table = cells, tableColumns = columns)
    )
    cells.groupBy { it.book to normalize(it.rowName) }.values.forEach { sourceRow ->
        val ordered = sourceRow.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id }))
        val rowFirst = ordered.first()
        result += ReaderLine(
            key = "all-books-row:${rowFirst.book}:${normalize(rowFirst.rowName)}:${rowFirst.id}",
            tableKey = key,
            page = rowFirst.page,
            topic = "",
            order = rowFirst.sortOrder,
            rowName = "${rowFirst.book} · p.${rowFirst.page} · ${rowFirst.rowName}",
            table = ordered,
            tableColumns = columns,
        )
    }
    return result.sortedWith(compareBy<ReaderLine>({ if (it.tableTitle != null) Int.MIN_VALUE else it.page }, { it.order }, { it.key }))
}

/** Clamp a saved scroll position to the current chapter's available lazy items. */
internal fun safeReaderStartIndex(requested: Int, itemCount: Int): Int =
    if (itemCount <= 0) 0 else requested.coerceIn(0, itemCount - 1)
