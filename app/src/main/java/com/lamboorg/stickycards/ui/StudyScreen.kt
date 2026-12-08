package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.DAY_MS
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.StudyMode
import com.lamboorg.stickycards.study.Answer
import com.lamboorg.stickycards.study.Scheduler
import com.lamboorg.stickycards.study.StudySession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val STYLES = listOf("Q = 見る", "Q = 書く", "Q = 英語", "Q = 読み", "2タップ", "Q = 音声")
val STYLE_HELP = listOf(
    "漢字・言葉 → 読みと意味",
    "意味と読み → 手で書く（書き順チェック）",
    "英語 → 漢字・言葉",
    "読み → 漢字・言葉と意味",
    "漢字 → 読み → 全部",
    "音声 → 全部",
)

@Composable
fun StudyScreen(s: AppState) {
    val d = s.deck ?: return
    val pal = LocalPal.current
    val rev = s.rev
    val counts = remember(rev, d) { d.counts() }
    val pct = remember(rev, d) { d.percent() }
    var goalDialog by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()

    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = { FolderButton { s.library = true } },
            center = { Box(Modifier.width(220.dp), contentAlignment = Alignment.Center) { TitleText(d.name) } },
            right = { BarButton("開始", { if (d.cards.isEmpty()) s.toast("このデックは空です") else s.startSession() }) },
        )
        // progress bar
        Box(Modifier.fillMaxWidth().height(50.dp).background(Color.White)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).background(Accent))
            Text("$pct%", color = Color.Black, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.Black))
        Column(Modifier.fillMaxWidth().weight(1f).background(ChartBg)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Segmented(
                    listOf("Stickyモード", "SRSモード"), d.mode.ordinal,
                    { i -> d.mode = StudyMode.entries[i]; s.changed() },
                    Modifier.fillMaxWidth(), bg = Color(0xFF4A4A4A), selBg = Color(0xFF8A8A8A), textColor = Color.White,
                )
            }
            Text(
                if (d.mode == StudyMode.STICKY) "ゴールまで全部★に。ミスしたStickyは良くなるまで繰り返す"
                else "復習日が来たStickyだけ ＋ 新しい赤 ${s.settings.newPerSession}枚",
                color = Color(0xFFBBBBBB), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            )
            Piles(counts, Modifier.fillMaxWidth().weight(1f)) { s.showFiltered(it) }
            // shelf + counts
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF3E78B8)).padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (lv in 0..4) {
                    StickyNote(lv, Modifier.weight(1f).height(70.dp).clickable { s.showFiltered(lv) }, bandHeight = 14.dp) {
                        Text("${counts[lv]}", color = Color(0xFF333333), fontSize = 26.sp, maxLines = 1)
                    }
                }
            }
        }
        // info
        Row(Modifier.fillMaxWidth().height(110.dp).background(Color(0xFF3C3C3C))) {
            Box(
                Modifier.fillMaxHeight().width(110.dp).background(Color(0xFFF4F4F4)).clickable { s.addDialog = true },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.PLUS, Color(0xFFDDDDDD), Modifier.size(44.dp)) }
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                val todayText = if (d.mode == StudyMode.SRS) {
                    val due = remember(rev, d) { Scheduler.dueCount(d, now) }
                    val fresh = remember(rev, d) { Scheduler.newCount(d).coerceAtMost(s.settings.newPerSession) }
                    "復習 $due ・ 新規 $fresh"
                } else {
                    val left = remember(rev, d) { Scheduler.leftToday(d, now) }
                    if (left < 0) "制限なし" else if (left == 0) "目標達成 ✓" else "あと ${left}問"
                }
                InfoLine("今日", todayText) { goalDialog = true }
                InfoLine("勉強", relativeTime(d.lastStudied, now)) {}
                InfoLine("総計", duration(d.totalMs)) {}
            }
        }
    }
    if (goalDialog) GoalDialog(s, d) { goalDialog = false }
}

