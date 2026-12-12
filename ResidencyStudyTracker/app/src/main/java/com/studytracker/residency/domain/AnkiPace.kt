package com.studytracker.residency.domain

/**
 * Pace monitor for Anki new cards. Pure Kotlin: no Android classes, so it is unit tested.
 *
 * A "card" in the pace target (e.g. 100 cards / 15 min) is a NEW card that is finished for today:
 * answered Easy straight away, or taken through the learning steps until it leaves the Learning queue.
 */
data class PaceConfig(
    val targetCards: Int = 100,
    val blockMinutes: Int = 15,
    /** No answer for this long = a break; the clocks stop until the next answer. */
    val idlePauseSeconds: Int = 90,
    /** The per-card timer says "move on" at this multiple of the per-card budget. */
    val moveOnFactor: Double = 3.0,
    /** "Behind" means at least this many cards behind the straight-line pace. */
    val behindCards: Int = 3
) {
    val blockSeconds: Int get() = blockMinutes * 60
    val secondsPerCard: Double get() = blockSeconds.toDouble() / targetCards
}

/** What AnkiDroid says right now for the selected decks (suspended and buried cards excluded). */
data class DeckSnapshot(
    /** Sum of the review counters of all cards; goes up by one for every answer. */
    val totalReps: Long,
    /** Cards still in the New queue. */
    val newCount: Int,
    /** Cards in the Learning queue (new cards on their learning steps). */
    val learningCount: Int,
    /** IDs of new cards currently in learning; distinguishes simultaneous graduation/introduction. */
    val learningCardIds: Set<Long> = emptySet(),
    /** True only when the provider supplied card type, allowing new-learning cards to be identified. */
    val learningIdentityAvailable: Boolean = false
)

enum class CardTimerState { RELAXED, TIGHT, OVER, MOVE_ON }
enum class Trend { AHEAD, ON_TRACK, BEHIND }

data class PaceState(
    val paused: Boolean,
    val autoPaused: Boolean,
    val blockFinished: Boolean,
    val completed: Int,
    val pendingLearning: Int,
    val newLeft: Int,
    val target: Int,
    val elapsedSeconds: Int,
    val blockSeconds: Int,
    /** Seconds left on the current card; negative once over budget. */
    val cardRemainingSeconds: Double,
    val cardBudgetSeconds: Double,
    val cardState: CardTimerState,
    /** Completed minus where a perfectly even pace would be right now. */
    val deltaCards: Double,
    val trend: Trend,
    /** Cards finished by the end of the block at the current rate, or null while it is too early to say. */
    val projected: Int?,
    val answers: Int
)

class PaceTracker(val config: PaceConfig) {
    private var lastNowMs = 0L
    private var activeMs = 0L
    private var cardMs = 0L
    private var manualPause = false
    private var autoPause = false
    private var finished = false

    private var prev: DeckSnapshot? = null
    private var introduced = 0
    private var oldLearning = 0
    private var oldLearningIds: Set<Long> = emptySet()
    private var learningIdentityAvailable = false
    private var completed = 0
    private var pending = 0
    private var answers = 0
    private var newLeft = 0
    private var cardBudget = config.secondsPerCard
    /** Times of answer-button taps not yet confirmed by a database reading. */
    private val signals = ArrayDeque<Long>()

    /**
     * Time for the next card: what is left on the clock divided by the cards still to finish,
     * kept between 60% and 130% of the base time so it never turns into panic or drifting.
     * Fixed while a card is on screen, so the countdown never jumps.
     */
    private fun refreshBudget() {
        val base = config.secondsPerCard
        val left = config.targetCards - completed
        cardBudget = if (finished || left <= 0) base else {
            val timeLeft = config.blockSeconds - activeMs / 1000.0
            (timeLeft / left).coerceIn(base * 0.6, base * 1.3)
        }
    }

    /** Begin (or begin the next) block from the current state of the decks. */
    fun start(nowMs: Long, snapshot: DeckSnapshot?) {
        lastNowMs = nowMs
        activeMs = 0
        cardMs = 0
        manualPause = false
        autoPause = false
        finished = false
        signals.clear()
        introduced = 0
        completed = 0
        pending = 0
        answers = 0
        prev = snapshot
        oldLearning = snapshot?.learningCount ?: 0
        oldLearningIds = snapshot?.learningCardIds.orEmpty()
        learningIdentityAvailable = snapshot?.learningIdentityAvailable == true
        newLeft = snapshot?.newCount ?: 0
        refreshBudget()
    }

