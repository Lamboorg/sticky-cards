package com.lamboorg.stickycards.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.Session
import com.lamboorg.stickycards.data.percentOf

private const val SLOTS = 12

@Composable
fun HistoryScreen(s: AppState) {
    val d = s.deck ?: return
    val rev = s.rev
    val hist = remember(rev, d) { d.history.takeLast(SLOTS) }
    val started = remember(rev, d) { d.history.firstOrNull()?.start ?: d.createdAt }
    val tm = rememberTextMeasurer()
    Column(Modifier.fillMaxSize().background(ChartBg)) {
        TopBar(left = { FolderButton { s.library = true } }, center = { Box(Modifier.width(240.dp), contentAlignment = Alignment.Center) { TitleText(d.name) } })
        Band("始まり: " + if (d.history.isEmpty()) "まだ" else relativeTime(started))
        if (hist.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("勉強するとここにグラフが出ます", color = Color(0xFFBBBBBB), textAlign = TextAlign.Center, modifier = Modifier.padding(30.dp))
            }
        } else {
            Canvas(Modifier.fillMaxWidth().weight(1.15f).padding(vertical = 10.dp)) { progressChart(hist, tm) }
            val avg = hist.map { it.ms }.average() / 60_000.0
            Band("平均時間: ${avg.toInt()}分 ・ 合計 ${duration(d.totalMs)}")
            Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp)) { timeChart(hist, tm) }
        }
    }
}

@Composable
private fun Band(text: String) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(Color.Black))
    Box(Modifier.fillMaxWidth().height(40.dp).background(Accent), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    Box(Modifier.fillMaxWidth().height(3.dp).background(Color.Black))
}

private class Plot(val left: Float, val top: Float, val w: Float, val h: Float) {
    val bottom get() = top + h
    fun slotX(i: Int) = left + w * (i + 0.5f) / SLOTS
    val barW get() = w / SLOTS * 0.86f
}

private fun DrawScope.plotArea(): Plot {
    val left = 14.dp.toPx()
    val right = 64.dp.toPx()
    val p = Plot(left, 6.dp.toPx(), size.width - left - right, size.height - 12.dp.toPx())
    drawRect(Color(0xFF4A4A4A), Offset(p.left, p.top), Size(p.w, p.h))
    for (k in 0..10) {
        val y = p.top + p.h * k / 10f
        drawLine(Color(0xFF262626), Offset(0f, y), Offset(p.left + p.w + 6.dp.toPx(), y), 2f)
    }
    return p
}

private fun DrawScope.tag(tm: TextMeasurer, text: String, x: Float, y: Float) {
    val layout = tm.measure(text, TextStyle(fontSize = 17.sp, color = Color.White, fontWeight = FontWeight.Bold))
    val h = layout.size.height + 10.dp.toPx()
    val w = layout.size.width + 18.dp.toPx()
    val path = Path()
    path.moveTo(x, y)
    path.lineTo(x + 10.dp.toPx(), y - h / 2)
    path.lineTo(x + w, y - h / 2)
    path.lineTo(x + w, y + h / 2)
    path.lineTo(x + 10.dp.toPx(), y + h / 2)
    path.close()
    drawPath(path, Color(0xFF5B8FD0))
    drawText(layout, topLeft = Offset(x + 12.dp.toPx(), y - layout.size.height / 2f))
}

/** Colour distribution after each session (stacked) with the progress % as a white line. */
private fun DrawScope.progressChart(hist: List<Session>, tm: TextMeasurer) {
    val p = plotArea()
    val offset = SLOTS - hist.size
    val line = Path()
    var lastY = p.bottom
    hist.forEachIndexed { i, sess ->
        val total = sess.counts.sum().coerceAtLeast(1)
        val x = p.slotX(i + offset)
        var y = p.bottom
        for (lv in 0..4) {
            val hh = p.h * sess.counts[lv] / total
            if (hh <= 0f) continue
            drawRect(levelColor(lv), Offset(x - p.barW / 2, y - hh), Size(p.barW, hh))
            y -= hh
        }
        val py = p.bottom - p.h * percentOf(sess.counts) / 100f
        if (i == 0) line.moveTo(x, py) else line.lineTo(x, py)
        lastY = py
    }
    drawPath(line, Color.White, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    tag(tm, "${percentOf(hist.last().counts)}%", p.left + p.w + 4.dp.toPx(), lastY)
}

private fun DrawScope.timeChart(hist: List<Session>, tm: TextMeasurer) {
    val p = plotArea()
    val offset = SLOTS - hist.size
    val max = (hist.maxOf { it.ms }).coerceAtLeast(60_000L).toFloat()
    hist.forEachIndexed { i, sess ->
        val hh = p.h * (sess.ms / max)
        val x = p.slotX(i + offset)
        drawRoundRect(Color(0xFFCCCCCC), Offset(x - p.barW / 2, p.bottom - hh), Size(p.barW, hh.coerceAtLeast(3f)), CornerRadius(0f, 0f))
    }
    val last = hist.last()
    tag(tm, "${last.ms / 60_000}m", p.left + p.w + 4.dp.toPx(), p.bottom - p.h * (last.ms / max))
}
