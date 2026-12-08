@file:OptIn(ExperimentalFoundationApi::class)

package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.DeckInfo
import com.lamboorg.stickycards.data.Kana
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class BrowseItem(val card: Card, val index: Int, val level: Int, val flagged: Boolean)

fun fmtKun(s: String) = s.replace('.', '・')

fun browseItems(d: Deck, query: String, seed: Int): List<BrowseItem> {
    val q = query.trim()
    val qh = Kana.toHiragana(q)
    var list = d.cards.mapIndexed { i, c -> BrowseItem(c, i, d.level(c), d.peek(c)?.flagged == true) }
    if (q.isNotEmpty()) {
        list = list.filter {
            it.card.q.contains(q) || (qh.isNotEmpty() && Kana.toHiragana(it.card.readingLine.replace(".", "")).contains(qh)) ||
                it.card.meaning.contains(q, ignoreCase = true)
        }
    }
    val f = d.browse.filter
    if (f in 0..4) list = list.filter { it.level == f } else if (f == 5) list = list.filter { it.flagged }
    return when (d.browse.sort) {
        1 -> list.sortedBy { it.level }
        2 -> list.shuffled(Random(seed))
        3 -> list.sortedByDescending { d.peek(it.card)?.wrong ?: 0 }
        4 -> list.sortedByDescending { d.peek(it.card)?.lastAsked ?: 0L }
        5 -> list.sortedByDescending { it.flagged }
        else -> list
    }
}

@Composable
fun BrowseScreen(s: AppState) {
    val d = s.deck ?: return
    val pal = LocalPal.current
    var query by remember(d.id) { mutableStateOf("") }
    val seed = remember(d.id) { Random.nextInt() }
    val rev = s.rev
    val items = remember(rev, query, d) { browseItems(d, query, seed) }
    val opts = d.browse

    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = { FolderButton { s.library = true } },
            center = {
                Segmented(
                    listOf("Flip", "設定"), -1,
                    { i -> if (i == 0) { d.browse = opts.copy(tile = !opts.tile); s.changed() } else { s.listSettings = true } },
                    Modifier.width(220.dp),
                )
            },
            right = {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable { s.addDialog = true }.padding(8.dp)) {
                    GlyphIcon(Glyph.PLUS, Accent, Modifier.size(26.dp))
                }
            },
        )
        SearchField(query, { query = it }, placeholder = d.name)
        if (opts.filter != -1) {
            Row(
                Modifier.fillMaxWidth().background(pal.row).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "表示: " + (if (opts.filter == 5) "フラグ" else LevelLabels[opts.filter]) + "  (${items.size})",
                    color = pal.sub, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                Text("全て表示", color = Accent, fontSize = 14.sp, modifier = Modifier.clickable { d.browse = opts.copy(filter = -1); s.changed() })
            }
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (d.cards.isEmpty()) "このデックは空です。＋で追加できます" else "該当なし", color = pal.sub)
            }
        } else if (opts.tile) {
            TileView(s, d, items)
        } else {
            ListView(s, d, items)
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    val pal = LocalPal.current
    val bg = if (dark) Color(0xFF3A3A3C) else pal.segBg
    val fg = if (dark) Color.White else pal.text
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val r = size.width * 0.32f
            drawCircle(Grey, r, Offset(size.width * 0.42f, size.height * 0.42f), style = Stroke(2.2f * density))
            drawLine(Grey, Offset(size.width * 0.66f, size.height * 0.66f), Offset(size.width * 0.95f, size.height * 0.95f), strokeWidth = 2.4f * density)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = Grey, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(fontSize = 19.sp, color = fg),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(Grey).clickable { onChange("") }, contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.CLOSE, Color.White, Modifier.size(10.dp))
            }
        }
    }
}

