package com.lamboorg.stickycards.study

import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardState
import com.lamboorg.stickycards.data.DAY_MS
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.localDay
import com.lamboorg.stickycards.data.StudyMode
import kotlin.math.ceil
import kotlin.random.Random

enum class Answer { WRONG, RIGHT, PERFECT }

data class SrsConfig(
    /** Days to wait after reaching each colour: red, orange, yellow, light green, green. Cumulative 1+3+9+30. */
    val intervals: List<Int> = listOf(0, 1, 3, 9, 30),
    /** How many new red stickies come into play per session/round (the "red slider"). */
    val newPerSession: Int = 10,
    /** Sticky mode: bring greens back after this many days (0 = never). */
    val recycleGreenDays: Int = 0,
    val mostIncorrectFirst: Boolean = true,
    /** Pass = -1: "don't know" moves one colour back instead of straight to red. */
    val passMinusOne: Boolean = false,
)

/**
 * The two study modes.
 *
 * STICKY (StickyStudy's own mode): a finish line. It works progressively through the deck in rounds:
 * red stickies you've already missed come first and loop until you make progress; new reds are only
 * introduced while there are fewer problem reds than the red slider allows. Every right answer moves a
 * sticky one colour towards green, so the deck is done when everything is green. Set a goal date and it
 * tells you how many right answers you need per day.
 *
 * SRS: an endless learn-and-review cycle. Each colour has a waiting time before the sticky is due again
 * (1, 3, 9, 30 days by default), and a session asks only what is due plus a few new reds.
 */
object Scheduler {
    const val ROUND = 30

    fun answer(st: CardState, a: Answer, now: Long, cfg: SrsConfig, redCount: Int) {
        val before = st.level
        st.seen = true
        st.lastAsked = now
        when (a) {
            Answer.WRONG -> {
                st.wrong++
                st.streak = 0
                // Pass = -1 is ignored while the deck has fewer than 10 reds; with no reds left it applies anyway.
                val minusOne = if (cfg.passMinusOne) redCount >= 10 else redCount == 0
                st.level = if (minusOne) (st.level - 1).coerceAtLeast(0) else 0
            }
            Answer.RIGHT -> {
                st.right++
                st.streak++
                st.level = (st.level + 1).coerceAtMost(4)
            }
            Answer.PERFECT -> {
                st.right++
                st.streak++
                st.level = 4
            }
        }
        if (st.level == 4 && before < 4) st.greenAt = now
        st.due = now + cfg.intervals.getOrElse(st.level) { 30 } * DAY_MS
    }

    fun isDue(st: CardState?, now: Long): Boolean = st != null && st.seen && st.due <= now

    fun dueCount(deck: Deck, now: Long): Int = deck.cards.count { isDue(deck.peek(it), now) }

    fun newCount(deck: Deck): Int = deck.cards.count { deck.peek(it)?.seen != true }

    fun queue(deck: Deck, mode: StudyMode, cfg: SrsConfig, now: Long, rnd: Random): List<Card> =
        if (mode == StudyMode.SRS) srsQueue(deck, cfg, now, rnd) else stickyQueue(deck, cfg, now, rnd)

    private fun srsQueue(deck: Deck, cfg: SrsConfig, now: Long, rnd: Random): List<Card> {
        val due = deck.cards.filter { isDue(deck.peek(it), now) }
        val redsSeen = due.filter { deck.level(it) == 0 }
        val reds = if (cfg.mostIncorrectFirst) redsSeen.sortedByDescending { deck.peek(it)?.wrong ?: 0 }
        else redsSeen.shuffled(rnd)
        val others = due.filter { deck.level(it) > 0 }.sortedBy { deck.peek(it)?.due ?: 0L }
        val fresh = deck.cards.filter { deck.peek(it)?.seen != true }.shuffled(rnd).take(cfg.newPerSession)
        return reds + interleave(others, fresh)
    }

