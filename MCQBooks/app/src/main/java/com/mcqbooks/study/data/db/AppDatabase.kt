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
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun questionDao(): QuestionDao
    abstract fun sessionStateDao(): SessionStateDao
    abstract fun chapterMetaDao(): ChapterMetaDao
    abstract fun studyRoundDao(): StudyRoundDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "mcq.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
                // Preserve resumable sessions while adding the round dimension to their keys.
                db.execSQL("UPDATE `session_state` SET `mode` = `mode` || ';d=1'")
                // Preserve the installed user's existing state as round-one history.
                db.execSQL("INSERT OR IGNORE INTO `study_rounds` (`bookId`, `roundNumber`, `scopeQuestionIds`, `startedAt`, `completedAt`) SELECT b.id, 1, '[]', b.importedAt, NULL FROM books b")
                db.execSQL("INSERT OR IGNORE INTO `round_visits` (`bookId`, `roundNumber`, `questionId`, `visitedAt`) SELECT bookId, 1, questionId, COALESCE(lastSeenAt, 0) FROM questions WHERE seen = 1")
                db.execSQL("INSERT INTO `star_events` (`bookId`, `questionId`, `roundNumber`, `starred`, `changedAt`) SELECT bookId, questionId, 1, 1, COALESCE(lastSeenAt, 0) FROM questions WHERE starred = 1")
            }
        }
    }
}
