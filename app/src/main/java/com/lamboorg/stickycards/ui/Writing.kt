package com.lamboorg.stickycards.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.writing.Pt
import com.lamboorg.stickycards.writing.StrokeMatch
import com.lamboorg.stickycards.writing.SvgPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stroke order data for one character, loaded in the background. null while loading or when there is none. */
@Composable
fun rememberStrokes(s: AppState, ch: String): Pair<Boolean, List<List<Pt>>?> {
    var loaded by remember(ch) { mutableStateOf(false) }
    var strokes by remember(ch) { mutableStateOf<List<List<Pt>>?>(null) }
    LaunchedEffect(ch) {
        strokes = if (ch.length == 1) withContext(Dispatchers.IO) { s.dict?.strokes(ch)?.map { SvgPath.points(it) } } else null
        loaded = true
    }
    return loaded to strokes
}

/** Draws a polyline in 109-unit KanjiVG space; frac < 1 draws only the start (for animations). */
fun DrawScope.drawStroke(p: List<Pt>, color: Color, scale: Float, width: Float, frac: Float = 1f) {
    if (p.size < 2 || frac <= 0f) return
    val path = Path()
    path.moveTo(p[0].x * scale, p[0].y * scale)
    val last = (p.size - 1) * frac.coerceIn(0f, 1f)
    val full = last.toInt()
    for (i in 1..full) path.lineTo(p[i].x * scale, p[i].y * scale)
    if (full < p.size - 1) {
        val t = last - full
        val a = p[full]
        val b = p[full + 1]
        path.lineTo((a.x + (b.x - a.x) * t) * scale, (a.y + (b.y - a.y) * t) * scale)
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawGrid() {
    val grid = Color(0xFF4A4A4A)
    val w = 1.dp.toPx()
    drawLine(grid, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w)
    drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w)
}

/** A character drawn from its strokes, optionally animated once in stroke order (ミニアニメーション). */
@Composable
fun StrokeGlyph(
    strokes: List<List<Pt>>,
    color: Color,
    modifier: Modifier,
    animate: Boolean,
    highlight: Int = -1,
    upTo: Int = Int.MAX_VALUE,
    replay: Int = 0,
    widthFactor: Float = 5.5f,
) {
    val prog = remember(strokes, animate, replay) { Animatable(if (animate) 0f else strokes.size.toFloat()) }
    LaunchedEffect(strokes, animate, replay) {
        if (animate) prog.animateTo(strokes.size.toFloat(), tween(durationMillis = strokes.size * 260, easing = LinearEasing))
    }
    Canvas(modifier) {
        val sc = size.width / 109f
        val w = widthFactor * sc
        for (i in strokes.indices) {
            if (i > upTo) break
            val f = (prog.value - i).coerceIn(0f, 1f)
            drawStroke(strokes[i], if (i == highlight) KunRed else color, sc, w, f)
        }
    }
}

/** What the user wrote, for the comparison after the last stroke. */
class WriteResult(val ink: List<List<Pt>>, val mistakes: Int, val gaveUp: Boolean)

enum class PadMode {
    /** Detail screen: ガイド / アニメート / リセット. */
    PRACTICE,

    /** Study session: ヒント / 答え / リセット, like the original quiz. */
    QUIZ,
}

/**
 * Side by side after writing, like the original: the correct strokes animated on the left,
 * what you wrote on the right. Tap the left one to play it again.
 */
@Composable
fun WritingCompare(strokes: List<List<Pt>>, ink: List<List<Pt>>, modifier: Modifier = Modifier) {
    var replay by remember(strokes) { mutableIntStateOf(0) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color(0xFF1E1E1E))
                    .border(1.dp, Color(0xFF5A5A5A))
                    .clickable { replay++ },
            ) {
                Canvas(Modifier.fillMaxSize()) { drawGrid() }
                StrokeGlyph(strokes, Color(0xFF4A9BFF), Modifier.fillMaxSize(), animate = true, replay = replay, widthFactor = 7.5f)
            }
            Text("見本", color = SheetSub, fontSize = 13.sp)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color(0xFF1E1E1E))
                    .border(1.dp, Color(0xFF5A5A5A)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawGrid()
                    val sc = size.width / 109f
                    ink.forEach { drawStroke(it, Color(0xFFF2F2F2), sc, 7.5f * sc) }
                }
            }
            Text("あなた", color = SheetSub, fontSize = 13.sp)
        }
    }
}

/**
 * Handwriting with stroke checking.
 * correctStrokes (書き方を直す) on: wrong strokes are rejected and the right one snaps in.
 * off (default, like the original): whatever you draw stays and you compare it with the answer at the end.
 * After the last stroke (or 答え) it shows the comparison.
 */
