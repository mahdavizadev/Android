#!/usr/bin/env python3
"""Apply sequential-read data layer using already-committed Room sources (no network)."""
from pathlib import Path

MCQ = Path(__file__).resolve().parent / "MCQBooks"

def main():
    db_path = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/AppDatabase.kt"
    daos_path = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Daos.kt"
    db = db_path.read_text(encoding="utf-8")
    daos = daos_path.read_text(encoding="utf-8")
    if "@Database" not in db or db.strip() in ("see-local", "PLACEHOLDER", "LOADING"):
        raise SystemExit("AppDatabase.kt is still a placeholder; commit the real file")
    if "allReadProgress" not in daos:
        raise SystemExit("Daos.kt missing allReadProgress")
    if "MIGRATION_8_9" not in db:
        raise SystemExit("AppDatabase.kt missing MIGRATION_8_9")
    print("AppDatabase + Daos OK")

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
    print("Sequential read data-layer OK (no network)")

if __name__ == "__main__":
    main()
