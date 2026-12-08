package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                Box(Modifier.width(1.dp).height(height / 2).background((textColor ?: pal.text).copy(alpha = 0.25f)))
            }
        }
    }
}

/** Top bar that also paints the status bar area, so the screen goes edge to edge without a discoloured strip. */
@Composable
fun TopBar(
    left: @Composable RowScope.() -> Unit = {},
    center: @Composable () -> Unit = {},
    right: @Composable RowScope.() -> Unit = {},
    bg: Color? = null,
    line: Boolean = true,
) {
    val pal = LocalPal.current
    Box(
        Modifier
            .fillMaxWidth()
            .background(bg ?: pal.bar)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 10.dp),
    ) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, content = left)
        Box(Modifier.align(Alignment.Center)) { center() }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = right)
    }
    if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(if (bg != null) Color(0xFF000000) else pal.line))
}

@Composable
fun TitleText(t: String, color: Color? = null) {
    Text(t, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color ?: LocalPal.current.text)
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
            Text(label, color = color, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp))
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

/**
 * A settings row. The coloured strip runs the full height and continues across the separator lines,
 * so a section's strip is one unbroken bar (like the original).
 */
@Composable
fun RowCell(accent: Color? = null, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val pal = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(pal.row)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        if (accent != null) Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(pal.line))
        }
    }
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
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(pal.row)) {
        if (accent != null) Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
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
            Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(pal.line))
        }
    }
}

/** A settings sub-screen: pick one option (✓), like the original instead of a pop-up. */
@Composable
fun ChoicePage(
    title: String,
    back: String,
    options: List<String>,
    selected: Int,
    help: String? = null,
    accent: Color? = null,
    onBack: () -> Unit,
    onPick: (Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton(back, onBack) }, center = { TitleText(title) })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(" ", top = 18.dp)
            options.forEachIndexed { i, o ->
                RowCell(accent, onClick = { onPick(i) }) {
                    Text(o, fontSize = 17.sp, color = pal.text, modifier = Modifier.weight(1f))
                    if (i == selected) {
                        Canvas(Modifier.size(18.dp, 14.dp)) {
                            val p = Path()
                            p.moveTo(0f, size.height * 0.55f); p.lineTo(size.width * 0.38f, size.height); p.lineTo(size.width, 0f)
                            drawPath(p, Accent, style = Stroke(width = 2.6f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
            if (help != null) {
                Text(help, color = pal.sub, fontSize = 14.sp, modifier = Modifier.padding(18.dp))
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** A settings sub-screen with text. */
@Composable
fun TextPage(title: String, back: String, text: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().background(pal.bg)) {
        TopBar(left = { BackButton(back, onBack) }, center = { TitleText(title) })
        Text(
            text, color = pal.text, fontSize = 15.sp,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).background(pal.row).padding(18.dp),
        )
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

/** A five-pointed star whose visual centre is (cx, cy). */
fun starPath(cx: Float, cy: Float, r: Float): Path {
    val p = Path()
    val inner = r * 0.45f
    // a star's points reach higher than its body goes low, so shift it down to centre it optically
    val dy = r * 0.1f
    for (i in 0 until 10) {
        val rad = if (i % 2 == 0) r else inner
        val a = Math.toRadians(-90.0 + i * 36.0)
        val x = cx + (rad * cos(a)).toFloat()
        val y = cy + (rad * sin(a)).toFloat() + dy
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

enum class Glyph { LIST, GRID, CARDS, CHART, BOOK, GEAR, PLUS, CLOSE, SPEAKER, FLAG, STAR, CHECK }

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
            Glyph.STAR -> drawPath(starPath(w / 2, h / 2, minOf(w, h) * 0.46f), color, style = Stroke(sw, join = StrokeJoin.Round))
            Glyph.CHECK -> {
                val p = Path()
                p.moveTo(w * 0.12f, h * 0.52f); p.lineTo(w * 0.40f, h * 0.82f); p.lineTo(w * 0.90f, h * 0.16f)
                drawPath(p, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** The grey, glossy punch hole of a sticky (detail view header). */
@Composable
fun PunchHole(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color(0x55000000), r, Offset(c.x, c.y + r * 0.08f))
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFF2F2F2), Color(0xFFB9B9B9), Color(0xFF7E7E7E)),
                center = Offset(c.x - r * 0.35f, c.y - r * 0.4f), radius = r * 1.6f,
            ),
            r * 0.94f, c,
        )
    }
}

/** A sticky note: white with a coloured, slightly 3D band and the punch hole. */
@Composable
fun StickyNote(
    level: Int,
    modifier: Modifier = Modifier,
    grey: Boolean = false,
    bandHeight: Dp = 10.dp,
    dim: Boolean = false,
    content: @Composable () -> Unit = {},
) {
    val base = if (grey) Color(0xFF9E9E9E) else levelColor(level)
    val band = if (dim) lerp(base, Color(0xFF555555), 0.55f) else base
    val body = if (dim) listOf(Color(0xFF8E8E8E), Color(0xFF7A7A7A)) else listOf(Color.White, Color(0xFFE9E9E9))
    Column(modifier.shadow(3.dp, RectangleShape).background(Brush.verticalGradient(body))) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(bandHeight)
                .background(Brush.verticalGradient(listOf(lerp(band, Color.White, 0.25f), band, lerp(band, Color.Black, 0.12f)))),
        ) {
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

/** An icon-only control with a description (for TalkBack and tests). */
fun Modifier.described(text: String): Modifier = this.semantics { contentDescription = text }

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
