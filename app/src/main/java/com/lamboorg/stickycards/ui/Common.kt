package com.lamboorg.stickycards.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** iOS-style segmented control. selected = -1 makes it a row of plain buttons. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
    bg: Color? = null,
    selBg: Color? = null,
    textColor: Color? = null,
) {
    val pal = LocalPal.current
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(bg ?: pal.segBg)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .height(height - 4.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (sel) (selBg ?: pal.segSel) else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = textColor ?: pal.text, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
            if (i < options.size - 1 && i != selected && i + 1 != selected) {
                Box(Modifier.width(1.dp).height(height / 2).background(pal.line))
            }
        }
    }
}

@Composable
fun TopBar(left: @Composable RowScope.() -> Unit = {}, center: @Composable () -> Unit = {}, right: @Composable RowScope.() -> Unit = {}) {
    val pal = LocalPal.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(pal.bar)
            .padding(horizontal = 10.dp),
    ) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, content = left)
        Box(Modifier.align(Alignment.Center)) { center() }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = right)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
}

@Composable
fun TitleText(t: String) {
    Text(t, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = LocalPal.current.text)
}

@Composable
fun BarButton(text: String, onClick: () -> Unit, color: Color = Accent) {
    Text(
        text, color = color, fontSize = 18.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
fun BackButton(label: String = "", onClick: () -> Unit, color: Color = Accent) {
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chevron(color, left = true, modifier = Modifier.size(14.dp, 22.dp))
        if (label.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(label, color = color, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
        }
    }
}

@Composable
fun SectionHeader(text: String, top: Dp = 26.dp) {
    val pal = LocalPal.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(pal.bg)
            .padding(start = 18.dp, top = top, bottom = 8.dp),
    ) {
        Text(text, color = pal.sub, fontSize = 14.sp)
    }
}

@Composable
fun RowCell(accent: Color? = null, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val pal = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(pal.row)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (accent != null) Box(Modifier.width(5.dp).height(52.dp).background(accent))
        Row(
            Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
}

@Composable
fun NavRow(title: String, value: String? = null, accent: Color? = null, titleColor: Color? = null, onClick: () -> Unit) {
    val pal = LocalPal.current
    RowCell(accent, onClick) {
        Text(title, fontSize = 17.sp, color = titleColor ?: pal.text, modifier = Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 16.sp, color = pal.sub, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Chevron(pal.sub, left = false, modifier = Modifier.size(8.dp, 14.dp))
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, accent: Color? = null, sub: String? = null, onChange: (Boolean) -> Unit) {
    val pal = LocalPal.current
    RowCell(accent, onClick = { onChange(!checked) }) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, color = pal.text)
            if (sub != null) Text(sub, fontSize = 12.sp, color = pal.sub)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White, checkedBorderColor = Color(0xFF34C759)),
        )
    }
}

@Composable
fun SliderRow(title: String, value: Int, range: IntRange, label: (Int) -> String, accent: Color? = null, onChange: (Int) -> Unit) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxWidth().background(pal.row)) {
        Row(Modifier.fillMaxWidth().padding(start = if (accent != null) 21.dp else 16.dp, end = 16.dp, top = 10.dp)) {
            Text(title, fontSize = 16.sp, color = pal.text, modifier = Modifier.weight(1f))
            Text(label(value), fontSize = 16.sp, color = Accent)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(range.first, range.last)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent ?: Accent),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
    }
}

