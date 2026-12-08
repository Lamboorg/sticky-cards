@file:OptIn(ExperimentalFoundationApi::class)

package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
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
import com.lamboorg.stickycards.data.KanjiInfo
import com.lamboorg.stickycards.data.StudyMode
import com.lamboorg.stickycards.study.Answer
import com.lamboorg.stickycards.study.Scheduler
import com.lamboorg.stickycards.study.StudySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val STYLES = listOf("Q = 見る", "Q = 書く", "Q = 英語", "Q = 読み", "2タップ", "Q = 音声")
val STYLE_HELP = listOf(
    "漢字・言葉 → 読みと意味",
    "意味と読み → 手で書いて見本と比べる",
    "英語 → 漢字・言葉",
    "読み → 漢字・言葉と意味",
    "漢字 → 読み → 全部",
    "音声 → 全部",
)
const val STYLE_AUTO = "自動"
const val STYLE_AUTO_HELP = "漢字とかなは書く、言葉は見て思い出す"

fun styleLabel(style: Int): String = if (style < 0) STYLE_AUTO else STYLES[style.coerceIn(0, STYLES.size - 1)]

/** Days until the goal day, or -1 without a goal. */
fun goalDaysLeft(d: Deck, now: Long): Int = if (d.goalDate <= 0L) -1 else Scheduler.daysToGoal(d, now).coerceAtLeast(0)

@Composable
fun StudyScreen(s: AppState) {
    val d = s.deck ?: return
    if (s.goalOpen && d.mode == StudyMode.STICKY) {
        GoalScreen(s, d, back = d.name) { s.goalOpen = false }
        return
    }
    val rev = s.rev
    val counts = remember(rev, d) { d.counts() }
    val pct = remember(rev, d) { d.percent() }
    val now = System.currentTimeMillis()
    val sticky = d.mode == StudyMode.STICKY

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
            Piles(counts, Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)) { s.showFiltered(it) }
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
        // goal calendar + info
        Row(Modifier.fillMaxWidth().height(116.dp).background(Color(0xFF3C3C3C))) {
            if (sticky) GoalCalendar(d, now, Modifier.fillMaxHeight().width(116.dp)) { s.goalOpen = true }
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                val todayText = if (!sticky) {
                    val due = remember(rev, d) { Scheduler.dueCount(d, now) }
                    val fresh = remember(rev, d) { Scheduler.newCount(d).coerceAtMost(s.settings.newPerSession) }
                    "復習 $due ・ 新規 $fresh"
                } else {
                    val left = remember(rev, d) { Scheduler.leftToday(d, now) }
                    if (left < 0) "ゴールなし" else if (left == 0) "目標達成 ✓" else "あと ${left}問"
                }
                InfoLine("今日", todayText) { if (sticky) { s.goalOpen = true } }
                InfoLine("勉強", relativeTime(d.lastStudied, now)) {}
                InfoLine("総計", duration(d.totalMs)) {}
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Accent, fontSize = 20.sp, modifier = Modifier.width(62.dp))
        Text(value, color = Color(0xFFEFEFEF), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The tear-off desk calendar under the stickies (Sticky mode). Empty with a ＋ until a goal is set,
 * then it shows the goal day on the binding and the days left on the page.
 */
@Composable
private fun GoalCalendar(d: Deck, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val days = goalDaysLeft(d, now)
    val md = if (d.goalDate > 0L) SimpleDateFormat("M月d日", Locale.JAPAN).format(Date(d.goalDate)) else "ゴール"
    Box(modifier.clickable(onClick = onClick).described("ゴール").padding(12.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 5.dp)
                .shadow(5.dp, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE8E8E8)))),
        ) {
            // the binding
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFEE6A5E), Color(0xFFD23B30), Color(0xFFB02E25)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(md, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            // stubs of the pages torn off before
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                val teeth = 9
                val tw = size.width / teeth
                val p = Path()
                p.moveTo(0f, 0f); p.lineTo(size.width, 0f)
                for (i in teeth downTo 1) {
                    p.lineTo(i * tw - tw * 0.5f, size.height)
                    p.lineTo((i - 1) * tw, size.height * 0.35f)
                }
                p.close()
                drawPath(p, Color(0xFFCFCFCF))
                drawLine(Color(0x33000000), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (days < 0) {
                    GlyphIcon(Glyph.PLUS, Color(0xFFB5B5B5), Modifier.size(32.dp))
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (days == 0) "今日" else "$days", color = Color(0xFF2E2E2E),
                            fontSize = if (days == 0 || days > 999) 22.sp else 32.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                        if (days > 0) Text("日", color = Color(0xFF777777), fontSize = 11.sp)
                    }
                }
            }
        }
        // the two rings holding the pages
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(2) {
                Box(
                    Modifier
                        .size(6.dp, 14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF7D7D7D), Color(0xFFF0F0F0), Color(0xFF7D7D7D)))),
                )
            }
        }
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
            if (i == 4) {
                // drawn, not a ★ glyph, so it sits in the middle of the circle
                drawPath(starPath(cx, cy, r * 0.66f), Color(0xFF333333))
            } else {
                val layout = tm.measure(LevelLabels[i], TextStyle(fontSize = (r / density * 1.15f).sp, color = Color(0xFF333333), fontWeight = FontWeight.Black))
                drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f))
            }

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