@Composable
private fun InfoLine(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Accent, fontSize = 20.sp, modifier = Modifier.width(62.dp))
        Text(value, color = Color(0xFFEFEFEF), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The five stacks of stickies with the big 1 2 3 4 ★ behind them. */
@Composable
private fun Piles(counts: IntArray, modifier: Modifier, onTap: (Int) -> Unit) {
    val tm = rememberTextMeasurer()
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(
        modifier.pointerInput(Unit) {
            detectTapGestures { o -> onTap((o.x / (size.width / 5f)).toInt().coerceIn(0, 4)) }
        },
    ) {
        val colW = size.width / 5f
        val sheetH = 4.dp.toPx()
        val bottom = size.height - 4.dp.toPx()
        val maxSheets = ((size.height * 0.78f) / sheetH).toInt().coerceAtLeast(5)
        for (i in 0..4) {
            val cx = colW * (i + 0.5f)
            val r = colW * 0.38f
            val cy = size.height * 0.32f
            drawCircle(Color(0xFF474747), r, Offset(cx, cy))
            val label = LevelLabels[i]
            val layout = tm.measure(label, TextStyle(fontSize = (r / density * 1.15f).sp, color = Color(0xFF333333), fontWeight = FontWeight.Black))
            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f))

            val n = counts[i]
            if (n == 0) {
                // empty slot on the shelf
                val p = Path()
                p.moveTo(cx - colW * 0.36f, bottom); p.lineTo(cx + colW * 0.36f, bottom)
                p.lineTo(cx + colW * 0.3f, bottom - 14.dp.toPx()); p.lineTo(cx - colW * 0.3f, bottom - 14.dp.toPx()); p.close()
                drawPath(p, Color(0xFF3E78B8))
                continue
            }
            val sheets = ((n.toFloat() / max) * maxSheets).roundToInt().coerceIn(1, maxSheets)
            val x0 = cx - colW * 0.40f
            val w = colW * 0.80f
            for (k in 0 until sheets) {
                val y = bottom - (k + 1) * sheetH
                drawRect(Color.White, Offset(x0, y), Size(w, sheetH))
                drawLine(Color(0xFF9A9A9A), Offset(x0, y + sheetH), Offset(x0 + w, y + sheetH), 1f)
            }
            // the top sticky, seen in perspective, with its colour band
            val top = bottom - sheets * sheetH
            val p = Path()
            p.moveTo(x0, top); p.lineTo(x0 + w, top); p.lineTo(x0 + w - 5.dp.toPx(), top - 14.dp.toPx()); p.lineTo(x0 + 5.dp.toPx(), top - 14.dp.toPx()); p.close()
            drawPath(p, Color.White)
            val band = Path()
            band.moveTo(x0 + 5.dp.toPx(), top - 14.dp.toPx()); band.lineTo(x0 + w - 5.dp.toPx(), top - 14.dp.toPx())
            band.lineTo(x0 + w - 6.5f.dp.toPx(), top - 18.dp.toPx()); band.lineTo(x0 + 6.5f.dp.toPx(), top - 18.dp.toPx()); band.close()
            drawPath(band, levelColor(i))
        }
    }
}

@Composable
fun GoalDialog(s: AppState, d: Deck, onDone: () -> Unit) {
    val now = System.currentTimeMillis()
    var days by remember { mutableIntStateOf(if (d.goalDate > now) ((d.goalDate - now) / DAY_MS).toInt().coerceIn(1, 365) else 0) }
    val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.JAPAN)
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("目標日") },
        text = {
            Column {
                Text("ゴールの日を決めると、全部★にするために今日あと何問正解すればいいかを計算します（Stickyモード）。", fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Text(if (days == 0) "なし（制限なし）" else "${days}日後（${fmt.format(Date(now + days * DAY_MS))}）", fontWeight = FontWeight.Bold)
                androidx.compose.material3.Slider(value = days.toFloat(), onValueChange = { days = it.toInt() }, valueRange = 0f..365f)
                Text("あと ${Scheduler.remainingToFinish(d)} 問正解で全部★", fontSize = 13.sp, color = Grey)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                d.goalDate = if (days == 0) 0L else now + days * DAY_MS
                s.changed()
                onDone()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("キャンセル") } },
    )
}

