#!/usr/bin/env python3
"""Wire sequential-read methods. Prefer already-complete Room sources; only restore from parts if needed."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MCQ = ROOT / "MCQBooks"
DB_DIR = MCQ / "app/src/main/java/com/mcqbooks/study/data/db"


def restore_from_parts(prefix: str, dest: Path) -> bool:
    parts = sorted(ROOT.glob(f"{prefix}.src.part.*"))
    if not parts:
        return False
    data = "".join(p.read_text(encoding="utf-8") for p in parts)
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(data, encoding="utf-8")
    print(f"restored {dest.name} from {len(parts)} parts ({len(data)} bytes)")
    return True


def sources_complete(db_path: Path, daos_path: Path) -> bool:
    if not db_path.is_file() or not daos_path.is_file():
        return False
    db = db_path.read_text(encoding="utf-8")
    daos = daos_path.read_text(encoding="utf-8")
    return "MIGRATION_8_9" in db and "allReadProgress" in daos


def main():
    db_path = DB_DIR / "AppDatabase.kt"
    daos_path = DB_DIR / "Daos.kt"

    # Prefer the committed full sources (user-uploaded). Only rebuild from parts if incomplete.
    if sources_complete(db_path, daos_path):
        print("AppDatabase + Daos already complete — skipping part restore")
    else:
        print("Room sources incomplete — trying .src.part.* restore")
        restore_from_parts("AppDatabase", db_path)
        restore_from_parts("Daos", daos_path)

    if not sources_complete(db_path, daos_path):
        raise SystemExit("Room sources incomplete (need MIGRATION_8_9 + allReadProgress)")
    print("AppDatabase + Daos OK")

    ent = DB_DIR / "Entities.kt"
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