// ---------------------------------------------------------------------------------------------- goal

/** ゴール: pick the day everything should be ★ (Sticky mode). Like the original: date wheels, リセット, 毎日の勉強. */
@Composable
fun GoalScreen(s: AppState, d: Deck, back: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    val rev = s.rev
    val now = System.currentTimeMillis()
    val shown = remember(d) {
        Calendar.getInstance().apply { timeInMillis = if (d.goalDate > 0L) d.goalDate else now + 30 * DAY_MS }
    }
    var year by remember(d) { mutableIntStateOf(shown.get(Calendar.YEAR)) }
    var month by remember(d) { mutableIntStateOf(shown.get(Calendar.MONTH)) }
    var day by remember(d) { mutableIntStateOf(shown.get(Calendar.DAY_OF_MONTH)) }
    val firstYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val years = remember(firstYear) { (firstYear..firstYear + 5).toList() }
    val maxDay = remember(year, month) { Calendar.getInstance().apply { clear(); set(year, month, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH) }

    fun commit(y: Int, m: Int, dd: Int) {
        val c = Calendar.getInstance().apply {
            clear()
            set(y, m, 1)
            set(Calendar.DAY_OF_MONTH, dd.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.before(today)) c.timeInMillis = today.timeInMillis
        year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH); day = c.get(Calendar.DAY_OF_MONTH)
        d.goalDate = c.timeInMillis
        s.changed()
    }

    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(
            left = { BackButton(back, onBack) },
            center = { TitleText("ゴール") },
            right = { BarButton("リセット", { d.goalDate = 0L; s.changed() }) },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(if (d.goalDate > 0L) "全部★にする日" else "全部★にする日を選んでください")
            Row(Modifier.fillMaxWidth().background(pal.row).padding(horizontal = 12.dp)) {
                Wheel(years.map { "${it}年" }, years.indexOf(year).coerceAtLeast(0), Modifier.weight(1.3f)) { commit(years[it], month, day) }
                Wheel((1..12).map { "${it}月" }, month, Modifier.weight(1f)) { commit(year, it, day) }
                Wheel((1..maxDay).map { "${it}日" }, (day - 1).coerceIn(0, maxDay - 1), Modifier.weight(1f)) { commit(year, month, it + 1) }
            }
            if (d.goalDate <= 0L) {
                NavRow("この日にする", accent = Accent, titleColor = Accent) { commit(year, month, day) }
            }
            SectionHeader(" ")
            val target = remember(rev, d) { Scheduler.dailyTarget(d, now) }
            val left = remember(rev, d) { Scheduler.leftToday(d, now) }
            val days = goalDaysLeft(d, now)
            val toFinish = remember(rev, d) { Scheduler.remainingToFinish(d) }
            ValueRow("毎日の勉強", "$target")
            ValueRow("今日の残り", if (left < 0) "—" else "$left")
            ValueRow("ゴールまで", if (days < 0) "—" else if (days == 0) "今日" else "${days}日")
            ValueRow("全部★まで", "${toFinish}問")
            Text(
                "毎日の勉強は、ゴールの日までに全部★にするため1日に必要な正解の数です。" +
                    "1回正解するとStickyが1色進みます（赤から★まで4回）。",
                color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(18.dp),
            )
        }
    }
}