// ---------------------------------------------------------------------------------------------- session

private fun effectiveStyle(style: Int, card: Card): Int = when {
    style == 1 && card.kind == CardKind.WORD -> 2
    style == 3 && card.kind == CardKind.KANA -> 0
    else -> style
}

@Composable
fun SessionScreen(s: AppState, sess: StudySession) {
    val d = sess.deck
    val st = s.settings
    val scope = rememberCoroutineScope()
    var card by remember(sess) { mutableStateOf<Card?>(sess.next(System.currentTimeMillis())) }
    var step by remember(sess) { mutableIntStateOf(0) }
    var tick by remember(sess) { mutableIntStateOf(0) }
    var summary by remember(sess) { mutableStateOf(false) }
    var writeMistakes by remember(sess) { mutableIntStateOf(-1) }
    var elapsed by remember(sess) { mutableLongStateOf(0L) }
    val dx = remember(sess) { Animatable(0f) }
    val dy = remember(sess) { Animatable(0f) }
    val density = LocalDensity.current
    val threshold = with(density) { 110.dp.toPx() }

    fun finish() {
        if (st.summary && sess.answered > 0) summary = true else s.endSession()
    }

    fun answer(a: Answer) {
        if (card == null) return
        sess.answer(a, System.currentTimeMillis())
        s.changed()
        card = sess.next(System.currentTimeMillis())
        step = 0
        writeMistakes = -1
        tick++
        if (card == null) finish()
    }

    fun fling(a: Answer) {
        scope.launch {
            when (a) {
                Answer.WRONG -> dx.animateTo(-threshold * 4, tween(180))
                Answer.RIGHT -> dx.animateTo(threshold * 4, tween(180))
                Answer.PERFECT -> dy.animateTo(-threshold * 6, tween(180))
            }
            answer(a)
            dx.snapTo(0f)
            dy.snapTo(0f)
        }
    }

    BackHandler { finish() }
    LaunchedEffect(sess) {
        if (card == null) {
            s.endSession()
            s.toast(if (sess.mode == StudyMode.SRS) "今日の復習はもうありません" else "全部★です！")
        }
        while (true) {
            delay(1000)
            elapsed = System.currentTimeMillis() - sess.startedAt
        }
    }
    val c = card
    val style = if (c != null) effectiveStyle(d.style, c) else 0
    val speakText = c?.let { if (it.kind == CardKind.KANJI) it.q else it.reading.ifEmpty { it.q } } ?: ""
    LaunchedEffect(c, step) {
        if (c == null) return@LaunchedEffect
        val revealNow = step == 2 || (style == 5 && step == 0)
        if (revealNow && st.autoAudio > 0 && (c.kind != CardKind.KANJI || style == 5)) s.app.speaker.speak(speakText, st.autoAudio)
    }

    Column(Modifier.fillMaxSize()) {
        // header
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable { finish() }.padding(6.dp)) {
                GlyphIcon(Glyph.CLOSE, Color.White, Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            val pct = if (sess.answered == 0) 0 else sess.correct * 100 / sess.answered
            Text("${sess.correct}/${sess.answered}  ($pct%)", color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
            val mm = elapsed / 60_000
            val ss = (elapsed / 1000) % 60
            Text("%d:%02d".format(mm, ss), color = Color(0xFFBBBBBB), fontSize = 16.sp)
            Spacer(Modifier.width(12.dp))
            val right = if (sess.mode == StudyMode.SRS) "残り ${sess.remaining() + (if (c != null) 1 else 0)}" else {
                val left = Scheduler.leftToday(d, System.currentTimeMillis())
                if (left > 0) "今日あと$left" else "ラウンド ${sess.rounds}"
            }
            Text(right, color = Color(0xFFBBBBBB), fontSize = 15.sp)
        }
        // live colour counts
        val counts = remember(tick) { d.counts() }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (lv in 0..4) {
                Box(Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(4.dp)).background(levelColor(lv)), contentAlignment = Alignment.Center) {
                    Text("${counts[lv]}", color = onLevel(lv), fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (c != null) {
            val level = d.level(c)
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp)
                    .offset { IntOffset(dx.value.toInt(), dy.value.toInt()) }
                    .rotate(dx.value / 40f)
                    .pointerInput(c, step) {
                        if (step < 2) {
                            if (style != 1) detectTapGestures { step = if (style == 4 && step == 0) 1 else 2 }
                            return@pointerInput
                        }
                        detectDragGestures(
                            onDragEnd = {
                                when {
                                    dx.value > threshold -> fling(Answer.RIGHT)
                                    dx.value < -threshold -> fling(Answer.WRONG)
                                    dy.value < -threshold -> fling(Answer.PERFECT)
                                    else -> scope.launch { dx.animateTo(0f); dy.animateTo(0f) }
                                }
                            },
                        ) { change, drag ->
                            change.consume()
                            scope.launch { dx.snapTo(dx.value + drag.x); dy.snapTo((dy.value + drag.y).coerceAtMost(0f)) }
                        }
                    },
            ) {
                StickyNote(level, Modifier.fillMaxSize(), grey = st.greySticky, bandHeight = 22.dp) {
                    CardFace(s, c, style, step, writeMistakes) { m ->
                        writeMistakes = m
                        step = 2
                    }
                }
                // swipe hint colour
                val tint = when {
                    dx.value > threshold / 2 -> Color(0x334CAF50)
                    dx.value < -threshold / 2 -> Color(0x33E53935)
                    dy.value < -threshold / 2 -> Color(0x33FFC107)
                    else -> Color.Transparent
                }
                Box(Modifier.fillMaxSize().background(tint))
            }
            Spacer(Modifier.height(12.dp))
            if (step < 2) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF555555))
                        .clickable { step = if (style == 4 && step == 0) 1 else 2 },
                    contentAlignment = Alignment.Center,
                ) { Text(if (style == 4 && step == 0) "読みを見る" else "答えを見る", color = Color.White, fontSize = 19.sp) }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnswerButton("✕", "わからない", Color(0xFFE43D3D), Modifier.weight(1f)) { fling(Answer.WRONG) }
                    AnswerButton("○", "わかる", Color(0xFF4CAF50), Modifier.weight(1f)) { fling(Answer.RIGHT) }
                    AnswerButton("★", "余裕", Color(0xFFE0A800), Modifier.weight(1f)) { fling(Answer.PERFECT) }
                }
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Box(Modifier.weight(1f))
        }
    }

    if (summary) {
        val end = d.counts()
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (sess.deckFinished) "デック完了！全部★" else "おつかれさま") },
            text = {
                Column {
                    val pct = if (sess.answered == 0) 0 else sess.correct * 100 / sess.answered
                    Text("回答 ${sess.answered}問 ・ 正解 ${sess.correct}問（$pct%）")
                    Text("時間 ${duration(System.currentTimeMillis() - sess.startedAt)}")
                    Spacer(Modifier.height(10.dp))
                    for (lv in 0..4) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(18.dp).background(levelColor(lv)))
                            Spacer(Modifier.width(8.dp))
                            val diff = end[lv] - sess.startCounts[lv]
                            Text("${sess.startCounts[lv]} → ${end[lv]}" + if (diff != 0) "  (${if (diff > 0) "+" else ""}$diff)" else "")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { summary = false; s.endSession() }) { Text("閉じる") } },
            dismissButton = if (card != null) {
                { TextButton(onClick = { summary = false }) { Text("続ける") } }
            } else null,
        )
    }
}

