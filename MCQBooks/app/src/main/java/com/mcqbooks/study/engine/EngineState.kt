package com.mcqbooks.study.engine

/** What the engine is doing right now. Observed by the UI and by the service notification. */
sealed interface EngineState {
    data object Idle : EngineState
    data class Running(val bookName: String, val page: Int, val pageCount: Int, val questions: Int) : EngineState
    data class Finished(val bookName: String, val bookId: Long, val questions: Int, val chapterMapWarning: String? = null) : EngineState
    data class Failed(val bookName: String, val log: String, val reason: FailReason = FailReason.Error) : EngineState
}

/**
 * Why a job did not succeed. The two NoQuestions reasons are not crashes: the scan ran to the end
 * but detected nothing, and [log] then holds the extractor's diagnostic report.
 */
enum class FailReason {
    Error,

    /** New import: the book was kept in the library (0 questions) together with its source. */
    NoQuestionsKept,

    /** Re-cut: nothing was replaced, the existing book is exactly as it was. */
    NoQuestionsUnchanged,
}

/** Result of cutting one question by hand. Paths are relative to the book folder. */
data class ManualCut(
    val id: String,
    val imagePath: String,
    val answerLabel: String?,
    val answerImagePath: String?,
)

/** Pure state transitions, kept free of Android so they can be unit tested. */
internal object EngineTransitions {
    const val LOG_LIMIT = 3000

    /** A new job may start unless one is running. Returns the new state, or null when busy. */
    fun start(current: EngineState, bookName: String): EngineState? =
        if (current is EngineState.Running) null else EngineState.Running(bookName, 0, 0, 0)

    fun rename(current: EngineState, bookName: String): EngineState =
        if (current is EngineState.Running) current.copy(bookName = bookName) else current

    fun progress(current: EngineState, page: Int, total: Int, questions: Int): EngineState =
        if (current is EngineState.Running) {
            current.copy(
                page = page.coerceAtLeast(0),
                pageCount = total.coerceAtLeast(0),
                questions = questions.coerceAtLeast(0),
            )
        } else {
            current
        }

    fun finish(current: EngineState, bookId: Long, questions: Int, chapterMapWarning: String? = null): EngineState =
        if (current is EngineState.Running) EngineState.Finished(current.bookName, bookId, questions, chapterMapWarning) else current

    fun fail(current: EngineState, log: String, reason: FailReason = FailReason.Error): EngineState =
        if (current is EngineState.Running) EngineState.Failed(current.bookName, trimLog(log), reason) else current

    fun cancelled(current: EngineState): EngineState =
        if (current is EngineState.Running) EngineState.Idle else current

    /** Closes a result card. A running job cannot be dismissed. */
    fun dismiss(current: EngineState): EngineState =
        if (current is EngineState.Running) current else EngineState.Idle

    fun trimLog(log: String): String = if (log.length <= LOG_LIMIT) log else log.takeLast(LOG_LIMIT)
}