    private fun stickyQueue(deck: Deck, cfg: SrsConfig, now: Long, rnd: Random): List<Card> {
        val problems = ArrayList<Card>()
        val working = ArrayList<Card>()
        val unseen = ArrayList<Card>()
        for (c in deck.cards) {
            val s = deck.peek(c)
            when {
                s == null || !s.seen -> unseen += c
                s.level == 0 -> problems += c
                s.level in 1..3 -> working += c
                cfg.recycleGreenDays > 0 && now - s.greenAt >= cfg.recycleGreenDays * DAY_MS -> working += c
            }
        }
        val p = if (cfg.mostIncorrectFirst) problems.sortedByDescending { deck.peek(it)?.wrong ?: 0 } else problems.shuffled(rnd)
        val w = working.sortedWith(compareBy<Card>({ deck.level(it) }, { deck.peek(it)?.lastAsked ?: 0L }))
        // struggling? stop introducing new stickies and loop the problem ones
        val newCount = (cfg.newPerSession - problems.size).coerceAtLeast(0)
        val round = ArrayList<Card>()
        round += p.take(ROUND)
        round += w.take((ROUND - round.size).coerceAtLeast(ROUND / 3))
        round += unseen.take(newCount)   // deck order: progressively works through the deck
        round.shuffle(rnd)
        return round
    }

    private fun interleave(a: List<Card>, b: List<Card>): List<Card> {
        if (b.isEmpty()) return a
        if (a.isEmpty()) return b
        val out = ArrayList<Card>(a.size + b.size)
        val step = (a.size / (b.size + 1)).coerceAtLeast(1)
        var bi = 0
        for ((i, c) in a.withIndex()) {
            out += c
            if ((i + 1) % step == 0 && bi < b.size) out += b[bi++]
        }
        while (bi < b.size) out += b[bi++]
        return out
    }

    /** Right answers still needed to turn the whole deck green. */
    fun remainingToFinish(deck: Deck): Int = deck.cards.sumOf { 4 - deck.level(it) }

    /** Whole days from today to the goal day (0 = the goal is today). */
    fun daysToGoal(deck: Deck, now: Long): Int = (localDay(deck.goalDate) - localDay(now)).toInt()

    /** 毎日の勉強: right answers needed per day to turn everything green by the goal day (today and the goal day count). */
    fun dailyTarget(deck: Deck, now: Long): Int {
        if (deck.goalDate <= 0L) return 0
        val doneToday = deck.correctToday(now)
        val days = (daysToGoal(deck, now) + 1).coerceAtLeast(1)
        return ceil((remainingToFinish(deck) + doneToday).toDouble() / days).toInt()
    }

    /** Right answers still needed today to stay on track for the goal, or -1 when no goal is set. */
    fun leftToday(deck: Deck, now: Long): Int {
        if (deck.goalDate <= 0L) return -1
        return (dailyTarget(deck, now) - deck.correctToday(now)).coerceAtLeast(0)
    }
}

/** A running study session. Pure logic so it can be unit tested. */
class StudySession(
    val deck: Deck,
    val mode: StudyMode,
    val cfg: SrsConfig,
    private val rnd: Random,
    val startedAt: Long,
) {
    private val queue = ArrayDeque<Card>()
    private val requeued = HashMap<String, Int>()
    val startCounts: IntArray = deck.counts()
    var current: Card? = null
        private set
    var answered = 0
        private set
    var correct = 0
        private set
    var deckFinished = false
        private set
    var rounds = 0
        private set

    init {
        refill(startedAt)
    }

    private fun refill(now: Long): Boolean {
        val q = Scheduler.queue(deck, mode, cfg, now, rnd)
        queue.addAll(q)
        if (q.isNotEmpty()) rounds++
        return q.isNotEmpty()
    }

    /** Next sticky, or null when the session is over. */
    fun next(now: Long): Card? {
        if (queue.isEmpty() && mode == StudyMode.STICKY) {
            if (!refill(now)) deckFinished = true
        }
        current = queue.removeFirstOrNull()
        return current
    }

    fun answer(a: Answer, now: Long) {
        val c = current ?: return
        val reds = deck.cards.count { deck.level(it) == 0 }
        Scheduler.answer(deck.state(c), a, now, cfg, reds)
        answered++
        if (a != Answer.WRONG) correct++
        deck.recordToday(now, a != Answer.WRONG)
        if (a == Answer.WRONG) {
            // missed ones come back a few cards later in the same session
            val n = requeued[c.key] ?: 0
            if (n < 3) {
                requeued[c.key] = n + 1
                val pos = minOf(queue.size, 3 + rnd.nextInt(4))
                queue.add(pos, c)
            }
        }
    }

    fun remaining(): Int = queue.size
}
