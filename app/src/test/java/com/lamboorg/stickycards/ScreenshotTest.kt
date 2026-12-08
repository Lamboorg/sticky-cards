package com.lamboorg.stickycards

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders every main screen as PNG files into app/build/screens (uploaded by CI) so the UI can be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val outDir = File(System.getProperty("user.dir") ?: ".", "build/screens").apply { mkdirs() }

    private fun settle(ms: Long = 600) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeBy(50)
            Thread.sleep(10)
        }
    }

    private fun waitFor(text: String, timeout: Long = 90_000) {
        val end = System.currentTimeMillis() + timeout
        while (rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()) {
            settle(100)
            if (System.currentTimeMillis() > end) throw AssertionError("timed out waiting for $text")
        }
    }

    private fun tap(text: String, last: Boolean = false) {
        waitFor(text)
        val n = rule.onAllNodesWithText(text)
        (if (last) n.onLast() else n.onFirst()).performClick()
        settle()
    }

    private fun shot(name: String) {
        settle(1500)
        var bmp: Bitmap? = null
        rule.activityRule.scenario.onActivity { act ->
            val v = act.window.decorView
            val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
            bmp = b
        }
        val b = bmp ?: return
        File(outDir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun back() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    @Test
    fun screens() {
        val app = ApplicationProvider.getApplicationContext<StickyApp>()
        app.settings.darkMode = 0
        waitFor("開始")
        shot("01_study")
        tap("開始")
        shot("02_session_question")
        tap("答えを見る")
        shot("03_session_answer")
        tap("わかる")
        back()
        tap("閉じる")
        tap("一覧")
        shot("04_list")
        tap("Flip")
        shot("05_tiles")
        tap("Flip")
        val first = app.assets.open("decks/jlpt_kanji_n5.txt").bufferedReader().readLine().trim()
        tap(first)
        shot("06_detail_kanji")
        tap("書く", last = true)
        shot("07_detail_write")
        back()
        tap("履歴")
        shot("08_history")
        tap("辞書")
        rule.onNode(hasSetTextAction()).performTextInput("確保")
        waitFor("securing")
        shot("09_dictionary")
        tap("確保")
        shot("10_detail_word")
        back()
        tap("翻訳")
        rule.onNode(hasSetTextAction()).performTextInput("私はダニエルと言います")
        tap("翻訳", last = true)
        waitFor("ダニエル")
        tap("言います")
        shot("11_translate")
        tap("設定", last = true)
        shot("12_settings")
        app.settings.darkMode = 1
        settle()
        tap("勉強")
        shot("13_study_dark")
    }
}