private fun questionWidth(d: Deck, opts: com.lamboorg.stickycards.data.BrowseOpts): Dp {
    val longest = d.cards.maxOfOrNull { it.q.length } ?: 1
    if (opts.autoWidth) return (longest * 26 + 20).coerceIn(60, 220).dp
    return if (longest <= 1) 60.dp else 120.dp
}

@Composable
private fun ListView(s: AppState, d: Deck, items: List<BrowseItem>) {
    val pal = LocalPal.current
    val opts = d.browse
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val qWidth = remember(d.id, opts.autoWidth, s.rev) { questionWidth(d, opts) }
    var menuFor by remember { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight().background(pal.row), state = listState) {
            itemsIndexed(items, key = { _, it -> it.index }) { pos, item ->
                Box {
                    ListRow(
                        item, opts, qWidth,
                        onClick = { s.details.add(Detail.Cards(items.map { it.card }, pos)) },
                        onLong = { menuFor = item.index },
                        onFlag = {
                            val st = d.state(item.card)
                            st.flagged = !st.flagged
                            s.changed()
                        },
                    )
                    CardMenu(s, d, item.card, expanded = menuFor == item.index, onDismiss = { menuFor = -1 })
                }
            }
        }
        ColourMap(items, listState.firstVisibleItemIndex, listState.layoutInfo.visibleItemsInfo.size) { idx ->
            scope.launch { listState.scrollToItem(idx.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
        }
    }
}

@Composable
private fun ListRow(item: BrowseItem, opts: com.lamboorg.stickycards.data.BrowseOpts, qWidth: Dp, onClick: () -> Unit, onLong: () -> Unit, onFlag: () -> Unit) {
    val pal = LocalPal.current
    val c = item.card
    Column {
        Row(
            Modifier.fillMaxWidth().height(62.dp).combinedClickable(onClick = onClick, onLongClick = onLong),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(48.dp).fillMaxHeight().background(levelColor(item.level)).clickable(onClick = onFlag),
                contentAlignment = Alignment.Center,
            ) {
                if (opts.numbers) Text("${item.index + 1}", color = onLevel(item.level), fontSize = 15.sp)
                if (item.flagged) {
                    GlyphIcon(Glyph.FLAG, Color(0xFF1E2A44), Modifier.align(Alignment.TopEnd).padding(3.dp).size(14.dp))
                }
            }
            Box(Modifier.width(qWidth).fillMaxHeight().background(pal.boxBg), contentAlignment = Alignment.Center) {
                Text(
                    c.q, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = when {
                        c.q.length <= 1 -> 32.sp
                        c.q.length <= 3 -> 22.sp
                        else -> 18.sp
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                if (opts.content == 0 || opts.content == 2) {
                    if (c.kind == CardKind.KANJI) {
                        Row {
                            Text(c.on, color = OnBlue, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.on.isNotEmpty() && c.kun.isNotEmpty()) Spacer(Modifier.width(12.dp))
                            Text(fmtKun(c.kun), color = KunRed, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Text(c.reading, color = KunRed, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (opts.content == 0 || opts.content == 1) {
                    Text(c.meaning, color = pal.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
    }
}

/** The colour strip on the right: every sticky's colour over the whole deck. Tap or drag to jump. */
@Composable
private fun ColourMap(items: List<BrowseItem>, first: Int, visible: Int, onJump: (Int) -> Unit) {
    val n = items.size
    Canvas(
        Modifier
            .width(18.dp)
            .fillMaxHeight()
            .background(Color(0xFFDDDDDD))
            .pointerInput(n) { detectTapGestures { o -> onJump((o.y / size.height * n).toInt()) } }
            .pointerInput(n) { detectVerticalDragGestures { change, _ -> onJump((change.position.y / size.height * n).toInt()) } },
    ) {
        if (n == 0) return@Canvas
        val h = size.height / n
        for ((i, it) in items.withIndex()) {
            drawRect(levelColor(it.level), Offset(0f, i * h), Size(size.width, h.coerceAtLeast(1f)))
        }
        drawRect(
            Color(0x66000000), Offset(0f, first * h), Size(size.width, (visible * h).coerceAtLeast(4f)),
        )
    }
}

@Composable
private fun TileView(s: AppState, d: Deck, items: List<BrowseItem>) {
    val opts = d.browse
    val cols = opts.zoom.coerceIn(3, 15)
    val state = rememberLazyGridState()
    var menuFor by remember { mutableIntStateOf(-1) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        state = state,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFB8B8B8))
            .pointerInput(cols) {
                // pinch to zoom: changes the number of columns
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var acc = 1f
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            acc *= event.calculateZoom()
                            val cur = d.browse.zoom
                            if (acc > 1.3f && cur > 3) { d.browse = d.browse.copy(zoom = cur - 1); s.changed(); acc = 1f }
                            if (acc < 0.77f && cur < 15) { d.browse = d.browse.copy(zoom = cur + 1); s.changed(); acc = 1f }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(items, key = { _, it -> it.index }) { pos, item ->
            Box {
                Tile(item, opts.numbers, cols,
                    onClick = { s.details.add(Detail.Cards(items.map { it.card }, pos)) },
                    onLong = { menuFor = item.index })
                CardMenu(s, d, item.card, expanded = menuFor == item.index, onDismiss = { menuFor = -1 })
            }
        }
    }
}

@Composable
private fun Tile(item: BrowseItem, numbers: Boolean, cols: Int, onClick: () -> Unit, onLong: () -> Unit) {
    val c = item.card
    val big = (150f / cols).coerceIn(10f, 48f)
    Column(
        Modifier
            .aspectRatio(0.86f)
            .background(Color(0xFFFCFCFC))
            .combinedClickable(onClick = onClick, onLongClick = onLong),
    ) {
        Box(Modifier.fillMaxWidth().height((big * 0.42f).dp.coerceAtLeast(5.dp)).background(levelColor(item.level)), contentAlignment = Alignment.Center) {
            if (numbers && cols <= 12) Text("${item.index + 1}", fontSize = (big * 0.28f).sp, color = onLevel(item.level), maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Text(
                c.q, color = Color(0xFF222222), maxLines = 1, overflow = TextOverflow.Clip,
                fontSize = (if (c.q.length <= 1) big else big * 1.6f / c.q.length.coerceAtLeast(2)).sp,
            )
        }
        if (cols <= 12) {
            val r = if (c.kind == CardKind.KANJI) c.on.split('、').firstOrNull().orEmpty().ifEmpty { fmtKun(c.kun.split('、').first()) } else c.reading
            Text(
                r, fontSize = (big * 0.26f).coerceAtLeast(7f).sp, color = Color(0xFF666666), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun CardMenu(s: AppState, d: Deck, card: Card, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (lv in 0..4) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)).background(levelColor(lv)).clickable {
                                val st = d.state(card)
                                st.level = lv
                                st.seen = true
                                if (lv == 4) st.greenAt = System.currentTimeMillis()
                                s.changed()
                                onDismiss()
                            },
                            contentAlignment = Alignment.Center,
                        ) { Text(LevelLabels[lv], color = onLevel(lv)) }
                    }
                }
            },
            onClick = {},
        )
        val flagged = d.peek(card)?.flagged == true
        DropdownMenuItem(text = { Text(if (flagged) "フラグを外す" else "フラグ") }, onClick = {
            d.state(card).flagged = !flagged
            s.changed()
            onDismiss()
        })
        DropdownMenuItem(text = { Text("音声") }, onClick = { s.speak(if (card.kind == CardKind.KANJI) card.q else card.reading.ifEmpty { card.q }); onDismiss() })
        DropdownMenuItem(text = { Text("削除", color = Color(0xFFE53935)) }, onClick = {
            d.cards.removeAll { it.key == card.key }
            d.states.remove(card.key)
            d.cardsEdited = true
            s.changed()
            onDismiss()
        })
    }
}

// ---------------------------------------------------------------------------------------------- List settings

@Composable
fun ListSettingsScreen(s: AppState) {
    val d = s.deck ?: return
    val pal = LocalPal.current
    BackHandler { s.listSettings = false }
    var range by remember { mutableIntStateOf(-1) }
    val o = d.browse
    fun set(n: com.lamboorg.stickycards.data.BrowseOpts) { d.browse = n; s.changed() }
    Column(Modifier.fillMaxSize()) {
        TopBar(left = { BackButton(onClick = { s.listSettings = false }) }, center = { TitleText("Listの画面") })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("ソート")
            Box(Modifier.fillMaxWidth().background(pal.row).padding(12.dp)) {
                Segmented(listOf("ABC", "色", "不特定", "不正解", "日付", "フラグ"), o.sort, { set(o.copy(sort = it)) }, Modifier.fillMaxWidth(), height = 40.dp)
            }
            SectionHeader("表示")
            Box(Modifier.fillMaxWidth().background(pal.row).padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(9.dp)).background(pal.segBg).padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val labels = listOf("全て", "1", "2", "3", "4", "★", "フラグ")
                    labels.forEachIndexed { i, l ->
                        val value = if (i == 0) -1 else i - 1
                        val sel = o.filter == value
                        val bg = when {
                            i in 1..5 -> levelColor(i - 1)
                            sel -> pal.segSel
                            else -> Color.Transparent
                        }
                        Box(
                            Modifier
                                .weight(if (i == 0 || i == 6) 1.3f else 1f)
                                .fillMaxHeight()
                                .padding(horizontal = 1.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(bg)
                                .clickable { set(o.copy(filter = value)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                l, fontSize = 15.sp,
                                color = if (i in 1..5) onLevel(i - 1).copy(alpha = if (sel) 1f else 0.6f) else pal.text,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (sel && i in 1..5) {
                                Box(Modifier.fillMaxSize().padding(2.dp).clip(RoundedCornerShape(5.dp)).background(Color(0x33000000)))
                            }
                        }
                    }
                }
            }
            SectionHeader("STICKY")
            SwitchRow("数字を表示", o.numbers) { set(o.copy(numbers = it)) }
            var contentMenu by remember { mutableStateOf(false) }
            val contentLabels = listOf("英語とカナ", "英語", "カナ", "なし")
            Box {
                NavRow("内容", contentLabels[o.content.coerceIn(0, 3)]) { contentMenu = true }
                DropdownMenu(expanded = contentMenu, onDismissRequest = { contentMenu = false }) {
                    contentLabels.forEachIndexed { i, l ->
                        DropdownMenuItem(text = { Text(l) }, onClick = { set(o.copy(content = i)); contentMenu = false })
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(pal.row).padding(12.dp)) {
                Segmented(listOf("コピー", "移動", "削除"), -1, { range = it }, Modifier.fillMaxWidth(), height = 40.dp)
            }
            SectionHeader("その他")
            SliderRow("ズーム（タイルの列）", o.zoom, 3..15, { "${it}列" }) { set(o.copy(zoom = it)) }
            SwitchRow("自動に幅を設定", o.autoWidth) { set(o.copy(autoWidth = it)) }
            Spacer(Modifier.height(40.dp))
        }
    }
    if (range >= 0) RangeDialog(s, d, range) { range = -1 }
}

/** コピー / 移動 / 削除 for a range of stickies (by their numbers). */
@Composable
private fun RangeDialog(s: AppState, d: Deck, action: Int, onDone: () -> Unit) {
    var from by remember { mutableStateOf("1") }
    var to by remember { mutableStateOf(d.cards.size.toString()) }
    var decks by remember { mutableStateOf<List<DeckInfo>>(emptyList()) }
    var target by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        decks = withContext(Dispatchers.IO) { s.store.list() }.filter { it.id != d.id }
    }
    val title = listOf("コピー", "移動", "削除")[action]
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("$title（番号で範囲を指定）") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(from, { from = it.filter(Char::isDigit) }, label = { Text("から") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(to, { to = it.filter(Char::isDigit) }, label = { Text("まで") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                if (action < 2) {
                    Spacer(Modifier.height(10.dp))
                    Text("先のデック:", fontSize = 14.sp)
                    Column(Modifier.height(220.dp).verticalScroll(rememberScrollState())) {
                        for (info in decks) {
                            Text(
                                info.name, fontSize = 16.sp,
                                color = if (target == info.id) Accent else LocalPal.current.text,
                                fontWeight = if (target == info.id) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth().clickable { target = info.id }.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = (from.toIntOrNull() ?: 1).coerceAtLeast(1) - 1
                val b = (to.toIntOrNull() ?: d.cards.size).coerceAtMost(d.cards.size) - 1
                if (a > b) { onDone(); return@TextButton }
                val picked = d.cards.subList(a, b + 1).toList()
                if (action == 2) {
                    d.cards.removeAll(picked.toSet())
                    d.cardsEdited = true
                    s.changed()
                    s.toast("${picked.size}枚を削除しました")
                    onDone()
                    return@TextButton
                }
                val t = target ?: return@TextButton
                val states = picked.associate { it.key to d.peek(it) }
                s.launch {
                    withContext(Dispatchers.IO) {
                        val other = s.store.load(t)
                        for (c in picked) {
                            if (other.cards.none { it.key == c.key }) other.cards += c
                            states[c.key]?.let { st -> other.state(c).copyFrom(st) }
                        }
                        other.cardsEdited = true
                        s.store.save(other)
                    }
                    if (action == 1) {
                        d.cards.removeAll(picked.toSet())
                        d.cardsEdited = true
                        s.changed()
                    }
                    s.toast("${picked.size}枚を${title}しました")
                }
                onDone()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("キャンセル") } },
    )
}

// ---------------------------------------------------------------------------------------------- add

@Composable
fun AddStickyDialog(s: AppState) {
    val d = s.deck ?: run { s.addDialog = false; return }
    var q by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { s.addDialog = false },
        title = { Text("Stickyを追加（${d.name}）") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("問題（漢字・言葉）") }, singleLine = true)
                OutlinedTextField(reading, { reading = it }, label = { Text("読み") }, singleLine = true)
                OutlinedTextField(meaning, { meaning = it }, label = { Text("意味") }, singleLine = true)
                Spacer(Modifier.height(6.dp))
                Text("漢字1文字や辞書にある言葉なら、読みと意味は空のままで自動で入ります。", fontSize = 12.sp, color = Grey)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = q.trim()
                if (t.isEmpty()) return@TextButton
                val card = makeCard(s, t, reading.trim(), meaning.trim())
                if (s.addCardToCurrent(card)) s.toast("追加しました") else s.toast("もう入っています")
                s.addDialog = false
            }) { Text("追加") }
        },
        dismissButton = { TextButton(onClick = { s.addDialog = false }) { Text("キャンセル") } },
    )
}

fun makeCard(s: AppState, q: String, reading: String, meaning: String): Card {
    if (q.length == 1 && Kana.isKanji(q[0]) && reading.isEmpty()) {
        val c = s.store.makeKanjiCard(q)
        return if (meaning.isNotEmpty()) Card(CardKind.KANJI, q, "", meaning, c.on, c.kun) else c
    }
    if (q.length == 1 && Kana.isKana(q[0])) return Card(CardKind.KANA, q, reading, meaning.ifEmpty { reading })
    var r = reading
    var m = meaning
    if (r.isEmpty() || m.isEmpty()) {
        val e = s.dict?.findEntry(q, r.ifEmpty { null })
        if (e != null) {
            if (r.isEmpty()) r = e.reading
            if (m.isEmpty()) m = e.shortGloss()
        }
    }
    return Card(CardKind.WORD, q, r, m)
}
