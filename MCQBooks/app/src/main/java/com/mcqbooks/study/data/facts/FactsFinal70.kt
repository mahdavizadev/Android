package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

const val FINAL_70_CHARS_PER_PAGE = 3500

/** A line is anything that is not a complete table cell. */
fun FactEntity.isFactsLine(): Boolean = !isFactsTableCell()

/** A table cell has all three table coordinates. */
fun FactEntity.isFactsTableCell(): Boolean = tableName.isNotBlank() && rowName.isNotBlank() && colName.isNotBlank()

/** Active marked lines only; table cells are deliberately extra to the Final 70. */
fun final70Facts(facts: List<FactEntity>): List<FactEntity> =
    facts.asSequence()
        .filter { !it.deleted && it.displayFinal70() && it.isFactsLine() }
        .sortedWith(compareBy<FactEntity>({ it.book.lowercase() }, { it.page }, { it.sortOrder }, { it.id }))
        .toList()

/** Active marked table cells only, in stable book/page/import order. */
fun final70TableCells(facts: List<FactEntity>): List<FactEntity> =
    facts.asSequence()
        .filter { !it.deleted && it.displayFinal70() && it.isFactsTableCell() }
        .sortedWith(compareBy<FactEntity>({ it.book.lowercase() }, { it.page }, { it.sortOrder }, { it.id }))
        .toList()

/** Text contributes its character count; each attached image contributes 400 characters. */
fun estimateFinal70Pages(facts: List<FactEntity>): Int {
    val chosen = final70Facts(facts)
    val characters = chosen.sumOf { it.displayText().replace("{{", "").replace("}}", "").length + if (it.image.isNullOrBlank()) 0 else 400 }
    return if (characters == 0) 0 else (characters + FINAL_70_CHARS_PER_PAGE - 1) / FINAL_70_CHARS_PER_PAGE
}

/** Standard import-compatible JSON: every selected active line and complete table cell. */
fun buildFinal70ExportJson(facts: List<FactEntity>): String {
    val chosen = (final70Facts(facts) + final70TableCells(facts))
        .distinctBy { it.id }
        .sortedWith(compareBy<FactEntity>({ it.book.lowercase() }, { it.page }, { it.sortOrder }, { it.id }))
    return buildJsonObject {
        put("format", JsonPrimitive("mcqbooks-facts"))
        put("version", JsonPrimitive(1))
        put("facts", buildJsonArray {
            chosen.forEach { fact ->
                add(buildJsonObject {
                    put("id", JsonPrimitive(fact.id))
                    put("book", JsonPrimitive(fact.book))
                    put("topic", JsonPrimitive(fact.topic))
                    put("chapter", JsonPrimitive(fact.chapter))
                    put("chapterTitle", JsonPrimitive(fact.chapterTitle))
                    put("page", JsonPrimitive(fact.page))
                    put("text", JsonPrimitive(fact.displayText()))
                    put("stars", JsonPrimitive(fact.displayStars()))
                    put("type", JsonPrimitive(fact.displayType()))
                    put("drugs", JsonPrimitive(fact.displayDrugs()))
                    put("table", JsonPrimitive(fact.tableName))
                    put("row", JsonPrimitive(fact.rowName))
                    put("col", JsonPrimitive(fact.colName))
                    put("final70", JsonPrimitive(true))
                    put("mine", JsonPrimitive(fact.mine))
                    fact.q?.let { put("q", JsonPrimitive(it)) }
                    fact.image?.takeIf { it.isNotBlank() }?.let { put("image", JsonPrimitive(it)) }
                })
            }
        })
    }.toString()
}

/** Exact selected lines used by the Final 70 PDF, in established book/page/import order. */
internal fun final70PdfFacts(facts: List<FactEntity>): List<FactEntity> = final70Facts(facts)
internal fun final70PdfTableCells(facts: List<FactEntity>): List<FactEntity> = final70TableCells(facts)

/** Remove delimiters but never remove the answer text. */
internal fun final70PdfText(value: String): String =
    value.replace("{{", "").replace("}}", "").trim()
