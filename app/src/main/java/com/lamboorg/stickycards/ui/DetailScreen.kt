@file:OptIn(ExperimentalLayoutApi::class)

package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.DeckInfo
import com.lamboorg.stickycards.data.DeckStore
import com.lamboorg.stickycards.data.Entry
import com.lamboorg.stickycards.data.Example
import com.lamboorg.stickycards.data.Kana
import com.lamboorg.stickycards.data.KanjiInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun titleOf(d: Detail, page: Int = -1): String = when (d) {
    is Detail.Cards -> d.cards.getOrNull(if (page >= 0) page else d.start)?.q.orEmpty()
    is Detail.KanjiChar -> d.c
    is Detail.Word -> d.entry.word
}

@Composable
fun DetailScreen(s: AppState, top: Detail, depth: Int) {
    BackHandler { if (s.details.isNotEmpty()) s.details.removeAt(s.details.lastIndex) }
    var picker by remember { mutableStateOf<Card?>(null) }
    val prev = if (depth >= 2) titleOf(s.details[depth - 2]) else ""
    key(top) {
        val pager = if (top is Detail.Cards) rememberPagerState(initialPage = top.start) { top.cards.size } else null

        fun currentCard(): Card = when (top) {
            is Detail.Cards -> top.cards[pager?.currentPage ?: top.start]
            is Detail.KanjiChar -> s.store.makeKanjiCard(top.c)
            is Detail.Word -> Card(CardKind.WORD, top.entry.word, top.entry.reading, top.entry.shortGloss())
        }

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).background(Color(0xFF1A1A1A)).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    BackButton(prev, { if (s.details.isNotEmpty()) s.details.removeAt(s.details.lastIndex) })
                }
                Segmented(
                    listOf("保存", "音声"), -1,
                    { i ->
                        val c = currentCard()
                        if (i == 0) {
                            if (s.settings.saveToSaved) s.saveCardTo(DeckStore.SAVED, c) else picker = c
                        } else {
                            s.speak(if (c.kind == CardKind.KANJI) c.q else c.reading.ifEmpty { c.q })
                        }
                    },
                    Modifier.width(190.dp), height = 40.dp, bg = Color(0xFF4F86BF), textColor = Color(0xFF10233D),
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable { s.details.clear() }.padding(8.dp)) {
                        GlyphIcon(Glyph.CLOSE, Accent, Modifier.size(24.dp))
                    }
                }
            }
            when (top) {
                is Detail.Cards -> HorizontalPager(state = pager!!, modifier = Modifier.fillMaxSize()) { page ->
                    CardDetail(s, top.cards[page])
                }
                is Detail.KanjiChar -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { KanjiBody(s, top.c, null) }
                is Detail.Word -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    WordBody(s, top.entry.word, top.entry.reading, top.entry, null)
                }
            }
        }
    }
    picker?.let { c -> DeckPicker(s, "保存先", onPick = { id -> s.saveCardTo(id, c); picker = null }, onDismiss = { picker = null }) }
}

