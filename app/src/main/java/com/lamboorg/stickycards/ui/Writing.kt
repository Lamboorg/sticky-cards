package com.lamboorg.stickycards.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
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

/** A character drawn from its strokes, optionally animated once in stroke order (ミニアニメーション). */
@Composable
fun StrokeGlyph(strokes: List<List<Pt>>, color: Color, modifier: Modifier, animate: Boolean, highlight: Int = -1, upTo: Int = Int.MAX_VALUE) {
    val prog = remember(strokes, animate) { Animatable(if (animate) 0f else strokes.size.toFloat()) }
    LaunchedEffect(strokes, animate) {
        if (animate) prog.animateTo(strokes.size.toFloat(), tween(durationMillis = strokes.size * 220, easing = LinearEasing))
    }
    Canvas(modifier) {
        val sc = size.width / 109f
        val w = 5.5f * sc
        for (i in strokes.indices) {
            if (i > upTo) break
            val f = (prog.value - i).coerceIn(0f, 1f)
            drawStroke(strokes[i], if (i == highlight) KunRed else color, sc, w, f)
        }
    }
}

/**
 * Handwriting practice with stroke checking.
 * correctStrokes (書き方を直す) on: wrong strokes are rejected and the right one snaps in.
 * off: whatever you draw stays, nothing is checked (harder), and the answer is shown at the end.
 */
@Composable
fun WritingPad(
    strokes: List<List<Pt>>,
    accuracy: Int,
    correctStrokes: Boolean,
    modifier: Modifier = Modifier,
    showControls: Boolean = true,
    initialGuide: Boolean = false,
    resetKey: Any? = null,
    onComplete: (mistakes: Int) -> Unit = {},
) {
    var done by remember(strokes, resetKey) { mutableIntStateOf(0) }
    val userInk = remember(strokes, resetKey) { mutableStateListOf<List<Pt>>() }
    var current by remember(strokes, resetKey) { mutableStateOf<List<Pt>>(emptyList()) }
    var fails by remember(strokes, resetKey) { mutableIntStateOf(0) }
    var mistakes by remember(strokes, resetKey) { mutableIntStateOf(0) }
    var finished by remember(strokes, resetKey) { mutableStateOf(false) }
    var guide by remember(strokes, resetKey) { mutableStateOf(initialGuide) }
    var bad by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    val anim = remember(strokes) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val complete by rememberUpdatedState(onComplete)

    val ink = Color(0xFFF2F2F2)
    val latest = Color(0xFF0A84FF)
    val guideColor = Color(0xFF3E3E3E)
    val hint = Color(0x995A8FD8)

    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp, Color(0xFFCCCCCC))) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(strokes, resetKey, animating, correctStrokes, accuracy) {
                        if (animating) return@pointerInput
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
                                    complete(mistakes)
                                }
                            }
                            current = emptyList()
                        }
                    },
            ) {
                val sc = size.width / 109f
                val grid = Color(0xFF4A4A4A)
                val dash = 1.dp.toPx()
                drawLine(grid, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), dash)
                drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), dash)
                val w = 7.5f * sc
                if (guide || (finished && !correctStrokes)) strokes.forEach { drawStroke(it, guideColor, sc, w * 1.6f) }
                if (animating) {
                    for (i in strokes.indices) drawStroke(strokes[i], ink, sc, w, anim.value - i)
                } else {
                    if (correctStrokes) {
                        for (i in 0 until done) drawStroke(strokes[i], if (i == done - 1 && !finished) latest else ink, sc, w)
                        if (fails >= 2 && done < strokes.size) drawStroke(strokes[done], hint, sc, w)
                    } else {
                        userInk.forEach { drawStroke(it, ink, sc, w) }
                    }
                    if (current.size > 1) drawStroke(current, if (bad) KunRed else ink, sc, w)
                }
            }
        }
        if (showControls) {
            Spacer(Modifier.height(10.dp))
            Segmented(
                listOf("ガイド", "アニメート", "リセット"), -1,
                { i ->
                    when (i) {
                        0 -> { guide = !guide }
                        1 -> scope.launch {
                            animating = true
                            anim.snapTo(0f)
                            anim.animateTo(strokes.size.toFloat(), tween(durationMillis = strokes.size * 550, easing = LinearEasing))
                            animating = false
                        }
                        else -> {
                            done = 0; fails = 0; mistakes = 0; finished = false
                            userInk.clear()
                        }
                    }
                },
                Modifier.fillMaxWidth(), height = 44.dp, bg = Color(0xFF5E5E5E), selBg = Color(0xFF3A3A3A), textColor = Color(0xFFE0E0E0),
            )
        }
    }
}
