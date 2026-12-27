#!/usr/bin/env python3
"""Surgical Facts sequential-read patch. Restores placeholders from parent commit when needed."""
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parent
MCQ = ROOT / "MCQBooks"
PARENT = "92a4206f5530e113dbcbb8755aece32cc13be1ea"
BASE = f"https://raw.githubusercontent.com/mahdavizadev/Android/{PARENT}/MCQBooks"

def fetch(rel: str) -> str:
    url = f"{BASE}/{rel}"
    with urllib.request.urlopen(url) as r:
        return r.read().decode("utf-8")

def ensure_entities():
    path = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Entities.kt"
    text = path.read_text(encoding="utf-8")
    if "FactReadProgressEntity" in text:
        print("Entities OK")
        return
    text = text.rstrip() + """

/** Sequential read frontier per Facts book. Facts with sortOrder <= lastReadSortOrder are read. */
@Entity(tableName = "facts_read_progress")
data class FactReadProgressEntity(
    @androidx.room.PrimaryKey val book: String,
    val lastReadSortOrder: Long,
    val lastReadFactId: String?,
    val updatedAt: Long,
)
"""
    path.write_text(text + "\n", encoding="utf-8")
    print("Entities patched")

def ensure_daos():
    path = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/Daos.kt"
    text = path.read_text(encoding="utf-8")
    if text.strip() in ("PLACEHOLDER", "see-local", "LOADING") or "interface FactsDao" not in text:
        text = fetch("app/src/main/java/com/mcqbooks/study/data/db/Daos.kt")
        print("Daos restored from parent")
    if "allReadProgress" in text:
        path.write_text(text, encoding="utf-8")
        print("Daos already has progress methods")
        return
    needle = '    @Query("DELETE FROM facts_meta")\n    suspend fun clearMeta()\n}'
    insert = (
        '    @Query("DELETE FROM facts_meta")\n'
        "    suspend fun clearMeta()\n\n"
        '    @Query("SELECT * FROM facts_read_progress")\n'
        "    suspend fun allReadProgress(): List<FactReadProgressEntity>\n\n"
        '    @Query("SELECT * FROM facts_read_progress WHERE book = :book LIMIT 1")\n'
        "    suspend fun readProgress(book: String): FactReadProgressEntity?\n\n"
        "    @Upsert\n"
        "    suspend fun upsertReadProgress(row: FactReadProgressEntity)\n\n"
        '    @Query("DELETE FROM facts_read_progress WHERE book = :book")\n'
        "    suspend fun clearReadProgress(book: String)\n\n"
        '    @Query("DELETE FROM facts_read_progress")\n'
        "    suspend fun clearAllReadProgress()\n"
        "}"
    )
    if needle not in text:
        raise SystemExit("Daos clearMeta marker missing")
    path.write_text(text.replace(needle, insert), encoding="utf-8")
    print("Daos sequential methods added")

def ensure_db():
    path = MCQ / "app/src/main/java/com/mcqbooks/study/data/db/AppDatabase.kt"
    text = path.read_text(encoding="utf-8")
    if text.strip() in ("PLACEHOLDER", "see-local", "LOADING") or "@Database" not in text:
        text = fetch("app/src/main/java/com/mcqbooks/study/data/db/AppDatabase.kt")
        print("AppDatabase restored from parent")
    if "MIGRATION_8_9" in text and "FactReadProgressEntity" in text:
        path.write_text(text, encoding="utf-8")
        print("AppDatabase already at v9")
        return
    text = text.replace(
        "        FactsChapterStateEntity::class,\n    ],\n    version = 8,",
        "        FactsChapterStateEntity::class,\n        FactReadProgressEntity::class,\n    ],\n    version = 9,",
    )
    text = text.replace(
        ".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)",
        ".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)",
    )
    old = (
        '                db.execSQL("INSERT OR REPLACE INTO facts_chapter_state (roundNumber, book, chapter, done, updatedAt) '
        'SELECT s.roundNumber, s.book, COALESCE(f.chapter, 0), s.done, s.updatedAt FROM facts_topic_state s '
        'LEFT JOIN (SELECT DISTINCT book, chapter, topic FROM facts) f ON f.book = s.book AND f.topic = s.topic WHERE s.done = 1")\n'
        "            }\n"
        "        }\n\n"
        "    }\n"
        "}"
    )
    migration = (
        '                db.execSQL("INSERT OR REPLACE INTO facts_chapter_state (roundNumber, book, chapter, done, updatedAt) '
        'SELECT s.roundNumber, s.book, COALESCE(f.chapter, 0), s.done, s.updatedAt FROM facts_topic_state s '
        'LEFT JOIN (SELECT DISTINCT book, chapter, topic FROM facts) f ON f.book = s.book AND f.topic = s.topic WHERE s.done = 1")\n'
        "            }\n"
        "        }\n\n"
        "        /** M8 to M9. Sequential read progress frontier per Facts book. */\n"
        "        private val MIGRATION_8_9 = object : Migration(8, 9) {\n"
        "            override fun migrate(db: SupportSQLiteDatabase) {\n"
        '                db.execSQL(\n'
        '                    "CREATE TABLE IF NOT EXISTS facts_read_progress (" +\n'
        '                        "book TEXT NOT NULL, " +\n'
        '                        "lastReadSortOrder INTEGER NOT NULL, " +\n'
        '                        "lastReadFactId TEXT, " +\n'
        '                        "updatedAt INTEGER NOT NULL, " +\n'
        '                        "PRIMARY KEY(book))"\n'
        "                )\n"
        "            }\n"
        "        }\n\n"
        "    }\n"
        "}"
    )
    if old not in text:
        raise SystemExit("AppDatabase migration insert point missing")
    path.write_text(text.replace(old, migration), encoding="utf-8")
    print("AppDatabase migrated to v9")