@Composable
fun DeckPicker(s: AppState, title: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val decks by produceState<List<DeckInfo>>(emptyList()) { value = withContext(Dispatchers.IO) { s.store.list() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                for (d in decks) {
                    Text(
                        d.name, fontSize = 17.sp,
                        color = if (d.id == DeckStore.SAVED) KunRed else LocalPal.current.text,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(d.id) }.padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** One sticky from the deck: colour bar on top, then the kanji / word / kana body. */
@Composable
private fun CardDetail(s: AppState, card: Card) {
    val d = s.deck
    val rev = s.rev
    val level = remember(rev, card) { d?.level(card) ?: 0 }
    var pick by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(Color(0xFF6E6E6E)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(if (d != null && d.cards.any { it.key == card.key }) levelColor(level) else Color(0xFFCCCCCC))
                    .border(1.dp, Color(0xFF444444), RoundedCornerShape(50)).clickable { pick = !pick },
            )
            if (pick && d != null) {
                Spacer(Modifier.width(14.dp))
                for (lv in 0..4) {
                    Box(
                        Modifier.padding(end = 8.dp).size(34.dp).clip(RoundedCornerShape(6.dp)).background(levelColor(lv)).clickable {
                            val st = d.state(card)
                            st.level = lv
                            st.seen = true
                            if (lv == 4) st.greenAt = System.currentTimeMillis()
                            s.changed()
                            pick = false
                        },
                        contentAlignment = Alignment.Center,
                    ) { Text(LevelLabels[lv], color = onLevel(lv)) }
                }
            } else if (d != null) {
                val st = d.peek(card)
                if (st != null && st.seen) {
                    Spacer(Modifier.width(14.dp))
                    Text("正解 ${st.right} ・ 不正解 ${st.wrong} ・ ${relativeTime(st.lastAsked)}", color = Color(0xFFEEEEEE), fontSize = 13.sp)
                }
            }
        }
        when (card.kind) {
            CardKind.KANJI -> KanjiBody(s, card.q, card)
            CardKind.KANA -> KanaBody(s, card)
            CardKind.WORD -> WordBody(s, card.q, card.reading, null, card)
        }
    }
}

@Composable
private fun KanjiBody(s: AppState, ch: String, card: Card?) {
    val info by produceState<KanjiInfo?>(null, ch) { value = withContext(Dispatchers.IO) { s.dict?.kanji(ch) } }
    val (_, strokes) = rememberStrokes(s, ch)
    var tab by remember(ch) { mutableIntStateOf(0) }
    var write by remember(ch) { mutableIntStateOf(0) }
    val k = info
    val on = k?.on ?: card?.on.orEmpty()
    val kun = fmtKun(k?.kun ?: card?.kun.orEmpty())
    val meaning = k?.meaning ?: card?.meaning.orEmpty()

    if (write == 1 && strokes != null) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch, color = Color(0xFF555555), fontSize = 64.sp)
                Spacer(Modifier.width(16.dp))
                Column {
                    if (on.isNotEmpty()) Text(on, color = OnBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (kun.isNotEmpty()) Text(kun, color = KunRed, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(meaning, color = SheetText, fontSize = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
            Segmented(listOf("見る", "書く"), write, { write = it }, Modifier.fillMaxWidth(), height = 44.dp,
                bg = Color(0xFF5E5E5E), selBg = Color(0xFF333333), textColor = Color.White)
            Spacer(Modifier.height(12.dp))
            WritingPad(strokes, s.settings.writeAccuracy, s.settings.correctStrokes, initialGuide = true, resetKey = ch)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                if (strokes != null && s.settings.miniAnim) {
                    StrokeGlyph(strokes, SheetText, Modifier.size(120.dp), animate = true)
                } else {
                    Text(ch, color = SheetText, fontSize = 96.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column {
                if (on.isNotEmpty()) Text(on, color = OnBlue, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (kun.isNotEmpty()) Text(kun, color = KunRed, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (k != null) {
                    val tags = listOfNotNull(
                        if (k.jlpt > 0) "N${k.jlpt}" else null,
                        if (k.grade in 1..6) "小${k.grade}" else if (k.grade == 8) "中学" else null,
                        if (k.freq > 0) "頻度 #${k.freq}" else null,
                    )
                    if (tags.isNotEmpty()) Text(tags.joinToString(" ・ "), color = SheetSub, fontSize = 13.sp)
                }
            }
        }
        val radical = k?.radical.orEmpty()
        val parts = k?.parts.orEmpty()
        val labels = listOf("A", radical.ifEmpty { "部首" }, parts.ifEmpty { "部分" }, "S${k?.strokes ?: strokes?.size ?: 0}")
        Box(Modifier.padding(horizontal = 14.dp)) {
            Segmented(labels, tab, { tab = it }, Modifier.fillMaxWidth(), height = 44.dp,
                bg = Color(0xFF5E5E5E), selBg = Color(0xFF333333), textColor = Color.White)
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            when (tab) {
                0 -> Text(meaning, color = SheetText, fontSize = 20.sp)
                1 -> PartsList(s, radical, "部首")
                2 -> PartsList(s, parts, "部分")
                else -> if (strokes != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in strokes.indices) {
                            Box(Modifier.size(58.dp).border(1.dp, SheetLine)) {
                                StrokeGlyph(strokes, SheetText, Modifier.fillMaxSize(), animate = false, highlight = i, upTo = i)
                                Text("${i + 1}", color = SheetSub, fontSize = 10.sp, modifier = Modifier.padding(2.dp))
                            }
                        }
                    }
                } else {
                    Text("書き順データなし", color = SheetSub)
                }
            }
            if (strokes != null) {
                Spacer(Modifier.height(12.dp))
                Segmented(listOf("見る", "書く"), write, { write = it }, Modifier.fillMaxWidth(), height = 44.dp,
                    bg = Color(0xFF5E5E5E), selBg = Color(0xFF333333), textColor = Color.White)
            }
        }
    }
    KanjiExtras(s, ch, k)
}

@Composable
private fun PartsList(s: AppState, chars: String, what: String) {
    val list by produceState<List<KanjiInfo>>(emptyList(), chars) {
        value = withContext(Dispatchers.IO) { s.dict?.kanjiBatch(chars.map { it.toString() })?.values?.toList().orEmpty() }
    }
    if (chars.isEmpty()) {
        Text("${what}のデータなし", color = SheetSub)
        return
    }
    Column {
        for (c in chars) {
            val k = list.firstOrNull { it.c == c.toString() }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = k != null) { s.details.add(Detail.KanjiChar(c.toString())) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(c.toString(), color = SheetText, fontSize = 40.sp)
                Spacer(Modifier.width(14.dp))
                Text(k?.meaning ?: "", color = SheetSub, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun KanjiExtras(s: AppState, ch: String, k: KanjiInfo?) {
    val hideMinor = s.settings.hideMinorRelated
    val related by produceState<List<Entry>>(emptyList(), k, hideMinor) {
        value = if (k == null) emptyList() else withContext(Dispatchers.IO) { s.dict?.related(k, hideMinor).orEmpty() }
    }
    val examples by produceState<List<Example>>(emptyList(), ch) {
        value = withContext(Dispatchers.IO) { s.dict?.examplesContaining(ch, 4).orEmpty() }
    }
    val similar by produceState<List<KanjiInfo>>(emptyList(), k) {
        val sim = k?.similar.orEmpty()
        value = if (sim.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            val m = s.dict?.kanjiBatch(sim.map { it.toString() }).orEmpty()
            sim.mapNotNull { m[it.toString()] }
        }
    }
    val big = s.settings.bigRelated
    if (related.isNotEmpty()) {
        SheetSection("関連", if (big) "小" else "大") { s.settings.bigRelated = !big }
        for (e in related) EntryRow(e, big = big) { s.addHistory(e); s.details.add(Detail.Word(e)) }
    }
    ExampleList(s, examples)
    if (similar.isNotEmpty()) {
        SheetSection("似ている")
        for (o in similar) KanjiRow(o, grey = true) { s.details.add(Detail.KanjiChar(o.c)) }
    }
    Spacer(Modifier.height(40.dp))
}

@Composable
private fun ExampleList(s: AppState, examples: List<Example>) {
    if (examples.isEmpty()) return
    SheetSection("例文")
    for (ex in examples) {
        Column(
            Modifier.fillMaxWidth().clickable { s.details.clear(); s.share(ex.ja) }.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(ex.ja, color = SheetText, fontSize = 19.sp)
            Text(ex.en, color = SheetSub, fontSize = 16.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(SheetLine))
    }
}

@Composable
private fun WordBody(s: AppState, word: String, reading: String, entry: Entry?, card: Card?) {
    val e by produceState(entry, word, reading) {
        if (value == null) value = withContext(Dispatchers.IO) { s.dict?.findEntry(word, reading) }
    }
    val ent = e
    val kanjiChars = remember(word) { word.filter { Kana.isKanji(it) && it != '々' }.map { it.toString() }.distinct() }
    val kanji by produceState<List<KanjiInfo>>(emptyList(), word) {
        value = withContext(Dispatchers.IO) {
            val m = s.dict?.kanjiBatch(kanjiChars).orEmpty()
            kanjiChars.mapNotNull { m[it] }
        }
    }
    val examples by produceState<List<Example>>(emptyList(), word, ent) {
        value = withContext(Dispatchers.IO) {
            val db = s.dict
            if (db == null) emptyList() else {
                val a = db.examplesForWord(ent?.word ?: word, 4)
                if (a.isNotEmpty()) a else db.examplesContaining(word, 4)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            word, color = SheetText, textAlign = TextAlign.Center,
            fontSize = when {
                word.length <= 3 -> 72.sp
                word.length <= 6 -> 48.sp
                else -> 32.sp
            },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        val r = reading.ifEmpty { ent?.reading.orEmpty() }
        if (r.isNotEmpty() && r != word) Text(r, color = KunRed, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(SheetLine).padding(horizontal = 14.dp))
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        if (ent != null) {
            if (ent.posLabel.isNotEmpty()) Text("[${ent.posLabel}]", color = SheetText, fontSize = 18.sp)
            ent.senses.forEachIndexed { i, sense ->
                Text(if (ent.senses.size > 1) "(${i + 1}) $sense" else sense, color = SheetText, fontSize = 19.sp, modifier = Modifier.padding(top = 4.dp))
            }
            val other = (ent.kanji + ent.kana).filter { it != word && it != reading }.distinct()
            if (other.isNotEmpty()) Text("他の書き方: " + other.joinToString("、"), color = SheetSub, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        } else {
            Text(card?.meaning.orEmpty(), color = SheetText, fontSize = 19.sp)
        }
    }
    if (kanji.isNotEmpty()) {
        SheetSection("関連")
        for (k in kanji) KanjiRow(k) { s.details.add(Detail.KanjiChar(k.c)) }
    }
    ExampleList(s, examples)
    Spacer(Modifier.height(40.dp))
}

@Composable
private fun KanaBody(s: AppState, card: Card) {
    val (_, strokes) = rememberStrokes(s, card.q)
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(card.q, color = SheetText, fontSize = 90.sp)
        Text(card.reading, color = KunRed, fontSize = 30.sp)
        Spacer(Modifier.height(12.dp))
        if (strokes != null) WritingPad(strokes, s.settings.writeAccuracy, s.settings.correctStrokes, initialGuide = true, resetKey = card.q)
    }
}