    /**
     * Another deck joined the monitored set (you moved to a new sub-deck). [b] is that deck's reading
     * from before your first answer in it, so those answers are counted exactly.
     */
    fun addBaseline(b: DeckSnapshot) {
        val p = prev
        if (p == null) {
            prev = b
            oldLearning = b.learningCount
            oldLearningIds = b.learningCardIds
            learningIdentityAvailable = b.learningIdentityAvailable
            newLeft = b.newCount
        } else {
            prev = DeckSnapshot(p.totalReps + b.totalReps, p.newCount + b.newCount, p.learningCount + b.learningCount)
            oldLearning += b.learningCount
            oldLearningIds = oldLearningIds + b.learningCardIds
            learningIdentityAvailable = learningIdentityAvailable || b.learningIdentityAvailable
        }
    }

    fun setManualPause(nowMs: Long, value: Boolean) {
        advance(nowMs)
        manualPause = value
        if (!value) { autoPause = false; cardMs = 0; refreshBudget() }
    }

    /** Screen turned off or similar: stop the clocks until the next answer. */
    fun breakNow(nowMs: Long) {
        advance(nowMs)
        autoPause = true
        cardMs = 0
    }

    /** Screen back on: give the current card a fresh timer. */
    fun resumeFromBreak(nowMs: Long) {
        advance(nowMs)
        autoPause = false
        cardMs = 0
        refreshBudget()
    }

    fun isManuallyPaused(): Boolean = manualPause

    fun advance(nowMs: Long) {
        val dt = (nowMs - lastNowMs).coerceAtLeast(0)
        lastNowMs = nowMs
        if (finished || manualPause || autoPause) return
        activeMs += dt
        cardMs += dt
        if (cardMs > config.idlePauseSeconds * 1000L) {
            // The person walked away: do not count the idle time at all.
            activeMs = (activeMs - cardMs).coerceAtLeast(0)
            cardMs = 0
            autoPause = true
            return
        }
        val blockMs = config.blockSeconds * 1000L
        if (activeMs >= blockMs) {
            activeMs = blockMs
            finished = true
        }
    }

    /**
     * An answer button was tapped just now (reported by the accessibility service): reset the card
     * timer immediately instead of waiting for the database to show the answer.
     */
    fun onAnswerSignal(nowMs: Long) {
        advance(nowMs)
        if (finished) return
        cardMs = 0
        autoPause = false
        signals.addLast(nowMs)
    }

    /** Feed a fresh reading from AnkiDroid. */
    fun onSnapshot(nowMs: Long, snapshot: DeckSnapshot) {
        advance(nowMs)
        val p = prev
        if (p == null) {
            prev = snapshot
            oldLearning = snapshot.learningCount
            oldLearningIds = snapshot.learningCardIds
            learningIdentityAvailable = snapshot.learningIdentityAvailable
            newLeft = snapshot.newCount
            return
        }
        if (finished) {
            prev = snapshot
            newLeft = snapshot.newCount
            return
        }
        val dReps = snapshot.totalReps - p.totalReps
        if (dReps > 0) {
            answers += dReps.toInt()
            // Answers we already reacted to by tap must not reset the timer a second time.
            while (signals.isNotEmpty() && nowMs - signals.first() > 5_000) signals.removeFirst()
            var unsignalled = dReps.toInt()
            while (unsignalled > 0 && signals.isNotEmpty()) { signals.removeFirst(); unsignalled-- }
            if (unsignalled > 0) cardMs = 0 // answered by gesture or keyboard, no tap seen
            autoPause = false
            // Siblings buried by Anki also leave the New queue, so never count more than one per answer.
            val drop = p.newCount - snapshot.newCount
            if (drop > 0) introduced += minOf(drop.toLong(), dReps).toInt()
        } else if (dReps < 0) {
            // Undo
            answers = (answers + dReps.toInt()).coerceAtLeast(0)
            cardMs = 0
            val rise = snapshot.newCount - p.newCount
            if (rise > 0) introduced = (introduced - rise).coerceAtLeast(0)
        }
        // Learning cards left over from earlier days are not ours; once they leave, forget them.
        oldLearning = minOf(oldLearning, snapshot.learningCount)
        learningIdentityAvailable = learningIdentityAvailable || snapshot.learningIdentityAvailable
        pending = if (learningIdentityAvailable) {
            snapshot.learningCardIds.count { it !in oldLearningIds }
        } else {
            // Compatibility fallback for providers that do not expose card type/identity.
            (snapshot.learningCount - oldLearning).coerceAtLeast(0)
        }
        val raw = (introduced - pending).coerceAtLeast(0)
        completed = if (dReps < 0) raw else maxOf(completed, raw)
        newLeft = snapshot.newCount
        prev = snapshot
        if (dReps != 0L) refreshBudget()
    }

