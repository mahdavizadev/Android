package com.mcqbooks.study

import android.app.Application
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.importer.ImportManager
import com.mcqbooks.study.data.facts.FactsRepository
import com.mcqbooks.study.data.progress.ProgressStore
import com.mcqbooks.study.data.repo.LibraryRepository
import com.mcqbooks.study.data.repo.LibraryRepositoryImpl
import com.mcqbooks.study.data.settings.Settings
import com.mcqbooks.study.engine.ExtractionEngine

/** Holds the few app-wide objects (a manual container, no DI framework). */
class McqApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReportStore.install(this)
    }

    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val importManager: ImportManager by lazy { ImportManager(this, database) }
    val progressStore: ProgressStore by lazy { ProgressStore(this, database) }
    val facts: FactsRepository by lazy { FactsRepository(this, database) }
    val exams by lazy { com.mcqbooks.study.data.exam.ExamStore(java.io.File(filesDir, "exams")) }
    val settings: Settings by lazy { Settings(this) }
    val library: LibraryRepository by lazy { LibraryRepositoryImpl(this, database) }
    val engine: ExtractionEngine by lazy { ExtractionEngine(this, database, library) }
}