@Composable
private fun ValueRow(title: String, value: String) {
    val pal = LocalPal.current
    RowCell {
        Text(title, fontSize = 17.sp, color = pal.text, modifier = Modifier.weight(1f))
        Text(value, fontSize = 17.sp, color = pal.sub)
    }
}

/** An iOS-style picker wheel. Calls onSelect when it comes to rest on a new item. */
@Composable
fun Wheel(items: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val pal = LocalPal.current
    val itemH = 40.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onSelect)
    val centered by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: state.firstVisibleItemIndex
        }
    }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress && centered != selected && centered in items.indices) pick(centered)
    }
    LaunchedEffect(selected, items.size) {
        if (!state.isScrollInProgress && centered != selected && selected in items.indices) state.animateScrollToItem(selected)
    }
    Box(modifier.height(itemH * 5)) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemH)
                .background(pal.segBg.copy(alpha = 0.6f)),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemH * 2),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(items) { i, t ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemH)
                        .clickable { scope.launch { state.animateScrollToItem(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    val dist = abs(i - centered)
                    Text(
                        t, fontSize = if (dist == 0) 22.sp else 19.sp, maxLines = 1,
                        color = if (dist == 0) pal.text else pal.sub.copy(alpha = if (dist == 1) 0.9f else 0.5f),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- session

/**
 * The style used for a card. -1 (自動): kanji and kana are written, words are recalled.
 * 書く on a word falls back to 見る (you can't hand-write a whole word here).
 */
private fun effectiveStyle(style: Int, card: Card): Int = when {
    style < 0 -> if (card.kind == CardKind.WORD) 0 else 1
    style == 1 && card.kind == CardKind.WORD -> 0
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
    var written by remember(sess) { mutableStateOf<WriteResult?>(null) }
    val dx = remember(sess) { Animatable(0f) }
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
        written = null
        tick++
        if (card == null) finish()
    }

    fun fling(a: Answer) {
        scope.launch {
            when (a) {
                Answer.WRONG -> dx.animateTo(-threshold * 4, tween(180))
                else -> dx.animateTo(threshold * 4, tween(180))
            }
            answer(a)
            dx.snapTo(0f)
        }
    }

    BackHandler {
        if (summary) {
            summary = false
            s.endSession()
        } else {
            finish()
        }
    }
    LaunchedEffect(sess) {
        if (card == null) {
            s.endSession()
            s.toast(if (sess.mode == StudyMode.SRS) "今日の復習はもうありません" else "全部★です！")
        }
    }
    val c = card
    val base = if (c != null) effectiveStyle(d.style, c) else 0
    val (strokesLoaded, strokes) = if (c != null && base == 1) rememberStrokes(s, c.q) else (true to null)
    // no stroke data (a rare kanji): just look at it instead
    val style = if (base == 1 && strokesLoaded && strokes == null) 0 else base
    LaunchedEffect(c, step) {
        if (c == null) return@LaunchedEffect
        val revealNow = step == 2 || (style == 5 && step == 0)
        if (revealNow && st.autoAudio > 0 && (c.kind == CardKind.WORD || style == 5)) s.speakCard(c, st.autoAudio)
    }

    Column(Modifier.fillMaxSize().background(ChartBg)) {
        // header: ✕, how many are left (blue), score and time
        Box(Modifier.fillMaxWidth().background(Color(0xFF1A1A1A)).statusBarsPadding().height(52.dp).padding(horizontal = 12.dp)) {
            Box(
                Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(6.dp)).clickable { finish() }.described("終了").padding(6.dp),
            ) { GlyphIcon(Glyph.CLOSE, Color.White, Modifier.size(20.dp)) }
            val left = if (sess.mode == StudyMode.SRS) sess.remaining() + (if (c != null) 1 else 0) else {
                val today = Scheduler.leftToday(d, System.currentTimeMillis())
                if (today > 0) today else sess.remaining() + (if (c != null) 1 else 0)
            }
            Text(
                if (summary) "" else "$left", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
            val elapsed = remember(tick) { System.currentTimeMillis() - sess.startedAt }
            Text(
                "${sess.correct}/${sess.answered}   %d:%02d".format(elapsed / 60_000, (elapsed / 1000) % 60),
                color = Color(0xFFBBBBBB), fontSize = 15.sp, modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        // live colour counts
        val counts = remember(tick) { d.counts() }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (lv in 0..4) {
                Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(3.dp)).background(levelColor(lv)), contentAlignment = Alignment.Center) {
                    Text("${counts[lv]}", color = onLevel(lv), fontSize = 12.sp)
                }
            }
        }
        if (summary) {
            SummaryPage(s, sess, canContinue = card != null, onContinue = { summary = false }, onClose = { summary = false; s.endSession() })
        } else if (c != null) {
            val level = d.level(c)
            val number = remember(c, tick) { d.cards.indexOfFirst { it.key == c.key } + 1 }
            val writing = style == 1
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .padding(bottom = 8.dp)
                    .offset { IntOffset(dx.value.toInt(), 0) }
                    .rotate(dx.value / 45f)
                    .pointerInput(c, step) {
                        if (step < 2) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                when {
                                    dx.value > threshold -> fling(Answer.RIGHT)
                                    dx.value < -threshold -> fling(Answer.WRONG)
                                    else -> scope.launch { dx.animateTo(0f) }
                                }
                            },
                        ) { change, amount ->
                            change.consume()
                            scope.launch { dx.snapTo(dx.value + amount) }
                        }
                    },
            ) {
                SessionCard(level, number, grey = st.greySticky && step < 2) {
                    when {
                        step == 2 -> Reveal(s, c, strokes, written)
                        writing -> WriteQuestion(s, c, strokes) { r -> written = r; step = 2 }
                        else -> CardFace(s, c, style, step) { step = if (style == 4 && step == 0) 1 else 2 }
                    }
                }
                val tint = when {
                    dx.value > threshold / 2 -> Color(0x334CAF50)
                    dx.value < -threshold / 2 -> Color(0x33E53935)
                    else -> Color.Transparent
                }
                Box(Modifier.fillMaxSize().background(tint))
            }
            if (step < 2 && !writing) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .padding(bottom = 10.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF555555))
                        .clickable { step = if (style == 4 && step == 0) 1 else 2 },
                    contentAlignment = Alignment.Center,
                ) { Text(if (style == 4 && step == 0) "読みを見る" else "答えを見る", color = Color.White, fontSize = 19.sp) }
            } else if (step == 2) {
                AnswerBar(
                    onWrong = { fling(Answer.WRONG) },
                    onPerfect = { fling(Answer.PERFECT) },
                    onRight = { fling(Answer.RIGHT) },
                )
            }
        } else {
            Box(Modifier.weight(1f))
        }
    }
}

