package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

const val FINAL_70_CHARS_PER_PAGE = 3500

/** Active facts selected for the final review, in stable book/page/import order. */
fun final70Facts(facts: List<FactEntity>): List<FactEntity> =
    facts.asSequence()
        .filter { !it.deleted && it.displayFinal70() }
        .sortedWith(compareBy<FactEntity>({ it.book.lowercase() }, { it.page }, { it.sortOrder }, { it.id }))
        .toList()

/** Text contributes its character count; each attached image contributes 400 characters. */
fun estimateFinal70Pages(facts: List<FactEntity>): Int {
    val chosen = final70Facts(facts)
    val characters = chosen.sumOf { it.displayText().replace("{{", "").replace("}}", "").length + if (it.image.isNullOrBlank()) 0 else 400 }
    return if (characters == 0) 0 else (characters + FINAL_70_CHARS_PER_PAGE - 1) / FINAL_70_CHARS_PER_PAGE
}

/** Standard import-compatible JSON: only selected active facts, with every user override applied. */
fun buildFinal70ExportJson(facts: List<FactEntity>): String {
    val chosen = final70Facts(facts)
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

/** Exact selected facts used by the Final 70 PDF, in the established book/page/import order. */
internal fun final70PdfFacts(facts: List<FactEntity>): List<FactEntity> = final70Facts(facts)

/** Remove answer delimiters before PDF layout; the edit/source record remains unchanged. */
internal fun final70PdfText(value: String): String =
    Regex("\\\\{\\\\{.*?}}", RegexOption.DOT_MATCHES_ALL).replace(value, "").trim()
