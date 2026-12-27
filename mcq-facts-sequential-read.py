#!/usr/bin/env python3
"""Restore Room sources from room-sources.b64.txt, then wire sequential methods."""
from pathlib import Path
import base64

ROOT = Path(__file__).resolve().parent
MCQ = ROOT / "MCQBooks"

def main():
    blob = (ROOT / "room-sources.b64.txt").read_text()
    parts = {}
    for section in blob.split("\n--PART--\n"):
        lines = section.split("\n", 2)
        if len(lines) < 3:
            continue
        name, length, content = lines[0].strip(), int(lines[1].strip()), lines[2]
        if len(content) != length and len(content.rstrip("\n")) == length:
            content = content.rstrip("\n")
        parts[name] = content

    def restore(prefix, dest):
        keys = sorted(k for k in parts if k.startswith(prefix + ".b64."))
        if not keys:
            raise SystemExit(f"missing {prefix} parts in room-sources.b64.txt")
        data = base64.b64decode("".join(parts[k] for k in keys))
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
        print(f"restored {dest.name} ({len(data)} bytes)")

    restore("AppDatabase", MCQ / "app/src/main/java/com/mcqbooks/study/data/db/AppDatabase.kt")
    restore("Daos", MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Daos.kt")
    db = (MCQ / "app/src/main/java/com/mcqbooks/study/data/db/AppDatabase.kt").read_text(encoding="utf-8")
    daos = (MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Daos.kt").read_text(encoding="utf-8")
    if "MIGRATION_8_9" not in db or "allReadProgress" not in daos:
        raise SystemExit("restored sources incomplete")
    print("AppDatabase + Daos OK")

    ent = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Entities.kt"
    et = ent.read_text(encoding="utf-8")
    if "FactReadProgressEntity" not in et:
        et = et.rstrip() + """

/** Sequential read frontier per Facts book. Facts with sortOrder <= lastReadSortOrder are read. */
@Entity(tableName = "facts_read_progress")
data class FactReadProgressEntity(
    @androidx.room.PrimaryKey val book: String,
    val lastReadSortOrder: Long,
    val lastReadFactId: String?,
    val updatedAt: Long,
)
"""
        ent.write_text(et + "\n", encoding="utf-8")
        print("Entities patched")
    else:
        print("Entities OK")

    path = MCQ / "app/src/main/java/com/mcqbooks/study/data/facts/FactsRepository.kt"
    text = path.read_text(encoding="utf-8")
    if "markFactReadSequential" not in text:
        if "FactReadProgressEntity" not in text:
            text = text.replace(
                "import com.mcqbooks.study.data.db.FactsChapterStateEntity\n",
                "import com.mcqbooks.study.data.db.FactsChapterStateEntity\nimport com.mcqbooks.study.data.db.FactReadProgressEntity\n",
            )
        methods = """
    suspend fun allReadProgress(): List<FactReadProgressEntity> = dao.allReadProgress()

    suspend fun readProgress(book: String): FactReadProgressEntity? = dao.readProgress(book)

    suspend fun markFactReadSequential(fact: FactEntity) {
        if (fact.deleted) return
        val current = dao.readProgress(fact.book)
        val frontier = current?.lastReadSortOrder ?: -1L
        if (fact.sortOrder <= frontier) return
        val blockers = dao.allFacts().any {
            !it.deleted && it.book == fact.book && it.sortOrder > frontier && it.sortOrder < fact.sortOrder
        }
        if (blockers) return
        dao.upsertReadProgress(
            FactReadProgressEntity(
                book = fact.book,
                lastReadSortOrder = fact.sortOrder,
                lastReadFactId = fact.id,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun unmarkFactReadSequential(fact: FactEntity) {
        val current = dao.readProgress(fact.book) ?: return
        if (fact.sortOrder > current.lastReadSortOrder) return
        val prev = dao.allFacts()
            .filter { !it.deleted && it.book == fact.book && it.sortOrder < fact.sortOrder }
            .maxWithOrNull(compareBy<FactEntity> { it.sortOrder }.thenBy { it.page }.thenBy { it.id })
        if (prev == null) {
            dao.clearReadProgress(fact.book)
        } else {
            dao.upsertReadProgress(
                FactReadProgressEntity(
                    book = fact.book,
                    lastReadSortOrder = prev.sortOrder,
                    lastReadFactId = prev.id,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun nextUnreadFact(book: String): FactEntity? {
        val frontier = dao.readProgress(book)?.lastReadSortOrder ?: -1L
        return dao.allFacts()
            .filter { !it.deleted && it.book == book && it.sortOrder > frontier }
            .minWithOrNull(compareBy<FactEntity> { it.sortOrder }.thenBy { it.page }.thenBy { it.id })
    }

    suspend fun nextUnreadFactAny(): FactEntity? {
        val progress = dao.allReadProgress().associateBy { it.book }
        return dao.allFacts()
            .filter { !it.deleted }
            .filter { fact ->
                val frontier = progress[fact.book]?.lastReadSortOrder ?: -1L
                fact.sortOrder > frontier
            }
            .minWithOrNull(compareBy<FactEntity> { it.book.lowercase() }.thenBy { it.sortOrder }.thenBy { it.page }.thenBy { it.id })
    }

"""
        marker = "\n    fun hideMode(): Boolean"
        if marker not in text:
            raise SystemExit("hideMode marker missing")
        path.write_text(text.replace(marker, methods + marker), encoding="utf-8")
        print("Repository sequential methods added")
    else:
        print("Repository OK")

    gp = MCQ / "app/build.gradle.kts"
    gt = gp.read_text(encoding="utf-8")
    gt2 = gt
    for a, b in [
        ("versionCode = 27", "versionCode = 30"),
        ("versionCode = 28", "versionCode = 30"),
        ("versionCode = 29", "versionCode = 30"),
        ('versionName = "1.3.7"', 'versionName = "1.4.0"'),
        ('versionName = "1.3.8"', 'versionName = "1.4.0"'),
        ('versionName = "1.3.9"', 'versionName = "1.4.0"'),
    ]:
        gt2 = gt2.replace(a, b)
    gp.write_text(gt2, encoding="utf-8")
    print("version", "30" if "versionCode = 30" in gt2 else "?")
    print("Sequential read data-layer OK")

if __name__ == "__main__":
    main()
