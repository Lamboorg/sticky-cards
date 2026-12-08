@file:OptIn(ExperimentalLayoutApi::class)

package com.lamboorg.stickycards.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.DeckStore
import com.lamboorg.stickycards.data.Entry
import com.lamboorg.stickycards.data.Kana
import com.lamboorg.stickycards.data.KanjiInfo
import com.lamboorg.stickycards.data.News
import com.lamboorg.stickycards.data.NewsItem
import com.lamboorg.stickycards.data.Token
import com.lamboorg.stickycards.data.Translator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun DictionaryScreen(s: AppState) {
    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = {
                val clear = when (s.dictMode) {
                    0 -> s.dictQuery.isNotEmpty()
                    1 -> s.translateText.isNotEmpty()
                    else -> false
                }
                if (clear) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                        if (s.dictMode == 0) { s.dictQuery = "" } else { s.translateText = "" }
                    }.padding(8.dp)) { GlyphIcon(Glyph.CLOSE, Accent, Modifier.size(24.dp)) }
                }
            },
            center = { Segmented(listOf("検索", "翻訳", "ニュース"), s.dictMode, { s.dictMode = it }, Modifier.width(240.dp)) },
        )
        when (s.dictMode) {
            0 -> SearchTab(s)
            1 -> TranslateTab(s)
            else -> NewsTab(s)
        }
    }
}

