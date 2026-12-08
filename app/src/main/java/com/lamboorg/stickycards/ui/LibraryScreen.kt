@file:OptIn(ExperimentalFoundationApi::class)

package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lamboorg.stickycards.data.DeckInfo
import com.lamboorg.stickycards.data.DeckStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(s: AppState) {
    BackHandler { s.library = false }
    var decks by remember { mutableStateOf<List<DeckInfo>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<DeckInfo?>(null) }
    var newDeck by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<DeckInfo?>(null) }
    LaunchedEffect(reload) {
        s.flushSync()
        decks = withContext(Dispatchers.IO) { s.store.list() }
    }
    val sort = s.settings.libSort
    val list = decks
    val sorted = remember(list, sort) {
        when (sort) {
            0 -> list?.sortedBy { it.name.lowercase() }
            1 -> list?.sortedByDescending { it.lastStudied }
            else -> list?.sortedByDescending { it.lastOpened }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(
            left = { BackButton("戻る", { s.library = false }) },
            center = { Segmented(listOf("ABC", "日付", "最近"), sort, { s.settings.libSort = it }, Modifier.width(200.dp)) },
            right = {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable { newDeck = true }.padding(8.dp)) {
                    GlyphIcon(Glyph.PLUS, Accent, Modifier.size(26.dp))
                }
            },
        )
        if (sorted == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.fillMaxSize().background(Color(0xFF262626))) {
                items(sorted, key = { it.id }) { info ->
                    DeckRow(
                        info, current = info.id == s.deck?.id,
                        onClick = { s.openDeck(info.id); s.library = false },
                        onLong = { menu = info },
                    )
                }
            }
        }
    }

    menu?.let { info ->
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(info.name) },
            text = {
                Column {
                    if (!info.builtin && info.id != DeckStore.SAVED && info.id != DeckStore.HISTORY) {
                        MenuLine("名前を変更") { rename = info; menu = null }
                        MenuLine("削除", Color(0xFFE53935)) {
                            s.launch {
                                withContext(Dispatchers.IO) { s.store.delete(info.id) }
                                if (s.deck?.id == info.id) s.openDeck("jlpt_kanji_n5")
                                reload++
                            }
                            menu = null
                        }
                    }
                    if (info.builtin || info.id == DeckStore.SAVED || info.id == DeckStore.HISTORY) {
                        MenuLine(if (info.builtin) "初期状態に戻す" else "空にする", Color(0xFFE53935)) {
                            s.launch {
                                withContext(Dispatchers.IO) { s.store.restore(info.id) }
                                if (s.deck?.id == info.id) s.reloadDeck()
                                reload++
                            }
                            menu = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text("閉じる") } },
        )
    }

    if (newDeck || rename != null) {
        var name by remember { mutableStateOf(rename?.name ?: "") }
        AlertDialog(
            onDismissRequest = { newDeck = false; rename = null },
            title = { Text(if (rename != null) "名前を変更" else "新しいデック") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("名前") }) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isEmpty()) return@TextButton
                    val r = rename
                    s.launch {
                        if (r != null) {
                            val cur = s.deck
                            if (cur != null && cur.id == r.id) {
                                cur.name = n
                                s.changed()
                                s.flushSync()
                            } else {
                                withContext(Dispatchers.IO) {
                                    val d = s.store.load(r.id)
                                    d.name = n
                                    s.store.save(d)
                                }
                            }
                            reload++
                        } else {
                            val id = withContext(Dispatchers.IO) { s.store.createUserDeck(n) }
                            s.openDeck(id)
                            s.library = false
                        }
                    }
                    newDeck = false
                    rename = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { newDeck = false; rename = null }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun MenuLine(text: String, color: Color = LocalPal.current.text, onClick: () -> Unit) {
    Text(text, color = color, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))
}

@Composable
private fun DeckRow(info: DeckInfo, current: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().height(68.dp).combinedClickable(onClick = onClick, onLongClick = onLong),
        ) {
            Column(
                Modifier.weight(0.6f).fillMaxHeight().background(if (current) Color.White else Color(0xFF9A9A9A)),
            ) {
                Text(
                    info.name, fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (info.id == DeckStore.SAVED) Color(0xFFB71C1C) else Color.Black,
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp),
                )
                Text(
                    if (info.lastStudied > 0) relativeTime(info.lastStudied) else "未学習",
                    fontSize = 15.sp, color = Color(0xFF3A3A3A),
                    modifier = Modifier.fillMaxWidth().background(if (current) Color(0xFFE0E0E0) else Color(0xFF8A8A8A)).padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
                )
            }
            Box(Modifier.weight(0.4f).fillMaxHeight()) {
                Canvas(Modifier.fillMaxSize()) {
                    val total = info.counts.sum()
                    if (total == 0) {
                        drawRect(levelMuted(0))
                    } else {
                        var x = 0f
                        for (lv in 0..4) {
                            val w = size.width * info.counts[lv] / total
                            drawRect(levelMuted(lv), Offset(x, 0f), Size(w, size.height))
                            x += w
                        }
                    }
                }
                Column(Modifier.padding(start = 12.dp, top = 4.dp)) {
                    Text("${info.percent}%", color = if (current) Color.White else Color(0xFFD0D0D0), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(if (info.count == 0) "空" else "${info.count}", color = Color(0xFFBBBBBB), fontSize = 14.sp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Black))
    }
}
