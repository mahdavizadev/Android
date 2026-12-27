package com.mcqbooks.study.ui.study

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StudyRoundEntity
import com.mcqbooks.study.data.db.RoundVisitEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.data.session.decodeIds
import com.mcqbooks.study.data.session.resumeIndex
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.encodeIds
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StudyState(
    val bookName: String,
    val bookDir: File,
    /** The session's questions in order, with their current star and seen values. Removed ones are left out. */
    val items: List<QuestionEntity>,
    val startIndex: Int,
    val roundNumber: Int = 1,
)

class StudyViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val database = app.database

    val keepScreenOn: StateFlow<Boolean> = app.settings.keepScreenOn
    val haptics: StateFlow<Boolean> = app.settings.haptics
    val questionTextSize = app.settings.questionTextSize

    private val mutableState = MutableStateFlow<StudyState?>(null)
    val state: StateFlow<StudyState?> = mutableState.asStateFlow()
    private val mutableBookProgress = MutableStateFlow(0f)
    val bookProgress: StateFlow<Float> = mutableBookProgress.asStateFlow()
    private var progressBookId: Long? = null

    private var opened: Pair<Long, String>? = null
    private var job: Job? = null
    private var lastPositionWriteAt: Long = 0L

    /** Loads a saved session. Calling it again for the same one (rotation) does nothing. */
    fun open(bookId: Long, sessionKey: String) {
        if (opened == bookId to sessionKey) return
        close()
        if (progressBookId != bookId) {
            mutableBookProgress.value = 0f
            progressBookId = bookId
        }
        opened = bookId to sessionKey
        job = viewModelScope.launch {
            val roundNumber = SessionOptions.fromKey(sessionKey).roundNumber
            val book = database.bookDao().findById(bookId)
            val allQuestions = database.questionDao().forBook(bookId)
            val existingRound = database.studyRoundDao().find(bookId, roundNumber)
            if (existingRound == null || (roundNumber == 1 && com.mcqbooks.study.data.session.decodeIds(existingRound.scopeQuestionIds).isEmpty())) {
                val allIds = if (existingRound == null) {
                    com.mcqbooks.study.data.session.selectRoundQuestionIds(allQuestions, roundNumber, app.settings.roundStudySettings.value)
                } else allQuestions.map { it.questionId }
                database.studyRoundDao().upsertRound(
                    StudyRoundEntity(bookId, roundNumber, encodeIds(allIds), existingRound?.startedAt ?: System.currentTimeMillis(), existingRound?.completedAt),
                )
            }
            database.withTransaction { advanceRoundIfComplete(bookId, roundNumber) }
            val session = database.sessionStateDao().find(bookId, sessionKey)
            val ids = session?.let { decodeIds(it.questionIds) }.orEmpty()
            // Position of the resume question in the full id list (removed ones included).
            val startPosition = resumeIndex(ids, session?.questionId, session?.index ?: 0)
            val bookDir = File(libraryDir(getApplication()), book?.dirName.orEmpty())
            database.questionDao().observeForBook(bookId).collect { rows ->
                mutableBookProgress.value = if (rows.isEmpty()) 0f else rows.count { it.seen || it.seenCount > 0 }.toFloat() / rows.size.toFloat()
                val byId = rows.associateBy { it.questionId }
                // A question removed after the session was made is skipped, never an error.
                val visible = ids.withIndex().mapNotNull { (position, id) ->
                    val row = byId[id]
                    if (row == null || row.removed) null else position to row
                }
                val items = visible.map { it.second }
                val first = visible.indexOfFirst { it.first >= startPosition }
                mutableState.value = StudyState(
                    bookName = book?.name.orEmpty(),
                    bookDir = bookDir,
                    items = items,
                    startIndex = if (first >= 0) first else maxOf(0, items.lastIndex),
                )
            }
        }
    }

    fun close() {
        job?.cancel()
        job = null
        opened = null
        mutableState.value = null
    }

    /** Remembers where the user is, for resuming. */
    fun onPage(index: Int) {
        val (bookId, sessionKey) = opened ?: return
        val question = mutableState.value?.items?.getOrNull(index) ?: return
        // Allocate a strictly increasing timestamp before launching: rapid swipes cannot
        // let a delayed older write overwrite the newest resume position.
        val writeAt = maxOf(System.currentTimeMillis(), lastPositionWriteAt + 1L)
        lastPositionWriteAt = writeAt
        viewModelScope.launch {
            database.sessionStateDao().updatePosition(
                bookId,
                sessionKey,
                index,
                question.questionId,
                writeAt,
            )
        }
    }

    fun toggleStar(question: QuestionEntity) {
        val roundNumber = opened?.second?.let { SessionOptions.fromKey(it).roundNumber } ?: 1
        viewModelScope.launch {
            database.withTransaction {
                val dao = database.questionDao()
                val current = dao.find(question.bookId, question.questionId) ?: return@withTransaction
                val starred = !current.starred
                if (starred) dao.addStarHit(question.bookId, question.questionId)
                else dao.clearStar(question.bookId, question.questionId)
                database.studyRoundDao().insertStarEvent(
                    StarEventEntity(bookId = question.bookId, questionId = question.questionId,
                        roundNumber = roundNumber, starred = starred, changedAt = System.currentTimeMillis()),
                )
            }
        }
    }

    fun markSeen(question: QuestionEntity) {
        val roundNumber = opened?.second?.let { SessionOptions.fromKey(it).roundNumber } ?: 1
        viewModelScope.launch {
            database.withTransaction {
                val now = System.currentTimeMillis()
                val inserted = database.studyRoundDao().insertVisit(
                    RoundVisitEntity(question.bookId, roundNumber, question.questionId, now),
                )
                // Reopening/revealing the same card again in this round does not add another visit.
                if (inserted != -1L) {
                    database.questionDao().markSeen(question.bookId, question.questionId, now)
                }
                advanceRoundIfComplete(question.bookId, roundNumber, now)
            }
        }
    }


    private suspend fun advanceRoundIfComplete(bookId: Long, roundNumber: Int, now: Long = System.currentTimeMillis()) {
        val rounds = database.studyRoundDao()
        val round = rounds.find(bookId, roundNumber) ?: return
        if (round.completedAt != null) return
        val questions = database.questionDao().forBook(bookId)
        val activeIds = questions.map { it.questionId }.toSet()
        val scope = com.mcqbooks.study.data.session.decodeIds(round.scopeQuestionIds).filter { it in activeIds }
        if (scope.isEmpty()) return
        val visitedInScope = rounds.visitedIds(bookId, roundNumber).toSet().intersect(scope.toSet()).size
        if (visitedInScope < scope.size) return
        rounds.upsertRound(round.copy(scopeQuestionIds = encodeIds(scope), completedAt = now))

        // The next round is prepared immediately, but the current saved session remains intact.
        if (rounds.find(bookId, roundNumber + 1) == null) {
            val chapterSet = questions.filter { it.questionId in scope }.map { it.chapter }.toSet()
            val population = questions.filter { chapterSet.isEmpty() || it.chapter in chapterSet }
            val nextScope = com.mcqbooks.study.data.session.selectRoundQuestionIds(population, roundNumber + 1, app.settings.roundStudySettings.value)
            val selected = nextScope.toSet()
            database.questionDao().upsert(population.filter { it.questionId in selected }.map { it.copy(seen = false) })
            rounds.upsertRound(StudyRoundEntity(bookId, roundNumber + 1, encodeIds(nextScope), now))
        }
    }

    /** Saves or corrects the answer key chosen by the user; it persists across all rounds. */
    fun setAnswerLabel(question: QuestionEntity, label: String) {
        viewModelScope.launch {
            database.questionDao().setAnswerLabel(question.bookId, question.questionId, label)
        }
    }

    /** Takes a question out of the book (or puts it back). Numbers are recomputed by the repository. */
    fun setRemoved(question: QuestionEntity, removed: Boolean) {
        viewModelScope.launch {
            app.library.setRemoved(question.bookId, question.questionId, removed)
        }
    }
}
