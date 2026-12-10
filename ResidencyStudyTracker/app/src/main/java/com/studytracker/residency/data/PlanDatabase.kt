package com.studytracker.residency.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {

    // ---- revisions -------------------------------------------------------
    @Query("SELECT * FROM plan_revision WHERE id = :id")
    fun observeRevision(id: Int): Flow<RevisionEntity?>

    @Query("SELECT * FROM plan_revision WHERE id = :id")
    suspend fun getRevision(id: Int): RevisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRevision(e: RevisionEntity)

    // ---- config reads ----------------------------------------------------
    @Query("SELECT * FROM plan_settings WHERE id = 1")
    suspend fun getSettings(): SettingsEntity?

    @Query("SELECT * FROM plan_groups ORDER BY id")
    suspend fun getGroups(): List<GroupEntity>

    @Query("SELECT * FROM plan_rounds ORDER BY id")
    suspend fun getRounds(): List<RoundEntity>

    @Query("SELECT * FROM plan_mocks ORDER BY date")
    suspend fun getMocks(): List<MockDateEntity>

    @Query("SELECT * FROM plan_segments ORDER BY position")
    suspend fun getSegments(): List<SegmentEntity>

    @Query("SELECT * FROM plan_subjects ORDER BY position")
    suspend fun getSubjects(): List<SubjectEntity>

    @Query("SELECT * FROM plan_aliases ORDER BY alias")
    suspend fun getAliases(): List<AliasEntity>

    @Query("SELECT * FROM plan_exams ORDER BY id")
    suspend fun getExams(): List<ExamEntity>

    // ---- config writes ---------------------------------------------------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSettings(e: SettingsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putGroups(list: List<GroupEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRounds(list: List<RoundEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMocks(list: List<MockDateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSegments(list: List<SegmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSubjects(list: List<SubjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAliases(list: List<AliasEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putExams(list: List<ExamEntity>)

    @Query("DELETE FROM plan_groups")
    suspend fun clearGroups()

    @Query("DELETE FROM plan_rounds")
    suspend fun clearRounds()

    @Query("DELETE FROM plan_mocks")
    suspend fun clearMocks()

    @Query("DELETE FROM plan_segments")
    suspend fun clearSegments()

    @Query("DELETE FROM plan_subjects")
    suspend fun clearSubjects()

    @Query("DELETE FROM plan_aliases")
    suspend fun clearAliases()

    @Query("DELETE FROM plan_exams")
    suspend fun clearExams()

    @Query("UPDATE plan_exams SET done = :done WHERE id = :id")
    suspend fun setExamDone(id: Int, done: Boolean)

    @Query("UPDATE plan_exams SET score = :score WHERE id = :id")
    suspend fun setExamScore(id: Int, score: String?)

    // ---- log -------------------------------------------------------------
    @Query("SELECT * FROM log_days ORDER BY date")
    suspend fun getLogDays(): List<LogDayEntity>

    @Query("SELECT * FROM log_entries ORDER BY date, position")
    suspend fun getLogEntries(): List<LogEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLogDays(list: List<LogDayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLogEntries(list: List<LogEntryEntity>)

    @Query("DELETE FROM log_days")
    suspend fun clearLogDays()

    @Query("DELETE FROM log_entries")
    suspend fun clearLogEntries()

    @Query("DELETE FROM log_days WHERE date = :date")
    suspend fun deleteLogDay(date: String)

    @Query("DELETE FROM log_entries WHERE date = :date")
    suspend fun deleteLogEntries(date: String)
}

@Database(
    entities = [
        SettingsEntity::class,
        GroupEntity::class,
        RoundEntity::class,
        MockDateEntity::class,
        SegmentEntity::class,
        SubjectEntity::class,
        AliasEntity::class,
        ExamEntity::class,
        LogDayEntity::class,
        LogEntryEntity::class,
        RevisionEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class PlanDatabase : RoomDatabase() {
    abstract fun dao(): PlanDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_settings ADD COLUMN ankiDoneSubjects TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_settings ADD COLUMN paceMode TEXT NOT NULL DEFAULT 'GROUPS'")

                // Expand existing users' subject list without touching their entered page counts.
                db.execSQL("UPDATE plan_subjects SET name = 'Orthopedics' WHERE name = 'Ortho' AND NOT EXISTS (SELECT 1 FROM plan_subjects WHERE name = 'Orthopedics')")
                db.execSQL("UPDATE log_entries SET subject = 'Orthopedics' WHERE subject = 'Ortho'")
                db.execSQL("UPDATE plan_subjects SET name = 'Neurology' WHERE name = 'Neuro' AND NOT EXISTS (SELECT 1 FROM plan_subjects WHERE name = 'Neurology')")
                db.execSQL("UPDATE log_entries SET subject = 'Neurology' WHERE subject = 'Neuro'")

                val additions = listOf(
                    "Hematology" to "B", "Gyneco 1" to "B", "Gyneco 2" to "B",
                    "Pediatrics 1" to "B", "Pediatrics 2" to "B", "Pediatrics 3" to "B",
                    "Radiology" to "B", "Pharmacology" to "B", "Ophthalmology" to "B",
                    "Epidemiology" to "B", "ENT" to "B", "Dermatology" to "B",
                    "Surgery 1" to "B", "Surgery 2" to "B", "Surgery 3" to "B",
                    "GI" to "B", "Infectious Diseases" to "B"
                )
                var position = 100
                for ((name, group) in additions) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO plan_subjects (name, position, groupId, pages) VALUES (?, ?, ?, NULL)",
                        arrayOf(name, position++, group)
                    )
                }
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_settings ADD COLUMN themePalette TEXT NOT NULL DEFAULT 'ROUNDS'")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE plan_settings SET themePalette = 'CLAUDE' WHERE themePalette = 'ROUNDS'")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_mocks ADD COLUMN excludedDays REAL NOT NULL DEFAULT 1.0")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE log_days ADD COLUMN rapidReviewDone INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE log_days ADD COLUMN testDone INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): PlanDatabase =
            Room.databaseBuilder(context.applicationContext, PlanDatabase::class.java, "residency_plan.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
