package com.lamboorg.stickycards

import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.CardState
import com.lamboorg.stickycards.data.DAY_MS
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.Deinflector
import com.lamboorg.stickycards.data.Kana
import com.lamboorg.stickycards.data.StudyMode
import com.lamboorg.stickycards.data.WType
import com.lamboorg.stickycards.data.percentOf
import com.lamboorg.stickycards.study.Answer
import com.lamboorg.stickycards.study.Scheduler
import com.lamboorg.stickycards.study.SrsConfig
import com.lamboorg.stickycards.study.StudySession
import com.lamboorg.stickycards.writing.Pt
import com.lamboorg.stickycards.writing.StrokeMatch
import com.lamboorg.stickycards.writing.SvgPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LogicTest {
    private fun deck(n: Int): Deck {
        val d = Deck("t", "test", null)
        for (i in 0 until n) d.cards += Card(CardKind.KANJI, ('一' + i).toString(), meaning = "m$i")
        return d
    }

    @Test fun percentMatchesOriginal() {
        // JLPT N2 screenshot: 194 / 13 / 91 / 70 / 0 -> 27%
        assertEquals(27, percentOf(intArrayOf(194, 13, 91, 70, 0)))
        assertEquals(100, percentOf(intArrayOf(0, 0, 0, 0, 5)))
        assertEquals(0, percentOf(intArrayOf(0, 0, 0, 0, 0)))
    }

    @Test fun answersMoveColours() {
        val cfg = SrsConfig()
        val st = CardState()
        Scheduler.answer(st, Answer.RIGHT, 0L, cfg, 20)
        assertEquals(1, st.level)
        Scheduler.answer(st, Answer.RIGHT, 0L, cfg, 20)
        Scheduler.answer(st, Answer.RIGHT, 0L, cfg, 20)
        Scheduler.answer(st, Answer.RIGHT, 0L, cfg, 20)
        assertEquals(4, st.level)
        assertEquals(30 * DAY_MS, st.due)
        Scheduler.answer(st, Answer.WRONG, 0L, cfg, 20)
        assertEquals(0, st.level)
        Scheduler.answer(st, Answer.PERFECT, 0L, cfg, 20)
        assertEquals(4, st.level)
    }

    @Test fun passMinusOne() {
        val on = SrsConfig(passMinusOne = true)
        val st = CardState(level = 3, seen = true)
        Scheduler.answer(st, Answer.WRONG, 0L, on, 20)
        assertEquals(2, st.level)
        // ignored with fewer than 10 reds
        Scheduler.answer(st, Answer.WRONG, 0L, on, 5)
        assertEquals(0, st.level)
        // off, but no reds left at all -> -1 anyway
        val off = SrsConfig()
        val st2 = CardState(level = 3, seen = true)
        Scheduler.answer(st2, Answer.WRONG, 0L, off, 0)
        assertEquals(2, st2.level)
    }

    @Test fun stickyModeStopsAddingNewWhenStruggling() {
        val d = deck(100)
        val cfg = SrsConfig(newPerSession = 10)
        val q1 = Scheduler.queue(d, StudyMode.STICKY, cfg, 0L, Random(1))
        assertEquals(10, q1.size)
        // 12 problem reds -> no new stickies
        for (i in 0 until 12) d.state(d.cards[i]).apply { seen = true; wrong = 1 }
        val q2 = Scheduler.queue(d, StudyMode.STICKY, cfg, 0L, Random(1))
        assertEquals(12, q2.size)
        assertTrue(q2.all { d.peek(it)?.seen == true })
    }

    @Test fun stickySessionRunsUntilAllGreen() {
        val d = deck(15)
        val s = StudySession(d, StudyMode.STICKY, SrsConfig(newPerSession = 5), Random(2), 0L)
        var guard = 0
        while (s.next(guard.toLong()) != null && guard < 1000) {
            s.answer(Answer.RIGHT, guard.toLong())
            guard++
        }
        assertTrue(s.deckFinished)
        assertEquals(100, d.percent())
    }

    @Test fun srsOnlyAsksDueCards() {
        val d = deck(20)
        val now = 100 * DAY_MS
        for (i in 0 until 10) d.state(d.cards[i]).apply { seen = true; level = 2; due = now + DAY_MS }
        d.state(d.cards[10]).apply { seen = true; level = 1; due = now - 1 }
        val q = Scheduler.queue(d, StudyMode.SRS, SrsConfig(newPerSession = 3), now, Random(3))
        assertEquals(4, q.size)                 // 1 due + 3 new
        assertTrue(q.contains(d.cards[10]))
        assertFalse(q.contains(d.cards[0]))
    }

    @Test fun wrongCardsComeBackInSession() {
        val d = deck(3)
        val s = StudySession(d, StudyMode.SRS, SrsConfig(newPerSession = 3), Random(4), 0L)
        val first = s.next(0L)
        assertNotNull(first)
        s.answer(Answer.WRONG, 0L)
        val seen = ArrayList<Card>()
        while (true) {
            val c = s.next(0L) ?: break
            seen += c
            s.answer(Answer.RIGHT, 0L)
        }
        assertTrue(seen.contains(first))
        assertNull(s.next(0L))
    }

    @Test fun goalTarget() {
        val d = deck(10)  // 10 reds -> 40 right answers to finish
        val noon = DAY_MS / 2
        d.goalDate = noon + 3 * DAY_MS  // goal in 3 days: today + 3 more days = 4 days
        assertEquals(3, Scheduler.daysToGoal(d, noon))
        assertEquals(10, Scheduler.dailyTarget(d, noon))
        assertEquals(10, Scheduler.leftToday(d, noon))
        d.goalDate = 0L
        assertEquals(-1, Scheduler.leftToday(d, noon))
    }

    private fun has(word: String, base: String, type: Int) =
        Deinflector.deinflect(word).any { it.term == base && (it.rules and type) != 0 }

    @Test fun deinflects() {
        assertTrue(has("書いていました", "書く", WType.V5))
        assertTrue(has("食べられなかった", "食べる", WType.V1))
        assertTrue(has("行って", "行く", WType.V5))
        assertTrue(has("読んじゃった", "読む", WType.V5))
        assertTrue(has("勉強しました", "勉強する", WType.VS))
        assertTrue(has("来ない", "来る", WType.VK))
        assertTrue(has("高くなかった", "高い", WType.ADJ))
        assertTrue(has("言います", "言う", WType.V5))
        assertTrue(has("書きたくない", "書く", WType.V5))
        assertTrue(Deinflector.posMatches(WType.V5, "v5k,vt"))
        assertFalse(Deinflector.posMatches(WType.V1, "v5k,vt"))
    }

    @Test fun romaji() {
        assertEquals("かくほ", Kana.romajiToHiragana("kakuho"))
        assertEquals("こんにちは", Kana.romajiToHiragana("konnichiha"))
        assertEquals("がっこう", Kana.romajiToHiragana("gakkou"))
        assertEquals("しんぶん", Kana.romajiToHiragana("shinbun"))
        assertEquals("きゃく", Kana.romajiToHiragana("kyaku"))
        assertEquals("カタカナ", Kana.toKatakana("かたかな"))
    }

    @Test fun svgPathAndMatching() {
        // 確 stroke 1 from KanjiVG
        val d = "M15.13,31.01c1.23,0.26,2.89,0.36,4.12,0.3C25,31,32.38,29.75,39.03,28.72c1.39-0.21,2.98-0.22,4.35-0.05"
        val pts = SvgPath.points(d)
        assertTrue(pts.size > 10)
        assertEquals(15.13f, pts.first().x, 0.01f)
        assertEquals(43.38f, pts.last().x, 0.05f)
        // a slightly wobbly copy matches, the reversed stroke doesn't
        val wobbly = pts.mapIndexed { i, p -> Pt(p.x + 1.5f * kotlin.math.sin(i / 3f), p.y + 2f) }
        assertTrue(StrokeMatch.matches(wobbly, pts, 1))
        assertFalse(StrokeMatch.matches(pts.reversed(), pts, 1))
        val vertical = listOf(Pt(30f, 10f), Pt(30f, 90f))
        assertFalse(StrokeMatch.matches(vertical, pts, 0))
    }
}
