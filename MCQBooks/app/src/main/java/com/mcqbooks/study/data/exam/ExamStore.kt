package com.mcqbooks.study.data.exam

import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.random.Random
import kotlinx.serialization.json.*

data class Q(val id: String, val number: Int, val subject: String, val topic: String, val stem: String,
    val stemImages: List<String>, val options: List<Pair<Int, String>>, val correct: Int?,
    val explanation: String, val explanationImages: List<String>, val note: String)

data class Exam(val id: Long, val name: String, val ids: List<String>, val answers: Map<String, Int> = emptyMap(),
    val flags: Set<String> = emptySet(), val index: Int = 0, val secondsLeft: Int? = null,
    val submittedAt: Long? = null, val readyMade: Boolean = false)

data class Score(val correct: Int, val wrong: Int, val blank: Int) {
    val total get() = correct + wrong + blank
    val percent get() = if (total == 0) 0.0 else (correct - wrong / 3.0) / total * 100
}

data class Report(val source: String, val perSubject: Map<String, Int>, val errors: List<String>)

private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()
private fun JsonObject.arr(k: String) = this[k] as? JsonArray ?: JsonArray(emptyList())
private fun strings(a: JsonArray) = a.map { it.jsonPrimitive.content }
private fun array(items: Collection<String>) = JsonArray(items.map { JsonPrimitive(it) })

private fun parseQ(o: JsonObject): Q {
    val id = o.str("id").also { require(it.isNotBlank()) { "missing id" } }
    val options = o.arr("options").map { it.jsonObject.str("key").toInt() to it.jsonObject.str("text") }
    require(options.size >= 2) { "fewer than 2 options" }
    require(o.str("stem").isNotBlank() && o.str("subject").isNotBlank()) { "missing stem or subject" }
    val correct = o.str("correct").takeIf { it.isNotBlank() }?.toInt()
    require(correct == null || options.any { it.first == correct }) { "correct=$correct is not an option" }
    return Q(id, o.str("number").toIntOrNull() ?: 0, o.str("subject"), o.str("topic"), o.str("stem"),
        strings(o.arr("stem_images")), options, correct, o.str("explanation"),
        strings(o.arr("explanation_images")), o.str("review_note"))
}

/** All exam data, kept in its own folder so the books database is never touched. */
class ExamStore(private val dir: File) {
    private val raw = LinkedHashMap<String, JsonObject>()
    private val cache = LinkedHashMap<String, Q>()
    private val pool = HashSet<String>()
    private val used = HashSet<String>()
    private var list = mutableListOf<Exam>()
    private val state get() = File(dir, "state.json")
    private val bankFile get() = File(dir, "questions.json")

    init {
        if (bankFile.exists()) Json.parseToJsonElement(bankFile.readText()).jsonArray.forEach {
            val o = it.jsonObject; val q = parseQ(o); raw[q.id] = o; cache[q.id] = q
        }
        if (state.exists()) {
            val root = Json.parseToJsonElement(state.readText()).jsonObject
            pool += strings(root.arr("pool"))
            used += strings(root.arr("used"))
            list = root.arr("exams").map { readExam(it.jsonObject) }.toMutableList()
        }
    }

    @Synchronized fun question(id: String) = cache[id]
    @Synchronized fun exams() = list.toList()
    @Synchronized fun exam(id: Long) = list.firstOrNull { it.id == id }
    @Synchronized fun unanswerable() = cache.values.filter { it.correct == null }
    fun image(path: String) = File(dir, "images/" + path.substringAfterLast('/'))