    fun state(): PaceState {
        val budget = cardBudget
        val remaining = budget - cardMs / 1000.0
        val cardState = when {
            remaining > budget * 0.35 -> CardTimerState.RELAXED
            remaining > 0 -> CardTimerState.TIGHT
            remaining > -(config.moveOnFactor - 1) * budget -> CardTimerState.OVER
            else -> CardTimerState.MOVE_ON
        }
        val elapsedSec = activeMs / 1000.0
        val expected = config.targetCards * elapsedSec / config.blockSeconds
        val delta = completed - expected
        val trend = when {
            delta >= 2 -> Trend.AHEAD
            delta <= -config.behindCards -> Trend.BEHIND
            else -> Trend.ON_TRACK
        }
        val projected = if (elapsedSec >= 30) (completed / elapsedSec * config.blockSeconds).toInt() else null
        return PaceState(
            paused = manualPause,
            autoPaused = autoPause,
            blockFinished = finished,
            completed = completed,
            pendingLearning = pending,
            newLeft = newLeft,
            target = config.targetCards,
            elapsedSeconds = elapsedSec.toInt(),
            blockSeconds = config.blockSeconds,
            cardRemainingSeconds = remaining,
            cardBudgetSeconds = budget,
            cardState = cardState,
            deltaCards = delta,
            trend = trend,
            projected = projected,
            answers = answers
        )
    }
}

/**
 * Decides when a (single, short) vibration is allowed. Quiet mode never vibrates.
 * Gentle: at most once per card, never more often than the cooldown, and only when it helps:
 * the card went over budget while you are behind pace, or you have sat on a card far too long.
 */
class NudgePolicy(private val gentle: Boolean, private val cooldownMs: Long = 25_000) {
    private var lastNudgeAt = Long.MIN_VALUE / 2
    private var nudgedThisCard = false
    private var lastAnswers = -1

    fun shouldNudge(nowMs: Long, s: PaceState): Boolean {
        if (s.answers != lastAnswers) { lastAnswers = s.answers; nudgedThisCard = false }
        if (!gentle || s.paused || s.autoPaused || s.blockFinished || nudgedThisCard) return false
        if (nowMs - lastNudgeAt < cooldownMs) return false
        val fire = s.cardState == CardTimerState.MOVE_ON ||
            (s.cardState == CardTimerState.OVER && s.trend == Trend.BEHIND)
        if (fire) { lastNudgeAt = nowMs; nudgedThisCard = true }
        return fire
    }
}

data class FocusResult(
    /** Combined reading of the decks you are studying, or null until your first answer is seen. */
    val snapshot: DeckSnapshot?,
    /** Reading from before your first answer in decks that just joined the focus. */
    val addedBaseline: DeckSnapshot?
)

/**
 * Works out which of the chosen (sub-)decks you are really studying, by watching which decks' review
 * counters go up in full scans. Only those decks need to be read between scans, which is much faster
 * than reading every card of a 50k collection. The set only grows during a session, so switching to
 * another sub-deck (or studying the parent deck) is handled without losing any counts.
 */
class DeckFocus {
    var focus: Set<Long> = emptySet()
        private set
    private var lastScan: Map<Long, DeckSnapshot> = emptyMap()

    fun onFullScan(scan: Map<Long, DeckSnapshot>): FocusResult {
        val prevScan = lastScan
        lastScan = scan
        val active = scan.filter { (id, s) -> prevScan[id]?.let { s.totalReps > it.totalReps } == true }.keys
        val added = active - focus
        val baseline = if (added.isEmpty()) null else sum(prevScan, added)
        focus = focus + added
        return FocusResult(if (focus.isEmpty()) null else sum(scan, focus), baseline)
    }

    /** Use every deck from now on (the fallback when only whole-collection reads are possible). */
    fun useAll(scan: Map<Long, DeckSnapshot>): FocusResult {
        val first = focus.isEmpty()
        focus = scan.keys
        lastScan = scan
        return FocusResult(sum(scan, focus), if (first) sum(scan, focus) else null)
    }

    companion object {
        fun sum(m: Map<Long, DeckSnapshot>, ids: Set<Long>): DeckSnapshot {
            var r = 0L; var n = 0; var l = 0
            val learningIds = linkedSetOf<Long>()
            var identityAvailable = ids.isNotEmpty()
            for (id in ids) m[id]?.let {
                r += it.totalReps; n += it.newCount; l += it.learningCount
                learningIds += it.learningCardIds
                identityAvailable = identityAvailable && it.learningIdentityAvailable
            }
            return DeckSnapshot(r, n, l, learningIds, identityAvailable)
        }
    }
}
