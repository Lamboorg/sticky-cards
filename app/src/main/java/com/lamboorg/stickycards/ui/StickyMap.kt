package com.lamboorg.stickycards.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Deck
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// content units: one sticky is 90 x 102 with a 10 gap
private const val CELL_W = 100f
private const val CELL_H = 112f
private const val GAP = 10f

/** Pan / zoom of the map, kept per deck while the app is open. */
private class MapView {
    var scale by mutableFloatStateOf(0f)
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var cols = 0

    /** The touch that stopped a fling shouldn't also open a sticky. */
    var stoppedFling = false
}

private val mapViews = HashMap<String, MapView>()

/**
 * Flip: the whole deck laid out as one big wall of stickies, like the original.
 * Pinch to zoom smoothly (all the way out to see every sticky), drag and fling to move around,
 * tap a sticky to open it, long-press for its menu.
 */
@Composable
fun StickyMap(s: AppState, d: Deck, items: List<BrowseItem>) {
    val n = items.size
    val opts = d.browse
    val density = LocalDensity.current
    var menuFor by remember { mutableIntStateOf(-1) }
    var menuAt by remember { mutableStateOf(Offset.Zero) }
    val view = remember(d.id) { mapViews.getOrPut(d.id) { MapView() } }
    val latestItems by rememberUpdatedState(items)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Brush.verticalGradient(listOf(Color(0xFF9A9A9A), Color(0xFF7C7C7C)))),
    ) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val margin = with(density) { 6.dp.toPx() }
        // roughly the screen's shape, so zooming all the way out shows every sticky
        val cols = remember(n, w, h) { ceil(sqrt(n * (w / h) * (CELL_H / CELL_W))).toInt().coerceIn(1, max(1, n)) }
        val rows = (n + cols - 1) / cols
        val contentW = cols * CELL_W + GAP
        val contentH = rows * CELL_H + GAP
        val minScale = min((w - 2 * margin) / contentW, (h - 2 * margin) / contentH).coerceAtMost(w / (3f * CELL_W))
        val maxScale = w / (1.4f * CELL_W)

        fun clamp() {
            view.scale = view.scale.coerceIn(minScale, max(minScale, maxScale))
            val cw = contentW * view.scale
            val ch = contentH * view.scale
            view.x = if (cw + 2 * margin <= w) (w - cw) / 2 else view.x.coerceIn(w - cw - margin, margin)
            view.y = if (ch + 2 * margin <= h) margin else view.y.coerceIn(h - ch - margin, margin)
        }

        if (view.scale == 0f || view.cols != cols) {
            if (view.scale == 0f) {
                view.scale = (w - 2 * margin) / (opts.zoom.coerceIn(2, 40) * CELL_W + GAP)
                view.x = margin
                view.y = margin
            }
            view.cols = cols
            clamp()
        }

        fun hit(p: Offset): Int {
            val cx = (p.x - view.x) / view.scale - GAP / 2
            val cy = (p.y - view.y) / view.scale - GAP / 2
            if (cx < 0 || cy < 0) return -1
            val c = floor(cx / CELL_W).toInt()
            val r = floor(cy / CELL_H).toInt()
            if (c >= cols) return -1
            val i = r * cols + c
            return if (i in 0 until latestItems.size) i else -1
        }

        val charPaint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textLocale = Locale.JAPAN
                color = Color(0xFF222222).toArgb()
            }
        }
        val smallPaint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textLocale = Locale.JAPAN
                color = Color(0xFF6A6A6A).toArgb()
            }
        }
        val numPaint = remember {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.DEFAULT_BOLD
            }
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .testTag("stickyMap")
                .pointerInput(cols, rows, w, h) {
                    detectTapGestures(
                        onTap = { p ->
                            val i = if (view.stoppedFling) -1 else hit(p)
                            if (i >= 0) s.details.add(Detail.Cards(latestItems.map { it.card }, i))
                        },
                        onLongPress = { p ->
                            val i = hit(p)
                            if (i >= 0) {
                                menuFor = i
                                menuAt = p
                            }
                        },
                    )
                }
                .pointerInput(cols, rows, w, h) {
                    val decay = splineBasedDecay<Offset>(this)
                    var flingJob: Job? = null
                    coroutineScope {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            view.stoppedFling = flingJob?.isActive == true
                            flingJob?.cancel()
                            var tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var pointers = 1
                            var moving = false
                            var panAcc = 0f
                            var zoomAcc = 1f
                            val slop = viewConfiguration.touchSlop
                            while (true) {
                                val ev = awaitPointerEvent()
                                val pressed = ev.changes.count { it.pressed }
                                if (pressed == 0) break
                                if (pressed != pointers) {
                                    pointers = pressed
                                    tracker = VelocityTracker()
                                }
                                val zoom = ev.calculateZoom()
                                val pan = ev.calculatePan()
                                if (!moving) {
                                    panAcc += pan.getDistance()
                                    zoomAcc *= zoom
                                    if (panAcc > slop || abs(1f - zoomAcc) > 0.03f) moving = true
                                }
                                if (moving) {
                                    val c = ev.calculateCentroid(useCurrent = false)
                                    val old = view.scale
                                    val target = (old * zoom).coerceIn(minScale, max(minScale, maxScale))
                                    val z = target / old
                                    view.x = c.x - (c.x - view.x) * z + pan.x
                                    view.y = c.y - (c.y - view.y) * z + pan.y
                                    view.scale = target
                                    clamp()
                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                    val now = ev.changes.first()
                                    tracker.addPosition(now.uptimeMillis, ev.calculateCentroid(useCurrent = true))
                                }
                            }
                            if (moving && pointers == 1) {
                                val v = tracker.calculateVelocity()
                                flingJob = launch {
                                    var last = Offset.Zero
                                    Animatable(Offset.Zero, Offset.VectorConverter).animateDecay(Offset(v.x, v.y), decay) {
                                        val delta = value - last
                                        last = value
                                        view.x += delta.x
                                        view.y += delta.y
                                        clamp()
                                    }
                                }
                            }
                            if (moving) {
                                // remember roughly how far in you were zoomed, for next time
                                val across = (w / (CELL_W * view.scale)).roundToInt().coerceIn(2, 40)
                                if (across != d.browse.zoom) {
                                    d.browse = d.browse.copy(zoom = across)
                                    s.changed()
                                }
                            }
                        }
                    }
                },
        ) {
            val sc = view.scale
            val ox = view.x
            val oy = view.y
            val list = items
            val tw = (CELL_W - GAP) * sc
            val th = (CELL_H - GAP) * sc
            val c0 = floor((-ox / sc - GAP) / CELL_W).toInt().coerceAtLeast(0)
            val c1 = ceil((size.width - ox) / sc / CELL_W).toInt().coerceAtMost(cols - 1)
            val r0 = floor((-oy / sc - GAP) / CELL_H).toInt().coerceAtLeast(0)
            val r1 = ceil((size.height - oy) / sc / CELL_H).toInt().coerceAtMost(rows - 1)
            val tiny = tw < 9f
            val detail = tw > 24f
            val bh = th * 0.2f
            for (r in r0..r1) {
                for (c in c0..c1) {
                    val i = r * cols + c
                    if (i >= list.size) break
                    val item = list[i]
                    val x = ox + (GAP + c * CELL_W) * sc
                    val y = oy + (GAP + r * CELL_H) * sc
                    val col = levelColor(item.level)
                    if (tiny) {
                        drawRect(col, Offset(x, y), Size(tw, th))
                        continue
                    }
                    // shadow: the sticky stands off the wall a little
                    drawRect(Color(0x40000000), Offset(x + tw * 0.05f, y + th * 0.06f), Size(tw, th))
                    // paper, slightly darker towards the bottom
                    drawRect(Color(0xFFFBFBFB), Offset(x, y), Size(tw, th))
                    drawRect(Color(0x14000000), Offset(x, y + th * 0.62f), Size(tw, th * 0.38f))
                    drawRect(Color(0x0F000000), Offset(x, y + th * 0.84f), Size(tw, th * 0.16f))
                    // the colour band with a highlight and a shade
                    drawRect(col, Offset(x, y), Size(tw, bh))
                    drawRect(lerp(col, Color.White, 0.35f), Offset(x, y), Size(tw, bh * 0.3f))
                    drawRect(lerp(col, Color.Black, 0.18f), Offset(x, y + bh * 0.82f), Size(tw, bh * 0.18f))
                    if (detail) {
                        // the punch hole
                        val hr = bh * 0.24f
                        val hc = Offset(x + bh * 0.6f, y + bh * 0.5f)
                        drawCircle(Color(0xFF55585E), hr, hc)
                        drawCircle(Color(0x99FFFFFF), hr, hc.copy(y = hc.y + hr * 0.25f), style = Stroke(width = max(1f, hr * 0.28f)))
                        drawCircle(Color(0xFF3A3D42), hr * 0.78f, hc)
                    }
                    if (item.flagged && detail) {
                        val fp = Path()
                        fp.moveTo(x + tw, y); fp.lineTo(x + tw, y + bh * 1.6f); fp.lineTo(x + tw - bh * 1.6f, y); fp.close()
                        drawPath(fp, Color(0xFF1E2A44))
                    }
                    drawIntoCanvas { cv ->
                        val nc = cv.nativeCanvas
                        if (opts.numbers && tw > 44f) {
                            numPaint.textSize = bh * 0.62f
                            numPaint.color = onLevel(item.level).toArgb()
                            nc.drawText("${item.index + 1}", x + tw - bh * (if (item.flagged) 1.5f else 0.35f), y + bh * 0.74f, numPaint)
                        }
                        if (tw > 13f) {
                            val q = item.card.q
                            val hasReading = tw > 64f && opts.content != 3
                            val area = th - bh - (if (hasReading) th * 0.18f else 0f)
                            val fs = if (q.length <= 1) min(area * 0.72f, tw * 0.74f) else min(area * 0.6f, tw * 0.92f / q.length)
                            charPaint.textSize = fs
                            val cy = y + bh + area / 2 + fs * 0.36f
                            nc.drawText(q, x + tw / 2, cy, charPaint)
                            if (hasReading) {
                                val cd = item.card
                                val rd = if (cd.kind == CardKind.KANJI) cd.on.split('、').firstOrNull().orEmpty().ifEmpty { fmtKun(cd.kun.split('、').first()) } else cd.reading
                                if (rd.isNotEmpty() && rd != q) {
                                    smallPaint.textSize = min(th * 0.11f, tw * 0.9f / rd.length.coerceAtLeast(1))
                                    nc.drawText(rd, x + tw / 2, y + th - th * 0.06f, smallPaint)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (menuFor in items.indices) {
            Box(Modifier.offset { IntOffset(menuAt.x.toInt(), menuAt.y.toInt()) }) {
                CardMenu(s, d, items[menuFor].card, expanded = true, onDismiss = { menuFor = -1 })
            }
        }
    }
}
