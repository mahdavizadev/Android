package com.mcqbooks.study.ui.study

import com.mcqbooks.study.data.repo.setUserAnswer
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
import com.mcqbooks.study.data.plan.AnswerResult
import com.mcqbooks.study.data.plan.PlanRepository
import com.mcqbooks.study.data.plan.planKey
import com.mcqbooks.study.data.plan.reason
import com.mcqbooks.study.data.plan.recordAnswer
import com.mcqbooks.study.data.plan.resultOn
import com.mcqbooks.study.data.plan.studyDay
import com.mcqbooks.study.data.session.answeredCount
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
    /** Null in manual study. */
    val plan: PlanView? = null,
    /** The key of the manual session these questions belong to. */
    val session: String = "",
)

/** What a daily plan session needs on top: several books, and why each question is there. */
data class PlanView(
    val bookDirs: Map<Long, File>,
    val bookNames: Map<Long, String>,
    /** By [planKey]. */
    val reasons: Map<String, String>,
)

/** The book id that stands for the daily plan. */
private const val PLAN_ID = -1L
private const val PLAN_SESSION = "plan"

class StudyViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val database = app.database

    val keepScreenOn: StateFlow<Boolean> = app.settings.keepScreenOn
    val haptics: StateFlow<Boolean> = app.settings.haptics
    val questionTextSize = app.settings.questionTextSize
    val autoNext: StateFlow<Boolean> = app.settings.autoNext

    private val mutableState = MutableStateFlow<StudyState?>(null)
    val state: StateFlow<StudyState?> = mutableState.asStateFlow()
    private val mutableBookProgress = MutableStateFlow(0f)
    val bookProgress: StateFlow<Float> = mutableBookProgress.asStateFlow()
    private var progressBookId: Long? = null
    private val mutableToday = MutableStateFlow<Map<String, AnswerResult>>(emptyMap())
    /** Today's right / wrong / guessed, by [planKey]. */
    val today: StateFlow<Map<String, AnswerResult>> = mutableToday.asStateFlow()
    private var statsJob: Job? = null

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
        statsJob = viewModelScope.launch {
            database.questionStatDao().observeForBook(bookId).collect { rows ->
                val day = studyDay(System.currentTimeMillis())
                mutableToday.value = rows.mapNotNull { row -> row.resultOn(day)?.let { planKey(row.bookId, row.questionId) to it } }.toMap()
            }
        }
        job = viewModelScope.launch {
            val roundNumber = SessionOptions.fromKey(sessionKey).roundNumber
            val book = database.bookDao().findById(bookId)
            if (database.studyRoundDao().find(bookId, roundNumber) == null) {
                database.studyRoundDao().upsertRound(StudyRoundEntity(bookId, roundNumber, "[]", System.currentTimeMillis()))
            }
            val session = database.sessionStateDao().find(bookId, sessionKey)
            val ids = session?.let { decodeIds(it.questionIds) }.orEmpty()
            // Position of the resume question in the full id list (removed ones included).
            val startPosition = resumeIndex(ids, session?.questionId, session?.index ?: 0)
            val bookDir = File(libraryDir(getApplication()), book?.dirName.orEmpty())
            database.questionDao().observeForBook(bookId).collect { rows ->
                mutableBookProgress.value = if (rows.isEmpty()) 0f else rows.count { it.answeredCount > 0 }.toFloat() / rows.size.toFloat()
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
                    roundNumber = roundNumber,
                    session = sessionKey,
                )
            }
        }
    }

    private val planRepository = PlanRepository(database)

    /** Opens today's plan list. Calling it again while open (rotation) does nothing. */
    fun openPlan() {
        if (opened == PLAN_ID to PLAN_SESSION) return
        close()
        opened = PLAN_ID to PLAN_SESSION
        statsJob = viewModelScope.launch {
            database.questionStatDao().observeAll().collect { rows ->
                val day = studyDay(System.currentTimeMillis())
                mutableToday.value = rows.mapNotNull { row ->
                    row.resultOn(day)?.let { planKey(row.bookId, row.questionId) to it }
                }.toMap()
            }
        }
        job = viewModelScope.launch {
            val list = planRepository.today()
            val bookIds = list.items.map { it.bookId }.distinct()
            val books = database.bookDao().all().filter { it.id in bookIds }
            val view = PlanView(
                bookDirs = books.associate { it.id to File(libraryDir(getApplication()), it.dirName) },
                bookNames = books.associate { it.id to it.name },
                reasons = list.items.associate { planKey(it.bookId, it.questionId) to it.reason() },
            )
            val order = list.items.map { planKey(it.bookId, it.questionId) }
            val saved = planRepository.position(list.day)
            var start: Int? = null
            database.planDao().observeQuestions(bookIds).collect { rows ->
                val byKey = rows.associateBy { planKey(it.bookId, it.questionId) }
                // Removed or re-imported questions are skipped, never an error.
                val items = order.mapNotNull { byKey[it]?.takeIf { row -> !row.removed } }
                val day = studyDay(System.currentTimeMillis())
                val done = items.count { row -> row.lastSeenAt?.let { studyDay(it) } == day }
                mutableBookProgress.value = if (items.isEmpty()) 0f else done.toFloat() / items.size
                val first = start ?: run {
                    // Where the user was, else the first one not answered today.
                    val at = items.indexOfFirst { planKey(it.bookId, it.questionId) == saved }
                    val open = items.indexOfFirst { row -> row.lastSeenAt?.let { studyDay(it) } != day }
                    (if (at >= 0) at else open.coerceAtLeast(0)).also { start = it }
                }
                mutableState.value = StudyState(
                    bookName = "Today",
                    bookDir = File(libraryDir(getApplication()), ""),
                    items = items,
                    startIndex = first.coerceIn(0, maxOf(0, items.lastIndex)),
                    plan = view,
                )
            }
        }
    }

    fun close() {
        job?.cancel()
        job = null
        statsJob?.cancel()
        statsJob = null
        mutableToday.value = emptyMap()
        opened = null
        mutableState.value = null
    }

    /** Remembers where the user is, for resuming. */
    fun onPage(index: Int) {
        val (bookId, sessionKey) = opened ?: return
        val question = mutableState.value?.items?.getOrNull(index) ?: return
        // Allocate a strictly increasing timestamp before launching: rapid swipes cannot
        // let a delayed older write overwrite the newest resume position.
        if (bookId == PLAN_ID) {
            viewModelScope.launch { planRepository.savePosition(studyDay(System.currentTimeMillis()), planKey(question.bookId, question.questionId)) }
            return
        }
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
        val manualRound = opened?.takeIf { it.first != PLAN_ID }?.second?.let { SessionOptions.fromKey(it).roundNumber }
        viewModelScope.launch {
            database.withTransaction {
                val roundNumber = manualRound ?: database.studyRoundDao().latest(question.bookId)?.roundNumber ?: 1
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

    /**
     * The only way a question counts as seen: an option or "Show answer" was tapped.
     * The answered count rises once per session, however often it is tapped.
     */
    fun markAnswered(question: QuestionEntity) {
        val (bookId, sessionKey) = opened ?: return
        if (bookId == PLAN_ID) {
            markPlanAnswered(question)
            return
        }
        val roundNumber = SessionOptions.fromKey(sessionKey).roundNumber
        viewModelScope.launch {
            database.withTransaction {
                val now = System.currentTimeMillis()
                database.studyRoundDao().insertVisit(
                    RoundVisitEntity(question.bookId, roundNumber, question.questionId, now),
                )
                val session = database.sessionStateDao().find(bookId, sessionKey) ?: return@withTransaction
                val answered = decodeIds(session.answeredIds)
                if (question.questionId !in answered) {
                    database.questionDao().markSeen(question.bookId, question.questionId, now)
                    database.sessionStateDao().setAnswered(bookId, sessionKey, encodeIds(answered + question.questionId))
                }
            }
        }
    }

    /** A plan answer counts in the book's current round, once per study day. */
    private fun markPlanAnswered(question: QuestionEntity) {
        viewModelScope.launch {
            database.withTransaction {
                val now = System.currentTimeMillis()
                val rounds = database.studyRoundDao()
                val round = rounds.latest(question.bookId)
                    ?: StudyRoundEntity(question.bookId, 1, "[]", now).also { rounds.upsertRound(it) }
                rounds.insertVisit(RoundVisitEntity(question.bookId, round.roundNumber, question.questionId, now))
                val row = database.questionDao().find(question.bookId, question.questionId) ?: return@withTransaction
                if (row.lastSeenAt?.let { studyDay(it) } != studyDay(now)) {
                    database.questionDao().markSeen(question.bookId, question.questionId, now)
                }
            }
        }
    }

    /** Saves right / wrong. [correction] marks the user's own button, which replaces today's result. */
    fun grade(question: QuestionEntity, result: AnswerResult, correction: Boolean = false) {
        viewModelScope.launch {
            database.withTransaction {
                val dao = database.questionStatDao()
                val now = System.currentTimeMillis()
                recordAnswer(
                    dao.find(question.bookId, question.questionId), question.bookId, question.questionId,
                    result, now, studyDay(now), correction,
                )?.let { dao.upsert(it) }
            }
        }
    }

    /** Saves or corrects the answer key chosen by the user; it persists across all rounds. */
    fun setAnswerLabel(question: QuestionEntity, label: String) {
        viewModelScope.launch {
            database.withTransaction { database.questionDao().setUserAnswer(question.bookId, question.questionId, label) }
        }
    }

    /** Takes a question out of the book (or puts it back). Numbers are recomputed by the repository. */
    fun setRemoved(question: QuestionEntity, removed: Boolean) {
        viewModelScope.launch {
            app.library.setRemoved(question.bookId, question.questionId, removed)
        }
    }
}