/** The study card: a sticky with its colour band (number + punch hole) on top of the dark sheet. */
@Composable
private fun SessionCard(level: Int, number: Int, grey: Boolean, content: @Composable () -> Unit) {
    val color = if (grey) Color(0xFF9E9E9E) else levelColor(level)
    Column(
        Modifier
            .fillMaxSize()
            .shadow(6.dp, RoundedCornerShape(3.dp))
            .clip(RoundedCornerShape(3.dp))
            .background(SheetBg),
    ) {
        StickyBand(color, if (grey) Color(0xFF333333) else onLevel(level), if (number > 0) "$number" else "", height = 38.dp)
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}

/** A sticky's coloured band: glossy, with the punch hole on the left and the card number. */
@Composable
fun StickyBand(color: Color, textColor: Color, number: String, height: androidx.compose.ui.unit.Dp, trailing: String = "") {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.28f), color, lerp(color, Color.Black, 0.14f))))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PunchHole(Modifier.size(height * 0.5f))
        Spacer(Modifier.width(12.dp))
        Text(number, color = textColor, fontSize = (height.value * 0.52f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (trailing.isNotEmpty()) Text(trailing, color = textColor.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1)
    }
}

/** Write the kanji / kana from its meaning and readings; ヒント, 答え and リセット under the pad. */
@Composable
private fun WriteQuestion(s: AppState, c: Card, strokes: List<List<com.lamboorg.stickycards.writing.Pt>>?, onDone: (WriteResult) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (c.kind == CardKind.KANA) {
            Text(c.reading.ifEmpty { c.meaning }, color = SheetText, fontSize = 30.sp, textAlign = TextAlign.Center)
        } else {
            Text(c.meaning, color = SheetText, fontSize = 20.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            ReadingsLine(c, 18)
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val side = minOf(maxWidth, maxHeight - 56.dp).coerceAtLeast(120.dp)
            if (strokes != null) {
                WritingPad(
                    strokes, s.settings.writeAccuracy, s.settings.correctStrokes,
                    modifier = Modifier.width(side), mode = PadMode.QUIZ, resetKey = c.key, onDone = onDone,
                )
            }
        }
    }
}

