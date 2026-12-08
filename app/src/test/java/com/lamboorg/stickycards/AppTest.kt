package com.lamboorg.stickycards

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Translator
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real dictionary and decks, on the JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataTest {
    @Test
    fun dictionaryDecksAndParser() {
        val app = ApplicationProvider.getApplicationContext<StickyApp>()
        val db = app.openDict()

        assertEquals("確保", db.search("確保").first().word)
        assertEquals("確保", db.search("kakuho").first().word)
        assertTrue(db.search("secure").isNotEmpty())

        val k = db.kanji("確")!!
        assertEquals("石", k.radical)
        assertEquals(15, db.strokes("確")!!.size)
        assertTrue(db.related(k, true).isNotEmpty())
        assertTrue(db.examplesForWord("確保").isNotEmpty())

        val toks = Translator.tokenize(db, "私はダニエルと言います。昨日、本を読んでいました。")
        assertTrue(toks.joinToString { it.text + "/" + it.base }, toks.any { it.base == "言う" })
        assertTrue(toks.joinToString { it.text + "/" + it.base }, toks.any { it.base == "読む" })
        assertTrue(toks.any { it.text == "私" && it.known })
        assertTrue(toks.joinToString { it.text }, toks.any { it.text == "ダニエル" })
        assertTrue(toks.joinToString { it.text }, toks.any { it.text == "と" })

        for (b in app.store.catalog) {
            val d = app.store.load(b.id)
            if (b.kind != null) assertTrue(b.id, d.cards.isNotEmpty())
            if (b.kind == CardKind.KANJI) assertTrue(b.id, d.cards.all { it.meaning.isNotEmpty() || it.on.isNotEmpty() || it.kun.isNotEmpty() })
        }
        assertEquals(367, app.store.load("jlpt_kanji_n2").cards.size)

        // voice index: standard recording first, Kansai only when allowed, kanji readings clip
        val dir = java.io.File(app.filesDir, "audio").apply { mkdirs() }
        java.io.File(dir, "index.tsv").writeText("会う\tあう\tk\tn5\taaa\n会う\tあう\ts\tn5\tbbb\n確保\tかくほ\tv\tn2\tccc\n確\t\tK\tkanji\tddd\n")
        val v = com.lamboorg.stickycards.data.Voice(app)
        assertEquals(listOf('s', 'k'), v.clipsFor("会う", "あう", emptyList(), true).map { it.kind })
        assertEquals(listOf('s'), v.clipsFor("会う", "あう", emptyList(), false).map { it.kind })
        assertEquals("ccc", v.clipsFor("確保", "カクホ", emptyList(), false).first().file)
        assertEquals("ddd", v.kanjiClip("確")!!.file)
    }
}

