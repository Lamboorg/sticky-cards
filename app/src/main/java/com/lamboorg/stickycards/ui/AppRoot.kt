package com.lamboorg.stickycards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AppRoot(s: AppState) {
    val pal = LocalPal.current
    Box(Modifier.fillMaxSize().background(pal.bg)) {
        if (!s.ready) {
            Loading(s)
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth().imePadding()) {
                    when (s.tab) {
                        0 -> BrowseScreen(s)
                        1 -> StudyScreen(s)
                        2 -> HistoryScreen(s)
                        3 -> DictionaryScreen(s)
                        else -> SettingsScreen(s)
                    }
                }
                BottomTabs(s)
            }
            if (s.listSettings) Overlay { ListSettingsScreen(s) }
            if (s.srsSettings) Overlay { SrsSettingsScreen(s) }
            if (s.audioScreen) Overlay { AudioScreen(s) }
            s.session?.let { sess -> Overlay(bg = ChartBg) { SessionScreen(s, sess) } }
            s.article?.let { a -> Overlay(bg = SheetBg) { ArticleScreen(s, a) } }
            if (s.details.isNotEmpty()) {
                val top = s.details.last()
                Overlay(bg = SheetBg) { DetailScreen(s, top, s.details.size) }
            }
            if (s.library) Overlay { LibraryScreen(s) }
            if (s.addDialog) AddStickyDialog(s)
            s.packPrompt?.let { p -> PackPrompt(s, p) }
        }
        s.message?.let { m ->
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    m, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xE6303030))
                        .clickable { s.message = null }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun Overlay(bg: Color? = null, content: @Composable BoxScope.() -> Unit) {
    val pal = LocalPal.current
    Box(
        Modifier
            .fillMaxSize()
            .background(bg ?: pal.bg)
            // swallow touches so the screen below doesn't get them
            .clickable(enabled = true, onClick = {}, indication = null, interactionSource = null)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        content = content,
    )
}

@Composable
private fun Loading(s: AppState) {
    Box(Modifier.fillMaxSize().background(Color(0xFF2F3E62)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                "STICKY".forEachIndexed { i, ch -> LogoTile(ch, (i).coerceAtMost(4)) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                "CARDS".forEachIndexed { i, ch -> LogoTile(ch, i.coerceAtMost(4)) }
            }
            Spacer(Modifier.height(36.dp))
            val err = s.error
            if (err != null) {
                Text("読み込みに失敗しました\n$err", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
            } else if (s.progress > 0f && s.progress < 1f) {
                Text("辞書を準備中… ${(s.progress * 100).toInt()}%", color = Color.White, fontSize = 15.sp)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.width(200.dp), color = Color.White)
            } else {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun LogoTile(ch: Char, level: Int) {
    StickyNote(level, Modifier.size(40.dp, 48.dp), bandHeight = 9.dp) {
        Text(ch.toString(), color = Color(0xFF2F3E62), fontSize = 24.sp)
    }
}

@Composable
private fun BottomTabs(s: AppState) {
    val pal = LocalPal.current
    val d = s.deck
    Column(Modifier.fillMaxWidth().background(pal.bar).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            val tabs = listOf(
                (if (d?.browse?.tile == true) Glyph.GRID else Glyph.LIST) to "一覧",
                Glyph.CARDS to "勉強",
                Glyph.CHART to "履歴",
                Glyph.BOOK to "辞書",
                Glyph.GEAR to "設定",
            )
            tabs.forEachIndexed { i, (g, label) ->
                val sel = s.tab == i
                val color = if (sel) Accent else Grey
                Column(
                    Modifier.weight(1f).clickable { s.selectTab(i) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        GlyphIcon(g, color, Modifier.size(30.dp))
                        if (i == 0 && s.settings.listBadge && d != null && d.cards.isNotEmpty()) {
                            Text(
                                d.cards.size.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .offset(x = 18.dp, y = (-4).dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFFE53935))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(label, color = color, fontSize = 11.sp)
                }
            }
        }
    }
}
