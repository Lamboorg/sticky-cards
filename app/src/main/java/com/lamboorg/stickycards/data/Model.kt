package com.lamboorg.stickycards.data

import java.util.TimeZone

/** What a sticky holds. Kanji stickies get their readings/meaning from the dictionary. */
enum class CardKind { KANJI, WORD, KANA }

class Card(
    val kind: CardKind,
    val q: String,
    val reading: String = "",
    val meaning: String = "",
    val on: String = "",
    val kun: String = "",
) {
    /** Progress is stored per key, so the same word in two decks can share progress (色やスコアーを移動). */
    val key: String = if (kind == CardKind.WORD) "$q\t$reading" else q

    /** Readings as one line: on'yomi + kun'yomi for kanji, kana for words, romaji for kana. */
    val readingLine: String
        get() = when (kind) {
            CardKind.KANJI -> listOf(on, kun).filter { it.isNotBlank() }.joinToString("  ")
            else -> reading
        }
}

/**
 * Colour levels: 0 = red (1), 1 = orange (2), 2 = yellow (3), 3 = light green (4), 4 = green (★).
 */
class CardState(
    var level: Int = 0,
    var streak: Int = 0,
    var right: Int = 0,
    var wrong: Int = 0,
    var lastAsked: Long = 0L,
    var due: Long = 0L,
    var flagged: Boolean = false,
    var seen: Boolean = false,
    var greenAt: Long = 0L,
) {
    fun isDefault() = level == 0 && streak == 0 && right == 0 && wrong == 0 && !flagged && !seen && lastAsked == 0L

    fun resetColour() {
        level = 0; streak = 0; due = 0L; greenAt = 0L; seen = false
    }

    fun resetStats() {
        right = 0; wrong = 0; lastAsked = 0L
    }

    fun copyFrom(o: CardState) {
        level = o.level; streak = o.streak; right = o.right; wrong = o.wrong; lastAsked = o.lastAsked
        due = o.due; flagged = o.flagged; seen = o.seen; greenAt = o.greenAt
    }
}

/** One study session, for the 履歴 charts. counts = colour distribution at the end of the session. */
class Session(val start: Long, val ms: Long, val counts: IntArray, val answered: Int, val correct: Int)

/** STICKY = StickyStudy's own goal mode (works through the whole deck to the finish line). SRS = timed reviews. */
enum class StudyMode { STICKY, SRS }

/** Browse (一覧) options, stored per deck. */
data class BrowseOpts(
    val sort: Int = 0,          // 0 ABC(#), 1 色, 2 不特定(random), 3 不正解, 4 日付, 5 フラグ
    val filter: Int = -1,       // -1 全て, 0..4 colour, 5 フラグ
    val numbers: Boolean = true,
    val content: Int = 0,       // 0 英語とカナ, 1 英語, 2 カナ, 3 なし
    val tile: Boolean = false,
    val zoom: Int = 5,          // tile columns
    val autoWidth: Boolean = false,
)

class Deck(val id: String, var name: String, val builtin: String?) {
    val cards = ArrayList<Card>()
    val states = HashMap<String, CardState>()
    val history = ArrayList<Session>()
    var cardsEdited = false
    var createdAt = 0L
    var lastStudied = 0L
    var totalMs = 0L
    var mode = StudyMode.STICKY
    /** -1 = 自動: kanji and kana are written, words are recalled. */
    var style = -1
    var goalDate = 0L
    var todayDay = 0L
    var todayCorrect = 0
    var browse = BrowseOpts()

    fun state(c: Card): CardState = states.getOrPut(c.key) { CardState() }
    fun peek(c: Card): CardState? = states[c.key]
    fun level(c: Card): Int = states[c.key]?.level ?: 0

    fun counts(): IntArray {
        val a = IntArray(5)
        for (c in cards) a[level(c).coerceIn(0, 4)]++
        return a
    }

    fun percent(): Int = percentOf(counts())

    fun recordToday(now: Long, correct: Boolean) {
        val d = localDay(now)
        if (d != todayDay) { todayDay = d; todayCorrect = 0 }
        if (correct) todayCorrect++
    }

    fun correctToday(now: Long): Int = if (localDay(now) == todayDay) todayCorrect else 0
}

const val DAY_MS = 86_400_000L

fun localDay(now: Long): Long = (now + TimeZone.getDefault().getOffset(now)) / DAY_MS

/** Progress like the original: each colour step is worth one point, green = 4 points. */
fun percentOf(counts: IntArray): Int {
    val total = counts.sum()
    if (total == 0) return 0
    var s = 0
    for (i in 0..4) s += counts[i] * i
    return s * 100 / (total * 4)
}
