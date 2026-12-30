package com.mcqbooks.study.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        QuestionEntity::class,
        SessionStateEntity::class,
        ChapterMetaEntity::class,
        StudyRoundEntity::class,
        RoundVisitEntity::class,
        StarEventEntity::class,
        FactEntity::class,
        FactsRoundEntity::class,
        FactsTopicStateEntity::class,
        FactForgotEntity::class,
        FactsMetaEntity::class,
        FactHardEntity::class,
        FactsChapterStateEntity::class,
        FactReadProgressEntity::class,
        FactStudiedEntity::class,
        QuestionStatEntity::class,
        PlanMetaEntity::class,
    ],
    version = 13,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun questionDao(): QuestionDao
    abstract fun sessionStateDao(): SessionStateDao
    abstract fun chapterMetaDao(): ChapterMetaDao
    abstract fun studyRoundDao(): StudyRoundDao
    abstract fun factsDao(): FactsDao
    abstract fun factsReaderDao(): FactsReaderDao
    abstract fun questionStatDao(): QuestionStatDao
    abstract fun planDao(): PlanDao

    companion object {
        fun create(context: Context, name: String = "mcq.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
                .build()

        /** M1 to M2. Keeps all books, stars and progress. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_state ADD COLUMN questionIds TEXT NOT NULL DEFAULT ''")
            }
        }

        /** M2 to M3. Non-destructive: existing rows get sortKey = position, origin 'auto', removed false. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN sortKey INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN removed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN origin TEXT NOT NULL DEFAULT 'auto'")
                db.execSQL("ALTER TABLE questions ADD COLUMN legacyId TEXT")
                db.execSQL("ALTER TABLE questions ADD COLUMN page INTEGER")
                db.execSQL("ALTER TABLE questions ADD COLUMN boxJson TEXT")
                db.execSQL("UPDATE questions SET sortKey = position")

                db.execSQL("ALTER TABLE books ADD COLUMN sourceKind TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE books ADD COLUMN sourcePath TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN pageCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE books ADD COLUMN pagesJson TEXT NOT NULL DEFAULT '[]'")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_meta` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`chapter` INTEGER NOT NULL, " +
                        "`actualCount` INTEGER, " +
                        "`forcedVerified` INTEGER NOT NULL DEFAULT 0, " +
                        "`previewPath` TEXT, " +
                        "`firstPage` INTEGER, " +
                        "PRIMARY KEY(`bookId`, `chapter`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN starHits INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN seenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE questions SET starHits = 1 WHERE starred = 1")
                db.execSQL("UPDATE questions SET seenCount = 1 WHERE seen = 1")
            }
        }

        /** M4 to M5. Adds round scope, once-per-round visits and append-only star history. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `study_rounds` (`bookId` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `scopeQuestionIds` TEXT NOT NULL DEFAULT '[]', `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, PRIMARY KEY(`bookId`, `roundNumber`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_rounds_bookId` ON `study_rounds` (`bookId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `round_visits` (`bookId` INTEGER NOT NULL, `roundNumber` INTEGER NOT NULL, `questionId` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL, PRIMARY KEY(`bookId`, `roundNumber`, `questionId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_round_visits_bookId_roundNumber` ON `round_visits` (`bookId`, `roundNumber`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `star_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, `questionId` TEXT NOT NULL, `roundNumber` INTEGER NOT NULL, `starred` INTEGER NOT NULL, `changedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_star_events_bookId_questionId_roundNumber` ON `star_events` (`bookId`, `questionId`, `roundNumber`)")
                db.execSQL("UPDATE `session_state` SET `mode` = `mode` || ';d=1'")
                db.execSQL("INSERT OR IGNORE INTO `study_rounds` (`bookId`, `roundNumber`, `scopeQuestionIds`, `startedAt`, `completedAt`) SELECT b.id, 1, '[]', b.importedAt, NULL FROM books b")
                db.execSQL("INSERT OR IGNORE INTO `round_visits` (`bookId`, `roundNumber`, `questionId`, `visitedAt`) SELECT bookId, 1, questionId, COALESCE(lastSeenAt, 0) FROM questions WHERE seen = 1")
                db.execSQL("INSERT INTO `star_events` (`bookId`, `questionId`, `roundNumber`, `starred`, `changedAt`) SELECT bookId, questionId, 1, 1, COALESCE(lastSeenAt, 0) FROM questions WHERE starred = 1")
            }
        }
        /** M5 to M6. Adds an isolated Facts store; existing question/progress tables are untouched. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `facts` (`id` TEXT NOT NULL, `book` TEXT NOT NULL, `topic` TEXT NOT NULL, `page` INTEGER NOT NULL, `text` TEXT NOT NULL, `stars` INTEGER NOT NULL, `type` TEXT NOT NULL, `drugs` TEXT NOT NULL, `tableName` TEXT NOT NULL, `rowName` TEXT NOT NULL, `colName` TEXT NOT NULL, `final70` INTEGER NOT NULL, `mine` INTEGER NOT NULL, `q` INTEGER, `image` TEXT, `overridesJson` TEXT NOT NULL, `deleted` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `importedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `facts_rounds` (`roundNumber` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, PRIMARY KEY(`roundNumber`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `facts_topic_state` (`roundNumber` INTEGER NOT NULL, `book` TEXT NOT NULL, `topic` TEXT NOT NULL, `done` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`roundNumber`, `book`, `topic`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `facts_forgot` (`factId` TEXT NOT NULL, `markedAt` INTEGER NOT NULL, PRIMARY KEY(`factId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `facts_meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("INSERT INTO `facts_rounds` (`roundNumber`, `startedAt`) VALUES (1, ${System.currentTimeMillis()})")
            }
        }

        /** M6 to M7. Adds chapter metadata and expands topic completion keys without dropping state. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE facts ADD COLUMN chapter INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE facts ADD COLUMN chapterTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS facts_topic_state_new (roundNumber INTEGER NOT NULL, book TEXT NOT NULL, topic TEXT NOT NULL, done INTEGER NOT NULL, updatedAt INTEGER NOT NULL, chapter INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(roundNumber, book, chapter, topic))")
                db.execSQL("INSERT OR REPLACE INTO facts_topic_state_new (roundNumber, book, topic, done, updatedAt, chapter) SELECT s.roundNumber, s.book, s.topic, s.done, s.updatedAt, COALESCE(f.chapter, 0) FROM facts_topic_state s LEFT JOIN (SELECT DISTINCT book, topic, chapter FROM facts) f ON f.book = s.book AND f.topic = s.topic")
                db.execSQL("DROP TABLE facts_topic_state")
                db.execSQL("ALTER TABLE facts_topic_state_new RENAME TO facts_topic_state")
            }
        }

        /** M7 to M8. Adds independent per-round hard marks and chapter completion. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS facts_hard (factId TEXT NOT NULL, roundNumber INTEGER NOT NULL, markedAt INTEGER NOT NULL, PRIMARY KEY(factId, roundNumber))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_facts_hard_roundNumber ON facts_hard (roundNumber)")
                db.execSQL("CREATE TABLE IF NOT EXISTS facts_chapter_state (roundNumber INTEGER NOT NULL, book TEXT NOT NULL, chapter INTEGER NOT NULL, done INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(roundNumber, book, chapter))")
                db.execSQL("INSERT OR IGNORE INTO facts_hard (factId, roundNumber, markedAt) SELECT factId, 1, markedAt FROM facts_forgot")
                db.execSQL("INSERT OR REPLACE INTO facts_chapter_state (roundNumber, book, chapter, done, updatedAt) SELECT s.roundNumber, s.book, COALESCE(f.chapter, 0), s.done, s.updatedAt FROM facts_topic_state s LEFT JOIN (SELECT DISTINCT book, chapter, topic FROM facts) f ON f.book = s.book AND f.topic = s.topic WHERE s.done = 1")
            }
        }

        /** M8 to M9. Sequential read progress frontier per Facts book. */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS facts_read_progress (" +
                        "book TEXT NOT NULL, " +
                        "lastReadSortOrder INTEGER NOT NULL, " +
                        "lastReadFactId TEXT, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(book))"
                )
            }
        }

        /** M9 to M10. Per-fact studied marks; migrate from sequential frontier. */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS facts_studied (" +
                        "factId TEXT NOT NULL, " +
                        "markedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(factId))"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO facts_studied (factId, markedAt) " +
                        "SELECT f.id, COALESCE(p.updatedAt, 0) FROM facts f " +
                        "INNER JOIN facts_read_progress p ON p.book = f.book " +
                        "WHERE f.deleted = 0 AND f.sortOrder <= p.lastReadSortOrder"
                )
            }
        }

        /**
         * M10 to M11. "Seen" now means answered at least once, and seenCount counts the sessions
         * in which a question was answered. Only raises values; nothing is removed.
         */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_state ADD COLUMN answeredIds TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE questions SET seenCount = 1 WHERE seenCount < 1 AND (seen = 1 OR EXISTS " +
                        "(SELECT 1 FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId))"
                )
                db.execSQL("UPDATE questions SET seen = 1 WHERE seenCount > 0")
            }
        }

        /**
         * M11 to M12. A ✓ now belongs to a Facts round. Every existing mark becomes a round 2 mark.
         * The table is rebuilt because the primary key changes; all rows are copied first.
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS facts_studied_new (" +
                        "factId TEXT NOT NULL, " +
                        "markedAt INTEGER NOT NULL, " +
                        "roundNumber INTEGER NOT NULL, " +
                        "PRIMARY KEY(factId, roundNumber))"
                )
                db.execSQL("INSERT INTO facts_studied_new (factId, markedAt, roundNumber) SELECT factId, markedAt, 2 FROM facts_studied")
                db.execSQL("DROP TABLE facts_studied")
                db.execSQL("ALTER TABLE facts_studied_new RENAME TO facts_studied")
            }
        }


        /** M12 to M13. Only adds the right/wrong history and daily plan tables. */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `question_stats` (`bookId` INTEGER NOT NULL, `questionId` TEXT NOT NULL, " +
                        "`answered` INTEGER NOT NULL, `wrong` INTEGER NOT NULL, `recent` TEXT NOT NULL, `lastAt` INTEGER NOT NULL, " +
                        "`lastDay` INTEGER NOT NULL, `streak` INTEGER NOT NULL, `prevStreak` INTEGER NOT NULL, PRIMARY KEY(`bookId`, `questionId`))"
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `plan_meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
            }
        }

    }
}