    @Synchronized fun importZip(input: InputStream, asExam: Boolean): Report {
        var bank: String? = null
        val staged = File(dir, "staging").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { e ->
                val name = e.name.substringAfterLast('/')
                if (name == "bank.json") bank = zip.readBytes().toString(Charsets.UTF_8)
                else if (e.name.contains("images/") && name != "..") File(staged, name).outputStream().use { zip.copyTo(it) }
            }
        }
        val root = Json.parseToJsonElement(requireNotNull(bank) { "No bank.json in this ZIP" }.removePrefix("\uFEFF")).jsonObject
        require(root.str("schema_version") == "1") { "Unsupported schema_version" }
        val source = root.str("source_file").ifBlank { "bank" }
        val errors = mutableListOf<String>()
        val good = LinkedHashMap<String, Q>()
        root.arr("questions").forEachIndexed { i, el ->
            runCatching {
                val q = parseQ(el.jsonObject)
                require(q.id !in good) { "duplicate id ${q.id}" }
                val missing = (q.stemImages + q.explanationImages).filter {
                    !File(staged, it.substringAfterLast('/')).exists() && !image(it).exists()
                }
                require(missing.isEmpty()) { "missing image $missing" }
                good[q.id] = q
                raw[q.id] = el.jsonObject
                cache[q.id] = q
            }.onFailure { errors += "Question ${i + 1}: ${it.message}" }
        }
        root.str("expected_count").toIntOrNull()?.let {
            if (it != good.size) errors += "Expected $it questions, ${good.size} are valid"
        }
        File(dir, "images").mkdirs()
        staged.listFiles()?.forEach { it.copyTo(image(it.name), overwrite = true) }
        staged.deleteRecursively()
        if (!asExam) pool += good.keys
        else if (list.none { it.readyMade && it.name == source }) {
            val ids = good.values.filter { it.correct != null }.sortedBy { it.number }.map { it.id }
            if (ids.isNotEmpty()) list.add(Exam(nextId(), source, ids, readyMade = true))
        }
        write(bankFile, JsonArray(raw.values.toList()).toString())
        save()
        return Report(source, good.values.groupingBy { it.subject }.eachCount(), errors)
    }

    private fun nextId() = maxOf(System.currentTimeMillis(), (list.maxOfOrNull { it.id } ?: 0) + 1)

    /** Unused bank questions: answered, not submitted before and not held by an open exam. */
    @Synchronized fun available(): List<Q> {
        val reserved = list.filter { it.submittedAt == null }.flatMapTo(HashSet()) { it.ids }
        return cache.values.filter { it.id in pool && it.correct != null && it.id !in used && it.id !in reserved }
    }

    @Synchronized fun subjects() = cache.values.filter { it.id in pool }.map { it.subject }.distinct().sorted()

    /** [wanted] maps subject to (topic or null, count). Fails instead of reusing questions. */
    @Synchronized fun build(name: String, wanted: Map<String, Pair<String?, Int>>, minutes: Int?, random: Random = Random): Exam {
        val free = available()
        val ids = wanted.filterValues { it.second > 0 }.flatMap { (subject, w) ->
            val match = free.filter { it.subject == subject && (w.first == null || it.topic == w.first) }
            require(match.size >= w.second) { "Not enough unused questions in $subject: ${match.size} available, ${w.second} wanted" }
            match.shuffled(random).take(w.second).map { it.id }
        }
        require(ids.isNotEmpty()) { "Enter how many questions you want" }
        return Exam(nextId(), name, ids, secondsLeft = minutes?.times(60)).also { list.add(it); save() }
    }

    /** Every unused question of a subject as "Subject-single", optionally cut into parts of [partSize]. */
    @Synchronized fun single(subject: String, partSize: Int? = null, topic: String? = null, minutes: Int? = null): List<Exam> {
        val ids = available().filter { it.subject == subject && (topic == null || it.topic == topic) }.sortedWith(compareBy({ it.id.substringBeforeLast('-') }, { it.number })).map { it.id }
        val parts = if (ids.isEmpty()) emptyList() else ids.chunked(partSize?.takeIf { it > 0 } ?: ids.size)
        return parts.mapIndexed { i, part ->
            Exam(nextId(), "$subject-single" + (topic?.let { " ($it)" } ?: "") + if (parts.size > 1) " ${i + 1}/${parts.size}" else "", part, secondsLeft = minutes?.times(60)).also { list.add(it) }
        }.also { if (it.isNotEmpty()) save() }
    }

    /** [total] unused questions, shared between subjects in proportion to what each has left. */
    @Synchronized fun mix(total: Int, random: Random = Random): Exam {
        val left = available().groupingBy { it.subject }.eachCount()
        val sum = left.values.sum()
        require(total in 1..sum) { "Only $sum unused questions are left" }
        val share = left.mapValues { total * it.value / sum }.toMutableMap()
        left.keys.sortedByDescending { total * left.getValue(it) % sum }.take(total - share.values.sum())
            .forEach { share[it] = share.getValue(it) + 1 }
        return build("Mix $total", share.mapValues { null to it.value }, null, random)
    }

    /** Questions that were wrong or blank the last time they were submitted. */
    @Synchronized fun missed(): List<String> {
        val latest = LinkedHashMap<String, Boolean>()
        list.filter { it.submittedAt != null }.sortedBy { it.submittedAt }.forEach { e ->
            e.ids.forEach { id -> cache[id]?.correct?.let { latest[id] = e.answers[id] != it } }
        }
        return latest.filterValues { it }.keys.toList()
    }

    @Synchronized fun reviewMissed(random: Random = Random): Exam? {
        val ids = missed().shuffled(random)
        return if (ids.isEmpty()) null else Exam(nextId(), "My mistakes", ids).also { list.add(it); save() }
    }

    @Synchronized fun update(exam: Exam) {
        val i = list.indexOfFirst { it.id == exam.id }
        if (i >= 0 && list[i].submittedAt == null) { list[i] = exam; save() }
    }

    @Synchronized fun submit(id: Long, now: Long = System.currentTimeMillis()) {
        val exam = exam(id)?.takeIf { it.submittedAt == null } ?: return
        used += exam.ids
        update(exam.copy(submittedAt = now))
    }

    @Synchronized fun delete(id: Long) { list.removeAll { it.id == id }; save() }
    @Synchronized fun reset(subject: String) { used.removeAll { cache[it]?.subject == subject }; save() }

    @Synchronized fun retake(exam: Exam, onlyWrong: Boolean): Exam? {
        val ids = exam.ids.filter { !onlyWrong || (exam.answers[it] != null && exam.answers[it] != cache[it]?.correct) }
        if (ids.isEmpty()) return null
        val name = if (onlyWrong) "Wrong answers: ${exam.name}" else "Again: ${exam.name}"
        return Exam(nextId(), name, ids).also { list.add(it); save() }
    }

    @Synchronized fun bankSize() = pool.size

    /**
     * Removes every imported question bank, so changed ones can be imported. Built exams that were
     * not started go too. Started and finished exams and ready-made exams stay, with their questions.
     */
    @Synchronized fun clearBanks() {
        list.removeAll { !it.readyMade && it.submittedAt == null && it.answers.isEmpty() }
        val kept = list.flatMapTo(HashSet()) { it.ids }
        val gone = pool.filter { it !in kept }
        gone.forEach { raw.remove(it); cache.remove(it) }
        used.removeAll(pool)
        pool.clear()
        write(bankFile, JsonArray(raw.values.toList()).toString())
        save()
        val images = cache.values.flatMapTo(HashSet()) { q -> (q.stemImages + q.explanationImages).map { image(it).name } }
        File(dir, "images").listFiles()?.filter { it.name !in images }?.forEach { it.delete() }
    }

    /** Questions whose answer is missing (removed by a re-import) are left out of the total. */
    @Synchronized fun score(exam: Exam, subject: String? = null): Score {
        var c = 0; var w = 0; var b = 0
        exam.ids.mapNotNull { cache[it] }.filter { it.correct != null && (subject == null || it.subject == subject) }.forEach {
            when (exam.answers[it.id]) { null -> b++; it.correct -> c++; else -> w++ }
        }
        return Score(c, w, b)
    }

    private fun readExam(o: JsonObject) = Exam(o.str("id").toLong(), o.str("name"), strings(o.arr("ids")),
        (o["answers"] as JsonObject).mapValues { it.value.jsonPrimitive.int }, strings(o.arr("flags")).toSet(),
        o.str("index").toInt(), o.str("secondsLeft").toIntOrNull(), o.str("submittedAt").toLongOrNull(), o.str("readyMade") == "true")

    private fun save() {
        dir.mkdirs()
        val root = buildJsonObject {
            put("pool", array(pool))
            put("used", array(used))
            put("exams", JsonArray(list.map { e ->
                buildJsonObject {
                    put("id", e.id); put("name", e.name); put("ids", array(e.ids))
                    put("answers", JsonObject(e.answers.mapValues { JsonPrimitive(it.value) }))
                    put("flags", array(e.flags)); put("index", e.index); put("secondsLeft", e.secondsLeft)
                    put("submittedAt", e.submittedAt); put("readyMade", e.readyMade)
                }
            }))
        }
        write(state, root.toString())
    }

    private fun write(file: File, text: String) {
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text)
        check(tmp.renameTo(file)) { "Could not save exam data" }
    }
}