@Composable
private fun AnswerButton(symbol: String, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(68.dp).clip(RoundedCornerShape(12.dp)).background(color).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(symbol, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

/** What's written on the study card for each style and step. */
@Composable
private fun CardFace(s: AppState, c: Card, style: Int, step: Int, mistakes: Int, onWritten: (Int) -> Unit) {
    val dark = Color(0xFF222222)
    val reveal = step == 2
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (style == 1) {
            // write it: prompt with meaning + readings, then the pad (on the dark sheet)
            Text(c.meaning, color = dark, fontSize = 20.sp, textAlign = TextAlign.Center)
            ReadingsLine(c, 18)
            Spacer(Modifier.height(10.dp))
            val (loaded, strokes) = rememberStrokes(s, c.q)
            if (strokes != null) {
                Box(Modifier.fillMaxWidth().background(SheetBg).padding(8.dp)) {
                    WritingPad(
                        strokes, s.settings.writeAccuracy, s.settings.correctStrokes,
                        showControls = !reveal, resetKey = c.key, onComplete = onWritten,
                    )
                }
            } else if (loaded) {
                Text("（書き順データなし）", color = Grey)
            }
            if (reveal) {
                Spacer(Modifier.height(8.dp))
                Text(c.q, color = dark, fontSize = 56.sp)
                if (mistakes >= 0) Text(if (mistakes == 0) "ミスなし！" else "ミス $mistakes 回", color = if (mistakes == 0) Color(0xFF2E7D32) else KunRed)
            }
            return@Column
        }
        val showQ = reveal || style == 0 || style == 4
        val showReading = reveal || style == 3 || (style == 4 && step >= 1)
        val showMeaning = reveal || style == 2
        if (style == 5 && !reveal) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(50)).background(Color(0xFFEEEEEE)).clickable {
                s.speak(if (c.kind == CardKind.KANJI) c.q else c.reading.ifEmpty { c.q })
            }, contentAlignment = Alignment.Center) { GlyphIcon(Glyph.SPEAKER, Accent, Modifier.size(54.dp)) }
        }
        if (showQ) {
            Text(
                c.q, color = dark, textAlign = TextAlign.Center,
                fontSize = when {
                    c.q.length <= 1 -> 110.sp
                    c.q.length <= 3 -> 64.sp
                    c.q.length <= 6 -> 44.sp
                    else -> 30.sp
                },
            )
        }
        if (showReading) {
            Spacer(Modifier.height(8.dp))
            ReadingsLine(c, if (style == 3 && !reveal) 30 else 22)
        }
        if (showMeaning) {
            Spacer(Modifier.height(10.dp))
            Text(c.meaning, color = dark, fontSize = if (style == 2 && !reveal) 28.sp else 19.sp, textAlign = TextAlign.Center)
        }
        if (reveal && c.kind == CardKind.KANJI) {
            val related = remember(c.q) {
                val k = s.dict?.kanji(c.q)
                if (k != null) s.dict?.related(k, true)?.take(3).orEmpty() else emptyList()
            }
            if (related.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                for (e in related) {
                    Text("${e.word}【${e.reading}】 ${e.shortGloss(2)}", color = Color(0xFF555555), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ReadingsLine(c: Card, size: Int) {
    if (c.kind == CardKind.KANJI) {
        if (c.on.isNotEmpty()) Text(c.on, color = OnBlue, fontSize = size.sp, textAlign = TextAlign.Center)
        if (c.kun.isNotEmpty()) Text(fmtKun(c.kun), color = KunRed, fontSize = size.sp, textAlign = TextAlign.Center)
    } else if (c.reading.isNotEmpty() && c.reading != c.q) {
        Text(c.reading, color = KunRed, fontSize = size.sp, textAlign = TextAlign.Center)
    }
}