def ensure_repo():
    path = MCQ / "app/src/main/java/com/mcqbooks/study/data/facts/FactsRepository.kt"
    text = path.read_text(encoding="utf-8")
    if "FactReadProgressEntity" not in text:
        text = text.replace(
            "import com.mcqbooks.study.data.db.FactsChapterStateEntity\n",
            "import com.mcqbooks.study.data.db.FactsChapterStateEntity\nimport com.mcqbooks.study.data.db.FactReadProgressEntity\n",
        )
    methods = '''
    suspend fun allReadProgress(): List<FactReadProgressEntity> = dao.allReadProgress()

    suspend fun readProgress(book: String): FactReadProgressEntity? = dao.readProgress(book)

    /**
     * Marks [fact] as sequentially read for its book only when every earlier
     * (lower sortOrder) non-deleted fact in the same book is already covered.
     * Jumping ahead or scrolling does not advance progress.
     */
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

    /**
     * Rolls the sequential frontier back to the fact immediately before [fact].
     * Use to undo an accidental mark. Does nothing if [fact] is not yet covered.
     */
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

    /** First non-deleted fact in [book] after the sequential frontier, or null if all read. */
    suspend fun nextUnreadFact(book: String): FactEntity? {
        val frontier = dao.readProgress(book)?.lastReadSortOrder ?: -1L
        return dao.allFacts()
            .filter { !it.deleted && it.book == book && it.sortOrder > frontier }
            .minWithOrNull(compareBy<FactEntity> { it.sortOrder }.thenBy { it.page }.thenBy { it.id })
    }

    /** First non-deleted unread fact across all books, ordered by book then sortOrder. */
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

'''
    if "markFactReadSequential" in text:
        start = text.find("\n    suspend fun allReadProgress()")
        if start < 0:
            start = text.find("\n    suspend fun markFactReadSequential")
        end = text.find("\n    fun hideMode(): Boolean")
        if start >= 0 and end > start:
            text = text[:start] + methods + text[end:]
            path.write_text(text, encoding="utf-8")
            print("Repository sequential methods replaced")
            return
    marker = "\n    fun hideMode(): Boolean"
    if marker not in text:
        raise SystemExit("Repository hideMode marker missing")
    path.write_text(text.replace(marker, methods + marker), encoding="utf-8")
    print("Repository sequential methods added")

def ensure_version():
    path = MCQ / "app/build.gradle.kts"
    text = path.read_text(encoding="utf-8")
    text2 = text
    for a, b in [
        ("versionCode = 27", "versionCode = 29"),
        ("versionCode = 28", "versionCode = 29"),
        ('versionName = "1.3.7"', 'versionName = "1.3.9"'),
        ('versionName = "1.3.8"', 'versionName = "1.3.9"'),
    ]:
        text2 = text2.replace(a, b)
    path.write_text(text2, encoding="utf-8")
    print("version ->", "29" if "versionCode = 29" in text2 else "?")

def main():
    ensure_entities()
    ensure_daos()
    ensure_db()
    ensure_repo()
    ensure_version()
    print("Sequential read data-layer patch complete")

if __name__ == "__main__":
    main()