/** After answering: the comparison (when written), then everything about the sticky, like its detail page. */
@Composable
private fun Reveal(s: AppState, c: Card, strokes: List<List<com.lamboorg.stickycards.writing.Pt>>?, written: WriteResult?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (written != null && strokes != null) {
            WritingCompare(strokes, written.ink, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp))
            val note = when {
                written.gaveUp -> "答えを見ました"
                s.settings.correctStrokes && written.mistakes > 0 -> "ミス ${written.mistakes}回"
                s.settings.correctStrokes -> "ミスなし！"
                else -> ""
            }
            if (note.isNotEmpty()) {
                Text(
                    note, color = if (note == "ミスなし！") Color(0xFF7BD66A) else SheetSub, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
        when (c.kind) {
            CardKind.KANJI -> {
                val info by produceState<KanjiInfo?>(null, c.q) { value = withContext(Dispatchers.IO) { s.dict?.kanji(c.q) } }
                KanjiHead(c, info)
                KanjiExtras(s, c.q, info)
            }
            CardKind.KANA -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(c.q, color = SheetText, fontSize = 80.sp)
                Text(c.reading, color = KunRed, fontSize = 28.sp)
            }
            CardKind.WORD -> WordBody(s, c.q, c.reading, null, c)
        }
    }
}

/** The kanji with its readings and meaning, as at the top of its detail page. */
@Composable
private fun KanjiHead(c: Card, k: KanjiInfo?) {
    val on = k?.on ?: c.on
    val kun = fmtKun(k?.kun ?: c.kun)
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.q, color = SheetText, fontSize = 84.sp)
        Spacer(Modifier.width(16.dp))
        Column {
            if (on.isNotEmpty()) Text(on, color = OnBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (kun.isNotEmpty()) Text(kun, color = KunRed, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(k?.meaning ?: c.meaning, color = SheetText, fontSize = 17.sp)
        }
    }
}