@Composable
private fun SearchTab(s: AppState) {
    var results by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var kanjiHits by remember { mutableStateOf<List<KanjiInfo>>(emptyList()) }
    val q = s.dictQuery
    LaunchedEffect(q) {
        delay(180)
        val db = s.dict ?: return@LaunchedEffect
        results = withContext(Dispatchers.IO) { db.search(q) }
        kanjiHits = if (q.isNotBlank() && q.length <= 4 && q.all { Kana.isKanji(it) }) {
            withContext(Dispatchers.IO) { db.kanjiBatch(q.map { it.toString() }).values.toList() }
        } else emptyList()
    }
    Column(Modifier.fillMaxSize().background(SheetBg)) {
        Box(Modifier.background(LocalPal.current.bar)) {
            SearchField(q, { s.dictQuery = it }, "日本語・romaji・English")
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(kanjiHits, key = { "k" + it.c }) { k -> KanjiRow(k) { s.details.add(Detail.KanjiChar(k.c)) } }
            items(results, key = { it.id }) { e ->
                EntryRow(e) {
                    s.addHistory(e)
                    s.details.add(Detail.Word(e))
                }
            }
            if (q.isBlank()) {
                item {
                    Text(
                        "漢字・かな・ローマ字（kakuho）・英語で検索できます。\n見た言葉は「Dictionary History」デックに入ります。",
                        color = SheetSub, fontSize = 15.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun EntryRow(e: Entry, big: Boolean = true, light: Boolean = false, onClick: () -> Unit) {
    val main = if (light) LocalPal.current.text else SheetText
    val sub = if (light) LocalPal.current.sub else SheetSub
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(e.word, color = main, fontSize = if (big) 28.sp else 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (e.posLabel.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text("[${e.posLabel}]", color = OnBlue, fontSize = 18.sp, maxLines = 1)
            }
            if (e.reading != e.word) {
                Spacer(Modifier.width(10.dp))
                Text(e.reading, color = KunRed, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(e.gloss, color = sub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (light) LocalPal.current.line else SheetLine))
}

@Composable
fun KanjiRow(k: KanjiInfo, grey: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(k.c, color = if (grey) SheetSub else SheetText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(k.on, color = OnBlue, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(10.dp))
            Text(fmtKun(k.kun), color = KunRed, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(k.meaning, color = SheetSub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(SheetLine))
}

// ---------------------------------------------------------------------------------------------- 翻訳

@Composable
private fun TranslateTab(s: AppState) {
    var editing by remember { mutableStateOf(s.translateText.isBlank()) }
    var draft by remember { mutableStateOf(s.translateText) }
    val clip = LocalClipboardManager.current
    if (editing || s.translateText.isBlank()) {
        Column(Modifier.fillMaxSize().background(Color(0xFF1E1E1E)).padding(14.dp)) {
            Text("日本語の文を貼り付けると、単語ごとに意味が分かります。", color = SheetSub, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2C2C2E)).padding(12.dp),
            ) {
                if (draft.isEmpty()) Text("例：私はダニエルと言います", color = Color(0xFF777777), fontSize = 22.sp)
                BasicTextField(
                    draft, { draft = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
                    cursorBrush = SolidColor(Accent),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Segmented(
                listOf("貼り付け", "翻訳"), -1,
                { i ->
                    if (i == 0) {
                        draft = clip.getText()?.text.orEmpty()
                    } else if (draft.isNotBlank()) {
                        s.translateText = draft.take(4000)
                        editing = false
                    }
                },
                Modifier.fillMaxWidth(), height = 46.dp, bg = Color(0xFF3A3A3C), selBg = Color(0xFF555555), textColor = Color.White,
            )
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            TokenReader(s, s.translateText, Modifier.weight(1f))
            Segmented(
                listOf("編集", "単語を保存"), -1,
                { i ->
                    if (i == 0) { draft = s.translateText; editing = true } else saveAllWords(s, s.translateText)
                },
                Modifier.fillMaxWidth().background(Color(0xFF1E1E1E)).padding(10.dp), height = 44.dp,
                bg = Color(0xFF3A3A3C), selBg = Color(0xFF555555), textColor = Color.White,
            )
        }
    }
}

/** Adds every content word of a text as a sticky to the Saved deck. */
private fun saveAllWords(s: AppState, text: String) {
    s.launch {
        val db = s.dict ?: return@launch
        val cards = withContext(Dispatchers.Default) {
            Translator.tokenize(db, text).filter { it.highlight }.map { it.entries.first() }.distinctBy { it.id }
                .map { e -> Card(CardKind.WORD, e.word, e.reading, e.shortGloss()) }
        }
        val n = withContext(Dispatchers.IO) { s.store.addAll(DeckStore.SAVED, cards) }
        if (s.deck?.id == DeckStore.SAVED) s.reloadDeck()
        s.toast("「Saved」に${n}語を追加しました")
    }
}

/** Japanese text split into tappable words, with the dictionary entries of the selected word on top. */
@Composable
fun TokenReader(s: AppState, text: String, modifier: Modifier = Modifier) {
    var tokens by remember(text) { mutableStateOf<List<Token>?>(null) }
    var sel by remember(text) { mutableIntStateOf(-1) }
    LaunchedEffect(text) {
        val db = s.dict ?: return@LaunchedEffect
        val t = withContext(Dispatchers.Default) { Translator.tokenize(db, text) }
        tokens = t
        sel = t.indexOfFirst { it.highlight }
    }
    val pal = LocalPal.current
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(210.dp).background(pal.row)) {
            val t = tokens?.getOrNull(sel)
            if (t != null && t.known) {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (t.base != null && t.base != t.text) {
                        item {
                            Text("${t.text} → ${t.base}", color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
                        }
                    }
                    items(t.entries.take(12), key = { it.id }) { e ->
                        EntryRow(e, big = true, light = true) {
                            s.addHistory(e)
                            s.details.add(Detail.Word(e))
                        }
                    }
                }
            } else {
                Text(
                    "単語をタップすると意味が出ます", color = pal.sub, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF1E1E1E))) {
            val list = tokens
            if (list == null) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center).size(28.dp))
            } else {
                FlowRow(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    list.forEachIndexed { i, t ->
                        val parts = t.text.split('\n')
                        parts.forEachIndexed { pi, part ->
                            if (pi > 0) Box(Modifier.fillMaxWidth().height(4.dp))
                            if (part.isNotEmpty()) {
                                Text(
                                    part, fontSize = 26.sp,
                                    color = when {
                                        t.highlight -> Color(0xFFE0605E)
                                        else -> Color(0xFFE6E6E6)
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (i == sel) Color(0xFF555555) else Color.Transparent)
                                        .clickable(enabled = t.known) { sel = i },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- ニュース

@Composable
private fun NewsTab(s: AppState) {
    val pal = LocalPal.current
    var items by remember { mutableStateOf<List<NewsItem>?>(null) }
    var err by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val src = s.settings.newsSource.coerceIn(0, News.sources.size - 1)
    LaunchedEffect(src, reload) {
        items = null
        err = false
        try {
            items = News.fetch(News.sources[src].second)
        } catch (e: Exception) {
            err = true
            items = emptyList()
        }
    }
    Column(Modifier.fillMaxSize().background(pal.row)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Segmented(News.sources.map { it.first }, src, { s.settings.newsSource = it }, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            BarButton("更新", { reload++ })
        }
        if (err) {
            Box(Modifier.fillMaxWidth().background(Accent).padding(8.dp)) { Text("ネットワークなし", color = Color.White) }
        }
        val list = items
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list) { n ->
                    Row(
                        Modifier.fillMaxWidth().clickable { s.article = n }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(n.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = pal.text)
                            Text(relativeTime(n.time).let { if (it == "未学習") "" else it }, color = Accent, fontSize = 15.sp)
                        }
                        Chevron(pal.sub, left = false, modifier = Modifier.size(8.dp, 14.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
                }
            }
        }
    }
}

@Composable
fun ArticleScreen(s: AppState, n: NewsItem) {
    BackHandler { s.article = null }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1A1A1A)).statusBarsPadding().height(56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("ニュース", { s.article = null })
            Spacer(Modifier.weight(1f))
            if (n.link.isNotEmpty()) {
                BarButton("ブラウザで開く", {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n.link)))
                    } catch (e: Exception) {
                        s.toast("開けませんでした")
                    }
                })
            }
        }
        TokenReader(s, n.title + "\n\n" + n.description, Modifier.weight(1f))
    }
}