@Composable
fun WritingPad(
    strokes: List<List<Pt>>,
    accuracy: Int,
    correctStrokes: Boolean,
    modifier: Modifier = Modifier,
    mode: PadMode = PadMode.PRACTICE,
    initialGuide: Boolean = false,
    resetKey: Any? = null,
    onDone: (WriteResult) -> Unit = {},
) {
    var done by remember(strokes, resetKey) { mutableIntStateOf(0) }
    val userInk = remember(strokes, resetKey) { mutableStateListOf<List<Pt>>() }
    var current by remember(strokes, resetKey) { mutableStateOf<List<Pt>>(emptyList()) }
    var fails by remember(strokes, resetKey) { mutableIntStateOf(0) }
    var mistakes by remember(strokes, resetKey) { mutableIntStateOf(0) }
    var finished by remember(strokes, resetKey) { mutableStateOf(false) }
    var guide by remember(strokes, resetKey) { mutableStateOf(initialGuide) }
    var hintAt by remember(strokes, resetKey) { mutableIntStateOf(-1) }
    var bad by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    val anim = remember(strokes) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val report by rememberUpdatedState(onDone)

    val ink = Color(0xFFF2F2F2)
    val latest = Color(0xFF0A84FF)
    val guideColor = Color(0xFF3E3E3E)
    val hint = Color(0x995A8FD8)

    fun reset() {
        done = 0; fails = 0; mistakes = 0; finished = false; hintAt = -1
        userInk.clear()
    }

    Column(modifier) {
        if (finished && mode == PadMode.PRACTICE) {
            WritingCompare(strokes, userInk.toList(), Modifier.fillMaxWidth())
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF1E1E1E)).border(1.dp, Color(0xFF6A6A6A))) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .testTag("writingPad")
                        .pointerInput(strokes, resetKey, animating, correctStrokes, accuracy, finished) {
                            if (animating || finished) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val sc = 109f / size.width
                                val pts = ArrayList<Pt>()
                                pts += Pt(down.position.x * sc, down.position.y * sc)
                                current = pts.toList()
                                down.consume()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    pts += Pt(ch.position.x * sc, ch.position.y * sc)
                                    current = pts.toList()
                                    ch.consume()
                                }
                                if (done < strokes.size && !finished) {
                                    if (!correctStrokes) {
                                        userInk.add(pts.toList())
                                        done++
                                    } else if (StrokeMatch.matches(pts, strokes[done], accuracy)) {
                                        userInk.add(pts.toList())
                                        done++
                                        fails = 0
                                    } else {
                                        fails++
                                        mistakes++
                                        bad = true
                                        scope.launch { delay(350); bad = false }
                                    }
                                    if (done == strokes.size) {
                                        finished = true
                                        report(WriteResult(userInk.toList(), mistakes, gaveUp = false))
                                    }
                                }
                                current = emptyList()
                            }
                        },
                ) {
                    drawGrid()
                    val sc = size.width / 109f
                    val w = 7.5f * sc
                    if (guide) strokes.forEach { drawStroke(it, guideColor, sc, w * 1.6f) }
                    if (animating) {
                        for (i in strokes.indices) drawStroke(strokes[i], ink, sc, w, anim.value - i)
                    } else {
                        val showHint = done < strokes.size && (hintAt == done || (correctStrokes && fails >= 2))
                        if (showHint) {
                            drawStroke(strokes[done], hint, sc, w)
                            strokes[done].firstOrNull()?.let { p -> drawCircle(latest, w * 0.55f, Offset(p.x * sc, p.y * sc)) }
                        }
                        if (correctStrokes) {
                            for (i in 0 until done) drawStroke(strokes[i], if (i == done - 1 && !finished) latest else ink, sc, w)
                        } else {
                            userInk.forEachIndexed { i, s -> drawStroke(s, if (i == userInk.size - 1 && !finished) latest else ink, sc, w) }
                        }
                        if (current.size > 1) drawStroke(current, if (bad) KunRed else ink, sc, w)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val labels = when {
            mode == PadMode.QUIZ -> listOf("ヒント", "答え", "リセット")
            finished -> listOf("もう一度")
            else -> listOf("ガイド", "アニメート", "リセット")
        }
        fun control(i: Int) {
            if (mode == PadMode.QUIZ) {
                when (i) {
                    0 -> {
                        hintAt = done
                        mistakes++
                    }
                    1 -> if (!finished) {
                        finished = true
                        report(WriteResult(userInk.toList(), mistakes, gaveUp = true))
                    }
                    else -> reset()
                }
            } else if (finished) {
                reset()
            } else if (i == 0) {
                guide = !guide
            } else if (i == 1) {
                scope.launch {
                    animating = true
                    anim.snapTo(0f)
                    anim.animateTo(strokes.size.toFloat(), tween(durationMillis = strokes.size * 550, easing = LinearEasing))
                    animating = false
                }
            } else {
                reset()
            }
        }
        Segmented(
            labels, -1, { control(it) },
            Modifier.fillMaxWidth(), height = 44.dp, bg = Color(0xFF5E5E5E), selBg = Color(0xFF3A3A3A), textColor = Color(0xFFE0E0E0),
        )
    }
}