/** ✗ / ★ / ✓ along the bottom, like the original. Swiping the card left/right works too. */
@Composable
private fun AnswerBar(onWrong: () -> Unit, onPerfect: () -> Unit, onRight: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF1A1A1A)).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnswerButton(Glyph.CLOSE, "わからない", Color(0xFFE43D3D), Modifier.weight(1f), onWrong)
        AnswerButton(Glyph.STAR, "余裕", Color(0xFFE0A800), Modifier.weight(1f), onPerfect)
        AnswerButton(Glyph.CHECK, "わかる", Color(0xFF4CAF50), Modifier.weight(1f), onRight)
    }
}

@Composable
private fun AnswerButton(g: Glyph, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF2E2E2E))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlyphIcon(g, color, Modifier.size(26.dp))
        Text(label, color = Color(0xFFDDDDDD), fontSize = 12.sp)
    }
}

/** End of a session: what changed, as a page instead of a pop-up. */
@Composable
private fun SummaryPage(s: AppState, sess: StudySession, canContinue: Boolean, onContinue: () -> Unit, onClose: () -> Unit) {
    val d = sess.deck
    val end = remember(sess) { d.counts() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (sess.deckFinished) "デック完了！全部★" else "おつかれさま", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        val pct = if (sess.answered == 0) 0 else sess.correct * 100 / sess.answered
        Text("回答 ${sess.answered}問 ・ 正解 ${sess.correct}問（$pct%）", color = SheetSub, fontSize = 16.sp)
        Text("時間 ${duration(System.currentTimeMillis() - sess.startedAt)}", color = SheetSub, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (lv in 0..4) {
                val diff = end[lv] - sess.startCounts[lv]
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    StickyNote(lv, Modifier.fillMaxWidth().height(64.dp), bandHeight = 13.dp) {
                        Text("${end[lv]}", color = Color(0xFF333333), fontSize = 22.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (diff == 0) "±0" else if (diff > 0) "+$diff" else "$diff",
                        color = if (diff == 0) SheetSub else if ((diff > 0) == (lv > 0)) Color(0xFF7BD66A) else Color(0xFFFF7A6E),
                        fontSize = 14.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        if (canContinue) {
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF555555)).clickable(onClick = onContinue),
                contentAlignment = Alignment.Center,
            ) { Text("続ける", color = Color.White, fontSize = 18.sp) }
            Spacer(Modifier.height(10.dp))
        }
        Box(
            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(10.dp)).background(Accent).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Text("閉じる", color = Color.White, fontSize = 18.sp) }
    }
}

/** The question side for the look-and-recall styles (見る, 英語, 読み, 2タップ, 音声). Tap to see the answer. */
@Composable
private fun CardFace(s: AppState, c: Card, style: Int, step: Int, onTap: () -> Unit) {
    val showQ = style == 0 || style == 4
    val showReading = style == 3 || (style == 4 && step >= 1)
    val showMeaning = style == 2
    Column(
        Modifier.fillMaxSize().clickable(onClick = onTap).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (style == 5) {
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(50)).background(Color(0xFF3A3A3A)).clickable { s.speakCard(c) },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.SPEAKER, Accent, Modifier.size(54.dp)) }
        }
        if (showQ) {
            Text(
                c.q, color = SheetText, textAlign = TextAlign.Center,
                fontSize = when {
                    c.q.length <= 1 -> 120.sp
                    c.q.length <= 3 -> 72.sp
                    c.q.length <= 6 -> 48.sp
                    else -> 32.sp
                },
            )
        }
        if (showReading) {
            Spacer(Modifier.height(8.dp))
            ReadingsLine(c, if (style == 3) 30 else 22)
        }
        if (showMeaning) {
            Spacer(Modifier.height(10.dp))
            Text(c.meaning, color = SheetText, fontSize = 28.sp, textAlign = TextAlign.Center)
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