@Composable
fun Chevron(color: Color, left: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val p = Path()
        if (left) {
            p.moveTo(size.width, 0f); p.lineTo(0f, size.height / 2); p.lineTo(size.width, size.height)
        } else {
            p.moveTo(0f, 0f); p.lineTo(size.width, size.height / 2); p.lineTo(0f, size.height)
        }
        drawPath(p, color, style = Stroke(width = 2.6f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The blue folder button that opens the deck list. */
@Composable
fun FolderButton(onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(6.dp)) {
        Canvas(Modifier.size(34.dp, 26.dp)) {
            val w = size.width
            val h = size.height
            val s = 2.2f * density
            val p = Path()
            p.moveTo(s, h * 0.18f); p.lineTo(w * 0.36f, h * 0.18f); p.lineTo(w * 0.44f, h * 0.30f); p.lineTo(w - s, h * 0.30f)
            p.lineTo(w - s, h - s); p.lineTo(s, h - s); p.close()
            drawPath(p, Accent, style = Stroke(width = s, join = StrokeJoin.Round))
            drawLine(Accent, Offset(s, h * 0.42f), Offset(w - s, h * 0.42f), strokeWidth = s)
        }
    }
}

enum class Glyph { LIST, GRID, CARDS, CHART, BOOK, GEAR, PLUS, CLOSE, SPEAKER, FLAG }

@Composable
fun GlyphIcon(g: Glyph, color: Color, modifier: Modifier = Modifier.size(30.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = 2.4f * density
        when (g) {
            Glyph.LIST -> for (i in 0..3) {
                val y = h * (0.22f + i * 0.19f)
                drawRoundRect(color, Offset(w * 0.08f, y - sw), Size(w * 0.84f, sw * 2f), CornerRadius(sw, sw))
            }
            Glyph.GRID -> for (r in 0..1) for (c in 0..2) {
                drawRoundRect(color, Offset(w * (0.06f + c * 0.31f), h * (0.2f + r * 0.32f)), Size(w * 0.26f, h * 0.27f), CornerRadius(sw, sw))
            }
            Glyph.CARDS -> {
                rotate(-28f, Offset(w / 2, h / 2)) {
                    drawRoundRect(color.copy(alpha = 0.55f), Offset(w * 0.12f, h * 0.24f), Size(w * 0.76f, h * 0.52f), CornerRadius(sw * 1.5f))
                }
                rotate(-14f, Offset(w / 2, h / 2)) {
                    drawRoundRect(color, Offset(w * 0.12f, h * 0.26f), Size(w * 0.76f, h * 0.52f), CornerRadius(sw * 1.5f))
                    drawLine(Color.White, Offset(w * 0.25f, h * 0.45f), Offset(w * 0.72f, h * 0.45f), strokeWidth = sw * 0.7f)
                    drawLine(Color.White, Offset(w * 0.25f, h * 0.58f), Offset(w * 0.6f, h * 0.58f), strokeWidth = sw * 0.7f)
                }
            }
            Glyph.CHART -> {
                drawRect(color, Offset(w * 0.08f, h * 0.12f), Size(w * 0.84f, h * 0.78f), style = Stroke(sw * 0.8f))
                val hs = listOf(0.35f, 0.55f, 0.45f, 0.7f, 0.6f)
                hs.forEachIndexed { i, f ->
                    val bw = w * 0.12f
                    val x = w * 0.15f + i * w * 0.145f
                    drawRect(color, Offset(x, h * 0.86f - h * 0.7f * f), Size(bw, h * 0.7f * f))
                }
            }
            Glyph.BOOK -> {
                drawRoundRect(color, Offset(w * 0.24f, h * 0.08f), Size(w * 0.52f, h * 0.84f), CornerRadius(sw))
                drawRect(Color.White.copy(alpha = 0.5f), Offset(w * 0.30f, h * 0.10f), Size(w * 0.05f, h * 0.80f))
            }
            Glyph.GEAR -> {
                val cx = w / 2
                val cy = h / 2
                val r = w * 0.30f
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    drawLine(
                        color, Offset(cx, cy),
                        Offset(cx + (r * 1.45f * cos(a)).toFloat(), cy + (r * 1.45f * sin(a)).toFloat()),
                        strokeWidth = w * 0.16f,
                    )
                }
                drawCircle(color, r * 1.05f, Offset(cx, cy))
                drawCircle(Color.White, r * 0.42f, Offset(cx, cy))
            }
            Glyph.PLUS -> {
                drawLine(color, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.5f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.12f, h * 0.5f), Offset(w * 0.88f, h * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Glyph.CLOSE -> {
                drawLine(color, Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Glyph.SPEAKER -> {
                val p = Path()
                p.moveTo(w * 0.1f, h * 0.38f); p.lineTo(w * 0.3f, h * 0.38f); p.lineTo(w * 0.52f, h * 0.18f)
                p.lineTo(w * 0.52f, h * 0.82f); p.lineTo(w * 0.3f, h * 0.62f); p.lineTo(w * 0.1f, h * 0.62f); p.close()
                drawPath(p, color)
                drawArc(color, -45f, 90f, false, Offset(w * 0.42f, h * 0.3f), Size(w * 0.3f, h * 0.4f), style = Stroke(sw, cap = StrokeCap.Round))
                drawArc(color, -45f, 90f, false, Offset(w * 0.38f, h * 0.18f), Size(w * 0.5f, h * 0.64f), style = Stroke(sw, cap = StrokeCap.Round))
            }
            Glyph.FLAG -> {
                drawLine(color, Offset(w * 0.25f, h * 0.1f), Offset(w * 0.25f, h * 0.92f), strokeWidth = sw, cap = StrokeCap.Round)
                val p = Path()
                p.moveTo(w * 0.27f, h * 0.12f); p.lineTo(w * 0.85f, h * 0.3f); p.lineTo(w * 0.27f, h * 0.5f); p.close()
                drawPath(p, color)
            }
        }
    }
}

/** A sticky note: white with a coloured band and the punch hole. */
@Composable
fun StickyNote(level: Int, modifier: Modifier = Modifier, grey: Boolean = false, bandHeight: Dp = 10.dp, content: @Composable () -> Unit = {}) {
    val band = if (grey) Color(0xFF9E9E9E) else levelColor(level)
    Column(
        modifier
            .border(1.dp, Color(0xFFBDBDBD))
            .background(Color(0xFFFCFCFC)),
    ) {
        Box(Modifier.fillMaxWidth().height(bandHeight).background(band)) {
            Box(
                Modifier
                    .padding(start = bandHeight / 2)
                    .align(Alignment.CenterStart)
                    .size(bandHeight / 2.2f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2B3A5C)),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun Pill(text: String, color: Color, textColor: Color = Color.White, modifier: Modifier = Modifier) {
    Text(
        text, color = textColor, fontSize = 13.sp, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun SheetSection(title: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(SheetHeader).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = SheetText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (trailing != null) {
            Text(
                trailing, color = Color(0xFFCCCCCC), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onTrailing?.invoke() }.padding(horizontal = 6.dp),
            )
        }
    }
}

fun relativeTime(t: Long, now: Long = System.currentTimeMillis()): String {
    if (t <= 0L) return "未学習"
    val d = (now - t).coerceAtLeast(0L)
    val min = d / 60_000L
    val hr = min / 60
    val day = hr / 24
    return when {
        min < 1 -> "今"
        min < 60 -> "${min}分前"
        hr < 24 -> "${hr}時間前"
        day < 30 -> "${day}日前"
        day < 365 -> "${day / 30}ヶ月前"
        else -> "${day / 365}年前"
    }
}

fun duration(ms: Long): String {
    val m = ms / 60_000L
    return if (m < 60) "${m}分" else "${m / 60}時間 ${m % 60}分"
}