/** Boots MainActivity and taps through every tab, a study session, the dictionary and a detail page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiSmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun nodes(text: String, substring: Boolean = false): SemanticsNodeInteractionCollection =
        rule.onAllNodesWithText(text, substring = substring)

    private fun waitFor(text: String, substring: Boolean = false, timeout: Long = 60_000) {
        val end = System.currentTimeMillis() + timeout
        while (nodes(text, substring).fetchSemanticsNodes().isEmpty()) {
            idle()
            rule.mainClock.advanceTimeBy(50)
            Thread.sleep(20)
            if (System.currentTimeMillis() > end) {
                val shown = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().flatMap { root ->
                    fun walk(n: androidx.compose.ui.semantics.SemanticsNode): List<String> =
                        (if (n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)) n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].map { t -> t.text } else emptyList()) +
                            n.children.flatMap { walk(it) }
                    walk(root)
                }
                throw AssertionError("timed out waiting for \"$text\"; on screen: ${shown.take(80)}")
            }
        }
    }

    private fun tap(text: String, last: Boolean = false) {
        waitFor(text)
        val node = if (last) nodes(text).onLast() else nodes(text).onFirst()
        try {
            node.performScrollTo()
        } catch (e: Throwable) {
            // not inside a scrolling container
        }
        node.performClick()
        idle()
    }

    private fun back() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        idle()
    }

    @Test
    fun walkThroughTheApp() {
        // 勉強 is the start tab
        waitFor("開始", timeout = 120_000)

        // the calendar under the stickies opens the ゴール page
        rule.onNodeWithContentDescription("ゴール").performClick()
        idle()
        waitFor("毎日の勉強")
        tap("この日にする")
        waitFor("全部★にする日")
        back()
        waitFor("開始")

        // kanji are written: draw strokes until the comparison (見本 / あなた) shows
        tap("開始")
        waitFor("ヒント")
        var strokes = 0
        while (nodes("あなた").fetchSemanticsNodes().isEmpty() && strokes < 40) {
            rule.onNodeWithTag("writingPad", useUnmergedTree = true).performTouchInput {
                swipe(Offset(width * 0.2f, height * 0.3f), Offset(width * 0.8f, height * 0.6f), 150)
            }
            idle()
            strokes++
        }
        waitFor("あなた")
        waitFor("見本")
        tap("わかる")
        // 答え gives up and shows the answer
        waitFor("ヒント")
        tap("答え")
        tap("わからない")
        tap("答え")
        tap("余裕")
        back()
        tap("閉じる")

        // SRS mode is switched in 設定 (a page, not a pop-up)
        tap("設定", last = true)
        tap("モード")
        tap("SRSモード（間隔反復）")
        back()
        tap("勉強", last = true)
        waitFor("復習", substring = true)

        // 一覧: open the first sticky's detail
        tap("一覧")
        val first = ApplicationProvider.getApplicationContext<StickyApp>().assets.open("decks/jlpt_kanji_n5.txt")
            .bufferedReader().readLine().trim()
        tap(first)
        waitFor("関連")
        back()

        // Flip: the zoomable map; tap the first sticky
        tap("Flip")
        rule.onNodeWithTag("stickyMap", useUnmergedTree = true).performTouchInput { click(Offset(width * 0.1f, width * 0.1f)) }
        idle()
        waitFor("関連")
        back()
        tap("Flip")

        // 履歴 after the session
        tap("履歴")
        waitFor("平均時間", substring = true)

        // 辞書: romaji search, open the word
        tap("辞書")
        rule.onNode(hasSetTextAction()).performTextInput("kakuho")
        waitFor("確保")
        tap("確保")
        waitFor("例文")
        back()

        // 翻訳
        tap("翻訳")
        rule.onNode(hasSetTextAction()).performTextInput("昨日、本を読んでいました")
        tap("翻訳", last = true)
        waitFor("読んでいました")

        // 設定 → SRS page
        tap("設定", last = true)
        tap("SRS", last = true)
        waitFor("待ち時間", substring = true)
        back()
    }
}

/** Downloads the published N5 voice pack like the app does and checks every N5 sticky finds its clip. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoicePackTest {
    @Test
    fun n5PackCoversTheDeck() {
        val app = ApplicationProvider.getApplicationContext<StickyApp>()
        app.openDict()
        val v = com.lamboorg.stickycards.data.Voice(app)
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async {
            v.refresh()
            v.download(v.packs.first { it.id == "n5" }) {}
        }
        val end = System.currentTimeMillis() + 180_000
        while (!job.isCompleted && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val err = job.getCompletionExceptionOrNull()
        org.junit.Assume.assumeTrue("voice packs not reachable: $err", job.isCompleted && err == null)
        val d = app.store.load("jlpt_vocab_n5")
        val missing = d.cards.filter { c -> v.clipsFor(c.q, c.reading, emptyList(), true).none { v.fileOf(it) != null } }
        assertTrue(missing.joinToString { it.q }, missing.isEmpty())
        assertTrue(v.voiceCredit.orEmpty().startsWith("VOICEVOX:"))
    }
}
